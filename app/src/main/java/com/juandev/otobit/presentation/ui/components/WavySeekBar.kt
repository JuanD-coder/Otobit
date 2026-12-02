package com.juandev.otobit.presentation.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.sin

/** Maps a touch [x] on a bar [width] pixels wide to 0..1. */
fun seekFraction(x: Float, width: Float): Float = if (width <= 0f) 0f else (x / width).coerceIn(0f, 1f)

private const val PHASE_SPEED = 2.5f // radians per second

/**
 * Seek bar whose played part is a wave that moves while [isPlaying] and flattens when paused.
 * [progress] is 0..100. Tap or drag to seek; [onSeek] fires once on release with a 0..100 value.
 */
@Composable
fun WavySeekBar(
    progress: Float,
    isPlaying: Boolean,
    onSeek: (Float) -> Unit,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.primary,
) {
    val currentOnSeek by rememberUpdatedState(onSeek)
    // The position shown while the user drags (and briefly after release, until playback catches up).
    var dragFraction by remember { mutableStateOf<Float?>(null) }
    var released by remember { mutableStateOf(false) }
    var phase by remember { mutableFloatStateOf(0f) }
    val amplitude by animateFloatAsState(if (isPlaying) 3f else 0f, label = "waveAmplitude")

    LaunchedEffect(isPlaying) {
        if (!isPlaying) return@LaunchedEffect
        var last = withFrameNanos { it }
        while (true) {
            val now = withFrameNanos { it }
            phase = (phase + (now - last) / 1e9f * PHASE_SPEED) % (2f * PI.toFloat())
            last = now
        }
    }
    LaunchedEffect(released) {
        if (released) {
            delay(500)
            dragFraction = null
            released = false
        }
    }

    val shown = dragFraction ?: (progress / 100f).coerceIn(0f, 1f)

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(32.dp)
            .semantics {
                progressBarRangeInfo = ProgressBarRangeInfo(shown * 100f, 0f..100f)
                setProgress { value -> currentOnSeek(value.coerceIn(0f, 100f)); true }
            }
            .pointerInput(Unit) {
                detectTapGestures { offset -> currentOnSeek(seekFraction(offset.x, size.width.toFloat()) * 100f) }
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = { offset ->
                        released = false
                        dragFraction = seekFraction(offset.x, size.width.toFloat())
                    },
                    onDragEnd = {
                        dragFraction?.let { currentOnSeek(it * 100f) }
                        released = true
                    },
                    onDragCancel = { dragFraction = null },
                    onHorizontalDrag = { change, _ -> dragFraction = seekFraction(change.position.x, size.width.toFloat()) },
                )
            },
    ) {
        val stroke = 4.dp.toPx()
        val amp = amplitude.dp.toPx()
        val wavelength = 28.dp.toPx()
        val cy = size.height / 2f
        val endX = size.width * shown

        val wave = Path().apply {
            var x = 0f
            moveTo(0f, cy + amp * sin(-phase))
            while (x < endX) {
                x = (x + 2f).coerceAtMost(endX)
                lineTo(x, cy + amp * sin(2f * PI.toFloat() * x / wavelength - phase))
            }
        }
        drawLine(
            color = color.copy(alpha = 0.3f),
            start = Offset(endX, cy),
            end = Offset(size.width, cy),
            strokeWidth = stroke,
            cap = StrokeCap.Round,
        )
        drawPath(wave, color, style = Stroke(width = stroke, cap = StrokeCap.Round))

        val thumbW = 4.dp.toPx()
        val thumbH = 20.dp.toPx()
        drawRoundRect(
            color = color,
            topLeft = Offset(endX.coerceIn(thumbW / 2, size.width - thumbW / 2) - thumbW / 2, cy - thumbH / 2),
            size = Size(thumbW, thumbH),
            cornerRadius = CornerRadius(thumbW / 2),
        )
    }
}

