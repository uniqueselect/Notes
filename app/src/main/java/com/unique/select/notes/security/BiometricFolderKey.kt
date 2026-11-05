package com.unique.select.notes.security

import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.security.KeyStore
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Wraps a folder's existing AES data key with an Android Keystore key that requires
 * strong biometric authentication. The returned Cipher must be passed to BiometricPrompt.
 */
object BiometricFolderKey {
    private const val STORE = "AndroidKeyStore"
    private const val TRANSFORMATION = "AES/GCM/NoPadding"

    fun alias(folderId: Long): String = "unique-select-folder-biometric-$folderId"
    fun noteAlias(noteId: Long): String = "unique-select-note-biometric-$noteId"

    fun createEncryptCipher(folderId: Long): Cipher = createEncryptCipherForAlias(alias(folderId))
    fun createNoteEncryptCipher(noteId: Long): Cipher = createEncryptCipherForAlias(noteAlias(noteId))

    fun createEncryptCipherForAlias(keyAlias: String): Cipher {
        val store = KeyStore.getInstance(STORE).apply { load(null) }
        if (store.containsAlias(keyAlias)) {
            val existing = runCatching {
                val key = (store.getEntry(keyAlias, null) as KeyStore.SecretKeyEntry).secretKey
                Cipher.getInstance(TRANSFORMATION).apply { init(Cipher.ENCRYPT_MODE, key) }
            }.getOrNull()
            if (existing != null) return existing
            // Invalidated/undecryptable aliases are replaced only after the caller has
            // verified the folder/note PIN or password.
            store.deleteEntry(keyAlias)
        }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, STORE)
        val builder = KeyGenParameterSpec.Builder(
            keyAlias,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        ).setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setRandomizedEncryptionRequired(true)
            .setUserAuthenticationRequired(true)
            .setInvalidatedByBiometricEnrollment(true)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            builder.setUserAuthenticationParameters(0, KeyProperties.AUTH_BIOMETRIC_STRONG)
        } else {
            @Suppress("DEPRECATION")
            builder.setUserAuthenticationValidityDurationSeconds(-1)
        }
        generator.init(builder.build())
        val key = generator.generateKey()
        return Cipher.getInstance(TRANSFORMATION).apply { init(Cipher.ENCRYPT_MODE, key) }
    }

    fun createDecryptCipher(folderId: Long, wrappedKey: String): Cipher = createDecryptCipherForAlias(alias(folderId), wrappedKey)
    fun createNoteDecryptCipher(noteId: Long, wrappedKey: String): Cipher = createDecryptCipherForAlias(noteAlias(noteId), wrappedKey)

    fun createDecryptCipherForAlias(keyAlias: String, wrappedKey: String): Cipher {
        val packed = Base64.getDecoder().decode(wrappedKey)
        require(packed.size > 12) { "Biometric key data is damaged." }
        val iv = packed.copyOfRange(0, 12)
        val keyStore = KeyStore.getInstance(STORE).apply { load(null) }
        val key = (keyStore.getEntry(keyAlias, null) as? KeyStore.SecretKeyEntry)?.secretKey
            ?: throw IllegalStateException("The biometric key is unavailable. Use the note/folder credential to re-enable biometrics.")
        return Cipher.getInstance(TRANSFORMATION).apply {
            init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv))
        }
    }

    fun wrapDataKey(cipher: Cipher, dataKey: SecretKeySpec): String {
        val encrypted = cipher.doFinal(dataKey.encoded)
        return Base64.getEncoder().withoutPadding().encodeToString(cipher.iv + encrypted)
    }

    fun unwrapDataKey(cipher: Cipher, wrappedKey: String): SecretKeySpec {
        val packed = Base64.getDecoder().decode(wrappedKey)
        require(packed.size > 12) { "Biometric key data is damaged." }
        val plain = cipher.doFinal(packed.copyOfRange(12, packed.size))
        require(plain.size == 32) { "Biometric folder key has an invalid length." }
        return SecretKeySpec(plain, "AES")
    }

    fun delete(folderId: Long) = deleteAlias(alias(folderId))
    fun deleteNote(noteId: Long) = deleteAlias(noteAlias(noteId))
    fun deleteAlias(keyAlias: String) {
        val keyStore = KeyStore.getInstance(STORE).apply { load(null) }
        if (keyStore.containsAlias(keyAlias)) keyStore.deleteEntry(keyAlias)
    }
}
