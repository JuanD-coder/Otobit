package com.juandev.otobit.data.repository

import android.content.Context
import com.juandev.otobit.data.files.copyToFileAtomically
import com.juandev.otobit.data.local.db.SongMetadataDao
import com.juandev.otobit.data.local.db.toEntity
import com.juandev.otobit.data.local.db.toOverlay
import com.juandev.otobit.domain.model.MetadataOverlay
import com.juandev.otobit.domain.model.merged
import com.juandev.otobit.domain.repository.MetadataRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject

class MetadataRepositoryImpl @Inject constructor(
    private val dao: SongMetadataDao,
    @ApplicationContext private val context: Context,
) : MetadataRepository {

    private fun coverFile(songId: Long) = File(File(context.filesDir, "covers"), "$songId.jpg")

    override fun observeOverlay(songId: Long): Flow<MetadataOverlay?> = dao.observe(songId).map { it?.toOverlay() }

    override suspend fun save(patch: MetadataOverlay, manual: Boolean) {
        val merged = dao.get(patch.songId)?.toOverlay().merged(patch, manual, System.currentTimeMillis())
        dao.upsert(merged.toEntity())
    }

    override suspend fun reset(songId: Long) {
        dao.delete(songId)
        withContext(Dispatchers.IO) { coverFile(songId).delete() }
    }

    override suspend fun setCoverFromFile(songId: Long, image: File) {
        val target = coverFile(songId)
        withContext(Dispatchers.IO) { image.inputStream().copyToFileAtomically(target) }
        save(MetadataOverlay(songId, coverPath = target.absolutePath), manual = true)
    }
}
