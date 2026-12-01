package com.juandev.otobit.domain.repository

import com.juandev.otobit.core.metadata.CoverOption
import com.juandev.otobit.core.metadata.MetadataCandidate

/** The online covers worth offering for a song. */
interface CoverCatalog {
    /**
     * Distinct available covers, largest first: the [candidates]' own covers and their release-group fronts,
     * plus Deezer albums for "artist album" ("artist title" when the album is unknown).
     * Throws IOException only when nothing could be found because the network failed.
     */
    suspend fun options(candidates: List<MetadataCandidate>, title: String, artist: String?, album: String?): List<CoverOption>
}
