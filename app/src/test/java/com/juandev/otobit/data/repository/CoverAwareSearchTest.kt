package com.juandev.otobit.data.repository

import com.juandev.otobit.core.metadata.preferAvailableCovers
import com.juandev.otobit.data.remote.CoverArtChecker
import com.juandev.otobit.data.remote.DeezerClient
import com.juandev.otobit.data.remote.FakeWeb
import com.juandev.otobit.data.remote.MusicBrainzClient
import com.juandev.otobit.data.remote.resource
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CoverAwareSearchTest {
    private fun repo(vararg caa: Pair<String, Int>): MetadataSearchRepositoryImpl {
        val answers = mapOf("musicbrainz.org" to (200 to resource("musicbrainz_recordings.json"))) + caa.associate { it.first to (it.second to "") }
        val web = FakeWeb(answers)
        return MetadataSearchRepositoryImpl(MusicBrainzClient(web.http, { 0L }, {}), DeezerClient(web.http), CoverArtChecker(web.http), com.juandev.otobit.presentation.fakeSpotifyClient(web.http), com.juandev.otobit.data.remote.ITunesClient(web.http))
    }

    @Test fun releasesWithoutArtGetTheGroupCover_orNoCover_andTheListKeepsTheCoverPreference() = runTest {
        val found = repo(
            "release/a7f1552d-f6ee-4a5c-852c-fe9ef21a5238/" to 404, "release-group/39537fe8-db17-3f8d-86c0-e0e0e5218b35/" to 200,
            "release/693f0e0e-881a-4cdc-8368-b51a6285861c/" to 404, "release-group/c7c64359-1645-43bc-a159-c40407f8b58c/" to 404,
        ).search("Yume Utsutsu", "Arbol", null, 397_000)

        val first = found.first { it.ids.release == "a7f1552d-f6ee-4a5c-852c-fe9ef21a5238" }
        assertEquals("https://coverartarchive.org/release-group/39537fe8-db17-3f8d-86c0-e0e0e5218b35/front-1200", first.coverUrlLarge)
        val second = found.first { it.ids.release == "693f0e0e-881a-4cdc-8368-b51a6285861c" }
        assertTrue(second.coverUnavailable)
        assertNotNull(found.firstOrNull { !it.coverUnavailable })
        assertEquals(found, preferAvailableCovers(found))
        assertTrue(!found.first().coverUnavailable)
    }
}
