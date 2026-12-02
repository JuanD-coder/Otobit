package com.juandev.otobit.data.repository

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.juandev.otobit.domain.repository.PlaylistFiles
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val MAX_BYTES = 20 * 1024 * 1024

class PlaylistFilesImpl @Inject constructor(@ApplicationContext private val context: Context) : PlaylistFiles {
    override suspend fun read(uri: String): Pair<String, String> = withContext(Dispatchers.IO) {
        val source = Uri.parse(uri)
        val name = context.contentResolver.query(source, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { if (it.moveToFirst()) it.getString(0) else null }
        // Someone else's file: never more than fits in memory.
        val bytes = context.contentResolver.openInputStream(source)?.use { input ->
            val buffer = java.io.ByteArrayOutputStream()
            val chunk = ByteArray(64 * 1024)
            while (true) {
                val n = input.read(chunk)
                if (n < 0) break
                buffer.write(chunk, 0, n)
                if (buffer.size() > MAX_BYTES) throw IOException("Too big for a playlist")
            }
            buffer.toByteArray()
        } ?: throw IOException("Cannot open $uri")
        name.orEmpty() to decodeText(bytes)
    }

    override suspend fun write(uri: String, text: String): Unit = withContext(Dispatchers.IO) {
        // "wt": a file that is replaced by a shorter one keeps nothing of the old.
        (context.contentResolver.openOutputStream(Uri.parse(uri), "wt") ?: throw IOException("Cannot write $uri"))
            .use { it.write(text.toByteArray()) }
    }
}

/** UTF-8, or Latin-1 for the old .m3u files that aren't. */
internal fun decodeText(bytes: ByteArray): String =
    try { Charsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(bytes)).toString() } catch (e: CharacterCodingException) { String(bytes, Charsets.ISO_8859_1) }
