package com.juandev.otobit.data.repository

import com.juandev.otobit.data.local.db.FavoriteEntity
import com.juandev.otobit.data.local.db.ListeningDao
import com.juandev.otobit.data.local.db.PlayEventEntity
import com.juandev.otobit.data.local.db.SongEntity
import com.juandev.otobit.data.local.db.SongMetadataDao
import com.juandev.otobit.domain.model.SongData
import com.juandev.otobit.domain.repository.ListeningRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject

class ListeningRepositoryImpl @Inject constructor(
    private val dao: ListeningDao,
    private val metadataDao: SongMetadataDao,
) : ListeningRepository {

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

    private fun Flow<List<SongEntity>>.toSongs(): Flow<List<SongData>> = withOverlays(metadataDao)
}
