package com.juandev.otobit.data.local.datastore

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.juandev.otobit.data.remote.InvalidSpotifyCredentialsException
import com.juandev.otobit.data.remote.SpotifyAuth
import com.juandev.otobit.data.security.SecretCipher
import com.juandev.otobit.domain.repository.SpotifyConnectResult
import com.juandev.otobit.domain.repository.SpotifyCredentials
import com.juandev.otobit.domain.repository.SpotifyCredentialsRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.io.IOException
import java.security.GeneralSecurityException
import javax.inject.Inject
import javax.inject.Singleton

/** Its own file (`datastore/spotify_credentials.preferences_pb`) so backup rules can exclude exactly it. */
private val Context.spotifyStore: DataStore<Preferences> by preferencesDataStore(name = SPOTIFY_STORE_NAME)

internal const val SPOTIFY_STORE_NAME = "spotify_credentials"

/** Client id and secret are stored only as [SecretCipher] ciphertext; the access token never leaves memory. */
@Singleton
class SpotifyCredentialsRepositoryImpl internal constructor(
    private val store: DataStore<Preferences>,
    private val cipher: SecretCipher,
    private val auth: SpotifyAuth,
) : SpotifyCredentialsRepository {

    @Inject constructor(@ApplicationContext context: Context, cipher: SecretCipher, auth: SpotifyAuth) :
        this(context.spotifyStore, cipher, auth)

    override val connected: Flow<Boolean> = store.data.map { it[ID] != null && it[SECRET] != null }

    override suspend fun current(): SpotifyCredentials? {
        val prefs = try { store.data.first() } catch (e: IOException) { return null }
        val id = prefs[ID] ?: return null
        val secret = prefs[SECRET] ?: return null
        return try {
            SpotifyCredentials(cipher.decrypt(id), cipher.decrypt(secret))
        } catch (e: GeneralSecurityException) {
            null // key lost (reinstall, restore): same as not connected
        } catch (e: IllegalArgumentException) {
            null
        }
    }

    override suspend fun connect(credentials: SpotifyCredentials): SpotifyConnectResult {
        try {
            auth.verify(credentials)
        } catch (e: InvalidSpotifyCredentialsException) {
            return SpotifyConnectResult.INVALID
        } catch (e: IOException) {
            return SpotifyConnectResult.UNREACHABLE
        }
        val encryptedId = cipher.encrypt(credentials.clientId)
        val encryptedSecret = cipher.encrypt(credentials.clientSecret)
        store.edit { it[ID] = encryptedId; it[SECRET] = encryptedSecret }
        return SpotifyConnectResult.CONNECTED
    }

    override suspend fun disconnect() {
        store.edit { it.clear() }
        auth.forget()
    }

    private companion object {
        val ID = stringPreferencesKey("client_id_enc")
        val SECRET = stringPreferencesKey("client_secret_enc")
    }
}
