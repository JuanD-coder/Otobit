package com.juandev.otobit.data.repository

import android.content.Context
import com.juandev.otobit.data.local.db.PlaylistDao
import com.juandev.otobit.data.local.db.PlaylistEntity
import com.juandev.otobit.data.local.db.toSongData
import com.juandev.otobit.domain.model.Playlist
import com.juandev.otobit.domain.model.SongData
import com.juandev.otobit.domain.model.collageArtworks
import com.juandev.otobit.domain.repository.PlaylistRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import javax.inject.Inject

class PlaylistRepositoryImpl @Inject constructor(
    private val playlistDao: PlaylistDao,
    @ApplicationContext private val context: Context,
) : PlaylistRepository {

    private fun coverFile(playlistId: Long) = File(File(context.filesDir, "playlist_covers"), "$playlistId.jpg")

    override fun observePlaylists(): Flow<List<Playlist>> =
        combine(playlistDao.observePlaylists(), playlistDao.observeArtworks()) { rows, artworks ->
            val byPlaylist = artworks.groupBy({ it.playlistId }, { it.artworkUri })
            rows.map { Playlist(it.id, it.name, it.songCount, it.coverUri, it.coverPattern, collageArtworks(byPlaylist[it.id].orEmpty())) }
        }

    override fun observeSongs(playlistId: Long): Flow<List<SongData>> =
        playlistDao.observeSongs(playlistId).map { songs -> songs.map { it.toSongData() } }

    override suspend fun create(name: String): Long =
        playlistDao.insertPlaylist(PlaylistEntity(name = name.trim(), createdAt = System.currentTimeMillis()))

    override suspend fun delete(playlistId: Long) {
        playlistDao.deletePlaylist(playlistId)
        withContext(Dispatchers.IO) { coverFile(playlistId).delete() }
    }

    override suspend fun rename(playlistId: Long, name: String) = playlistDao.rename(playlistId, name.trim())

    override suspend fun setCover(playlistId: Long, coverUri: String?, coverPattern: Int?) {
        playlistDao.setCover(playlistId, coverUri, coverPattern)
        // A pattern or the collage replaces the image: drop the copied file too.
        if (coverUri == null) withContext(Dispatchers.IO) { coverFile(playlistId).delete() }
    }

    override suspend fun setCoverImage(playlistId: Long, sourceUri: String) {
        val file = withContext(Dispatchers.IO) {
            val target = coverFile(playlistId).also { it.parentFile?.mkdirs() }
            val input = context.contentResolver.openInputStream(android.net.Uri.parse(sourceUri))
                ?: error("Cannot open $sourceUri")
            // Copy to a temp file first so a failed replace keeps the previous cover intact.
            val temp = File(target.path + ".tmp")
            try {
                input.use { src -> temp.outputStream().use { src.copyTo(it) } }
                if (!temp.renameTo(target)) throw IOException("Cannot replace $target")
            } finally {
                temp.delete()
            }
            target
        }
        playlistDao.setCover(playlistId, file.absolutePath, null)
    }

    override suspend fun reorder(playlistId: Long, songIds: List<Long>) = playlistDao.reorder(playlistId, songIds)

    override suspend fun addSong(playlistId: Long, songId: Long) = playlistDao.addSong(playlistId, songId)

    override suspend fun removeSong(playlistId: Long, songId: Long) = playlistDao.removeSong(playlistId, songId)
}
