package com.juandev.otobit.domain.repository

import kotlinx.coroutines.flow.Flow

/** The user's own Spotify developer-app credentials. [toString] never shows the secret. */
data class SpotifyCredentials(val clientId: String, val clientSecret: String) {
    override fun toString() = "SpotifyCredentials(clientId=<redacted>, clientSecret=<redacted>)"
}

/** [STORE_FAILED]: Spotify accepted the credentials but they could not be stored securely (nothing was saved). */
enum class SpotifyConnectResult { CONNECTED, INVALID, UNREACHABLE, STORE_FAILED }

/** [NEEDS_RECONNECT]: credentials are stored but unusable (key lost, or Spotify rejected them). */
enum class SpotifyStatus { NOT_CONNECTED, CONNECTED, NEEDS_RECONNECT }

/** Optional Spotify link: nothing is stored until Spotify accepts the credentials. */
interface SpotifyCredentialsRepository {
    val status: Flow<SpotifyStatus>

    /** The stored credentials, or null when not connected or when they can no longer be decrypted. */
    suspend fun current(): SpotifyCredentials?

    /** Asks Spotify for a token with [credentials]; stores them (encrypted) only when it is granted. */
    suspend fun connect(credentials: SpotifyCredentials): SpotifyConnectResult

    /** Flags the stored credentials as rejected by Spotify, until the next successful [connect] or [disconnect]. */
    suspend fun markInvalid()

    /** Deletes the stored credentials and the in-memory token. */
    suspend fun disconnect()
}
