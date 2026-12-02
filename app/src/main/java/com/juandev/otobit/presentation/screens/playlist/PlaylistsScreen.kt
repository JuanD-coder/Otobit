package com.juandev.otobit.presentation.screens.playlist

import com.juandev.otobit.presentation.ui.components.EmptyHint
import com.juandev.otobit.core.components.LocalBottomChromePadding
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.juandev.otobit.R
import com.juandev.otobit.core.navigation.SongCollection
import com.juandev.otobit.core.player.songCountLabel
import com.juandev.otobit.domain.model.LibraryLayout
import com.juandev.otobit.domain.model.Playlist
import com.juandev.otobit.presentation.ui.components.LibraryHeader
import com.juandev.otobit.presentation.ui.components.LibraryRow
import com.juandev.otobit.presentation.ui.components.OtobitDialog
import com.juandev.otobit.presentation.ui.components.OtobitMenu
import com.juandev.otobit.presentation.ui.components.OtobitMenuItem
import com.juandev.otobit.presentation.ui.components.PlaylistCover
import com.juandev.otobit.presentation.ui.components.OtobitMessageHost
import com.juandev.otobit.presentation.ui.components.bounceClickable

/** Playlists that fill themselves: a fixed pattern seed and a chunky icon each. */
data class AutoPlaylist(val kind: String, val title: String, val seed: Int, val icon: Int)

const val MONTHLY_TOP = "monthlyTop"

val autoPlaylists = listOf(
    AutoPlaylist(MONTHLY_TOP, "Top this month", 30, R.drawable.ic_chunky_trophy),
    AutoPlaylist(SongCollection.FAVORITES, "Starred", 14, R.drawable.ic_chunky_favorite),
    AutoPlaylist(SongCollection.MOST_PLAYED, "Most played", 18, R.drawable.ic_chunky_top),
    AutoPlaylist(SongCollection.RECENT_ADDED, "Recently added", 24, R.drawable.ic_chunky_songs),
    AutoPlaylist(SongCollection.RECENT, "History", 10, R.drawable.ic_chunky_history),
)

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun PlaylistsScreen(
    onPlaylistClick: (Playlist) -> Unit,
    onCollectionClick: (kind: String, title: String) -> Unit,
    onMonthlyTopClick: () -> Unit,
    viewModel: PlaylistsViewModel = hiltViewModel(),
    transfer: PlaylistTransferViewModel = hiltViewModel(),
) {
    val pickers = rememberPlaylistPickers(transfer)
    val playlists by viewModel.playlists.collectAsStateWithLifecycle()
    val autoCovers by viewModel.autoCovers.collectAsStateWithLifecycle()
    val layout by viewModel.layout.collectAsStateWithLifecycle()
    var creating by rememberSaveable { mutableStateOf(false) }
    var deleting by rememberSaveable { mutableStateOf<Long?>(null) }
    var renaming by rememberSaveable { mutableStateOf<Long?>(null) }
    var coverFor by rememberSaveable { mutableStateOf<Long?>(null) }

    Box(Modifier.fillMaxSize()) {
        LazyVerticalGrid(
            columns = GridCells.Fixed(if (layout.list) 1 else layout.columns),
            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = LocalBottomChromePadding.current),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            item(key = "header", span = { GridItemSpan(maxLineSpan) }) {
                LibraryHeader("Playlists", playlists.size, layout, viewModel::setLayout)
            }
            gridItems(autoPlaylists, key = { it.kind }) { auto ->
                GridCard(title = auto.title, subtitle = "Auto playlist", layout = layout, modifier = Modifier.animateItem(), onClick = { if (auto.kind == MONTHLY_TOP) onMonthlyTopClick() else onCollectionClick(auto.kind, auto.title) }) {
                    PlaylistCover(null, null, autoCovers[auto.kind].orEmpty(), fallbackSeed = auto.seed, modifier = Modifier.fillMaxSize())
                    Icon(
                        painterResource(auto.icon),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.align(Alignment.BottomStart).padding(if (layout.list) 2.dp else 10.dp).size(if (layout.list) 22.dp else 36.dp)
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.92f), CircleShape).padding(if (layout.list) 4.dp else 8.dp),
                    )
                }
            }
            item(key = "new") {
                GridCard(title = "New playlist", subtitle = "Create one", layout = layout, modifier = Modifier.animateItem(), onClick = { creating = true }) {
                    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.secondaryContainer), Alignment.Center) {
                        Icon(
                            painterResource(R.drawable.ic_chunky_playlists),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.size(if (layout.list) 28.dp else 48.dp),
                        )
                    }
                }
            }
            item(key = "import") {
                GridCard(title = "Import playlist", subtitle = "From a file", layout = layout, modifier = Modifier.animateItem(), onClick = pickers.import) {
                    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.tertiaryContainer), Alignment.Center) {
                        Icon(
                            painterResource(R.drawable.ic_chunky_import),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onTertiaryContainer,
                            modifier = Modifier.size(if (layout.list) 28.dp else 48.dp),
                        )
                    }
                }
            }
            gridItems(playlists, key = { "p${it.id}" }) { playlist ->
                var menu by remember { mutableStateOf(false) }
                Box(Modifier.animateItem()) {
                    GridCard(
                        title = playlist.name,
                        subtitle = songCountLabel(playlist.songCount),
                        layout = layout,
                        onClick = { onPlaylistClick(playlist) },
                        onLongClick = { menu = true },
                    ) {
                        PlaylistCover(playlist.coverUri, playlist.coverPattern, playlist.artworks, fallbackSeed = playlist.id.toInt(), modifier = Modifier.fillMaxSize())
                    }
                    Box(Modifier.align(Alignment.TopEnd).padding(top = 16.dp, end = 16.dp)) {
                        OtobitMenu(expanded = menu, onDismissRequest = { menu = false }) {
                            OtobitMenuItem("Rename", { menu = false; renaming = playlist.id }, painterResource(R.drawable.ic_chunky_rename))
                            OtobitMenuItem("Change cover", { menu = false; coverFor = playlist.id }, painterResource(R.drawable.ic_chunky_image))
                            OtobitMenuItem("Export", { menu = false; pickers.export(playlist.id, playlist.name) }, painterResource(R.drawable.ic_chunky_export))
                            OtobitMenuItem("Delete", { menu = false; deleting = playlist.id }, painterResource(R.drawable.ic_chunky_trash))
                        }
                    }
                }
            }
            if (playlists.isEmpty()) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    EmptyHint("No playlists yet. Create one, or add a song from its menu.", Modifier.padding(8.dp), icon = R.drawable.ic_chunky_playlists)
                }
            }
        }
        OtobitMessageHost(viewModel.messages, Modifier.align(Alignment.BottomCenter).padding(bottom = LocalBottomChromePadding.current))
        OtobitMessageHost(transfer.messages, Modifier.align(Alignment.BottomCenter).padding(bottom = LocalBottomChromePadding.current))
    }
    PlaylistTransferDialog(transfer)

    if (creating) {
        PlaylistNameDialog(
            onConfirm = { name -> viewModel.create(name); creating = false },
            onDismiss = { creating = false },
        )
    }
    renaming?.let { id ->
        PlaylistNameDialog(
            title = "Rename playlist",
            confirmLabel = "Save",
            initial = playlists.find { it.id == id }?.name.orEmpty(),
            onConfirm = { name -> viewModel.rename(id, name); renaming = null },
            onDismiss = { renaming = null },
        )
    }
    coverFor?.let { id ->
        ChangeCoverSheet(
            onDismiss = { coverFor = null },
            onImage = { viewModel.setImage(id, it) },
            onPattern = { viewModel.setPattern(id, it) },
            onCollage = { viewModel.useCollage(id) },
        )
    }
    deleting?.let { id ->
        DeletePlaylistDialog(
            onConfirm = { viewModel.delete(id); deleting = null },
            onDismiss = { deleting = null },
        )
    }
}

/** Rounded square cover over a name and a subtitle, with the library's spring press feedback. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun GridCard(
    title: String,
    subtitle: String,
    layout: LibraryLayout,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
    cover: @Composable androidx.compose.foundation.layout.BoxScope.() -> Unit,
) {
    if (layout.list) {
        LibraryRow(onClick, modifier, onLongClick, picture = { Box(Modifier.size(56.dp).clip(RoundedCornerShape(12.dp)), content = cover) }) {
            Text(title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
        }
        return
    }
    val narrow = layout.columns == 4
    val clickable = if (onLongClick == null) Modifier.bounceClickable(onClick) else Modifier.combinedClickable(onLongClick = onLongClick, onClick = onClick)
    Column(modifier.clip(RoundedCornerShape(24.dp)).then(clickable).padding(if (narrow) 4.dp else 8.dp)) {
        Box(Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(20.dp)), content = cover)
        Text(title, style = if (narrow) MaterialTheme.typography.labelMedium else MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 8.dp))
        if (!narrow) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
    }
}

@Composable
fun DeletePlaylistDialog(onConfirm: () -> Unit, onDismiss: () -> Unit) {
    OtobitDialog(
        onDismissRequest = onDismiss,
        title = "Delete playlist?",
        confirmButton = { Button(onClick = onConfirm) { Text("Delete") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    ) { Text("The songs stay in your library.") }
}

@Composable
fun PlaylistNameDialog(
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
    title: String = "New playlist",
    confirmLabel: String = "Create",
    initial: String = "",
) {
    var name by rememberSaveable { mutableStateOf(initial) }
    OtobitDialog(
        onDismissRequest = onDismiss,
        title = title,
        confirmButton = { Button(onClick = { onConfirm(name) }, enabled = name.isNotBlank()) { Text(confirmLabel) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    ) { OutlinedTextField(value = name, onValueChange = { name = it }, singleLine = true, label = { Text("Name") }) }
}

/** Picks a playlist for [songIds], or creates a new one holding them. [onAdded] runs once they were added, before [onDismiss]. */
@Composable
fun AddToPlaylistDialog(
    songIds: List<Long>,
    onDismiss: () -> Unit,
    onAdded: () -> Unit = {},
    viewModel: PlaylistsViewModel = hiltViewModel(),
) {
    val playlists by viewModel.playlists.collectAsStateWithLifecycle()
    var creating by rememberSaveable { mutableStateOf(false) }
    if (creating) {
        PlaylistNameDialog(onConfirm = { name -> viewModel.createWithSongs(name, songIds); onAdded(); onDismiss() }, onDismiss = onDismiss)
        return
    }
    OtobitDialog(
        onDismissRequest = onDismiss,
        title = "Add to playlist",
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    ) {
        LazyColumn {
            items(playlists, key = { it.id }) { playlist ->
                TextButton(onClick = { viewModel.addSongs(playlist.id, songIds); onAdded(); onDismiss() }, modifier = Modifier.fillMaxWidth()) {
                    Text(playlist.name, modifier = Modifier.weight(1f))
                }
            }
            item {
                TextButton(onClick = { creating = true }, modifier = Modifier.fillMaxWidth()) {
                    Icon(painterResource(R.drawable.list_music), contentDescription = null)
                    Spacer(Modifier.size(8.dp))
                    Text("New playlist", modifier = Modifier.weight(1f))
                }
            }
        }
    }
}
