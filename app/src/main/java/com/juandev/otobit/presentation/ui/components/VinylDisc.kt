package com.juandev.otobit.presentation.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp

/** Share of the [VinylCover] height taken by the cover; the rest of the width is the disc peeking out. */
private const val COVER_SHARE = 0.74f

/** A static record: dark disc, thin grooves and a centre label in the theme color. Square; size it from outside. */
@Composable
fun VinylDisc(modifier: Modifier = Modifier) {
    val label = MaterialTheme.colorScheme.primary
    Canvas(modifier.aspectRatio(1f)) {
        val r = size.minDimension / 2
        drawCircle(Color(0xFF26262B), r)
        // The light a record catches: two soft opposite wedges, so it reads as a disc on a dark background too.
        drawCircle(Brush.sweepGradient(listOf(0f, 0.22f, 0f, 0f, 0.22f, 0f).map { Color.White.copy(alpha = it) }, center), r)
        drawCircle(Color(0xFF6A6A72), r - 1f, style = Stroke(width = (r * 0.02f).coerceAtLeast(1f)))
        val groove = Stroke(width = (r * 0.012f).coerceAtLeast(1f))
        for (i in 0..5) drawCircle(Color(0xFF4A4A52), r * (0.94f - i * 0.07f), style = groove)
        drawCircle(label, r * 0.36f)
        drawCircle(Color(0xFF26262B), r * 0.05f)
    }
}

/**
 * Square cover with a [VinylDisc] peeking out of its right side. The cover stays the dominant part: the whole
 * thing is wider than tall by 1 / [COVER_SHARE]. Give it a width or a height, not both.
 */
@Composable
fun VinylCover(model: Any?, modifier: Modifier = Modifier, shape: Shape = RoundedCornerShape(20.dp)) {
    Box(modifier.aspectRatio(1f / COVER_SHARE)) {
        VinylDisc(Modifier.align(Alignment.CenterEnd).fillMaxHeight(0.94f))
        ArtworkImage(model, Modifier.fillMaxHeight().aspectRatio(1f), shape)
    }
}
