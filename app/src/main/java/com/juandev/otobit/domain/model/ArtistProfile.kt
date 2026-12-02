package com.juandev.otobit.domain.model

/** Wikipedia intro of an artist: [url] is its source article, shown with "Wikipedia · CC BY-SA". */
data class ArtistAbout(val text: String, val url: String, val language: String)

/** Image, links and intro of an artist; [imagePath] is a file in the app's storage. Every part may be missing. */
data class ArtistProfile(
    val imagePath: String?,
    val spotifyUrl: String?,
    val youtubeMusicUrl: String?,
    val about: ArtistAbout?,
    val updatedAt: Long,
)

/** An artist found by name with a picture. [voters] says who points at it: services, or "Your songs" and "Language". */
data class ArtistCandidate(
    val name: String,
    val imageUrl: String,
    val voters: List<String>,
    val fans: Int = 0,
    val spotifyUrl: String? = null,
    val youtubeMusicUrl: String? = null,
    val mbArtistId: String? = null,
    val wikidataId: String? = null,
)

/** [failed] names the services that could not be reached; [offline] when none could. */
data class ArtistSearch(val candidates: List<ArtistCandidate> = emptyList(), val failed: List<String> = emptyList(), val offline: Boolean = false)

const val PROFILE_STALE_AFTER_MS = 30L * 24 * 60 * 60 * 1000

/** A profile is fetched when there is none, or the stored one is older than 30 days. */
fun profileNeedsRefresh(updatedAt: Long?, now: Long): Boolean = updatedAt == null || now - updatedAt > PROFILE_STALE_AFTER_MS
