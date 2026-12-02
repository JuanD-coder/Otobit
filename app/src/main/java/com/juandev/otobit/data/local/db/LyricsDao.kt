package com.juandev.otobit.data.local.db

import kotlinx.serialization.Serializable
import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Upsert

/** Lyrics cached per song; [notFound] remembers misses so the provider is not asked on every play. */
@Serializable
@Entity(tableName = "lyrics")
data class LyricsEntity(
    @PrimaryKey val songId: Long,
    val syncedLrc: String?,
    val plain: String?,
    val source: String,
    @ColumnInfo(defaultValue = "0") val offsetMs: Long = 0L,
    val notFound: Boolean,
    val fetchedAt: Long,
)

@Dao
interface LyricsDao {
    @Query("SELECT * FROM lyrics WHERE songId = :songId")
    suspend fun get(songId: Long): LyricsEntity?

    @Upsert
    suspend fun upsert(lyrics: LyricsEntity)

    @Query("UPDATE lyrics SET offsetMs = :offsetMs WHERE songId = :songId")
    suspend fun setOffset(songId: Long, offsetMs: Long)
}
