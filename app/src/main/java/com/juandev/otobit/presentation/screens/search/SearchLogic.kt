package com.juandev.otobit.presentation.screens.search

import com.juandev.otobit.domain.model.Album
import com.juandev.otobit.domain.model.Artist
import com.juandev.otobit.domain.model.SongData
import java.text.Normalizer

data class SearchResults(
    val songs: List<SongData> = emptyList(),
    val albums: List<Album> = emptyList(),
    val artists: List<Artist> = emptyList(),
) {
    val isEmpty: Boolean get() = songs.isEmpty() && albums.isEmpty() && artists.isEmpty()
}

private val COMBINING_MARKS = Regex("\\p{Mn}+")

/** Lowercase with accents stripped, so "Canción" and "cancion" compare equal. */
fun normalizeForSearch(text: String): String =
    COMBINING_MARKS.replace(Normalizer.normalize(text, Normalizer.Form.NFD), "").lowercase()

/**
 * Substring match over title/artist/album (songs), title/artist (albums) and name (artists); blank query matches nothing.
 * [romaji] gives a name's romaji, which also matches (spaces ignored, so "koibitoto" finds "Koibito to Amagumo").
 */
fun searchLibrary(
    query: String,
    songs: List<SongData>,
    albums: List<Album>,
    artists: List<Artist>,
    romaji: (String) -> String? = { null },
): SearchResults {
    val q = normalizeForSearch(query.trim())
    if (q.isEmpty()) return SearchResults()
    val compact = q.replace(" ", "")
    fun hit(vararg fields: String) = fields.any { field ->
        normalizeForSearch(field).contains(q) || romaji(field)?.let { normalizeForSearch(it).replace(" ", "").contains(compact) } == true
    }
    return SearchResults(
        songs = songs.filter { hit(it.title, it.artist, it.album) },
        albums = albums.filter { hit(it.title, it.artist) },
        artists = artists.filter { hit(it.name) },
    )
}
