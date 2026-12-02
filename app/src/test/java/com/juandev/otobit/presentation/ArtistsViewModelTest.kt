package com.juandev.otobit.presentation

import com.juandev.otobit.domain.model.Artist
import com.juandev.otobit.domain.model.ArtistProfile
import com.juandev.otobit.domain.model.LibraryLayout
import com.juandev.otobit.domain.model.LibrarySection
import com.juandev.otobit.domain.repository.ArtistImageSource
import com.juandev.otobit.domain.repository.ArtistProfileRepository
import com.juandev.otobit.presentation.screens.artists.ArtistsViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

private class FakeImages : ArtistImageSource {
    val images = MutableStateFlow(emptyMap<String, String>())
    override fun observeImage(artistName: String): Flow<String?> = flowOf(null)
    override fun observeImages(): Flow<Map<String, String>> = images
}

private class FakeProfiles : ArtistProfileRepository {
    val refreshed = mutableListOf<String>()
    override fun observe(artistName: String): Flow<ArtistProfile?> = flowOf(null)
    override suspend fun refreshIfStale(artistName: String) { refreshed += artistName }
}

@OptIn(ExperimentalCoroutinesApi::class)
class ArtistsViewModelTest {
    private val dispatcher = StandardTestDispatcher()

    @Before fun setUp() = Dispatchers.setMain(dispatcher)
    @After fun tearDown() = Dispatchers.resetMain()

    private class Rig {
        val songs = FakeSongRepository()
        val images = FakeImages()
        val profiles = FakeProfiles()
        val settings = FakeAppSettingsRepository()
        fun vm() = ArtistsViewModel(songs, images, profiles, settings)
    }

    private fun TestScope.collect(vm: ArtistsViewModel) {
        backgroundScope.launch { vm.artists.collect {} }
    }

    @Test
    fun storedPhoto_winsOverTheSongCover_matchedByArtistKey() = runTest(dispatcher) {
        val rig = Rig()
        rig.songs.artists.value = listOf(Artist("Lamp", 2, "cover1"), Artist("Other", 1, "cover2"))
        rig.images.images.value = mapOf("lamp" to "/files/artists/lamp.jpg")
        val vm = rig.vm()
        collect(vm)
        runCurrent()

        assertEquals(listOf("/files/artists/lamp.jpg", "cover2"), vm.artists.value.map { it.picture })
    }

    @Test
    fun layout_isReadFromAndPersistedToTheArtistsSection() = runTest(dispatcher) {
        val rig = Rig()
        val vm = rig.vm()
        vm.setLayout(LibraryLayout(list = true, columns = 4))
        runCurrent()

        assertEquals(LibraryLayout(true, 4), rig.settings.layouts.value[LibrarySection.ARTISTS])
    }

    @Test
    fun missingPhotos_areRequestedOnce_inOrder_andNeverForArtistsThatHaveOne_andAreBounded() = runTest(dispatcher) {
        val rig = Rig()
        rig.images.images.value = mapOf("have" to "/p.jpg")
        val vm = rig.vm()
        collect(vm)
        runCurrent()

        vm.onVisible(listOf("Have", "A", "B"))
        vm.onVisible(listOf("B", "C"))
        advanceUntilIdle()
        assertEquals(listOf("A", "B", "C"), rig.profiles.refreshed)

        vm.onVisible((1..200).map { "n$it" })
        advanceUntilIdle()
        assertEquals(ArtistsViewModel.MAX_FETCHES, rig.profiles.refreshed.size)
    }
}
