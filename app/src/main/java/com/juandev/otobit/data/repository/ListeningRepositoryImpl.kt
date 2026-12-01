package com.juandev.otobit.data.repository

import com.juandev.otobit.data.local.db.FavoriteEntity
import com.juandev.otobit.data.local.db.ListeningDao
import com.juandev.otobit.data.local.db.PlayEventEntity
import com.juandev.otobit.data.local.db.SongEntity
import com.juandev.otobit.data.local.db.SongMetadataDao
import com.juandev.otobit.data.local.db.toSongData
import com.juandev.otobit.domain.model.MonthlyPlay
import com.juandev.otobit.domain.model.RankedSong
import com.juandev.otobit.domain.model.SongData
import com.juandev.otobit.domain.model.monthBounds
import com.juandev.otobit.domain.model.rankMonth
import com.juandev.otobit.domain.model.withOverlay
import com.juandev.otobit.domain.repository.ListeningRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import java.time.YearMonth
import java.time.ZoneId
import javax.inject.Inject

class ListeningRepositoryImpl(
    private val dao: ListeningDao,
    private val metadataDao: SongMetadataDao,
    private val zone: () -> ZoneId,
) : ListeningRepository {

    @Inject
    constructor(dao: ListeningDao, metadataDao: SongMetadataDao) : this(dao, metadataDao, { ZoneId.systemDefault() })

    override fun observeFavoriteIds(): Flow<Set<Long>> = dao.observeFavoriteIds().map { it.toSet() }

    override fun observeFavorites() = dao.observeFavorites().toSongs()

    override suspend fun toggleFavorite(songId: Long) = dao.toggleFavorite(songId, System.currentTimeMillis())

    override suspend fun addFavorite(songId: Long) = dao.addFavorite(FavoriteEntity(songId, System.currentTimeMillis()))

    override suspend fun removeFavorite(songId: Long) = dao.removeFavorite(songId)

    override suspend fun recordPlay(songId: Long) =
        dao.insertPlayEvent(PlayEventEntity(songId = songId, playedAt = System.currentTimeMillis()))

    override fun observeRecentlyPlayed(limit: Int) = dao.observeRecentlyPlayed(limit).toSongs()

    override fun observeMostPlayed(limit: Int) = dao.observeMostPlayed(limit).toSongs()

    override fun observeForgotten(limit: Int) = dao.observeForgotten(System.currentTimeMillis(), limit).toSongs()

    override fun observeRecentlyAdded(limit: Int) = dao.observeRecentlyAdded(limit).toSongs()

    override fun observeMonthlyTop(month: YearMonth): Flow<List<RankedSong>> =
        combine(monthPlays(month), monthPlays(month.minusMonths(1)), ::rankMonth)

    private fun monthPlays(month: YearMonth): Flow<List<MonthlyPlay>> {
        val (start, end) = monthBounds(month, zone())
        return combine(dao.observePlaysBetween(start, end), metadataDao.observeAll().byId()) { rows, overlays ->
            rows.map { MonthlyPlay(it.song.toSongData().withOverlay(overlays[it.song.id]), it.plays) }
        }
    }

    private fun Flow<List<SongEntity>>.toSongs(): Flow<List<SongData>> = withOverlays(metadataDao)
}
