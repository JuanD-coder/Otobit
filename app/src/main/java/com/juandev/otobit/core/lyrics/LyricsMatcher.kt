package com.juandev.otobit.core.lyrics

import com.juandev.otobit.core.metadata.MetadataQuery
import com.juandev.otobit.core.metadata.MetadataCandidate
import com.juandev.otobit.core.metadata.MatchScorer
import com.juandev.otobit.domain.model.LyricsCandidate
import kotlin.math.abs

/** Duration difference accepted between the local file and a provider result. */
const val MAX_DURATION_DIFF_SEC = 3.0

private val LyricsCandidate.usable get() = !instrumental && (syncedLrc != null || plain != null)

private fun LyricsCandidate.scored(query: MetadataQuery) =
    copy(score = MatchScorer.score(query, MetadataCandidate(title, artist, album, durationMs = (durationSec * 1000).toLong())))

/**
 * Picks the provider result that belongs to a local song of [durationSec]. Synced lyrics win over plain ones;
 * instrumentals never match. The duration is the main signal: Japanese songs are often romanized on the provider
 * ("Koibito to Amagumo [恋人と雨雲]"). With a [query], a result that names another song is left out.
 */
fun pickBestCandidate(candidates: List<LyricsCandidate>, durationSec: Double, query: MetadataQuery? = null): LyricsCandidate? =
    candidates
        .filter { it.usable }
        .filter { query == null || it.scored(query).score >= MatchScorer.DEFAULT_THRESHOLD }
        .filter { abs(it.durationSec - durationSec) <= MAX_DURATION_DIFF_SEC }
        .minWithOrNull(compareBy<LyricsCandidate>({ it.syncedLrc == null }, { abs(it.durationSec - durationSec) }))

/** Search results with their score, best first and without repeats; between equals the synced ones come first. */
fun rankLyrics(candidates: List<LyricsCandidate>, query: MetadataQuery): List<LyricsCandidate> =
    candidates.filter { it.usable }.distinctBy { it.id }.map { it.scored(query) }
        .sortedByDescending { it.score + if (it.syncedLrc != null) SYNCED_BONUS else 0.0 }
        .distinctBy { it.syncedLrc ?: it.plain }

private const val SYNCED_BONUS = 5.0
