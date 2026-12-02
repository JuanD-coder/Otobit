package com.juandev.otobit.data.remote

import com.juandev.otobit.core.metadata.DzAlbumDetail
import com.juandev.otobit.core.metadata.DzTrack
import com.juandev.otobit.core.metadata.DzTrackDetail
import com.juandev.otobit.core.metadata.MatchScorer
import com.juandev.otobit.domain.model.artistKey
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

/** A Deezer album search hit: [thumb] to show, [full] (cover_xl, else cover_big) to download. */
data class DzAlbumCover(val title: String, val artist: String, val thumb: String, val full: String)

/** The artist found on Deezer: [imageUrl] is null when Deezer only has its blank placeholder. */
data class DeezerArtist(
    val id: Long,
    val imageUrl: String?,
    /** Sings the songs it was asked with; otherwise only its name says so. */
    val proven: Boolean = false,
    val name: String = "",
    val fans: Int = 0,
)

/**
 * Keyless Deezer search (about 50 requests per 5 s allowed; a screen opening makes 3 or 4, so no throttle).
 * Network and format problems surface as [IOException].
 */
@Singleton
class DeezerClient @Inject constructor(private val http: OkHttpClient) {
    private val json = Json { ignoreUnknownKeys = true }

    /**
     * The artist whose name equals [name] after normalization; a partial match is never accepted. Among namesakes, the one
     * who sings one of [titles], else the one with more fans.
     */
    suspend fun findArtist(name: String, titles: List<String> = emptyList()): DeezerArtist? {
        val namesakes = searchArtists(name).filter { artistKey(it.name) == artistKey(name) }
        if (namesakes.size > 1) {
            val singer = singerOf(name, titles)
            if (singer != null) {
                // A failure is told: the most popular namesake is known to be somebody else.
                return (namesakes.firstOrNull { it.id == singer } ?: artist(singer)).copy(proven = true)
            }
        }
        return namesakes.maxByOrNull { it.fans }
    }

    /** Artists for a free-text [query], Deezer's order. */
    suspend fun searchArtists(query: String): List<DeezerArtist> {
        val url = BASE.toHttpUrl().newBuilder().addPathSegments("search/artist")
            .addQueryParameter("q", query).addQueryParameter("limit", "25").build()
        return decode(get(url.toString()), DzArtistPage.serializer()).data.map { it.toModel() }
    }

    /**
     * The artist called [name] who sings most of [titles]; null when no title says. A failed title search is skipped,
     * unless the others say nothing: then nobody knows, which is not the same as no one.
     */
    suspend fun singerOf(name: String, titles: List<String>): Long? {
        var failure: IOException? = null
        val singers = titles.take(MAX_TITLES).flatMap { title ->
            // A second try: one hiccup would leave the artist unknown until tomorrow.
            val found = try { searchTracks(title, name) } catch (e: IOException) {
                try { searchTracks(title, name) } catch (again: IOException) { failure = again; emptyList() }
            }
            found.filter { artistKey(it.artist) == artistKey(name) && sameTitle(it.title, title) }.map { it.artistId }.distinct()
        }
        return singers.groupingBy { it }.eachCount().maxByOrNull { it.value }?.key ?: failure?.let { throw it }
    }

    suspend fun artist(id: Long): DeezerArtist = decode(get("${BASE}artist/$id"), DzArtistDto.serializer()).toModel()

    private fun sameTitle(a: String, b: String) = MatchScorer.normalize(a) == MatchScorer.normalize(b)

    private fun DzArtistDto.toModel() = DeezerArtist(id, usableImage(pictureXl, pictureBig), name = name, fans = fans)

    /** [language] is the one Deezer should name the songs in, where it knows their name in it. */
    suspend fun searchTracks(title: String, artist: String?, language: String? = null): List<DzTrack> {
        // Plain words: Deezer's artist:"" track:"" filters stopped matching even exact names (2026-12). The scorer sorts out the noise.
        val q = listOfNotNull(artist?.takeIf { it.isNotBlank() }, title).joinToString(" ")
        val url = BASE.toHttpUrl().newBuilder().addPathSegment("search")
            .addQueryParameter("q", q).addQueryParameter("limit", "10").build()
        return decode(get(url.toString(), language), DzTrackPage.serializer()).data.map {
            DzTrack(it.id, it.title, it.duration, it.artist?.name.orEmpty(), it.album?.id ?: 0, it.album?.title.orEmpty(), it.album?.coverBig, it.album?.coverXl, it.artist?.id ?: 0)
        }
    }

    /** Albums matching a free-text [query]; hits whose cover is Deezer's blank placeholder are dropped. */
    suspend fun searchAlbums(query: String): List<DzAlbumCover> {
        val url = BASE.toHttpUrl().newBuilder().addPathSegments("search/album")
            .addQueryParameter("q", query).addQueryParameter("limit", "6").build()
        return decode(get(url.toString()), DzAlbumPage.serializer()).data.mapNotNull {
            val xl = it.coverXl?.takeIf { u -> !u.contains("/cover//") }
            val big = it.coverBig?.takeIf { u -> !u.contains("/cover//") }
            if (xl == null && big == null) null else DzAlbumCover(it.title, it.artist?.name.orEmpty(), big ?: xl!!, xl ?: big!!)
        }
    }

    /** Year of the album's release date, or null when unknown. */
    suspend fun releaseYear(albumId: Long): Int? {
        val date = decode(get("${BASE}album/$albumId"), DzAlbumDto.serializer()).releaseDate
        return date?.take(4)?.toIntOrNull()?.takeIf { it > 0 }
    }

    /** Disc, position, release date and ISRC of one track. */
    suspend fun trackDetail(trackId: Long): DzTrackDetail {
        val t = decode(get("${BASE}track/$trackId"), DzTrackDetailDto.serializer())
        return DzTrackDetail(t.id, t.diskNumber, t.trackPosition, t.releaseDate, t.isrc)
    }

    /** Genres, label, type, release date, artist and size of one album. */
    suspend fun albumDetail(albumId: Long): DzAlbumDetail {
        val a = decode(get("${BASE}album/$albumId"), DzAlbumDetailDto.serializer())
        return DzAlbumDetail(a.genres.data.map { it.name }, a.releaseDate, a.label, a.recordType, a.artist?.name, a.nbTracks)
    }

    private suspend fun get(url: String, language: String? = null) = withContext(Dispatchers.IO) { http.getString(url, language) }

    private fun <T> decode(body: String, s: kotlinx.serialization.KSerializer<T>): T = try {
        json.decodeFromString(s, body)
    } catch (e: SerializationException) {
        throw IOException("Unexpected Deezer response", e)
    }

    internal companion object {
        const val BASE = "https://api.deezer.com/"
        const val MAX_TITLES = 3

        /** picture_xl, else picture_big, only on dzcdn.net and never Deezer's blank "/artist//" placeholder. */
        fun usableImage(vararg urls: String?): String? = urls.firstOrNull { u ->
            u != null && !u.contains("/artist//") && u.toHttpUrlOrNull()?.let { it.isHttps && (it.host == "dzcdn.net" || it.host.endsWith(".dzcdn.net")) } == true
        }
    }
}

@Serializable internal data class DzArtistPage(val data: List<DzArtistDto> = emptyList())

@Serializable
internal data class DzArtistDto(
    val id: Long,
    val name: String = "",
    @SerialName("picture_big") val pictureBig: String? = null,
    @SerialName("picture_xl") val pictureXl: String? = null,
    @SerialName("nb_fan") val fans: Int = 0,
)

@Serializable private data class DzTrackPage(val data: List<DzTrackDto> = emptyList())

@Serializable
private data class DzTrackDto(
    val id: Long,
    val title: String = "",
    val duration: Long = 0,
    val artist: DzNameDto? = null,
    val album: DzAlbumRefDto? = null,
)

@Serializable private data class DzAlbumPage(val data: List<DzAlbumHitDto> = emptyList())

@Serializable
private data class DzAlbumHitDto(
    val title: String = "",
    val artist: DzNameDto? = null,
    @SerialName("cover_big") val coverBig: String? = null,
    @SerialName("cover_xl") val coverXl: String? = null,
)

@Serializable private data class DzNameDto(val name: String = "", val id: Long = 0)

@Serializable
private data class DzAlbumRefDto(
    val id: Long = 0,
    val title: String = "",
    @SerialName("cover_big") val coverBig: String? = null,
    @SerialName("cover_xl") val coverXl: String? = null,
)

@Serializable private data class DzAlbumDto(@SerialName("release_date") val releaseDate: String? = null)

@Serializable
private data class DzTrackDetailDto(
    val id: Long = 0,
    @SerialName("disk_number") val diskNumber: Int? = null,
    @SerialName("track_position") val trackPosition: Int? = null,
    @SerialName("release_date") val releaseDate: String? = null,
    val isrc: String? = null,
)

@Serializable
private data class DzAlbumDetailDto(
    val genres: DzGenrePage = DzGenrePage(),
    @SerialName("release_date") val releaseDate: String? = null,
    val label: String? = null,
    @SerialName("record_type") val recordType: String? = null,
    val artist: DzNameDto? = null,
    @SerialName("nb_tracks") val nbTracks: Int? = null,
)

@Serializable private data class DzGenrePage(val data: List<DzNameDto> = emptyList())
