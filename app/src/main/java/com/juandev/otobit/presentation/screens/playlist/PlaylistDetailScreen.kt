package com.juandev.otobit.presentation.screens.playlist

import com.juandev.otobit.core.components.LocalBottomChromePadding
import androidx.compose.foundation.layout.PaddingValues
import com.juandev.otobit.presentation.ui.components.RomajiLine
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import com.juandev.otobit.presentation.ui.components.artworkEnter
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.juandev.otobit.R
import com.juandev.otobit.core.player.formatDuration
import com.juandev.otobit.core.player.songCountLabel
import com.juandev.otobit.domain.model.PlayerBackground
import com.juandev.otobit.presentation.screens.allsongs.SongItem
import com.juandev.otobit.presentation.screens.allsongs.SongMenuItem
import com.juandev.otobit.presentation.ui.components.ArtworkBackdrop
import com.juandev.otobit.presentation.ui.components.OtobitMenu
import com.juandev.otobit.presentation.ui.components.OtobitMenuItem
import com.juandev.otobit.presentation.ui.components.OtobitMessageHost
import com.juandev.otobit.presentation.ui.components.PlaylistCover

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlaylistDetailScreen(
    onBack: () -> Unit,
    onEditInfo: (songId: Long) -> Unit = {},
    viewModel: PlaylistDetailViewModel = hiltViewModel(),
) {
    val playlist by viewModel.playlist.collectAsStateWithLifecycle()
    val songs by viewModel.songs.collectAsStateWithLifecycle()
    val currentSongId by viewModel.currentSongId.collectAsStateWithLifecycle()
    val isPlaying by viewModel.isPlaying.collectAsStateWithLifecycle()
    var menu by remember { mutableStateOf(false) }
    var renaming by rememberSaveable { mutableStateOf(false) }
    var changingCover by rememberSaveable { mutableStateOf(false) }
    var deleting by rememberSaveable { mutableStateOf(false) }
    var addingToPlaylist by rememberSaveable { mutableStateOf<Long?>(null) }

    // Local order while dragging. One state for the whole screen: the drag callbacks outlive a recomposition, so a state
    // recreated per list would leave them writing to the old one. The database order replaces it when nothing is dragged.
    var order by remember { mutableStateOf(songs) }
    var draggingId by remember { mutableStateOf<Long?>(null) }
    val latestSongs by rememberUpdatedState(songs)
    LaunchedEffect(songs) { order = if (draggingId == null) songs else followOrder(order, songs) }
    var dragDelta by remember { mutableFloatStateOf(0f) }
    val listState = rememberLazyListState()

    Box(Modifier.fillMaxSize()) {
        // Blurred artwork of the first song; custom images and patterns get the gradient.
        val backdropArt = playlist?.takeIf { it.coverUri == null && it.coverPattern == null }?.artworks?.firstOrNull()
        ArtworkBackdrop(if (backdropArt != null) PlayerBackground.BLUR else PlayerBackground.GRADIENT, backdropArt)
        Scaffold(
            containerColor = Color.Transparent,
            topBar = {
                TopAppBar(
                    title = {},
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
                    navigationIcon = {
                        IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") }
                    },
                    actions = {
                        Box {
                            IconButton(onClick = { menu = true }) {
                                Icon(painterResource(R.drawable.ic_chunky_more), contentDescription = "More options")
                            }
                            OtobitMenu(expanded = menu, onDismissRequest = { menu = false }) {
                                OtobitMenuItem("Rename", { menu = false; renaming = true })
                                OtobitMenuItem("Change cover", { menu = false; changingCover = true })
                                OtobitMenuItem("Delete", { menu = false; deleting = true })
                            }
                        }
                    },
                )
            },
        ) { padding ->
            LazyColumn(state = listState, modifier = Modifier.fillMaxSize().padding(padding), contentPadding = PaddingValues(bottom = LocalBottomChromePadding.current)) {
                item(key = "header") {
                    Header(
                        name = playlist?.name.orEmpty(),
                        cover = {
                            playlist?.let {
                                PlaylistCover(it.coverUri, it.coverPattern, it.artworks, it.id.toInt(), Modifier.fillMaxSize(), RoundedCornerShape(28.dp))
                            }
                        },
                        subtitle = "${songCountLabel(songs.size)} · ${formatDuration(songs.sumOf { it.duration.toLong() })}",
                        onPlay = viewModel::playAll,
                        onShuffle = viewModel::shuffle,
                    )
                }
                if (songs.isEmpty()) item(key = "empty") {
                    Text(
                        "No songs yet. Add some from a song's menu.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.animateItem().fillMaxWidth().padding(24.dp),
                    )
                }
                itemsIndexed(order, key = { _, song -> song.id }) { _, song ->
                    val dragging = song.id == draggingId
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .then(if (dragging) Modifier else Modifier.animateItem())
                            .then(if (dragging) Modifier.zIndex(1f).graphicsLayer { translationY = dragDelta }.shadow(8.dp, RoundedCornerShape(16.dp)) else Modifier)
                            .fillMaxWidth(),
                    ) {
                        Box(
                            Modifier.padding(start = 8.dp).size(40.dp).pointerInput(song.id) {
                                detectDragGesturesAfterLongPress(
                                    onDragStart = { draggingId = song.id; dragDelta = 0f },
                                    onDrag = { change, amount ->
                                        change.consume()
                                        dragDelta += amount.y
                                        val info = listState.layoutInfo.visibleItemsInfo
                                        val me = info.find { it.key == song.id }
                                        if (me != null) {
                                            val center = me.offset + me.size / 2 + dragDelta
                                            val target = info.find { it.key != song.id && it.key is Long && center >= it.offset && center <= it.offset + it.size }
                                            if (target != null) {
                                                order = moveItem(order, order.indexOfFirst { it.id == song.id }, order.indexOfFirst { it.id == target.key })
                                                dragDelta += me.offset - target.offset
                                            }
                                        }
                                    },
                                    onDragEnd = { viewModel.reorder(order.map { it.id }); draggingId = null; dragDelta = 0f },
                                    onDragCancel = { order = latestSongs; draggingId = null; dragDelta = 0f },
                                )
                            },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                painterResource(R.drawable.ic_chunky_queue),
                                contentDescription = "Hold to reorder",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Box(Modifier.weight(1f)) {
                            SongItem(
                                song = song,
                                onItemClick = { viewModel.play(song.id) },
                                isSelected = song.id == currentSongId,
                    isPlaying = isPlaying,
                                menuItems = listOf(
                                    SongMenuItem("Edit info") { onEditInfo(song.id) },
                                    SongMenuItem("Add to playlist") { addingToPlaylist = song.id },
                                    SongMenuItem("Remove from playlist") { viewModel.remove(song.id) },
                                ),
                            )
                        }
                    }
                }
            }
        }
        OtobitMessageHost(viewModel.messages, Modifier.align(Alignment.BottomCenter))
    }

    if (renaming) {
        PlaylistNameDialog(
            title = "Rename playlist",
            confirmLabel = "Save",
            initial = playlist?.name.orEmpty(),
            onConfirm = { viewModel.rename(it); renaming = false },
            onDismiss = { renaming = false },
        )
    }
    if (changingCover) {
        ChangeCoverSheet(
            onDismiss = { changingCover = false },
            onImage = viewModel::setImage,
            onPattern = viewModel::setPattern,
            onCollage = viewModel::useCollage,
        )
    }
    if (deleting) {
        DeletePlaylistDialog(
            onConfirm = { viewModel.delete(); deleting = false; onBack() },
            onDismiss = { deleting = false },
        )
    }
    addingToPlaylist?.let { AddToPlaylistDialog(songId = it, onDismiss = { addingToPlaylist = null }) }
}

@Composable
private fun Header(
    name: String,
    cover: @Composable () -> Unit,
    subtitle: String,
    onPlay: () -> Unit,
    onShuffle: () -> Unit,
) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.artworkEnter().size(220.dp).shadow(16.dp, RoundedCornerShape(28.dp))) { cover() }
        Text(
            name,
            style = MaterialTheme.typography.headlineSmall,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 20.dp),
        )
        RomajiLine(name, MaterialTheme.typography.titleMedium, TextAlign.Center)
        Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(Modifier.padding(top = 16.dp, bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Button(onClick = onPlay, shape = CircleShape) {
                Icon(painterResource(R.drawable.ic_chunky_play), contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text("Play")
            }
            FilledTonalButton(onClick = onShuffle, shape = CircleShape) {
                Icon(painterResource(R.drawable.ic_chunky_shuffle), contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text("Shuffle")
            }
        }
    }
}
