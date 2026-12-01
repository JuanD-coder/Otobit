package com.juandev.otobit.data.repository

import com.juandev.otobit.core.lyrics.parseLrc
import com.juandev.otobit.core.lyrics.pickBestCandidate
import com.juandev.otobit.data.local.db.LyricsDao
import com.juandev.otobit.data.local.db.LyricsEntity
import com.juandev.otobit.data.remote.LrclibClient
import com.juandev.otobit.domain.model.Lyrics
import com.juandev.otobit.domain.model.LyricsCandidate
import com.juandev.otobit.domain.model.SongData
import com.juandev.otobit.domain.repository.LyricsRepository
import javax.inject.Inject

class LyricsRepositoryImpl @Inject constructor(
    private val lyricsDao: LyricsDao,
    private val lrclib: LrclibClient,
) : LyricsRepository {

    override suspend fun lyricsFor(song: SongData): Lyrics? {
        val cached = lyricsDao.get(song.id)
        if (cached != null && !cached.notFound) return cached.toLyrics()
        if (cached != null && System.currentTimeMillis() - cached.fetchedAt < RETRY_MISS_AFTER_MS) return null

        val durationSec = song.duration / 1000.0
        val artist = song.knownArtist
        // Without a real artist the exact lookup cannot match: go straight to searching by title.
        val found = artist?.let { lrclib.get(song.title, it, song.album, durationSec) }
            ?.takeIf { !it.instrumental && (it.syncedLrc != null || it.plain != null) }
            ?: pickBestCandidate(lrclib.search(title = song.title, artist = artist), durationSec)
            ?: pickBestCandidate(lrclib.search(query = listOfNotNull(artist, song.title).joinToString(" ")), durationSec)

        if (found == null) {
            lyricsDao.upsert(LyricsEntity(song.id, null, null, SOURCE, notFound = true, fetchedAt = System.currentTimeMillis()))
            return null
        }
        return choose(song.id, found, keepOffset = cached?.offsetMs ?: 0L)
    }

    override suspend fun search(query: String): List<LyricsCandidate> =
        lrclib.search(query = query).filter { !it.instrumental && (it.syncedLrc != null || it.plain != null) }

    override suspend fun choose(songId: Long, candidate: LyricsCandidate): Lyrics =
        choose(songId, candidate, keepOffset = 0L)

    private suspend fun choose(songId: Long, candidate: LyricsCandidate, keepOffset: Long): Lyrics {
        val entity = LyricsEntity(
            songId = songId,
            syncedLrc = candidate.syncedLrc,
            plain = candidate.plain,
            source = SOURCE,
            offsetMs = keepOffset,
            notFound = false,
            fetchedAt = System.currentTimeMillis(),
        )
        lyricsDao.upsert(entity)
        return entity.toLyrics()
    }

    override suspend fun setOffset(songId: Long, offsetMs: Long) = lyricsDao.setOffset(songId, offsetMs)

    private fun LyricsEntity.toLyrics() = Lyrics(
        songId = songId,
        synced = syncedLrc?.let(::parseLrc).orEmpty(),
        plain = plain,
        source = source,
        offsetMs = offsetMs,
    )

    private companion object {
        const val SOURCE = "LRCLIB"
        const val RETRY_MISS_AFTER_MS = 7L * 24 * 60 * 60 * 1000
    }
}
