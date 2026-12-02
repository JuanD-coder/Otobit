package com.juandev.otobit.data.remote

import com.juandev.otobit.core.metadata.MbMedium
import com.juandev.otobit.core.metadata.MbMediumTrack
import com.juandev.otobit.core.metadata.MbRecording
import com.juandev.otobit.core.metadata.MbRelease
import com.juandev.otobit.core.metadata.MbReleaseDetail
import com.juandev.otobit.domain.model.artistKey
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Client for the MusicBrainz web service v2 (keyless). Its rules are honoured here: a contact
 * User-Agent on every request, at most one request per second, one retry after a 503.
 * Network and format problems surface as [IOException].
 *
 * Cover art is not fetched here: see [com.juandev.otobit.core.metadata.CoverArt] for the URLs.
 * They are built without a request, and the image loader falls back when one has no art (404).
 */
@Singleton
class MusicBrainzClient internal constructor(
    private val http: OkHttpClient,
    private val now: () -> Long,
    private val pause: suspend (Long) -> Unit,
) {
    @Inject
    constructor(http: OkHttpClient) : this(http, System::currentTimeMillis, { delay(it) })

    private val json = Json { ignoreUnknownKeys = true }
    private val gate = Mutex()
    private var lastRequestAt: Long? = null

    /**
     * Recordings matching [title] (and [artist], [durationMs] within 5 s when known), at most 10.
     * When nothing matches with the artist, one more request drops the artist clause: never more than 2.
     */
    suspend fun searchRecordings(title: String, artist: String? = null, durationMs: Long? = null): List<MbRecording> {
        val withArtist = artist?.takeIf { it.isNotBlank() }
        val first = search(buildQuery(title, withArtist, durationMs))
        if (first.isNotEmpty() || withArtist == null) return first
        return search(buildQuery(title, null, durationMs))
    }

    /**
     * Forgiving search: [title] words (any one may match, best matches first) and/or every [artist] word, give or take a letter.
     * One request, no duration filter. Null title searches the artist's recordings.
     */
    suspend fun searchLoose(title: String?, artist: String?, limit: Int = 10): List<MbRecording> =
        buildLooseQuery(title, artist)?.let { search(it, limit) }.orEmpty()

    /** The id of the artist of [country] called [name] (its name or an alias, after normalization). */
    suspend fun findArtist(name: String, country: String): String? {
        val url = BASE.toHttpUrl().newBuilder().addPathSegment("artist")
            .addQueryParameter("query", "artist:${phrase(name)} AND country:$country")
            .addQueryParameter("fmt", "json").addQueryParameter("limit", "10").build()
        return try {
            val found = json.decodeFromString(MbArtistPage.serializer(), fetch(url.toString())).artists
            (found.firstOrNull { artistKey(it.name) == artistKey(name) } ?: found.firstOrNull { a -> a.aliases.any { artistKey(it.name) == artistKey(name) } })?.id
        } catch (e: SerializationException) {
            throw IOException("Unexpected MusicBrainz response", e)
        }
    }

    /** One recording by its MusicBrainz id, with its releases, artist credit, ISRCs and tags (one request). */
    suspend fun recording(id: String): MbRecording {
        val url = BASE.toHttpUrl().newBuilder().addPathSegment("recording").addPathSegment(id)
            .addEncodedQueryParameter("inc", "artists+releases+release-groups+isrcs+tags")
            .addQueryParameter("fmt", "json")
            .build()
        return try {
            json.decodeFromString(MbRecordingDto.serializer(), fetch(url.toString())).toModel()
        } catch (e: SerializationException) {
            throw IOException("Unexpected MusicBrainz response", e)
        }
    }

    /** The full release with its tracklist, credits, genres and label (one request). */
    suspend fun release(releaseId: String): MbReleaseDetail {
        // The "+" separators go out literally: encoded as %2B they would reach the server as one unknown "inc" value.
        val url = BASE.toHttpUrl().newBuilder().addPathSegment("release").addPathSegment(releaseId)
            .addEncodedQueryParameter("inc", "recordings+artist-credits+genres+labels+release-groups")
            .addQueryParameter("fmt", "json")
            .build()
        val body = fetch(url.toString())
        return try {
            json.decodeFromString(MbReleaseDetailDto.serializer(), body).toModel()
        } catch (e: SerializationException) {
            throw IOException("Unexpected MusicBrainz response", e)
        }
    }

    private suspend fun search(query: String, limit: Int = 10): List<MbRecording> {
        val url = BASE.toHttpUrl().newBuilder().addPathSegment("recording")
            .addQueryParameter("query", query)
            .addQueryParameter("fmt", "json")
            .addQueryParameter("limit", limit.toString())
            .build()
        val body = fetch(url.toString())
        return try {
            json.decodeFromString(MbSearchResponse.serializer(), body).recordings.map { it.toModel() }
        } catch (e: SerializationException) {
            throw IOException("Unexpected MusicBrainz response", e)
        }
    }

    /** Body of a 2xx response. A 503 (busy or rate limited) is retried once after 1.5 s. */
    private suspend fun fetch(url: String): String {
        repeat(2) { attempt ->
            val (code, body) = throttled(url)
            if (code in 200..299) return body
            if (code != 503 || attempt == 1) throw IOException("MusicBrainz HTTP $code")
            pause(RETRY_AFTER_503_MS)
        }
        throw IOException("MusicBrainz unavailable") // not reached
    }

    private suspend fun throttled(url: String): Pair<Int, String> = gate.withLock {
        lastRequestAt?.let { last -> (last + MIN_GAP_MS - now()).takeIf { it > 0 }?.let { pause(it) } }
        lastRequestAt = now()
        withContext(Dispatchers.IO) {
            val request = Request.Builder().url(url).header("User-Agent", USER_AGENT).build()
            http.newCall(request).execute().use { it.code to it.body?.string().orEmpty() }
        }
    }

    internal companion object {
        const val BASE = "https://musicbrainz.org/ws/2/"
        // Contact is the user-approved project page; MusicBrainz blocks anonymous agents.
        const val USER_AGENT = "Otobit/1.0 ( https://github.com/JuanD-coder )"
        const val MIN_GAP_MS = 1_000L
        const val RETRY_AFTER_503_MS = 1_500L
        const val DURATION_WINDOW_MS = 5_000L

        /** Inside a Lucene phrase only the quote and the backslash are special. */
        private fun phrase(text: String) = "\"" + text.replace("\\", "\\\\").replace("\"", "\\\"") + "\""

        /** `recording:(w1 OR w2)` and/or `artist:"A"`; null when there is nothing to search for. */
        fun buildLooseQuery(title: String?, artist: String?): String? {
            // Lower case, so that a word of the name is never read as an AND / OR / NOT operator.
            fun words(s: String?) = s.orEmpty().lowercase(Locale.ROOT).split(Regex("""[^\p{L}\p{N}]+""")).filter { it.isNotEmpty() }
            val titleWords = words(title)
            // "~1": one letter may differ. Not in short words or other scripts, where one letter is another name.
            val artistWords = words(artist).map { if (it.length >= 4 && it.all { c -> c.code < 0x250 }) "$it~1" else it }
            return listOfNotNull(
                titleWords.takeIf { it.isNotEmpty() }?.let { "recording:(${it.joinToString(" OR ")})" },
                artistWords.takeIf { it.isNotEmpty() }?.let { "artist:(${it.joinToString(" AND ")})" },
            ).joinToString(" AND ").ifEmpty { null }
        }

        fun buildQuery(title: String, artist: String?, durationMs: Long?): String = buildString {
            append("recording:").append(phrase(title))
            artist?.let { append(" AND artist:").append(phrase(it)) }
            durationMs?.let { append(" AND dur:[${maxOf(0, it - DURATION_WINDOW_MS)} TO ${it + DURATION_WINDOW_MS}]") }
        }
    }
}

@Serializable
private data class MbSearchResponse(val recordings: List<MbRecordingDto> = emptyList())

@Serializable private data class MbArtistPage(val artists: List<MbArtistHit> = emptyList())

@Serializable private data class MbArtistHit(val id: String, val name: String = "", val aliases: List<MbAliasDto> = emptyList())

@Serializable private data class MbAliasDto(val name: String = "")

@Serializable
private data class MbRecordingDto(
    val id: String,
    val title: String = "",
    val length: Long? = null,
    @SerialName("artist-credit") val artistCredit: List<MbCreditDto> = emptyList(),
    @SerialName("first-release-date") val firstReleaseDate: String? = null,
    val releases: List<MbReleaseDto> = emptyList(),
    // Plain strings in search results, objects with an id elsewhere: accept both.
    val isrcs: List<JsonElement> = emptyList(),
    val tags: List<MbTagDto> = emptyList(),
) {
    fun toModel() = MbRecording(
        id = id,
        title = title,
        lengthMs = length,
        artist = artistCredit.joinToString("") { it.name + it.joinphrase.orEmpty() },
        artistId = artistCredit.firstOrNull()?.artist?.id,
        firstReleaseDate = firstReleaseDate?.takeIf { it.isNotBlank() },
        releases = releases.map { it.toModel() },
        isrcs = isrcs.mapNotNull { (it as? JsonPrimitive)?.contentOrNull ?: ((it as? JsonObject)?.get("id") as? JsonPrimitive)?.contentOrNull },
        tags = tags.sortedByDescending { it.count }.map { it.name },
    )
}

@Serializable
private data class MbCreditDto(val name: String = "", val joinphrase: String? = null, val artist: MbArtistDto? = null)

@Serializable
private data class MbArtistDto(val id: String? = null, val genres: List<MbTagDto> = emptyList())

@Serializable
private data class MbTagDto(val name: String, val count: Int = 0)

@Serializable
private data class MbGroupDto(
    val id: String? = null,
    @SerialName("primary-type") val primaryType: String? = null,
    @SerialName("secondary-types") val secondaryTypes: List<String> = emptyList(),
)

@Serializable
private data class MbMediumDto(val position: Int? = null, val track: List<MbTrackDto> = emptyList())

@Serializable
private data class MbTrackDto(val number: String? = null)

@Serializable
private data class MbReleaseDto(
    val id: String,
    val title: String = "",
    val status: String? = null,
    val date: String? = null,
    val country: String? = null,
    @SerialName("track-count") val trackCount: Int? = null,
    @SerialName("release-group") val releaseGroup: MbGroupDto? = null,
    val media: List<MbMediumDto> = emptyList(),
) {
    fun toModel() = MbRelease(
        id = id,
        title = title,
        date = date?.takeIf { it.isNotBlank() },
        country = country,
        status = status,
        trackCount = trackCount,
        trackNumber = media.firstOrNull()?.track?.firstOrNull()?.number?.toIntOrNull(),
        discNumber = media.firstOrNull()?.position,
        releaseGroupId = releaseGroup?.id,
        primaryType = releaseGroup?.primaryType,
        secondaryTypes = releaseGroup?.secondaryTypes.orEmpty(),
    )
}

@Serializable
private data class MbReleaseDetailDto(
    val id: String,
    val date: String? = null,
    val genres: List<MbTagDto> = emptyList(),
    @SerialName("artist-credit") val artistCredit: List<MbCreditDto> = emptyList(),
    // `label` is null on some entries (catalogue number only).
    @SerialName("label-info") val labelInfo: List<MbLabelInfoDto> = emptyList(),
    @SerialName("release-group") val releaseGroup: MbDetailGroupDto? = null,
    val media: List<MbDetailMediumDto> = emptyList(),
    @SerialName("text-representation") val text: MbTextDto? = null,
) {
    fun toModel() = MbReleaseDetail(
        id = id,
        date = date?.takeIf { it.isNotBlank() },
        artist = artistCredit.joinToString("") { it.name + it.joinphrase.orEmpty() }.takeIf { it.isNotBlank() },
        label = labelInfo.firstNotNullOfOrNull { it.label?.name?.takeIf { n -> n.isNotBlank() } },
        primaryType = releaseGroup?.primaryType,
        groupFirstReleaseDate = releaseGroup?.firstReleaseDate?.takeIf { it.isNotBlank() },
        genres = genres.sortedByDescending { it.count }.map { it.name },
        groupGenres = releaseGroup?.genres.orEmpty().sortedByDescending { it.count }.map { it.name },
        language = text?.language,
        artistGenres = artistCredit.firstOrNull()?.artist?.genres.orEmpty().sortedByDescending { it.count }.map { it.name },
        media = media.mapIndexed { i, m ->
            MbMedium(m.position ?: (i + 1), m.trackCount ?: m.tracks.size, m.tracks.mapIndexed { j, t -> MbMediumTrack(t.position ?: (j + 1), t.recording?.id) })
        },
    )
}

@Serializable private data class MbLabelInfoDto(val label: MbLabelDto? = null)

@Serializable private data class MbTextDto(val language: String? = null)

@Serializable private data class MbLabelDto(val name: String? = null)

@Serializable
private data class MbDetailGroupDto(
    @SerialName("primary-type") val primaryType: String? = null,
    @SerialName("first-release-date") val firstReleaseDate: String? = null,
    val genres: List<MbTagDto> = emptyList(),
)

@Serializable
private data class MbDetailMediumDto(
    val position: Int? = null,
    @SerialName("track-count") val trackCount: Int? = null,
    val tracks: List<MbDetailTrackDto> = emptyList(),
)

@Serializable private data class MbDetailTrackDto(val position: Int? = null, val recording: MbRecordingRefDto? = null)

@Serializable private data class MbRecordingRefDto(val id: String? = null)
