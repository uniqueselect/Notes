package com.unique.select.notes.backup

import android.content.Context
import android.net.Uri
import com.unique.select.notes.data.Note
import com.unique.select.notes.data.NoteRepository
import com.unique.select.notes.data.NoteFolder
import com.unique.select.notes.data.FolderAttachment
import com.unique.select.notes.RichNoteContent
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
import org.apache.commons.compress.archivers.sevenz.SevenZArchiveEntry
import org.apache.commons.compress.archivers.sevenz.SevenZFile
import org.apache.commons.compress.archivers.sevenz.SevenZMethod
import org.apache.commons.compress.archivers.sevenz.SevenZOutputFile
import org.apache.commons.compress.archivers.sevenz.SevenZMethodConfiguration
import org.tukaani.xz.LZMA2Options

object BackupManager {
    private const val ITERATIONS = 310_000

    private fun configure7zCompression(archive: SevenZOutputFile, methodName: String, level: Int) {
        val method = when (methodName.uppercase()) {
            "COPY" -> SevenZMethod.COPY
            "DEFLATE" -> SevenZMethod.DEFLATE
            "BZIP2" -> SevenZMethod.BZIP2
            else -> SevenZMethod.LZMA2
        }
        if (method == SevenZMethod.LZMA2) {
            archive.setContentMethods(listOf(SevenZMethodConfiguration(method, LZMA2Options(level.coerceIn(0, 9)))))
        } else {
            archive.setContentCompression(method)
        }
    }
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

    suspend fun writeToUri(context: Context, uri: Uri, repository: NoteRepository, password: CharArray? = null, noteId: Long? = null, folderId: Long? = null, noteIds: Set<Long>? = null, folderIds: Set<Long>? = null, exportFormat: String = "JSON", includeAttachments: Boolean = true, compressionMethod: String = "LZMA2", compressionLevel: Int = 6) = withContext(Dispatchers.IO) {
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
        if (exportFormat == "7Z" || password != null || (notes.size > 1 || folders.isNotEmpty() || includeAttachments)) {
            writeCleanArchive(context, uri, exportFormat, notes, folders, folderAttachments, password, compressionMethod, compressionLevel)
            return@withContext
        }
        if (exportFormat == "PDF") {
            val pdfText = exportContent(context, notes, folders, folderAttachments, "TXT")
            val bytes = createPdf(pdfText)
            context.contentResolver.openOutputStream(uri)?.use { it.write(bytes) } ?: error("Could not open the selected PDF destination.")
            return@withContext
        }
        val plain = if (exportFormat == "JSON") notesJson(context, notes, folders, folderAttachments) else exportContent(context, notes, folders, folderAttachments, exportFormat)
        context.contentResolver.openOutputStream(uri)?.bufferedWriter()?.use { it.write(plain) }
            ?: error("Could not open the selected export destination.")
    }

    fun folderPath(folderId: Long?, allFolders: List<NoteFolder>): String {
        if (folderId == null || folderId <= 0L) return ""
        val segments = mutableListOf<String>()
        var current: NoteFolder? = allFolders.firstOrNull { it.id == folderId }
        val visited = mutableSetOf<Long>()
        while (current != null && visited.add(current.id)) {
            val safeName = current.name.map { if (it.isLetterOrDigit() || it in " ._-()") it else '_' }.joinToString("").trim().trim('.').ifBlank { "Folder_${current.id}" }
            segments.add(0, safeName)
            current = current.parentFolderId?.let { pid -> allFolders.firstOrNull { it.id == pid } }
        }
        return if (segments.isEmpty()) "" else segments.joinToString("/") + "/"
    }

    fun safeFileName(raw: String, fallback: String): String {
        val clean = raw.map { if (it.isLetterOrDigit() || it in " ._-()") it else '_' }.joinToString("").trim().trim('.')
        return clean.ifBlank { fallback }.take(80)
    }

    private fun writeCleanArchive(
        context: Context,
        uri: Uri,
        format: String,
        notes: List<Note>,
        folders: List<NoteFolder>,
        folderAttachments: List<FolderAttachment>,
        password: CharArray?,
        compressionMethod: String,
        compressionLevel: Int
    ) {
        val archiveFile = File(context.cacheDir, "clean-export-${System.currentTimeMillis()}.7z")
        val archivePassword = password?.clone()
        try {
            val archiveWriter = if (archivePassword == null) SevenZOutputFile(archiveFile) else SevenZOutputFile(archiveFile, archivePassword)
            archiveWriter.use { archive ->
                configure7zCompression(archive, compressionMethod, compressionLevel)

                fun addBytes(entryPath: String, bytes: ByteArray) {
                    val entry = SevenZArchiveEntry().apply {
                        name = entryPath
                        size = bytes.size.toLong()
                        lastModifiedDate = java.util.Date()
                    }
                    archive.putArchiveEntry(entry)
                    archive.write(bytes)
                    archive.closeArchiveEntry()
                }

                fun addFile(file: File, entryPath: String) {
                    val entry = SevenZArchiveEntry().apply {
                        name = entryPath
                        size = file.length()
                        lastModifiedDate = java.util.Date(file.lastModified())
                    }
                    archive.putArchiveEntry(entry)
                    file.inputStream().buffered().use { input ->
                        val buffer = ByteArray(64 * 1024)
                        while (true) {
                            val count = input.read(buffer)
                            if (count < 0) break
                            archive.write(buffer, 0, count)
                        }
                    }
                    archive.closeArchiveEntry()
                }

                fun addStoredAttachment(path: String?, entryPath: String) {
                    if (path.isNullOrBlank()) return
                    val tmp = File(context.cacheDir, "bundle-${System.nanoTime()}.tmp")
                    try {
                        com.unique.select.notes.attachments.AttachmentStorage.copyPlainTo(path, tmp)
                        if (tmp.exists() && tmp.length() > 0) {
                            addFile(tmp, entryPath)
                        }
                    } finally {
                        tmp.delete()
                    }
                }

                notes.forEach { note ->
                    val dir = folderPath(note.folderId, folders)
                    val baseName = safeFileName(note.title, "Note_${note.id}")
                    when (format) {
                        "PDF" -> {
                            val pdfBytes = createPdf(buildString {
                                appendLine(note.title.ifBlank { "Untitled Note" })
                                appendLine("=".repeat(note.title.length.coerceAtLeast(14)))
                                appendLine()
                                appendLine(RichNoteContent.plainText(note.content))
                                if (!note.fileAttachmentName.isNullOrBlank()) {
                                    appendLine()
                                    appendLine("Attachment: ${note.fileAttachmentName}")
                                }
                            })
                            addBytes("$dir$baseName.pdf", pdfBytes)
                        }
                        "MARKDOWN" -> {
                            val md = "# ${note.title.ifBlank { "Untitled Note" }}\n\n${RichNoteContent.plainText(note.content)}\n"
                            addBytes("$dir$baseName.md", md.toByteArray(Charsets.UTF_8))
                        }
                        "HTML" -> {
                            val html = "<!doctype html><html><head><meta charset='utf-8'><title>${note.title}</title></head><body><h1>${note.title}</h1><div>${note.content}</div></body></html>"
                            addBytes("$dir$baseName.html", html.toByteArray(Charsets.UTF_8))
                        }
                        else -> {
                            val txt = "${note.title}\n\n${RichNoteContent.plainText(note.content)}\n"
                            addBytes("$dir$baseName.txt", txt.toByteArray(Charsets.UTF_8))
                        }
                    }

                    if (!note.imagePath.isNullOrBlank()) {
                        addStoredAttachment(note.imagePath, "$dir${baseName}_image.jpg")
                    }
                    if (!note.fileAttachmentPath.isNullOrBlank()) {
                        val safeAttName = safeFileName(note.fileAttachmentName ?: "file", "attachment")
                        addStoredAttachment(note.fileAttachmentPath, "$dir$safeAttName")
                    }
                }

                folders.forEach { folder ->
                    if (!folder.coverImagePath.isNullOrBlank()) {
                        val dir = folderPath(folder.id, folders)
                        addStoredAttachment(folder.coverImagePath, "${dir}cover.jpg")
                    }
                }

                folderAttachments.forEach { attachment ->
                    val dir = folderPath(attachment.folderId, folders)
                    val safeAttName = safeFileName(attachment.name, "attachment_${attachment.id}")
                    addStoredAttachment(attachment.path, "$dir$safeAttName")
                }
            }
            context.contentResolver.openOutputStream(uri)?.use { output ->
                archiveFile.inputStream().buffered().use { it.copyTo(output) }
            } ?: error("Could not write export to selected destination.")
        } finally {
            archivePassword?.fill('\u0000')
            archiveFile.delete()
        }
    }

    private fun exportContent(context: Context, notes: List<Note>, folders: List<NoteFolder>, folderAttachments: List<FolderAttachment>, format: String): String {
        if (format == "JSON") return notesJson(context, notes, folders)
        fun esc(value: String) = value.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")
        return when (format) {
            "TXT" -> buildString {
                folders.forEach { append("FOLDER: ").append(it.name).append('\n') }
                notes.forEach { n ->
                    append("TITLE: ").append(n.title).append('\n').append(RichNoteContent.plainText(n.content)).append("\n")
                    n.fileAttachmentName?.let { append("FILE ATTACHMENT: ").append(it).append('\n') }
                    if (!n.imagePath.isNullOrBlank()) append("IMAGE ATTACHMENT: included in the attachments/ directory inside the 7z archive\n")
                    append('\n')
                }
                folderAttachments.forEach { a -> append("FOLDER FILE: ").append(folders.firstOrNull { f -> f.id == a.folderId }?.name ?: "Folder").append(" / ").append(a.name).append(" (").append(a.mimeType).append(")\n") }
            }
            "MARKDOWN" -> buildString {
                folders.forEach { append("## Folder: ").append(it.name).append("\n\n") }
                notes.forEach { n ->
                    append("# ").append(n.title.ifBlank { "Untitled note" }).append("\n\n").append(RichNoteContent.plainText(n.content)).append("\n\n")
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
                    append("<article><h1>").append(esc(n.title)).append("</h1>").append(RichNoteContent.toEditorHtml(n.content))
                    n.fileAttachmentName?.let { append("<p>File attachment: ").append(esc(it)).append("</p>") }
                    if (!n.imagePath.isNullOrBlank()) append("<p>Image attachment: included under attachments/</p>")
                    append("</article>")
                }
                folderAttachments.forEach { append("<p>Folder file: ").append(esc(folders.firstOrNull { folder -> folder.id == it.folderId }?.name ?: "Folder")).append(" / ").append(esc(it.name)).append(" (").append(esc(it.mimeType)).append(")</p>") }
                append("</body></html>")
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

    fun extract7zPayload(archiveFile: File, password: CharArray? = null): String? {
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
        return null
    }

    fun parseArchiveIntoPayload(archiveFile: File, password: CharArray? = null, context: Context, targetFolderId: Long? = null): BackupPayload {
        val notes = mutableListOf<Note>()
        val folders = mutableListOf<NoteFolder>()
        val folderAttachments = mutableListOf<FolderAttachment>()
        val folderMap = mutableMapOf<String, Long>()
        var nextFolderId = -100L

        val builder = SevenZFile.builder().setFile(archiveFile).setMaxMemoryLimitKiB(262144)
        if (password != null) builder.setPassword(password)
        builder.get().use { archive ->
            var entry = archive.nextEntry
            while (entry != null) {
                if (!entry.isDirectory) {
                    val entryName = entry.name.replace('\\', '/')
                    val segments = entryName.split('/')
                    val fileName = segments.last()
                    val folderSegments = segments.dropLast(1)

                    var parentId = targetFolderId
                    var currentPath = ""
                    folderSegments.forEach { seg ->
                        currentPath = if (currentPath.isEmpty()) seg else "$currentPath/$seg"
                        val existingId = folderMap[currentPath]
                        if (existingId != null) {
                            parentId = existingId
                        } else {
                            val fId = nextFolderId--
                            folderMap[currentPath] = fId
                            folders.add(NoteFolder(id = fId, name = seg, parentFolderId = parentId, displayOrder = folders.size + 1))
                            parentId = fId
                        }
                    }

                    val bytes = java.io.ByteArrayOutputStream(entry.size.coerceAtLeast(0).coerceAtMost(32 * 1024 * 1024).toInt()).also { out ->
                        val buf = ByteArray(16 * 1024)
                        while (true) {
                            val c = archive.read(buf)
                            if (c < 0) break
                            out.write(buf, 0, c)
                        }
                    }.toByteArray()

                    val ext = fileName.substringAfterLast('.', "").lowercase()
                    if (ext in setOf("txt", "md", "html", "pdf")) {
                        val title = fileName.substringBeforeLast('.')
                        val text = if (ext == "pdf") "PDF Note: $title" else bytes.toString(Charsets.UTF_8)
                        notes.add(Note(title = title, content = text, folderId = parentId, displayOrder = notes.size + 1))
                    } else {
                        val savedFile = com.unique.select.notes.attachments.AttachmentStorage.saveEncryptedBytes(context, bytes, "archive-extract")
                        if (savedFile != null) {
                            folderAttachments.add(FolderAttachment(folderId = parentId ?: 0L, name = fileName, mimeType = "application/octet-stream", path = savedFile, sizeBytes = bytes.size.toLong()))
                        }
                    }
                }
                entry = archive.nextEntry
            }
        }
        return BackupPayload(notes, folders, folderAttachments)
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
