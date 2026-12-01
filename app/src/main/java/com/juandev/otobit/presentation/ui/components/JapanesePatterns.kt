package com.juandev.otobit.presentation.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/** The traditional Japanese patterns of [PatternShape]. */
val PatternShape.isJapanese: Boolean
    get() = this == PatternShape.SEIGAIHA || this == PatternShape.ASANOHA || this == PatternShape.KIKKO ||
        this == PatternShape.SHIPPO || this == PatternShape.UROKO

private const val SQRT3 = 1.7320508f

/**
 * Builds a drawer for one traditional pattern covering [w] x [h], with unit size [u] (px).
 * [ink] is the main tone, [ink2] the secondary one; [base] (when specified) lets overlapping seigaiha scales hide
 * the ones behind them. Everything geometric is built once here (call it inside `drawWithCache`).
 */
internal fun japaneseDrawer(shape: PatternShape, w: Float, h: Float, u: Float, base: Color, ink: Color, ink2: Color): DrawScope.() -> Unit {
    val line = Stroke(width = (u * 0.06f).coerceAtLeast(1f), cap = StrokeCap.Round, join = StrokeJoin.Round)
    return when (shape) {
        PatternShape.SEIGAIHA -> {
            val r = u
            val rows = (h / (r / 2)).toInt() + 3
            val cols = (w / (2 * r)).toInt() + 3
            val ringWidth = Stroke(width = (r * 0.07f).coerceAtLeast(1f))
            val draw: DrawScope.() -> Unit = {
                for (row in 0 until rows) { // top to bottom: lower rows overlap the ones above
                    val cy = row * r / 2
                    for (col in -1 until cols) {
                        val cx = col * 2 * r + if (row % 2 == 1) r else 0f
                        if (base != Color.Unspecified) {
                            drawArc(base, 180f, 180f, true, Offset(cx - r, cy - r), Size(2 * r, 2 * r))
                        }
                        for (k in 0..3) { // 4 concentric semicircles, alternating tone
                            val rad = r * (1f - k * 0.24f)
                            drawArc(if (k % 2 == 0) ink else ink2, 180f, 180f, false, Offset(cx - rad, cy - rad), Size(2 * rad, 2 * rad), style = ringWidth)
                        }
                    }
                }
            }
            draw
        }

        PatternShape.ASANOHA -> {
            val s = u * 1.6f
            val tri = s * SQRT3 / 2
            val path = Path()
            fun triangle(ax: Float, ay: Float, bx: Float, by: Float, cx: Float, cy: Float) {
                val gx = (ax + bx + cx) / 3
                val gy = (ay + by + cy) / 3
                path.moveTo(ax, ay); path.lineTo(bx, by); path.lineTo(cx, cy); path.close()
                for ((px, py) in listOf(ax to ay, bx to by, cx to cy, (ax + bx) / 2 to (ay + by) / 2, (bx + cx) / 2 to (by + cy) / 2, (cx + ax) / 2 to (cy + ay) / 2)) {
                    path.moveTo(gx, gy); path.lineTo(px, py)
                }
            }
            var row = -1
            while (row * tri < h + tri) {
                val y = row * tri
                val ox = if (row % 2 != 0) s / 2 else 0f
                var col = -2
                while (col * s < w + s) {
                    val x = col * s + ox
                    triangle(x, y + tri, x + s, y + tri, x + s / 2, y) // up
                    triangle(x + s / 2, y, x + 3 * s / 2, y, x + s, y + tri) // down
                    col++
                }
                row++
            }
            val draw: DrawScope.() -> Unit = { drawPath(path, ink, style = line) }
            draw
        }

        PatternShape.KIKKO -> {
            val r = u * 0.9f
            val dx = SQRT3 * r
            val outline = Path()
            val filled = Path()
            val inner = Path()
            fun hex(into: Path, cx: Float, cy: Float, radius: Float) {
                for (i in 0 until 6) {
                    val a = (PI / 3 * i - PI / 2).toFloat()
                    val px = cx + radius * cos(a)
                    val py = cy + radius * sin(a)
                    if (i == 0) into.moveTo(px, py) else into.lineTo(px, py)
                }
                into.close()
            }
            var row = -1
            while (row * 1.5f * r < h + 2 * r) {
                var col = -1
                while (col * dx < w + dx) {
                    val cx = col * dx + if (row % 2 != 0) dx / 2 else 0f
                    val cy = row * 1.5f * r
                    hex(outline, cx, cy, r)
                    if ((row + col).mod(3) == 0) hex(filled, cx, cy, r * 0.78f) else hex(inner, cx, cy, r * 0.45f)
                    col++
                }
                row++
            }
            val draw: DrawScope.() -> Unit = {
                drawPath(filled, ink2)
                drawPath(outline, ink, style = line)
                drawPath(inner, ink2, style = line)
            }
            draw
        }

        PatternShape.SHIPPO -> {
            val r = u * 0.9f
            val path = Path()
            var row = -1
            while (row * r < h + 2 * r) {
                var col = -1
                while (col * 2 * r < w + 2 * r) {
                    // centers r*sqrt(2) apart diagonally: each circle overlaps its 4 neighbours into a 4-petal flower
                    val cx = col * 2 * r + if (row % 2 != 0) r else 0f
                    path.addOval(androidx.compose.ui.geometry.Rect(Offset(cx, row * r), r))
                    col++
                }
                row++
            }
            val draw: DrawScope.() -> Unit = { drawPath(path, ink, style = line) }
            draw
        }

        else -> { // UROKO: staggered upward triangles (dragon scales), checkered between solid and outline
            val s = u * 1.4f
            val tri = s * SQRT3 / 2
            val solid = Path()
            val outline = Path()
            var row = -1
            while (row * tri < h + tri) {
                var col = -2
                while (col * s < w + s) {
                    val x = col * s + if (row % 2 != 0) s / 2 else 0f
                    val y = row * tri
                    val into = if ((row + col).mod(2) == 0) solid else outline
                    into.moveTo(x, y + tri); into.lineTo(x + s, y + tri); into.lineTo(x + s / 2, y); into.close()
                    col++
                }
                row++
            }
            val draw: DrawScope.() -> Unit = {
                drawPath(solid, ink2)
                drawPath(outline, ink, style = line)
            }
            draw
        }
    }
}

/**
 * A subtle traditional-pattern backdrop for any surface (very low [alpha], tinted with primary/onSurface).
 * [base] should be the color of the surface underneath when [pattern] is seigaiha, so overlapping scales read right.
 */
@Composable
fun JapanesePatternBackground(
    pattern: PatternShape,
    modifier: Modifier = Modifier,
    alpha: Float = 0.08f,
    base: Color = Color.Unspecified,
    cell: Dp = 28.dp,
) {
    if (!pattern.isJapanese) return
    val ink = MaterialTheme.colorScheme.primary
    val ink2 = MaterialTheme.colorScheme.onSurface
    val u = with(LocalDensity.current) { cell.toPx() }
    Box(
        modifier
            .graphicsLayer { this.alpha = alpha }
            .drawWithCache {
                val draw = japaneseDrawer(pattern, size.width, size.height, u, base, ink, ink2)
                onDrawBehind(draw)
            },
    )
}
