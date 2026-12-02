package com.juandev.otobit.presentation.screens.artists

import androidx.compose.ui.res.painterResource
import androidx.compose.material3.Icon
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LoadingIndicator
import androidx.compose.foundation.layout.Row
import com.juandev.otobit.R
import com.juandev.otobit.presentation.ui.components.StateView
import com.juandev.otobit.core.components.LocalBottomChromePadding
import com.juandev.otobit.presentation.ui.components.RomajiLine
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.material3.FilledTonalButton
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.juandev.otobit.core.player.songCountLabel
import com.juandev.otobit.presentation.ui.components.ArtworkImage
import com.juandev.otobit.presentation.ui.components.LibraryHeader
import com.juandev.otobit.presentation.ui.components.LibraryRow
import com.juandev.otobit.presentation.ui.components.bounceClickable
import com.juandev.otobit.presentation.ui.components.toShape

/** Artists as a list or a grid of 2 to 4 columns; pictures use the shape picked in Settings. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ArtistsScreen(
    onArtistClick: (String) -> Unit,
    viewModel: ArtistsViewModel = hiltViewModel(),
) {
    val artists by viewModel.artists.collectAsStateWithLifecycle()
    val photos by viewModel.photoProgress.collectAsStateWithLifecycle()
    val layout by viewModel.layout.collectAsStateWithLifecycle()
    val shape = viewModel.shape.collectAsStateWithLifecycle().value.toShape()
    val merge = hiltViewModel<ArtistMergeViewModel>()
    val duplicates by merge.duplicateCount.collectAsStateWithLifecycle()
    val canUndo = merge.state.collectAsStateWithLifecycle().value.notice?.undoable == true
    var merging by rememberSaveable { mutableStateOf(false) }
    val state = rememberLazyGridState()
    // Fetches the photos of the artists on screen (the view model dedups, paces and bounds the requests).
    LaunchedEffect(state, artists) {
        snapshotFlow { state.layoutInfo.visibleItemsInfo.mapNotNull { it.key as? String } }.collect(viewModel::onVisible)
    }
    LazyVerticalGrid(
        columns = GridCells.Fixed(if (layout.list) 1 else layout.columns),
        state = state,
        modifier = Modifier.fillMaxSize().padding(horizontal = 8.dp),
        contentPadding = PaddingValues(bottom = LocalBottomChromePadding.current),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            LibraryHeader("Artists", artists.size, layout, viewModel::setLayout) {
                // Only there when some artists look like the same one, or the last merge can be undone.
                if (duplicates > 0 || canUndo) {
                    FilledTonalButton(onClick = { merging = true }) { Text(if (duplicates > 0) "Merge $duplicates" else "Last merge") }
                }
            }
        }
        if (photos.running) {
            item(key = "photos", span = { GridItemSpan(maxLineSpan) }) {
                Row(Modifier.animateItem().padding(horizontal = 8.dp, vertical = 4.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                    if (photos.paused) Icon(painterResource(R.drawable.ic_chunky_offline), contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
                    else LoadingIndicator(Modifier.size(24.dp))
                    Text(if (photos.paused) "${photos.total - photos.done} photos wait for Wi-Fi" else "Finding photos ${photos.done} of ${photos.total}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        if (artists.isEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }) { StateView("No artists yet", detail = "Add some music to your device.", icon = R.drawable.ic_chunky_artists) }
        }
        items(artists, key = { it.artist.name }) { (artist, picture) ->
            if (layout.list) {
                LibraryRow(
                    onClick = { onArtistClick(artist.name) },
                    modifier = Modifier.animateItem(),
                    picture = { ArtworkImage(picture, Modifier.size(56.dp), shape) },
                ) {
                    Text(artist.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    RomajiLine(artist.name)
                    Text(songCountLabel(artist.songCount), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            } else {
                val narrow = layout.columns == 4
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.animateItem().clip(RoundedCornerShape(24.dp)).bounceClickable { onArtistClick(artist.name) }.padding(if (narrow) 4.dp else 8.dp),
                ) {
                    ArtworkImage(picture, Modifier.fillMaxWidth().aspectRatio(1f), shape)
                    Text(
                        artist.name,
                        style = if (narrow) MaterialTheme.typography.labelMedium else MaterialTheme.typography.titleSmall,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                    if (!narrow) {
                        RomajiLine(artist.name, textAlign = TextAlign.Center)
                        Text(songCountLabel(artist.songCount), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
    if (merging) ArtistMergeSheet(onDismiss = { merging = false })
}
