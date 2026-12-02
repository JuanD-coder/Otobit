package com.juandev.otobit.data.repository

import com.juandev.otobit.domain.model.Play
import com.juandev.otobit.domain.model.Listened
import com.juandev.otobit.domain.model.ListeningLog
import com.juandev.otobit.data.local.db.FavoriteEntity
import com.juandev.otobit.data.local.db.ListeningDao
import com.juandev.otobit.data.local.db.PlayEventEntity
import com.juandev.otobit.data.local.db.SongEntity
import com.juandev.otobit.data.local.db.SongMetadataDao
import com.juandev.otobit.data.local.db.SongPlays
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
import java.time.LocalDate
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

    override suspend fun addListening(songId: Long, ms: Long) = dao.addListening(LocalDate.now(zone()).toEpochDay(), songId, ms)

    override fun observeListening(): Flow<Map<LocalDate, Long>> =
        dao.observeListening().map { days -> days.associate { LocalDate.ofEpochDay(it.day) to it.ms } }

    override fun observeLog(from: LocalDate?): Flow<ListeningLog> = combine(
        dao.observeListeningSince(from?.toEpochDay() ?: Long.MIN_VALUE),
        dao.observePlaysSince(from?.atStartOfDay(zone())?.toInstant()?.toEpochMilli() ?: Long.MIN_VALUE),
    ) { listened, plays ->
        ListeningLog(listened.map { Listened(LocalDate.ofEpochDay(it.day), it.songId, it.ms) }, plays.map { Play(it.songId, it.playedAt) })
    }

    override fun observeRecentlyPlayed(limit: Int) = dao.observeRecentlyPlayed(limit).toSongs()

    override fun observeMostPlayed(limit: Int) = dao.observeMostPlayed(limit).toSongs()

    override fun observeForgotten(limit: Int) = dao.observeForgotten(System.currentTimeMillis(), limit).toSongs()

    override fun observeRecentlyAdded(limit: Int) = dao.observeRecentlyAdded(limit).toSongs()

    override fun observeMonthlyTop(month: YearMonth): Flow<List<RankedSong>> =
        combine(playsIn(month), playsIn(month.minusMonths(1)), metadataDao.observeAll().byId()) { current, previous, overlays ->
            fun List<SongPlays>.shown() = map { MonthlyPlay(it.song.toSongData().withOverlay(overlays[it.song.id]), it.plays) }
            rankMonth(current.shown(), previous.shown())
        }

    private fun playsIn(month: YearMonth): Flow<List<SongPlays>> {
        val (start, end) = monthBounds(month, zone())
        return dao.observePlaysBetween(start, end)
    }

    private fun Flow<List<SongEntity>>.toSongs(): Flow<List<SongData>> = withOverlays(metadataDao)
}
