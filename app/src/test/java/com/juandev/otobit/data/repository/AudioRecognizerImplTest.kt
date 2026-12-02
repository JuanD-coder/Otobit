package com.juandev.otobit.data.repository

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.juandev.otobit.data.audio.AudioFingerprinter
import com.juandev.otobit.data.local.datastore.AcoustIdKeyStore
import com.juandev.otobit.data.remote.AcoustIdClient
import com.juandev.otobit.data.security.SecretCipher
import com.juandev.otobit.domain.repository.RecognitionResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.runTest
import okhttp3.FormBody
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException

class AudioRecognizerImplTest {
    @get:Rule val tmp = TemporaryFolder()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    @After fun tearDown() = scope.cancel()

    private val cipher = object : SecretCipher {
        override fun encrypt(plain: String) = "enc:$plain"
        override fun decrypt(stored: String) = stored.removePrefix("enc:")
    }

    private var answer: () -> Pair<Int, String> = { 200 to """{"status":"ok","results":[]}""" }
    private var sentForm: Map<String, String> = emptyMap()
    private var fingerprint: suspend (String) -> String = { "FP-$it" }

    private fun recognizer(): AudioRecognizerImpl {
        val http = OkHttpClient.Builder().addInterceptor { chain ->
            val form = chain.request().body as FormBody
            sentForm = (0 until form.size).associate { form.name(it) to form.value(it) }
            val (code, body) = answer()
            Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(code).message("x")
                .body(body.toResponseBody("application/json".toMediaType())).build()
        }.build()
        val keys = AcoustIdKeyStore(PreferenceDataStoreFactory.create(scope = scope) { File(tmp.root, "k.preferences_pb") }, cipher)
        return AudioRecognizerImpl(keys, AudioFingerprinter { fingerprint(it) }, AcoustIdClient(http, { 0L }, { }, AcoustIdClient.URL))
    }

    @Test fun withoutAKeyNothingIsDecodedOrSent() = runTest {
        fingerprint = { error("must not decode") }
        assertEquals(RecognitionResult.NoKey, recognizer().recognize("content://x", 200_000))
    }

    @Test fun matchesComeBackAndTheLookupCarriesKeyFingerprintAndWholeSongSeconds() = runTest {
        answer = { 200 to """{"status":"ok","results":[{"score":0.9,"recordings":[{"id":"r1","title":"T"}]}]}""" }
        val r = recognizer().apply { setKey("fake-key") }
        val result = r.recognize("content://song/1", 215_900) as RecognitionResult.Found
        assertEquals("r1", result.matches.single().recordingId)
        assertEquals("fake-key", sentForm["client"]); assertEquals("FP-content://song/1", sentForm["fingerprint"])
        assertEquals("215", sentForm["duration"])
    }

    @Test fun noMatchIsNotFound() = runTest {
        assertEquals(RecognitionResult.NotFound, recognizer().apply { setKey("k") }.recognize("u", 1000))
    }

    @Test fun rejectedKeyOfflineAndOtherFailuresMapToTheirResult() = runTest {
        val r = recognizer().apply { setKey("k") }
        answer = { 400 to """{"status":"error","error":{"code":4,"message":"invalid API key"}}""" }
        assertEquals(RecognitionResult.InvalidKey, r.recognize("u", 1000))
        answer = { throw IOException("down") }
        assertEquals(RecognitionResult.Offline, r.recognize("u", 1000))
        answer = { 500 to "oops" }
        assertTrue(r.recognize("u", 1000) is RecognitionResult.Failed)
    }

    @Test fun anUnreadableFileIsFailedAndNeverReachesTheNetwork() = runTest {
        fingerprint = { throw IOException("Audio too short") }
        answer = { error("must not be called") }
        assertTrue(recognizer().apply { setKey("k") }.recognize("u", 1000) is RecognitionResult.Failed)
    }
}
