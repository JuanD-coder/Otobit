package com.juandev.otobit.data

import com.juandev.otobit.data.files.copyToFileAtomically
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.IOException
import java.io.InputStream

class AtomicFileCopyTest {
    @get:Rule val tmp = TemporaryFolder()

    @Test fun copiesIntoMissingFolders_andReplacesAnExistingFile() {
        val target = tmp.root.resolve("a/b/avatar.jpg")
        "one".byteInputStream().copyToFileAtomically(target)
        "two".byteInputStream().copyToFileAtomically(target)
        assertEquals("two", target.readText())
        assertFalse(target.resolveSibling("avatar.jpg.tmp").exists())
    }

    @Test fun aSourceOverTheLimit_failsAndKeepsThePreviousFile() {
        val target = tmp.root.resolve("avatar.jpg").apply { writeText("old") }
        "12345".byteInputStream().copyToFileAtomically(target, maxBytes = 5)
        assertEquals("12345", target.readText())
        assertTrue(runCatching { "123456".byteInputStream().copyToFileAtomically(target, maxBytes = 5) }.exceptionOrNull() is IOException)
        assertEquals("12345", target.readText())
        assertFalse(target.resolveSibling("avatar.jpg.tmp").exists())
    }

    @Test fun aFailedCopy_keepsThePreviousFile_andLeavesNoTemp() {
        val target = tmp.root.resolve("avatar.jpg").apply { writeText("old") }
        val broken = object : InputStream() { override fun read(): Int = throw IOException("disk") }
        runCatching { broken.copyToFileAtomically(target) }.also { assertTrue(it.isFailure) }
        assertEquals("old", target.readText())
        assertFalse(target.resolveSibling("avatar.jpg.tmp").exists())
    }
}
