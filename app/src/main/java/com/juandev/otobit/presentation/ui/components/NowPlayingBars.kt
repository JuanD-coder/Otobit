package com.juandev.otobit.presentation.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode as AnimRepeatMode
import androidx.compose.animation.core.StartOffset
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/** Three bars that bounce out of phase while playing; static when paused or with reduced motion. */
@Composable
fun NowPlayingBars(animate: Boolean, color: Color, modifier: Modifier = Modifier) {
    val moving = animate && !rememberReducedMotion()
    val transition = rememberInfiniteTransition(label = "nowPlaying")
    val phases = listOf(420, 560, 490).mapIndexed { i, ms ->
        val h by transition.animateFloat(
            initialValue = 0.3f, targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(ms, easing = LinearEasing), AnimRepeatMode.Reverse, initialStartOffset = StartOffset(i * 130)),
            label = "bar$i",
        )
        h
    }
    Row(modifier.height(20.dp), horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.Bottom) {
        phases.forEachIndexed { i, h ->
            val fraction = if (moving) h else listOf(0.5f, 0.9f, 0.65f)[i]
            Box(Modifier.width(4.dp).fillMaxHeight(fraction).clip(CircleShape).background(color))
        }
    }
}
