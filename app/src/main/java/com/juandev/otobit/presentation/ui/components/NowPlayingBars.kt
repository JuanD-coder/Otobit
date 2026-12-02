package com.juandev.otobit.presentation.ui.components

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.Offset
import androidx.compose.runtime.State
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.Canvas
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode as AnimRepeatMode
import androidx.compose.animation.core.StartOffset
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val still = listOf(0.5f, 0.9f, 0.65f)

/** Three bars that bounce out of phase while playing; static when paused or with reduced motion. */
@Composable
fun NowPlayingBars(animate: Boolean, color: Color, modifier: Modifier = Modifier) {
    val heights: List<State<Float>>? = if (animate && !rememberReducedMotion()) {
        val transition = rememberInfiniteTransition(label = "nowPlaying")
        listOf(420, 560, 490).mapIndexed { i, ms ->
            transition.animateFloat(
                initialValue = 0.3f, targetValue = 1f,
                animationSpec = infiniteRepeatable(tween(ms, easing = LinearEasing), AnimRepeatMode.Reverse, initialStartOffset = StartOffset(i * 130)),
                label = "bar$i",
            )
        }
    } else null
    // Read while drawing: a frame of the animation composes nothing.
    Canvas(modifier.size(width = 18.dp, height = 20.dp)) {
        val width = 4.dp.toPx()
        still.forEachIndexed { i, rest ->
            val height = size.height * (heights?.get(i)?.value ?: rest)
            drawRoundRect(color, Offset(i * 7.dp.toPx(), size.height - height), Size(width, height), CornerRadius(width / 2))
        }
    }
}
