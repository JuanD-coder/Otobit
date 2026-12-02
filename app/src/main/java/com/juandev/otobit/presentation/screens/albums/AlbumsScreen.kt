package com.juandev.otobit.presentation.screens.albums

import com.juandev.otobit.core.components.LocalBottomChromePadding
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.juandev.otobit.domain.model.Album
import com.juandev.otobit.domain.model.LibraryLayout
import com.juandev.otobit.domain.model.LibrarySection
import com.juandev.otobit.domain.repository.AppSettingsRepository
import com.juandev.otobit.presentation.ui.components.AlbumRow
import com.juandev.otobit.presentation.ui.components.LibraryHeader
import kotlinx.coroutines.launch
import com.juandev.otobit.domain.repository.SongRepository
import com.juandev.otobit.presentation.ui.components.AlbumCard
import com.juandev.otobit.presentation.ui.components.EmptyHint
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

@HiltViewModel
class AlbumsViewModel @Inject constructor(songRepository: SongRepository, private val settings: AppSettingsRepository) : ViewModel() {
    val albums: StateFlow<List<Album>> = songRepository.observeAlbums()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val layout: StateFlow<LibraryLayout> = settings.getLibraryLayout(LibrarySection.ALBUMS)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), LibraryLayout.default(LibrarySection.ALBUMS))

    fun setLayout(layout: LibraryLayout) {
        viewModelScope.launch { settings.setLibraryLayout(LibrarySection.ALBUMS, layout) }
    }
}

@Composable
fun AlbumsScreen(onAlbumClick: (Album) -> Unit, viewModel: AlbumsViewModel = hiltViewModel()) {
    val albums by viewModel.albums.collectAsStateWithLifecycle()
    val layout by viewModel.layout.collectAsStateWithLifecycle()
    LazyVerticalGrid(
        columns = GridCells.Fixed(if (layout.list) 1 else layout.columns),
        modifier = Modifier.fillMaxSize().statusBarsPadding().padding(horizontal = 8.dp),
        contentPadding = PaddingValues(bottom = LocalBottomChromePadding.current),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) { LibraryHeader("Albums", albums.size, layout, viewModel::setLayout) }
        if (albums.isEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }) { EmptyHint("No albums yet. Add some music to your device.", Modifier.padding(8.dp)) }
        }
        items(albums, key = { it.id }) { album ->
            if (layout.list) AlbumRow(album, { onAlbumClick(album) }, Modifier.animateItem())
            else AlbumCard(album, { onAlbumClick(album) }, Modifier.animateItem(), vinyl = true, compact = layout.columns == 4)
        }
    }
}
