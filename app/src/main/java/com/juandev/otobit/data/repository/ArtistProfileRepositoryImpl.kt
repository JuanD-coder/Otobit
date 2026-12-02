package com.juandev.otobit.data.repository

import android.content.Context
import com.juandev.otobit.core.lyrics.containsKana
import com.juandev.otobit.core.metadata.containsHan
import com.juandev.otobit.core.metadata.countryOf
import com.juandev.otobit.core.metadata.languageOf
import com.juandev.otobit.core.metadata.queryFrom
import com.juandev.otobit.core.metadata.searchTitle
import com.juandev.otobit.data.files.copyToFileAtomically
import com.juandev.otobit.data.local.db.ArtistProfileDao
import com.juandev.otobit.data.local.db.ArtistProfileEntity
import com.juandev.otobit.data.local.db.SongDao
import com.juandev.otobit.data.local.db.SongEntity
import com.juandev.otobit.data.local.db.SongMetadataDao
import com.juandev.otobit.data.local.db.SongMetadataEntity
import com.juandev.otobit.domain.model.ArtistCandidate
import com.juandev.otobit.domain.model.ArtistSearch
import java.util.Collections
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import com.juandev.otobit.data.remote.DeezerClient
import com.juandev.otobit.data.remote.MusicBrainzClient
import com.juandev.otobit.data.remote.SpotifyClient
import com.juandev.otobit.data.remote.WikidataClient
import com.juandev.otobit.data.remote.WikipediaClient
import com.juandev.otobit.data.remote.download
import com.juandev.otobit.domain.model.ArtistAbout
import com.juandev.otobit.domain.model.ArtistProfile
import com.juandev.otobit.domain.model.PROFILE_STALE_AFTER_MS
import com.juandev.otobit.domain.model.artistKey
import com.juandev.otobit.domain.model.profileNeedsRefresh
import com.juandev.otobit.domain.repository.ArtistProfileRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import java.io.File
import java.io.IOException
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Profiles live in artist_profile (image path, links, ids, timestamp); the Wikipedia intro, which has no column,
 * sits next to the image as `artists/<name>.about.json`. Images are `artists/<name>-<millis>.jpg`: a new name per
 * download so the image loader never serves a stale cache entry, and the previous file is deleted.
 */
@Singleton
class ArtistProfileRepositoryImpl internal constructor(
    private val dao: ArtistProfileDao,
    private val overlays: SongMetadataDao,
    private val deezer: DeezerClient,
    private val spotify: SpotifyClient,
    private val wikidata: WikidataClient,
    private val wikipedia: WikipediaClient,
    private val http: OkHttpClient,
    private val dir: File,
    private val languages: () -> List<String>,
    private val now: () -> Long,
    private val musicBrainz: MusicBrainzClient = MusicBrainzClient(http),
    /** The stored songs shown under an artist. */
    private val songsOf: suspend (String) -> List<SongEntity> = { emptyList() },
) : ArtistProfileRepository {

    @Inject
    constructor(
        dao: ArtistProfileDao,
        overlays: SongMetadataDao,
        deezer: DeezerClient,
        spotify: SpotifyClient,
        wikidata: WikidataClient,
        wikipedia: WikipediaClient,
        http: OkHttpClient,
        musicBrainz: MusicBrainzClient,
        songs: SongDao,
        @ApplicationContext context: Context,
    ) : this(
        dao, overlays, deezer, spotify, wikidata, wikipedia, http, File(context.filesDir, "artists"),
        { listOf(Locale.getDefault().language, "en").distinct() }, System::currentTimeMillis,
        musicBrainz, { songs.observeByArtist(it).first() },
    )

    private val json = Json { ignoreUnknownKeys = true }
    /** One lookup per artist at a time; different artists may run together. */
    private val gates = ConcurrentHashMap<String, Mutex>()

    override fun observe(artistName: String): Flow<ArtistProfile?> =
        dao.observe(artistKey(artistName)).map { e ->
            e?.let { ArtistProfile(it.imagePath, it.spotifyUrl, it.youtubeMusicUrl, readAbout(it.artistKey), it.updatedAt) }
        }.flowOn(Dispatchers.IO)

    override suspend fun refreshIfStale(artistName: String): Boolean {
        if (artistName.isBlank() || artistName == UNKNOWN_ARTIST) return true
        val key = artistKey(artistName)
        return gates.computeIfAbsent(key) { Mutex() }.withLock {
            val old = dao.observe(key).first()
            val songs = songsOf(artistName)
            val edits = overlays.observeAll().first().associateBy { it.songId }
            val mine = edits.values.filter { o -> o.artist?.let(::artistKey) == key || songs.any { it.id == o.songId } }
            // A language or an identity chosen since then may name another artist; a failed lookup still waits its day.
            val news = old != null && now() - old.updatedAt < PROFILE_STALE_AFTER_MS - RETRY_AFTER_MS &&
                mine.any { (it.language != null || it.mbArtistId != null) && it.updatedAt > old.updatedAt }
            if (!news && !profileNeedsRefresh(old?.updatedAt, now())) return@withLock true
            var failed = false
            suspend fun <T> attempt(block: suspend () -> T): T? = try {
                block()
            } catch (e: IOException) {
                failed = true
                null
            }

            val titles = titlesOf(songs, edits, artistName)
            val language = languageOf(songs, edits)
            val named = attempt { deezer.findArtist(artistName, titles) }
            // Without a song that says who it is, the language does: the artist of that country.
            // A stored id may come from another language, so it only counts while there is none, or while nobody can say better.
            val picked = old?.takeIf { it.picked }
            // The user chose somebody no service could name: only the songs and edits say who, never a guess by name.
            val unnamed = picked != null && picked.wikidataId == null
            val country = countryOf(language)?.takeIf { named?.proven != true && !unnamed }
            val chosenId = mostCommon(mine.map { it.mbArtistId })
            val ofCountry = country?.takeIf { chosenId == null }?.let { c -> attempt { listOfNotNull(musicBrainz.findArtist(artistName, c)) } }
            val mbId = chosenId ?: picked?.mbArtistId ?: ofCountry?.firstOrNull() ?: old?.mbArtistId?.takeIf { language == null || (country != null && ofCountry == null) }
            val wd = attempt { wikidata.find(mbId, named?.id, artistName, language, deezerSure = named?.proven == true) }
                ?.takeUnless { picked?.wikidataId != null && it.id != picked.wikidataId || unnamed && !it.exact }
            val known = wd?.takeIf { it.exact }
            val dz = known?.deezerId?.takeIf { named?.proven != true && it != named?.id && it != 0L }?.let { id -> attempt { deezer.artist(id).copy(proven = true) } } ?: named
            // Only when the user connected Spotify; otherwise no Spotify request is made.
            val sp = spotify.credentials()?.let { c ->
                val byName = if (unnamed) null else attempt { spotify.findArtist(artistName, c) }
                known?.spotifyId?.takeIf { it != byName?.id }?.let { id -> attempt { spotify.artist(id) } } ?: byName
            }
            val sameAsWikidata = sp != null && sp.id == known?.spotifyId
            val imageUrl = sp?.imageUrl?.takeIf { sameAsWikidata } ?: dz?.imageUrl?.takeIf { dz.proven } ?: sp?.imageUrl ?: dz?.imageUrl ?: wd?.imageUrl
            // It was somebody else: nothing of theirs stays, once everything else is here (a failure tries again tomorrow).
            val other = old?.wikidataId != null && known != null && old.wikidataId != known.id && !old.picked
            // The user's own choice stays; and during an outage a guess by name never replaces a picture that is there.
            val guess = !sameAsWikidata && dz?.proven != true && known == null
            val image = imageUrl?.takeUnless { old?.imagePath != null && (old.picked || failed && (guess || other)) }?.let { url -> attempt { downloadImage(key, url) } }
            val about = wd?.let { w ->
                languages().firstNotNullOfOrNull { lang ->
                    w.sitelinks["${lang}wiki"]?.let { title -> attempt { wikipedia.intro(lang, title) } }
                }
            }
            val kept = old?.takeIf { !other || failed }
            if (about != null) writeAbout(key, ArtistAbout(about.text, about.url, about.language))
            // Incomplete: keep what was found and look again in a day, not in a month.
            val stamp = if (failed) now() - PROFILE_STALE_AFTER_MS + RETRY_AFTER_MS else now()
            dao.upsert(
                ArtistProfileEntity(
                    artistKey = key,
                    imagePath = image ?: kept?.imagePath,
                    spotifyUrl = picked?.spotifyUrl ?: sp?.url ?: wd?.spotifyUrl ?: kept?.spotifyUrl,
                    youtubeMusicUrl = picked?.youtubeMusicUrl ?: wd?.youtubeMusicUrl ?: kept?.youtubeMusicUrl,
                    mbArtistId = mbId,
                    wikidataId = if (other && failed) old?.wikidataId else wd?.id ?: old?.wikidataId,
                    updatedAt = stamp,
                    picked = old?.picked == true,
                )
            )
            // Only now, so a stop in between never leaves the row pointing at a deleted file.
            if (other && !failed && about == null) withContext(Dispatchers.IO) { aboutFile(key).delete() }
            removeOtherImages(key, old, image ?: kept?.imagePath)
            !failed
        }
    }

    override suspend fun stale(names: List<String>): List<String> {
        val known = dao.observeAll().first().associateBy { it.artistKey }
        val lastEdit = overlays.observeAll().first().filter { it.language != null || it.mbArtistId != null }.maxOfOrNull { it.updatedAt } ?: 0
        return names.filter { it.isNotBlank() && it != UNKNOWN_ARTIST }.filter { name ->
            val p = known[artistKey(name)]
            p == null || profileNeedsRefresh(p.updatedAt, now()) || p.updatedAt < lastEdit
        }
    }

    override suspend fun search(query: String, artistName: String): ArtistSearch = coroutineScope {
        val songs = songsOf(artistName)
        val edits = overlays.observeAll().first().associateBy { it.songId }
        val titles = titlesOf(songs, edits, artistName)
        val failed = Collections.synchronizedSet(LinkedHashSet<String>())
        val country = countryOf(languageOf(songs, edits))
        var asked = if (country == null) 2 else 3
        fun <T> ask(service: String, block: suspend () -> T): Deferred<T?> = async {
            try { block() } catch (e: IOException) { failed += service; null }
        }
        val dz = ask(DEEZER) { deezer.searchArtists(query) }
        val singer = ask(DEEZER) { deezer.singerOf(query, titles) }
        val wd = ask(WIKIDATA) { wikidata.search(query) }
        val mb = ask(MUSICBRAINZ) { country?.let { musicBrainz.findArtist(query, it) } }
        val creds = spotify.credentials()
        val sp = creds?.let { c -> asked++; ask(SPOTIFY) { spotify.searchArtists(query, c) } }
        ArtistSearch(
            voteArtists(query, dz.await().orEmpty(), sp?.await().orEmpty(), wd.await().orEmpty(), singer.await(), mb.await()),
            failed = failed.toList(),
            offline = failed.size == asked,
        )
    }

    override suspend fun usePicture(artistName: String, choice: ArtistCandidate): Boolean {
        val key = artistKey(artistName)
        return gates.computeIfAbsent(key) { Mutex() }.withLock {
            val old = dao.observe(key).first()
            val image = try { downloadImage(key, choice.imageUrl) } catch (e: IOException) { return@withLock false }
            // Without an id in common it may be somebody else: what was stored could be the mistake being corrected.
            val same = old != null && (
                choice.wikidataId != null && choice.wikidataId == old.wikidataId ||
                    choice.mbArtistId != null && choice.mbArtistId == old.mbArtistId ||
                    choice.spotifyUrl != null && choice.spotifyUrl == old.spotifyUrl
                )
            dao.upsert(
                ArtistProfileEntity(
                    key, image,
                    choice.spotifyUrl ?: old?.spotifyUrl?.takeIf { same }, choice.youtubeMusicUrl ?: old?.youtubeMusicUrl?.takeIf { same },
                    choice.mbArtistId ?: old?.mbArtistId?.takeIf { same }, choice.wikidataId ?: old?.wikidataId?.takeIf { same },
                    // The next refresh brings the intro of the artist just chosen.
                    updatedAt = if (same) old?.updatedAt ?: 0 else 0, picked = true,
                ),
            )
            if (!same) withContext(Dispatchers.IO) { aboutFile(key).delete() }
            removeOtherImages(key, old, image)
            true
        }
    }

    /** Romaji titles first: Deezer knows Japanese songs by them. */
    private fun titlesOf(songs: List<SongEntity>, edits: Map<Long, SongMetadataEntity>, artistName: String): List<String> =
        songs.flatMap { listOfNotNull(edits[it.id]?.title, it.title) }.distinct().sortedBy { containsKana(it) || containsHan(it) }
            .map { searchTitle(queryFrom(it, artistName).title) }

    private fun languageOf(songs: List<SongEntity>, edits: Map<Long, SongMetadataEntity>): String? =
        mostCommon(songs.map { s -> edits[s.id].let { o -> o?.language ?: languageOf(o?.title, s.title, o?.album, s.album) } })

    private fun <T : Any> mostCommon(values: List<T?>): T? = values.filterNotNull().groupingBy { it }.eachCount().maxByOrNull { it.value }?.key

    private suspend fun removeOtherImages(key: String, old: ArtistProfileEntity?, keep: String?) = withContext(Dispatchers.IO) {
        old?.imagePath?.takeIf { it != keep }?.let { File(it).delete() }
        dir.listFiles { f -> f.name.startsWith("${fileName(key)}-") && f.name.endsWith(".jpg") && f.path != keep }?.forEach { it.delete() }
    }

    private suspend fun downloadImage(key: String, url: String): String = withContext(Dispatchers.IO) {
        val name = fileName(key)
        val target = File(dir, "$name-${now()}.jpg")
        http.download(url, target)
        target.path
    }

    private fun aboutFile(key: String) = File(dir, "${fileName(key)}.about.json")

    private fun readAbout(key: String): ArtistAbout? = runCatching {
        json.decodeFromString(AboutFile.serializer(), aboutFile(key).readText()).let { ArtistAbout(it.text, it.url, it.language) }
    }.getOrNull()

    private suspend fun writeAbout(key: String, about: ArtistAbout) = withContext(Dispatchers.IO) {
        dir.mkdirs()
        val text = json.encodeToString(AboutFile.serializer(), AboutFile(about.text, about.url, about.language))
        try {
            text.byteInputStream().copyToFileAtomically(aboutFile(key))
        } catch (e: IOException) {
            // The intro is a nicety: without the file the About card is just not shown.
        }
    }

    @Serializable
    private data class AboutFile(val text: String, val url: String, val language: String)

    internal companion object {
        private const val UNKNOWN_ARTIST = "<unknown>"
        const val RETRY_AFTER_MS = 24L * 60 * 60 * 1000

        /** A file-system safe, collision-resistant name for an artistKey (keys can hold any script). */
        fun fileName(key: String): String =
            key.filter { it in 'a'..'z' || it in '0'..'9' }.take(24) + "-" + Integer.toHexString(key.hashCode())
    }
}
