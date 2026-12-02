package com.juandev.otobit.presentation.screens.artists

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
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
    private val profiles: ArtistProfileRepository,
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

    private val requested = HashSet<String>()
    private val queue = Channel<String>(Channel.UNLIMITED)

    init {
        // One artist at a time with a pause; refreshIfStale applies the stale rules and absorbs network errors.
        viewModelScope.launch {
            for (name in queue) {
                profiles.refreshIfStale(name)
                delay(PAUSE_MS)
            }
        }
    }

    /** Asks for the photo of the visible artists that have none, once each and at most [MAX_FETCHES] per screen visit. */
    fun onVisible(names: List<String>) {
        for (name in names) {
            val key = artistKey(name)
            if (key !in photos.value && requested.size < MAX_FETCHES && requested.add(key)) queue.trySend(name)
        }
    }

    companion object {
        const val MAX_FETCHES = 40
        private const val PAUSE_MS = 500L
    }
}
