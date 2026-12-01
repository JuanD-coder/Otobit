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
import androidx.datastore.preferences.core.emptyPreferences
import com.juandev.otobit.domain.repository.SpotifyStatus
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.first
import java.io.IOException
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

    private val rejected = MutableStateFlow(false)

    override val status: Flow<SpotifyStatus> = combine(store.data.catch { emit(emptyPreferences()) }, rejected) { prefs, bad ->
        val id = prefs[ID]
        val secret = prefs[SECRET]
        when {
            id == null || secret == null -> SpotifyStatus.NOT_CONNECTED
            bad || decryptOrNull(id, secret) == null -> SpotifyStatus.NEEDS_RECONNECT
            else -> SpotifyStatus.CONNECTED
        }
    }.flowOn(Dispatchers.IO)

    override suspend fun current(): SpotifyCredentials? {
        val prefs = try { store.data.first() } catch (e: IOException) { return null }
        return decryptOrNull(prefs[ID] ?: return null, prefs[SECRET] ?: return null)
    }

    /** Any Keystore failure (wrong or lost key, provider errors) is the same as not connected. */
    private fun decryptOrNull(id: String, secret: String): SpotifyCredentials? = try {
        SpotifyCredentials(cipher.decrypt(id), cipher.decrypt(secret))
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        null
    }

    override suspend fun connect(credentials: SpotifyCredentials): SpotifyConnectResult {
        try {
            auth.verify(credentials)
        } catch (e: InvalidSpotifyCredentialsException) {
            return SpotifyConnectResult.INVALID
        } catch (e: IOException) {
            return SpotifyConnectResult.UNREACHABLE
        }
        try {
            // Both values are encrypted before the single atomic edit, so a failure stores nothing.
            val encryptedId = cipher.encrypt(credentials.clientId)
            val encryptedSecret = cipher.encrypt(credentials.clientSecret)
            store.edit { it[ID] = encryptedId; it[SECRET] = encryptedSecret }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            return SpotifyConnectResult.STORE_FAILED
        }
        rejected.value = false
        return SpotifyConnectResult.CONNECTED
    }

    override suspend fun markInvalid() { rejected.value = true }

    override suspend fun disconnect() {
        store.edit { it.clear() }
        rejected.value = false
        auth.forget()
    }

    private companion object {
        val ID = stringPreferencesKey("client_id_enc")
        val SECRET = stringPreferencesKey("client_secret_enc")
    }
}
