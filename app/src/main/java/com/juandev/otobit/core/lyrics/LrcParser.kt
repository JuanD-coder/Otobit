package com.juandev.otobit.core.lyrics

import com.juandev.otobit.domain.model.LyricLine

private val TIME_TAG = Regex("""\[(\d{1,3}):(\d{1,2})(?:[.:](\d{1,3}))?]""")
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
        val text = line.substring(tags.last().range.last + 1).trim()
        tags.forEach { tag ->
            val (min, sec, frac) = tag.destructured
            val fracMs = when (frac.length) {
                0 -> 0L
                1 -> frac.toLong() * 100
                2 -> frac.toLong() * 10
                else -> frac.take(3).toLong()
            }
            // LRC offset: positive means lyrics come sooner.
            val time = (min.toLong() * 60_000 + sec.toLong() * 1_000 + fracMs - offsetMs).coerceAtLeast(0L)
            lines += LyricLine(time, text)
        }
    }
    return lines.sortedBy { it.timeMs }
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
