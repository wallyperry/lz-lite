package run.perry.lz.data.room.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow
import run.perry.lz.data.room.entity.SongEntity

@Dao
interface PlaylistDao {
    @Query("SELECT * FROM playlist ORDER BY position")
    suspend fun queryAll(): List<SongEntity>

    @Query("SELECT * FROM playlist ORDER BY position")
    fun getPlaylist(): Flow<List<SongEntity>>

    @Insert
    suspend fun insertAll(songs: List<SongEntity>)

    @Query("DELETE FROM playlist")
    suspend fun clear()

    @Transaction
    suspend fun replaceQueue(songs: List<SongEntity>) {
        clear()
        insertAll(songs)
    }
}
