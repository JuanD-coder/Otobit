package com.juandev.otobit.core.lyrics

import com.juandev.otobit.domain.model.LyricLine
import com.juandev.otobit.domain.model.LyricWord

private val TIME_TAG = Regex("""\[(\d{1,3}):(\d{1,2})(?:[.:](\d{1,3}))?]""")
private val WORD_TAG = Regex("""<(\d{1,3}):(\d{1,2})(?:[.:](\d{1,3}))?>""")
private val OFFSET_TAG = Regex("""^\[offset:\s*([+-]?\d{1,9})]""", RegexOption.IGNORE_CASE)

/**
 * Parses LRC text into lines sorted by time. A line may carry several time tags
 * ("[00:12.00][01:30.00] chorus"); metadata tags ([ar:], [ti:]...) are skipped and
 * [offset:] is applied. Empty texts are kept: they mark instrumental gaps.
 */
fun parseLrc(lrc: String): List<LyricLine> {
    val text = lrc.removePrefix("\uFEFF")
    // The offset applies to the whole file wherever the tag sits; absurd values are ignored.
    val offsetMs = text.lineSequence().firstNotNullOfOrNull { OFFSET_TAG.find(it.trim())?.groupValues?.get(1)?.toLongOrNull() } ?: 0L
    val lines = mutableListOf<LyricLine>()
    text.lineSequence().forEach { raw ->
        val line = raw.trim()
        if (OFFSET_TAG.containsMatchIn(line)) return@forEach
        val tags = generateSequence(TIME_TAG.matchAt(line, 0)) { prev -> TIME_TAG.matchAt(line, prev.range.last + 1) }.toList()
        if (tags.isEmpty()) return@forEach
        val body = line.substring(tags.last().range.last + 1)
        val words = parseWords(body, offsetMs)
        val text = if (words.isEmpty()) body.trim() else words.joinToString("") { it.text }.trim()
        tags.forEach { tag ->
            // LRC offset: positive means lyrics come sooner.
            lines += LyricLine(tagMs(tag, offsetMs), text, words)
        }
    }
    return lines.sortedBy { it.timeMs }
}

private fun tagMs(tag: MatchResult, offsetMs: Long): Long {
    val (min, sec, frac) = tag.destructured
    val fracMs = when (frac.length) {
        0 -> 0L
        1 -> frac.toLong() * 100
        2 -> frac.toLong() * 10
        else -> frac.take(3).toLong()
    }
    return (min.toLong() * 60_000 + sec.toLong() * 1_000 + fracMs - offsetMs).coerceAtLeast(0L)
}

/** Enhanced LRC: "<00:12.00>Hello <00:12.50>world" -> timed words; empty when the body has no word tags. */
private fun parseWords(body: String, offsetMs: Long): List<LyricWord> {
    val tags = WORD_TAG.findAll(body).toList()
    if (tags.isEmpty()) return emptyList()
    val words = tags.mapIndexedNotNull { i, tag ->
        val end = tags.getOrNull(i + 1)?.range?.first ?: body.length
        body.substring(tag.range.last + 1, end).takeIf { it.isNotBlank() }?.let { LyricWord(tagMs(tag, offsetMs), it) }
    }
    // Text before the first tag is sung from the first word's start; the line's outer spaces are not text.
    val lead = body.substring(0, tags.first().range.first).trim()
    val all = if (lead.isNotEmpty() && words.isNotEmpty()) listOf(LyricWord(words.first().startMs, "$lead ")) + words else words
    return all.mapIndexed { i, w -> if (i == all.lastIndex) w.copy(text = w.text.trimEnd()) else w }
}

private const val LAST_LINE_MS = 5_000L

/**
 * Fraction (0..1) of [line] already sung at [positionMs] (offset already applied). With word times it follows the
 * words weighted by characters; otherwise it grows linearly until [nextLineTimeMs] (last line: five seconds).
 */
fun lineProgress(positionMs: Long, line: LyricLine, nextLineTimeMs: Long?): Float {
    val end = nextLineTimeMs ?: (line.timeMs + LAST_LINE_MS)
    val words = line.words
    if (words.isEmpty()) {
        return if (end <= line.timeMs) 1f else ((positionMs - line.timeMs).toFloat() / (end - line.timeMs)).coerceIn(0f, 1f)
    }
    val total = words.sumOf { it.text.length }.coerceAtLeast(1)
    val i = words.indexOfLast { it.startMs <= positionMs }
    if (i < 0) return 0f
    val wordEnd = words.getOrNull(i + 1)?.startMs ?: end
    val frac = if (wordEnd <= words[i].startMs) 1f else ((positionMs - words[i].startMs).toFloat() / (wordEnd - words[i].startMs)).coerceIn(0f, 1f)
    val before = words.take(i).sumOf { it.text.length }
    return ((before + frac * words[i].text.length) / total).coerceIn(0f, 1f)
}

/** Index of the line being sung at [positionMs], or -1 before the first line. */
fun activeLineIndex(lines: List<LyricLine>, positionMs: Long): Int {
    var low = 0
    var high = lines.lastIndex
    var found = -1
    while (low <= high) {
        val mid = (low + high) ushr 1
        if (lines[mid].timeMs <= positionMs) { found = mid; low = mid + 1 } else high = mid - 1
    }
    return found
}
