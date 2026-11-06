package com.unique.select.notes.backup

import android.content.Context
import android.net.Uri
import com.unique.select.notes.data.Note
import com.unique.select.notes.data.NoteRepository
import com.unique.select.notes.data.NoteFolder
import com.unique.select.notes.data.FolderAttachment
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec
import android.util.Base64
import org.apache.commons.compress.archivers.sevenz.SevenZArchiveEntry
import org.apache.commons.compress.archivers.sevenz.SevenZFile
import org.apache.commons.compress.archivers.sevenz.SevenZMethod
import org.apache.commons.compress.archivers.sevenz.SevenZOutputFile

object BackupManager {
    private const val ITERATIONS = 310_000
    private const val KEY_BITS = 256

    private fun notesJson(context: Context, notes: List<Note>, folders: List<NoteFolder>, folderAttachments: List<FolderAttachment> = emptyList()): String {
        fun imageData(path: String?): String? = com.unique.select.notes.attachments.AttachmentStorage.readPlainBytes(path)?.let { bytes -> Base64.encodeToString(bytes, Base64.NO_WRAP) }
        val array = JSONArray()
        notes.forEach { n -> array.put(JSONObject().apply {
            put("id", n.id); put("title", n.title); put("content", n.content); put("pinned", n.pinned); put("pinnedToTop", n.pinnedToTop); put("pinnedOrder", n.pinnedOrder)
            put("isDraft", n.isDraft); put("displayOrder", n.displayOrder)
            put("hidden", n.hidden); put("archived", n.archived); put("deletedAt", n.deletedAt ?: JSONObject.NULL)
            put("color", n.color); put("createdAt", n.createdAt); put("updatedAt", n.updatedAt)
            put("folderId", n.folderId ?: JSONObject.NULL); put("encrypted", n.encrypted)
            put("expiresAt", n.expiresAt ?: JSONObject.NULL); put("expireAction", n.expireAction ?: JSONObject.NULL); put("imageData", imageData(n.imagePath) ?: JSONObject.NULL)
            put("fileAttachmentData", imageData(n.fileAttachmentPath) ?: JSONObject.NULL); put("fileAttachmentName", n.fileAttachmentName ?: JSONObject.NULL); put("fileAttachmentMimeType", n.fileAttachmentMimeType ?: JSONObject.NULL)
            put("isProtected", n.isProtected); put("protectionMethod", n.protectionMethod); put("protectionHash", n.protectionHash ?: JSONObject.NULL); put("protectionSalt", n.protectionSalt ?: JSONObject.NULL)
        }) }
        val folderArray = JSONArray()
        folders.forEach { f -> folderArray.put(JSONObject().apply {
            put("id", f.id); put("name", f.name); put("pinned", f.pinned); put("encrypted", f.encrypted)
            put("authMethod", f.authMethod); put("pinnedToTop", f.pinnedToTop); put("pinnedOrder", f.pinnedOrder); put("pinnedNotification", f.pinnedNotification); put("isDraft", f.isDraft); put("displayOrder", f.displayOrder)
            put("passwordHash", f.passwordHash ?: JSONObject.NULL); put("salt", f.salt ?: JSONObject.NULL)
            put("hidden", f.hidden); put("archived", f.archived); put("deletedAt", f.deletedAt ?: JSONObject.NULL)
            put("expiresAt", f.expiresAt ?: JSONObject.NULL); put("expireAction", f.expireAction ?: JSONObject.NULL)
            put("createdAt", f.createdAt); put("updatedAt", f.updatedAt); put("coverImageData", imageData(f.coverImagePath) ?: JSONObject.NULL); put("parentFolderId", f.parentFolderId ?: JSONObject.NULL)
        }) }
        val attachmentArray = JSONArray()
        folderAttachments.forEach { attachment -> attachmentArray.put(JSONObject().apply {
            put("id", attachment.id); put("folderId", attachment.folderId); put("name", attachment.name); put("mimeType", attachment.mimeType)
            put("sizeBytes", attachment.sizeBytes); put("createdAt", attachment.createdAt); put("data", imageData(attachment.path) ?: JSONObject.NULL)
        }) }
        return JSONObject().put("format", "unique-select-notes-backup").put("version", 4)
            .put("createdAt", System.currentTimeMillis()).put("notes", array).put("folders", folderArray).put("folderAttachments", attachmentArray).toString(2)
    }

    suspend fun createInternal(context: Context, repository: NoteRepository): File = withContext(Dispatchers.IO) {
        val dir = File(context.filesDir, "backups").apply { mkdirs() }
        val json = notesJson(context, repository.allForBackup(), repository.allFolders(), repository.allFolderAttachments())
        File(dir, "Unique-Select-Notes-${System.currentTimeMillis()}.json").apply { writeText(json) }
    }

    suspend fun writeToUri(context: Context, uri: Uri, repository: NoteRepository, password: CharArray? = null, noteId: Long? = null, folderId: Long? = null, noteIds: Set<Long>? = null, folderIds: Set<Long>? = null, exportFormat: String = "JSON", includeAttachments: Boolean = true) = withContext(Dispatchers.IO) {
        val allFolders = repository.allFolders()
        val folderRoots = (folderIds.orEmpty() + listOfNotNull(folderId)).toSet()
        val expandedFolderIds = folderRoots.toMutableSet()
        var added: Boolean
        do {
            added = false
            allFolders.filter { it.parentFolderId?.let { parent -> parent in expandedFolderIds } == true && it.id !in expandedFolderIds }.forEach { if (expandedFolderIds.add(it.id)) added = true }
        } while (added)
        val notes = repository.allForBackup().filter { note ->
            val selectedById = noteId?.let { note.id == it } == true || noteIds?.contains(note.id) == true
            val selectedByFolder = note.folderId != null && note.folderId in expandedFolderIds
            when {
                noteId != null && folderRoots.isEmpty() && noteIds == null -> selectedById
                noteIds != null || folderRoots.isNotEmpty() -> selectedById || selectedByFolder
                else -> true
            }
        }
        require(notes.isNotEmpty() || folderRoots.isNotEmpty()) { "There are no notes to back up." }
        val referencedFolderIds = notes.mapNotNull { it.folderId }.toSet()
        val folders = when {
            folderRoots.isNotEmpty() -> allFolders.filter { it.id in expandedFolderIds }
            noteId != null || noteIds != null -> allFolders.filter { it.id in referencedFolderIds }
            else -> allFolders
        }
        val selectedFolderIds = folders.map { it.id }.toSet()
        val folderAttachments = repository.allFolderAttachments().filter { it.folderId in selectedFolderIds }
        if (exportFormat == "7Z") {
            val archiveFile = File(context.cacheDir, "unique-select-export-${System.currentTimeMillis()}.7z")
            try {
                val json = notesJson(context, notes, folders, folderAttachments).toByteArray(Charsets.UTF_8)
                // A real 7z archive is emitted. Protected exports use native 7z AES-256
                // rather than wrapping an ordinary archive in an app-specific JSON envelope.
                // One generic payload entry keeps note/folder names inside the encrypted data.
                val archivePassword = password?.clone()
                try {
                    val archiveWriter = if (archivePassword == null) SevenZOutputFile(archiveFile) else SevenZOutputFile(archiveFile, archivePassword)
                    archiveWriter.use { archive ->
                        archive.setContentCompression(SevenZMethod.LZMA2)
                        val entry = SevenZArchiveEntry().apply {
                            name = "Unique-Select-Backup.json"
                            size = json.size.toLong()
                            lastModifiedDate = java.util.Date()
                        }
                        archive.putArchiveEntry(entry)
                        archive.write(json)
                        archive.closeArchiveEntry()
                    }
                } finally { archivePassword?.fill('\u0000') }
                context.contentResolver.openOutputStream(uri)?.use { output -> archiveFile.inputStream().buffered().use { it.copyTo(output) } }
                    ?: error("Could not open the selected 7z destination.")
            } finally { archiveFile.delete() }
            return@withContext
        }
        if (exportFormat == "PDF") {
            require(password == null) { "Protected exports use password-protected 7z archives." }
            val pdfText = exportContent(context, notes, folders, folderAttachments, "TXT")
            val bytes = createPdf(pdfText)
            if (includeAttachments) writeTextExportBundle(context, uri, "PDF", bytes, notes, folders, folderAttachments)
            else context.contentResolver.openOutputStream(uri)?.use { it.write(bytes) } ?: error("Could not open the selected PDF destination.")
            return@withContext
        }
        val plain = if (exportFormat == "JSON") notesJson(context, notes, folders, folderAttachments) else exportContent(context, notes, folders, folderAttachments, exportFormat)
        if (includeAttachments && exportFormat in setOf("TXT", "MARKDOWN", "HTML", "CSV")) {
            require(password == null) { "Protected exports use password-protected 7z archives." }
            writeTextExportBundle(context, uri, exportFormat, plain.toByteArray(Charsets.UTF_8), notes, folders, folderAttachments)
            return@withContext
        }
        if (password != null) {
            val output = encrypt(plain, password)
            context.contentResolver.openOutputStream(uri)?.bufferedWriter()?.use { it.write(output) }
                ?: error("Could not open the selected backup destination.")
        } else {
            context.contentResolver.openOutputStream(uri)?.bufferedWriter()?.use { it.write(plain) }
                ?: error("Could not open the selected export destination.")
        }
    }

    private fun writeTextExportBundle(
        context: Context,
        uri: Uri,
        format: String,
        documentBytes: ByteArray,
        notes: List<Note>,
        folders: List<NoteFolder>,
        folderAttachments: List<FolderAttachment>
    ) {
        val extension = when (format) { "MARKDOWN" -> "md"; else -> format.lowercase() }
        val zipFile = File(context.cacheDir, "unique-select-text-bundle-${System.currentTimeMillis()}.zip")
        val manifestRows = StringBuilder("kind,owner_id,owner_name,file_name,mime_type,archive_path\r\n")
        fun csv(value: String) = "\"" + value.replace("\"", "\"\"") + "\""
        fun safeSegment(value: String): String {
            val safe = value.substringAfterLast('/').substringAfterLast('\\')
                .map { if (it.isLetterOrDigit() || it in "._ -()") it else '_' }
                .joinToString("").trim().trim('.').take(100)
            return safe.takeUnless { it.isBlank() || it == "." || it == ".." } ?: "attachment"
        }
        fun imageType(file: File): Pair<String, String> {
            val header = ByteArray(8)
            val count = file.inputStream().use { it.read(header) }
            val png = count >= 8 && header.contentEquals(byteArrayOf(0x89.toByte(), 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a))
            return if (png) "image/png" to "png" else "image/jpeg" to "jpg"
        }
        try {
            ZipOutputStream(FileOutputStream(zipFile).buffered()).use { zip ->
                fun addBytes(entryName: String, bytes: ByteArray) {
                    zip.putNextEntry(ZipEntry(entryName))
                    zip.write(bytes)
                    zip.closeEntry()
                }
                fun addStored(path: String?, entryName: String, kind: String, ownerId: Long, ownerName: String, fileName: String, mimeType: String) {
                    val temporary = File(context.cacheDir, "bundle-attachment-${System.nanoTime()}.tmp")
                    try {
                        com.unique.select.notes.attachments.AttachmentStorage.copyPlainTo(path, temporary)
                        zip.putNextEntry(ZipEntry(entryName))
                        temporary.inputStream().buffered().use { it.copyTo(zip) }
                        zip.closeEntry()
                        manifestRows.append(listOf(kind, ownerId.toString(), ownerName, fileName, mimeType, entryName).joinToString(",") { csv(it) }).append("\r\n")
                    } finally { temporary.delete() }
                }
                addBytes("notes.$extension", documentBytes)
                notes.forEach { note ->
                    if (!note.imagePath.isNullOrBlank()) {
                        val temporary = File(context.cacheDir, "bundle-image-${System.nanoTime()}.tmp")
                        try {
                            com.unique.select.notes.attachments.AttachmentStorage.copyPlainTo(note.imagePath, temporary)
                            val (mime, ext) = imageType(temporary)
                            val entry = "attachments/notes/${note.id}/image.$ext"
                            zip.putNextEntry(ZipEntry(entry)); temporary.inputStream().buffered().use { it.copyTo(zip) }; zip.closeEntry()
                            manifestRows.append(listOf("note_image", note.id.toString(), note.title, "image.$ext", mime, entry).joinToString(",") { csv(it) }).append("\r\n")
                        } finally { temporary.delete() }
                    }
                    if (!note.fileAttachmentPath.isNullOrBlank()) {
                        val name = safeSegment(note.fileAttachmentName ?: "attachment")
                        val entry = "attachments/notes/${note.id}/$name"
                        addStored(note.fileAttachmentPath, entry, "note_file", note.id, note.title, name, note.fileAttachmentMimeType ?: "application/octet-stream")
                    }
                }
                folders.forEach { folder ->
                    if (!folder.coverImagePath.isNullOrBlank()) {
                        val temporary = File(context.cacheDir, "bundle-cover-${System.nanoTime()}.tmp")
                        try {
                            com.unique.select.notes.attachments.AttachmentStorage.copyPlainTo(folder.coverImagePath, temporary)
                            val (mime, ext) = imageType(temporary)
                            val entry = "attachments/folders/${folder.id}/cover.$ext"
                            zip.putNextEntry(ZipEntry(entry)); temporary.inputStream().buffered().use { it.copyTo(zip) }; zip.closeEntry()
                            manifestRows.append(listOf("folder_cover", folder.id.toString(), folder.name, "cover.$ext", mime, entry).joinToString(",") { csv(it) }).append("\r\n")
                        } finally { temporary.delete() }
                    }
                }
                folderAttachments.forEach { attachment ->
                    val name = safeSegment(attachment.name)
                    val entry = "attachments/folders/${attachment.folderId}/${attachment.id}-$name"
                    val folderName = folders.firstOrNull { it.id == attachment.folderId }?.name ?: "Folder"
                    addStored(attachment.path, entry, "folder_file", attachment.folderId, folderName, name, attachment.mimeType)
                }
                addBytes("attachments/manifest.csv", manifestRows.toString().toByteArray(Charsets.UTF_8))
            }
            context.contentResolver.openOutputStream(uri)?.use { output -> zipFile.inputStream().buffered().use { it.copyTo(output) } }
                ?: error("Could not open the selected ZIP bundle destination.")
        } finally { zipFile.delete() }
    }

    private fun exportContent(context: Context, notes: List<Note>, folders: List<NoteFolder>, folderAttachments: List<FolderAttachment>, format: String): String {
        if (format == "JSON") return notesJson(context, notes, folders)
        fun esc(value: String) = value.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")
        fun csv(value: String): String {
            val safe = if (value.startsWith("=") || value.startsWith("+") || value.startsWith("-") || value.startsWith("@")) "'" + value else value
            return "\"" + safe.replace("\"", "\"\"") + "\""
        }
        return when (format) {
            "TXT" -> buildString {
                folders.forEach { append("FOLDER: ").append(it.name).append('\n') }
                notes.forEach { n ->
                    append("TITLE: ").append(n.title).append('\n').append(n.content).append("\n")
                    n.fileAttachmentName?.let { append("FILE ATTACHMENT: ").append(it).append('\n') }
                    if (!n.imagePath.isNullOrBlank()) append("IMAGE ATTACHMENT: included in attachments/ in this ZIP bundle\n")
                    append('\n')
                }
                folderAttachments.forEach { a -> append("FOLDER FILE: ").append(folders.firstOrNull { f -> f.id == a.folderId }?.name ?: "Folder").append(" / ").append(a.name).append(" (").append(a.mimeType).append(")\n") }
            }
            "MARKDOWN" -> buildString {
                folders.forEach { append("## Folder: ").append(it.name).append("\n\n") }
                notes.forEach { n ->
                    append("# ").append(n.title.ifBlank { "Untitled note" }).append("\n\n").append(n.content).append("\n\n")
                    n.fileAttachmentName?.let { append("- File attachment: ").append(it).append("\n") }
                    if (!n.imagePath.isNullOrBlank()) append("- Image attachment: included under attachments/\n")
                    append("\n---\n\n")
                }
                folderAttachments.forEach { a -> append("- Folder file: ").append(folders.firstOrNull { f -> f.id == a.folderId }?.name ?: "Folder").append(" / ").append(a.name).append(" (").append(a.mimeType).append(")\n") }
            }
            "HTML" -> buildString {
                append("<!doctype html><html><head><meta charset=\"utf-8\"><title>Unique Select Notes</title></head><body>")
                folders.forEach { append("<h2>").append(esc(it.name)).append("</h2>") }
                notes.forEach { n ->
                    append("<article><h1>").append(esc(n.title)).append("</h1><pre>").append(esc(n.content)).append("</pre>")
                    n.fileAttachmentName?.let { append("<p>File attachment: ").append(esc(it)).append("</p>") }
                    if (!n.imagePath.isNullOrBlank()) append("<p>Image attachment: included under attachments/</p>")
                    append("</article>")
                }
                folderAttachments.forEach { append("<p>Folder file: ").append(esc(folders.firstOrNull { folder -> folder.id == it.folderId }?.name ?: "Folder")).append(" / ").append(esc(it.name)).append(" (").append(esc(it.mimeType)).append(")</p>") }
                append("</body></html>")
            }
            "CSV" -> buildString {
                append("type,folder,title,description,created_at,updated_at\r\n")
                notes.forEach { n ->
                    val folderName = folders.firstOrNull { it.id == n.folderId }?.name.orEmpty()
                    append(listOf("note", folderName, n.title, n.content, n.createdAt.toString(), n.updatedAt.toString()).joinToString(",") { csv(it) }).append("\r\n")
                }
                folders.forEach { f -> append(listOf("folder", "", f.name, "", f.createdAt.toString(), f.updatedAt.toString()).joinToString(",") { csv(it) }).append("\r\n") }
                notes.filter { !it.fileAttachmentName.isNullOrBlank() }.forEach { n -> append(listOf("note_file", folders.firstOrNull { f -> f.id == n.folderId }?.name.orEmpty(), n.title, n.fileAttachmentName.orEmpty(), n.createdAt.toString(), n.updatedAt.toString()).joinToString(",") { csv(it) }).append("\r\n") }
                folderAttachments.forEach { a -> append(listOf("folder_file", folders.firstOrNull { f -> f.id == a.folderId }?.name.orEmpty(), a.name, a.mimeType, a.createdAt.toString(), a.createdAt.toString()).joinToString(",") { csv(it) }).append("\r\n") }
            }
            else -> error("Unsupported export format: $format")
        }
    }

    private fun createPdf(content: String): ByteArray {
        val document = android.graphics.pdf.PdfDocument()
        val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.BLACK
            textSize = 10f
        }
        val lines = content.lines().flatMap { line ->
            if (line.isEmpty()) listOf("") else line.chunked(92)
        }
        var pageNumber = 1
        var page = document.startPage(android.graphics.pdf.PdfDocument.PageInfo.Builder(595, 842, pageNumber).create())
        var y = 48f
        lines.forEach { line ->
            if (y > 800f) {
                document.finishPage(page)
                pageNumber++
                page = document.startPage(android.graphics.pdf.PdfDocument.PageInfo.Builder(595, 842, pageNumber).create())
                y = 48f
            }
            page.canvas.drawText(line, 40f, y, paint)
            y += 14f
        }
        document.finishPage(page)
        val output = java.io.ByteArrayOutputStream()
        document.writeTo(output)
        document.close()
        return output.toByteArray()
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

    data class BackupPayload(val notes: List<Note>, val folders: List<NoteFolder>, val folderAttachments: List<FolderAttachment> = emptyList())

    fun parse(json: String, password: CharArray? = null): List<Note> = parsePayload(json, password).notes

    private fun encrypt7zContainer(bytes: ByteArray, password: CharArray): String {
        val salt = ByteArray(16).also(SecureRandom()::nextBytes)
        val iv = ByteArray(12).also(SecureRandom()::nextBytes)
        val spec = PBEKeySpec(password, salt, ITERATIONS, KEY_BITS)
        val key = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        spec.clearPassword()
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, iv))
        val encrypted = cipher.doFinal(bytes)
        return JSONObject().apply {
            put("format", "unique-select-notes-7z-encrypted")
            put("version", 1)
            put("salt", Base64.encodeToString(salt, Base64.NO_WRAP))
            put("iv", Base64.encodeToString(iv, Base64.NO_WRAP))
            put("data", Base64.encodeToString(encrypted, Base64.NO_WRAP))
        }.toString()
    }

    fun decrypt7zContainer(json: String, password: CharArray): ByteArray {
        val envelope = JSONObject(json)
        require(envelope.optString("format") == "unique-select-notes-7z-encrypted") { "Not a protected 7z container." }
        val salt = Base64.decode(envelope.getString("salt"), Base64.NO_WRAP)
        val iv = Base64.decode(envelope.getString("iv"), Base64.NO_WRAP)
        val encrypted = Base64.decode(envelope.getString("data"), Base64.NO_WRAP)
        val spec = PBEKeySpec(password, salt, ITERATIONS, KEY_BITS)
        val key = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        spec.clearPassword()
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, iv))
        return cipher.doFinal(encrypted)
    }

    fun extract7zPayload(archiveFile: File, password: CharArray? = null): String {
        val builder = SevenZFile.builder().setFile(archiveFile).setMaxMemoryLimitKiB(262144)
        if (password != null) builder.setPassword(password)
        builder.get().use { archive ->
            var entry = archive.nextEntry
            while (entry != null) {
                if (!entry.isDirectory && entry.name.endsWith(".json", ignoreCase = true)) {
                    require(entry.size in 1..(256L * 1024L * 1024L)) { "The archive entry is too large or empty." }
                    val output = java.io.ByteArrayOutputStream(entry.size.toInt())
                    val buffer = ByteArray(16 * 1024)
                    var total = 0
                    while (true) {
                        val count = archive.read(buffer)
                        if (count < 0) break
                        total += count
                        require(total <= 256 * 1024 * 1024) { "The archive entry exceeds the restore size limit." }
                        output.write(buffer, 0, count)
                    }
                    return output.toString(Charsets.UTF_8.name())
                }
                entry = archive.nextEntry
            }
        }
        error("No JSON backup was found inside this 7z archive.")
    }

    fun parsePayload(json: String, password: CharArray? = null, context: Context? = null): BackupPayload {
        fun restoreImage(encoded: String?, prefix: String): String? {
            if (encoded.isNullOrBlank() || context == null) return null
            return runCatching {
                com.unique.select.notes.attachments.AttachmentStorage.saveEncryptedBytes(context, Base64.decode(encoded, Base64.NO_WRAP), "$prefix-import")
            }.getOrNull()
        }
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
                pinned = o.optBoolean("pinned"), pinnedToTop = o.optBoolean("pinnedToTop"), pinnedOrder = o.optInt("pinnedOrder"), hidden = o.optBoolean("hidden"), archived = o.optBoolean("archived"),
                deletedAt = if (o.isNull("deletedAt")) null else o.optLong("deletedAt"), color = o.optLong("color"),
                createdAt = o.optLong("createdAt", System.currentTimeMillis()), updatedAt = o.optLong("updatedAt", System.currentTimeMillis()),
                folderId = if (o.isNull("folderId")) null else o.optLong("folderId"), encrypted = o.optBoolean("encrypted"), isDraft = o.optBoolean("isDraft"), displayOrder = o.optInt("displayOrder"), expiresAt = if (o.isNull("expiresAt")) null else o.optLong("expiresAt"), expireAction = if (o.isNull("expireAction")) null else o.optString("expireAction"), imagePath = restoreImage(if (o.isNull("imageData")) null else o.optString("imageData"), "note") ?: if (o.isNull("imagePath")) null else o.optString("imagePath"),
                fileAttachmentPath = restoreImage(if (o.isNull("fileAttachmentData")) null else o.optString("fileAttachmentData"), "file") ?: if (o.isNull("fileAttachmentPath")) null else o.optString("fileAttachmentPath"),
                fileAttachmentName = if (o.isNull("fileAttachmentName")) null else o.optString("fileAttachmentName"), fileAttachmentMimeType = if (o.isNull("fileAttachmentMimeType")) null else o.optString("fileAttachmentMimeType"), isProtected = o.optBoolean("isProtected"), protectionMethod = o.optString("protectionMethod", "PASSWORD"), protectionHash = if (o.isNull("protectionHash")) null else o.optString("protectionHash"), protectionSalt = if (o.isNull("protectionSalt")) null else o.optString("protectionSalt")))
        } }
        val folderArray = root.optJSONArray("folders") ?: JSONArray()
        val folders = buildList { for (i in 0 until folderArray.length()) {
            val o = folderArray.getJSONObject(i)
            add(NoteFolder(id = o.optLong("id"), name = o.getString("name"), pinned = o.optBoolean("pinned"), encrypted = o.optBoolean("encrypted"), authMethod = o.optString("authMethod", "PASSWORD"), pinnedToTop = o.optBoolean("pinnedToTop"), pinnedOrder = o.optInt("pinnedOrder"), pinnedNotification = o.optBoolean("pinnedNotification"), isDraft = o.optBoolean("isDraft"), displayOrder = o.optInt("displayOrder"), hidden = o.optBoolean("hidden"), archived = o.optBoolean("archived"), deletedAt = if (o.isNull("deletedAt")) null else o.optLong("deletedAt"), expiresAt = if (o.isNull("expiresAt")) null else o.optLong("expiresAt"), expireAction = if (o.isNull("expireAction")) null else o.optString("expireAction"),
                passwordHash = if (o.isNull("passwordHash")) null else o.optString("passwordHash"),
                salt = if (o.isNull("salt")) null else o.optString("salt"),
                createdAt = o.optLong("createdAt", System.currentTimeMillis()), updatedAt = o.optLong("updatedAt", System.currentTimeMillis()), coverImagePath = restoreImage(if (o.isNull("coverImageData")) null else o.optString("coverImageData"), "folder") ?: if (o.isNull("coverImagePath")) null else o.optString("coverImagePath"), parentFolderId = if (o.isNull("parentFolderId")) null else o.optLong("parentFolderId")))
        } }
        val attachmentArray = root.optJSONArray("folderAttachments") ?: JSONArray()
        val folderAttachments = buildList<FolderAttachment> { for (i in 0 until attachmentArray.length()) {
            val item = attachmentArray.getJSONObject(i)
            val path = restoreImage(if (item.isNull("data")) null else item.optString("data"), "folder-file") ?: continue
            add(FolderAttachment(id = item.optLong("id"), folderId = item.optLong("folderId"), name = item.optString("name", "attachment"), mimeType = item.optString("mimeType", "application/octet-stream"), path = path, sizeBytes = item.optLong("sizeBytes"), createdAt = item.optLong("createdAt", System.currentTimeMillis())))
        } }
        return BackupPayload(notes, folders, folderAttachments)
    }
}
