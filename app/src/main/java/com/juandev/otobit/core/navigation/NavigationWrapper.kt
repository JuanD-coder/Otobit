package com.juandev.otobit.core.navigation

import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import com.juandev.otobit.presentation.ui.components.rememberReducedMotion
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.IntOffset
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

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun NavigationWrapper(
    navController: NavHostController,
    modifier: Modifier
) {

    // The player slides up with the expressive spatial spring and fades (the mini player lives outside the NavHost, so no
    // shared element crosses that boundary); reduced motion drops the animation.
    val reduced = rememberReducedMotion()
    val spatial: FiniteAnimationSpec<IntOffset> = if (reduced) snap() else MaterialTheme.motionScheme.defaultSpatialSpec()
    val effects: FiniteAnimationSpec<Float> = if (reduced) snap() else tween(220)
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
        composable<PlayerNow>(
            enterTransition = { slideInVertically(spatial) { it } + fadeIn(effects) },
            exitTransition = { fadeOut(effects) },
            popEnterTransition = { fadeIn(effects) },
            popExitTransition = { slideOutVertically(spatial) { it } + fadeOut(effects) },
        ) {
            AudioPlayerScreen(
                onCollapse = { navController.popBackStack() },
                // Leaves the player so back from the album or artist returns to the list it was opened from.
                onOpenAlbum = { id, title ->
                    navController.navigate(SongCollection(SongCollection.ALBUM, id.toString(), title)) { popUpTo<PlayerNow> { inclusive = true } }
                },
                onOpenArtist = { name ->
                    navController.navigate(SongCollection(SongCollection.ARTIST, name, name)) { popUpTo<PlayerNow> { inclusive = true } }
                },
            )
        }
        composable<Settings> { SettingsScreen(onBack = { navController.popBackStack() }) }
    }
}
