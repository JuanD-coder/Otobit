package com.juandev.otobit.core.player

import java.util.Locale

/** Progress in 0..100, the range the player sliders use. */
fun progressPercent(positionMs: Long, durationMs: Long): Float =
    if (durationMs <= 0L) 0f else (positionMs.coerceIn(0L, durationMs) * 100f / durationMs)

/** Inverse of [progressPercent]. */
fun positionForPercent(percent: Float, durationMs: Long): Long =
    (durationMs * percent.coerceIn(0f, 100f) / 100f).toLong()

/** mm:ss, or h:mm:ss for an hour or more. */
fun formatDuration(ms: Long): String {
    val totalSeconds = ms.coerceAtLeast(0L) / 1000
    val hours = totalSeconds / 3600
    val minutes = totalSeconds % 3600 / 60
    val seconds = totalSeconds % 60
    return if (hours > 0) String.format(Locale.ROOT, "%d:%02d:%02d", hours, minutes, seconds)
    else String.format(Locale.ROOT, "%02d:%02d", minutes, seconds)
}

fun songCountLabel(count: Int): String = if (count == 1) "1 song" else "$count songs"
