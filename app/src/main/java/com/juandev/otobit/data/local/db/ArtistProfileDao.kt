package com.juandev.otobit.data.local.db

import kotlinx.serialization.Serializable
import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

/** Artist image and profile links, keyed by `artistKey(name)`. Filled by the artist-profile slice. */
@Serializable
@Entity(tableName = "artist_profile")
data class ArtistProfileEntity(
    @PrimaryKey val artistKey: String,
    val imagePath: String?,
    val spotifyUrl: String?,
    val youtubeMusicUrl: String?,
    val mbArtistId: String?,
    val wikidataId: String?,
    val updatedAt: Long,
    /** The user chose the picture: a refresh never replaces it. */
    @ColumnInfo(defaultValue = "0") val picked: Boolean = false,
)

@Dao
interface ArtistProfileDao {
    @Query("SELECT * FROM artist_profile")
    fun observeAll(): Flow<List<ArtistProfileEntity>>

    @Query("SELECT * FROM artist_profile WHERE artistKey = :artistKey")
    fun observe(artistKey: String): Flow<ArtistProfileEntity?>

    @Upsert
    suspend fun upsert(profile: ArtistProfileEntity)
}
