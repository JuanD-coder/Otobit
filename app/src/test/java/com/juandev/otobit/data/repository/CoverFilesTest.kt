package com.juandev.otobit.data.repository

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class CoverFilesTest {
    @get:Rule val tmp = TemporaryFolder()

    @Test
    fun name_isVersionedPerSong() {
        assertEquals("7-1000.jpg", coverFileName(7, 1000))
        assertTrue(coverFileName(7, 1000) != coverFileName(7, 1001))
    }

    @Test
    fun deleteCovers_removesOldVersionsAndLegacy_keepsTheNewOneAndOtherSongs() {
        val dir = tmp.newFolder()
        val files = listOf("7.jpg", "7-1000.jpg", "7-2000.jpg", "17-1000.jpg", "70.jpg").associateWith { java.io.File(dir, it).apply { writeText("x") } }

        deleteCovers(dir, 7, keep = files.getValue("7-2000.jpg"))

        assertFalse(files.getValue("7.jpg").exists())
        assertFalse(files.getValue("7-1000.jpg").exists())
        assertTrue(files.getValue("7-2000.jpg").exists())
        assertTrue(files.getValue("17-1000.jpg").exists())
        assertTrue(files.getValue("70.jpg").exists())
    }

    @Test
    fun deleteCovers_withoutKeep_removesEverythingOfTheSong() {
        val dir = tmp.newFolder()
        val a = java.io.File(dir, "7-1.jpg").apply { writeText("x") }
        deleteCovers(dir, 7, keep = null)
        assertFalse(a.exists())
    }
}
