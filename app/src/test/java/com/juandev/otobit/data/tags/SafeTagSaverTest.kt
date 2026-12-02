package com.juandev.otobit.data.tags

import com.juandev.otobit.domain.repository.TagData
import com.juandev.otobit.domain.repository.TagWriteResult
import com.kyant.taglib.Metadata
import com.kyant.taglib.Picture
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.assertFalse
import org.junit.Assert.assertArrayEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class SafeTagSaverTest {
    @get:Rule val tmp = TemporaryFolder()
    private val work by lazy { File(tmp.root, "work") }
    private val recovery by lazy { File(tmp.root, "recovery") }

    private class FakeOps : FileOps {
        var denied = false
        var noSession = false
        var existing: Metadata? = Metadata(hashMapOf("TITLE" to arrayOf("old")), emptyArray())
        var tagsOk = true
        var picturesOk = true
        var engineThrows: Throwable? = null
        var backupThrows: Throwable? = null
        var restoreThrows = false
        var restoreDenied = false
        var gone = false
        var modifiedAt = 0L
        var duringSave: () -> Unit = {}
        var duringRestore: () -> Unit = {}
        val events = mutableListOf<String>()
        val restored = mutableListOf<String>()
        var savedPictures: Array<Picture>? = null
        override fun open(uri: String): TagSession? {
            events += "open"
            if (denied) throw SecurityException("no grant")
            if (noSession) return null
            return object : TagSession {
                override fun backupTo(file: File) { file.writeText("orig"); backupThrows?.let { throw it } }
                override fun read(withPictures: Boolean) = existing
                override fun saveTags(tags: HashMap<String, Array<String>>): Boolean { duringSave(); engineThrows?.let { throw it }; return tagsOk }
                override fun savePictures(pictures: Array<Picture>): Boolean { savedPictures = pictures; return picturesOk }
                override fun close() {}
            }
        }
        override fun restore(uri: String, backup: File) {
            if (restoreDenied) throw SecurityException("no grant")
            duringRestore()
            if (restoreThrows) throw java.io.IOException("disk gone")
            events += "restore"
            restored += backup.readText()
        }
        var path = "/m/a.mp3"
        override fun stat(uri: String): FileStat { if (gone) throw java.io.FileNotFoundException(uri); return FileStat(path, modifiedAt) }
    }

    private val ops = FakeOps()
    private val rescans = mutableListOf<String>()
    private fun saver() = SafeTagSaver(ops, work, recovery, { rescans += it })
    private fun write(data: TagData = TagData(title = "new")) = saver().write("content://media/external/audio/media/42", "/m/a.mp3", data)
    private fun backups() = work.listFiles().orEmpty().toList()

    @Test fun success_deletes_the_backup_and_rescans() {
        assertEquals(TagWriteResult.Ok, write())
        assertEquals(emptyList<File>(), backups()); assertEquals(listOf("/m/a.mp3"), rescans)
        assertTrue(ops.restored.isEmpty())
    }

    @Test fun save_returning_false_restores_the_original() {
        ops.tagsOk = false
        assertEquals(TagWriteResult.Failed("This file format can't be edited"), write())
        assertEquals(listOf("orig"), ops.restored); assertEquals(emptyList<File>(), backups()); assertTrue(rescans.isEmpty())
    }

    @Test fun unreadable_file_is_a_format_failure() {
        ops.existing = null
        assertEquals(TagWriteResult.Failed("This file format can't be edited"), write())
    }

    @Test fun exception_restores_the_original() {
        ops.engineThrows = IllegalStateException("boom")
        assertEquals(TagWriteResult.Failed("boom"), write())
        assertEquals(listOf("orig"), ops.restored); assertEquals(emptyList<File>(), backups())
    }

    @Test fun failed_restore_keeps_the_backup_in_the_recovery_folder() {
        ops.tagsOk = false; ops.restoreThrows = true
        val r = write()
        assertTrue(r is TagWriteResult.Failed && "recovery" in r.reason)
        assertEquals(emptyList<File>(), backups())
        val kept = recovery.listFiles()!!.single()
        assertTrue(kept.name.startsWith("42-") && kept.name.endsWith(".mp3"))
        assertEquals("orig", kept.readText())
    }

    @Test fun no_grant_is_no_access_and_touches_nothing() {
        ops.denied = true
        assertEquals(TagWriteResult.NoAccess, write())
        assertEquals(emptyList<File>(), backups()); assertFalse(recovery.exists())
    }

    @Test fun cover_replaces_only_the_front_picture() {
        val back = Picture(byteArrayOf(1), "", "Back Cover", "image/png")
        ops.existing = Metadata(hashMapOf(), arrayOf(Picture(byteArrayOf(9), "", "Front Cover", "image/png"), back))
        val img = tmp.newFile("c.png").apply { writeBytes(byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 1)) }
        assertEquals(TagWriteResult.Ok, write(TagData(coverPath = img.path)))
        val saved = ops.savedPictures!!
        assertEquals(2, saved.size)
        assertTrue(saved.any { it == back })
        val front = saved.single { it.pictureType == "Front Cover" }
        assertEquals("image/png", front.mimeType); assertEquals(9, front.data.size)
    }

    @Test fun failed_cover_save_says_so_and_restores() {
        ops.picturesOk = false
        val img = tmp.newFile("c.jpg").apply { writeBytes(byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0)) }
        assertEquals(TagWriteResult.Failed("Couldn't save the cover"), write(TagData(coverPath = img.path)))
        assertEquals(listOf("orig"), ops.restored)
    }

    /** The process dies inside the tag library: nothing after it runs, not even the restore. */
    private class ProcessDeath : Error()

    private fun dieWhileSaving() {
        ops.engineThrows = ProcessDeath()
        assertTrue(runCatching { write() }.exceptionOrNull() is ProcessDeath)
        ops.engineThrows = null
        ops.modifiedAt = System.currentTimeMillis()
        assertTrue(ops.restored.isEmpty())
    }

    @Test fun a_save_cut_by_a_process_death_is_undone_on_the_next_start() {
        dieWhileSaving()
        saver().recoverInterrupted()
        assertEquals(listOf("orig"), ops.restored); assertEquals(listOf("/m/a.mp3"), rescans)
        assertEquals(emptyList<File>(), backups()); assertFalse(recovery.exists())
        saver().recoverInterrupted()
        assertEquals(1, ops.restored.size)
    }

    @Test fun a_cut_save_is_undone_before_the_next_write() {
        dieWhileSaving(); ops.events.clear()
        assertEquals(TagWriteResult.Ok, write())
        assertEquals(listOf("restore", "open"), ops.events)
        assertEquals(emptyList<File>(), backups())
    }

    @Test fun a_death_while_copying_the_backup_restores_nothing() {
        ops.backupThrows = ProcessDeath()
        runCatching { write() }
        saver().recoverInterrupted()
        assertTrue(ops.restored.isEmpty()); assertEquals(emptyList<File>(), backups()); assertFalse(recovery.exists())
    }

    @Test fun without_a_grant_the_backup_waits_for_one() {
        dieWhileSaving(); ops.restoreDenied = true
        saver().recoverInterrupted()
        assertTrue(ops.restored.isEmpty()); assertTrue(backups().isNotEmpty())
        ops.restoreDenied = false
        saver().recoverInterrupted()
        assertEquals(listOf("orig"), ops.restored); assertEquals(emptyList<File>(), backups())
    }

    @Test fun a_refused_restore_still_protects_a_later_edit_by_another_app() {
        dieWhileSaving()
        val marker = work.listFiles()!!.single { it.name.endsWith(".target") }
        val died = System.currentTimeMillis() - 60 * 60_000L
        marker.setLastModified(died); ops.modifiedAt = died
        ops.restoreDenied = true
        saver().recoverInterrupted()
        ops.restoreDenied = false; ops.modifiedAt = System.currentTimeMillis() // edited since, minutes after the refusal
        saver().recoverInterrupted()
        assertTrue(ops.restored.isEmpty())
        assertEquals(listOf("orig"), recovery.listFiles()!!.map { it.readText() })
    }

    @Test fun a_restore_that_broke_halfway_is_not_taken_for_a_later_edit() {
        dieWhileSaving()
        val marker = work.listFiles()!!.single { it.name.endsWith(".target") }
        val died = System.currentTimeMillis() - 60 * 60_000L
        marker.setLastModified(died); ops.modifiedAt = died
        ops.restoreThrows = true; ops.duringRestore = { ops.modifiedAt = System.currentTimeMillis() }
        saver().recoverInterrupted()
        ops.restoreThrows = false
        saver().recoverInterrupted()
        assertEquals(listOf("orig"), ops.restored); assertFalse(recovery.exists())
    }

    @Test fun a_failed_restore_is_tried_again_later() {
        dieWhileSaving(); ops.restoreThrows = true
        saver().recoverInterrupted()
        assertTrue(backups().isNotEmpty())
        ops.restoreThrows = false
        saver().recoverInterrupted()
        assertEquals(listOf("orig"), ops.restored)
    }

    @Test fun a_file_changed_later_is_not_overwritten_and_its_backup_is_kept() {
        dieWhileSaving(); ops.modifiedAt = System.currentTimeMillis() + 11 * 60_000
        saver().recoverInterrupted()
        assertTrue(ops.restored.isEmpty()); assertEquals(emptyList<File>(), backups())
        assertEquals(listOf("orig"), recovery.listFiles()!!.map { it.readText() })
        assertTrue(recovery.listFiles()!!.single().name.let { it.startsWith("42-") && it.endsWith(".mp3") })
    }

    @Test fun a_song_that_can_not_be_found_waits_until_it_comes_back() {
        dieWhileSaving(); ops.gone = true // deleted, or its SD card is out
        saver().recoverInterrupted()
        assertTrue(ops.restored.isEmpty()); assertTrue(backups().isNotEmpty())
        ops.gone = false
        saver().recoverInterrupted()
        assertEquals(listOf("orig"), ops.restored); assertEquals(emptyList<File>(), backups())
    }

    @Test fun an_id_that_now_belongs_to_another_file_is_never_overwritten() {
        dieWhileSaving(); ops.path = "/m/another.mp3"
        saver().recoverInterrupted()
        assertTrue(ops.restored.isEmpty()); assertEquals(emptyList<File>(), backups())
        assertEquals(listOf("orig"), recovery.listFiles()!!.map { it.readText() })
    }

    @Test fun a_file_waiting_to_be_restored_is_not_written() {
        dieWhileSaving(); ops.restoreThrows = true
        var saves = 0
        ops.duringSave = { saves++ }
        assertTrue(write() is TagWriteResult.Failed)
        assertEquals(0, saves)
        assertEquals(TagWriteResult.Ok, saver().write("content://media/external/audio/media/7", "/m/b.mp3", TagData(title = "new")))
    }

    @Test fun without_a_grant_a_waiting_file_still_asks_for_one() {
        dieWhileSaving(); ops.restoreDenied = true; ops.denied = true
        assertEquals(TagWriteResult.NoAccess, write())
    }

    @Test fun other_saves_and_the_recovery_wait_for_a_running_save() {
        ops.modifiedAt = System.currentTimeMillis()
        var others = emptyList<Thread>()
        ops.duringSave = {
            ops.duringSave = {}
            others = listOf(Thread { saver().recoverInterrupted() }, Thread { write() }).onEach { it.start() }
            others.forEach { it.join(200) }
            ops.events += "saved"
        }
        assertEquals(TagWriteResult.Ok, write())
        others.forEach { it.join() }
        assertEquals(listOf("open", "saved", "open"), ops.events)
        assertTrue(ops.restored.isEmpty()); assertEquals(emptyList<File>(), backups())
    }

    @Test fun cover_mime_is_detected_from_the_magic_bytes() {
        assertEquals("image/png", coverMime(byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0)))
        assertEquals("image/jpeg", coverMime(byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte())))
        assertEquals("image/webp", coverMime("RIFF....WEBPVP8 ".toByteArray()))
        assertEquals("image/jpeg", coverMime(byteArrayOf(1, 2, 3)))
        assertEquals("image/jpeg", coverMime(ByteArray(0)))
    }
}
