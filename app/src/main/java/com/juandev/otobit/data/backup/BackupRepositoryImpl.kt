package com.juandev.otobit.data.backup

import android.content.Context
import android.net.Uri
import androidx.room.withTransaction
import coil3.SingletonImageLoader
import com.juandev.otobit.data.files.copyToFileAtomically
import com.juandev.otobit.data.local.datastore.AppSettingsLocalDataSource
import com.juandev.otobit.data.local.db.OtobitDatabase
import com.juandev.otobit.data.local.db.toSongData
import com.juandev.otobit.data.repository.coverFileName
import com.juandev.otobit.domain.repository.BackupException
import com.juandev.otobit.domain.repository.BackupInfo
import com.juandev.otobit.domain.repository.BackupRepository
import com.juandev.otobit.domain.repository.SongRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.io.IOException
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

class BackupRepositoryImpl @Inject constructor(
    private val db: OtobitDatabase,
    private val settings: AppSettingsLocalDataSource,
    private val songs: SongRepository,
    @ApplicationContext private val context: Context,
) : BackupRepository {

    private val dao get() = db.backupDao()

    override suspend fun create(uri: String): Unit = withContext(Dispatchers.IO) {
        val backup = read()
        // Made whole before the user's file is touched.
        val temp = File.createTempFile("backup", ".zip", context.cacheDir)
        try {
            temp.outputStream().buffered().use { writeBackup(it, backup) }
            // "wt": a file that is replaced by a shorter one keeps nothing of the old.
            val out = context.contentResolver.openOutputStream(Uri.parse(uri), "wt") ?: throw IOException("Cannot write $uri")
            out.use { to -> temp.inputStream().use { it.copyTo(to) } }
        } finally {
            temp.delete()
        }
    }

    override suspend fun inspect(uri: String): BackupInfo = withContext(Dispatchers.IO) {
        val b = readBackup(open(uri), null)
        BackupInfo(b.createdAt, b.playlists.size, b.favorites.size, b.overlays.size, b.plays.size)
    }

    override suspend fun restore(uri: String): Int = withContext(Dispatchers.IO) {
        val staged = File.createTempFile("restore", "", context.cacheDir).apply { delete(); mkdirs() }
        try {
            val backup = readBackup(open(uri), staged)
            songs.refreshLibrary()
            val library = dao.songs().map { it.toSongData() }
            val ids = findSongs(backup.songs, library)
            if (backup.songs.isNotEmpty() && ids.isEmpty()) throw BackupException("None of the songs in this backup are in your library")
            // The user can't stop it halfway from here on.
            withContext(NonCancellable) { apply(backup.forSongs(ids), staged) }
            backup.songs.size - ids.size
        } finally {
            staged.deleteRecursively()
        }
    }

    private fun open(uri: String) = context.contentResolver.openInputStream(Uri.parse(uri)) ?: throw IOException("Cannot open $uri")

    private suspend fun read(): Backup = db.withTransaction {
        val backup = Backup(
            createdAt = System.currentTimeMillis(),
            playlists = dao.playlists(), playlistSongs = dao.playlistSongs(), favorites = dao.favorites(), plays = dao.plays(),
            listening = dao.listening(), overlays = dao.overlays(), lyrics = dao.lyrics(), artists = dao.artists(),
            settings = settings.snapshot(), avatar = settings.profile.first().avatarPath,
        )
        val used = with(backup) {
            playlistSongs.map { it.songId } + favorites.map { it.songId } + plays.map { it.songId } + listening.map { it.songId } +
                overlays.map { it.songId } + lyrics.map { it.songId }
        }.toSet()
        // As the files say it, not as the user edited it: that is how they are found again.
        backup.copy(songs = dao.songs().filter { it.id in used }.map { s ->
            val song = s.toSongData()
            BackupSong(s.id, s.data, s.title, song.knownArtist, s.album.ifBlank { null }, s.durationMs.toLong())
        })
    }

    private suspend fun apply(backup: Backup, staged: File) {
        val now = System.currentTimeMillis()
        val old = HashSet<String>()
        val added = HashSet<String>()
        /** Never over a file that is there: until the rows are in, the old ones are still in use. */
        fun add(entry: String, folder: String, name: String): String {
            val target = File(File(context.filesDir, folder), name)
            imageFile(staged, entry).inputStream().copyToFileAtomically(target)
            return target.absolutePath.also { added += it }
        }
        try {
            db.withTransaction {
                dao.playlists().mapNotNullTo(old) { it.coverUri }
                dao.overlays().mapNotNullTo(old) { it.coverPath }
                dao.artists().mapNotNullTo(old) { it.imagePath }
                dao.clearPlaylists(); dao.clearPlaylistSongs(); dao.clearFavorites(); dao.clearPlays()
                dao.clearListening(); dao.clearOverlays(); dao.clearLyrics(); dao.clearArtists()
                val playlistIds = backup.playlists.associate { p ->
                    // A new id, never used before: so is the name of its cover.
                    val id = dao.insertPlaylist(p.copy(id = 0, coverUri = null))
                    p.coverUri?.let { db.playlistDao().setCover(id, add(it, "playlist_covers", "$id.jpg"), p.coverPattern) }
                    p.id to id
                }
                dao.insertPlaylistSongs(backup.playlistSongs.mapNotNull { e -> playlistIds[e.playlistId]?.let { e.copy(playlistId = it) } })
                dao.insertFavorites(backup.favorites)
                dao.insertPlays(backup.plays)
                backup.listening.forEach { dao.addListening(it.day, it.songId, it.ms) }
                dao.insertOverlays(backup.overlays.map { o -> o.copy(coverPath = o.coverPath?.let { add(it, "covers", coverFileName(o.songId, now)) }) })
                dao.insertLyrics(backup.lyrics)
                // Looked up again when there is a network: what else is known about them isn't in the backup.
                dao.insertArtists(backup.artists.distinctBy { it.artistKey }.mapIndexed { i, a ->
                    a.copy(imagePath = a.imagePath?.let { add(it, "artists", "restored-$now-$i.jpg") }, updatedAt = 0)
                })
            }
        } catch (e: Exception) {
            added.forEach { File(it).delete() }
            throw e
        }
        val avatar = File(File(context.filesDir, "profile"), "avatar.jpg")
        // The rest is in by now: a picture that can't be written doesn't make the restore fail.
        backup.avatar?.let { runCatching { imageFile(staged, it).inputStream().copyToFileAtomically(avatar) } }
        settings.restore(backup.settings, avatar.absolutePath.takeIf { backup.avatar != null && avatar.exists() })
        if (backup.avatar == null) avatar.delete()
        old.filter { it !in added && it.startsWith(context.filesDir.absolutePath) }.forEach { File(it).delete() }
        // Covers keep their address when what is behind it changes.
        runCatching { SingletonImageLoader.get(context).memoryCache?.clear() }
    }
}
