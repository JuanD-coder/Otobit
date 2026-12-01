package com.juandev.otobit.core.metadata

/** Cover Art Archive URLs. No request is made here: the image loader fails gracefully on a 404. */
object CoverArt {
    private const val BASE = "https://coverartarchive.org"
    fun release(id: String, size: Int = 500) = "$BASE/release/$id/front-$size"
    fun releaseGroup(id: String, size: Int = 500) = "$BASE/release-group/$id/front-$size"
}

private const val MAX_RELEASES_PER_RECORDING = 3

/** Lower is better: official studio albums, then singles/EPs, then compilations and the rest. */
private fun MbRelease.rank(): Int {
    val official = status.equals("Official", ignoreCase = true)
    val base = when {
        primaryType.equals("Album", true) && secondaryTypes.isEmpty() -> 0
        primaryType.equals("Single", true) || primaryType.equals("EP", true) -> 1
        primaryType.equals("Album", true) -> 2
        else -> 3
    }
    return base + if (official) 0 else 4
}

private fun yearOf(date: String?): Int? = date?.take(4)?.toIntOrNull()?.takeIf { it > 0 }

/**
 * One candidate per recording+release (best [MAX_RELEASES_PER_RECORDING] releases, official albums first).
 * The year is the earliest date known for the recording, not the date of the chosen release.
 */
fun MbRecording.toCandidates(): List<MetadataCandidate> {
    val year = (listOfNotNull(firstReleaseDate) + releases.mapNotNull { it.date }).mapNotNull(::yearOf).minOrNull()
    fun candidate(release: MbRelease?) = MetadataCandidate(
        title = title,
        artist = artist,
        album = release?.title.orEmpty(),
        year = year,
        trackNumber = release?.trackNumber,
        discNumber = release?.discNumber,
        genre = tags.firstOrNull(),
        durationMs = lengthMs,
        coverUrl = release?.let { CoverArt.release(it.id, 500) },
        coverUrlLarge = release?.let { CoverArt.release(it.id, 1200) },
        ids = MetadataIds(id, release?.id, release?.releaseGroupId, artistId),
    )
    if (releases.isEmpty()) return listOf(candidate(null))
    return releases.sortedWith(compareBy<MbRelease> { it.rank() }.thenBy { it.date ?: "9999" })
        .take(MAX_RELEASES_PER_RECORDING).map(::candidate)
}
