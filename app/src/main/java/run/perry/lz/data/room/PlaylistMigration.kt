package run.perry.lz.data.room

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

internal val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        migrateTracks(db, "music", "id")
        migrateTracks(db, "playlist", "created_at DESC, id", keepLegacyId = true)
    }
}

private fun migrateTracks(db: SupportSQLiteDatabase, table: String, orderBy: String, keepLegacyId: Boolean = false) {
    val newTable = "${table}_new"
    val legacyColumn = if (keepLegacyId) ", legacy_id INTEGER" else ""
    db.execSQL(
        """
        CREATE TABLE $newTable (
            id TEXT NOT NULL PRIMARY KEY, name TEXT, album TEXT, artist TEXT, cover TEXT,
            url TEXT, lrc TEXT, state INTEGER, position INTEGER NOT NULL$legacyColumn
        )
        """.trimIndent()
    )

    val columns = "id, name, album, artist, cover, url, lrc, state"
    val targetColumns = if (keepLegacyId) "$columns, position, legacy_id" else "$columns, position"
    val placeholders = if (keepLegacyId) "?, ?, ?, ?, ?, ?, ?, ?, ?, ?" else "?, ?, ?, ?, ?, ?, ?, ?, ?"
    val insert = "INSERT OR IGNORE INTO $newTable ($targetColumns) VALUES ($placeholders)"
    db.query("SELECT $columns FROM $table ORDER BY $orderBy").use { rows ->
        while (rows.moveToNext()) {
            val name = rows.getString(1)
            val album = rows.getString(2)
            val artist = rows.getString(3)
            val url = rows.getString(5)
            val lyricsUrl = rows.getString(6)
            val values = arrayOf<Any?>(
                stableTrackId(album, name, artist, url, lyricsUrl),
                name, album, artist, rows.getString(4), url, lyricsUrl,
                if (rows.isNull(7)) null else rows.getInt(7),
                rows.position
            )
            db.execSQL(insert, if (keepLegacyId) values + rows.getInt(0) else values)
        }
    }

    db.execSQL("DROP TABLE $table")
    db.execSQL("ALTER TABLE $newTable RENAME TO $table")
}
