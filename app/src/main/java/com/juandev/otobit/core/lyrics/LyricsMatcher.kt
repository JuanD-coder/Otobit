package com.juandev.otobit.core.lyrics

import com.juandev.otobit.domain.model.LyricsCandidate
import kotlin.math.abs

/** Duration difference accepted between the local file and a provider result. */
const val MAX_DURATION_DIFF_SEC = 3.0

/**
 * Picks the provider result that belongs to a local song of [durationSec]. Titles are not
 * compared: Japanese songs are often romanized on the provider ("Koibito to Amagumo [恋人と雨雲]"),
 * so the duration is the reliable signal. Synced lyrics win over plain ones; instrumentals never match.
 */
fun pickBestCandidate(candidates: List<LyricsCandidate>, durationSec: Double): LyricsCandidate? =
    candidates
        .filter { !it.instrumental && (it.syncedLrc != null || it.plain != null) }
        .filter { abs(it.durationSec - durationSec) <= MAX_DURATION_DIFF_SEC }
        .minWithOrNull(compareBy<LyricsCandidate>({ it.syncedLrc == null }, { abs(it.durationSec - durationSec) }))
