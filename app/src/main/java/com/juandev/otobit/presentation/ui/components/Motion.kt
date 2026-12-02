package com.juandev.otobit.presentation.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

/** Delay of the [index]-th item of a staggered entrance: 40 ms apart, never more than [maxMs]. */
fun staggerDelayMs(index: Int, stepMs: Int = 40, maxMs: Int = 240): Int = (index * stepMs).coerceIn(0, maxMs)

/** Material motion-scheme effects spec (alpha, color) for the current theme; snaps when animations are off. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun rememberEffectsSpec(): FiniteAnimationSpec<Float> =
    if (rememberReducedMotion()) snap() else MaterialTheme.motionScheme.defaultEffectsSpec()

/**
 * Fade + 24 dp slide-up, once. [saveKey] is remembered across navigation and rotation, so the entrance does not
 * replay when the screen is revisited or the item scrolls back into view. Reads the animation in the draw phase only.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
fun Modifier.appearStaggered(index: Int, saveKey: String): Modifier = composed {
    val reduced = rememberReducedMotion()
    var appeared by rememberSaveable(saveKey) { mutableStateOf(reduced) }
    val progress = remember { Animatable(if (appeared) 1f else 0f) }
    val spec = MaterialTheme.motionScheme.defaultSpatialSpec<Float>()
    LaunchedEffect(Unit) {
        if (appeared) return@LaunchedEffect
        delay(staggerDelayMs(index).toLong())
        appeared = true
        progress.animateTo(1f, spec)
    }
    graphicsLayer {
        val p = progress.value
        alpha = p.coerceIn(0f, 1f)
        translationY = (1f - p) * 24.dp.toPx()
    }
}

/** Artwork entrance: fades in while scaling 0.92 -> 1 the first time it is composed. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
fun Modifier.artworkEnter(): Modifier = composed {
    val reduced = rememberReducedMotion()
    val progress = remember { Animatable(if (reduced) 1f else 0f) }
    val spec = MaterialTheme.motionScheme.defaultSpatialSpec<Float>()
    LaunchedEffect(Unit) { progress.animateTo(1f, spec) }
    graphicsLayer {
        val p = progress.value
        alpha = p.coerceIn(0f, 1f)
        scaleX = 0.92f + 0.08f * p
        scaleY = scaleX
    }
}

/** Clickable for wide rows: ripple plus a subtle 0.97 press scale (the 0.85 of [bounceClickable] is too big for a full-width row). */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
fun Modifier.rowClickable(onLongClickLabel: String? = null, onLongClick: (() -> Unit)? = null, onClick: () -> Unit): Modifier = composed {
    val source = remember { MutableInteractionSource() }
    val reduced = rememberReducedMotion()
    val pressed by source.collectIsPressedAsState()
    val spec = MaterialTheme.motionScheme.fastSpatialSpec<Float>()
    val scale by animateFloatAsState(if (pressed && !reduced) 0.97f else 1f, spec, label = "rowPress")
    graphicsLayer { scaleX = scale; scaleY = scale }
        .combinedClickable(
            interactionSource = source,
            indication = ripple(),
            onLongClickLabel = onLongClickLabel,
            onLongClick = onLongClick,
            onClick = onClick,
        )
}
