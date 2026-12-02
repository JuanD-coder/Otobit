package com.juandev.otobit.data.repository

import com.juandev.otobit.core.lyrics.containsKana
import com.juandev.otobit.core.metadata.containsHan
import com.juandev.otobit.core.metadata.artistParts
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
 * Deezer and iTunes are asked only when nothing from those clears the match threshold, and MusicBrainz's slow wider
 * searches (one a second) only when they don't help either.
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
        // The services know a song of "A, B" by its main artist; the scorer compares them all.
        val mainArtist = query.artist?.let { artistParts(it).first() }
        var failure: IOException? = null
        var answered = false
        var mbFailed = false
        // Spotify runs alongside the throttled MusicBrainz call. Its credentials are decrypted once, and a 429
        // is not waited out here: the user is watching, so Spotify just contributes nothing this time.
        val (mb, spotifyResult) = coroutineScope {
            val spotifyHits = async {
                val creds = spotify.credentials() ?: return@async null // not connected: no request, not "answered"
                try {
                    spotify.searchTracks(searchTitle(query.title), mainArtist, creds, interactive = true)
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
        if (!needsFallback(primary)) return withCovers(finish(primary))
        val cleaned = searchTitle(query.title)
        val stores = coroutineScope {
            val apple = async { attempt { itunes.searchTracks(cleaned, mainArtist) } }
            val japanese = async { attempt { inJapanese(cleaned, mainArtist) } }
            val dz = attempt {
                deezerCandidates(cleaned, mainArtist, queries)
                    .ifEmpty { if (mainArtist != null) deezerCandidates(cleaned, null, queries) else emptyList() }
            }
            Triple(dz, apple.await(), japanese.await())
        }
        val (dz, apple, japanese) = stores
        for (r in listOf(dz, apple)) r.onSuccess { answered = true }.onFailure { e -> failure = failure ?: e as IOException }
        val fromStore = apple.getOrDefault(emptyList()).map { it.keepingArtist(query.artist) }
        val names = japaneseNames(queries, fromStore + japanese.getOrDefault(emptyList()))
        val name = names.firstOrNull()
        val known = if (name?.sure == true) queries + query.copy(title = name.title) else queries
        val fallback = mergeFallback(dz.getOrDefault(emptyList()), rankKnown(known, fromStore))
        // MusicBrainz knows most Japanese songs only by their Japanese title: asked again with the one the stores gave.
        if (!mbFailed && name != null && MatchScorer.normalize(name.title) != MatchScorer.normalize(query.title)) {
            val recordings = attempt { musicBrainz.searchRecordings(name.title, mainArtist, query.durationMs) }.getOrDefault(emptyList())
            primary = mergeFallback(rankKnown(known, recordings.flatMap { it.toCandidates() }), primary)
        }
        // Still nothing good: widen the MusicBrainz search one stage at a time (title words, title alone, the artist's
        // recordings) until something clears the threshold. A failing request ends the staging, not the search.
        if (!mbFailed) for ((stageTitle, stageArtist) in looseStages(query, split, mainArtist)) {
            if (!needsFallback(primary + fallback)) break
            try {
                val found = musicBrainz.searchLoose(stageTitle?.let(::searchTitle), stageArtist, if (stageTitle == null) ARTIST_LIMIT else 10)
                    .flatMap { it.toCandidates() }
                // The artist's recordings were not searched by title: one in another script is a guess by its length.
                primary = mergeFallback(primary, if (stageTitle != null) MatchScorer.rank(queries, found) else rankKnown(queries, found))
            } catch (e: IOException) {
                failure = e
                break
            }
        }
        // Every source unreachable is an error; a failing source next to a working one is not.
        if (!answered) failure?.let { throw it }
        return withCovers(finish(mergeFallback(primary, fallback)))
    }

    override suspend fun japaneseTitles(title: String, artist: String?, durationMs: Long?): List<String> {
        val query = queryFrom(title, artist, null, durationMs)
        if (isJapanese(query.title)) return emptyList()
        val queries = listOfNotNull(query, splitArtistTitle(query))
        val asked = queries.last()
        val mainArtist = asked.artist?.let { artistParts(it).first() }
        val cleaned = searchTitle(asked.title)
        val (apple, japanese) = coroutineScope {
            val store = async { attempt { itunes.searchTracks(cleaned, mainArtist) } }
            attempt { inJapanese(cleaned, mainArtist) }.let { store.await() to it }
        }
        if (apple.isFailure && japanese.isFailure) throw apple.exceptionOrNull()!!
        return japaneseNames(queries, apple.getOrDefault(emptyList()) + japanese.getOrDefault(emptyList())).map { it.title }
    }

    /** Deezer's hits for a title in Latin letters, named in Japanese where Deezer can. */
    private suspend fun inJapanese(title: String, artist: String?): List<MetadataCandidate> =
        if (isJapanese(title)) emptyList() else deezer.searchTracks(title, artist, language = "ja").map { it.toCandidate() }

    private fun isJapanese(text: String) = containsKana(text) || containsHan(text)

    /** A Japanese name of the song asked for; [sure] when its Latin name says so or two services agree on it. */
    private class JapaneseName(val title: String, val sure: Boolean)

    private fun japaneseNames(queries: List<MetadataQuery>, found: List<MetadataCandidate>): List<JapaneseName> =
        found.filter { !karaoke.containsMatchIn(it.title) }.map { it.copy(title = it.title.replace(version, "")) }.filter { isJapanese(it.title) }
            .map { it.copy(score = MatchScorer.score(queries, it)) }.filter { it.score >= PLAUSIBLE_SCORE }
            .groupBy { MatchScorer.normalize(it.title) }.values
            .map { same -> same.distinctBy { it.source }.size to same }
            .sortedWith(compareByDescending<Pair<Int, List<MetadataCandidate>>> { it.first }.thenByDescending { (_, same) -> same.maxOf { it.score } })
            .take(MAX_NAMES)
            .map { (votes, same) ->
                val named = same.any { it.score >= MatchScorer.DEFAULT_THRESHOLD && !MatchScorer.titleUnknown(queries, it) }
                // Without a length to compare, two services may just agree on the artist's best known song.
                JapaneseName(same.first().title, sure = named || votes > 1 && queries.first().durationMs != null)
            }

    /** Ranked, but a title nothing can be compared with stays a guess, however well its length fits. */
    private fun rankKnown(queries: List<MetadataQuery>, found: List<MetadataCandidate>) = MatchScorer.rank(queries, found)
        .map { c -> if (MatchScorer.titleUnknown(queries, c)) c.copy(score = c.score.coerceAtMost(MatchScorer.DEFAULT_THRESHOLD - 1)) else c }
        .sortedByDescending { it.score }

    override suspend fun recordingCandidates(recordingId: String): List<MetadataCandidate> =
        withCovers(musicBrainz.recording(recordingId).toCandidates())

    private suspend fun <T> attempt(block: suspend () -> T): Result<T> = try { Result.success(block()) } catch (e: IOException) { Result.failure(e) }

    /** The user's own spelling of the artist stays: the Japanese one would split the artist in two. */
    private fun MetadataCandidate.keepingArtist(artist: String?) =
        if (artist != null && altArtist != null && MatchScorer.normalize(altArtist) == MatchScorer.normalize(artist)) copy(artist = altArtist) else this

    /** Requests after the exact one, as (title, artist): title words with the artist, title alone, then the artist alone. */
    private fun looseStages(query: MetadataQuery, split: MetadataQuery?, mainArtist: String?): List<Pair<String?, String?>> = buildList {
        split?.let { add(it.title to it.artist) }
        query.artist?.let { add(query.title to it) }
        mainArtist?.let { add(query.title to it) }
        add(query.title to null)
        mainArtist?.let { add(null to it) }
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
        val version = Regex("""\s*[(\[（【][^)\]）】]*[)\]）】]\s*$""")
        val karaoke = Regex("カラオケ|karaoke|originally performed|instrumental", RegexOption.IGNORE_CASE)
        const val YEAR_LOOKUPS = 2
        const val ARTIST_LIMIT = 25
        const val MAX_RESULTS = 30
        const val NOISE_SCORE = 20.0
        const val PLAUSIBLE_SCORE = 60.0
        const val MAX_NAMES = 5
        const val CAA_PARALLEL = 4
    }
}
