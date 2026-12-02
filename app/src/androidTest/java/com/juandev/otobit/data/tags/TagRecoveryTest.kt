package com.juandev.otobit.data.tags

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.provider.MediaStore
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/** The interrupted-save recovery against real MediaStore files (owned by the app, so no grant is needed). */
@RunWith(AndroidJUnit4::class)
class TagRecoveryTest {

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val work = File(context.noBackupFilesDir, "tag-work")
    private val recovery = File(context.filesDir, "tag-recovery")
    private lateinit var uri: Uri

    @Before
    fun setUp() {
        work.deleteRecursively(); recovery.deleteRecursively()
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, "recovery-${System.nanoTime()}.mp3")
            put(MediaStore.MediaColumns.MIME_TYPE, "audio/mpeg")
        }
        uri = context.contentResolver.insert(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, values)!!
        context.contentResolver.openOutputStream(uri, "rwt")!!.use { it.write("half written and much longer".toByteArray()) }
    }

    @After
    fun tearDown() {
        runCatching { context.contentResolver.delete(uri, null, null) } // refused when the test already deleted it
        work.deleteRecursively(); recovery.deleteRecursively()
    }

    private fun leaveInterrupted(): File {
        work.mkdirs()
        val backup = File(work, "tag-backup-x").apply { writeText("original") }
        return File(backup.path + ".target").apply { writeText("$uri\n${path()}") }
    }

    private fun path() = context.contentResolver.query(uri, arrayOf(MediaStore.MediaColumns.DATA), null, null, null)!!
        .use { it.moveToFirst(); it.getString(0) }

    private fun content() = context.contentResolver.openInputStream(uri)!!.use { it.readBytes() }
    private fun recover() = runBlocking { TaglibTagWriter(context).recoverInterrupted() }

    @Test
    fun theOriginalIsPutBack() {
        leaveInterrupted()
        recover()
        assertArrayEquals("original".toByteArray(), content())
        assertEquals(0, work.list()!!.size)
    }

    @Test
    fun aFileChangedLater_isLeftAlone() {
        leaveInterrupted().setLastModified(System.currentTimeMillis() - 60 * 60_000)
        recover()
        assertArrayEquals("half written and much longer".toByteArray(), content())
        assertEquals(listOf("original"), recovery.listFiles()!!.map { it.readText() })
    }

    @Test
    fun anotherFileUnderTheSameId_isLeftAlone() {
        leaveInterrupted().writeText("$uri\n/storage/emulated/0/Music/other.mp3")
        recover()
        assertArrayEquals("half written and much longer".toByteArray(), content())
        assertEquals(listOf("original"), recovery.listFiles()!!.map { it.readText() })
    }

    @Test
    fun aDeletedSong_keepsItsBackupWaiting() {
        leaveInterrupted()
        context.contentResolver.delete(uri, null, null)
        recover()
        assertEquals("original", File(work, "tag-backup-x").readText())
    }
}
