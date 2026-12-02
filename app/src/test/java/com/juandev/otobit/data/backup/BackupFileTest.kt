package com.juandev.otobit.data.backup

import com.juandev.otobit.data.local.db.ArtistProfileEntity
import com.juandev.otobit.data.local.db.FavoriteEntity
import com.juandev.otobit.data.local.db.ListeningTimeEntity
import com.juandev.otobit.data.local.db.LyricsEntity
import com.juandev.otobit.data.local.db.PlayEventEntity
import com.juandev.otobit.data.local.db.PlaylistEntity
import com.juandev.otobit.data.local.db.PlaylistSongEntity
import com.juandev.otobit.data.local.db.SongMetadataEntity
import com.juandev.otobit.domain.model.SongData
import com.juandev.otobit.domain.repository.BackupException
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class BackupFileTest {
    @get:Rule val folder = TemporaryFolder()

    private fun overlay(songId: Long, cover: String? = null) = SongMetadataEntity(
        songId, "夢うつつ", "Lamp", null, null, 2008, null, null, null, cover, null, null, null, "manual", "TITLE", 5,
    )

    private fun backup(cover: String? = null) = Backup(
        createdAt = 42,
        songs = listOf(BackupSong(1, "/m/a.mp3", "A", "Lamp", "Genso", 60_000), BackupSong(2, "/m/b.mp3", "B", null, null, 90_000)),
        playlists = listOf(PlaylistEntity(7, "Night", 3, cover, null)),
        playlistSongs = listOf(PlaylistSongEntity(7, 2, 0), PlaylistSongEntity(7, 1, 1)),
        favorites = listOf(FavoriteEntity(1, 10)),
        plays = listOf(PlayEventEntity(9, 1, 100), PlayEventEntity(10, 2, 200)),
        listening = listOf(ListeningTimeEntity(20_000, 1, 500), ListeningTimeEntity(20_000, 2, 700)),
        overlays = listOf(overlay(1, cover)),
        lyrics = listOf(LyricsEntity(2, "[00:01]x", null, "lrclib", 250, false, 4)),
        artists = listOf(ArtistProfileEntity("lamp", cover, "https://open.spotify.com/artist/x", null, null, "Q1", 99, true)),
        settings = mapOf("theme_mode" to "DARK"),
        avatar = cover,
    )

    private fun zip(vararg entries: Pair<String, ByteArray>): ByteArray = ByteArrayOutputStream().also { out ->
        ZipOutputStream(out).use { z -> entries.forEach { (name, bytes) -> z.putNextEntry(ZipEntry(name)); z.write(bytes); z.closeEntry() } }
    }.toByteArray()

    private fun written(backup: Backup) = ByteArrayOutputStream().also { writeBackup(it, backup) }.toByteArray()
    private fun read(bytes: ByteArray, images: File? = folder.newFolder()) = readBackup(bytes.inputStream(), images)

    @Test fun whatIsWritten_isRead_withItsImagesOnce() {
        val cover = folder.newFile("c.jpg").apply { writeBytes(byteArrayOf(1, 2, 3)) }
        val images = folder.newFolder("out")
        val read = read(written(backup(cover.path)), images)
        val name = read.avatar!!
        assertEquals(backup(name), read)
        assertArrayEquals(byteArrayOf(1, 2, 3), imageFile(images, name).readBytes())
        assertEquals(1, images.listFiles()!!.size)
    }

    @Test fun anImageThatIsGone_isLeftOut() {
        val read = read(written(backup(File(folder.root, "gone.jpg").path)))
        assertNull(read.avatar); assertNull(read.playlists[0].coverUri); assertNull(read.overlays[0].coverPath); assertNull(read.artists[0].imagePath)
    }

    @Test fun lookingInside_writesNothing() {
        assertEquals(42L, read(written(backup()), null).createdAt)
    }

    /** Backups made today must be read by every later version: this text never changes. */
    @Test fun theFirstFormat_isStillRead() {
        val json = """{"format":1,"createdAt":42,"songs":[{"id":1,"path":"/m/a.mp3","title":"A","artist":"Lamp","album":null,"durationMs":60000}],
            "playlists":[{"id":7,"name":"Night","createdAt":3,"coverUri":null,"coverPattern":5}],"playlistSongs":[{"playlistId":7,"songId":1,"position":0}],
            "favorites":[{"songId":1,"addedAt":10}],"plays":[{"id":9,"songId":1,"playedAt":100}],"listening":[{"day":20000,"songId":1,"ms":500}],
            "overlays":[{"songId":1,"title":"T","artist":null,"album":null,"albumArtist":null,"year":null,"trackNumber":null,"discNumber":null,"genre":null,
            "coverPath":null,"mbRecordingId":null,"mbReleaseId":null,"mbArtistId":null,"source":"manual","lockedFields":"TITLE","updatedAt":5,"language":"ja"}],
            "lyrics":[{"songId":1,"syncedLrc":"[00:01]x","plain":null,"source":"lrclib","offsetMs":250,"notFound":false,"fetchedAt":4}],
            "artists":[{"artistKey":"lamp","imagePath":null,"spotifyUrl":null,"youtubeMusicUrl":null,"mbArtistId":null,"wikidataId":null,"updatedAt":9,"picked":true}],
            "settings":{"theme_mode":"DARK"},"avatar":null,"somethingNewer":{"a":1}}"""
        val read = read(zip("backup.json" to json.toByteArray()))
        assertEquals(5, read.playlists.single().coverPattern)
        assertEquals("ja", read.overlays.single().language)
        assertEquals(250L, read.lyrics.single().offsetMs)
        assertTrue(read.artists.single().picked)
        assertEquals("DARK", read.settings["theme_mode"])
    }

    @Test fun otherFiles_areRefused() {
        fun refused(bytes: ByteArray, says: String) = assertTrue(assertThrows(BackupException::class.java) { read(bytes) }.message!!.contains(says))
        refused("hello".toByteArray(), "isn't a backup")
        refused(ByteArray(0), "isn't a backup")
        refused(zip("photo.jpg" to ByteArray(3)), "isn't a backup")
        refused(zip("backup.json" to "{".toByteArray()), "isn't a backup")
        refused(zip("backup.json" to """{"format":2,"createdAt":1}""".toByteArray()), "newer")
    }

    @Test fun aCutBackup_isRefused() {
        val cover = folder.newFile("c.jpg").apply { writeBytes(ByteArray(5_000) { (it * 31).toByte() }) }
        val whole = written(backup(cover.path))
        assertThrows(BackupException::class.java) { read(whole.copyOf(whole.size / 2)) }
        val noImages = zip("backup.json" to """{"format":1,"createdAt":1,"avatar":"images/0"}""".toByteArray())
        assertTrue(assertThrows(BackupException::class.java) { read(noImages) }.message!!.contains("incomplete"))
    }

    @Test fun anEntryNeverLeavesItsFolder_andNoImageIsAPath() {
        val images = folder.newFolder("in")
        val json = """{"format":1,"createdAt":1}""".toByteArray()
        read(zip("backup.json" to json, "images/../../evil" to ByteArray(1), "../evil" to ByteArray(1)), images)
        assertFalse(File(folder.root, "evil").exists()); assertEquals(0, images.listFiles()!!.size)
        val path = """{"format":1,"createdAt":1,"avatar":"/data/secret"}""".toByteArray()
        assertThrows(BackupException::class.java) { read(zip("backup.json" to path), images) }
    }

    @Test fun songsAreFound_byFile_byName_orByLook_andOneIsNeverTwoOthers() {
        fun s(id: Long, path: String, title: String, artist: String, ms: Int) = SongData(id, title, artist, "", path, ms, "", null)
        val library = listOf(
            s(11, "/m/a.mp3", "A", "Lamp", 60_000), s(12, "/other/b.mp3", "B", "Lamp", 90_000),
            s(13, "/m/new name.mp3", "Yume Utsutsu", "Lamp", 120_000),
        )
        val found = findSongs(
            listOf(
                BackupSong(1, "/m/a.mp3", "A", "Lamp", null, 60_000), BackupSong(2, "/m/b.mp3", "B", "Lamp", null, 90_000),
                BackupSong(3, "/m/y.mp3", "Yume Utsutsu", "Lamp", null, 120_000), BackupSong(4, "/m/z.mp3", "A", "Lamp", null, 60_000),
            ),
            library,
        )
        assertEquals(mapOf(1L to 11L, 2L to 12L, 3L to 13L), found)
    }

    @Test fun theSameFileNameOfAnotherAlbum_isAnotherSong() {
        fun s(id: Long, path: String, title: String) = SongData(id, title, "Lamp", "", path, 60_000, "", null)
        fun b(id: Long, path: String, title: String) = BackupSong(id, path, title, "Lamp", null, 60_000)
        val library = listOf(s(11, "/x/one/01.mp3", "Yume Utsutsu"), s(12, "/x/two/01.mp3", "Sachiko"))
        assertEquals(mapOf(1L to 12L), findSongs(listOf(b(1, "/m/two/01.mp3", "Sachiko")), library))
        assertTrue(findSongs(listOf(b(1, "/m/three/01.mp3", "Hirogaru Namida")), library).isEmpty())
        // Whoever has the very same file comes first, whatever the order.
        assertEquals(mapOf(2L to 11L), findSongs(listOf(b(1, "/m/01.mp3", "Yume Utsutsu"), b(2, "/x/one/01.mp3", "Yume Utsutsu")), library))
    }

    @Test fun songsOfNoKnownFile_keepTheirId_onlyInTheSameLibrary() {
        fun s(id: Long, name: String) = SongData(id, name, "Lamp", "", "/m/$name.mp3", 60_000, "", null)
        val b = backup().copy(songs = listOf(BackupSong(1, "/m/A.mp3", "A", "Lamp", null, 60_000)))
        assertEquals(setOf(1L, 2L), b.songIds())
        assertEquals(mapOf(1L to 1L, 2L to 2L), b.placesIn(listOf(s(1, "A"), s(9, "X"))))
        // Another phone, even if it has a song with that id.
        assertEquals(mapOf(1L to 50L), b.placesIn(listOf(s(50, "A"), s(2, "X"))))
        // Found by its look only: the ids say nothing about this library.
        assertEquals(mapOf(1L to 1L), b.placesIn(listOf(SongData(1, "A", "Lamp", "", "/other/x.mp3", 60_000, "", null))))
    }

    @Test fun onAnotherPhone_theDataFollowsItsSongs_andTheRestIsLeftOut() {
        val b = backup().forSongs(mapOf(2L to 20L))
        assertEquals(listOf(PlaylistSongEntity(7, 20, 0)), b.playlistSongs)
        assertEquals(1, b.playlists.size)
        assertTrue(b.favorites.isEmpty()); assertTrue(b.overlays.isEmpty())
        assertEquals(listOf(PlayEventEntity(0, 20, 200)), b.plays)
        assertEquals(listOf(ListeningTimeEntity(20_000, 20, 700)), b.listening)
        assertEquals(20L, b.lyrics.single().songId)
    }
}
