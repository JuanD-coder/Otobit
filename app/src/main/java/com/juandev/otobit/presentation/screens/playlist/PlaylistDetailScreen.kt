package com.juandev.otobit.presentation.screens.playlist

import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.ui.graphics.RectangleShape
import com.juandev.otobit.presentation.ui.components.bleedIntoSystemBars
import com.juandev.otobit.presentation.ui.components.HeroTopBar
import com.juandev.otobit.presentation.ui.components.HeroAction
import com.juandev.otobit.presentation.ui.components.HeroHeader
import com.juandev.otobit.core.components.LibraryActionButtons
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.juandev.otobit.R
import com.juandev.otobit.core.player.formatDuration
import com.juandev.otobit.core.player.songCountLabel
import com.juandev.otobit.presentation.screens.allsongs.SongItem
import com.juandev.otobit.presentation.screens.allsongs.SongListActions
import com.juandev.otobit.presentation.screens.allsongs.rememberSongListState
import com.juandev.otobit.presentation.screens.allsongs.songListBottomPadding
import com.juandev.otobit.presentation.ui.components.OtobitMenu
import com.juandev.otobit.presentation.ui.components.OtobitMenuItem
import com.juandev.otobit.presentation.ui.components.OtobitMessageHost
import com.juandev.otobit.presentation.ui.components.PlaylistCover

@Composable
fun PlaylistDetailScreen(
    onBack: () -> Unit,
    onEditInfo: (songId: Long) -> Unit = {},
    viewModel: PlaylistDetailViewModel = hiltViewModel(),
    transfer: PlaylistTransferViewModel = hiltViewModel(),
) {
    val pickers = rememberPlaylistPickers(transfer)
    val playlist by viewModel.playlist.collectAsStateWithLifecycle()
    val songs by viewModel.songs.collectAsStateWithLifecycle()
    val currentSongId by viewModel.currentSongId.collectAsStateWithLifecycle()
    val isPlaying by viewModel.isPlaying.collectAsStateWithLifecycle()
    var menu by remember { mutableStateOf(false) }
    var renaming by rememberSaveable { mutableStateOf(false) }
    var changingCover by rememberSaveable { mutableStateOf(false) }
    var deleting by rememberSaveable { mutableStateOf(false) }
    val list = rememberSongListState()

    // Local order while dragging. One state for the whole screen: the drag callbacks outlive a recomposition, so a state
    // recreated per list would leave them writing to the old one. The database order replaces it when nothing is dragged.
    var order by remember { mutableStateOf(songs) }
    var draggingId by remember { mutableStateOf<Long?>(null) }
    val latestSongs by rememberUpdatedState(songs)
    LaunchedEffect(songs) { order = if (draggingId == null) songs else followOrder(order, songs) }
    var dragDelta by remember { mutableFloatStateOf(0f) }
    val listState = rememberLazyListState()

    Box(Modifier.fillMaxSize().bleedIntoSystemBars(bottomToo = false)) {
            LazyColumn(state = listState, modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = songListBottomPadding(list))) {
                item(key = "header") {
                    HeroHeader(
                        title = playlist?.name.orEmpty(),
                        meta = "${songCountLabel(songs.size)} · ${formatDuration(songs.sumOf { it.duration.toLong() })}",
                        onPlay = viewModel::playAll,
                        onShuffle = viewModel::shuffle,
                        canPlay = songs.isNotEmpty(),
                        action = HeroAction(R.drawable.ic_chunky_image, "Change cover") { changingCover = true },
                    ) {
                        playlist?.let {
                            PlaylistCover(it.coverUri, it.coverPattern, it.artworks, it.id.toInt(), Modifier.fillMaxSize(), RectangleShape, pitch = 0.445f)
                        }
                    }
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
                        SongItem(
                            song = song,
                            onItemClick = { viewModel.play(song.id) },
                            isSelected = song.id == currentSongId,
                            isPlaying = isPlaying,
                            menuItems = list.menuFor(song, onEditInfo, viewModel::remove),
                            list = list,
                        ) {
                            Box(
                                Modifier.size(40.dp).pointerInput(song.id) {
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
                                    painterResource(R.drawable.ic_chunky_drag),
                                    contentDescription = "Hold to reorder",
                                    tint = if (song.id == currentSongId) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        HeroTopBar(playlist?.name.orEmpty(), listState, onBack) {
            LibraryActionButtons()
            Box {
                FilledTonalIconButton(onClick = { menu = true }) {
                    Icon(painterResource(R.drawable.ic_chunky_more), contentDescription = "More options")
                }
                OtobitMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    OtobitMenuItem("Rename", { menu = false; renaming = true }, painterResource(R.drawable.ic_chunky_rename))
                    OtobitMenuItem("Change cover", { menu = false; changingCover = true }, painterResource(R.drawable.ic_chunky_image))
                    OtobitMenuItem("Export", { menu = false; playlist?.let { pickers.export(it.id, it.name) } }, painterResource(R.drawable.ic_chunky_export))
                    OtobitMenuItem("Delete", { menu = false; deleting = true }, painterResource(R.drawable.ic_chunky_trash))
                }
            }
        }
        OtobitMessageHost(viewModel.messages, Modifier.align(Alignment.BottomCenter).padding(bottom = songListBottomPadding(list)))
        OtobitMessageHost(transfer.messages, Modifier.align(Alignment.BottomCenter).padding(bottom = songListBottomPadding(list)))
        SongListActions(list, order, onPlay = viewModel::playOnly, onRemove = { ids -> ids.forEach(viewModel::remove) })
    }

    PlaylistTransferDialog(transfer)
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
}
