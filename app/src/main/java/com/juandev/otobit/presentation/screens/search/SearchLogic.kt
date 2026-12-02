package com.juandev.otobit.presentation.screens.search

import com.juandev.otobit.domain.model.Album
import com.juandev.otobit.domain.model.Artist
import com.juandev.otobit.domain.model.Playlist
import com.juandev.otobit.domain.model.SongData
import com.juandev.otobit.presentation.screens.playlist.AutoPlaylist
import com.juandev.otobit.presentation.screens.playlist.autoPlaylists
import java.text.Normalizer

data class SearchResults(
    val songs: List<SongData> = emptyList(),
    val albums: List<Album> = emptyList(),
    val artists: List<Artist> = emptyList(),
    val playlists: List<Playlist> = emptyList(),
    val autoPlaylists: List<AutoPlaylist> = emptyList(),
) {
    val isEmpty: Boolean get() = songs.isEmpty() && albums.isEmpty() && artists.isEmpty() && playlists.isEmpty() && autoPlaylists.isEmpty()

    /** Only what [filter] shows. */
    fun only(filter: SearchFilter): SearchResults = when (filter) {
        SearchFilter.ALL -> this
        SearchFilter.SONGS -> SearchResults(songs = songs)
        SearchFilter.ARTISTS -> SearchResults(artists = artists)
        SearchFilter.ALBUMS -> SearchResults(albums = albums)
        SearchFilter.PLAYLISTS -> SearchResults(playlists = playlists, autoPlaylists = autoPlaylists)
    }
}

enum class SearchFilter(val label: String) { ALL("All"), SONGS("Songs"), ARTISTS("Artists"), ALBUMS("Albums"), PLAYLISTS("Playlists") }

private val COMBINING_MARKS = Regex("\\p{Mn}+")

/** Lowercase with accents stripped, so "Canción" and "cancion" compare equal. */
fun normalizeForSearch(text: String): String =
    COMBINING_MARKS.replace(Normalizer.normalize(text, Normalizer.Form.NFD), "").lowercase()

/**
 * Substring match over title/artist/album (songs), title/artist (albums) and name (artists, playlists); blank query matches nothing.
 * [normalize] is [normalizeForSearch], perhaps remembered. [romaji] gives a name's romaji, which also matches (spaces ignored, so "koibitoto" finds "Koibito to Amagumo").
 */
fun searchLibrary(
    query: String,
    songs: List<SongData>,
    albums: List<Album>,
    artists: List<Artist>,
    playlists: List<Playlist> = emptyList(),
    romaji: (String) -> String? = { null },
    normalize: (String) -> String = ::normalizeForSearch,
): SearchResults {
    val q = normalizeForSearch(query.trim())
    if (q.isEmpty()) return SearchResults()
    val compact = q.replace(" ", "")
    fun hit(vararg fields: String) = fields.any { field ->
        normalize(field).contains(q) || romaji(field)?.let { normalize(it).replace(" ", "").contains(compact) } == true
    }
    return SearchResults(
        songs = songs.filter { hit(it.title, it.artist, it.album) },
        albums = albums.filter { hit(it.title, it.artist) },
        artists = artists.filter { hit(it.name) },
        playlists = playlists.filter { hit(it.name) },
        autoPlaylists = autoPlaylists.filter { hit(it.title) },
    )
}
