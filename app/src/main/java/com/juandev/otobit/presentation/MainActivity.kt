package com.juandev.otobit.presentation

import androidx.compose.runtime.derivedStateOf
import androidx.navigation.NavDestination.Companion.hasRoute
import com.juandev.otobit.presentation.ui.components.ProvideRomaji
import com.juandev.otobit.presentation.screens.allsongs.LocalFavoriteIds
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Column
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.ui.unit.dp
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.systemBars
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.IntOffset
import com.juandev.otobit.core.components.BottomBarMargin
import com.juandev.otobit.core.components.LocalBottomChromePadding
import com.juandev.otobit.core.components.MiniPlayerGap
import com.juandev.otobit.core.components.bottomChromePadding
import com.juandev.otobit.presentation.ui.components.rememberReducedMotion
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.lifecycleScope
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.juandev.otobit.core.components.MiniPlayer
import com.juandev.otobit.core.components.NavigationBar
import com.juandev.otobit.core.navigation.NavItemList
import com.juandev.otobit.core.navigation.NavigationWrapper
import com.juandev.otobit.core.navigation.PlayerNow
import com.juandev.otobit.core.navigation.Settings
import com.juandev.otobit.core.navigation.Splash
import com.juandev.otobit.core.player.PlayerConnection
import com.juandev.otobit.domain.repository.SongRepository
import com.juandev.otobit.presentation.screens.player.EMPTY_SONG_DATA
import com.juandev.otobit.presentation.screens.player.PlayerViewModel
import com.juandev.otobit.presentation.screens.player.UIEventsPlayer
import com.juandev.otobit.presentation.ui.theme.OtobitTheme
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.launch

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject
    lateinit var playerConnection: PlayerConnection

    @Inject
    lateinit var songRepository: SongRepository

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val themeViewModel: AppThemeViewModel = hiltViewModel()
            val themeSettings by themeViewModel.settings.collectAsStateWithLifecycle()
            val seedColor by themeViewModel.seedColor.collectAsStateWithLifecycle()
            OtobitTheme(settings = themeSettings, seedColor = seedColor) {
                BottomNavScreen()
            }
        }
    }

    override fun onStart() {
        super.onStart()
        playerConnection.connect()
        // Pick up songs downloaded while the app was away. Before the permission is granted this fails
        // and the cached library stays as it is.
        lifecycleScope.launch { runCatching { songRepository.refreshLibrary() } }
    }

    override fun onStop() {
        playerConnection.disconnect()
        super.onStop()
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun BottomNavScreen() {
    val navController = rememberNavController()

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    // Asked of the destination, never by class name: the release build renames classes.
    val destination = navBackStackEntry?.destination
    val currentNavItem = NavItemList.navItemList.find { destination?.hasRoute(it.route::class) == true }

    // Activity-scoped: the mini player follows playback on every library screen.
    val playerViewModel: PlayerViewModel = hiltViewModel()
    val favorites by playerViewModel.favoriteIds.collectAsStateWithLifecycle()
    // The position is in it and ticks twice a second: read where it is shown, never here.
    val playerState = playerViewModel.uiStatePlayer.collectAsStateWithLifecycle()
    val hasSong by remember { derivedStateOf { playerState.value.currentSelectedSong.id != EMPTY_SONG_DATA.id } }

    val showMiniPlayer = noMiniPlayerRoutes.none { destination?.hasRoute(it) == true } &&
        hasSong
    val barVisible = currentNavItem != null
    // Kept so the bar can still draw its last tab while it slides out.
    var lastNavItem by remember { mutableStateOf(currentNavItem) }
    if (currentNavItem != null) lastNavItem = currentNavItem

    val reduced = rememberReducedMotion()
    val motion = MaterialTheme.motionScheme
    val animatedChrome by animateDpAsState(
        bottomChromePadding(barVisible, showMiniPlayer, WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()),
        // Tween, not the bouncy spatial spring: an overshoot would push list padding below zero.
        animationSpec = if (reduced) snap() else tween(280),
        label = "bottomChrome",
    )

    val chromePadding = animatedChrome.coerceAtLeast(0.dp)

    ProvideRomaji {
        Box(Modifier.fillMaxSize()) {
            // Content draws behind the floating chrome: Scaffold keeps only the top and side insets, screens pad their
            // scrolling content with LocalBottomChromePadding.
            CompositionLocalProvider(LocalBottomChromePadding provides chromePadding, LocalFavoriteIds provides favorites) {
                Scaffold(
                    modifier = Modifier.fillMaxSize(),
                    contentWindowInsets = WindowInsets.systemBars.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal),
                ) { innerPadding ->
                    NavigationWrapper(
                        navController = navController,
                        onToggleFavorite = playerViewModel::toggleFavorite,
                        modifier = Modifier.padding(innerPadding)
                    )
                }
            }
            Column(
                Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = BottomBarMargin),
            ) {
                val slide: FiniteAnimationSpec<IntOffset> = if (reduced) snap() else motion.defaultSpatialSpec()
                val fade: FiniteAnimationSpec<Float> = if (reduced) snap() else motion.defaultEffectsSpec()
                // The mini player follows every library screen, detail lists included.
                AnimatedVisibility(
                    visible = showMiniPlayer,
                    enter = slideInVertically(slide) { it / 2 } + fadeIn(fade),
                    exit = slideOutVertically(slide) { it / 2 } + fadeOut(fade),
                ) {
                    val shown = playerState.value
                    MiniPlayer(
                        song = shown.currentSelectedSong,
                        isPlaying = shown.isPlaying,
                        isFavorite = shown.isFavorite,
                        progress = shown.progress,
                        onOpen = { navController.navigate(PlayerNow) },
                        onPlayPause = { playerViewModel.onUIEvents(UIEventsPlayer.PlayPause) },
                        onNext = { playerViewModel.onUIEvents(UIEventsPlayer.SeekToNext) },
                        onPrevious = { playerViewModel.onUIEvents(UIEventsPlayer.SeekToPrevious) },
                        onToggleFavorite = { playerViewModel.onUIEvents(UIEventsPlayer.ToggleFavorite) },
                    )
                }
                AnimatedVisibility(
                    visible = barVisible,
                    enter = slideInVertically(slide) { it } + fadeIn(fade),
                    exit = slideOutVertically(slide) { it } + fadeOut(fade),
                ) {
                    Column {
                        // The gap lives inside the animated region so it opens and closes with the bar.
                        if (showMiniPlayer) Spacer(Modifier.height(MiniPlayerGap))
                        lastNavItem?.let { NavigationBar(navController = navController, currentNavItemRoute = it.route) }
                    }
                }
            }
        }
    }
}

private val noMiniPlayerRoutes = listOf(PlayerNow::class, Splash::class, Settings::class)
