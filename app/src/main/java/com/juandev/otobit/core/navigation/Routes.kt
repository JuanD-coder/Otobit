package com.juandev.otobit.core.navigation

import kotlinx.serialization.Serializable

@Serializable
sealed interface RouteDestination

@Serializable
data object Home: RouteDestination

@Serializable
data object Albums: RouteDestination

@Serializable
data object Search: RouteDestination

@Serializable
data object Artists: RouteDestination

@Serializable
data object AllSongs: RouteDestination

@Serializable
data object PlayList: RouteDestination

@Serializable
data class PlaylistDetail(val playlistId: Long) : RouteDestination

@Serializable
data object Splash: RouteDestination

@Serializable
data object PlayerNow: RouteDestination

@Serializable
data object Settings: RouteDestination

/** A list of songs grouped by [kind]: the artist name or the album id goes in [key]. */
@Serializable
data class SongCollection(val kind: String, val key: String, val title: String) : RouteDestination {
    companion object {
        const val ARTIST = "artist"
        const val ALBUM = "album"
        const val PLAYLIST = "playlist"
        const val RECENT = "recent"
        const val FAVORITES = "favorites"
        const val MOST_PLAYED = "mostPlayed"
        const val RECENT_ADDED = "recentAdded"
        const val FORGOTTEN = "forgotten"
        const val LIMIT = 100
    }
}

/** Full-screen form to edit one song's metadata and search it online. */
@Serializable
data class MetadataEditor(val songId: Long) : RouteDestination

/** The ranking of the most played songs of a month (current month first, switchable). */
@Serializable
data object MonthlyTop : RouteDestination

/** What the user listened to: time, songs, artists, albums and hours. */
@Serializable
data object Statistics : RouteDestination
