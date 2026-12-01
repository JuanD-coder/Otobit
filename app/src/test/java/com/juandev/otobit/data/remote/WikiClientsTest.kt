package com.juandev.otobit.data.remote

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WikiClientsTest {
    @Test fun wikidataClaimsGiveSpotifyYoutubeImageAndSitelinks() {
        val lamp = WikidataClient.parseEntities(resource("wikidata_entity_lamp.json")).single()
        assertEquals("Q24895391", lamp.id)
        assertEquals("https://open.spotify.com/artist/0rFHElzeddB9ymDjgpBENX", lamp.spotifyUrl)
        assertNull(lamp.youtubeMusicUrl)
        assertEquals("Lamp (band)", lamp.sitelinks["enwiki"])
        assertTrue(lamp.musical)
        assertTrue(lamp.imageUrl!!.startsWith("https://commons.wikimedia.org/wiki/Special:FilePath/"))
        assertTrue(lamp.imageUrl!!.endsWith("?width=600"))
        assertFalse(lamp.imageUrl!!.contains(' '))
    }

    @Test fun wikidataToleratesMissingClaimsAndDeprecatedStatements() {
        val body = """{"entities":{"Q1":{"id":"Q1","claims":{"P2397":[
            {"mainsnak":{"snaktype":"value","datavalue":{"value":"OLD","type":"string"}},"rank":"deprecated"},
            {"mainsnak":{"snaktype":"value","datavalue":{"value":"UCnew","type":"string"}},"rank":"normal"}],
            "P1902":[{"mainsnak":{"snaktype":"novalue"},"rank":"normal"}]}},"Q2":{"id":"Q2","missing":""}}}"""
        val a = WikidataClient.parseEntities(body).single()
        assertEquals("https://music.youtube.com/channel/UCnew", a.youtubeMusicUrl)
        assertNull(a.spotifyId)
        assertNull(a.imageUrl)
        assertTrue(a.sitelinks.isEmpty())
    }

    @Test fun anEntityWithoutMusicIdentifiersIsNotMusical() {
        val body = """{"entities":{"Q1":{"id":"Q1","claims":{"P31":[]},"sitelinks":{}}}}"""
        assertFalse(WikidataClient.parseEntities(body).single().musical)
    }

    @Test fun findPrefersTheMusicBrainzIdStatementAndReadsTheEntity() = runTest {
        val web = FakeWeb(
            mapOf(
                "srsearch=haswbstatement" to (200 to """{"query":{"search":[{"title":"Q24895391"}]}}"""),
                "wbgetentities" to (200 to resource("wikidata_entity_lamp.json")),
            ),
        )
        val found = WikidataClient(web.http).find("8bff8d1d-2e87-4b97-9909-2bd3404e92b9", 81875, "Lamp")!!
        assertEquals("Q24895391", found.id)
        assertEquals("haswbstatement:P434=8bff8d1d-2e87-4b97-9909-2bd3404e92b9", web.requests.first().url.queryParameter("srsearch"))
        assertEquals(2, web.requests.size)
    }

    @Test fun findFallsBackToTheDeezerIdThenKeepsOnlyMusicalNameHits() = runTest {
        val web = FakeWeb(
            mapOf(
                "haswbstatement" to (200 to """{"query":{"search":[]}}"""),
                "wbsearchentities" to (200 to """{"search":[{"id":"Q1138737"},{"id":"Q24895391"}]}"""),
                "wbgetentities" to (200 to resource("wikidata_entity_lamp.json")),
            ),
        )
        assertEquals("Q24895391", WikidataClient(web.http).find("mb", 81875, "Lamp")!!.id)
        assertEquals(
            listOf("haswbstatement:P434=mb", "haswbstatement:P2722=81875"),
            web.requests.take(2).map { it.url.queryParameter("srsearch") },
        )
    }

    @Test fun wikipediaIntroKeepsTextTitleAndLanguageUrl() = runTest {
        val web = FakeWeb(mapOf("wikipedia.org/w/api.php" to (200 to resource("wikipedia_extract.json"))))
        val intro = WikipediaClient(web.http).intro("en", "Lamp (band)")!!
        assertTrue(intro.text.startsWith("Lamp (Japanese: "))
        assertEquals("https://en.wikipedia.org/wiki/Lamp_%28band%29", intro.url)
        assertEquals("en", intro.language)
        val q = web.requests.single().url
        assertEquals("1", q.queryParameter("exintro"))
        assertEquals("1", q.queryParameter("explaintext"))
        assertEquals("1", q.queryParameter("redirects"))
        assertEquals("5", q.queryParameter("exsentences"))
    }

    @Test fun aMissingArticleIsNull() = runTest {
        val web = FakeWeb(mapOf("wikipedia.org" to (200 to """{"query":{"pages":{"-1":{"title":"X","missing":""}}}}""")))
        assertNull(WikipediaClient(web.http).intro("es", "X"))
    }
}
