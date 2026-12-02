package com.juandev.otobit.data.repository

import com.juandev.otobit.data.remote.DeezerArtist
import com.juandev.otobit.core.metadata.SpArtist
import com.juandev.otobit.data.remote.WikidataArtist
import com.juandev.otobit.domain.model.ArtistCandidate
import com.juandev.otobit.domain.model.artistKey

internal const val DEEZER = "Deezer"
internal const val SPOTIFY = "Spotify"
internal const val WIKIDATA = "Wikidata"
internal const val MUSICBRAINZ = "MusicBrainz"
internal const val YOUR_SONGS = "Your songs"

/**
 * One candidate per artist: what the services found is joined by the ids Wikidata gives (never by name alone, namesakes
 * share it), and each service that points at it is a vote. Who sings the user's songs ([singer], a Deezer id) and who
 * MusicBrainz names for their country ([mbId]) vote too. Most votes first, then the same name, then fans.
 */
internal fun voteArtists(
    query: String,
    deezer: List<DeezerArtist>,
    spotify: List<SpArtist>,
    wikidata: List<WikidataArtist>,
    singer: Long?,
    mbId: String?,
): List<ArtistCandidate> {
    class Entry(val dz: DeezerArtist?, val sp: SpArtist?, val wd: WikidataArtist?)
    val joined = wikidata.map { w ->
        Entry(deezer.find { it.id == w.deezerId }, spotify.find { it.id == w.spotifyId }, w)
    }
    val entries = joined +
        deezer.filter { d -> joined.none { it.dz == d } }.map { Entry(it, null, null) } +
        spotify.filter { s -> joined.none { it.sp == s } }.map { Entry(null, it, null) }
    return entries.mapNotNull { e ->
        val image = e.sp?.imageUrl ?: e.dz?.imageUrl ?: e.wd?.imageUrl ?: return@mapNotNull null
        ArtistCandidate(
            name = e.dz?.name?.ifBlank { null } ?: e.sp?.name ?: e.wd?.name.orEmpty(),
            imageUrl = image,
            voters = listOfNotNull(
                YOUR_SONGS.takeIf { singer != null && e.dz?.id == singer },
                DEEZER.takeIf { e.dz != null },
                SPOTIFY.takeIf { e.sp != null },
                WIKIDATA.takeIf { e.wd != null },
                MUSICBRAINZ.takeIf { mbId != null && e.wd?.mbId == mbId },
            ),
            fans = e.dz?.fans ?: 0,
            spotifyUrl = e.sp?.url ?: e.wd?.spotifyUrl,
            youtubeMusicUrl = e.wd?.youtubeMusicUrl,
            mbArtistId = e.wd?.mbId,
            wikidataId = e.wd?.id,
        )
    }.sortedWith(
        compareByDescending<ArtistCandidate> { it.voters.size }
            .thenByDescending { artistKey(it.name) == artistKey(query) }
            .thenByDescending { it.fans },
    )
}
