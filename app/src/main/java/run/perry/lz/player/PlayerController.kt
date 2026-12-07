package run.perry.lz.player

import androidx.annotation.MainThread
import androidx.lifecycle.LiveData
import androidx.media3.common.MediaItem
import kotlinx.coroutines.flow.StateFlow

interface PlayerController {
    val playlist: LiveData<List<MediaItem>>
    val currentSong: LiveData<MediaItem?>
    val playState: StateFlow<PlayState>
    val songDuration: StateFlow<Long>
    val playProgress: StateFlow<Long>
    val bufferedPosition: StateFlow<Long>
    val playMode: StateFlow<PlayMode>
    val sleepTimer: LiveData<Long>

    @MainThread
    fun add(song: MediaItem, onComplete: () -> Unit = {})

    @MainThread
    fun addAndPlay(song: MediaItem, onComplete: () -> Unit = {})

    @MainThread
    fun addAll(songList: List<MediaItem>, onComplete: () -> Unit = {})

    @MainThread
    fun replaceAll(songList: List<MediaItem>, song: MediaItem, onComplete: () -> Unit = {})

    @MainThread
    fun play(mediaId: String)

    @MainThread
    fun delete(mediaId: String, onComplete: () -> Unit = {})

    @MainThread
    fun clearPlaylist(onComplete: () -> Unit = {})

    @MainThread
    fun playPause()

    @MainThread
    fun next()

    @MainThread
    fun prev()

    @MainThread
    fun seekTo(msec: Int)

    @MainThread
    fun setPlayMode(mode: PlayMode)

    @MainThread
    fun stop()

    @MainThread
    fun setSleepTimer(min: Long)

    @MainThread
    fun stopSleepTimer()

    @MainThread
    fun isSleepTimer(): Boolean
}
