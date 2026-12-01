package com.juandev.otobit.data.repository

import com.juandev.otobit.core.metadata.MatchScorer
import com.juandev.otobit.core.metadata.MetadataCandidate
import com.juandev.otobit.core.metadata.queryFrom
import com.juandev.otobit.core.metadata.toCandidates
import com.juandev.otobit.data.remote.MusicBrainzClient
import com.juandev.otobit.domain.repository.MetadataSearchRepository
import javax.inject.Inject

class MetadataSearchRepositoryImpl @Inject constructor(
    private val musicBrainz: MusicBrainzClient,
) : MetadataSearchRepository {

    override suspend fun search(title: String, artist: String?, album: String?, durationMs: Long?): List<MetadataCandidate> {
        val query = queryFrom(title, artist, album, durationMs)
        val found = musicBrainz.searchRecordings(query.title, query.artist, query.durationMs)
        return MatchScorer.rank(query, found.flatMap { it.toCandidates() })
    }
}
