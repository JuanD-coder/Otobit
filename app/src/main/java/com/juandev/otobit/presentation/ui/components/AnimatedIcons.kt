package com.juandev.otobit.presentation.ui.components

import android.provider.Settings
import androidx.annotation.DrawableRes
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.size
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import com.juandev.otobit.R
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

// Chunky animated icon set (D1-T1b). Glyphs live in res/drawable/ic_chunky_*.xml.

/** Reduced motion = the system animator duration scale is 0 (Developer options / battery saver). */
fun isMotionReduced(animatorScale: Float): Boolean = animatorScale == 0f

@Composable
fun rememberReducedMotion(): Boolean {
    val resolver = LocalContext.current.contentResolver
    return remember(resolver) {
        isMotionReduced(Settings.Global.getFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f))
    }
}

data class MorphPoint(val x: Float, val y: Float)

fun morph(from: MorphPoint, to: MorphPoint, t: Float) =
    MorphPoint(from.x + (to.x - from.x) * t, from.y + (to.y - from.y) * t)

// Play triangle split into two quads (TL, TR, BR, BL) that slide into the two pause bars. 24-unit grid.
private val PLAY_LEFT = listOf(MorphPoint(8f, 5.5f), MorphPoint(13.2f, 8.8f), MorphPoint(13.2f, 15.2f), MorphPoint(8f, 18.5f))
private val PLAY_RIGHT = listOf(MorphPoint(13.2f, 8.8f), MorphPoint(18.5f, 12f), MorphPoint(18.5f, 12f), MorphPoint(13.2f, 15.2f))
private val PAUSE_LEFT = listOf(MorphPoint(6.5f, 5f), MorphPoint(10.5f, 5f), MorphPoint(10.5f, 19f), MorphPoint(6.5f, 19f))
private val PAUSE_RIGHT = listOf(MorphPoint(13.5f, 5f), MorphPoint(17.5f, 5f), MorphPoint(17.5f, 19f), MorphPoint(13.5f, 19f))

/** Play <-> pause: the two shapes morph point by point (spring), drawn with rounded joins. */
@Composable
fun PlayPauseIcon(
    isPlaying: Boolean,
    modifier: Modifier = Modifier,
    tint: Color = LocalContentColor.current,
    size: Dp = 24.dp,
) {
    val reduced = rememberReducedMotion()
    val t by animateFloatAsState(
        targetValue = if (isPlaying) 1f else 0f,
        animationSpec = if (reduced) snap() else spring(dampingRatio = 0.6f, stiffness = Spring.StiffnessMedium),
        label = "playPauseMorph",
    )
    Canvas(modifier.size(size)) {
        val k = this.size.width / 24f
        fun quad(from: List<MorphPoint>, to: List<MorphPoint>) = Path().apply {
            from.indices.map { morph(from[it], to[it], t) }.forEachIndexed { i, p ->
                if (i == 0) moveTo(p.x * k, p.y * k) else lineTo(p.x * k, p.y * k)
            }
            close()
        }
        listOf(quad(PLAY_LEFT, PAUSE_LEFT), quad(PLAY_RIGHT, PAUSE_RIGHT)).forEach { path ->
            drawPath(path, tint)
            drawPath(path, tint, style = Stroke(width = 2f * k, join = StrokeJoin.Round))
        }
    }
}

/** Outline -> filled heart with a pop (1 -> 1.3 -> 1) and a flash of primary; un-favoriting just shrinks and settles. */
@Composable
fun FavoriteIcon(
    isFavorite: Boolean,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
    tint: Color = LocalContentColor.current,
    activeTint: Color = MaterialTheme.colorScheme.primary,
) {
    val reduced = rememberReducedMotion()
    val scale = remember { Animatable(1f) }
    LaunchedEffect(isFavorite) {
        if (reduced) return@LaunchedEffect
        if (isFavorite) {
            scale.animateTo(1.3f, tween(90))
            scale.animateTo(1f, spring(dampingRatio = 0.35f, stiffness = Spring.StiffnessMedium))
        } else {
            scale.animateTo(0.8f, tween(70))
            scale.animateTo(1f, spring(stiffness = Spring.StiffnessMedium))
        }
    }
    val color by animateColorAsState(
        if (isFavorite) activeTint else tint,
        animationSpec = if (reduced) snap() else tween(180),
        label = "favoriteTint",
    )
    Crossfade(isFavorite, animationSpec = if (reduced) snap() else tween(120), label = "favoriteGlyph") { fav ->
        Icon(
            painterResource(if (fav) R.drawable.ic_chunky_favorite else R.drawable.ic_chunky_favorite_outline),
            contentDescription = contentDescription,
            tint = color,
            modifier = modifier.graphicsLayer { scaleX = scale.value; scaleY = scale.value },
        )
    }
}

enum class ToggleMotion { WIGGLE, FLICK, BOUNCE }

/**
 * Glyph for toggles (shuffle, repeat, lyrics, sleep): tint animates and the glyph reacts when the state or icon changes —
 * WIGGLE shakes side to side, FLICK turns a quarter and springs back, BOUNCE pops. A new [icon] crossfades.
 */
@Composable
fun ToggleGlyph(
    @DrawableRes icon: Int,
    active: Boolean,
    modifier: Modifier = Modifier,
    motion: ToggleMotion = ToggleMotion.BOUNCE,
    contentDescription: String? = null,
    tint: Color = LocalContentColor.current,
) {
    val reduced = rememberReducedMotion()
    val progress = remember { Animatable(0f) }
    val first = remember { booleanArrayOf(true) }
    LaunchedEffect(active, icon) {
        if (first[0]) { first[0] = false; return@LaunchedEffect }
        if (reduced) return@LaunchedEffect
        progress.snapTo(0f)
        when (motion) {
            ToggleMotion.WIGGLE -> progress.animateTo(1f, tween(380))
            ToggleMotion.FLICK -> {
                progress.animateTo(1f, tween(140))
                progress.animateTo(0f, spring(dampingRatio = 0.4f, stiffness = Spring.StiffnessMedium))
            }
            ToggleMotion.BOUNCE -> {
                progress.animateTo(1f, tween(90))
                progress.animateTo(0f, spring(dampingRatio = 0.35f, stiffness = Spring.StiffnessMedium))
            }
        }
    }
    val color by animateColorAsState(tint, animationSpec = if (reduced) snap() else tween(200), label = "toggleTint")
    Crossfade(icon, animationSpec = if (reduced) snap() else tween(150), label = "toggleGlyph") { res ->
        Icon(
            painterResource(res),
            contentDescription = contentDescription,
            tint = color,
            modifier = modifier.graphicsLayer {
                val p = progress.value
                when (motion) {
                    ToggleMotion.WIGGLE -> rotationZ = kotlin.math.sin(p * 3f * Math.PI.toFloat() * 2f) * 14f * (1f - p)
                    ToggleMotion.FLICK -> rotationZ = 90f * p
                    ToggleMotion.BOUNCE -> { scaleX = 1f + 0.25f * p; scaleY = 1f + 0.25f * p }
                }
            },
        )
    }
}

/** Spring press feedback: shrinks to 0.85 while pressed and overshoots back. Pass the same source to the button (ripple, 48 dp target stay). */
fun Modifier.pressBounce(interactionSource: InteractionSource): Modifier = composed {
    val reduced = rememberReducedMotion()
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        if (pressed && !reduced) 0.85f else 1f,
        animationSpec = if (reduced) snap() else spring(dampingRatio = 0.45f, stiffness = Spring.StiffnessMedium),
        label = "pressBounce",
    )
    graphicsLayer { scaleX = scale; scaleY = scale }
}

/** [IconButton] with [pressBounce]. */
@Composable
fun ChunkyIconButton(onClick: () -> Unit, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val source = remember { MutableInteractionSource() }
    IconButton(onClick = onClick, interactionSource = source, modifier = modifier.pressBounce(source), content = content)
}

/** [FilledTonalIconButton] with [pressBounce]. */
@Composable
fun ChunkyTonalIconButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    shape: Shape = IconButtonDefaults.filledShape,
    content: @Composable () -> Unit,
) {
    val source = remember { MutableInteractionSource() }
    FilledTonalIconButton(onClick = onClick, shape = shape, interactionSource = source, modifier = modifier.pressBounce(source), content = content)
}
