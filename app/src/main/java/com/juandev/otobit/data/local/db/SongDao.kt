package com.juandev.otobit.data.local.db

import com.juandev.otobit.domain.model.LibraryChange
import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import com.juandev.otobit.domain.model.SongData
import kotlinx.coroutines.flow.Flow

/** Local cache of the MediaStore audio library; [id] is the MediaStore id. */
@Entity(tableName = "songs")
data class SongEntity(
    @PrimaryKey val id: Long,
    val title: String,
    val artist: String,
    val displayName: String,
    val data: String,
    val durationMs: Int,
    val uri: String,
    val artworkUri: String?,
    @ColumnInfo(defaultValue = "") val album: String = "",
    @ColumnInfo(defaultValue = "0") val albumId: Long = 0L,
    /** MediaStore DATE_ADDED, epoch seconds; 0 when unknown. */
    @ColumnInfo(defaultValue = "0") val dateAddedSec: Long = 0L,
    val year: Int? = null,
    val trackNumber: Int? = null,
)

/** One row per artist of the stored library. */
data class ArtistRow(val name: String, val songCount: Int, val artworkUri: String?)

/** One row per album of the stored library. */
data class AlbumRow(val albumId: Long, val title: String, val artist: String, val songCount: Int, val artworkUri: String?)

@Dao
abstract class SongDao {

    @Query("SELECT * FROM songs ORDER BY title COLLATE NOCASE")
    abstract fun observeAll(): Flow<List<SongEntity>>

    @Query("SELECT * FROM songs WHERE id = :id")
    abstract suspend fun getById(id: Long): SongEntity?

    @Query("SELECT artist AS name, COUNT(*) AS songCount, MIN(artworkUri) AS artworkUri FROM songs GROUP BY artist ORDER BY artist COLLATE NOCASE")
    abstract fun observeArtists(): Flow<List<ArtistRow>>

    @Query("SELECT albumId, MIN(album) AS title, MIN(artist) AS artist, COUNT(*) AS songCount, MIN(artworkUri) AS artworkUri FROM songs GROUP BY albumId ORDER BY title COLLATE NOCASE")
    abstract fun observeAlbums(): Flow<List<AlbumRow>>

    /** Songs whose shown artist (the override, else the file's) is [artist]. */
    @Query(
        """
        SELECT s.* FROM songs s LEFT JOIN song_metadata_overlay o ON o.songId = s.id
        WHERE COALESCE(o.artist, s.artist) = :artist ORDER BY s.album COLLATE NOCASE, s.title COLLATE NOCASE
        """
    )
    abstract fun observeByArtist(artist: String): Flow<List<SongEntity>>

    @Query("SELECT * FROM songs WHERE albumId = :albumId ORDER BY title COLLATE NOCASE")
    abstract fun observeByAlbum(albumId: Long): Flow<List<SongEntity>>

    /** Makes the table match [songs]. Rows that are the same are left alone: a write makes every screen read the library again. */
    @Transaction
    open suspend fun sync(songs: List<SongEntity>): LibraryChange {
        val stored = getAll().associateBy { it.id }
        val wanted = songs.associateBy { it.id }
        val changed = wanted.values.filter { stored[it.id] != it }
        if (changed.isNotEmpty()) upsertAll(changed)
        val gone = stored.keys.filterNot(wanted::containsKey)
        // SQLite on API 30 allows 999 bound variables per statement.
        gone.chunked(MAX_BOUND_ARGS).forEach { deleteByIds(it) }
        return LibraryChange(wanted.size, added = changed.count { it.id !in stored }, removed = gone.size)
    }

    @Upsert
    protected abstract suspend fun upsertAll(songs: List<SongEntity>)

    @Query("SELECT * FROM songs")
    protected abstract suspend fun getAll(): List<SongEntity>

    @Query("DELETE FROM songs WHERE id IN (:ids)")
    protected abstract suspend fun deleteByIds(ids: List<Long>)

    private companion object {
        const val MAX_BOUND_ARGS = 900
    }
}

fun SongData.toEntity() = SongEntity(
    id = id,
    title = title,
    artist = artist,
    displayName = displayName,
    data = data,
    durationMs = duration,
    uri = uri,
    artworkUri = artworkImgUri,
    album = album,
    albumId = albumId,
    dateAddedSec = dateAddedSec,
    year = year,
    trackNumber = trackNumber,
)

fun SongEntity.toSongData() = SongData(
    id = id,
    title = title,
    artist = artist,
    displayName = displayName,
    data = data,
    duration = durationMs,
    uri = uri,
    artworkImgUri = artworkUri,
    album = album,
    albumId = albumId,
    dateAddedSec = dateAddedSec,
    year = year,
    trackNumber = trackNumber,
)
