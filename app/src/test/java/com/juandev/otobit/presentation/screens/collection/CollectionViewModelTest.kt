package com.juandev.otobit.presentation.screens.collection

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertNull
import kotlinx.coroutines.CompletableDeferred
import com.juandev.otobit.domain.model.ArtistCandidate
import com.juandev.otobit.domain.model.ArtistSearch
import com.juandev.otobit.core.navigation.SongCollection
import com.juandev.otobit.domain.model.ArtistProfile
import com.juandev.otobit.domain.model.SongData
import com.juandev.otobit.domain.repository.ArtistProfileRepository
import com.juandev.otobit.domain.repository.SongRepository
import com.juandev.otobit.presentation.FakeListeningRepository
import com.juandev.otobit.presentation.FakeMusicPlayer
import com.juandev.otobit.presentation.FakePlaylistRepository
import com.juandev.otobit.presentation.FakeSongRepository
import com.juandev.otobit.presentation.song
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class CollectionViewModelTest {
    @Before fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())
    @After fun tearDown() = Dispatchers.resetMain()

    /** Song id 100 stands for "by artist", 200 for "by album": each source returns its own songs. */
    private val songs = object : SongRepository by FakeSongRepository() {
        override fun observeSongsByArtist(artist: String): Flow<List<SongData>> = flowOf(listOf(song(100, artist)))
        override fun observeSongsByAlbum(albumId: Long): Flow<List<SongData>> = flowOf(listOf(song(200, "album $albumId")))
    }
    private val listening = FakeListeningRepository().apply {
        recentlyPlayed.value = listOf(song(1)); favorites.value = listOf(song(2)); mostPlayed.value = listOf(song(3))
        recentlyAdded.value = listOf(song(4)); forgotten.value = listOf(song(5))
    }
    private val playlists = FakePlaylistRepository(listOf(song(300)))
    private val player = FakeMusicPlayer()
    private val refreshed = mutableListOf<String>()
    private val profiles = object : ArtistProfileRepository {
        override fun observe(artist: String): Flow<ArtistProfile?> = flowOf(null)
        override suspend fun refreshIfStale(artist: String): Boolean { refreshed += artist; if (brokenStorage) error("disk full"); return true }
        override suspend fun search(query: String, artistName: String): ArtistSearch { searched += query to artistName; return answer.await() }
        override suspend fun usePicture(artistName: String, choice: ArtistCandidate): Boolean { used += choice.name; return pictureWorks }
    }
    private val searched = mutableListOf<Pair<String, String>>()
    private val used = mutableListOf<String>()
    private var pictureWorks = true
    private var brokenStorage = false
    private val lamp = ArtistCandidate("Lamp", "http://x/1.jpg", listOf("Deezer"))
    private var answer = CompletableDeferred(ArtistSearch(listOf(lamp)))

    private fun vm(kind: String, key: String = "") =
        CollectionViewModel(SongCollection(kind, key, "Title"), songs, listening, playlists, player, profiles)

    private fun shown(kind: String, key: String = "") = vm(kind, key).songs.value.map { it.id }

    @Test fun eachKindReadsItsOwnList() {
        assertEquals(listOf(1L), shown(SongCollection.RECENT))
        assertEquals(listOf(2L), shown(SongCollection.FAVORITES))
        assertEquals(listOf(3L), shown(SongCollection.MOST_PLAYED))
        assertEquals(listOf(4L), shown(SongCollection.RECENT_ADDED))
        assertEquals(listOf(5L), shown(SongCollection.FORGOTTEN))
    }

    @Test fun theKeyIsTheArtistName_orTheAlbumId() {
        assertEquals("aiko", vm(SongCollection.ARTIST, "aiko").songs.value.single().title)
        assertEquals("album 12", vm(SongCollection.ALBUM, "12").songs.value.single().title)
        assertEquals(listOf("aiko"), refreshed) // the profile is fetched only for artists
    }

    @Test fun aKeyThatIsNotAnId_orAnUnknownKind_isEmpty() {
        assertEquals(emptyList<Long>(), shown(SongCollection.ALBUM, "x"))
        assertEquals(emptyList<Long>(), shown(SongCollection.PLAYLIST, "x"))
        assertFalse(vm(SongCollection.PLAYLIST, "x").isPlaylist)
        assertEquals(emptyList<Long>(), shown("nope", "1"))
    }

    @Test fun aPlaylist_canDropSongs_andOtherKindsCannot() {
        val id = runBlocking { playlists.create("Mix").also { playlists.addSong(it, 300) } }
        val vm = vm(SongCollection.PLAYLIST, "$id")
        assertTrue(vm.isPlaylist)
        assertEquals(listOf(300L), vm.songs.value.map { it.id })

        vm(SongCollection.ALBUM, "$id").removeFromPlaylist(300)
        assertEquals(listOf(300L), vm.songs.value.map { it.id })
        vm.removeFromPlaylist(300)
        assertEquals(emptyList<Long>(), vm.songs.value.map { it.id })
    }

    @Test fun emptyMessage_dependsOnTheKind() {
        assertEquals("Play some songs to see them here.", vm(SongCollection.RECENT).emptyMessage)
        assertEquals("Tap the star on a song to add it here.", vm(SongCollection.FAVORITES).emptyMessage)
        assertEquals("No songs here yet.", vm(SongCollection.ALBUM, "1").emptyMessage)
    }

    @Test fun aPhotoSearch_startsWithTheArtist_showsTheCandidates_andClosesWhenOneIsKept() {
        val vm = vm(SongCollection.ARTIST, "lamp")
        assertNull(vm.photoSearch.value)
        answer = CompletableDeferred()
        vm.searchPhotos("lamp")
        assertTrue(vm.photoSearch.value!!.searching)
        answer.complete(ArtistSearch(listOf(lamp), failed = listOf("Spotify")))
        assertFalse(vm.photoSearch.value!!.searching)
        assertEquals(listOf(lamp), vm.photoSearch.value!!.result.candidates)
        refreshed.clear()
        vm.usePhoto(lamp)
        assertEquals(listOf("Lamp"), used)
        assertEquals(listOf("lamp"), refreshed) // the intro and links of the artist just chosen
        assertNull(vm.photoSearch.value)
    }

    @Test fun anotherQueryReplacesTheFirst_andABlankOneIsIgnored() {
        val vm = vm(SongCollection.ARTIST, "lamp")
        val slow = CompletableDeferred<ArtistSearch>()
        answer = slow
        vm.searchPhotos("lamp")
        answer = CompletableDeferred(ArtistSearch())
        vm.searchPhotos("  Lamp Japan ")
        slow.complete(ArtistSearch(listOf(lamp))) // too late: it is another search now
        assertEquals("Lamp Japan", vm.photoSearch.value!!.query)
        assertEquals(emptyList<ArtistCandidate>(), vm.photoSearch.value!!.result.candidates)
        vm.searchPhotos("   ")
        assertEquals(listOf("lamp" to "lamp", "Lamp Japan" to "lamp"), searched)
    }

    @Test fun aStorageErrorInTheProfile_doesNotCloseTheApp() = runTest {
        brokenStorage = true
        val vm = vm(SongCollection.ARTIST, "lamp")
        vm.searchPhotos("lamp")
        vm.usePhoto(lamp)
        assertEquals(listOf("lamp", "lamp"), refreshed)
        assertNull(vm.photoSearch.value)
    }

    @Test fun aPictureThatCanNotBeDownloaded_keepsTheSearchOpen_andSaysSo() {
        pictureWorks = false
        val vm = vm(SongCollection.ARTIST, "lamp")
        vm.searchPhotos("lamp")
        refreshed.clear()
        vm.usePhoto(lamp)
        assertTrue(refreshed.isEmpty())
        assertTrue(vm.photoSearch.value!!.failed)
        assertNull(vm.photoSearch.value!!.saving)
        vm.closePhotoSearch()
        assertNull(vm.photoSearch.value)
    }
}
