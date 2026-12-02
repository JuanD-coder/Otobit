package com.juandev.otobit.data.local.db

import kotlinx.serialization.Serializable
import androidx.room.Dao
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

/**
 * A liked song. Like playlists, no foreign key to `songs` on purpose: a file that is missing for a
 * while must not erase the like. Reads join with `songs`, so missing files are hidden and come back.
 */
@Serializable
@Entity(tableName = "favorites")
data class FavoriteEntity(
    @PrimaryKey val songId: Long,
    val addedAt: Long,
)

/** One counted play (see `playThresholdMs`). Same no-foreign-key rule as [FavoriteEntity]. */
@Serializable
@Entity(
    tableName = "play_events",
    indices = [Index("songId"), Index("playedAt")],
)
data class PlayEventEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val songId: Long,
    val playedAt: Long,
)

/** Time really spent playing [songId] on [day] (epoch day, local date). Same no-foreign-key rule as [FavoriteEntity]. */
@Serializable
@Entity(tableName = "listening_time", primaryKeys = ["day", "songId"])
data class ListeningTimeEntity(val day: Long, val songId: Long, val ms: Long)

data class DayMs(val day: Long, val ms: Long)

/** A song and its play count inside a time range. */
data class SongPlays(@Embedded val song: SongEntity, val plays: Int)

@Dao
abstract class ListeningDao {

    @Query("SELECT songId FROM favorites")
    abstract fun observeFavoriteIds(): Flow<List<Long>>

    @Query("SELECT s.* FROM favorites f JOIN songs s ON s.id = f.songId ORDER BY f.addedAt DESC, s.id DESC")
    abstract fun observeFavorites(): Flow<List<SongEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun addFavorite(favorite: FavoriteEntity)

    @Query("DELETE FROM favorites WHERE songId = :songId")
    abstract suspend fun removeFavorite(songId: Long)

    @Query("SELECT COUNT(*) FROM favorites WHERE songId = :songId")
    protected abstract suspend fun favoriteCount(songId: Long): Int

    /** Likes [songId], or removes the like when it is already there. */
    @Transaction
    open suspend fun toggleFavorite(songId: Long, now: Long) {
        if (favoriteCount(songId) > 0) removeFavorite(songId) else addFavorite(FavoriteEntity(songId, now))
    }

    @Insert
    abstract suspend fun insertPlayEvent(event: PlayEventEntity)

    @Query("INSERT INTO listening_time (day, songId, ms) VALUES (:day, :songId, :ms) ON CONFLICT(day, songId) DO UPDATE SET ms = ms + excluded.ms")
    abstract suspend fun addListening(day: Long, songId: Long, ms: Long)

    @Query("SELECT day, SUM(ms) AS ms FROM listening_time GROUP BY day ORDER BY day")
    abstract fun observeListening(): Flow<List<DayMs>>

    @Query("SELECT * FROM listening_time WHERE day >= :from")
    abstract fun observeListeningSince(from: Long): Flow<List<ListeningTimeEntity>>

    @Query("SELECT * FROM play_events WHERE playedAt >= :from")
    abstract fun observePlaysSince(from: Long): Flow<List<PlayEventEntity>>

    /** Each song once, by its last play, newest first. */
    @Query(
        """
        SELECT s.* FROM songs s
        JOIN (SELECT songId, MAX(playedAt) AS lastAt FROM play_events GROUP BY songId) e ON e.songId = s.id
        ORDER BY e.lastAt DESC, s.id DESC LIMIT :limit
        """
    )
    abstract fun observeRecentlyPlayed(limit: Int): Flow<List<SongEntity>>

    @Query(
        """
        SELECT s.* FROM songs s
        JOIN (SELECT songId, COUNT(*) AS plays, MAX(playedAt) AS lastAt FROM play_events GROUP BY songId) e ON e.songId = s.id
        ORDER BY e.plays DESC, e.lastAt DESC, s.id DESC LIMIT :limit
        """
    )
    abstract fun observeMostPlayed(limit: Int): Flow<List<SongEntity>>

    /** Played at least 3 times overall but not in the 30 days before [now] (epoch ms); most played first. */
    @Query(
        """
        SELECT s.* FROM songs s
        JOIN (SELECT songId, COUNT(*) AS plays, MAX(playedAt) AS lastAt FROM play_events GROUP BY songId) e ON e.songId = s.id
        WHERE e.plays >= 3 AND e.lastAt < :now - 2592000000
        ORDER BY e.plays DESC, e.lastAt ASC, s.id DESC LIMIT :limit
        """
    )
    abstract fun observeForgotten(now: Long, limit: Int): Flow<List<SongEntity>>

    @Query("SELECT * FROM songs ORDER BY dateAddedSec DESC, id DESC LIMIT :limit")
    abstract fun observeRecentlyAdded(limit: Int): Flow<List<SongEntity>>

    /** Plays in [start, end) (epoch ms) per song, most played first, ties by latest play; at most 50. */
    @Query(
        """
        SELECT s.*, e.plays AS plays FROM songs s
        JOIN (SELECT songId, COUNT(*) AS plays, MAX(playedAt) AS lastAt FROM play_events WHERE playedAt >= :start AND playedAt < :end GROUP BY songId) e ON e.songId = s.id
        ORDER BY e.plays DESC, e.lastAt DESC, s.id DESC LIMIT 50
        """
    )
    abstract fun observePlaysBetween(start: Long, end: Long): Flow<List<SongPlays>>
}
