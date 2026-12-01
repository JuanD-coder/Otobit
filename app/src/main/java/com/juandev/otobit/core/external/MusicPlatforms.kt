package com.juandev.otobit.core.external

import android.app.SearchManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import androidx.browser.customtabs.CustomTabsIntent
import androidx.core.net.toUri
import java.net.URLEncoder

/** Streaming apps the playing song can be looked up in, to add it to a playlist there. */
enum class MusicPlatform(val label: String) {
    SPOTIFY("Spotify"),
    YOUTUBE_MUSIC("YouTube Music"),
}

private const val YOUTUBE_MUSIC_PACKAGE = "com.google.android.apps.youtube.music"
private const val SPOTIFY_PACKAGE = "com.spotify.music"

private val MusicPlatform.packageName
    get() = when (this) {
        MusicPlatform.SPOTIFY -> SPOTIFY_PACKAGE
        MusicPlatform.YOUTUBE_MUSIC -> YOUTUBE_MUSIC_PACKAGE
    }

/** One way of opening a search; [openOnPlatform] tries them in order until one resolves. */
sealed interface SearchAttempt {
    /** The app's own ACTION_SEARCH, which receives the query text (deep links are often opened without it). */
    data class AppSearch(val packageName: String, val query: String) : SearchAttempt
    data class Link(val uri: String, val packageName: String?) : SearchAttempt
    data class Web(val uri: String) : SearchAttempt
}

fun searchAttempts(platform: MusicPlatform, query: String): List<SearchAttempt> = listOf(
    SearchAttempt.AppSearch(platform.packageName, query.trim()),
    SearchAttempt.Link(appSearchUri(platform, query), YOUTUBE_MUSIC_PACKAGE.takeIf { platform == MusicPlatform.YOUTUBE_MUSIC }),
    SearchAttempt.Web(webSearchUri(platform, query)),
)

private fun encode(query: String) = URLEncoder.encode(query.trim(), Charsets.UTF_8.name()).replace("+", "%20")

/** Link that opens the platform's own app on a search for [query]. */
fun appSearchUri(platform: MusicPlatform, query: String): String = when (platform) {
    MusicPlatform.SPOTIFY -> "spotify:search:" + encode(query)
    MusicPlatform.YOUTUBE_MUSIC -> "https://music.youtube.com/search?q=" + encode(query)
}

/** Same search on the platform's website, used when its app is not installed. */
fun webSearchUri(platform: MusicPlatform, query: String): String = when (platform) {
    MusicPlatform.SPOTIFY -> "https://open.spotify.com/search/" + encode(query)
    MusicPlatform.YOUTUBE_MUSIC -> "https://music.youtube.com/search?q=" + encode(query)
}

/** Opens [platform]'s app on a search for the song; falls back to its app link, then its website in a Custom Tab. */
fun openOnPlatform(context: Context, platform: MusicPlatform, artist: String?, title: String) {
    val query = listOfNotNull(artist, title).joinToString(" ")
    for (attempt in searchAttempts(platform, query)) {
        val opened = try {
            when (attempt) {
                is SearchAttempt.AppSearch -> context.startActivity(
                    Intent(Intent.ACTION_SEARCH).setPackage(attempt.packageName)
                        .putExtra(SearchManager.QUERY, attempt.query)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
                is SearchAttempt.Link -> context.startActivity(
                    Intent(Intent.ACTION_VIEW, attempt.uri.toUri()).apply {
                        attempt.packageName?.let(::setPackage)
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                )
                is SearchAttempt.Web -> CustomTabsIntent.Builder().setShowTitle(true).build().launchUrl(context, attempt.uri.toUri())
            }
            true
        } catch (e: ActivityNotFoundException) {
            false
        }
        if (opened) return
    }
    // Nothing (app, link handler or browser) can open the search: the tap does nothing.
}

/**
 * Opens a known profile [url] (an artist page): in the platform's app when it is installed, else in a Custom Tab.
 * Without a url the app's search for [artist] opens instead, which is the best that can be done without an id.
 */
fun openArtistOnPlatform(context: Context, platform: MusicPlatform, artist: String, url: String?) {
    if (url == null) return openOnPlatform(context, platform, artist, "")
    try {
        context.startActivity(
            Intent(Intent.ACTION_VIEW, url.toUri()).setPackage(platform.packageName).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    } catch (e: ActivityNotFoundException) {
        try {
            CustomTabsIntent.Builder().setShowTitle(true).build().launchUrl(context, url.toUri())
        } catch (e: ActivityNotFoundException) {
            // No app and no browser: the tap does nothing.
        }
    }
}
