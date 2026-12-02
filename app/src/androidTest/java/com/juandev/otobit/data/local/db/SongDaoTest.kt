package com.juandev.otobit.data.local.db

import com.juandev.otobit.domain.model.LibraryChange
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SongDaoTest {

    private lateinit var db: OtobitDatabase
    private lateinit var dao: SongDao

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            OtobitDatabase::class.java
        ).build()
        dao = db.songDao()
    }

    @After
    fun tearDown() = db.close()

    @Test
    fun sync_insertsUpdatesAndDeletes_andObserveAllSortsByTitleIgnoringCase() = runBlocking {
        dao.sync(listOf(song(1, "beta"), song(2, "Alpha"), song(3, "gamma")))

        dao.sync(listOf(song(1, "Beta (remaster)"), song(2, "Alpha"), song(4, "delta")))

        val titles = dao.observeAll().first().map { it.id to it.title }
        assertEquals(listOf(2L to "Alpha", 1L to "Beta (remaster)", 4L to "delta"), titles)
        assertNull(dao.getById(3))
    }

    @Test
    fun sync_deletesMoreRowsThanSqliteBoundArgumentLimit() = runBlocking {
        dao.sync((1L..40_000L).map { song(it, "song $it") })

        dao.sync(listOf(song(7, "kept")))

        assertEquals(listOf(7L), dao.observeAll().first().map { it.id })
    }

    @Test
    fun sync_tellsWhatChanged_andWritesNothingWhenNothingDid() = runBlocking {
        assertEquals(LibraryChange(total = 2, added = 2), dao.sync(listOf(song(1, "a"), song(2, "b"))))
        val before = writes()
        assertEquals(LibraryChange(total = 2), dao.sync(listOf(song(2, "b"), song(1, "a"))))
        assertEquals(before, writes())
        assertEquals(LibraryChange(total = 2, added = 1, removed = 1), dao.sync(listOf(song(1, "edited"), song(3, "c"))))
        assertEquals(before + 3, writes())
    }

    private fun writes(): Int = db.openHelper.writableDatabase.query("SELECT total_changes()").use { it.moveToFirst(); it.getInt(0) }

    private fun song(id: Long, title: String) = SongEntity(
        id = id,
        title = title,
        artist = "artist",
        displayName = "$title.mp3",
        data = "/sdcard/Music/$title.mp3",
        durationMs = 1_000,
        uri = "content://media/external/audio/media/$id",
        artworkUri = null,
    )
}
