package com.juandev.otobit.domain.repository

import com.juandev.otobit.domain.model.ArtistCandidate
import com.juandev.otobit.domain.model.ArtistProfile
import com.juandev.otobit.domain.model.ArtistSearch
import kotlinx.coroutines.flow.Flow

interface ArtistProfileRepository {
    /** The stored profile of [artistName]; null until one has been fetched. */
    fun observe(artistName: String): Flow<ArtistProfile?>

    /**
     * Fetches image, links and intro when the profile is missing or older than 30 days. Network problems are
     * absorbed: what was found is kept and the rest is retried after a day. False when something couldn't be reached.
     */
    suspend fun refreshIfStale(artistName: String): Boolean

    /** The [names] a refresh may have something new for, in order. Reads the database once, not once per artist. */
    suspend fun stale(names: List<String>): List<String> = names

    /** Asks every service for [query]; the songs of [artistName] and their language also vote. Never throws (except cancellation). */
    suspend fun search(query: String, artistName: String): ArtistSearch = ArtistSearch()

    /** Keeps the picture and links of [choice] for [artistName]; no refresh replaces them. False when the picture can't be downloaded. */
    suspend fun usePicture(artistName: String, choice: ArtistCandidate): Boolean = false
}
