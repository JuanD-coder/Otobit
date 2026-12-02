package com.juandev.otobit.presentation.screens.player

import com.juandev.otobit.presentation.ui.components.RomajiLine
import androidx.activity.compose.BackHandler
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonGroup
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.juandev.otobit.R
import com.juandev.otobit.core.external.MusicPlatform
import com.juandev.otobit.core.external.openArtistOnPlatform
import com.juandev.otobit.core.external.openOnPlatform
import com.juandev.otobit.core.lyrics.openSongMeaning
import com.juandev.otobit.domain.model.PlayerBackground
import com.juandev.otobit.domain.player.RepeatMode
import com.juandev.otobit.presentation.screens.playlist.AddToPlaylistDialog
import com.juandev.otobit.presentation.ui.components.ArtworkBackdrop
import com.juandev.otobit.presentation.ui.components.ChunkyIconButton
import com.juandev.otobit.presentation.ui.components.FavoriteIcon
import com.juandev.otobit.presentation.ui.components.OtobitDialog
import com.juandev.otobit.presentation.ui.components.PlayPauseIcon
import com.juandev.otobit.presentation.ui.components.ToggleGlyph
import com.juandev.otobit.presentation.ui.components.ToggleMotion
import com.juandev.otobit.presentation.ui.components.bleedIntoSystemBars
import com.juandev.otobit.presentation.ui.components.dismissOnDrag
import com.juandev.otobit.presentation.ui.components.pressBounce
import com.juandev.otobit.presentation.ui.components.rememberDismissState
import com.juandev.otobit.presentation.ui.components.rememberReducedMotion
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay

@Composable
fun AudioPlayerScreen(
    onCollapse: () -> Unit,
    onOpenAlbum: (albumId: Long, title: String) -> Unit = { _, _ -> },
    onOpenArtist: (String) -> Unit = {},
    onEditInfo: (songId: Long) -> Unit = {},
    viewModel: PlayerViewModel = hiltViewModel(),
    lyricsViewModel: LyricsViewModel = hiltViewModel(),
    artistLinks: ArtistLinksViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiStatePlayer.collectAsStateWithLifecycle()
    val lyricsState by lyricsViewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var addingToPlaylist by remember { mutableStateOf(false) }
    val song = uiState.currentSelectedSong
    val targets = songMenuTargets(song)
    val artistProfile by remember(song.knownArtist) { artistLinks.profileOf(song.knownArtist) }.collectAsStateWithLifecycle(null)
    val menuActions = SongMenuActions(
        onEditInfo = { if (song.id != EMPTY_SONG_DATA.id) onEditInfo(song.id) },
        onAddToPlaylist = { addingToPlaylist = true },
        onGoToAlbum = targets.albumId?.let { id -> { onOpenAlbum(id, targets.albumTitle) } },
        onGoToArtist = targets.artist?.let { name -> { onOpenArtist(name) } },
        onOpenOnPlatform = { platform -> openOnPlatform(context, platform, song.knownArtist, song.title) },
        onOpenMeaning = { openSongMeaning(context, song.knownArtist.orEmpty(), song.title) },
        onOpenArtistOnPlatform = song.knownArtist?.let { artist ->
            { platform ->
                val url = if (platform == MusicPlatform.SPOTIFY) artistProfile?.spotifyUrl else artistProfile?.youtubeMusicUrl
                openArtistOnPlatform(context, platform, artist, url)
            }
        },
    )
    PlayerScreenContent(
        state = uiState,
        onCollapse = onCollapse,
        onEvent = viewModel::onUIEvents,
        menuActions = menuActions,
        onLyricsVisibleChange = lyricsViewModel::setVisible,
        lyrics = { modifier, onClose, controls ->
            LyricsPane(
                state = lyricsState,
                title = song.title,
                artist = song.artist,
                artworkUri = song.artworkImgUri,
                onLineClick = lyricsViewModel::seekToLine,
                onAdjustOffset = lyricsViewModel::adjustOffset,
                onRetry = lyricsViewModel::retry,
                onSearch = lyricsViewModel::search,
                onChoose = lyricsViewModel::choose,
                onCloseSearch = lyricsViewModel::closeSearch,
                onCycleReadingMode = lyricsViewModel::cycleReadingMode,
                onCycleAnimation = lyricsViewModel::cycleAnimation,
                menuActions = menuActions,
                onClose = onClose,
                modifier = modifier,
                controls = controls,
            )
        },
    )
    if (addingToPlaylist && song.id != EMPTY_SONG_DATA.id) {
        AddToPlaylistDialog(songIds = listOf(song.id), onDismiss = { addingToPlaylist = false })
    }
}

@Composable
fun PlayerScreenContent(
    state: PlayerScreenUiState,
    onCollapse: () -> Unit,
    onEvent: (UIEventsPlayer) -> Unit,
    menuActions: SongMenuActions,
    onLyricsVisibleChange: (Boolean) -> Unit = {},
    lyrics: @Composable (Modifier, () -> Unit, @Composable () -> Unit) -> Unit = { _, _, _ -> },
) {
    var showLyrics by rememberSaveable { mutableStateOf(false) }
    var showQueue by rememberSaveable { mutableStateOf(false) }
    var showSleepTimer by rememberSaveable { mutableStateOf(false) }
    val reduced = rememberReducedMotion()
    // Ticks while a sleep timer runs so the pill's remaining minutes stay current.
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(state.sleepTimerEndsAtMs) {
        while (state.sleepTimerEndsAtMs != null) {
            now = System.currentTimeMillis()
            delay(15_000)
        }
    }
    val sleepLabel = sleepRemainingLabel(state.sleepTimerEndsAtMs, now)
    val sleepTimerActive = sleepLabel != null

    // Dragging down closes the lyrics view when it is open (it fades back to the player), otherwise the player.
    val dismiss = rememberDismissState(reduced, slideOut = { !showLyrics }) { if (showLyrics) showLyrics = false else onCollapse() }
    BackHandler(enabled = showLyrics) { showLyrics = false }
    PredictiveBackHandler(enabled = !showLyrics) { events ->
        try {
            events.collect { dismiss.back = it.progress }
            dismiss.finish()
        } catch (e: CancellationException) {
            dismiss.back = 0f
            throw e
        }
    }

    DisposableEffect(showLyrics) {
        onLyricsVisibleChange(showLyrics)
        onDispose { onLyricsVisibleChange(false) }
    }

    Box(
        modifier = Modifier
            .bleedIntoSystemBars()
            .fillMaxSize()
            .dismissOnDrag(dismiss, reduced)
            .semantics { customActions = listOf(CustomAccessibilityAction(if (showLyrics) "Close lyrics" else "Close player") { dismiss.finish(); true }) },
    ) {
        // Lyrics sit on the blurred artwork (Apple Music); the artwork view follows the player background setting.
        ArtworkBackdrop(
            background = if (showLyrics) PlayerBackground.BLUR else state.background,
            artworkUri = state.currentSelectedSong.artworkImgUri,
        )

        Crossfade(showLyrics, animationSpec = if (reduced) snap() else tween(260), label = "playerOrLyrics") { lyricsShown ->
            if (lyricsShown) {
                // Lyrics only: the player controls come back as a compact overlay when the lyrics are tapped.
                Column(Modifier.fillMaxSize().statusBarsPadding()) {
                    lyrics(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 24.dp), { showLyrics = false }) {
                        CompactControls(state, onEvent)
                    }
                }
            } else {
                Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(bottom = 16.dp)) {
                    PlayerTopBar(menuActions)
                    ArtworkCarousel(state, onEvent, Modifier.weight(1f).fillMaxWidth())
                    Spacer(Modifier.height(16.dp))
                    TrackTitle(state, reduced, Modifier.padding(horizontal = 24.dp))
                    Spacer(Modifier.height(16.dp))
                    Column(Modifier.padding(horizontal = 24.dp)) { PlayerSeekBar(state, onEvent) }
                    Spacer(Modifier.height(8.dp))
                    MainControls(
                        isPlaying = state.isPlaying,
                        onPrevious = { onEvent(UIEventsPlayer.SeekToPrevious) },
                        onPlayPause = { onEvent(UIEventsPlayer.PlayPause) },
                        onNext = { onEvent(UIEventsPlayer.SeekToNext) },
                    )
                    Spacer(Modifier.height(24.dp))
                    ActionPill(
                        state = state,
                        sleepLabel = sleepLabel,
                        onShuffle = { onEvent(UIEventsPlayer.ToggleShuffle) },
                        onRepeat = { onEvent(UIEventsPlayer.CycleRepeatMode) },
                        onSleep = { showSleepTimer = true },
                        onLyrics = { showLyrics = true },
                        onFavorite = { onEvent(UIEventsPlayer.ToggleFavorite) },
                        onQueue = { showQueue = true },
                        modifier = Modifier.padding(horizontal = 24.dp),
                    )
                }
            }
        }
    }

    if (showQueue) {
        QueueSheet(
            queue = state.queue,
            currentIndex = state.currentQueueIndex,
            isPlaying = state.isPlaying,
            shuffleEnabled = state.shuffleEnabled,
            repeatMode = state.repeatMode,
            sleepTimerActive = sleepTimerActive,
            onShuffle = { onEvent(UIEventsPlayer.ToggleShuffle) },
            onRepeat = { onEvent(UIEventsPlayer.CycleRepeatMode) },
            onSleepTimer = { showSleepTimer = true },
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

/** Grab handle (the player closes by dragging it down), a label and the song menu at the top right. */
@Composable
private fun PlayerTopBar(menuActions: SongMenuActions) {
    Box(Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 12.dp)) {
        Box(
            Modifier
                .align(Alignment.TopCenter)
                .padding(top = 8.dp)
                .size(width = 36.dp, height = 4.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)),
        )
        Text(
            "Now playing",
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.align(Alignment.CenterStart).padding(start = 12.dp),
        )
        SongMenuButton(menuActions, Modifier.align(Alignment.CenterEnd))
    }
}

@Composable
private fun PlayerSeekBar(state: PlayerScreenUiState, onEvent: (UIEventsPlayer) -> Unit) {
    com.juandev.otobit.presentation.ui.components.WavySeekBar(
        progress = state.progress,
        isPlaying = state.isPlaying,
        onSeek = { onEvent(UIEventsPlayer.SeekToProgress(it)) },
    )
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(state.progressString, style = MaterialTheme.typography.labelMedium)
        Text(state.durationString, style = MaterialTheme.typography.labelMedium)
    }
}

/** Overlay of the lyrics-only view: wavy bar plus previous · play/pause · next, centered. */
@Composable
private fun CompactControls(state: PlayerScreenUiState, onEvent: (UIEventsPlayer) -> Unit) {
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        PlayerSeekBar(state, onEvent)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ChunkyIconButton(onClick = { onEvent(UIEventsPlayer.SeekToPrevious) }, modifier = Modifier.size(56.dp)) {
                Icon(painterResource(R.drawable.ic_chunky_skip_previous), contentDescription = "Previous", modifier = Modifier.size(32.dp))
            }
            PlayPauseButton(state.isPlaying, { onEvent(UIEventsPlayer.PlayPause) }, size = 80.dp)
            ChunkyIconButton(onClick = { onEvent(UIEventsPlayer.SeekToNext) }, modifier = Modifier.size(56.dp)) {
                Icon(painterResource(R.drawable.ic_chunky_skip_next), contentDescription = "Next", modifier = Modifier.size(32.dp))
            }
        }
    }
}

@Composable
private fun PlayPauseButton(isPlaying: Boolean, onClick: () -> Unit, size: androidx.compose.ui.unit.Dp) {
    val colors = MaterialTheme.colorScheme
    val playSource = remember { MutableInteractionSource() }
    Button(
        onClick = onClick,
        shape = RoundedCornerShape(size * 0.35f),
        interactionSource = playSource,
        contentPadding = PaddingValues(0.dp),
        colors = ButtonDefaults.buttonColors(containerColor = colors.primary, contentColor = colors.onPrimary),
        modifier = Modifier.size(size).pressBounce(playSource),
    ) {
        PlayPauseIcon(isPlaying = isPlaying, size = size / 2)
    }
}

/** Previous · big play/pause · next, well spaced and centered. */
@Composable
private fun MainControls(isPlaying: Boolean, onPrevious: () -> Unit, onPlayPause: () -> Unit, onNext: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(24.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ChunkyIconButton(onClick = onPrevious, modifier = Modifier.size(72.dp)) {
            Icon(painterResource(R.drawable.ic_chunky_skip_previous), contentDescription = "Previous", modifier = Modifier.size(40.dp))
        }
        PlayPauseButton(isPlaying, onPlayPause, size = 92.dp)
        ChunkyIconButton(onClick = onNext, modifier = Modifier.size(72.dp)) {
            Icon(painterResource(R.drawable.ic_chunky_skip_next), contentDescription = "Next", modifier = Modifier.size(40.dp))
        }
    }
}

/**
 * One connected pill of toggles (Material 3 Expressive ButtonGroup, as Metrolist does): shuffle, repeat, sleep timer,
 * lyrics, favorite, queue. Each shows its state; the sleep timer grows to show the minutes left.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ActionPill(
    state: PlayerScreenUiState,
    sleepLabel: String?,
    onShuffle: () -> Unit,
    onRepeat: () -> Unit,
    onSleep: () -> Unit,
    onLyrics: () -> Unit,
    onFavorite: () -> Unit,
    onQueue: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val repeating = state.repeatMode != RepeatMode.OFF
    val sleepWeight by animateFloatAsState(if (sleepLabel != null) 1.7f else 1f, label = "sleepWeight")
    ButtonGroup(
        overflowIndicator = {}, // the six toggles always fit, so there is no overflow menu
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
    ) {
        fun pill(index: Int, checked: Boolean, weight: Float, description: String, onClick: () -> Unit, keepNeutral: Boolean = false, content: @Composable RowScope.() -> Unit) =
            customItem(
                buttonGroupContent = {
                    val source = remember { MutableInteractionSource() }
                    PillButton(index, 6, checked, description, onClick, keepNeutral, source, Modifier.weight(weight).animateWidth(source), content)
                },
                menuContent = {},
            )
        pill(0, state.shuffleEnabled, 1f, "Shuffle", onShuffle) {
            ToggleGlyph(R.drawable.ic_chunky_shuffle, state.shuffleEnabled, Modifier.size(24.dp), ToggleMotion.WIGGLE)
        }
        pill(1, repeating, 1f, "Repeat", onRepeat) {
            ToggleGlyph(
                if (state.repeatMode == RepeatMode.ONE) R.drawable.ic_chunky_repeat_one else R.drawable.ic_chunky_repeat,
                repeating, Modifier.size(24.dp), ToggleMotion.FLICK,
            )
        }
        pill(2, sleepLabel != null, sleepWeight, "Sleep timer", onSleep) {
            ToggleGlyph(R.drawable.ic_chunky_sleep, sleepLabel != null, Modifier.size(24.dp), ToggleMotion.BOUNCE)
            AnimatedVisibility(sleepLabel != null) {
                Text(sleepLabel.orEmpty(), style = MaterialTheme.typography.labelLarge, maxLines = 1, modifier = Modifier.padding(start = 4.dp))
            }
        }
        pill(3, false, 1f, "Lyrics", onLyrics) {
            ToggleGlyph(R.drawable.ic_chunky_lyrics, false, Modifier.size(24.dp), ToggleMotion.BOUNCE)
        }
        // The star is primary when on, so its container stays neutral instead of primaryContainer.
        pill(4, state.isFavorite, 1f, if (state.isFavorite) "Remove from favorites" else "Add to favorites", onFavorite, keepNeutral = true) {
            FavoriteIcon(state.isFavorite, Modifier.size(24.dp), tint = colors.onSurfaceVariant)
        }
        pill(5, false, 1f, "Queue", onQueue) {
            Icon(painterResource(R.drawable.ic_chunky_queue), contentDescription = null, modifier = Modifier.size(24.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun PillButton(
    index: Int,
    count: Int,
    checked: Boolean,
    description: String,
    onClick: () -> Unit,
    keepNeutral: Boolean,
    source: MutableInteractionSource,
    modifier: Modifier,
    content: @Composable RowScope.() -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    ToggleButton(
        checked = checked,
        onCheckedChange = { onClick() },
        shapes = when (index) {
            0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
            count - 1 -> ButtonGroupDefaults.connectedTrailingButtonShapes()
            else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
        },
        colors = ToggleButtonDefaults.colors().copy(
            containerColor = colors.surfaceContainerHigh,
            contentColor = colors.onSurfaceVariant,
            checkedContainerColor = if (keepNeutral) colors.surfaceContainerHigh else colors.primaryContainer,
            checkedContentColor = if (keepNeutral) colors.onSurfaceVariant else colors.onPrimaryContainer,
        ),
        contentPadding = PaddingValues(horizontal = 8.dp),
        interactionSource = source,
        modifier = modifier.heightIn(min = 56.dp).semantics { contentDescription = description },
        content = content,
    )
}

/** Queue artwork in play order; the middle one is full size and the neighbors shrink and dim, so they feel farther away. */
@Composable
private fun ArtworkCarousel(state: PlayerScreenUiState, onEvent: (UIEventsPlayer) -> Unit, modifier: Modifier) {
    val queue = state.queue
    val current = queue.indexOfFirst { it.index == state.currentQueueIndex }
    BoxWithConstraints(modifier, contentAlignment = Alignment.Center) {
        // Sized from the height left over: as big as fits, never wider than the screen minus a margin.
        // Narrower than the screen so the shrunken neighbors peek in at the sides.
        val art = minOf(maxWidth * 0.8f, maxHeight * 0.94f)
        if (queue.isEmpty() || current < 0) {
            Artwork(state.currentSelectedSong.artworkImgUri, Modifier.size(art).softShadow())
            return@BoxWithConstraints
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
            contentPadding = PaddingValues(horizontal = (maxWidth - art) / 2),
            pageSpacing = 12.dp,
            key = { queue[it].index },
            modifier = Modifier.fillMaxSize(),
        ) { page ->
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Artwork(
                    queue[page].artworkUri,
                    Modifier
                        .size(art)
                        .graphicsLayer {
                            val offset = (pagerState.currentPage - page) + pagerState.currentPageOffsetFraction
                            val look = carouselLook(offset)
                            scaleX = look.scale; scaleY = look.scale; alpha = look.alpha
                            // Pull shrunken neighbors toward the middle by the space their shrinking freed.
                            translationX = offset.coerceIn(-1f, 1f) * size.width * (1f - look.scale) / 2f
                        }
                        .softShadow(),
                )
            }
        }
    }
}

private val ARTWORK_SHAPE = RoundedCornerShape(28.dp)

@Composable
private fun Modifier.softShadow(): Modifier =
    shadow(14.dp, ARTWORK_SHAPE, ambientColor = MaterialTheme.colorScheme.primary, spotColor = MaterialTheme.colorScheme.primary)

@Composable
private fun Artwork(uri: String?, modifier: Modifier) {
    AsyncImage(
        model = uri,
        contentDescription = "Album art",
        contentScale = ContentScale.Crop,
        placeholder = painterResource(R.drawable.ic_music_note),
        error = painterResource(R.drawable.ic_music_note),
        modifier = modifier.clip(ARTWORK_SHAPE).background(MaterialTheme.colorScheme.surfaceContainerHigh),
    )
}

/** Title and artist slide and fade when the song changes. */
@Composable
private fun TrackTitle(state: PlayerScreenUiState, reduced: Boolean, modifier: Modifier = Modifier) {
    AnimatedContent(
        targetState = state.currentSelectedSong.title to state.currentSelectedSong.artist,
        transitionSpec = {
            if (reduced) fadeIn(snap()) togetherWith fadeOut(snap())
            else (slideInVertically { it / 3 } + fadeIn()) togetherWith (slideOutVertically { -it / 3 } + fadeOut())
        },
        modifier = modifier.fillMaxWidth(),
        label = "trackTitle",
    ) { (title, artist) ->
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = title,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                maxLines = 1,
                modifier = Modifier.basicMarquee(),
            )
            RomajiLine(title, MaterialTheme.typography.labelLarge, TextAlign.Center)
            Text(
                text = artist,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            RomajiLine(artist, textAlign = TextAlign.Center)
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
