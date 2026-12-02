package com.juandev.otobit.core.playlist

import com.juandev.otobit.core.audio.chromaprint.Chromaprint
import com.juandev.otobit.domain.model.SongData
import com.juandev.otobit.presentation.song
import kotlin.random.Random
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaylistFileTest {
    private fun s(id: Long, title: String, artist: String, ms: Int = 200_000, file: String = "$title.mp3") =
        song(id).copy(title = title, artist = artist, duration = ms, data = "/storage/Music/$file", displayName = file)

    @Test fun whatIsWritten_isReadBack() {
        val songs = listOf(s(1, "恋人と雨雲", "Lamp", 408_300), s(2, "A - B, part 2\n#x", "AC/DC"))
        val text = writePlaylist("Night drive", songs.map { PlaylistEntry.of(it, if (it.id == 1L) "AQAB" else null) })
        val read = readPlaylist(text, "file.m3u8")
        assertEquals("Night drive", read.name)
        assertEquals(listOf("恋人と雨雲", "A - B, part 2 #x"), read.entries.map { it.title })
        assertEquals(listOf("Lamp", "AC/DC"), read.entries.map { it.artist })
        assertEquals(listOf(408_300L, 200_000L), read.entries.map { it.durationMs })
        assertEquals(listOf("AQAB", null), read.entries.map { it.fingerprint })
        assertEquals("/storage/Music/恋人と雨雲.mp3", read.entries[0].path)
        assertTrue(text.startsWith("#EXTM3U\n"))
    }

    @Test fun aPlaylistOfAnotherPlayer_isRead() {
        val read = readPlaylist("\uFEFF#EXTM3U\r\n#EXTINF:215 foo=\"a\",Lamp - Yume Utsutsu\r\nC:\\Music\\01 yume.mp3\r\n\r\nalbum/02 - Artist - Other Song.flac\r\n#EXTINF:-1,Radio\r\nhttp://x/y\r\n", "My list.m3u")
        assertEquals("My list", read.name)
        assertEquals(listOf("Yume Utsutsu", "Other Song", "Radio"), read.entries.map { it.title })
        assertEquals(listOf("Lamp", "Artist", null), read.entries.map { it.artist })
        assertEquals(listOf(215_000L, null, null), read.entries.map { it.durationMs })
        assertEquals("01 yume.mp3", read.entries[0].fileName)
    }

    @Test fun notAPlaylist_hasNoEntries() {
        assertTrue(readPlaylist("", "a").entries.isEmpty())
        assertTrue(readPlaylist("\u0000\u0001PNG garbage\n{}", "a.png").entries.isEmpty())
    }

    @Test fun entries_areFoundByFile_thenBySimilarity_andTheRestAreLeftOut() = runTest {
        val library = listOf(s(1, "One", "X", file = "one.mp3"), s(2, "Yume Utsutsu", "Lamp", 215_000), s(3, "Other", "Z"))
        val entries = listOf(
            PlaylistEntry("renamed tags", "Who", null, 200_000, "/old/phone/one.mp3"),
            PlaylistEntry("ゆめうつつ", "LAMP", null, 216_000, "/old/xx.flac"),
            PlaylistEntry("Not here", "Nobody", null, 99_000, "/old/nothing.mp3"),
        )
        assertEquals(listOf(1L, 2L), matchPlaylist(entries, library, { error("no fingerprints asked") }).map { it.id })
    }

    @Test fun theSameFileNameOfAnotherLength_isNotTheSameSong() = runTest {
        assertTrue(matchPlaylist(listOf(PlaylistEntry("Intro", "A", null, 30_000, "/o/track01.mp3")), listOf(s(1, "Finale", "B", 400_000, "track01.mp3")), { null }).isEmpty())
    }

    @Test fun titleAlone_mustBeNearlyTheSame() = runTest {
        val library = listOf(s(1, "Summer rain", "A"))
        assertTrue(matchPlaylist(listOf(PlaylistEntry("Summer reign of fire", null, null, null, "z")), library, { null }).isEmpty())
        assertEquals(1, matchPlaylist(listOf(PlaylistEntry("summer rain", null, null, null, "z")), library, { null }).size)
    }

    @Test fun aSongWithOtherTags_isFoundByItsFingerprint_amongSongsOfItsLength() = runTest {
        val sound = IntArray(900) { Random(it).nextInt() }
        val heard = sound.copyOfRange(20, 900).also { for (i in it.indices step 9) it[i] = it[i] xor 3 } // starts later, a bit of noise
        val other = IntArray(900) { Random(-it - 1).nextInt() }
        val library = listOf(s(1, "トラック", "?", 200_500), s(2, "Wrong", "?", 201_000), s(3, "Far", "?", 300_000))
        val asked = mutableListOf<Long>()
        val entry = PlaylistEntry("Title", "Band", null, 200_000, "/o/a.mp3", Chromaprint.encode(sound))
        val found = matchPlaylist(listOf(entry, entry.copy(title = "Again")), library, { song: SongData ->
            asked += song.id
            Chromaprint.encode(if (song.id == 1L) heard else other)
        })
        assertEquals(listOf(1L), found.map { it.id })
        assertEquals(listOf(1L, 2L), asked.sorted()) // never the far one, and each only once
    }

    @Test fun aFingerprintThatCanNotBeMadeOrRead_findsNothing() = runTest {
        val library = listOf(s(1, "Zzz", "?"))
        assertTrue(matchPlaylist(listOf(PlaylistEntry("T", "B", null, 200_000, "p", "!!not base64")), library, { "AQAAAA" }).isEmpty())
        assertTrue(matchPlaylist(listOf(PlaylistEntry("T", "B", null, 200_000, "p", Chromaprint.encode(IntArray(200) { it }))), library, { null }).isEmpty())
    }

    @Test fun silenceOrASingleTone_soundsLikeNothingInParticular() = runTest {
        val flat = Chromaprint.encode(IntArray(500) { 627964279 })
        assertTrue(matchPlaylist(listOf(PlaylistEntry("T", "B", null, 200_000, "p", flat)), listOf(s(1, "Zzz", "?")), { flat }).isEmpty())
    }

    @Test fun decode_undoesEncode_andRefusesBrokenData() {
        for (n in listOf(1, 2, 50, 948)) {
            val fp = IntArray(n) { Random(it * 31 + n).nextInt() }
            assertTrue(fp.contentEquals(Chromaprint.decode(Chromaprint.encode(fp))))
        }
        assertNull(Chromaprint.decode(""))
        assertNull(Chromaprint.decode("AQAB"))
        assertNull(Chromaprint.decode("Af___w")) // says 16 million values and has none
        assertNull(Chromaprint.decode("a b"))
    }

    @Test fun similarity_isHighForTheSameSound_andAboutHalfForAnother() {
        val a = IntArray(400) { Random(it).nextInt() }
        val b = IntArray(400) { Random(it + 5000).nextInt() }
        assertEquals(1.0, Chromaprint.similarity(a, a), 0.0)
        assertTrue(Chromaprint.similarity(a, b) < 0.6)
        assertEquals(0.0, Chromaprint.similarity(a, IntArray(3)), 0.0)
    }
}
