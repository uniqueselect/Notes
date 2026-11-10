package com.unique.select.notes.notifications

import android.net.Uri
import android.os.Bundle
import androidx.fragment.app.FragmentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.documentfile.provider.DocumentFile
import androidx.core.content.FileProvider
import android.content.Intent
import android.content.ClipData
import java.io.File
import com.unique.select.notes.UniqueNotesTheme
import com.unique.select.notes.security.AppLockGate
import com.unique.select.notes.backup.BackupManager
import com.unique.select.notes.data.NoteRepository
import com.unique.select.notes.data.NotesDatabase
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.runtime.SideEffect
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.BorderStroke
import androidx.compose.ui.Alignment
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*

class BackupActivity : FragmentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val repo = NoteRepository(NotesDatabase.get(application).noteDao(), NotesDatabase.get(application).folderDao(), NotesDatabase.get(application))
        val noteId = intent.getLongExtra(NoteNotifications.EXTRA_NOTE_ID, 0L).takeIf { it > 0L }
        val folderId = intent.getLongExtra("folder_id", 0L).takeIf { it > 0L }
        val noteIds = intent.getLongArrayExtra("note_ids")?.toSet()?.takeIf { it.isNotEmpty() }
        val folderIds = intent.getLongArrayExtra("folder_ids")?.toSet()?.takeIf { it.isNotEmpty() }
        val shareMode = intent.getBooleanExtra("share_mode", false)
        val forcedProtectionFromIntent = intent.getBooleanExtra("protected_default", false)
        val prefs = getSharedPreferences("unique_select_settings", MODE_PRIVATE)
        setContent {
            val scope = rememberCoroutineScope()
            var protected by remember { mutableStateOf(forcedProtectionFromIntent) }
            var mustProtect by remember { mutableStateOf(forcedProtectionFromIntent) }
            var protectionCheckComplete by remember { mutableStateOf(forcedProtectionFromIntent) }
            LaunchedEffect(noteId, folderId, noteIds, folderIds) {
                if (!forcedProtectionFromIntent) {
                    val required = withContext(Dispatchers.IO) {
                        when {
                            noteId != null -> repo.get(noteId)?.let { it.isProtected || it.encrypted } == true
                            noteIds != null -> repo.allForBackup().any { it.id in noteIds && (it.isProtected || it.encrypted) }
                            folderId != null || folderIds != null -> {
                                val allFolders = repo.allFolders()
                                val allNotes = repo.allForBackup()
                                val roots = folderIds ?: setOfNotNull(folderId)
                                val tree = roots.toMutableSet()
                                var changed = true
                                while (changed) {
                                    changed = false
                                    allFolders.filter { it.parentFolderId != null && it.parentFolderId in tree && it.id !in tree }.forEach { if (tree.add(it.id)) changed = true }
                                }
                                allFolders.any { it.id in tree && it.encrypted } || allNotes.any { it.folderId != null && it.folderId in tree && (it.isProtected || it.encrypted) }
                            }
                            else -> repo.allForBackup().any { it.isProtected || it.encrypted } || repo.allFolders().any { it.encrypted }
                        }
                    }
                    if (required) { mustProtect = true; protected = true }
                }
                protectionCheckComplete = true
            }
            var exportFormat by remember { mutableStateOf(intent.getStringExtra("export_format") ?: if (forcedProtectionFromIntent) "7Z" else "JSON") }
            var includeAttachments by remember { mutableStateOf(true) }
            LaunchedEffect(protected) { if (protected) exportFormat = "7Z" }
            var formatSearch by remember { mutableStateOf("") }
            var compressionMethod by remember { mutableStateOf("LZMA2") }
            var compressionLevel by remember { mutableStateOf(6f) }
            var compressionMenu by remember { mutableStateOf(false) }
            var exportName by remember { mutableStateOf("") }
            var password by remember { mutableStateOf("") }
            var destination by remember { mutableStateOf(if (shareMode) "share" else "saved") }
            var status by remember { mutableStateOf("") }
            var pendingFolderPick by remember { mutableStateOf(false) }
            var rememberPickedFolder by remember { mutableStateOf(false) }
            fun outputExtension(): String {
                val bundle = includeAttachments && exportFormat in setOf("TXT", "MARKDOWN", "HTML", "PDF") && !protected
                return when { protected || exportFormat == "7Z" || bundle -> "7z"; exportFormat == "MARKDOWN" -> "md"; else -> exportFormat.lowercase() }
            }
            fun resolvedExportName(): String {
                val base = exportName.trim().ifBlank { "Unique-Select-Notes" }.replace(Regex("[\\/:*?\"<>|]"), "_").trim().trim('.').ifBlank { "Unique-Select-Notes" }
                return if (base.contains('.') && base.substringAfterLast('.').isNotBlank()) base else "$base.${outputExtension()}"
            }
            fun saveTo(uri: Uri) {
                scope.launch {
                    runCatching { BackupManager.writeToUri(this@BackupActivity, uri, repo, if (protected) password.toCharArray() else null, noteId, folderId, noteIds, folderIds, exportFormat, includeAttachments, compressionMethod, compressionLevel.toInt()) }
                        .onSuccess { status = "Backup saved successfully." }.onFailure { status = "Backup failed: ${it.message}" }
                }
            }
            fun shareToCache() {
                scope.launch {
                    val textBundle = includeAttachments && exportFormat in setOf("TXT", "MARKDOWN", "HTML", "PDF") && !protected
                    val extension = outputExtension()
                    val mime = when {
                        textBundle -> "application/x-7z-compressed"
                        protected && exportFormat == "7Z" -> "application/x-7z-compressed"
                        protected -> "application/octet-stream"
                        else -> when (exportFormat) { "TXT" -> "text/plain"; "MARKDOWN" -> "text/markdown"; "HTML" -> "text/html"; "PDF" -> "application/pdf"; "7Z" -> "application/x-7z-compressed"; else -> "application/json" }
                    }
                    val output = File(cacheDir, "shared/${resolvedExportName()}").apply { parentFile?.mkdirs() }
                    runCatching {
                        val uri = FileProvider.getUriForFile(this@BackupActivity, "${packageName}.fileprovider", output)
                        BackupManager.writeToUri(this@BackupActivity, uri, repo, if (protected) password.toCharArray() else null, noteId, folderId, noteIds, folderIds, exportFormat, includeAttachments, compressionMethod, compressionLevel.toInt())
                        val send = Intent(Intent.ACTION_SEND).apply {
                            type = mime
                            putExtra(Intent.EXTRA_STREAM, uri)
                            putExtra(Intent.EXTRA_TITLE, output.name)
                            clipData = ClipData.newUri(contentResolver, output.name, uri)
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                        startActivity(Intent.createChooser(send, "Share ${output.name}"))
                        finish()
                    }.onFailure { status = "Share failed: ${it.message}" }
                }
            }

            fun saveInFolder(treeUri: Uri) {
                val folder = DocumentFile.fromTreeUri(this@BackupActivity, treeUri)
                val textBundle = includeAttachments && exportFormat in setOf("TXT", "MARKDOWN", "HTML", "PDF") && !protected
                val extension = outputExtension()
                val filename = resolvedExportName()
                if (folder == null || !folder.canWrite()) { status = "The selected backup location is unavailable or read-only."; return }
                val mime = when {
                    textBundle -> "application/x-7z-compressed"
                    protected && exportFormat != "7Z" -> "application/octet-stream"
                    else -> when (exportFormat) { "TXT" -> "text/plain"; "MARKDOWN" -> "text/markdown"; "HTML" -> "text/html"; "PDF" -> "application/pdf"; "7Z" -> "application/x-7z-compressed"; else -> "application/json" }
                }
                val file = folder.createFile(mime, filename)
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
                Dialog(onDismissRequest = { finish() }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
                    val dialogWindow = (LocalView.current.parent as? DialogWindowProvider)?.window
                    SideEffect {
                        dialogWindow?.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(android.graphics.Color.TRANSPARENT))
                        dialogWindow?.addFlags(android.view.WindowManager.LayoutParams.FLAG_DIM_BEHIND)
                        dialogWindow?.setDimAmount(if (dark) 0.62f else 0.34f)
                        if (android.os.Build.VERSION.SDK_INT >= 31) {
                            dialogWindow?.addFlags(android.view.WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
                            dialogWindow?.attributes = dialogWindow?.attributes?.apply { blurBehindRadius = if (dark) 34 else 26 } ?: return@SideEffect
                        }
                    }
                    Card(Modifier.fillMaxSize().padding(8.dp), shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                        Column(Modifier.fillMaxSize().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(when { noteId != null -> "Backup This Note"; folderId != null -> "Backup This Folder"; noteIds != null -> "Export Selected Notes (${noteIds.size})"; folderIds != null -> "Export Selected Folders (${folderIds.size})"; else -> "Backup All Notes" }, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)

                            Column(Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text("Export format", fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.labelLarge)
                                val exportFormats = listOf(
                                    Triple("7Z", Icons.Default.FolderZip, "7-Zip clean archive"),
                                    Triple("TXT", Icons.Default.Description, "Plain text"),
                                    Triple("PDF", Icons.Default.PictureAsPdf, "Portable document"),
                                    Triple("MARKDOWN", Icons.Default.Code, "Markdown"),
                                    Triple("HTML", Icons.Default.Language, "Web document"),
                                    Triple("JSON", Icons.Default.DataObject, "Structured data")
                                ).filter { !protected || it.first == "7Z" }

                                exportFormats.chunked(3).forEach { rowFormats ->
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        rowFormats.forEach { (format, icon, description) ->
                                            Surface(
                                                modifier = Modifier.weight(1f).clickable { exportFormat = format; status = "" },
                                                shape = RoundedCornerShape(10.dp),
                                                color = if (exportFormat == format) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                                                border = BorderStroke(1.dp, if (exportFormat == format) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
                                            ) {
                                                Column(Modifier.padding(vertical = 8.dp, horizontal = 4.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                                    Icon(icon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                                                    Text(format, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, maxLines = 1)
                                                    Text(description, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                                                }
                                            }
                                        }
                                        repeat(3 - rowFormats.size) { Spacer(Modifier.weight(1f)) }
                                    }
                                }

                                OutlinedTextField(
                                    value = exportName,
                                    onValueChange = { exportName = it },
                                    modifier = Modifier.fillMaxWidth(),
                                    label = { Text("Export filename") },
                                    placeholder = { Text("My_Notes.${outputExtension()}") },
                                    singleLine = true
                                )

                                if (!protected && exportFormat in setOf("TXT", "MARKDOWN", "HTML", "PDF", "7Z")) {
                                    Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(10.dp), color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f), border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))) {
                                        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                                Text("Include all files & attachments", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                                                Text("Clean file-manager archive. Notes saved as ${exportFormat.lowercase()}, folder structure preserved, no metadata JSON inside.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            }
                                            Switch(checked = includeAttachments, onCheckedChange = { includeAttachments = it })
                                        }
                                    }
                                }

                                if (protected) {
                                    Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(10.dp), color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f), border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f))) {
                                        Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                            Text("AES-256 Protected Archive", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                                            Text("Standard 7z AES-256 encryption. Files and notes are packed into a clean archive.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onPrimaryContainer)
                                        }
                                    }
                                }

                                Text("Archive encryption", fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.labelLarge)
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Surface(
                                        modifier = Modifier.weight(1f).clickable(enabled = !mustProtect && protectionCheckComplete) { protected = false; status = "" },
                                        shape = RoundedCornerShape(10.dp),
                                        color = if (!protected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                                        border = BorderStroke(1.dp, if (!protected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
                                    ) {
                                        Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                            RadioButton(!protected, { if (!mustProtect && protectionCheckComplete) { protected = false; status = "" } }, enabled = !mustProtect && protectionCheckComplete)
                                            Spacer(Modifier.width(6.dp))
                                            Text("Normal", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                                        }
                                    }
                                    Surface(
                                        modifier = Modifier.weight(1f).clickable { protected = true; status = ""; exportFormat = "7Z" },
                                        shape = RoundedCornerShape(10.dp),
                                        color = if (protected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                                        border = BorderStroke(1.dp, if (protected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
                                    ) {
                                        Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                            RadioButton(protected, { protected = true; status = ""; exportFormat = "7Z" })
                                            Spacer(Modifier.width(6.dp))
                                            Text("AES-256 Protected", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                                        }
                                    }
                                }

                                if (protected) {
                                    OutlinedTextField(password, { password = it }, Modifier.fillMaxWidth(), label = { Text("Archive password (minimum 8 characters)") }, singleLine = true)
                                }

                                if (!shareMode) {
                                    Text("Destination", fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.labelLarge)
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Surface(
                                            modifier = Modifier.weight(1f).clickable { destination = "saved"; status = "" },
                                            shape = RoundedCornerShape(10.dp),
                                            color = if (destination == "saved") MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                                            border = BorderStroke(1.dp, if (destination == "saved") MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
                                        ) {
                                            Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                                RadioButton(destination == "saved", { destination = "saved"; status = "" })
                                                Spacer(Modifier.width(4.dp))
                                                Text("Saved Location", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold)
                                            }
                                        }
                                        Surface(
                                            modifier = Modifier.weight(1f).clickable { destination = "different"; status = "" },
                                            shape = RoundedCornerShape(10.dp),
                                            color = if (destination == "different") MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                                            border = BorderStroke(1.dp, if (destination == "different") MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
                                        ) {
                                            Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                                RadioButton(destination == "different", { destination = "different"; status = "" })
                                                Spacer(Modifier.width(4.dp))
                                                Text("Choose Folder", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold)
                                            }
                                        }
                                    }
                                }

                                if (status.isNotBlank()) {
                                    Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(8.dp), color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f)) {
                                        Text(status, Modifier.padding(10.dp), style = MaterialTheme.typography.bodySmall)
                                    }
                                }
                            }

                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                                TextButton(onClick = { finish() }) { Text("Cancel") }
                                Spacer(Modifier.width(8.dp))
                                Button(enabled = protectionCheckComplete && (!protected || password.length >= 8), onClick = {
                                    if (shareMode) shareToCache() else if (destination == "different") { pendingFolderPick = true; rememberPickedFolder = false; folderPicker.launch(null) } else chooseSavedLocation()
                                }) { Text(if (shareMode) "Share Archive" else "Export Now") }
                            }
                        }
                    }
                }
            }
        }
    }

}
}
