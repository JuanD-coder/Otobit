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

    @Test fun artistMetaCountsAlbumsAndSongs() {
        assertEquals("2 albums · 4 songs", artistMeta(songs))
        assertEquals("1 album · 1 song", artistMeta(listOf(songs[0])))
        assertEquals("0 albums · 1 song", artistMeta(listOf(songs[3])))
    }
}
