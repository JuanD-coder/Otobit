package com.juandev.otobit.domain.repository

import kotlinx.coroutines.flow.Flow

/**
 * Where an artist's picture comes from: a file path, or null when there is none.
 * Today it reads artist_profile; the Deezer/Wikidata source (F3-T4) fills that table, so this seam stays as is.
 */
fun interface ArtistImageSource {
    fun observeImage(artistName: String): Flow<String?>
}
