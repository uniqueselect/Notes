package com.unique.select.notes.security

import android.util.Base64
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

object CredentialHasher {
    private const val ITERATIONS = 310_000
    private const val BITS = 256
    fun encode(value: CharArray): String {
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        val spec = PBEKeySpec(value, salt, ITERATIONS, BITS)
        val hash = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        spec.clearPassword()
        return "${Base64.encodeToString(salt, Base64.NO_WRAP)}:${Base64.encodeToString(hash, Base64.NO_WRAP)}"
    }
    fun verify(value: CharArray, encoded: String): Boolean = runCatching {
        val parts = encoded.split(":", limit = 2)
        require(parts.size == 2)
        val salt = Base64.decode(parts[0], Base64.NO_WRAP)
        val expected = Base64.decode(parts[1], Base64.NO_WRAP)
        val spec = PBEKeySpec(value, salt, ITERATIONS, BITS)
        val actual = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        spec.clearPassword()
        java.security.MessageDigest.isEqual(expected, actual)
    }.getOrDefault(false)
}
