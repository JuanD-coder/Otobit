package com.juandev.otobit.presentation.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import java.io.File
import java.util.Random
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

enum class PatternShape { CIRCLES, STRIPES, WAVES, SEIGAIHA, ASANOHA, KIKKO, SHIPPO, UROKO }

/** Everything a generated cover needs, derived from one seed. [palette] picks a pair of color roles. */
data class PatternSpec(
    val shape: PatternShape,
    val palette: Int,
    val angle: Float,
    val count: Int,
    val seed: Int,
)

/** Pure and deterministic: the same seed always draws the same cover. */
fun patternSpec(seed: Int): PatternSpec {
    val random = Random(seed.toLong() * 7919L + 13L)
    return PatternSpec(
        shape = PatternShape.entries[random.nextInt(PatternShape.entries.size)],
        palette = random.nextInt(4),
        angle = random.nextFloat() * 360f,
        count = 3 + random.nextInt(5),
        seed = seed,
    )
}

/** A generated cover: a gradient of two color roles plus simple shapes, all from [MaterialTheme.colorScheme]. */
@Composable
fun PatternCover(seed: Int, modifier: Modifier = Modifier, shape: Shape = RoundedCornerShape(20.dp)) {
    val spec = remember(seed) { patternSpec(seed) }
    val c = MaterialTheme.colorScheme
    val (from, to, ink) = when (spec.palette) {
        0 -> Triple(c.primaryContainer, c.tertiaryContainer, c.onPrimaryContainer)
        1 -> Triple(c.secondaryContainer, c.primaryContainer, c.onSecondaryContainer)
        2 -> Triple(c.tertiaryContainer, c.secondaryContainer, c.onTertiaryContainer)
        else -> Triple(c.primary, c.tertiary, c.onPrimary)
    }
    Box(
        modifier.clip(shape).drawWithCache {
            val rad = spec.angle * PI.toFloat() / 180f
            val center = Offset(size.width / 2, size.height / 2)
            val reach = Offset(cos(rad), sin(rad)) * (size.maxDimension / 2)
            val gradient = Brush.linearGradient(listOf(from, to), start = center - reach, end = center + reach)
            val japanese = spec.shape.isJapanese
            val drawJapanese = if (japanese) {
                // 3 tones from the cover's own colors: ink, a lighter ink, and the gradient midpoint under the scales
                japaneseDrawer(spec.shape, size.width, size.height, size.minDimension / (spec.count + 2f), lerp(from, to, 0.5f), ink.copy(alpha = 0.32f), ink.copy(alpha = 0.14f))
            } else null
            onDrawBehind {
                drawRect(gradient)
                if (drawJapanese != null) drawJapanese() else drawShapes(spec, ink.copy(alpha = 0.22f))
            }
        },
    )
}

private fun DrawScope.drawShapes(spec: PatternSpec, ink: Color) {
    val random = Random(spec.seed.toLong() + 1)
    val w = size.width
    val h = size.height
    when (spec.shape) {
        PatternShape.CIRCLES -> repeat(spec.count) {
            val radius = w * (0.12f + random.nextFloat() * 0.28f)
            drawCircle(ink, radius, Offset(random.nextFloat() * w, random.nextFloat() * h))
        }
        PatternShape.STRIPES -> {
            val step = (w + h) / (spec.count * 2)
            repeat(spec.count) { i ->
                val x = step * (2 * i + 1)
                drawLine(ink, Offset(x, 0f), Offset(x - h, h), strokeWidth = step * 0.8f)
            }
        }
        PatternShape.SEIGAIHA, PatternShape.ASANOHA, PatternShape.KIKKO, PatternShape.SHIPPO, PatternShape.UROKO -> Unit // drawn by japaneseDrawer
        PatternShape.WAVES -> repeat(spec.count) { i ->
            val baseline = h * (i + 1) / (spec.count + 1)
            val amplitude = h * 0.06f
            val phase = random.nextFloat() * 2 * PI.toFloat()
            val path = Path().apply {
                moveTo(0f, baseline)
                var x = 0f
                while (x <= w) {
                    lineTo(x, baseline + amplitude * sin(x / w * 4 * PI.toFloat() + phase))
                    x += w / 48
                }
            }
            drawPath(path, ink, style = androidx.compose.ui.graphics.drawscope.Stroke(width = h * 0.045f, cap = androidx.compose.ui.graphics.StrokeCap.Round))
        }
    }
}

/**
 * A playlist cover: custom image ([coverUri], a file path) over a chosen pattern ([coverPattern]) over a 2x2 collage
 * of [artworks] over a pattern seeded with [fallbackSeed].
 */
@Composable
fun PlaylistCover(
    coverUri: String?,
    coverPattern: Int?,
    artworks: List<String>,
    fallbackSeed: Int,
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(20.dp),
) {
    when {
        coverUri != null -> AsyncImage(
            model = File(coverUri), // a File key includes its last-modified time, so a replaced cover reloads
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = modifier.clip(shape).background(MaterialTheme.colorScheme.surfaceContainerHigh),
        )
        coverPattern != null -> PatternCover(coverPattern, modifier, shape)
        artworks.isEmpty() -> PatternCover(fallbackSeed, modifier, shape)
        else -> Column(modifier.clip(shape).background(MaterialTheme.colorScheme.surfaceContainerHigh)) {
            // ponytail: with 2-3 artworks the grid repeats them; a smarter layout if it looks off.
            repeat(2) { row ->
                Row(Modifier.fillMaxWidth().weight(1f)) {
                    repeat(2) { col ->
                        Box(Modifier.weight(1f).fillMaxSize()) {
                            AsyncImage(
                                model = artworks[(row * 2 + col) % artworks.size],
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                    }
                }
            }
        }
    }
}
