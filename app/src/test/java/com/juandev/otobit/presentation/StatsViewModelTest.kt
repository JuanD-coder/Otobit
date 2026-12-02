package com.juandev.otobit.presentation

import androidx.lifecycle.SavedStateHandle
import com.juandev.otobit.domain.model.Listened
import com.juandev.otobit.domain.model.ListeningLog
import com.juandev.otobit.domain.model.StatsRange
import com.juandev.otobit.domain.repository.ArtistImageSource
import com.juandev.otobit.presentation.screens.stats.StatsViewModel
import java.time.LocalDate
import java.time.ZoneOffset
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class StatsViewModelTest {
    @Before fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())
    @After fun tearDown() = Dispatchers.resetMain()

    private val today = LocalDate.of(2026, 12, 2)
    private val songs = FakeSongRepository().apply { stored.value = listOf(song(1), song(2)) }
    private val listening = FakeListeningRepository().apply {
        log.value = ListeningLog(listOf(Listened(today, 2, 90_000), Listened(today, 1, 60_000)))
        this.listening.value = mapOf(today to 150_000L)
    }
    private val player = FakeMusicPlayer()
    private val saved = SavedStateHandle()
    private fun vm() = StatsViewModel(listening, songs, object : ArtistImageSource {
        override fun observeImage(artistName: String): Flow<String?> = flowOf(null)
        override fun observeImages(): Flow<Map<String, String>> = flowOf(mapOf("artist" to "photo"))
    }, player, saved, { today }, { ZoneOffset.UTC }, UnconfinedTestDispatcher())

    @Test fun shows_theChosenRange_andRemembersIt() = runTest(UnconfinedTestDispatcher()) {
        val vm = vm()
        backgroundScope.launch { vm.stats.collect {} }
        assertEquals(150_000L, vm.stats.value!!.totalMs)
        vm.show(StatsRange.ALL)
        assertEquals(listOf(today.minusDays(6), null), listening.logsAsked)
        assertEquals(StatsRange.ALL, vm().range.value)
    }

    @Test fun anArtistHasItsPhoto_andATopSongPlaysTheTop() = runTest(UnconfinedTestDispatcher()) {
        val vm = vm()
        assertNull(vm.stats.value) // not read yet is not "nothing heard"
        backgroundScope.launch { vm.stats.collect {} }
        assertEquals("photo", vm.stats.value!!.topArtists.single().artworkUri)
        vm.play(1)
        assertEquals(listOf("playSongs([2, 1], 1, null)"), player.commands)
    }
}
