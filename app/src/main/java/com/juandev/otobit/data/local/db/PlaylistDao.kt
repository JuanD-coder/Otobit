package com.juandev.otobit.data.local.db

import kotlinx.serialization.Serializable
import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Serializable
@Entity(tableName = "playlists")
data class PlaylistEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val createdAt: Long,
    val coverUri: String? = null,
    val coverPattern: Int? = null,
)

/**
 * Songs of a playlist, in [position] order. No foreign key to `songs` on purpose: a file that is
 * missing for a while (e.g. an unmounted SD card) drops out of the cache, and a cascade would remove
 * it from every playlist for good. Reads join with `songs`, so missing files are hidden and come back.
 */
@Serializable
@Entity(tableName = "playlist_songs", primaryKeys = ["playlistId", "songId"])
data class PlaylistSongEntity(
    val playlistId: Long,
    val songId: Long,
    val position: Int,
)

data class PlaylistRow(
    val id: Long,
    val name: String,
    val songCount: Int,
    val coverUri: String? = null,
    val coverPattern: Int? = null,
)

data class PlaylistArtworkRow(val playlistId: Long, val artworkUri: String?)

@Dao
abstract class PlaylistDao {

    @Query(
        """
        SELECT p.id, p.name, COUNT(s.id) AS songCount, p.coverUri, p.coverPattern FROM playlists p
        LEFT JOIN playlist_songs ps ON ps.playlistId = p.id
        LEFT JOIN songs s ON s.id = ps.songId
        GROUP BY p.id ORDER BY p.name COLLATE NOCASE
        """
    )
    abstract fun observePlaylists(): Flow<List<PlaylistRow>>

    /** Artwork of every visible playlist song, in playlist order; the repository keeps the first distinct four. */
    @Query(
        """
        SELECT ps.playlistId, s.artworkUri FROM playlist_songs ps JOIN songs s ON s.id = ps.songId
        WHERE s.artworkUri IS NOT NULL ORDER BY ps.playlistId, ps.position
        """
    )
    abstract fun observeArtworks(): Flow<List<PlaylistArtworkRow>>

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

    @Query("UPDATE playlists SET name = :name WHERE id = :playlistId")
    abstract suspend fun rename(playlistId: Long, name: String)

    @Query("UPDATE playlists SET coverUri = :coverUri, coverPattern = :coverPattern WHERE id = :playlistId")
    abstract suspend fun setCover(playlistId: Long, coverUri: String?, coverPattern: Int?)

    /** Puts [songIds] in this order; songs left out (hidden because their file is missing) keep their place in the list. */
    @Transaction
    open suspend fun reorder(playlistId: Long, songIds: List<Long>) {
        val stored = songIdsInOrder(playlistId)
        val moved = songIds.filter(stored.toSet()::contains)
        val movedIds = moved.toSet()
        val next = moved.iterator()
        stored.forEachIndexed { index, id -> setPosition(playlistId, if (id in movedIds) next.next() else id, index) }
    }

    @Query("SELECT songId FROM playlist_songs WHERE playlistId = :playlistId ORDER BY position")
    protected abstract suspend fun songIdsInOrder(playlistId: Long): List<Long>

    @Query("UPDATE playlist_songs SET position = :position WHERE playlistId = :playlistId AND songId = :songId")
    protected abstract suspend fun setPosition(playlistId: Long, songId: Long, position: Int)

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
