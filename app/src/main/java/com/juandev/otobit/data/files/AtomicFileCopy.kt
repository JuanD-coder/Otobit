package com.juandev.otobit.data.files

import java.io.File
import java.io.IOException
import java.io.InputStream

/**
 * Copies this stream into [target] through a temp file and a rename, so a failed copy
 * keeps whatever [target] held before. Blocking: call it off the main thread.
 */
fun InputStream.copyToFileAtomically(target: File) {
    target.parentFile?.mkdirs()
    val temp = File(target.path + ".tmp")
    try {
        use { src -> temp.outputStream().use { src.copyTo(it) } }
        if (!temp.renameTo(target)) throw IOException("Cannot replace $target")
    } finally {
        temp.delete()
    }
}
