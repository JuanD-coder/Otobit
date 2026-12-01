package com.juandev.otobit.data.repository

import com.juandev.otobit.core.metadata.MatchScorer
import com.juandev.otobit.core.metadata.MetadataCandidate
import com.juandev.otobit.core.metadata.mergeFallback
import com.juandev.otobit.core.metadata.needsFallback
import com.juandev.otobit.core.metadata.queryFrom
import com.juandev.otobit.core.metadata.toCandidate
import com.juandev.otobit.core.metadata.toCandidates
import com.juandev.otobit.data.remote.DeezerClient
import com.juandev.otobit.data.remote.MusicBrainzClient
import com.juandev.otobit.domain.repository.MetadataSearchRepository
import java.io.IOException
import javax.inject.Inject

/** MusicBrainz first; Deezer is asked only when nothing from MusicBrainz clears the match threshold. */
class MetadataSearchRepositoryImpl @Inject constructor(
    private val musicBrainz: MusicBrainzClient,
    private val deezer: DeezerClient,
) : MetadataSearchRepository {

    override suspend fun search(title: String, artist: String?, album: String?, durationMs: Long?): List<MetadataCandidate> {
        val query = queryFrom(title, artist, album, durationMs)
        var mbFailure: IOException? = null
        val primary = try {
            val found = musicBrainz.searchRecordings(query.title, query.artist, query.durationMs)
            MatchScorer.rank(query, found.flatMap { it.toCandidates() })
        } catch (e: IOException) {
            mbFailure = e
            emptyList()
        }
        if (!needsFallback(primary)) return primary
        val fallback = try {
            deezerCandidates(query.title, query.artist, query)
        } catch (e: IOException) {
            // Both sources unreachable is an error; a failing fallback behind a working MusicBrainz is not.
            if (mbFailure != null) throw mbFailure
            emptyList()
        }
        return mergeFallback(primary, fallback)
    }

    /** Scored Deezer candidates; the release year (one more request each) is looked up for the best two only. */
    private suspend fun deezerCandidates(title: String, artist: String?, query: com.juandev.otobit.core.metadata.MetadataQuery): List<MetadataCandidate> {
        val scored = deezer.searchTracks(title, artist)
            .map { it to MatchScorer.score(query, it.toCandidate()) }
            .sortedByDescending { it.second }
        return scored.mapIndexed { i, (track, score) ->
            val year = if (i < YEAR_LOOKUPS && track.albumId != 0L) try { deezer.releaseYear(track.albumId) } catch (e: IOException) { null } else null
            track.toCandidate(year).copy(score = score)
        }
    }

    private companion object {
        const val YEAR_LOOKUPS = 2
    }
}
