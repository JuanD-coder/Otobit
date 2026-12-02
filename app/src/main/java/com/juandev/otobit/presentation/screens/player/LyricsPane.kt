package com.juandev.otobit.presentation.screens.player

import com.juandev.otobit.presentation.ui.components.FavoriteIcon
import com.juandev.otobit.presentation.ui.components.EmptyHint
import com.juandev.otobit.presentation.ui.components.StateKind
import com.juandev.otobit.presentation.ui.components.StateView
import com.juandev.otobit.presentation.ui.components.SearchingView
import com.juandev.otobit.presentation.ui.components.RomajiLine
import android.os.Build
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import com.juandev.otobit.presentation.ui.components.fadingEdges
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.juandev.otobit.presentation.ui.components.PlainTheme
import com.juandev.otobit.presentation.ui.components.ChunkyIconButton
import kotlin.math.abs
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.juandev.otobit.R
import com.juandev.otobit.core.player.formatDuration
import com.juandev.otobit.domain.model.LyricLine
import com.juandev.otobit.domain.model.Lyrics
import com.juandev.otobit.domain.model.LyricsAnimation
import com.juandev.otobit.domain.model.LyricsCandidate
import com.juandev.otobit.core.lyrics.lineProgress
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.withFrameNanos
import kotlin.math.max
import com.juandev.otobit.domain.model.ReadingMode
import com.juandev.otobit.presentation.ui.components.OtobitDialog
import com.juandev.otobit.presentation.ui.components.OtobitMenu
import com.juandev.otobit.presentation.ui.components.OtobitMenuItem
import java.util.Locale
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.draw.alpha as drawAlpha
import com.juandev.otobit.presentation.ui.components.readingBadge
import com.juandev.otobit.presentation.ui.components.readingDescription
import com.juandev.otobit.presentation.ui.components.rememberReducedMotion
import kotlinx.coroutines.delay

/** The lyrics area of the player (Apple Music style); replaces the artwork carousel while lyrics are shown. */
@Composable
fun LyricsPane(
    state: LyricsUiState,
    title: String,
    artist: String,
    artworkUri: String?,
    onLineClick: (LyricLine) -> Unit,
    onAdjustOffset: (Long) -> Unit,
    onRetry: () -> Unit,
    onSearch: (String) -> Unit,
    onChoose: (LyricsCandidate) -> Unit,
    onCloseSearch: () -> Unit,
    onCycleReadingMode: () -> Unit,
    onCycleAnimation: () -> Unit,
    isFavorite: Boolean,
    onToggleFavorite: () -> Unit,
    menuActions: SongMenuActions,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    controls: @Composable () -> Unit = {},
) {
    var searching by rememberSaveable { mutableStateOf(false) }
    var controlsVisible by remember { mutableStateOf(false) }
    var interactions by remember { mutableIntStateOf(0) }
    val reduceMotion = rememberReducedMotion()
    // The compact controls hide again after ~3 s without a touch on them.
    LaunchedEffect(controlsVisible, interactions) {
        if (controlsVisible) {
            delay(CONTROLS_HIDE_MS)
            controlsVisible = false
        }
    }

    Column(modifier) {
        // Minimal header: small artwork (tap it to close), title, artist, reading mode and the song menu.
        // Dragging down on the header closes the lyrics view's player (the list below scrolls instead).
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
            AsyncImage(
                model = artworkUri,
                contentDescription = "Back to player",
                contentScale = ContentScale.Crop,
                error = painterResource(R.drawable.ic_music_note),
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                    .clickable(onClick = onClose),
            )
            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                RomajiLine(title)
                Text(artist, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                RomajiLine(artist)
            }
            if (state.isJapanese) Box(Modifier.padding(end = 8.dp).roundChip(), Alignment.Center) { ReadingModeButton(state.readingMode, onCycleReadingMode) }
            RoundButton(onClick = onToggleFavorite, description = if (isFavorite) "Remove from favorites" else "Add to favorites") {
                FavoriteIcon(isFavorite, Modifier.size(24.dp))
            }
            SongMenuButton(menuActions, Modifier.padding(start = 8.dp).roundChip()) { dismiss ->
                OtobitMenuItem(text = "Search lyrics", onClick = { dismiss(); searching = true }, icon = painterResource(R.drawable.ic_chunky_search))
                val synced = (state.status as? LyricsStatus.Ready)?.lyrics?.takeIf { it.isSynced }
                if (synced != null) {
                    OtobitMenuItem(text = "Offset −0.5 s (${formatOffset(synced.offsetMs)})", onClick = { onAdjustOffset(-OFFSET_STEP_MS) }, icon = painterResource(R.drawable.ic_chunky_timer))
                    OtobitMenuItem(text = "Offset +0.5 s (${formatOffset(synced.offsetMs)})", onClick = { onAdjustOffset(OFFSET_STEP_MS) }, icon = painterResource(R.drawable.ic_chunky_timer))
                    OtobitMenuItem(text = "Animation: ${state.animation.label()}", onClick = onCycleAnimation, icon = painterResource(R.drawable.ic_chunky_play))
                }
            }
        }
        Box(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                // A tap on an empty area (lines consume their own taps to seek) toggles the controls.
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { controlsVisible = !controlsVisible },
            contentAlignment = Alignment.Center,
        ) {
            when (val status = state.status) {
                LyricsStatus.Idle, LyricsStatus.Loading -> SearchingView("Looking for lyrics")
                LyricsStatus.NotFound -> StateView("No lyrics found", icon = R.drawable.ic_chunky_lyrics, actionLabel = "Search", onAction = { searching = true })
                LyricsStatus.Offline -> StateView("Couldn't reach LRCLIB", kind = StateKind.OFFLINE, actionLabel = "Retry", onAction = onRetry)
                is LyricsStatus.Ready ->
                    if (status.lyrics.isSynced) SyncedLyrics(status.lyrics, state.activeIndex, onLineClick, state.readings, state.animation, state.positionMs, state.isPlaying, reduceMotion)
                    else PlainLyrics(linesOf(status.lyrics), state.readings)
            }
            Box(Modifier.align(Alignment.BottomCenter)) {
                ControlsOverlay(controlsVisible, reduceMotion, onInteract = { interactions++ }, content = controls)
            }
        }
    }

    if (searching) PlainTheme {
        LyricsSearchDialog(
            initialQuery = state.searchQuery,
            results = state.candidates,
            failed = state.searchFailed,
            searching = state.searching,
            onSearch = onSearch,
            onChoose = { onChoose(it); searching = false },
            onDismiss = { onCloseSearch(); searching = false },
        )
    }
}

@Composable
private fun SyncedLyrics(
    lyrics: Lyrics,
    activeIndex: Int,
    onLineClick: (LyricLine) -> Unit,
    readings: List<String?>,
    animation: LyricsAnimation,
    positionMs: Long,
    isPlaying: Boolean,
    reduceMotion: Boolean,
) {
    val listState = rememberLazyListState()
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val topPadding = maxHeight / 4
        val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
        // Keep the sung line near the upper third of the pane, unless the user is scrolling by hand.
        LaunchedEffect(activeIndex) {
            if (activeIndex >= 0 && !listState.isScrollInProgress) listState.animateScrollToItem(activeIndex)
        }
        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(top = topPadding, bottom = maxHeight - topPadding + navBottom),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier.fillMaxSize().fadingEdges(),
        ) {
            itemsIndexed(lyrics.synced) { index, line ->
                val distance = if (activeIndex < 0) index + 1 else abs(index - activeIndex)
                LyricLineItem(
                    line, distance = distance, secondary = readings.getOrNull(index), animation = animation,
                    nextTimeMs = lyrics.synced.getOrNull(index + 1)?.timeMs,
                    // Only the sung line follows the clock, so the others do not recompose on every tick.
                    positionMs = if (distance == 0) positionMs else 0L,
                    isPlaying = distance == 0 && isPlaying,
                    reduceMotion = reduceMotion,
                    onClick = { onLineClick(line) },
                )
            }
        }
    }
}

/**
 * Active line fully opaque and large; the rest dim. FOCUS blurs them more the farther they are (from Android 12),
 * KARAOKE fills the active line (and its reading) with the playback progress, PLAIN only highlights it.
 */
@Composable
internal fun LyricLineItem(
    line: LyricLine,
    distance: Int,
    secondary: String?,
    animation: LyricsAnimation,
    nextTimeMs: Long?,
    positionMs: Long,
    isPlaying: Boolean,
    reduceMotion: Boolean,
    onClick: () -> Unit,
) {
    val active = distance == 0
    val karaoke = animation == LyricsAnimation.KARAOKE
    val alpha by animateFloatAsState(
        if (active) 1f else if (karaoke) 0.45f else if (distance == 1) 0.55f else 0.4f,
        label = "lyricAlpha",
    )
    val blur by animateDpAsState(
        if (animation == LyricsAnimation.FOCUS && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) (minOf(distance, 4) * 1.5f).dp else 0.dp,
        label = "lyricBlur",
    )
    val size by animateFloatAsState(if (active) 30f else 26f, label = "lyricSize")
    val color = MaterialTheme.colorScheme.onSurface
    val filling = karaoke && active
    val progress = remember(line) { mutableFloatStateOf(0f) }
    if (filling) {
        // The position arrives every ~500 ms: extrapolate between ticks (while playing) once per frame.
        LaunchedEffect(line, nextTimeMs, positionMs, isPlaying) {
            val anchorNs = System.nanoTime()
            do {
                val extra = if (isPlaying) ((System.nanoTime() - anchorNs) / 1_000_000L).coerceAtMost(MAX_EXTRAPOLATION_MS) else 0L
                val next = lineProgress(positionMs + extra, line, nextTimeMs)
                // A tick that lands slightly behind the extrapolation must not make the fill step back.
                progress.floatValue = if (next < progress.floatValue && progress.floatValue - next < 0.1f) progress.floatValue else next
                if (isPlaying) withFrameNanos { }
            } while (isPlaying)
        }
    }
    // Only the text itself is tappable (seek); the empty space to its left falls through to the controls toggle.
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
    Column(
        Modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 4.dp)
            .blur(blur, BlurredEdgeTreatment.Unbounded)
            .alpha(alpha),
        horizontalAlignment = Alignment.End,
    ) {
        val text = line.text.ifBlank { "♪" }
        val mainStyle = MaterialTheme.typography.bodyLarge.copy(
            fontSize = size.sp, lineHeight = (size * 1.2f).sp, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.End,
        )
        val readingStyle = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Normal, textAlign = TextAlign.End)
        if (filling) {
            val dim = color.copy(alpha = 0.45f)
            KaraokeText(text, { progress.floatValue }, mainStyle, dim, color, softEdge = !reduceMotion)
            if (!secondary.isNullOrBlank()) KaraokeText(secondary, { progress.floatValue }, readingStyle, dim, color, softEdge = !reduceMotion)
        } else {
            Text(text, style = mainStyle, color = color)
            if (!secondary.isNullOrBlank()) Text(secondary, style = readingStyle, color = color)
        }
    }
    }
}

private const val MAX_EXTRAPOLATION_MS = 1_000L

private fun LyricsAnimation.label() = when (this) {
    LyricsAnimation.FOCUS -> "Focus"
    LyricsAnimation.KARAOKE -> "Karaoke"
    LyricsAnimation.PLAIN -> "Plain"
}

@Composable
private fun PlainLyrics(lines: List<String>, readings: List<String?>) {
    Column(
        Modifier.fillMaxSize().fadingEdges().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        horizontalAlignment = Alignment.End,
    ) {
        lines.forEachIndexed { index, line ->
            Column(horizontalAlignment = Alignment.End) {
                Text(line, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.End)
                readings.getOrNull(index)?.let {
                    Text(it, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.End, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun LyricsSearchDialog(
    initialQuery: String,
    results: List<LyricsCandidate>?,
    failed: Boolean,
    searching: Boolean,
    onSearch: (String) -> Unit,
    onChoose: (LyricsCandidate) -> Unit,
    onDismiss: () -> Unit,
) {
    var query by rememberSaveable { mutableStateOf(initialQuery) }
    OtobitDialog(
        onDismissRequest = onDismiss,
        title = "Search lyrics",
        dismissButton = { TextButton(onClick = onDismiss) { Text("Close") } },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(value = query, onValueChange = { query = it }, singleLine = true, modifier = Modifier.fillMaxWidth())
            Button(onClick = { onSearch(query) }, enabled = query.isNotBlank()) { Text("Search") }
            when {
                searching -> SearchingView("Searching lyrics")
                failed -> EmptyHint("Couldn't reach LRCLIB. Try again.", kind = StateKind.OFFLINE)
                results == null -> Unit
                results.isEmpty() -> EmptyHint("No lyrics with those words. Try only the title.")
                else -> LazyColumn(Modifier.fillMaxWidth()) {
                    items(results, key = { it.id }) { result ->
                        Column(Modifier.fillMaxWidth().clickable { onChoose(result) }.padding(vertical = 8.dp)) {
                            Text(result.title, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold)
                            Text(
                                "${result.artist} · ${formatDuration((result.durationSec * 1000).toLong())} · " +
                                    if (result.syncedLrc != null) "synced" else "plain",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }
}

private const val OFFSET_STEP_MS = 500L

private fun formatOffset(offsetMs: Long) = String.format(Locale.ROOT, "%+.1fs", offsetMs / 1000.0)

@Composable
private fun ControlsOverlay(visible: Boolean, reduceMotion: Boolean, onInteract: () -> Unit, content: @Composable () -> Unit) {
    AnimatedVisibility(
        visible = visible,
        enter = if (reduceMotion) fadeIn() else fadeIn() + slideInVertically { it / 2 },
        exit = if (reduceMotion) fadeOut() else fadeOut() + slideOutVertically { it / 2 },
    ) {
        Box(
            Modifier
                .navigationBarsPadding().padding(bottom = 8.dp)
                .fillMaxWidth()
                // One floating, translucent card; the dark base keeps it readable over the lyrics behind it.
                .clip(RoundedCornerShape(28.dp))
                .background(Color.Black.copy(alpha = 0.55f))
                .border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(28.dp))
                .padding(horizontal = 16.dp, vertical = 10.dp)
                .pointerInput(Unit) {
                    awaitPointerEventScope {
                        while (true) {
                            awaitPointerEvent(PointerEventPass.Initial)
                            onInteract()
                        }
                    }
                },
        ) { content() }
    }
}

private const val CONTROLS_HIDE_MS = 3_000L

/** Chunky speech-bubble icon with a badge for the current mode ("Ro", "あ", "ア"); dimmed when off. */
@Composable
private fun ReadingModeButton(mode: ReadingMode, onClick: () -> Unit) {
    val badge = readingBadge(mode)
    ChunkyIconButton(onClick = onClick) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                painterResource(R.drawable.ic_chunky_reading),
                contentDescription = readingDescription(mode),
                modifier = Modifier.drawAlpha(if (badge == null) 0.4f else 1f),
            )
            if (badge != null) {
                Text(
                    badge,
                    fontSize = 8.sp,
                    lineHeight = 8.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .offset(x = 7.dp, y = 5.dp) // a corner chip hanging off the glyph, not covering it
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary)
                        .padding(horizontal = 3.dp, vertical = 1.dp),
                )
            }
        }
    }
}
