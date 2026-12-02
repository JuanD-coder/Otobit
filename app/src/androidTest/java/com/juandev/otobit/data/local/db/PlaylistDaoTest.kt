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
class PlaylistDaoTest {

    private lateinit var db: OtobitDatabase
    private lateinit var songs: SongDao
    private lateinit var playlists: PlaylistDao

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), OtobitDatabase::class.java).build()
        songs = db.songDao()
        playlists = db.playlistDao()
    }

    @After
    fun tearDown() = db.close()

    @Test
    fun addSong_keepsInsertionOrder_andIgnoresDuplicates() = runBlocking {
        songs.sync(listOf(song(1, "z"), song(2, "a"), song(3, "m")))
        val id = playlists.insertPlaylist(PlaylistEntity(name = "Night", createdAt = 0))

        playlists.addSong(id, 3)
        playlists.addSong(id, 1)
        playlists.addSong(id, 3)

        assertEquals(listOf(3L, 1L), playlists.observeSongs(id).first().map { it.id })
        assertEquals(listOf(PlaylistRow(id, "Night", 2)), playlists.observePlaylists().first())
    }

    @Test
    fun missingFile_isHiddenButKept_andComesBackWithTheFile() = runBlocking {
        songs.sync(listOf(song(1, "a"), song(2, "b")))
        val id = playlists.insertPlaylist(PlaylistEntity(name = "Mix", createdAt = 0))
        playlists.addSong(id, 1)
        playlists.addSong(id, 2)

        songs.sync(listOf(song(1, "a"))) // song 2 temporarily missing from MediaStore
        assertEquals(listOf(1L), playlists.observeSongs(id).first().map { it.id })
        assertEquals(1, playlists.observePlaylists().first().single().songCount)

        songs.sync(listOf(song(1, "a"), song(2, "b"))) // file is back
        assertEquals(listOf(1L, 2L), playlists.observeSongs(id).first().map { it.id })
        assertEquals(2, playlists.observePlaylists().first().single().songCount)
    }

    @Test
    fun removeSong_andDeletePlaylist() = runBlocking {
        songs.sync(listOf(song(1, "a"), song(2, "b")))
        val keep = playlists.insertPlaylist(PlaylistEntity(name = "Keep", createdAt = 0))
        val drop = playlists.insertPlaylist(PlaylistEntity(name = "Drop", createdAt = 0))
        playlists.addSong(keep, 1)
        playlists.addSong(keep, 2)
        playlists.addSong(drop, 1)

        playlists.removeSong(keep, 1)
        playlists.deletePlaylist(drop)

        assertEquals(listOf(2L), playlists.observeSongs(keep).first().map { it.id })
        assertEquals(listOf("Keep"), playlists.observePlaylists().first().map { it.name })
        assertEquals(emptyList<SongEntity>(), playlists.observeSongs(drop).first())
    }

    @Test
    fun setCover_storesAndClears_andRenameKeepsTheCover() = runBlocking {
        val id = playlists.insertPlaylist(PlaylistEntity(name = "Night", createdAt = 0))

        playlists.setCover(id, "/files/playlist_covers/$id.jpg", null)
        playlists.rename(id, "Day")
        assertEquals(PlaylistRow(id, "Day", 0, "/files/playlist_covers/$id.jpg", null), playlists.observePlaylists().first().single())

        playlists.setCover(id, null, 42)
        assertEquals(PlaylistRow(id, "Day", 0, null, 42), playlists.observePlaylists().first().single())

        playlists.setCover(id, null, null)
        assertEquals(PlaylistRow(id, "Day", 0, null, null), playlists.observePlaylists().first().single())
    }

    @Test
    fun reorder_rewritesPositions_andArtworksFollowPlaylistOrder() = runBlocking {
        songs.sync(listOf(song(1, "a", "art://1"), song(2, "b", "art://2"), song(3, "c")))
        val id = playlists.insertPlaylist(PlaylistEntity(name = "Mix", createdAt = 0))
        listOf(1L, 2L, 3L).forEach { playlists.addSong(id, it) }

        playlists.reorder(id, listOf(3, 2, 1))

        assertEquals(listOf(3L, 2L, 1L), playlists.observeSongs(id).first().map { it.id })
        assertEquals(listOf("art://2", "art://1"), playlists.observeArtworks().first().map { it.artworkUri })
    }

    @Test
    fun reorder_keepsHiddenSongsInTheirPlace_andPositionsUnique() = runBlocking {
        val all = (1L..4L).map { song(it, "s$it") }
        songs.sync(all)
        val id = playlists.insertPlaylist(PlaylistEntity(name = "Mix", createdAt = 0))
        all.forEach { playlists.addSong(id, it.id) }
        songs.sync(all.filter { it.id != 2L }) // song 2 is missing for a while

        playlists.reorder(id, listOf(4, 1, 3))
        playlists.addSong(id, 2) // already there: changes nothing
        songs.sync(all)

        assertEquals(listOf(4L, 2L, 1L, 3L), playlists.observeSongs(id).first().map { it.id })
    }

    private fun song(id: Long, title: String, artwork: String? = null) = SongEntity(
        id = id, title = title, artist = "artist", displayName = "$title.mp3", data = "/m/$title.mp3",
        durationMs = 1_000, uri = "content://x/$id", artworkUri = artwork,
    )
}
