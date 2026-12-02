package com.juandev.otobit.data.remote

import com.juandev.otobit.core.metadata.SpArtist
import com.juandev.otobit.core.metadata.SpTrack
import com.juandev.otobit.domain.model.artistKey
import com.juandev.otobit.domain.repository.SpotifyCredentials
import com.juandev.otobit.domain.repository.SpotifyCredentialsRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import okhttp3.Credentials
import okhttp3.FormBody
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

/** Spotify rejected the client id / secret (HTTP 400 or 401 from the token endpoint). */
class InvalidSpotifyCredentialsException : IOException("Spotify rejected the credentials")

/**
 * Client Credentials flow: Basic auth with the user's own client id and secret, bearer token valid for about an hour.
 * The token lives only in memory, tied to the credentials that produced it. Nothing here logs or echoes a secret.
 */
@Singleton
class SpotifyAuth internal constructor(
    private val http: OkHttpClient,
    private val now: () -> Long,
) {
    @Inject constructor(http: OkHttpClient) : this(http, System::currentTimeMillis)

    private class Token(val owner: SpotifyCredentials, val value: String, val expiresAt: Long)

    private val json = Json { ignoreUnknownKeys = true }
    private val lock = Mutex()
    private var token: Token? = null

    /** A valid access token for [credentials]: the cached one until 30 s before it expires, else a new one. */
    suspend fun bearer(credentials: SpotifyCredentials): String = lock.withLock {
        token?.takeIf { it.owner == credentials && it.expiresAt - now() > EXPIRY_MARGIN_MS }?.let { return it.value }
        fetch(credentials)
    }

    /** Requests a fresh token; throws [InvalidSpotifyCredentialsException] when Spotify says the credentials are wrong. */
    suspend fun verify(credentials: SpotifyCredentials) { lock.withLock { fetch(credentials) } }

    /** Drops the cached token (after a 401 or a disconnect). */
    suspend fun forget() = lock.withLock { token = null }

    private suspend fun fetch(credentials: SpotifyCredentials): String = withContext(Dispatchers.IO) {
        val request = Request.Builder().url(TOKEN_URL)
            .header("Authorization", Credentials.basic(credentials.clientId, credentials.clientSecret))
            .header("User-Agent", MusicBrainzClient.USER_AGENT)
            .post(FormBody.Builder().add("grant_type", "client_credentials").build()).build()
        http.newCall(request).execute().use { r ->
            if (r.code == 400 || r.code == 401) throw InvalidSpotifyCredentialsException()
            if (!r.isSuccessful) throw IOException("HTTP ${r.code} from Spotify accounts")
            val body = try {
                json.decodeFromString(TokenDto.serializer(), r.body?.string() ?: throw IOException("Empty response"))
            } catch (e: SerializationException) {
                throw IOException("Unexpected Spotify token response")
            }
            token = Token(credentials, body.accessToken, now() + body.expiresIn * 1000)
            body.accessToken
        }
    }

    @Serializable
    private class TokenDto(@SerialName("access_token") val accessToken: String, @SerialName("expires_in") val expiresIn: Long = 3600)

    private companion object {
        const val TOKEN_URL = "https://accounts.spotify.com/api/token"
        const val EXPIRY_MARGIN_MS = 30_000L
    }
}

/**
 * Spotify Web API search (limit 10, the development-mode maximum). Only call it when the user is connected.
 * Failures, including "not connected", are [IOException]. A 401 refreshes the token once; a 429 waits for
 * Retry-After (capped at [maxWaitMs]) and retries once.
 */
@Singleton
class SpotifyClient internal constructor(
    private val auth: SpotifyAuth,
    private val http: OkHttpClient,
    private val credentials: SpotifyCredentialsRepository,
    private val maxWaitMs: Long,
) {
    @Inject constructor(auth: SpotifyAuth, http: OkHttpClient, credentials: SpotifyCredentialsRepository) :
        this(auth, http, credentials, 10_000L)

    private val json = Json { ignoreUnknownKeys = true }

    suspend fun isConnected(): Boolean = credentials.current() != null

    /** The stored credentials, decrypted once; pass them to the calls below to avoid decrypting per request. */
    suspend fun credentials(): SpotifyCredentials? = credentials.current()

    /** [interactive] searches never wait out a 429: it is an [IOException] at once. */
    suspend fun searchTracks(title: String, artist: String?, creds: SpotifyCredentials? = null, interactive: Boolean = false): List<SpTrack> {
        fun phrase(s: String) = "\"" + s.replace("\"", " ") + "\""
        val q = listOfNotNull("track:${phrase(title)}", artist?.takeIf { it.isNotBlank() }?.let { "artist:${phrase(it)}" }).joinToString(" ")
        return decode(get(search("track", q), creds, interactive), TrackPage.serializer()).tracks.items.map { it.toModel() }
    }

    /** The artist whose name equals [name] after normalization; a partial match is never accepted. */
    suspend fun findArtist(name: String, creds: SpotifyCredentials? = null): SpArtist? =
        searchArtists(name, creds).firstOrNull { artistKey(it.name) == artistKey(name) }

    suspend fun searchArtists(name: String, creds: SpotifyCredentials? = null): List<SpArtist> =
        decode(get(search("artist", "artist:\"" + name.replace("\"", " ") + "\""), creds), ArtistPage.serializer()).artists.items.map { it.toModel() }

    suspend fun artist(id: String): SpArtist =
        decode(get("$BASE/artists/${id.filter { it.isLetterOrDigit() }}"), ArtistDto.serializer()).toModel()

    private fun search(type: String, q: String) = BASE.toHttpUrl().newBuilder().addPathSegment("search")
        .addQueryParameter("type", type).addQueryParameter("limit", "10").addQueryParameter("q", q).build().toString()

    private suspend fun get(url: String, given: SpotifyCredentials? = null, interactive: Boolean = false): String {
        val creds = given ?: credentials.current() ?: throw IOException("Spotify is not connected")
        var refreshed = false
        var waited = false
        while (true) {
            val response = withContext(Dispatchers.IO) {
                val bearer = try {
                    auth.bearer(creds)
                } catch (e: InvalidSpotifyCredentialsException) {
                    credentials.markInvalid()
                    throw e
                }
                val request = Request.Builder().url(url).header("Authorization", "Bearer $bearer")
                    .header("User-Agent", MusicBrainzClient.USER_AGENT).build()
                http.newCall(request).execute().use { Triple(it.code, it.header("Retry-After"), it.body?.string()) }
            }
            val (code, retryAfter, body) = response
            when {
                code in 200..299 -> return body ?: throw IOException("Empty response")
                code == 401 && !refreshed -> { refreshed = true; auth.forget() }
                code == 429 && !waited && !interactive -> {
                    waited = true
                    delay(((retryAfter?.trim()?.toLongOrNull() ?: 1L) * 1000).coerceIn(0, maxWaitMs))
                }
                else -> throw IOException("HTTP $code from Spotify")
            }
        }
    }

    private fun <T> decode(body: String, s: kotlinx.serialization.KSerializer<T>): T = try {
        json.decodeFromString(s, body)
    } catch (e: SerializationException) {
        throw IOException("Unexpected Spotify response")
    }

    internal companion object {
        const val BASE = "https://api.spotify.com/v1"

        /** Images on Spotify's image CDN (https, host `*.scdn.co`) only; [wanted] is the width to be closest to (null = the largest). */
        internal fun pickImage(images: List<ImageDto>, wanted: Int? = null): String? {
            val ok = images.filter {
                val url = it.url.toHttpUrlOrNull()
                url != null && url.isHttps && url.host.endsWith(".scdn.co")
            }
            return if (wanted == null) ok.maxByOrNull { it.width ?: 0 }?.url
            else ok.minByOrNull { kotlin.math.abs((it.width ?: 0) - wanted) }?.url
        }
    }

    @Serializable internal class ImageDto(val url: String, val width: Int? = null)
    @Serializable private class ExternalUrls(val spotify: String? = null)
    @Serializable private class NameDto(val name: String = "")
    @Serializable private class ExternalIds(val isrc: String? = null)

    @Serializable
    private class AlbumDto(
        val name: String = "",
        @SerialName("release_date") val releaseDate: String? = null,
        val images: List<ImageDto> = emptyList(),
        @SerialName("total_tracks") val totalTracks: Int? = null,
        @SerialName("album_type") val albumType: String? = null,
    )

    @Serializable
    private class TrackDto(
        val id: String = "",
        val name: String = "",
        val artists: List<NameDto> = emptyList(),
        val album: AlbumDto = AlbumDto(),
        @SerialName("track_number") val trackNumber: Int? = null,
        @SerialName("disc_number") val discNumber: Int? = null,
        @SerialName("duration_ms") val durationMs: Long? = null,
        @SerialName("external_urls") val externalUrls: ExternalUrls = ExternalUrls(),
        @SerialName("external_ids") val externalIds: ExternalIds = ExternalIds(),
    ) {
        fun toModel() = SpTrack(
            id, name, artists.map { it.name }, album.name, album.releaseDate, album.totalTracks, album.albumType,
            trackNumber, discNumber, durationMs, pickImage(album.images, 300), pickImage(album.images),
            externalUrls.spotify, externalIds.isrc,
        )
    }

    @Serializable
    private class ArtistDto(
        val id: String = "",
        val name: String = "",
        val images: List<ImageDto> = emptyList(),
        @SerialName("external_urls") val externalUrls: ExternalUrls = ExternalUrls(),
    ) {
        fun toModel() = SpArtist(id, name, pickImage(images), externalUrls.spotify)
    }

    @Serializable private class Items<T>(val items: List<T> = emptyList())
    @Serializable private class TrackPage(val tracks: Items<TrackDto> = Items())
    @Serializable private class ArtistPage(val artists: Items<ArtistDto> = Items())
}
