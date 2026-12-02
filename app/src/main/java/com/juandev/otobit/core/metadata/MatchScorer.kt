package com.juandev.otobit.core.metadata

import com.juandev.otobit.core.lyrics.containsKana
import com.juandev.otobit.core.lyrics.kanaToRomaji
import java.text.Normalizer
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Scores [MetadataCandidate]s against a [MetadataQuery], 0..100.
 *
 * Title 50, artist 30, duration 20 (a part the query does not know is left out). Text similarity is
 * Jaro-Winkler on normalized strings. MusicBrainz also matches aliases, so a romaji query can return a
 * kanji title: when the scripts differ the text is not comparable, and that part earns credit only as
 * far as the duration backs it up. Kanji is never transliterated; kana is compared via romaji as an
 * extra try (both sides), which is what makes "ゆめうつつ" meet "Yume Utsutsu".
 */
object MatchScorer {
    const val DEFAULT_THRESHOLD = 70.0
    /** Below this a result is shown but labelled weak; it is far under [DEFAULT_THRESHOLD], so it is never auto-applied. */
    const val WEAK_THRESHOLD = 50.0
    private const val MIN_LEAD = 5.0
    /** Under this similarity it is another artist, not another spelling of the same one. */
    private const val SAME_ARTIST = 0.6
    private const val SHARED_ARTIST = 0.85

    private val decorations = Regex("""\([^)]*\)|\[[^\]]*]|\bf(ea)?t\.?\s.*|\bfeaturing\s.*""", RegexOption.IGNORE_CASE)
    private val notAlnum = Regex("""[^\p{L}\p{N}]""")

    fun normalize(text: String): String {
        val base = Normalizer.normalize(text, Normalizer.Form.NFKC).lowercase()
        val stripped = notAlnum.replace(decorations.replace(base, ""), "")
        // "(Intro)" must not normalize to nothing.
        return stripped.ifEmpty { notAlnum.replace(base, "") }
    }

    private fun isCjk(s: String) = containsKana(s) || s.any { Character.UnicodeScript.of(it.code) == Character.UnicodeScript.HAN }

    private fun jaroWinkler(a: String, b: String): Double {
        if (a.isEmpty() || b.isEmpty()) return 0.0
        if (a == b) return 1.0
        val window = max(max(a.length, b.length) / 2 - 1, 0)
        val aHit = BooleanArray(a.length)
        val bHit = BooleanArray(b.length)
        var matches = 0
        for (i in a.indices) {
            for (j in max(0, i - window)..min(b.length - 1, i + window)) {
                if (!bHit[j] && a[i] == b[j]) { aHit[i] = true; bHit[j] = true; matches++; break }
            }
        }
        if (matches == 0) return 0.0
        var k = 0
        var swaps = 0
        for (i in a.indices) if (aHit[i]) {
            while (!bHit[k]) k++
            if (a[i] != b[k]) swaps++
            k++
        }
        val m = matches.toDouble()
        val jaro = (m / a.length + m / b.length + (m - swaps / 2) / m) / 3
        val prefix = a.zip(b).takeWhile { (x, y) -> x == y }.size.coerceAtMost(4)
        return jaro + prefix * 0.1 * (1 - jaro)
    }

    /** Similarity 0..1 (unrelated text ~0), or null when the two are in different scripts. */
    private fun similarity(x: String, y: String): Double? {
        val a = normalize(x)
        val b = normalize(y)
        if (a.isEmpty() || b.isEmpty()) return null
        val romajiA = if (containsKana(x)) normalize(kanaToRomaji(x)) else a
        val romajiB = if (containsKana(y)) normalize(kanaToRomaji(y)) else b
        val best = maxOf(jaroWinkler(a, b), jaroWinkler(romajiA, b), jaroWinkler(a, romajiB), jaroWinkler(romajiA, romajiB))
        // Different scripts and no romaji bridge: not comparable rather than "different".
        if (best < 0.8 && isCjk(x) != isCjk(y)) return null
        return ((best - 0.5) / 0.5).coerceIn(0.0, 1.0)
    }

    private fun durationScore(queryMs: Long, candidateMs: Long): Double {
        val diff = abs(queryMs - candidateMs)
        return if (diff <= 3_000) 1.0 else if (diff <= 10_000) 0.5 else 0.0
    }

    /** The best similarity of [x] with any spelling; null when none is in a comparable script. */
    private fun best(x: String, vararg spellings: String?): Double? = spellings.mapNotNull { s -> s?.let { similarity(x, it) } }.maxOrNull()

    /** The whole artist field, or the main artist of either side being among the other's: "A, B" is "B & A", and nearly "A". */
    private fun artistSimilarity(wanted: String, c: MetadataCandidate): Double? {
        val whole = best(wanted, c.artist, c.altArtist)
        val asked = artistParts(wanted)
        val found = listOfNotNull(c.artist, c.altArtist).map(::artistParts)
        if (asked.size == 1 && found.all { it.size == 1 }) return whole
        fun List<String>.has(name: String) = any { normalize(it) == normalize(name) }
        val together = found.any { it.size == asked.size && it.all(asked::has) }
        val shared = found.any { it.isNotEmpty() && (it.has(asked.first()) || asked.has(it.first())) }
        return if (together) 1.0 else if (shared) SHARED_ARTIST else whole
    }

    private fun titleSimilarity(query: MetadataQuery, c: MetadataCandidate) = best(query.title, c.title, c.altTitle)

    /** The titles are in different scripts, so nothing says whether they are the same song. */
    fun titleUnknown(queries: List<MetadataQuery>, c: MetadataCandidate) = queries.all { titleSimilarity(it, c) == null }

    fun score(query: MetadataQuery, c: MetadataCandidate): Double {
        val duration = if (query.durationMs != null && c.durationMs != null) durationScore(query.durationMs, c.durationMs) else null
        // Credit for text in another script: only a matching duration vouches for it.
        val incomparable = when (duration) { 1.0 -> 0.7; null -> 0.4; else -> 0.3 }
        var total = 0.0
        var weight = 0.0
        fun part(w: Double, s: Double?) { weight += w; total += w * (s ?: incomparable) }
        part(50.0, titleSimilarity(query, c))
        val artistSim = query.artist?.takeIf { it.isNotBlank() }?.let { wanted -> artistSimilarity(wanted, c).also { part(30.0, it) } }
        if (query.durationMs != null) part(20.0, duration ?: 0.0)
        var result = total / weight * 100
        val albumSim = query.album?.takeIf { it.isNotBlank() && c.album.isNotBlank() }?.let { similarity(it, c.album) }
        if (albumSim != null && albumSim >= 0.9) result += 5
        // Same title and length by someone else: worth showing, never good enough to apply by itself.
        val otherArtist = artistSim != null && artistSim < SAME_ARTIST
        return result.coerceIn(0.0, if (otherArtist) DEFAULT_THRESHOLD - 1 else 100.0)
    }

    fun isWeak(c: MetadataCandidate) = c.score < WEAK_THRESHOLD

    /** Best score of [c] against any of [queries] (the plain query and its "Artist - Title" reading). */
    fun score(queries: List<MetadataQuery>, c: MetadataCandidate): Double = queries.maxOf { score(it, c) }

    fun rank(queries: List<MetadataQuery>, candidates: List<MetadataCandidate>): List<MetadataCandidate> =
        candidates.map { it.copy(score = score(queries, it)) }.sortedByDescending { it.score }

    /** Candidates with their score filled in, best first. Ties keep the incoming (release preference) order. */
    fun rank(query: MetadataQuery, candidates: List<MetadataCandidate>): List<MetadataCandidate> =
        candidates.map { it.copy(score = score(query, it)) }.sortedByDescending { it.score }

    /** The top of [candidates] only when it clears [threshold] and leads every other recording by a margin. */
    fun bestMatch(query: MetadataQuery, candidates: List<MetadataCandidate>, threshold: Double = DEFAULT_THRESHOLD): MetadataCandidate? {
        val ranked = rank(query, candidates)
        val top = ranked.firstOrNull()?.takeIf { it.score >= threshold } ?: return null
        val rival = ranked.drop(1).firstOrNull { it.ids.recording == null || it.ids.recording != top.ids.recording }
        return top.takeIf { rival == null || top.score - rival.score >= MIN_LEAD }
    }
}

private val trackPrefix = Regex("""^\s*\d{1,3}\s*[-._)]\s*""")
private val audioExt = Regex("""\.(mp3|m4a|flac|ogg|opus|wav|aac|wma)$""", RegexOption.IGNORE_CASE)
private val videoTag = Regex(
    """\s*[(\[]\s*(official[^)\]]*|lyrics?[^)\]]*|audio|video|hd|hq|mv|music video|visualizer)\s*[)\]]""",
    RegexOption.IGNORE_CASE,
)

/** A query from MediaStore-style fields: strips "01 - ", extensions, "(Official Video)"; "<unknown>" artist is none. */
fun queryFrom(title: String, artist: String?, album: String? = null, durationMs: Long? = null): MetadataQuery {
    val cleaned = videoTag.replace(audioExt.replace(title.trim(), ""), "").let { trackPrefix.replace(it, "") }
        .replace('_', ' ').replace(Regex("""\s+"""), " ").trim().ifEmpty { title.trim() }
    fun known(s: String?) = s?.trim()?.takeIf { it.isNotEmpty() && !it.equals("<unknown>", true) && !it.equals("unknown", true) }
    return MetadataQuery(cleaned, known(artist), known(album), durationMs?.takeIf { it > 0 })
}

private val searchNoise = Regex(
    """\([^)]*\)|\[[^\]]*]|\bf(ea)?t\.?\s.*|\bfeaturing\s.*|\b\d{2,3}\s*kbps\b|\bofficial\s+(music\s+)?(video|audio)\b|\blyrics?\b""",
    RegexOption.IGNORE_CASE,
)

/** [title] without "(Remastered)", "[Official Video]", "feat. X", "320kbps": what to ask a search service. */
fun searchTitle(title: String): String =
    searchNoise.replace(title, " ").replace(Regex("""\s+"""), " ").trim().ifEmpty { title.trim() }

private val artistSeparator = Regex(
    """\s*[,;&、，；×]\s*|\s+[/+]\s+|\s*[(\[]?\b(?:feat|ft|featuring)\b\.?\s*|\s+(?:with|and|vs\.?|x)\s+""", RegexOption.IGNORE_CASE,
)

/** The artists named in one field, main one first. A band with "and" in its name splits too: compare the whole name first. */
fun artistParts(artist: String): List<String> =
    artist.split(artistSeparator).map { it.trim().trimEnd(')', ']').trim() }.filter { it.isNotEmpty() }.ifEmpty { listOf(artist.trim()) }

/** "Artist - Title" read as a query, only when the artist is unknown; null otherwise. */
fun splitArtistTitle(query: MetadataQuery): MetadataQuery? {
    if (query.artist != null) return null
    val parts = query.title.split(Regex("""\s+[-–—]\s+"""), limit = 2)
    if (parts.size < 2 || parts.any { it.isBlank() }) return null
    return query.copy(title = parts[1].trim(), artist = parts[0].trim())
}
