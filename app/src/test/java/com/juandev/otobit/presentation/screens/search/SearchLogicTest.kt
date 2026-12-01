package com.juandev.otobit.presentation.screens.search

import com.juandev.otobit.domain.model.Album
import com.juandev.otobit.domain.model.Artist
import com.juandev.otobit.presentation.song
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchLogicTest {
    private val songs = listOf(
        song(1, "Lamp of Night").copy(artist = "Yoasobi", album = "The Book"),
        song(2, "Canción de Cuna").copy(artist = "Los Niños", album = "Sueños"),
        song(3, "Other").copy(artist = "Lampa", album = "Misc"),
    )
    private val albums = listOf(Album(1, "Sueños", "Los Niños", 1, null), Album(2, "Misc", "Lampa", 1, null))
    private val artists = listOf(Artist("Yoasobi", 1, null), Artist("Lampa", 1, null))

    @Test fun blankQuery_returnsNothing() {
        assertTrue(searchLibrary("   ", songs, albums, artists).isEmpty)
    }

    @Test fun matchesTitleArtistAlbum_caseInsensitive() {
        assertEquals(listOf(1L, 3L), searchLibrary("LAMP", songs, albums, artists).songs.map { it.id })
        assertEquals(listOf(1L), searchLibrary("the book", songs, albums, artists).songs.map { it.id })
    }

    @Test fun ignoresDiacritics_bothWays() {
        assertEquals(listOf(2L), searchLibrary("cancion", songs, albums, artists).songs.map { it.id })
        assertEquals(listOf(2L), searchLibrary("NIÑOS", songs, albums, artists).songs.map { it.id })
        assertEquals(listOf(2L), searchLibrary("ninos", songs, albums, artists).songs.map { it.id })
    }

    @Test fun filtersAlbumsAndArtists() {
        val r = searchLibrary("lamp", songs, albums, artists)
        assertEquals(listOf("Misc"), r.albums.map { it.title })
        assertEquals(listOf("Lampa"), r.artists.map { it.name })
    }
}

class SearchRomajiTest {
    private val songs = listOf(song(1, "恋人と雨雲").copy(artist = "Lamp", album = "東京"), song(2, "Other"))
    private val romaji = mapOf("恋人と雨雲" to "Koibito to Amagumo", "東京" to "Tōkyō")

    @Test fun romajiMatches_ignoringCaseAccentsAndSpaces() {
        val lookup: (String) -> String? = romaji::get
        assertEquals(listOf(1L), searchLibrary("koibito", songs, emptyList(), emptyList(), lookup).songs.map { it.id })
        assertEquals(listOf(1L), searchLibrary("KoibitoToAma", songs, emptyList(), emptyList(), lookup).songs.map { it.id })
        assertEquals(listOf(1L), searchLibrary("tokyo", songs, emptyList(), emptyList(), lookup).songs.map { it.id })
    }

    @Test fun withoutLookup_romajiDoesNotMatch() {
        assertTrue(searchLibrary("koibito", songs, emptyList(), emptyList()).isEmpty)
    }
}
