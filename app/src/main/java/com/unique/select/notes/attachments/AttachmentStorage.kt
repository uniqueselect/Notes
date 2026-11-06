package com.unique.select.notes.attachments

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.io.ByteArrayOutputStream
import java.io.File
import java.security.KeyStore
import android.security.keystore.KeyPermanentlyInvalidatedException
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Stores local identification images encrypted at rest with an app-scoped Android Keystore key. */
object AttachmentStorage {
    private const val KEY_ALIAS = "unique-select-attachment-master-v1"
    private val MAGIC = "USNIMG1".toByteArray(Charsets.US_ASCII)
    private const val IV_SIZE = 12

    private fun masterKey(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        val existing = (store.getEntry(KEY_ALIAS, null) as? KeyStore.SecretKeyEntry)?.secretKey
        if (existing != null) {
            try {
                Cipher.getInstance("AES/GCM/NoPadding").init(Cipher.ENCRYPT_MODE, existing)
                return existing
            } catch (error: Exception) {
                var cause: Throwable? = error
                var invalidated = false
                while (cause != null) {
                    if (cause is KeyPermanentlyInvalidatedException) { invalidated = true; break }
                    cause = cause.cause
                }
                if (!invalidated) throw error
                // Preserve old ciphertext, rotate only the alias for future writes.
                store.deleteEntry(KEY_ALIAS)
                android.util.Log.e("AttachmentStorage", "Attachment key was invalidated; new attachments will use a replacement key. Previously encrypted attachments may need to be reattached.", error)
            }
        }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(
            KeyGenParameterSpec.Builder(KEY_ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setRandomizedEncryptionRequired(true)
                .build()
        )
        return generator.generateKey()
    }

    private fun encryptBytes(plain: ByteArray): ByteArray {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, masterKey())
        val encrypted = cipher.doFinal(plain)
        return MAGIC + cipher.iv + encrypted
    }

    private fun decryptBytes(stored: ByteArray): ByteArray {
        if (stored.size < MAGIC.size + IV_SIZE + 16 || !stored.copyOfRange(0, MAGIC.size).contentEquals(MAGIC)) return stored
        val iv = stored.copyOfRange(MAGIC.size, MAGIC.size + IV_SIZE)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, masterKey(), GCMParameterSpec(128, iv))
        return cipher.doFinal(stored.copyOfRange(MAGIC.size + IV_SIZE, stored.size))
    }

    /** Decrypts a stored attachment directly to a destination file to avoid loading large files into heap memory. */
    fun copyPlainTo(path: String?, destination: File): Long {
        require(!path.isNullOrBlank()) { "Attachment path is missing." }
        val source = File(path)
        require(source.isFile) { "Attachment is unavailable." }
        destination.parentFile?.mkdirs()
        source.inputStream().buffered().use { input ->
            val prefix = ByteArray(MAGIC.size)
            val read = input.read(prefix)
            destination.outputStream().buffered().use { output ->
                if (read == MAGIC.size && prefix.contentEquals(MAGIC)) {
                    val iv = ByteArray(IV_SIZE)
                    var offset = 0
                    while (offset < IV_SIZE) {
                        val count = input.read(iv, offset, IV_SIZE - offset)
                        if (count < 0) break
                        offset += count
                    }
                    require(offset == IV_SIZE) { "Attachment header is corrupt." }
                    val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                    cipher.init(Cipher.DECRYPT_MODE, masterKey(), GCMParameterSpec(128, iv))
                    javax.crypto.CipherInputStream(input, cipher).use { decrypted -> decrypted.copyTo(output, DEFAULT_BUFFER_SIZE) }
                } else {
                    if (read > 0) output.write(prefix, 0, read)
                    input.copyTo(output, DEFAULT_BUFFER_SIZE)
                }
            }
        }
        return destination.length()
    }

    fun readPlainBytes(path: String?): ByteArray? = path?.takeIf { it.isNotBlank() }?.let { value ->
        runCatching {
            val file = File(value).takeIf { it.isFile } ?: return@runCatching null
            val stored = file.readBytes()
            if (stored.size >= MAGIC.size && stored.copyOfRange(0, MAGIC.size).contentEquals(MAGIC)) decryptBytes(stored)
            else {
                // One-time, transparent migration of attachments created by pre-v1.6 builds.
                runCatching { file.writeBytes(encryptBytes(stored)) }
                stored
            }
        }.getOrNull()
    }

    fun migrateLegacyFiles(context: Context): Int {
        val directory = File(context.filesDir, "attachments")
        val files = directory.listFiles()?.filter { it.isFile }.orEmpty()
        var migrated = 0
        var failures = 0
        files.forEach { file ->
            try {
                val stored = file.readBytes()
                if (stored.size < MAGIC.size || !stored.copyOfRange(0, MAGIC.size).contentEquals(MAGIC)) {
                    file.writeBytes(encryptBytes(stored))
                    migrated++
                }
            } catch (error: Exception) {
                failures++
                android.util.Log.e("AttachmentStorage", "Could not encrypt legacy attachment: ${file.name}", error)
            }
        }
        check(failures == 0) { "$failures legacy attachment(s) could not be encrypted; migration will retry." }
        return migrated
    }

    fun saveEncryptedBytes(context: Context, bytes: ByteArray, prefix: String): String {
        val directory = File(context.filesDir, "attachments").apply { mkdirs() }
        val output = File(directory, "$prefix-${System.currentTimeMillis()}-${java.util.UUID.randomUUID()}.usnimg")
        output.writeBytes(encryptBytes(bytes))
        return output.absolutePath
    }

    data class StoredFile(val path: String, val name: String, val mimeType: String)

    fun saveFile(context: Context, uri: Uri, prefix: String = "file"): StoredFile {
        val name = runCatching {
            context.contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
        }.getOrNull()?.takeIf { it.isNotBlank() } ?: uri.lastPathSegment?.substringAfterLast('/')?.takeIf { it.isNotBlank() } ?: "attachment"
        val mime = context.contentResolver.getType(uri) ?: "application/octet-stream"
        val directory = File(context.filesDir, "attachments").apply { mkdirs() }
        val output = File(directory, "$prefix-${System.currentTimeMillis()}-${java.util.UUID.randomUUID()}.usnfile")
        val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, masterKey()) }
        val input = context.contentResolver.openInputStream(uri) ?: error("Could not read the selected file.")
        try {
            input.use { source ->
                output.outputStream().buffered().use { target ->
                    target.write(MAGIC); target.write(cipher.iv)
                    javax.crypto.CipherOutputStream(target, cipher).use { encrypted -> source.copyTo(encrypted) }
                }
            }
            return StoredFile(output.absolutePath, name, mime)
        } catch (error: Throwable) {
            output.delete()
            throw error
        }
    }

    fun saveNormalizedImage(context: Context, uri: Uri, prefix: String): String {
        val source = if (android.os.Build.VERSION.SDK_INT >= 28) {
            val imageSource = android.graphics.ImageDecoder.createSource(context.contentResolver, uri)
            android.graphics.ImageDecoder.decodeBitmap(imageSource) { decoder, info, _ ->
                decoder.allocator = android.graphics.ImageDecoder.ALLOCATOR_SOFTWARE
                val width = info.size.width.coerceAtLeast(1)
                val height = info.size.height.coerceAtLeast(1)
                val scale = minOf(1f, 2560f / width, 1440f / height)
                if (scale < 1f) decoder.setTargetSize((width * scale).toInt().coerceAtLeast(1), (height * scale).toInt().coerceAtLeast(1))
            }
        } else {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
                ?: error("Could not read the selected image.")
            require(bounds.outWidth > 0 && bounds.outHeight > 0) { "The selected file is not a supported image." }
            var sample = 1
            while (bounds.outWidth / (sample * 2) > 2560 || bounds.outHeight / (sample * 2) > 1440) sample *= 2
            val options = BitmapFactory.Options().apply { inSampleSize = sample; inPreferredConfig = Bitmap.Config.ARGB_8888 }
            context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
                ?: error("Could not decode the selected image.")
        }
        val buffer = ByteArrayOutputStream()
        val format = if (source.hasAlpha()) Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG
        val quality = if (format == Bitmap.CompressFormat.PNG) 100 else 90
        check(source.compress(format, quality, buffer)) { "Could not encode the selected image." }
        source.recycle()
        return saveEncryptedBytes(context, buffer.toByteArray(), prefix)
    }

    fun loadBitmap(path: String?): Bitmap? = readPlainBytes(path)?.let { bytes ->
        runCatching { BitmapFactory.decodeByteArray(bytes, 0, bytes.size) }.getOrNull()
    }
}
