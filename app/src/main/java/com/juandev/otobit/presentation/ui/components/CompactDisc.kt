package com.juandev.otobit.presentation.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Spacer
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp

private const val DISC_TURN_MS = 6_000

/** The angle of a disc that turns while [spinning] and keeps it when it stops. Reduced motion keeps it still. */
@Composable
fun rememberDiscAngle(spinning: Boolean): State<Float> {
    val reduced = rememberReducedMotion()
    val angle = remember { Animatable(0f) }
    LaunchedEffect(spinning, reduced) {
        if (spinning && !reduced) {
            while (true) angle.animateTo(angle.value + 360f, tween(DISC_TURN_MS, easing = LinearEasing))
        }
    }
    return angle.asState()
}

/** Turns the content like a record. The angle is only read while drawing, so a turn never recomposes. */
@Composable
fun Modifier.discSpin(spinning: Boolean): Modifier {
    val angle = rememberDiscAngle(spinning)
    return graphicsLayer { rotationZ = angle.value }
}

/** Light on a disc: opposite wedges of [color] that stay in place, as the light does, while the disc turns under them. */
internal fun discLight(center: Offset, color: Color, strength: Float): Brush {
    val off = color.copy(alpha = 0f)
    val on = color.copy(alpha = strength)
    val soft = color.copy(alpha = strength * 0.35f)
    return Brush.sweepGradient(
        0f to off, 0.07f to soft, 0.12f to on, 0.17f to soft, 0.24f to off,
        0.5f to off, 0.57f to soft, 0.62f to on, 0.67f to soft, 0.74f to off, 1f to off,
        center = center,
    )
}

/** Fixed light over a turning picture disc. */
fun Modifier.discShine(strength: Float = 0.34f): Modifier = drawWithCache {
    val light = discLight(Offset(size.width / 2, size.height / 2), Color.White, strength)
    onDrawWithContent { drawContent(); drawCircle(light, blendMode = BlendMode.Screen) }
}

private val Rainbow = listOf(Color(0xFF4DE3FF), Color(0xFF5B7BFF), Color(0xFFB65CFF), Color(0xFFFF5CA8), Color(0xFFFFB347), Color(0xFFF7F06D), Color(0xFF6CF09A))

/**
 * A compact disc drawn in code: silver with a hint of the theme, the two rainbow fans a real one throws, and a printed
 * hub. The reflections stay put, only the print turns, which is how a spinning disc looks.
 */
@Composable
fun CompactDisc(spinning: Boolean, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val angle = rememberDiscAngle(spinning)
    Spacer(
        modifier.drawWithCache {
            val c = Offset(size.width / 2, size.height / 2)
            val r = size.minDimension / 2f
            val disc = Path().apply {
                fillType = PathFillType.EvenOdd
                addOval(Rect(c, r))
                addOval(Rect(c, r * 0.12f))
            }
            fun silver(value: Long) = lerp(Color(value), colors.primary, 0.14f)
            val base = Brush.sweepGradient(listOf(silver(0xFFF1F3F6), silver(0xFFB4BAC2), silver(0xFFE3E7EB), silver(0xFF98A0A9), silver(0xFFF1F3F6)), c)
            // Two opposite fans of color, leaning to the theme.
            val stops = buildList {
                for (start in listOf(0.04f, 0.54f)) {
                    add(start to Color.Transparent)
                    Rainbow.forEachIndexed { i, color -> add(start + 0.03f + i * 0.035f to lerp(color, colors.tertiary, 0.18f).copy(alpha = 0.62f)) }
                    add(start + 0.3f to Color.Transparent)
                }
            }
            val fans = Brush.sweepGradient(0f to Color.Transparent, *stops.toTypedArray(), 1f to Color.Transparent, center = c)
            val light = discLight(c, Color.White, 0.75f)
            val edge = Brush.radialGradient(0.80f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.28f), center = c, radius = r)
            onDrawBehind {
                drawPath(disc, base)
                drawPath(disc, fans)
                drawPath(disc, light, blendMode = BlendMode.Screen)
                drawPath(disc, edge)
                // The clear hub and its printed ring.
                drawCircle(colors.primaryContainer, r * 0.30f, c, style = Stroke(r * 0.14f), alpha = 0.85f)
                drawCircle(Color.White.copy(alpha = 0.5f), r * 0.20f, c, style = Stroke(r * 0.06f))
                rotate(angle.value, c) {
                    val ring = Size(r * 0.60f, r * 0.60f)
                    for (i in 0..2) drawArc(colors.onPrimaryContainer, i * 120f, 46f, false, Offset(c.x - ring.width / 2, c.y - ring.height / 2), ring, style = Stroke(r * 0.045f))
                }
                drawCircle(Color.Black.copy(alpha = 0.35f), r * 0.12f, c, style = Stroke(r * 0.02f))
                drawCircle(Color.White.copy(alpha = 0.55f), r * 0.985f, c, style = Stroke(r * 0.02f))
            }
        },
    )
}
