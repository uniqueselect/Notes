package com.unique.select.notes.notifications

import android.net.Uri
import android.os.Bundle
import androidx.fragment.app.FragmentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.documentfile.provider.DocumentFile
import com.unique.select.notes.UniqueNotesTheme
import com.unique.select.notes.security.AppLockGate
import com.unique.select.notes.backup.BackupManager
import com.unique.select.notes.data.NoteRepository
import com.unique.select.notes.data.NotesDatabase
import kotlinx.coroutines.launch

class BackupActivity : FragmentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val repo = NoteRepository(NotesDatabase.get(application).noteDao(), NotesDatabase.get(application).folderDao(), NotesDatabase.get(application))
        val noteId = intent.getLongExtra(NoteNotifications.EXTRA_NOTE_ID, 0L).takeIf { it > 0L }
        val folderId = intent.getLongExtra("folder_id", 0L).takeIf { it > 0L }
        val noteIds = intent.getLongArrayExtra("note_ids")?.toSet()?.takeIf { it.isNotEmpty() }
        val folderIds = intent.getLongArrayExtra("folder_ids")?.toSet()?.takeIf { it.isNotEmpty() }
        val prefs = getSharedPreferences("unique_select_settings", MODE_PRIVATE)
        setContent {
            val scope = rememberCoroutineScope()
            var protected by remember { mutableStateOf(intent.getBooleanExtra("protected_default", false)) }
            var password by remember { mutableStateOf("") }
            var destination by remember { mutableStateOf("saved") }
            var status by remember { mutableStateOf("") }
            var pendingFolderPick by remember { mutableStateOf(false) }
            var rememberPickedFolder by remember { mutableStateOf(false) }
            fun saveTo(uri: Uri) {
                scope.launch {
                    runCatching { BackupManager.writeToUri(this@BackupActivity, uri, repo, if (protected) password.toCharArray() else null, noteId, folderId, noteIds, folderIds) }
                        .onSuccess { status = "Backup saved successfully." }.onFailure { status = "Backup failed: ${it.message}" }
                }
            }
            fun saveInFolder(treeUri: Uri) {
                val folder = DocumentFile.fromTreeUri(this@BackupActivity, treeUri)
                val filename = "${when { noteId != null -> "Unique-Select-Note-$noteId"; folderId != null -> "Unique-Select-Folder-$folderId"; noteIds != null -> "Unique-Select-Selected-Notes"; folderIds != null -> "Unique-Select-Selected-Folders"; else -> "Unique-Select-Notes" }}-${System.currentTimeMillis()}.${if (protected) "usn" else "json"}"
                if (folder == null || !folder.canWrite()) { status = "The selected backup location is unavailable or read-only."; return }
                val file = folder.createFile(if (protected) "application/octet-stream" else "application/json", filename)
                if (file == null) { status = "Could not create a backup file in that folder."; return }
                saveTo(file.uri)
            }
            val folderPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
                if (uri != null) {
                    contentResolver.takePersistableUriPermission(uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
                    if (rememberPickedFolder) prefs.edit().putString("backup_tree", uri.toString()).apply()
                    if (pendingFolderPick) { pendingFolderPick = false; rememberPickedFolder = false; saveInFolder(uri) }
                } else pendingFolderPick = false
            }
            fun chooseSavedLocation() {
                val savedValue = prefs.getString("backup_tree", null)
                val saved = savedValue?.takeIf { it.isNotBlank() }?.let(Uri::parse)
                if (saved == null) {
                    pendingFolderPick = true
                    rememberPickedFolder = true
                    folderPicker.launch(null)
                } else {
                    val folder = DocumentFile.fromTreeUri(this@BackupActivity, saved)
                    if (folder?.canWrite() != true) {
                        status = "The saved backup location is unavailable. Choose a new location."
                        pendingFolderPick = true
                        rememberPickedFolder = true
                        folderPicker.launch(null)
                    } else {
                        // Saved Location is a direct write; do not invoke the folder picker again.
                        saveInFolder(saved)
                    }
                }
            }
            val dark = getSharedPreferences("unique_select_settings", MODE_PRIVATE).getString("theme", "DARK") != "LIGHT"
            UniqueNotesTheme(dark = dark) {
                AppLockGate {
                AlertDialog(onDismissRequest = { finish() }, title = { Text(when { noteId != null -> "Backup This Note"; folderId != null -> "Backup This Folder"; noteIds != null -> "Export Selected Notes (${noteIds.size})"; folderIds != null -> "Export Selected Folders (${folderIds.size})"; else -> "Backup All Notes" }) }, text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Backup type")
                        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) { RadioButton(!protected, { protected = false }); Text("Normal backup", Modifier.clickable { protected = false }) }
                        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) { RadioButton(protected, { protected = true }); Text("Password-protected backup", Modifier.clickable { protected = true }) }
                        if (protected) OutlinedTextField(password, { password = it }, Modifier.fillMaxWidth(), label = { Text("Backup password (minimum 8 characters)") }, singleLine = true)
                        HorizontalDivider()
                        Text("Save location")
                        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) { RadioButton(destination == "saved", { destination = "saved" }); Text("Saved Location", Modifier.clickable { destination = "saved" }) }
                        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) { RadioButton(destination == "different", { destination = "different" }); Text("Different Location", Modifier.clickable { destination = "different" }) }
                        Text("Saved folder: ${if (prefs.getString("backup_tree", null).isNullOrBlank()) "Not selected" else "Configured"}", style = MaterialTheme.typography.bodySmall)
                        if (status.isNotBlank()) Text(status)
                    }
                }, confirmButton = { TextButton(enabled = !protected || password.length >= 8, onClick = {
                    if (destination == "different") { pendingFolderPick = true; rememberPickedFolder = false; folderPicker.launch(null) } else chooseSavedLocation()
                }) { Text("Continue") } }, dismissButton = { TextButton(onClick = { finish() }) { Text("Cancel") } })
            }
        }
    }

}
}
