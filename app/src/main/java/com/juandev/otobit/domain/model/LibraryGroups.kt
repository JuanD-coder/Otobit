package com.juandev.otobit.domain.model

data class Artist(val name: String, val songCount: Int, val artworkUri: String?)

data class Playlist(val id: Long, val name: String, val songCount: Int)

data class Album(val id: Long, val title: String, val artist: String, val songCount: Int, val artworkUri: String?)
