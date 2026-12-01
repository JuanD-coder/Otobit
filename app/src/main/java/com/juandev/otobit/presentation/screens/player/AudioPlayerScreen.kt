package com.juandev.otobit.presentation.screens.player

import android.os.Build
import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconToggleButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberSliderState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.juandev.otobit.R
import com.juandev.otobit.core.external.MusicPlatform
import com.juandev.otobit.core.external.openOnPlatform
import com.juandev.otobit.core.lyrics.openSongMeaning
import com.juandev.otobit.core.player.songCountLabel
import com.juandev.otobit.domain.model.PlayerBackground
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
        PlayerBackdrop(background = state.background, artworkUri = state.currentSelectedSong.artworkImgUri)

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 24.dp, vertical = 16.dp),
        ) {
            IconButton(onClick = onCollapse) {
                Icon(painterResource(R.drawable.ic_collapse), contentDescription = "Close player")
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
            SeekBar(progress = state.progress, onSeek = { onEvent(UIEventsPlayer.SeekToProgress(it)) })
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
                FilledTonalIconButton(onClick = { showQueue = true }, modifier = Modifier.size(56.dp)) {
                    Icon(painterResource(R.drawable.list_music), contentDescription = "Queue")
                }
                ToggleAction(R.drawable.sleep_score, "Sleep timer", checked = sleepTimerActive) { showSleepTimer = true }
                ToggleAction(R.drawable.shuffle, "Shuffle", checked = state.shuffleEnabled) {
                    onEvent(UIEventsPlayer.ToggleShuffle)
                }
                ToggleAction(R.drawable.ic_lyrics, "Lyrics", checked = showLyrics) { showLyrics = !showLyrics }
                ToggleAction(
                    icon = if (state.repeatMode == RepeatMode.ONE) R.drawable.ic_repeat_one else R.drawable.repeat,
                    description = "Repeat",
                    checked = state.repeatMode != RepeatMode.OFF,
                ) { onEvent(UIEventsPlayer.CycleRepeatMode) }
                Spacer(Modifier.weight(1f))
                Box {
                    FilledTonalIconButton(onClick = { showMore = true }, modifier = Modifier.size(56.dp)) {
                        Icon(painterResource(R.drawable.more_options), contentDescription = "More")
                    }
                    DropdownMenu(expanded = showMore, onDismissRequest = { showMore = false }) {
                        // Opens the song as a search in that app, to add it to a playlist there.
                        MusicPlatform.entries.forEach { platform ->
                            DropdownMenuItem(
                                text = { Text("Find on ${platform.label}") },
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
private fun PlayerBackdrop(background: PlayerBackground, artworkUri: String?) {
    val colors = MaterialTheme.colorScheme
    val gradient = Modifier.background(Brush.verticalGradient(listOf(colors.primaryContainer, colors.surface)))
    when {
        background == PlayerBackground.BLUR && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            AsyncImage(
                model = artworkUri,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize().blur(64.dp),
            )
            Box(Modifier.fillMaxSize().background(colors.surface.copy(alpha = 0.55f)))
        }
        background == PlayerBackground.PLAIN -> Box(Modifier.fillMaxSize().background(colors.surface))
        // Gradient, and Blur on Android 11 where blur is not available.
        else -> Box(Modifier.fillMaxSize().then(gradient))
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SeekBar(progress: Float, onSeek: (Float) -> Unit) {
    val currentOnSeek by rememberUpdatedState(onSeek)
    val interaction = remember { MutableInteractionSource() }
    val dragged by interaction.collectIsDraggedAsState()
    val pressed by interaction.collectIsPressedAsState()
    val sliderState = rememberSliderState(trackRange = 0f..100f)
    // Follow playback unless the user is holding the thumb.
    LaunchedEffect(progress, dragged, pressed) {
        if (!dragged && !pressed) sliderState.value = progress
    }
    Slider(
        state = sliderState,
        onValueChange = { sliderState.value = it },
        onValueChangeFinished = { currentOnSeek(sliderState.value) },
        interactionSource = interaction,
        modifier = Modifier.fillMaxWidth(),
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
        FilledTonalIconButton(
            onClick = onPrevious,
            shape = RoundedCornerShape(32.dp),
            modifier = Modifier.width(80.dp).height(88.dp),
        ) { Icon(painterResource(R.drawable.ic_skip_previous), contentDescription = "Previous") }

        Button(
            onClick = onPlayPause,
            shape = CircleShape,
            modifier = Modifier.weight(1f).height(88.dp),
        ) {
            Icon(painterResource(if (isPlaying) R.drawable.ic_pause else R.drawable.ic_play), contentDescription = null)
            Spacer(Modifier.width(12.dp))
            Text(if (isPlaying) "Pause" else "Play", style = MaterialTheme.typography.titleLarge)
        }

        FilledTonalIconButton(
            onClick = onNext,
            shape = RoundedCornerShape(32.dp),
            modifier = Modifier.width(80.dp).height(88.dp),
        ) { Icon(painterResource(R.drawable.skip_next), contentDescription = "Next") }
    }
}

@Composable
private fun ToggleAction(
    @DrawableRes icon: Int,
    description: String,
    checked: Boolean,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    FilledIconToggleButton(
        checked = checked,
        onCheckedChange = { onClick() },
        enabled = enabled,
        colors = IconButtonDefaults.filledTonalIconToggleButtonColors(),
        modifier = Modifier.size(56.dp),
    ) { Icon(painterResource(icon), contentDescription = description) }
}

@OptIn(ExperimentalMaterial3Api::class)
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
    ModalBottomSheet(onDismissRequest = onDismiss) {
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
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Sleep timer") },
        text = {
            Column {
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
        },
        confirmButton = {
            if (endsAtMs != null) TextButton(onClick = { onSelect(null) }) { Text("Turn off") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
