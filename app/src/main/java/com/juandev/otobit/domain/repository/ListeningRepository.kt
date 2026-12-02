package com.juandev.otobit.domain.repository

import com.juandev.otobit.domain.model.ListeningLog
import com.juandev.otobit.domain.model.RankedSong
import com.juandev.otobit.domain.model.SongData
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate
import java.time.YearMonth

/** Favorites and listening history behind the personalized Home and the automatic playlists. */
interface ListeningRepository {
    fun observeFavoriteIds(): Flow<Set<Long>>
    /** Liked songs, newest like first. */
    fun observeFavorites(): Flow<List<SongData>>
    suspend fun toggleFavorite(songId: Long)
    suspend fun addFavorite(songId: Long)
    suspend fun removeFavorite(songId: Long)

    suspend fun recordPlay(songId: Long)
    /** Adds [ms] of real playing time of [songId] to today. */
    suspend fun addListening(songId: Long, ms: Long)
    /** Playing time per day, oldest first; only days with some. */
    fun observeListening(): Flow<Map<LocalDate, Long>>
    /** Everything heard since [from], or ever. */
    fun observeLog(from: LocalDate?): Flow<ListeningLog>
    fun observeRecentlyPlayed(limit: Int): Flow<List<SongData>>
    fun observeMostPlayed(limit: Int): Flow<List<SongData>>
    /** Played at least 3 times but not in the last 30 days. */
    fun observeForgotten(limit: Int): Flow<List<SongData>>
    fun observeRecentlyAdded(limit: Int): Flow<List<SongData>>

    /** The month's most played songs (up to 50) with plays and movement against the previous month. */
    fun observeMonthlyTop(month: YearMonth): Flow<List<RankedSong>>
}
