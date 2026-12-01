package com.juandev.otobit.core.names

import android.content.Context
import com.juandev.otobit.core.lyrics.JapaneseReadings
import com.juandev.otobit.core.lyrics.containsKana
import com.juandev.otobit.core.lyrics.kanaToRomaji
import com.juandev.otobit.data.files.copyToFileAtomically
import com.juandev.otobit.domain.model.ReadingMode
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Persisted shape; an empty romaji records "Japanese name with nothing to add" so it is not recomputed. */
@Serializable
private data class RomajiCache(val version: Int, val entries: Map<String, String>)

private const val CACHE_VERSION = 1
private val PARTICLES = setOf("to", "no", "wa", "ga", "ni", "de", "o", "e", "mo", "ya")

/**
 * Romaji for Japanese names (titles, albums, artists) so a Spanish reader can say them. A name is Japanese when it
 * has kana or kanji (this is a Japanese-focused library; Chinese names would get a Japanese reading too).
 *
 * Kana-only names use plain kana rules and never touch Kuromoji; names with kanji need its 13 MB dictionary, which
 * is loaded lazily on the first such name, off the main thread. Results are cached in memory and in a JSON file
 * ([CACHE_VERSION] invalidates it when the rules change), so later starts do not load the dictionary at all.
 */
@Singleton
class NameReadings(private val cacheFile: File, private val kanjiRomaji: (String) -> String?) {

    @Inject
    constructor(@ApplicationContext context: Context, readings: JapaneseReadings) :
        this(File(context.filesDir, "romaji_cache.json"), { readings.reading(it, ReadingMode.ROMAJI) })

    private val known = HashMap<String, String>()
    private val mutex = Mutex()
    private val _romaji = MutableStateFlow<Map<String, String>>(emptyMap())

    /** Romaji by exact name, for the names computed so far. */
    val romaji: StateFlow<Map<String, String>> = _romaji

    /** Romaji of [name], or null when it is not Japanese or the romaji would equal the name. Blocking for kanji names. */
    fun romajiFor(name: String): String? {
        if (!isJapaneseName(name)) return null
        val raw = if (name.any(::isKanji)) kanjiRomaji(name) else kanaToRomaji(name)
        return raw?.let(::formatRomaji)?.takeIf { it.isNotBlank() && it != name }
    }

    /** Reads the file cache into memory; a missing, corrupt or other-version file is ignored. */
    suspend fun load() = mutex.withLock {
        withContext(Dispatchers.IO) {
            val cache = runCatching { Json.decodeFromString<RomajiCache>(cacheFile.readText()) }.getOrNull()
            if (cache?.version == CACHE_VERSION) known.putAll(cache.entries)
        }
        publish()
    }

    /** Computes the missing Japanese [names] off the main thread, publishing in chunks, then saves the file once. */
    suspend fun ensure(names: Collection<String>) = mutex.withLock {
        val missing = names.filter { it !in known && isJapaneseName(it) }.distinct()
        if (missing.isEmpty()) return@withLock
        withContext(Dispatchers.Default) {
            missing.chunked(CHUNK).forEach { chunk ->
                chunk.forEach { known[it] = romajiFor(it).orEmpty() }
                publish()
            }
        }
        withContext(Dispatchers.IO) {
            runCatching {
                Json.encodeToString(RomajiCache(CACHE_VERSION, known.toMap())).byteInputStream().copyToFileAtomically(cacheFile)
            }
        }
    }

    private fun publish() {
        _romaji.value = known.filterValues { it.isNotEmpty() }
    }

    private companion object {
        const val CHUNK = 40
    }
}

private fun isKanji(c: Char) = c in '一'..'鿿' || c in '㐀'..'䶿' || c == '々'

fun isJapaneseName(name: String): Boolean = containsKana(name) || name.any(::isKanji)

/** Capitalizes each word of a romaji name except particles (to, no, wa...) that are not the first word. */
fun formatRomaji(romaji: String): String =
    romaji.trim().split(' ').filter { it.isNotEmpty() }.mapIndexed { i, w ->
        if (i > 0 && w in PARTICLES) w else w.replaceFirstChar { it.uppercase() }
    }.joinToString(" ")
