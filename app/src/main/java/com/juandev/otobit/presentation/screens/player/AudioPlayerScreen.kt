package com.juandev.otobit.presentation.screens.player

import androidx.annotation.DrawableRes
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.text.style.TextAlign
import com.juandev.otobit.domain.model.PlayerBackground
import com.juandev.otobit.presentation.ui.components.FavoriteIcon
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.FilledIconToggleButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.juandev.otobit.presentation.ui.components.ArtworkBackdrop
import com.juandev.otobit.presentation.ui.components.ChunkyIconButton
import com.juandev.otobit.presentation.ui.components.ChunkyTonalIconButton
import com.juandev.otobit.presentation.ui.components.PlayPauseIcon
import com.juandev.otobit.presentation.ui.components.ToggleGlyph
import com.juandev.otobit.presentation.ui.components.ToggleMotion
import com.juandev.otobit.presentation.ui.components.pressBounce
import com.juandev.otobit.presentation.ui.components.OtobitDialog
import com.juandev.otobit.presentation.ui.components.OtobitMenu
import com.juandev.otobit.presentation.ui.components.OtobitMenuItem
import com.juandev.otobit.presentation.ui.components.OtobitSheet
import com.juandev.otobit.presentation.ui.components.WavySeekBar
import com.juandev.otobit.R
import com.juandev.otobit.core.external.MusicPlatform
import com.juandev.otobit.core.external.openOnPlatform
import com.juandev.otobit.core.lyrics.openSongMeaning
import com.juandev.otobit.core.player.songCountLabel
import com.juandev.otobit.domain.player.QueueItem
import com.juandev.otobit.domain.player.RepeatMode

@Composable
fun AudioPlayerScreen(
    onCollapse: () -> Unit,
    viewModel: PlayerViewModel = hiltViewModel(),
    lyricsViewModel: LyricsViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiStatePlayer.collectAsStateWithLifecycle()
    val lyricsState by lyricsViewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    PlayerScreenContent(
        state = uiState,
        onCollapse = onCollapse,
        onEvent = viewModel::onUIEvents,
        onLyricsVisibleChange = lyricsViewModel::setVisible,
        lyrics = { modifier ->
            LyricsPane(
                state = lyricsState,
                title = uiState.currentSelectedSong.title,
                artist = uiState.currentSelectedSong.artist,
                artworkUri = uiState.currentSelectedSong.artworkImgUri,
                onLineClick = lyricsViewModel::seekToLine,
                onAdjustOffset = lyricsViewModel::adjustOffset,
                onRetry = lyricsViewModel::retry,
                onSearch = lyricsViewModel::search,
                onChoose = lyricsViewModel::choose,
                onCloseSearch = lyricsViewModel::closeSearch,
                onCycleReadingMode = lyricsViewModel::cycleReadingMode,
                onOpenMeaning = {
                    openSongMeaning(context, uiState.currentSelectedSong.knownArtist.orEmpty(), uiState.currentSelectedSong.title)
                },
                modifier = modifier,
            )
        },
        onOpenOnPlatform = { platform ->
            openOnPlatform(context, platform, uiState.currentSelectedSong.knownArtist, uiState.currentSelectedSong.title)
        },
    )
}

@Composable
fun PlayerScreenContent(
    state: PlayerScreenUiState,
    onCollapse: () -> Unit,
    onEvent: (UIEventsPlayer) -> Unit,
    onLyricsVisibleChange: (Boolean) -> Unit = {},
    lyrics: @Composable (Modifier) -> Unit = {},
    onOpenOnPlatform: (MusicPlatform) -> Unit = {},
) {
    var showLyrics by rememberSaveable { mutableStateOf(false) }
    var showMore by remember { mutableStateOf(false) }
    var showQueue by rememberSaveable { mutableStateOf(false) }
    var showSleepTimer by rememberSaveable { mutableStateOf(false) }
    val sleepTimerActive = (state.sleepTimerEndsAtMs ?: 0L) > System.currentTimeMillis()
    val colors = MaterialTheme.colorScheme

    DisposableEffect(showLyrics) {
        onLyricsVisibleChange(showLyrics)
        onDispose { onLyricsVisibleChange(false) }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        // Lyrics sit on the blurred artwork (Apple Music); the artwork view follows the player background setting.
        ArtworkBackdrop(
            background = if (showLyrics) PlayerBackground.BLUR else state.background,
            artworkUri = state.currentSelectedSong.artworkImgUri,
        )

        Column(modifier = Modifier.fillMaxSize().statusBarsPadding().padding(vertical = 16.dp)) {
            if (showLyrics) {
                lyrics(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 24.dp))
            } else {
                ArtworkCarousel(state, onEvent, Modifier.weight(1f).fillMaxWidth())
                Spacer(Modifier.height(16.dp))
                TrackTitle(state, Modifier.padding(horizontal = 24.dp))
            }

            Column(Modifier.padding(horizontal = 24.dp)) {
                Spacer(Modifier.height(12.dp))
                WavySeekBar(progress = state.progress, isPlaying = state.isPlaying, onSeek = { onEvent(UIEventsPlayer.SeekToProgress(it)) })
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(state.progressString, style = MaterialTheme.typography.labelMedium)
                    Text(state.durationString, style = MaterialTheme.typography.labelMedium)
                }

                Spacer(Modifier.height(8.dp))
                MainControls(
                    isPlaying = state.isPlaying,
                    shuffleEnabled = state.shuffleEnabled,
                    repeatMode = state.repeatMode,
                    onShuffle = { onEvent(UIEventsPlayer.ToggleShuffle) },
                    onRepeat = { onEvent(UIEventsPlayer.CycleRepeatMode) },
                    onPrevious = { onEvent(UIEventsPlayer.SeekToPrevious) },
                    onPlayPause = { onEvent(UIEventsPlayer.PlayPause) },
                    onNext = { onEvent(UIEventsPlayer.SeekToNext) },
                )

                Spacer(Modifier.height(12.dp))
                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    ChunkyIconButton(onClick = onCollapse) {
                        Icon(painterResource(R.drawable.ic_chunky_collapse), contentDescription = "Close player")
                    }
                    Spacer(Modifier.weight(1f))
                    ChunkyIconButton(onClick = { showSleepTimer = true }) {
                        ToggleGlyph(
                            R.drawable.ic_chunky_sleep, sleepTimerActive, motion = ToggleMotion.BOUNCE, contentDescription = "Sleep timer",
                            tint = if (sleepTimerActive) colors.primary else LocalContentColor.current,
                        )
                    }
                    ChunkyIconButton(onClick = { showLyrics = !showLyrics }) {
                        ToggleGlyph(
                            R.drawable.ic_chunky_lyrics, showLyrics, motion = ToggleMotion.BOUNCE, contentDescription = "Lyrics",
                            tint = if (showLyrics) colors.primary else LocalContentColor.current,
                        )
                    }
                    ChunkyIconButton(onClick = { onEvent(UIEventsPlayer.ToggleFavorite) }) {
                        FavoriteIcon(isFavorite = state.isFavorite, contentDescription = if (state.isFavorite) "Remove from favorites" else "Add to favorites")
                    }
                    ChunkyIconButton(onClick = { showQueue = true }) {
                        Icon(painterResource(R.drawable.ic_chunky_queue), contentDescription = "Queue")
                    }
                    Box {
                        ChunkyIconButton(onClick = { showMore = true }) {
                            Icon(painterResource(R.drawable.ic_chunky_more), contentDescription = "More")
                        }
                        OtobitMenu(expanded = showMore, onDismissRequest = { showMore = false }) {
                            // Opens the song as a search in that app, to add it to a playlist there.
                            MusicPlatform.entries.forEach { platform ->
                                OtobitMenuItem(
                                    text = "Find on ${platform.label}",
                                    onClick = { showMore = false; onOpenOnPlatform(platform) },
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showQueue) {
        QueueSheet(
            queue = state.queue,
            currentIndex = state.currentQueueIndex,
            onPlay = { onEvent(UIEventsPlayer.PlayQueueItem(it)) },
            onRemove = { onEvent(UIEventsPlayer.RemoveQueueItem(it)) },
            onDismiss = { showQueue = false },
        )
    }
    if (showSleepTimer) {
        SleepTimerDialog(
            endsAtMs = state.sleepTimerEndsAtMs.takeIf { sleepTimerActive },
            onSelect = { minutes ->
                onEvent(UIEventsPlayer.SetSleepTimer(minutes))
                showSleepTimer = false
            },
            onDismiss = { showSleepTimer = false },
        )
    }
}

/** Queue artwork in play order; the neighbors peek at the edges and a settled swipe jumps to that song. */
@Composable
private fun ArtworkCarousel(state: PlayerScreenUiState, onEvent: (UIEventsPlayer) -> Unit, modifier: Modifier) {
    val queue = state.queue
    val current = queue.indexOfFirst { it.index == state.currentQueueIndex }
    if (queue.isEmpty() || current < 0) {
        BoxWithConstraints(modifier.padding(horizontal = 24.dp), contentAlignment = Alignment.Center) {
            Artwork(state.currentSelectedSong.artworkImgUri, Modifier.size(minOf(maxWidth, maxHeight)).softShadow(), ARTWORK_SHAPE)
        }
        return
    }
    val pagerState = rememberPagerState(initialPage = current) { queue.size }
    val currentPage by rememberUpdatedState(current)
    val latestQueue by rememberUpdatedState(queue)
    // The song changed (next, queue tap, auto-advance): bring its page to the middle.
    LaunchedEffect(current, queue.size) {
        if (pagerState.currentPage != current) pagerState.animateScrollToPage(current)
    }
    // Only a swipe the user settled on starts playback; pages reached by the effect above match the song already.
    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.settledPage }.collect { page ->
            if (page != currentPage) latestQueue.getOrNull(page)?.let { onEvent(UIEventsPlayer.PlayQueueItem(it.index)) }
        }
    }
    HorizontalPager(
        state = pagerState,
        contentPadding = PaddingValues(horizontal = 40.dp),
        pageSpacing = 16.dp,
        key = { queue[it].index },
        modifier = modifier,
    ) { page ->
        BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Artwork(queue[page].artworkUri, Modifier.size(minOf(maxWidth, maxHeight)).softShadow(), ARTWORK_SHAPE)
        }
    }
}

private val ARTWORK_SHAPE = RoundedCornerShape(28.dp)

@Composable
private fun Modifier.softShadow(): Modifier =
    shadow(14.dp, ARTWORK_SHAPE, ambientColor = MaterialTheme.colorScheme.primary, spotColor = MaterialTheme.colorScheme.primary)

@Composable
private fun Artwork(uri: String?, modifier: Modifier, shape: RoundedCornerShape) {
    AsyncImage(
        model = uri,
        contentDescription = "Album art",
        contentScale = ContentScale.Crop,
        placeholder = painterResource(R.drawable.ic_music_note),
        error = painterResource(R.drawable.ic_music_note),
        modifier = modifier.clip(shape).background(MaterialTheme.colorScheme.surfaceContainerHigh),
    )
}

@Composable
private fun TrackTitle(state: PlayerScreenUiState, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = state.currentSelectedSong.title,
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            maxLines = 1,
            modifier = Modifier.basicMarquee(),
        )
        Text(
            text = state.currentSelectedSong.artist,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** Repeat · previous · squircle play/pause · next · shuffle, evenly spaced. */
@Composable
private fun MainControls(
    isPlaying: Boolean,
    shuffleEnabled: Boolean,
    repeatMode: RepeatMode,
    onShuffle: () -> Unit,
    onRepeat: () -> Unit,
    onPrevious: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ChunkyIconButton(onClick = onRepeat) {
            ToggleGlyph(
                icon = if (repeatMode == RepeatMode.ONE) R.drawable.ic_chunky_repeat_one else R.drawable.ic_chunky_repeat,
                active = repeatMode != RepeatMode.OFF,
                motion = ToggleMotion.FLICK,
                contentDescription = "Repeat",
                tint = if (repeatMode != RepeatMode.OFF) colors.primary else colors.onSurfaceVariant,
            )
        }
        ChunkyIconButton(onClick = onPrevious, modifier = Modifier.size(56.dp)) {
            Icon(painterResource(R.drawable.ic_chunky_skip_previous), contentDescription = "Previous", modifier = Modifier.size(32.dp))
        }
        val playSource = remember { MutableInteractionSource() }
        Button(
            onClick = onPlayPause,
            shape = RoundedCornerShape(28.dp),
            interactionSource = playSource,
            contentPadding = PaddingValues(0.dp),
            colors = ButtonDefaults.buttonColors(containerColor = colors.primaryContainer, contentColor = colors.onPrimaryContainer),
            modifier = Modifier.size(80.dp).pressBounce(playSource),
        ) {
            PlayPauseIcon(isPlaying = isPlaying, size = 40.dp)
        }
        ChunkyIconButton(onClick = onNext, modifier = Modifier.size(56.dp)) {
            Icon(painterResource(R.drawable.ic_chunky_skip_next), contentDescription = "Next", modifier = Modifier.size(32.dp))
        }
        ChunkyIconButton(onClick = onShuffle) {
            ToggleGlyph(
                icon = R.drawable.ic_chunky_shuffle,
                active = shuffleEnabled,
                motion = ToggleMotion.WIGGLE,
                contentDescription = "Shuffle",
                tint = if (shuffleEnabled) colors.primary else colors.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun QueueSheet(
    queue: List<QueueItem>,
    currentIndex: Int,
    onPlay: (Int) -> Unit,
    onRemove: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val listState = rememberLazyListState(
        initialFirstVisibleItemIndex = queue.indexOfFirst { it.index == currentIndex }.coerceAtLeast(0)
    )
    OtobitSheet(onDismissRequest = onDismiss) {
        Text(
            text = "Queue · ${songCountLabel(queue.size)}",
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
        )
        LazyColumn(state = listState) {
            items(queue, key = { it.index }) { item ->
                val isCurrent = item.index == currentIndex
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 2.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(if (isCurrent) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainerLow)
                        .clickable { onPlay(item.index) }
                        .padding(8.dp),
                ) {
                    AsyncImage(
                        model = item.artworkUri,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        error = painterResource(R.drawable.ic_music_note),
                        modifier = Modifier.size(48.dp).clip(RoundedCornerShape(12.dp)),
                    )
                    Column(modifier = Modifier.weight(1f).padding(horizontal = 12.dp)) {
                        Text(item.title, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold)
                        Text(
                            item.artist,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (!isCurrent) {
                        IconButton(onClick = { onRemove(item.index) }) {
                            Icon(painterResource(R.drawable.ic_close), contentDescription = "Remove from queue")
                        }
                    }
                }
            }
        }
    }
}

private val SLEEP_TIMER_MINUTES = listOf(15, 30, 45, 60, 90, 120)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SleepTimerDialog(endsAtMs: Long?, onSelect: (Int?) -> Unit, onDismiss: () -> Unit) {
    OtobitDialog(
        onDismissRequest = onDismiss,
        title = "Sleep timer",
        confirmButton = if (endsAtMs != null) {
            { Button(onClick = { onSelect(null) }) { Text("Turn off") } }
        } else null,
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    ) {
        if (endsAtMs != null) {
            val minutesLeft = ((endsAtMs - System.currentTimeMillis()) / 60_000L) + 1
            Text("Pauses in about $minutesLeft min", modifier = Modifier.padding(bottom = 12.dp))
        }
        FlowRow(
            maxItemsInEachRow = 3,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            SLEEP_TIMER_MINUTES.forEach { minutes ->
                val source = remember { MutableInteractionSource() }
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .weight(1f)
                        .height(64.dp)
                        .pressBounce(source)
                        .clip(RoundedCornerShape(20.dp))
                        .background(MaterialTheme.colorScheme.secondaryContainer)
                        .clickable(interactionSource = source, indication = LocalIndication.current) { onSelect(minutes) },
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("$minutes", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSecondaryContainer)
                        Text("min", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSecondaryContainer)
                    }
                }
            }
        }
    }
}
