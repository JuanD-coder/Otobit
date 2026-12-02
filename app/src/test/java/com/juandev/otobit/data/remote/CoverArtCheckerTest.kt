package com.juandev.otobit.data.remote

import com.juandev.otobit.core.metadata.MetadataCandidate
import com.juandev.otobit.core.metadata.MetadataIds
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CoverArtCheckerTest {
    private fun web(vararg a: Pair<String, Int>) = FakeWeb(a.associate { it.first to (it.second to "") })

    private val candidate = MetadataCandidate(
        title = "t", artist = "a", album = "al",
        coverUrl = "https://coverartarchive.org/release/rel/front-500", coverUrlLarge = "https://coverartarchive.org/release/rel/front-1200",
        ids = MetadataIds(release = "rel", releaseGroup = "grp"),
    )

    @Test fun headOnTheSmallFront_withTheUserAgent_trueOn200_falseOn404() = runTest {
        val web = web("release/yes/" to 200, "release/no/" to 404)
        val checker = CoverArtChecker(web.http)
        assertEquals(true, checker.exists("https://coverartarchive.org/release/yes/front-250"))
        assertEquals(false, checker.exists("https://coverartarchive.org/release/no/front-250"))
        assertTrue(web.requests.all { it.method == "HEAD" })
        assertEquals("Otobit/1.0 ( https://github.com/JuanD-coder )", web.requests.first().header("User-Agent"))
    }

    @Test fun definitiveAnswersAreCached_butServerErrorsAndOutagesAreNot() = runTest {
        val web = web("release/yes/" to 200, "release/err/" to 503)
        val checker = CoverArtChecker(web.http)
        checker.exists("https://coverartarchive.org/release/yes/front-250")
        checker.exists("https://coverartarchive.org/release/yes/front-250")
        assertEquals(1, web.requests.size)

        assertNull(checker.exists("https://coverartarchive.org/release/err/front-250"))
        assertNull(checker.exists("https://coverartarchive.org/release/err/front-250"))
        assertNull(checker.exists("https://coverartarchive.org/release/gone/front-250")) // outage: IOException
        assertEquals(1 + 2 + 1, web.requests.size)
    }

    @Test fun resolve_keepsTheReleaseCoverWhenItExists() = runTest {
        val resolved = CoverArtChecker(web("release/rel/" to 200).http).resolve(candidate)
        assertEquals(candidate, resolved)
    }

    @Test fun resolve_fallsBackToTheReleaseGroupCover() = runTest {
        val resolved = CoverArtChecker(web("release/rel/" to 404, "release-group/grp/" to 200).http).resolve(candidate)
        assertEquals("https://coverartarchive.org/release-group/grp/front-500", resolved.coverUrl)
        assertEquals("https://coverartarchive.org/release-group/grp/front-1200", resolved.coverUrlLarge)
        assertFalse(resolved.coverUnavailable)
    }

    @Test fun resolve_marksNoCoverWhenNeitherExists() = runTest {
        val resolved = CoverArtChecker(web("release/rel/" to 404, "release-group/grp/" to 404).http).resolve(candidate)
        assertNull(resolved.coverUrl); assertNull(resolved.coverUrlLarge)
        assertTrue(resolved.coverUnavailable)
    }

    @Test fun resolve_leavesTheCandidateAloneWhenTheAnswerIsUnknown_orTheSourceIsNotMusicBrainz() = runTest {
        assertEquals(candidate, CoverArtChecker(web().http).resolve(candidate)) // offline
        assertEquals(candidate, CoverArtChecker(web("release/rel/" to 404, "release-group/grp/" to 503).http).resolve(candidate))
        val deezer = candidate.copy(source = "deezer")
        assertEquals(deezer, CoverArtChecker(web("release/rel/" to 404).http).resolve(deezer))
    }

    @Test fun aRedirectToTheImageIsACover_andIsNotFollowed() = runTest {
        val http = web("release/rel/" to 307).http
        assertEquals(true, CoverArtChecker(http).exists("https://coverartarchive.org/release/rel/front-250"))
        assertEquals(false, CoverArtChecker.quick(http).followRedirects)
        assertTrue(CoverArtChecker.quick(http).callTimeoutMillis in 1..5_000)
    }

    @Test fun aSlowArchiveGetsTimeToSendTheCover() {
        assertTrue(OkHttpCoverDownloader.patient(okhttp3.OkHttpClient()).callTimeoutMillis >= 45_000)
        assertTrue(OkHttpCoverDownloader.patient(okhttp3.OkHttpClient()).readTimeoutMillis >= 30_000)
    }
}
