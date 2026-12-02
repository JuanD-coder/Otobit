package com.juandev.otobit.data.repository

import com.juandev.otobit.domain.model.Artist
import com.juandev.otobit.domain.model.ArtistProfile
import com.juandev.otobit.domain.repository.ArtistProfileRepository
import com.juandev.otobit.presentation.FakeSongRepository
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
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
    private val online = MutableStateFlow(true)
    private val asked = mutableListOf<String>()
    private var gate = CompletableDeferred(Unit)
    private var fresh = setOf("c")
    private val profiles = object : ArtistProfileRepository {
        override fun observe(artistName: String): Flow<ArtistProfile?> = flowOf(null)
        override suspend fun refreshIfStale(artistName: String) {
            asked += artistName
            gate.await()
            if (artistName == "b") error("disk full")
        }
        override suspend fun stale(names: List<String>) = names.filter { it !in fresh }
    }
    private fun TestScope.queue() = ArtistPhotoQueue(songs, profiles, online, backgroundScope)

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
        online.value = false
        val queue = queue()
        queue.start(); advanceTime()
        assertTrue(asked.isEmpty())
        online.value = true
        advanceTime()
        assertEquals(5, asked.size)
    }

    private fun TestScope.advanceTime() { testScheduler.advanceTimeBy(60_000); runCurrent() }
}
