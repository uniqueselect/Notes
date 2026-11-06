package com.unique.select.notes.notifications

import android.os.Bundle
import androidx.fragment.app.FragmentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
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
            var message by remember { mutableStateOf("Select a backup file to restore.") }
            val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
                if (uri != null) scope.launch {
                    runCatching {
                        withContext(Dispatchers.IO) {
                            val file = File(cacheDir, "restore-${System.currentTimeMillis()}.bin")
                            contentResolver.openInputStream(uri)?.use { input -> file.outputStream().use { output -> input.copyTo(output) } } ?: error("Cannot read selected file")
                            val signature = ByteArray(6).also { bytes -> file.inputStream().use { it.read(bytes) } }
                            if (SevenZFile.matches(signature, signature.size)) {
                                archivePath = file.absolutePath; encrypted7z = true; raw = null; needsPassword = true
                                "7z archive selected. Enter its password if protected; leave it blank for a normal archive."
                            } else {
                                val text = file.readText(Charsets.UTF_8)
                                val format = runCatching { JSONObject(text).optString("format") }.getOrDefault("")
                                raw = text; archivePath = null; encrypted7z = format == "unique-select-notes-7z-encrypted"
                                needsPassword = encrypted7z || format == "unique-select-notes-encrypted"
                                if (encrypted7z) "This is a password-protected 7z app container."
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
                    AlertDialog(onDismissRequest = { finish() }, title = { Text("Restore Backup") }, text = {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(message)
                            if (needsPassword) OutlinedTextField(password, { password = it }, Modifier.fillMaxWidth(), label = { Text("Backup password") }, singleLine = true)
                            TextButton(onClick = { picker.launch(arrayOf("application/json", "application/octet-stream", "text/*", "application/x-7z-compressed")) }) { Text("Choose backup file") }
                        }
                    }, confirmButton = { TextButton(enabled = (raw != null || archivePath != null) && (!needsPassword || password.isNotEmpty() || archivePath != null), onClick = {
                        scope.launch {
                            runCatching {
                                val json = withContext(Dispatchers.IO) {
                                    when {
                                        encrypted7z && archivePath != null -> BackupManager.extract7zPayload(File(archivePath!!), password.takeIf { it.isNotBlank() }?.toCharArray())
                                        encrypted7z && raw != null -> {
                                            val bytes = BackupManager.decrypt7zContainer(raw!!, password.toCharArray())
                                            val temp = File(cacheDir, "restore-legacy-${System.currentTimeMillis()}.7z")
                                            temp.writeBytes(bytes)
                                            try { BackupManager.extract7zPayload(temp) } finally { temp.delete() }
                                        }
                                        archivePath != null -> BackupManager.extract7zPayload(File(archivePath!!))
                                        else -> raw!!
                                    }
                                }
                                repo.importPayload(BackupManager.parsePayload(json, if (needsPassword && !encrypted7z) password.toCharArray() else null, this@RestoreActivity))
                            }.onSuccess { message = "Backup restored."; needsPassword = false; encrypted7z = false; raw = null; archivePath = null; password = "" }
                                .onFailure { message = "Restore failed. Check the password and backup file. (${it.message})" }
                        }
                    }) { Text("Restore") } }, dismissButton = { TextButton(onClick = { finish() }) { Text("Close") } })
                }
            }
        }
    }
}
