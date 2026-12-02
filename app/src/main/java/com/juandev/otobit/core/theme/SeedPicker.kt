package com.juandev.otobit.core.theme

import com.materialkolor.hct.Hct
import com.materialkolor.quantize.QuantizerCelebi
import kotlin.math.abs
import kotlin.math.min

private const val MAX_COLORS = 128
private const val MIN_CHROMA = 12.0 // below this a color reads as grey: white, black and washed-out areas never win a hue
private const val MIN_COLORED_SHARE = 0.03 // less colored area than this and the cover is, for the eye, black and white
private const val HUE_WINDOW = 30.0
private const val CHROMA_CAP = 60.0

/**
 * The seed color of an image given as ARGB [pixels]: the hue that covers most of the picture (area times chroma),
 * so a few saturated pixels lose against a large muted area, yet white and black never win while a real color exists.
 * A picture with no real color gives a neutral grey (chroma 0) of its average tone, never an invented hue.
 * Null only for an empty image.
 */
fun pickSeed(pixels: IntArray): Int? {
    if (pixels.isEmpty()) return null
    val colors = QuantizerCelebi.quantize(pixels, MAX_COLORS).map { (argb, count) -> Hct.fromInt(argb) to count }
    if (colors.isEmpty()) return null
    val total = colors.sumOf { it.second }.toDouble()
    val colored = colors.filter { it.first.chroma >= MIN_CHROMA }
    if (colored.sumOf { it.second } / total < MIN_COLORED_SHARE) {
        val tone = colors.sumOf { it.first.tone * it.second } / total
        return Hct.from(0.0, 0.0, tone).toInt()
    }
    fun weight(c: Pair<Hct, Int>) = c.second * min(c.first.chroma, CHROMA_CAP)
    val hue = colored.maxBy { center -> colored.filter { hueDistance(it.first.hue, center.first.hue) <= HUE_WINDOW / 2 }.sumOf(::weight) }.first.hue
    return colored.filter { hueDistance(it.first.hue, hue) <= HUE_WINDOW / 2 }.maxBy(::weight).first.toInt()
}

private fun hueDistance(a: Double, b: Double): Double = abs(a - b).let { min(it, 360 - it) }
