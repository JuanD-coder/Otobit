package com.juandev.otobit.data.files

import java.io.File
import java.io.IOException
import java.io.InputStream

/** Larger sources are refused: these are covers and small caches, never a media file. */
const val MAX_COPY_BYTES = 50L * 1024 * 1024

/**
 * Copies this stream into [target] through a temp file and a rename, so a failed copy
 * keeps whatever [target] held before. More than [maxBytes] is an [IOException]. Blocking: call it off the main thread.
 */
fun InputStream.copyToFileAtomically(target: File, maxBytes: Long = MAX_COPY_BYTES) {
    target.parentFile?.mkdirs()
    val temp = File(target.path + ".tmp")
    try {
        use { src ->
            temp.outputStream().use { out ->
                val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                var copied = 0L
                while (true) {
                    val n = src.read(buffer)
                    if (n < 0) break
                    copied += n
                    if (copied > maxBytes) throw IOException("Larger than $maxBytes bytes")
                    out.write(buffer, 0, n)
                }
            }
        }
        if (!temp.renameTo(target)) throw IOException("Cannot replace $target")
    } finally {
        temp.delete()
    }
}
