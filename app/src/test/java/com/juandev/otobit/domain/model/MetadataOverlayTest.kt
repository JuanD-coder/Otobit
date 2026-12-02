package com.juandev.otobit.domain.model

import org.junit.Assert.assertEquals
import org.junit.Test

class MetadataOverlayTest {

    private val song = SongData(
        id = 1, title = "t", artist = "a", displayName = "t.mp3", data = "/t.mp3", duration = 1000,
        uri = "content://x/1", artworkImgUri = "content://art/1", album = "al", year = 1999, trackNumber = 3,
    )

    @Test
    fun withOverlay_overridesSetFields_andNullsFallThrough() {
        val shown = song.withOverlay(MetadataOverlay(1, title = "New", year = 2020, genre = "Pop", coverPath = "/files/covers/1.jpg"))

        assertEquals("New", shown.title)
        assertEquals("a", shown.artist)
        assertEquals("al", shown.album)
        assertEquals(2020, shown.year)
        assertEquals(3, shown.trackNumber)
        assertEquals("Pop", shown.genre)
        assertEquals("/files/covers/1.jpg", shown.artworkImgUri)
    }

    @Test
    fun withOverlay_withoutOverlay_isTheSameSong() = assertEquals(song, song.withOverlay(null))

    @Test
    fun manualSave_locksTheFieldsItSets_andKeepsOthers() {
        val saved = MetadataOverlay(1, artist = "Auto").merged(MetadataOverlay(1, title = "Mine", year = 2001), manual = true, now = 5)

        assertEquals("Mine", saved.title)
        assertEquals("Auto", saved.artist)
        assertEquals(setOf(MetadataField.TITLE, MetadataField.YEAR), saved.lockedFields)
        assertEquals("manual", saved.source)
        assertEquals(5L, saved.updatedAt)
    }

    @Test
    fun automaticApply_skipsLockedFields_butFillsTheRest() {
        val manual = null.merged(MetadataOverlay(1, title = "Mine"), manual = true, now = 1)

        val auto = manual.merged(
            MetadataOverlay(1, title = "Auto", album = "Found", mbReleaseId = "r1", source = "musicbrainz"),
            manual = false, now = 2,
        )

        assertEquals("Mine", auto.title)
        assertEquals("Found", auto.album)
        assertEquals("r1", auto.mbReleaseId)
        assertEquals("musicbrainz", auto.source)
        assertEquals(setOf(MetadataField.TITLE), auto.lockedFields)
    }

    @Test
    fun manualSave_overwritesAnAutomaticValue() {
        val auto = null.merged(MetadataOverlay(1, album = "Auto", source = "deezer"), manual = false, now = 1)

        val manual = auto.merged(MetadataOverlay(1, album = "Mine"), manual = true, now = 2)

        assertEquals("Mine", manual.album)
        assertEquals(setOf(MetadataField.ALBUM), manual.lockedFields)
    }

    @Test
    fun decodeTrack_splitsDiscAndTrack() {
        assertEquals(2 to 5, decodeTrack(2005))
        assertEquals(null to 7, decodeTrack(7))
        assertEquals(1 to 12, decodeTrack(1012))
        assertEquals(null to null, decodeTrack(0))
    }

    @Test
    fun albumTitle_isTheMostCommonOne_andTiesKeepTheFirst() {
        assertEquals("B", pickAlbumTitle(listOf("A", "B", "C", "B")))
        assertEquals("A", pickAlbumTitle(listOf("A", "B")))
        assertEquals("", pickAlbumTitle(emptyList()))
    }

    @Test
    fun buildAlbums_oneOverriddenSong_doesNotRenameTheAlbum() {
        val renamed = MetadataOverlay(1, album = "Renamed")
        val s1 = song.withOverlay(renamed)
        val s2 = song.copy(id = 2, title = "u")
        val s3 = song.copy(id = 3, title = "w")

        assertEquals(listOf(song.album to 3), buildAlbums(listOf(s1, s2, s3), mapOf(1L to renamed)).map { it.title to it.songCount })
        // A tie keeps the file's own name, wherever the overridden song is in the list.
        assertEquals(listOf(song.album), buildAlbums(listOf(s1, s2), mapOf(1L to renamed)).map { it.title })
    }

    @Test
    fun buildAlbums_usesTheOverriddenName_whenMostSongsHaveIt() {
        fun over(id: Long) = MetadataOverlay(id, album = "Renamed")
        val s2 = song.copy(id = 2).withOverlay(over(2))
        val s3 = song.copy(id = 3).withOverlay(over(3))
        val single = song.copy(id = 4, albumId = 9).withOverlay(over(4))

        val albums = buildAlbums(listOf(song, s2, s3, single), listOf(2L, 3L, 4L).associateWith(::over))

        assertEquals(setOf("Renamed" to 3, "Renamed" to 1), albums.map { it.title to it.songCount }.toSet())
    }

    @Test
    fun buildArtists_groupsByEffectiveName() {
        val moved = song.copy(id = 2).withOverlay(MetadataOverlay(2, artist = "Z"))

        assertEquals(listOf("a" to 1, "Z" to 1), buildArtists(listOf(song, moved)).map { it.name to it.songCount })
    }

    @Test
    fun artistKey_normalizesCaseWidthAndSpace() {
        assertEquals("aiko", artistKey("  AIKO "))
        assertEquals("aiko", artistKey("ＡＩＫＯ"))
    }
}
