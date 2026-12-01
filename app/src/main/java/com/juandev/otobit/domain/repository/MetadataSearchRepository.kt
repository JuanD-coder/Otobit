package com.juandev.otobit.domain.repository

import com.juandev.otobit.core.metadata.MetadataCandidate

interface MetadataSearchRepository {
    /**
     * Online candidates for a song, best score first (empty when nothing matches).
     * The fields are cleaned like MediaStore noise ("01 - ", "(Official Video)", "<unknown>").
     * Throws IOException when offline or the service is unavailable.
     */
    suspend fun search(title: String, artist: String?, album: String?, durationMs: Long?): List<MetadataCandidate>

    /**
     * [candidate] completed with a full release lookup: disc, track, totals, album artist, year, genre, label, type.
     * Fetched once per candidate and cached for the session. A candidate with nothing to look up comes back unchanged.
     * Throws IOException when offline or the service is unavailable.
     */
    suspend fun enrich(candidate: MetadataCandidate): MetadataCandidate
}
