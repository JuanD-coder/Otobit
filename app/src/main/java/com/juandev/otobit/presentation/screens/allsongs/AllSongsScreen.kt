package com.juandev.otobit.presentation.screens.allsongs

import com.juandev.otobit.presentation.ui.components.withRomaji
import com.juandev.otobit.presentation.ui.components.StateView
import com.juandev.otobit.presentation.ui.components.SearchingView
import com.juandev.otobit.domain.model.SongSort
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.PaddingValues
import com.juandev.otobit.presentation.ui.components.RomajiLine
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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.lazy.LazyColumn
import com.juandev.otobit.presentation.ui.components.rememberEffectsSpec
import com.juandev.otobit.presentation.ui.components.rowClickable
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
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
import androidx.compose.foundation.shape.RoundedCornerShape
import com.juandev.otobit.presentation.ui.components.ArtworkImage
import com.juandev.otobit.presentation.ui.components.CompactDisc
import com.juandev.otobit.presentation.ui.components.NowPlayingBars
import com.juandev.otobit.presentation.ui.components.OtobitMenu
import com.juandev.otobit.presentation.ui.components.OtobitMenuItem
import com.juandev.otobit.presentation.ui.theme.OtobitTheme

@Composable
fun AllSongsScreen(
    viewModel: AllSongsViewModel = hiltViewModel(),
    onSongClicked: (songId: Long) -> Unit,
    onEditInfo: (songId: Long) -> Unit = {},
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val list = rememberSongListState()
    val sort by viewModel.sort.collectAsStateWithLifecycle()
    val rows = rememberLazyListState()
    var sorting by rememberSaveable { mutableStateOf(false) }

    Box(Modifier.fillMaxSize()) {
        AllSongsScreenContent(
            state = uiState,
            onItemClick = { songId ->
                viewModel.onUIEvents(UIEventsListSongs.SongSelected(songId))
                onSongClicked(songId)
            },
            onShuffleAll = { viewModel.onUIEvents(UIEventsListSongs.ShuffleAll) },
            list = list,
            menuFor = { song -> list.menuFor(song, onEditInfo) },
            rows = rows,
            sort = sort,
            onSort = { sorting = true },
        )
        // Song rows come after one header row.
        val playingRow = uiState.songsList.indexOfFirst { it.id == uiState.currentSongId }.takeIf { it >= 0 }?.plus(1)
        NowPlayingButton(rows, playingRow.takeUnless { list.selecting }, uiState.isPlaying, Modifier.align(Alignment.BottomEnd))
        SongListActions(list, uiState.songsList, onPlay = { viewModel.onUIEvents(UIEventsListSongs.PlaySelected(it)) })
    }
    if (sorting) SongSortSheet(sort, onChoose = viewModel::sortBy, onDismiss = { sorting = false })
}

@Composable
fun AllSongsScreenContent(
    state: AllSongsScreenUiState,
    onItemClick: (Long) -> Unit,
    onShuffleAll: () -> Unit,
    list: SongListState? = null,
    menuFor: (SongData) -> List<SongMenuItem> = { emptyList() },
    rows: LazyListState = rememberLazyListState(),
    sort: SongSort = SongSort(),
    onSort: () -> Unit = {},
) {
    val songs = state.songsList
    // 0 = error, 1 = loading, 2 = list; the states crossfade instead of popping.
    val stage = when {
        // An empty library shows why instead of an empty list; a cached library stays visible on errors.
        songs.isEmpty() && state.loadState is ScreenLoadState.Error -> 0
        songs.isEmpty() && state.loadState != ScreenLoadState.Ready -> 1
        else -> 2
    }
    Crossfade(targetState = stage, animationSpec = rememberEffectsSpec(), label = "songsState") { target ->
        when (target) {
            0 -> Box(Modifier.fillMaxSize(), Alignment.Center) {
                StateView((state.loadState as? ScreenLoadState.Error)?.message.orEmpty(), detail = "Songs on your device show up here.", icon = R.drawable.ic_chunky_songs)
            }
            1 -> Box(Modifier.fillMaxSize(), Alignment.Center) { SearchingView("Loading your songs") }
            else -> LazyColumn(state = rows, modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = songListBottomPadding(list))) {
                item(key = "header") {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(songCountLabel(songs.size), style = MaterialTheme.typography.titleMedium)
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.clip(CircleShape).clickable(onClickLabel = "Sort songs", onClick = onSort).heightIn(min = 40.dp).padding(end = 12.dp),
                            ) {
                                Icon(painterResource(R.drawable.ic_chunky_sort), contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                                Text(
                                    sort.by.label + if (sort.descending) " ↓" else " ↑",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                        }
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
                        modifier = Modifier.animateItem(),
                        isSelected = song.id == state.currentSongId,
                        isPlaying = state.isPlaying,
                        menuItems = menuFor(song),
                        list = list,
                    )
                }
            }
        }
    }
}

data class SongMenuItem(val label: String, val onClick: () -> Unit)

/**
 * Metrolist-style row: rounded artwork (or a numbered badge when [trackNumber] is set), title, "artist · duration".
 * The current song gets a primaryContainer pill and animated bars. With a [list], a long press selects the row, and
 * while something is selected a tap toggles it.
 */
private val DiscPeek = 22.dp

/** The songs marked as favorites, for the heart in the rows of every list. */
val LocalFavoriteIds = compositionLocalOf { emptySet<Long>() }

@Composable
fun SongItem(
    song: SongData,
    onItemClick: () -> Unit,
    modifier: Modifier = Modifier,
    isSelected: Boolean = false,
    menuItems: List<SongMenuItem> = emptyList(),
    trackNumber: Int? = null,
    isPlaying: Boolean = true,
    list: SongListState? = null,
) {
    val selecting = list?.selecting == true
    val checked = list != null && song.id in list.selected
    var menuOpen by remember { mutableStateOf(false) }
    val colors = MaterialTheme.colorScheme
    val content = when {
        checked -> colors.onSecondaryContainer
        isSelected -> colors.onPrimaryContainer
        else -> colors.onSurface
    }
    val duration = formatDuration(song.duration.toLong())
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 2.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(
                when {
                    checked -> colors.secondaryContainer
                    isSelected -> colors.primaryContainer
                    else -> Color.Transparent
                }
            )
            .then(if (selecting) Modifier.semantics { selected = checked } else Modifier)
            .rowClickable(
                onLongClickLabel = if (list != null) "Select" else null,
                onLongClick = list?.let { { it.toggle(song.id) } },
                onClick = { if (selecting) list.toggle(song.id) else onItemClick() },
            )
            .padding(8.dp),
    ) {
        if (checked) {
            Box(
                Modifier.size(if (trackNumber != null) 40.dp else 52.dp).clip(RoundedCornerShape(14.dp)).background(colors.primary),
                contentAlignment = Alignment.Center,
            ) {
                Icon(painterResource(R.drawable.ic_chunky_check), contentDescription = null, tint = colors.onPrimary)
            }
        } else if (trackNumber != null) {
            Box(
                Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(if (isSelected) colors.primary.copy(alpha = 0.18f) else colors.surfaceContainerHigh),
                contentAlignment = Alignment.Center,
            ) {
                Text(trackNumber.toString(), style = MaterialTheme.typography.labelLarge, color = content)
            }
        } else if (isSelected) {
            // The playing song: its cover with a disc tucked behind it. The row keeps its 52 dp height.
            Box(Modifier.width(52.dp + DiscPeek).height(52.dp)) {
                CompactDisc(spinning = isPlaying, modifier = Modifier.size(52.dp).align(Alignment.CenterEnd))
                ArtworkImage(song.artworkImgUri, Modifier.size(52.dp), RoundedCornerShape(14.dp))
            }
        } else {
            ArtworkImage(song.artworkImgUri, Modifier.size(52.dp), RoundedCornerShape(14.dp))
        }
        Column(
            modifier = Modifier.weight(1f).padding(horizontal = 14.dp),
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                text = song.title,
                style = MaterialTheme.typography.titleMedium,
                color = content,
                overflow = TextOverflow.Ellipsis,
                maxLines = 1,
            )
            RomajiLine(song.title, color = if (isSelected || checked) content else colors.onSurfaceVariant)
            Text(
                text = if (trackNumber != null) duration else "${withRomaji(song.artist)} · $duration",
                style = MaterialTheme.typography.bodyMedium,
                color = if (isSelected || checked) content else colors.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (isSelected && (checked || trackNumber != null)) NowPlayingBars(animate = isPlaying, color = colors.primary, modifier = Modifier.padding(end = 4.dp))
        if (song.id in LocalFavoriteIds.current) {
            Icon(
                painterResource(R.drawable.ic_chunky_favorite),
                contentDescription = "Liked",
                tint = if (isSelected || checked) content else colors.primary,
                modifier = Modifier.size(18.dp),
            )
        }
        Box {
            IconButton(onClick = { menuOpen = true }, enabled = menuItems.isNotEmpty() && !selecting) {
                Icon(
                    painter = painterResource(id = R.drawable.more_options),
                    contentDescription = "More options",
                    tint = if (selecting) Color.Transparent else content,
                )
            }
            OtobitMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                menuItems.forEach { item ->
                    OtobitMenuItem(text = item.label, onClick = { menuOpen = false; item.onClick() })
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
