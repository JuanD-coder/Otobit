package com.juandev.otobit.domain.model

data class Artist(val name: String, val songCount: Int, val artworkUri: String?)

data class Album(val id: Long, val title: String, val artist: String, val songCount: Int, val artworkUri: String?)
