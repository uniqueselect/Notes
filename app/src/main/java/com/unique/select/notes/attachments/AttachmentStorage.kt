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
    private const val LEGACY_KEY_ALIAS = "unique-select-attachment-master-v1"
    private val MAGIC_V1 = "USNIMG1".toByteArray(Charsets.US_ASCII)
    private val MAGIC_V2 = "USNIMG2".toByteArray(Charsets.US_ASCII)
    private const val IV_SIZE = 12
    private const val ALIAS_PREFS = "unique_select_attachment_keys"
    private const val CURRENT_ALIAS_KEY = "current_alias"

    private fun hasInvalidatedKeyCause(error: Throwable): Boolean {
        var cause: Throwable? = error
        while (cause != null) {
            if (cause is KeyPermanentlyInvalidatedException ||
                (cause.javaClass.name.contains("KeyPermanentlyInvalidated", ignoreCase = true)) ||
                (cause is java.security.InvalidKeyException && cause.message.orEmpty().contains("permanently invalidated", ignoreCase = true))) return true
            cause = cause.cause
        }
        return false
    }

    /** Gets the current write key. If Android invalidated it, rotate to a new alias for future files. */
    private fun writeKey(context: Context): Pair<String, SecretKey> {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        val prefs = context.getSharedPreferences(ALIAS_PREFS, Context.MODE_PRIVATE)
        val currentAlias = prefs.getString(CURRENT_ALIAS_KEY, null)
        if (!currentAlias.isNullOrBlank()) {
            try {
                val existing = (store.getEntry(currentAlias, null) as? KeyStore.SecretKeyEntry)?.secretKey
                if (existing != null) {
                    Cipher.getInstance("AES/GCM/NoPadding").init(Cipher.ENCRYPT_MODE, existing)
                    return currentAlias to existing
                }
            } catch (error: Exception) {
                if (!hasInvalidatedKeyCause(error)) throw error
                runCatching { store.deleteEntry(currentAlias) }
                prefs.edit().remove(CURRENT_ALIAS_KEY).apply()
                android.util.Log.w("AttachmentStorage", "The previous attachment key was invalidated. Rotating the write key; existing files encrypted with the invalidated key cannot be recovered.", error)
            }
        }
        val alias = "unique-select-attachment-${java.util.UUID.randomUUID()}"
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(
            KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setRandomizedEncryptionRequired(true)
                .build()
        )
        val key = generator.generateKey()
        prefs.edit().putString(CURRENT_ALIAS_KEY, alias).apply()
        return alias to key
    }

    private fun keyForAlias(alias: String): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        return (store.getEntry(alias, null) as? KeyStore.SecretKeyEntry)?.secretKey
            ?: error("The attachment encryption key is unavailable. Files encrypted with a reset Android Keystore key cannot be recovered.")
    }

    private fun encryptBytes(context: Context, plain: ByteArray): ByteArray {
        val (alias, key) = writeKey(context)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key)
        val aliasBytes = alias.toByteArray(Charsets.UTF_8)
        require(aliasBytes.size in 1..255) { "Attachment key identifier is invalid." }
        val encrypted = cipher.doFinal(plain)
        return MAGIC_V2 + byteArrayOf(aliasBytes.size.toByte()) + aliasBytes + cipher.iv + encrypted
    }

    private fun decryptBytes(stored: ByteArray): ByteArray {
        if (stored.size < MAGIC_V1.size + IV_SIZE + 16) return stored
        val prefix = stored.copyOfRange(0, MAGIC_V1.size)
        val alias: String
        val ivOffset: Int
        if (prefix.contentEquals(MAGIC_V2)) {
            val aliasLength = stored[MAGIC_V2.size].toInt() and 0xff
            val aliasStart = MAGIC_V2.size + 1
            require(aliasLength in 1..255 && stored.size >= aliasStart + aliasLength + IV_SIZE + 16) { "Attachment header is corrupt." }
            alias = String(stored, aliasStart, aliasLength, Charsets.UTF_8)
            ivOffset = aliasStart + aliasLength
        } else if (prefix.contentEquals(MAGIC_V1)) {
            alias = LEGACY_KEY_ALIAS
            ivOffset = MAGIC_V1.size
        } else return stored
        val iv = stored.copyOfRange(ivOffset, ivOffset + IV_SIZE)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, keyForAlias(alias), GCMParameterSpec(128, iv))
        return cipher.doFinal(stored.copyOfRange(ivOffset + IV_SIZE, stored.size))
    }

    /** Decrypts a stored attachment directly to a destination file to avoid loading large files into heap memory. */
    fun copyPlainTo(path: String?, destination: File): Long {
        require(!path.isNullOrBlank()) { "Attachment path is missing." }
        val source = File(path)
        require(source.isFile) { "Attachment is unavailable." }
        destination.parentFile?.mkdirs()
        source.inputStream().buffered().use { input ->
            val prefix = ByteArray(MAGIC_V2.size)
            val read = input.read(prefix)
            destination.outputStream().buffered().use { output ->
                if (read == MAGIC_V2.size && (prefix.contentEquals(MAGIC_V1) || prefix.contentEquals(MAGIC_V2))) {
                    val alias = if (prefix.contentEquals(MAGIC_V2)) {
                        val aliasLength = input.read()
                        require(aliasLength in 1..255) { "Attachment header is corrupt." }
                        val aliasBytes = ByteArray(aliasLength)
                        var aliasOffset = 0
                        while (aliasOffset < aliasLength) {
                            val count = input.read(aliasBytes, aliasOffset, aliasLength - aliasOffset)
                            if (count < 0) error("Attachment header is truncated.")
                            aliasOffset += count
                        }
                        String(aliasBytes, Charsets.UTF_8)
                    } else LEGACY_KEY_ALIAS
                    val iv = ByteArray(IV_SIZE)
                    var offset = 0
                    while (offset < IV_SIZE) {
                        val count = input.read(iv, offset, IV_SIZE - offset)
                        if (count < 0) error("Attachment header is corrupt.")
                        offset += count
                    }
                    val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                    cipher.init(Cipher.DECRYPT_MODE, keyForAlias(alias), GCMParameterSpec(128, iv))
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
            if (stored.size >= MAGIC_V1.size && (stored.copyOfRange(0, MAGIC_V1.size).contentEquals(MAGIC_V1) || stored.copyOfRange(0, MAGIC_V2.size).contentEquals(MAGIC_V2))) decryptBytes(stored)
            else {
                // Legacy plaintext attachments are migrated by migrateLegacyFiles(context) at startup.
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
                if (stored.size < MAGIC_V1.size || (!stored.copyOfRange(0, MAGIC_V1.size).contentEquals(MAGIC_V1) && !stored.copyOfRange(0, MAGIC_V2.size).contentEquals(MAGIC_V2))) {
                    file.writeBytes(encryptBytes(context, stored))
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
        output.writeBytes(encryptBytes(context, bytes))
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
        val (keyAlias, key) = writeKey(context)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, key) }
        val aliasBytes = keyAlias.toByteArray(Charsets.UTF_8)
        require(aliasBytes.size in 1..255) { "Attachment key identifier is invalid." }
        val input = context.contentResolver.openInputStream(uri) ?: error("Could not read the selected file.")
        try {
            input.use { source ->
                output.outputStream().buffered().use { target ->
                    target.write(MAGIC_V2); target.write(aliasBytes.size); target.write(aliasBytes); target.write(cipher.iv)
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


/** Persistent index of imported files, independent of whether the user later moves or deletes a note. */
object ImportedFileHistory {
    private const val PREFS = "unique_select_import_history"
    private const val KEY = "entries"
    data class Entry(val name: String, val path: String, val mimeType: String, val importedAt: Long, val sourcePath: String? = null)

    @Synchronized
    fun record(context: Context, path: String, name: String, mimeType: String) {
        if (path.isBlank() || name.isBlank()) return
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val old = runCatching { org.json.JSONArray(prefs.getString(KEY, "[]") ?: "[]") }.getOrElse { org.json.JSONArray() }
        val rows = (0 until old.length()).mapNotNull { index ->
            old.optJSONObject(index)?.let { obj ->
                Entry(obj.optString("name"), obj.optString("path"), obj.optString("mimeType", "application/octet-stream"), obj.optLong("importedAt"), obj.optString("sourcePath").takeIf { it.isNotBlank() })
            }
        }.filterNot { it.path == path || it.sourcePath == path }
        val source = File(path)
        if (!source.isFile) return
        val historyDirectory = File(context.filesDir, "import-history").apply { mkdirs() }
        val safeName = name.replace(Regex("[^A-Za-z0-9._-]"), "_").take(90).ifBlank { "imported-file" }
        val archived = File(historyDirectory, "${java.util.UUID.randomUUID()}-$safeName")
        source.inputStream().buffered().use { input -> archived.outputStream().buffered().use { output -> input.copyTo(output) } }
        val next = (listOf(Entry(name, archived.absolutePath, mimeType, System.currentTimeMillis(), path)) + rows).take(500)
        val retained = next.map { it.path }.toSet()
        rows.filter { it.path !in retained }.forEach { runCatching { File(it.path).delete() } }
        val json = org.json.JSONArray()
        next.forEach { entry -> json.put(org.json.JSONObject().apply {
            put("name", entry.name); put("path", entry.path); put("mimeType", entry.mimeType); put("importedAt", entry.importedAt); put("sourcePath", entry.sourcePath)
        }) }
        prefs.edit().putString(KEY, json.toString()).apply()
    }

    fun list(context: Context): List<Entry> {
        val json = runCatching { org.json.JSONArray(context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, "[]") ?: "[]") }.getOrElse { org.json.JSONArray() }
        return (0 until json.length()).mapNotNull { index ->
            json.optJSONObject(index)?.let { obj ->
                val path = obj.optString("path")
                if (path.isBlank() || !File(path).isFile) null
                else Entry(obj.optString("name", File(path).name), path, obj.optString("mimeType", "application/octet-stream"), obj.optLong("importedAt"), obj.optString("sourcePath").takeIf { it.isNotBlank() })
            }
        }
    }
}
