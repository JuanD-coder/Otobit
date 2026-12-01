package com.juandev.otobit.domain.repository

import com.juandev.otobit.domain.model.ArtistProfile
import kotlinx.coroutines.flow.Flow

interface ArtistProfileRepository {
    /** The stored profile of [artistName]; null until one has been fetched. */
    fun observe(artistName: String): Flow<ArtistProfile?>

    /**
     * Fetches image, links and intro when the profile is missing or older than 30 days. Network problems are
     * absorbed: what was found is kept and the rest is retried after a day. Never throws (except cancellation).
     */
    suspend fun refreshIfStale(artistName: String)
}
