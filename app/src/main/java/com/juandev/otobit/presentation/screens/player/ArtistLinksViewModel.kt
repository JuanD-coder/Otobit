package com.juandev.otobit.presentation.screens.player

import androidx.lifecycle.ViewModel
import com.juandev.otobit.domain.model.ArtistProfile
import com.juandev.otobit.domain.repository.ArtistProfileRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import javax.inject.Inject

/** Profile links of the playing song's artist, for the player menu's "Open artist on ..." items. */
@HiltViewModel
class ArtistLinksViewModel @Inject constructor(private val profiles: ArtistProfileRepository) : ViewModel() {
    fun profileOf(artist: String?): Flow<ArtistProfile?> = if (artist == null) flowOf(null) else profiles.observe(artist)
}
