package com.inotify.notes.backup

import android.content.Context
import android.net.Uri
import com.inotify.notes.data.Note
import com.inotify.notes.data.NoteRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec
import android.util.Base64

object BackupManager {
    private const val ITERATIONS = 310_000
    private const val KEY_BITS = 256

    private fun notesJson(notes: List<Note>): String {
        val array = JSONArray()
        notes.forEach { n -> array.put(JSONObject().apply {
            put("id", n.id); put("title", n.title); put("content", n.content); put("pinned", n.pinned)
            put("hidden", n.hidden); put("archived", n.archived); put("deletedAt", n.deletedAt ?: JSONObject.NULL)
            put("color", n.color); put("createdAt", n.createdAt); put("updatedAt", n.updatedAt)
        }) }
        return JSONObject().put("format", "unique-select-notes-backup").put("version", 2)
            .put("createdAt", System.currentTimeMillis()).put("notes", array).toString(2)
    }

    suspend fun createInternal(context: Context, repository: NoteRepository): File = withContext(Dispatchers.IO) {
        val dir = File(context.filesDir, "backups").apply { mkdirs() }
        File(dir, "Unique-Select-Notes-${System.currentTimeMillis()}.json").apply { writeText(notesJson(repository.allForBackup())) }
    }

    suspend fun writeToUri(context: Context, uri: Uri, repository: NoteRepository, password: CharArray? = null, noteId: Long? = null) = withContext(Dispatchers.IO) {
        val notes = repository.allForBackup().filter { noteId == null || it.id == noteId }
        require(notes.isNotEmpty()) { "There are no notes to back up." }
        val plain = notesJson(notes)
        val output = if (password == null) plain else encrypt(plain, password)
        context.contentResolver.openOutputStream(uri)?.bufferedWriter()?.use { it.write(output) }
            ?: error("Could not open the selected backup destination.")
    }

    private fun encrypt(plain: String, password: CharArray): String {
        val random = SecureRandom(); val salt = ByteArray(16).also(random::nextBytes); val iv = ByteArray(12).also(random::nextBytes)
        val spec = PBEKeySpec(password, salt, ITERATIONS, KEY_BITS)
        val keyBytes = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        spec.clearPassword()
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(keyBytes, "AES"), GCMParameterSpec(128, iv))
        val encrypted = cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
        return JSONObject().put("format", "unique-select-notes-encrypted").put("version", 1)
            .put("kdf", "PBKDF2WithHmacSHA256").put("iterations", ITERATIONS)
            .put("salt", Base64.encodeToString(salt, Base64.NO_WRAP)).put("iv", Base64.encodeToString(iv, Base64.NO_WRAP))
            .put("ciphertext", Base64.encodeToString(encrypted, Base64.NO_WRAP)).toString(2)
    }

    private fun decrypt(root: JSONObject, password: CharArray): String {
        val salt = Base64.decode(root.getString("salt"), Base64.NO_WRAP)
        val iv = Base64.decode(root.getString("iv"), Base64.NO_WRAP)
        val ciphertext = Base64.decode(root.getString("ciphertext"), Base64.NO_WRAP)
        val spec = PBEKeySpec(password, salt, root.optInt("iterations", ITERATIONS), KEY_BITS)
        val keyBytes = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        spec.clearPassword()
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(keyBytes, "AES"), GCMParameterSpec(128, iv))
        return cipher.doFinal(ciphertext).toString(Charsets.UTF_8)
    }

    fun parse(json: String, password: CharArray? = null): List<Note> {
        var root = JSONObject(json)
        if (root.optString("format") == "unique-select-notes-encrypted") {
            require(password != null) { "This backup is password protected." }
            root = JSONObject(decrypt(root, password))
        }
        require(root.optString("format") == "unique-select-notes-backup" || root.optString("format") == "inotify-backup") { "Not a Unique Select Notes backup file." }
        val array = root.getJSONArray("notes")
        return buildList { for (i in 0 until array.length()) {
            val o = array.getJSONObject(i)
            add(Note(id = o.optLong("id"), title = o.optString("title"), content = o.optString("content"),
                pinned = o.optBoolean("pinned"), hidden = o.optBoolean("hidden"), archived = o.optBoolean("archived"),
                deletedAt = if (o.isNull("deletedAt")) null else o.optLong("deletedAt"), color = o.optLong("color"),
                createdAt = o.optLong("createdAt", System.currentTimeMillis()), updatedAt = o.optLong("updatedAt", System.currentTimeMillis())))
        } }
    }
}
