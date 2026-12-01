package com.juandev.otobit.presentation.screens.player

import androidx.annotation.DrawableRes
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
        lyrics = { modifier ->
            LyricsPane(
                state = lyricsState,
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
    lyrics: @Composable (Modifier) -> Unit = {},
    onOpenOnPlatform: (MusicPlatform) -> Unit = {},
) {
    var showLyrics by rememberSaveable { mutableStateOf(false) }
    var showMore by remember { mutableStateOf(false) }
    var showQueue by rememberSaveable { mutableStateOf(false) }
    var showSleepTimer by rememberSaveable { mutableStateOf(false) }
    val sleepTimerActive = (state.sleepTimerEndsAtMs ?: 0L) > System.currentTimeMillis()

    Box(modifier = Modifier.fillMaxSize()) {
        ArtworkBackdrop(background = state.background, artworkUri = state.currentSelectedSong.artworkImgUri)

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 24.dp, vertical = 16.dp),
        ) {
            ChunkyIconButton(onClick = onCollapse) {
                Icon(painterResource(R.drawable.ic_chunky_collapse), contentDescription = "Close player")
            }

            if (showLyrics) {
                // Lyrics take the artwork's place; the track shrinks to a row, as in Metrolist.
                lyrics(Modifier.weight(1f).fillMaxWidth())
                Spacer(Modifier.height(12.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Artwork(state.currentSelectedSong.artworkImgUri, Modifier.size(56.dp), RoundedCornerShape(16.dp))
                    Column(Modifier.padding(start = 12.dp)) { TrackTitle(state) }
                }
            } else {
                Spacer(Modifier.weight(1f))
                Artwork(state.currentSelectedSong.artworkImgUri, Modifier.fillMaxWidth().aspectRatio(1f), RoundedCornerShape(28.dp))
                Spacer(Modifier.weight(1f))
                TrackTitle(state)
            }

            Spacer(Modifier.height(16.dp))
            WavySeekBar(progress = state.progress, isPlaying = state.isPlaying, onSeek = { onEvent(UIEventsPlayer.SeekToProgress(it)) })
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(state.progressString, style = MaterialTheme.typography.labelMedium)
                Text(state.durationString, style = MaterialTheme.typography.labelMedium)
            }

            Spacer(Modifier.height(16.dp))
            MainControls(
                isPlaying = state.isPlaying,
                onPrevious = { onEvent(UIEventsPlayer.SeekToPrevious) },
                onPlayPause = { onEvent(UIEventsPlayer.PlayPause) },
                onNext = { onEvent(UIEventsPlayer.SeekToNext) },
            )

            Spacer(Modifier.height(24.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ChunkyTonalIconButton(onClick = { showQueue = true }, modifier = Modifier.size(56.dp)) {
                    Icon(painterResource(R.drawable.ic_chunky_queue), contentDescription = "Queue")
                }
                ToggleAction(R.drawable.ic_chunky_sleep, "Sleep timer", ToggleMotion.BOUNCE, checked = sleepTimerActive) { showSleepTimer = true }
                ToggleAction(R.drawable.ic_chunky_shuffle, "Shuffle", ToggleMotion.WIGGLE, checked = state.shuffleEnabled) {
                    onEvent(UIEventsPlayer.ToggleShuffle)
                }
                ToggleAction(R.drawable.ic_chunky_lyrics, "Lyrics", ToggleMotion.BOUNCE, checked = showLyrics) { showLyrics = !showLyrics }
                ToggleAction(
                    icon = if (state.repeatMode == RepeatMode.ONE) R.drawable.ic_chunky_repeat_one else R.drawable.ic_chunky_repeat,
                    description = "Repeat",
                    motion = ToggleMotion.FLICK,
                    checked = state.repeatMode != RepeatMode.OFF,
                ) { onEvent(UIEventsPlayer.CycleRepeatMode) }
                Spacer(Modifier.weight(1f))
                Box {
                    ChunkyTonalIconButton(onClick = { showMore = true }, modifier = Modifier.size(56.dp)) {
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
private fun TrackTitle(state: PlayerScreenUiState) {
    Text(
        text = state.currentSelectedSong.title,
        style = MaterialTheme.typography.headlineSmall,
        fontWeight = FontWeight.Bold,
        maxLines = 1,
        modifier = Modifier.basicMarquee(),
    )
    Text(
        text = state.currentSelectedSong.artist,
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

@Composable
private fun MainControls(
    isPlaying: Boolean,
    onPrevious: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().height(88.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ChunkyTonalIconButton(
            onClick = onPrevious,
            shape = RoundedCornerShape(32.dp),
            modifier = Modifier.width(80.dp).height(88.dp),
        ) { Icon(painterResource(R.drawable.ic_chunky_skip_previous), contentDescription = "Previous") }

        val playSource = remember { MutableInteractionSource() }
        Button(
            onClick = onPlayPause,
            shape = CircleShape,
            interactionSource = playSource,
            modifier = Modifier.weight(1f).height(88.dp).pressBounce(playSource),
        ) {
            PlayPauseIcon(isPlaying = isPlaying, size = 32.dp)
            Spacer(Modifier.width(12.dp))
            Text(if (isPlaying) "Pause" else "Play", style = MaterialTheme.typography.titleLarge)
        }

        ChunkyTonalIconButton(
            onClick = onNext,
            shape = RoundedCornerShape(32.dp),
            modifier = Modifier.width(80.dp).height(88.dp),
        ) { Icon(painterResource(R.drawable.ic_chunky_skip_next), contentDescription = "Next") }
    }
}

@Composable
private fun ToggleAction(
    @DrawableRes icon: Int,
    description: String,
    motion: ToggleMotion,
    checked: Boolean,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val source = remember { MutableInteractionSource() }
    val colors = IconButtonDefaults.filledTonalIconToggleButtonColors()
    FilledIconToggleButton(
        checked = checked,
        onCheckedChange = { onClick() },
        enabled = enabled,
        colors = colors,
        interactionSource = source,
        modifier = Modifier.size(56.dp).pressBounce(source),
    ) {
        ToggleGlyph(
            icon = icon,
            active = checked,
            motion = motion,
            contentDescription = description,
            tint = if (checked) colors.checkedContentColor else colors.contentColor,
        )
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

private val SLEEP_TIMER_MINUTES = listOf(15, 30, 45, 60, 90)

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
            Text("Pauses in about $minutesLeft min", modifier = Modifier.padding(bottom = 8.dp))
        }
        SLEEP_TIMER_MINUTES.forEach { minutes ->
            TextButton(onClick = { onSelect(minutes) }, modifier = Modifier.fillMaxWidth()) {
                Text("$minutes minutes")
            }
        }
    }
}
