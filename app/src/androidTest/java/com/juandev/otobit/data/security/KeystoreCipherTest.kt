package com.juandev.otobit.data.security

import android.util.Base64
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Test
import org.junit.runner.RunWith
import java.security.GeneralSecurityException

@RunWith(AndroidJUnit4::class)
class KeystoreCipherTest {
    private val a = KeystoreCipher("otobit_test_key_a")
    private val b = KeystoreCipher("otobit_test_key_b")

    @After fun cleanUp() { a.deleteKey(); b.deleteKey() }

    @Test fun roundTripReturnsTheSecretAndHidesIt() {
        val stored = a.encrypt("fake-secret-value")
        assertEquals("fake-secret-value", a.decrypt(stored))
        assertFalse(stored.contains("fake-secret"))
        assertFalse(String(Base64.decode(stored, Base64.NO_WRAP), Charsets.ISO_8859_1).contains("fake-secret"))
    }

    @Test fun everyEncryptionUsesAFreshIv() = assertNotEquals(a.encrypt("same"), a.encrypt("same"))

    @Test(expected = GeneralSecurityException::class)
    fun aDifferentKeyCannotDecrypt() { b.decrypt(a.encrypt("fake-secret-value")) }

    @Test(expected = GeneralSecurityException::class)
    fun tamperedCiphertextIsRejected() {
        val raw = Base64.decode(a.encrypt("fake-secret-value"), Base64.NO_WRAP)
        raw[raw.size - 1] = (raw[raw.size - 1].toInt() xor 1).toByte()
        a.decrypt(Base64.encodeToString(raw, Base64.NO_WRAP))
    }

    @Test(expected = GeneralSecurityException::class)
    fun aDeletedKeyLosesTheData() {
        val stored = a.encrypt("fake-secret-value")
        a.deleteKey()
        a.decrypt(stored) // a new key is generated: the old ciphertext is unreadable
    }
}
