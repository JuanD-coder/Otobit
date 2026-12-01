package com.juandev.otobit.presentation.screens.collection

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.juandev.otobit.R
import com.juandev.otobit.core.player.songCountLabel
import com.juandev.otobit.presentation.screens.allsongs.SongItem
import com.juandev.otobit.presentation.screens.allsongs.SongMenuItem
import com.juandev.otobit.presentation.screens.playlist.AddToPlaylistDialog
import com.juandev.otobit.presentation.ui.components.EmptyHint

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CollectionScreen(
    onBack: () -> Unit,
    viewModel: CollectionViewModel = hiltViewModel(),
) {
    val songs by viewModel.songs.collectAsStateWithLifecycle()
    val currentSongId by viewModel.currentSongId.collectAsStateWithLifecycle()
    var addingToPlaylist by rememberSaveable { mutableStateOf<Long?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(viewModel.title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { padding ->
        LazyColumn(modifier = Modifier.fillMaxSize().padding(padding)) {
            item {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                ) {
                    AsyncImage(
                        model = songs.firstOrNull()?.artworkImgUri,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        error = painterResource(R.drawable.ic_music_note),
                        modifier = Modifier
                            .size(120.dp)
                            .clip(RoundedCornerShape(24.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                    )
                    Column(
                        modifier = Modifier.weight(1f).padding(start = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(songCountLabel(songs.size), style = MaterialTheme.typography.titleMedium)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = { songs.firstOrNull()?.let { viewModel.play(it.id) } }) {
                                Icon(painterResource(R.drawable.ic_play), contentDescription = null)
                                Spacer(Modifier.size(4.dp))
                                Text("Play")
                            }
                            FilledTonalButton(onClick = viewModel::shuffle) {
                                Icon(painterResource(R.drawable.shuffle), contentDescription = "Shuffle")
                            }
                        }
                    }
                }
            }
            if (songs.isEmpty()) item { EmptyHint(viewModel.emptyMessage, Modifier.padding(horizontal = 16.dp)) }
            items(songs, key = { it.id }) { song ->
                SongItem(
                    song = song,
                    onItemClick = { viewModel.play(song.id) },
                    isSelected = song.id == currentSongId,
                    menuItems = buildList {
                        add(SongMenuItem("Add to playlist") { addingToPlaylist = song.id })
                        if (viewModel.isPlaylist) add(SongMenuItem("Remove from playlist") { viewModel.removeFromPlaylist(song.id) })
                    },
                )
            }
        }
    }
    addingToPlaylist?.let { songId -> AddToPlaylistDialog(songId = songId, onDismiss = { addingToPlaylist = null }) }
}
