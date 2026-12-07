package run.perry.lz.utils

import androidx.annotation.OptIn
import androidx.core.net.toUri
import androidx.core.os.bundleOf
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.util.UnstableApi
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import run.perry.lz.data.room.entity.MusicEntity
import run.perry.lz.data.room.entity.SongEntity

fun String?.playableUrl(): String? = this?.trim()?.takeIf { it.toHttpUrlOrNull() != null }

fun MusicEntity.toMediaItem(): MediaItem? {
    val source = url.playableUrl() ?: return null
    val extras = bundleOf(EXTRA_COVER to cover, EXTRA_URL to url, EXTRA_LRC to lrc)
    state?.let { extras.putInt(EXTRA_STATE, it) }
    return MediaItem.Builder()
        .setMediaId(id)
        .setUri(source)
        .setMediaMetadata(
            MediaMetadata.Builder()
                .setTitle(name)
                .setArtist(artist)
                .setAlbumTitle(album)
                .setAlbumArtist(artist)
                .setArtworkUri(cover?.toUri())
                .setExtras(extras)
                .build()
        )
        .build()
}

fun MediaItem.toMusicEntity() = MusicEntity(
    id = mediaId,
    name = mediaMetadata.title?.toString(),
    album = mediaMetadata.albumTitle?.toString(),
    artist = mediaMetadata.artist?.toString(),
    cover = mediaMetadata.getCover(),
    url = mediaMetadata.getUrl(),
    lrc = mediaMetadata.getLrc(),
    state = mediaMetadata.getState()
)

fun List<MusicEntity>.toMediaItems(): List<MediaItem> = mapNotNull { it.toMediaItem() }

fun SongEntity.toMediaItem(): MediaItem? = toMusicEntity().toMediaItem()

fun List<SongEntity>.toMusicEntities(): List<MusicEntity> = map { it.toMusicEntity() }

fun SongEntity.toMusicEntity() = MusicEntity(
    id = id,
    name = name,
    album = album,
    artist = artist,
    cover = cover,
    url = url,
    lrc = lrc,
    state = state,
    position = position
)

@OptIn(UnstableApi::class)
fun MediaItem.toSongEntity(position: Int) = SongEntity(
    id = mediaId,
    name = mediaMetadata.title?.toString(),
    album = mediaMetadata.albumTitle?.toString(),
    artist = mediaMetadata.artist?.toString(),
    cover = mediaMetadata.getCover(),
    url = mediaMetadata.getUrl() ?: localConfiguration?.uri?.toString(),
    lrc = mediaMetadata.getLrc(),
    state = mediaMetadata.getState(),
    position = position
)

private const val EXTRA_COVER = "extra_cover"
private const val EXTRA_URL = "extra_url"
private const val EXTRA_LRC = "extra_lrc"
private const val EXTRA_STATE = "extra_state"

fun MediaMetadata.getCover() = extras?.getString(EXTRA_COVER)

fun MediaMetadata.getUrl() = extras?.getString(EXTRA_URL)

fun MediaMetadata.getLrc() = extras?.getString(EXTRA_LRC)

fun MediaMetadata.getState() = extras?.takeIf { it.containsKey(EXTRA_STATE) }?.getInt(EXTRA_STATE)

fun Long.toFormattedDuration(): String {
    val totalSeconds = this / 1000
    val minutes = totalSeconds / 60
    val seconds = totalSeconds % 60
    return "%02d:%02d".format(minutes, seconds)
}
