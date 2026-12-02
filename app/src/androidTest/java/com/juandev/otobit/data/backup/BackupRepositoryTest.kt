package com.juandev.otobit.data.backup

import android.content.Context
import android.net.Uri
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.juandev.otobit.data.local.datastore.AppSettingsLocalDataSource
import com.juandev.otobit.data.local.db.ArtistProfileEntity
import com.juandev.otobit.data.local.db.FavoriteEntity
import com.juandev.otobit.data.local.db.LyricsEntity
import com.juandev.otobit.data.local.db.OtobitDatabase
import com.juandev.otobit.data.local.db.PlayEventEntity
import com.juandev.otobit.data.local.db.PlaylistEntity
import com.juandev.otobit.data.local.db.SongEntity
import com.juandev.otobit.data.local.db.SongMetadataEntity
import com.juandev.otobit.domain.model.ReadingMode
import com.juandev.otobit.domain.repository.BackupException
import com.juandev.otobit.domain.repository.SongRepository
import java.io.File
import java.lang.reflect.Proxy
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class BackupRepositoryTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val settings = AppSettingsLocalDataSource(context)
    private val file = File(context.cacheDir, "test-backup.zip")
    private val uri = Uri.fromFile(file).toString()
    private lateinit var db: OtobitDatabase
    private lateinit var backups: BackupRepositoryImpl

    @Before fun setUp() = runBlocking {
        db = Room.inMemoryDatabaseBuilder(context, OtobitDatabase::class.java).build()
        // Only the refresh is used, and the test stores the songs itself.
        val songs = Proxy.newProxyInstance(javaClass.classLoader, arrayOf(SongRepository::class.java)) { _, _, _ -> Unit } as SongRepository
        backups = BackupRepositoryImpl(db, settings, songs, context)
        settings.restore(emptyMap(), null)
    }

    @After fun tearDown() {
        db.close()
        file.delete()
        runBlocking { settings.restore(emptyMap(), null) }
    }

    private fun song(id: Long, name: String) = SongEntity(id, name, "artist $name", "$name.mp3", "/m/$name.mp3", 60_000, "content://x/$id", null)

    private fun image(folder: String, name: String, vararg bytes: Byte) =
        File(File(context.filesDir, folder).apply { mkdirs() }, name).apply { writeBytes(bytes) }.absolutePath

    private suspend fun fill(id: Long) {
        val playlist = db.playlistDao().insertPlaylist(PlaylistEntity(name = "Night", createdAt = 1, coverPattern = null))
        db.playlistDao().setCover(playlist, image("playlist_covers", "$playlist.jpg", 1), null)
        db.playlistDao().addSong(playlist, id)
        db.listeningDao().addFavorite(FavoriteEntity(id, 5))
        db.listeningDao().insertPlayEvent(PlayEventEntity(songId = id, playedAt = 6))
        db.listeningDao().addListening(20_000, id, 700)
        db.lyricsDao().upsert(LyricsEntity(id, "[00:01]x", null, "lrclib", 250, false, 4))
        db.songMetadataDao().upsert(SongMetadataEntity(id, "Edited", null, null, null, null, null, null, null, image("covers", "$id.jpg", 2), null, null, null, "manual", "TITLE", 5))
        db.artistProfileDao().upsert(ArtistProfileEntity("artist a", image("artists", "a.jpg", 3), null, null, null, "Q1", 99, true))
        settings.setReadingMode(ReadingMode.KATAKANA)
        settings.updateProfile { it.copy(name = "Me", avatarPath = image("profile", "avatar.jpg", 4)) }
    }

    @Test fun whatIsSaved_comesBack_onAnotherPhone_inPlaceOfWhatIsThere() = runBlocking {
        db.songDao().sync(listOf(song(1, "a")))
        fill(1)
        backups.create(uri)
        // Another phone: the song has another id, and there are other things.
        db.songDao().sync(listOf(song(50, "a"), song(51, "b")))
        val other = db.playlistDao().insertPlaylist(PlaylistEntity(name = "Other", createdAt = 1))
        db.playlistDao().addSong(other, 51)
        db.listeningDao().addFavorite(FavoriteEntity(51, 5))
        val oldCover = File(db.backupDao().overlays().single().coverPath!!)
        settings.restore(emptyMap(), null)

        assertEquals(0, backups.restore(uri))

        val playlist = db.playlistDao().observePlaylists().first().single()
        assertEquals("Night", playlist.name)
        assertEquals(listOf(50L), db.playlistDao().observeSongs(playlist.id).first().map { it.id })
        assertArrayEquals(byteArrayOf(1), File(playlist.coverUri!!).readBytes())
        assertEquals(listOf(50L), db.listeningDao().observeFavoriteIds().first())
        assertEquals(listOf(50L to 6L), db.backupDao().plays().map { it.songId to it.playedAt })
        assertEquals(700L, db.backupDao().listening().single { it.songId == 50L }.ms)
        assertEquals(250L, db.lyricsDao().get(50)!!.offsetMs)
        val overlay = db.backupDao().overlays().single()
        assertEquals("Edited", overlay.title); assertEquals(50L, overlay.songId)
        assertArrayEquals(byteArrayOf(2), File(overlay.coverPath!!).readBytes())
        assertFalse(oldCover.exists())
        val artist = db.backupDao().artists().single()
        assertArrayEquals(byteArrayOf(3), File(artist.imagePath!!).readBytes()); assertTrue(artist.picked)
        assertEquals(ReadingMode.KATAKANA, settings.readingMode.first())
        val profile = settings.profile.first()
        assertEquals("Me", profile.name)
        assertArrayEquals(byteArrayOf(4), File(profile.avatarPath!!).readBytes())
    }

    @Test fun restoredTwice_isTheSame() = runBlocking {
        db.songDao().sync(listOf(song(1, "a")))
        fill(1)
        backups.create(uri)
        backups.restore(uri); backups.restore(uri)
        assertEquals(1, db.backupDao().plays().size)
        assertEquals(700L, db.backupDao().listening().single().ms)
        assertArrayEquals(byteArrayOf(1), File(db.playlistDao().observePlaylists().first().single().coverUri!!).readBytes())
        assertArrayEquals(byteArrayOf(2), File(db.backupDao().overlays().single().coverPath!!).readBytes())
    }

    @Test fun aRestoreThatCanNotBeDone_changesNothing() = runBlocking {
        db.songDao().sync(listOf(song(1, "a")))
        fill(1)
        backups.create(uri)
        val whole = file.readBytes()
        val before = db.backupDao().run { listOf(playlists(), playlistSongs(), favorites(), plays(), listening(), overlays(), lyrics(), artists()) }
        fun refused() { assertThrows(BackupException::class.java) { runBlocking { backups.restore(uri) } } }
        file.writeBytes(whole.copyOf(whole.size / 2)); refused()
        file.writeBytes("not a backup".toByteArray()); refused()
        file.writeBytes(whole)
        db.songDao().sync(listOf(song(9, "nothing alike")))
        refused()
        assertEquals(before, db.backupDao().run { listOf(playlists(), playlistSongs(), favorites(), plays(), listening(), overlays(), lyrics(), artists()) })
        assertTrue(File(settings.profile.first().avatarPath!!).exists())
        assertTrue(context.cacheDir.listFiles()!!.none { it.name.startsWith("restore") || it.name.startsWith("backup") })
    }

    @Test fun songsThatAreNotHere_areCounted_andTheirDataLeftOut() = runBlocking {
        db.songDao().sync(listOf(song(1, "a"), song(2, "zzz")))
        fill(1)
        db.listeningDao().addFavorite(FavoriteEntity(2, 5))
        backups.create(uri)
        // Another phone, where nothing has the same id.
        db.songDao().sync(listOf(song(50, "a")))
        assertEquals(1, backups.restore(uri))
        assertEquals(listOf(50L), db.listeningDao().observeFavoriteIds().first())
        val info = backups.inspect(uri)
        assertEquals(listOf(1, 2, 1, 1), listOf(info.playlists, info.favorites, info.edited, info.plays))
    }

    @Test fun songsThatAreAway_keepTheirData_onTheSamePhone() = runBlocking {
        // Song 1 is on a card that is out while the backup is made: nothing in it says which file that is.
        db.songDao().sync(listOf(song(1, "a"), song(2, "zzz")))
        fill(1)
        db.listeningDao().addFavorite(FavoriteEntity(2, 5))
        db.songDao().sync(listOf(song(2, "zzz")))
        backups.create(uri)
        assertEquals(1, backups.restore(uri)) // still out, and said so
        db.songDao().sync(listOf(song(1, "a"), song(2, "zzz")))
        assertEquals(0, backups.restore(uri)) // in again
        assertEquals(setOf(1L, 2L), db.listeningDao().observeFavoriteIds().first().toSet())
        assertEquals(1L, db.backupDao().playlistSongs().single().songId)
        assertEquals("Edited", db.backupDao().overlays().single { it.songId == 1L }.title)
        assertEquals(250L, db.lyricsDao().get(1)!!.offsetMs)
    }

    @Test fun aBackupThatKnowsNoSong_neverReplacesData() = runBlocking {
        db.songDao().sync(listOf(song(1, "a")))
        fill(1)
        db.songDao().sync(emptyList())
        backups.create(uri)
        assertThrows(BackupException::class.java) { runBlocking { backups.restore(uri) } }
        assertEquals(1L, db.backupDao().favorites().single().songId)
    }

    @Test fun anEmptyApp_makesAnEmptyBackup() = runBlocking {
        backups.create(uri)
        assertEquals(0, backups.restore(uri))
        assertNull(settings.profile.first().avatarPath)
    }
}
