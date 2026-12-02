package com.juandev.otobit.presentation.screens.player

import com.juandev.otobit.domain.model.SongData
import com.juandev.otobit.presentation.ui.components.OtobitMessageHost
import com.juandev.otobit.presentation.screens.allsongs.DeleteSongsDialog
import com.juandev.otobit.presentation.screens.allsongs.SongDeleteRequests
import com.juandev.otobit.presentation.screens.allsongs.SongDeleteViewModel
import com.juandev.otobit.domain.player.QueueItem
import com.juandev.otobit.presentation.ui.components.ArtworkImage
import com.juandev.otobit.presentation.ui.theme.SystemBarIcons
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
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import com.juandev.otobit.presentation.ui.components.OnArtworkTheme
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
    deletion: SongDeleteViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiStatePlayer.collectAsStateWithLifecycle()
    val lyricsState by lyricsViewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var addingToPlaylist by remember { mutableStateOf(false) }
    // The song asked about, not the playing one: that may change while the dialog is open.
    var deleting by remember { mutableStateOf<SongData?>(null) }
    SongDeleteRequests(deletion)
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
        onDelete = if (song.id != EMPTY_SONG_DATA.id) ({ deleting = song }) else null,
    )
    Box(Modifier.fillMaxSize()) {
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
                isFavorite = uiState.isFavorite,
                onToggleFavorite = { viewModel.onUIEvents(UIEventsPlayer.ToggleFavorite) },
                menuActions = menuActions,
                onClose = onClose,
                modifier = modifier,
                controls = controls,
            )
        },
    )
    OtobitMessageHost(deletion.messages, Modifier.align(Alignment.BottomCenter).navigationBarsPadding())
    }
    deleting?.let { asked ->
        DeleteSongsDialog(1, asked.title, onConfirm = { deletion.delete(listOf(asked.id)); deleting = null }, onDismiss = { deleting = null })
    }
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
            immersive = true,
        )

        if (showLyrics || state.background == PlayerBackground.BLUR) SystemBarIcons(light = true)
        OnArtworkTheme(enabled = showLyrics || state.background == PlayerBackground.BLUR) {
        Crossfade(showLyrics, animationSpec = if (reduced) snap() else tween(260), label = "playerOrLyrics") { lyricsShown ->
            if (lyricsShown) {
                // Lyrics only: the player controls come back as a compact overlay when the lyrics are tapped.
                Column(Modifier.fillMaxSize().statusBarsPadding()) {
                    lyrics(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 24.dp), { showLyrics = false }) {
                        CompactControls(state, onEvent)
                    }
                }
            } else {
                BoxWithConstraints(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(bottom = 16.dp)) {
                    val next = remember(state.queue, state.currentQueueIndex, state.repeatMode) { nextUp(state.queue, state.currentQueueIndex, state.repeatMode) }
                    // On a short screen the cover needs the room more than the next song does.
                    val roomForNext = maxHeight > maxWidth * ART_WIDTH + CONTROLS_WITH_NEXT
                    // What is left over is shared between the groups, so no single gap grows.
                    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.SpaceBetween) {
                        Column(Modifier.weight(1f, fill = false)) {
                            PlayerTopBar(menuActions)
                            ArtworkCarousel(state, onEvent, Modifier.weight(1f, fill = false).fillMaxWidth())
                        }
                        Row(Modifier.padding(start = 24.dp, end = 24.dp, top = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                            TrackTitle(state, reduced, Modifier.weight(1f))
                            Spacer(Modifier.width(12.dp))
                            val favorite = if (state.isFavorite) "Remove from favorites" else "Add to favorites"
                            RoundButton(onClick = { onEvent(UIEventsPlayer.ToggleFavorite) }, description = favorite) {
                                FavoriteIcon(state.isFavorite, Modifier.size(24.dp))
                            }
                        }
                        Column(Modifier.padding(start = 24.dp, end = 24.dp, top = 8.dp)) {
                            PlayerSeekBar(state, onEvent)
                            Spacer(Modifier.height(12.dp))
                            TransportRow(
                                isPlaying = state.isPlaying,
                                onPrevious = { onEvent(UIEventsPlayer.SeekToPrevious) },
                                onPlayPause = { onEvent(UIEventsPlayer.PlayPause) },
                                onNext = { onEvent(UIEventsPlayer.SeekToNext) },
                                height = 72.dp,
                            )
                        }
                        ActionPill(
                            state = state,
                            sleepLabel = sleepLabel,
                            onShuffle = { onEvent(UIEventsPlayer.ToggleShuffle) },
                            onRepeat = { onEvent(UIEventsPlayer.CycleRepeatMode) },
                            onSleep = { showSleepTimer = true },
                            onLyrics = { showLyrics = true },
                            // The card below opens the queue too: the button is only for the screens without it.
                            onQueue = if (roomForNext) null else ({ showQueue = true }),
                            modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 12.dp),
                        )
                        if (roomForNext) UpNext(next, { showQueue = true }, Modifier.padding(start = 24.dp, end = 24.dp, top = 12.dp))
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
        SleepTimerSheet(
            endsAtMs = state.sleepTimerEndsAtMs.takeIf { sleepTimerActive },
            onSelect = { minutes ->
                onEvent(UIEventsPlayer.SetSleepTimer(minutes))
                showSleepTimer = false
            },
            onDismiss = { showSleepTimer = false },
        )
    }
}

/** The Spotify / Letras / YouTube Music pill centered and the song menu at the right. Dragging down closes the player. */
@Composable
private fun PlayerTopBar(menuActions: SongMenuActions) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Spacer(Modifier.size(48.dp))
        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
            PlatformPill(
                onSpotify = { menuActions.onOpenOnPlatform(MusicPlatform.SPOTIFY) },
                onLetras = menuActions.onOpenMeaning,
                onYouTube = { menuActions.onOpenOnPlatform(MusicPlatform.YOUTUBE_MUSIC) },
            )
        }
        SongMenuButton(menuActions, Modifier.roundChip())
    }
}

/** Translucent fill taken from the content color, so it is white-on-dark over the blur and tonal elsewhere. */
@Composable
internal fun mediaFill(strong: Boolean = false) = LocalContentColor.current.copy(alpha = if (strong) 0.28f else 0.14f)

/** The round translucent background every icon of the player and the lyrics sits on. */
@Composable
internal fun Modifier.roundChip(): Modifier = size(48.dp).clip(CircleShape).background(mediaFill())

/** Round 48dp tonal button (the touch target is the visual size). */
@Composable
internal fun RoundButton(onClick: () -> Unit, description: String, content: @Composable () -> Unit) {
    val source = remember { MutableInteractionSource() }
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(48.dp)
            .pressBounce(source)
            .clip(CircleShape)
            .background(mediaFill())
            .semantics { contentDescription = description }
            .clickable(interactionSource = source, indication = LocalIndication.current, role = Role.Button, onClick = onClick),
    ) { content() }
}

/** Outer corners fully round, inner ones small: the buttons of a group read as one connected pill. */
private fun connectedShape(index: Int, count: Int): RoundedCornerShape {
    val outer = 24.dp
    val inner = 6.dp
    return RoundedCornerShape(
        topStart = if (index == 0) outer else inner, bottomStart = if (index == 0) outer else inner,
        topEnd = if (index == count - 1) outer else inner, bottomEnd = if (index == count - 1) outer else inner,
    )
}

@Composable
private fun PlayerSeekBar(state: PlayerScreenUiState, onEvent: (UIEventsPlayer) -> Unit) {
    com.juandev.otobit.presentation.ui.components.WavySeekBar(
        progress = state.progress,
        isPlaying = state.isPlaying,
        onSeek = { onEvent(UIEventsPlayer.SeekToProgress(it)) },
        color = LocalContentColor.current,
    )
    val timeColor = LocalContentColor.current.copy(alpha = 0.7f)
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(state.progressString, style = MaterialTheme.typography.labelMedium, color = timeColor)
        Text(state.durationString, style = MaterialTheme.typography.labelMedium, color = timeColor)
    }
}

/** Content of the lyrics view's floating card (see LyricsPane): slim wavy bar with times, then the compact transport. */
@Composable
private fun CompactControls(state: PlayerScreenUiState, onEvent: (UIEventsPlayer) -> Unit) {
    Column(Modifier.fillMaxWidth()) {
        PlayerSeekBar(state, onEvent)
        Spacer(Modifier.height(6.dp))
        TransportRow(
            isPlaying = state.isPlaying,
            onPrevious = { onEvent(UIEventsPlayer.SeekToPrevious) },
            onPlayPause = { onEvent(UIEventsPlayer.PlayPause) },
            onNext = { onEvent(UIEventsPlayer.SeekToNext) },
            height = 48.dp,
        )
    }
}

/** Previous · wide play/pause · next as one connected pill group; the cover stays the star, so the fills are quiet. */
@Composable
private fun TransportRow(
    isPlaying: Boolean,
    onPrevious: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    height: Dp,
    modifier: Modifier = Modifier,
) {
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
        TransportPill(Modifier.weight(1f), connectedShape(0, 3), height, "Previous", false, onPrevious) {
            Icon(painterResource(R.drawable.ic_chunky_skip_previous), contentDescription = null, modifier = Modifier.size(28.dp))
        }
        TransportPill(Modifier.weight(1.7f), connectedShape(1, 3), height, if (isPlaying) "Pause" else "Play", true, onPlayPause) {
            PlayPauseIcon(isPlaying = isPlaying, size = 32.dp)
        }
        TransportPill(Modifier.weight(1f), connectedShape(2, 3), height, "Next", false, onNext) {
            Icon(painterResource(R.drawable.ic_chunky_skip_next), contentDescription = null, modifier = Modifier.size(28.dp))
        }
    }
}

@Composable
private fun TransportPill(
    modifier: Modifier,
    shape: RoundedCornerShape,
    height: Dp,
    description: String,
    strong: Boolean,
    onClick: () -> Unit,
    content: @Composable () -> Unit,
) {
    val source = remember { MutableInteractionSource() }
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .height(height)
            .pressBounce(source)
            .clip(shape)
            .background(mediaFill(strong))
            .semantics { contentDescription = description }
            .clickable(interactionSource = source, indication = LocalIndication.current, role = Role.Button, onClick = onClick),
    ) { content() }
}

/**
 * One connected pill of toggles (Material 3 Expressive ButtonGroup, as Metrolist does): queue (unless [onQueue] is null),
 * sleep timer, shuffle, lyrics, repeat. Each shows its state; the sleep timer grows to show the minutes left.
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
    onQueue: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val repeating = state.repeatMode != RepeatMode.OFF
    val first = if (onQueue != null) 0 else 1
    val sleepWeight by animateFloatAsState(if (sleepLabel != null) 1.7f else 1f, label = "sleepWeight")
    ButtonGroup(
        overflowIndicator = {}, // the toggles always fit, so there is no overflow menu
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
    ) {
        fun pill(index: Int, checked: Boolean, weight: Float, description: String, onClick: () -> Unit, content: @Composable RowScope.() -> Unit) =
            customItem(
                buttonGroupContent = {
                    val source = remember { MutableInteractionSource() }
                    PillButton(index - first, 5 - first, checked, description, onClick, source, Modifier.weight(weight).animateWidth(source), content)
                },
                menuContent = {},
            )
        if (onQueue != null) pill(0, false, 1f, "Queue", onQueue) {
            Icon(painterResource(R.drawable.ic_chunky_queue), contentDescription = null, modifier = Modifier.size(24.dp))
        }
        pill(1, sleepLabel != null, sleepWeight, "Sleep timer", onSleep) {
            ToggleGlyph(R.drawable.ic_chunky_sleep, sleepLabel != null, Modifier.size(24.dp), ToggleMotion.BOUNCE)
            AnimatedVisibility(sleepLabel != null) {
                Text(sleepLabel.orEmpty(), style = MaterialTheme.typography.labelLarge, maxLines = 1, modifier = Modifier.padding(start = 4.dp))
            }
        }
        pill(2, state.shuffleEnabled, 1f, "Shuffle", onShuffle) {
            ToggleGlyph(R.drawable.ic_chunky_shuffle, state.shuffleEnabled, Modifier.size(24.dp), ToggleMotion.WIGGLE)
        }
        pill(3, false, 1f, "Lyrics", onLyrics) {
            ToggleGlyph(R.drawable.ic_chunky_lyrics, false, Modifier.size(24.dp), ToggleMotion.BOUNCE)
        }
        pill(4, repeating, 1f, "Repeat", onRepeat) {
            ToggleGlyph(
                if (state.repeatMode == RepeatMode.ONE) R.drawable.ic_chunky_repeat_one else R.drawable.ic_chunky_repeat,
                repeating, Modifier.size(24.dp), ToggleMotion.FLICK,
            )
        }
    }
}

/** Spotify · Letras · YouTube Music: three connected icon buttons in the same pill style as [ActionPill]. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun PlatformPill(onSpotify: () -> Unit, onLetras: () -> Unit, onYouTube: () -> Unit) {
    val items = listOf(
        Triple(R.drawable.ic_chunky_spotify, "Open in Spotify", onSpotify),
        Triple(R.drawable.ic_chunky_letras, "Song meaning on Letras", onLetras),
        Triple(R.drawable.ic_chunky_youtube_music, "Open in YouTube Music", onYouTube),
    )
    ButtonGroup(overflowIndicator = {}, horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)) {
        items.forEachIndexed { index, (icon, description, onClick) ->
            customItem(
                buttonGroupContent = {
                    PillButton(index, items.size, false, description, onClick, remember { MutableInteractionSource() }, Modifier.width(56.dp)) {
                        Icon(painterResource(icon), contentDescription = null, modifier = Modifier.size(24.dp))
                    }
                },
                menuContent = {},
            )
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
    source: MutableInteractionSource,
    modifier: Modifier,
    content: @Composable RowScope.() -> Unit,
) {
    val on = LocalContentColor.current
    ToggleButton(
        checked = checked,
        onCheckedChange = { onClick() },
        shapes = when (index) {
            0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
            count - 1 -> ButtonGroupDefaults.connectedTrailingButtonShapes()
            else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
        },
        colors = ToggleButtonDefaults.colors().copy(
            containerColor = on.copy(alpha = 0.14f),
            contentColor = on.copy(alpha = 0.85f),
            checkedContainerColor = on.copy(alpha = 0.3f),
            checkedContentColor = on,
        ),
        contentPadding = PaddingValues(horizontal = 8.dp),
        interactionSource = source,
        modifier = modifier.heightIn(min = 48.dp).semantics { contentDescription = description },
        content = content,
    )
}

/** The song that plays next, null at the end of the queue; it opens the queue. */
@Composable
private fun UpNext(item: QueueItem?, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val on = LocalContentColor.current
    val source = remember { MutableInteractionSource() }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .pressBounce(source)
            .clip(RoundedCornerShape(20.dp))
            .background(mediaFill())
            .clickable(interactionSource = source, indication = LocalIndication.current, role = Role.Button, onClickLabel = "Open queue", onClick = onClick)
            .padding(10.dp),
    ) {
        ArtworkImage(item?.artworkUri, Modifier.size(44.dp), RoundedCornerShape(12.dp))
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text("Up next", style = MaterialTheme.typography.labelMedium, color = on.copy(alpha = 0.7f))
            Text(
                if (item == null) "End of the queue" else listOf(item.title, item.artist).filter { it.isNotBlank() }.joinToString(" · "),
                style = MaterialTheme.typography.titleSmall, color = on, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
        Icon(painterResource(R.drawable.ic_chunky_queue), contentDescription = null, tint = on.copy(alpha = 0.7f), modifier = Modifier.padding(end = 6.dp).size(22.dp))
    }
}

/** Queue artwork in play order; the middle one is full size and the neighbors shrink and dim, so they feel farther away. */
@Composable
private fun ArtworkCarousel(state: PlayerScreenUiState, onEvent: (UIEventsPlayer) -> Unit, modifier: Modifier) {
    val queue = state.queue
    val current = queue.indexOfFirst { it.index == state.currentQueueIndex }
    BoxWithConstraints(modifier, contentAlignment = Alignment.TopCenter) {
        // Sized from the height left over: as big as fits, never wider than the screen minus a margin.
        // Narrower than the screen so the shrunken neighbors peek in at the sides.
        val art = minOf(maxWidth * ART_WIDTH, maxHeight - ArtworkTop)
        if (queue.isEmpty() || current < 0) {
            Artwork(state.currentSelectedSong.artworkImgUri, Modifier.padding(top = ArtworkTop).size(art).softShadow())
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
            modifier = Modifier.fillMaxWidth().height(art + ArtworkTop),
        ) { page ->
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                Artwork(
                    queue[page].artworkUri,
                    Modifier
                        .padding(top = ArtworkTop)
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

/** How much of the screen's width the cover takes, and the height of everything else when the next song shows too. */
private const val ART_WIDTH = 0.86f
private val CONTROLS_WITH_NEXT = 428.dp

/** Space between the top buttons and the cover. */
private val ArtworkTop = 8.dp

private val ARTWORK_SHAPE = RoundedCornerShape(28.dp)

@Composable
private fun Modifier.softShadow(): Modifier =
    shadow(18.dp, ARTWORK_SHAPE, ambientColor = Color.Black, spotColor = Color.Black)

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
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.Start) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Start,
                maxLines = 1,
                modifier = Modifier.basicMarquee(),
            )
            RomajiLine(title, MaterialTheme.typography.labelLarge, TextAlign.Start)
            Text(
                text = artist,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Start,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            RomajiLine(artist, textAlign = TextAlign.Start)
        }
    }
}
