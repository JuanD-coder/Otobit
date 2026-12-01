package com.juandev.otobit.presentation.screens.allsongs

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.rememberAsyncImagePainter
import com.juandev.otobit.R
import com.juandev.otobit.core.player.formatDuration
import com.juandev.otobit.core.player.songCountLabel
import com.juandev.otobit.domain.model.SongData
import com.juandev.otobit.presentation.screens.playlist.AddToPlaylistDialog
import com.juandev.otobit.presentation.ui.components.OtobitMenu
import com.juandev.otobit.presentation.ui.components.OtobitMenuItem
import com.juandev.otobit.presentation.ui.theme.OtobitTheme

@Composable
fun AllSongsScreen(
    viewModel: AllSongsViewModel = hiltViewModel(),
    onSongClicked: (songId: Long) -> Unit
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    var addingToPlaylist by rememberSaveable { mutableStateOf<Long?>(null) }

    AllSongsScreenContent(
        state = uiState,
        onItemClick = { songId ->
            viewModel.onUIEvents(UIEventsListSongs.SongSelected(songId))
            onSongClicked(songId)
        },
        onShuffleAll = { viewModel.onUIEvents(UIEventsListSongs.ShuffleAll) },
        menuFor = { song -> listOf(SongMenuItem("Add to playlist") { addingToPlaylist = song.id }) },
    )
    addingToPlaylist?.let { songId -> AddToPlaylistDialog(songId = songId, onDismiss = { addingToPlaylist = null }) }
}

@Composable
fun AllSongsScreenContent(
    state: AllSongsScreenUiState,
    onItemClick: (Long) -> Unit,
    onShuffleAll: () -> Unit,
    menuFor: (SongData) -> List<SongMenuItem> = { emptyList() },
) {
    val songs = state.songsList
    when {
        // An empty library shows why instead of an empty list; a cached library stays visible on errors.
        songs.isEmpty() && state.loadState is ScreenLoadState.Error -> CenteredMessage(state.loadState.message.orEmpty())
        songs.isEmpty() && state.loadState != ScreenLoadState.Ready -> Box(Modifier.fillMaxSize(), Alignment.Center) {
            CircularProgressIndicator()
        }
        else -> LazyColumn(modifier = Modifier.fillMaxSize()) {
            item {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                ) {
                    Text(
                        text = songCountLabel(songs.size),
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.weight(1f),
                    )
                    FilledTonalButton(onClick = onShuffleAll) {
                        Icon(painterResource(R.drawable.shuffle), contentDescription = null)
                        Spacer(Modifier.size(8.dp))
                        Text("Shuffle")
                    }
                }
            }
            items(songs, key = { it.id }) { song ->
                SongItem(
                    song = song,
                    onItemClick = { onItemClick(song.id) },
                    isSelected = song.id == state.currentSongId,
                    menuItems = menuFor(song),
                )
            }
        }
    }
}

@Composable
private fun CenteredMessage(text: String) {
    Box(Modifier.fillMaxSize().padding(32.dp), Alignment.Center) {
        Text(text, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

data class SongMenuItem(val label: String, val onClick: () -> Unit)

@Composable
fun SongItem(
    song: SongData,
    onItemClick: () -> Unit,
    modifier: Modifier = Modifier,
    isSelected: Boolean = false,
    menuItems: List<SongMenuItem> = emptyList(),
) {
    var menuOpen by remember { mutableStateOf(false) }
    Card(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 2.dp)
            .clickable { onItemClick() },
        colors = CardDefaults.cardColors(
            containerColor = if (isSelected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent
        )
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(8.dp)
        ) {
            Image(
                painter = rememberAsyncImagePainter(
                    model = song.artworkImgUri,
                    error = painterResource(id = R.drawable.ic_music_note)
                ),
                contentDescription = "Album Art",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(50.dp)
                    .clip(CardDefaults.shape)
                    .background(colorResource(R.color.colorBackground))
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    text = song.title,
                    style = MaterialTheme.typography.titleMedium,
                    overflow = TextOverflow.Ellipsis,
                    maxLines = 1
                )
                Text(
                    text = "${song.artist} - ${formatDuration(song.duration.toLong())}",
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Box {
                IconButton(onClick = { menuOpen = true }, enabled = menuItems.isNotEmpty()) {
                    Icon(painter = painterResource(id = R.drawable.more_options), contentDescription = "More options")
                }
                OtobitMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    menuItems.forEach { item ->
                        OtobitMenuItem(text = item.label, onClick = { menuOpen = false; item.onClick() })
                    }
                }
            }
        }
    }
}

@Preview
@Composable
private fun AllSongsPreview() {
    OtobitTheme {
        AllSongsScreenContent(
            state = AllSongsScreenUiState(
                loadState = ScreenLoadState.Ready,
                songsList = listOf(
                    SongData(1L, "Title One", "Said", "Title One", "", 200_000, "", null),
                    SongData(2L, "Title two", "Unknown", "Title two", "", 180_000, "", null),
                ),
                currentSongId = 1L,
            ),
            onItemClick = {},
            onShuffleAll = {},
        )
    }
}
