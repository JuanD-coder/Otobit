package com.juandev.otobit.core.metadata

/** One online cover the user can pick: [url] is the thumbnail to show, [fullUrl] the largest size to download. */
data class CoverOption(
    val url: String,
    val fullUrl: String,
    /** "caa" (Cover Art Archive) or "deezer". */
    val source: String,
    val sizePx: Int?,
    /** Album name, for the accessibility label and the placeholder pattern. */
    val title: String,
)

/** Square size in the URL: Cover Art Archive `front-1200`, Deezer `1000x1000-...`; null when the URL says nothing. */
fun pixelsOf(url: String): Int? =
    Regex("""front-(\d+)$""").find(url)?.groupValues?.get(1)?.toIntOrNull()
        ?: Regex("""/(\d+)x\1(?!\d)""").find(url)?.groupValues?.get(1)?.toIntOrNull()

/** The candidate's cover as a picker option; null when it has none (or the archive has none). */
fun MetadataCandidate.coverOption(): CoverOption? {
    val thumb = coverUrl?.takeIf { !coverUnavailable } ?: return null
    val full = coverUrlLarge ?: thumb
    return CoverOption(thumb, full, if (source == "musicbrainz") "caa" else source, pixelsOf(full), album.ifBlank { title })
}

/** Distinct by the downloaded URL, largest first (unknown size last); equal sizes keep their source order. */
fun assembleCoverOptions(options: List<CoverOption>): List<CoverOption> =
    options.distinctBy { it.fullUrl }.sortedByDescending { it.sizePx ?: 0 }

private const val COVER_TIE_POINTS = 2.0

/**
 * Among scores within [COVER_TIE_POINTS] of the best remaining one, a candidate with an available cover goes first.
 * [ranked] is already best-first; otherwise the order is kept.
 */
fun preferAvailableCovers(ranked: List<MetadataCandidate>): List<MetadataCandidate> {
    val rest = ranked.toMutableList()
    val out = ArrayList<MetadataCandidate>(rest.size)
    while (rest.isNotEmpty()) {
        val top = rest.first()
        val pick = rest.firstOrNull { it.score >= top.score - COVER_TIE_POINTS && !it.coverUnavailable } ?: top
        rest.remove(pick)
        out += pick
    }
    return out
}
