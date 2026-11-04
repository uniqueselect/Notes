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
import androidx.compose.foundation.lazy.itemsIndexed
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
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.ExperimentalFoundationApi
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.TextRange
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
                val repo = NoteRepository(NotesDatabase.get(application).noteDao(), NotesDatabase.get(application).folderDao(), NotesDatabase.get(application))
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
    val hiddenFolders = repo.hiddenFolders?.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    fun saveDraft(note: Note, password: String? = null, onSaved: (Long) -> Unit = {}) = viewModelScope.launch(Dispatchers.IO) {
        val result = runCatching { repo.saveDraft(note, password?.toCharArray()) }
        result.onFailure { android.util.Log.e("UniqueSelectNotes", "Unable to autosave draft", it) }
        result.getOrNull()?.let { savedId -> kotlinx.coroutines.withContext(Dispatchers.Main) { onSaved(savedId) } }
    }
    fun save(note: Note) = viewModelScope.launch(Dispatchers.IO) {
        runCatching { repo.save(note); NoteNotifications.refreshPinned(app, repo) }
            .onFailure { android.util.Log.e("UniqueSelectNotes", "Unable to save note", it) }
    }
    fun pin(note: Note) = viewModelScope.launch { repo.pin(note); NoteNotifications.refreshPinned(app, repo) }
    fun pinToTop(note: Note, enabled: Boolean) = viewModelScope.launch { repo.pinToTop(note, enabled) }
    fun assignNoteNumber(id: Long, number: Int) = viewModelScope.launch { repo.assignNoteNumber(id, number) }
    fun assignFolderNumber(id: Long, number: Int) = viewModelScope.launch { repo.assignFolderNumber(id, number) }
    fun scheduleNoteExpiry(id: Long, at: Long, action: String) = viewModelScope.launch {
        repo.setNoteExpiry(id, at, action)
        com.unique.select.notes.timers.ExpiryScheduler.schedule(app, id, "NOTE", action, at)
    }
    fun scheduleFolderExpiry(id: Long, at: Long, action: String) = viewModelScope.launch {
        repo.setFolderExpiry(id, at, action)
        com.unique.select.notes.timers.ExpiryScheduler.schedule(app, id, "FOLDER", action, at)
    }
    fun stopDeleteTimers(onDone: () -> Unit) = viewModelScope.launch(Dispatchers.IO) {
        runCatching {
            com.unique.select.notes.timers.ExpiryScheduler.stopAllDeleteTimers(app).result.get()
            repo.clearDeleteTimers()
        }.onSuccess { kotlinx.coroutines.withContext(Dispatchers.Main) { onDone() } }
            .onFailure { android.util.Log.e("UniqueSelectNotes", "Unable to stop delete timers", it) }
    }
    fun hide(note: Note) = viewModelScope.launch { repo.hide(note); NoteNotifications.refreshPinned(app, repo) }
    fun archive(note: Note) = viewModelScope.launch { repo.archive(note); NoteNotifications.refreshPinned(app, repo) }
    fun delete(note: Note) = viewModelScope.launch { repo.delete(note); NoteNotifications.refreshPinned(app, repo) }
    fun restore(note: Note) = viewModelScope.launch { repo.restore(note) }
    fun purge(note: Note) = viewModelScope.launch { repo.permanentlyDelete(note); app.getSystemService(android.app.NotificationManager::class.java).cancel(NoteNotifications.notificationId(note.id)) }
    fun saveFolderDraft(name: String, draftId: Long = 0L, onSaved: (Long) -> Unit = {}) = viewModelScope.launch {
        runCatching { repo.saveFolderDraft(name, draftId) }.onSuccess(onSaved)
            .onFailure { android.util.Log.e("UniqueSelectNotes", "Unable to autosave folder draft", it) }
    }
    fun createFolder(name: String, encrypted: Boolean, password: String?, authMethod: String = "PASSWORD", draftId: Long = 0L) = viewModelScope.launch(Dispatchers.IO) {
        val salt = if (encrypted) com.unique.select.notes.security.FolderCrypto.newSalt() else null
        val hash = if (encrypted && password != null) CredentialHasher.encode(password.toCharArray()) else null
        repo.createFolder(name, encrypted, hash, salt, authMethod, draftId)
    }
    fun moveToFolder(ids: List<Long>, folderId: Long?, password: String? = null) = viewModelScope.launch(Dispatchers.IO) {
        repo.moveToFolder(ids, folderId, password?.toCharArray())
        kotlinx.coroutines.withContext(Dispatchers.Main) { selectedIds = emptySet() }
    }
    fun rememberFolderPassword(folderId: Long, password: String) = repo.rememberFolderPassword(folderId, password.toCharArray())
    fun forgetFolderPassword(folderId: Long) = repo.forgetFolderPassword(folderId)
    fun toggleFolderPin(folder: NoteFolder) = viewModelScope.launch { repo.toggleFolderPin(folder) }
    fun hideFolder(folder: NoteFolder, hidden: Boolean) = viewModelScope.launch { repo.hideFolder(folder, hidden) }
    fun encryptFolders(ids: Set<Long>, credential: String, method: String) = viewModelScope.launch(Dispatchers.IO) { repo.encryptFolders(ids, credential.toCharArray(), method) }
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
        @Suppress("UNCHECKED_CAST") override fun <T : ViewModel> create(modelClass: Class<T>): T = NotesViewModel(NoteRepository(NotesDatabase.get(app).noteDao(), NotesDatabase.get(app).folderDao(), NotesDatabase.get(app)), app) as T
    }
}

private enum class Page { NOTES, FOLDERS, HIDDEN, HIDDEN_FOLDERS, ARCHIVE, TRASH }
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
    var faqDialog by remember { mutableStateOf(false) }
    var languageDialog by remember { mutableStateOf(false) }
    var languageCode by remember { mutableStateOf(prefs.getString("language", "en") ?: "en") }
    var unlockTarget by remember { mutableStateOf<String?>(if (prefs.getBoolean("app_lock", false)) "App Lock" else null) }
    var goToHiddenFoldersAfterUnlock by remember { mutableStateOf(false) }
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
    var numberTarget by remember { mutableStateOf<Note?>(null) }
    var folderNumberTarget by remember { mutableStateOf<NoteFolder?>(null) }
    var numberInput by remember { mutableStateOf("1") }
    var timerNoteTarget by remember { mutableStateOf<Note?>(null) }
    var timerFolderTarget by remember { mutableStateOf<NoteFolder?>(null) }
    var bulkTimerNoteIds by remember { mutableStateOf<Set<Long>>(emptySet()) }
    var bulkTimerFolderIds by remember { mutableStateOf<Set<Long>>(emptySet()) }
    var timeFormat by remember { mutableStateOf(prefs.getString("time_format", "12") ?: "12") }
    var timeZoneId by remember { mutableStateOf(prefs.getString("time_zone", java.util.TimeZone.getDefault().id) ?: java.util.TimeZone.getDefault().id) }
    var stickyNotification by remember { mutableStateOf(prefs.getBoolean("sticky_notification", true)) }
    var deleteRequiresAuth by remember { mutableStateOf(prefs.getBoolean("delete_requires_auth", false)) }
    var sortMode by remember { mutableStateOf(prefs.getString("sort_mode", "NEWEST") ?: "NEWEST") }
    var folderDialog by remember { mutableStateOf(false) }
    var folderName by remember { mutableStateOf("") }
    var folderDraftId by remember { mutableStateOf(0L) }
    var folderDraftSaveJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    val uiScope = rememberCoroutineScope()
    var folderEncrypted by remember { mutableStateOf(false) }
    var folderPassword by remember { mutableStateOf("") }
    var folderAuthMethod by remember { mutableStateOf("PASSWORD") }
    var showDeleteAll by remember { mutableStateOf((context as? android.app.Activity)?.intent?.getBooleanExtra("confirm_delete_all", false) == true) }
    var bulkFolderDialog by remember { mutableStateOf(false) }
    var bulkFolderPassword by remember { mutableStateOf("") }
    var bulkTargetFolder by remember { mutableStateOf<Long?>(null) }
    var folderUnlockTarget by remember { mutableStateOf<NoteFolder?>(null) }
    var folderUnlockDialog by remember { mutableStateOf(false) }
    var deleteFolderTarget by remember { mutableStateOf<NoteFolder?>(null) }
    var deleteFolderContents by remember { mutableStateOf(false) }
    var selectedFolderIds by remember { mutableStateOf<Set<Long>>(emptySet()) }
    var pendingDeleteFolderIds by remember { mutableStateOf<Set<Long>>(emptySet()) }
    var bulkDeleteFoldersDialog by remember { mutableStateOf(false) }
    var bulkEncryptFoldersDialog by remember { mutableStateOf(false) }
    var bulkEncryptPassword by remember { mutableStateOf("") }
    var bulkEncryptMethod by remember { mutableStateOf("PASSWORD") }
    var bulkFolderDeleteContents by remember { mutableStateOf(false) }
    var dangerousAction by remember { mutableStateOf(if (showDeleteAll) "ALL" else null) }
    var pendingDeleteIds by remember { mutableStateOf<Set<Long>>(emptySet()) }
    val unlockedFolderPasswords = remember { androidx.compose.runtime.mutableStateMapOf<Long, String>() }
    val folders = vm.folders?.collectAsState()?.value.orEmpty()
    val hiddenFolders = vm.hiddenFolders?.collectAsState()?.value.orEmpty()
    val allActiveNotes by vm.notes.collectAsState()
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) {
                folderDraftSaveJob?.cancel()
                if (folderName.isNotBlank()) vm.saveFolderDraft(folderName, folderDraftId) { folderDraftId = it }
                if (!showEditor) {
                    unlockedFolderPasswords.keys.toList().forEach { vm.forgetFolderPassword(it) }
                    unlockedFolderPasswords.clear()
                }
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
        Page.HIDDEN, Page.HIDDEN_FOLDERS -> vm.hidden.collectAsState()
        Page.ARCHIVE -> vm.archived.collectAsState()
        Page.TRASH -> vm.trash.collectAsState()
    }
    BackHandler(enabled = unlockTarget == "Hidden Lock" || unlockTarget == "Delete Notes" || unlockTarget == "Delete Folders" || unlockTarget == "Stop Timers" || showEditor || settings || appearance || aboutDialog || faqDialog || languageDialog || folderUnlockDialog) {
        when {
            unlockTarget == "Hidden Lock" -> { unlockTarget = null; unlockInput = ""; goToHiddenFoldersAfterUnlock = false }
            unlockTarget == "Delete Notes" -> { unlockTarget = null; unlockInput = ""; pendingDeleteIds = emptySet(); dangerousAction = null }
            unlockTarget == "Delete Folders" -> { unlockTarget = null; unlockInput = ""; pendingDeleteFolderIds = emptySet() }
            unlockTarget == "Stop Timers" -> { unlockTarget = null; unlockInput = "" }
            folderUnlockDialog -> { folderUnlockDialog = false; folderUnlockTarget = null; folderPassword = "" }
            showEditor -> showEditor = false
            settings -> settings = false
            appearance -> appearance = false
            aboutDialog -> aboutDialog = false
            faqDialog -> faqDialog = false
            languageDialog -> languageDialog = false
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
            floatingActionButton = { if (page != Page.TRASH && page != Page.HIDDEN_FOLDERS) FloatingActionButton(onClick = { if (page == Page.FOLDERS) { folderDraftId = 0L; folderName = ""; folderDialog = true } else { editor = null; showEditor = true } }) { Icon(Icons.Default.Add, if (page == Page.FOLDERS) "Add folder" else "Add note") } },
            bottomBar = { NavigationBar {
                NavigationBarItem(page == Page.NOTES, { page = Page.NOTES }, icon = { Icon(Icons.Default.Description, null) }, label = { Text("Notes") })
                NavigationBarItem(page == Page.FOLDERS, { page = Page.FOLDERS }, icon = { Icon(Icons.Default.Folder, null) }, label = { Text("Folders") })
                NavigationBarItem(page == Page.HIDDEN || page == Page.HIDDEN_FOLDERS, { goToHiddenFoldersAfterUnlock = false; if (prefs.getBoolean("hidden_lock", false)) unlockTarget = "Hidden Lock" else page = Page.HIDDEN }, icon = {
                    Box(Modifier.combinedClickable(onClick = { goToHiddenFoldersAfterUnlock = false; if (prefs.getBoolean("hidden_lock", false)) unlockTarget = "Hidden Lock" else page = Page.HIDDEN }, onLongClick = { goToHiddenFoldersAfterUnlock = true; if (prefs.getBoolean("hidden_lock", false)) unlockTarget = "Hidden Lock" else page = Page.HIDDEN_FOLDERS })) { Icon(Icons.Default.VisibilityOff, null) }
                }, label = { Text("Hidden") })
                NavigationBarItem(page == Page.ARCHIVE, { page = Page.ARCHIVE }, icon = { Icon(Icons.Default.Archive, null) }, label = { Text("Archive") })
                NavigationBarItem(page == Page.TRASH, { page = Page.TRASH }, icon = { Icon(Icons.Default.Delete, null) }, label = { Text("Trash") })
            } }
        ) { padding ->
            Column(Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp)) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                    placeholder = { Text(if (page == Page.FOLDERS || page == Page.HIDDEN_FOLDERS) "Search folders" else "Search notes") },
                    leadingIcon = { Icon(Icons.Default.Search, null) },
                    singleLine = true
                )
                var sortMenu by remember { mutableStateOf(false) }
                Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f)) {
                        FilledTonalButton(onClick = { sortMenu = true }, modifier = Modifier.fillMaxWidth()) { Icon(Icons.Default.Sort, null); Spacer(Modifier.width(6.dp)); Text("Sort") }
                        DropdownMenu(expanded = sortMenu, onDismissRequest = { sortMenu = false }) {
                            listOf("NEWEST" to "Newest first", "OLDEST" to "Oldest first", "NAME_ASC" to "Name A–Z", "NAME_DESC" to "Name Z–A", "NUMERIC_ASC" to "Numeric ascending", "NUMERIC_DESC" to "Numeric descending", "UPDATED_ASC" to "Updated oldest first", "UPDATED_DESC" to "Updated newest first", "FOLDER_ASC" to "Folder A–Z").forEach { (key, label) ->
                                DropdownMenuItem(text = { Text(label) }, onClick = { sortMode = key; prefs.edit().putString("sort_mode", key).apply(); sortMenu = false })
                            }
                        }
                    }
                    Surface(Modifier.weight(1f), shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surfaceVariant) {
                        Text(if (page == Page.FOLDERS || page == Page.HIDDEN_FOLDERS) "${if (page == Page.HIDDEN_FOLDERS) hiddenFolders.size else folders.size} ${if ((if (page == Page.HIDDEN_FOLDERS) hiddenFolders.size else folders.size) == 1) "folder" else "folders"}" else "${allActiveNotes.size} notes${allActiveNotes.count { it.isDraft }.let { if (it > 0) " · $it drafts" else "" }}", Modifier.padding(horizontal = 10.dp, vertical = 13.dp), style = MaterialTheme.typography.labelLarge, maxLines = 1)
                    }
                    IconButton(onClick = { if (prefs.getString("App Lock_method", null) == null) backupMessage = "Set up App Lock before stopping delete timers." else unlockTarget = "Stop Timers" }) { Icon(Icons.Default.TimerOff, "Stop delete timers") }
                }
                if ((page == Page.FOLDERS || page == Page.HIDDEN_FOLDERS) && selectedFolderIds.isNotEmpty()) {
                    Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("${selectedFolderIds.size} selected", Modifier.weight(1f))
                        TextButton(onClick = { context.startActivity(android.content.Intent(context, BackupActivity::class.java).putExtra("folder_ids", selectedFolderIds.toLongArray())) }) { Text("Export") }
                        TextButton(onClick = {
                            val selectedItems = allActiveNotes.filter { it.folderId?.let { folderId -> folderId in selectedFolderIds } == true }
                            val decryptedItems = selectedItems.mapNotNull { item ->
                                if (!item.encrypted) item else {
                                    val folder = (folders + hiddenFolders).firstOrNull { it.id == item.folderId }
                                    val password = folder?.let { unlockedFolderPasswords[it.id] }
                                    if (folder == null || password == null || folder.salt == null) null else runCatching {
                                        val key = com.unique.select.notes.security.FolderCrypto.deriveKey(password.toCharArray(), folder.salt)
                                        item.copy(title = com.unique.select.notes.security.FolderCrypto.decrypt(item.title, key), content = com.unique.select.notes.security.FolderCrypto.decrypt(item.content, key))
                                    }.getOrNull()
                                }
                            }
                            if (decryptedItems.size != selectedItems.size) backupMessage = "Unlock every encrypted folder before sharing its notes."
                            else {
                                val text = decryptedItems.joinToString("\n\n") { "${it.title}\n${it.content}" }
                                val send = android.content.Intent(android.content.Intent.ACTION_SEND).setType("text/plain").putExtra(android.content.Intent.EXTRA_TEXT, text)
                                context.startActivity(android.content.Intent.createChooser(send, "Share selected folders"))
                            }
                        }) { Text("Share") }
                        TextButton(onClick = { bulkTimerFolderIds = selectedFolderIds }) { Text("Timer") }
                        TextButton(onClick = { bulkEncryptFoldersDialog = true }) { Text("Encrypt") }
                        TextButton(onClick = { bulkDeleteFoldersDialog = true }) { Text("Delete") }
                        TextButton(onClick = { selectedFolderIds = emptySet() }) { Text("Cancel") }
                    }
                }
                if (page == Page.FOLDERS || page == Page.HIDDEN_FOLDERS) {
                    val sourceFolders = if (page == Page.HIDDEN_FOLDERS) hiddenFolders else folders
                    val visibleFolders = sourceFolders.filter { it.name.contains(query, ignoreCase = true) }
                        .sortedWith(compareByDescending<NoteFolder> { it.pinnedToTop }.thenBy { it.displayOrder }.thenBy { it.name.lowercase(Locale.ROOT) })
                    if (visibleFolders.isEmpty()) Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("No folders yet.") }
                    else LazyColumn(contentPadding = PaddingValues(vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        itemsIndexed(visibleFolders, key = { _, folder -> folder.id }) { folderIndex, folder ->
                            Card(shape = RoundedCornerShape(22.dp), colors = CardDefaults.cardColors(containerColor = if (folder.id in selectedFolderIds) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceVariant)) {
                                Row(Modifier.fillMaxWidth().combinedClickable(
                                    onClick = {
                                        if (selectedFolderIds.isNotEmpty()) selectedFolderIds = if (folder.id in selectedFolderIds) selectedFolderIds - folder.id else selectedFolderIds + folder.id
                                        else if (page == Page.HIDDEN_FOLDERS) { vm.hideFolder(folder, false) }
                                        else if (folder.isDraft) { folderDraftId = folder.id; folderName = folder.name; folderEncrypted = folder.encrypted; folderAuthMethod = folder.authMethod; folderDialog = true }
                                        else if (folder.encrypted) { folderUnlockTarget = folder; folderPassword = ""; folderUnlockDialog = true }
                                        else { selectedFolder = folder.id; page = Page.NOTES }
                                    },
                                    onLongClick = { selectedFolderIds = selectedFolderIds + folder.id }
                                ).padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                                    TextButton(onClick = { folderNumberTarget = folder; numberInput = folder.displayOrder.coerceAtLeast(1).toString() }, contentPadding = PaddingValues(horizontal = 5.dp)) { Text(folder.displayOrder.coerceAtLeast(1).toString(), fontWeight = FontWeight.Bold) }
                                    Icon(Icons.Default.Folder, null, modifier = Modifier.size(28.dp))
                                    Spacer(Modifier.width(12.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text(folder.name + if (folder.isDraft) " · DRAFT" else "", fontWeight = FontWeight.SemiBold)
                                        Text((if (folder.encrypted) "Encrypted folder" else "Folder") + " · ${allActiveNotes.count { it.folderId == folder.id }} notes", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        if (folder.expiresAt != null) Text("Timer: ${folder.expireAction?.lowercase(Locale.ROOT)} at ${SimpleDateFormat("dd MMM, hh:mm a", Locale.getDefault()).format(Date(folder.expiresAt))}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            TimestampChip("Created", folder.createdAt, timeFormat, timeZoneId, Modifier.weight(1f))
                                            TimestampChip("Updated", folder.updatedAt, timeFormat, timeZoneId, Modifier.weight(1f))
                                        }
                                    }
                                    if (folder.pinnedToTop) Icon(Icons.Default.LocationOn, "Pinned to top", tint = MaterialTheme.colorScheme.primary)
                                    if (page == Page.HIDDEN_FOLDERS) {
                                        IconButton(onClick = { vm.hideFolder(folder, false) }) { Icon(Icons.Default.Visibility, "Unhide folder") }
                                    } else {
                                        IconButton(onClick = { vm.toggleFolderPin(folder) }) { Icon(Icons.Default.PushPin, if (folder.pinnedToTop) "Unpin folder from top" else "Pin folder to top") }
                                        IconButton(onClick = { vm.hideFolder(folder, true) }) { Icon(Icons.Default.VisibilityOff, "Hide folder") }
                                    }
                                    IconButton(onClick = { timerFolderTarget = folder }) { Icon(Icons.Default.Timer, "Set folder timer") }
                                    IconButton(onClick = { context.startActivity(android.content.Intent(context, BackupActivity::class.java).putExtra("folder_id", folder.id)) }) { Icon(Icons.Default.Backup, "Backup folder") }
                                    IconButton(onClick = {
                                        if (folder.encrypted && !unlockedFolderPasswords.containsKey(folder.id)) {
                                            folderUnlockTarget = folder; folderPassword = ""; folderUnlockDialog = true
                                        } else {
                                            val password = unlockedFolderPasswords[folder.id]
                                            val items = allActiveNotes.filter { it.folderId == folder.id }.mapNotNull { item ->
                                                if (!item.encrypted) item else if (password != null && folder.salt != null) runCatching {
                                                    val key = com.unique.select.notes.security.FolderCrypto.deriveKey(password.toCharArray(), folder.salt)
                                                    item.copy(title = com.unique.select.notes.security.FolderCrypto.decrypt(item.title, key), content = com.unique.select.notes.security.FolderCrypto.decrypt(item.content, key))
                                                }.getOrNull() else null
                                            }
                                            val text = items.joinToString("\n\n") { "${it.title}\n${it.content}" }
                                            val send = android.content.Intent(android.content.Intent.ACTION_SEND).setType("text/plain").putExtra(android.content.Intent.EXTRA_TITLE, folder.name).putExtra(android.content.Intent.EXTRA_TEXT, "${folder.name}\n\n$text")
                                            context.startActivity(android.content.Intent.createChooser(send, "Share folder"))
                                        }
                                    }) { Icon(Icons.Default.Share, "Share folder") }
                                    IconButton(onClick = { deleteFolderTarget = folder }) { Icon(Icons.Default.Delete, "Delete folder") }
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
                    else -> filteredBase.sortedWith(compareBy<Note> { it.displayOrder }.thenByDescending { it.createdAt }.thenByDescending { it.id })
                }).sortedByDescending { it.pinnedToTop }
                if (page != Page.FOLDERS && page != Page.HIDDEN_FOLDERS && vm.selectedIds.isNotEmpty()) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("${vm.selectedIds.size} selected", Modifier.weight(1f))
                    TextButton(onClick = { context.startActivity(android.content.Intent(context, BackupActivity::class.java).putExtra("note_ids", vm.selectedIds.toLongArray())) }) { Text("Export") }
                    TextButton(onClick = {
                        val text = filtered.filter { it.id in vm.selectedIds }.joinToString("\n\n") { "${it.title}\n${it.content}" }
                        val send = android.content.Intent(android.content.Intent.ACTION_SEND).setType("text/plain").putExtra(android.content.Intent.EXTRA_TEXT, text)
                        context.startActivity(android.content.Intent.createChooser(send, "Share selected notes"))
                    }) { Text("Share") }
                    TextButton(onClick = { bulkTimerNoteIds = vm.selectedIds }) { Text("Timer") }
                    TextButton(onClick = { bulkFolderDialog = true }) { Text("Move") }
                    TextButton(onClick = { val selected = filtered.filter { it.id in vm.selectedIds }; pendingDeleteIds = selected.map { it.id }.toSet(); dangerousAction = "SELECTED"; showDeleteAll = true }) { Text("Delete") }
                    TextButton(onClick = { vm.selectedIds = emptySet() }) { Text("Cancel") }
                }
                if (page != Page.FOLDERS && page != Page.HIDDEN_FOLDERS && filtered.isEmpty()) Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text(if (page == Page.NOTES) "Nothing here yet." else "Nothing here yet.") }
                else if (page != Page.FOLDERS && page != Page.HIDDEN_FOLDERS) LazyColumn(contentPadding = PaddingValues(vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    itemsIndexed(filtered, key = { _, note -> note.id }) { noteIndex, note -> NoteCard(note, page, timeFormat, timeZoneId, number = note.displayOrder.takeIf { it > 0 } ?: (noteIndex + 1), onNumberClick = { numberTarget = note; numberInput = (note.displayOrder.takeIf { it > 0 } ?: (noteIndex + 1)).toString() },
                        selected = note.id in vm.selectedIds,
                        onLongPress = { vm.selectedIds = vm.selectedIds + note.id },
                        onEdit = { if (vm.selectedIds.isEmpty()) { editor = note; showEditor = true } else vm.selectedIds = if (note.id in vm.selectedIds) vm.selectedIds - note.id else vm.selectedIds + note.id },
                        onPin = { pinTarget = note }, onTimer = { timerNoteTarget = note }, onHide = { vm.hide(note) },
                        onArchive = { vm.archive(note) }, onDelete = { if (deleteRequiresAuth) { pendingDeleteIds = setOf(note.id); dangerousAction = "SELECTED"; showDeleteAll = true } else vm.delete(note) }, onRestore = { vm.restore(note) }, onPurge = { pendingDeleteIds = setOf(note.id); dangerousAction = "PURGE"; showDeleteAll = true }) }
                }
            }
        }
        val editorDraftPassword = (editor?.folderId ?: selectedFolder)?.let { unlockedFolderPasswords[it] }
        if (showEditor) NoteEditor(editor ?: selectedFolder?.let { folderId -> Note(content = "", folderId = folderId, encrypted = folders.firstOrNull { it.id == folderId }?.encrypted == true) }, { showEditor = false }, onBackup = { note -> context.startActivity(android.content.Intent(context, BackupActivity::class.java).putExtra(NoteNotifications.EXTRA_NOTE_ID, note.id)) }, onDraftChange = { draft, onSaved -> vm.saveDraft(draft, editorDraftPassword) { id ->
            onSaved(id)
            if (!lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED) && draft.folderId != null) {
                vm.forgetFolderPassword(draft.folderId!!)
                unlockedFolderPasswords.remove(draft.folderId!!)
            }
        } }, onPin = { pinTarget = it }, onHide = { vm.hide(it); showEditor = false }, onDelete = { target -> if (deleteRequiresAuth) { pendingDeleteIds = setOf(target.id); dangerousAction = "SELECTED"; showDeleteAll = true } else vm.delete(target); showEditor = false }) { edited ->
            val folder = folders.firstOrNull { it.id == selectedFolder }
            val toSave = if (edited.id == 0L) edited.copy(folderId = folder?.id, encrypted = folder?.encrypted == true) else edited
            vm.save(toSave)
            if (prefs.getLong("quick_draft_id", -1L) == toSave.id) prefs.edit().remove("quick_draft_id").apply()
            showEditor = false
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
                    if (stored != null && CredentialHasher.verify(supplied.toCharArray(), stored)) { page = if (goToHiddenFoldersAfterUnlock) Page.HIDDEN_FOLDERS else Page.HIDDEN; goToHiddenFoldersAfterUnlock = false; unlockTarget = null; unlockInput = "" }
                    else backupMessage = "Incorrect PIN or password."
                }, onBiometric = { success -> if (success) { page = if (goToHiddenFoldersAfterUnlock) Page.HIDDEN_FOLDERS else Page.HIDDEN; goToHiddenFoldersAfterUnlock = false; unlockTarget = null } })
        }
        if (folderDialog) AlertDialog(
            onDismissRequest = { folderDraftSaveJob?.cancel(); if (folderName.isNotBlank()) vm.saveFolderDraft(folderName, folderDraftId) {}; folderDialog = false; folderName = ""; folderPassword = ""; folderDraftId = 0L; folderEncrypted = false; folderAuthMethod = "PASSWORD" },
            title = { Text("Create folder") },
            text = { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(folderName, { value ->
                    folderName = value
                    folderDraftSaveJob?.cancel()
                    if (value.isNotBlank()) folderDraftSaveJob = uiScope.launch {
                        kotlinx.coroutines.delay(250)
                        vm.saveFolderDraft(value, folderDraftId) { savedId -> folderDraftId = savedId }
                    }
                }, label = { Text("Folder name") }, singleLine = true)
                Row(verticalAlignment = Alignment.CenterVertically) { Checkbox(folderEncrypted, { folderEncrypted = it }); Text("Encrypt and lock folder") }
                if (folderEncrypted) {
                    Text("Lock method")
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = folderAuthMethod == "PIN", onClick = { folderAuthMethod = "PIN" }, label = { Text("PIN") })
                        FilterChip(selected = folderAuthMethod == "PASSWORD", onClick = { folderAuthMethod = "PASSWORD" }, label = { Text("Password") })
                    }
                    OutlinedTextField(folderPassword, { value -> folderPassword = if (folderAuthMethod == "PIN") value.filter(Char::isDigit) else value }, label = { Text(if (folderAuthMethod == "PIN") "Folder PIN (4+ digits)" else "Folder password (8+ characters)") }, singleLine = true)
                    Text("Biometric unlock is not enabled for encrypted folders yet; it requires a device-keystore-backed folder key.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            } },
            confirmButton = { TextButton(enabled = folderName.isNotBlank() && (!folderEncrypted || folderPassword.length >= if (folderAuthMethod == "PIN") 4 else 8), onClick = {
                folderDraftSaveJob?.cancel()
                vm.createFolder(folderName, folderEncrypted, if (folderEncrypted) folderPassword else null, folderAuthMethod, folderDraftId)
                folderDialog = false; folderName = ""; folderPassword = ""; folderEncrypted = false; folderAuthMethod = "PASSWORD"; folderDraftId = 0L
            }) { Text("Create") } },
            dismissButton = { TextButton(onClick = { folderDraftSaveJob?.cancel(); if (folderName.isNotBlank()) vm.saveFolderDraft(folderName, folderDraftId) {}; folderDialog = false; folderName = ""; folderPassword = ""; folderDraftId = 0L; folderEncrypted = false; folderAuthMethod = "PASSWORD" }) { Text("Cancel") } }
        )
        if (folderUnlockDialog && folderUnlockTarget != null) AlertDialog(
            onDismissRequest = { folderUnlockDialog = false }, title = { Text("Unlock folder") },
            text = { OutlinedTextField(folderPassword, { folderPassword = it }, label = { Text(if (folderUnlockTarget?.authMethod == "PIN") "Folder PIN" else "Folder password") }, singleLine = true) },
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
            confirmButton = { TextButton(enabled = folders.firstOrNull { it.id == bulkTargetFolder }?.let { !it.encrypted || bulkFolderPassword.length >= if (it.authMethod == "PIN") 4 else 8 } != false, onClick = {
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
        if (deleteFolderTarget != null) AlertDialog(
            onDismissRequest = { deleteFolderTarget = null }, title = { Text("Delete folder") },
            text = { Column { Text("Delete ${deleteFolderTarget!!.name}?"); Row(verticalAlignment = Alignment.CenterVertically) { Checkbox(deleteFolderContents, { deleteFolderContents = it }); Text("Also delete all notes inside") } } },
            confirmButton = { TextButton(onClick = {
                val target = deleteFolderTarget!!
                if (prefs.getString("App Lock_method", null) == null) {
                    backupMessage = "Set up App Lock before deleting folders."
                } else {
                    pendingDeleteFolderIds = setOf(target.id)
                    bulkFolderDeleteContents = deleteFolderContents || target.encrypted
                    unlockTarget = "Delete Folders"
                    unlockInput = ""
                }
                if (selectedFolder == target.id) selectedFolder = null
                unlockedFolderPasswords.remove(target.id); vm.forgetFolderPassword(target.id)
                deleteFolderTarget = null; deleteFolderContents = false
            }) { Text("Delete") } },
            dismissButton = { TextButton(onClick = { deleteFolderTarget = null }) { Text("Cancel") } }
        )
        if (bulkEncryptFoldersDialog) AlertDialog(
            onDismissRequest = { bulkEncryptFoldersDialog = false; bulkEncryptPassword = "" },
            title = { Text("Encrypt selected folders") },
            text = { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Unencrypted selected folders will be encrypted. Existing encrypted folders are left unchanged.")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = bulkEncryptMethod == "PIN", onClick = { bulkEncryptMethod = "PIN"; bulkEncryptPassword = "" }, label = { Text("PIN") })
                    FilterChip(selected = bulkEncryptMethod == "PASSWORD", onClick = { bulkEncryptMethod = "PASSWORD"; bulkEncryptPassword = "" }, label = { Text("Password") })
                }
                OutlinedTextField(bulkEncryptPassword, { value -> bulkEncryptPassword = if (bulkEncryptMethod == "PIN") value.filter(Char::isDigit) else value }, label = { Text(if (bulkEncryptMethod == "PIN") "PIN (4+ digits)" else "Password (8+ characters)") }, singleLine = true)
            } },
            confirmButton = { TextButton(enabled = bulkEncryptPassword.length >= if (bulkEncryptMethod == "PIN") 4 else 8, onClick = {
                vm.encryptFolders(selectedFolderIds, bulkEncryptPassword, bulkEncryptMethod)
                selectedFolderIds = emptySet(); bulkEncryptPassword = ""; bulkEncryptFoldersDialog = false
            }) { Text("Encrypt") } },
            dismissButton = { TextButton(onClick = { bulkEncryptFoldersDialog = false; bulkEncryptPassword = "" }) { Text("Cancel") } }
        )
        if (bulkDeleteFoldersDialog) AlertDialog(
            onDismissRequest = { bulkDeleteFoldersDialog = false; bulkFolderDeleteContents = false },
            title = { Text("Delete selected folders?") },
            text = { Column { Text("This action requires authentication."); Row(verticalAlignment = Alignment.CenterVertically) { Checkbox(bulkFolderDeleteContents, { bulkFolderDeleteContents = it }); Text("Also delete notes inside selected folders") } } },
            confirmButton = { TextButton(onClick = { if (prefs.getString("App Lock_method", null) == null) backupMessage = "Set up App Lock before deleting folders." else { pendingDeleteFolderIds = selectedFolderIds; unlockTarget = "Delete Folders"; unlockInput = ""; bulkDeleteFoldersDialog = false } }) { Text("Authenticate") } },
            dismissButton = { TextButton(onClick = { bulkDeleteFoldersDialog = false }) { Text("Cancel") } }
        )
        if (unlockTarget == "Delete Folders") AuthGateDialog("Authenticate to delete folders?", prefs.getString("App Lock_method", "PIN") ?: "PIN", unlockInput, { unlockInput = it },
            onUnlock = { supplied ->
                val method = prefs.getString("App Lock_method", "PIN") ?: "PIN"
                val stored = prefs.getString("App Lock_credential", null)
                if (method == "BIOMETRIC" || (stored != null && CredentialHasher.verify(supplied.toCharArray(), stored))) {
                    (folders + hiddenFolders).filter { it.id in pendingDeleteFolderIds }.forEach { folder -> vm.deleteFolder(folder, bulkFolderDeleteContents || folder.encrypted); vm.forgetFolderPassword(folder.id); unlockedFolderPasswords.remove(folder.id) }
                    if (selectedFolder?.let { it in pendingDeleteFolderIds } == true) selectedFolder = null
                    selectedFolderIds = emptySet(); pendingDeleteFolderIds = emptySet(); unlockTarget = null; unlockInput = ""; bulkFolderDeleteContents = false
                } else backupMessage = "Incorrect PIN or password."
            }, onBiometric = { success -> if (success) {
                (folders + hiddenFolders).filter { it.id in pendingDeleteFolderIds }.forEach { folder -> vm.deleteFolder(folder, bulkFolderDeleteContents || folder.encrypted); vm.forgetFolderPassword(folder.id); unlockedFolderPasswords.remove(folder.id) }
                if (selectedFolder?.let { it in pendingDeleteFolderIds } == true) selectedFolder = null
                selectedFolderIds = emptySet(); pendingDeleteFolderIds = emptySet(); unlockTarget = null; bulkFolderDeleteContents = false
            } })
        if (showDeleteAll) AlertDialog(
            onDismissRequest = { showDeleteAll = false; dangerousAction = null },
            title = { Text(when (dangerousAction) { "SELECTED" -> "Delete selected notes?"; "PURGE" -> "Delete note permanently?"; else -> "Delete all notes and folders?" }) },
            text = { Text(if (dangerousAction == "PURGE") "This note will be permanently removed. This action requires authentication." else "This action requires authentication. All selected or stored notes and folders will be deleted.") },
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
                    else if (dangerousAction == "PURGE") pendingDeleteIds.forEach { id -> notes.firstOrNull { it.id == id }?.let { vm.purge(it) } }
                    else vm.deleteAll()
                    vm.selectedIds = emptySet(); pendingDeleteIds = emptySet(); dangerousAction = null; unlockTarget = null; unlockInput = ""
                } else backupMessage = "Incorrect PIN or password."
            }, onBiometric = { success -> if (success) { if (dangerousAction == "SELECTED") pendingDeleteIds.forEach { id -> notes.firstOrNull { it.id == id }?.let { vm.delete(it) } } else if (dangerousAction == "PURGE") pendingDeleteIds.forEach { id -> notes.firstOrNull { it.id == id }?.let { vm.purge(it) } } else vm.deleteAll(); vm.selectedIds = emptySet(); pendingDeleteIds = emptySet(); dangerousAction = null; unlockTarget = null } })
        if (pinTarget != null) androidx.compose.ui.window.Dialog(onDismissRequest = { pinTarget = null }) {
            Card(shape = RoundedCornerShape(26.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Pin note", style = MaterialTheme.typography.headlineSmall)
                    Text("Choose where this note should appear.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Surface(Modifier.fillMaxWidth().clickable { vm.pinToTop(pinTarget!!, !pinTarget!!.pinnedToTop); pinTarget = null }, shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surfaceVariant) {
                        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) { Icon(Icons.Default.PushPin, null); Spacer(Modifier.width(12.dp)); Column { Text(if (pinTarget!!.pinnedToTop) "Unpin from top" else "Pin to top", fontWeight = FontWeight.SemiBold); Text("Keep this note above the regular list", style = MaterialTheme.typography.bodySmall) } }
                    }
                    Surface(Modifier.fillMaxWidth().clickable { if (!pinTarget!!.pinned) vm.pin(pinTarget!!); pinTarget = null }, shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surfaceVariant) {
                        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) { Icon(Icons.Default.NotificationsActive, null); Spacer(Modifier.width(12.dp)); Column { Text(if (pinTarget!!.pinned) "Already in notification bar" else "Pin in notification bar", fontWeight = FontWeight.SemiBold); Text("Show a separate persistent note notification", style = MaterialTheme.typography.bodySmall) } }
                    }
                    Surface(Modifier.fillMaxWidth().clickable { if (!pinTarget!!.pinned) vm.pin(pinTarget!!); vm.pinToTop(pinTarget!!, true); pinTarget = null }, shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surfaceVariant) {
                        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) { Icon(Icons.Default.PushPin, null); Spacer(Modifier.width(12.dp)); Column { Text("Pin in both places", fontWeight = FontWeight.SemiBold); Text("Show at the top and in the notification bar", style = MaterialTheme.typography.bodySmall) } }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) { TextButton(onClick = { pinTarget = null }) { Text("Cancel") } }
                }
            }
        }
        if (numberTarget != null) AlertDialog(
            onDismissRequest = { numberTarget = null }, title = { Text("Assign note number") },
            text = { OutlinedTextField(numberInput, { numberInput = it.filter(Char::isDigit) }, label = { Text("Position") }, singleLine = true) },
            confirmButton = { TextButton(enabled = (numberInput.toIntOrNull() ?: 0) > 0, onClick = { vm.assignNoteNumber(numberTarget!!.id, numberInput.toInt()); numberTarget = null }) { Text("Apply") } },
            dismissButton = { TextButton(onClick = { numberTarget = null }) { Text("Cancel") } }
        )
        if (folderNumberTarget != null) AlertDialog(
            onDismissRequest = { folderNumberTarget = null }, title = { Text("Assign folder number") },
            text = { OutlinedTextField(numberInput, { numberInput = it.filter(Char::isDigit) }, label = { Text("Position") }, singleLine = true) },
            confirmButton = { TextButton(enabled = (numberInput.toIntOrNull() ?: 0) > 0, onClick = { vm.assignFolderNumber(folderNumberTarget!!.id, numberInput.toInt()); folderNumberTarget = null }) { Text("Apply") } },
            dismissButton = { TextButton(onClick = { folderNumberTarget = null }) { Text("Cancel") } }
        )
        if (timerNoteTarget != null || timerFolderTarget != null || bulkTimerNoteIds.isNotEmpty() || bulkTimerFolderIds.isNotEmpty()) AlertDialog(
            onDismissRequest = { timerNoteTarget = null; timerFolderTarget = null; bulkTimerNoteIds = emptySet(); bulkTimerFolderIds = emptySet() },
            title = { Text(if (timerFolderTarget != null || bulkTimerFolderIds.isNotEmpty()) "Folder timer" else "Note timer") },
            text = { Text("Choose what should happen when the timer expires. The schedule survives app closure and device restart.") },
            confirmButton = { Column {
                TextButton(onClick = {
                    val note = timerNoteTarget; val folder = timerFolderTarget
                    pickExpiryDateTime(context) { at ->
                        if (note != null) vm.scheduleNoteExpiry(note.id, at, "HIDE")
                        else if (folder != null) vm.scheduleFolderExpiry(folder.id, at, "HIDE")
                        bulkTimerNoteIds.forEach { id -> vm.scheduleNoteExpiry(id, at, "HIDE") }
                        (folders + hiddenFolders).filter { it.id in bulkTimerFolderIds }.forEach { vm.scheduleFolderExpiry(it.id, at, "HIDE") }
                    }
                    timerNoteTarget = null; timerFolderTarget = null; bulkTimerNoteIds = emptySet(); bulkTimerFolderIds = emptySet()
                }) { Text("Hide on expiry") }
                TextButton(onClick = {
                    val note = timerNoteTarget; val folder = timerFolderTarget
                    pickExpiryDateTime(context) { at ->
                        if (note != null) vm.scheduleNoteExpiry(note.id, at, "DELETE")
                        else if (folder != null) vm.scheduleFolderExpiry(folder.id, at, "DELETE")
                        bulkTimerNoteIds.forEach { id -> vm.scheduleNoteExpiry(id, at, "DELETE") }
                        (folders + hiddenFolders).filter { it.id in bulkTimerFolderIds }.forEach { vm.scheduleFolderExpiry(it.id, at, "DELETE") }
                    }
                    timerNoteTarget = null; timerFolderTarget = null; bulkTimerNoteIds = emptySet(); bulkTimerFolderIds = emptySet()
                }) { Text("Delete on expiry") }
            } },
            dismissButton = { TextButton(onClick = { timerNoteTarget = null; timerFolderTarget = null; bulkTimerNoteIds = emptySet(); bulkTimerFolderIds = emptySet() }) { Text("Cancel") } }
        )
        if (unlockTarget == "Stop Timers") AuthGateDialog("Authenticate to stop all delete timers?", prefs.getString("App Lock_method", "PIN") ?: "PIN", unlockInput, { unlockInput = it },
            onUnlock = { supplied ->
                val method = prefs.getString("App Lock_method", "PIN") ?: "PIN"
                val stored = prefs.getString("App Lock_credential", null)
                if (method == "BIOMETRIC" || (stored != null && CredentialHasher.verify(supplied.toCharArray(), stored))) {
                    vm.stopDeleteTimers { unlockTarget = null; unlockInput = ""; backupMessage = "All scheduled delete timers have been stopped." }
                } else backupMessage = "Incorrect PIN or password."
            }, onBiometric = { success -> if (success) {
                vm.stopDeleteTimers { unlockTarget = null; backupMessage = "All scheduled delete timers have been stopped." }
            } })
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
                Text("FAQ", style = MaterialTheme.typography.titleMedium, modifier = Modifier.fillMaxWidth().clickable { faqDialog = true }.padding(vertical = 8.dp))
                Text("Language", style = MaterialTheme.typography.titleMedium, modifier = Modifier.fillMaxWidth().clickable { languageDialog = true }.padding(vertical = 8.dp))
                Text("About Us", style = MaterialTheme.typography.titleMedium, modifier = Modifier.clickable { settings = false; aboutDialog = true }.padding(vertical = 8.dp))
            }
        }, confirmButton = { TextButton(onClick = { settings = false }) { Text("Done") } })
        if (faqDialog) AlertDialog(
            onDismissRequest = { faqDialog = false }, title = { Text("Frequently asked questions") },
            text = { Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("How are notes stored?", fontWeight = FontWeight.SemiBold)
                Text("Notes are stored locally on this device. Back up important data regularly.")
                Text("What is a draft?", fontWeight = FontWeight.SemiBold)
                Text("A draft is saved automatically while you type. Reopen it from the Notes or Folders list to continue.")
                Text("What happens when a timer expires?", fontWeight = FontWeight.SemiBold)
                Text("Hide removes an item from its normal list. Delete moves a note to Trash or deletes a folder and its contents.")
                Text("Can I recover a backup?", fontWeight = FontWeight.SemiBold)
                Text("Use Import Backup and provide the password if the backup is protected.")
            } },
            confirmButton = { TextButton(onClick = { faqDialog = false }) { Text("Done") } }
        )
        if (languageDialog) AlertDialog(
            onDismissRequest = { languageDialog = false }, title = { Text("Language") },
            text = { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                var languageMenu by remember { mutableStateOf(false) }
                OutlinedButton(onClick = { languageMenu = true }) { Text(if (languageCode == "en") "English" else languageCode) }
                DropdownMenu(expanded = languageMenu, onDismissRequest = { languageMenu = false }) {
                    DropdownMenuItem(text = { Text("English") }, onClick = { languageCode = "en"; prefs.edit().putString("language", "en").apply(); languageMenu = false })
                }
                Text("English is the only translated language in this build.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            } },
            confirmButton = { TextButton(onClick = { languageDialog = false }) { Text("Done") } }
        )
        if (aboutDialog) androidx.compose.ui.window.Dialog(onDismissRequest = { aboutDialog = false }) {
            Card(shape = RoundedCornerShape(28.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("UNIQUE SELECT NOTES", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                    HorizontalDivider()
                    AboutDataBlock("DEVELOPER", "Unique Select")
                    AboutDataBlock("REPOSITORY", "Not configured")
                    AboutDataBlock("LICENSE", "GNU GPL v3.0")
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
@Composable private fun NoteCard(note: Note, page: Page, timeFormat: String, timeZoneId: String, number: Int, onNumberClick: () -> Unit, selected: Boolean, onLongPress: () -> Unit, onEdit: () -> Unit, onPin: () -> Unit, onTimer: () -> Unit, onHide: () -> Unit, onArchive: () -> Unit, onDelete: () -> Unit, onRestore: () -> Unit, onPurge: () -> Unit) {
    Card(Modifier.fillMaxWidth().animateContentSize().combinedClickable(enabled = page != Page.TRASH, onClick = onEdit, onLongClick = onLongPress), shape = RoundedCornerShape(26.dp), colors = CardDefaults.cardColors(containerColor = if (selected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceVariant)) {
        Column(Modifier.padding(16.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = onNumberClick, contentPadding = PaddingValues(horizontal = 5.dp)) { Text(number.toString(), fontWeight = FontWeight.Bold) }
                Text(note.title.ifBlank { note.content.take(44) } + if (note.isDraft) "  ·  DRAFT" else "", Modifier.weight(1f), fontWeight = FontWeight.SemiBold, maxLines = 2)
                if (note.pinnedToTop) Icon(Icons.Default.LocationOn, "Pinned to top", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(19.dp))
                if (note.pinned) Icon(Icons.Default.NotificationsActive, "Pinned in notification bar", tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(19.dp))
            }
            if (note.title.isNotBlank() && note.content.isNotBlank()) {
                Spacer(Modifier.height(8.dp))
                Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surface.copy(alpha = 0.42f)) {
                    Text(note.content, Modifier.padding(10.dp), style = MaterialTheme.typography.bodyMedium, maxLines = 4)
                }
            }
            if (note.expiresAt != null) Text("Timer: ${note.expireAction?.lowercase(Locale.ROOT)} at ${SimpleDateFormat("dd MMM, hh:mm a", Locale.getDefault()).format(Date(note.expiresAt))}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TimestampChip("Created", note.createdAt, timeFormat, timeZoneId, Modifier.weight(1f))
                TimestampChip("Updated", note.updatedAt, timeFormat, timeZoneId, Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
                if (page == Page.TRASH) { IconButton(onClick = onRestore) { Icon(Icons.Default.Restore, "Restore") }; IconButton(onClick = onPurge) { Icon(Icons.Default.DeleteForever, "Delete permanently") } }
                else { IconButton(onClick = onPin) { Icon(Icons.Default.PushPin, if (note.pinned) "Unpin" else "Pin") }; IconButton(onClick = onTimer) { Icon(Icons.Default.Timer, "Set timer") }; IconButton(onClick = onHide) { Icon(Icons.Default.VisibilityOff, "Hide") }; IconButton(onClick = onArchive) { Icon(Icons.Default.Archive, "Archive") }; IconButton(onClick = onDelete) { Icon(Icons.Default.Delete, "Move to trash") } }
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

private fun pickExpiryDateTime(context: Context, onSelected: (Long) -> Unit) {
    val now = java.util.Calendar.getInstance()
    android.app.DatePickerDialog(context, { _, year, month, day ->
        val selected = java.util.Calendar.getInstance().apply { set(year, month, day) }
        android.app.TimePickerDialog(context, { _, hour, minute ->
            selected.set(java.util.Calendar.HOUR_OF_DAY, hour)
            selected.set(java.util.Calendar.MINUTE, minute)
            selected.set(java.util.Calendar.SECOND, 0)
            selected.set(java.util.Calendar.MILLISECOND, 0)
            if (selected.timeInMillis > System.currentTimeMillis()) onSelected(selected.timeInMillis)
        }, now.get(java.util.Calendar.HOUR_OF_DAY), now.get(java.util.Calendar.MINUTE), false).show()
    }, now.get(java.util.Calendar.YEAR), now.get(java.util.Calendar.MONTH), now.get(java.util.Calendar.DAY_OF_MONTH)).show()
}

@Composable private fun AboutDataBlock(label: String, value: String) {
    Surface(color = MaterialTheme.colorScheme.surfaceVariant, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp)) {
            Text("> $label", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold, fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace)
            Text(value, style = MaterialTheme.typography.bodyMedium, fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace)
        }
    }
}

@Composable private fun NoteEditor(
    note: Note?,
    onDismiss: () -> Unit,
    onBackup: (Note) -> Unit,
    onDraftChange: (Note, (Long) -> Unit) -> Unit,
    onPin: (Note) -> Unit,
    onHide: (Note) -> Unit,
    onDelete: (Note) -> Unit,
    onSave: (Note) -> Unit
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var currentNote by remember(note?.id) { mutableStateOf(note) }
    var title by remember(note?.id) { mutableStateOf(note?.title ?: "") }
    var bodyValue by remember(note?.id) { mutableStateOf(TextFieldValue(note?.content ?: "")) }
    val content = bodyValue.text
    var boldAll by remember(note?.id) { mutableStateOf(false) }
    var plainMode by remember(note?.id) { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    var autosaveJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    fun persistDraftNow() {
        autosaveJob?.cancel()
        autosaveJob = null
        val base = currentNote ?: Note(content = "")
        onDraftChange(base.copy(title = title, content = if (boldAll && !(content.startsWith("**") && content.endsWith("**"))) "**$content**" else content, isDraft = true)) { id ->
            currentNote = base.copy(id = id, title = title, content = content, isDraft = true)
        }
    }
    fun queueDraftSave() {
        autosaveJob?.cancel()
        autosaveJob = scope.launch { kotlinx.coroutines.delay(350); autosaveJob = null; persistDraftNow() }
    }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_STOP) persistDraftNow() }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    fun applyMarker(marker: String) {
        val updated = content.lines().joinToString("\n") { if (it.isBlank()) marker else "$marker$it" }
        bodyValue = TextFieldValue(updated, selection = TextRange(updated.length))
        queueDraftSave()
    }
    fun boldSelection() {
        val selection = bodyValue.selection
        if (selection.collapsed) return
        val start = minOf(selection.start, selection.end)
        val end = maxOf(selection.start, selection.end)
        val selected = content.substring(start, end)
        val updated = content.replaceRange(start, end, "**$selected**")
        bodyValue = TextFieldValue(updated, selection = TextRange(start, end + 4))
        queueDraftSave()
    }
    BackHandler { persistDraftNow(); onDismiss() }
    androidx.compose.ui.window.Dialog(
        onDismissRequest = { persistDraftNow(); onDismiss() },
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = true)
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth(0.94f).fillMaxHeight(0.88f),
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.background,
            tonalElevation = 8.dp
        ) {
            Column(Modifier.fillMaxSize().imePadding().padding(horizontal = 16.dp, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(if (currentNote == null || currentNote?.id == 0L) "New Note" else if (currentNote?.isDraft == true) "Draft Note" else "Edit Note", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f))
                    TextButton(onClick = { persistDraftNow(); onDismiss() }) { Text("Cancel") }
                }
                OutlinedTextField(title, { title = it; queueDraftSave() }, Modifier.fillMaxWidth(), label = { Text("Title") }, singleLine = true)
                Spacer(Modifier.height(8.dp))
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("Formatting", Modifier.weight(1f), style = MaterialTheme.typography.labelLarge)
                    Text("Bold all", style = MaterialTheme.typography.labelMedium)
                    Switch(boldAll, { boldAll = it; queueDraftSave() })
                    Spacer(Modifier.width(8.dp))
                    Text("Plain", style = MaterialTheme.typography.labelMedium)
                    Switch(plainMode, { plainMode = it })
                }
                if (!plainMode) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        listOf("Quote" to "> ", "Checklist" to "- [ ] ", "1. 2. 3." to "1. ", "A. B. C." to "A. ").forEach { (label, marker) ->
                            OutlinedButton(onClick = { applyMarker(marker) }, contentPadding = PaddingValues(horizontal = 7.dp, vertical = 4.dp), modifier = Modifier.weight(1f)) { Text(label, maxLines = 1) }
                        }
                        OutlinedButton(onClick = { boldSelection() }, contentPadding = PaddingValues(horizontal = 7.dp, vertical = 4.dp)) { Text("Bold") }
                    }
                }
                OutlinedTextField(
                    bodyValue, { bodyValue = it; queueDraftSave() },
                    Modifier.fillMaxWidth().weight(1f),
                    label = { Text("Note description") },
                    placeholder = { Text("Write your note…") },
                    shape = RoundedCornerShape(18.dp),
                    minLines = 6
                )
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { autosaveJob?.cancel(); onSave((currentNote ?: Note(content = "")).copy(title = title.trim(), content = if (boldAll && !(content.startsWith("**") && content.endsWith("**"))) "**$content**" else content, isDraft = false)) }) { Icon(Icons.Default.Save, "Save") }
                    IconButton(enabled = currentNote?.id?.let { it > 0L } == true, onClick = { currentNote?.let(onPin) }) { Icon(Icons.Default.PushPin, "Pin") }
                    IconButton(enabled = currentNote?.id?.let { it > 0L } == true, onClick = { currentNote?.let(onHide) }) { Icon(Icons.Default.VisibilityOff, "Hide") }
                    IconButton(enabled = currentNote?.id?.let { it > 0L } == true, onClick = { currentNote?.let(onBackup) }) { Icon(Icons.Default.Backup, "Backup") }
                    IconButton(onClick = {
                        val send = android.content.Intent(android.content.Intent.ACTION_SEND).setType("text/plain").putExtra(android.content.Intent.EXTRA_TITLE, title).putExtra(android.content.Intent.EXTRA_TEXT, "$title\n\n$content")
                        context.startActivity(android.content.Intent.createChooser(send, "Share note"))
                    }) { Icon(Icons.Default.Share, "Share") }
                    IconButton(enabled = currentNote?.id?.let { it > 0L } == true, onClick = { currentNote?.let(onDelete) }) { Icon(Icons.Default.Delete, "Delete") }
                    IconButton(onClick = { persistDraftNow(); onDismiss() }) { Icon(Icons.Default.Close, "Cancel") }
                }
            }
        }
    }
}
