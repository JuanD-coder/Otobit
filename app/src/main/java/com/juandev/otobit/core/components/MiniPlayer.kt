package com.juandev.otobit.core.components

import com.juandev.otobit.presentation.ui.components.romajiOf
import com.juandev.otobit.presentation.ui.components.discShine
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularWavyProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.WavyProgressIndicatorDefaults
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.foundation.layout.fillMaxSize
import com.juandev.otobit.presentation.ui.components.discSpin
import com.juandev.otobit.presentation.ui.components.rememberReducedMotion
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.juandev.otobit.R
import com.juandev.otobit.domain.model.SongData
import com.juandev.otobit.presentation.ui.components.ChunkyIconButton
import com.juandev.otobit.presentation.ui.components.FavoriteIcon
import com.juandev.otobit.presentation.ui.components.PlayPauseIcon
import com.juandev.otobit.presentation.ui.components.SwipeSkip
import com.juandev.otobit.presentation.ui.components.pressBounce
import com.juandev.otobit.presentation.ui.components.swipeSkip
import androidx.compose.foundation.interaction.MutableInteractionSource

/**
 * Floating pill player (Metrolist style) shown above the navigation bar; tap opens the full player,
 * swipe up opens it, swipe left/right skips next/previous (all also exposed as accessibility actions).
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun MiniPlayer(
    song: SongData,
    isPlaying: Boolean,
    isFavorite: Boolean,
    progress: Float, // 0..100
    onOpen: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onToggleFavorite: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val threshold = with(LocalDensity.current) { 72.dp.toPx() }
    Surface(
        color = colors.primaryContainer,
        contentColor = colors.onPrimaryContainer,
        shape = CircleShape,
        shadowElevation = 8.dp,
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = FloatingSideMargin)
            .height(MiniPlayerHeight)
            .clip(CircleShape)
            .semantics {
                customActions = listOf(
                    CustomAccessibilityAction("Next") { onNext(); true },
                    CustomAccessibilityAction("Previous") { onPrevious(); true },
                    CustomAccessibilityAction("Open player") { onOpen(); true },
                )
            }
            .pointerInput(threshold) {
                var total = 0f
                detectHorizontalDragGestures(
                    onDragStart = { total = 0f },
                    onDragEnd = {
                        when (swipeSkip(total, threshold)) {
                            SwipeSkip.Next -> onNext()
                            SwipeSkip.Previous -> onPrevious()
                            SwipeSkip.None -> Unit
                        }
                    },
                ) { _, dx -> total += dx }
            }
            .pointerInput(threshold) {
                // Swipe up opens the player, like pulling the pill up into a sheet.
                var total = 0f
                detectVerticalDragGestures(
                    onDragStart = { total = 0f },
                    onDragEnd = { if (total <= -threshold) onOpen() },
                ) { _, dy -> total += dy }
            }
            .clickable(onClick = onOpen),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(start = 8.dp, end = 10.dp),
        ) {
            // A disc: round, with a small hole, turning while it plays and holding its angle when paused.
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(58.dp)
                    // A hairline that tells the disc from the pill, whatever the cover's color.
                    .background(colors.surface.copy(alpha = 0.7f), CircleShape)
                    .padding(1.5.dp)
                    .clip(CircleShape)
                    .discShine()
                    .discSpin(isPlaying)
                    .background(colors.surfaceContainerHighest),
            ) {
                AsyncImage(
                    model = song.artworkImgUri,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    error = painterResource(R.drawable.ic_music_note),
                    modifier = Modifier.fillMaxSize(),
                )
                Box(Modifier.size(16.dp).background(colors.surface.copy(alpha = 0.55f), CircleShape))
                Box(Modifier.size(9.dp).background(colors.surface, CircleShape))
            }
            Box(modifier = Modifier.weight(1f).padding(horizontal = 12.dp)) {
                androidx.compose.foundation.layout.Column {
                    Text(song.title, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Bold)
                    Text(
                        // One line, so the pill keeps its height: how the title is read, then the artist.
                        listOfNotNull(romajiOf(song.title), romajiOf(song.artist) ?: song.artist).joinToString(" · "),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onPrimaryContainer,
                    )
                }
            }
            val heartSource = remember { MutableInteractionSource() }
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(44.dp)
                    .pressBounce(heartSource)
                    .clip(CircleShape)
                    .clickable(interactionSource = heartSource, indication = null, onClick = onToggleFavorite)
                    .semantics { contentDescription = if (isFavorite) "Remove from favorites" else "Add to favorites" },
            ) {
                // On this container primary may not show at all; its own content color always does.
                FavoriteIcon(isFavorite = isFavorite, tint = colors.onPrimaryContainer, activeTint = colors.onPrimaryContainer)
            }
            Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(start = 8.dp).size(52.dp)) {
                // Wavy while it plays; flat when paused or with reduced motion (amplitude 0), which also holds at progress 0 and 100.
                val wavy = isPlaying && !rememberReducedMotion()
                val stroke = with(LocalDensity.current) { Stroke(3.dp.toPx(), cap = StrokeCap.Round) }
                CircularWavyProgressIndicator(
                    progress = { (progress / 100f).coerceIn(0f, 1f) },
                    color = colors.onPrimaryContainer,
                    trackColor = colors.onPrimaryContainer.copy(alpha = 0.18f),
                    stroke = stroke,
                    trackStroke = stroke,
                    gapSize = 0.dp,
                    amplitude = { p -> if (wavy) WavyProgressIndicatorDefaults.indicatorAmplitude(p) else 0f },
                    modifier = Modifier.size(52.dp),
                )
                ChunkyIconButton(
                    onClick = onPlayPause,
                    // Drawn smaller than it is touched, so the wave has room around it.
                    modifier = Modifier.size(52.dp).drawBehind { drawCircle(colors.onPrimaryContainer, 17.dp.toPx()) },
                ) {
                    PlayPauseIcon(
                        isPlaying = isPlaying,
                        tint = colors.primaryContainer,
                        modifier = Modifier.semantics { contentDescription = if (isPlaying) "Pause" else "Play" },
                    )
                }
            }
        }
    }
}
