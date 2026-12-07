package run.perry.lz.data.room.entity

import androidx.room.Entity
import androidx.room.Ignore
import androidx.room.PrimaryKey

@Entity(tableName = "music")
data class MusicEntity(
    @PrimaryKey
    val id: String,
    val name: String?,
    val album: String?,
    val artist: String?,
    val cover: String?,
    val url: String?,
    val lrc: String?,
    val state: Int?,
    val position: Int = 0
) {
    @Ignore
    var isCached: Boolean = false
}
