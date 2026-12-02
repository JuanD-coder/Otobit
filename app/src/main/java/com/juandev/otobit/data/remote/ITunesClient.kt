package com.juandev.otobit.data.remote

import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.async
import com.juandev.otobit.core.lyrics.containsKana
import com.juandev.otobit.core.metadata.MetadataCandidate
import com.juandev.otobit.core.metadata.containsHan
import com.juandev.otobit.core.metadata.languageOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Keyless iTunes search. Its stores name one track in their own script ("Koi wo Shita nowa" in the US, "恋をしたのは" in
 * Japan) under the same id, which is how a title typed in romaji gets its Japanese one.
 * Two to four requests per search (about 20 a minute are allowed). Network and format problems surface as [IOException].
 */
@Singleton
class ITunesClient @Inject constructor(private val http: OkHttpClient) {
    private val json = Json { ignoreUnknownKeys = true }

    /**
     * A title in Latin letters is asked to both stores: the Japanese one knows songs by their English name too, and
     * answers with the Japanese one.
     */
    suspend fun searchTracks(title: String, artist: String?): List<MetadataCandidate> = coroutineScope {
        val term = listOfNotNull(artist?.takeIf { it.isNotBlank() }, title).joinToString(" ")
        val (us, japan) = if (containsKana(term) || containsHan(term)) {
            val home = search(term, JAPAN)
            (if (home.isEmpty()) search(term, US) else emptyList()) to home
        } else {
            val other = async { attempt { search(term, JAPAN) } }
            val home = attempt { search(term, US) }
            if (home.isFailure && other.await().isFailure) home.getOrThrow()
            home.getOrDefault(emptyList()) to other.await().getOrDefault(emptyList())
        }
        val inUs = us.associateBy { it.trackId }
        val inJapan = japan.associateBy { it.trackId }
        val japanTwins = async { twins(inUs.keys - inJapan.keys, JAPAN) }
        val usTwins = twins(inJapan.keys - inUs.keys, US)
        (inUs.keys + inJapan.keys).map { id ->
            val latin = inUs[id] ?: usTwins[id]
            val native = inJapan[id] ?: japanTwins.await()[id]
            candidate(native = native ?: latin!!, latin = latin ?: native!!)
        }
    }

    private suspend fun twins(ids: Set<Long>, country: String): Map<Long, TrackDto> =
        if (ids.isEmpty()) emptyMap() else attempt { lookup(ids.toList(), country) }.getOrDefault(emptyList()).associateBy { it.trackId }

    private suspend fun <T> attempt(block: suspend () -> T): Result<T> = try { Result.success(block()) } catch (e: IOException) { Result.failure(e) }

    private fun candidate(native: TrackDto, latin: TrackDto): MetadataCandidate {
        // Only a Japanese spelling is worth showing instead: the other store's may be just another edition's wording.
        val main = if (containsKana(native.trackName) || containsHan(native.trackName)) native else latin
        return MetadataCandidate(
            title = main.trackName,
            artist = main.artistName,
            altTitle = latin.trackName.takeIf { it != main.trackName },
            altArtist = latin.artistName.takeIf { it != main.artistName },
            // The stores add "- EP" and "- Single" to the album's name.
            album = main.collectionName.replace(Regex(""" - (EP|Single)$"""), ""),
            year = main.releaseDate?.take(4)?.toIntOrNull(),
            trackNumber = main.trackNumber,
            discNumber = main.discNumber,
            totalTracks = main.trackCount,
            genre = latin.primaryGenreName,
            language = languageOf(native.trackName, native.collectionName) ?: LANGUAGE_BY_GENRE[latin.primaryGenreName],
            durationMs = main.trackTimeMillis,
            coverUrl = main.artworkUrl100?.let { cover(it, 600) },
            coverUrlLarge = main.artworkUrl100?.let { cover(it, 1200) },
            // Search already returns every field the store has.
            enriched = true,
            source = "itunes",
        )
    }

    private fun cover(url: String, size: Int) = url.replace("100x100bb", "${size}x${size}bb")

    private suspend fun search(term: String, country: String) = get(
        BASE.toHttpUrl().newBuilder().addPathSegment("search").addQueryParameter("media", "music").addQueryParameter("entity", "song")
            .addQueryParameter("limit", "10").addQueryParameter("country", country).addQueryParameter("term", term).build(),
    )

    private suspend fun lookup(ids: List<Long>, country: String) = get(
        BASE.toHttpUrl().newBuilder().addPathSegment("lookup").addQueryParameter("id", ids.joinToString(","))
            .addQueryParameter("country", country).build(),
    )

    private suspend fun get(url: HttpUrl): List<TrackDto> {
        val body = withContext(Dispatchers.IO) { http.getString(url.toString()) }
        return try {
            json.decodeFromString(Page.serializer(), body).results.filter { it.trackId != 0L && it.trackName.isNotBlank() }
        } catch (e: SerializationException) {
            throw IOException("Unexpected iTunes response", e)
        }
    }

    @Serializable private class Page(val results: List<TrackDto> = emptyList())

    @Serializable
    private class TrackDto(
        val trackId: Long = 0,
        val trackName: String = "",
        val artistName: String = "",
        val collectionName: String = "",
        val releaseDate: String? = null,
        val trackNumber: Int? = null,
        val discNumber: Int? = null,
        val trackCount: Int? = null,
        val trackTimeMillis: Long? = null,
        val primaryGenreName: String? = null,
        val artworkUrl100: String? = null,
    )

    private companion object {
        const val BASE = "https://itunes.apple.com/"
        const val US = "US"
        const val JAPAN = "JP"
        val LANGUAGE_BY_GENRE = mapOf("J-Pop" to "ja", "Kayokyoku" to "ja", "Enka" to "ja", "K-Pop" to "ko", "Mandopop" to "zh")
    }
}
