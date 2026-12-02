package com.juandev.otobit.data.remote

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

/** What Wikidata knows about an artist. [sitelinks] is keyed by site ("enwiki", "eswiki"). */
data class WikidataArtist(
    val id: String,
    val spotifyId: String?,
    val youtubeChannelId: String?,
    val imageFile: String?,
    val sitelinks: Map<String, String>,
    /** Has an identifier only musical artists carry (MusicBrainz, Spotify, YouTube channel, Deezer). */
    val musical: Boolean,
    val deezerId: Long? = null,
    /** Found by an identifier that is sure to be the artist's, not by its name or through a guessed id. */
    val exact: Boolean = false,
    val mbId: String? = null,
    val name: String = "",
) {
    val spotifyUrl get() = spotifyId?.let { "https://open.spotify.com/artist/$it" }
    val youtubeMusicUrl get() = youtubeChannelId?.let { "https://music.youtube.com/channel/$it" }

    /** Commons picture scaled to 600 px wide. */
    val imageUrl get() = imageFile?.let {
        "https://commons.wikimedia.org/wiki/Special:FilePath/" + java.net.URLEncoder.encode(it, "UTF-8").replace("+", "%20") + "?width=600"
    }
}

/** Keyless Wikidata API. Network and format problems surface as [IOException]. */
@Singleton
class WikidataClient @Inject constructor(private val http: OkHttpClient) {
    private val json = Json { ignoreUnknownKeys = true }

    /**
     * The artist's entity: through its MusicBrainz id, then its Deezer id (exact identifier statements), and only
     * then by name, keeping the first hit that is a musical artist ("Lamp" alone also names lamps and a gene), one with a
     * Wikipedia article in [language] first.
     */
    suspend fun find(mbArtistId: String?, deezerId: Long?, name: String, language: String? = null, deezerSure: Boolean = false): WikidataArtist? {
        val byId = listOfNotNull(mbArtistId?.let { "P434=$it" to true }, deezerId?.let { "P2722=$it" to deezerSure })
        for ((statement, sure) in byId) {
            val hit = searchIds("haswbstatement:$statement", "query").firstOrNull() ?: continue
            entities(listOf(hit)).firstOrNull()?.let { return it.copy(exact = sure) }
        }
        val artists = search(name)
        return artists.firstOrNull { language != null && "${language}wiki" in it.sitelinks } ?: artists.firstOrNull()
    }

    /** Musical artists for a [name], Wikidata's order. */
    suspend fun search(name: String): List<WikidataArtist> {
        val ids = searchIds(name, "entities").take(NAME_CANDIDATES)
        return if (ids.isEmpty()) emptyList() else entities(ids).filter { it.musical }
    }

    private suspend fun searchIds(search: String, mode: String): List<String> {
        val b = API.toHttpUrl().newBuilder().addQueryParameter("format", "json")
        if (mode == "query") b.addQueryParameter("action", "query").addQueryParameter("list", "search").addQueryParameter("srsearch", search)
        else b.addQueryParameter("action", "wbsearchentities").addQueryParameter("search", search)
            .addQueryParameter("language", "en").addQueryParameter("limit", NAME_CANDIDATES.toString())
        val body = parse { json.parseToJsonElement(get(b.build().toString())).jsonObject }
        return parse {
            if (mode == "query") body["query"]!!.jsonObject["search"]!!.jsonArray.map { it.jsonObject["title"]!!.jsonPrimitive.content }
            else body["search"]!!.jsonArray.map { it.jsonObject["id"]!!.jsonPrimitive.content }
        }
    }

    private suspend fun entities(ids: List<String>): List<WikidataArtist> {
        val url = API.toHttpUrl().newBuilder().addQueryParameter("action", "wbgetentities")
            .addQueryParameter("ids", ids.joinToString("|")).addQueryParameter("props", "claims|sitelinks|labels")
            .addQueryParameter("format", "json").build()
        return parse { parseEntities(get(url.toString())) }
    }

    private suspend fun get(url: String) = withContext(Dispatchers.IO) { http.getString(url) }

    private inline fun <T> parse(block: () -> T): T = try {
        block()
    } catch (e: SerializationException) {
        throw IOException("Unexpected Wikidata response", e)
    } catch (e: IllegalArgumentException) {
        throw IOException("Unexpected Wikidata response", e)
    } catch (e: NullPointerException) {
        throw IOException("Unexpected Wikidata response", e)
    }

    internal companion object {
        const val API = "https://www.wikidata.org/w/api.php"
        const val NAME_CANDIDATES = 7

        /** The wbgetentities answer as artists, in the order of the response. */
        fun parseEntities(body: String): List<WikidataArtist> {
            val entities = Json.parseToJsonElement(body).jsonObject["entities"]?.jsonObject ?: return emptyList()
            return entities.values.map { it.jsonObject }.filter { "missing" !in it }.map { e ->
                val claims = e["claims"]?.jsonObject ?: JsonObject(emptyMap())
                val spotify = claims.string("P1902")
                val youtube = claims.string("P2397")
                WikidataArtist(
                    id = e["id"]!!.jsonPrimitive.content,
                    spotifyId = spotify,
                    youtubeChannelId = youtube,
                    imageFile = claims.string("P18"),
                    sitelinks = e["sitelinks"]?.jsonObject?.mapValues { it.value.jsonObject["title"]!!.jsonPrimitive.content }.orEmpty(),
                    musical = listOf("P434", "P1902", "P2397", "P2722").any { it in claims },
                    deezerId = claims.string("P2722")?.toLongOrNull(),
                    mbId = claims.string("P434"),
                    name = (e["labels"] as? JsonObject)?.let { l -> l["en"] ?: l.values.firstOrNull() }?.jsonObject?.get("value")?.jsonPrimitive?.contentOrNull.orEmpty(),
                )
            }
        }

        /** First non-deprecated string value of a property (preferred rank wins when several are listed). */
        private fun JsonObject.string(property: String): String? {
            val statements = (get(property) as? JsonArray) ?: return null
            val usable = statements.map { it.jsonObject }.filter { it["rank"]?.jsonPrimitive?.contentOrNull != "deprecated" }
            val best = usable.firstOrNull { it["rank"]?.jsonPrimitive?.contentOrNull == "preferred" } ?: usable.firstOrNull()
            return (best?.get("mainsnak")?.jsonObject?.get("datavalue")?.jsonObject?.get("value") as? JsonElement)
                ?.let { runCatching { it.jsonPrimitive.contentOrNull }.getOrNull() }
        }
    }
}
