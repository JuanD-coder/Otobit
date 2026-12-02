package com.juandev.otobit.presentation

import com.juandev.otobit.domain.model.Album
import com.juandev.otobit.presentation.screens.home.HomeViewModel
import com.juandev.otobit.presentation.screens.home.TimeOfDay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class HomeViewModelTest {
    private val dispatcher = UnconfinedTestDispatcher()
    @Before fun setUp() = Dispatchers.setMain(dispatcher)
    @After fun tearDown() = Dispatchers.resetMain()

    private val songs = FakeSongRepository()
    private val listening = FakeListeningRepository()
    private val player = FakeMusicPlayer()
    private val settings = FakeAppSettingsRepository()
    private fun vm(hour: Int = 9) = HomeViewModel(songs, listening, player, settings) { hour }

    @Test fun timeOfDay_coversTheWholeDay() {
        assertEquals(TimeOfDay.MORNING, TimeOfDay.of(5))
        assertEquals(TimeOfDay.MORNING, TimeOfDay.of(11))
        assertEquals(TimeOfDay.AFTERNOON, TimeOfDay.of(12))
        assertEquals(TimeOfDay.EVENING, TimeOfDay.of(18))
        assertEquals(TimeOfDay.NIGHT, TimeOfDay.of(22))
        assertEquals(TimeOfDay.NIGHT, TimeOfDay.of(3))
    }

    @Test fun greetingAndMixTitle_followTheHour() {
        assertEquals("Good morning", vm(8).greeting)
        songs.stored.value = listOf(song(1))
        assertEquals("Morning mix", vm(8).mixes.value.first().title)
        assertEquals("Night mix", vm(23).mixes.value.first().title)
        assertEquals("Afternoon mix", vm(14).mixes.value.first().title)
    }

    @Test fun banner_welcomesByNameAndFallsBackToTheAppInitial() {
        val vm = vm()
        assertEquals("Welcome back", vm.profile.value.welcomeTitle)
        assertEquals("O", vm.profile.value.initial)
        runBlocking { settings.setProfileName("  juan ") }
        assertEquals("Welcome back, juan", vm.profile.value.welcomeTitle)
        assertEquals("J", vm.profile.value.initial)
    }

    @Test fun monthlyTop_isTheCurrentMonthsFirstFive() {
        val month = java.time.YearMonth.of(2026, 12)
        listening.monthlyTop.value = mapOf(
            month to (1L..7L).map { com.juandev.otobit.domain.model.RankedSong(it.toInt(), song(it), 10, com.juandev.otobit.domain.model.RankMovement.New) },
        )
        val vm = HomeViewModel(songs, listening, player, settings, { month }) { 9 }
        kotlinx.coroutines.CoroutineScope(Dispatchers.Main).launch { vm.monthlyTop.collect {} }
        assertEquals(listOf(1L, 2L, 3L, 4L, 5L), vm.monthlyTop.value.map { it.song.id })
        vm.playFrom(vm.monthlyTop.value.map { it.song }, 3)
        assertEquals("playSongs([1, 2, 3, 4, 5], 3, null)", player.commands.last())
    }

    @Test fun monthlyTop_followsTheMonth_whenTheScreenComesBack() {
        var month = java.time.YearMonth.of(2026, 11)
        fun top(id: Long) = listOf(com.juandev.otobit.domain.model.RankedSong(1, song(id), 10, com.juandev.otobit.domain.model.RankMovement.New))
        listening.monthlyTop.value = mapOf(month to top(1), month.plusMonths(1) to top(2))
        val vm = HomeViewModel(songs, listening, player, settings, { month }) { 9 }
        val scope = kotlinx.coroutines.CoroutineScope(Dispatchers.Main)

        val first = scope.launch { vm.monthlyTop.collect {} }
        assertEquals(listOf(1L), vm.monthlyTop.value.map { it.song.id })
        first.cancel()
        dispatcher.scheduler.advanceTimeBy(6_000)
        month = month.plusMonths(1)
        scope.launch { vm.monthlyTop.collect {} }

        assertEquals(listOf(2L), vm.monthlyTop.value.map { it.song.id })
    }

    @Test fun exposesTheSections() {
        songs.albums.value = listOf(Album(1, "A", "x", 1, null))
        listening.recentlyPlayed.value = listOf(song(1))
        listening.recentlyAdded.value = listOf(song(2))
        listening.forgotten.value = listOf(song(3))
        val vm = vm()
        assertEquals(1, vm.albums.value.size)
        assertEquals(listOf(1L), vm.recentlyPlayed.value.map { it.id })
        assertEquals(listOf(2L), vm.recentlyAdded.value.map { it.id })
        assertEquals(listOf(3L), vm.forgotten.value.map { it.id })
    }

    @Test fun theHourMixPlaysFromTheTouchedSong_andRefreshChangesIt() {
        songs.stored.value = (1L..60L).map { song(it) }
        val vm = vm(9)
        val mix = vm.mixes.value.single()
        assertEquals("Morning mix", mix.title)
        vm.playFrom(mix.songs, mix.songs[2].id)
        assertEquals("playSongs(${mix.songs.map { it.id }}, ${mix.songs[2].id}, null)", player.commands.last())
        vm.refreshMixes()
        org.junit.Assert.assertNotEquals(mix.songs.map { it.id }, vm.mixes.value.single().songs.map { it.id })
    }

    @Test fun rediscoverIsASecondMix_onlyWhenThereIsSomethingForgotten() {
        songs.stored.value = listOf(song(1))
        listening.forgotten.value = listOf(song(7))
        val vm = vm(22)
        assertEquals(listOf("Night mix", "Rediscover"), vm.mixes.value.map { it.title })
        assertEquals(listOf(7L), vm.mixes.value[1].songs.map { it.id })
        assertEquals(emptyList<String>(), HomeViewModel(FakeSongRepository(), FakeListeningRepository(), player, settings) { 9 }.mixes.value.map { it.title })
    }

    @Test fun listeningTime_isSummarized() {
        val today = java.time.LocalDate.now()
        listening.listening.value = mapOf(today to 60_000L, today.minusDays(40) to 5L)
        val vm = vm()
        kotlinx.coroutines.CoroutineScope(Dispatchers.Main).launch { vm.listening.collect {} }
        assertEquals(60_000L, vm.listening.value.todayMs)
        assertEquals(60_005L, vm.listening.value.totalMs)
    }

    @Test fun shuffleAll_playsTheWholeLibraryShuffled() {
        songs.stored.value = listOf(song(1), song(2))
        val vm = vm()
        vm.shuffleAll()
        assertTrue(player.commands.single().startsWith("playSongs([1, 2], "))
    }
}
