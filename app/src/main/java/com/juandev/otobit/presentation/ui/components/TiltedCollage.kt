package com.juandev.otobit.presentation.ui.components

import coil3.compose.AsyncImagePainter
import androidx.compose.runtime.collectAsState
import androidx.compose.foundation.layout.Spacer
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import coil3.compose.rememberAsyncImagePainter
import coil3.request.ImageRequest
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/** A tile of the collage: the place of its center and which cover it shows. */
internal data class CollageTile(val x: Float, val y: Float, val art: Int)

private const val TILT = 35f

/** The size of a tile next to the distance between two of them, and how round its corners are. */
private const val TILE = 0.91f
private const val CORNER = 0.16f
private const val ART_PX = 384

/** A square grid turned [TILT] degrees that covers a [width] x [height] frame, [arts] covers in turn, the first one in the middle. */
internal fun collageTiles(width: Float, height: Float, pitch: Float, arts: Int): List<CollageTile> {
    if (arts == 0 || pitch <= 0f || width <= 0f || height <= 0f) return emptyList()
    val turn = TILT * PI.toFloat() / 180f
    val ux = cos(turn)
    val uy = sin(turn)
    val half = pitch * sqrt(0.5f)
    val n = ceil((hypot(width, height) / 2 + half) / pitch).toInt()
    // A row starts this many covers further, so a cover never has itself next to it.
    val step = sqrt(arts.toFloat()).roundToInt().coerceAtLeast(1)
    return (-n..n).flatMap { row ->
        (-n..n).map { col ->
            CollageTile(
                width / 2 + pitch * (col * ux - row * uy),
                height / 2 + pitch * (col * uy + row * ux),
                (col + row * step).mod(arts),
            )
        }
    }.filter { it.x in -half..width + half && it.y in -half..height + half }
}

/**
 * The covers of a list as a tilted wall of rounded tiles; [pitch] is the distance between two of them, next to the width.
 * A song without a picture has no tile, and with no picture at all it shows [empty].
 */
@Composable
fun TiltedCollage(artworks: List<String>, modifier: Modifier = Modifier, pitch: Float = 0.52f, empty: @Composable () -> Unit) {
    val context = LocalContext.current
    val all = artworks.map { art ->
        key(art) {
            rememberAsyncImagePainter(
                remember(art, context) { ImageRequest.Builder(context).data(art).size(ART_PX).build() },
                contentScale = ContentScale.Crop,
            )
        }
    }
    val covers = all.filter { it.state.collectAsState().value !is AsyncImagePainter.State.Error }
    if (covers.isEmpty()) return empty()
    val base = MaterialTheme.colorScheme.background
    val loading = MaterialTheme.colorScheme.surfaceContainerHigh
    Spacer(
        modifier.drawWithCache {
            val step = size.width * pitch
            val side = step * TILE
            val tiles = collageTiles(size.width, size.height, step, covers.size)
            val round = Path().apply { addRoundRect(RoundRect(Rect(Offset.Zero, Size(side, side)), CornerRadius(side * CORNER))) }
            onDrawBehind {
                drawRect(base)
                tiles.forEach { tile ->
                    rotate(TILT, Offset(tile.x, tile.y)) {
                        translate(tile.x - side / 2, tile.y - side / 2) {
                            val cover = covers[tile.art]
                            val own = cover.intrinsicSize
                            drawPath(round, loading)
                            if (own.isSpecified && own.minDimension > 0f) clipPath(round) {
                                val scale = side / own.minDimension
                                val drawn = Size(own.width * scale, own.height * scale)
                                translate((side - drawn.width) / 2, (side - drawn.height) / 2) { with(cover) { draw(drawn) } }
                            }
                        }
                    }
                }
            }
        },
    )
}
