package com.juandev.otobit.presentation.ui.components

import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Fades the content to transparent over [top] and [bottom], so scrolling lists have no hard straight cut. */
fun Modifier.fadingEdges(top: Dp = 120.dp, bottom: Dp = 160.dp): Modifier = this
    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
    .drawWithContent {
        drawContent()
        val t = top.toPx().coerceAtMost(size.height / 2)
        val b = bottom.toPx().coerceAtMost(size.height / 2)
        drawRect(
            Brush.verticalGradient(
                0f to Color.Transparent,
                (t / size.height) to Color.Black,
                1f - (b / size.height) to Color.Black,
                1f to Color.Transparent,
            ),
            blendMode = BlendMode.DstIn,
        )
    }
