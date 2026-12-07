package run.perry.lz.data.room

import java.security.MessageDigest

internal fun stableTrackId(album: String?, name: String?, artist: String?, url: String?, lyricsUrl: String?): String {
    val source = url.orEmpty().trim().ifEmpty { lyricsUrl.orEmpty().trim() }
    val identity = listOf(album.orEmpty().trim(), name.orEmpty().trim(), artist.orEmpty().trim(), source)
        .joinToString(separator = "") { "${it.length}:$it" }
    val digest = MessageDigest.getInstance("SHA-256").digest(identity.toByteArray(Charsets.UTF_8))
    val hex = "0123456789abcdef"
    return buildString(digest.size * 2) {
        for (byte in digest) {
            val value = byte.toInt() and 0xff
            append(hex[value ushr 4])
            append(hex[value and 0x0f])
        }
    }
}
