package com.juandev.otobit.domain.model

import android.net.Uri
import android.os.Parcelable
import kotlinx.parcelize.Parcelize

@Parcelize
data class SongData (
    val id: Long,
    val title: String,
    val artist: String,
    val displayName: String,
    val data: String,
    val duration: Int,
    val uri: Uri,
    val artworkImgUri: Uri?
): Parcelable