package com.unique.select.notes.backup

import android.content.Context
import android.net.Uri
import com.unique.select.notes.data.Note
import com.unique.select.notes.data.NoteRepository
import com.unique.select.notes.data.NoteFolder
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

    private fun notesJson(notes: List<Note>, folders: List<NoteFolder>): String {
        val array = JSONArray()
        notes.forEach { n -> array.put(JSONObject().apply {
            put("id", n.id); put("title", n.title); put("content", n.content); put("pinned", n.pinned); put("pinnedToTop", n.pinnedToTop)
            put("isDraft", n.isDraft); put("displayOrder", n.displayOrder)
            put("hidden", n.hidden); put("archived", n.archived); put("deletedAt", n.deletedAt ?: JSONObject.NULL)
            put("color", n.color); put("createdAt", n.createdAt); put("updatedAt", n.updatedAt)
            put("folderId", n.folderId ?: JSONObject.NULL); put("encrypted", n.encrypted)
            put("expiresAt", n.expiresAt ?: JSONObject.NULL); put("expireAction", n.expireAction ?: JSONObject.NULL)
        }) }
        val folderArray = JSONArray()
        folders.forEach { f -> folderArray.put(JSONObject().apply {
            put("id", f.id); put("name", f.name); put("pinned", f.pinned); put("encrypted", f.encrypted)
            put("authMethod", f.authMethod); put("pinnedToTop", f.pinnedToTop); put("isDraft", f.isDraft); put("displayOrder", f.displayOrder)
            put("passwordHash", f.passwordHash ?: JSONObject.NULL); put("salt", f.salt ?: JSONObject.NULL)
            put("hidden", f.hidden); put("expiresAt", f.expiresAt ?: JSONObject.NULL); put("expireAction", f.expireAction ?: JSONObject.NULL)
            put("createdAt", f.createdAt); put("updatedAt", f.updatedAt)
        }) }
        return JSONObject().put("format", "unique-select-notes-backup").put("version", 3)
            .put("createdAt", System.currentTimeMillis()).put("notes", array).put("folders", folderArray).toString(2)
    }

    suspend fun createInternal(context: Context, repository: NoteRepository): File = withContext(Dispatchers.IO) {
        val dir = File(context.filesDir, "backups").apply { mkdirs() }
        File(dir, "Unique-Select-Notes-${System.currentTimeMillis()}.json").apply { writeText(notesJson(repository.allForBackup(), repository.allFolders())) }
    }

    suspend fun writeToUri(context: Context, uri: Uri, repository: NoteRepository, password: CharArray? = null, noteId: Long? = null, folderId: Long? = null, noteIds: Set<Long>? = null, folderIds: Set<Long>? = null) = withContext(Dispatchers.IO) {
        val notes = repository.allForBackup().filter { (noteId == null || it.id == noteId) && (noteIds == null || it.id in noteIds) && (folderId == null || it.folderId == folderId) && (folderIds == null || (it.folderId != null && it.folderId in folderIds)) }
        require(notes.isNotEmpty() || folderId != null || !folderIds.isNullOrEmpty()) { "There are no notes to back up." }
        val allFolders = repository.allFolders()
        val referencedFolderIds = notes.mapNotNull { it.folderId }.toSet()
        val folders = when {
            folderId != null -> allFolders.filter { it.id == folderId }
            !folderIds.isNullOrEmpty() -> allFolders.filter { folderIds.contains(it.id) }
            noteId != null -> allFolders.filter { it.id in referencedFolderIds }
            noteIds != null -> allFolders.filter { it.id in referencedFolderIds }
            else -> allFolders
        }
        val plain = notesJson(notes, folders)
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

    data class BackupPayload(val notes: List<Note>, val folders: List<NoteFolder>)

    fun parse(json: String, password: CharArray? = null): List<Note> = parsePayload(json, password).notes

    fun parsePayload(json: String, password: CharArray? = null): BackupPayload {
        var root = JSONObject(json)
        if (root.optString("format") == "unique-select-notes-encrypted") {
            require(password != null) { "This backup is password protected." }
            root = JSONObject(decrypt(root, password))
        }
        require(root.optString("format") == "unique-select-notes-backup" || root.optString("format") == "inotify-backup") { "Not a Unique Select Notes backup file." }
        val array = root.getJSONArray("notes")
        val notes = buildList { for (i in 0 until array.length()) {
            val o = array.getJSONObject(i)
            add(Note(id = o.optLong("id"), title = o.optString("title"), content = o.optString("content"),
                pinned = o.optBoolean("pinned"), pinnedToTop = o.optBoolean("pinnedToTop"), hidden = o.optBoolean("hidden"), archived = o.optBoolean("archived"),
                deletedAt = if (o.isNull("deletedAt")) null else o.optLong("deletedAt"), color = o.optLong("color"),
                createdAt = o.optLong("createdAt", System.currentTimeMillis()), updatedAt = o.optLong("updatedAt", System.currentTimeMillis()),
                folderId = if (o.isNull("folderId")) null else o.optLong("folderId"), encrypted = o.optBoolean("encrypted"), isDraft = o.optBoolean("isDraft"), displayOrder = o.optInt("displayOrder"), expiresAt = if (o.isNull("expiresAt")) null else o.optLong("expiresAt"), expireAction = if (o.isNull("expireAction")) null else o.optString("expireAction")))
        } }
        val folderArray = root.optJSONArray("folders") ?: JSONArray()
        val folders = buildList { for (i in 0 until folderArray.length()) {
            val o = folderArray.getJSONObject(i)
            add(NoteFolder(id = o.optLong("id"), name = o.getString("name"), pinned = o.optBoolean("pinned"), encrypted = o.optBoolean("encrypted"), authMethod = o.optString("authMethod", "PASSWORD"), pinnedToTop = o.optBoolean("pinnedToTop"), isDraft = o.optBoolean("isDraft"), displayOrder = o.optInt("displayOrder"), hidden = o.optBoolean("hidden"), expiresAt = if (o.isNull("expiresAt")) null else o.optLong("expiresAt"), expireAction = if (o.isNull("expireAction")) null else o.optString("expireAction"),
                passwordHash = if (o.isNull("passwordHash")) null else o.optString("passwordHash"),
                salt = if (o.isNull("salt")) null else o.optString("salt"),
                createdAt = o.optLong("createdAt", System.currentTimeMillis()), updatedAt = o.optLong("updatedAt", System.currentTimeMillis())))
        } }
        return BackupPayload(notes, folders)
    }
}
