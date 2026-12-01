package com.juandev.otobit.data.repository

import android.content.ContextWrapper
import com.juandev.otobit.data.local.db.SongMetadataDao
import com.juandev.otobit.data.local.db.SongMetadataEntity
import com.juandev.otobit.domain.model.MetadataField
import com.juandev.otobit.domain.model.MetadataOverlay
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** A DAO that yields between reading and writing, so two unguarded read-merge-write saves interleave. */
private class InterleavingDao : SongMetadataDao {
    val rows = mutableMapOf<Long, SongMetadataEntity>()
    override fun observeAll(): Flow<List<SongMetadataEntity>> = emptyFlow()
    override fun observe(songId: Long): Flow<SongMetadataEntity?> = emptyFlow()
    override suspend fun get(songId: Long): SongMetadataEntity? = rows[songId].also { yield() }
    override suspend fun upsert(overlay: SongMetadataEntity) {
        yield()
        rows[overlay.songId] = overlay
    }
    override suspend fun delete(songId: Long) {
        rows.remove(songId)
    }
    override suspend fun setLocked(songId: Long, lockedFields: String) {
        rows[songId]?.let { rows[songId] = it.copy(lockedFields = lockedFields) }
    }
}

class MetadataSaveRaceTest {

    @Test
    fun concurrentManualSaveAndAutomaticApply_keepBothChanges() = runTest {
        val dao = InterleavingDao()
        val repository = MetadataRepositoryImpl(dao, ContextWrapper(null))

        listOf(
            async { repository.save(MetadataOverlay(songId = 1, title = "Hand typed"), manual = true) },
            async { repository.save(MetadataOverlay(songId = 1, album = "Matched album", year = 2011), manual = false) },
        ).awaitAll()

        val saved = dao.rows.getValue(1)
        assertEquals("Hand typed", saved.title)
        assertEquals("Matched album", saved.album)
        assertEquals(2011, saved.year)
        assertTrue(MetadataField.TITLE.name in saved.lockedFields)
    }
}
