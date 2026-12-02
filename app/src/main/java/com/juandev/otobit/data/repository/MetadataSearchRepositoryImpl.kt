package com.juandev.otobit.data.repository

import com.juandev.otobit.core.metadata.MatchScorer
import com.juandev.otobit.core.metadata.MetadataCandidate
import com.juandev.otobit.core.metadata.MetadataQuery
import com.juandev.otobit.core.metadata.searchTitle
import com.juandev.otobit.core.metadata.splitArtistTitle
import com.juandev.otobit.core.metadata.enrichedWith
import com.juandev.otobit.core.metadata.mergeFallback
import com.juandev.otobit.core.metadata.needsFallback
import com.juandev.otobit.core.metadata.queryFrom
import com.juandev.otobit.core.metadata.toCandidate
import com.juandev.otobit.core.metadata.toCandidates
import com.juandev.otobit.core.metadata.preferAvailableCovers
import com.juandev.otobit.data.remote.CoverArtChecker
import com.juandev.otobit.data.remote.DeezerClient
import com.juandev.otobit.data.remote.ITunesClient
import com.juandev.otobit.data.remote.MusicBrainzClient
import com.juandev.otobit.data.remote.SpotifyClient
import com.juandev.otobit.domain.repository.MetadataSearchRepository
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject

/**
 * MusicBrainz first, plus Spotify when the user connected their own app (not connected: no Spotify request at all).
 * Deezer and iTunes are asked only when nothing from those clears the match threshold.
 */
class MetadataSearchRepositoryImpl @Inject constructor(
    private val musicBrainz: MusicBrainzClient,
    private val deezer: DeezerClient,
    private val coverArt: CoverArtChecker,
    private val spotify: SpotifyClient,
    private val itunes: ITunesClient,
) : MetadataSearchRepository {

    private val enrichedCache = ConcurrentHashMap<String, MetadataCandidate>()

    override suspend fun enrich(candidate: MetadataCandidate): MetadataCandidate {
        val ids = candidate.ids
        val key = when {
            candidate.enriched -> return candidate
            candidate.source == "deezer" && ids.deezerTrack != null -> "dz:${ids.deezerTrack}"
            ids.release != null -> "mb:${ids.recording}:${ids.release}"
            else -> return candidate
        }
        enrichedCache[key]?.let { return it }
        val result = if (key.startsWith("dz:")) {
            val track = deezer.trackDetail(ids.deezerTrack!!)
            // The album adds genres, label and type; a failure there keeps what the track gave.
            val album = ids.deezerAlbum?.let { try { deezer.albumDetail(it) } catch (e: IOException) { null } }
            candidate.enrichedWith(track, album)
        } else {
            candidate.enrichedWith(musicBrainz.release(ids.release!!))
        }
        enrichedCache[key] = result
        return result
    }

    override suspend fun search(title: String, artist: String?, album: String?, durationMs: Long?): List<MetadataCandidate> {
        val query = queryFrom(title, artist, album, durationMs)
        // The plain query, plus "Artist - Title" read as such when the tags do not say who the artist is.
        val split = splitArtistTitle(query)
        val queries = listOfNotNull(query, split)
        var failure: IOException? = null
        var answered = false
        var mbFailed = false
        // Spotify runs alongside the throttled MusicBrainz call. Its credentials are decrypted once, and a 429
        // is not waited out here: the user is watching, so Spotify just contributes nothing this time.
        val (mb, spotifyResult) = coroutineScope {
            val spotifyHits = async {
                val creds = spotify.credentials() ?: return@async null // not connected: no request, not "answered"
                try {
                    spotify.searchTracks(searchTitle(query.title), query.artist, creds, interactive = true)
                        .map { it.toCandidate().let { c -> c.copy(score = MatchScorer.score(queries, c)) } } to null
                } catch (e: IOException) {
                    emptyList<MetadataCandidate>() to e
                }
            }
            val mb = try {
                val found = musicBrainz.searchRecordings(query.title, query.artist, query.durationMs)
                MatchScorer.rank(queries, found.flatMap { it.toCandidates() }).also { answered = true }
            } catch (e: IOException) {
                failure = e
                mbFailed = true
                emptyList()
            }
            mb to spotifyHits.await()
        }
        val sp = spotifyResult?.first ?: emptyList()
        if (spotifyResult != null) {
            if (spotifyResult.second == null) answered = true else failure = failure ?: spotifyResult.second
        }
        // Best score first; MusicBrainz ahead of Spotify ahead of Deezer on a tie.
        var primary = mergeFallback(mb, sp)
        // Nothing good yet: widen the MusicBrainz search one stage at a time (title words, title alone, the artist's
        // recordings) until something clears the threshold. A failing request ends the staging, not the search.
        if (!mbFailed) for ((stageTitle, stageArtist) in looseStages(query, split)) {
            if (!needsFallback(primary)) break
            try {
                val found = musicBrainz.searchLoose(stageTitle?.let(::searchTitle), stageArtist, if (stageTitle == null) ARTIST_LIMIT else 10)
                val ranked = MatchScorer.rank(queries, found.flatMap { it.toCandidates() })
                // The artist's recordings were not searched by title: one in another script is a guess by its length.
                val safe = if (stageTitle != null) ranked else ranked.map { c ->
                    if (MatchScorer.titleUnknown(queries, c)) c.copy(score = c.score.coerceAtMost(MatchScorer.DEFAULT_THRESHOLD - 1)) else c
                }
                primary = mergeFallback(primary, safe)
            } catch (e: IOException) {
                failure = e
                break
            }
        }
        if (!needsFallback(primary)) return withCovers(finish(primary))
        val cleaned = searchTitle(query.title)
        val (dz, apple) = coroutineScope {
            val store = async { attempt { itunes.searchTracks(cleaned, query.artist) } }
            val dz = attempt {
                deezerCandidates(cleaned, query.artist, queries)
                    .ifEmpty { if (query.artist != null) deezerCandidates(cleaned, null, queries) else emptyList() }
            }
            dz to store.await()
        }
        for (r in listOf(dz, apple)) r.onSuccess { answered = true }.onFailure { e -> failure = failure ?: e as IOException }
        val fromITunes = MatchScorer.rank(queries, apple.getOrDefault(emptyList()).map { c -> c.keepingArtist(query.artist) })
        val fallback = mergeFallback(dz.getOrDefault(emptyList()), fromITunes)
        if (!mbFailed) primary = mergeFallback(inOriginalScript(query, queries, fromITunes), primary)
        // Every source unreachable is an error; a failing source next to a working one is not.
        if (!answered) failure?.let { throw it }
        return withCovers(finish(mergeFallback(primary, fallback)))
    }

    override suspend fun recordingCandidates(recordingId: String): List<MetadataCandidate> =
        withCovers(musicBrainz.recording(recordingId).toCandidates())

    private suspend fun <T> attempt(block: suspend () -> T): Result<T> = try { Result.success(block()) } catch (e: IOException) { Result.failure(e) }

    /** The user's own spelling of the artist stays: the Japanese one would split the artist in two. */
    private fun MetadataCandidate.keepingArtist(artist: String?) =
        if (artist != null && altArtist != null && MatchScorer.normalize(altArtist) == MatchScorer.normalize(artist)) copy(artist = altArtist) else this

    /** MusicBrainz knows most Japanese songs only by their Japanese title: asked again with the one iTunes found. */
    private suspend fun inOriginalScript(query: MetadataQuery, queries: List<MetadataQuery>, found: List<MetadataCandidate>): List<MetadataCandidate> {
        val best = found.firstOrNull { it.score >= MatchScorer.DEFAULT_THRESHOLD && it.altTitle != null } ?: return emptyList()
        if (MatchScorer.normalize(best.title) == MatchScorer.normalize(query.title)) return emptyList()
        val native = query.copy(title = best.title)
        val recordings = attempt { musicBrainz.searchRecordings(native.title, native.artist, native.durationMs) }.getOrDefault(emptyList())
        return MatchScorer.rank(queries + native, recordings.flatMap { it.toCandidates() })
    }

    /** Requests after the exact one, as (title, artist): title words with the artist, title alone, then the artist alone. */
    private fun looseStages(query: MetadataQuery, split: MetadataQuery?): List<Pair<String?, String?>> = buildList {
        split?.let { add(it.title to it.artist) }
        query.artist?.let { add(query.title to it) }
        add(query.title to null)
        query.artist?.let { add(null to it) }
    }.distinct()

    /** The same recording found by two stages once, then at most [MAX_RESULTS], best first. */
    private fun finish(ranked: List<MetadataCandidate>) =
        ranked.distinctBy { listOf(it.source, it.ids.recording, it.ids.release, it.title, it.artist, it.album) }
            // Nothing in common is noise, unless it is all there is.
            .let { all -> all.filter { it.score >= NOISE_SCORE }.ifEmpty { all } }
            .take(MAX_RESULTS)

    /** Candidates whose cover really exists (the release group's when the release has none), best match among ties first. */
    private suspend fun withCovers(ranked: List<MetadataCandidate>): List<MetadataCandidate> {
        val permits = Semaphore(CAA_PARALLEL)
        val resolved = coroutineScope { ranked.map { async { permits.withPermit { coverArt.resolve(it) } } }.awaitAll() }
        return preferAvailableCovers(resolved)
    }

    /** Scored Deezer candidates; the release year (one more request each) is looked up for the best two only. */
    private suspend fun deezerCandidates(title: String, artist: String?, queries: List<MetadataQuery>): List<MetadataCandidate> {
        val scored = deezer.searchTracks(title, artist)
            .map { it to MatchScorer.score(queries, it.toCandidate()) }
            .sortedByDescending { it.second }
        return scored.mapIndexed { i, (track, score) ->
            val year = if (i < YEAR_LOOKUPS && track.albumId != 0L) try { deezer.releaseYear(track.albumId) } catch (e: IOException) { null } else null
            track.toCandidate(year).copy(score = score)
        }
    }

    private companion object {
        const val YEAR_LOOKUPS = 2
        const val ARTIST_LIMIT = 25
        const val MAX_RESULTS = 30
        const val NOISE_SCORE = 20.0
        const val CAA_PARALLEL = 4
    }
}
