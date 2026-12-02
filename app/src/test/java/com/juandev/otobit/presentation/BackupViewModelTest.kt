package com.juandev.otobit.presentation

import com.juandev.otobit.domain.repository.BackupException
import com.juandev.otobit.domain.repository.BackupInfo
import com.juandev.otobit.domain.repository.BackupRepository
import com.juandev.otobit.presentation.screens.settings.BackupViewModel
import com.juandev.otobit.presentation.screens.settings.backupFileName
import java.io.IOException
import java.util.TimeZone
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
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
class BackupViewModelTest {
    @Before fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())
    @After fun tearDown() = Dispatchers.resetMain()

    private val info = BackupInfo(createdAt = 0, playlists = 2, favorites = 3, edited = 4, plays = 5)
    private val calls = mutableListOf<String>()
    private var failure: Exception? = null
    private var missing = 0
    private val messages = mutableListOf<String>()
    private val vm by lazy {
        BackupViewModel(object : BackupRepository {
            override suspend fun create(uri: String) { failure?.let { throw it }; calls += "create $uri" }
            override suspend fun inspect(uri: String): BackupInfo { failure?.let { throw it }; return info }
            override suspend fun restore(uri: String): Int { failure?.let { throw it }; calls += "restore $uri"; return missing }
        }).also { vm -> CoroutineScope(Dispatchers.Main).launch { vm.messages.collect { messages += it } } }
    }

    @Test fun create_saysItIsSaved_orThatItIsNot() = runTest {
        vm.create("a")
        failure = IOException("full")
        vm.create("b")
        assertEquals(listOf("create a"), calls)
        assertEquals(listOf("Backup saved", "Couldn't save the backup"), messages)
        assertNull(vm.working.value)
    }

    @Test fun restore_changesNothingUntilItIsConfirmed() = runTest {
        vm.inspect("a")
        assertEquals(info, vm.pending.value)
        assertEquals(emptyList<String>(), calls)
        vm.cancel()
        vm.confirm()
        assertEquals(emptyList<String>(), calls)
        vm.inspect("a")
        vm.confirm()
        assertEquals(listOf("restore a"), calls)
        assertNull(vm.pending.value)
    }

    @Test fun restore_countsTheSongsThatAreNotHere() = runTest {
        for (n in listOf(0, 1, 3)) { missing = n; vm.inspect("a"); vm.confirm() }
        assertEquals(listOf("Backup restored", "Backup restored. 1 song isn't in your library", "Backup restored. 3 songs aren't in your library"), messages)
    }

    @Test fun aFileThatIsNotABackup_saysWhy() = runTest {
        failure = BackupException("This file isn't a backup")
        vm.inspect("a")
        failure = IOException("gone")
        vm.inspect("a")
        assertNull(vm.pending.value)
        assertEquals(listOf("This file isn't a backup", "Couldn't read the backup"), messages)
    }

    @Test fun theFileIsNamedByItsDay() = assertEquals("otobit-2026-12-02.zip", backupFileName(1_796_212_800_000, TimeZone.getTimeZone("UTC")))
}
