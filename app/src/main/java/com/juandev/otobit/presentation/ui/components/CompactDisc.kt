package com.juandev.otobit.presentation.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer

private const val DISC_TURN_MS = 6_000

/**
 * Turns the content like a record while [spinning], and keeps its angle when it stops. The angle is only read while
 * drawing (graphicsLayer), so a turn never recomposes. Reduced motion keeps it still.
 */
@Composable
fun Modifier.discSpin(spinning: Boolean): Modifier {
    val reduced = rememberReducedMotion()
    val angle = remember { Animatable(0f) }
    LaunchedEffect(spinning, reduced) {
        if (spinning && !reduced) {
            while (true) angle.animateTo(angle.value + 360f, tween(DISC_TURN_MS, easing = LinearEasing))
        }
    }
    return graphicsLayer { rotationZ = angle.value }
}

private val Silver = listOf(
    Color(0xFFF4F6F8), Color(0xFFB9C0C7), Color(0xFFE9EDF0), Color(0xFF9AA3AB), Color(0xFFF0F2F4), Color(0xFFB4BBC2), Color(0xFFF4F6F8),
)

/** A silver compact disc with a hole, drawn in code. It turns while [spinning] and stands still otherwise. */
@Composable
fun CompactDisc(spinning: Boolean, modifier: Modifier = Modifier) {
    Canvas(modifier.discSpin(spinning)) {
        val c = center
        val r = size.minDimension / 2f
        val disc = Path().apply {
            fillType = PathFillType.EvenOdd
            addOval(Rect(c, r))
            addOval(Rect(c, r * 0.12f))
        }
        drawPath(disc, Brush.sweepGradient(Silver, c))
        drawCircle(Color(0x33000000), r * 0.97f, c, style = Stroke(r * 0.02f))
        drawCircle(Color(0x26000000), r * 0.62f, c, style = Stroke(r * 0.012f))
        drawCircle(Color(0xFFDDE2E6), r * 0.30f, c, style = Stroke(r * 0.16f), alpha = 0.9f) // the clear hub ring
        drawCircle(Color(0x59000000), r * 0.12f, c, style = Stroke(r * 0.015f))
    }
}
