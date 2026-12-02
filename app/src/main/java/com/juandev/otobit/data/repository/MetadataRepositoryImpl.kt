package com.juandev.otobit.data.repository

import android.content.Context
import com.juandev.otobit.data.files.copyToFileAtomically
import com.juandev.otobit.data.local.db.SongMetadataDao
import com.juandev.otobit.data.local.db.toEntity
import com.juandev.otobit.data.local.db.toOverlay
import com.juandev.otobit.domain.model.MetadataField
import com.juandev.otobit.domain.model.MetadataOverlay
import com.juandev.otobit.domain.model.merged
import com.juandev.otobit.domain.repository.MetadataRepository
import coil3.SingletonImageLoader
import com.juandev.otobit.domain.repository.hasNothing
import com.juandev.otobit.domain.repository.withArtistRestored
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject

class MetadataRepositoryImpl @Inject constructor(
    private val dao: SongMetadataDao,
    @ApplicationContext private val context: Context,
) : MetadataRepository {

    private val coversDir get() = File(context.filesDir, "covers")

    /** Read-merge-write steps run one at a time, so a manual save and an automatic apply never overwrite each other. */
    private val writes = Mutex()

    override fun observeOverlay(songId: Long): Flow<MetadataOverlay?> = dao.observe(songId).map { it?.toOverlay() }

    override suspend fun allOverlays(): List<MetadataOverlay> = dao.observeAll().first().map { it.toOverlay() }

    override suspend fun save(patch: MetadataOverlay, manual: Boolean) {
        writes.withLock {
            val merged = dao.get(patch.songId)?.toOverlay().merged(patch, manual, System.currentTimeMillis())
            dao.upsert(merged.toEntity())
        }
    }

    override suspend fun restoreArtist(songId: Long, expected: String, artist: String?, locked: Boolean): Boolean = writes.withLock {
        val next = dao.get(songId)?.toOverlay().withArtistRestored(expected, artist, locked, System.currentTimeMillis()) ?: return@withLock false
        if (next.hasNothing()) dao.delete(songId) else dao.upsert(next.toEntity())
        true
    }

    override suspend fun reset(songId: Long) {
        writes.withLock { dao.delete(songId) }
        withContext(Dispatchers.IO) { deleteCovers(coversDir, songId, keep = null) }
        forgetMediaStoreArt()
    }

    override suspend fun clearCover(songId: Long) {
        writes.withLock {
            val old = dao.get(songId)?.toOverlay() ?: return@withLock
            dao.upsert(old.copy(coverPath = null, lockedFields = old.lockedFields - MetadataField.COVER, updatedAt = System.currentTimeMillis()).toEntity())
        }
        withContext(Dispatchers.IO) { deleteCovers(coversDir, songId, keep = null) }
        forgetMediaStoreArt()
    }

    /**
     * Without an overlay the cover is the MediaStore album-art URI, which keeps its address when the file's tags change:
     * Coil would keep showing the bytes it loaded before.
     */
    private fun forgetMediaStoreArt() {
        // Best effort: a missing image loader (unit tests) must not fail the edit.
        runCatching { SingletonImageLoader.get(context).memoryCache?.clear() }
    }

    override suspend fun setLockedFields(songId: Long, locked: Set<MetadataField>) {
        writes.withLock {
            val old = dao.get(songId)?.toOverlay() ?: MetadataOverlay(songId)
            dao.upsert(old.copy(lockedFields = locked, updatedAt = System.currentTimeMillis()).toEntity())
        }
    }

    override suspend fun setCoverFromFile(songId: Long, image: File) {
        // A new file name per cover: Coil and the color extractor cache by path, so reusing one would keep the old image.
        val target = File(coversDir, coverFileName(songId, System.currentTimeMillis()))
        withContext(Dispatchers.IO) { image.inputStream().copyToFileAtomically(target) }
        save(MetadataOverlay(songId, coverPath = target.absolutePath), manual = true)
        withContext(Dispatchers.IO) { deleteCovers(coversDir, songId, keep = target) }
    }
}

internal fun coverFileName(songId: Long, now: Long) = "$songId-$now.jpg"

/** Deletes the song's cover files in [dir] (also the old unversioned `<id>.jpg`) except [keep]. */
internal fun deleteCovers(dir: File, songId: Long, keep: File?) {
    val mine = Regex("""$songId(-\d+)?\.jpg""")
    dir.listFiles()?.filter { mine.matches(it.name) && it.absolutePath != keep?.absolutePath }?.forEach { it.delete() }
}
