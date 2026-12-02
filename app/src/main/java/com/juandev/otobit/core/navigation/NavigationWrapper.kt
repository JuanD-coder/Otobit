package com.juandev.otobit.core.navigation

import com.juandev.otobit.presentation.screens.stats.StatsScreen
import com.juandev.otobit.presentation.screens.allsongs.SongRowActions
import com.juandev.otobit.presentation.screens.allsongs.LocalSongRowActions
import com.juandev.otobit.presentation.screens.playlist.MONTHLY_TOP
import com.juandev.otobit.core.components.LocalLibraryActions
import com.juandev.otobit.core.components.LibraryTopBar
import com.juandev.otobit.core.components.LibraryActions
import androidx.compose.runtime.remember
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Box
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import com.juandev.otobit.presentation.ui.components.rememberEffectsSpec
import com.juandev.otobit.presentation.ui.components.rememberReducedMotion
import androidx.compose.ui.unit.dp
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.fadeIn
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.geometry.Rect
import androidx.compose.animation.BoundsTransform
import androidx.navigation.NavDestination
import androidx.navigation.NavDestination.Companion.hasRoute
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
import com.juandev.otobit.presentation.screens.metadata.MetadataEditorScreen
import com.juandev.otobit.presentation.screens.player.AudioPlayerScreen
import com.juandev.otobit.presentation.screens.playlist.PlaylistDetailScreen
import com.juandev.otobit.presentation.screens.playlist.PlaylistsScreen
import com.juandev.otobit.presentation.screens.ranking.RankingScreen
import com.juandev.otobit.presentation.screens.settings.SettingsScreen
import com.juandev.otobit.presentation.screens.splash.SplashScreen

@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalSharedTransitionApi::class)
@Composable
fun NavigationWrapper(
    navController: NavHostController,
    onToggleFavorite: (Long) -> Unit,
    modifier: Modifier
) {

    // The player slides up with the expressive spatial spring and fades (the mini player lives outside the NavHost, so no
    // shared element crosses that boundary); reduced motion drops the animation.
    val reduced = rememberReducedMotion()
    val spatial: FiniteAnimationSpec<IntOffset> = if (reduced) snap() else MaterialTheme.motionScheme.defaultSpatialSpec()
    val effects: FiniteAnimationSpec<Float> = if (reduced) snap() else tween(220)
    val openEditor: (Long) -> Unit = { songId -> navController.navigate(MetadataEditor(songId)) }
    val openAlbum: (Album) -> Unit = { album ->
        navController.navigate(SongCollection(SongCollection.ALBUM, album.id.toString(), album.title.ifBlank { "Album" }))
    }
    // Screen motion: fade-through between tabs, shared-axis X (1/10 width + fade) for drill-downs and reversed on pop,
    // plain fade around overlays. Exits are faster than enters; the player keeps its own slide-up below.
    val motion = MaterialTheme.motionScheme
    val fadeInSpec = rememberEffectsSpec()
    val fadeOutSpec: FiniteAnimationSpec<Float> = if (reduced) snap() else motion.fastEffectsSpec()
    val scaleSpec: FiniteAnimationSpec<Float> = if (reduced) snap() else motion.defaultSpatialSpec()
    val slideIn: FiniteAnimationSpec<IntOffset> = if (reduced) snap() else motion.defaultSpatialSpec()
    val slideOut: FiniteAnimationSpec<IntOffset> = if (reduced) snap() else motion.fastSpatialSpec()
    val boundsSpec: FiniteAnimationSpec<Rect> = if (reduced) snap() else motion.defaultSpatialSpec()

    fun enter(from: NavDestination, to: NavDestination, forward: Boolean): EnterTransition = when {
        reduced -> EnterTransition.None
        // Under or out of the player: nothing fades, so the screen below stays put while the player slides.
        from.hasRoute<PlayerNow>() -> EnterTransition.None
        else -> when (screenMotion(from.kind(), to.kind())) {
            ScreenMotion.FADE_THROUGH -> fadeIn(fadeInSpec) + scaleIn(scaleSpec, initialScale = 0.96f)
            ScreenMotion.SHARED_AXIS -> slideInHorizontally(slideIn) { if (forward) it / 10 else -it / 10 } + fadeIn(fadeInSpec)
            ScreenMotion.FADE -> fadeIn(fadeInSpec)
        }
    }

    fun exit(from: NavDestination, to: NavDestination, forward: Boolean): ExitTransition = when {
        reduced -> ExitTransition.None
        to.hasRoute<PlayerNow>() -> ExitTransition.None
        else -> when (screenMotion(from.kind(), to.kind())) {
            ScreenMotion.FADE_THROUGH -> fadeOut(fadeOutSpec)
            ScreenMotion.SHARED_AXIS -> slideOutHorizontally(slideOut) { if (forward) -it / 10 else it / 10 } + fadeOut(fadeOutSpec)
            ScreenMotion.FADE -> fadeOut(fadeOutSpec)
        }
    }

    // The search pill of every tab grows into the Search field (bounds shared across the NavHost). The mini player lives
    // outside the NavHost and is not involved.
    val actions = remember(navController) {
        LibraryActions(onSearch = { navController.navigate(Search) { launchSingleTop = true } }, onSettings = { navController.navigate(Settings) { launchSingleTop = true } })
    }
    val songActions = remember(navController, onToggleFavorite) {
        SongRowActions(
            onToggleFavorite = onToggleFavorite,
            onOpenAlbum = { navController.navigate(SongCollection(SongCollection.ALBUM, it.albumId.toString(), it.album.ifBlank { "Album" })) },
            onOpenArtist = { navController.navigate(SongCollection(SongCollection.ARTIST, it, it)) },
        )
    }
    CompositionLocalProvider(LocalLibraryActions provides actions, LocalSongRowActions provides songActions) {
    SharedTransitionLayout(modifier) {
    val searchBounds: @Composable (androidx.compose.animation.AnimatedVisibilityScope) -> Modifier = { scope ->
        Modifier.sharedBounds(
            sharedContentState = rememberSharedContentState("search-field"),
            animatedVisibilityScope = scope,
            boundsTransform = BoundsTransform { _, _ -> boundsSpec },
            resizeMode = androidx.compose.animation.SharedTransitionScope.ResizeMode.RemeasureToBounds,
            clipInOverlayDuringTransition = OverlayClip(RoundedCornerShape(28.dp)),
        )
    }
    val tab: @Composable (androidx.compose.animation.AnimatedVisibilityScope, @Composable () -> Unit) -> Unit = { scope, screen ->
        Column {
            LibraryTopBar(searchBounds(scope))
            Box(Modifier.weight(1f)) { screen() }
        }
    }
    NavHost(
        navController = navController,
        startDestination = Splash,
        enterTransition = { enter(initialState.destination, targetState.destination, true) },
        exitTransition = { exit(initialState.destination, targetState.destination, true) },
        popEnterTransition = { enter(initialState.destination, targetState.destination, false) },
        popExitTransition = { exit(initialState.destination, targetState.destination, false) },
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
            tab(this) {
                HomeScreen(
                    onOpenSettings = actions.onSettings,
                    onAlbumClick = openAlbum,
                    onOpenAlbums = { navController.navigate(Albums) },
                    onOpenCollection = { kind, title -> navController.navigate(SongCollection(kind, kind, title)) },
                    onOpenMonthlyTop = { navController.navigate(MonthlyTop) },
                    onOpenStatistics = { navController.navigate(Statistics) },
                )
            }
        }
        composable<MonthlyTop> { RankingScreen(onBack = { navController.popBackStack() }) }
        composable<Statistics> {
            StatsScreen(
                onBack = { navController.popBackStack() },
                onArtistClick = { name -> navController.navigate(SongCollection(SongCollection.ARTIST, name, name)) },
                onAlbumClick = { id, title -> navController.navigate(SongCollection(SongCollection.ALBUM, id.toString(), title)) },
            )
        }
        composable<Albums> { tab(this) { AlbumsScreen(onAlbumClick = openAlbum) } }
        composable<Search> {
            SearchScreen(
                onEditInfo = openEditor,
                onBack = { navController.popBackStack() },
                onAlbumClick = openAlbum,
                onArtistClick = { name -> navController.navigate(SongCollection(SongCollection.ARTIST, name, name)) },
                onPlaylistClick = { navController.navigate(PlaylistDetail(it)) },
                onCollectionClick = { kind, title -> if (kind == MONTHLY_TOP) navController.navigate(MonthlyTop) else navController.navigate(SongCollection(kind, kind, title)) },
                sharedModifier = searchBounds(this@composable),
            )
        }
        composable<AllSongs> {
            tab(this) { AllSongsScreen(onEditInfo = openEditor, onSongClicked = { navController.navigate(PlayerNow) }) }
        }
        composable<Artists> {
            tab(this) { ArtistsScreen(onArtistClick = { name -> navController.navigate(SongCollection(SongCollection.ARTIST, name, name)) }) }
        }
        composable<SongCollection> {
            CollectionScreen(
                onEditInfo = openEditor,
                onBack = { navController.popBackStack() },
                onAlbumClick = openAlbum,
                onArtistClick = { name -> navController.navigate(SongCollection(SongCollection.ARTIST, name, name)) },
            )
        }
        composable<PlayList> {
            tab(this) {
                PlaylistsScreen(
                    onPlaylistClick = { playlist -> navController.navigate(PlaylistDetail(playlist.id)) },
                    onCollectionClick = { kind, title -> navController.navigate(SongCollection(kind, kind, title)) },
                    onMonthlyTopClick = { navController.navigate(MonthlyTop) },
                )
            }
        }
        composable<PlaylistDetail> { PlaylistDetailScreen(onBack = { navController.popBackStack() }, onEditInfo = openEditor) }
        composable<PlayerNow>(
            enterTransition = { slideInVertically(spatial) { it } + fadeIn(effects) },
            exitTransition = { fadeOut(effects) },
            popEnterTransition = { fadeIn(effects) },
            popExitTransition = { slideOutVertically(spatial) { it } + fadeOut(effects) },
        ) {
            AudioPlayerScreen(
                onEditInfo = openEditor,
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
        // Shared-axis X like the other drill-downs, also when opened from the player (an overlay, which would only fade).
        composable<MetadataEditor>(
            enterTransition = { if (reduced) EnterTransition.None else slideInHorizontally(slideIn) { it / 10 } + fadeIn(fadeInSpec) },
            popExitTransition = { if (reduced) ExitTransition.None else slideOutHorizontally(slideOut) { it / 10 } + fadeOut(fadeOutSpec) },
        ) { MetadataEditorScreen(onBack = { navController.popBackStack() }, onOpenSettings = { navController.navigate(Settings) }) }
    }
    }
    }
}

private val ROUTE_CLASSES = listOf(
    Home::class, AllSongs::class, Albums::class, Artists::class, PlayList::class,
    SongCollection::class, PlaylistDetail::class, Settings::class, MetadataEditor::class, MonthlyTop::class, Statistics::class,
)

private fun NavDestination.kind(): RouteKind = routeKind(ROUTE_CLASSES.firstOrNull { hasRoute(it) })
