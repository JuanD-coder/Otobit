package com.juandev.otobit.data.repository

import com.juandev.otobit.domain.model.Artist
import com.juandev.otobit.domain.model.ArtistProfile
import com.juandev.otobit.domain.repository.ArtistProfileRepository
import com.juandev.otobit.presentation.FakeSongRepository
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ArtistPhotoQueueTest {
    private val songs = FakeSongRepository().apply { artists.value = ('a'..'f').map { Artist("$it", 1, null) } }
    private val online = MutableStateFlow(Net.FREE)
    private val asked = mutableListOf<String>()
    private var gate = CompletableDeferred(Unit)
    private var fresh = setOf("c")
    private val profiles = object : ArtistProfileRepository {
        override fun observe(artistName: String): Flow<ArtistProfile?> = flowOf(null)
        override suspend fun refreshIfStale(artistName: String): Boolean {
            asked += artistName
            gate.await()
            if (artistName == "b") error("disk full")
            return reachable
        }
        override suspend fun stale(names: List<String>): List<String> {
            if (brokenReads > 0) { brokenReads--; error("database locked") }
            return names.filter { it !in fresh }
        }
    }
    private var reachable = true
    private var brokenReads = 0
    private val reported = mutableListOf<String?>()
    private fun TestScope.queue(net: Flow<Net> = online) =
        ArtistPhotoQueue(songs, profiles, net, backgroundScope, { testScheduler.currentTime }) { reported += it.message }

    @Test fun everyArtistIsLookedUpOnce_someAtATime_andAFailureStopsNobody() = runTest {
        gate = CompletableDeferred()
        val queue = queue()
        queue.start(); queue.start()
        runCurrent()
        assertEquals(listOf("a", "b", "d"), asked)
        assertTrue(queue.progress.value.running)
        gate.complete(Unit)
        advanceTime()
        assertEquals(listOf("a", "b", "d", "e", "f"), asked)
        assertEquals(PhotoProgress(5, 5), queue.progress.value)
        assertFalse(queue.progress.value.running)
        songs.artists.value += Artist("g", 1, null)
        advanceTime()
        assertEquals("g", asked.last())
        assertEquals(6, asked.size)
    }

    @Test fun theOnesOnScreenGoFirst() = runTest {
        gate = CompletableDeferred()
        val queue = queue()
        queue.start(); runCurrent()
        queue.prioritize(listOf("f", "zzz"))
        gate.complete(Unit)
        advanceTime()
        assertEquals(listOf("f", "e"), asked.drop(3))
    }

    @Test fun twoSpellingsOfOneArtistOnScreen_areOneInTheQueue() = runTest {
        gate = CompletableDeferred()
        val queue = queue()
        queue.start(); runCurrent()
        queue.prioritize(listOf("f", "F", "f"))
        gate.complete(Unit)
        advanceTime()
        assertEquals(listOf("f", "e"), asked.drop(3))
    }

    @Test fun offlineNothingIsAsked() = runTest {
        online.value = Net.NONE
        val queue = queue()
        queue.start(); advanceTime()
        assertTrue(asked.isEmpty())
        online.value = Net.FREE
        advanceTime()
        assertEquals(5, asked.size)
    }

    @Test fun onMobileDataOnlyTheArtistsOnScreenAreAsked_theRestWaitForWifi() = runTest {
        online.value = Net.METERED
        val queue = queue()
        queue.start(); advanceTime()
        assertTrue(asked.isEmpty())
        assertTrue(queue.progress.value.paused)
        queue.prioritize(listOf("e")); advanceTime()
        assertEquals(listOf("e"), asked)
        assertTrue(queue.progress.value.paused)
        online.value = Net.FREE; advanceTime()
        assertEquals(5, asked.size)
        assertEquals(PhotoProgress(5, 5), queue.progress.value)
    }

    @Test fun servicesThatDoNotAnswerAreAskedMoreAndMoreSlowly() = runTest {
        songs.artists.value = (1..60).map { Artist("artist $it", 1, null) }
        reachable = false
        val queue = queue()
        queue.start(); advanceTime()
        assertTrue("${asked.size}", asked.size in 4..25)
        reachable = true
        repeat(10) { advanceTime() }
        assertEquals(60, asked.size)
    }

    @Test fun anArtistOnScreenIsCheckedAgainLater_notOnEveryLook() = runTest {
        val queue = queue()
        queue.start(); advanceTime()
        assertEquals(5, asked.size)
        fresh = setOf("a", "b", "c", "d", "e")
        queue.prioritize(listOf("a", "f")); advanceTime()
        assertEquals(5, asked.size)
        testScheduler.advanceTimeBy(2 * 60 * 60 * 1000)
        queue.prioritize(listOf("a", "f")); advanceTime()
        assertEquals(6, asked.size)
        assertEquals("f", asked.last())
    }

    @Test fun aDatabaseErrorIsReported_andTriedAgain() = runTest {
        brokenReads = 1
        val queue = queue()
        queue.start(); advanceTime(); advanceTime()
        assertEquals(5, asked.size)
        assertEquals(listOf("database locked", "disk full"), reported)
    }

    @Test fun aNetworkThatCanNotBeWatched_onlyServesTheScreen() = runTest {
        val queue = queue(flow { error("too many callbacks") })
        queue.start(); advanceTime()
        assertTrue(asked.isEmpty())
        queue.prioritize(listOf("f")); advanceTime()
        assertEquals(listOf("f"), asked)
    }

    private fun TestScope.advanceTime() { testScheduler.advanceTimeBy(60_000); runCurrent() }
}
