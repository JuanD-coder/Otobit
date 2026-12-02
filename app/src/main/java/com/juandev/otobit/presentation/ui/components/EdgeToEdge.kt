package com.juandev.otobit.presentation.ui.components

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.systemBars
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.runtime.Composable

/**
 * Grows a destination over the system bars the hosting Scaffold padded out, so a backdrop reaches the screen edges.
 * The content then pads itself with statusBarsPadding / navigationBarsPadding.
 */
@Composable
fun Modifier.bleedIntoSystemBars(bottomToo: Boolean = true): Modifier {
    val density = LocalDensity.current
    val insets = WindowInsets.systemBars
    val top by rememberUpdatedState(insets.getTop(density))
    val bottom by rememberUpdatedState(if (bottomToo) insets.getBottom(density) else 0)
    return layout { measurable, constraints ->
        val extra = top + bottom
        val placeable = measurable.measure(
            constraints.copy(
                minHeight = (constraints.minHeight + extra).coerceAtLeast(0),
                maxHeight = if (constraints.hasBoundedHeight) constraints.maxHeight + extra else constraints.maxHeight,
            ),
        )
        layout(placeable.width, (placeable.height - extra).coerceAtLeast(0)) { placeable.place(0, -top) }
    }
}
