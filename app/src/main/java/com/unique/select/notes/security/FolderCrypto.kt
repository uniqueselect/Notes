package com.unique.select.notes.security

import java.util.Base64
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

object FolderCrypto {
    private const val ITERATIONS = 310_000
    private const val KEY_BITS = 256

    fun newSalt(): String = Base64.getEncoder().withoutPadding().encodeToString(ByteArray(16).also { SecureRandom().nextBytes(it) })

    fun deriveKey(password: CharArray, saltText: String): SecretKeySpec {
        val salt = Base64.getDecoder().decode(saltText)
        val spec = PBEKeySpec(password, salt, ITERATIONS, KEY_BITS)
        val key = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        spec.clearPassword()
        return SecretKeySpec(key, "AES")
    }

    fun encrypt(value: String, password: CharArray, saltText: String): String = encrypt(value, deriveKey(password, saltText))

    fun encrypt(value: String, key: SecretKeySpec): String {
        val iv = ByteArray(12).also { SecureRandom().nextBytes(it) }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(128, iv))
        val encrypted = cipher.doFinal(value.toByteArray(Charsets.UTF_8))
        return "enc1:" + Base64.getEncoder().withoutPadding().encodeToString(iv + encrypted)
    }

    fun decrypt(value: String, password: CharArray, saltText: String): String {
        require(value.startsWith("enc1:")) { "The note is not encrypted with a supported folder key." }
        return decrypt(value, deriveKey(password, saltText))
    }

    fun decrypt(value: String, key: SecretKeySpec): String {
        require(value.startsWith("enc1:")) { "The note is not encrypted with a supported folder key." }
        val payload = Base64.getDecoder().decode(value.removePrefix("enc1:"))
        require(payload.size > 12) { "Encrypted note data is damaged." }
        val iv = payload.copyOfRange(0, 12)
        val ciphertext = payload.copyOfRange(12, payload.size)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv))
        return cipher.doFinal(ciphertext).toString(Charsets.UTF_8)
    }
}
