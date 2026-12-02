package com.juandev.otobit.data.repository

import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.Dispatchers
import com.juandev.otobit.data.local.db.SongEntity
import com.juandev.otobit.data.local.db.SongMetadataDao
import com.juandev.otobit.data.local.db.SongMetadataEntity
import com.juandev.otobit.data.local.db.toOverlay
import com.juandev.otobit.data.local.db.toSongData
import com.juandev.otobit.domain.model.MetadataOverlay
import com.juandev.otobit.domain.model.SongData
import com.juandev.otobit.domain.model.withOverlay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map

internal fun Flow<List<SongMetadataEntity>>.byId(): Flow<Map<Long, MetadataOverlay>> =
    map { rows -> rows.associate { it.songId to it.toOverlay() } }

/** Songs with the user's overrides applied; keeps the order of the source query. */
internal fun Flow<List<SongEntity>>.withOverlays(dao: SongMetadataDao): Flow<List<SongData>> =
    combine(this, dao.observeAll().byId()) { songs, overlays -> songs.map { it.toSongData().withOverlay(overlays[it.id]) } }
        .flowOn(Dispatchers.Default)
