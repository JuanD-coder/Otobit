package com.juandev.otobit.core.metadata

/** A Spotify track search hit, flattened out of the wire format. [coverUrl] is a mid-size image, [coverUrlLarge] the largest. */
data class SpTrack(
    val id: String,
    val title: String,
    val artists: List<String>,
    val album: String,
    val releaseDate: String?,
    val totalTracks: Int?,
    val albumType: String?,
    val trackNumber: Int?,
    val discNumber: Int?,
    val durationMs: Long?,
    val coverUrl: String?,
    val coverUrlLarge: String?,
    val url: String?,
    val isrc: String?,
)

/** A Spotify artist: [imageUrl] is the largest image, [url] the open.spotify.com page. */
data class SpArtist(val id: String, val name: String, val imageUrl: String?, val url: String?)

fun SpTrack.toCandidate() = MetadataCandidate(
    title = title,
    artist = artists.joinToString(", "),
    album = album,
    year = releaseDate?.take(4)?.toIntOrNull()?.takeIf { it > 0 },
    trackNumber = trackNumber,
    discNumber = discNumber,
    totalTracks = totalTracks,
    releaseType = albumType?.replaceFirstChar(Char::uppercase),
    // Search already returns every field Spotify has, so there is nothing more to look up.
    enriched = true,
    durationMs = durationMs,
    coverUrl = coverUrl,
    coverUrlLarge = coverUrlLarge ?: coverUrl,
    source = "spotify",
    ids = MetadataIds(spotifyTrack = id),
)
