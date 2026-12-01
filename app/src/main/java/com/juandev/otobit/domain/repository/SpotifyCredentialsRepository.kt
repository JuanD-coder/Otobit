package com.juandev.otobit.domain.repository

import kotlinx.coroutines.flow.Flow

/** The user's own Spotify developer-app credentials. [toString] never shows the secret. */
data class SpotifyCredentials(val clientId: String, val clientSecret: String) {
    override fun toString() = "SpotifyCredentials(clientId=<redacted>, clientSecret=<redacted>)"
}

enum class SpotifyConnectResult { CONNECTED, INVALID, UNREACHABLE }

/** Optional Spotify link: nothing is stored until Spotify accepts the credentials. */
interface SpotifyCredentialsRepository {
    val connected: Flow<Boolean>

    /** The stored credentials, or null when not connected or when they can no longer be decrypted. */
    suspend fun current(): SpotifyCredentials?

    /** Asks Spotify for a token with [credentials]; stores them (encrypted) only when it is granted. */
    suspend fun connect(credentials: SpotifyCredentials): SpotifyConnectResult

    /** Deletes the stored credentials and the in-memory token. */
    suspend fun disconnect()
}
