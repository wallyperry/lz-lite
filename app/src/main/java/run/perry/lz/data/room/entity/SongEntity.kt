package run.perry.lz.data.room.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "playlist")
data class SongEntity(
    @PrimaryKey
    val id: String,
    val name: String?,
    val album: String?,
    val artist: String?,
    val cover: String?,
    val url: String?,
    val lrc: String?,
    val state: Int?,
    val position: Int,
    @ColumnInfo(name = "legacy_id")
    val legacyId: Int? = null
)
