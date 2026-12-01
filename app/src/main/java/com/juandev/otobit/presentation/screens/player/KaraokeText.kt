package com.juandev.otobit.presentation.screens.player

import androidx.compose.foundation.layout.Box
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import kotlin.math.floor

/**
 * [text] drawn dim ([baseColor]) with a copy in [fillColor] on top that is revealed up to [progress] (0..1 of the
 * characters, read only while drawing so the fill never recomposes). Wrapped text fills line by line; with
 * [softEdge] the fill front fades over ~24 dp instead of cutting straight.
 */
@Composable
fun KaraokeText(
    text: String,
    progress: () -> Float,
    style: TextStyle,
    baseColor: Color,
    fillColor: Color,
    softEdge: Boolean,
    modifier: Modifier = Modifier,
) {
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    val edgePx = with(LocalDensity.current) { 24.dp.toPx() }
    Box(modifier) {
        Text(text, style = style.copy(color = baseColor), onTextLayout = { layout = it })
        Text(
            text,
            style = style.copy(color = fillColor),
            modifier = Modifier
                .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                .drawWithContent {
                    drawContent()
                    layout?.let { eraseUnfilled(it, progress(), if (softEdge) edgePx else 0f) }
                },
        )
    }
}

/** Erases (DstOut) the part of the fill copy that is not sung yet, line by line. */
private fun DrawScope.eraseUnfilled(layout: TextLayoutResult, progress: Float, edgePx: Float) {
    val filled = progress.coerceIn(0f, 1f) * layout.layoutInput.text.length
    for (i in 0 until layout.lineCount) {
        val start = layout.getLineStart(i)
        val end = layout.getLineEnd(i, visibleEnd = true)
        if (filled >= end) continue
        val top = layout.getLineTop(i)
        val height = layout.getLineBottom(i) - top
        val x = if (filled <= start) layout.getLineLeft(i) else {
            val whole = floor(filled).toInt()
            val from = layout.getHorizontalPosition(whole, true)
            val to = if (whole + 1 >= end) layout.getLineRight(i) else layout.getHorizontalPosition(whole + 1, true)
            from + (to - from) * (filled - whole)
        }
        drawRect(Color.Black, Offset(x, top), Size((size.width - x).coerceAtLeast(0f), height), blendMode = BlendMode.DstOut)
        if (edgePx > 0f && filled > start) {
            drawRect(
                Brush.horizontalGradient(listOf(Color.Transparent, Color.Black), startX = x - edgePx, endX = x),
                Offset(x - edgePx, top), Size(edgePx, height), blendMode = BlendMode.DstOut,
            )
        }
    }
}
