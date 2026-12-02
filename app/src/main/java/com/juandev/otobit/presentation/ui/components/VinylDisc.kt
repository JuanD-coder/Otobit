package com.juandev.otobit.presentation.ui.components

import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.foundation.layout.Spacer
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

/**
 * A static record: dark vinyl with a hint of the theme, fine grooves with the gaps between tracks, the two bands of light
 * a record catches, and a two-tone label. Square; size it from outside.
 */
@Composable
fun VinylDisc(modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    Spacer(
        modifier.aspectRatio(1f).drawWithCache {
            val c = Offset(size.width / 2, size.height / 2)
            val r = size.minDimension / 2
            val vinyl = lerp(Color(0xFF17171B), colors.primary, 0.10f)
            val body = Brush.radialGradient(0f to lerp(vinyl, Color.White, 0.06f), 0.75f to vinyl, 1f to lerp(vinyl, Color.Black, 0.35f), center = c, radius = r)
            val light = discLight(c, lerp(Color.White, colors.primary, 0.25f), 0.42f)
            val tint = discLight(c, colors.tertiary, 0.30f)
            val label = Brush.linearGradient(listOf(colors.primary, colors.tertiary), Offset(c.x - r * 0.36f, c.y - r * 0.36f), Offset(c.x + r * 0.36f, c.y + r * 0.36f))
            val line = (r * 0.009f).coerceAtLeast(0.8f)
            onDrawBehind {
                drawCircle(body, r, c)
                // Grooves; every sixth is the wider gap between two tracks.
                for (i in 0 until GROOVES) {
                    val gap = i % 6 == 5
                    drawCircle(
                        if (gap) Color.Black.copy(alpha = 0.55f) else Color.White.copy(alpha = if (i % 2 == 0) 0.11f else 0.05f),
                        r * (0.96f - i * (0.96f - 0.44f) / GROOVES), c, style = Stroke(if (gap) line * 2.2f else line),
                    )
                }
                rotate(-18f, c) { drawCircle(tint, r * 0.97f, c, blendMode = BlendMode.Screen) }
                drawCircle(light, r * 0.97f, c, blendMode = BlendMode.Screen)
                drawCircle(lerp(vinyl, Color.White, 0.35f), r - line, c, style = Stroke(line * 1.6f))
                drawCircle(Color.Black.copy(alpha = 0.5f), r * 0.40f, c)
                drawCircle(label, r * 0.36f, c)
                drawCircle(colors.onPrimary.copy(alpha = 0.35f), r * 0.27f, c, style = Stroke(line * 1.6f))
                drawCircle(colors.onPrimary.copy(alpha = 0.2f), r * 0.14f, c, style = Stroke(line))
                drawCircle(vinyl, r * 0.05f, c)
            }
        },
    )
}

private const val GROOVES = 24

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
