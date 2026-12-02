package com.juandev.otobit.data.local.datastore

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.juandev.otobit.data.security.SecretCipher
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

/** Its own file (`datastore/acoustid_key.preferences_pb`); the ciphertext is useless on another device. */
private val Context.acoustIdStore: DataStore<Preferences> by preferencesDataStore(name = "acoustid_key")

/** The user's AcoustID API key, stored only as [SecretCipher] ciphertext. An unreadable key is no key. */
@Singleton
class AcoustIdKeyStore internal constructor(
    private val store: DataStore<Preferences>,
    private val cipher: SecretCipher,
) {
    @Inject constructor(@ApplicationContext context: Context, cipher: SecretCipher) : this(context.acoustIdStore, cipher)

    val hasKey: Flow<Boolean> = store.data.catch { emit(emptyPreferences()) }.map { decryptOrNull(it[KEY]) != null }

    suspend fun key(): String? {
        val prefs = try { store.data.first() } catch (e: IOException) { return null }
        return decryptOrNull(prefs[KEY])
    }

    /** Null or blank removes the key. */
    suspend fun set(key: String?) {
        val clean = key?.trim()?.takeIf { it.isNotEmpty() }
        if (clean == null) store.edit { it.remove(KEY) } else {
            val encrypted = cipher.encrypt(clean)
            store.edit { it[KEY] = encrypted }
        }
    }

    private fun decryptOrNull(stored: String?): String? = try {
        stored?.let(cipher::decrypt)?.takeIf { it.isNotBlank() }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        null
    }

    private companion object { val KEY = stringPreferencesKey("key") }
}
