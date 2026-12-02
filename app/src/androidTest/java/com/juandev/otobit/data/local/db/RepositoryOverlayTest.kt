package com.juandev.otobit.data.local.db

import com.juandev.otobit.data.local.MediaRescan
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.juandev.otobit.data.local.ContentResolverHelper
import com.juandev.otobit.data.repository.ListeningRepositoryImpl
import com.juandev.otobit.data.repository.PlaylistRepositoryImpl
import com.juandev.otobit.data.repository.SongRepositoryImpl
import com.juandev.otobit.domain.model.MetadataOverlay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.time.YearMonth

/** Every repository read shows the user's overrides, over a real database. */
@RunWith(AndroidJUnit4::class)
class RepositoryOverlayTest {

    private lateinit var db: OtobitDatabase
    private lateinit var songs: SongRepositoryImpl
    private lateinit var listening: ListeningRepositoryImpl
    private lateinit var playlists: PlaylistRepositoryImpl

    @Before
    fun setUp() = runBlocking<Unit> {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, OtobitDatabase::class.java).build()
        songs = SongRepositoryImpl(ContentResolverHelper(context), db.songDao(), db.songMetadataDao(), MediaRescan(context))
        listening = ListeningRepositoryImpl(db.listeningDao(), db.songMetadataDao())
        playlists = PlaylistRepositoryImpl(db.playlistDao(), db.songMetadataDao(), context)
        db.songDao().sync(
            listOf(
                song(1, "b", "aiko", 10, "One"), song(2, "a", "aiko", 10, "One"),
                song(3, "c", "yui", 20, "Two"), song(4, "d", "lamp", 30, "Three"),
            )
        )
    }

    @After
    fun tearDown() = db.close()

    private suspend fun override(o: MetadataOverlay) = db.songMetadataDao().upsert(o.toEntity())

    @Test
    fun songs_showOverrides_andSortByTheShownTitle() = runBlocking {
        override(MetadataOverlay(1, title = "Zed"))

        assertEquals(listOf("a", "c", "d", "Zed"), songs.observeSongs().first().map { it.title })
        assertEquals("Zed", songs.getSongDataById(1)?.title)
        assertEquals("a", songs.getSongDataById(2)?.title)
        assertNull(songs.getSongDataById(99))
    }

    @Test
    fun songsByArtist_followTheShownArtist() = runBlocking {
        override(MetadataOverlay(3, artist = "aiko")) // moved in
        override(MetadataOverlay(1, artist = "someone")) // moved out
        override(MetadataOverlay(2, title = "A!")) // same artist, other field

        assertEquals(listOf("A!", "c"), songs.observeSongsByArtist("aiko").first().map { it.title })
        assertEquals(listOf(1L), songs.observeSongsByArtist("someone").first().map { it.id })
        assertEquals(emptyList<Long>(), songs.observeSongsByArtist("yui").first().map { it.id })
    }

    @Test
    fun songsByAlbum_showOverrides_andSortByTheShownTitle() = runBlocking {
        override(MetadataOverlay(2, title = "Zed", album = "Renamed"))

        assertEquals(listOf("b" to "One", "Zed" to "Renamed"), songs.observeSongsByAlbum(10).first().map { it.title to it.album })
        assertEquals(emptyList<Long>(), songs.observeSongsByAlbum(99).first().map { it.id })
    }

    @Test
    fun albumsAndArtists_groupByTheShownValues() = runBlocking {
        override(MetadataOverlay(1, album = "Renamed"))
        override(MetadataOverlay(3, artist = "aiko"))

        assertEquals(listOf("One" to 2, "Three" to 1, "Two" to 1), songs.observeAlbums().first().map { it.title to it.songCount })
        assertEquals(listOf("aiko" to 3, "lamp" to 1), songs.observeArtists().first().map { it.name to it.songCount })
    }

    @Test
    fun listeningAndPlaylists_showOverrides() = runBlocking {
        override(MetadataOverlay(1, title = "Shown"))
        listening.addFavorite(1)
        listening.recordPlay(1)
        val id = playlists.create("Mix")
        playlists.addSong(id, 1)

        assertEquals(listOf("Shown"), listening.observeFavorites().first().map { it.title })
        assertEquals(listOf("Shown"), listening.observeRecentlyPlayed(5).first().map { it.title })
        assertEquals(listOf("Shown"), listening.observeMostPlayed(5).first().map { it.title })
        assertEquals(true, listening.observeRecentlyAdded(5).first().any { it.title == "Shown" })
        assertEquals(listOf("Shown"), listening.observeMonthlyTop(YearMonth.now()).first().map { it.song.title })
        assertEquals(listOf("Shown"), playlists.observeSongs(id).first().map { it.title })
    }

    private fun song(id: Long, title: String, artist: String, albumId: Long, album: String) = SongEntity(
        id = id, title = title, artist = artist, displayName = "$title.mp3", data = "/m/$title.mp3",
        durationMs = 1_000, uri = "content://x/$id", artworkUri = null, album = album, albumId = albumId,
    )
}
