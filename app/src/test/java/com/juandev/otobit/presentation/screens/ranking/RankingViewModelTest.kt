package com.juandev.otobit.presentation.screens.ranking

import androidx.lifecycle.SavedStateHandle
import com.juandev.otobit.domain.model.RankMovement
import com.juandev.otobit.domain.model.RankedSong
import com.juandev.otobit.presentation.FakeListeningRepository
import com.juandev.otobit.presentation.FakeMusicPlayer
import com.juandev.otobit.presentation.song
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.YearMonth

@OptIn(ExperimentalCoroutinesApi::class)
class RankingViewModelTest {
    @Before fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())
    @After fun tearDown() = Dispatchers.resetMain()

    private val dec = YearMonth.of(2026, 12)
    private val listening = FakeListeningRepository()
    private val player = FakeMusicPlayer()
    private val saved = SavedStateHandle()
    private fun vm() = RankingViewModel(listening, player, saved) { dec }
    private fun ranked(vararg ids: Long) = ids.mapIndexed { i, id -> RankedSong(i + 1, song(id), 10 - i, RankMovement.New) }

    @Test fun switchingMonths_loadsThatMonth_andNeverGoesPastTheCurrentOne() {
        listening.monthlyTop.value = mapOf(dec to ranked(1, 2), dec.minusMonths(1) to ranked(9))
        val vm = vm()
        assertEquals(dec, vm.month.value)
        assertFalse(vm.canGoNext.value)
        vm.nextMonth()
        assertEquals(dec, vm.month.value)
        assertEquals(listOf(1L, 2L), vm.entries.value.map { it.song.id })

        vm.previousMonth()
        assertEquals(dec.minusMonths(1), vm.month.value)
        assertTrue(vm.canGoNext.value)
        assertEquals(listOf(9L), vm.entries.value.map { it.song.id })

        vm.nextMonth()
        assertEquals(dec, vm.month.value)
    }

    @Test fun theSelectedMonth_survivesARecreation() {
        listening.monthlyTop.value = mapOf(dec.minusMonths(2) to ranked(7))
        vm().apply { previousMonth(); previousMonth() }

        val restored = RankingViewModel(listening, player, SavedStateHandle(saved.keys().associateWith { saved.get<Any>(it) })) { dec }

        assertEquals(dec.minusMonths(2), restored.month.value)
        assertEquals(listOf(7L), restored.entries.value.map { it.song.id })
        assertTrue(restored.canGoNext.value)
    }

    @Test fun playFromAndShuffle_useTheRankingOrder() {
        listening.monthlyTop.value = mapOf(dec to ranked(1, 2, 3))
        val vm = vm()
        vm.playFrom(2)
        vm.shuffle()
        assertEquals("playSongs([1, 2, 3], 2, null)", player.commands[0])
        assertTrue(player.commands[1].startsWith("playSongs([1, 2, 3], ") && player.commands[1].endsWith(", true)"))
    }

    @Test fun emptyMonth_hasNoEntries_andPlayDoesNothing() {
        val vm = vm()
        assertTrue(vm.entries.value.isEmpty())
        vm.shuffle()
        assertTrue(player.commands.isEmpty())
    }
}
