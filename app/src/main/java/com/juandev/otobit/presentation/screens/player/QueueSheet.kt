package com.juandev.otobit.presentation.screens.player

import com.juandev.otobit.presentation.ui.components.withRomaji
import com.juandev.otobit.presentation.ui.components.RomajiLine
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode as AnimRepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import com.juandev.otobit.presentation.ui.components.rowClickable
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.juandev.otobit.presentation.ui.components.ArtworkImage
import com.juandev.otobit.R
import com.juandev.otobit.core.player.formatDuration
import com.juandev.otobit.core.player.songCountLabel
import com.juandev.otobit.domain.player.QueueItem
import com.juandev.otobit.domain.player.RepeatMode
import com.juandev.otobit.presentation.ui.components.ChunkyIconButton
import com.juandev.otobit.presentation.ui.components.NowPlayingBars
import com.juandev.otobit.presentation.ui.components.OtobitSheet
import com.juandev.otobit.presentation.ui.components.ToggleGlyph
import com.juandev.otobit.presentation.ui.components.ToggleMotion
import com.juandev.otobit.presentation.ui.components.rememberCookieShape
import com.juandev.otobit.presentation.ui.components.rememberReducedMotion

/** "1 hr 5 min" style total for the queue header. */
fun queueDurationLabel(ms: Long): String {
    val minutes = ms.coerceAtLeast(0L) / 60_000L
    val h = minutes / 60
    val m = minutes % 60
    return when {
        h == 0L -> "$m min"
        m == 0L -> "$h hr"
        else -> "$h hr $m min"
    }
}

/** Metrolist-style queue: a header card, the current song as a pill, cards for the rest and a floating action bar. */
@Composable
fun QueueSheet(
    queue: List<QueueItem>,
    currentIndex: Int,
    isPlaying: Boolean,
    shuffleEnabled: Boolean,
    repeatMode: RepeatMode,
    sleepTimerActive: Boolean,
    onShuffle: () -> Unit,
    onRepeat: () -> Unit,
    onSleepTimer: () -> Unit,
    onPlay: (Int) -> Unit,
    onRemove: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val listState = rememberLazyListState(
        initialFirstVisibleItemIndex = queue.indexOfFirst { it.index == currentIndex }.coerceAtLeast(0)
    )
    OtobitSheet(onDismissRequest = onDismiss, heightFraction = 0.45f, expandable = true) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = colors.surfaceContainerHigh,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
        ) {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
                Text("Queue", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(
                    "${songCountLabel(queue.size)} · ${queueDurationLabel(queue.sumOf { it.durationMs })}",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                )
            }
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            LazyColumn(
                state = listState,
                contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 84.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                // Rows scrolled partly past the header fade out instead of being cut off right under its edge.
                modifier = Modifier.fillMaxSize().fadeTopEdge(24.dp),
            ) {
                items(queue, key = { it.index }) { item ->
                    QueueRow(item, item.index == currentIndex, isPlaying, onPlay, onRemove, Modifier.animateItem())
                }
            }
            Surface(
                shape = RoundedCornerShape(28.dp),
                color = colors.surfaceContainerHighest,
                shadowElevation = 6.dp,
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 8.dp),
            ) {
                Row(Modifier.padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    ChunkyIconButton(onClick = onSleepTimer) {
                        ToggleGlyph(
                            R.drawable.ic_chunky_sleep, sleepTimerActive, motion = ToggleMotion.BOUNCE, contentDescription = "Sleep timer",
                            tint = if (sleepTimerActive) colors.primary else LocalContentColor.current,
                        )
                    }
                    ChunkyIconButton(onClick = onShuffle) {
                        ToggleGlyph(
                            R.drawable.ic_chunky_shuffle, shuffleEnabled, motion = ToggleMotion.WIGGLE, contentDescription = "Shuffle",
                            tint = if (shuffleEnabled) colors.primary else colors.onSurfaceVariant,
                        )
                    }
                    ChunkyIconButton(onClick = onRepeat) {
                        ToggleGlyph(
                            if (repeatMode == RepeatMode.ONE) R.drawable.ic_chunky_repeat_one else R.drawable.ic_chunky_repeat,
                            repeatMode != RepeatMode.OFF, motion = ToggleMotion.FLICK, contentDescription = "Repeat",
                            tint = if (repeatMode != RepeatMode.OFF) colors.primary else colors.onSurfaceVariant,
                        )
                    }
                    Spacer(Modifier.width(4.dp).height(24.dp))
                    ChunkyIconButton(onClick = onDismiss) {
                        Icon(painterResource(R.drawable.ic_chunky_collapse), contentDescription = "Close queue")
                    }
                }
            }
        }
    }
}

private fun Modifier.fadeTopEdge(height: Dp): Modifier = this
    .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
    .drawWithContent {
        drawContent()
        drawRect(
            Brush.verticalGradient(0f to Color.Transparent, 1f to Color.Black, endY = height.toPx()),
            size = androidx.compose.ui.geometry.Size(size.width, height.toPx()),
            blendMode = BlendMode.DstIn,
        )
    }

@Composable
private fun QueueRow(item: QueueItem, isCurrent: Boolean, isPlaying: Boolean, onPlay: (Int) -> Unit, onRemove: (Int) -> Unit, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val container = if (isCurrent) colors.primaryContainer else colors.surfaceContainerLow
    val content = if (isCurrent) colors.onPrimaryContainer else colors.onSurface
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(if (isCurrent) 32.dp else 16.dp))
            .background(container)
            .rowClickable { onPlay(item.index) }
            .padding(8.dp),
    ) {
        ArtworkImage(item.artworkUri, Modifier.size(48.dp), if (isCurrent) rememberCookieShape() else RoundedCornerShape(12.dp))
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(item.title, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold, color = content)
            RomajiLine(item.title, color = if (isCurrent) content else colors.onSurfaceVariant)
            val duration = if (item.durationMs > 0) " · ${formatDuration(item.durationMs)}" else ""
            Text(
                "${withRomaji(item.artist)}$duration",
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.bodySmall,
                color = if (isCurrent) content else colors.onSurfaceVariant,
            )
        }
        if (isCurrent) {
            NowPlayingBars(animate = isPlaying, color = content, modifier = Modifier.padding(end = 12.dp))
        } else {
            ChunkyIconButton(onClick = { onRemove(item.index) }) {
                Icon(painterResource(R.drawable.ic_close), contentDescription = "Remove from queue")
            }
        }
    }
}
