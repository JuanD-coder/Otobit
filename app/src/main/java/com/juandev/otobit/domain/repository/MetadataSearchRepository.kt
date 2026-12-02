package com.juandev.otobit.domain.repository

import com.juandev.otobit.core.metadata.MetadataCandidate

interface MetadataSearchRepository {
    /**
     * Online candidates for a song, best score first, weak matches kept at the bottom (empty only when every source found nothing).
     * The fields are cleaned like MediaStore noise ("01 - ", "(Official Video)", "<unknown>").
     * Throws IOException when offline or the service is unavailable.
     */
    suspend fun search(title: String, artist: String?, album: String?, durationMs: Long?): List<MetadataCandidate>

    /**
     * What a song with a [title] in Latin letters may be called in Japanese, the name most services give first; empty when
     * none is known or the title is Japanese already. Throws IOException when offline.
     */
    suspend fun japaneseTitles(title: String, artist: String?, durationMs: Long?): List<String> = emptyList()

    /**
     * The candidates of one MusicBrainz recording (one per release, best first), e.g. from audio recognition.
     * Empty when the id is unknown. Throws IOException when offline or the service is unavailable.
     */
    suspend fun recordingCandidates(recordingId: String): List<MetadataCandidate>

    /**
     * [candidate] completed with a full release lookup: disc, track, totals, album artist, year, genre, label, type.
     * Fetched once per candidate and cached for the session. A candidate with nothing to look up comes back unchanged.
     * Throws IOException when offline or the service is unavailable.
     */
    suspend fun enrich(candidate: MetadataCandidate): MetadataCandidate
}
