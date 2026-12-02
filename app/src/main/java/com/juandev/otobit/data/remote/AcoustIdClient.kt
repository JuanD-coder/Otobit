package com.juandev.otobit.data.remote

import com.juandev.otobit.domain.repository.RecordingMatch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

/** AcoustID rejected the API key (error code 4). */
class InvalidAcoustIdKeyException : Exception("AcoustID rejected the API key")

/** AcoustID answered, but with an error or an unreadable body. Never carries the key or the fingerprint. */
class AcoustIdException(message: String) : Exception(message)

/**
 * Client for https://acoustid.org/webservice lookups: a Chromaprint fingerprint to MusicBrainz recordings.
 * Transport problems surface as [IOException]; at most 3 requests per second (AcoustID's limit).
 */
@Singleton
class AcoustIdClient internal constructor(
    private val http: OkHttpClient,
    private val now: () -> Long,
    private val pause: suspend (Long) -> Unit,
    private val url: String,
) {
    @Inject constructor(http: OkHttpClient) : this(http, System::currentTimeMillis, { delay(it) }, URL)

    private val json = Json { ignoreUnknownKeys = true }
    private val gate = Mutex()
    private var lastRequestAt: Long? = null

    /** Matches best score first, one per recording id, at most 10. */
    suspend fun lookup(apiKey: String, fingerprint: String, durationSec: Long): List<RecordingMatch> {
        val body = FormBody.Builder()
            .add("client", apiKey)
            .add("duration", durationSec.toString())
            .add("fingerprint", fingerprint)
            .add("meta", "recordings releasegroups compress")
            .add("format", "json")
            .build()
        val text = throttled(Request.Builder().url(url).header("User-Agent", MusicBrainzClient.USER_AGENT).post(body).build())
        val response = try {
            json.decodeFromString(LookupResponse.serializer(), text)
        } catch (e: SerializationException) {
            throw AcoustIdException("Unexpected AcoustID response")
        }
        response.error?.let { if (it.code == 4) throw InvalidAcoustIdKeyException() else throw AcoustIdException("AcoustID error ${it.code}") }
        if (response.status != "ok") throw AcoustIdException("Unexpected AcoustID status")
        return response.results.sortedByDescending { it.score }
            .flatMap { r -> r.recordings.map { rec -> RecordingMatch(rec.id, r.score, rec.title, rec.artist(), rec.album()) } }
            .distinctBy { it.recordingId }
            .take(10)
    }

    /** The body, whatever the HTTP code (AcoustID reports errors as JSON with a 4xx). */
    private suspend fun throttled(request: Request): String = gate.withLock {
        lastRequestAt?.let { last -> (last + MIN_GAP_MS - now()).takeIf { it > 0 }?.let { pause(it) } }
        lastRequestAt = now()
        withContext(Dispatchers.IO) { http.newCall(request).execute().use { it.body?.string().orEmpty() } }
    }

    private fun RecordingDto.artist() = artists.map { it.name }.filter { it.isNotBlank() }.joinToString(", ").ifBlank { null }

    private fun RecordingDto.album() = releasegroups.firstOrNull { it.type == "Album" }?.title

    @Serializable private class LookupResponse(val status: String = "", val results: List<ResultDto> = emptyList(), val error: ErrorDto? = null)
    @Serializable private class ErrorDto(val code: Int = 0)
    @Serializable private class ResultDto(val score: Double = 0.0, val recordings: List<RecordingDto> = emptyList())
    @Serializable private class RecordingDto(
        val id: String,
        val title: String? = null,
        val artists: List<NameDto> = emptyList(),
        val releasegroups: List<GroupDto> = emptyList(),
    )
    @Serializable private class NameDto(val name: String = "")
    @Serializable private class GroupDto(val title: String? = null, val type: String? = null)

    internal companion object {
        const val URL = "https://api.acoustid.org/v2/lookup"
        const val MIN_GAP_MS = 334L // 3 requests per second
    }
}
