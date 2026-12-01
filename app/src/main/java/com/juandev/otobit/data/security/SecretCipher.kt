package com.juandev.otobit.data.security

/** Encrypts small secrets for storage. [decrypt] throws [java.security.GeneralSecurityException] for a wrong key or tampered text. */
interface SecretCipher {
    fun encrypt(plain: String): String
    fun decrypt(stored: String): String
}
