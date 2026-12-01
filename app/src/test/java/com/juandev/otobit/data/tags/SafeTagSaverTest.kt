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
    private val cache by lazy { tmp.newFolder("cache") }
    private val recovery by lazy { File(tmp.root, "recovery") }

    private class FakeOps : FileOps {
        var denied = false
        var noSession = false
        var existing: Metadata? = Metadata(hashMapOf("TITLE" to arrayOf("old")), emptyArray())
        var tagsOk = true
        var picturesOk = true
        var engineThrows: Exception? = null
        var restoreThrows = false
        val restored = mutableListOf<String>()
        var savedPictures: Array<Picture>? = null
        override fun open(uri: String): TagSession? {
            if (denied) throw SecurityException("no grant")
            if (noSession) return null
            return object : TagSession {
                override fun backupTo(file: File) = file.writeText("orig")
                override fun read(withPictures: Boolean) = existing
                override fun saveTags(tags: HashMap<String, Array<String>>): Boolean { engineThrows?.let { throw it }; return tagsOk }
                override fun savePictures(pictures: Array<Picture>): Boolean { savedPictures = pictures; return picturesOk }
                override fun close() {}
            }
        }
        override fun restore(uri: String, backup: File) {
            if (restoreThrows) throw java.io.IOException("disk gone")
            restored += backup.readText()
        }
    }

    private val ops = FakeOps()
    private val rescans = mutableListOf<String>()
    private fun saver() = SafeTagSaver(ops, cache, recovery, { rescans += it })
    private fun write(data: TagData = TagData(title = "new")) = saver().write("content://media/external/audio/media/42", "/m/a.mp3", data)
    private fun backups() = cache.listFiles()!!.filter { it.name.startsWith("tag-backup-") }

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

    @Test fun stale_cache_backups_move_to_recovery_but_fresh_ones_stay() {
        val stale = File(cache, "tag-backup-1").apply { writeText("old"); setLastModified(System.currentTimeMillis() - 20 * 60_000) }
        val fresh = File(cache, "tag-backup-2").apply { writeText("new") }
        write()
        assertFalse(stale.exists()); assertTrue(fresh.exists())
        assertEquals(listOf("old"), recovery.listFiles()!!.map { it.readText() })
    }

    @Test fun cover_mime_is_detected_from_the_magic_bytes() {
        assertEquals("image/png", coverMime(byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0)))
        assertEquals("image/jpeg", coverMime(byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte())))
        assertEquals("image/webp", coverMime("RIFF....WEBPVP8 ".toByteArray()))
        assertEquals("image/jpeg", coverMime(byteArrayOf(1, 2, 3)))
        assertEquals("image/jpeg", coverMime(ByteArray(0)))
    }
}
