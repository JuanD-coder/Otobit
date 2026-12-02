package com.juandev.otobit.presentation.screens.player

import com.juandev.otobit.domain.player.RepeatMode
import com.juandev.otobit.domain.player.QueueItem
import com.juandev.otobit.domain.model.SongData
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/** Dragging the player down: past a quarter of its height, or a downward fling, closes it; otherwise it springs back. */
fun shouldDismiss(
    offsetPx: Float,
    velocityPx: Float,
    heightPx: Float,
    fraction: Float = 0.25f,
    flingPx: Float = 1_200f,
): Boolean = offsetPx >= heightPx * fraction || (offsetPx > 0f && velocityPx >= flingPx)

/** Scale and alpha of one carousel page; [pageOffset] is its distance from the middle in pages (signed). */
data class CarouselLook(val scale: Float, val alpha: Float)

fun carouselLook(pageOffset: Float): CarouselLook {
    val d = min(abs(pageOffset), 1f)
    return CarouselLook(scale = 1f - 0.2f * d, alpha = 1f - 0.55f * d)
}

/** "12m" for the sleep timer pill: minutes left rounded up; null when no timer runs. */
fun sleepRemainingLabel(endsAtMs: Long?, nowMs: Long): String? {
    val left = (endsAtMs ?: return null) - nowMs
    if (left <= 0L) return null
    return "${max(1L, (left + 59_999L) / 60_000L)}m"
}

/** What plays after the current song, [queue] being in play order; null at the end. */
fun nextUp(queue: List<QueueItem>, currentIndex: Int, repeat: RepeatMode): QueueItem? {
    val at = queue.indexOfFirst { it.index == currentIndex }
    return when {
        at < 0 -> null
        repeat == RepeatMode.ONE -> queue[at]
        else -> queue.getOrNull(at + 1) ?: queue.first().takeIf { repeat == RepeatMode.ALL }
    }
}

/** Where "Go to album" / "Go to artist" lead; null when the song has no usable tag. */
data class SongMenuTargets(val albumId: Long?, val albumTitle: String, val artist: String?)

fun songMenuTargets(song: SongData) = SongMenuTargets(
    albumId = song.albumId.takeIf { it != 0L },
    albumTitle = song.album.ifBlank { "Album" },
    artist = song.knownArtist,
)
