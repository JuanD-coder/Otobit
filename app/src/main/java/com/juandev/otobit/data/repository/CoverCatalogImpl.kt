package com.juandev.otobit.data.repository

import com.juandev.otobit.core.metadata.CoverArt
import com.juandev.otobit.core.metadata.CoverOption
import com.juandev.otobit.core.metadata.MetadataCandidate
import com.juandev.otobit.core.metadata.assembleCoverOptions
import com.juandev.otobit.core.metadata.coverOption
import com.juandev.otobit.core.metadata.pixelsOf
import com.juandev.otobit.core.metadata.queryFrom
import com.juandev.otobit.data.remote.CoverArtChecker
import com.juandev.otobit.data.remote.DeezerClient
import com.juandev.otobit.domain.repository.CoverCatalog
import java.io.IOException
import javax.inject.Inject

class CoverCatalogImpl @Inject constructor(
    private val coverArt: CoverArtChecker,
    private val deezer: DeezerClient,
) : CoverCatalog {

    override suspend fun options(candidates: List<MetadataCandidate>, title: String, artist: String?, album: String?): List<CoverOption> {
        // Releases of one album usually share the same picture: one Cover Art Archive tile per release group, and the
        // group's own front only when none of its releases has one.
        val withCover = candidates.filter { it.coverOption() != null }
        val own = withCover.distinctBy { c -> c.ids.releaseGroup?.takeIf { c.source == "musicbrainz" } ?: c.coverOption()!!.fullUrl }
            .mapNotNull { it.coverOption() }
        val coveredGroups = withCover.filter { it.source == "musicbrainz" }.mapNotNull { it.ids.releaseGroup }.toSet()
        val groups = candidates.filter { it.source == "musicbrainz" }.mapNotNull { c -> c.ids.releaseGroup?.let { it to c.album } }
            .distinctBy { it.first }.filter { it.first !in coveredGroups }
        val groupFronts = groups.mapNotNull { (id, albumName) ->
            if (coverArt.exists(CoverArt.releaseGroup(id, 250)) != true) return@mapNotNull null
            CoverOption(CoverArt.releaseGroup(id, 500), CoverArt.releaseGroup(id, 1200), "caa", 1200, albumName.ifBlank { title })
        }
        val q = queryFrom(title, artist, album)
        val text = listOfNotNull(q.artist, q.album ?: q.title).joinToString(" ")
        var failure: IOException? = null
        val deezerCovers = try {
            deezer.searchAlbums(text).map { CoverOption(it.thumb, it.full, "deezer", pixelsOf(it.full), it.title) }
        } catch (e: IOException) {
            failure = e
            emptyList()
        }
        val all = assembleCoverOptions(own + groupFronts + deezerCovers)
        // A Deezer failure behind some Cover Art Archive tiles is not an error; with nothing to show it is.
        if (all.isEmpty() && failure != null) throw failure
        return all
    }
}
