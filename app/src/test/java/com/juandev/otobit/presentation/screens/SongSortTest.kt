package com.juandev.otobit.presentation.screens

import org.junit.Assert.assertNull
import com.juandev.otobit.presentation.screens.allsongs.glideStart
import com.juandev.otobit.domain.model.SongData
import com.juandev.otobit.domain.model.SongSort
import com.juandev.otobit.domain.model.SongSortBy
import com.juandev.otobit.domain.model.sortSongs
import com.juandev.otobit.presentation.screens.allsongs.PlayingPlace
import com.juandev.otobit.presentation.screens.allsongs.playingPlace
import org.junit.Assert.assertEquals
import org.junit.Test

class SongSortTest {
    private fun s(id: Long, title: String, artist: String, album: String, duration: Int, added: Long) =
        SongData(id, title, artist, "", "", duration, "", null, album = album, dateAddedSec = added)
    private val songs = listOf(
        s(1, "Zebra", "aiko", "B", 30, 5),
        s(2, "ángel", "Lamp", "A", 10, 9),
        s(3, "Beso", "AIKO", "A", 20, 1),
    )
    private fun order(by: SongSortBy, descending: Boolean = by.descendingFirst) = sortSongs(songs, SongSort(by, descending)).map { it.id }

    @Test fun eachOrder_ignoresCaseAndAccents_andTiesGoByTitle() {
        assertEquals(listOf(2L, 3L, 1L), order(SongSortBy.TITLE))
        assertEquals(listOf(2L, 1L, 3L), order(SongSortBy.RECENT))
        assertEquals(listOf(3L, 1L, 2L), order(SongSortBy.ARTIST))
        assertEquals(listOf(2L, 3L, 1L), order(SongSortBy.ALBUM))
        assertEquals(listOf(2L, 3L, 1L), order(SongSortBy.DURATION))
    }

    @Test fun theOtherDirection() {
        assertEquals(listOf(1L, 3L, 2L), order(SongSortBy.TITLE, true))
        assertEquals(listOf(3L, 1L, 2L), order(SongSortBy.RECENT, false))
        assertEquals(listOf(2L, 3L, 1L), order(SongSortBy.ARTIST, true))
    }

    @Test fun choosingTheSameOrderAgainTurnsItAround_anotherStartsItsOwnWay() {
        val title = SongSort()
        assertEquals(SongSort(SongSortBy.TITLE, true), title.choose(SongSortBy.TITLE))
        assertEquals(SongSort(SongSortBy.RECENT, true), title.choose(SongSortBy.RECENT))
        assertEquals(SongSort(SongSortBy.ARTIST, false), SongSort(SongSortBy.RECENT, true).choose(SongSortBy.ARTIST))
    }
}

class PlayingPlaceTest {
    @Test fun theButtonKnowsWhereThePlayingSongIs() {
        assertEquals(PlayingPlace.VISIBLE, place(5))
        assertEquals(PlayingPlace.ABOVE, place(2))
        assertEquals(PlayingPlace.BELOW, place(9))
        assertEquals(PlayingPlace.NOWHERE, place(null))
        assertEquals(PlayingPlace.NOWHERE, playingPlace(1, 0, -1))
    }
    @Test fun aFarSong_isReachedFromAPageAway_aNearOneFromWhereTheListIs() {
        assertNull(glideStart(target = 12, first = 5, page = 9))
        assertEquals(188, glideStart(target = 200, first = 5, page = 9)) // 200 - 3 - 9
        assertEquals(16, glideStart(target = 10, first = 300, page = 9))
        assertEquals(7, glideStart(target = 1, first = 300, page = 9))
    }

    private fun place(row: Int?) = playingPlace(row, 3, 8)
}
