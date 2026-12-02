package com.juandev.otobit.data.local.datastore

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.juandev.otobit.data.security.SecretCipher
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

class AcoustIdKeyStoreTest {
    @get:Rule val tmp = TemporaryFolder()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    @After fun tearDown() = scope.cancel()

    private class FakeCipher : SecretCipher {
        var broken = false
        override fun encrypt(plain: String) = "enc:" + plain.reversed()
        override fun decrypt(stored: String): String {
            if (broken) throw GeneralSecurityException("wrong key")
            return stored.removePrefix("enc:").reversed()
        }
    }

    private val cipher = FakeCipher()
    private lateinit var file: File
    private fun store(): AcoustIdKeyStore {
        file = File(tmp.root, "acoustid_key.preferences_pb")
        return AcoustIdKeyStore(PreferenceDataStoreFactory.create(scope = scope) { file }, cipher)
    }

    @Test fun storesTheKeyEncryptedAndReadsItBack() = runTest {
        val s = store()
        assertFalse(s.hasKey.first())
        s.set("  fake-acoustid-key ")
        assertEquals("fake-acoustid-key", s.key())
        assertTrue(s.hasKey.first())
        assertFalse(String(file.readBytes(), Charsets.ISO_8859_1).contains("fake-acoustid-key"))
    }

    @Test fun blankOrNullRemovesTheKey() = runTest {
        val s = store()
        s.set("fake-acoustid-key")
        s.set("   ")
        assertNull(s.key())
        s.set("fake-acoustid-key")
        s.set(null)
        assertFalse(s.hasKey.first())
    }

    @Test fun anUnreadableKeyIsNoKey() = runTest {
        val s = store()
        s.set("fake-acoustid-key")
        cipher.broken = true
        assertNull(s.key())
        assertFalse(s.hasKey.first())
    }
}
