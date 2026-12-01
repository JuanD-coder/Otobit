package com.juandev.otobit.data.local.db

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.juandev.otobit.domain.model.MetadataField
import com.juandev.otobit.domain.model.MetadataOverlay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SongMetadataDaoTest {

    private lateinit var db: OtobitDatabase
    private lateinit var dao: SongMetadataDao

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), OtobitDatabase::class.java).build()
        dao = db.songMetadataDao()
    }

    @After
    fun tearDown() = db.close()

    @Test
    fun upsert_thenObserveGetAndDelete() = runBlocking {
        dao.upsert(MetadataOverlay(1, title = "T", year = 2001, lockedFields = setOf(MetadataField.TITLE)).toEntity())
        dao.upsert(MetadataOverlay(1, title = "T2", year = 2001).toEntity())
        dao.upsert(MetadataOverlay(2, artist = "A").toEntity())

        assertEquals(listOf(1L, 2L), dao.observeAll().first().map { it.songId }.sorted())
        assertEquals("T2", dao.observe(1).first()?.title)
        assertEquals(2001, dao.get(1)?.year)
        assertNull(dao.get(1)?.album)

        dao.delete(1)
        assertNull(dao.get(1))
        assertNull(dao.observe(1).first())
        assertEquals(listOf(2L), dao.observeAll().first().map { it.songId })
    }

    @Test
    fun lockedFields_roundTrip_andSetLocked() = runBlocking {
        dao.upsert(MetadataOverlay(1, title = "T", lockedFields = setOf(MetadataField.TITLE, MetadataField.COVER)).toEntity())
        assertEquals(setOf(MetadataField.TITLE, MetadataField.COVER), dao.get(1)!!.toOverlay().lockedFields)

        dao.setLocked(1, MetadataField.YEAR.name)

        assertEquals(setOf(MetadataField.YEAR), dao.get(1)!!.toOverlay().lockedFields)
        dao.setLocked(1, "")
        assertEquals(emptySet<MetadataField>(), dao.get(1)!!.toOverlay().lockedFields)
    }
}
