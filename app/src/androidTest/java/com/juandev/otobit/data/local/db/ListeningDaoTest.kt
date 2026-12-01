package com.juandev.otobit.data.local.db

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ListeningDaoTest {

    private lateinit var db: OtobitDatabase
    private lateinit var songs: SongDao
    private lateinit var dao: ListeningDao

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), OtobitDatabase::class.java).build()
        songs = db.songDao()
        dao = db.listeningDao()
    }

    @After
    fun tearDown() = db.close()

    @Test
    fun toggleFavorite_addsThenRemoves_andListsNewestFirst() = runBlocking {
        songs.sync(listOf(song(1), song(2), song(3)))

        dao.addFavorite(FavoriteEntity(1, addedAt = 100))
        dao.addFavorite(FavoriteEntity(2, addedAt = 200))
        assertEquals(setOf(1L, 2L), dao.observeFavoriteIds().first().toSet())
        assertEquals(listOf(2L, 1L), dao.observeFavorites().first().map { it.id })

        dao.toggleFavorite(1, now = 300) // was favorite: removed
        dao.toggleFavorite(3, now = 400) // was not: added, newest
        assertEquals(listOf(3L, 2L), dao.observeFavorites().first().map { it.id })

        dao.removeFavorite(2)
        assertEquals(listOf(3L), dao.observeFavoriteIds().first())
    }

    @Test
    fun recentlyPlayed_isDistinctByLastPlay_newestFirst_andLimited() = runBlocking {
        songs.sync(listOf(song(1), song(2), song(3)))
        play(1, 10); play(2, 20); play(1, 30); play(3, 5)

        assertEquals(listOf(1L, 2L, 3L), dao.observeRecentlyPlayed(10).first().map { it.id })
        assertEquals(listOf(1L, 2L), dao.observeRecentlyPlayed(2).first().map { it.id })
    }

    @Test
    fun mostPlayed_ordersByCount_withLimit_andIgnoresNeverPlayed() = runBlocking {
        songs.sync(listOf(song(1), song(2), song(3), song(4)))
        play(1, 1); play(2, 2); play(2, 3); play(2, 4); play(3, 5); play(3, 6)

        assertEquals(listOf(2L, 3L, 1L), dao.observeMostPlayed(100).first().map { it.id })
        assertEquals(listOf(2L), dao.observeMostPlayed(1).first().map { it.id })
    }

    @Test
    fun forgotten_needsThreePlays_andNothingInTheLast30Days() = runBlocking {
        val now = 100 * DAY
        songs.sync(listOf(song(1), song(2), song(3), song(4)))
        repeat(3) { play(1, now - 40 * DAY + it) }          // old and loved: forgotten
        repeat(2) { play(2, now - 50 * DAY + it) }          // old but only 2 plays
        repeat(3) { play(3, now - 60 * DAY + it) }
        play(3, now - 5 * DAY)                              // loved but heard recently
        repeat(4) { play(4, now - 31 * DAY + it) }          // 4 plays, last one 31 d ago: forgotten, more plays than song 1

        assertEquals(listOf(4L, 1L), dao.observeForgotten(now, 10).first().map { it.id })
        assertEquals(listOf(4L), dao.observeForgotten(now, 1).first().map { it.id })
    }

    @Test
    fun recentlyAdded_ordersByDateAddedDesc() = runBlocking {
        songs.sync(listOf(song(1, added = 50), song(2, added = 300), song(3, added = 100)))

        assertEquals(listOf(2L, 3L, 1L), dao.observeRecentlyAdded(10).first().map { it.id })
        assertEquals(listOf(2L), dao.observeRecentlyAdded(1).first().map { it.id })
    }

    @Test
    fun missingSong_isHiddenButHistoryAndFavoritesComeBack() = runBlocking {
        songs.sync(listOf(song(1), song(2)))
        dao.addFavorite(FavoriteEntity(2, 1))
        repeat(3) { play(2, it.toLong()) }

        songs.sync(listOf(song(1))) // song 2 temporarily missing
        assertEquals(emptyList<SongEntity>(), dao.observeFavorites().first())
        assertEquals(emptyList<SongEntity>(), dao.observeRecentlyPlayed(10).first())
        assertEquals(emptyList<SongEntity>(), dao.observeMostPlayed(10).first())
        assertEquals(emptyList<SongEntity>(), dao.observeForgotten(100 * DAY, 10).first())

        songs.sync(listOf(song(1), song(2))) // back
        assertEquals(listOf(2L), dao.observeFavorites().first().map { it.id })
        assertEquals(listOf(2L), dao.observeMostPlayed(10).first().map { it.id })
        assertEquals(listOf(2L), dao.observeForgotten(100 * DAY, 10).first().map { it.id })
    }

    private suspend fun play(songId: Long, at: Long) = dao.insertPlayEvent(PlayEventEntity(songId = songId, playedAt = at))

    private fun song(id: Long, added: Long = 0) = SongEntity(
        id = id, title = "t$id", artist = "artist", displayName = "t$id.mp3", data = "/m/t$id.mp3",
        durationMs = 1_000, uri = "content://x/$id", artworkUri = null, dateAddedSec = added,
    )

    private companion object {
        const val DAY = 86_400_000L
    }
}
