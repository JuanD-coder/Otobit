package com.juandev.otobit.presentation.screens.artists

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.juandev.otobit.data.repository.ArtistPhotoQueue
import com.juandev.otobit.data.repository.PhotoProgress
import com.juandev.otobit.domain.model.Artist
import com.juandev.otobit.domain.model.ArtistShape
import com.juandev.otobit.domain.model.LibraryLayout
import com.juandev.otobit.domain.model.LibrarySection
import com.juandev.otobit.domain.model.artistKey
import com.juandev.otobit.domain.repository.AppSettingsRepository
import com.juandev.otobit.domain.repository.ArtistImageSource
import com.juandev.otobit.domain.repository.ArtistProfileRepository
import com.juandev.otobit.domain.repository.SongRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/** An artist with the picture to show: the stored photo when there is one, else the song cover. */
data class ArtistItem(val artist: Artist, val picture: String?)

@HiltViewModel
class ArtistsViewModel @Inject constructor(
    songRepository: SongRepository,
    imageSource: ArtistImageSource,
    private val photoQueue: ArtistPhotoQueue,
    private val settings: AppSettingsRepository,
) : ViewModel() {
    private val photos: StateFlow<Map<String, String>> = imageSource.observeImages()
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())

    val artists: StateFlow<List<ArtistItem>> = combine(songRepository.observeArtists(), photos) { list, images ->
        list.map { ArtistItem(it, images[artistKey(it.name)] ?: it.artworkUri) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val layout: StateFlow<LibraryLayout> = settings.getLibraryLayout(LibrarySection.ARTISTS)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), LibraryLayout.default(LibrarySection.ARTISTS))

    val shape: StateFlow<ArtistShape> = settings.getThemeSettings().map { it.artistShape }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ArtistShape.CIRCLE)

    fun setLayout(layout: LibraryLayout) {
        viewModelScope.launch { settings.setLibraryLayout(LibrarySection.ARTISTS, layout) }
    }

    /** Photos still being looked up in the background, for the header. */
    val photoProgress: StateFlow<PhotoProgress> = photoQueue.progress

    /** The artists on screen go to the front of the queue. */
    fun onVisible(names: List<String>) = photoQueue.prioritize(names)
}
