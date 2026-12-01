package com.juandev.otobit.presentation.screens.collection

import com.juandev.otobit.core.player.songCountLabel
import com.juandev.otobit.domain.model.Album
import com.juandev.otobit.domain.model.SongData
import com.juandev.otobit.presentation.screens.player.queueDurationLabel

/** "12 songs · 1 hr 5 min". The year is not in the library cache, so it is left out. */
fun collectionMeta(songs: List<SongData>): String =
    "${songCountLabel(songs.size)} · ${queueDurationLabel(songs.sumOf { it.duration.toLong() })}"

/** The albums an artist's songs belong to, in first-seen order; songs without an album id are skipped. */
fun artistAlbums(songs: List<SongData>): List<Album> =
    songs.filter { it.albumId != 0L }.groupBy { it.albumId }.map { (id, list) ->
        Album(id, list.first().album, list.first().artist, list.size, list.first().artworkImgUri)
    }

/** "2 albums · 14 songs". */
fun artistMeta(songs: List<SongData>): String {
    val albums = artistAlbums(songs).size
    return "$albums ${if (albums == 1) "album" else "albums"} · ${songCountLabel(songs.size)}"
}
