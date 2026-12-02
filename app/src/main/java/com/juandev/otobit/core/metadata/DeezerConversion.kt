package com.juandev.otobit.core.metadata

/** A Deezer track search hit, already flattened out of the wire format. */
data class DzTrack(
    val id: Long,
    val title: String,
    val durationSec: Long,
    val artist: String,
    val albumId: Long,
    val album: String,
    val coverBig: String?,
    val coverXl: String?,
    val artistId: Long = 0,
)

/** Deezer has no track numbers or genres in search; [year] comes from the album's release date when fetched. */
fun DzTrack.toCandidate(year: Int? = null) = MetadataCandidate(
    title = title,
    artist = artist,
    album = album,
    year = year,
    durationMs = durationSec.takeIf { it > 0 }?.times(1000),
    coverUrl = coverBig,
    coverUrlLarge = coverXl ?: coverBig,
    source = "deezer",
    ids = MetadataIds(deezerTrack = id, deezerAlbum = albumId.takeIf { it != 0L }),
)

/** Deezer is only asked when MusicBrainz found nothing that clears the match threshold. */
fun needsFallback(ranked: List<MetadataCandidate>): Boolean = ranked.none { it.score >= MatchScorer.DEFAULT_THRESHOLD }

/** Both lists scored; best first, MusicBrainz ahead of Deezer on a tie. */
fun mergeFallback(primary: List<MetadataCandidate>, fallback: List<MetadataCandidate>): List<MetadataCandidate> =
    (primary + fallback).sortedByDescending { it.score }
