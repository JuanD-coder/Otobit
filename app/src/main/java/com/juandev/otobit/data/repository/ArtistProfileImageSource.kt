package com.juandev.otobit.data.repository

import com.juandev.otobit.data.local.db.ArtistProfileDao
import com.juandev.otobit.domain.model.artistKey
import com.juandev.otobit.domain.repository.ArtistImageSource
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject

class ArtistProfileImageSource @Inject constructor(private val dao: ArtistProfileDao) : ArtistImageSource {
    override fun observeImage(artistName: String): Flow<String?> = dao.observe(artistKey(artistName)).map { it?.imagePath }

    override fun observeImages(): Flow<Map<String, String>> =
        dao.observeAll().map { rows -> rows.mapNotNull { r -> r.imagePath?.let { r.artistKey to it } }.toMap() }
}
