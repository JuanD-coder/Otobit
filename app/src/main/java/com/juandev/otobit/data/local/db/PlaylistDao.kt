package com.juandev.otobit.data.local.db

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "playlists")
data class PlaylistEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val createdAt: Long,
)

/**
 * Songs of a playlist, in [position] order. No foreign key to `songs` on purpose: a file that is
 * missing for a while (e.g. an unmounted SD card) drops out of the cache, and a cascade would remove
 * it from every playlist for good. Reads join with `songs`, so missing files are hidden and come back.
 */
@Entity(tableName = "playlist_songs", primaryKeys = ["playlistId", "songId"])
data class PlaylistSongEntity(
    val playlistId: Long,
    val songId: Long,
    val position: Int,
)

data class PlaylistRow(val id: Long, val name: String, val songCount: Int)

@Dao
abstract class PlaylistDao {

    @Query(
        """
        SELECT p.id, p.name, COUNT(s.id) AS songCount FROM playlists p
        LEFT JOIN playlist_songs ps ON ps.playlistId = p.id
        LEFT JOIN songs s ON s.id = ps.songId
        GROUP BY p.id ORDER BY p.name COLLATE NOCASE
        """
    )
    abstract fun observePlaylists(): Flow<List<PlaylistRow>>

    @Query(
        """
        SELECT s.* FROM playlist_songs ps JOIN songs s ON s.id = ps.songId
        WHERE ps.playlistId = :playlistId ORDER BY ps.position
        """
    )
    abstract fun observeSongs(playlistId: Long): Flow<List<SongEntity>>

    @Insert
    abstract suspend fun insertPlaylist(playlist: PlaylistEntity): Long

    /** Appends [songId] at the end; adding a song that is already there changes nothing. */
    @Transaction
    open suspend fun addSong(playlistId: Long, songId: Long) {
        insertEntry(PlaylistSongEntity(playlistId, songId, (maxPosition(playlistId) ?: -1) + 1))
    }

    @Query("DELETE FROM playlist_songs WHERE playlistId = :playlistId AND songId = :songId")
    abstract suspend fun removeSong(playlistId: Long, songId: Long)

    @Transaction
    open suspend fun deletePlaylist(playlistId: Long) {
        deleteEntries(playlistId)
        deletePlaylistRow(playlistId)
    }

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    protected abstract suspend fun insertEntry(entry: PlaylistSongEntity)

    @Query("SELECT MAX(position) FROM playlist_songs WHERE playlistId = :playlistId")
    protected abstract suspend fun maxPosition(playlistId: Long): Int?

    @Query("DELETE FROM playlist_songs WHERE playlistId = :playlistId")
    protected abstract suspend fun deleteEntries(playlistId: Long)

    @Query("DELETE FROM playlists WHERE id = :playlistId")
    protected abstract suspend fun deletePlaylistRow(playlistId: Long)
}
