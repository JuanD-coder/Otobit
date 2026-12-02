package com.juandev.otobit.data.remote

import java.util.concurrent.TimeUnit
import com.juandev.otobit.core.metadata.CoverArt
import com.juandev.otobit.core.metadata.MetadataCandidate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Asks the Cover Art Archive whether a front cover exists, so the app never offers one that then fails to download.
 * A HEAD on the 250 px front; definitive answers are cached for the session. The archive redirects to a slow image host
 * when there is a cover, so the redirect itself is the answer.
 */
@Singleton
class CoverArtChecker @Inject constructor(http: OkHttpClient) {
    private val http = quick(http)
    private val cache = ConcurrentHashMap<String, Boolean>()

    /** True/false when the archive answered; null when it could not be asked (offline, 5xx, rate limit): not cached. */
    suspend fun exists(url: String): Boolean? {
        cache[url]?.let { return it }
        val answer = withContext(Dispatchers.IO) {
            try {
                http.newCall(Request.Builder().url(url).head().header("User-Agent", MusicBrainzClient.USER_AGENT).build()).execute()
                    .use { r -> when { r.isSuccessful || r.isRedirect -> true; r.code == 404 -> false; else -> null } }
            } catch (e: IOException) {
                null
            }
        }
        if (answer != null) cache[url] = answer
        return answer
    }

    /**
     * A MusicBrainz candidate with a cover that exists: its release's, else its release group's, else marked
     * [MetadataCandidate.coverUnavailable]. Unchanged when the answer is unknown, or for other sources.
     */
    suspend fun resolve(c: MetadataCandidate): MetadataCandidate {
        if (c.source != "musicbrainz") return c
        val release = c.ids.release
        val group = c.ids.releaseGroup
        if (release != null) {
            when (exists(CoverArt.release(release, 250))) {
                true -> return c
                null -> return c
                false -> Unit
            }
        }
        if (group != null) {
            when (exists(CoverArt.releaseGroup(group, 250))) {
                true -> return c.copy(coverUrl = CoverArt.releaseGroup(group, 500), coverUrlLarge = CoverArt.releaseGroup(group, 1200))
                null -> return c
                false -> Unit
            }
        }
        return c.copy(coverUrl = null, coverUrlLarge = null, coverUnavailable = true)
    }

    internal companion object {
        fun quick(http: OkHttpClient): OkHttpClient = http.newBuilder().followRedirects(false).callTimeout(5, TimeUnit.SECONDS).build()
    }
}
