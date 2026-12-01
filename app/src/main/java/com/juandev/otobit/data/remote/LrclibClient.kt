package com.juandev.otobit.data.remote

import com.juandev.otobit.domain.model.LyricsCandidate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

/** Client for https://lrclib.net (free, keyless lyrics API). Network errors surface as [IOException]. */
@Singleton
class LrclibClient @Inject constructor(private val http: OkHttpClient) {

    private val json = Json { ignoreUnknownKeys = true }

    /** Exact lookup; LRCLIB matches the duration within a couple of seconds. Null when not found. */
    suspend fun get(title: String, artist: String, album: String, durationSec: Double): LyricsCandidate? {
        val url = BASE.toHttpUrl().newBuilder().addPathSegments("api/get")
            .addQueryParameter("track_name", title)
            .addQueryParameter("artist_name", artist)
            .apply { if (album.isNotBlank()) addQueryParameter("album_name", album) }
            .addQueryParameter("duration", durationSec.toLong().toString())
            .build()
        val body = fetch(url.toString()) ?: return null
        return decode { json.decodeFromString(LrclibTrack.serializer(), body).toCandidate() }
    }

    /** Search by fields, or by free text when [query] is given. */
    suspend fun search(title: String? = null, artist: String? = null, query: String? = null): List<LyricsCandidate> {
        val url = BASE.toHttpUrl().newBuilder().addPathSegments("api/search").apply {
            query?.let { addQueryParameter("q", it) }
            title?.let { addQueryParameter("track_name", it) }
            artist?.let { addQueryParameter("artist_name", it) }
        }.build()
        val body = fetch(url.toString()) ?: return emptyList()
        return decode { json.decodeFromString(ListSerializer(LrclibTrack.serializer()), body).map { it.toCandidate() } }
    }

    /** A body that is not LRCLIB JSON (e.g. a captive portal page) is a network problem, not a crash. */
    private inline fun <T> decode(block: () -> T): T = try {
        block()
    } catch (e: SerializationException) {
        throw IOException("Unexpected LRCLIB response", e)
    }

    /** Body of a 2xx response, null for 404, [IOException] otherwise. */
    private suspend fun fetch(url: String): String? = withContext(Dispatchers.IO) {
        val request = Request.Builder().url(url).header("User-Agent", USER_AGENT).build()
        http.newCall(request).execute().use { response ->
            when {
                response.code == 404 -> null
                !response.isSuccessful -> throw IOException("LRCLIB HTTP ${response.code}")
                else -> response.body?.string()
            }
        }
    }

    private companion object {
        const val BASE = "https://lrclib.net"
        // LRCLIB asks clients to identify themselves.
        const val USER_AGENT = "Otobit/1.0 (personal music player)"
    }
}

@Serializable
private data class LrclibTrack(
    val id: Long,
    val trackName: String? = null,
    val artistName: String? = null,
    val albumName: String? = null,
    val duration: Double = 0.0,
    val instrumental: Boolean = false,
    val plainLyrics: String? = null,
    val syncedLyrics: String? = null,
) {
    fun toCandidate() = LyricsCandidate(
        id = id,
        title = trackName.orEmpty(),
        artist = artistName.orEmpty(),
        album = albumName.orEmpty(),
        durationSec = duration,
        syncedLrc = syncedLyrics?.takeIf { it.isNotBlank() },
        plain = plainLyrics?.takeIf { it.isNotBlank() },
        instrumental = instrumental,
    )
}
