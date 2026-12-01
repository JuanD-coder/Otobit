package com.juandev.otobit.domain.repository

import com.juandev.otobit.core.metadata.MetadataCandidate

interface MetadataSearchRepository {
    /**
     * Online candidates for a song, best score first (empty when nothing matches).
     * The fields are cleaned like MediaStore noise ("01 - ", "(Official Video)", "<unknown>").
     * Throws IOException when offline or the service is unavailable.
     */
    suspend fun search(title: String, artist: String?, album: String?, durationMs: Long?): List<MetadataCandidate>
}
