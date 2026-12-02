package com.juandev.otobit.core.metadata

private fun yearOf(date: String?): Int? = date?.take(4)?.toIntOrNull()?.takeIf { it > 0 }

/** The earliest known year: the "original year" of the song, not of a later reissue. */
private fun earliest(vararg years: Int?): Int? = years.filterNotNull().minOrNull()

private fun recordType(type: String?): String? = when (val t = type?.trim()?.lowercase()) {
    null, "" -> null
    "ep" -> "EP"
    else -> t.replaceFirstChar(Char::uppercase)
}

/**
 * The candidate completed with a MusicBrainz release lookup.
 * Year: earliest of the search-level year (earliest recording date), the release date and the release group's first date.
 * Genre: the release's top genre by votes, else the release group's, else the recording tag already there, else the artist's top genre.
 * Disc and track come from the medium whose track carries this recording; with no match they stay as they were.
 */
fun MetadataCandidate.enrichedWith(release: MbReleaseDetail): MetadataCandidate {
    val recording = ids.recording
    val hit = if (recording == null) null else release.media.firstNotNullOfOrNull { m ->
        m.tracks.firstOrNull { it.recordingId == recording }?.let { m to it }
    }
    return copy(
        albumArtist = release.artist?.takeIf { it.isNotBlank() } ?: albumArtist,
        year = earliest(year, yearOf(release.date), yearOf(release.groupFirstReleaseDate)),
        genre = release.genres.firstOrNull() ?: release.groupGenres.firstOrNull() ?: genre ?: release.artistGenres.firstOrNull(),
        discNumber = hit?.first?.position ?: discNumber,
        trackNumber = hit?.second?.position ?: trackNumber,
        totalTracks = hit?.first?.trackCount?.takeIf { it > 0 } ?: totalTracks,
        totalDiscs = release.media.size.takeIf { hit != null && it > 0 } ?: totalDiscs,
        language = languageFromIso3(release.language) ?: language,
        label = release.label?.takeIf { it.isNotBlank() } ?: label,
        releaseType = recordType(release.primaryType) ?: releaseType,
        enriched = true,
    )
}

/** The candidate completed with Deezer's track and album details; either may be missing. */
fun MetadataCandidate.enrichedWith(track: DzTrackDetail?, album: DzAlbumDetail?): MetadataCandidate = copy(
    albumArtist = album?.artist?.takeIf { it.isNotBlank() } ?: albumArtist,
    year = earliest(year, yearOf(album?.releaseDate), yearOf(track?.releaseDate)),
    genre = album?.genres?.firstOrNull() ?: genre,
    discNumber = track?.discNumber?.takeIf { it > 0 } ?: discNumber,
    trackNumber = track?.trackPosition?.takeIf { it > 0 } ?: trackNumber,
    totalTracks = album?.trackCount?.takeIf { it > 0 } ?: totalTracks,
    label = album?.label?.takeIf { it.isNotBlank() } ?: label,
    releaseType = recordType(album?.recordType) ?: releaseType,
    enriched = true,
)
