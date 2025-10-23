package com.juandev.otobit.data.repository

import com.juandev.otobit.data.local.ContentResolverHelper
import com.juandev.otobit.domain.model.SongData
import com.juandev.otobit.domain.repository.SongRepository
import jakarta.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class SongRepositoryImpl @Inject constructor(
    private val contentResolverHelper: ContentResolverHelper
): SongRepository {

    override suspend fun getAllSongs(): List<SongData> = withContext(Dispatchers.IO) {
        contentResolverHelper.getAudioData()
    }

    override suspend fun getSongDataById(songId: Long): SongData? = withContext(Dispatchers.IO) {
        contentResolverHelper.getAudioDataById(songId)
    }

}