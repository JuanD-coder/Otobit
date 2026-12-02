package com.juandev.otobit.data.local.db

import kotlinx.serialization.Serializable
import androidx.room.Dao
import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Upsert
import com.juandev.otobit.domain.model.MetadataField
import com.juandev.otobit.domain.model.MetadataOverlay
import kotlinx.coroutines.flow.Flow

/**
 * User/automatic overrides per song; [songId] is the MediaStore id. No foreign key to songs: the songs table
 * is re-synced, and overrides must survive a song that briefly disappears (same rule as favorites and playlists).
 */
@Serializable
@Entity(tableName = "song_metadata_overlay")
data class SongMetadataEntity(
    @PrimaryKey val songId: Long,
    val title: String?,
    val artist: String?,
    val album: String?,
    val albumArtist: String?,
    val year: Int?,
    val trackNumber: Int?,
    val discNumber: Int?,
    val genre: String?,
    val coverPath: String?,
    val mbRecordingId: String?,
    val mbReleaseId: String?,
    val mbArtistId: String?,
    val source: String,
    /** Comma-separated [MetadataField] names edited by hand. */
    val lockedFields: String,
    val updatedAt: Long,
    val language: String? = null,
)

@Dao
interface SongMetadataDao {
    @Query("SELECT * FROM song_metadata_overlay")
    fun observeAll(): Flow<List<SongMetadataEntity>>

    @Query("SELECT * FROM song_metadata_overlay WHERE songId = :songId")
    fun observe(songId: Long): Flow<SongMetadataEntity?>

    @Query("SELECT * FROM song_metadata_overlay WHERE songId = :songId")
    suspend fun get(songId: Long): SongMetadataEntity?

    @Upsert
    suspend fun upsert(overlay: SongMetadataEntity)

    @Query("DELETE FROM song_metadata_overlay WHERE songId = :songId")
    suspend fun delete(songId: Long)

    @Query("UPDATE song_metadata_overlay SET lockedFields = :lockedFields WHERE songId = :songId")
    suspend fun setLocked(songId: Long, lockedFields: String)
}

fun MetadataOverlay.toEntity() = SongMetadataEntity(
    songId, title, artist, album, albumArtist, year, trackNumber, discNumber, genre, coverPath,
    mbRecordingId, mbReleaseId, mbArtistId, source, lockedFields.joinToString(",") { it.name }, updatedAt, language,
)

fun SongMetadataEntity.toOverlay() = MetadataOverlay(
    songId, title, artist, album, albumArtist, year, trackNumber, discNumber, genre, coverPath,
    mbRecordingId, mbReleaseId, mbArtistId, source,
    lockedFields.split(',').mapNotNull { name -> MetadataField.entries.find { it.name == name } }.toSet(),
    updatedAt, language,
)
