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

class RestoreActivity : FragmentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val repo = NoteRepository(NotesDatabase.get(application).noteDao(), NotesDatabase.get(application).folderDao(), NotesDatabase.get(application))
        setContent {
            val scope = rememberCoroutineScope()
            var raw by remember { mutableStateOf<String?>(null) }
            var password by remember { mutableStateOf("") }
            var needsPassword by remember { mutableStateOf(false) }
            var message by remember { mutableStateOf("Select a backup file to restore.") }
            val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
                if (uri != null) scope.launch {
                    runCatching { withContext(Dispatchers.IO) { contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() } ?: error("Cannot read selected file") } }
                        .onSuccess { text -> raw = text; needsPassword = runCatching { JSONObject(text).optString("format") == "unique-select-notes-encrypted" }.getOrDefault(false); message = if (needsPassword) "This backup is password protected." else "Ready to restore backup." }
                        .onFailure { message = "Could not read backup: ${it.message}" }
                }
            }
            val dark = getSharedPreferences("unique_select_settings", MODE_PRIVATE).getString("theme", "DARK") != "LIGHT"
            UniqueNotesTheme(dark = dark) {
                AppLockGate {
                AlertDialog(onDismissRequest = { finish() }, title = { Text("Restore Backup") }, text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(message)
                        if (needsPassword) OutlinedTextField(password, { password = it }, Modifier.fillMaxWidth(), label = { Text("Backup password") }, singleLine = true)
                        TextButton(onClick = { picker.launch(arrayOf("application/json", "application/octet-stream", "text/*")) }) { Text("Choose backup file") }
                    }
                }, confirmButton = { TextButton(enabled = raw != null && (!needsPassword || password.isNotEmpty()), onClick = {
                    scope.launch {
                        runCatching { repo.importPayload(BackupManager.parsePayload(raw!!, if (needsPassword) password.toCharArray() else null)) }
                            .onSuccess { message = "Backup restored."; needsPassword = false; raw = null }
                            .onFailure { message = "Restore failed. Check the password and backup file. (${it.message})" }
                    }
                }) { Text("Restore") } }, dismissButton = { TextButton(onClick = { finish() }) { Text("Close") } })
            }
        }
    }
}
}
