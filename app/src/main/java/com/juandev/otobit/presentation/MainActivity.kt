package com.juandev.otobit.presentation

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Column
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

@Composable
fun BottomNavScreen() {
    val navController = rememberNavController()

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRouteString = navBackStackEntry?.destination?.route

    val currentNavItem = NavItemList.navItemList.find { navItem ->
        val itemRouteString = navItem.route.toString()
        itemRouteString == currentRouteString || navItem.route::class.qualifiedName == currentRouteString
    }

    // Activity-scoped: the mini player follows playback on every library screen.
    val playerViewModel: PlayerViewModel = hiltViewModel()
    val playerState by playerViewModel.uiStatePlayer.collectAsStateWithLifecycle()

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        bottomBar = {
            Column {
                    // The mini player follows every library screen, detail lists included.
                    val showMiniPlayer = noMiniPlayerRoutes.none { currentRouteString?.startsWith(it) == true }
                    if (showMiniPlayer && playerState.currentSelectedSong.id != EMPTY_SONG_DATA.id) {
                        MiniPlayer(
                            song = playerState.currentSelectedSong,
                            isPlaying = playerState.isPlaying,
                            isFavorite = playerState.isFavorite,
                            progress = playerState.progress,
                            onOpen = { navController.navigate(PlayerNow) },
                            onPlayPause = { playerViewModel.onUIEvents(UIEventsPlayer.PlayPause) },
                            onNext = { playerViewModel.onUIEvents(UIEventsPlayer.SeekToNext) },
                            onPrevious = { playerViewModel.onUIEvents(UIEventsPlayer.SeekToPrevious) },
                            onToggleFavorite = { playerViewModel.onUIEvents(UIEventsPlayer.ToggleFavorite) },
                            // Without a NavigationBar below it, keep clear of the system navigation bar.
                            modifier = if (currentNavItem == null) Modifier.navigationBarsPadding() else Modifier,
                        )
                    }
                    currentNavItem?.let { activeNavItem ->
                        NavigationBar(
                            navController = navController,
                            currentNavItemRoute = activeNavItem.route
                        )
                    }
            }
        }
    ) { innerPadding ->
        NavigationWrapper(
            navController = navController,
            modifier = Modifier.padding(innerPadding)
        )
    }
}

private val noMiniPlayerRoutes = listOf(PlayerNow::class, Splash::class, Settings::class).mapNotNull { it.qualifiedName }
