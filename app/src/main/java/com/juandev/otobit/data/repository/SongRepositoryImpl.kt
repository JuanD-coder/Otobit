package com.juandev.otobit.data.repository

import com.juandev.otobit.data.local.ContentResolverHelper
import com.juandev.otobit.data.local.db.SongDao
import com.juandev.otobit.data.local.db.toEntity
import com.juandev.otobit.data.local.db.toSongData
import com.juandev.otobit.domain.model.SongData
import com.juandev.otobit.domain.repository.SongRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import javax.inject.Inject

class SongRepositoryImpl @Inject constructor(
    private val contentResolverHelper: ContentResolverHelper,
    private val songDao: SongDao,
) : SongRepository {

    override fun observeSongs(): Flow<List<SongData>> =
        songDao.observeAll().map { songs -> songs.map { it.toSongData() } }

    override suspend fun refreshLibrary() = withContext(Dispatchers.IO) {
        songDao.sync(contentResolverHelper.getAudioData().map { it.toEntity() })
    }

    override suspend fun getSongDataById(songId: Long): SongData? =
        songDao.getById(songId)?.toSongData()

}
