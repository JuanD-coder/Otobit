package com.juandev.otobit.core.external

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

/** Opens [platform]'s app searching for the song; falls back to its website in a Custom Tab. */
fun openOnPlatform(context: Context, platform: MusicPlatform, artist: String?, title: String) {
    val query = listOfNotNull(artist, title).joinToString(" ")
    val appIntent = Intent(Intent.ACTION_VIEW, appSearchUri(platform, query).toUri()).apply {
        if (platform == MusicPlatform.YOUTUBE_MUSIC) setPackage(YOUTUBE_MUSIC_PACKAGE)
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    try {
        context.startActivity(appIntent)
    } catch (e: ActivityNotFoundException) {
        // No app and no browser either: nothing can open the search, so the tap does nothing.
        runCatching {
            CustomTabsIntent.Builder().setShowTitle(true).build().launchUrl(context, webSearchUri(platform, query).toUri())
        }
    }
}
