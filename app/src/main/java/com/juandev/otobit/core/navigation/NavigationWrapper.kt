package com.juandev.otobit.core.navigation

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import com.juandev.otobit.domain.model.Album
import com.juandev.otobit.presentation.screens.albums.AlbumsScreen
import com.juandev.otobit.presentation.screens.search.SearchScreen
import com.juandev.otobit.presentation.screens.allsongs.AllSongsScreen
import com.juandev.otobit.presentation.screens.artists.ArtistsScreen
import com.juandev.otobit.presentation.screens.collection.CollectionScreen
import com.juandev.otobit.presentation.screens.home.HomeScreen
import com.juandev.otobit.presentation.screens.player.AudioPlayerScreen
import com.juandev.otobit.presentation.screens.playlist.PlaylistDetailScreen
import com.juandev.otobit.presentation.screens.playlist.PlaylistsScreen
import com.juandev.otobit.presentation.screens.settings.SettingsScreen
import com.juandev.otobit.presentation.screens.splash.SplashScreen

@Composable
fun NavigationWrapper(
    navController: NavHostController,
    modifier: Modifier
) {

    val openAlbum: (Album) -> Unit = { album ->
        navController.navigate(SongCollection(SongCollection.ALBUM, album.id.toString(), album.title.ifBlank { "Album" }))
    }
    NavHost(
        navController = navController,
        startDestination = Splash,
        modifier = modifier
    ) {
        composable<Splash> {
            SplashScreen {
                navController.navigate(Home) {
                    popUpTo(Splash) { inclusive = true }
                    launchSingleTop = true
                }
            }
        }
        composable<Home> {
            HomeScreen(
                onOpenSettings = { navController.navigate(Settings) },
                onOpenSearch = { navController.navigate(Search) },
                onAlbumClick = openAlbum,
                onOpenAlbums = { navController.navigate(Albums) },
                onOpenCollection = { kind, title -> navController.navigate(SongCollection(kind, kind, title)) },
            )
        }
        composable<Albums> { AlbumsScreen(onAlbumClick = openAlbum) }
        composable<Search> {
            SearchScreen(
                onBack = { navController.popBackStack() },
                onAlbumClick = openAlbum,
                onArtistClick = { name -> navController.navigate(SongCollection(SongCollection.ARTIST, name, name)) },
            )
        }
        composable<AllSongs> {
            AllSongsScreen(
                onSongClicked = { songId ->
                    navController.navigate(PlayerNow)
                }
            )
        }
        composable<Artists> {
            ArtistsScreen(onArtistClick = { name -> navController.navigate(SongCollection(SongCollection.ARTIST, name, name)) })
        }
        composable<SongCollection> {
            CollectionScreen(
                onBack = { navController.popBackStack() },
                onAlbumClick = openAlbum,
                onArtistClick = { name -> navController.navigate(SongCollection(SongCollection.ARTIST, name, name)) },
            )
        }
        composable<PlayList> {
            PlaylistsScreen(
                onPlaylistClick = { playlist -> navController.navigate(PlaylistDetail(playlist.id)) },
                onCollectionClick = { kind, title -> navController.navigate(SongCollection(kind, kind, title)) },
            )
        }
        composable<PlaylistDetail> { PlaylistDetailScreen(onBack = { navController.popBackStack() }) }
        composable<PlayerNow> { AudioPlayerScreen(onCollapse = { navController.popBackStack() }) }
        composable<Settings> { SettingsScreen(onBack = { navController.popBackStack() }) }
    }
}
