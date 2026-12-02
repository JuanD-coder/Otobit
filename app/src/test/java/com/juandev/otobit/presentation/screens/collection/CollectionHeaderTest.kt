package com.juandev.otobit.presentation.screens.collection

import com.juandev.otobit.domain.model.SongData
import org.junit.Assert.assertEquals
import org.junit.Test

class CollectionHeaderTest {
    private fun song(id: Long, albumId: Long, album: String, durationMs: Int, art: String? = "art$albumId") =
        SongData(id, "t$id", "Lamp", "t$id", "", durationMs, "", art, album, albumId)

    private val songs = listOf(
        song(1, 10, "Lamp Genso", 60_000),
        song(2, 10, "Lamp Genso", 120_000),
        song(3, 20, "Yume", 3_600_000),
        song(4, 0, "", 1_000),
    )

    @Test fun albumMetaIsCountAndTotalDuration() {
        assertEquals("2 songs · 3 min", collectionMeta(songs.take(2)))
        assertEquals("1 song · 1 hr", collectionMeta(listOf(songs[2])))
    }

    @Test fun artistAlbumsGroupSongsAndSkipUnknownAlbum() {
        val albums = artistAlbums(songs)
        assertEquals(listOf(10L, 20L), albums.map { it.id })
        assertEquals(2, albums[0].songCount)
        assertEquals("art10", albums[0].artworkUri)
        assertEquals("Lamp Genso", albums[0].title)
    }

    @Test fun oneRenamedSong_doesNotRenameTheAlbumOfAnArtist() {
        val mixed = listOf(song(1, 10, "Renamed", 1_000), song(2, 10, "Lamp Genso", 1_000), song(3, 10, "Lamp Genso", 1_000))
        assertEquals("Lamp Genso", artistAlbums(mixed).single().title)
        assertEquals("Lamp Genso", albumEntries(mixed).single().album.title)
    }

    @Test fun artistMetaCountsAlbumsAndSongs() {
        assertEquals("2 albums · 4 songs · 1 hr 3 min", artistMeta(songs))
        assertEquals("1 album · 1 song · 1 min", artistMeta(listOf(songs[0])))
        assertEquals("0 albums · 1 song · 0 min", artistMeta(listOf(songs[3])))
    }

    private fun tagged(id: Long, albumId: Long, album: String, year: Int?) =
        SongData(id, "t$id", "Lamp", "t$id", "", 60_000, "", null, album, albumId, year = year)

    private fun tracks(albumId: Long, album: String, year: Int?, count: Int) =
        (1..count).map { tagged(albumId * 100 + it, albumId, album, year) }

    @Test fun discographyGroupsAlbumsAndSinglesByYearDescending() {
        val d = discography(
            tracks(1, "Old LP", 2008, 8) + tracks(2, "New LP", 2020, 10) + tracks(3, "A Single", 2021, 1) +
                tracks(4, "EP", 2014, 6) + tracks(5, "No year", null, 7),
        )
        assertEquals(listOf("New LP", "Old LP", "No year"), d.albums.map { it.album.title })
        assertEquals(listOf("A Single", "EP"), d.singles.map { it.album.title })
    }

    @Test fun latestReleaseIsTheNewestYearAcrossAlbumsAndSinglesAndNeedsAYear() {
        val d = discography(tracks(1, "Old LP", 2008, 8) + tracks(3, "A Single", 2021, 1))
        assertEquals("A Single", d.latest?.album?.title)
        assertEquals(null, discography(tracks(1, "No year", null, 8)).latest)
        assertEquals(null, discography(emptyList()).latest)
    }

    @Test fun albumMetaHasYearTrackCountAndDuration() {
        assertEquals("Album · 2008 · 3 tracks · 3 min", albumMeta(tracks(1, "A", 2008, 3)))
        assertEquals("Album · 1 track · 1 min", albumMeta(tracks(1, "A", null, 1)))
    }
}
