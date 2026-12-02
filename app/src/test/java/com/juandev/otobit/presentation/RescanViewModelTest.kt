package com.juandev.otobit.presentation

import com.juandev.otobit.domain.model.LibraryChange
import com.juandev.otobit.presentation.screens.settings.RescanViewModel
import com.juandev.otobit.presentation.screens.settings.rescanMessage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class RescanViewModelTest {
    @Before fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())
    @After fun tearDown() = Dispatchers.resetMain()

    @Test fun says_whatItFound() {
        assertEquals("No new music. 1 song", rescanMessage(LibraryChange(1)))
        assertEquals("1 song added", rescanMessage(LibraryChange(5, added = 1)))
        assertEquals("2 songs added, 1 gone", rescanMessage(LibraryChange(5, added = 2, removed = 1)))
        assertEquals("3 songs gone", rescanMessage(LibraryChange(5, removed = 3)))
    }

    @Test fun aScan_endsWithAMessage_alsoWhenItFails() = runTest(UnconfinedTestDispatcher()) {
        val messages = mutableListOf<String>()
        for (repo in listOf(FakeSongRepository().apply { found = LibraryChange(4, added = 4) }, FakeSongRepository(refreshError = SecurityException()))) {
            val vm = RescanViewModel(repo)
            backgroundScope.launch { vm.messages.collect { messages += it } }
            vm.rescan()
            assertFalse(vm.scanning.value)
        }
        assertEquals(listOf("4 songs added", "Couldn't look for music"), messages)
    }
}
