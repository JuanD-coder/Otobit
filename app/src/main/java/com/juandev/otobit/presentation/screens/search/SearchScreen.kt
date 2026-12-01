package com.juandev.otobit.presentation.screens.search

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.remember
import com.juandev.otobit.R
import com.juandev.otobit.core.player.songCountLabel
import com.juandev.otobit.domain.model.Album
import com.juandev.otobit.presentation.screens.allsongs.SongItem
import com.juandev.otobit.presentation.ui.components.ArtworkImage
import com.juandev.otobit.presentation.ui.components.EmptyHint
import com.juandev.otobit.presentation.ui.components.bounceClickable

@Composable
fun SearchScreen(
    onBack: () -> Unit,
    onAlbumClick: (Album) -> Unit,
    onArtistClick: (String) -> Unit,
    viewModel: SearchViewModel = hiltViewModel(),
) {
    val query by viewModel.query.collectAsStateWithLifecycle()
    val results by viewModel.results.collectAsStateWithLifecycle()
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }

    Column(Modifier.fillMaxSize().statusBarsPadding().imePadding()) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp)) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") }
            TextField(
                value = query,
                onValueChange = { viewModel.query.value = it },
                placeholder = { Text("Search songs, albums, artists") },
                singleLine = true,
                shape = RoundedCornerShape(28.dp),
                leadingIcon = { Icon(painterResource(R.drawable.ic_chunky_search), contentDescription = null) },
                trailingIcon = {
                    if (query.isNotEmpty()) IconButton(onClick = { viewModel.query.value = "" }) {
                        Icon(painterResource(R.drawable.ic_close), contentDescription = "Clear")
                    }
                },
                colors = TextFieldDefaults.colors(
                    focusedIndicatorColor = androidx.compose.ui.graphics.Color.Transparent,
                    unfocusedIndicatorColor = androidx.compose.ui.graphics.Color.Transparent,
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                ),
                modifier = Modifier.weight(1f).focusRequester(focus),
            )
        }
        when {
            query.isBlank() -> EmptyHint("Search your library by title, artist or album.", Modifier.padding(16.dp))
            results.isEmpty -> EmptyHint("No results for \"${query.trim()}\".", Modifier.padding(16.dp))
            else -> LazyColumn(modifier = Modifier.fillMaxSize()) {
                if (results.songs.isNotEmpty()) {
                    item { Header("Songs") }
                    items(results.songs, key = { "s${it.id}" }) { song -> SongItem(song = song, onItemClick = { viewModel.play(song.id) }) }
                }
                if (results.albums.isNotEmpty()) {
                    item { Header("Albums") }
                    items(results.albums, key = { "a${it.id}" }) { album ->
                        ResultRow(album.artworkUri, album.title.ifBlank { "Unknown album" }, album.artist, RoundedCornerShape(12.dp)) { onAlbumClick(album) }
                    }
                }
                if (results.artists.isNotEmpty()) {
                    item { Header("Artists") }
                    items(results.artists, key = { "r${it.name}" }) { artist ->
                        ResultRow(artist.artworkUri, artist.name, songCountLabel(artist.songCount), CircleShape) { onArtistClick(artist.name) }
                    }
                }
            }
        }
    }
}

@Composable
private fun Header(text: String) =
    Text(text, style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(start = 20.dp, top = 16.dp, bottom = 4.dp))

@Composable
private fun ResultRow(artwork: String?, title: String, subtitle: String, shape: androidx.compose.ui.graphics.Shape, onClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        modifier = Modifier.fillMaxWidth().bounceClickable(onClick).padding(horizontal = 20.dp, vertical = 8.dp),
    ) {
        ArtworkImage(artwork, Modifier.size(52.dp), shape)
        Column {
            Text(title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}
