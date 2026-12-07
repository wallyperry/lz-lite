package run.perry.lz.player

import android.os.CountDownTimer
import androidx.annotation.OptIn
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import run.perry.lz.data.AppStore
import run.perry.lz.data.room.DatabaseManager
import run.perry.lz.utils.Log
import run.perry.lz.utils.getLrc
import run.perry.lz.utils.getState
import run.perry.lz.utils.toMediaItem
import run.perry.lz.utils.toSongEntity
import run.perry.lz.utils.toastError
import java.util.concurrent.TimeUnit

@OptIn(UnstableApi::class)
class PlayerControllerImpl : PlayerController {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val queueMutex = Mutex()
    private val dao by lazy { DatabaseManager.getDatabase().playlistDao() }
    private var player: Player? = null
    private var queueRestored = false
    private var playOnConnection = false
    private var progressJob: Job? = null
    private var timer: CountDownTimer? = null
    private val failedTracks = mutableSetOf<String>()

    private val _playlist = MutableLiveData(emptyList<MediaItem>())
    override val playlist: LiveData<List<MediaItem>> = _playlist

    private val _currentSong = MutableLiveData<MediaItem?>(null)
    override val currentSong: LiveData<MediaItem?> = _currentSong

    private val _playState = MutableStateFlow<PlayState>(PlayState.Idle)
    override val playState = _playState.asStateFlow()

    private val _songDuration = MutableStateFlow(0L)
    override val songDuration = _songDuration.asStateFlow()

    private val _playProgress = MutableStateFlow(0L)
    override val playProgress = _playProgress.asStateFlow()

    private val _bufferedPosition = MutableStateFlow(0L)
    override val bufferedPosition = _bufferedPosition.asStateFlow()

    private val _playMode = MutableStateFlow(PlayMode.valueOf(AppStore.playMode))
    override val playMode = _playMode.asStateFlow()

    private val _sleepTimer = MutableLiveData(0L)
    override val sleepTimer: LiveData<Long> = _sleepTimer

    private val listener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) {
            syncPlayer(player)
        }

        override fun onPlayerError(error: PlaybackException) {
            val active = player ?: return
            val failedId = active.currentMediaItem?.mediaId ?: return
            failedTracks.add(failedId)
            Log.w("Unable to play track $failedId", error)
            scope.launch(Dispatchers.Main) {
                if (player !== active || active.playerError !== error) return@launch
                val next = active.nextMediaItemIndex
                if (active.playWhenReady && next != C.INDEX_UNSET &&
                    active.getMediaItemAt(next).mediaId !in failedTracks
                ) {
                    active.seekToDefaultPosition(next)
                    active.prepare()
                } else {
                    active.pause()
                    "播放失败".toastError()
                }
            }
        }
    }

    internal suspend fun attach(connected: Player) = queueMutex.withLock {
        restoreQueue()
        player = connected
        val items = _playlist.value.orEmpty()
        val hasSameQueue = connected.mediaItemCount == items.size &&
            items.indices.all { connected.getMediaItemAt(it).mediaId == items[it].mediaId }
        if (!hasSameQueue && items.isNotEmpty()) {
            val index = items.indexOfFirst { it.mediaId == _currentSong.value?.mediaId }.coerceAtLeast(0)
            connected.setMediaItems(items, index, C.TIME_UNSET)
        } else if (!hasSameQueue) {
            connected.clearMediaItems()
        }

        applyPlayMode(connected)
        connected.addListener(listener)
        if (playOnConnection) {
            playOnConnection = false
            _currentSong.value?.let { playItem(it.mediaId) }
        }
        syncPlayer(connected)
    }

    internal fun detach(connected: Player) {
        if (player !== connected) return
        connected.removeListener(listener)
        player = null
        cancelProgressUpdates()
        _playState.value = PlayState.Idle
    }

    private suspend fun restoreQueue() {
        if (queueRestored) return
        val rows = dao.queryAll()
        val items = rows.mapNotNull { it.toMediaItem() }
        val remembered = AppStore.currentSongId
        val selectedId = rows.firstOrNull { it.id == remembered || it.legacyId?.toString() == remembered }?.id
        _playlist.value = items
        queueRestored = true
        select(items.firstOrNull { it.mediaId == selectedId } ?: items.firstOrNull())
    }

    private fun command(action: suspend () -> Unit) {
        scope.launch {
            queueMutex.withLock {
                try {
                    restoreQueue()
                    action()
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (error: Exception) {
                    Log.w("Playback command failed", error)
                    "播放操作失败，请重试".toastError()
                }
            }
        }
    }

    private suspend fun saveQueue(items: List<MediaItem>) {
        dao.replaceQueue(items.mapIndexed { index, item -> item.toSongEntity(index) })
        _playlist.value = items
    }

    override fun add(song: MediaItem, onComplete: () -> Unit) = addAll(listOf(song), onComplete)

    override fun addAndPlay(song: MediaItem, onComplete: () -> Unit) = command {
        append(listOf(song))
        playItem(song.mediaId)
        onComplete()
    }

    override fun addAll(songList: List<MediaItem>, onComplete: () -> Unit) = command {
        if (songList.isEmpty()) return@command
        append(songList)
        onComplete()
    }

    private suspend fun append(songs: List<MediaItem>) {
        val previous = _playlist.value.orEmpty()
        val updated = previous.associateByTo(LinkedHashMap(), MediaItem::mediaId)
        songs.forEach { updated[it.mediaId] = it }
        val items = updated.values.toList()
        saveQueue(items)
        player?.let { active ->
            previous.indices.forEach { index ->
                if (!sameTrack(previous[index], items[index])) {
                    active.replaceMediaItem(index, items[index])
                }
            }
            if (items.size > previous.size) active.addMediaItems(items.drop(previous.size))
            syncPlayer(active)
        } ?: select(items.firstOrNull { it.mediaId == _currentSong.value?.mediaId } ?: items.firstOrNull())
    }

    override fun replaceAll(songList: List<MediaItem>, song: MediaItem, onComplete: () -> Unit) = command {
        val items = songList.distinctBy(MediaItem::mediaId)
        val index = items.indexOfFirst { it.mediaId == song.mediaId }
        if (index < 0) return@command
        val previous = _playlist.value.orEmpty()
        saveQueue(items)
        player?.let { active ->
            if (previous.map(MediaItem::mediaId) == items.map(MediaItem::mediaId)) {
                previous.indices.forEach { i ->
                    if (!sameTrack(previous[i], items[i])) active.replaceMediaItem(i, items[i])
                }
            } else {
                val position =
                    if (active.currentMediaItem?.mediaId == song.mediaId) active.currentPosition else C.TIME_UNSET
                active.setMediaItems(items, index, position)
            }
        }
        playItem(song.mediaId)
        onComplete()
    }

    override fun delete(mediaId: String, onComplete: () -> Unit) = command {
        val previous = _playlist.value.orEmpty()
        val index = previous.indexOfFirst { it.mediaId == mediaId }
        if (index < 0) return@command
        val items = previous.toMutableList().apply { removeAt(index) }
        saveQueue(items)
        if (items.isEmpty()) playOnConnection = false
        player?.let { active ->
            if (items.isEmpty()) active.pause()
            active.removeMediaItem(index)
            syncPlayer(active)
        } ?: select(items.firstOrNull { it.mediaId == _currentSong.value?.mediaId }
            ?: items.getOrNull(index.coerceAtMost(items.lastIndex)))
        onComplete()
    }

    override fun clearPlaylist(onComplete: () -> Unit) = command {
        saveQueue(emptyList())
        playOnConnection = false
        player?.let { active ->
            active.pause()
            active.stop()
            active.clearMediaItems()
        }
        select(null)
        _playState.value = PlayState.Idle
        onComplete()
    }

    override fun play(mediaId: String) = command { playItem(mediaId) }

    private fun playItem(mediaId: String) {
        val items = _playlist.value.orEmpty()
        val index = items.indexOfFirst { it.mediaId == mediaId }
        if (index < 0) return
        val active = player
        if (active == null) {
            select(items[index])
            playOnConnection = true
            _playState.value = PlayState.Preparing
            return
        }

        failedTracks.clear()
        if (active.currentMediaItemIndex != index || active.playbackState == Player.STATE_ENDED) {
            active.seekToDefaultPosition(index)
        }
        active.play()
        if (active.playbackState == Player.STATE_IDLE) active.prepare()
        syncPlayer(active)
    }

    override fun playPause() = command {
        val song = _currentSong.value ?: return@command
        val active = player
        val canPause = active?.playWhenReady == true &&
            active.playbackState != Player.STATE_IDLE && active.playbackState != Player.STATE_ENDED
        if (playOnConnection || canPause) {
            playOnConnection = false
            if (active == null) _playState.value = PlayState.Idle else active.pause()
        } else {
            playItem(song.mediaId)
        }
    }

    override fun next() = skip(next = true)

    override fun prev() = skip(next = false)

    private fun skip(next: Boolean) = command {
        val active = player ?: return@command
        failedTracks.clear()
        if (next) active.seekToNextMediaItem() else active.seekToPreviousMediaItem()
        if (active.playWhenReady && active.playbackState == Player.STATE_IDLE) active.prepare()
    }

    override fun seekTo(msec: Int) = command {
        val active = player ?: return@command
        if (active.isCurrentMediaItemSeekable) active.seekTo(msec.toLong())
    }

    override fun setPlayMode(mode: PlayMode) {
        AppStore.playMode = mode.value
        _playMode.value = mode
        player?.let(::applyPlayMode)
    }

    private fun applyPlayMode(active: Player) {
        active.repeatMode = if (_playMode.value == PlayMode.Single) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_ALL
        active.shuffleModeEnabled = _playMode.value == PlayMode.Shuffle
    }

    override fun stop() = command {
        playOnConnection = false
        _playState.value = PlayState.Idle
        player?.let { active ->
            active.pause()
            active.stop()
        }
    }

    private fun syncPlayer(active: Player) {
        if (active !== player) return
        val items = _playlist.value.orEmpty()
        val currentId = active.currentMediaItem?.mediaId
        select(items.firstOrNull { it.mediaId == currentId })
        _playState.value = when {
            active.isPlaying -> PlayState.Playing
            active.playbackState == Player.STATE_BUFFERING && active.playWhenReady -> PlayState.Preparing
            active.playbackState == Player.STATE_READY || active.playbackState == Player.STATE_BUFFERING -> PlayState.Pause
            else -> PlayState.Idle
        }
        if (active.isPlaying) failedTracks.clear()
        readProgress(active)
        if (active.isPlaying || active.playbackState == Player.STATE_BUFFERING && active.playWhenReady) {
            if (progressJob == null) {
                progressJob = scope.launch {
                    while (isActive) {
                        delay(500)
                        readProgress(active)
                    }
                }
            }
        } else {
            cancelProgressUpdates()
        }
    }

    private fun readProgress(active: Player) {
        _songDuration.value = active.duration.coerceAtLeast(0L)
        _playProgress.value = active.currentPosition.coerceAtLeast(0L)
        _bufferedPosition.value = active.bufferedPosition.coerceAtLeast(0L)
    }

    private fun cancelProgressUpdates() {
        progressJob?.cancel()
        progressJob = null
    }

    private fun select(song: MediaItem?) {
        if (!sameTrack(_currentSong.value, song)) _currentSong.value = song
        val mediaId = song?.mediaId.orEmpty()
        if (queueRestored && AppStore.currentSongId != mediaId) AppStore.currentSongId = mediaId
    }

    private fun sameTrack(first: MediaItem?, second: MediaItem?) =
        first == second &&
            first?.mediaMetadata?.getLrc() == second?.mediaMetadata?.getLrc() &&
            first?.mediaMetadata?.getState() == second?.mediaMetadata?.getState()

    override fun setSleepTimer(min: Long) {
        stopSleepTimer()
        val duration = TimeUnit.MINUTES.toMillis(min)
        if (duration <= 0) return
        _sleepTimer.value = duration
        timer = object : CountDownTimer(duration, 1000) {
            override fun onTick(remaining: Long) {
                _sleepTimer.value = remaining
            }

            override fun onFinish() {
                stop()
                stopSleepTimer()
            }
        }.start()
    }

    override fun stopSleepTimer() {
        timer?.cancel()
        timer = null
        _sleepTimer.value = 0
    }

    override fun isSleepTimer() = timer != null
}
