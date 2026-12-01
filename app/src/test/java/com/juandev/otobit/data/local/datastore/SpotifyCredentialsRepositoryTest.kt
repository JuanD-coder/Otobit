package com.juandev.otobit.data.local.datastore

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.juandev.otobit.data.remote.SpotifyAuth
import com.juandev.otobit.data.remote.SpotifyWeb
import com.juandev.otobit.data.security.SecretCipher
import com.juandev.otobit.domain.repository.SpotifyConnectResult
import com.juandev.otobit.domain.repository.SpotifyCredentials
import com.juandev.otobit.domain.repository.SpotifyStatus
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import kotlinx.coroutines.flow.flowOf
import java.io.IOException
import java.security.ProviderException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.security.GeneralSecurityException
import java.util.Base64

/** Reversible stand-in for the Keystore cipher (which only runs on a device: see KeystoreCipherTest). */
private class FakeCipher : SecretCipher {
    var broken = false
    var encryptFails: Throwable? = null
    var decryptFails: Throwable? = null
    override fun encrypt(plain: String): String {
        encryptFails?.let { throw it }
        return Base64.getEncoder().encodeToString("enc:$plain".reversed().toByteArray())
    }
    override fun decrypt(stored: String): String {
        decryptFails?.let { throw it }
        if (broken) throw GeneralSecurityException("wrong key")
        return String(Base64.getDecoder().decode(stored)).reversed().removePrefix("enc:")
    }
}

class SpotifyCredentialsRepositoryTest {
    @get:Rule val tmp = TemporaryFolder()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    @After fun tearDown() = scope.cancel()

    private val creds = SpotifyCredentials("fake-client-id", "fake-client-secret")
    private val cipher = FakeCipher()
    private lateinit var file: File

    private fun repo(web: SpotifyWeb): SpotifyCredentialsRepositoryImpl {
        file = File(tmp.root, "spotify_credentials.preferences_pb")
        return SpotifyCredentialsRepositoryImpl(PreferenceDataStoreFactory.create(scope = scope) { file }, cipher, SpotifyAuth(web.http, { 0L }))
    }

    private val noApi = arrayOf(Triple(200, "{}", null as String?))

    @Test fun rejectedCredentialsAreNotSaved() = runTest {
        val r = repo(SpotifyWeb(*noApi, tokenCode = 401))
        assertEquals(SpotifyConnectResult.INVALID, r.connect(creds))
        assertNull(r.current())
        assertEquals(SpotifyStatus.NOT_CONNECTED, r.status.first())
        assertFalse(file.exists() && file.length() > 0)
    }

    @Test fun anUnreachableSpotifyIsNotAnInvalidSaveEither() = runTest {
        val r = repo(SpotifyWeb(*noApi, tokenCode = 503))
        assertEquals(SpotifyConnectResult.UNREACHABLE, r.connect(creds))
        assertNull(r.current())
    }

    @Test fun grantedCredentialsAreStoredOnlyAsCiphertextAndReadBack() = runTest {
        val r = repo(SpotifyWeb(*noApi))
        assertEquals(SpotifyConnectResult.CONNECTED, r.connect(creds))
        assertEquals(SpotifyStatus.CONNECTED, r.status.first())
        assertEquals(creds, r.current())
        val bytes = String(file.readBytes(), Charsets.ISO_8859_1)
        assertFalse(bytes.contains("fake-client-id"))
        assertFalse(bytes.contains("fake-client-secret"))
        assertFalse(bytes.contains("fake-token"))
    }

    @Test fun disconnectDeletesTheCredentialsAndTheTokenInMemory() = runTest {
        val web = SpotifyWeb(*noApi)
        val auth = SpotifyAuth(web.http, { 0L })
        file = File(tmp.root, "s.preferences_pb")
        val r = SpotifyCredentialsRepositoryImpl(PreferenceDataStoreFactory.create(scope = scope) { file }, cipher, auth)
        r.connect(creds)
        auth.bearer(creds)
        assertEquals(1, web.tokenRequests.size) // connect's token is cached
        r.disconnect()
        assertNull(r.current())
        assertEquals(SpotifyStatus.NOT_CONNECTED, r.status.first())
        auth.bearer(creds)
        assertEquals(2, web.tokenRequests.size) // the cached token was dropped
    }

    @Test fun credentialsThatCannotBeDecryptedCountAsNotConnected() = runTest {
        val r = repo(SpotifyWeb(*noApi))
        r.connect(creds)
        cipher.broken = true
        assertNull(r.current())
    }

    @Test fun anyDecryptFailureCountsAsNotConnectedForTheCaller() = runTest {
        val r = repo(SpotifyWeb(*noApi))
        r.connect(creds)
        for (failure in listOf(ProviderException("keystore"), RuntimeException("wrapped"), java.security.KeyStoreException("ks"))) {
            cipher.decryptFails = failure
            assertNull(r.current())
        }
    }

    @Test fun aCancellationDuringDecryptIsNotSwallowed() = runTest {
        val r = repo(SpotifyWeb(*noApi))
        r.connect(creds)
        cipher.decryptFails = kotlinx.coroutines.CancellationException("cancelled")
        try { r.current(); org.junit.Assert.fail() } catch (e: kotlinx.coroutines.CancellationException) { }
    }

    @Test fun aKeystoreFailureWhileSavingIsAFailureResultAndStoresNothing() = runTest {
        val r = repo(SpotifyWeb(*noApi))
        for (failure in listOf(GeneralSecurityException("g"), ProviderException("p"), RuntimeException("r"))) {
            cipher.encryptFails = failure
            assertEquals(SpotifyConnectResult.STORE_FAILED, r.connect(creds))
            assertNull(r.current())
            assertEquals(SpotifyStatus.NOT_CONNECTED, r.status.first())
            assertFalse(file.exists() && file.length() > 0)
        }
    }

    @Test fun aDataStoreFailureWhileSavingIsAFailureResult() = runTest {
        val failing = object : DataStore<Preferences> {
            override val data = flowOf(emptyPreferences())
            override suspend fun updateData(transform: suspend (Preferences) -> Preferences): Preferences = throw IOException("disk full")
        }
        val r = SpotifyCredentialsRepositoryImpl(failing, cipher, SpotifyAuth(SpotifyWeb(*noApi).http, { 0L }))
        assertEquals(SpotifyConnectResult.STORE_FAILED, r.connect(creds))
    }

    @Test fun keysThatCannotBeDecryptedNeedAReconnectAndAGoodConnectClearsIt() = runTest {
        val r = repo(SpotifyWeb(*noApi))
        r.connect(creds)
        cipher.broken = true
        assertEquals(SpotifyStatus.NEEDS_RECONNECT, r.status.first())
        cipher.broken = false
        assertEquals(SpotifyStatus.CONNECTED, r.status.first())
        r.markInvalid() // the last token request said the credentials are wrong
        assertEquals(SpotifyStatus.NEEDS_RECONNECT, r.status.first())
        assertEquals(SpotifyConnectResult.CONNECTED, r.connect(creds))
        assertEquals(SpotifyStatus.CONNECTED, r.status.first())
        r.markInvalid()
        r.disconnect()
        assertEquals(SpotifyStatus.NOT_CONNECTED, r.status.first())
    }
}
