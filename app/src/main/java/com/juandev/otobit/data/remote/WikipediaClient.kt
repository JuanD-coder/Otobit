package com.juandev.otobit.data.remote

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

/** Intro of a Wikipedia article ([text] is plain text, CC BY-SA); [url] is the article it came from. */
data class WikipediaIntro(val text: String, val url: String, val language: String)

/** Keyless Wikipedia API. Network and format problems surface as [IOException]. */
@Singleton
class WikipediaClient @Inject constructor(private val http: OkHttpClient) {

    /** The first five sentences of [title] in [language], or null when the article is missing or empty. */
    suspend fun intro(language: String, title: String): WikipediaIntro? {
        val url = "https://$language.wikipedia.org/w/api.php".toHttpUrl().newBuilder()
            .addQueryParameter("action", "query").addQueryParameter("prop", "extracts")
            .addQueryParameter("exintro", "1").addQueryParameter("explaintext", "1")
            .addQueryParameter("exsentences", "5").addQueryParameter("redirects", "1")
            .addQueryParameter("titles", title).addQueryParameter("format", "json").build()
        val body = withContext(Dispatchers.IO) { http.getString(url.toString()) }
        val page = try { parseIntro(body) } catch (e: SerializationException) { throw IOException("Unexpected Wikipedia response", e) }
        return page?.let { (shownTitle, text) -> WikipediaIntro(text, articleUrl(language, shownTitle), language) }
    }

    internal companion object {
        /** (title, extract) of the first page that has text. */
        fun parseIntro(body: String): Pair<String, String>? {
            val pages = Json.parseToJsonElement(body).jsonObject["query"]?.jsonObject?.get("pages")?.jsonObject ?: return null
            return pages.values.map { it.jsonObject }.firstNotNullOfOrNull { p ->
                val text = p["extract"]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() } ?: return@firstNotNullOfOrNull null
                (p["title"]?.jsonPrimitive?.contentOrNull ?: return@firstNotNullOfOrNull null) to text
            }
        }

        fun articleUrl(language: String, title: String) =
            "https://$language.wikipedia.org/wiki/" + java.net.URLEncoder.encode(title.replace(' ', '_'), "UTF-8").replace("+", "%20")
    }
}
