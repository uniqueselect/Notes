package com.inotify.notes

import android.Manifest
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.enableEdgeToEdge
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewModelScope
import com.inotify.notes.backup.BackupManager
import com.inotify.notes.data.*
import com.inotify.notes.notifications.NoteNotifications
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (Build.VERSION.SDK_INT < 33 ||
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            NoteNotifications.show(this)
        } else {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 90)
        }
        setContent {
            val vm: NotesViewModel = viewModel(factory = NotesViewModel.Factory(application))
            INotifyApp(vm)
        }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 90 && grantResults.firstOrNull() == android.content.pm.PackageManager.PERMISSION_GRANTED) {
            NoteNotifications.show(this)
        }
    }
}

class NotesViewModel(private val repo: NoteRepository, private val app: android.app.Application) : ViewModel() {
    val notes = repo.notes.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val hidden = repo.hidden.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val trash = repo.trash.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val archived = repo.archived.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    fun save(note: Note) = viewModelScope.launch { repo.save(note) }
    fun pin(note: Note) = viewModelScope.launch { repo.pin(note) }
    fun hide(note: Note) = viewModelScope.launch { repo.hide(note) }
    fun archive(note: Note) = viewModelScope.launch { repo.archive(note) }
    fun delete(note: Note) = viewModelScope.launch { repo.delete(note) }
    fun restore(note: Note) = viewModelScope.launch { repo.restore(note) }
    fun purge(note: Note) = viewModelScope.launch { repo.permanentlyDelete(note) }
    fun backup() = viewModelScope.launch { BackupManager.createInternal(app, repo) }
    fun export(uri: android.net.Uri) = viewModelScope.launch {
        BackupManager.writeToUri(app, uri, repo)
    }
    fun import(json: String) = viewModelScope.launch {
        runCatching { repo.import(BackupManager.parse(json)) }
    }
    class Factory(private val app: android.app.Application) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            val repo = NoteRepository(NotesDatabase.get(app).noteDao())
            return NotesViewModel(repo, app) as T
        }
    }
}

private enum class Page { NOTES, HIDDEN, ARCHIVE, TRASH }
private enum class VisualMode { EXPRESSIVE, ANDROID_1, ANDROID_2, ANDROID_3 }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun INotifyApp(vm: NotesViewModel) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var mode by remember { mutableStateOf(VisualMode.EXPRESSIVE) }
    var page by remember { mutableStateOf(Page.NOTES) }
    var query by remember { mutableStateOf("") }
    var editor by remember { mutableStateOf<Note?>(null) }
    var showEditor by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }
    var backupMessage by remember { mutableStateOf<String?>(null) }
    val createBackup = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri -> if (uri != null) { vm.export(uri); backupMessage = "Backup export started." } }
    val openBackup = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            runCatching {
                val json = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                    ?: error("Could not read the selected backup file.")
                vm.import(json)
                backupMessage = "Backup import started."
            }.onFailure { backupMessage = "Import failed: ${it.message}" }
        }
    }
    val notes by when(page) {
        Page.NOTES -> vm.notes.collectAsState()
        Page.HIDDEN -> vm.hidden.collectAsState()
        Page.ARCHIVE -> vm.archived.collectAsState()
        Page.TRASH -> vm.trash.collectAsState()
    }
    val colors = when(mode) {
        VisualMode.EXPRESSIVE -> lightColorScheme()
        VisualMode.ANDROID_1 -> lightColorScheme(primary = androidx.compose.ui.graphics.Color(0xFF567B9C), surface = androidx.compose.ui.graphics.Color(0xFFEAF0F5))
        VisualMode.ANDROID_2 -> darkColorScheme(primary = androidx.compose.ui.graphics.Color(0xFF9FC7E8), surface = androidx.compose.ui.graphics.Color(0xFF20252B))
        VisualMode.ANDROID_3 -> darkColorScheme(primary = androidx.compose.ui.graphics.Color(0xFF33B5E5), surface = androidx.compose.ui.graphics.Color(0xFF101820))
    }
    MaterialTheme(colorScheme = colors) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Column { Text("iNotify", fontWeight = FontWeight.Bold); Text(page.name.lowercase().replaceFirstChar { it.uppercase() }, style = MaterialTheme.typography.labelSmall) } },
                    actions = {
                        IconButton(onClick = { showSettings = true }) { Icon(Icons.Default.Palette, "Appearance") }
                        var backupMenu by remember { mutableStateOf(false) }
                        Box {
                            IconButton(onClick = { backupMenu = true }) { Icon(Icons.Default.Backup, "Backup and restore") }
                            DropdownMenu(expanded = backupMenu, onDismissRequest = { backupMenu = false }) {
                                DropdownMenuItem(text = { Text("Export backup") }, onClick = {
                                    backupMenu = false
                                    createBackup.launch("iNotify-backup-${System.currentTimeMillis()}.json")
                                })
                                DropdownMenuItem(text = { Text("Import backup") }, onClick = {
                                    backupMenu = false
                                    openBackup.launch(arrayOf("application/json", "text/*"))
                                })
                                DropdownMenuItem(text = { Text("Create private backup") }, onClick = {
                                    backupMenu = false
                                    vm.backup()
                                    backupMessage = "A private backup was created in iNotify app storage."
                                })
                            }
                        }
                    }
                )
            },
            floatingActionButton = {
                if (page != Page.TRASH) FloatingActionButton(onClick = { editor = null; showEditor = true }) {
                    Icon(Icons.Default.Add, "Add note")
                }
            },
            bottomBar = {
                NavigationBar {
                    NavigationBarItem(selected = page == Page.NOTES, onClick = { page = Page.NOTES }, icon = { Icon(Icons.Default.Description, null) }, label = { Text("Notes") })
                    NavigationBarItem(selected = page == Page.HIDDEN, onClick = { page = Page.HIDDEN }, icon = { Icon(Icons.Default.VisibilityOff, null) }, label = { Text("Hidden") })
                    NavigationBarItem(selected = page == Page.ARCHIVE, onClick = { page = Page.ARCHIVE }, icon = { Icon(Icons.Default.Archive, null) }, label = { Text("Archive") })
                    NavigationBarItem(selected = page == Page.TRASH, onClick = { page = Page.TRASH }, icon = { Icon(Icons.Default.Delete, null) }, label = { Text("Trash") })
                }
            }
        ) { padding ->
            Column(Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp)) {
                OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth().padding(top = 8.dp), placeholder = { Text("Search notes") }, leadingIcon = { Icon(Icons.Default.Search, null) }, singleLine = true)
                if (notes.isEmpty()) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(if (page == Page.NOTES) "Your notes will appear here." else "Nothing here yet.")
                    }
                } else LazyColumn(contentPadding = PaddingValues(vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(notes.filter { it.title.contains(query, true) || it.content.contains(query, true) }, key = { it.id }) { note ->
                        NoteCard(note, mode, page,
                            onEdit = { editor = note; showEditor = true },
                            onPin = { vm.pin(note) }, onHide = { vm.hide(note) },
                            onArchive = { vm.archive(note) }, onDelete = { vm.delete(note) },
                            onRestore = { vm.restore(note) }, onPurge = { vm.purge(note) })
                    }
                }
            }
        }
        if (showEditor) NoteEditor(editor, onDismiss = { showEditor = false }, onSave = {
            vm.save(it); showEditor = false
        })
        if (showSettings) AlertDialog(
            onDismissRequest = { showSettings = false },
            title = { Text("Appearance") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Choose an interface")
                    VisualMode.values().forEach { m ->
                        Row(Modifier.fillMaxWidth().clickable { mode = m }.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            RadioButton(selected = mode == m, onClick = { mode = m })
                            Text(when(m) {
                                VisualMode.EXPRESSIVE -> "Android 16 · Material 3 Expressive"
                                VisualMode.ANDROID_1 -> "Android 1.0 · Classic"
                                VisualMode.ANDROID_2 -> "Android 2.0 · Eclair"
                                VisualMode.ANDROID_3 -> "Android 3.0 · Holo"
                            })
                        }
                    }
                    HorizontalDivider()
                    Text("Notification capture stays available from the notification shade.")
                }
            },
            confirmButton = { TextButton(onClick = { showSettings = false }) { Text("Done") } }
        )
        if (backupMessage != null) AlertDialog(
            onDismissRequest = { backupMessage = null },
            title = { Text("Backup") },
            text = { Text(backupMessage.orEmpty()) },
            confirmButton = { TextButton(onClick = { backupMessage = null }) { Text("OK") } }
        )
    }
}

@Composable
private fun NoteCard(note: Note, mode: VisualMode, page: Page, onEdit: () -> Unit, onPin: () -> Unit,
                     onHide: () -> Unit, onArchive: () -> Unit, onDelete: () -> Unit,
                     onRestore: () -> Unit, onPurge: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth().animateContentSize().clickable(enabled = page != Page.TRASH) { onEdit() },
        shape = when(mode) {
            VisualMode.EXPRESSIVE -> RoundedCornerShape(26.dp)
            VisualMode.ANDROID_1 -> RoundedCornerShape(4.dp)
            VisualMode.ANDROID_2 -> RoundedCornerShape(2.dp)
            VisualMode.ANDROID_3 -> RoundedCornerShape(6.dp)
        }
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(note.title.ifBlank { note.content.take(44) }, Modifier.weight(1f), fontWeight = FontWeight.SemiBold, maxLines = 1)
                if (note.pinned) Icon(Icons.Default.PushPin, "Pinned")
            }
            if (note.title.isNotBlank()) Text(note.content, style = MaterialTheme.typography.bodyMedium, maxLines = 4)
            Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
                if (page == Page.TRASH) {
                    IconButton(onClick = onRestore) { Icon(Icons.Default.Restore, "Restore") }
                    IconButton(onClick = onPurge) { Icon(Icons.Default.DeleteForever, "Delete permanently") }
                } else {
                    IconButton(onClick = onPin) { Icon(if (note.pinned) Icons.Default.PushPin else Icons.Default.PushPin, "Pin or unpin") }
                    IconButton(onClick = onHide) { Icon(Icons.Default.VisibilityOff, "Hide") }
                    IconButton(onClick = onArchive) { Icon(Icons.Default.Archive, "Archive") }
                    IconButton(onClick = onDelete) { Icon(Icons.Default.Delete, "Move to trash") }
                }
            }
        }
    }
}

@Composable
private fun NoteEditor(note: Note?, onDismiss: () -> Unit, onSave: (Note) -> Unit) {
    var title by remember(note?.id) { mutableStateOf(note?.title ?: "") }
    var content by remember(note?.id) { mutableStateOf(note?.content ?: "") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (note == null) "New note" else "Edit note") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(title, { title = it }, label = { Text("Title") }, singleLine = true)
                OutlinedTextField(content, { content = it }, label = { Text("Note") }, minLines = 5)
            }
        },
        confirmButton = {
            TextButton(enabled = content.isNotBlank() || title.isNotBlank(), onClick = {
                onSave((note ?: Note(content = "")).copy(title = title.trim(), content = content.trim()))
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
