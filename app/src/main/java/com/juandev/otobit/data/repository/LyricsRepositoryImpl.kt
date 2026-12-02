package com.juandev.otobit.data.repository

import java.io.IOException
import kotlinx.coroutines.withContext
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.async
import kotlinx.coroutines.Dispatchers
import com.juandev.otobit.domain.model.ReadingMode
import com.juandev.otobit.core.metadata.searchTitle
import com.juandev.otobit.core.metadata.queryFrom
import com.juandev.otobit.core.metadata.artistParts
import com.juandev.otobit.core.metadata.MetadataQuery
import com.juandev.otobit.core.lyrics.rankLyrics
import com.juandev.otobit.core.lyrics.JapaneseReadings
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
    private val readings: JapaneseReadings,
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
            ?: searchFor(song, durationSec)

        if (found == null) {
            lyricsDao.upsert(LyricsEntity(song.id, null, null, SOURCE, notFound = true, fetchedAt = System.currentTimeMillis()))
            return null
        }
        return choose(song.id, found, keepOffset = cached?.offsetMs ?: 0L)
    }

    /** From the most exact way of asking to the loosest, with the title and the artist without decorations. */
    private suspend fun searchFor(song: SongData, durationSec: Double): LyricsCandidate? {
        val query = queryFrom(song.title, song.knownArtist, durationMs = song.duration.toLong())
        val title = searchTitle(query.title)
        val artist = query.artist?.let { artistParts(it).first() }
        fun List<LyricsCandidate>.pick() = pickBestCandidate(this, durationSec, query.copy(title = title))
        lrclib.search(title = title, artist = artist).pick()?.let { return it }
        lrclib.search(query = listOfNotNull(artist, title).joinToString(" ")).pick()?.let { return it }
        if (artist != null) lrclib.search(query = title).pick()?.let { return it }
        // Many Japanese songs are only there with their title in romaji.
        val romaji = withContext(Dispatchers.Default) { readings.reading(title, ReadingMode.ROMAJI) } ?: return null
        return lrclib.search(query = listOfNotNull(artist, romaji).joinToString(" ")).pick()
    }

    override suspend fun search(title: String, artist: String, durationMs: Long?): List<LyricsCandidate> = coroutineScope {
        val name = title.trim()
        val by = artist.trim()
        val ways = buildList<suspend () -> List<LyricsCandidate>> {
            add { lrclib.search(title = name, artist = by.ifEmpty { null }) }
            add { lrclib.search(query = "$by $name".trim()) }
            if (by.isNotEmpty()) add { lrclib.search(query = name) }
        }
        val answers = ways.map { way -> async { try { Result.success(way()) } catch (e: IOException) { Result.failure(e) } } }.awaitAll()
        if (answers.all { it.isFailure }) answers.first().getOrThrow()
        rankLyrics(answers.flatMap { it.getOrDefault(emptyList()) }, MetadataQuery(name, by.ifEmpty { null }, durationMs = durationMs))
    }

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
