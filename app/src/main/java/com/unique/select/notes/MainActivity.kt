package com.unique.select.notes

import android.Manifest
import android.content.Context
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.blur
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.runtime.DisposableEffect
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.ExperimentalFoundationApi
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewModelScope
import com.unique.select.notes.backup.BackupManager
import com.unique.select.notes.data.*
import com.unique.select.notes.notifications.NoteNotifications
import com.unique.select.notes.notifications.BackupActivity
import com.unique.select.notes.security.CredentialHasher
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import androidx.lifecycle.lifecycleScope

class MainActivity : FragmentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 90)
        } else NoteNotifications.show(this)
        setContent {
            val vm: NotesViewModel = viewModel(factory = NotesViewModel.Factory(application))
            UniqueSelectNotesApp(vm)
        }
    }
    override fun onResume() {
        super.onResume()
        if (Build.VERSION.SDK_INT < 33 || checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == android.content.pm.PackageManager.PERMISSION_GRANTED) {
            NoteNotifications.show(this)
            lifecycleScope.launch(Dispatchers.IO) {
                val repo = NoteRepository(NotesDatabase.get(application).noteDao(), NotesDatabase.get(application).folderDao())
                NoteNotifications.refreshPinned(applicationContext, repo)
            }
        }
    }
    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 90 && grantResults.firstOrNull() == android.content.pm.PackageManager.PERMISSION_GRANTED) NoteNotifications.show(this)
    }
}

class NotesViewModel(private val repo: NoteRepository, private val app: android.app.Application) : ViewModel() {
    val notes = repo.notes.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val hidden = repo.hidden.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val trash = repo.trash.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val archived = repo.archived.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val folders = repo.folders?.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    fun save(note: Note) = viewModelScope.launch {
        runCatching { repo.save(note) }
            .onSuccess { NoteNotifications.refreshPinned(app, repo) }
            .onFailure { android.util.Log.e("UniqueSelectNotes", "Unable to save note", it) }
    }
    fun pin(note: Note) = viewModelScope.launch { repo.pin(note); NoteNotifications.refreshPinned(app, repo) }
    fun pinToTop(note: Note, enabled: Boolean) = viewModelScope.launch { repo.pinToTop(note, enabled) }
    fun hide(note: Note) = viewModelScope.launch { repo.hide(note); NoteNotifications.refreshPinned(app, repo) }
    fun archive(note: Note) = viewModelScope.launch { repo.archive(note); NoteNotifications.refreshPinned(app, repo) }
    fun delete(note: Note) = viewModelScope.launch { repo.delete(note); NoteNotifications.refreshPinned(app, repo) }
    fun restore(note: Note) = viewModelScope.launch { repo.restore(note) }
    fun purge(note: Note) = viewModelScope.launch { repo.permanentlyDelete(note); app.getSystemService(android.app.NotificationManager::class.java).cancel(NoteNotifications.notificationId(note.id)) }
    fun createFolder(name: String, encrypted: Boolean, password: String?) = viewModelScope.launch {
        val salt = if (encrypted) com.unique.select.notes.security.FolderCrypto.newSalt() else null
        val hash = if (encrypted && password != null) CredentialHasher.encode(password.toCharArray()) else null
        repo.createFolder(name, encrypted, hash, salt)
    }
    fun moveToFolder(ids: List<Long>, folderId: Long?, password: String? = null) = viewModelScope.launch {
        repo.moveToFolder(ids, folderId, password?.toCharArray())
        selectedIds = emptySet()
    }
    fun rememberFolderPassword(folderId: Long, password: String) = repo.rememberFolderPassword(folderId, password.toCharArray())
    fun forgetFolderPassword(folderId: Long) = repo.forgetFolderPassword(folderId)
    fun toggleFolderPin(folder: NoteFolder) = viewModelScope.launch { repo.toggleFolderPin(folder) }
    fun deleteFolder(folder: NoteFolder, deleteContents: Boolean) = viewModelScope.launch {
        if (deleteContents) repo.allForBackup().filter { it.folderId == folder.id }.forEach { app.getSystemService(android.app.NotificationManager::class.java).cancel(NoteNotifications.notificationId(it.id)) }
        repo.deleteFolder(folder, deleteContents)
    }
    fun deleteAll() = viewModelScope.launch {
        repo.allForBackup().forEach { app.getSystemService(android.app.NotificationManager::class.java).cancel(NoteNotifications.notificationId(it.id)) }
        repo.deleteAllNotes()
    }
    var selectedIds by mutableStateOf<Set<Long>>(emptySet())
    fun backup() = viewModelScope.launch { BackupManager.createInternal(app, repo) }
    fun export(uri: android.net.Uri, password: CharArray? = null) = viewModelScope.launch { BackupManager.writeToUri(app, uri, repo, password) }
    fun import(json: String, password: CharArray? = null) = viewModelScope.launch { runCatching { repo.import(BackupManager.parse(json, password)) } }
    class Factory(private val app: android.app.Application) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST") override fun <T : ViewModel> create(modelClass: Class<T>): T = NotesViewModel(NoteRepository(NotesDatabase.get(app).noteDao(), NotesDatabase.get(app).folderDao()), app) as T
    }
}

private enum class Page { NOTES, FOLDERS, HIDDEN, ARCHIVE, TRASH }
private enum class ThemeMode { LIGHT, DARK }
private enum class AuthMethod { PIN, PASSWORD, BIOMETRIC }

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun UniqueSelectNotesApp(vm: NotesViewModel) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val prefs = remember { context.getSharedPreferences("unique_select_settings", Context.MODE_PRIVATE) }
    var theme by remember { mutableStateOf(ThemeMode.valueOf(prefs.getString("theme", "DARK") ?: "DARK")) }
    var page by remember { mutableStateOf(Page.NOTES) }
    var query by remember { mutableStateOf("") }
    var editor by remember { mutableStateOf<Note?>(null) }
    var showEditor by remember { mutableStateOf(false) }
    var settings by remember { mutableStateOf(false) }
    var aboutDialog by remember { mutableStateOf(false) }
    var folderViewMode by remember { mutableStateOf(prefs.getString("folder_view", "HORIZONTAL") ?: "HORIZONTAL") }
    var unlockTarget by remember { mutableStateOf<String?>(if (prefs.getBoolean("app_lock", false)) "App Lock" else null) }
    var unlockInput by remember { mutableStateOf("") }
    var appUnlocked by remember { mutableStateOf(!prefs.getBoolean("app_lock", false) || (prefs.getString("App Lock_method", null) != "BIOMETRIC" && prefs.getString("App Lock_credential", null) == null)) }
    var appearance by remember { mutableStateOf(false) }
    var backupMessage by remember { mutableStateOf<String?>(null) }
    var securityTarget by remember { mutableStateOf<String?>(null) }
    var authDialog by remember { mutableStateOf(false) }
    var authMethod by remember { mutableStateOf(AuthMethod.PIN) }
    var credential by remember { mutableStateOf("") }
    var appLockEnabled by remember { mutableStateOf(prefs.getBoolean("app_lock", false)) }
    var hiddenLockEnabled by remember { mutableStateOf(prefs.getBoolean("hidden_lock", false)) }
    var selectedFolder by remember { mutableStateOf<Long?>(null) }
    var pinTarget by remember { mutableStateOf<Note?>(null) }
    var timeFormat by remember { mutableStateOf(prefs.getString("time_format", "12") ?: "12") }
    var timeZoneId by remember { mutableStateOf(prefs.getString("time_zone", java.util.TimeZone.getDefault().id) ?: java.util.TimeZone.getDefault().id) }
    var stickyNotification by remember { mutableStateOf(prefs.getBoolean("sticky_notification", true)) }
    var deleteRequiresAuth by remember { mutableStateOf(prefs.getBoolean("delete_requires_auth", false)) }
    var sortMode by remember { mutableStateOf(prefs.getString("sort_mode", "NEWEST") ?: "NEWEST") }
    var folderDialog by remember { mutableStateOf(false) }
    var folderName by remember { mutableStateOf("") }
    var folderEncrypted by remember { mutableStateOf(false) }
    var folderPassword by remember { mutableStateOf("") }
    var showDeleteAll by remember { mutableStateOf((context as? android.app.Activity)?.intent?.getBooleanExtra("confirm_delete_all", false) == true) }
    var bulkFolderDialog by remember { mutableStateOf(false) }
    var bulkFolderPassword by remember { mutableStateOf("") }
    var bulkTargetFolder by remember { mutableStateOf<Long?>(null) }
    var folderUnlockTarget by remember { mutableStateOf<NoteFolder?>(null) }
    var folderUnlockDialog by remember { mutableStateOf(false) }
    var manageFoldersDialog by remember { mutableStateOf(false) }
    var deleteFolderTarget by remember { mutableStateOf<NoteFolder?>(null) }
    var deleteFolderContents by remember { mutableStateOf(false) }
    var selectedFolderIds by remember { mutableStateOf<Set<Long>>(emptySet()) }
    var dangerousAction by remember { mutableStateOf(if (showDeleteAll) "ALL" else null) }
    var pendingDeleteIds by remember { mutableStateOf<Set<Long>>(emptySet()) }
    val unlockedFolderPasswords = remember { androidx.compose.runtime.mutableStateMapOf<Long, String>() }
    val folders = vm.folders?.collectAsState()?.value.orEmpty()
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) {
                unlockedFolderPasswords.keys.toList().forEach { vm.forgetFolderPassword(it) }
                unlockedFolderPasswords.clear()
                if (prefs.getBoolean("app_lock", false)) {
                    appUnlocked = false
                    unlockTarget = "App Lock"
                    unlockInput = ""
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    val folderPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) { context.contentResolver.takePersistableUriPermission(uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION); prefs.edit().putString("backup_tree", uri.toString()).apply(); backupMessage = "Backup folder saved." }
    }
    val notes by when(page) {
        Page.NOTES, Page.FOLDERS -> vm.notes.collectAsState()
        Page.HIDDEN -> vm.hidden.collectAsState()
        Page.ARCHIVE -> vm.archived.collectAsState()
        Page.TRASH -> vm.trash.collectAsState()
    }
    BackHandler(enabled = unlockTarget == "Hidden Lock" || unlockTarget == "Delete Notes" || showEditor || settings || appearance || aboutDialog || folderUnlockDialog) {
        when {
            unlockTarget == "Hidden Lock" -> { unlockTarget = null; unlockInput = "" }
            unlockTarget == "Delete Notes" -> { unlockTarget = null; unlockInput = ""; pendingDeleteIds = emptySet(); dangerousAction = null }
            folderUnlockDialog -> { folderUnlockDialog = false; folderUnlockTarget = null; folderPassword = "" }
            showEditor -> showEditor = false
            settings -> settings = false
            appearance -> appearance = false
            aboutDialog -> aboutDialog = false
        }
    }
    UniqueNotesTheme(dark = theme == ThemeMode.DARK) {
        Scaffold(
            modifier = Modifier.blur(if (!appUnlocked || unlockTarget == "Hidden Lock") 22.dp else 0.dp),
            topBar = { TopAppBar(
                title = { Text("Unique Select Notes", fontWeight = FontWeight.Bold, maxLines = 1) },
                actions = {
                    IconButton(onClick = { appearance = true }) { Icon(Icons.Default.Palette, "Appearance") }
                    Box {
                        var menu by remember { mutableStateOf(false) }
                        IconButton(onClick = { menu = true }) { Icon(Icons.Default.Backup, "Backup and restore") }
                        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                            DropdownMenuItem(text = { Text("Export backup") }, onClick = { menu = false; context.startActivity(android.content.Intent(context, BackupActivity::class.java)) })
                            DropdownMenuItem(text = { Text("Import backup") }, onClick = { menu = false; context.startActivity(android.content.Intent(context, com.unique.select.notes.notifications.RestoreActivity::class.java)) })
                            DropdownMenuItem(text = { Text("Choose backup location") }, onClick = { menu = false; folderPicker.launch(null) })
                            DropdownMenuItem(text = { Text("Delete all notes") }, onClick = { menu = false; dangerousAction = "ALL"; showDeleteAll = true })
                        }
                    }
                    IconButton(onClick = { settings = true }) { Icon(Icons.Default.Settings, "Settings") }
                }
            ) },
            floatingActionButton = { if (page != Page.TRASH) FloatingActionButton(onClick = { editor = null; showEditor = true }) { Icon(Icons.Default.Add, "Add note") } },
            bottomBar = { NavigationBar {
                NavigationBarItem(page == Page.NOTES, { page = Page.NOTES }, icon = { Icon(Icons.Default.Description, null) }, label = { Text("Notes") })
                NavigationBarItem(page == Page.FOLDERS, { page = Page.FOLDERS }, icon = { Icon(Icons.Default.Folder, null) }, label = { Text("Folders") })
                NavigationBarItem(page == Page.HIDDEN, { if (prefs.getBoolean("hidden_lock", false)) unlockTarget = "Hidden Lock" else page = Page.HIDDEN }, icon = { Icon(Icons.Default.VisibilityOff, null) }, label = { Text("Hidden") })
                NavigationBarItem(page == Page.ARCHIVE, { page = Page.ARCHIVE }, icon = { Icon(Icons.Default.Archive, null) }, label = { Text("Archive") })
                NavigationBarItem(page == Page.TRASH, { page = Page.TRASH }, icon = { Icon(Icons.Default.Delete, null) }, label = { Text("Trash") })
            } }
        ) { padding ->
            Column(Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp)) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                    placeholder = { Text(if (page == Page.FOLDERS) "Search folders" else "Search notes") },
                    leadingIcon = { Icon(Icons.Default.Search, null) },
                    singleLine = true
                )
                var sortMenu by remember { mutableStateOf(false) }
                Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    FilledTonalButton(onClick = { if (page == Page.FOLDERS) folderDialog = true else page = Page.FOLDERS }, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Default.FolderOpen, null); Spacer(Modifier.width(6.dp)); Text(if (page == Page.FOLDERS) "New Folder" else "Folders")
                    }
                    Box(Modifier.weight(1f)) {
                        FilledTonalButton(onClick = { sortMenu = true }, modifier = Modifier.fillMaxWidth()) { Icon(Icons.Default.Sort, null); Spacer(Modifier.width(6.dp)); Text("Sort") }
                        DropdownMenu(expanded = sortMenu, onDismissRequest = { sortMenu = false }) {
                            listOf("NEWEST" to "Newest first", "OLDEST" to "Oldest first", "NAME_ASC" to "Name A–Z", "NAME_DESC" to "Name Z–A", "NUMERIC_ASC" to "Numeric ascending", "NUMERIC_DESC" to "Numeric descending", "UPDATED_ASC" to "Updated oldest first", "UPDATED_DESC" to "Updated newest first", "FOLDER_ASC" to "Folder A–Z").forEach { (key, label) ->
                                DropdownMenuItem(text = { Text(label) }, onClick = { sortMode = key; prefs.edit().putString("sort_mode", key).apply(); sortMenu = false })
                            }
                        }
                    }
                    Surface(Modifier.weight(1f), shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surfaceVariant) {
                        Text(if (page == Page.FOLDERS) "${folders.size} folders" else "${notes.size} notes", Modifier.padding(horizontal = 10.dp, vertical = 13.dp), style = MaterialTheme.typography.labelLarge, maxLines = 1)
                    }
                }
                if (page == Page.FOLDERS) {
                    val visibleFolders = folders.filter { it.name.contains(query, ignoreCase = true) }
                        .sortedWith(compareByDescending<NoteFolder> { it.pinned }.thenBy { it.name.lowercase(Locale.ROOT) })
                    if (visibleFolders.isEmpty()) Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("No folders yet.") }
                    else LazyColumn(contentPadding = PaddingValues(vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        items(visibleFolders, key = { it.id }) { folder ->
                            Card(shape = RoundedCornerShape(22.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                                Row(Modifier.fillMaxWidth().clickable {
                                    if (folder.encrypted) { folderUnlockTarget = folder; folderPassword = ""; folderUnlockDialog = true }
                                    else { selectedFolder = folder.id; page = Page.NOTES }
                                }.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.Folder, null, modifier = Modifier.size(28.dp))
                                    Spacer(Modifier.width(12.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text(folder.name, fontWeight = FontWeight.SemiBold)
                                        Text(if (folder.encrypted) "Encrypted folder" else "Folder", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    IconButton(onClick = { vm.toggleFolderPin(folder) }) { Icon(Icons.Default.PushPin, if (folder.pinned) "Unpin folder" else "Pin folder") }
                                    IconButton(onClick = { manageFoldersDialog = true }) { Icon(Icons.Default.MoreVert, "Folder options") }
                                }
                            }
                        }
                    }
                }
                val folderKeys = folders.mapNotNull { folder ->
                    val password = unlockedFolderPasswords[folder.id]
                    val salt = folder.salt
                    if (folder.encrypted && password != null && salt != null) folder.id to com.unique.select.notes.security.FolderCrypto.deriveKey(password.toCharArray(), salt) else null
                }.toMap()
                val filteredBase = notes.filter { (selectedFolder == null || it.folderId == selectedFolder) && (!it.encrypted || folderKeys.containsKey(it.folderId)) }.map { note ->
                    if (!note.encrypted) note else {
                        val key = note.folderId?.let { folderKeys[it] }
                        if (key != null) runCatching { note.copy(title = com.unique.select.notes.security.FolderCrypto.decrypt(note.title, key), content = com.unique.select.notes.security.FolderCrypto.decrypt(note.content, key)) }.getOrElse { note.copy(title = "Encrypted note", content = "Unlock folder to view") }
                        else note.copy(title = "Encrypted note", content = "Unlock folder to view")
                    }
                }.filter { it.title.contains(query, true) || it.content.contains(query, true) }
                val filtered = (when (sortMode) {
                    "OLDEST" -> filteredBase.sortedWith(compareBy<Note> { it.createdAt }.thenBy { it.id })
                    "NAME_ASC" -> filteredBase.sortedBy { it.title.lowercase(Locale.ROOT) }
                    "NAME_DESC" -> filteredBase.sortedByDescending { it.title.lowercase(Locale.ROOT) }
                    "NUMERIC_ASC" -> filteredBase.sortedBy { it.title.toLongOrNull() ?: Long.MAX_VALUE }
                    "NUMERIC_DESC" -> filteredBase.sortedByDescending { it.title.toLongOrNull() ?: Long.MIN_VALUE }
                    "UPDATED_ASC" -> filteredBase.sortedWith(compareBy<Note> { it.updatedAt }.thenBy { it.id })
                    "UPDATED_DESC" -> filteredBase.sortedWith(compareByDescending<Note> { it.updatedAt }.thenByDescending { it.id })
                    "FOLDER_ASC" -> filteredBase.sortedBy { note -> folders.firstOrNull { it.id == note.folderId }?.name.orEmpty().lowercase(Locale.ROOT) }
                    else -> filteredBase.sortedWith(compareByDescending<Note> { it.createdAt }.thenByDescending { it.id })
                }).sortedByDescending { it.pinnedToTop }
                if (page != Page.FOLDERS && vm.selectedIds.isNotEmpty()) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("${vm.selectedIds.size} selected", Modifier.weight(1f))
                    TextButton(onClick = { context.startActivity(android.content.Intent(context, BackupActivity::class.java).putExtra("note_ids", vm.selectedIds.toLongArray())) }) { Text("Export") }
                    TextButton(onClick = { bulkFolderDialog = true }) { Text("Move") }
                    TextButton(onClick = { val selected = filtered.filter { it.id in vm.selectedIds }; val today = java.time.LocalDate.now(); val old = selected.any { java.time.Instant.ofEpochMilli(it.createdAt).atZone(java.time.ZoneId.systemDefault()).toLocalDate() != today }; if (old || deleteRequiresAuth) { pendingDeleteIds = selected.map { it.id }.toSet(); dangerousAction = "SELECTED"; showDeleteAll = true } else { selected.forEach { vm.delete(it) }; vm.selectedIds = emptySet() } }) { Text("Delete") }
                    TextButton(onClick = { vm.selectedIds = emptySet() }) { Text("Cancel") }
                }
                if (page != Page.FOLDERS && filtered.isEmpty()) Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text(if (page == Page.NOTES) "Nothing here yet." else "Nothing here yet.") }
                else if (page != Page.FOLDERS) LazyColumn(contentPadding = PaddingValues(vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(filtered, key = { it.id }) { note -> NoteCard(note, page, timeFormat, timeZoneId,
                        selected = note.id in vm.selectedIds,
                        onLongPress = { vm.selectedIds = vm.selectedIds + note.id },
                        onEdit = { if (vm.selectedIds.isEmpty()) { editor = note; showEditor = true } else vm.selectedIds = if (note.id in vm.selectedIds) vm.selectedIds - note.id else vm.selectedIds + note.id },
                        onPin = { pinTarget = note }, onHide = { vm.hide(note) },
                        onArchive = { vm.archive(note) }, onDelete = { if (deleteRequiresAuth) { pendingDeleteIds = setOf(note.id); dangerousAction = "SELECTED"; showDeleteAll = true } else vm.delete(note) }, onRestore = { vm.restore(note) }, onPurge = { vm.purge(note) }) }
                }
            }
        }
        if (showEditor) NoteEditor(editor, { showEditor = false }, onBackup = { note -> context.startActivity(android.content.Intent(context, BackupActivity::class.java).putExtra(NoteNotifications.EXTRA_NOTE_ID, note.id)) }) { edited ->
            val folder = folders.firstOrNull { it.id == selectedFolder }
            val toSave = if (edited.id == 0L) edited.copy(folderId = folder?.id, encrypted = folder?.encrypted == true) else edited
            vm.save(toSave); showEditor = false
        }
        if (!appUnlocked && unlockTarget == "App Lock") {
            AuthGateDialog("Do you want to unlock Unique Select Notes?", prefs.getString("App Lock_method", "PIN") ?: "PIN", unlockInput, { unlockInput = it },
                onUnlock = { supplied ->
                    val stored = prefs.getString("App Lock_credential", null)
                    if (stored != null && CredentialHasher.verify(supplied.toCharArray(), stored)) { appUnlocked = true; unlockTarget = null; unlockInput = "" }
                    else backupMessage = "Incorrect PIN or password."
                }, onBiometric = { success -> if (success) { appUnlocked = true; unlockTarget = null } })
        }
        if (unlockTarget == "Hidden Lock") {
            AuthGateDialog("Do you want to unlock Hidden?", prefs.getString("Hidden Lock_method", "PIN") ?: "PIN", unlockInput, { unlockInput = it },
                onUnlock = { supplied ->
                    val stored = prefs.getString("Hidden Lock_credential", null)
                    if (stored != null && CredentialHasher.verify(supplied.toCharArray(), stored)) { page = Page.HIDDEN; unlockTarget = null; unlockInput = "" }
                    else backupMessage = "Incorrect PIN or password."
                }, onBiometric = { success -> if (success) { page = Page.HIDDEN; unlockTarget = null } })
        }
        if (folderDialog) AlertDialog(
            onDismissRequest = { folderDialog = false; folderName = ""; folderPassword = "" },
            title = { Text("Create folder") },
            text = { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(folderName, { folderName = it }, label = { Text("Folder name") }, singleLine = true)
                Row(verticalAlignment = Alignment.CenterVertically) { Checkbox(folderEncrypted, { folderEncrypted = it }); Text("Encrypt and password-protect folder") }
                if (folderEncrypted) OutlinedTextField(folderPassword, { folderPassword = it }, label = { Text("Folder password") }, singleLine = true)
            } },
            confirmButton = { TextButton(enabled = folderName.isNotBlank() && (!folderEncrypted || folderPassword.length >= 8), onClick = {
                vm.createFolder(folderName, folderEncrypted, if (folderEncrypted) folderPassword else null)
                folderDialog = false; folderName = ""; folderPassword = ""; folderEncrypted = false
            }) { Text("Create") } },
            dismissButton = { TextButton(onClick = { folderDialog = false }) { Text("Cancel") } }
        )
        if (folderUnlockDialog && folderUnlockTarget != null) AlertDialog(
            onDismissRequest = { folderUnlockDialog = false }, title = { Text("Unlock folder") },
            text = { OutlinedTextField(folderPassword, { folderPassword = it }, label = { Text("Password") }, singleLine = true) },
            confirmButton = { TextButton(onClick = {
                val folder = folderUnlockTarget!!
                if (folder.passwordHash != null && CredentialHasher.verify(folderPassword.toCharArray(), folder.passwordHash)) {
                    unlockedFolderPasswords.keys.toList().forEach { vm.forgetFolderPassword(it) }
                    unlockedFolderPasswords.clear()
                    unlockedFolderPasswords[folder.id] = folderPassword
                    vm.rememberFolderPassword(folder.id, folderPassword)
                    selectedFolder = folder.id
                    folderUnlockDialog = false; folderUnlockTarget = null; folderPassword = ""
                } else backupMessage = "Incorrect folder password."
            }) { Text("Unlock") } },
            dismissButton = { TextButton(onClick = { folderUnlockDialog = false }) { Text("Cancel") } }
        )
        if (bulkFolderDialog) AlertDialog(
            onDismissRequest = { bulkFolderDialog = false; bulkFolderPassword = "" },
            title = { Text("Move selected notes") },
            text = { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = { bulkTargetFolder = null }) { Text("Remove from folder") }
                folders.forEach { folder -> TextButton(onClick = { bulkTargetFolder = folder.id }) { Text((if (bulkTargetFolder == folder.id) "✓ " else "") + folder.name + (if (folder.encrypted) " 🔒" else "")) } }
                if (folders.firstOrNull { it.id == bulkTargetFolder }?.encrypted == true) OutlinedTextField(bulkFolderPassword, { bulkFolderPassword = it }, label = { Text("Destination folder password") }, singleLine = true)
            } },
            confirmButton = { TextButton(enabled = folders.firstOrNull { it.id == bulkTargetFolder }?.encrypted != true || bulkFolderPassword.length >= 8, onClick = {
                val target = folders.firstOrNull { it.id == bulkTargetFolder }
                if (target?.encrypted == true && (target.passwordHash == null || !CredentialHasher.verify(bulkFolderPassword.toCharArray(), target.passwordHash))) {
                    backupMessage = "Incorrect destination folder password."
                } else {
                    vm.moveToFolder(vm.selectedIds.toList(), bulkTargetFolder, bulkFolderPassword.takeIf { it.isNotBlank() })
                    bulkFolderDialog = false; bulkFolderPassword = ""
                }
            }) { Text("Move") } },
            dismissButton = { TextButton(onClick = { bulkFolderDialog = false }) { Text("Cancel") } }
        )
        if (manageFoldersDialog) AlertDialog(
            onDismissRequest = { manageFoldersDialog = false }, title = { Text("Manage folders") },
            text = { Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Folder display")
                Row(verticalAlignment = Alignment.CenterVertically) {
                    FilterChip(selected = folderViewMode == "HORIZONTAL", onClick = { folderViewMode = "HORIZONTAL"; prefs.edit().putString("folder_view", folderViewMode).apply() }, label = { Text("Horizontal") })
                    Spacer(Modifier.width(8.dp))
                    FilterChip(selected = folderViewMode == "LIST", onClick = { folderViewMode = "LIST"; prefs.edit().putString("folder_view", folderViewMode).apply() }, label = { Text("List") })
                }
                folders.forEach { folder -> Row(Modifier.fillMaxWidth().combinedClickable(onClick = { selectedFolderIds = if (folder.id in selectedFolderIds) selectedFolderIds - folder.id else selectedFolderIds + folder.id }, onLongClick = { selectedFolderIds = selectedFolderIds + folder.id }), verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = folder.id in selectedFolderIds, onCheckedChange = { checked -> selectedFolderIds = if (checked) selectedFolderIds + folder.id else selectedFolderIds - folder.id })
                    Text((if (folder.encrypted) "🔒 " else "") + folder.name, Modifier.weight(1f))
                    IconButton(onClick = { vm.toggleFolderPin(folder) }) { Icon(Icons.Default.PushPin, if (folder.pinned) "Unpin folder" else "Pin folder", tint = if (folder.pinned) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant) }
                    IconButton(onClick = { context.startActivity(android.content.Intent(context, BackupActivity::class.java).putExtra("folder_id", folder.id)) }) { Icon(Icons.Default.Backup, "Backup folder") }
                    IconButton(onClick = { deleteFolderTarget = folder }) { Icon(Icons.Default.Delete, "Delete folder") }
                } }
                if (selectedFolderIds.isNotEmpty()) TextButton(onClick = { folders.filter { it.id in selectedFolderIds }.forEach { vm.deleteFolder(it, true) }; selectedFolderIds = emptySet() }) { Text("Delete selected folders (${selectedFolderIds.size})") }
                if (folders.isEmpty()) Text("No folders yet.")
            } }, confirmButton = { TextButton(onClick = { manageFoldersDialog = false }) { Text("Done") } }
        )
        if (deleteFolderTarget != null) AlertDialog(
            onDismissRequest = { deleteFolderTarget = null }, title = { Text("Delete folder") },
            text = { Column { Text("Delete ${deleteFolderTarget!!.name}?"); Row(verticalAlignment = Alignment.CenterVertically) { Checkbox(deleteFolderContents, { deleteFolderContents = it }); Text("Also delete all notes inside") } } },
            confirmButton = { TextButton(onClick = { val target = deleteFolderTarget!!; vm.deleteFolder(target, deleteFolderContents || target.encrypted); if (selectedFolder == target.id) selectedFolder = null; unlockedFolderPasswords.remove(target.id); vm.forgetFolderPassword(target.id); deleteFolderTarget = null; deleteFolderContents = false }) { Text("Delete") } },
            dismissButton = { TextButton(onClick = { deleteFolderTarget = null }) { Text("Cancel") } }
        )
        if (showDeleteAll) AlertDialog(
            onDismissRequest = { showDeleteAll = false; dangerousAction = null },
            title = { Text(if (dangerousAction == "SELECTED") "Delete selected notes?" else "Delete all notes?") },
            text = { Text("This action requires authentication. All notes will be permanently deleted.") },
            confirmButton = { TextButton(onClick = {
                showDeleteAll = false
                val method = prefs.getString("App Lock_method", null)
                val stored = prefs.getString("App Lock_credential", null)
                if (method == null || (method != "BIOMETRIC" && stored == null)) backupMessage = "Set up an authentication method in App Lock before deleting older or all notes."
                else { unlockTarget = "Delete Notes"; unlockInput = "" }
            }) { Text("Authenticate") } },
            dismissButton = { TextButton(onClick = { showDeleteAll = false; dangerousAction = null }) { Text("Cancel") } }
        )
        if (unlockTarget == "Delete Notes") AuthGateDialog("Authenticate to delete notes?", prefs.getString("App Lock_method", "PIN") ?: "PIN", unlockInput, { unlockInput = it },
            onUnlock = { supplied ->
                val method = prefs.getString("App Lock_method", "PIN") ?: "PIN"
                val stored = prefs.getString("App Lock_credential", null)
                if (method == "BIOMETRIC" || (stored != null && CredentialHasher.verify(supplied.toCharArray(), stored))) {
                    if (dangerousAction == "SELECTED") pendingDeleteIds.forEach { id -> notes.firstOrNull { it.id == id }?.let { vm.delete(it) } }
                    else vm.deleteAll()
                    vm.selectedIds = emptySet(); pendingDeleteIds = emptySet(); dangerousAction = null; unlockTarget = null; unlockInput = ""
                } else backupMessage = "Incorrect PIN or password."
            }, onBiometric = { success -> if (success) { if (dangerousAction == "SELECTED") pendingDeleteIds.forEach { id -> notes.firstOrNull { it.id == id }?.let { vm.delete(it) } } else vm.deleteAll(); vm.selectedIds = emptySet(); pendingDeleteIds = emptySet(); dangerousAction = null; unlockTarget = null } })
        if (pinTarget != null) AlertDialog(
            onDismissRequest = { pinTarget = null },
            title = { Text("Pin note") },
            text = { Text("Choose how this note should be pinned.") },
            confirmButton = { Column {
                TextButton(onClick = { vm.pinToTop(pinTarget!!, !pinTarget!!.pinnedToTop); pinTarget = null }) { Text(if (pinTarget!!.pinnedToTop) "Unpin from top" else "Pin to top") }
                TextButton(onClick = { if (!pinTarget!!.pinned) vm.pin(pinTarget!!); pinTarget = null }) { Text(if (pinTarget!!.pinned) "Already in notification bar" else "Pin in notification bar") }
                TextButton(onClick = { if (!pinTarget!!.pinned) vm.pin(pinTarget!!); vm.pinToTop(pinTarget!!, true); pinTarget = null }) { Text("Pin in both places") }
            } },
            dismissButton = { TextButton(onClick = { pinTarget = null }) { Text("Cancel") } }
        )
        if (appearance) AlertDialog(onDismissRequest = { appearance = false }, title = { Text("Appearance") }, text = {
            Column { Text("Choose an interface"); listOf(ThemeMode.LIGHT, ThemeMode.DARK).forEach { m -> Row(Modifier.fillMaxWidth().clickable { theme = m; prefs.edit().putString("theme", m.name).apply() }.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) { RadioButton(theme == m, { theme = m; prefs.edit().putString("theme", m.name).apply() }); Text(if (m == ThemeMode.LIGHT) "Light" else "Dark") } } }
        }, confirmButton = { TextButton(onClick = { appearance = false }) { Text("Done") } })
        if (settings) AlertDialog(onDismissRequest = { settings = false }, title = { Text("Settings") }, text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SettingRow("App Lock", "", appLockEnabled) { enabled ->
                    if (enabled) { appLockEnabled = true; securityTarget = "App Lock"; authDialog = true }
                    else { appLockEnabled = false; prefs.edit().putBoolean("app_lock", false).apply(); if (unlockTarget == "App Lock") { appUnlocked = true; unlockTarget = null } }
                }
                SettingRow("Hidden Lock", "", hiddenLockEnabled) { enabled ->
                    if (enabled) { hiddenLockEnabled = true; securityTarget = "Hidden Lock"; authDialog = true }
                    else { hiddenLockEnabled = false; prefs.edit().putBoolean("hidden_lock", false).apply() }
                }
                SettingRow("Persistent notification", "Keep Quick Notes in the notification shade", stickyNotification) { enabled ->
                    stickyNotification = enabled
                    prefs.edit().putBoolean("sticky_notification", enabled).apply()
                    NoteNotifications.show(context)
                }
                SettingRow("Delete requires authentication", "Require PIN, password or biometrics before deleting notes", deleteRequiresAuth) { enabled ->
                    deleteRequiresAuth = enabled
                    prefs.edit().putBoolean("delete_requires_auth", enabled).apply()
                }
                Text("Time format", style = MaterialTheme.typography.titleSmall)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    FilterChip(selected = timeFormat == "12", onClick = { timeFormat = "12"; prefs.edit().putString("time_format", "12").apply() }, label = { Text("12-hour") })
                    Spacer(Modifier.width(8.dp))
                    FilterChip(selected = timeFormat == "24", onClick = { timeFormat = "24"; prefs.edit().putString("time_format", "24").apply() }, label = { Text("24-hour") })
                }
                Text("Time zone", style = MaterialTheme.typography.titleSmall)
                var timeZoneMenu by remember { mutableStateOf(false) }
                Box {
                    OutlinedButton(onClick = { timeZoneMenu = true }) { Text(timeZoneId) }
                    DropdownMenu(expanded = timeZoneMenu, onDismissRequest = { timeZoneMenu = false }) {
                        java.util.TimeZone.getAvailableIDs().sorted().forEach { zone ->
                            DropdownMenuItem(text = { Text(zone) }, onClick = { timeZoneId = zone; prefs.edit().putString("time_zone", zone).apply(); timeZoneMenu = false })
                        }
                    }
                }
                HorizontalDivider()
                Text("About Us", style = MaterialTheme.typography.titleMedium, modifier = Modifier.clickable { settings = false; aboutDialog = true }.padding(vertical = 8.dp))
            }
        }, confirmButton = { TextButton(onClick = { settings = false }) { Text("Done") } })
        if (aboutDialog) androidx.compose.ui.window.Dialog(onDismissRequest = { aboutDialog = false }) {
            Card(shape = RoundedCornerShape(28.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Code, null, modifier = Modifier.size(42.dp), tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(12.dp))
                        Column { Text("Unique Select Notes", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold); Text("Local-first notes · Open source", style = MaterialTheme.typography.bodySmall) }
                    }
                    HorizontalDivider()
                    Text("A local-first workspace for capturing ideas, organizing notes and keeping personal information under your control.", style = MaterialTheme.typography.bodyLarge)
                    Text("VERSION 1.4", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                    Text("Developer  ·  Unique Select")
                    Text("License  ·  GNU General Public License v3.0")
                    Text("Source code  ·  Add the official repository URL before publishing.", style = MaterialTheme.typography.bodySmall)
                    Text("Built with Kotlin · Jetpack Compose · Room · AndroidX", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) { TextButton(onClick = { aboutDialog = false }) { Text("Close") } }
                }
            }
        }
        if (authDialog) AlertDialog(onDismissRequest = { authDialog = false }, title = { Text("${securityTarget ?: "Security"} setup") }, text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Choose an authentication method")
                AuthMethod.values().forEach { method -> Row(verticalAlignment = Alignment.CenterVertically) { RadioButton(authMethod == method, { authMethod = method }); Text(when(method) { AuthMethod.PIN -> "PIN"; AuthMethod.PASSWORD -> "Password"; AuthMethod.BIOMETRIC -> "Fingerprint / Biometrics" }) } }
                if (authMethod != AuthMethod.BIOMETRIC) OutlinedTextField(credential, { credential = it }, label = { Text(if (authMethod == AuthMethod.PIN) "Create PIN" else "Create password") }, singleLine = true)
                else Text("Fingerprint authentication requires an enrolled biometric on this device.")
            }
        }, confirmButton = { TextButton(onClick = {
            if (authMethod == AuthMethod.BIOMETRIC) {
                val available = BiometricManager.from(context).canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG or BiometricManager.Authenticators.DEVICE_CREDENTIAL)
                if (available == BiometricManager.BIOMETRIC_SUCCESS) { prefs.edit().putString("${securityTarget}_method", "BIOMETRIC").putBoolean(if (securityTarget == "App Lock") "app_lock" else "hidden_lock", true).apply(); if (securityTarget == "App Lock") appLockEnabled = true else hiddenLockEnabled = true; authDialog = false }
                else backupMessage = "No supported enrolled fingerprint or biometric is available."
            } else if (credential.length >= if (authMethod == AuthMethod.PIN) 4 else 8) {
                prefs.edit().putString("${securityTarget}_method", authMethod.name).putString("${securityTarget}_credential", CredentialHasher.encode(credential.toCharArray())).putBoolean(if (securityTarget == "App Lock") "app_lock" else "hidden_lock", true).apply(); if (securityTarget == "App Lock") appLockEnabled = true else hiddenLockEnabled = true; credential = ""; authDialog = false
            } else backupMessage = if (authMethod == AuthMethod.PIN) "PIN must contain at least 4 characters." else "Password must contain at least 8 characters."
        }) { Text("Save") } }, dismissButton = { TextButton(onClick = { if (securityTarget == "App Lock") { prefs.edit().putBoolean("app_lock", false).apply(); appLockEnabled = false } else if (securityTarget == "Hidden Lock") { prefs.edit().putBoolean("hidden_lock", false).apply(); hiddenLockEnabled = false }; authDialog = false }) { Text("Cancel") } })
        if (backupMessage != null) AlertDialog(onDismissRequest = { backupMessage = null }, title = { Text("Unique Select Notes") }, text = { Text(backupMessage.orEmpty()) }, confirmButton = { TextButton(onClick = { backupMessage = null }) { Text("OK") } })
    }
}

@Composable private fun AuthGateDialog(titleText: String, method: String, value: String, onValue: (String) -> Unit, onUnlock: (String) -> Unit, onBiometric: (Boolean) -> Unit) {
    val activity = androidx.compose.ui.platform.LocalContext.current as? androidx.fragment.app.FragmentActivity
    AlertDialog(onDismissRequest = {}, title = { Text(titleText) }, text = {
        if (method != "BIOMETRIC") OutlinedTextField(value, onValue, label = { Text(if (method == "PIN") "PIN" else "Password") }, singleLine = true)
    }, confirmButton = {
        TextButton(onClick = {
            if (method == "BIOMETRIC") {
                if (activity == null) onBiometric(false) else {
                    val prompt = BiometricPrompt(activity, ContextCompat.getMainExecutor(activity), object : BiometricPrompt.AuthenticationCallback() {
                        override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) { onBiometric(true) }
                        override fun onAuthenticationError(errorCode: Int, errString: CharSequence) { onBiometric(false) }
                    })
                    prompt.authenticate(BiometricPrompt.PromptInfo.Builder().setTitle(titleText).setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_STRONG or BiometricManager.Authenticators.DEVICE_CREDENTIAL).build())
                }
            } else onUnlock(value)
        }) { Text("Authenticate") }
    })
}

@Composable private fun SettingRow(title: String, subtitle: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) { Text(title, Modifier.weight(1f), fontWeight = FontWeight.SemiBold); Switch(checked, onChange) }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable private fun NoteCard(note: Note, page: Page, timeFormat: String, timeZoneId: String, selected: Boolean, onLongPress: () -> Unit, onEdit: () -> Unit, onPin: () -> Unit, onHide: () -> Unit, onArchive: () -> Unit, onDelete: () -> Unit, onRestore: () -> Unit, onPurge: () -> Unit) {
    Card(Modifier.fillMaxWidth().animateContentSize().combinedClickable(enabled = page != Page.TRASH, onClick = onEdit, onLongClick = onLongPress), shape = RoundedCornerShape(26.dp), colors = CardDefaults.cardColors(containerColor = if (selected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceVariant)) {
        Column(Modifier.padding(16.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(note.title.ifBlank { note.content.take(44) }, Modifier.weight(1f), fontWeight = FontWeight.SemiBold, maxLines = 2)
                if (note.pinnedToTop) Icon(Icons.Default.LocationOn, "Pinned to top", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(19.dp))
                if (note.pinned) Icon(Icons.Default.NotificationsActive, "Pinned in notification bar", tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(19.dp))
            }
            if (note.title.isNotBlank() && note.content.isNotBlank()) Text(note.content, style = MaterialTheme.typography.bodyMedium, maxLines = 4)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TimestampChip("Created", note.createdAt, timeFormat, timeZoneId, Modifier.weight(1f))
                TimestampChip("Updated", note.updatedAt, timeFormat, timeZoneId, Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
                if (page == Page.TRASH) { IconButton(onClick = onRestore) { Icon(Icons.Default.Restore, "Restore") }; IconButton(onClick = onPurge) { Icon(Icons.Default.DeleteForever, "Delete permanently") } }
                else { IconButton(onClick = onPin) { Icon(Icons.Default.PushPin, if (note.pinned) "Unpin" else "Pin") }; IconButton(onClick = onHide) { Icon(Icons.Default.VisibilityOff, "Hide") }; IconButton(onClick = onArchive) { Icon(Icons.Default.Archive, "Archive") }; IconButton(onClick = onDelete) { Icon(Icons.Default.Delete, "Move to trash") } }
            }
        }
    }
}

@Composable private fun TimestampChip(label: String, epochMillis: Long, timeFormat: String, timeZoneId: String, modifier: Modifier = Modifier) {
    val pattern = if (timeFormat == "24") "dd MMM yyyy · HH:mm:ss.SSS" else "dd MMM yyyy · hh:mm:ss.SSS a"
    val formatter = remember(timeFormat, timeZoneId) { SimpleDateFormat(pattern, Locale.getDefault()).apply { timeZone = java.util.TimeZone.getTimeZone(timeZoneId) } }
    Surface(modifier, shape = RoundedCornerShape(10.dp), color = MaterialTheme.colorScheme.surface.copy(alpha = 0.72f), border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))) {
        Column(Modifier.padding(horizontal = 9.dp, vertical = 7.dp)) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
            Text(formatter.format(Date(epochMillis)), style = MaterialTheme.typography.labelSmall, maxLines = 1)
        }
    }
}

@Composable private fun NoteEditor(note: Note?, onDismiss: () -> Unit, onBackup: (Note) -> Unit, onSave: (Note) -> Unit) {
    var title by remember(note?.id) { mutableStateOf(note?.title ?: "") }
    var content by remember(note?.id) { mutableStateOf(note?.content ?: "") }
    var plainMode by remember(note?.id) { mutableStateOf(false) }
    fun insert(before: String, after: String = before) {
        content = if (content.isBlank()) "$before$after" else "$before$content$after"
    }
    androidx.compose.ui.window.Dialog(onDismissRequest = onDismiss, properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(Modifier.fillMaxSize().imePadding().padding(horizontal = 20.dp, vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(if (note == null) "New Note" else "Edit Note", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f))
                    TextButton(onClick = onDismiss) { Text("Cancel") }
                    Button(enabled = title.isNotBlank() || content.isNotBlank(), onClick = { onSave((note ?: Note(content = "")).copy(title = title.trim(), content = content)) }) { Text("Save") }
                }
                OutlinedTextField(title, { title = it }, Modifier.fillMaxWidth(), label = { Text("Title") }, singleLine = true)
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("Formatting", Modifier.weight(1f), style = MaterialTheme.typography.labelLarge)
                    Text("Plain mode", style = MaterialTheme.typography.labelMedium)
                    Switch(plainMode, { plainMode = it })
                }
                if (!plainMode) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        listOf("B" to "**", "I" to "*", "H" to "## ", "•" to "- ", "1." to "1. ", "Quote" to "> ").forEach { (label, marker) ->
                            OutlinedButton(onClick = { insert(marker, if (marker == "**" || marker == "*") marker else "") }, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)) { Text(label) }
                        }
                    }
                }
                OutlinedTextField(content, { content = it }, Modifier.fillMaxWidth().weight(1f), label = { Text("Note") }, placeholder = { Text("Write your note…") }, minLines = 8)
                if (note != null) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = { onBackup(note) }) { Icon(Icons.Default.Backup, null); Spacer(Modifier.width(6.dp)); Text("Backup this note") }
                }
            }
        }
    }
}
