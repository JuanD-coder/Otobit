package com.juandev.otobit.presentation.screens.collection

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.Job
import com.juandev.otobit.domain.model.ArtistCandidate
import com.juandev.otobit.domain.model.ArtistSearch
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.juandev.otobit.core.navigation.SongCollection
import com.juandev.otobit.domain.model.SongData
import com.juandev.otobit.domain.model.ArtistProfile
import com.juandev.otobit.domain.player.MusicPlayer
import com.juandev.otobit.domain.repository.ArtistProfileRepository
import com.juandev.otobit.domain.repository.ListeningRepository
import com.juandev.otobit.domain.repository.PlaylistRepository
import com.juandev.otobit.domain.repository.SongRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/** A picture search for an artist; [saving] is the picture being downloaded, [failed] that the last one could not be. */
data class ArtistPhotoSearch(
    val query: String,
    val searching: Boolean = true,
    val result: ArtistSearch = ArtistSearch(),
    val saving: String? = null,
    val failed: Boolean = false,
)

@HiltViewModel
class CollectionViewModel(
    private val route: SongCollection,
    songRepository: SongRepository,
    listeningRepository: ListeningRepository,
    private val playlistRepository: PlaylistRepository,
    private val player: MusicPlayer,
    private val artistProfiles: ArtistProfileRepository,
) : ViewModel() {

    @Inject
    constructor(
        savedStateHandle: SavedStateHandle,
        songRepository: SongRepository,
        listeningRepository: ListeningRepository,
        playlistRepository: PlaylistRepository,
        player: MusicPlayer,
        artistProfiles: ArtistProfileRepository,
    ) : this(savedStateHandle.toRoute<SongCollection>(), songRepository, listeningRepository, playlistRepository, player, artistProfiles)

    val title: String = route.title
    val kind: String = route.kind
    private val playlistId: Long? = route.key.toLongOrNull()?.takeIf { route.kind == SongCollection.PLAYLIST }
    /** Shown when the list is empty; history-style lists explain how they fill up. */
    val emptyMessage: String = when (route.kind) {
        SongCollection.RECENT, SongCollection.MOST_PLAYED, SongCollection.FORGOTTEN -> "Play some songs to see them here."
        SongCollection.FAVORITES -> "Tap the star on a song to add it here."
        else -> "No songs here yet."
    }
    val isPlaylist: Boolean = playlistId != null

    val songs: StateFlow<List<SongData>> = when (route.kind) {
        SongCollection.ARTIST -> songRepository.observeSongsByArtist(route.key)
        SongCollection.ALBUM -> route.key.toLongOrNull()?.let(songRepository::observeSongsByAlbum) ?: flowOf(emptyList())
        SongCollection.PLAYLIST -> playlistId?.let(playlistRepository::observeSongs) ?: flowOf(emptyList())
        SongCollection.RECENT -> listeningRepository.observeRecentlyPlayed(SongCollection.LIMIT)
        SongCollection.FAVORITES -> listeningRepository.observeFavorites()
        SongCollection.MOST_PLAYED -> listeningRepository.observeMostPlayed(SongCollection.LIMIT)
        SongCollection.RECENT_ADDED -> listeningRepository.observeRecentlyAdded(SongCollection.LIMIT)
        SongCollection.FORGOTTEN -> listeningRepository.observeForgotten(SongCollection.LIMIT)
        else -> flowOf(emptyList())
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /** Albums of the artist, for the horizontal row on the artist detail. */
    val albums: StateFlow<List<com.juandev.otobit.domain.model.Album>> = songs.map(::artistAlbums)
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val discography: StateFlow<Discography> = songs.map(::discography)
        .stateIn(viewModelScope, SharingStarted.Eagerly, Discography(emptyList(), emptyList(), null))

    /** Image, links and Wikipedia intro of the artist; null for other kinds and until first fetched. */
    val profile: StateFlow<ArtistProfile?> =
        (if (route.kind == SongCollection.ARTIST) artistProfiles.observe(route.key) else flowOf(null))
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    init {
        // Lazy: only when the artist screen opens, and only if the stored profile is missing or older than 30 days.
        if (route.kind == SongCollection.ARTIST) viewModelScope.launch { refreshProfile() }
    }

    private val _photoSearch = MutableStateFlow<ArtistPhotoSearch?>(null)
    /** Null while the picture search is closed. */
    val photoSearch: StateFlow<ArtistPhotoSearch?> = _photoSearch
    private var photoJob: Job? = null

    fun searchPhotos(query: String = title) {
        val wanted = query.trim().ifEmpty { return }
        photoJob?.cancel()
        _photoSearch.value = ArtistPhotoSearch(wanted)
        photoJob = viewModelScope.launch {
            val found = artistProfiles.search(wanted, route.key)
            _photoSearch.update { it?.copy(searching = false, result = found) }
        }
    }

    fun usePhoto(choice: ArtistCandidate) {
        if (_photoSearch.value?.saving != null) return
        _photoSearch.update { it?.copy(saving = choice.imageUrl, failed = false) }
        viewModelScope.launch {
            val kept = artistProfiles.usePicture(route.key, choice)
            // Another search may have started meanwhile: it stays open.
            _photoSearch.update { if (it?.saving != choice.imageUrl) it else if (kept) null else it.copy(saving = null, failed = true) }
            if (kept) refreshProfile()
        }
    }

    /** A profile that can't be stored is left for another day. */
    private suspend fun refreshProfile() {
        try {
            artistProfiles.refreshIfStale(route.key)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            e.printStackTrace() // Android sends it to its log
        }
    }

    fun closePhotoSearch() { photoJob?.cancel(); _photoSearch.value = null }

    val currentSongId: StateFlow<Long?> = player.state.map { it.currentSongId }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val isPlaying: StateFlow<Boolean> = player.state.map { it.isPlaying }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    fun play(songId: Long) = player.playSongs(songs.value, songId)

    fun playOnly(selected: List<SongData>) {
        selected.firstOrNull()?.let { player.playSongs(selected, it.id) }
    }

    fun removeFromPlaylist(songId: Long) {
        val id = playlistId ?: return
        viewModelScope.launch { playlistRepository.removeSong(id, songId) }
    }

    fun shuffle() {
        songs.value.randomOrNull()?.let { player.playSongs(songs.value, it.id, shuffle = true) }
    }
}
