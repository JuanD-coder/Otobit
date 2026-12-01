package com.juandev.otobit.core.navigation

import com.juandev.otobit.R
import com.juandev.otobit.domain.model.NavItem

object NavItemList {
    val navItemList = listOf(
        NavItem("Home", R.drawable.ic_chunky_home_outline, R.drawable.ic_chunky_home, Home),
        NavItem("Songs", R.drawable.ic_chunky_songs_outline, R.drawable.ic_chunky_songs, AllSongs),
        NavItem("Albums", R.drawable.ic_chunky_albums_outline, R.drawable.ic_chunky_albums, Albums),
        NavItem("Artists", R.drawable.ic_chunky_artists_outline, R.drawable.ic_chunky_artists, Artists),
        NavItem("Playlists", R.drawable.ic_chunky_playlists_outline, R.drawable.ic_chunky_playlists, PlayList)
    )
}
