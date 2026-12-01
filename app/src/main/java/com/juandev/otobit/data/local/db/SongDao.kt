package com.juandev.otobit.data.local.db

import androidx.core.net.toUri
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
)

@Dao
abstract class SongDao {

    @Query("SELECT * FROM songs ORDER BY title COLLATE NOCASE")
    abstract fun observeAll(): Flow<List<SongEntity>>

    @Query("SELECT * FROM songs WHERE id = :id")
    abstract suspend fun getById(id: Long): SongEntity?

    /** Makes the table match [songs]: inserts new rows, updates changed ones, deletes the rest. */
    @Transaction
    open suspend fun sync(songs: List<SongEntity>) {
        upsertAll(songs)
        val keep = songs.mapTo(HashSet()) { it.id }
        // SQLite on API 30 allows 999 bound variables per statement.
        getAllIds().filterNot(keep::contains).chunked(MAX_BOUND_ARGS).forEach { deleteByIds(it) }
    }

    @Upsert
    protected abstract suspend fun upsertAll(songs: List<SongEntity>)

    @Query("SELECT id FROM songs")
    protected abstract suspend fun getAllIds(): List<Long>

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
    uri = uri.toString(),
    artworkUri = artworkImgUri?.toString(),
)

fun SongEntity.toSongData() = SongData(
    id = id,
    title = title,
    artist = artist,
    displayName = displayName,
    data = data,
    duration = durationMs,
    uri = uri.toUri(),
    artworkImgUri = artworkUri?.toUri(),
)
