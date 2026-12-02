package com.juandev.otobit.data.local.db

import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MigrationAndGroupsTest {

    @get:Rule
    val helper = MigrationTestHelper(InstrumentationRegistry.getInstrumentation(), OtobitDatabase::class.java)

    @Test
    fun migrate1To2_keepsSongs_andDefaultsAlbumColumns() {
        helper.createDatabase(DB, 1).apply {
            execSQL("INSERT INTO songs (id, title, artist, displayName, data, durationMs, uri, artworkUri) VALUES (1, 'kept', 'a', 'kept.mp3', '/m/kept.mp3', 1000, 'content://x/1', NULL)")
            close()
        }

        val db = helper.runMigrationsAndValidate(DB, 2, true)

        db.query("SELECT title, album, albumId FROM songs WHERE id = 1").use { c ->
            c.moveToFirst()
            assertEquals("kept", c.getString(0))
            assertEquals("", c.getString(1))
            assertEquals(0L, c.getLong(2))
        }
    }

    @Test
    fun migrate2To3_keepsSongs_andAddsEmptyPlaylistTables() {
        helper.createDatabase(DB, 2).apply {
            execSQL("INSERT INTO songs (id, title, artist, displayName, data, durationMs, uri, artworkUri, album, albumId) VALUES (1, 'kept', 'a', 'kept.mp3', '/m/kept.mp3', 1000, 'content://x/1', NULL, 'Al', 5)")
            close()
        }

        val db = helper.runMigrationsAndValidate(DB, 3, true)

        db.query("SELECT album FROM songs WHERE id = 1").use { c -> c.moveToFirst(); assertEquals("Al", c.getString(0)) }
        db.query("SELECT COUNT(*) FROM playlists").use { c -> c.moveToFirst(); assertEquals(0, c.getInt(0)) }
        db.query("SELECT COUNT(*) FROM playlist_songs").use { c -> c.moveToFirst(); assertEquals(0, c.getInt(0)) }
    }

    @Test
    fun migrate3To4_keepsPlaylists_andAddsAnEmptyLyricsCache() {
        helper.createDatabase(DB, 3).apply {
            execSQL("INSERT INTO playlists (id, name, createdAt) VALUES (1, 'Night', 0)")
            close()
        }

        val db = helper.runMigrationsAndValidate(DB, 4, true)

        db.query("SELECT name FROM playlists WHERE id = 1").use { c -> c.moveToFirst(); assertEquals("Night", c.getString(0)) }
        db.query("SELECT COUNT(*) FROM lyrics").use { c -> c.moveToFirst(); assertEquals(0, c.getInt(0)) }
    }

    @Test
    fun migrate4To5_keepsRows_defaultsDateAdded_andAddsEmptyListeningTables() {
        helper.createDatabase(DB, 4).apply {
            execSQL("INSERT INTO songs (id, title, artist, displayName, data, durationMs, uri, artworkUri, album, albumId) VALUES (1, 'kept', 'a', 'kept.mp3', '/m/kept.mp3', 1000, 'content://x/1', NULL, 'Al', 5)")
            execSQL("INSERT INTO playlists (id, name, createdAt) VALUES (1, 'Night', 0)")
            execSQL("INSERT INTO lyrics (songId, plain, source, notFound, fetchedAt) VALUES (1, 'la', 'lrclib', 0, 0)")
            close()
        }

        val db = helper.runMigrationsAndValidate(DB, 5, true)

        db.query("SELECT title, dateAddedSec FROM songs WHERE id = 1").use { c ->
            c.moveToFirst()
            assertEquals("kept", c.getString(0))
            assertEquals(0L, c.getLong(1))
        }
        db.query("SELECT name FROM playlists WHERE id = 1").use { c -> c.moveToFirst(); assertEquals("Night", c.getString(0)) }
        db.query("SELECT COUNT(*) FROM lyrics").use { c -> c.moveToFirst(); assertEquals(1, c.getInt(0)) }
        db.query("SELECT COUNT(*) FROM favorites").use { c -> c.moveToFirst(); assertEquals(0, c.getInt(0)) }
        db.query("SELECT COUNT(*) FROM play_events").use { c -> c.moveToFirst(); assertEquals(0, c.getInt(0)) }
    }

    @Test
    fun migrate5To6_keepsPlaylists_withNullCoverFields() {
        helper.createDatabase(DB, 5).apply {
            execSQL("INSERT INTO playlists (id, name, createdAt) VALUES (1, 'Night', 7)")
            execSQL("INSERT INTO playlist_songs (playlistId, songId, position) VALUES (1, 4, 0)")
            close()
        }

        val db = helper.runMigrationsAndValidate(DB, 6, true)

        db.query("SELECT name, createdAt, coverUri, coverPattern FROM playlists WHERE id = 1").use { c ->
            c.moveToFirst()
            assertEquals("Night", c.getString(0))
            assertEquals(7L, c.getLong(1))
            assertEquals(true, c.isNull(2))
            assertEquals(true, c.isNull(3))
        }
        db.query("SELECT COUNT(*) FROM playlist_songs").use { c -> c.moveToFirst(); assertEquals(1, c.getInt(0)) }
    }

    @Test
    fun migrate6To7_keepsUserData_addsNullableSongColumns_andEmptyMetadataTables() {
        helper.createDatabase(DB, 6).apply {
            execSQL("INSERT INTO songs (id, title, artist, displayName, data, durationMs, uri, artworkUri, album, albumId) VALUES (1, 'kept', 'a', 'kept.mp3', '/m/kept.mp3', 1000, 'content://x/1', NULL, 'Al', 5)")
            execSQL("INSERT INTO playlists (id, name, createdAt) VALUES (1, 'Night drive', 7)")
            execSQL("INSERT INTO playlist_songs (playlistId, songId, position) VALUES (1, 1, 0)")
            execSQL("INSERT INTO favorites (songId, addedAt) VALUES (1, 9)")
            execSQL("INSERT INTO play_events (songId, playedAt) VALUES (1, 11)")
            execSQL("INSERT INTO lyrics (songId, plain, source, notFound, fetchedAt) VALUES (1, 'la', 'lrclib', 0, 0)")
            close()
        }

        val db = helper.runMigrationsAndValidate(DB, 7, true)

        db.query("SELECT title, album, year, trackNumber FROM songs WHERE id = 1").use { c ->
            c.moveToFirst()
            assertEquals("kept", c.getString(0))
            assertEquals("Al", c.getString(1))
            assertEquals(true, c.isNull(2))
            assertEquals(true, c.isNull(3))
        }
        db.query("SELECT name FROM playlists WHERE id = 1").use { c -> c.moveToFirst(); assertEquals("Night drive", c.getString(0)) }
        db.query("SELECT COUNT(*) FROM playlist_songs").use { c -> c.moveToFirst(); assertEquals(1, c.getInt(0)) }
        db.query("SELECT addedAt FROM favorites WHERE songId = 1").use { c -> c.moveToFirst(); assertEquals(9L, c.getLong(0)) }
        db.query("SELECT playedAt FROM play_events WHERE songId = 1").use { c -> c.moveToFirst(); assertEquals(11L, c.getLong(0)) }
        db.query("SELECT plain FROM lyrics WHERE songId = 1").use { c -> c.moveToFirst(); assertEquals("la", c.getString(0)) }
        db.query("SELECT COUNT(*) FROM song_metadata_overlay").use { c -> c.moveToFirst(); assertEquals(0, c.getInt(0)) }
        db.query("SELECT COUNT(*) FROM artist_profile").use { c -> c.moveToFirst(); assertEquals(0, c.getInt(0)) }
    }

    @Test
    fun migrate7To8_keepsEdits_addsTheLanguage_andLooksArtistsUpAgain() {
        helper.createDatabase(DB, 7).apply {
            execSQL("INSERT INTO song_metadata_overlay (songId, title, artist, source, lockedFields, updatedAt) VALUES (1, 'T', 'aiko', 'manual', 'TITLE,ARTIST', 5)")
            execSQL("INSERT INTO artist_profile (artistKey, imagePath, spotifyUrl, updatedAt) VALUES ('aiko', '/old.jpg', 'u', 99)")
            close()
        }

        val db = helper.runMigrationsAndValidate(DB, 8, true)

        db.query("SELECT title, artist, lockedFields, updatedAt, language FROM song_metadata_overlay WHERE songId = 1").use { c ->
            c.moveToFirst()
            assertEquals(listOf("T", "aiko", "TITLE,ARTIST", "5"), (0..3).map { c.getString(it) })
            assertEquals(true, c.isNull(4))
        }
        db.query("SELECT imagePath, spotifyUrl, updatedAt FROM artist_profile WHERE artistKey = 'aiko'").use { c ->
            c.moveToFirst()
            assertEquals("/old.jpg", c.getString(0)); assertEquals("u", c.getString(1)); assertEquals(0L, c.getLong(2))
        }
    }

    @Test
    fun migrate8To9_countsThePlaysSoFarAsListeningTime_andKeepsArtists() {
        val noon = java.time.LocalDate.of(2026, 11, 30).atTime(12, 0).atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
        helper.createDatabase(DB, 8).apply {
            execSQL("INSERT INTO songs (id, title, artist, displayName, data, durationMs, uri) VALUES (1, 'T', 'A', 'd', 'p', 200000, 'u')")
            execSQL("INSERT INTO play_events (songId, playedAt) VALUES (1, $noon), (1, ${noon + 1000}), (9, $noon)")
            execSQL("INSERT INTO artist_profile (artistKey, imagePath, updatedAt) VALUES ('aiko', '/a.jpg', 99)")
            close()
        }

        val db = helper.runMigrationsAndValidate(DB, 9, true)

        db.query("SELECT day, songId, ms FROM listening_time").use { c ->
            assertEquals(1, c.count)
            c.moveToFirst()
            assertEquals(listOf(java.time.LocalDate.of(2026, 11, 30).toEpochDay(), 1L, 400_000L), (0..2).map { c.getLong(it) })
        }
        db.query("SELECT imagePath, updatedAt, picked FROM artist_profile").use { c ->
            c.moveToFirst()
            assertEquals("/a.jpg", c.getString(0)); assertEquals(99L, c.getLong(1)); assertEquals(0, c.getInt(2))
        }
    }

    @Test
    fun listeningTime_addsUpPerDayAndSong() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), OtobitDatabase::class.java).build()
        val dao = db.listeningDao()
        dao.addListening(10, 1, 5); dao.addListening(10, 1, 7); dao.addListening(10, 2, 1); dao.addListening(11, 1, 3)
        assertEquals(listOf(DayMs(10, 13), DayMs(11, 3)), dao.observeListening().first())
        db.close()
    }

    @Test
    fun artistAndAlbumQueries_groupAndFilterTheLibrary() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), OtobitDatabase::class.java).build()
        val dao = db.songDao()
        dao.sync(
            listOf(
                song(1, "b-song", artist = "Lamp", album = "Ribbon", albumId = 10),
                song(2, "a-song", artist = "Lamp", album = "Ribbon", albumId = 10),
                song(3, "c-song", artist = "aiko", album = "Kanojo", albumId = 20),
            )
        )

        assertEquals(listOf(ArtistRow("aiko", 1, null), ArtistRow("Lamp", 2, null)), dao.observeArtists().first())
        assertEquals(listOf("Kanojo" to 1, "Ribbon" to 2), dao.observeAlbums().first().map { it.title to it.songCount })
        assertEquals(listOf("a-song", "b-song"), dao.observeByAlbum(10).first().map { it.title })
        assertEquals(listOf(3L), dao.observeByArtist("aiko").first().map { it.id })
        db.close()
    }

    private fun song(id: Long, title: String, artist: String, album: String, albumId: Long) = SongEntity(
        id = id, title = title, artist = artist, displayName = "$title.mp3", data = "/m/$title.mp3",
        durationMs = 1_000, uri = "content://x/$id", artworkUri = null, album = album, albumId = albumId,
    )

    private companion object {
        const val DB = "migration-test"
    }
}
