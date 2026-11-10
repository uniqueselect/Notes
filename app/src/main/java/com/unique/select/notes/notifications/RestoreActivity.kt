package com.unique.select.notes.notifications

import android.os.Bundle
import androidx.fragment.app.FragmentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.clickable
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.unique.select.notes.UniqueNotesTheme
import com.unique.select.notes.security.AppLockGate
import com.unique.select.notes.backup.BackupManager
import com.unique.select.notes.data.NoteRepository
import com.unique.select.notes.data.NotesDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import org.apache.commons.compress.archivers.sevenz.SevenZFile
import java.io.File

class RestoreActivity : FragmentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val database = NotesDatabase.get(application)
        val repo = NoteRepository(database.noteDao(), database.folderDao(), database)
        setContent {
            val scope = rememberCoroutineScope()
            var raw by remember { mutableStateOf<String?>(null) }
            var archivePath by remember { mutableStateOf<String?>(null) }
            var encrypted7z by remember { mutableStateOf(false) }
            var password by remember { mutableStateOf("") }
            var needsPassword by remember { mutableStateOf(false) }
            var message by remember { mutableStateOf("Select a backup or 7z archive file to import.") }
            var archiveMode by remember { mutableStateOf("EXTRACT_ROOT") } // "EXTRACT_ROOT", "EXTRACT_FOLDER", "IMPORT_ATTACHMENT"
            var newFolderName by remember { mutableStateOf("Imported Archive") }
            val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
                if (uri != null) scope.launch {
                    runCatching {
                        withContext(Dispatchers.IO) {
                            val file = File(cacheDir, "restore-${System.currentTimeMillis()}.bin")
                            contentResolver.openInputStream(uri)?.use { input -> file.outputStream().use { output -> input.copyTo(output) } } ?: error("Cannot read selected file")
                            val signature = ByteArray(6).also { bytes -> file.inputStream().use { it.read(bytes) } }
                            if (SevenZFile.matches(signature, signature.size)) {
                                archivePath = file.absolutePath; encrypted7z = true; raw = null; needsPassword = true
                                "7z archive selected. Choose import or extraction mode below."
                            } else {
                                val text = file.readText(Charsets.UTF_8)
                                val format = runCatching { JSONObject(text).optString("format") }.getOrDefault("")
                                raw = text; archivePath = null; encrypted7z = format == "unique-select-notes-7z-encrypted"
                                needsPassword = encrypted7z || format == "unique-select-notes-encrypted"
                                if (encrypted7z) "This is a password-protected 7z container."
                                else if (needsPassword) "This backup is password protected."
                                else "Ready to restore backup."
                            }
                        }
                    }.onSuccess { message = it }
                        .onFailure { message = "Could not read backup: ${it.message}"; raw = null; archivePath = null }
                }
            }
            val dark = getSharedPreferences("unique_select_settings", MODE_PRIVATE).getString("theme", "DARK") != "LIGHT"
            UniqueNotesTheme(dark = dark) {
                AppLockGate {
                    AlertDialog(
                        onDismissRequest = { finish() },
                        title = { Text("Restore / Import") },
                        text = {
                            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text(message, style = MaterialTheme.typography.bodyMedium)
                                if (needsPassword) {
                                    OutlinedTextField(password, { password = it }, Modifier.fillMaxWidth(), label = { Text("Archive password (leave blank if none)") }, singleLine = true)
                                }
                                if (archivePath != null) {
                                    Text("Archive action", fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold, style = MaterialTheme.typography.labelLarge)
                                    Surface(Modifier.fillMaxWidth().clickable { archiveMode = "EXTRACT_ROOT" }, shape = androidx.compose.foundation.shape.RoundedCornerShape(8.dp), color = if (archiveMode == "EXTRACT_ROOT") MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant, border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.3f))) {
                                        Row(Modifier.padding(10.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                                            RadioButton(selected = archiveMode == "EXTRACT_ROOT", onClick = { archiveMode = "EXTRACT_ROOT" })
                                            Spacer(Modifier.width(8.dp))
                                            Column {
                                                Text("Uncompress to Root", fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold)
                                                Text("Extract all notes and files into their folders or root.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            }
                                        }
                                    }
                                    Surface(Modifier.fillMaxWidth().clickable { archiveMode = "EXTRACT_FOLDER" }, shape = androidx.compose.foundation.shape.RoundedCornerShape(8.dp), color = if (archiveMode == "EXTRACT_FOLDER") MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant, border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.3f))) {
                                        Column(Modifier.padding(10.dp)) {
                                            Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                                                RadioButton(selected = archiveMode == "EXTRACT_FOLDER", onClick = { archiveMode = "EXTRACT_FOLDER" })
                                                Spacer(Modifier.width(8.dp))
                                                Text("Uncompress into Folder", fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold)
                                            }
                                            if (archiveMode == "EXTRACT_FOLDER") {
                                                Spacer(Modifier.height(6.dp))
                                                OutlinedTextField(newFolderName, { newFolderName = it }, Modifier.fillMaxWidth(), label = { Text("Destination folder name") }, singleLine = true)
                                            }
                                        }
                                    }
                                    Surface(Modifier.fillMaxWidth().clickable { archiveMode = "IMPORT_ATTACHMENT" }, shape = androidx.compose.foundation.shape.RoundedCornerShape(8.dp), color = if (archiveMode == "IMPORT_ATTACHMENT") MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant, border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.3f))) {
                                        Row(Modifier.padding(10.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                                            RadioButton(selected = archiveMode == "IMPORT_ATTACHMENT", onClick = { archiveMode = "IMPORT_ATTACHMENT" })
                                            Spacer(Modifier.width(8.dp))
                                            Column {
                                                Text("Import as-is (File Attachment)", fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold)
                                                Text("Preserves the archive as a single intact file attachment.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            }
                                        }
                                    }
                                }
                                OutlinedButton(onClick = { picker.launch(arrayOf("*/*", "application/json", "application/octet-stream", "text/*", "application/x-7z-compressed")) }, modifier = Modifier.fillMaxWidth()) {
                                    Text(if (archivePath == null && raw == null) "Choose backup or archive file" else "Choose another file")
                                }
                            }
                        },
                        confirmButton = {
                            Button(
                                enabled = (raw != null || archivePath != null) && (!needsPassword || password.isNotEmpty() || archivePath != null),
                                onClick = {
                                    scope.launch {
                                        runCatching {
                                            if (archivePath != null && archiveMode == "IMPORT_ATTACHMENT") {
                                                withContext(Dispatchers.IO) {
                                                    val file = File(archivePath!!)
                                                    val storedPath = com.unique.select.notes.attachments.AttachmentStorage.saveEncryptedBytes(this@RestoreActivity, file.readBytes(), "imported-archive")
                                                    repo.addFolderAttachment(0L, com.unique.select.notes.attachments.AttachmentStorage.StoredFile(storedPath, file.name, "application/x-7z-compressed"))
                                                }
                                                message = "Archive imported as attachment."
                                            } else {
                                                val payload = withContext(Dispatchers.IO) {
                                                    when {
                                                        encrypted7z && archivePath != null -> {
                                                            val json = BackupManager.extract7zPayload(File(archivePath!!), password.takeIf { it.isNotBlank() }?.toCharArray())
                                                            if (json != null) {
                                                                BackupManager.parsePayload(json, password.takeIf { it.isNotBlank() }?.toCharArray(), this@RestoreActivity)
                                                            } else {
                                                                val targetFId: Long? = if (archiveMode == "EXTRACT_FOLDER" && newFolderName.isNotBlank()) {
                                                                    repo.saveFolderDraft(newFolderName)
                                                                } else null
                                                                BackupManager.parseArchiveIntoPayload(File(archivePath!!), password.takeIf { it.isNotBlank() }?.toCharArray(), this@RestoreActivity, targetFId)
                                                            }
                                                        }
                                                        archivePath != null -> {
                                                            val json = BackupManager.extract7zPayload(File(archivePath!!))
                                                            if (json != null) {
                                                                BackupManager.parsePayload(json, null, this@RestoreActivity)
                                                            } else {
                                                                val targetFId: Long? = if (archiveMode == "EXTRACT_FOLDER" && newFolderName.isNotBlank()) {
                                                                    repo.saveFolderDraft(newFolderName)
                                                                } else null
                                                                BackupManager.parseArchiveIntoPayload(File(archivePath!!), null, this@RestoreActivity, targetFId)
                                                            }
                                                        }
                                                        else -> {
                                                            BackupManager.parsePayload(raw!!, if (needsPassword && !encrypted7z) password.toCharArray() else null, this@RestoreActivity)
                                                        }
                                                    }
                                                }
                                                repo.importPayload(payload)
                                                message = "Backup/Archive successfully imported!"
                                            }
                                        }.onSuccess { needsPassword = false; encrypted7z = false; raw = null; archivePath = null; password = "" }
                                            .onFailure { message = "Restore failed. (${it.message})" }
                                    }
                                }
                            ) { Text("Proceed") }
                        },
                        dismissButton = { TextButton(onClick = { finish() }) { Text("Close") } }
                    )
                }
            }
        }
    }
}
