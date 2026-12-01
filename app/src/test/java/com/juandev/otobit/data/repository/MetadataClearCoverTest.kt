package com.juandev.otobit.data.repository

import android.content.ContextWrapper
import com.juandev.otobit.data.local.db.SongMetadataDao
import com.juandev.otobit.data.local.db.SongMetadataEntity
import com.juandev.otobit.domain.model.MetadataField
import com.juandev.otobit.domain.model.MetadataOverlay
import com.juandev.otobit.data.local.db.toEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

private class MapDao : SongMetadataDao {
    val rows = mutableMapOf<Long, SongMetadataEntity>()
    override fun observeAll(): Flow<List<SongMetadataEntity>> = emptyFlow()
    override fun observe(songId: Long): Flow<SongMetadataEntity?> = emptyFlow()
    override suspend fun get(songId: Long) = rows[songId]
    override suspend fun upsert(overlay: SongMetadataEntity) { rows[overlay.songId] = overlay }
    override suspend fun delete(songId: Long) { rows.remove(songId) }
    override suspend fun setLocked(songId: Long, lockedFields: String) {}
}

class MetadataClearCoverTest {
    @get:Rule val tmp = TemporaryFolder()

    private fun repo(dao: MapDao) = MetadataRepositoryImpl(dao, object : ContextWrapper(null) {
        override fun getFilesDir(): File = tmp.root
    })

    @Test fun clearCover_nullsTheCover_unlocksIt_deletesItsFiles_andTouchesNothingElse() = runTest {
        val covers = File(tmp.root, "covers").apply { mkdirs() }
        val mine = File(covers, "7-123.jpg").apply { writeText("x") }
        val other = File(covers, "8-5.jpg").apply { writeText("y") }
        val dao = MapDao()
        dao.rows[7] = MetadataOverlay(
            7, title = "Mine", year = 2001, coverPath = mine.absolutePath,
            lockedFields = setOf(MetadataField.TITLE, MetadataField.COVER), source = "musicbrainz", mbReleaseId = "rel",
        ).toEntity()

        repo(dao).clearCover(7)

        val row = dao.rows.getValue(7)
        assertNull(row.coverPath)
        assertEquals("Mine", row.title); assertEquals(2001, row.year); assertEquals("rel", row.mbReleaseId); assertEquals("musicbrainz", row.source)
        assertEquals(setOf(MetadataField.TITLE.name), row.lockedFields.split(',').filter { it.isNotEmpty() }.toSet())
        assertFalse(mine.exists())
        assertTrue(other.exists())
    }

    @Test fun clearCover_withoutAnOverlay_createsNothing() = runTest {
        val dao = MapDao()
        repo(dao).clearCover(9)
        assertTrue(dao.rows.isEmpty())
    }
}
