package com.juandev.otobit.presentation

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import com.juandev.otobit.core.theme.ArtworkSeedSource
import com.juandev.otobit.domain.player.PlaybackState
import com.juandev.otobit.domain.player.QueueItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AppThemeViewModelTest {
    private val red = Color(0xFFE53935)
    private val green = Color(0xFF43A047)
    private val settings = FakeAppSettingsRepository()
    private val player = FakeMusicPlayer()
    private val seeds = ArtworkSeedSource { uri -> mapOf("red" to red, "green" to green)[uri] }

    @Before fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())
    @After fun tearDown() = Dispatchers.resetMain()

    private fun play(art: String?) {
        player.state.value = PlaybackState(
            queue = listOf(QueueItem(0, 1L, "t", "a", art)), currentIndex = 0,
        )
    }

    @Test
    fun persistedSeed_isUsedBeforeAnythingPlays() {
        settings.lastSeed.value = green.toArgb()
        assertEquals(green.toArgb(), AppThemeViewModel(settings, player, seeds).seedColor.value?.toArgb())
    }

    @Test
    fun noSeedAtAll_isNull() {
        assertNull(AppThemeViewModel(settings, player, seeds).seedColor.value)
    }

    @Test
    fun newSeed_isUsedAndPersisted_andArtworklessSongKeepsIt() {
        val vm = AppThemeViewModel(settings, player, seeds)
        play("red")
        assertEquals(red.toArgb(), vm.seedColor.value?.toArgb())
        assertEquals(red.toArgb(), settings.lastSeed.value)
        play(null)
        assertEquals(red.toArgb(), vm.seedColor.value?.toArgb())
        play("green")
        assertEquals(green.toArgb(), settings.lastSeed.value)
    }
}
