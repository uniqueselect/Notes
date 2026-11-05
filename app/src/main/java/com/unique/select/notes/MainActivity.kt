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
import androidx.core.content.FileProvider
import java.io.File
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.Image
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.ExperimentalFoundationApi
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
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
        lifecycleScope.launch(Dispatchers.IO) {
            val migrationPrefs = getSharedPreferences("unique_select_settings", Context.MODE_PRIVATE)
            if (!migrationPrefs.getBoolean("attachment_encryption_migrated_v16", false)) {
                runCatching { com.unique.select.notes.attachments.AttachmentStorage.migrateLegacyFiles(applicationContext) }
                    .onSuccess { migrationPrefs.edit().putBoolean("attachment_encryption_migrated_v16", true).apply() }
                    .onFailure { android.util.Log.e("UniqueSelectNotes", "Attachment encryption migration failed", it) }
            }
        }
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
    val archivedFolders = repo.archivedFolders?.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val trashFolders = repo.trashFolders?.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    init { viewModelScope.launch(Dispatchers.IO) { runCatching { repo.normalizeOrderNumbers() }; runCatching { repo.startNotifications(app) } } }
    fun saveDraft(note: Note, password: String? = null, noteCredential: String? = null, onSaved: (Long) -> Unit = {}) = viewModelScope.launch(Dispatchers.IO) {
        val result = runCatching { repo.saveDraft(note, password?.toCharArray(), noteCredential?.toCharArray()) }
        result.onFailure { android.util.Log.e("UniqueSelectNotes", "Unable to autosave draft", it) }
        result.getOrNull()?.let { savedId -> kotlinx.coroutines.withContext(Dispatchers.Main) { onSaved(savedId) } }
    }
    fun save(note: Note, noteCredential: String? = null) = viewModelScope.launch(Dispatchers.IO) {
        runCatching { repo.save(note, noteCredential?.toCharArray()); NoteNotifications.refreshPinned(app, repo) }
            .onFailure { android.util.Log.e("UniqueSelectNotes", "Unable to save note", it) }
    }
    fun pin(note: Note) = viewModelScope.launch { repo.pin(note); NoteNotifications.refreshPinned(app, repo) }
    fun pinToTop(note: Note, enabled: Boolean) = viewModelScope.launch { repo.pinToTop(note, enabled) }
    fun assignNoteNumber(id: Long, number: Int) = viewModelScope.launch { repo.assignNoteNumber(id, number) }
    fun assignFolderNumber(id: Long, number: Int) = viewModelScope.launch { repo.assignFolderNumber(id, number) }
    fun assignPinnedNoteOrder(id: Long, number: Int) = viewModelScope.launch { repo.assignPinnedNoteOrder(id, number) }
    fun assignPinnedFolderOrder(id: Long, number: Int) = viewModelScope.launch { repo.assignPinnedFolderOrder(id, number) }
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
    fun restore(note: Note) = viewModelScope.launch { repo.restore(note); NoteNotifications.refreshPinned(app, repo) }
    fun restoreToArchive(note: Note) = viewModelScope.launch { repo.restoreToArchive(note); NoteNotifications.refreshPinned(app, repo) }
    fun purge(note: Note) = viewModelScope.launch { repo.forgetNoteKey(note.id); repo.permanentlyDelete(note); app.getSystemService(android.app.NotificationManager::class.java).let { NoteNotifications.cancelNote(it, note.id) } }
    fun saveFolderDraft(name: String, draftId: Long = 0L, coverImagePath: String? = null, parentFolderId: Long? = null, onSaved: (Long) -> Unit = {}) = viewModelScope.launch {
        runCatching { repo.saveFolderDraft(name, draftId, coverImagePath, parentFolderId) }.onSuccess { onSaved(it); NoteNotifications.refreshPinned(app, repo) }
            .onFailure { android.util.Log.e("UniqueSelectNotes", "Unable to autosave folder draft", it) }
    }
    fun createFolder(name: String, encrypted: Boolean, password: String?, authMethod: String = "PASSWORD", draftId: Long = 0L, coverImagePath: String? = null, parentFolderId: Long? = null) = viewModelScope.launch(Dispatchers.IO) {
        val salt = if (encrypted) com.unique.select.notes.security.FolderCrypto.newSalt() else null
        val hash = if (encrypted && password != null) CredentialHasher.encode(password.toCharArray()) else null
        repo.createFolder(name, encrypted, hash, salt, authMethod, draftId, coverImagePath, parentFolderId)
        NoteNotifications.refreshPinned(app, repo)
    }
    fun moveToFolder(ids: List<Long>, folderId: Long?, password: String? = null, onResult: (String?) -> Unit = {}) = viewModelScope.launch(Dispatchers.IO) {
        val result = runCatching { repo.moveToFolder(ids, folderId, password?.toCharArray()) }
        kotlinx.coroutines.withContext(Dispatchers.Main) {
            if (result.isSuccess) selectedIds = emptySet()
            onResult(result.exceptionOrNull()?.message)
        }
    }
    fun rememberFolderPassword(folderId: Long, password: String) = repo.rememberFolderPassword(folderId, password.toCharArray())
    fun forgetFolderPassword(folderId: Long) = repo.forgetFolderPassword(folderId)
    fun rememberFolderKey(folderId: Long, key: javax.crypto.spec.SecretKeySpec) = repo.rememberFolderKey(folderId, key)
    fun rememberNoteKey(noteId: Long, key: javax.crypto.spec.SecretKeySpec) = repo.rememberNoteKey(noteId, key)
    fun forgetNoteKey(noteId: Long) = repo.forgetNoteKey(noteId)
    fun setNoteBiometricKey(noteId: Long, wrappedKey: String, alias: String) = viewModelScope.launch(Dispatchers.IO) { repo.setNoteBiometricKey(noteId, wrappedKey, alias) }
    fun setFolderBiometricKey(folderId: Long, wrappedKey: String, alias: String) = viewModelScope.launch(Dispatchers.IO) { repo.setFolderBiometricKey(folderId, wrappedKey, alias) }
    fun moveFolderToParent(folderId: Long, parentFolderId: Long?, onResult: (String?) -> Unit = {}) = viewModelScope.launch(Dispatchers.IO) {
        val result = runCatching { repo.moveFolderToParent(folderId, parentFolderId); NoteNotifications.refreshPinned(app, repo) }
        kotlinx.coroutines.withContext(Dispatchers.Main) { onResult(result.exceptionOrNull()?.message) }
    }
    fun toggleFolderPin(folder: NoteFolder) = viewModelScope.launch { repo.toggleFolderPin(folder); NoteNotifications.refreshPinned(app, repo) }
    fun setFolderNotificationPin(folder: NoteFolder, pinned: Boolean) = viewModelScope.launch { repo.setFolderNotificationPin(folder, pinned); NoteNotifications.refreshPinned(app, repo) }
    fun hideFolder(folder: NoteFolder, hidden: Boolean) = viewModelScope.launch { repo.hideFolder(folder, hidden); NoteNotifications.refreshPinned(app, repo) }
    fun archiveFolder(folder: NoteFolder) = viewModelScope.launch { repo.archiveFolder(folder); NoteNotifications.refreshPinned(app, repo) }
    fun trashFolder(folder: NoteFolder) = viewModelScope.launch { repo.moveFolderToTrash(folder); NoteNotifications.refreshPinned(app, repo) }
    fun restoreFolder(folder: NoteFolder) = viewModelScope.launch { repo.restoreFolder(folder); NoteNotifications.refreshPinned(app, repo) }
    fun purgeFolder(folder: NoteFolder) = viewModelScope.launch(Dispatchers.IO) {
        runCatching {
            repo.allForBackup().filter { it.folderId == folder.id && it.isProtected }.forEach { com.unique.select.notes.security.BiometricFolderKey.deleteNote(it.id); repo.forgetNoteKey(it.id) }
            com.unique.select.notes.security.BiometricFolderKey.delete(folder.id)
            repo.permanentlyDeleteFolder(folder)
            NoteNotifications.refreshPinned(app, repo)
        }
            .onFailure { android.util.Log.e("UniqueSelectNotes", "Unable to permanently delete folder", it) }
    }
    fun encryptFolders(ids: Set<Long>, credential: String, method: String) = viewModelScope.launch(Dispatchers.IO) { repo.encryptFolders(ids, credential.toCharArray(), method) }
    fun deleteFolder(folder: NoteFolder, deleteContents: Boolean) = viewModelScope.launch {
        if (deleteContents) repo.allForBackup().filter { it.folderId == folder.id }.forEach { note -> app.getSystemService(android.app.NotificationManager::class.java).let { manager -> NoteNotifications.cancelNote(manager, note.id) } }
        repo.deleteFolder(folder, deleteContents)
    }
    fun deleteAll() = viewModelScope.launch(Dispatchers.IO) {
        val allNotes = repo.allForBackup()
        allNotes.forEach { note ->
            app.getSystemService(android.app.NotificationManager::class.java).let { NoteNotifications.cancelNote(it, note.id) }
            if (note.isProtected) com.unique.select.notes.security.BiometricFolderKey.deleteNote(note.id)
            repo.forgetNoteKey(note.id)
        }
        repo.allFolders().forEach { com.unique.select.notes.security.BiometricFolderKey.delete(it.id); repo.forgetFolderPassword(it.id) }
        repo.deleteAllNotes()
        NoteNotifications.refreshPinned(app, repo)
    }
    var selectedIds by mutableStateOf<Set<Long>>(emptySet())
    fun backup() = viewModelScope.launch { BackupManager.createInternal(app, repo) }
    fun export(uri: android.net.Uri, password: CharArray? = null) = viewModelScope.launch { BackupManager.writeToUri(app, uri, repo, password) }
    fun import(json: String, password: CharArray? = null) = viewModelScope.launch { runCatching { repo.import(BackupManager.parse(json, password)) } }
    class Factory(private val app: android.app.Application) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST") override fun <T : ViewModel> create(modelClass: Class<T>): T = NotesViewModel(NoteRepository(NotesDatabase.get(app).noteDao(), NotesDatabase.get(app).folderDao(), NotesDatabase.get(app)), app) as T
    }
}

private enum class Page { NOTES, PROTECTED_NOTES, FOLDERS, PROTECTED_FOLDERS, FOLDER_CONTENT, HIDDEN, HIDDEN_FOLDERS, PROTECTED_HIDDEN_FOLDERS, ARCHIVE, ARCHIVE_FOLDERS, PROTECTED_ARCHIVE_FOLDERS, TRASH, TRASH_FOLDERS, PROTECTED_TRASH_FOLDERS }
private enum class ThemeMode { LIGHT, DARK }

private fun decryptProtectedNote(note: Note, key: javax.crypto.spec.SecretKeySpec?): Note {
    if (!note.isProtected) return note
    if (key == null) return note.copy(title = "Protected note", content = "Unlock to view", imagePath = null)
    return runCatching { note.copy(title = com.unique.select.notes.security.FolderCrypto.decrypt(note.title, key), content = com.unique.select.notes.security.FolderCrypto.decrypt(note.content, key)) }
        .getOrElse { note.copy(title = "Protected note", content = "Unlock to view", imagePath = null) }
}
private enum class AuthMethod { PIN, PASSWORD, BIOMETRIC }

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun UniqueSelectNotesApp(vm: NotesViewModel) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val incomingUri = remember {
        val activityIntent = (context as? android.app.Activity)?.intent
        if (activityIntent?.action == android.content.Intent.ACTION_SEND) {
            @Suppress("DEPRECATION")
            activityIntent.getParcelableExtra<android.net.Uri>(android.content.Intent.EXTRA_STREAM)
        } else if (activityIntent?.action == android.content.Intent.ACTION_SEND_MULTIPLE) {
            @Suppress("DEPRECATION")
            activityIntent.getParcelableArrayListExtra<android.net.Uri>(android.content.Intent.EXTRA_STREAM)?.firstOrNull()
        } else null
    }
    val prefs = remember { context.getSharedPreferences("unique_select_settings", Context.MODE_PRIVATE) }
    val appLockConfigured = prefs.getBoolean("app_lock", false) && prefs.getString("App Lock_method", null) != null
    val hiddenLockConfigured = prefs.getBoolean("hidden_lock", false) && prefs.getString("Hidden Lock_method", null) != null
    val destructiveAuthAvailable = appLockConfigured || hiddenLockConfigured
    val destructiveAuthMethod = if (appLockConfigured) prefs.getString("App Lock_method", "PIN") ?: "PIN" else prefs.getString("Hidden Lock_method", "PIN") ?: "PIN"
    val destructiveAuthCredential = if (appLockConfigured) prefs.getString("App Lock_credential", null) else prefs.getString("Hidden Lock_credential", null)
    var theme by remember { mutableStateOf(ThemeMode.valueOf(prefs.getString("theme", "DARK") ?: "DARK")) }
    var page by remember { mutableStateOf(Page.NOTES) }
    var query by remember { mutableStateOf("") }
    var editor by remember { mutableStateOf<Note?>(null) }
    var showEditor by remember { mutableStateOf(false) }
    var settings by remember { mutableStateOf(false) }
    var managePinnedDialog by remember { mutableStateOf(false) }
    var pinnedManagerMode by remember { mutableStateOf("NOTES") }
    var pinnedNumberNoteTarget by remember { mutableStateOf<Note?>(null) }
    var pinnedNumberFolderTarget by remember { mutableStateOf<NoteFolder?>(null) }
    var aboutDialog by remember { mutableStateOf(false) }
    var faqDialog by remember { mutableStateOf(false) }
    var languageDialog by remember { mutableStateOf(false) }
    var languageCode by remember { mutableStateOf(prefs.getString("language", "en") ?: "en") }
    var unlockTarget by remember { mutableStateOf<String?>(if (prefs.getBoolean("app_lock", false)) "App Lock" else null) }
    var goToHiddenFoldersAfterUnlock by remember { mutableStateOf(false) }
    var goToProtectedFoldersAfterUnlock by remember { mutableStateOf(false) }
    var folderUnlockReturnPage by remember { mutableStateOf<Page?>(null) }
    var unlockInput by remember { mutableStateOf("") }
    var appUnlocked by remember { mutableStateOf(!prefs.getBoolean("app_lock", false) || (prefs.getString("App Lock_method", null) != "BIOMETRIC" && prefs.getString("App Lock_credential", null) == null)) }
    var appearance by remember { mutableStateOf(false) }
    var backupMessage by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(incomingUri) {
        val uri = incomingUri ?: return@LaunchedEffect
        runCatching {
            val mime = context.contentResolver.getType(uri).orEmpty()
            if (mime.startsWith("image/")) {
                val path = kotlinx.coroutines.withContext(Dispatchers.IO) { com.unique.select.notes.attachments.AttachmentStorage.saveNormalizedImage(context, uri, "shared-image") }
                editor = Note(content = "", imagePath = path)
            } else {
                val file = kotlinx.coroutines.withContext(Dispatchers.IO) { com.unique.select.notes.attachments.AttachmentStorage.saveFile(context, uri, "shared-file") }
                editor = Note(content = "", fileAttachmentPath = file.path, fileAttachmentName = file.name, fileAttachmentMimeType = file.mimeType)
            }
            showEditor = true
            (context as? android.app.Activity)?.intent = android.content.Intent()
        }.onFailure { android.util.Log.e("UniqueSelectNotes", "Incoming attachment could not be opened", it); backupMessage = "Could not attach the shared file: ${it.message}" }
    }
    fun beginDestructiveAuthentication(target: String) {
        if (!destructiveAuthAvailable) backupMessage = "Set up App Lock or Hidden Lock before this destructive action."
        else { unlockTarget = target; unlockInput = "" }
    }
    var securityTarget by remember { mutableStateOf<String?>(null) }
    var authDialog by remember { mutableStateOf(false) }
    var authMethod by remember { mutableStateOf(AuthMethod.PIN) }
    var credential by remember { mutableStateOf("") }
    var appLockEnabled by remember { mutableStateOf(prefs.getBoolean("app_lock", false)) }
    var hiddenLockEnabled by remember { mutableStateOf(prefs.getBoolean("hidden_lock", false)) }
    var selectedFolder by remember { mutableStateOf<Long?>(null) }
    var folderContentReturnPage by remember { mutableStateOf(Page.FOLDERS) }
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
    var timeZoneQuery by remember { mutableStateOf("") }
    var stickyNotification by remember { mutableStateOf(prefs.getBoolean("sticky_notification", true)) }
    var deleteRequiresAuth by remember { mutableStateOf(prefs.getBoolean("delete_requires_auth", false)) }
    var timerLockEnabled by remember { mutableStateOf(prefs.getBoolean("destructive_timer_lock", false)) }
    var pendingTimerAction by remember { mutableStateOf<String?>(null) }
    var showDrafts by remember { mutableStateOf(false) }
    var displayFormat by remember { mutableStateOf(prefs.getString("display_format", prefs.getString("folder_display_mode", "LIST")) ?: "LIST") }
    var displayMenu by remember { mutableStateOf(false) }
    var sortMode by remember { mutableStateOf(prefs.getString("sort_mode", "NEWEST") ?: "NEWEST") }
    var folderDialog by remember { mutableStateOf(false) }
    var folderName by remember { mutableStateOf("") }
    var folderCoverPath by remember { mutableStateOf<String?>(null) }
    var folderDraftId by remember { mutableStateOf(0L) }
    var folderParentId by remember { mutableStateOf<Long?>(null) }
    var showAddInsideFolderDialog by remember { mutableStateOf(false) }
    var folderDraftSaveJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    val uiScope = rememberCoroutineScope()
    val folderImagePicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) uiScope.launch(Dispatchers.IO) {
            runCatching { com.unique.select.notes.attachments.AttachmentStorage.saveNormalizedImage(context, uri, "folder") }
                .onSuccess { path -> kotlinx.coroutines.withContext(Dispatchers.Main) { folderCoverPath = path; if (folderName.isNotBlank()) vm.saveFolderDraft(folderName, folderDraftId, path, folderParentId) { folderDraftId = it } } }
                .onFailure { error -> android.util.Log.e("UniqueSelectNotes", "Folder image attachment failed", error) }
        }
    }
    var folderEncrypted by remember { mutableStateOf(false) }
    var folderPassword by remember { mutableStateOf("") }
    var folderAuthMethod by remember { mutableStateOf("PASSWORD") }
    var showDeleteAll by remember { mutableStateOf((context as? android.app.Activity)?.intent?.getBooleanExtra("confirm_delete_all", false) == true) }
    var bulkFolderDialog by remember { mutableStateOf(false) }
    var moveFolderTarget by remember { mutableStateOf<NoteFolder?>(null) }
    var moveFolderParentId by remember { mutableStateOf<Long?>(null) }
    var moveFolderDialog by remember { mutableStateOf(false) }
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
    val unlockedFolderKeys = remember { androidx.compose.runtime.mutableStateMapOf<Long, javax.crypto.spec.SecretKeySpec>() }
    val unlockedNoteKeys = remember { androidx.compose.runtime.mutableStateMapOf<Long, javax.crypto.spec.SecretKeySpec>() }
    var noteUnlockTarget by remember { mutableStateOf<Note?>(null) }
    var noteUnlockDialog by remember { mutableStateOf(false) }
    var noteUnlockPassword by remember { mutableStateOf("") }
    var pendingMoveNoteId by remember { mutableStateOf<Long?>(null) }
    val folders = vm.folders?.collectAsState()?.value.orEmpty()
    val hiddenFolders = vm.hiddenFolders?.collectAsState()?.value.orEmpty()
    val archivedFolders = vm.archivedFolders?.collectAsState()?.value.orEmpty()
    val trashFolders = vm.trashFolders?.collectAsState()?.value.orEmpty()
    val allActiveNotes by vm.notes.collectAsState()
    val allHiddenNotes by vm.hidden.collectAsState()
    val allArchivedNotes by vm.archived.collectAsState()
    val allTrashNotes by vm.trash.collectAsState()
    val allNotesForProtection = allActiveNotes + allHiddenNotes + allArchivedNotes + allTrashNotes
    fun requestMoveNote(note: Note) {
        pendingMoveNoteId = note.id
        if (note.isProtected && !unlockedNoteKeys.containsKey(note.id)) {
            noteUnlockTarget = note; noteUnlockPassword = ""; noteUnlockDialog = true
            return
        }
        val sourceFolder = (folders + hiddenFolders + archivedFolders + trashFolders).firstOrNull { it.id == note.folderId }
        if (note.encrypted && sourceFolder?.encrypted == true && !unlockedFolderPasswords.containsKey(sourceFolder.id) && !unlockedFolderKeys.containsKey(sourceFolder.id)) {
            folderUnlockTarget = sourceFolder; folderUnlockReturnPage = page; folderPassword = ""; folderUnlockDialog = true
            return
        }
        vm.selectedIds = setOf(note.id)
        bulkTargetFolder = null
        bulkFolderDialog = true
        pendingMoveNoteId = null
    }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) {
                folderDraftSaveJob?.cancel()
                if (folderName.isNotBlank()) vm.saveFolderDraft(folderName, folderDraftId, folderCoverPath, folderParentId) { folderDraftId = it }
                if (!showEditor) {
                    (unlockedFolderPasswords.keys + unlockedFolderKeys.keys).toSet().forEach { vm.forgetFolderPassword(it) }
                    unlockedFolderPasswords.clear()
                    unlockedFolderKeys.clear()
                    unlockedNoteKeys.keys.toList().forEach { vm.forgetNoteKey(it) }
                    unlockedNoteKeys.clear()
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
    LaunchedEffect(page, selectedFolder) { showDrafts = false }
    val notes by when(page) {
        Page.NOTES, Page.PROTECTED_NOTES, Page.FOLDERS, Page.PROTECTED_FOLDERS -> vm.notes.collectAsState()
        Page.FOLDER_CONTENT -> when (folderContentReturnPage) {
            Page.HIDDEN, Page.HIDDEN_FOLDERS, Page.PROTECTED_HIDDEN_FOLDERS -> vm.hidden.collectAsState()
            Page.ARCHIVE, Page.ARCHIVE_FOLDERS, Page.PROTECTED_ARCHIVE_FOLDERS -> vm.archived.collectAsState()
            Page.TRASH, Page.TRASH_FOLDERS, Page.PROTECTED_TRASH_FOLDERS -> vm.trash.collectAsState()
            else -> vm.notes.collectAsState()
        }
        Page.HIDDEN, Page.HIDDEN_FOLDERS, Page.PROTECTED_HIDDEN_FOLDERS -> vm.hidden.collectAsState()
        Page.ARCHIVE, Page.ARCHIVE_FOLDERS, Page.PROTECTED_ARCHIVE_FOLDERS -> vm.archived.collectAsState()
        Page.TRASH, Page.TRASH_FOLDERS, Page.PROTECTED_TRASH_FOLDERS -> vm.trash.collectAsState()
    }
    BackHandler(enabled = unlockTarget == "Hidden Lock" || unlockTarget == "Delete Notes" || unlockTarget == "Delete Folders" || unlockTarget == "Stop Timers" || showEditor || settings || appearance || aboutDialog || faqDialog || languageDialog || folderUnlockDialog || noteUnlockDialog || managePinnedDialog || showAddInsideFolderDialog || folderDialog || selectedFolder != null) {
        when {
            unlockTarget == "Hidden Lock" -> { unlockTarget = null; unlockInput = ""; goToHiddenFoldersAfterUnlock = false; goToProtectedFoldersAfterUnlock = false }
            unlockTarget == "Delete Notes" -> { unlockTarget = null; unlockInput = ""; pendingDeleteIds = emptySet(); dangerousAction = null }
            unlockTarget == "Delete Folders" -> { unlockTarget = null; unlockInput = ""; pendingDeleteFolderIds = emptySet() }
            unlockTarget == "Stop Timers" -> { unlockTarget = null; unlockInput = "" }
            folderUnlockDialog -> { folderUnlockDialog = false; folderUnlockTarget = null; folderUnlockReturnPage = null; folderPassword = "" }
            noteUnlockDialog -> { noteUnlockDialog = false; noteUnlockTarget = null; noteUnlockPassword = "" }
            managePinnedDialog -> managePinnedDialog = false
            showAddInsideFolderDialog -> showAddInsideFolderDialog = false
            folderDialog -> { folderDraftSaveJob?.cancel(); if (folderName.isNotBlank()) vm.saveFolderDraft(folderName, folderDraftId, folderCoverPath, folderParentId) {}; folderDialog = false; folderName = ""; folderPassword = ""; folderDraftId = 0L; folderCoverPath = null; folderParentId = null }
            showEditor -> showEditor = false
            settings -> settings = false
            appearance -> appearance = false
            aboutDialog -> aboutDialog = false
            faqDialog -> faqDialog = false
            languageDialog -> languageDialog = false
            selectedFolder != null -> {
                val parent = (folders + hiddenFolders + archivedFolders + trashFolders).firstOrNull { it.id == selectedFolder }?.parentFolderId
                selectedFolder = parent
                if (parent == null) { page = if (page == Page.FOLDER_CONTENT) folderContentReturnPage else when (page) { Page.HIDDEN, Page.ARCHIVE, Page.TRASH -> page; else -> Page.FOLDERS }; folderContentReturnPage = Page.FOLDERS }
            }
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
                            DropdownMenuItem(text = { Text("Export backup") }, onClick = { menu = false; launchExportActivity(context, protectedDefault = allNotesForProtection.any { it.isProtected || it.encrypted } || (folders + hiddenFolders + archivedFolders + trashFolders).any { it.encrypted }, shareMode = false) })
                            DropdownMenuItem(text = { Text("Import backup") }, onClick = { menu = false; context.startActivity(android.content.Intent(context, com.unique.select.notes.notifications.RestoreActivity::class.java)) })
                            DropdownMenuItem(text = { Text("Delete all notes") }, onClick = { menu = false; dangerousAction = "ALL"; if (deleteRequiresAuth) { beginDestructiveAuthentication("Delete Notes") } else showDeleteAll = true })
                        }
                    }
                    IconButton(onClick = { settings = true }) { Icon(Icons.Default.Settings, "Settings") }
                }
            ) },
            floatingActionButton = {
                if (page == Page.NOTES || page == Page.PROTECTED_NOTES || page == Page.FOLDERS || page == Page.PROTECTED_FOLDERS || page == Page.FOLDER_CONTENT) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Surface(shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surfaceVariant, border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))) {
                            Row(Modifier.clickable { pinnedManagerMode = if (page == Page.FOLDERS || page == Page.PROTECTED_FOLDERS || page == Page.FOLDER_CONTENT) "FOLDERS" else "NOTES"; settings = false; managePinnedDialog = true }.padding(horizontal = 12.dp, vertical = 13.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.PushPin, null, tint = MaterialTheme.colorScheme.primary); Spacer(Modifier.width(6.dp)); Text("Pinned", style = MaterialTheme.typography.labelLarge)
                            }
                        }
                        Box {
                            Surface(shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surfaceVariant, border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))) {
                                Row(Modifier.clickable { displayMenu = true }.padding(horizontal = 12.dp, vertical = 13.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.GridView, null, tint = MaterialTheme.colorScheme.primary); Spacer(Modifier.width(6.dp)); Text("Display format", style = MaterialTheme.typography.labelLarge)
                                }
                            }
                            DropdownMenu(expanded = displayMenu, onDismissRequest = { displayMenu = false }) {
                                listOf("LIST" to "List", "HORIZONTAL" to "Horizontal", "ICONS" to "Icons").forEach { (value, label) ->
                                    DropdownMenuItem(text = { Text(label) }, onClick = { displayFormat = value; prefs.edit().putString("display_format", value).apply(); displayMenu = false })
                                }
                            }
                        }
                        FloatingActionButton(onClick = { if (selectedFolder != null && page == Page.FOLDER_CONTENT) showAddInsideFolderDialog = true else if (page == Page.FOLDERS || page == Page.PROTECTED_FOLDERS) { folderDraftId = 0L; folderName = ""; folderParentId = null; folderCoverPath = null; folderEncrypted = page == Page.PROTECTED_FOLDERS; folderDialog = true } else { editor = null; showEditor = true } }) {
                            Icon(Icons.Default.Add, if (selectedFolder != null && page == Page.FOLDER_CONTENT) "Add note or subfolder" else if (page == Page.FOLDERS || page == Page.PROTECTED_FOLDERS) "Add folder" else "Add note")
                        }
                    }
                }
            },
            bottomBar = { NavigationBar {
                NavigationBarItem(page == Page.NOTES || page == Page.PROTECTED_NOTES, { selectedFolder = null; page = Page.NOTES }, icon = { Box(Modifier.combinedClickable(onClick = { selectedFolder = null; page = Page.NOTES }, onDoubleClick = { selectedFolder = null; page = Page.PROTECTED_NOTES })) { Icon(Icons.Default.Description, null) } }, label = { Text("Notes") })
                NavigationBarItem(page == Page.FOLDERS || page == Page.PROTECTED_FOLDERS || page == Page.FOLDER_CONTENT, { selectedFolder = null; folderContentReturnPage = Page.FOLDERS; page = Page.FOLDERS }, icon = { Box(Modifier.combinedClickable(onClick = { selectedFolder = null; folderContentReturnPage = Page.FOLDERS; page = Page.FOLDERS }, onDoubleClick = { selectedFolder = null; folderContentReturnPage = Page.FOLDERS; page = Page.PROTECTED_FOLDERS })) { Icon(Icons.Default.Folder, null) } }, label = { Text("Folders") })
                NavigationBarItem(page == Page.HIDDEN || page == Page.HIDDEN_FOLDERS || page == Page.PROTECTED_HIDDEN_FOLDERS, { goToHiddenFoldersAfterUnlock = false; goToProtectedFoldersAfterUnlock = false; if (prefs.getBoolean("hidden_lock", false)) unlockTarget = "Hidden Lock" else { selectedFolder = null; page = Page.HIDDEN } }, icon = {
                    Box(Modifier.combinedClickable(onClick = { goToHiddenFoldersAfterUnlock = false; goToProtectedFoldersAfterUnlock = false; if (prefs.getBoolean("hidden_lock", false)) unlockTarget = "Hidden Lock" else { selectedFolder = null; page = Page.HIDDEN } }, onLongClick = { goToHiddenFoldersAfterUnlock = true; goToProtectedFoldersAfterUnlock = false; if (prefs.getBoolean("hidden_lock", false)) unlockTarget = "Hidden Lock" else page = Page.HIDDEN_FOLDERS }, onDoubleClick = { goToHiddenFoldersAfterUnlock = false; goToProtectedFoldersAfterUnlock = true; if (prefs.getBoolean("hidden_lock", false)) unlockTarget = "Hidden Lock" else page = Page.PROTECTED_HIDDEN_FOLDERS })) { Icon(Icons.Default.VisibilityOff, null) }
                }, label = { Text("Hidden") })
                NavigationBarItem(page == Page.ARCHIVE || page == Page.ARCHIVE_FOLDERS || page == Page.PROTECTED_ARCHIVE_FOLDERS, { selectedFolder = null; page = Page.ARCHIVE }, icon = {
                    Box(Modifier.combinedClickable(onClick = { selectedFolder = null; page = Page.ARCHIVE }, onLongClick = { selectedFolder = null; page = Page.ARCHIVE_FOLDERS }, onDoubleClick = { selectedFolder = null; page = Page.PROTECTED_ARCHIVE_FOLDERS })) { Icon(Icons.Default.Archive, null) }
                }, label = { Text("Archive") })
                NavigationBarItem(page == Page.TRASH || page == Page.TRASH_FOLDERS || page == Page.PROTECTED_TRASH_FOLDERS, { selectedFolder = null; page = Page.TRASH }, icon = {
                    Box(Modifier.combinedClickable(onClick = { selectedFolder = null; page = Page.TRASH }, onLongClick = { selectedFolder = null; page = Page.TRASH_FOLDERS }, onDoubleClick = { selectedFolder = null; page = Page.PROTECTED_TRASH_FOLDERS })) { Icon(Icons.Default.Delete, null) }
                }, label = { Text("Trash") })
            } }
        ) { padding ->
            Column(Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp)) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                    placeholder = { Text(if (page == Page.FOLDERS || page == Page.PROTECTED_FOLDERS || page == Page.HIDDEN_FOLDERS || page == Page.PROTECTED_HIDDEN_FOLDERS || page == Page.ARCHIVE_FOLDERS || page == Page.PROTECTED_ARCHIVE_FOLDERS || page == Page.TRASH_FOLDERS || page == Page.PROTECTED_TRASH_FOLDERS) "Search folders" else "Search notes") },
                    leadingIcon = { Icon(Icons.Default.Search, null) },
                    singleLine = true
                )
                var sortMenu by remember { mutableStateOf(false) }
                val isFolderPage = page == Page.FOLDERS || page == Page.PROTECTED_FOLDERS || page == Page.HIDDEN_FOLDERS || page == Page.PROTECTED_HIDDEN_FOLDERS || page == Page.ARCHIVE_FOLDERS || page == Page.PROTECTED_ARCHIVE_FOLDERS || page == Page.TRASH_FOLDERS || page == Page.PROTECTED_TRASH_FOLDERS
                val folderCountSource = when (page) {
                    Page.HIDDEN_FOLDERS -> hiddenFolders.filter { it.parentFolderId == null }
                    Page.PROTECTED_HIDDEN_FOLDERS -> hiddenFolders.filter { it.encrypted && it.parentFolderId == null }
                    Page.ARCHIVE_FOLDERS -> archivedFolders.filter { it.parentFolderId == null }
                    Page.PROTECTED_ARCHIVE_FOLDERS -> archivedFolders.filter { it.encrypted && it.parentFolderId == null }
                    Page.TRASH_FOLDERS -> trashFolders.filter { it.parentFolderId == null }
                    Page.PROTECTED_TRASH_FOLDERS -> trashFolders.filter { it.encrypted && it.parentFolderId == null }
                    Page.PROTECTED_FOLDERS -> folders.filter { it.encrypted && it.parentFolderId == null }
                    else -> folders.filter { !it.encrypted && it.parentFolderId == null }
                }
                val childFolderSource = when (if (page == Page.FOLDER_CONTENT) folderContentReturnPage else page) { Page.HIDDEN, Page.HIDDEN_FOLDERS, Page.PROTECTED_HIDDEN_FOLDERS -> hiddenFolders; Page.ARCHIVE, Page.ARCHIVE_FOLDERS, Page.PROTECTED_ARCHIVE_FOLDERS -> archivedFolders; Page.TRASH, Page.TRASH_FOLDERS, Page.PROTECTED_TRASH_FOLDERS -> trashFolders; else -> folders }
                val childFolders = if (selectedFolder != null && !isFolderPage) childFolderSource.filter { it.parentFolderId == selectedFolder && it.isDraft == showDrafts && it.name.contains(query, true) }.sortedWith(compareByDescending<NoteFolder> { it.pinnedToTop }.thenBy { it.displayOrder }.thenBy { it.name.lowercase(Locale.ROOT) }) else emptyList()
                val itemCount = if (isFolderPage) folderCountSource.count { !it.isDraft } else notes.count { !it.isDraft && (selectedFolder == null || it.folderId == selectedFolder) && (when (page) { Page.NOTES -> !it.isProtected; Page.PROTECTED_NOTES -> it.isProtected; else -> true }) }
                val childFolderDraftCount = if (selectedFolder != null && !isFolderPage) childFolderSource.count { it.parentFolderId == selectedFolder && it.isDraft } else 0
                val draftCount = if (isFolderPage) folderCountSource.count { it.isDraft } else notes.count { it.isDraft && (selectedFolder == null || it.folderId == selectedFolder) && (when (page) { Page.NOTES -> !it.isProtected; Page.PROTECTED_NOTES -> it.isProtected; else -> true }) } + childFolderDraftCount
                Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(0.70f)) {
                        FilledTonalButton(onClick = { sortMenu = true }, modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp)) { Icon(Icons.Default.Sort, null); Spacer(Modifier.width(5.dp)); Text("Sort") }
                        DropdownMenu(expanded = sortMenu, onDismissRequest = { sortMenu = false }) {
                            listOf("NEWEST" to "Newest first", "OLDEST" to "Oldest first", "NAME_ASC" to "Name A–Z", "NAME_DESC" to "Name Z–A", "NUMERIC_ASC" to "Numeric ascending", "NUMERIC_DESC" to "Numeric descending", "UPDATED_ASC" to "Updated oldest first", "UPDATED_DESC" to "Updated newest first", "FOLDER_ASC" to "Folder A–Z").forEach { (key, label) ->
                                DropdownMenuItem(text = { Text(label) }, onClick = { sortMode = key; prefs.edit().putString("sort_mode", key).apply(); sortMenu = false })
                            }
                        }
                    }
                    Surface(Modifier.weight(0.82f).clickable { if (!isFolderPage && draftCount > 0) showDrafts = false }, shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surfaceVariant, border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))) {
                        Text(if (isFolderPage) "$itemCount ${if (itemCount == 1) "folder" else "folders"}" else if (selectedFolder != null) "$itemCount notes · ${childFolders.size} folders" else "$itemCount ${if (itemCount == 1) "note" else "notes"}", Modifier.padding(horizontal = 9.dp, vertical = 13.dp), style = MaterialTheme.typography.labelLarge, maxLines = 1)
                    }
                    if (draftCount > 0) Surface(Modifier.weight(0.72f).clickable { showDrafts = !showDrafts }, shape = RoundedCornerShape(12.dp), color = if (showDrafts) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.secondaryContainer, border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))) {
                        Text("$draftCount drafts", Modifier.padding(horizontal = 8.dp, vertical = 13.dp), style = MaterialTheme.typography.labelLarge, maxLines = 1, color = if (showDrafts) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSecondaryContainer)
                    }
                    IconButton(onClick = { beginDestructiveAuthentication("Stop Timers") }) { Icon(Icons.Default.TimerOff, "Stop delete timers") }
                }
                if ((page == Page.FOLDER_CONTENT || page == Page.FOLDERS || page == Page.PROTECTED_FOLDERS || page == Page.HIDDEN_FOLDERS || page == Page.PROTECTED_HIDDEN_FOLDERS || page == Page.ARCHIVE_FOLDERS || page == Page.PROTECTED_ARCHIVE_FOLDERS || page == Page.TRASH_FOLDERS || page == Page.PROTECTED_TRASH_FOLDERS) && selectedFolderIds.isNotEmpty()) {
                    Card(Modifier.fillMaxWidth().padding(top = 6.dp), shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                        Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("${selectedFolderIds.size} folders selected", style = MaterialTheme.typography.titleSmall)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                SelectionActionTile("Export", Icons.Default.Backup, Modifier.weight(1f)) { launchExportActivity(context, folderIds = selectedFolderIds, protectedDefault = folderTreeRequiresProtection(selectedFolderIds, folders + hiddenFolders + archivedFolders + trashFolders, allNotesForProtection), shareMode = false) }
                                SelectionActionTile("Share", Icons.Default.Share, Modifier.weight(1f)) { launchExportActivity(context, folderIds = selectedFolderIds, protectedDefault = folderTreeRequiresProtection(selectedFolderIds, folders + hiddenFolders + archivedFolders + trashFolders, allNotesForProtection)) }
                                SelectionActionTile("Timer", Icons.Default.Timer, Modifier.weight(1f)) { bulkTimerFolderIds = selectedFolderIds }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                SelectionActionTile("Pin top", Icons.Default.PushPin, Modifier.weight(1f)) { (folders + hiddenFolders + archivedFolders + trashFolders).filter { it.id in selectedFolderIds && !it.pinnedToTop }.forEach { vm.toggleFolderPin(it) } }
                                SelectionActionTile("Notification", Icons.Default.NotificationsActive, Modifier.weight(1f)) { (folders + hiddenFolders + archivedFolders + trashFolders).filter { it.id in selectedFolderIds }.forEach { vm.setFolderNotificationPin(it, !it.pinnedNotification) } }
                                SelectionActionTile("Hide", Icons.Default.VisibilityOff, Modifier.weight(1f)) { (folders + hiddenFolders + archivedFolders + trashFolders).filter { it.id in selectedFolderIds }.forEach { vm.hideFolder(it, true) }; selectedFolderIds = emptySet() }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                SelectionActionTile("Archive", Icons.Default.Archive, Modifier.weight(1f)) { (folders + hiddenFolders + archivedFolders + trashFolders).filter { it.id in selectedFolderIds }.forEach { vm.archiveFolder(it) }; selectedFolderIds = emptySet() }
                                SelectionActionTile("Move", Icons.Default.Folder, Modifier.weight(1f)) { if (selectedFolderIds.size == 1) { moveFolderTarget = (folders + hiddenFolders + archivedFolders + trashFolders).firstOrNull { it.id in selectedFolderIds }; moveFolderParentId = null; moveFolderDialog = moveFolderTarget != null } }
                                SelectionActionTile("Encrypt", Icons.Default.Lock, Modifier.weight(1f)) { bulkEncryptFoldersDialog = true }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                SelectionActionTile("Delete", Icons.Default.Delete, Modifier.weight(1f)) { if (deleteRequiresAuth) { pendingDeleteFolderIds = selectedFolderIds; beginDestructiveAuthentication("Delete Folders") } else bulkDeleteFoldersDialog = true }
                                SelectionActionTile("Cancel", Icons.Default.Close, Modifier.weight(1f)) { selectedFolderIds = emptySet() }
                                Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                }
                if (page == Page.FOLDERS || page == Page.PROTECTED_FOLDERS || page == Page.HIDDEN_FOLDERS || page == Page.PROTECTED_HIDDEN_FOLDERS || page == Page.ARCHIVE_FOLDERS || page == Page.PROTECTED_ARCHIVE_FOLDERS || page == Page.TRASH_FOLDERS || page == Page.PROTECTED_TRASH_FOLDERS) {
                    val sourceFolders = when (page) {
                        Page.HIDDEN_FOLDERS -> hiddenFolders.filter { it.parentFolderId == null }
                        Page.PROTECTED_HIDDEN_FOLDERS -> hiddenFolders.filter { it.encrypted && it.parentFolderId == null }
                        Page.ARCHIVE_FOLDERS -> archivedFolders.filter { it.parentFolderId == null }
                        Page.PROTECTED_ARCHIVE_FOLDERS -> archivedFolders.filter { it.encrypted && it.parentFolderId == null }
                        Page.TRASH_FOLDERS -> trashFolders.filter { it.parentFolderId == null }
                        Page.PROTECTED_TRASH_FOLDERS -> trashFolders.filter { it.encrypted && it.parentFolderId == null }
                        Page.PROTECTED_FOLDERS -> folders.filter { it.encrypted && it.parentFolderId == null }
                        else -> folders.filter { !it.encrypted && it.parentFolderId == null }
                    }
                    val filteredFolders = sourceFolders.filter { it.name.contains(query, ignoreCase = true) && it.isDraft == showDrafts }
                    val visibleFolders = (when (sortMode) {
                        "NEWEST" -> filteredFolders.sortedWith(compareByDescending<NoteFolder> { it.createdAt }.thenByDescending { it.id })
                        "OLDEST" -> filteredFolders.sortedWith(compareBy<NoteFolder> { it.createdAt }.thenBy { it.id })
                        "NAME_ASC", "FOLDER_ASC" -> filteredFolders.sortedBy { it.name.lowercase(Locale.ROOT) }
                        "NAME_DESC" -> filteredFolders.sortedByDescending { it.name.lowercase(Locale.ROOT) }
                        "NUMERIC_ASC" -> filteredFolders.sortedBy { it.name.toLongOrNull() ?: Long.MAX_VALUE }
                        "NUMERIC_DESC" -> filteredFolders.sortedByDescending { it.name.toLongOrNull() ?: Long.MIN_VALUE }
                        "UPDATED_ASC" -> filteredFolders.sortedWith(compareBy<NoteFolder> { it.updatedAt }.thenBy { it.id })
                        "UPDATED_DESC" -> filteredFolders.sortedWith(compareByDescending<NoteFolder> { it.updatedAt }.thenByDescending { it.id })
                        else -> filteredFolders.sortedWith(compareBy<NoteFolder> { it.displayOrder }.thenByDescending { it.createdAt }.thenByDescending { it.id })
                    }).sortedByDescending { it.pinnedToTop }
                    if (visibleFolders.isEmpty()) Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("No folders yet.") }
                    else if (displayFormat == "HORIZONTAL" || displayFormat == "ICONS") LazyRow(contentPadding = PaddingValues(vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        itemsIndexed(visibleFolders, key = { _, folder -> folder.id }) { folderIndex, folder ->
                            FolderItemCard(folder, folderIndex + 1, folder.id in selectedFolderIds, page, timeFormat, timeZoneId, horizontal = true, iconMode = displayFormat == "ICONS",
                                noteCount = notes.count { it.folderId == folder.id && !it.isDraft }, draftCount = notes.count { it.folderId == folder.id && it.isDraft }, subfolderCount = (folders + hiddenFolders + archivedFolders + trashFolders).count { it.parentFolderId == folder.id }, showProtectedCover = unlockedFolderPasswords.containsKey(folder.id) || unlockedFolderKeys.containsKey(folder.id),
                                onOpen = {
                                    if (selectedFolderIds.isNotEmpty()) selectedFolderIds = if (folder.id in selectedFolderIds) selectedFolderIds - folder.id else selectedFolderIds + folder.id
                                    else when (page) {
                                        Page.HIDDEN_FOLDERS -> vm.hideFolder(folder, false)
                                        Page.ARCHIVE_FOLDERS, Page.TRASH_FOLDERS -> vm.restoreFolder(folder)
                                        Page.PROTECTED_HIDDEN_FOLDERS, Page.PROTECTED_ARCHIVE_FOLDERS, Page.PROTECTED_TRASH_FOLDERS -> {
                                            val destination = when (page) { Page.PROTECTED_HIDDEN_FOLDERS -> Page.HIDDEN; Page.PROTECTED_ARCHIVE_FOLDERS -> Page.ARCHIVE; else -> Page.TRASH }
                                            if (unlockedFolderPasswords.containsKey(folder.id) || unlockedFolderKeys.containsKey(folder.id)) { selectedFolder = folder.id; page = destination }
                                            else { folderUnlockTarget = folder; folderUnlockReturnPage = page; folderPassword = ""; folderUnlockDialog = true }
                                        }
                                        else -> if (folder.isDraft) { folderDraftId = folder.id; folderName = folder.name; folderParentId = folder.parentFolderId; folderEncrypted = folder.encrypted; folderAuthMethod = folder.authMethod; folderCoverPath = folder.coverImagePath; folderDialog = true }
                                            else if (folder.encrypted && !unlockedFolderPasswords.containsKey(folder.id) && !unlockedFolderKeys.containsKey(folder.id)) { folderUnlockTarget = folder; folderUnlockReturnPage = page; folderPassword = ""; folderUnlockDialog = true }
                                            else { selectedFolder = folder.id; folderContentReturnPage = page; page = Page.FOLDER_CONTENT }
                                    }
                                },
                                onLongPress = { selectedFolderIds = selectedFolderIds + folder.id },
                                onNumber = { folderNumberTarget = folder; numberInput = (folderIndex + 1).toString() },
                                onPin = { vm.toggleFolderPin(folder); backupMessage = "Folder ${folder.name} pin state updated." }, onNotificationPin = { vm.setFolderNotificationPin(folder, !folder.pinnedNotification); backupMessage = if (folder.pinnedNotification) "Folder ${folder.name} unpinned from notification bar." else "Folder ${folder.name} pinned to notification bar." }, onHide = { val hide = page != Page.HIDDEN_FOLDERS && page != Page.PROTECTED_HIDDEN_FOLDERS; vm.hideFolder(folder, hide); backupMessage = if (hide) "Folder ${folder.name} hidden." else "Folder ${folder.name} restored from Hidden." }, onArchive = { vm.archiveFolder(folder); backupMessage = "Folder ${folder.name} archived." },
                                onTrash = { if (deleteRequiresAuth) { pendingDeleteFolderIds = setOf(folder.id); beginDestructiveAuthentication("Delete Folders") } else deleteFolderTarget = folder }, onRestore = { vm.restoreFolder(folder); backupMessage = "Folder ${folder.name} restored." },
                                onPurge = { if (deleteRequiresAuth) { pendingDeleteFolderIds = setOf(folder.id); beginDestructiveAuthentication("Delete Folders") } else { vm.purgeFolder(folder); backupMessage = "Folder ${folder.name} permanently deleted." } },
                                onTimer = { timerFolderTarget = folder },
                                onBackup = { launchExportActivity(context, folderId = folder.id, protectedDefault = folderTreeRequiresProtection(setOf(folder.id), folders + hiddenFolders + archivedFolders + trashFolders, allNotesForProtection), shareMode = false) },
                                onShare = { launchExportActivity(context, folderId = folder.id, protectedDefault = folderTreeRequiresProtection(setOf(folder.id), folders + hiddenFolders + archivedFolders + trashFolders, allNotesForProtection)) }, onMove = { moveFolderTarget = folder; moveFolderParentId = null; moveFolderDialog = true })
                        }
                    } else LazyColumn(contentPadding = PaddingValues(vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        itemsIndexed(visibleFolders, key = { _, folder -> folder.id }) { folderIndex, folder ->
                            FolderItemCard(folder, folderIndex + 1, folder.id in selectedFolderIds, page, timeFormat, timeZoneId, horizontal = false,
                                noteCount = notes.count { it.folderId == folder.id && !it.isDraft }, draftCount = notes.count { it.folderId == folder.id && it.isDraft }, subfolderCount = (folders + hiddenFolders + archivedFolders + trashFolders).count { it.parentFolderId == folder.id }, showProtectedCover = unlockedFolderPasswords.containsKey(folder.id) || unlockedFolderKeys.containsKey(folder.id),
                                onOpen = {
                                    if (selectedFolderIds.isNotEmpty()) selectedFolderIds = if (folder.id in selectedFolderIds) selectedFolderIds - folder.id else selectedFolderIds + folder.id
                                    else when (page) {
                                        Page.HIDDEN_FOLDERS -> vm.hideFolder(folder, false)
                                        Page.ARCHIVE_FOLDERS, Page.TRASH_FOLDERS -> vm.restoreFolder(folder)
                                        Page.PROTECTED_HIDDEN_FOLDERS, Page.PROTECTED_ARCHIVE_FOLDERS, Page.PROTECTED_TRASH_FOLDERS -> {
                                            val destination = when (page) { Page.PROTECTED_HIDDEN_FOLDERS -> Page.HIDDEN; Page.PROTECTED_ARCHIVE_FOLDERS -> Page.ARCHIVE; else -> Page.TRASH }
                                            if (unlockedFolderPasswords.containsKey(folder.id) || unlockedFolderKeys.containsKey(folder.id)) { selectedFolder = folder.id; page = destination }
                                            else { folderUnlockTarget = folder; folderUnlockReturnPage = page; folderPassword = ""; folderUnlockDialog = true }
                                        }
                                        else -> if (folder.isDraft) { folderDraftId = folder.id; folderName = folder.name; folderParentId = folder.parentFolderId; folderEncrypted = folder.encrypted; folderAuthMethod = folder.authMethod; folderCoverPath = folder.coverImagePath; folderDialog = true }
                                            else if (folder.encrypted && !unlockedFolderPasswords.containsKey(folder.id) && !unlockedFolderKeys.containsKey(folder.id)) { folderUnlockTarget = folder; folderUnlockReturnPage = page; folderPassword = ""; folderUnlockDialog = true }
                                            else { selectedFolder = folder.id; folderContentReturnPage = page; page = Page.FOLDER_CONTENT }
                                    }
                                },
                                onLongPress = { selectedFolderIds = selectedFolderIds + folder.id },
                                onNumber = { folderNumberTarget = folder; numberInput = (folderIndex + 1).toString() },
                                onPin = { vm.toggleFolderPin(folder); backupMessage = "Folder ${folder.name} pin state updated." }, onNotificationPin = { vm.setFolderNotificationPin(folder, !folder.pinnedNotification); backupMessage = if (folder.pinnedNotification) "Folder ${folder.name} unpinned from notification bar." else "Folder ${folder.name} pinned to notification bar." }, onHide = { val hide = page != Page.HIDDEN_FOLDERS && page != Page.PROTECTED_HIDDEN_FOLDERS; vm.hideFolder(folder, hide); backupMessage = if (hide) "Folder ${folder.name} hidden." else "Folder ${folder.name} restored from Hidden." }, onArchive = { vm.archiveFolder(folder); backupMessage = "Folder ${folder.name} archived." },
                                onTrash = { if (deleteRequiresAuth) { pendingDeleteFolderIds = setOf(folder.id); beginDestructiveAuthentication("Delete Folders") } else deleteFolderTarget = folder }, onRestore = { vm.restoreFolder(folder); backupMessage = "Folder ${folder.name} restored." },
                                onPurge = { if (deleteRequiresAuth) { pendingDeleteFolderIds = setOf(folder.id); beginDestructiveAuthentication("Delete Folders") } else { vm.purgeFolder(folder); backupMessage = "Folder ${folder.name} permanently deleted." } },
                                onTimer = { timerFolderTarget = folder },
                                onBackup = { launchExportActivity(context, folderId = folder.id, protectedDefault = folderTreeRequiresProtection(setOf(folder.id), folders + hiddenFolders + archivedFolders + trashFolders, allNotesForProtection), shareMode = false) },
                                onShare = { launchExportActivity(context, folderId = folder.id, protectedDefault = folderTreeRequiresProtection(setOf(folder.id), folders + hiddenFolders + archivedFolders + trashFolders, allNotesForProtection)) }, onMove = { moveFolderTarget = folder; moveFolderParentId = null; moveFolderDialog = true })
                        }
                    }
                }
                val folderKeys = (folders + hiddenFolders + archivedFolders + trashFolders).mapNotNull { folder ->
                    val password = unlockedFolderPasswords[folder.id]
                    val salt = folder.salt
                    val key = unlockedFolderKeys[folder.id] ?: if (password != null && salt != null) com.unique.select.notes.security.FolderCrypto.deriveKey(password.toCharArray(), salt) else null
                    if (folder.encrypted && key != null) folder.id to key else null
                }.toMap()
                val filteredBase = notes.filter { (selectedFolder == null || it.folderId == selectedFolder) && it.isDraft == showDrafts && (when (page) { Page.NOTES -> !it.isProtected; Page.PROTECTED_NOTES -> it.isProtected; else -> true }) && (!it.encrypted || folderKeys.containsKey(it.folderId)) }.map { storedNote ->
                    val folderDecrypted = if (!storedNote.encrypted) storedNote else {
                        val folderKey = storedNote.folderId?.let { folderKeys[it] }
                        runCatching { storedNote.copy(title = com.unique.select.notes.security.FolderCrypto.decrypt(storedNote.title, folderKey!!), content = com.unique.select.notes.security.FolderCrypto.decrypt(storedNote.content, folderKey!!)) }
                            .getOrElse { storedNote.copy(title = "Encrypted note", content = "Unlock folder to view", imagePath = null, fileAttachmentPath = null, fileAttachmentName = null, fileAttachmentMimeType = null) }
                    }
                    if (folderDecrypted.isProtected) {
                        val noteKey = unlockedNoteKeys[folderDecrypted.id]
                        if (noteKey != null) runCatching { folderDecrypted.copy(title = com.unique.select.notes.security.FolderCrypto.decrypt(folderDecrypted.title, noteKey), content = com.unique.select.notes.security.FolderCrypto.decrypt(folderDecrypted.content, noteKey)) }.getOrElse { folderDecrypted.copy(title = "Protected note", content = "Unlock to view", imagePath = null, fileAttachmentPath = null, fileAttachmentName = null, fileAttachmentMimeType = null) }
                        else folderDecrypted.copy(title = "Protected note", content = "Unlock to view", imagePath = null, fileAttachmentPath = null, fileAttachmentName = null, fileAttachmentMimeType = null)
                    } else folderDecrypted
                }.filter { it.title.contains(query, true) || it.content.contains(query, true) }
                val filtered = (when (sortMode) {
                    "NEWEST" -> filteredBase.sortedWith(compareByDescending<Note> { it.createdAt }.thenByDescending { it.id })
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
                if (page != Page.FOLDERS && page != Page.PROTECTED_FOLDERS && page != Page.HIDDEN_FOLDERS && page != Page.PROTECTED_HIDDEN_FOLDERS && page != Page.ARCHIVE_FOLDERS && page != Page.PROTECTED_ARCHIVE_FOLDERS && page != Page.TRASH_FOLDERS && page != Page.PROTECTED_TRASH_FOLDERS && vm.selectedIds.isNotEmpty()) Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("${vm.selectedIds.size} notes selected", style = MaterialTheme.typography.titleSmall)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            SelectionActionTile("Export", Icons.Default.Backup, Modifier.weight(1f)) { val selected = filtered.filter { it.id in vm.selectedIds }; launchExportActivity(context, noteIds = vm.selectedIds, protectedDefault = selected.any { it.isProtected || it.encrypted }, shareMode = false) }
                            SelectionActionTile("Share", Icons.Default.Share, Modifier.weight(1f)) { val selected = filtered.filter { it.id in vm.selectedIds }; if (selected.isEmpty()) backupMessage = "Select at least one saved note to share." else launchExportActivity(context, noteIds = selected.map { it.id }.toSet(), protectedDefault = selected.any { it.isProtected || it.encrypted }) }
                            SelectionActionTile("Timer", Icons.Default.Timer, Modifier.weight(1f)) { bulkTimerNoteIds = vm.selectedIds }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            SelectionActionTile("Pin top", Icons.Default.PushPin, Modifier.weight(1f)) { filtered.filter { it.id in vm.selectedIds }.forEach { vm.pinToTop(it, !it.pinnedToTop) } }
                            SelectionActionTile("Notification", Icons.Default.NotificationsActive, Modifier.weight(1f)) { filtered.filter { it.id in vm.selectedIds }.forEach { vm.pin(it) } }
                            SelectionActionTile("Hide", Icons.Default.VisibilityOff, Modifier.weight(1f)) { filtered.filter { it.id in vm.selectedIds }.forEach { vm.hide(it) }; vm.selectedIds = emptySet() }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            SelectionActionTile("Archive", Icons.Default.Archive, Modifier.weight(1f)) { filtered.filter { it.id in vm.selectedIds }.forEach { vm.archive(it) }; vm.selectedIds = emptySet() }
                            SelectionActionTile("Move", Icons.Default.Folder, Modifier.weight(1f)) {
                                val selected = filtered.filter { it.id in vm.selectedIds }
                                val locked = selected.firstOrNull { note -> (note.isProtected && !unlockedNoteKeys.containsKey(note.id)) || (note.encrypted && (folders + hiddenFolders + archivedFolders + trashFolders).firstOrNull { it.id == note.folderId }?.let { it.encrypted && !unlockedFolderPasswords.containsKey(it.id) && !unlockedFolderKeys.containsKey(it.id) } == true) }
                                if (locked != null) backupMessage = "Unlock protected notes and their source folders individually before using bulk Move."
                                else bulkFolderDialog = true
                            }
                            SelectionActionTile("Delete", Icons.Default.Delete, Modifier.weight(1f)) { val selected = filtered.filter { it.id in vm.selectedIds }; pendingDeleteIds = selected.map { it.id }.toSet(); dangerousAction = "SELECTED"; if (deleteRequiresAuth) { beginDestructiveAuthentication("Delete Notes") } else showDeleteAll = true }
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) { TextButton(onClick = { vm.selectedIds = emptySet() }) { Text("Cancel") } }
                    }
                }
                if (page != Page.FOLDERS && page != Page.PROTECTED_FOLDERS && page != Page.HIDDEN_FOLDERS && page != Page.PROTECTED_HIDDEN_FOLDERS && page != Page.ARCHIVE_FOLDERS && page != Page.PROTECTED_ARCHIVE_FOLDERS && page != Page.TRASH_FOLDERS && page != Page.PROTECTED_TRASH_FOLDERS && filtered.isEmpty() && childFolders.isEmpty()) Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("Nothing here yet.") }
                else if (page != Page.FOLDERS && page != Page.PROTECTED_FOLDERS && page != Page.HIDDEN_FOLDERS && page != Page.PROTECTED_HIDDEN_FOLDERS && page != Page.ARCHIVE_FOLDERS && page != Page.PROTECTED_ARCHIVE_FOLDERS && page != Page.TRASH_FOLDERS && page != Page.PROTECTED_TRASH_FOLDERS && displayFormat != "LIST") {
                    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (childFolders.isNotEmpty()) LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(vertical = 8.dp)) {
                            itemsIndexed(childFolders, key = { _, folder -> "folder-${folder.id}" }) { folderIndex, folder ->
                                FolderItemCard(folder, folderIndex + 1, folder.id in selectedFolderIds, Page.FOLDER_CONTENT, timeFormat, timeZoneId, horizontal = true, iconMode = true,
                                    noteCount = notes.count { it.folderId == folder.id && !it.isDraft }, draftCount = notes.count { it.folderId == folder.id && it.isDraft },
                                    onOpen = { selectedFolder = folder.id; folderContentReturnPage = page; page = Page.FOLDER_CONTENT }, onLongPress = { selectedFolderIds = selectedFolderIds + folder.id },
                                    onNumber = { folderNumberTarget = folder; numberInput = (folderIndex + 1).toString() }, onPin = { vm.toggleFolderPin(folder) }, onNotificationPin = { vm.setFolderNotificationPin(folder, !folder.pinnedNotification) },
                                    onHide = { vm.hideFolder(folder, true) }, onArchive = { vm.archiveFolder(folder) }, onTrash = { deleteFolderTarget = folder }, onRestore = { vm.restoreFolder(folder) }, onPurge = { vm.purgeFolder(folder) },
                                    onTimer = { timerFolderTarget = folder }, onBackup = { launchExportActivity(context, folderId = folder.id, protectedDefault = folderTreeRequiresProtection(setOf(folder.id), folders + hiddenFolders + archivedFolders + trashFolders, allNotesForProtection), shareMode = false) }, onShare = { launchExportActivity(context, folderId = folder.id, protectedDefault = folderTreeRequiresProtection(setOf(folder.id), folders + hiddenFolders + archivedFolders + trashFolders, allNotesForProtection)) }, onMove = { moveFolderTarget = folder; moveFolderParentId = null; moveFolderDialog = true })
                            }
                        }
                        LazyRow(contentPadding = PaddingValues(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            itemsIndexed(filtered, key = { _, note -> "note-${note.id}" }) { noteIndex, note ->
                                NoteCard(note, page, timeFormat, timeZoneId, number = noteIndex + 1, onNumberClick = { numberTarget = note; numberInput = (noteIndex + 1).toString() },
                                    selected = note.id in vm.selectedIds, onLongPress = { vm.selectedIds = vm.selectedIds + note.id },
                                    onEdit = { if (vm.selectedIds.isNotEmpty()) vm.selectedIds = if (note.id in vm.selectedIds) vm.selectedIds - note.id else vm.selectedIds + note.id else if (note.isProtected && !unlockedNoteKeys.containsKey(note.id)) { noteUnlockTarget = note; noteUnlockPassword = ""; noteUnlockDialog = true } else { editor = note; showEditor = true } },
                                    onPin = { pinTarget = note }, onTimer = { timerNoteTarget = note }, onHide = { vm.hide(note); backupMessage = "Note ${noteIndex + 1} moved to Hidden." }, onArchive = { vm.archive(note); backupMessage = "Note ${noteIndex + 1} archived." }, onMove = { requestMoveNote(note) },
                                    onDelete = { vm.delete(note); backupMessage = "Note ${noteIndex + 1} moved to Trash." }, onRestore = { vm.restore(note); backupMessage = "Note ${noteIndex + 1} restored." }, onPurge = { vm.purge(note); backupMessage = "Note ${noteIndex + 1} permanently deleted." }, iconMode = displayFormat == "ICONS", horizontalMode = displayFormat == "HORIZONTAL")
                            }
                        }
                    }
                }
                else if (page != Page.FOLDERS && page != Page.PROTECTED_FOLDERS && page != Page.HIDDEN_FOLDERS && page != Page.PROTECTED_HIDDEN_FOLDERS && page != Page.ARCHIVE_FOLDERS && page != Page.PROTECTED_ARCHIVE_FOLDERS && page != Page.TRASH_FOLDERS && page != Page.PROTECTED_TRASH_FOLDERS) LazyColumn(contentPadding = PaddingValues(vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    itemsIndexed(childFolders, key = { _, folder -> "folder-${folder.id}" }) { folderIndex, folder ->
                        FolderItemCard(folder, folderIndex + 1, folder.id in selectedFolderIds, when (page) { Page.HIDDEN -> Page.HIDDEN_FOLDERS; Page.ARCHIVE -> Page.ARCHIVE_FOLDERS; Page.TRASH -> Page.TRASH_FOLDERS; else -> Page.FOLDERS }, timeFormat, timeZoneId, horizontal = false,
                            noteCount = notes.count { it.folderId == folder.id && !it.isDraft }, draftCount = notes.count { it.folderId == folder.id && it.isDraft }, subfolderCount = (folders + hiddenFolders + archivedFolders + trashFolders).count { it.parentFolderId == folder.id }, showProtectedCover = unlockedFolderPasswords.containsKey(folder.id) || unlockedFolderKeys.containsKey(folder.id),
                            onOpen = {
                                if (folder.isDraft) { folderDraftId = folder.id; folderName = folder.name; folderParentId = folder.parentFolderId; folderEncrypted = folder.encrypted; folderAuthMethod = folder.authMethod; folderCoverPath = folder.coverImagePath; folderDialog = true }
                                else if (folder.encrypted && !unlockedFolderPasswords.containsKey(folder.id) && !unlockedFolderKeys.containsKey(folder.id)) { folderUnlockTarget = folder; folderUnlockReturnPage = page; folderPassword = ""; folderUnlockDialog = true }
                                else { selectedFolder = folder.id; folderContentReturnPage = page; page = Page.FOLDER_CONTENT }
                            },
                            onLongPress = { selectedFolderIds = selectedFolderIds + folder.id },
                            onNumber = { folderNumberTarget = folder; numberInput = (folderIndex + 1).toString() },
                            onPin = { vm.toggleFolderPin(folder) }, onNotificationPin = { vm.setFolderNotificationPin(folder, !folder.pinnedNotification) },
                            onHide = { vm.hideFolder(folder, page != Page.HIDDEN) }, onArchive = { vm.archiveFolder(folder) }, onTrash = { if (deleteRequiresAuth) { pendingDeleteFolderIds = setOf(folder.id); beginDestructiveAuthentication("Delete Folders") } else deleteFolderTarget = folder },
                            onRestore = { vm.restoreFolder(folder) }, onPurge = { if (deleteRequiresAuth) { pendingDeleteFolderIds = setOf(folder.id); beginDestructiveAuthentication("Delete Folders") } else vm.purgeFolder(folder) },
                            onTimer = { timerFolderTarget = folder }, onBackup = { launchExportActivity(context, folderId = folder.id, protectedDefault = folderTreeRequiresProtection(setOf(folder.id), folders + hiddenFolders + archivedFolders + trashFolders, allNotesForProtection), shareMode = false) },
                            onShare = { launchExportActivity(context, folderId = folder.id, protectedDefault = folderTreeRequiresProtection(setOf(folder.id), folders + hiddenFolders + archivedFolders + trashFolders, allNotesForProtection)) }, onMove = { moveFolderTarget = folder; moveFolderParentId = null; moveFolderDialog = true }
                        )
                    }
                    itemsIndexed(filtered, key = { _, note -> "note-${note.id}" }) { noteIndex, note -> NoteCard(note, page, timeFormat, timeZoneId, number = noteIndex + 1, onNumberClick = { numberTarget = note; numberInput = (noteIndex + 1).toString() },
                        selected = note.id in vm.selectedIds,
                        onLongPress = { vm.selectedIds = vm.selectedIds + note.id },
                        onEdit = { if (vm.selectedIds.isNotEmpty()) vm.selectedIds = if (note.id in vm.selectedIds) vm.selectedIds - note.id else vm.selectedIds + note.id else if (note.isProtected && !unlockedNoteKeys.containsKey(note.id)) { noteUnlockTarget = note; noteUnlockPassword = ""; noteUnlockDialog = true } else { editor = note; showEditor = true } },
                        onPin = { pinTarget = note }, onTimer = { timerNoteTarget = note }, onHide = { if (page == Page.HIDDEN) { vm.restore(note); backupMessage = "Note ${note.displayOrder} restored from Hidden." } else { vm.hide(note); backupMessage = "Note ${note.displayOrder} moved to Hidden." } },
                        onArchive = { if (page == Page.TRASH) { vm.restoreToArchive(note); backupMessage = "Note ${note.displayOrder} moved to Archive." } else { vm.archive(note); backupMessage = "Note ${note.displayOrder} archived." } }, onMove = { requestMoveNote(note) }, onDelete = { if (deleteRequiresAuth) { pendingDeleteIds = setOf(note.id); dangerousAction = "SELECTED"; beginDestructiveAuthentication("Delete Notes") } else { vm.delete(note); backupMessage = "Note ${note.displayOrder} moved to Trash." } }, onRestore = { vm.restore(note); backupMessage = "Note ${note.displayOrder} restored." }, onPurge = { if (deleteRequiresAuth) { pendingDeleteIds = setOf(note.id); dangerousAction = "PURGE"; beginDestructiveAuthentication("Delete Notes") } else { vm.purge(note); backupMessage = "Note ${note.displayOrder} permanently deleted." } }) }
                }
            }
        }
        val editorDraftPassword = (editor?.folderId ?: selectedFolder)?.let { unlockedFolderPasswords[it] }
        if (showEditor) NoteEditor(editor ?: selectedFolder?.let { folderId -> Note(content = "", folderId = folderId, encrypted = folders.firstOrNull { it.id == folderId }?.encrypted == true) }, { showEditor = false }, onBackup = { note -> launchExportActivity(context, noteId = note.id, protectedDefault = note.isProtected || note.encrypted, shareMode = false) }, onShare = { note -> if (note.id > 0L) launchExportActivity(context, noteId = note.id, protectedDefault = note.isProtected || note.encrypted) else backupMessage = "Save the note before sharing it." }, onDraftChange = { draft, noteCredential, onSaved -> vm.saveDraft(draft, editorDraftPassword, noteCredential) { id ->
            onSaved(id)
            if (!lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED) && draft.folderId != null) {
                vm.forgetFolderPassword(draft.folderId!!)
                unlockedFolderPasswords.remove(draft.folderId!!)
            }
        } }, onPin = { pinTarget = it }, onTimer = { timerNoteTarget = it }, onHide = { vm.hide(it); showEditor = false }, onDelete = { target -> if (deleteRequiresAuth) { pendingDeleteIds = setOf(target.id); dangerousAction = "SELECTED"; beginDestructiveAuthentication("Delete Notes") } else vm.delete(target); showEditor = false }, onBiometricKeySaved = { id, wrapped, alias -> vm.setNoteBiometricKey(id, wrapped, alias) }, onSave = { edited, noteCredential ->
            val folder = folders.firstOrNull { it.id == selectedFolder }
            val toSave = if (edited.id == 0L) edited.copy(folderId = folder?.id, encrypted = folder?.encrypted == true) else edited
            vm.save(toSave, noteCredential)
            if (prefs.getLong("quick_draft_id", -1L) == toSave.id) prefs.edit().remove("quick_draft_id").apply()
            showEditor = false
        })
        if (!appUnlocked && unlockTarget == "App Lock") {
            AuthGateDialog("Do you want to unlock Unique Select Notes?", prefs.getString("App Lock_method", "PIN") ?: "PIN", unlockInput, { unlockInput = it },
                onUnlock = { supplied ->
                    val stored = prefs.getString("App Lock_credential", null)
                    if (stored != null && CredentialHasher.verify(supplied.toCharArray(), stored)) { appUnlocked = true; unlockTarget = null; unlockInput = "" }
                    else backupMessage = "Incorrect PIN or password."
                }, onBiometric = { success -> if (success) { appUnlocked = true; unlockTarget = null } }, onCancel = { unlockInput = ""; (context as? android.app.Activity)?.finish() })
        }
        if (unlockTarget == "Hidden Lock") {
            AuthGateDialog("Do you want to unlock Hidden?", prefs.getString("Hidden Lock_method", "PIN") ?: "PIN", unlockInput, { unlockInput = it },
                onUnlock = { supplied ->
                    val stored = prefs.getString("Hidden Lock_credential", null)
                    if (stored != null && CredentialHasher.verify(supplied.toCharArray(), stored)) { selectedFolder = null; page = if (goToProtectedFoldersAfterUnlock) Page.PROTECTED_HIDDEN_FOLDERS else if (goToHiddenFoldersAfterUnlock) Page.HIDDEN_FOLDERS else Page.HIDDEN; goToHiddenFoldersAfterUnlock = false; goToProtectedFoldersAfterUnlock = false; unlockTarget = null; unlockInput = "" }
                    else backupMessage = "Incorrect PIN or password."
                }, onBiometric = { success -> if (success) { selectedFolder = null; page = if (goToProtectedFoldersAfterUnlock) Page.PROTECTED_HIDDEN_FOLDERS else if (goToHiddenFoldersAfterUnlock) Page.HIDDEN_FOLDERS else Page.HIDDEN; goToHiddenFoldersAfterUnlock = false; goToProtectedFoldersAfterUnlock = false; unlockTarget = null } }, onCancel = { unlockTarget = null; unlockInput = ""; goToHiddenFoldersAfterUnlock = false; goToProtectedFoldersAfterUnlock = false })
        }
        if (showAddInsideFolderDialog) AlertDialog(
            onDismissRequest = { showAddInsideFolderDialog = false },
            title = { Text("Add to folder") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Surface(Modifier.fillMaxWidth().clickable { showAddInsideFolderDialog = false; editor = null; showEditor = true }, shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surfaceVariant) {
                        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) { Icon(Icons.Default.Description, null); Spacer(Modifier.width(12.dp)); Column { Text("New note", fontWeight = FontWeight.SemiBold); Text("Create a note inside this folder.", style = MaterialTheme.typography.bodySmall) } }
                    }
                    Surface(Modifier.fillMaxWidth().clickable {
                        showAddInsideFolderDialog = false
                        folderDraftId = 0L; folderName = ""; folderParentId = selectedFolder; folderCoverPath = null
                        val parent = folders.firstOrNull { it.id == selectedFolder }
                        folderEncrypted = parent?.encrypted == true; folderAuthMethod = parent?.authMethod ?: "PASSWORD"; folderPassword = ""
                        folderDialog = true
                    }, shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surfaceVariant) {
                        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) { Icon(Icons.Default.CreateNewFolder, null); Spacer(Modifier.width(12.dp)); Column { Text("New subfolder", fontWeight = FontWeight.SemiBold); Text("Create a folder inside this folder.", style = MaterialTheme.typography.bodySmall) } }
                    }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { showAddInsideFolderDialog = false }) { Text("Cancel") } }
        )
        if (folderDialog) AlertDialog(
            onDismissRequest = { folderDraftSaveJob?.cancel(); if (folderName.isNotBlank()) vm.saveFolderDraft(folderName, folderDraftId, folderCoverPath, folderParentId) {}; folderDialog = false; folderName = ""; folderPassword = ""; folderDraftId = 0L; folderEncrypted = false; folderAuthMethod = "PASSWORD"; folderCoverPath = null; folderParentId = null },
            title = { Text(if (folderParentId == null) "Create folder" else "Create subfolder") },
            text = { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(folderName, { value ->
                    folderName = value
                    folderDraftSaveJob?.cancel()
                    if (value.isNotBlank()) folderDraftSaveJob = uiScope.launch {
                        kotlinx.coroutines.delay(250)
                        vm.saveFolderDraft(value, folderDraftId, folderCoverPath, folderParentId) { savedId -> folderDraftId = savedId }
                    }
                }, label = { Text("Folder name") }, singleLine = true)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(onClick = { folderImagePicker.launch("image/*") }) { Icon(Icons.Default.Image, null); Spacer(Modifier.width(6.dp)); Text("Choose cover image") }
                    if (folderCoverPath != null) Text("Cover selected", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                }
                folderCoverPath?.let { path -> remember(path) { com.unique.select.notes.attachments.AttachmentStorage.loadBitmap(path) }?.let { bitmap -> Image(bitmap.asImageBitmap(), null, Modifier.fillMaxWidth().aspectRatio(16f / 9f), contentScale = ContentScale.Crop) } }
                Row(verticalAlignment = Alignment.CenterVertically) { Checkbox(folderEncrypted, { folderEncrypted = it }); Text("Encrypt and lock folder") }
                if (folderEncrypted) {
                    Text("Lock method")
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = folderAuthMethod == "PIN", onClick = { folderAuthMethod = "PIN" }, label = { Text("PIN") })
                        FilterChip(selected = folderAuthMethod == "PASSWORD", onClick = { folderAuthMethod = "PASSWORD" }, label = { Text("Password") })
                    }
                    OutlinedTextField(folderPassword, { value -> folderPassword = if (folderAuthMethod == "PIN") value.filter(Char::isDigit) else value }, label = { Text(if (folderAuthMethod == "PIN") "Folder PIN (4+ digits)" else "Folder password (8+ characters)") }, singleLine = true)
                }
            } },
            confirmButton = { TextButton(enabled = folderName.isNotBlank() && (!folderEncrypted || folderPassword.length >= if (folderAuthMethod == "PIN") 4 else 8), onClick = {
                folderDraftSaveJob?.cancel()
                vm.createFolder(folderName, folderEncrypted, if (folderEncrypted) folderPassword else null, folderAuthMethod, folderDraftId, folderCoverPath, folderParentId)
                folderDialog = false; folderName = ""; folderPassword = ""; folderEncrypted = false; folderAuthMethod = "PASSWORD"; folderDraftId = 0L; folderCoverPath = null; folderParentId = null
            }) { Text("Create") } },
            dismissButton = { TextButton(onClick = { folderDraftSaveJob?.cancel(); if (folderName.isNotBlank()) vm.saveFolderDraft(folderName, folderDraftId, folderCoverPath, folderParentId) {}; folderDialog = false; folderName = ""; folderPassword = ""; folderDraftId = 0L; folderEncrypted = false; folderAuthMethod = "PASSWORD"; folderCoverPath = null; folderParentId = null }) { Text("Cancel") } }
        )
        if (folderUnlockDialog && folderUnlockTarget != null) AlertDialog(
            onDismissRequest = { folderUnlockDialog = false; folderUnlockTarget = null; folderUnlockReturnPage = null; folderPassword = ""; pendingMoveNoteId = null }, title = { Text("Unlock folder") },
            text = { Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(folderPassword, { folderPassword = it }, label = { Text(if (folderUnlockTarget?.authMethod == "PIN") "Folder PIN" else "Folder password") }, singleLine = true)
                if (folderUnlockTarget?.biometricWrappedKey?.isNotBlank() == true) Text("Biometric unlock is enabled for this folder.", style = MaterialTheme.typography.bodySmall)
            } },
            confirmButton = { Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                TextButton(onClick = {
                    val folder = folderUnlockTarget!!
                    if (folder.passwordHash != null && CredentialHasher.verify(folderPassword.toCharArray(), folder.passwordHash)) {
                        (unlockedFolderPasswords.keys + unlockedFolderKeys.keys).toSet().forEach { vm.forgetFolderPassword(it) }
                        unlockedFolderPasswords.clear(); unlockedFolderKeys.clear()
                        unlockedFolderPasswords[folder.id] = folderPassword
                        vm.rememberFolderPassword(folder.id, folderPassword)
                        selectedFolder = folder.id
                        page = when (folderUnlockReturnPage) { Page.PROTECTED_HIDDEN_FOLDERS, Page.HIDDEN -> Page.HIDDEN; Page.PROTECTED_ARCHIVE_FOLDERS, Page.ARCHIVE -> Page.ARCHIVE; Page.PROTECTED_TRASH_FOLDERS, Page.TRASH -> Page.TRASH; Page.FOLDERS, Page.PROTECTED_FOLDERS, Page.FOLDER_CONTENT -> Page.FOLDER_CONTENT; else -> Page.NOTES }
                        folderContentReturnPage = when (folderUnlockReturnPage) { Page.PROTECTED_FOLDERS -> Page.PROTECTED_FOLDERS; Page.FOLDER_CONTENT -> folderContentReturnPage; else -> Page.FOLDERS }
                        folderUnlockReturnPage = null
                        folderUnlockDialog = false; folderUnlockTarget = null; folderPassword = ""
                        pendingMoveNoteId?.let { id -> allNotesForProtection.firstOrNull { it.id == id }?.let { requestMoveNote(it) } }
                    } else backupMessage = "Incorrect folder password or PIN."
                }) { Text("Unlock") }
                TextButton(enabled = folderPassword.isNotBlank() && folderUnlockTarget?.salt != null, onClick = {
                    val folder = folderUnlockTarget!!
                    if (folder.passwordHash == null || !CredentialHasher.verify(folderPassword.toCharArray(), folder.passwordHash)) {
                        backupMessage = "Enter the correct folder PIN or password first."
                    } else runCatching {
                        val cipher = com.unique.select.notes.security.BiometricFolderKey.createEncryptCipher(folder.id)
                        val activity = context as? FragmentActivity ?: error("Biometric authentication is unavailable.")
                        val prompt = BiometricPrompt(activity, ContextCompat.getMainExecutor(activity), object : BiometricPrompt.AuthenticationCallback() {
                            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                                val authenticatedCipher = result.cryptoObject?.cipher ?: return
                                val key = com.unique.select.notes.security.FolderCrypto.deriveKey(folderPassword.toCharArray(), folder.salt!!)
                                val wrapped = com.unique.select.notes.security.BiometricFolderKey.wrapDataKey(authenticatedCipher, key)
                                vm.setFolderBiometricKey(folder.id, wrapped, com.unique.select.notes.security.BiometricFolderKey.alias(folder.id))
                                backupMessage = "Biometric unlock enabled. Reopen the folder and use the biometric option."
                                folderUnlockDialog = false; folderUnlockTarget = null; folderPassword = ""
                            }
                            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) { backupMessage = "Biometric setup cancelled: $errString" }
                        })
                        prompt.authenticate(BiometricPrompt.PromptInfo.Builder().setTitle("Enable biometric folder unlock").setSubtitle("Confirm your identity to protect this folder key").setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_STRONG).setNegativeButtonText("Cancel").build(), BiometricPrompt.CryptoObject(cipher))
                    }.onFailure { backupMessage = it.message ?: "Could not enable biometric unlock." }
                }) { Text("Enable biometric") }
            } },
            dismissButton = { Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                val folder = folderUnlockTarget
                if (folder?.biometricWrappedKey?.isNotBlank() == true) TextButton(onClick = {
                    runCatching {
                        val cipher = com.unique.select.notes.security.BiometricFolderKey.createDecryptCipher(folder.id, folder.biometricWrappedKey)
                        val activity = context as? FragmentActivity ?: error("Biometric authentication is unavailable.")
                        val prompt = BiometricPrompt(activity, ContextCompat.getMainExecutor(activity), object : BiometricPrompt.AuthenticationCallback() {
                            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                                val key = com.unique.select.notes.security.BiometricFolderKey.unwrapDataKey(result.cryptoObject?.cipher ?: return, folder.biometricWrappedKey)
                                (unlockedFolderPasswords.keys + unlockedFolderKeys.keys).toSet().forEach { vm.forgetFolderPassword(it) }; unlockedFolderPasswords.clear(); unlockedFolderKeys.clear()
                                unlockedFolderKeys[folder.id] = key; vm.rememberFolderKey(folder.id, key)
                                selectedFolder = folder.id
                                page = when (folderUnlockReturnPage) { Page.PROTECTED_HIDDEN_FOLDERS, Page.HIDDEN -> Page.HIDDEN; Page.PROTECTED_ARCHIVE_FOLDERS, Page.ARCHIVE -> Page.ARCHIVE; Page.PROTECTED_TRASH_FOLDERS, Page.TRASH -> Page.TRASH; Page.FOLDERS, Page.PROTECTED_FOLDERS, Page.FOLDER_CONTENT -> Page.FOLDER_CONTENT; else -> Page.NOTES }
                                folderContentReturnPage = when (folderUnlockReturnPage) { Page.PROTECTED_FOLDERS -> Page.PROTECTED_FOLDERS; Page.FOLDER_CONTENT -> folderContentReturnPage; else -> Page.FOLDERS }
                                folderUnlockReturnPage = null; folderUnlockDialog = false; folderUnlockTarget = null
                                pendingMoveNoteId?.let { id -> allNotesForProtection.firstOrNull { it.id == id }?.let { requestMoveNote(it) } }
                            }
                            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) { backupMessage = "Biometric unlock cancelled: $errString" }
                        })
                        prompt.authenticate(BiometricPrompt.PromptInfo.Builder().setTitle("Unlock encrypted folder").setSubtitle(folder.name).setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_STRONG).setNegativeButtonText("Cancel").build(), BiometricPrompt.CryptoObject(cipher))
                    }.onFailure { backupMessage = it.message ?: "Biometric unlock failed. Use the folder PIN or password." }
                }) { Text("Use biometrics") }
                TextButton(onClick = { folderUnlockDialog = false; folderUnlockTarget = null; folderUnlockReturnPage = null; folderPassword = ""; pendingMoveNoteId = null }) { Text("Cancel") }
            } }
        )
        if (bulkFolderDialog) androidx.compose.ui.window.Dialog(onDismissRequest = { bulkFolderDialog = false; bulkFolderPassword = "" }) {
            Card(shape = RoundedCornerShape(26.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Move selected notes", style = MaterialTheme.typography.headlineSmall)
                    Text("Choose a destination folder", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Surface(Modifier.fillMaxWidth().clickable { bulkTargetFolder = null }, shape = RoundedCornerShape(14.dp), color = if (bulkTargetFolder == null) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant) {
                        Row(Modifier.padding(13.dp), verticalAlignment = Alignment.CenterVertically) { Icon(Icons.Default.FolderOff, null); Spacer(Modifier.width(12.dp)); Text("Remove from folder", Modifier.weight(1f), fontWeight = FontWeight.SemiBold); if (bulkTargetFolder == null) Icon(Icons.Default.CheckCircle, null) }
                    }
                    Column(Modifier.fillMaxWidth().heightIn(max = 330.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                        folders.filter { !it.isDraft && !it.hidden && !it.archived && it.deletedAt == null }.sortedBy { it.name.lowercase(Locale.ROOT) }.forEach { folder ->
                            Surface(Modifier.fillMaxWidth().clickable { bulkTargetFolder = folder.id }, shape = RoundedCornerShape(14.dp), color = if (bulkTargetFolder == folder.id) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant) {
                                Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Icon(if (folder.encrypted) Icons.Default.Lock else Icons.Default.Folder, null, tint = MaterialTheme.colorScheme.primary)
                                    Spacer(Modifier.width(10.dp)); Text(folder.name, Modifier.weight(1f), maxLines = 1); if (folder.encrypted) Text("Protected", style = MaterialTheme.typography.labelSmall)
                                    if (bulkTargetFolder == folder.id) Icon(Icons.Default.CheckCircle, null, tint = MaterialTheme.colorScheme.primary)
                                }
                            }
                        }
                    }
                    if (folders.firstOrNull { it.id == bulkTargetFolder }?.encrypted == true) OutlinedTextField(bulkFolderPassword, { bulkFolderPassword = it }, Modifier.fillMaxWidth(), label = { Text("Destination folder password") }, singleLine = true)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        TextButton(onClick = { bulkFolderDialog = false; bulkFolderPassword = "" }) { Text("Cancel") }
                        TextButton(enabled = folders.firstOrNull { it.id == bulkTargetFolder }?.let { !it.encrypted || bulkFolderPassword.length >= if (it.authMethod == "PIN") 4 else 8 } != false, onClick = {
                            val target = folders.firstOrNull { it.id == bulkTargetFolder }
                            if (target?.encrypted == true && (target.passwordHash == null || !CredentialHasher.verify(bulkFolderPassword.toCharArray(), target.passwordHash))) backupMessage = "Incorrect destination folder password."
                            else { val selectedCount = vm.selectedIds.size; vm.moveToFolder(vm.selectedIds.toList(), bulkTargetFolder, bulkFolderPassword.takeIf { it.isNotBlank() }) { error -> backupMessage = error?.let { "Move failed: $it" } ?: "$selectedCount note(s) moved successfully." }; bulkFolderDialog = false; bulkFolderPassword = "" }
                        }) { Text("Move") }
                    }
                }
            }
        }
        if (moveFolderDialog && moveFolderTarget != null) androidx.compose.ui.window.Dialog(onDismissRequest = { moveFolderDialog = false; moveFolderTarget = null }) {
            val target = moveFolderTarget!!
            val descendants = remember(target.id, folders) {
                val found = mutableSetOf<Long>()
                var changed = true
                while (changed) {
                    changed = false
                    folders.filter { it.parentFolderId == target.id || (it.parentFolderId != null && it.parentFolderId in found) }.forEach { if (found.add(it.id)) changed = true }
                }
                found
            }
            Card(shape = RoundedCornerShape(26.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Move folder", style = MaterialTheme.typography.headlineSmall)
                    Text("${target.name} will be restored and moved to the selected location.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Surface(Modifier.fillMaxWidth().clickable { moveFolderParentId = null }, shape = RoundedCornerShape(14.dp), color = if (moveFolderParentId == null) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant) {
                        Row(Modifier.padding(13.dp), verticalAlignment = Alignment.CenterVertically) { Icon(Icons.Default.FolderOpen, null); Spacer(Modifier.width(10.dp)); Text("Root / No parent", Modifier.weight(1f)); if (moveFolderParentId == null) Icon(Icons.Default.CheckCircle, null) }
                    }
                    Column(Modifier.fillMaxWidth().heightIn(max = 330.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                        folders.filter { it.id != target.id && it.id !in descendants && !it.isDraft && !it.encrypted && !it.hidden && !it.archived && it.deletedAt == null }.sortedBy { it.name.lowercase(Locale.ROOT) }.forEach { folder ->
                            Surface(Modifier.fillMaxWidth().clickable { moveFolderParentId = folder.id }, shape = RoundedCornerShape(14.dp), color = if (moveFolderParentId == folder.id) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant) {
                                Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) { Icon(Icons.Default.Folder, null); Spacer(Modifier.width(10.dp)); Text(folder.name, Modifier.weight(1f)); if (moveFolderParentId == folder.id) Icon(Icons.Default.CheckCircle, null) }
                            }
                        }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        TextButton(onClick = { moveFolderDialog = false; moveFolderTarget = null }) { Text("Cancel") }
                        TextButton(onClick = { vm.moveFolderToParent(target.id, moveFolderParentId) { error -> backupMessage = error?.let { "Move failed: $it" } ?: "Folder ${target.name} moved successfully." }; moveFolderDialog = false; moveFolderTarget = null }) { Text("Move") }
                    }
                }
            }
        }
        if (deleteFolderTarget != null) AlertDialog(
            onDismissRequest = { deleteFolderTarget = null }, title = { Text("Move folder to Trash") },
            text = { Text("Move ${deleteFolderTarget!!.name} and its contents to Trash? You can restore the folder later.") },
            confirmButton = { TextButton(onClick = {
                val target = deleteFolderTarget!!
                if (deleteRequiresAuth) {
                    val method = prefs.getString("App Lock_method", null)
                    val stored = prefs.getString("App Lock_credential", null)
                    if (method == null || (method != "BIOMETRIC" && stored == null)) backupMessage = "Set up App Lock before destructive actions."
                    else { pendingDeleteFolderIds = setOf(target.id); beginDestructiveAuthentication("Delete Folders") }
                } else vm.trashFolder(target)
                if (selectedFolder == target.id) selectedFolder = null
                unlockedFolderPasswords.remove(target.id); vm.forgetFolderPassword(target.id)
                deleteFolderTarget = null; deleteFolderContents = false
            }) { Text("Move to Trash") } },
            dismissButton = { TextButton(onClick = { deleteFolderTarget = null }) { Text("Cancel") } }
        )
        if (managePinnedDialog) {
            val pinnedNotes = allActiveNotes.filter { it.pinnedToTop }.sortedWith(compareBy<Note> { it.pinnedOrder.takeIf { n -> n > 0 } ?: Int.MAX_VALUE }.thenBy { it.displayOrder })
            val pinnedFolders = folders.filter { it.pinnedToTop && !it.isDraft }.sortedWith(compareBy<NoteFolder> { it.pinnedOrder.takeIf { n -> n > 0 } ?: Int.MAX_VALUE }.thenBy { it.displayOrder })
            val notePositions = remember { androidx.compose.runtime.mutableStateMapOf<Long, Float>() }
            val folderPositions = remember { androidx.compose.runtime.mutableStateMapOf<Long, Float>() }
            androidx.compose.ui.window.Dialog(onDismissRequest = { managePinnedDialog = false }, properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)) {
                Surface(Modifier.fillMaxWidth(0.94f).heightIn(max = 650.dp), shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.surface) {
                    Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(if (pinnedManagerMode == "NOTES") "Manage pinned notes" else "Manage pinned folders", style = MaterialTheme.typography.headlineSmall)
                        Text("Drag to reorder. Tap a number to assign a position.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        if (pinnedManagerMode == "NOTES") {
                        Text("PINNED NOTES", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                        if (pinnedNotes.isEmpty()) Text("No notes pinned to top.", style = MaterialTheme.typography.bodySmall)
                        pinnedNotes.forEachIndexed { index, note ->
                            Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).onGloballyPositioned { notePositions[note.id] = it.positionInRoot().y }.pointerInput(note.id) {
                                var delta = 0f
                                detectDragGesturesAfterLongPress(onDrag = { change, amount -> change.consume(); delta += amount.y }, onDragEnd = {
                                    val origin = notePositions[note.id] ?: 0f
                                    val targetId = notePositions.minByOrNull { abs(it.value - (origin + delta)) }?.key
                                    val targetOrder = pinnedNotes.indexOfFirst { it.id == targetId }.takeIf { it >= 0 }?.plus(1) ?: (index + 1)
                                    vm.assignPinnedNoteOrder(note.id, targetOrder)
                                })
                            }, verticalAlignment = Alignment.CenterVertically) {
                                TextButton(onClick = { pinnedNumberNoteTarget = note; numberInput = (note.pinnedOrder.takeIf { it > 0 } ?: (index + 1)).toString() }, contentPadding = PaddingValues(horizontal = 4.dp)) { Text((note.pinnedOrder.takeIf { it > 0 } ?: (index + 1)).toString(), color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold) }
                                Text(note.title.ifBlank { "Untitled note" }, modifier = Modifier.weight(1f), maxLines = 1)
                                Icon(Icons.Default.DragHandle, "Drag to reorder", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        } else {
                        Text("PINNED FOLDERS", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                        if (pinnedFolders.isEmpty()) Text("No folders pinned to top.", style = MaterialTheme.typography.bodySmall)
                        pinnedFolders.forEachIndexed { index, folder ->
                            Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).onGloballyPositioned { folderPositions[folder.id] = it.positionInRoot().y }.pointerInput(folder.id) {
                                var delta = 0f
                                detectDragGesturesAfterLongPress(onDrag = { change, amount -> change.consume(); delta += amount.y }, onDragEnd = {
                                    val origin = folderPositions[folder.id] ?: 0f
                                    val targetId = folderPositions.minByOrNull { abs(it.value - (origin + delta)) }?.key
                                    val targetOrder = pinnedFolders.indexOfFirst { it.id == targetId }.takeIf { it >= 0 }?.plus(1) ?: (index + 1)
                                    vm.assignPinnedFolderOrder(folder.id, targetOrder)
                                })
                            }, verticalAlignment = Alignment.CenterVertically) {
                                TextButton(onClick = { pinnedNumberFolderTarget = folder; numberInput = (folder.pinnedOrder.takeIf { it > 0 } ?: (index + 1)).toString() }, contentPadding = PaddingValues(horizontal = 4.dp)) { Text((folder.pinnedOrder.takeIf { it > 0 } ?: (index + 1)).toString(), color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold) }
                                Text(folder.name, modifier = Modifier.weight(1f), maxLines = 1)
                                Icon(Icons.Default.DragHandle, "Drag to reorder", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) { TextButton(onClick = { managePinnedDialog = false }) { Text("Done") } }
                    }
                }
            }
        }
        if (pinnedNumberNoteTarget != null || pinnedNumberFolderTarget != null) AlertDialog(
            onDismissRequest = { pinnedNumberNoteTarget = null; pinnedNumberFolderTarget = null },
            title = { Text("Assign pinned position") },
            text = { OutlinedTextField(numberInput, { numberInput = it.filter(Char::isDigit) }, label = { Text("Position") }, singleLine = true) },
            confirmButton = { TextButton(enabled = (numberInput.toIntOrNull() ?: 0) > 0, onClick = {
                val position = numberInput.toInt()
                pinnedNumberNoteTarget?.let { vm.assignPinnedNoteOrder(it.id, position) }
                pinnedNumberFolderTarget?.let { vm.assignPinnedFolderOrder(it.id, position) }
                pinnedNumberNoteTarget = null; pinnedNumberFolderTarget = null
            }) { Text("Apply") } },
            dismissButton = { TextButton(onClick = { pinnedNumberNoteTarget = null; pinnedNumberFolderTarget = null }) { Text("Cancel") } }
        )
        if (noteUnlockDialog && noteUnlockTarget != null) AlertDialog(
            onDismissRequest = { noteUnlockDialog = false; noteUnlockTarget = null; noteUnlockPassword = ""; pendingMoveNoteId = null },
            title = { Text("Unlock protected note") },
            text = { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(noteUnlockPassword, { value -> noteUnlockPassword = if (noteUnlockTarget?.protectionMethod == "PIN") value.filter(Char::isDigit) else value }, label = { Text(if (noteUnlockTarget?.protectionMethod == "PIN") "Note PIN" else "Note password") }, singleLine = true)
                if (noteUnlockTarget?.biometricWrappedKey?.isNotBlank() == true) Text("Biometric unlock is enabled.", style = MaterialTheme.typography.bodySmall)
            } },
            confirmButton = { Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                TextButton(onClick = {
                    val target = noteUnlockTarget!!
                    if (target.protectionHash != null && CredentialHasher.verify(noteUnlockPassword.toCharArray(), target.protectionHash)) {
                        val key = com.unique.select.notes.security.FolderCrypto.deriveKey(noteUnlockPassword.toCharArray(), requireNotNull(target.protectionSalt))
                        unlockedNoteKeys[target.id] = key; vm.rememberNoteKey(target.id, key)
                        noteUnlockDialog = false; noteUnlockTarget = null; noteUnlockPassword = ""
                        if (pendingMoveNoteId == target.id) requestMoveNote(target) else { editor = decryptProtectedNote(target, key); showEditor = true }
                    } else backupMessage = "Incorrect note PIN or password."
                }) { Text("Unlock") }
                TextButton(enabled = noteUnlockPassword.isNotBlank(), onClick = {
                    val target = noteUnlockTarget!!
                    if (target.protectionHash == null || !CredentialHasher.verify(noteUnlockPassword.toCharArray(), target.protectionHash)) {
                        backupMessage = "Enter the correct note PIN or password first."
                    } else runCatching {
                        val cipher = com.unique.select.notes.security.BiometricFolderKey.createNoteEncryptCipher(target.id)
                        val activity = context as? FragmentActivity ?: error("Biometric authentication is unavailable.")
                        val key = com.unique.select.notes.security.FolderCrypto.deriveKey(noteUnlockPassword.toCharArray(), requireNotNull(target.protectionSalt))
                        val prompt = BiometricPrompt(activity, ContextCompat.getMainExecutor(activity), object : BiometricPrompt.AuthenticationCallback() {
                            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                                val wrapped = com.unique.select.notes.security.BiometricFolderKey.wrapDataKey(result.cryptoObject?.cipher ?: return, key)
                                val alias = com.unique.select.notes.security.BiometricFolderKey.noteAlias(target.id)
                                vm.setNoteBiometricKey(target.id, wrapped, alias)
                                unlockedNoteKeys[target.id] = key; vm.rememberNoteKey(target.id, key)
                                noteUnlockDialog = false; noteUnlockTarget = null; noteUnlockPassword = ""
                                if (pendingMoveNoteId == target.id) requestMoveNote(target.copy(biometricWrappedKey = wrapped, biometricKeyAlias = alias)) else { editor = decryptProtectedNote(target.copy(biometricWrappedKey = wrapped, biometricKeyAlias = alias), key); showEditor = true }
                            }
                            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) { backupMessage = "Biometric setup cancelled: $errString" }
                        })
                        prompt.authenticate(BiometricPrompt.PromptInfo.Builder().setTitle("Enable biometric note protection").setSubtitle("Confirm your identity to protect this note key").setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_STRONG).setNegativeButtonText("Cancel").build(), BiometricPrompt.CryptoObject(cipher))
                    }.onFailure { backupMessage = it.message ?: "Could not enable note biometrics." }
                }) { Text("Enable biometric") }
            } },
            dismissButton = { Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                val target = noteUnlockTarget
                if (target?.biometricWrappedKey?.isNotBlank() == true) TextButton(onClick = {
                    runCatching {
                        val cipher = com.unique.select.notes.security.BiometricFolderKey.createNoteDecryptCipher(target.id, target.biometricWrappedKey!!)
                        val activity = context as? FragmentActivity ?: error("Biometric authentication is unavailable.")
                        val prompt = BiometricPrompt(activity, ContextCompat.getMainExecutor(activity), object : BiometricPrompt.AuthenticationCallback() {
                            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                                val key = com.unique.select.notes.security.BiometricFolderKey.unwrapDataKey(result.cryptoObject?.cipher ?: return, target.biometricWrappedKey!!)
                                unlockedNoteKeys[target.id] = key; vm.rememberNoteKey(target.id, key)
                                noteUnlockDialog = false; noteUnlockTarget = null
                                if (pendingMoveNoteId == target.id) requestMoveNote(target) else { editor = decryptProtectedNote(target, key); showEditor = true }
                            }
                            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) { backupMessage = "Biometric unlock cancelled: $errString" }
                        })
                        prompt.authenticate(BiometricPrompt.PromptInfo.Builder().setTitle("Unlock protected note").setSubtitle("Authenticate to decrypt this note").setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_STRONG).setNegativeButtonText("Cancel").build(), BiometricPrompt.CryptoObject(cipher))
                    }.onFailure { backupMessage = it.message ?: "Biometric unlock failed. Use the note PIN or password." }
                }) { Text("Use biometrics") }
                TextButton(onClick = { noteUnlockDialog = false; noteUnlockTarget = null; noteUnlockPassword = ""; pendingMoveNoteId = null }) { Text("Cancel") }
            } }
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
            title = { Text("Move selected folders to Trash?") },
            text = { Text(if (deleteRequiresAuth) "The selected folders and their contents will be moved to Trash. This action requires authentication." else "The selected folders and their contents will be moved to Trash.") },
            confirmButton = { TextButton(onClick = {
                if (deleteRequiresAuth) {
                    val method = prefs.getString("App Lock_method", null); val stored = prefs.getString("App Lock_credential", null)
                    if (method == null || (method != "BIOMETRIC" && stored == null)) backupMessage = "Set up App Lock before destructive actions."
                    else { pendingDeleteFolderIds = selectedFolderIds; beginDestructiveAuthentication("Delete Folders"); bulkDeleteFoldersDialog = false }
                } else {
                    (folders + hiddenFolders + archivedFolders + trashFolders).filter { it.id in selectedFolderIds }.forEach { if (page == Page.TRASH_FOLDERS || page == Page.PROTECTED_TRASH_FOLDERS) vm.purgeFolder(it) else vm.trashFolder(it) }
                    selectedFolderIds = emptySet(); bulkDeleteFoldersDialog = false
                }
            }) { Text(if (deleteRequiresAuth) "Authenticate" else "Move to Trash") } },
            dismissButton = { TextButton(onClick = { bulkDeleteFoldersDialog = false }) { Text("Cancel") } }
        )
        if (unlockTarget == "Delete Folders") AuthGateDialog("Authenticate to delete folders?", destructiveAuthMethod, unlockInput, { unlockInput = it },
            onUnlock = { supplied ->
                val method = destructiveAuthMethod
                val stored = destructiveAuthCredential
                if (method == "BIOMETRIC" || (stored != null && CredentialHasher.verify(supplied.toCharArray(), stored))) {
                    (folders + hiddenFolders + archivedFolders + trashFolders).filter { it.id in pendingDeleteFolderIds }.forEach { folder -> if (page == Page.TRASH_FOLDERS || page == Page.PROTECTED_TRASH_FOLDERS) vm.purgeFolder(folder) else vm.trashFolder(folder); vm.forgetFolderPassword(folder.id); unlockedFolderPasswords.remove(folder.id) }
                    if (selectedFolder?.let { it in pendingDeleteFolderIds } == true) selectedFolder = null
                    selectedFolderIds = emptySet(); pendingDeleteFolderIds = emptySet(); unlockTarget = null; unlockInput = ""; bulkFolderDeleteContents = false
                } else backupMessage = "Incorrect PIN or password."
            }, onBiometric = { success -> if (success) {
                (folders + hiddenFolders + archivedFolders + trashFolders).filter { it.id in pendingDeleteFolderIds }.forEach { folder -> if (page == Page.TRASH_FOLDERS || page == Page.PROTECTED_TRASH_FOLDERS) vm.purgeFolder(folder) else vm.trashFolder(folder); vm.forgetFolderPassword(folder.id); unlockedFolderPasswords.remove(folder.id) }
                if (selectedFolder?.let { it in pendingDeleteFolderIds } == true) selectedFolder = null
                selectedFolderIds = emptySet(); pendingDeleteFolderIds = emptySet(); unlockTarget = null; bulkFolderDeleteContents = false
            } }, onCancel = { unlockTarget = null; unlockInput = ""; pendingDeleteFolderIds = emptySet() })
        if (showDeleteAll) AlertDialog(
            onDismissRequest = { showDeleteAll = false; dangerousAction = null },
            title = { Text(when (dangerousAction) { "SELECTED" -> "Delete selected notes?"; "PURGE" -> "Delete note permanently?"; else -> "Delete all notes and folders?" }) },
            text = { Text(if (deleteRequiresAuth) "This destructive action requires authentication." else "This action cannot be undone.") },
            confirmButton = { TextButton(onClick = {
                showDeleteAll = false
                if (!deleteRequiresAuth) {
                    if (dangerousAction == "SELECTED") pendingDeleteIds.forEach { id -> notes.firstOrNull { it.id == id }?.let { vm.delete(it) } }
                    else if (dangerousAction == "PURGE") pendingDeleteIds.forEach { id -> notes.firstOrNull { it.id == id }?.let { vm.purge(it) } }
                    else vm.deleteAll()
                    vm.selectedIds = emptySet(); pendingDeleteIds = emptySet(); dangerousAction = null
                } else {
                    if (!destructiveAuthAvailable || (destructiveAuthMethod != "BIOMETRIC" && destructiveAuthCredential == null)) backupMessage = "Set up a PIN, password or biometric method in App Lock or Hidden Lock before destructive actions."
                    else beginDestructiveAuthentication("Delete Notes")
                }
            }) { Text(if (deleteRequiresAuth) "Authenticate" else "Confirm") } },
            dismissButton = { TextButton(onClick = { showDeleteAll = false; dangerousAction = null }) { Text("Cancel") } }
        )
        if (unlockTarget == "Delete Notes") AuthGateDialog("Authenticate to delete notes?", destructiveAuthMethod, unlockInput, { unlockInput = it },
            onUnlock = { supplied ->
                val method = destructiveAuthMethod
                val stored = destructiveAuthCredential
                if (method == "BIOMETRIC" || (stored != null && CredentialHasher.verify(supplied.toCharArray(), stored))) {
                    if (dangerousAction == "SELECTED") pendingDeleteIds.forEach { id -> notes.firstOrNull { it.id == id }?.let { vm.delete(it) } }
                    else if (dangerousAction == "PURGE") pendingDeleteIds.forEach { id -> notes.firstOrNull { it.id == id }?.let { vm.purge(it) } }
                    else vm.deleteAll()
                    vm.selectedIds = emptySet(); pendingDeleteIds = emptySet(); dangerousAction = null; unlockTarget = null; unlockInput = ""
                } else backupMessage = "Incorrect PIN or password."
            }, onBiometric = { success -> if (success) { if (dangerousAction == "SELECTED") pendingDeleteIds.forEach { id -> notes.firstOrNull { it.id == id }?.let { vm.delete(it) } } else if (dangerousAction == "PURGE") pendingDeleteIds.forEach { id -> notes.firstOrNull { it.id == id }?.let { vm.purge(it) } } else vm.deleteAll(); vm.selectedIds = emptySet(); pendingDeleteIds = emptySet(); dangerousAction = null; unlockTarget = null } }, onCancel = { unlockTarget = null; unlockInput = ""; pendingDeleteIds = emptySet(); dangerousAction = null })
        if (pinTarget != null) androidx.compose.ui.window.Dialog(onDismissRequest = { pinTarget = null }) {
            Card(shape = RoundedCornerShape(26.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Pin note", style = MaterialTheme.typography.headlineSmall)
                    Text("Choose where this note should appear.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Surface(Modifier.fillMaxWidth().clickable { vm.pinToTop(pinTarget!!, !pinTarget!!.pinnedToTop); pinTarget = null }, shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surfaceVariant) {
                        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) { Icon(Icons.Default.PushPin, null); Spacer(Modifier.width(12.dp)); Column { Text(if (pinTarget!!.pinnedToTop) "Unpin from top" else "Pin to top", fontWeight = FontWeight.SemiBold); Text("Keep this note above the regular list", style = MaterialTheme.typography.bodySmall) } }
                    }
                    Surface(Modifier.fillMaxWidth().clickable { vm.pin(pinTarget!!); pinTarget = null }, shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surfaceVariant) {
                        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) { Icon(if (pinTarget!!.pinned) Icons.Default.NotificationsOff else Icons.Default.NotificationsActive, null); Spacer(Modifier.width(12.dp)); Column { Text(if (pinTarget!!.pinned) "Unpin from notification bar" else "Pin in notification bar", fontWeight = FontWeight.SemiBold); Text(if (pinTarget!!.pinned) "Remove this note's notification" else "Show a separate persistent note notification", style = MaterialTheme.typography.bodySmall) } }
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
        fun scheduleTimerAction(action: String) {
            val note = timerNoteTarget
            val folder = timerFolderTarget
            // Capture bulk selections before closing the timer menu; the date/time picker callback runs later.
            val selectedNoteIds = bulkTimerNoteIds.toSet()
            val selectedFolderItems = (folders + hiddenFolders + archivedFolders + trashFolders).distinctBy { it.id }.filter { it.id in bulkTimerFolderIds }
            val selectedFolderIdsSnapshot = selectedFolderItems.map { it.id }.toSet()
            val targetLabel = note?.let { "note ${it.displayOrder}: ${it.title.ifBlank { "Untitled" }}" }
                ?: folder?.let { "folder ${it.displayOrder}: ${it.name}" }
                ?: "${selectedNoteIds.size + selectedFolderIdsSnapshot.size} selected items"
            pickExpiryDateTime(context, timeFormat, timeZoneId) { at ->
                if (note != null) vm.scheduleNoteExpiry(note.id, at, action)
                if (folder != null) vm.scheduleFolderExpiry(folder.id, at, action)
                selectedNoteIds.forEach { id -> vm.scheduleNoteExpiry(id, at, action) }
                selectedFolderIdsSnapshot.forEach { id -> vm.scheduleFolderExpiry(id, at, action) }
                backupMessage = "${action.lowercase(Locale.ROOT).replaceFirstChar { it.uppercase() }} timer set for $targetLabel."
            }
            timerNoteTarget = null; timerFolderTarget = null; bulkTimerNoteIds = emptySet(); bulkTimerFolderIds = emptySet()
        }
        if (unlockTarget == "Destructive Timer Lock") AuthGateDialog(
            "Authenticate destructive timer", prefs.getString("Destructive Timer Lock_method", "PIN") ?: "PIN", unlockInput, { unlockInput = it },
            onUnlock = { supplied ->
                val stored = prefs.getString("Destructive Timer Lock_credential", null)
                if (stored != null && CredentialHasher.verify(supplied.toCharArray(), stored)) {
                    val action = pendingTimerAction; pendingTimerAction = null; unlockTarget = null; unlockInput = ""
                    action?.let { scheduleTimerAction(it) }
                } else backupMessage = "Incorrect timer PIN or password."
            },
            onBiometric = { success -> if (success) { val action = pendingTimerAction; pendingTimerAction = null; unlockTarget = null; action?.let { scheduleTimerAction(it) } } },
            onCancel = { pendingTimerAction = null; unlockTarget = null; unlockInput = ""; timerNoteTarget = null; timerFolderTarget = null; bulkTimerNoteIds = emptySet(); bulkTimerFolderIds = emptySet() }
        )
        if (timerNoteTarget != null || timerFolderTarget != null || bulkTimerNoteIds.isNotEmpty() || bulkTimerFolderIds.isNotEmpty()) {
            val folderTimer = timerFolderTarget != null || bulkTimerFolderIds.isNotEmpty()
            fun chooseTimerAction(action: String) {
                if (action == "DELETE" && timerLockEnabled) {
                    pendingTimerAction = action; unlockInput = ""; unlockTarget = "Destructive Timer Lock"
                } else scheduleTimerAction(action)
            }
            androidx.compose.ui.window.Dialog(
                onDismissRequest = { timerNoteTarget = null; timerFolderTarget = null; bulkTimerNoteIds = emptySet(); bulkTimerFolderIds = emptySet() }
            ) {
                Card(shape = RoundedCornerShape(26.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(if (folderTimer) "Folder timer" else "Note timer", style = MaterialTheme.typography.headlineSmall)
                        Text("Choose what happens at the selected date and time.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        listOf(
                            Triple("SAVE", "Save on expiry", "Turn a draft into a saved item at the selected time."),
                            Triple("HIDE", "Hide on expiry", "Move the item into Hidden."),
                            Triple("ARCHIVE", "Archive on expiry", "Move the item into Archive."),
                            Triple("TRASH", "Move to Trash", "Move the item into Trash so it can be restored."),
                            Triple("DELETE", "Delete permanently", "Permanently remove the item and its contents.")
                        ).forEach { (action, label, description) ->
                            Surface(Modifier.fillMaxWidth().clickable { chooseTimerAction(action) }, shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surfaceVariant) {
                                Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Icon(when (action) { "SAVE" -> Icons.Default.Save; "HIDE" -> Icons.Default.VisibilityOff; "ARCHIVE" -> Icons.Default.Archive; "TRASH" -> Icons.Default.Delete; else -> Icons.Default.DeleteForever }, null, tint = MaterialTheme.colorScheme.primary)
                                    Spacer(Modifier.width(12.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text(label, fontWeight = FontWeight.SemiBold)
                                        Text(description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            }
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                            TextButton(onClick = { timerNoteTarget = null; timerFolderTarget = null; bulkTimerNoteIds = emptySet(); bulkTimerFolderIds = emptySet() }) { Text("Cancel") }
                        }
                    }
                }
            }
        }
        if (unlockTarget == "Stop Timers") AuthGateDialog("Authenticate to stop all delete timers?", destructiveAuthMethod, unlockInput, { unlockInput = it },
            onUnlock = { supplied ->
                val method = destructiveAuthMethod
                val stored = destructiveAuthCredential
                if (method == "BIOMETRIC" || (stored != null && CredentialHasher.verify(supplied.toCharArray(), stored))) {
                    vm.stopDeleteTimers { unlockTarget = null; unlockInput = ""; backupMessage = "All scheduled delete timers have been stopped." }
                } else backupMessage = "Incorrect PIN or password."
            }, onBiometric = { success -> if (success) {
                vm.stopDeleteTimers { unlockTarget = null; backupMessage = "All scheduled delete timers have been stopped." }
            } }, onCancel = { unlockTarget = null; unlockInput = "" })
        if (appearance) AlertDialog(onDismissRequest = { appearance = false }, title = { Text("Appearance") }, text = {
            Column { Text("Choose an interface"); listOf(ThemeMode.LIGHT, ThemeMode.DARK).forEach { m -> Row(Modifier.fillMaxWidth().clickable { theme = m; prefs.edit().putString("theme", m.name).apply() }.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) { RadioButton(theme == m, { theme = m; prefs.edit().putString("theme", m.name).apply() }); Text(if (m == ThemeMode.LIGHT) "Light" else "Dark") } } }
        }, confirmButton = { TextButton(onClick = { appearance = false }) { Text("Done") } })
        if (settings) androidx.compose.ui.window.Dialog(onDismissRequest = { settings = false }) {
            Card(shape = RoundedCornerShape(26.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    SettingCard {
                        SettingRow("App Lock", "", appLockEnabled) { enabled ->
                            if (enabled) { appLockEnabled = true; securityTarget = "App Lock"; authDialog = true }
                            else { appLockEnabled = false; prefs.edit().putBoolean("app_lock", false).apply(); if (unlockTarget == "App Lock") { appUnlocked = true; unlockTarget = null } }
                        }
                    }
                    SettingCard {
                        SettingRow("Hidden Lock", "", hiddenLockEnabled) { enabled ->
                            if (enabled) { hiddenLockEnabled = true; securityTarget = "Hidden Lock"; authDialog = true }
                            else { hiddenLockEnabled = false; prefs.edit().putBoolean("hidden_lock", false).apply() }
                        }
                    }
                    SettingCard {
                        SettingRow("Persistent notification", "", stickyNotification) { enabled ->
                            stickyNotification = enabled; prefs.edit().putBoolean("sticky_notification", enabled).apply(); NoteNotifications.show(context)
                        }
                    }
                    SettingCard {
                        SettingRow("Delete requires authentication", "", deleteRequiresAuth) { enabled ->
                            deleteRequiresAuth = enabled; prefs.edit().putBoolean("delete_requires_auth", enabled).apply()
                        }
                    }
                    SettingCard {
                        SettingRow("Destructive Timer Lock", "", timerLockEnabled) { enabled ->
                            if (enabled) { timerLockEnabled = true; securityTarget = "Destructive Timer Lock"; authMethod = AuthMethod.PIN; credential = ""; authDialog = true }
                            else { timerLockEnabled = false; prefs.edit().putBoolean("destructive_timer_lock", false).apply() }
                        }
                    }
                    SettingCard {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text("Time zone", Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
                            var timeZoneMenu by remember { mutableStateOf(false) }
                            OutlinedButton(onClick = { timeZoneQuery = ""; timeZoneMenu = true }) { Text(timeZoneId, maxLines = 1) }
                            DropdownMenu(expanded = timeZoneMenu, onDismissRequest = { timeZoneMenu = false }, modifier = Modifier.heightIn(max = 420.dp)) {
                                Column(Modifier.widthIn(min = 260.dp).padding(horizontal = 10.dp, vertical = 6.dp)) {
                                    OutlinedTextField(timeZoneQuery, { timeZoneQuery = it }, Modifier.fillMaxWidth(), singleLine = true, placeholder = { Text("Search time zones") }, leadingIcon = { Icon(Icons.Default.Search, null) })
                                    val zones = remember(timeZoneQuery) { java.util.TimeZone.getAvailableIDs().filter { it.contains(timeZoneQuery.trim(), true) }.sorted().take(80) }
                                    Column(Modifier.heightIn(max = 300.dp).verticalScroll(rememberScrollState())) {
                                        zones.forEach { zone -> DropdownMenuItem(text = { Text(zone, maxLines = 1) }, onClick = { timeZoneId = zone; prefs.edit().putString("time_zone", zone).apply(); timeZoneMenu = false; timeZoneQuery = "" }) }
                                    }
                                }
                            }
                        }
                    }
                    SettingCard {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text("Time format", Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
                            SingleChoiceSegmentedButtonRow {
                                SegmentedButton(selected = timeFormat == "12", onClick = { timeFormat = "12"; prefs.edit().putString("time_format", "12").apply() }, shape = SegmentedButtonDefaults.itemShape(0, 2)) { Text("12 h") }
                                SegmentedButton(selected = timeFormat == "24", onClick = { timeFormat = "24"; prefs.edit().putString("time_format", "24").apply() }, shape = SegmentedButtonDefaults.itemShape(1, 2)) { Text("24 h") }
                            }
                        }
                    }
                    SettingCard {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text("Language", Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
                            var languageMenu by remember { mutableStateOf(false) }
                            OutlinedButton(onClick = { languageMenu = true }) { Text(if (languageCode == "en") "English" else languageCode) }
                            DropdownMenu(expanded = languageMenu, onDismissRequest = { languageMenu = false }) {
                                DropdownMenuItem(text = { Text("English") }, onClick = { languageCode = "en"; prefs.edit().putString("language", "en").apply(); languageMenu = false })
                            }
                        }
                    }
                    SettingCard {
                        Row(Modifier.fillMaxWidth().clickable { settings = false; aboutDialog = true }.padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Info, null, tint = MaterialTheme.colorScheme.primary); Spacer(Modifier.width(12.dp)); Text("About Us", Modifier.weight(1f), fontWeight = FontWeight.SemiBold); Icon(Icons.Default.ChevronRight, null)
                        }
                    }
                    SettingCard {
                        Row(Modifier.fillMaxWidth().clickable { faqDialog = true }.padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.HelpOutline, null, tint = MaterialTheme.colorScheme.primary); Spacer(Modifier.width(12.dp)); Text("FAQ", Modifier.weight(1f), fontWeight = FontWeight.SemiBold); Icon(Icons.Default.ChevronRight, null)
                        }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) { TextButton(onClick = { settings = false }) { Text("Done") } }
                }
            }
        }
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
                    AboutDataBlock("REPOSITORY", "github.com/uniqueselect/Notes", onClick = { context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse("https://github.com/uniqueselect/Notes"))) })
                    AboutDataBlock("LICENSE", "GNU GPL v3.0")
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) { TextButton(onClick = { aboutDialog = false }) { Text("Close") } }
                }
            }
        }
        if (authDialog) AlertDialog(onDismissRequest = { /* Use Cancel to reset the selected lock safely. */ }, title = { Text("${securityTarget ?: "Security"} setup") }, text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Choose an authentication method")
                AuthMethod.values().forEach { method -> Row(verticalAlignment = Alignment.CenterVertically) { RadioButton(authMethod == method, { authMethod = method }); Text(when(method) { AuthMethod.PIN -> "PIN"; AuthMethod.PASSWORD -> "Password"; AuthMethod.BIOMETRIC -> "Fingerprint / Biometrics" }) } }
                if (authMethod != AuthMethod.BIOMETRIC) OutlinedTextField(credential, { credential = it }, label = { Text(if (authMethod == AuthMethod.PIN) "Create PIN" else "Create password") }, singleLine = true)
                else Text("Fingerprint authentication requires an enrolled biometric on this device.")
            }
        }, confirmButton = { TextButton(onClick = {
            if (authMethod == AuthMethod.BIOMETRIC) {
                val available = BiometricManager.from(context).canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG or BiometricManager.Authenticators.DEVICE_CREDENTIAL)
                if (available == BiometricManager.BIOMETRIC_SUCCESS) {
                    val enabledKey = when (securityTarget) { "App Lock" -> "app_lock"; "Hidden Lock" -> "hidden_lock"; else -> "destructive_timer_lock" }
                    prefs.edit().putString("${securityTarget}_method", "BIOMETRIC").putBoolean(enabledKey, true).apply()
                    if (securityTarget == "App Lock") appLockEnabled = true else if (securityTarget == "Hidden Lock") hiddenLockEnabled = true else timerLockEnabled = true
                    authDialog = false
                }
                else backupMessage = "No supported enrolled fingerprint or biometric is available."
            } else if (credential.length >= if (authMethod == AuthMethod.PIN) 4 else 8) {
                val enabledKey = when (securityTarget) { "App Lock" -> "app_lock"; "Hidden Lock" -> "hidden_lock"; else -> "destructive_timer_lock" }
                prefs.edit().putString("${securityTarget}_method", authMethod.name).putString("${securityTarget}_credential", CredentialHasher.encode(credential.toCharArray())).putBoolean(enabledKey, true).apply()
                if (securityTarget == "App Lock") appLockEnabled = true else if (securityTarget == "Hidden Lock") hiddenLockEnabled = true else timerLockEnabled = true
                credential = ""; authDialog = false
            } else backupMessage = if (authMethod == AuthMethod.PIN) "PIN must contain at least 4 characters." else "Password must contain at least 8 characters."
        }) { Text("Save") } }, dismissButton = { TextButton(onClick = {
            when (securityTarget) {
                "App Lock" -> { prefs.edit().putBoolean("app_lock", false).apply(); appLockEnabled = false }
                "Hidden Lock" -> { prefs.edit().putBoolean("hidden_lock", false).apply(); hiddenLockEnabled = false }
                "Destructive Timer Lock" -> { prefs.edit().putBoolean("destructive_timer_lock", false).apply(); timerLockEnabled = false }
            }
            authDialog = false; credential = ""
        }) { Text("Cancel") } })
        if (backupMessage != null) AlertDialog(onDismissRequest = { backupMessage = null }, title = { Text("Unique Select Notes") }, text = { Text(backupMessage.orEmpty()) }, confirmButton = { TextButton(onClick = { backupMessage = null }) { Text("OK") } })
    }
}

@Composable private fun AuthGateDialog(titleText: String, method: String, value: String, onValue: (String) -> Unit, onUnlock: (String) -> Unit, onBiometric: (Boolean) -> Unit, onCancel: () -> Unit = {}) {
    val activity = androidx.compose.ui.platform.LocalContext.current as? androidx.fragment.app.FragmentActivity
    AlertDialog(onDismissRequest = onCancel, title = { Text(titleText) }, text = {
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
    }, dismissButton = { TextButton(onClick = onCancel) { Text("Cancel") } })
}

@Composable private fun SettingRow(title: String, subtitle: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) { Text(title, Modifier.weight(1f), fontWeight = FontWeight.SemiBold); Switch(checked, onChange) }
}

@Composable private fun SettingCard(content: @Composable () -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
    ) { Box(Modifier.padding(horizontal = 12.dp, vertical = 5.dp)) { content() } }
}


@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FolderItemCard(
    folder: NoteFolder,
    fallbackNumber: Int,
    selected: Boolean,
    page: Page,
    timeFormat: String,
    timeZoneId: String,
    horizontal: Boolean,
    iconMode: Boolean = false,
    noteCount: Int,
    draftCount: Int,
    subfolderCount: Int = 0,
    showProtectedCover: Boolean = false,
    onOpen: () -> Unit,
    onLongPress: () -> Unit,
    onNumber: () -> Unit,
    onPin: () -> Unit,
    onNotificationPin: () -> Unit,
    onHide: () -> Unit,
    onArchive: () -> Unit,
    onTrash: () -> Unit,
    onRestore: () -> Unit,
    onPurge: () -> Unit,
    onTimer: () -> Unit,
    onBackup: () -> Unit,
    onShare: () -> Unit,
    onMove: () -> Unit = {}
) {
    if (iconMode) {
        Card(Modifier.width(116.dp).height(142.dp).combinedClickable(onClick = onOpen, onLongClick = onLongPress), shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = if (selected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceVariant)) {
            Column(Modifier.fillMaxSize().padding(9.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically)) {
                Surface(Modifier.clickable(onClick = onNumber), shape = RoundedCornerShape(8.dp), color = MaterialTheme.colorScheme.surface, border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))) { Text(fallbackNumber.toString(), Modifier.padding(horizontal = 8.dp, vertical = 3.dp), color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold) }
                Icon(if (folder.encrypted) Icons.Default.Lock else Icons.Default.Folder, null, modifier = Modifier.size(38.dp), tint = MaterialTheme.colorScheme.primary)
                Text(folder.name, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, maxLines = 2)
                Text("$noteCount notes", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            }
        }
        return
    }
    Card(
        modifier = (if (horizontal) Modifier.width(330.dp) else Modifier.fillMaxWidth()).animateContentSize(),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = if (selected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(Modifier.fillMaxWidth().combinedClickable(onClick = onOpen, onLongClick = onLongPress), verticalAlignment = Alignment.CenterVertically) {
                NumberBadge(folder.displayOrder.takeIf { it > 0 } ?: fallbackNumber, onNumber)
                val cover = remember(folder.coverImagePath, folder.encrypted, showProtectedCover) { if (folder.encrypted && !showProtectedCover) null else com.unique.select.notes.attachments.AttachmentStorage.loadBitmap(folder.coverImagePath) }
                if (cover != null) Image(cover.asImageBitmap(), contentDescription = "Folder cover", modifier = Modifier.size(width = 64.dp, height = 36.dp), contentScale = ContentScale.Crop)
                else Icon(Icons.Default.Folder, null, modifier = Modifier.size(30.dp), tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(folder.name + if (folder.isDraft) "  ·  DRAFT" else "", fontWeight = FontWeight.SemiBold, maxLines = 2)
                    Text((if (folder.encrypted) "Protected folder" else "Folder") + " · $noteCount notes · $draftCount drafts" + if (subfolderCount > 0) " · $subfolderCount subfolders" else "", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (folder.expiresAt != null) Text("Timer: ${folder.expireAction?.lowercase(Locale.ROOT)} at ${SimpleDateFormat(if (timeFormat == "24") "dd MMM, HH:mm" else "dd MMM, hh:mm a", Locale.getDefault()).apply { timeZone = java.util.TimeZone.getTimeZone(timeZoneId) }.format(Date(folder.expiresAt))}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                }
                if (folder.pinnedToTop) Icon(Icons.Default.LocationOn, "Pinned to top", tint = MaterialTheme.colorScheme.primary)
                if (folder.encrypted) Icon(Icons.Default.Lock, "Encrypted", tint = MaterialTheme.colorScheme.secondary)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TimestampChip("Created", folder.createdAt, timeFormat, timeZoneId, Modifier.weight(1f))
                TimestampChip("Updated", folder.updatedAt, timeFormat, timeZoneId, Modifier.weight(1f))
            }
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                    when (page) {
                        Page.HIDDEN_FOLDERS, Page.PROTECTED_HIDDEN_FOLDERS -> { IconButton(onClick = onHide) { Icon(Icons.Default.Visibility, "Unhide folder") }; IconButton(onClick = onPin) { Icon(Icons.Default.PushPin, "Pin folder to top") }; IconButton(onClick = onNotificationPin) { Icon(Icons.Default.NotificationsActive, "Pin folder notification") }; IconButton(onClick = onTrash) { Icon(Icons.Default.Delete, "Move folder to trash") } }
                        Page.ARCHIVE_FOLDERS, Page.PROTECTED_ARCHIVE_FOLDERS -> { IconButton(onClick = onRestore) { Icon(Icons.Default.Restore, "Restore folder") }; IconButton(onClick = onMove) { Icon(Icons.Default.Folder, "Move folder") }; IconButton(onClick = onPin) { Icon(Icons.Default.PushPin, "Pin folder") }; IconButton(onClick = onNotificationPin) { Icon(Icons.Default.NotificationsActive, "Pin folder notification") }; IconButton(onClick = onHide) { Icon(Icons.Default.VisibilityOff, "Hide folder") }; IconButton(onClick = onTrash) { Icon(Icons.Default.Delete, "Move folder to trash") } }
                        Page.TRASH_FOLDERS, Page.PROTECTED_TRASH_FOLDERS -> { IconButton(onClick = onRestore) { Icon(Icons.Default.Restore, "Restore folder") }; IconButton(onClick = onMove) { Icon(Icons.Default.Folder, "Move folder") }; IconButton(onClick = onPin) { Icon(Icons.Default.PushPin, "Pin folder") }; IconButton(onClick = onNotificationPin) { Icon(Icons.Default.NotificationsActive, "Pin folder notification") }; IconButton(onClick = onHide) { Icon(Icons.Default.VisibilityOff, "Hide folder") }; IconButton(onClick = onPurge) { Icon(Icons.Default.DeleteForever, "Delete folder permanently") } }
                        else -> {
                            IconButton(onClick = onPin) { Icon(Icons.Default.PushPin, if (folder.pinnedToTop) "Unpin folder from top" else "Pin folder to top") }
                            IconButton(onClick = onNotificationPin) { Icon(Icons.Default.NotificationsActive, if (folder.pinnedNotification) "Unpin folder notification" else "Pin folder in notification bar") }
                            IconButton(onClick = onHide) { Icon(Icons.Default.VisibilityOff, "Hide folder") }
                            IconButton(onClick = onArchive) { Icon(Icons.Default.Archive, "Archive folder") }
                            IconButton(onClick = onTrash) { Icon(Icons.Default.Delete, "Move folder to trash") }
                        }
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onTimer) { Icon(Icons.Default.Timer, "Set folder timer") }
                    IconButton(onClick = onBackup) { Icon(Icons.Default.Backup, "Backup folder") }
                    IconButton(onClick = onShare) { Icon(Icons.Default.Share, "Share folder") }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable private fun NoteCard(note: Note, page: Page, timeFormat: String, timeZoneId: String, number: Int, onNumberClick: () -> Unit, selected: Boolean, onLongPress: () -> Unit, onEdit: () -> Unit, onPin: () -> Unit, onTimer: () -> Unit, onHide: () -> Unit, onArchive: () -> Unit, onMove: () -> Unit, onDelete: () -> Unit, onRestore: () -> Unit, onPurge: () -> Unit, iconMode: Boolean = false, horizontalMode: Boolean = false) {
    val context = androidx.compose.ui.platform.LocalContext.current
    if (iconMode) {
        Card(Modifier.width(116.dp).height(142.dp).combinedClickable(enabled = page != Page.TRASH, onClick = onEdit, onLongClick = onLongPress), shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = if (selected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceVariant)) {
            Column(Modifier.fillMaxSize().padding(9.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically)) {
                Surface(Modifier.clickable(onClick = onNumberClick), shape = RoundedCornerShape(8.dp), color = MaterialTheme.colorScheme.surface, border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))) { Text(number.toString(), Modifier.padding(horizontal = 8.dp, vertical = 3.dp), color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold) }
                Icon(if (note.isProtected || note.encrypted) Icons.Default.Lock else Icons.Default.Description, null, modifier = Modifier.size(38.dp), tint = MaterialTheme.colorScheme.primary)
                Text(note.title.ifBlank { "Untitled" }, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, maxLines = 2)
                if (note.pinned || note.pinnedToTop) Icon(Icons.Default.PushPin, null, tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(14.dp))
            }
        }
        return
    }
    Card((if (horizontalMode) Modifier.width(330.dp) else Modifier.fillMaxWidth()).animateContentSize().combinedClickable(enabled = page != Page.TRASH, onClick = onEdit, onLongClick = onLongPress), shape = RoundedCornerShape(26.dp), colors = CardDefaults.cardColors(containerColor = if (selected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceVariant)) {
        Column(Modifier.padding(16.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                NumberBadge(number, onNumberClick)
                Text(note.title.ifBlank { note.content.take(44) } + if (note.isDraft) "  ·  DRAFT" else "", Modifier.weight(1f), fontWeight = FontWeight.SemiBold, maxLines = 2)
                if (note.pinnedToTop) Icon(Icons.Default.LocationOn, "Pinned to top", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(19.dp))
                if (note.pinned) Icon(Icons.Default.NotificationsActive, "Pinned in notification bar", tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(19.dp))
                if (note.isProtected) Icon(Icons.Default.Lock, "Protected note", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
            }
            remember(note.imagePath) { com.unique.select.notes.attachments.AttachmentStorage.loadBitmap(note.imagePath) }?.let { bitmap ->
                Image(bitmap.asImageBitmap(), contentDescription = "Note attachment", modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f), contentScale = ContentScale.Crop)
            }
            if (!note.fileAttachmentName.isNullOrBlank()) {
                Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(10.dp), color = MaterialTheme.colorScheme.surface.copy(alpha = 0.42f)) {
                    Row(Modifier.fillMaxWidth().clickable { openNoteAttachment(context, note.fileAttachmentPath, note.fileAttachmentName, note.fileAttachmentMimeType) }.padding(9.dp), verticalAlignment = Alignment.CenterVertically) { Icon(Icons.Default.InsertDriveFile, null, tint = MaterialTheme.colorScheme.primary); Spacer(Modifier.width(8.dp)); Text(note.fileAttachmentName!!, Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, maxLines = 1); Icon(Icons.Default.OpenInNew, null, tint = MaterialTheme.colorScheme.primary) }
                }
            }
            if (note.title.isNotBlank() && note.content.isNotBlank()) {
                Spacer(Modifier.height(8.dp))
                Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surface.copy(alpha = 0.42f)) {
                    Text(note.content, Modifier.padding(10.dp), style = MaterialTheme.typography.bodyMedium, maxLines = 4)
                }
            }
            if (note.expiresAt != null) Text("Timer: ${note.expireAction?.lowercase(Locale.ROOT)} at ${SimpleDateFormat(if (timeFormat == "24") "dd MMM, HH:mm" else "dd MMM, hh:mm a", Locale.getDefault()).apply { timeZone = java.util.TimeZone.getTimeZone(timeZoneId) }.format(Date(note.expiresAt))}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TimestampChip("Created", note.createdAt, timeFormat, timeZoneId, Modifier.weight(1f))
                TimestampChip("Updated", note.updatedAt, timeFormat, timeZoneId, Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
                if (page == Page.TRASH) { IconButton(onClick = onRestore) { Icon(Icons.Default.Restore, "Move to Notes") }; IconButton(onClick = onArchive) { Icon(Icons.Default.Archive, "Move to Archive") }; IconButton(onClick = onMove) { Icon(Icons.Default.Folder, "Move to folder") }; IconButton(onClick = onPin) { Icon(Icons.Default.PushPin, "Pin") }; IconButton(onClick = onHide) { Icon(Icons.Default.VisibilityOff, "Hide") }; IconButton(onClick = onPurge) { Icon(Icons.Default.DeleteForever, "Delete permanently") }; IconButton(onClick = onTimer) { Icon(Icons.Default.Timer, "Set timer") }
                }
                else if (page == Page.ARCHIVE) { IconButton(onClick = onRestore) { Icon(Icons.Default.Restore, "Move back to Notes") }; IconButton(onClick = onDelete) { Icon(Icons.Default.Delete, "Move to Trash") }; IconButton(onClick = onPin) { Icon(Icons.Default.PushPin, "Pin") }; IconButton(onClick = onHide) { Icon(Icons.Default.VisibilityOff, "Hide") }; IconButton(onClick = onTimer) { Icon(Icons.Default.Timer, "Set timer") } }
                else { IconButton(onClick = onPin) { Icon(Icons.Default.PushPin, if (note.pinned) "Unpin" else "Pin") }; IconButton(onClick = onHide) { Icon(Icons.Default.VisibilityOff, "Hide") }; IconButton(onClick = onArchive) { Icon(Icons.Default.Archive, "Archive") }; IconButton(onClick = onDelete) { Icon(Icons.Default.Delete, "Move to trash") }; IconButton(onClick = onTimer) { Icon(Icons.Default.Timer, "Set timer") } }
            }
        }
    }
}

@Composable private fun NumberBadge(number: Int, onClick: () -> Unit) {
    Surface(
        modifier = Modifier.clickable(onClick = onClick),
        shape = RoundedCornerShape(9.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.72f),
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.55f))
    ) {
        Text(number.toString(), Modifier.padding(horizontal = 10.dp, vertical = 5.dp), color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelLarge)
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

private fun pickExpiryDateTime(context: Context, timeFormat: String, timeZoneId: String, onSelected: (Long) -> Unit) {
    val zone = java.util.TimeZone.getTimeZone(timeZoneId)
    val now = java.util.Calendar.getInstance(zone)
    android.app.DatePickerDialog(context, { _, year, month, day ->
        val selected = java.util.Calendar.getInstance(zone).apply { set(year, month, day) }
        android.app.TimePickerDialog(context, { _, hour, minute ->
            selected.set(java.util.Calendar.HOUR_OF_DAY, hour)
            selected.set(java.util.Calendar.MINUTE, minute)
            selected.set(java.util.Calendar.SECOND, 0)
            selected.set(java.util.Calendar.MILLISECOND, 0)
            if (selected.timeInMillis > System.currentTimeMillis()) onSelected(selected.timeInMillis)
        }, now.get(java.util.Calendar.HOUR_OF_DAY), now.get(java.util.Calendar.MINUTE), timeFormat == "24").show()
    }, now.get(java.util.Calendar.YEAR), now.get(java.util.Calendar.MONTH), now.get(java.util.Calendar.DAY_OF_MONTH)).show()
}

private fun folderTreeRequiresProtection(rootIds: Set<Long>, allFolders: List<NoteFolder>, allNotes: List<Note>): Boolean {
    val ids = rootIds.toMutableSet()
    var changed = true
    while (changed) {
        changed = false
        allFolders.filter { it.parentFolderId != null && it.parentFolderId in ids && it.id !in ids }.forEach { if (ids.add(it.id)) changed = true }
    }
    return allFolders.any { it.id in ids && it.encrypted } || allNotes.any { it.folderId != null && it.folderId in ids && it.isProtected }
}

private fun openNoteAttachment(context: Context, path: String?, name: String?, mimeType: String?) {
    runCatching {
        val bytes = com.unique.select.notes.attachments.AttachmentStorage.readPlainBytes(path) ?: error("Attachment is unavailable.")
        val safeName = (name ?: "attachment").replace(Regex("[^A-Za-z0-9._-]"), "_").take(100).ifBlank { "attachment" }
        val directory = java.io.File(context.cacheDir, "opened-attachments").apply { mkdirs() }
        val file = java.io.File(directory, safeName)
        file.writeBytes(bytes)
        val uri = androidx.core.content.FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val view = android.content.Intent(android.content.Intent.ACTION_VIEW).apply {
            setDataAndType(uri, mimeType ?: "application/octet-stream")
            addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(android.content.Intent.createChooser(view, "Open attachment"))
    }.onFailure { android.util.Log.e("UniqueSelectNotes", "Could not open note attachment", it) }
}

private fun launchExportActivity(
    context: Context,
    noteId: Long? = null,
    folderId: Long? = null,
    noteIds: Set<Long>? = null,
    folderIds: Set<Long>? = null,
    protectedDefault: Boolean = false,
    shareMode: Boolean = true
) {
    val intent = android.content.Intent(context, BackupActivity::class.java)
        .putExtra("share_mode", shareMode)
        .putExtra("protected_default", protectedDefault)
    noteId?.let { intent.putExtra(NoteNotifications.EXTRA_NOTE_ID, it) }
    folderId?.let { intent.putExtra("folder_id", it) }
    noteIds?.let { intent.putExtra("note_ids", it.toLongArray()) }
    folderIds?.let { intent.putExtra("folder_ids", it.toLongArray()) }
    context.startActivity(intent)
}

private fun shareTextAndImages(context: Context, title: String, text: String, imagePaths: List<String?>) {
    val uris = ArrayList<android.net.Uri>()
    imagePaths.filterNotNull().distinct().forEachIndexed { index, path ->
        runCatching {
            val bytes = com.unique.select.notes.attachments.AttachmentStorage.readPlainBytes(path) ?: error("Attachment unavailable")
            val file = File(context.cacheDir, "share-${System.currentTimeMillis()}-$index.jpg").apply { writeBytes(bytes) }
            uris += FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        }
    }
    val intent = if (uris.isEmpty()) {
        android.content.Intent(android.content.Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(android.content.Intent.EXTRA_TITLE, title)
            putExtra(android.content.Intent.EXTRA_TEXT, text)
        }
    } else {
        android.content.Intent(android.content.Intent.ACTION_SEND_MULTIPLE).apply {
            type = "image/*"
            putExtra(android.content.Intent.EXTRA_TITLE, title)
            putExtra(android.content.Intent.EXTRA_TEXT, text)
            putParcelableArrayListExtra(android.content.Intent.EXTRA_STREAM, uris)
            clipData = android.content.ClipData.newUri(context.contentResolver, title, uris.first()).also { clip ->
                uris.drop(1).forEach { clip.addItem(android.content.ClipData.Item(it)) }
            }
            addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }
    context.startActivity(android.content.Intent.createChooser(intent, "Share $title"))
}

private fun shareTextWithImage(context: Context, title: String, text: String, imagePath: String?) =
    shareTextAndImages(context, title, text, listOf(imagePath))

private fun shareFolderTrees(
    context: Context,
    roots: List<NoteFolder>,
    allFolders: List<NoteFolder>,
    allNotes: List<Note>,
    unlockedFolderPasswords: Map<Long, String>,
    unlockedFolderKeys: Map<Long, javax.crypto.spec.SecretKeySpec>,
    unlockedNoteKeys: Map<Long, javax.crypto.spec.SecretKeySpec>
) {
    val output = StringBuilder()
    val images = mutableListOf<String?>()
    val children = allFolders.groupBy { it.parentFolderId }
    val visited = mutableSetOf<Long>()

    fun visit(folder: NoteFolder, depth: Int) {
        if (!visited.add(folder.id)) return
        val indent = "  ".repeat(depth)
        output.append(indent).append("📁 ").append(folder.name).append('\n')
        val folderKey = if (!folder.encrypted) null else unlockedFolderKeys[folder.id] ?: runCatching {
            val password = unlockedFolderPasswords[folder.id] ?: error("Folder locked")
            com.unique.select.notes.security.FolderCrypto.deriveKey(password.toCharArray(), requireNotNull(folder.salt))
        }.getOrNull()
        if (folder.encrypted && folderKey == null) {
            output.append(indent).append("  [Folder locked — unlock before sharing its contents]").append('\n')
            return
        }
        images += folder.coverImagePath
        allNotes.filter { it.folderId == folder.id && !it.isDraft }.sortedBy { it.displayOrder }.forEach { stored ->
            var note = stored
            if (note.encrypted) {
                if (folderKey == null) {
                    output.append(indent).append("  [Encrypted note not included]").append('\n')
                    return@forEach
                }
                note = runCatching {
                    note.copy(title = com.unique.select.notes.security.FolderCrypto.decrypt(note.title, folderKey), content = com.unique.select.notes.security.FolderCrypto.decrypt(note.content, folderKey))
                }.getOrElse {
                    output.append(indent).append("  [Encrypted note could not be decrypted]").append('\n')
                    return@forEach
                }
            }
            if (note.isProtected) {
                val noteKey = unlockedNoteKeys[note.id]
                if (noteKey == null) {
                    output.append(indent).append("  [Protected note not included — unlock first]").append('\n')
                    return@forEach
                }
                note = runCatching {
                    note.copy(title = com.unique.select.notes.security.FolderCrypto.decrypt(note.title, noteKey), content = com.unique.select.notes.security.FolderCrypto.decrypt(note.content, noteKey))
                }.getOrElse {
                    output.append(indent).append("  [Protected note could not be decrypted]").append('\n')
                    return@forEach
                }
            }
            output.append(indent).append("  ").append(note.title).append('\n')
                .append(indent).append("  ").append(note.content).append("\n\n")
            images += note.imagePath
        }
        children[folder.id].orEmpty().filter { !it.isDraft && it.hidden == folder.hidden && it.archived == folder.archived && (it.deletedAt != null) == (folder.deletedAt != null) }
            .sortedBy { it.displayOrder }.forEach { visit(it, depth + 1) }
    }

    roots.forEach { visit(it, 0) }
    shareTextAndImages(context, if (roots.size == 1) roots.first().name else "Selected folders", output.toString(), images)
}

private fun shareFolderTree(
    context: Context,
    root: NoteFolder,
    allFolders: List<NoteFolder>,
    allNotes: List<Note>,
    unlockedFolderPasswords: Map<Long, String>,
    unlockedFolderKeys: Map<Long, javax.crypto.spec.SecretKeySpec>,
    unlockedNoteKeys: Map<Long, javax.crypto.spec.SecretKeySpec>
) = shareFolderTrees(context, listOf(root), allFolders, allNotes, unlockedFolderPasswords, unlockedFolderKeys, unlockedNoteKeys)

@Composable private fun SelectionActionTile(label: String, icon: ImageVector, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Surface(modifier.heightIn(min = 58.dp).clickable(onClick = onClick), shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surfaceVariant) {
        Column(Modifier.fillMaxWidth().padding(vertical = 7.dp, horizontal = 4.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Icon(icon, contentDescription = label, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
            Text(label, style = MaterialTheme.typography.labelSmall, maxLines = 1)
        }
    }
}

@Composable private fun EditorActionTile(label: String, icon: ImageVector, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    Surface(
        modifier = modifier.heightIn(min = 66.dp).clickable(enabled = enabled, onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = if (enabled) 1f else 0.55f)
    ) {
        Column(Modifier.fillMaxWidth().padding(vertical = 8.dp, horizontal = 3.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Icon(icon, null, tint = if (enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.35f))
            Spacer(Modifier.height(3.dp))
            Text(label, style = MaterialTheme.typography.labelSmall, maxLines = 1)
        }
    }
}

@Composable private fun AboutDataBlock(label: String, value: String, onClick: (() -> Unit)? = null) {
    Surface(color = MaterialTheme.colorScheme.surfaceVariant, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth().then(if (onClick != null) Modifier.clickable { onClick() } else Modifier)) {
        Column(Modifier.padding(12.dp)) {
            Text("> $label", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold, fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace)
            Text(value, style = MaterialTheme.typography.bodyMedium, color = if (onClick != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface, fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace)
        }
    }
}

@Composable private fun NoteEditor(
    note: Note?,
    onDismiss: () -> Unit,
    onBackup: (Note) -> Unit,
    onShare: (Note) -> Unit,
    onDraftChange: (Note, String?, (Long) -> Unit) -> Unit,
    onPin: (Note) -> Unit,
    onTimer: (Note) -> Unit,
    onHide: (Note) -> Unit,
    onDelete: (Note) -> Unit,
    onBiometricKeySaved: (Long, String, String) -> Unit,
    onSave: (Note, String?) -> Unit
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var currentNote by remember(note?.id) { mutableStateOf(note) }
    var title by remember(note?.id) { mutableStateOf(note?.title ?: "") }
    var imagePath by remember(note?.id) { mutableStateOf(note?.imagePath) }
    var fileAttachmentPath by remember(note?.id) { mutableStateOf(note?.fileAttachmentPath) }
    var fileAttachmentName by remember(note?.id) { mutableStateOf(note?.fileAttachmentName) }
    var fileAttachmentMimeType by remember(note?.id) { mutableStateOf(note?.fileAttachmentMimeType) }
    var bodyValue by remember(note?.id) { mutableStateOf(TextFieldValue(note?.content ?: "")) }
    val content = bodyValue.text
    var plainMode by remember(note?.id) { mutableStateOf(false) }
    var isProtected by remember(note?.id) { mutableStateOf(note?.isProtected ?: false) }
    var protectionMethod by remember(note?.id) { mutableStateOf(note?.protectionMethod ?: "PASSWORD") }
    var protectionHash by remember(note?.id) { mutableStateOf(note?.protectionHash) }
    var protectionSalt by remember(note?.id) { mutableStateOf(note?.protectionSalt) }
    var biometricWrappedKey by remember(note?.id) { mutableStateOf(note?.biometricWrappedKey) }
    var biometricKeyAlias by remember(note?.id) { mutableStateOf(note?.biometricKeyAlias) }
    var protectionCredential by remember(note?.id) { mutableStateOf("") }
    var protectDialog by remember { mutableStateOf(false) }
    var biometricStatus by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    var autosaveJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    fun persistDraftNow() {
        autosaveJob?.cancel()
        autosaveJob = null
        val base = currentNote ?: Note(content = "")
        onDraftChange(base.copy(title = title, content = content, imagePath = imagePath, fileAttachmentPath = fileAttachmentPath, fileAttachmentName = fileAttachmentName, fileAttachmentMimeType = fileAttachmentMimeType, isProtected = isProtected, protectionMethod = protectionMethod, protectionHash = protectionHash, protectionSalt = protectionSalt, biometricWrappedKey = biometricWrappedKey, biometricKeyAlias = biometricKeyAlias, isDraft = true), protectionCredential.takeIf { isProtected && it.isNotBlank() }) { id ->
            currentNote = base.copy(id = id, title = title, content = content, imagePath = imagePath, fileAttachmentPath = fileAttachmentPath, fileAttachmentName = fileAttachmentName, fileAttachmentMimeType = fileAttachmentMimeType, isProtected = isProtected, protectionMethod = protectionMethod, protectionHash = protectionHash, protectionSalt = protectionSalt, biometricWrappedKey = biometricWrappedKey, biometricKeyAlias = biometricKeyAlias, isDraft = true)
        }
    }
    fun enableBiometricForCurrentNote() {
        if (!isProtected || protectionSalt.isNullOrBlank() || protectionCredential.isBlank()) {
            biometricStatus = "Enter and confirm the note PIN or password first."
            return
        }
        val base = currentNote ?: Note(content = "")
        val draft = base.copy(
            title = title, content = content, imagePath = imagePath, fileAttachmentPath = fileAttachmentPath, fileAttachmentName = fileAttachmentName, fileAttachmentMimeType = fileAttachmentMimeType, isProtected = true,
            protectionMethod = protectionMethod, protectionHash = protectionHash,
            protectionSalt = protectionSalt, isDraft = true
        )
        val credentialCopy = protectionCredential.toCharArray()
        onDraftChange(draft, protectionCredential) { id ->
            currentNote = draft.copy(id = id)
            runCatching {
                val activity = context as? FragmentActivity ?: error("Biometric authentication is unavailable.")
                val alias = com.unique.select.notes.security.BiometricFolderKey.noteAlias(id)
                val cipher = com.unique.select.notes.security.BiometricFolderKey.createEncryptCipherForAlias(alias)
                val key = com.unique.select.notes.security.FolderCrypto.deriveKey(credentialCopy, protectionSalt!!)
                credentialCopy.fill('\u0000')
                val prompt = BiometricPrompt(activity, ContextCompat.getMainExecutor(activity), object : BiometricPrompt.AuthenticationCallback() {
                    override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                        runCatching {
                            val authenticatedCipher = result.cryptoObject?.cipher ?: error("Biometric cipher unavailable.")
                            val wrapped = com.unique.select.notes.security.BiometricFolderKey.wrapDataKey(authenticatedCipher, key)
                            biometricWrappedKey = wrapped
                            biometricKeyAlias = alias
                            onBiometricKeySaved(id, wrapped, alias)
                            protectionCredential = ""
                            biometricStatus = "Biometric unlock enabled."
                        }.onFailure { biometricStatus = it.message ?: "Could not save biometric key." }
                    }
                    override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                        biometricStatus = "Biometric setup cancelled: $errString"
                    }
                })
                prompt.authenticate(
                    BiometricPrompt.PromptInfo.Builder()
                        .setTitle("Enable biometric note unlock")
                        .setSubtitle("Confirm your identity to protect this note")
                        .setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_STRONG)
                        .setNegativeButtonText("Cancel")
                        .build(),
                    BiometricPrompt.CryptoObject(cipher)
                )
            }.onFailure { biometricStatus = it.message ?: "Biometric setup failed." }
        }
    }
    fun queueDraftSave() {
        autosaveJob?.cancel()
        autosaveJob = scope.launch { kotlinx.coroutines.delay(350); autosaveJob = null; persistDraftNow() }
    }
    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) scope.launch(Dispatchers.IO) {
            runCatching { com.unique.select.notes.attachments.AttachmentStorage.saveNormalizedImage(context, uri, "note") }
                .onSuccess { path -> kotlinx.coroutines.withContext(Dispatchers.Main) { imagePath?.takeIf { it != path }?.let { java.io.File(it).delete() }; imagePath = path; queueDraftSave() } }
                .onFailure { error -> android.util.Log.e("UniqueSelectNotes", "Note image attachment failed", error) }
        }
    }
    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch(Dispatchers.IO) {
            runCatching { com.unique.select.notes.attachments.AttachmentStorage.saveFile(context, uri, "note-file") }
                .onSuccess { file -> kotlinx.coroutines.withContext(Dispatchers.Main) { fileAttachmentPath?.takeIf { it != file.path }?.let { java.io.File(it).delete() }; fileAttachmentPath = file.path; fileAttachmentName = file.name; fileAttachmentMimeType = file.mimeType; queueDraftSave() } }
                .onFailure { error -> android.util.Log.e("UniqueSelectNotes", "Note file attachment failed", error) }
        }
    }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_STOP) persistDraftNow() }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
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
                Text(if (currentNote == null || currentNote?.id == 0L) "New Note" else if (currentNote?.isDraft == true) "Draft Note" else "Edit Note", style = MaterialTheme.typography.headlineSmall)
                OutlinedTextField(title, { title = it; queueDraftSave() }, Modifier.fillMaxWidth(), label = { Text("Title") }, singleLine = true)
                Spacer(Modifier.height(8.dp))
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("Plain mode", Modifier.weight(1f), style = MaterialTheme.typography.labelLarge)
                    Switch(plainMode, { plainMode = it })
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Start) {
                    OutlinedButton(onClick = { imagePicker.launch("image/*") }) {
                        Icon(Icons.Default.Image, null); Spacer(Modifier.width(8.dp)); Text(if (imagePath == null) "Attach image" else "Change image")
                    }
                    OutlinedButton(onClick = { filePicker.launch(arrayOf("*/*")) }) {
                        Icon(Icons.Default.AttachFile, null); Spacer(Modifier.width(6.dp)); Text("Attach file")
                    }
                }
                if (fileAttachmentName != null) Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surfaceVariant) {
                    Row(Modifier.padding(horizontal = 10.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.InsertDriveFile, null, tint = MaterialTheme.colorScheme.primary); Spacer(Modifier.width(8.dp)); Text(fileAttachmentName!!, Modifier.weight(1f).clickable { openNoteAttachment(context, fileAttachmentPath, fileAttachmentName, fileAttachmentMimeType) }, maxLines = 1); IconButton(onClick = { fileAttachmentPath?.let { java.io.File(it).delete() }; fileAttachmentPath = null; fileAttachmentName = null; fileAttachmentMimeType = null; queueDraftSave() }) { Icon(Icons.Default.Close, "Remove attachment") }
                    }
                }
                remember(imagePath) { com.unique.select.notes.attachments.AttachmentStorage.loadBitmap(imagePath) }?.let { bitmap ->
                    Image(bitmap.asImageBitmap(), contentDescription = "Note attachment", modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f), contentScale = ContentScale.Crop)
                }
                OutlinedTextField(
                    bodyValue, { bodyValue = it; queueDraftSave() },
                    Modifier.fillMaxWidth().weight(1f),
                    label = { Text("Note description") },
                    placeholder = { Text("Write your note…") },
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                        capitalization = if (plainMode) androidx.compose.ui.text.input.KeyboardCapitalization.None else androidx.compose.ui.text.input.KeyboardCapitalization.Sentences,
                        autoCorrect = !plainMode
                    ),
                    shape = RoundedCornerShape(18.dp),
                    minLines = 6
                )
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        EditorActionTile("Cancel", Icons.Default.Close, Modifier.weight(1f)) { persistDraftNow(); onDismiss() }
                        EditorActionTile("Pin", Icons.Default.PushPin, Modifier.weight(1f), enabled = currentNote?.id?.let { it > 0L } == true) { currentNote?.let(onPin) }
                        EditorActionTile("Hide", Icons.Default.VisibilityOff, Modifier.weight(1f), enabled = currentNote?.id?.let { it > 0L } == true) { currentNote?.let(onHide) }
                        EditorActionTile("Backup", Icons.Default.Backup, Modifier.weight(1f), enabled = currentNote?.id?.let { it > 0L } == true) { currentNote?.let(onBackup) }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        EditorActionTile(if (isProtected) "Protected" else "Protect", if (isProtected) Icons.Default.Lock else Icons.Default.LockOpen, Modifier.weight(1f), enabled = currentNote?.encrypted != true) { protectDialog = true }
                        EditorActionTile("Share", Icons.Default.Share, Modifier.weight(1f), enabled = currentNote?.id?.let { it > 0L } == true) { currentNote?.let(onShare) }
                        EditorActionTile("Timer", Icons.Default.Timer, Modifier.weight(1f), enabled = title.isNotBlank() || content.isNotBlank()) {
                            val base = currentNote ?: Note(content = "")
                            val draft = base.copy(title = title, content = content, imagePath = imagePath, fileAttachmentPath = fileAttachmentPath, fileAttachmentName = fileAttachmentName, fileAttachmentMimeType = fileAttachmentMimeType, isProtected = isProtected, protectionMethod = protectionMethod, protectionHash = protectionHash, protectionSalt = protectionSalt, biometricWrappedKey = biometricWrappedKey, biometricKeyAlias = biometricKeyAlias, isDraft = true)
                            onDraftChange(draft, protectionCredential.takeIf { isProtected && it.isNotBlank() }) { id -> val savedDraft = draft.copy(id = id); currentNote = savedDraft; onTimer(savedDraft) }
                        }
                        EditorActionTile("Save", Icons.Default.Save, Modifier.weight(1f), enabled = title.isNotBlank() || content.isNotBlank()) {
                            autosaveJob?.cancel()
                            onSave((currentNote ?: Note(content = "")).copy(title = title.trim(), content = content, imagePath = imagePath, fileAttachmentPath = fileAttachmentPath, fileAttachmentName = fileAttachmentName, fileAttachmentMimeType = fileAttachmentMimeType, isProtected = isProtected, protectionMethod = protectionMethod, protectionHash = protectionHash, protectionSalt = protectionSalt, biometricWrappedKey = biometricWrappedKey, biometricKeyAlias = biometricKeyAlias, isDraft = false), protectionCredential.takeIf { isProtected && it.isNotBlank() })
                        }
                    }
                }
            }
        }
    }
    if (protectDialog) AlertDialog(
        onDismissRequest = { protectDialog = false },
        title = { Text(if (isProtected) "Note protection" else "Protect note") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (!isProtected) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = protectionMethod == "PIN", onClick = { protectionMethod = "PIN"; protectionCredential = "" }, label = { Text("PIN") })
                        FilterChip(selected = protectionMethod == "PASSWORD", onClick = { protectionMethod = "PASSWORD"; protectionCredential = "" }, label = { Text("Password") })
                    }
                    OutlinedTextField(protectionCredential, { value -> protectionCredential = if (protectionMethod == "PIN") value.filter(Char::isDigit) else value }, label = { Text(if (protectionMethod == "PIN") "PIN (4+ digits)" else "Password (8+ characters)") }, singleLine = true)
                    Text("Protected notes are encrypted before being saved. The credential is required to unlock them.", style = MaterialTheme.typography.bodySmall)
                } else {
                    Text("This note is encrypted. Remove protection to save it as a normal note.")
                    if (biometricWrappedKey?.isNotBlank() == true) Text("Biometric unlock is enabled.", color = MaterialTheme.colorScheme.primary)
                }
                if (biometricStatus.isNotBlank()) Text(biometricStatus, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (isProtected) {
                    TextButton(enabled = protectionCredential.isNotBlank(), onClick = { protectDialog = false; enableBiometricForCurrentNote() }) { Text("Enable biometrics") }
                    TextButton(onClick = {
                        isProtected = false; protectionHash = null; protectionSalt = null; biometricWrappedKey = null; biometricKeyAlias = null; protectionCredential = ""; protectDialog = false; queueDraftSave()
                    }) { Text("Remove protection") }
                } else TextButton(enabled = protectionCredential.length >= if (protectionMethod == "PIN") 4 else 8, onClick = {
                    protectionSalt = com.unique.select.notes.security.FolderCrypto.newSalt()
                    protectionHash = CredentialHasher.encode(protectionCredential.toCharArray())
                    biometricWrappedKey = null; biometricKeyAlias = null
                    isProtected = true; protectDialog = false; queueDraftSave()
                }) { Text("Protect") }
            }
        },
        dismissButton = { TextButton(onClick = { protectDialog = false }) { Text("Cancel") } }
    )

}
