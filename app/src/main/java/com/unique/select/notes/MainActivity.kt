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
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.scaleIn
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.Image
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.lazy.grid.itemsIndexed as gridItemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.foundation.lazy.staggeredgrid.itemsIndexed as staggeredItemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
                val now = System.currentTimeMillis()
                repo.allForBackup().filter { (it.expiresAt ?: 0L) > now }.forEach { item ->
                    com.unique.select.notes.timers.ExpiryScheduler.refreshCountdownNotification(applicationContext, item.id, "NOTE", item.expireAction ?: "SAVE", item.expiresAt!!)
                }
                repo.allFolders().filter { (it.expiresAt ?: 0L) > now }.forEach { item ->
                    com.unique.select.notes.timers.ExpiryScheduler.refreshCountdownNotification(applicationContext, item.id, "FOLDER", item.expireAction ?: "SAVE", item.expiresAt!!)
                }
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
    val folderAttachments = repo.folderAttachments.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    fun addFolderAttachment(folderId: Long, attachment: com.unique.select.notes.attachments.AttachmentStorage.StoredFile) = viewModelScope.launch(Dispatchers.IO) {
        runCatching { repo.addFolderAttachment(folderId, attachment) }.onFailure { android.util.Log.e("UniqueSelectNotes", "Could not add folder file", it) }
    }
    fun removeFolderAttachment(attachment: FolderAttachment) = viewModelScope.launch(Dispatchers.IO) { repo.removeFolderAttachment(attachment) }
    fun moveAttachmentsToFolder(ids: List<Long>, targetFolderId: Long) = viewModelScope.launch(Dispatchers.IO) { runCatching { repo.moveAttachmentsToFolder(ids, targetFolderId) } }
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
    fun setNotificationPin(note: Note, enabled: Boolean) = viewModelScope.launch { repo.setNotificationPin(note, enabled); NoteNotifications.refreshPinned(app, repo) }
    fun pinToTop(note: Note, enabled: Boolean) = viewModelScope.launch { repo.pinToTop(note, enabled) }
    fun assignNoteNumber(id: Long, number: Int) = viewModelScope.launch { repo.assignNoteNumber(id, number) }
    fun assignFolderNumber(id: Long, number: Int) = viewModelScope.launch { repo.assignFolderNumber(id, number) }
    fun assignPinnedNoteOrder(id: Long, number: Int) = viewModelScope.launch { repo.assignPinnedNoteOrder(id, number) }
    fun assignPinnedFolderOrder(id: Long, number: Int) = viewModelScope.launch { repo.assignPinnedFolderOrder(id, number) }
    fun scheduleNoteExpiry(id: Long, at: Long, action: String, onResult: (String?) -> Unit = {}) = viewModelScope.launch(Dispatchers.IO) {
        val result = runCatching {
            repo.setNoteExpiry(id, at, action)
            com.unique.select.notes.timers.ExpiryScheduler.schedule(app, id, "NOTE", action, at)
            NoteNotifications.refreshPinned(app, repo)
        }
        kotlinx.coroutines.withContext(Dispatchers.Main) { onResult(result.exceptionOrNull()?.message) }
    }
    fun scheduleFolderExpiry(id: Long, at: Long, action: String, onResult: (String?) -> Unit = {}) = viewModelScope.launch(Dispatchers.IO) {
        val result = runCatching {
            repo.setFolderExpiry(id, at, action)
            com.unique.select.notes.timers.ExpiryScheduler.schedule(app, id, "FOLDER", action, at)
            NoteNotifications.refreshPinned(app, repo)
        }
        kotlinx.coroutines.withContext(Dispatchers.Main) { onResult(result.exceptionOrNull()?.message) }
    }
    fun stopDeleteTimers(onDone: () -> Unit) = viewModelScope.launch(Dispatchers.IO) {
        runCatching {
            com.unique.select.notes.timers.ExpiryScheduler.stopAllDeleteTimers(app).result.get()
            repo.clearDeleteTimers()
            NoteNotifications.refreshPinned(app, repo)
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
    fun createFolder(name: String, encrypted: Boolean, password: String?, authMethod: String = "PASSWORD", draftId: Long = 0L, coverImagePath: String? = null, parentFolderId: Long? = null, onCreated: (Long) -> Unit = {}) = viewModelScope.launch(Dispatchers.IO) {
        val salt = if (encrypted) com.unique.select.notes.security.FolderCrypto.newSalt() else null
        val hash = if (encrypted && password != null) CredentialHasher.encode(password.toCharArray()) else null
        val createdId = repo.createFolder(name, encrypted, hash, salt, authMethod, draftId, coverImagePath, parentFolderId)
        NoteNotifications.refreshPinned(app, repo)
        kotlinx.coroutines.withContext(Dispatchers.Main) { onCreated(createdId) }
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
    fun moveFoldersToParent(folderIds: List<Long>, parentFolderId: Long?, onResult: (String?) -> Unit = {}) = viewModelScope.launch(Dispatchers.IO) {
        val result = runCatching { folderIds.forEach { repo.moveFolderToParent(it, parentFolderId) }; NoteNotifications.refreshPinned(app, repo) }
        kotlinx.coroutines.withContext(Dispatchers.Main) { onResult(result.exceptionOrNull()?.message) }
    }
    fun toggleFolderPin(folder: NoteFolder) = viewModelScope.launch { repo.toggleFolderPin(folder); NoteNotifications.refreshPinned(app, repo) }
    fun setFolderPin(folder: NoteFolder, pinned: Boolean) = viewModelScope.launch { repo.setFolderPin(folder, pinned); NoteNotifications.refreshPinned(app, repo) }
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
    fun copyToFolder(ids: List<Long>, folderId: Long?, targetPassword: String? = null, onResult: (String?) -> Unit = {}) = viewModelScope.launch(Dispatchers.IO) {
        val result = runCatching { repo.copyToFolder(ids, folderId, targetPassword?.toCharArray()); NoteNotifications.refreshPinned(app, repo) }
        kotlinx.coroutines.withContext(Dispatchers.Main) { onResult(result.exceptionOrNull()?.message) }
    }
    fun moveToProtectedSpace(noteIds: List<Long>, credential: String, method: String, onResult: (String?) -> Unit = {}) = viewModelScope.launch(Dispatchers.IO) {
        val result = runCatching { repo.moveToProtectedSpace(noteIds, credential.toCharArray(), method); NoteNotifications.refreshPinned(app, repo) }
        kotlinx.coroutines.withContext(Dispatchers.Main) { onResult(result.exceptionOrNull()?.message) }
    }
    fun moveToNormalSpace(noteIds: List<Long>, credential: String, onResult: (String?) -> Unit = {}) = viewModelScope.launch(Dispatchers.IO) {
        val result = runCatching { repo.moveToNormalSpace(noteIds, credential.toCharArray()); NoteNotifications.refreshPinned(app, repo) }
        kotlinx.coroutines.withContext(Dispatchers.Main) { onResult(result.exceptionOrNull()?.message) }
    }
    fun copyToProtectedSpace(noteIds: List<Long>, credential: String, method: String, onResult: (String?) -> Unit = {}) = viewModelScope.launch(Dispatchers.IO) {
        val result = runCatching { repo.copyToProtectedSpace(noteIds, credential.toCharArray(), method); NoteNotifications.refreshPinned(app, repo) }
        kotlinx.coroutines.withContext(Dispatchers.Main) { onResult(result.exceptionOrNull()?.message) }
    }
    fun copyToNormalSpace(noteIds: List<Long>, credential: String, onResult: (String?) -> Unit = {}) = viewModelScope.launch(Dispatchers.IO) {
        val result = runCatching { repo.copyToNormalSpace(noteIds, credential.toCharArray()); NoteNotifications.refreshPinned(app, repo) }
        kotlinx.coroutines.withContext(Dispatchers.Main) { onResult(result.exceptionOrNull()?.message) }
    }
    fun moveFolderToProtectedSpace(folderId: Long, credential: String, method: String, onResult: (String?) -> Unit = {}) = viewModelScope.launch(Dispatchers.IO) {
        val result = runCatching { repo.moveFolderToProtectedSpace(folderId, credential.toCharArray(), method); NoteNotifications.refreshPinned(app, repo) }
        kotlinx.coroutines.withContext(Dispatchers.Main) { onResult(result.exceptionOrNull()?.message) }
    }
    fun moveFolderToNormalSpace(folderId: Long, credential: String, onResult: (String?) -> Unit = {}) = viewModelScope.launch(Dispatchers.IO) {
        val result = runCatching { repo.moveFolderToNormalSpace(folderId, credential.toCharArray()); NoteNotifications.refreshPinned(app, repo) }
        kotlinx.coroutines.withContext(Dispatchers.Main) { onResult(result.exceptionOrNull()?.message) }
    }
    fun copyFolderToProtectedSpace(folderId: Long, credential: String, method: String, onResult: (String?) -> Unit = {}) = viewModelScope.launch(Dispatchers.IO) {
        val result = runCatching { repo.copyFolderToProtectedSpace(folderId, credential.toCharArray(), method); NoteNotifications.refreshPinned(app, repo) }
        kotlinx.coroutines.withContext(Dispatchers.Main) { onResult(result.exceptionOrNull()?.message) }
    }
    fun copyFolderToNormalSpace(folderId: Long, credential: String, onResult: (String?) -> Unit = {}) = viewModelScope.launch(Dispatchers.IO) {
        val result = runCatching { repo.copyFolderToNormalSpace(folderId, credential.toCharArray()); NoteNotifications.refreshPinned(app, repo) }
        kotlinx.coroutines.withContext(Dispatchers.Main) { onResult(result.exceptionOrNull()?.message) }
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
    var pendingNumberExport by remember { mutableStateOf("") }
    val numberListSaver = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
        if (uri != null) runCatching { context.contentResolver.openOutputStream(uri)?.use { it.write(pendingNumberExport.toByteArray(Charsets.UTF_8)) } }
            .onFailure { android.util.Log.e("UniqueSelectNotes", "Could not save selected number list", it) }
    }
    val appLockConfigured = prefs.getBoolean("app_lock", false) && prefs.getString("App Lock_method", null) != null
    val hiddenLockConfigured = prefs.getBoolean("hidden_lock", false) && prefs.getString("Hidden Lock_method", null) != null
    val destructiveAuthAvailable = appLockConfigured || hiddenLockConfigured
    val destructiveAuthMethod = if (appLockConfigured) prefs.getString("App Lock_method", "PIN") ?: "PIN" else prefs.getString("Hidden Lock_method", "PIN") ?: "PIN"
    val destructiveAuthCredential = if (appLockConfigured) prefs.getString("App Lock_credential", null) else prefs.getString("Hidden Lock_credential", null)
    val timerLockConfigured = prefs.getBoolean("destructive_timer_lock", false) && prefs.getString("Destructive Timer Lock_method", null) != null
    val timerAuthMethod = prefs.getString("Destructive Timer Lock_method", "PIN") ?: "PIN"
    val timerAuthCredential = prefs.getString("Destructive Timer Lock_credential", null)
    var theme by rememberSaveable { mutableStateOf(ThemeMode.valueOf(prefs.getString("theme", "DARK") ?: "DARK")) }
    var page by rememberSaveable { mutableStateOf(Page.NOTES) }
    var query by rememberSaveable { mutableStateOf("") }
    var editor by remember { mutableStateOf<Note?>(null) }
    var showEditor by rememberSaveable { mutableStateOf(false) }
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
                val path = kotlinx.coroutines.withContext(Dispatchers.IO) {
                    com.unique.select.notes.attachments.AttachmentStorage.saveNormalizedImage(context, uri, "shared-image").also {
                        com.unique.select.notes.attachments.ImportedFileHistory.record(context, it, "Shared image", "image/*")
                    }
                }
                editor = Note(content = "", imagePath = path)
            } else {
                val file = kotlinx.coroutines.withContext(Dispatchers.IO) {
                    com.unique.select.notes.attachments.AttachmentStorage.saveFile(context, uri, "shared-file").also {
                        com.unique.select.notes.attachments.ImportedFileHistory.record(context, it.path, it.name, it.mimeType)
                    }
                }
                editor = Note(content = "", fileAttachmentPath = file.path, fileAttachmentName = file.name, fileAttachmentMimeType = file.mimeType)
            }
            showEditor = true
            (context as? android.app.Activity)?.intent = android.content.Intent()
        }.onFailure { android.util.Log.e("UniqueSelectNotes", "Incoming attachment could not be opened", it); backupMessage = "Could not attach the shared file: ${it.message}" }
    }
    fun beginDestructiveAuthentication(target: String) {
        if (target == "Stop Timers") {
            if (!timerLockConfigured || (timerAuthMethod != "BIOMETRIC" && timerAuthCredential.isNullOrBlank())) {
                backupMessage = "Set up Destructive Timer Lock before stopping delete timers."
            } else { unlockTarget = target; unlockInput = "" }
        } else if (!destructiveAuthAvailable) backupMessage = "Set up App Lock or Hidden Lock before this destructive action."
        else { unlockTarget = target; unlockInput = "" }
    }
    var securityTarget by remember { mutableStateOf<String?>(null) }
    var authDialog by remember { mutableStateOf(false) }
    var authMethod by remember { mutableStateOf(AuthMethod.PIN) }
    var credential by remember { mutableStateOf("") }
    var appLockEnabled by remember { mutableStateOf(prefs.getBoolean("app_lock", false)) }
    var hiddenLockEnabled by remember { mutableStateOf(prefs.getBoolean("hidden_lock", false)) }
    var selectedFolder by rememberSaveable { mutableStateOf<Long?>(null) }
    var folderContentReturnPage by rememberSaveable { mutableStateOf(Page.FOLDERS) }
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
    var timerConfirmation by remember { mutableStateOf("") }
    var showDrafts by remember { mutableStateOf(false) }
    var displayFormat by rememberSaveable { mutableStateOf(if (prefs.getString("display_format", "LIST") == "DEFAULT") "LIST" else (prefs.getString("display_format", "LIST") ?: "LIST")) }
    var displayMenu by remember { mutableStateOf(false) }
    var sortMode by rememberSaveable {
        val saved = prefs.getString("sort_mode", "NEWEST") ?: "NEWEST"
        val resolved = if (saved == "ORDER_ASC") "NEWEST" else saved
        mutableStateOf(resolved)
    }
    var filterMode by rememberSaveable { mutableStateOf("ALL") }
    var showMoveCopyDialog by remember { mutableStateOf(false) }
    var moveCopyIsCopy by remember { mutableStateOf(false) }
    var moveCopyNoteIds by remember { mutableStateOf<Set<Long>>(emptySet()) }
    var moveCopyFolderIds by remember { mutableStateOf<Set<Long>>(emptySet()) }
    var showSpaceCredentialDialog by remember { mutableStateOf(false) }
    var spaceCredentialAction by remember { mutableStateOf("") }
    var spaceCredentialInput by remember { mutableStateOf("") }
    var spaceCredentialMethod by remember { mutableStateOf("PIN") }
    var filterMenu by remember { mutableStateOf(false) }
    var customFilterDialog by remember { mutableStateOf(false) }
    var customFilterStart by remember { mutableStateOf(SimpleDateFormat("yyyy-MM-dd 00:00", Locale.ROOT).format(Date())) }
    var customFilterEnd by remember { mutableStateOf(SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.ROOT).format(Date())) }
    var customFilterError by remember { mutableStateOf("") }
    var customFilterStartMillis by remember { mutableStateOf<Long?>(null) }
    var customFilterEndMillis by remember { mutableStateOf<Long?>(null) }
    fun pickCustomDateTime(isStart: Boolean) {
        val zone = java.util.TimeZone.getTimeZone(timeZoneId)
        val seed = if (isStart) customFilterStartMillis else customFilterEndMillis
        val calendar = java.util.Calendar.getInstance(zone).apply { timeInMillis = seed ?: System.currentTimeMillis() }
        android.app.DatePickerDialog(context, { _, year, month, day ->
            calendar.set(java.util.Calendar.YEAR, year)
            calendar.set(java.util.Calendar.MONTH, month)
            calendar.set(java.util.Calendar.DAY_OF_MONTH, day)
            android.app.TimePickerDialog(context, { _, hour, minute ->
                calendar.set(java.util.Calendar.HOUR_OF_DAY, hour)
                calendar.set(java.util.Calendar.MINUTE, minute)
                calendar.set(java.util.Calendar.SECOND, 0)
                calendar.set(java.util.Calendar.MILLISECOND, 0)
                val value = calendar.timeInMillis
                val formatter = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.ROOT).apply { timeZone = zone }
                if (isStart) { customFilterStartMillis = value; customFilterStart = formatter.format(Date(value)) }
                else { customFilterEndMillis = value + 59_999L; customFilterEnd = formatter.format(Date(value)) }
                customFilterError = ""
            }, calendar.get(java.util.Calendar.HOUR_OF_DAY), calendar.get(java.util.Calendar.MINUTE), timeFormat == "24").show()
        }, calendar.get(java.util.Calendar.YEAR), calendar.get(java.util.Calendar.MONTH), calendar.get(java.util.Calendar.DAY_OF_MONTH)).show()
    }
    var showSelectionActions by remember { mutableStateOf(false) }
    var showImportedFileBrowser by remember { mutableStateOf(false) }
    var importedFileSearch by remember { mutableStateOf("") }
    var importedFileExtension by remember { mutableStateOf<String?>(null) }
    var exportFormatSearch by remember { mutableStateOf("") }
    val noteListState = rememberLazyListState()
    val folderListState = rememberLazyListState()
    val noteMasonryState = rememberLazyStaggeredGridState()
    val folderMasonryState = rememberLazyStaggeredGridState()
    val folderIconGridState = rememberLazyGridState()
    val noteIconGridState = rememberLazyGridState()
    var folderDialog by remember { mutableStateOf(false) }
    var showAddOptions by remember { mutableStateOf(false) }
    var pendingImportFolderUri by remember { mutableStateOf<android.net.Uri?>(null) }
    var showAddInsideFolderDialog by remember { mutableStateOf(false) }
    var showExistingNotesDialog by remember { mutableStateOf(false) }
    var existingNoteIds by remember { mutableStateOf<Set<Long>>(emptySet()) }
    var folderName by remember { mutableStateOf("") }
    var folderParentId by remember { mutableStateOf<Long?>(null) }
    var folderCoverPath by remember { mutableStateOf<String?>(null) }
    var folderDraftId by remember { mutableStateOf(0L) }
    var folderDraftSaveJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    var folderEncrypted by remember { mutableStateOf(false) }
    var folderPassword by remember { mutableStateOf("") }
    var folderAuthMethod by remember { mutableStateOf("PASSWORD") }
    val uiScope = rememberCoroutineScope()
    val folderFilePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        val folderId = selectedFolder ?: 0L
        if (uris.isNotEmpty()) uiScope.launch(Dispatchers.IO) {
            uris.forEach { uri ->
                runCatching { com.unique.select.notes.attachments.AttachmentStorage.saveFile(context, uri, "folder-file") }
                    .onSuccess { file ->
                        com.unique.select.notes.attachments.ImportedFileHistory.record(context, file.path, file.name, file.mimeType)
                        vm.addFolderAttachment(folderId, file)
                    }
                    .onFailure { android.util.Log.e("UniqueSelectNotes", "Folder attachment failed", it) }
            }
            kotlinx.coroutines.withContext(Dispatchers.Main) {
                backupMessage = "${uris.size} file(s) imported into ${if (folderId > 0L) "folder" else "root"}."
            }
        }
    }
    val importNoteFilePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) uiScope.launch(Dispatchers.IO) {
            runCatching {
                runCatching { context.contentResolver.takePersistableUriPermission(uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION) }
                com.unique.select.notes.attachments.AttachmentStorage.saveFile(context, uri, "imported-note").also {
                    com.unique.select.notes.attachments.ImportedFileHistory.record(context, it.path, it.name, it.mimeType)
                }
            }.onSuccess { stored ->
                kotlinx.coroutines.withContext(Dispatchers.Main) {
                    editor = Note(content = "", fileAttachmentPath = stored.path, fileAttachmentName = stored.name, fileAttachmentMimeType = stored.mimeType,
                        folderId = selectedFolder)
                    showEditor = true
                    backupMessage = "File added to a new note. Save the note to keep it."
                }
            }.onFailure { error -> kotlinx.coroutines.withContext(Dispatchers.Main) { backupMessage = "File import failed: ${error.message}" } }
        }
    }
    val importFolderPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { treeUri ->
        if (treeUri != null) {
            runCatching { context.contentResolver.takePersistableUriPermission(treeUri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            val sourceFolder = androidx.documentfile.provider.DocumentFile.fromTreeUri(context, treeUri)
            if (sourceFolder == null) backupMessage = "Could not open the selected device folder."
            else {
                pendingImportFolderUri = treeUri
                folderDraftId = 0L
                folderName = sourceFolder.name?.takeIf { it.isNotBlank() } ?: "Imported folder"
                folderParentId = selectedFolder
                folderCoverPath = null
                folderEncrypted = page == Page.PROTECTED_FOLDERS || page == Page.PROTECTED_HIDDEN_FOLDERS || page == Page.PROTECTED_ARCHIVE_FOLDERS || page == Page.PROTECTED_TRASH_FOLDERS
                folderPassword = ""
                folderDialog = true
            }
        }
    }
    val folderImagePicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            val selectedName = folderName
            val selectedDraftId = folderDraftId
            val selectedParentId = folderParentId
            uiScope.launch(Dispatchers.IO) {
                runCatching { com.unique.select.notes.attachments.AttachmentStorage.saveNormalizedImage(context, uri, "folder-cover").also { com.unique.select.notes.attachments.ImportedFileHistory.record(context, it, "Folder cover image", "image/*") } }
                    .onSuccess { path ->
                        kotlinx.coroutines.withContext(Dispatchers.Main) {
                            folderCoverPath?.takeIf { it != path }?.let { java.io.File(it).delete() }
                            folderCoverPath = path
                            backupMessage = "Folder cover image attached."
                            if (selectedName.isNotBlank()) vm.saveFolderDraft(selectedName, selectedDraftId, path, selectedParentId) { folderDraftId = it }
                        }
                    }
                    .onFailure { error ->
                        kotlinx.coroutines.withContext(Dispatchers.Main) { backupMessage = "Folder cover failed: ${error.message ?: "Could not read image"}" }
                        android.util.Log.e("UniqueSelectNotes", "Folder image attachment failed", error)
                    }
            }
        }
    }
    val folderImageDocumentPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val selectedName = folderName
            val selectedDraftId = folderDraftId
            val selectedParentId = folderParentId
            uiScope.launch(Dispatchers.IO) {
                runCatching {
                    runCatching { context.contentResolver.takePersistableUriPermission(uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION) }
                    com.unique.select.notes.attachments.AttachmentStorage.saveNormalizedImage(context, uri, "folder-cover")
                }.onSuccess { path -> kotlinx.coroutines.withContext(Dispatchers.Main) {
                    folderCoverPath?.takeIf { it != path }?.let { java.io.File(it).delete() }
                    folderCoverPath = path
                    backupMessage = "Folder cover image attached."
                    if (selectedName.isNotBlank()) vm.saveFolderDraft(selectedName, selectedDraftId, path, selectedParentId) { folderDraftId = it }
                } }.onFailure { error -> kotlinx.coroutines.withContext(Dispatchers.Main) {
                    backupMessage = "Folder cover failed: ${error.message ?: "Could not read image"}"
                } }
            }
        }
    }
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
    var selectedAttachmentIds by remember { mutableStateOf<Set<Long>>(emptySet()) }
    var pendingDeleteFolderIds by remember { mutableStateOf<Set<Long>>(emptySet()) }
    var bulkDeleteFoldersDialog by remember { mutableStateOf(false) }
    var bulkMoveFoldersDialog by remember { mutableStateOf(false) }
    var bulkMoveFolderIds by remember { mutableStateOf<Set<Long>>(emptySet()) }
    var bulkMoveFolderParentId by remember { mutableStateOf<Long?>(null) }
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
    val folderAttachments = vm.folderAttachments.collectAsState().value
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
    val savedNoteCountsByFolder = remember(notes) { notes.filterNot { it.isDraft }.groupingBy { it.folderId }.eachCount() }
    val draftNoteCountsByFolder = remember(notes) { notes.filter { it.isDraft }.groupingBy { it.folderId }.eachCount() }
    val subfolderCountsByParent = remember(folders, hiddenFolders, archivedFolders, trashFolders) { (folders + hiddenFolders + archivedFolders + trashFolders).distinctBy { it.id }.groupingBy { it.parentFolderId }.eachCount() }
    BackHandler(enabled = unlockTarget == "Hidden Lock" || unlockTarget == "Delete Notes" || unlockTarget == "Delete Folders" || unlockTarget == "Stop Timers" || showEditor || settings || appearance || aboutDialog || faqDialog || languageDialog || folderUnlockDialog || noteUnlockDialog || managePinnedDialog || showImportedFileBrowser || showAddInsideFolderDialog || folderDialog || showSelectionActions || vm.selectedIds.isNotEmpty() || selectedFolderIds.isNotEmpty() || selectedAttachmentIds.isNotEmpty() || selectedFolder != null) {
        when {
            unlockTarget == "Hidden Lock" -> { unlockTarget = null; unlockInput = ""; goToHiddenFoldersAfterUnlock = false; goToProtectedFoldersAfterUnlock = false }
            unlockTarget == "Delete Notes" -> { unlockTarget = null; unlockInput = ""; pendingDeleteIds = emptySet(); dangerousAction = null }
            unlockTarget == "Delete Folders" -> { unlockTarget = null; unlockInput = ""; pendingDeleteFolderIds = emptySet() }
            unlockTarget == "Stop Timers" -> { unlockTarget = null; unlockInput = "" }
            showSelectionActions -> { showSelectionActions = false; vm.selectedIds = emptySet(); selectedFolderIds = emptySet(); selectedAttachmentIds = emptySet() }
            vm.selectedIds.isNotEmpty() || selectedFolderIds.isNotEmpty() || selectedAttachmentIds.isNotEmpty() -> { vm.selectedIds = emptySet(); selectedFolderIds = emptySet(); selectedAttachmentIds = emptySet() }
            folderUnlockDialog -> { folderUnlockDialog = false; folderUnlockTarget = null; folderUnlockReturnPage = null; folderPassword = "" }
            noteUnlockDialog -> { noteUnlockDialog = false; noteUnlockTarget = null; noteUnlockPassword = "" }
            managePinnedDialog -> managePinnedDialog = false
            showImportedFileBrowser -> showImportedFileBrowser = false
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
            floatingActionButton = {},
            bottomBar = {
                Column(Modifier.fillMaxWidth().navigationBarsPadding()) {
                    val isSelectionActive = vm.selectedIds.isNotEmpty() || selectedFolderIds.isNotEmpty() || selectedAttachmentIds.isNotEmpty()
                    if (isSelectionActive) {
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 6.dp),
                            shape = RoundedCornerShape(18.dp),
                            color = MaterialTheme.colorScheme.primaryContainer,
                            tonalElevation = 4.dp
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                val count = vm.selectedIds.size + selectedFolderIds.size + selectedAttachmentIds.size
                                Text("$count selected", fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onPrimaryContainer)
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    TextButton(onClick = {
                                        vm.selectedIds = emptySet()
                                        selectedFolderIds = emptySet()
                                        selectedAttachmentIds = emptySet()
                                    }) {
                                        Text("Clear")
                                    }
                                    Button(onClick = {
                                        exportFormatSearch = ""
                                        showSelectionActions = true
                                    }) {
                                        Icon(Icons.Default.MoreVert, null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Actions")
                                    }
                                }
                            }
                        }
                    } else if (page in setOf(Page.NOTES, Page.PROTECTED_NOTES, Page.FOLDERS, Page.PROTECTED_FOLDERS, Page.FOLDER_CONTENT, Page.HIDDEN, Page.HIDDEN_FOLDERS, Page.PROTECTED_HIDDEN_FOLDERS, Page.ARCHIVE, Page.ARCHIVE_FOLDERS, Page.PROTECTED_ARCHIVE_FOLDERS, Page.TRASH, Page.TRASH_FOLDERS, Page.PROTECTED_TRASH_FOLDERS)) {
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 6.dp),
                            shape = RoundedCornerShape(20.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.95f),
                            border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)),
                            tonalElevation = 3.dp
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 6.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                // Filter
                                Box(Modifier.weight(1f)) {
                                    Surface(
                                        modifier = Modifier.fillMaxWidth().height(58.dp),
                                        shape = RoundedCornerShape(14.dp),
                                        color = MaterialTheme.colorScheme.surfaceVariant
                                    ) {
                                        Column(
                                            Modifier.clickable { filterMenu = true }.fillMaxSize().padding(horizontal = 2.dp, vertical = 6.dp),
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.Center
                                        ) {
                                            Icon(Icons.Default.FilterList, "Filter", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(23.dp))
                                            Text("Filter", style = MaterialTheme.typography.labelSmall)
                                        }
                                    }
                                    DropdownMenu(expanded = filterMenu, onDismissRequest = { filterMenu = false }) {
                                        listOf("ALL" to "All items", "TODAY" to "Created today", "WEEK" to "Last 7 days", "MONTH" to "Last 30 days", "PINNED" to "Pinned items", "TIMED" to "Items with timers", "CUSTOM" to "Specific date & time…").forEach { (value, label) ->
                                            DropdownMenuItem(text = { Text(label) }, onClick = {
                                                filterMode = value
                                                filterMenu = false
                                                if (value == "CUSTOM") { customFilterError = ""; customFilterDialog = true }
                                            })
                                        }
                                    }
                                }

                                // Pinned
                                Surface(
                                    modifier = Modifier.weight(1f).height(58.dp),
                                    shape = RoundedCornerShape(14.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant
                                ) {
                                    Column(
                                        Modifier.clickable {
                                            pinnedManagerMode = if (page in setOf(Page.FOLDERS, Page.PROTECTED_FOLDERS, Page.FOLDER_CONTENT, Page.HIDDEN_FOLDERS, Page.PROTECTED_HIDDEN_FOLDERS, Page.ARCHIVE_FOLDERS, Page.PROTECTED_ARCHIVE_FOLDERS, Page.TRASH_FOLDERS, Page.PROTECTED_TRASH_FOLDERS)) "FOLDERS" else "NOTES"
                                            settings = false
                                            managePinnedDialog = true
                                        }.fillMaxSize().padding(horizontal = 2.dp, vertical = 6.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.Center
                                    ) {
                                        Icon(Icons.Default.PushPin, "Pinned", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(23.dp))
                                        Text("Pinned", style = MaterialTheme.typography.labelSmall)
                                    }
                                }

                                // Display (Default option removed!)
                                Box(Modifier.weight(1f)) {
                                    Surface(
                                        modifier = Modifier.fillMaxWidth().height(58.dp),
                                        shape = RoundedCornerShape(14.dp),
                                        color = MaterialTheme.colorScheme.surfaceVariant
                                    ) {
                                        Column(
                                            Modifier.clickable { displayMenu = true }.fillMaxSize().padding(horizontal = 2.dp, vertical = 6.dp),
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.Center
                                        ) {
                                            Icon(Icons.Default.GridView, "Display", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(23.dp))
                                            Text("Display", style = MaterialTheme.typography.labelSmall)
                                        }
                                    }
                                    DropdownMenu(expanded = displayMenu, onDismissRequest = { displayMenu = false }) {
                                        listOf("LIST" to "List", "HORIZONTAL" to "Horizontal", "ICONS" to "Icons").forEach { (value, label) ->
                                            DropdownMenuItem(text = { Text(label) }, onClick = {
                                                displayFormat = value
                                                prefs.edit().putString("display_format", value).apply()
                                                displayMenu = false
                                            })
                                        }
                                    }
                                }

                                // Delete
                                Surface(
                                    modifier = Modifier.weight(1f).height(58.dp),
                                    shape = RoundedCornerShape(14.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant
                                ) {
                                    Column(
                                        Modifier.clickable {
                                            dangerousAction = "ALL"
                                            if (deleteRequiresAuth) beginDestructiveAuthentication("Delete Notes") else showDeleteAll = true
                                        }.fillMaxSize().padding(horizontal = 2.dp, vertical = 6.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.Center
                                    ) {
                                        Icon(Icons.Default.DeleteForever, "Delete", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(23.dp))
                                        Text("Delete", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
                                    }
                                }

                                // Add
                                Surface(
                                    modifier = Modifier.weight(1f).height(58.dp),
                                    shape = RoundedCornerShape(14.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant
                                ) {
                                    Column(
                                        Modifier.clickable { showAddOptions = true }.fillMaxSize().padding(horizontal = 2.dp, vertical = 6.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.Center
                                    ) {
                                        Icon(Icons.Default.Add, "Add", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(23.dp))
                                        Text("Add", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                                    }
                                }
                            }
                        }
                    }
                    NavigationBar {
                        NavigationBarItem(page == Page.NOTES || page == Page.PROTECTED_NOTES, { selectedFolder = null; page = Page.NOTES }, icon = { Box(Modifier.combinedClickable(onClick = { selectedFolder = null; page = Page.NOTES }, onLongClick = { importedFileSearch = ""; importedFileExtension = null; showImportedFileBrowser = true }, onDoubleClick = { selectedFolder = null; page = Page.PROTECTED_NOTES })) { Icon(Icons.Default.Description, null) } }, label = { Text("Notes") })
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
                    }
                }
            }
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
                val isProtectedSpace = page in setOf(Page.PROTECTED_NOTES, Page.PROTECTED_FOLDERS, Page.PROTECTED_HIDDEN_FOLDERS, Page.PROTECTED_ARCHIVE_FOLDERS, Page.PROTECTED_TRASH_FOLDERS)
                AnimatedVisibility(visible = isProtectedSpace, enter = fadeIn() + scaleIn()) {
                    Surface(Modifier.fillMaxWidth().padding(top = 8.dp), shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.62f)) {
                        Row(Modifier.padding(horizontal = 12.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Lock, null, tint = MaterialTheme.colorScheme.primary); Spacer(Modifier.width(8.dp)); Text("Protected space unlocked", fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onPrimaryContainer)
                        }
                    }
                }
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
                var sortMenu by remember { mutableStateOf(false) }
                Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box {
                        FilledTonalButton(onClick = { sortMenu = true }, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)) {
                            Icon(Icons.Default.Sort, null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Sort", maxLines = 1, softWrap = false)
                        }
                        DropdownMenu(expanded = sortMenu, onDismissRequest = { sortMenu = false }) {
                            listOf("NEWEST" to "Newest first", "OLDEST" to "Oldest first", "NAME_ASC" to "Name A–Z", "NAME_DESC" to "Name Z–A", "NUMERIC_ASC" to "Numeric ascending", "NUMERIC_DESC" to "Numeric descending", "UPDATED_ASC" to "Updated oldest first", "UPDATED_DESC" to "Updated newest first", "FOLDER_ASC" to "Folder A–Z").forEach { (key, label) ->
                                DropdownMenuItem(text = { Text(label) }, onClick = { sortMode = key; prefs.edit().putString("sort_mode", key).apply(); sortMenu = false })
                            }
                        }
                    }
                    Surface(Modifier.weight(1f).clickable { if (!isFolderPage && draftCount > 0) showDrafts = false }, shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surfaceVariant, border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))) {
                        Text(if (isFolderPage) "$itemCount ${if (itemCount == 1) "folder" else "folders"}" else if (selectedFolder != null) "$itemCount notes · ${childFolders.size} folders" else "$itemCount ${if (itemCount == 1) "note" else "notes"}", Modifier.padding(horizontal = 8.dp, vertical = 11.dp), style = MaterialTheme.typography.labelMedium, maxLines = 1)
                    }
                    Surface(Modifier.weight(0.9f).clickable { showDrafts = !showDrafts }, shape = RoundedCornerShape(12.dp), color = if (showDrafts) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.secondaryContainer, border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))) {
                        Text("$draftCount drafts", Modifier.padding(horizontal = 8.dp, vertical = 11.dp), style = MaterialTheme.typography.labelMedium, maxLines = 1, color = if (showDrafts) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSecondaryContainer)
                    }
                    IconButton(onClick = { beginDestructiveAuthentication("Stop Timers") }) { Icon(Icons.Default.TimerOff, "Stop delete timers") }
                }
                if (false && !showSelectionActions && (page == Page.FOLDER_CONTENT || page == Page.FOLDERS || page == Page.PROTECTED_FOLDERS || page == Page.HIDDEN_FOLDERS || page == Page.PROTECTED_HIDDEN_FOLDERS || page == Page.ARCHIVE_FOLDERS || page == Page.PROTECTED_ARCHIVE_FOLDERS || page == Page.TRASH_FOLDERS || page == Page.PROTECTED_TRASH_FOLDERS) && selectedFolderIds.isNotEmpty()) {
                    Card(Modifier.fillMaxWidth().padding(top = 6.dp), shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                        Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            val selectedFolderNumbers = (folders + hiddenFolders + archivedFolders + trashFolders).filter { it.id in selectedFolderIds }.map { it.displayOrder }.filter { it > 0 }.sorted()
                            Text(if (selectedFolderNumbers.size == 1) "${selectedFolderNumbers.first()} folder selected" else "${selectedFolderNumbers.size} folders selected · ${selectedFolderNumbers.joinToString(", ")}", style = MaterialTheme.typography.titleSmall, maxLines = 2)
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
                                SelectionActionTile(if (selectedFolderIds.size > 1) "Delete all" else "Delete", Icons.Default.Delete, Modifier.weight(1f)) { if (deleteRequiresAuth) { pendingDeleteFolderIds = selectedFolderIds; beginDestructiveAuthentication("Delete Folders") } else bulkDeleteFoldersDialog = true }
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
                    val filteredFolders = sourceFolders.filter { it.name.contains(query, ignoreCase = true) && it.isDraft == showDrafts }.filter { folder ->
                        val now = System.currentTimeMillis()
                        when (filterMode) {
                            "TODAY" -> folder.createdAt >= java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone(timeZoneId)).apply { set(java.util.Calendar.HOUR_OF_DAY, 0); set(java.util.Calendar.MINUTE, 0); set(java.util.Calendar.SECOND, 0); set(java.util.Calendar.MILLISECOND, 0) }.timeInMillis
                            "WEEK" -> folder.createdAt >= now - 7L * 24 * 60 * 60 * 1000
                            "MONTH" -> folder.createdAt >= now - 30L * 24 * 60 * 60 * 1000
                            "PINNED" -> folder.pinnedToTop || folder.pinnedNotification
                            "TIMED" -> folder.expiresAt != null
                            "CUSTOM" -> (customFilterStartMillis == null || folder.createdAt >= customFilterStartMillis!!) && (customFilterEndMillis == null || folder.createdAt <= customFilterEndMillis!!)
                            else -> true
                        }
                    }
                    val visibleFolders = (when (sortMode) {
                        "NEWEST" -> filteredFolders.sortedWith(compareByDescending<NoteFolder> { it.createdAt }.thenByDescending { it.id })
                        "OLDEST" -> filteredFolders.sortedWith(compareBy<NoteFolder> { it.createdAt }.thenBy { it.id })
                        "NAME_ASC", "FOLDER_ASC" -> filteredFolders.sortedBy { it.name.lowercase(Locale.ROOT) }
                        "NAME_DESC" -> filteredFolders.sortedByDescending { it.name.lowercase(Locale.ROOT) }
                        "NUMERIC_ASC" -> filteredFolders.sortedWith(compareBy<NoteFolder> { Regex("^\\s*(\\d+)").find(it.name)?.groupValues?.get(1)?.toLongOrNull() ?: Long.MAX_VALUE }.thenBy { it.displayOrder }.thenBy { it.id })
                        "NUMERIC_DESC" -> filteredFolders.sortedWith(compareByDescending<NoteFolder> { Regex("^\\s*(\\d+)").find(it.name)?.groupValues?.get(1)?.toLongOrNull() ?: Long.MIN_VALUE }.thenBy { it.displayOrder }.thenBy { it.id })
                        "UPDATED_ASC" -> filteredFolders.sortedWith(compareBy<NoteFolder> { it.updatedAt }.thenBy { it.id })
                        "UPDATED_DESC" -> filteredFolders.sortedWith(compareByDescending<NoteFolder> { it.updatedAt }.thenByDescending { it.id })
                        "ORDER_ASC" -> filteredFolders.sortedWith(compareBy<NoteFolder> { it.displayOrder }.thenBy { it.id })
                        else -> filteredFolders.sortedWith(compareBy<NoteFolder> { it.displayOrder }.thenByDescending { it.createdAt }.thenByDescending { it.id })
                    }).sortedByDescending { it.pinnedToTop }
                    val rootFiles = if (page == Page.FOLDERS || page == Page.PROTECTED_FOLDERS) folderAttachments.filter { it.folderId == 0L } else emptyList()
                    if (visibleFolders.isEmpty() && rootFiles.isEmpty()) Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("No folders or files yet.") }
                    else if (displayFormat == "HORIZONTAL") Box(Modifier.fillMaxSize()) {
                        LazyColumn(state = folderListState, modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = 10.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        itemsIndexed(visibleFolders, key = { _, folder -> folder.id }) { folderIndex, folder ->
                            FolderItemCard(folder, folder.displayOrder.takeIf { it > 0 } ?: (folderIndex + 1), folder.id in selectedFolderIds, page, timeFormat, timeZoneId, horizontal = false, selectionCount = selectedFolderIds.size + vm.selectedIds.size + selectedAttachmentIds.size, iconMode = false,
                                noteCount = savedNoteCountsByFolder[folder.id] ?: 0, draftCount = draftNoteCountsByFolder[folder.id] ?: 0, subfolderCount = subfolderCountsByParent[folder.id] ?: 0, showProtectedCover = unlockedFolderPasswords.containsKey(folder.id) || unlockedFolderKeys.containsKey(folder.id),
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
                                onLongPress = { selectedFolderIds = selectedFolderIds + folder.id; exportFormatSearch = ""; showSelectionActions = vm.selectedIds.size + selectedFolderIds.size + selectedAttachmentIds.size > 1 },
                                onNumber = { folderNumberTarget = folder; numberInput = (folder.displayOrder.takeIf { it > 0 } ?: (folderIndex + 1)).toString() },
                                onPin = { vm.setFolderPin(folder, !folder.pinnedToTop); backupMessage = "Folder ${folder.name} pin state updated." }, onNotificationPin = { vm.setFolderNotificationPin(folder, !folder.pinnedNotification); backupMessage = if (folder.pinnedNotification) "Folder ${folder.name} unpinned from notification bar." else "Folder ${folder.name} pinned to notification bar." }, onHide = { val hide = page != Page.HIDDEN_FOLDERS && page != Page.PROTECTED_HIDDEN_FOLDERS; vm.hideFolder(folder, hide); backupMessage = if (hide) "Folder ${folder.name} hidden." else "Folder ${folder.name} restored from Hidden." }, onArchive = { vm.archiveFolder(folder); backupMessage = "Folder ${folder.name} archived." },
                                onTrash = { if (deleteRequiresAuth) { pendingDeleteFolderIds = setOf(folder.id); beginDestructiveAuthentication("Delete Folders") } else deleteFolderTarget = folder }, onRestore = { vm.restoreFolder(folder); backupMessage = "Folder ${folder.name} restored." },
                                onPurge = { if (deleteRequiresAuth) { pendingDeleteFolderIds = setOf(folder.id); beginDestructiveAuthentication("Delete Folders") } else { vm.purgeFolder(folder); backupMessage = "Folder ${folder.name} permanently deleted." } },
                                onTimer = { timerFolderTarget = folder },
                                onBackup = { launchExportActivity(context, folderId = folder.id, protectedDefault = folderTreeRequiresProtection(setOf(folder.id), folders + hiddenFolders + archivedFolders + trashFolders, allNotesForProtection), shareMode = false) },
                                onShare = { launchExportActivity(context, folderId = folder.id, protectedDefault = folderTreeRequiresProtection(setOf(folder.id), folders + hiddenFolders + archivedFolders + trashFolders, allNotesForProtection)) }, onMove = { moveFolderTarget = folder; moveFolderParentId = null; moveFolderDialog = true }, onActions = { showSelectionActions = true })
                        }
                        }
                        FastScrollRails(
                            onNumber = { digit -> val index = visibleFolders.indexOfFirst { it.displayOrder.toString().startsWith(digit) || it.name.firstOrNull()?.let { ch -> ch.isDigit() && ch == digit } == true }; if (index >= 0) uiScope.launch { folderListState.animateScrollToItem(index) } },
                            onLetter = { letter -> val index = visibleFolders.indexOfFirst { it.name.trim().firstOrNull()?.uppercaseChar() == letter }; if (index >= 0) uiScope.launch { folderListState.animateScrollToItem(index) } }
                        )
                    } else if (displayFormat == "ICONS") Box(Modifier.fillMaxSize()) {
                        androidx.compose.foundation.lazy.grid.LazyVerticalGrid(
                        columns = androidx.compose.foundation.lazy.grid.GridCells.Adaptive(148.dp), state = folderIconGridState, modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        gridItemsIndexed(visibleFolders, key = { _, folder -> folder.id }) { folderIndex, folder ->
                            FolderItemCard(folder, folder.displayOrder.takeIf { it > 0 } ?: (folderIndex + 1), folder.id in selectedFolderIds,
                                page, timeFormat, timeZoneId, horizontal = false, selectionCount = selectedFolderIds.size + vm.selectedIds.size + selectedAttachmentIds.size, iconMode = true,
                                noteCount = savedNoteCountsByFolder[folder.id] ?: 0, draftCount = draftNoteCountsByFolder[folder.id] ?: 0,
                                subfolderCount = subfolderCountsByParent[folder.id] ?: 0,
                                showProtectedCover = unlockedFolderPasswords.containsKey(folder.id) || unlockedFolderKeys.containsKey(folder.id),
                                onOpen = {
                                    if (selectedFolderIds.isNotEmpty()) selectedFolderIds = if (folder.id in selectedFolderIds) selectedFolderIds - folder.id else selectedFolderIds + folder.id
                                    else if (folder.isDraft) { folderDraftId = folder.id; folderName = folder.name; folderParentId = folder.parentFolderId; folderEncrypted = folder.encrypted; folderAuthMethod = folder.authMethod; folderCoverPath = folder.coverImagePath; folderDialog = true }
                                    else if (folder.encrypted && !unlockedFolderPasswords.containsKey(folder.id) && !unlockedFolderKeys.containsKey(folder.id)) { folderUnlockTarget = folder; folderUnlockReturnPage = page; folderPassword = ""; folderUnlockDialog = true }
                                    else { selectedFolder = folder.id; folderContentReturnPage = page; page = Page.FOLDER_CONTENT }
                                },
                                onLongPress = { selectedFolderIds = selectedFolderIds + folder.id; exportFormatSearch = ""; showSelectionActions = vm.selectedIds.size + selectedFolderIds.size + selectedAttachmentIds.size > 1 },
                                onNumber = { folderNumberTarget = folder; numberInput = folder.displayOrder.toString() },
                                onPin = { vm.setFolderPin(folder, !folder.pinnedToTop) }, onNotificationPin = { vm.setFolderNotificationPin(folder, !folder.pinnedNotification) },
                                onHide = { vm.hideFolder(folder, page != Page.HIDDEN_FOLDERS) }, onArchive = { vm.archiveFolder(folder) },
                                onTrash = { if (deleteRequiresAuth) { pendingDeleteFolderIds = setOf(folder.id); beginDestructiveAuthentication("Delete Folders") } else deleteFolderTarget = folder },
                                onRestore = { vm.restoreFolder(folder) }, onPurge = { vm.purgeFolder(folder) }, onTimer = { timerFolderTarget = folder },
                                onBackup = { launchExportActivity(context, folderId = folder.id, protectedDefault = folderTreeRequiresProtection(setOf(folder.id), folders + hiddenFolders + archivedFolders + trashFolders, allNotesForProtection), shareMode = false) },
                                onShare = { launchExportActivity(context, folderId = folder.id, protectedDefault = folderTreeRequiresProtection(setOf(folder.id), folders + hiddenFolders + archivedFolders + trashFolders, allNotesForProtection)) },
                                onMove = { moveFolderTarget = folder; moveFolderParentId = null; moveFolderDialog = true }, onActions = { showSelectionActions = true })
                        }
                        }
                        FastScrollRails(
                            onNumber = { digit -> val index = visibleFolders.indexOfFirst { it.displayOrder.toString().startsWith(digit) || it.name.firstOrNull()?.let { ch -> ch.isDigit() && ch == digit } == true }; if (index >= 0) uiScope.launch { folderIconGridState.animateScrollToItem(index) } },
                            onLetter = { letter -> val index = visibleFolders.indexOfFirst { it.name.trim().firstOrNull()?.uppercaseChar() == letter }; if (index >= 0) uiScope.launch { folderIconGridState.animateScrollToItem(index) } }
                        )
                    } else Box(Modifier.fillMaxSize()) {
                        LazyColumn(state = folderListState, modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 28.dp, end = 28.dp, top = 8.dp, bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        itemsIndexed(visibleFolders, key = { _, folder -> folder.id }) { folderIndex, folder ->
                            FolderItemCard(folder, folder.displayOrder.takeIf { it > 0 } ?: (folderIndex + 1), folder.id in selectedFolderIds, page, timeFormat, timeZoneId, horizontal = false, selectionCount = selectedFolderIds.size + vm.selectedIds.size + selectedAttachmentIds.size,
                                noteCount = savedNoteCountsByFolder[folder.id] ?: 0, draftCount = draftNoteCountsByFolder[folder.id] ?: 0, subfolderCount = subfolderCountsByParent[folder.id] ?: 0, showProtectedCover = unlockedFolderPasswords.containsKey(folder.id) || unlockedFolderKeys.containsKey(folder.id),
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
                                onLongPress = { selectedFolderIds = selectedFolderIds + folder.id; exportFormatSearch = ""; showSelectionActions = vm.selectedIds.size + selectedFolderIds.size + selectedAttachmentIds.size > 1 },
                                onNumber = { folderNumberTarget = folder; numberInput = (folder.displayOrder.takeIf { it > 0 } ?: (folderIndex + 1)).toString() },
                                onPin = { vm.setFolderPin(folder, !folder.pinnedToTop); backupMessage = "Folder ${folder.name} pin state updated." }, onNotificationPin = { vm.setFolderNotificationPin(folder, !folder.pinnedNotification); backupMessage = if (folder.pinnedNotification) "Folder ${folder.name} unpinned from notification bar." else "Folder ${folder.name} pinned to notification bar." }, onHide = { val hide = page != Page.HIDDEN_FOLDERS && page != Page.PROTECTED_HIDDEN_FOLDERS; vm.hideFolder(folder, hide); backupMessage = if (hide) "Folder ${folder.name} hidden." else "Folder ${folder.name} restored from Hidden." }, onArchive = { vm.archiveFolder(folder); backupMessage = "Folder ${folder.name} archived." },
                                onTrash = { if (deleteRequiresAuth) { pendingDeleteFolderIds = setOf(folder.id); beginDestructiveAuthentication("Delete Folders") } else deleteFolderTarget = folder }, onRestore = { vm.restoreFolder(folder); backupMessage = "Folder ${folder.name} restored." },
                                onPurge = { if (deleteRequiresAuth) { pendingDeleteFolderIds = setOf(folder.id); beginDestructiveAuthentication("Delete Folders") } else { vm.purgeFolder(folder); backupMessage = "Folder ${folder.name} permanently deleted." } },
                                onTimer = { timerFolderTarget = folder },
                                onBackup = { launchExportActivity(context, folderId = folder.id, protectedDefault = folderTreeRequiresProtection(setOf(folder.id), folders + hiddenFolders + archivedFolders + trashFolders, allNotesForProtection), shareMode = false) },
                                onShare = { launchExportActivity(context, folderId = folder.id, protectedDefault = folderTreeRequiresProtection(setOf(folder.id), folders + hiddenFolders + archivedFolders + trashFolders, allNotesForProtection)) }, onMove = { moveFolderTarget = folder; moveFolderParentId = null; moveFolderDialog = true }, onActions = { showSelectionActions = true })
                        }
                        if (rootFiles.isNotEmpty()) {
                                item(key = "root-files-header") {
                                    Surface(Modifier.fillMaxWidth().padding(top = 10.dp), shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f), border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
                                        Row(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                                            Icon(Icons.Default.InsertDriveFile, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                                            Spacer(Modifier.width(8.dp))
                                            Text("Files in Root Folder (${rootFiles.size})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                        }
                                    }
                                }
                                items(rootFiles, key = { "root-file-${it.id}" }) { file ->
                                    val fileSelected = file.id in selectedAttachmentIds
                                    Card(
                                        modifier = Modifier.fillMaxWidth().animateContentSize().combinedClickable(
                                            onClick = {
                                                if (selectedAttachmentIds.isNotEmpty()) selectedAttachmentIds = if (fileSelected) selectedAttachmentIds - file.id else selectedAttachmentIds + file.id
                                                else openNoteAttachment(context, file.path, file.name, file.mimeType)
                                            },
                                            onLongClick = {
                                                selectedAttachmentIds = selectedAttachmentIds + file.id
                                                exportFormatSearch = ""
                                                showSelectionActions = vm.selectedIds.size + selectedFolderIds.size + selectedAttachmentIds.size > 1
                                            }
                                        ),
                                        shape = RoundedCornerShape(16.dp),
                                        colors = CardDefaults.cardColors(containerColor = if (fileSelected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceVariant),
                                        border = androidx.compose.foundation.BorderStroke(1.dp, if (fileSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))
                                    ) {
                                        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                                Icon(if (fileSelected && selectedAttachmentIds.size > 1) Icons.Default.CheckCircle else Icons.Default.InsertDriveFile, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(26.dp))
                                                Spacer(Modifier.width(10.dp))
                                                Column(Modifier.weight(1f)) {
                                                    Text(file.name, maxLines = 1, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium)
                                                    Text("${file.mimeType} · ${android.text.format.Formatter.formatShortFileSize(context, file.sizeBytes)}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                                }
                                            }
                                            if (fileSelected && selectedAttachmentIds.size + vm.selectedIds.size + selectedFolderIds.size == 1) {
                                                Surface(
                                                    Modifier.fillMaxWidth().clickable { showSelectionActions = true },
                                                    shape = RoundedCornerShape(10.dp),
                                                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.85f),
                                                    border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f))
                                                ) {
                                                    Row(Modifier.padding(vertical = 8.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                                                        Icon(Icons.Default.MoreVert, "Actions", modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onPrimaryContainer)
                                                        Spacer(Modifier.width(6.dp))
                                                        Text("Actions", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onPrimaryContainer)
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        FastScrollRails(
                            onNumber = { digit -> val index = visibleFolders.indexOfFirst { it.displayOrder.toString().startsWith(digit) || (it.name.firstOrNull()?.isDigit() == true && it.name.first() == digit) }; if (index >= 0) uiScope.launch { folderListState.animateScrollToItem(index) } },
                            onLetter = { letter -> val index = visibleFolders.indexOfFirst { it.name.trim().firstOrNull()?.uppercaseChar() == letter }; if (index >= 0) uiScope.launch { folderListState.animateScrollToItem(index) } }
                        )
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
                }.filter { it.title.contains(query, true) || com.unique.select.notes.RichNoteContent.plainText(it.content).contains(query, true) }
                    .filter { item ->
                        val now = System.currentTimeMillis()
                        when (filterMode) {
                            "TODAY" -> item.createdAt >= java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone(timeZoneId)).apply { set(java.util.Calendar.HOUR_OF_DAY, 0); set(java.util.Calendar.MINUTE, 0); set(java.util.Calendar.SECOND, 0); set(java.util.Calendar.MILLISECOND, 0) }.timeInMillis
                            "WEEK" -> item.createdAt >= now - 7L * 24 * 60 * 60 * 1000
                            "MONTH" -> item.createdAt >= now - 30L * 24 * 60 * 60 * 1000
                            "PINNED" -> item.pinned || item.pinnedToTop
                            "TIMED" -> item.expiresAt != null
                            "CUSTOM" -> (customFilterStartMillis == null || item.createdAt >= customFilterStartMillis!!) && (customFilterEndMillis == null || item.createdAt <= customFilterEndMillis!!)
                            else -> true
                        }
                    }
                val filtered = (when (sortMode) {
                    "NEWEST" -> filteredBase.sortedWith(compareByDescending<Note> { it.createdAt }.thenByDescending { it.id })
                    "OLDEST" -> filteredBase.sortedWith(compareBy<Note> { it.createdAt }.thenBy { it.id })
                    "NAME_ASC" -> filteredBase.sortedBy { it.title.lowercase(Locale.ROOT) }
                    "NAME_DESC" -> filteredBase.sortedByDescending { it.title.lowercase(Locale.ROOT) }
                    "NUMERIC_ASC" -> filteredBase.sortedWith(compareBy<Note> { Regex("^\\s*(\\d+)").find(it.title)?.groupValues?.get(1)?.toLongOrNull() ?: Long.MAX_VALUE }.thenBy { it.displayOrder }.thenBy { it.id })
                    "NUMERIC_DESC" -> filteredBase.sortedWith(compareByDescending<Note> { Regex("^\\s*(\\d+)").find(it.title)?.groupValues?.get(1)?.toLongOrNull() ?: Long.MIN_VALUE }.thenBy { it.displayOrder }.thenBy { it.id })
                    "UPDATED_ASC" -> filteredBase.sortedWith(compareBy<Note> { it.updatedAt }.thenBy { it.id })
                    "UPDATED_DESC" -> filteredBase.sortedWith(compareByDescending<Note> { it.updatedAt }.thenByDescending { it.id })
                    "FOLDER_ASC" -> filteredBase.sortedBy { note -> folders.firstOrNull { it.id == note.folderId }?.name.orEmpty().lowercase(Locale.ROOT) }
                    "ORDER_ASC" -> filteredBase.sortedWith(compareBy<Note> { it.displayOrder }.thenBy { it.id })
                    else -> filteredBase.sortedWith(compareBy<Note> { it.displayOrder }.thenByDescending { it.createdAt }.thenByDescending { it.id })
                }).sortedByDescending { it.pinnedToTop }
                if (false && !showSelectionActions && page != Page.FOLDERS && page != Page.PROTECTED_FOLDERS && page != Page.HIDDEN_FOLDERS && page != Page.PROTECTED_HIDDEN_FOLDERS && page != Page.ARCHIVE_FOLDERS && page != Page.PROTECTED_ARCHIVE_FOLDERS && page != Page.TRASH_FOLDERS && page != Page.PROTECTED_TRASH_FOLDERS && vm.selectedIds.isNotEmpty()) Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        val selectedNumbers = filtered.filter { it.id in vm.selectedIds }.map { it.displayOrder }.filter { it > 0 }.sorted()
                        Text(if (selectedNumbers.size == 1) "${selectedNumbers.first()} note selected" else "${selectedNumbers.size} notes selected · ${selectedNumbers.joinToString(", ")}", style = MaterialTheme.typography.titleSmall, maxLines = 2)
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
                            SelectionActionTile(if (vm.selectedIds.size > 1) "Delete all" else "Delete", Icons.Default.Delete, Modifier.weight(1f)) { val selected = filtered.filter { it.id in vm.selectedIds }; pendingDeleteIds = selected.map { it.id }.toSet(); dangerousAction = "SELECTED"; if (deleteRequiresAuth) { beginDestructiveAuthentication("Delete Notes") } else showDeleteAll = true }
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) { TextButton(onClick = { vm.selectedIds = emptySet() }) { Text("Cancel") } }
                    }
                }
                if (customFilterDialog) AlertDialog(
        containerColor = MaterialTheme.colorScheme.surface,
        titleContentColor = MaterialTheme.colorScheme.onSurface,
        textContentColor = MaterialTheme.colorScheme.onSurface,
        
                    onDismissRequest = { customFilterDialog = false },
                    title = { Text("Filter by date and time") },
                    text = {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("Enter a start and end date with hours and minutes, using the selected time zone.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            OutlinedButton(onClick = { pickCustomDateTime(true) }, modifier = Modifier.fillMaxWidth()) { Icon(Icons.Default.CalendarMonth, null); Spacer(Modifier.width(8.dp)); Text("From: $customFilterStart") }
                            OutlinedTextField(customFilterStart, { customFilterStart = it; customFilterError = "" }, modifier = Modifier.fillMaxWidth(), label = { Text("Edit start · yyyy-MM-dd HH:mm") }, singleLine = true)
                            OutlinedButton(onClick = { pickCustomDateTime(false) }, modifier = Modifier.fillMaxWidth()) { Icon(Icons.Default.Event, null); Spacer(Modifier.width(8.dp)); Text("To: $customFilterEnd") }
                            OutlinedTextField(customFilterEnd, { customFilterEnd = it; customFilterError = "" }, modifier = Modifier.fillMaxWidth(), label = { Text("Edit end · yyyy-MM-dd HH:mm") }, singleLine = true)
                            if (customFilterError.isNotBlank()) Text(customFilterError, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.labelSmall)
                        }
                    },
                    confirmButton = {
                        TextButton(onClick = {
                            runCatching {
                                val formatter = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.ROOT).apply { isLenient = false; timeZone = java.util.TimeZone.getTimeZone(timeZoneId) }
                                val start = formatter.parse(customFilterStart)?.time ?: error("Invalid start date/time.")
                                val end = formatter.parse(customFilterEnd)?.time ?: error("Invalid end date/time.")
                                require(start <= end) { "Start must be before or equal to end." }
                                customFilterStartMillis = start; customFilterEndMillis = end + 59_999L; filterMode = "CUSTOM"; customFilterDialog = false
                            }.onFailure { customFilterError = it.message ?: "Enter valid dates and times." }
                        }) { Text("Apply") }
                    },
                    dismissButton = { TextButton(onClick = { customFilterDialog = false }) { Text("Cancel") } }
                )
                if (page != Page.FOLDERS && page != Page.PROTECTED_FOLDERS && page != Page.HIDDEN_FOLDERS && page != Page.PROTECTED_HIDDEN_FOLDERS && page != Page.ARCHIVE_FOLDERS && page != Page.PROTECTED_ARCHIVE_FOLDERS && page != Page.TRASH_FOLDERS && page != Page.PROTECTED_TRASH_FOLDERS && filtered.isEmpty() && childFolders.isEmpty()) Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (isProtectedSpace) Icon(Icons.Default.LockOpen, null, modifier = Modifier.size(38.dp), tint = MaterialTheme.colorScheme.primary)
                        Text("Nothing here yet.", style = MaterialTheme.typography.titleMedium)
                    }
                }
                else if (page != Page.FOLDERS && page != Page.PROTECTED_FOLDERS && page != Page.HIDDEN_FOLDERS && page != Page.PROTECTED_HIDDEN_FOLDERS && page != Page.ARCHIVE_FOLDERS && page != Page.PROTECTED_ARCHIVE_FOLDERS && page != Page.TRASH_FOLDERS && page != Page.PROTECTED_TRASH_FOLDERS && displayFormat == "ICONS") {
                    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (selectedFolder != null) {
                            val attachedFiles = folderAttachments.filter { it.folderId == selectedFolder }
                            if (attachedFiles.isNotEmpty()) Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("Files in this folder", style = MaterialTheme.typography.titleSmall)
                                attachedFiles.forEach { file ->
                                    val fileSelected = file.id in selectedAttachmentIds
                                    Surface(Modifier.fillMaxWidth().combinedClickable(
                                        onClick = { if (selectedAttachmentIds.isNotEmpty()) selectedAttachmentIds = if (fileSelected) selectedAttachmentIds - file.id else selectedAttachmentIds + file.id else openNoteAttachment(context, file.path, file.name, file.mimeType) },
                                        onLongClick = { selectedAttachmentIds = selectedAttachmentIds + file.id; exportFormatSearch = ""; showSelectionActions = vm.selectedIds.size + selectedFolderIds.size + selectedAttachmentIds.size > 1 }
                                    ), shape = RoundedCornerShape(12.dp), color = if (fileSelected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceVariant) {
                                        Row(Modifier.padding(horizontal = 10.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                                            Icon(if (fileSelected && selectedAttachmentIds.size > 1) Icons.Default.CheckCircle else Icons.Default.InsertDriveFile, null, tint = MaterialTheme.colorScheme.primary)
                                            Spacer(Modifier.width(8.dp))
                                            Column(Modifier.weight(1f)) {
                                                Text(file.name, maxLines = 1, style = MaterialTheme.typography.bodyMedium)
                                                Text("${file.mimeType} · ${android.text.format.Formatter.formatShortFileSize(context, file.sizeBytes)}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            }
                                        }
                                    }
                                    if (fileSelected && selectedAttachmentIds.size + vm.selectedIds.size + selectedFolderIds.size == 1) {
                                        Surface(
                                            Modifier.fillMaxWidth().clickable { showSelectionActions = true },
                                            shape = RoundedCornerShape(10.dp),
                                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.85f),
                                            border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f))
                                        ) {
                                            Row(Modifier.padding(vertical = 8.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                                                Icon(Icons.Default.MoreVert, "Actions", modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onPrimaryContainer)
                                                Spacer(Modifier.width(6.dp))
                                                Text("Actions", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onPrimaryContainer)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        if (childFolders.isNotEmpty()) LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(vertical = 4.dp)) {
                            itemsIndexed(childFolders, key = { _, folder -> "icon-child-folder-${folder.id}" }) { folderIndex, folder ->
                                FolderItemCard(folder, folder.displayOrder.takeIf { it > 0 } ?: (folderIndex + 1), folder.id in selectedFolderIds, Page.FOLDER_CONTENT, timeFormat, timeZoneId,
                                    horizontal = true, selectionCount = selectedFolderIds.size + vm.selectedIds.size + selectedAttachmentIds.size, iconMode = false,
                                    noteCount = savedNoteCountsByFolder[folder.id] ?: 0, draftCount = draftNoteCountsByFolder[folder.id] ?: 0,
                                    onOpen = { selectedFolder = folder.id; folderContentReturnPage = page; page = Page.FOLDER_CONTENT },
                                    onLongPress = { selectedFolderIds = selectedFolderIds + folder.id; exportFormatSearch = ""; showSelectionActions = vm.selectedIds.size + selectedFolderIds.size + selectedAttachmentIds.size > 1 },
                                    onNumber = { folderNumberTarget = folder; numberInput = folder.displayOrder.toString() },
                                    onPin = { vm.setFolderPin(folder, !folder.pinnedToTop) }, onNotificationPin = { vm.setFolderNotificationPin(folder, !folder.pinnedNotification) },
                                    onHide = { vm.hideFolder(folder, true) }, onArchive = { vm.archiveFolder(folder) }, onTrash = { deleteFolderTarget = folder },
                                    onRestore = { vm.restoreFolder(folder) }, onPurge = { vm.purgeFolder(folder) }, onTimer = { timerFolderTarget = folder },
                                    onBackup = { launchExportActivity(context, folderId = folder.id, protectedDefault = folderTreeRequiresProtection(setOf(folder.id), folders + hiddenFolders + archivedFolders + trashFolders, allNotesForProtection), shareMode = false) },
                                    onShare = { launchExportActivity(context, folderId = folder.id, protectedDefault = folderTreeRequiresProtection(setOf(folder.id), folders + hiddenFolders + archivedFolders + trashFolders, allNotesForProtection)) },
                                    onMove = { moveFolderTarget = folder; moveFolderParentId = null; moveFolderDialog = true }, onActions = { showSelectionActions = true })
                            }
                        }
                        Box(Modifier.weight(1f)) {
                        androidx.compose.foundation.lazy.grid.LazyVerticalGrid(columns = androidx.compose.foundation.lazy.grid.GridCells.Adaptive(148.dp), state = noteIconGridState, modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(vertical = 8.dp, horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        gridItemsIndexed(filtered, key = { _, note -> "icon-note-${note.id}" }) { noteIndex, note ->
                            NoteCard(note, page, timeFormat, timeZoneId, number = note.displayOrder.takeIf { it > 0 } ?: (noteIndex + 1), onNumberClick = { numberTarget = note; numberInput = (note.displayOrder.takeIf { it > 0 } ?: (noteIndex + 1)).toString() },
                                selected = note.id in vm.selectedIds, selectionCount = vm.selectedIds.size + selectedFolderIds.size + selectedAttachmentIds.size, onLongPress = { vm.selectedIds = vm.selectedIds + note.id; exportFormatSearch = ""; showSelectionActions = vm.selectedIds.size + selectedFolderIds.size + selectedAttachmentIds.size > 1 },
                                onEdit = { if (vm.selectedIds.isNotEmpty()) vm.selectedIds = if (note.id in vm.selectedIds) vm.selectedIds - note.id else vm.selectedIds + note.id else if (note.isProtected && !unlockedNoteKeys.containsKey(note.id)) { noteUnlockTarget = note; noteUnlockPassword = ""; noteUnlockDialog = true } else { editor = note; showEditor = true } },
                                onPin = { pinTarget = note }, onShare = { if (note.id > 0L) launchExportActivity(context, noteId = note.id, protectedDefault = note.isProtected || note.encrypted) }, onBackup = { if (note.id > 0L) launchExportActivity(context, noteId = note.id, protectedDefault = note.isProtected || note.encrypted, shareMode = false) }, onTimer = { timerNoteTarget = note },
                                onHide = { vm.hide(note); backupMessage = "Note ${note.displayOrder} moved to Hidden." }, onArchive = { vm.archive(note); backupMessage = "Note ${note.displayOrder} archived." }, onMove = { requestMoveNote(note) },
                                onDelete = { if (deleteRequiresAuth) { pendingDeleteIds = setOf(note.id); dangerousAction = "SELECTED"; beginDestructiveAuthentication("Delete Notes") } else { vm.delete(note); backupMessage = "Note ${note.displayOrder} moved to Trash." } }, onRestore = { vm.restore(note) }, onPurge = { if (deleteRequiresAuth) { pendingDeleteIds = setOf(note.id); dangerousAction = "PURGE"; beginDestructiveAuthentication("Delete Notes") } else vm.purge(note) }, onActions = { showSelectionActions = true }, iconMode = true)
                        }
                    }
                    FastScrollRails(
                        onNumber = { digit -> val index = filtered.indexOfFirst { it.displayOrder.toString().startsWith(digit) || it.title.trim().firstOrNull()?.let { ch -> ch.isDigit() && ch == digit } == true }; if (index >= 0) uiScope.launch { noteIconGridState.animateScrollToItem(index) } },
                        onLetter = { letter -> val index = filtered.indexOfFirst { it.title.trim().firstOrNull()?.uppercaseChar() == letter }; if (index >= 0) uiScope.launch { noteIconGridState.animateScrollToItem(index) } }
                    )
                    }
                    }
                }
                else if (page != Page.FOLDERS && page != Page.PROTECTED_FOLDERS && page != Page.HIDDEN_FOLDERS && page != Page.PROTECTED_HIDDEN_FOLDERS && page != Page.ARCHIVE_FOLDERS && page != Page.PROTECTED_ARCHIVE_FOLDERS && page != Page.TRASH_FOLDERS && page != Page.PROTECTED_TRASH_FOLDERS && displayFormat == "HORIZONTAL") {
                    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (childFolders.isNotEmpty()) LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(vertical = 8.dp)) {
                            itemsIndexed(childFolders, key = { _, folder -> "folder-${folder.id}" }) { folderIndex, folder ->
                                FolderItemCard(folder, folder.displayOrder.takeIf { it > 0 } ?: (folderIndex + 1), folder.id in selectedFolderIds, Page.FOLDER_CONTENT, timeFormat, timeZoneId, horizontal = true, selectionCount = selectedFolderIds.size + vm.selectedIds.size + selectedAttachmentIds.size, iconMode = false,
                                    noteCount = savedNoteCountsByFolder[folder.id] ?: 0, draftCount = draftNoteCountsByFolder[folder.id] ?: 0,
                                    onOpen = { selectedFolder = folder.id; folderContentReturnPage = page; page = Page.FOLDER_CONTENT }, onLongPress = { selectedFolderIds = selectedFolderIds + folder.id; exportFormatSearch = ""; showSelectionActions = vm.selectedIds.size + selectedFolderIds.size + selectedAttachmentIds.size > 1 },
                                    onNumber = { folderNumberTarget = folder; numberInput = (folder.displayOrder.takeIf { it > 0 } ?: (folderIndex + 1)).toString() }, onPin = { vm.setFolderPin(folder, !folder.pinnedToTop) }, onNotificationPin = { vm.setFolderNotificationPin(folder, !folder.pinnedNotification) },
                                    onHide = { vm.hideFolder(folder, true) }, onArchive = { vm.archiveFolder(folder) }, onTrash = { deleteFolderTarget = folder }, onRestore = { vm.restoreFolder(folder) }, onPurge = { vm.purgeFolder(folder) },
                                    onTimer = { timerFolderTarget = folder }, onBackup = { launchExportActivity(context, folderId = folder.id, protectedDefault = folderTreeRequiresProtection(setOf(folder.id), folders + hiddenFolders + archivedFolders + trashFolders, allNotesForProtection), shareMode = false) }, onShare = { launchExportActivity(context, folderId = folder.id, protectedDefault = folderTreeRequiresProtection(setOf(folder.id), folders + hiddenFolders + archivedFolders + trashFolders, allNotesForProtection)) }, onMove = { moveFolderTarget = folder; moveFolderParentId = null; moveFolderDialog = true }, onActions = { showSelectionActions = true })
                            }
                        }
                        if (selectedFolder != null) {
                            val attachedFiles = folderAttachments.filter { it.folderId == selectedFolder }
                            if (attachedFiles.isNotEmpty()) Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("Files in this folder", style = MaterialTheme.typography.titleSmall)
                                attachedFiles.forEach { file ->
                                    val fileSelected = file.id in selectedAttachmentIds
                                    Surface(Modifier.fillMaxWidth().combinedClickable(
                                        onClick = { if (selectedAttachmentIds.isNotEmpty()) selectedAttachmentIds = if (fileSelected) selectedAttachmentIds - file.id else selectedAttachmentIds + file.id else openNoteAttachment(context, file.path, file.name, file.mimeType) },
                                        onLongClick = { selectedAttachmentIds = selectedAttachmentIds + file.id; exportFormatSearch = ""; showSelectionActions = vm.selectedIds.size + selectedFolderIds.size + selectedAttachmentIds.size > 1 }
                                    ), shape = RoundedCornerShape(12.dp), color = if (fileSelected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceVariant) {
                                        Row(Modifier.padding(horizontal = 10.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                                            Icon(if (fileSelected && selectedAttachmentIds.size > 1) Icons.Default.CheckCircle else Icons.Default.InsertDriveFile, null, tint = MaterialTheme.colorScheme.primary)
                                            Spacer(Modifier.width(8.dp))
                                            Column(Modifier.weight(1f)) {
                                                Text(file.name, maxLines = 1, style = MaterialTheme.typography.bodyMedium)
                                                Text("${file.mimeType} · ${android.text.format.Formatter.formatShortFileSize(context, file.sizeBytes)}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            }
                                        }
                                    }
                                    if (fileSelected && selectedAttachmentIds.size + vm.selectedIds.size + selectedFolderIds.size == 1) {
                                        Surface(
                                            Modifier.fillMaxWidth().clickable { showSelectionActions = true },
                                            shape = RoundedCornerShape(10.dp),
                                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.85f),
                                            border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f))
                                        ) {
                                            Row(Modifier.padding(vertical = 8.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                                                Icon(Icons.Default.MoreVert, "Actions", modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onPrimaryContainer)
                                                Spacer(Modifier.width(6.dp))
                                                Text("Actions", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onPrimaryContainer)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        Box(Modifier.weight(1f)) {
                        LazyColumn(state = noteListState, modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            itemsIndexed(filtered, key = { _, note -> "note-${note.id}" }) { noteIndex, note ->
                                NoteCard(note, page, timeFormat, timeZoneId, number = note.displayOrder.takeIf { it > 0 } ?: (noteIndex + 1), onNumberClick = { numberTarget = note; numberInput = (note.displayOrder.takeIf { it > 0 } ?: (noteIndex + 1)).toString() },
                                    selected = note.id in vm.selectedIds, selectionCount = vm.selectedIds.size + selectedFolderIds.size + selectedAttachmentIds.size, onLongPress = { vm.selectedIds = vm.selectedIds + note.id; exportFormatSearch = ""; showSelectionActions = vm.selectedIds.size + selectedFolderIds.size + selectedAttachmentIds.size > 1 },
                                    onEdit = { if (vm.selectedIds.isNotEmpty()) vm.selectedIds = if (note.id in vm.selectedIds) vm.selectedIds - note.id else vm.selectedIds + note.id else if (note.isProtected && !unlockedNoteKeys.containsKey(note.id)) { noteUnlockTarget = note; noteUnlockPassword = ""; noteUnlockDialog = true } else { editor = note; showEditor = true } },
                                    onPin = { pinTarget = note }, onShare = { if (note.id > 0L) launchExportActivity(context, noteId = note.id, protectedDefault = note.isProtected || note.encrypted) }, onBackup = { if (note.id > 0L) launchExportActivity(context, noteId = note.id, protectedDefault = note.isProtected || note.encrypted, shareMode = false) }, onTimer = { timerNoteTarget = note }, onHide = { vm.hide(note); backupMessage = "Note ${note.displayOrder} moved to Hidden." }, onArchive = { vm.archive(note); backupMessage = "Note ${note.displayOrder} archived." }, onMove = { requestMoveNote(note) },
                                    onDelete = { vm.delete(note); backupMessage = "Note ${note.displayOrder} moved to Trash." }, onRestore = { vm.restore(note); backupMessage = "Note ${note.displayOrder} restored." }, onPurge = { vm.purge(note); backupMessage = "Note ${note.displayOrder} permanently deleted." }, onActions = { showSelectionActions = true }, iconMode = false, horizontalMode = true)
                            }
                        }
                        FastScrollRails(
                            onNumber = { digit -> val index = filtered.indexOfFirst { it.displayOrder.toString().startsWith(digit) || it.title.trim().firstOrNull()?.let { ch -> ch.isDigit() && ch == digit } == true }; if (index >= 0) uiScope.launch { noteListState.animateScrollToItem(index) } },
                            onLetter = { letter -> val index = filtered.indexOfFirst { it.title.trim().firstOrNull()?.uppercaseChar() == letter }; if (index >= 0) uiScope.launch { noteListState.animateScrollToItem(index) } }
                        )
                        }
                        }
                    }
                else if (page != Page.FOLDERS && page != Page.PROTECTED_FOLDERS && page != Page.HIDDEN_FOLDERS && page != Page.PROTECTED_HIDDEN_FOLDERS && page != Page.ARCHIVE_FOLDERS && page != Page.PROTECTED_ARCHIVE_FOLDERS && page != Page.TRASH_FOLDERS && page != Page.PROTECTED_TRASH_FOLDERS) Box(Modifier.fillMaxSize()) {
                    LazyColumn(state = noteListState, modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 28.dp, end = 28.dp, top = 8.dp, bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    itemsIndexed(childFolders, key = { _, folder -> "folder-${folder.id}" }) { folderIndex, folder ->
                        FolderItemCard(folder, folder.displayOrder.takeIf { it > 0 } ?: (folderIndex + 1), folder.id in selectedFolderIds, when (page) { Page.HIDDEN -> Page.HIDDEN_FOLDERS; Page.ARCHIVE -> Page.ARCHIVE_FOLDERS; Page.TRASH -> Page.TRASH_FOLDERS; else -> Page.FOLDERS }, timeFormat, timeZoneId, horizontal = false, selectionCount = selectedFolderIds.size + vm.selectedIds.size + selectedAttachmentIds.size,
                            noteCount = savedNoteCountsByFolder[folder.id] ?: 0, draftCount = draftNoteCountsByFolder[folder.id] ?: 0, subfolderCount = subfolderCountsByParent[folder.id] ?: 0, showProtectedCover = unlockedFolderPasswords.containsKey(folder.id) || unlockedFolderKeys.containsKey(folder.id),
                            onOpen = {
                                if (folder.isDraft) { folderDraftId = folder.id; folderName = folder.name; folderParentId = folder.parentFolderId; folderEncrypted = folder.encrypted; folderAuthMethod = folder.authMethod; folderCoverPath = folder.coverImagePath; folderDialog = true }
                                else if (folder.encrypted && !unlockedFolderPasswords.containsKey(folder.id) && !unlockedFolderKeys.containsKey(folder.id)) { folderUnlockTarget = folder; folderUnlockReturnPage = page; folderPassword = ""; folderUnlockDialog = true }
                                else { selectedFolder = folder.id; folderContentReturnPage = page; page = Page.FOLDER_CONTENT }
                            },
                            onLongPress = { selectedFolderIds = selectedFolderIds + folder.id; exportFormatSearch = ""; showSelectionActions = vm.selectedIds.size + selectedFolderIds.size + selectedAttachmentIds.size > 1 },
                            onNumber = { folderNumberTarget = folder; numberInput = (folder.displayOrder.takeIf { it > 0 } ?: (folderIndex + 1)).toString() },
                            onPin = { vm.setFolderPin(folder, !folder.pinnedToTop) }, onNotificationPin = { vm.setFolderNotificationPin(folder, !folder.pinnedNotification) },
                            onHide = { vm.hideFolder(folder, page != Page.HIDDEN) }, onArchive = { vm.archiveFolder(folder) }, onTrash = { if (deleteRequiresAuth) { pendingDeleteFolderIds = setOf(folder.id); beginDestructiveAuthentication("Delete Folders") } else deleteFolderTarget = folder },
                            onRestore = { vm.restoreFolder(folder) }, onPurge = { if (deleteRequiresAuth) { pendingDeleteFolderIds = setOf(folder.id); beginDestructiveAuthentication("Delete Folders") } else vm.purgeFolder(folder) },
                            onTimer = { timerFolderTarget = folder }, onBackup = { launchExportActivity(context, folderId = folder.id, protectedDefault = folderTreeRequiresProtection(setOf(folder.id), folders + hiddenFolders + archivedFolders + trashFolders, allNotesForProtection), shareMode = false) },
                            onShare = { launchExportActivity(context, folderId = folder.id, protectedDefault = folderTreeRequiresProtection(setOf(folder.id), folders + hiddenFolders + archivedFolders + trashFolders, allNotesForProtection)) }, onMove = { moveFolderTarget = folder; moveFolderParentId = null; moveFolderDialog = true }
                        )
                    }
                    itemsIndexed(filtered, key = { _, note -> "note-${note.id}" }) { noteIndex, note -> NoteCard(note, page, timeFormat, timeZoneId, number = note.displayOrder.takeIf { it > 0 } ?: (noteIndex + 1), onNumberClick = { numberTarget = note; numberInput = (note.displayOrder.takeIf { it > 0 } ?: (noteIndex + 1)).toString() },
                        selected = note.id in vm.selectedIds, selectionCount = vm.selectedIds.size + selectedFolderIds.size + selectedAttachmentIds.size,
                        onLongPress = { vm.selectedIds = vm.selectedIds + note.id; exportFormatSearch = ""; showSelectionActions = vm.selectedIds.size + selectedFolderIds.size + selectedAttachmentIds.size > 1 },
                        onEdit = { if (vm.selectedIds.isNotEmpty()) vm.selectedIds = if (note.id in vm.selectedIds) vm.selectedIds - note.id else vm.selectedIds + note.id else if (note.isProtected && !unlockedNoteKeys.containsKey(note.id)) { noteUnlockTarget = note; noteUnlockPassword = ""; noteUnlockDialog = true } else { editor = note; showEditor = true } },
                        onPin = { pinTarget = note }, onShare = { if (note.id > 0L) launchExportActivity(context, noteId = note.id, protectedDefault = note.isProtected || note.encrypted) }, onBackup = { if (note.id > 0L) launchExportActivity(context, noteId = note.id, protectedDefault = note.isProtected || note.encrypted, shareMode = false) }, onTimer = { timerNoteTarget = note }, onHide = { if (page == Page.HIDDEN) { vm.restore(note); backupMessage = "Note ${note.displayOrder} restored from Hidden." } else { vm.hide(note); backupMessage = "Note ${note.displayOrder} moved to Hidden." } },
                        onArchive = { if (page == Page.TRASH) { vm.restoreToArchive(note); backupMessage = "Note ${note.displayOrder} moved to Archive." } else { vm.archive(note); backupMessage = "Note ${note.displayOrder} archived." } }, onMove = { requestMoveNote(note) }, onDelete = { if (deleteRequiresAuth) { pendingDeleteIds = setOf(note.id); dangerousAction = "SELECTED"; beginDestructiveAuthentication("Delete Notes") } else { vm.delete(note); backupMessage = "Note ${note.displayOrder} moved to Trash." } }, onRestore = { vm.restore(note); backupMessage = "Note ${note.displayOrder} restored." }, onPurge = { if (deleteRequiresAuth) { pendingDeleteIds = setOf(note.id); dangerousAction = "PURGE"; beginDestructiveAuthentication("Delete Notes") } else { vm.purge(note); backupMessage = "Note ${note.displayOrder} permanently deleted." } }, onActions = { showSelectionActions = true }) }
                    }
                    }
                    FastScrollRails(
                        onNumber = { digit -> val index = filtered.indexOfFirst { it.displayOrder.toString().startsWith(digit) || it.title.trim().firstOrNull()?.isDigit() == true && it.title.trim().first() == digit }; if (index >= 0) uiScope.launch { noteListState.animateScrollToItem(childFolders.size + index) } },
                        onLetter = { letter -> val index = filtered.indexOfFirst { it.title.trim().firstOrNull()?.uppercaseChar() == letter }; if (index >= 0) uiScope.launch { noteListState.animateScrollToItem(childFolders.size + index) } }
                    )
                }
            }
        if (showImportedFileBrowser) {
            val persistentImportHistory = com.unique.select.notes.attachments.ImportedFileHistory.list(context)
            val historySourcePaths = persistentImportHistory.mapNotNull { it.sourcePath }.toSet()
            val importedEntries = buildList {
                folderAttachments.filter { it.path !in historySourcePaths }.forEach { file -> add(Triple(file.name, file.path, file.mimeType)) }
                allNotesForProtection.forEach { note ->
                    if (!note.fileAttachmentPath.isNullOrBlank() && note.fileAttachmentPath !in historySourcePaths) add(Triple(note.fileAttachmentName ?: File(note.fileAttachmentPath!!).name, note.fileAttachmentPath!!, note.fileAttachmentMimeType ?: "application/octet-stream"))
                    if (!note.imagePath.isNullOrBlank() && note.imagePath !in historySourcePaths) add(Triple("${note.title.ifBlank { "Note ${note.displayOrder}" }} image.jpg", note.imagePath!!, "image/jpeg"))
                }
                persistentImportHistory.forEach { file -> add(Triple(file.name, file.path, file.mimeType)) }
            }.distinctBy { it.second }
            val extensions = importedEntries.map { File(it.first).extension.lowercase(Locale.ROOT).ifBlank { "no extension" } }.distinct().sorted()
            val visibleEntries = importedEntries.filter { entry ->
                val ext = File(entry.first).extension.lowercase(Locale.ROOT).ifBlank { "no extension" }
                (importedFileExtension == null || ext == importedFileExtension) && (entry.first.contains(importedFileSearch, true) || ext.contains(importedFileSearch, true) || entry.third.contains(importedFileSearch, true))
            }
            androidx.compose.ui.window.Dialog(onDismissRequest = { showImportedFileBrowser = false }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
                Surface(Modifier.fillMaxSize().padding(8.dp), shape = RoundedCornerShape(26.dp), color = MaterialTheme.colorScheme.surface) {
                    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) { Text("Imported files", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold); Text("Browse files attached to notes and folders", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                            IconButton(onClick = { showImportedFileBrowser = false }) { Icon(Icons.Default.Close, "Close") }
                        }
                        Text("FILE TYPES", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                        androidx.compose.foundation.lazy.grid.LazyVerticalGrid(columns = androidx.compose.foundation.lazy.grid.GridCells.Adaptive(92.dp), modifier = Modifier.fillMaxWidth().heightIn(max = 150.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            item { Surface(Modifier.fillMaxWidth().clickable { importedFileExtension = null }, shape = RoundedCornerShape(12.dp), color = if (importedFileExtension == null) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant) { Column(Modifier.padding(10.dp), horizontalAlignment = Alignment.CenterHorizontally) { Icon(Icons.Default.FolderOpen, null); Text("All files", style = MaterialTheme.typography.labelSmall) } } }
                            gridItems(extensions) { ext -> Surface(Modifier.fillMaxWidth().clickable { importedFileExtension = ext }, shape = RoundedCornerShape(12.dp), color = if (importedFileExtension == ext) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant) { Column(Modifier.padding(10.dp), horizontalAlignment = Alignment.CenterHorizontally) { Icon(Icons.Default.InsertDriveFile, null, tint = MaterialTheme.colorScheme.primary); Text(ext.uppercase(Locale.ROOT), style = MaterialTheme.typography.labelSmall, maxLines = 1) } } }
                        }
                        HorizontalDivider()
                        Text("${visibleEntries.size} files", style = MaterialTheme.typography.titleSmall)
                        LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            visibleEntries.groupBy { File(it.first).extension.lowercase(Locale.ROOT).ifBlank { "no extension" } }.toSortedMap().forEach { (extension, files) ->
                                item(key = "group-$extension") { Text(extension.uppercase(Locale.ROOT), Modifier.padding(top = 8.dp, start = 4.dp), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold) }
                                items(files, key = { it.second }) { entry ->
                                    Surface(Modifier.fillMaxWidth().clickable { openNoteAttachment(context, entry.second, entry.first, entry.third) }, shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surfaceVariant) {
                                        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) { Icon(Icons.Default.InsertDriveFile, null, tint = MaterialTheme.colorScheme.primary); Spacer(Modifier.width(10.dp)); Column(Modifier.weight(1f)) { Text(entry.first, maxLines = 1, fontWeight = FontWeight.SemiBold); Text(entry.third, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }; Icon(Icons.Default.OpenInNew, null) }
                                    }
                                }
                            }
                            if (visibleEntries.isEmpty()) item { Box(Modifier.fillMaxWidth().padding(30.dp), contentAlignment = Alignment.Center) { Text(if (importedEntries.isEmpty()) "No imported files yet." else "No matching files.") } }
                        }
                        OutlinedTextField(importedFileSearch, { importedFileSearch = it }, Modifier.fillMaxWidth(), singleLine = true, placeholder = { Text("Search files or formats") }, leadingIcon = { Icon(Icons.Default.Search, null) })
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) { TextButton(onClick = { importedFileExtension = null; importedFileSearch = "" }) { Text("Clear filters") }; TextButton(onClick = { showImportedFileBrowser = false }) { Text("Close") } }
                    }
                }
            }
        }
        if (showSelectionActions) {
            val selectedNoteRecords = (notes + allActiveNotes).distinctBy { it.id }.filter { it.id in vm.selectedIds }
            val selectedFolderRecords = (folders + hiddenFolders + archivedFolders + trashFolders).distinctBy { it.id }.filter { it.id in selectedFolderIds }
            val selectedAttachmentRecords = folderAttachments.filter { it.id in selectedAttachmentIds }
            val selectingAttachments = selectedAttachmentIds.isNotEmpty()
            val noteNumbers = selectedNoteRecords.map { it.displayOrder }.filter { it > 0 }.sorted()
            val folderNumbers = selectedFolderRecords.map { it.displayOrder }.filter { it > 0 }.sorted()
            val selectingFolders = selectedFolderIds.isNotEmpty()
            androidx.compose.ui.window.Dialog(onDismissRequest = { showSelectionActions = false; vm.selectedIds = emptySet(); selectedFolderIds = emptySet(); selectedAttachmentIds = emptySet() }, properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)) {
                val dialogWindow = (androidx.compose.ui.platform.LocalView.current.parent as? androidx.compose.ui.window.DialogWindowProvider)?.window
                SideEffect {
                    dialogWindow?.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(android.graphics.Color.TRANSPARENT))
                    dialogWindow?.addFlags(android.view.WindowManager.LayoutParams.FLAG_DIM_BEHIND)
                    dialogWindow?.setDimAmount(0.52f)
                    if (Build.VERSION.SDK_INT >= 31) { dialogWindow?.addFlags(android.view.WindowManager.LayoutParams.FLAG_BLUR_BEHIND); dialogWindow?.attributes = dialogWindow?.attributes?.apply { blurBehindRadius = 30 } }
                }
                Surface(Modifier.fillMaxSize().padding(10.dp), shape = RoundedCornerShape(28.dp), color = MaterialTheme.colorScheme.surface.copy(alpha = 0.97f)) {
                    Column(Modifier.fillMaxSize().padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(when { selectingAttachments -> "Selected files"; selectingFolders -> "Selected folders"; else -> "Selected notes" }, style = MaterialTheme.typography.headlineSmall)
                        Text(when {
                            selectingAttachments -> "${selectedAttachmentRecords.size} file(s) selected"
                            selectingFolders -> if (folderNumbers.size == 1) "${folderNumbers.first()} folder selected" else "${folderNumbers.size} folders selected · ${folderNumbers.joinToString(", ")}"
                            else -> if (noteNumbers.size == 1) "${noteNumbers.first()} note selected" else "${noteNumbers.size} notes selected · ${noteNumbers.joinToString(", ")}"
                        }, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                        Surface(Modifier.weight(1f).fillMaxWidth(), shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surfaceVariant) {
                            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                when {
                                    selectingAttachments -> selectedAttachmentRecords.forEach { Text("${it.name} · ${android.text.format.Formatter.formatShortFileSize(context, it.sizeBytes)}", style = MaterialTheme.typography.bodyMedium) }
                                    selectingFolders -> selectedFolderRecords.sortedBy { it.displayOrder }.forEach { Text("${it.displayOrder}. ${it.name}", style = MaterialTheme.typography.bodyMedium) }
                                    else -> selectedNoteRecords.sortedBy { it.displayOrder }.forEach { Text("${it.displayOrder}. ${it.title.ifBlank { "Untitled" }}", style = MaterialTheme.typography.bodyMedium) }
                                }
                            }
                        }
                        if (!selectingAttachments) OutlinedButton(onClick = {
                            pendingNumberExport = if (selectingFolders) folderNumbers.joinToString("\n", postfix = if (folderNumbers.isNotEmpty()) "\n" else "") else noteNumbers.joinToString("\n", postfix = if (noteNumbers.isNotEmpty()) "\n" else "")
                            numberListSaver.launch(if (selectingFolders) "selected-folder-numbers.txt" else "selected-note-numbers.txt")
                        }, modifier = Modifier.fillMaxWidth()) { Icon(Icons.Default.SaveAlt, null); Spacer(Modifier.width(8.dp)); Text("Save assigned numbers as TXT") }
                        val folderTopAction = selectedFolderRecords.any { !it.pinnedToTop }
                        val folderNotificationAction = selectedFolderRecords.any { !it.pinnedNotification }
                        val folderBothAction = selectedFolderRecords.any { !it.pinnedToTop || !it.pinnedNotification }
                        val actionItems: List<SelectionActionItem> = when {
                            selectingAttachments -> listOf(
                                SelectionActionItem("Share Files", Icons.Default.Share) { shareFolderAttachments(context, selectedAttachmentRecords); showSelectionActions = false },
                                SelectionActionItem("Move to Root Folder", Icons.Default.FolderOff, isWide = true) { vm.moveAttachmentsToFolder(selectedAttachmentIds.toList(), 0L); selectedAttachmentIds = emptySet(); showSelectionActions = false },
                                SelectionActionItem("Move to Folder...", Icons.Default.Folder) { bulkTargetFolder = null; bulkFolderDialog = true; showSelectionActions = false },
                                SelectionActionItem("Remove Files", Icons.Default.Delete, isDestructive = true, isWide = true) { selectedAttachmentRecords.forEach { vm.removeFolderAttachment(it) }; selectedAttachmentIds = emptySet(); showSelectionActions = false }
                            )
                            selectingFolders -> listOf(
                                SelectionActionItem(if (folderTopAction) "Pin to Top" else "Unpin Top", Icons.Default.PushPin) { selectedFolderRecords.forEach { vm.setFolderPin(it, folderTopAction) }; showSelectionActions = false },
                                SelectionActionItem(if (folderNotificationAction) "Pin Notification" else "Unpin Notification", if (folderNotificationAction) Icons.Default.NotificationsActive else Icons.Default.NotificationsOff) { selectedFolderRecords.forEach { vm.setFolderNotificationPin(it, folderNotificationAction) }; showSelectionActions = false },
                                SelectionActionItem(if (folderBothAction) "Pin Both" else "Unpin Both", Icons.Default.PushPin, Icons.Default.NotificationsActive, isWide = true) { selectedFolderRecords.forEach { vm.setFolderPin(it, folderBothAction); vm.setFolderNotificationPin(it, folderBothAction) }; showSelectionActions = false },
                                SelectionActionItem("Timer", Icons.Default.Timer) { bulkTimerFolderIds = selectedFolderIds; showSelectionActions = false },
                                SelectionActionItem("Export Archive", Icons.Default.Backup) { launchExportActivity(context, folderIds = selectedFolderIds, protectedDefault = folderTreeRequiresProtection(selectedFolderIds, folders + hiddenFolders + archivedFolders + trashFolders, allNotesForProtection), shareMode = false); showSelectionActions = false },
                                SelectionActionItem("Share Archive", Icons.Default.Share) { launchExportActivity(context, folderIds = selectedFolderIds, protectedDefault = folderTreeRequiresProtection(selectedFolderIds, folders + hiddenFolders + archivedFolders + trashFolders, allNotesForProtection)); showSelectionActions = false },
                                SelectionActionItem("Hide Folders", Icons.Default.VisibilityOff) { selectedFolderRecords.forEach { vm.hideFolder(it, true) }; selectedFolderIds = emptySet(); showSelectionActions = false },
                                SelectionActionItem("Move to Root Folder", Icons.Default.FolderOff, isWide = true) { selectedFolderRecords.forEach { vm.moveFolderToParent(it.id, null) }; selectedFolderIds = emptySet(); showSelectionActions = false },
                                SelectionActionItem("Move to Parent...", Icons.Default.Folder) { 
                                    val selectedIds = selectedFolderRecords.map { it.id }.toSet()
                                    val roots = selectedFolderRecords.filter { folder ->
                                        var parent = folder.parentFolderId
                                        var nested = false
                                        while (parent != null) { if (parent in selectedIds) { nested = true; break }; parent = (folders + hiddenFolders + archivedFolders + trashFolders).firstOrNull { it.id == parent }?.parentFolderId }
                                        !nested
                                    }.map { it.id }.toSet()
                                    if (roots.size == 1) { moveFolderTarget = selectedFolderRecords.first { it.id == roots.first() }; moveFolderParentId = null; moveFolderDialog = true }
                                    else { bulkMoveFolderIds = roots; bulkMoveFolderParentId = null; bulkMoveFoldersDialog = true }
                                    showSelectionActions = false
                                },
                                SelectionActionItem("Move to Protected Space", Icons.Default.Lock, isWide = true) { moveCopyFolderIds = selectedFolderIds; spaceCredentialAction = "MOVE_TO_PROTECTED"; spaceCredentialInput = ""; showSpaceCredentialDialog = true; showSelectionActions = false },
                                SelectionActionItem("Copy to Protected Space", Icons.Default.EnhancedEncryption, isWide = true) { moveCopyFolderIds = selectedFolderIds; spaceCredentialAction = "COPY_TO_PROTECTED"; spaceCredentialInput = ""; showSpaceCredentialDialog = true; showSelectionActions = false },
                                SelectionActionItem("Move to Normal Space", Icons.Default.LockOpen, isWide = true) { moveCopyFolderIds = selectedFolderIds; spaceCredentialAction = "MOVE_TO_NORMAL"; spaceCredentialInput = ""; showSpaceCredentialDialog = true; showSelectionActions = false },
                                SelectionActionItem("Copy to Normal Space", Icons.Default.FileCopy, isWide = true) { moveCopyFolderIds = selectedFolderIds; spaceCredentialAction = "COPY_TO_NORMAL"; spaceCredentialInput = ""; showSpaceCredentialDialog = true; showSelectionActions = false },
                                SelectionActionItem(if (selectedFolderIds.size > 1) "Delete All" else "Delete", Icons.Default.Delete, isDestructive = true, isWide = true) { pendingDeleteFolderIds = selectedFolderIds; bulkDeleteFoldersDialog = true; showSelectionActions = false }
                            )
                            else -> buildList {
                                val noteTopAction = selectedNoteRecords.any { !it.pinnedToTop }
                                val noteNotificationAction = selectedNoteRecords.any { !it.pinned }
                                val noteBothAction = selectedNoteRecords.any { !it.pinnedToTop || !it.pinned }
                                add(SelectionActionItem(if (noteTopAction) "Pin to Top" else "Unpin Top", Icons.Default.PushPin) { selectedNoteRecords.forEach { vm.pinToTop(it, noteTopAction) }; showSelectionActions = false })
                                add(SelectionActionItem(if (noteNotificationAction) "Pin Notification" else "Unpin Notification", if (noteNotificationAction) Icons.Default.NotificationsActive else Icons.Default.NotificationsOff) { selectedNoteRecords.forEach { vm.setNotificationPin(it, noteNotificationAction) }; showSelectionActions = false })
                                add(SelectionActionItem(if (noteBothAction) "Pin Both" else "Unpin Both", Icons.Default.PushPin, Icons.Default.NotificationsActive, isWide = true) { selectedNoteRecords.forEach { vm.pinToTop(it, noteBothAction); vm.setNotificationPin(it, noteBothAction) }; showSelectionActions = false })
                                add(SelectionActionItem("Timer", Icons.Default.Timer) { bulkTimerNoteIds = vm.selectedIds; showSelectionActions = false })
                                add(SelectionActionItem("Export Archive", Icons.Default.Backup) { launchExportActivity(context, noteIds = vm.selectedIds, protectedDefault = selectedNoteRecords.any { it.isProtected || it.encrypted }, shareMode = false); showSelectionActions = false })
                                add(SelectionActionItem("Share Archive", Icons.Default.Share) { launchExportActivity(context, noteIds = vm.selectedIds, protectedDefault = selectedNoteRecords.any { it.isProtected || it.encrypted }); showSelectionActions = false })
                                add(SelectionActionItem("Hide Notes", Icons.Default.VisibilityOff) { selectedNoteRecords.forEach { vm.hide(it) }; vm.selectedIds = emptySet(); showSelectionActions = false })
                                add(SelectionActionItem("Move to Root Folder", Icons.Default.FolderOff, isWide = true) { vm.moveToFolder(vm.selectedIds.toList(), null); vm.selectedIds = emptySet(); showSelectionActions = false })
                                add(SelectionActionItem("Move to Folder...", Icons.Default.Folder) { moveCopyIsCopy = false; bulkTargetFolder = null; bulkFolderDialog = true; showSelectionActions = false })
                                add(SelectionActionItem("Copy to Folder...", Icons.Default.ContentCopy) { moveCopyIsCopy = true; bulkTargetFolder = null; bulkFolderDialog = true; showSelectionActions = false })
                                add(SelectionActionItem("Move to Protected Space", Icons.Default.Lock, isWide = true) { moveCopyNoteIds = vm.selectedIds; spaceCredentialAction = "MOVE_TO_PROTECTED"; spaceCredentialInput = ""; showSpaceCredentialDialog = true; showSelectionActions = false })
                                add(SelectionActionItem("Copy to Protected Space", Icons.Default.EnhancedEncryption, isWide = true) { moveCopyNoteIds = vm.selectedIds; spaceCredentialAction = "COPY_TO_PROTECTED"; spaceCredentialInput = ""; showSpaceCredentialDialog = true; showSelectionActions = false })
                                add(SelectionActionItem("Move to Normal Space", Icons.Default.LockOpen, isWide = true) { moveCopyNoteIds = vm.selectedIds; spaceCredentialAction = "MOVE_TO_NORMAL"; spaceCredentialInput = ""; showSpaceCredentialDialog = true; showSelectionActions = false })
                                add(SelectionActionItem("Copy to Normal Space", Icons.Default.FileCopy, isWide = true) { moveCopyNoteIds = vm.selectedIds; spaceCredentialAction = "COPY_TO_NORMAL"; spaceCredentialInput = ""; showSpaceCredentialDialog = true; showSelectionActions = false })
                                if (page == Page.TRASH) {
                                    add(SelectionActionItem("Restore", Icons.Default.Restore) { selectedNoteRecords.forEach { vm.restore(it) }; vm.selectedIds = emptySet(); showSelectionActions = false })
                                    add(SelectionActionItem("Archive", Icons.Default.Archive) { selectedNoteRecords.forEach { vm.restoreToArchive(it) }; vm.selectedIds = emptySet(); showSelectionActions = false })
                                    add(SelectionActionItem("Delete Permanently", Icons.Default.DeleteForever, isDestructive = true, isWide = true) { pendingDeleteIds = vm.selectedIds; dangerousAction = "PURGE"; if (deleteRequiresAuth) beginDestructiveAuthentication("Delete Notes") else { selectedNoteRecords.forEach { vm.purge(it) }; vm.selectedIds = emptySet() }; showSelectionActions = false })
                                } else if (page == Page.ARCHIVE) {
                                    add(SelectionActionItem("Restore", Icons.Default.Restore) { selectedNoteRecords.forEach { vm.restore(it) }; vm.selectedIds = emptySet(); showSelectionActions = false })
                                    add(SelectionActionItem("Move to Trash", Icons.Default.Delete, isDestructive = true, isWide = true) { selectedNoteRecords.forEach { vm.delete(it) }; vm.selectedIds = emptySet(); showSelectionActions = false })
                                } else {
                                    add(SelectionActionItem("Archive", Icons.Default.Archive) { selectedNoteRecords.forEach { vm.archive(it) }; vm.selectedIds = emptySet(); showSelectionActions = false })
                                    add(SelectionActionItem(if (vm.selectedIds.size > 1) "Delete All" else "Delete", Icons.Default.Delete, isDestructive = true, isWide = true) { pendingDeleteIds = vm.selectedIds; dangerousAction = "SELECTED"; if (deleteRequiresAuth) beginDestructiveAuthentication("Delete Notes") else { selectedNoteRecords.forEach { vm.delete(it) }; vm.selectedIds = emptySet() }; showSelectionActions = false })
                                }
                            }
                        }
                        Column(Modifier.fillMaxWidth().heightIn(max = 280.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            var aIdx = 0
                            while (aIdx < actionItems.size) {
                                val item = actionItems[aIdx]
                                if (item.isWide) {
                                    SelectionBlockTile(item, Modifier.fillMaxWidth())
                                    aIdx++
                                } else {
                                    val next = actionItems.getOrNull(aIdx + 1)
                                    if (next != null && !next.isWide) {
                                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            SelectionBlockTile(item, Modifier.weight(1f))
                                            SelectionBlockTile(next, Modifier.weight(1f))
                                        }
                                        aIdx += 2
                                    } else {
                                        SelectionBlockTile(item, Modifier.fillMaxWidth())
                                        aIdx++
                                    }
                                }
                            }
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                            TextButton(onClick = { vm.selectedIds = emptySet(); selectedFolderIds = emptySet(); selectedAttachmentIds = emptySet(); showSelectionActions = false }) { Text("Cancel selection") }
                            TextButton(onClick = { showSelectionActions = false }) { Text("Done") }
                        }
                    }
                }
            }
        }
        if (showExistingNotesDialog && selectedFolder != null) {
            val candidates = allActiveNotes.filter { !it.isDraft && it.folderId != selectedFolder && !it.hidden && !it.archived && it.deletedAt == null }
            AlertDialog(
        containerColor = MaterialTheme.colorScheme.surface,
        titleContentColor = MaterialTheme.colorScheme.onSurface,
        textContentColor = MaterialTheme.colorScheme.onSurface,
        onDismissRequest = { showExistingNotesDialog = false; existingNoteIds = emptySet() },
                title = { Text("Add existing notes") },
                text = {
                    Column(Modifier.fillMaxWidth().heightIn(max = 440.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        if (candidates.isEmpty()) Text("There are no other saved notes to add.")
                        candidates.forEach { item ->
                            Row(Modifier.fillMaxWidth().clickable { existingNoteIds = if (item.id in existingNoteIds) existingNoteIds - item.id else existingNoteIds + item.id }.padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                                Checkbox(item.id in existingNoteIds, { checked -> existingNoteIds = if (checked) existingNoteIds + item.id else existingNoteIds - item.id })
                                Column(Modifier.weight(1f)) { Text(item.title.ifBlank { "Untitled" }, maxLines = 1); Text("Note ${item.displayOrder}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                            }
                        }
                    }
                },
                confirmButton = { TextButton(enabled = existingNoteIds.isNotEmpty(), onClick = {
                    val destination = selectedFolder
                    vm.moveToFolder(existingNoteIds.toList(), destination, destination?.let { unlockedFolderPasswords[it] }) { error -> backupMessage = error?.let { "Could not add notes: $it" } ?: "${existingNoteIds.size} existing note(s) added to folder." }
                    showExistingNotesDialog = false; existingNoteIds = emptySet()
                }) { Text("Add to folder") } },
                dismissButton = { TextButton(onClick = { showExistingNotesDialog = false; existingNoteIds = emptySet() }) { Text("Cancel") } })
        }
        val editorDraftPassword = (editor?.folderId ?: selectedFolder)?.let { unlockedFolderPasswords[it] }
        if (showEditor) NoteEditor(editor ?: selectedFolder?.let { folderId -> Note(content = "", folderId = folderId, encrypted = folders.firstOrNull { it.id == folderId }?.encrypted == true) }, timeFormat, timeZoneId, isDark = theme == ThemeMode.DARK, onDismiss = { showEditor = false; editor = null; vm.selectedIds = emptySet() }, onBackup = { note -> launchExportActivity(context, noteId = note.id, protectedDefault = note.isProtected || note.encrypted, shareMode = false) }, onShare = { note -> if (note.id > 0L) launchExportActivity(context, noteId = note.id, protectedDefault = note.isProtected || note.encrypted) else backupMessage = "Save the note before sharing it." }, onDraftChange = { draft, noteCredential, onSaved -> vm.saveDraft(draft, editorDraftPassword, noteCredential) { id ->
            onSaved(id)
            if (!lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED) && draft.folderId != null) {
                vm.forgetFolderPassword(draft.folderId!!)
                unlockedFolderPasswords.remove(draft.folderId!!)
            }
        } }, onPin = { pinTarget = it }, onTimer = { timerNoteTarget = it }, onHide = { vm.hide(it); showEditor = false; editor = null; vm.selectedIds = emptySet() }, onDelete = { target -> if (deleteRequiresAuth) { pendingDeleteIds = setOf(target.id); dangerousAction = "SELECTED"; beginDestructiveAuthentication("Delete Notes") } else vm.delete(target); showEditor = false; editor = null; vm.selectedIds = emptySet() }, onBiometricKeySaved = { id, wrapped, alias -> vm.setNoteBiometricKey(id, wrapped, alias) }, onSave = { edited, noteCredential ->
            val folder = folders.firstOrNull { it.id == selectedFolder }
            val toSave = if (edited.id == 0L) edited.copy(folderId = folder?.id, encrypted = folder?.encrypted == true) else edited
            vm.save(toSave, noteCredential)
            if (prefs.getLong("quick_draft_id", -1L) == toSave.id) prefs.edit().remove("quick_draft_id").apply()
            showEditor = false
            editor = null
            vm.selectedIds = emptySet()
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
        if (showAddOptions) AlertDialog(
            onDismissRequest = { showAddOptions = false },
            containerColor = MaterialTheme.colorScheme.surface,
            titleContentColor = MaterialTheme.colorScheme.onSurface,
            textContentColor = MaterialTheme.colorScheme.onSurface,
            title = { Text(if (page == Page.PROTECTED_NOTES || page == Page.PROTECTED_FOLDERS || page == Page.PROTECTED_HIDDEN_FOLDERS || page == Page.PROTECTED_ARCHIVE_FOLDERS || page == Page.PROTECTED_TRASH_FOLDERS) "Add to protected space" else "Add to normal space") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    @Composable fun AddChoice(title: String, subtitle: String, icon: androidx.compose.ui.graphics.vector.ImageVector, onClick: () -> Unit) {
                        Surface(Modifier.fillMaxWidth().clickable(onClick = onClick), shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surfaceVariant) {
                            Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(icon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(26.dp))
                                Spacer(Modifier.width(12.dp))
                                Column(Modifier.weight(1f)) { Text(title, fontWeight = FontWeight.SemiBold); Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                                Icon(Icons.Default.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                    AddChoice("Add note", if (page == Page.PROTECTED_NOTES || page == Page.PROTECTED_HIDDEN_FOLDERS || page == Page.PROTECTED_ARCHIVE_FOLDERS || page == Page.PROTECTED_TRASH_FOLDERS) "Create here, then use Protect in the editor to secure it." else "Create a new note here.", Icons.Default.Description) {
                        showAddOptions = false
                        editor = Note(content = "", folderId = selectedFolder)
                        showEditor = true
                    }
                    AddChoice("Add folder", "Create a folder in this space.", Icons.Default.Folder) {
                        showAddOptions = false
                        folderDraftId = 0L; folderName = ""; folderParentId = selectedFolder
                        folderCoverPath = null
                        folderEncrypted = page == Page.PROTECTED_FOLDERS || page == Page.PROTECTED_HIDDEN_FOLDERS || page == Page.PROTECTED_ARCHIVE_FOLDERS || page == Page.PROTECTED_TRASH_FOLDERS
                        folderDialog = true
                    }
                    AddChoice("Import file to folder / root", "Import files directly into current folder or root space.", Icons.Default.AttachFile) {
                        showAddOptions = false
                        folderFilePicker.launch(arrayOf("*/*"))
                    }
                    AddChoice("Import file into new note", "Attach a document or file to a new note.", Icons.Default.NoteAdd) {
                        showAddOptions = false
                        importNoteFilePicker.launch(arrayOf("*/*"))
                    }
                    AddChoice("Import folder", "Import a device folder and its files.", Icons.Default.FolderOpen) {
                        showAddOptions = false
                        importFolderPicker.launch(null)
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showAddOptions = false }) { Text("Cancel") } }
        )
        if (showAddInsideFolderDialog) AlertDialog(
        containerColor = MaterialTheme.colorScheme.surface,
        titleContentColor = MaterialTheme.colorScheme.onSurface,
        textContentColor = MaterialTheme.colorScheme.onSurface,
        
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
                    Surface(Modifier.fillMaxWidth().clickable { showAddInsideFolderDialog = false; existingNoteIds = emptySet(); showExistingNotesDialog = true }, shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surfaceVariant) {
                        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) { Icon(Icons.Default.LibraryAdd, null); Spacer(Modifier.width(12.dp)); Column { Text("Add existing notes", fontWeight = FontWeight.SemiBold); Text("Move saved notes into this folder.", style = MaterialTheme.typography.bodySmall) } }
                    }
                    Surface(Modifier.fillMaxWidth().clickable { showAddInsideFolderDialog = false; folderFilePicker.launch(arrayOf("*/*")) }, shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surfaceVariant) {
                        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) { Icon(Icons.Default.AttachFile, null); Spacer(Modifier.width(12.dp)); Column { Text("Add files from device", fontWeight = FontWeight.SemiBold); Text("Attach multiple files of any supported type.", style = MaterialTheme.typography.bodySmall) } }
                    }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { showAddInsideFolderDialog = false }) { Text("Cancel") } }
        )
        if (folderDialog) AlertDialog(
        containerColor = MaterialTheme.colorScheme.surface,
        titleContentColor = MaterialTheme.colorScheme.onSurface,
        textContentColor = MaterialTheme.colorScheme.onSurface,
        
            onDismissRequest = { folderDraftSaveJob?.cancel(); if (folderName.isNotBlank()) vm.saveFolderDraft(folderName, folderDraftId, folderCoverPath, folderParentId) {}; folderDialog = false; folderName = ""; folderPassword = ""; folderDraftId = 0L; folderEncrypted = false; folderAuthMethod = "PASSWORD"; folderCoverPath = null; folderParentId = null; pendingImportFolderUri = null },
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
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { folderImagePicker.launch(androidx.activity.result.PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                        Icon(Icons.Default.Image, null); Spacer(Modifier.width(8.dp)); Text("Choose cover image", maxLines = 1, softWrap = false)
                    }
                    OutlinedButton(onClick = { folderImageDocumentPicker.launch(arrayOf("image/*")) }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                        Icon(Icons.Default.FolderOpen, null); Spacer(Modifier.width(8.dp)); Text("Browse device images", maxLines = 1, softWrap = false)
                    }
                }
                if (folderCoverPath != null) Text("Cover selected", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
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
                val importUri = pendingImportFolderUri
                vm.createFolder(folderName, folderEncrypted, if (folderEncrypted) folderPassword else null, folderAuthMethod, folderDraftId, folderCoverPath, folderParentId) { createdFolderId ->
                    if (importUri != null) {
                        uiScope.launch(Dispatchers.IO) {
                            val sourceFolder = androidx.documentfile.provider.DocumentFile.fromTreeUri(context, importUri)
                            var imported = 0
                            fun importTree(directory: androidx.documentfile.provider.DocumentFile, relative: String = "") {
                                directory.listFiles().forEach { child ->
                                    if (child.isDirectory) importTree(child, listOf(relative, child.name ?: "Folder").filter { it.isNotBlank() }.joinToString("/"))
                                    else if (child.isFile) runCatching {
                                        val stored = com.unique.select.notes.attachments.AttachmentStorage.saveFile(context, child.uri, "folder-import")
                                        com.unique.select.notes.attachments.ImportedFileHistory.record(context, stored.path, stored.name, stored.mimeType)
                                        val displayName = if (relative.isBlank()) stored.name else "$relative/${stored.name}"
                                        vm.addFolderAttachment(createdFolderId, stored.copy(name = displayName))
                                        imported++
                                    }.onFailure { android.util.Log.e("UniqueSelectNotes", "Folder import failed for ${child.name}", it) }
                                }
                            }
                            sourceFolder?.let { importTree(it) }
                            kotlinx.coroutines.withContext(Dispatchers.Main) { backupMessage = "Imported $imported file(s) into the new folder." }
                        }
                    }
                }
                pendingImportFolderUri = null
                folderDialog = false; folderName = ""; folderPassword = ""; folderEncrypted = false; folderAuthMethod = "PASSWORD"; folderDraftId = 0L; folderCoverPath = null; folderParentId = null
            }) { Text("Create") } },
            dismissButton = { TextButton(onClick = { folderDraftSaveJob?.cancel(); if (folderName.isNotBlank()) vm.saveFolderDraft(folderName, folderDraftId, folderCoverPath, folderParentId) {}; folderDialog = false; folderName = ""; folderPassword = ""; folderDraftId = 0L; folderEncrypted = false; folderAuthMethod = "PASSWORD"; folderCoverPath = null; folderParentId = null; pendingImportFolderUri = null }) { Text("Cancel") } }
        )
        if (folderUnlockDialog && folderUnlockTarget != null) AlertDialog(
        containerColor = MaterialTheme.colorScheme.surface,
        titleContentColor = MaterialTheme.colorScheme.onSurface,
        textContentColor = MaterialTheme.colorScheme.onSurface,
        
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
        if (bulkFolderDialog) androidx.compose.ui.window.Dialog(onDismissRequest = { bulkFolderDialog = false; bulkFolderPassword = ""; vm.selectedIds = emptySet() }) {
            Card(shape = RoundedCornerShape(26.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(if (moveCopyIsCopy) "Copy selected notes" else "Move selected notes", style = MaterialTheme.typography.headlineSmall)
                    Text("Choose a destination folder", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Surface(Modifier.fillMaxWidth().clickable { bulkTargetFolder = null }, shape = RoundedCornerShape(14.dp), color = if (bulkTargetFolder == null) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant) {
                        Row(Modifier.padding(13.dp), verticalAlignment = Alignment.CenterVertically) { Icon(Icons.Default.FolderOff, null); Spacer(Modifier.width(12.dp)); Text("Root / No folder", Modifier.weight(1f), fontWeight = FontWeight.SemiBold); if (bulkTargetFolder == null) Icon(Icons.Default.CheckCircle, null) }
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
                        TextButton(onClick = { bulkFolderDialog = false; bulkFolderPassword = ""; vm.selectedIds = emptySet() }) { Text("Cancel") }
                        TextButton(enabled = folders.firstOrNull { it.id == bulkTargetFolder }?.let { !it.encrypted || bulkFolderPassword.length >= if (it.authMethod == "PIN") 4 else 8 } != false, onClick = {
                            val target = folders.firstOrNull { it.id == bulkTargetFolder }
                            if (target?.encrypted == true && (target.passwordHash == null || !CredentialHasher.verify(bulkFolderPassword.toCharArray(), target.passwordHash))) backupMessage = "Incorrect destination folder password."
                            else {
                                if (selectedAttachmentIds.isNotEmpty()) {
                                    val count = selectedAttachmentIds.size
                                    val targetId = bulkTargetFolder ?: 0L
                                    vm.moveAttachmentsToFolder(selectedAttachmentIds.toList(), targetId)
                                    backupMessage = "$count file(s) moved successfully."
                                    selectedAttachmentIds = emptySet()
                                } else {
                                    val selectedCount = vm.selectedIds.size
                                    if (moveCopyIsCopy) {
                                        vm.copyToFolder(vm.selectedIds.toList(), bulkTargetFolder, bulkFolderPassword.takeIf { it.isNotBlank() }) { error -> backupMessage = error?.let { "Copy failed: $it" } ?: "$selectedCount note(s) copied successfully." }
                                    } else {
                                        vm.moveToFolder(vm.selectedIds.toList(), bulkTargetFolder, bulkFolderPassword.takeIf { it.isNotBlank() }) { error -> backupMessage = error?.let { "Move failed: $it" } ?: "$selectedCount note(s) moved successfully." }
                                    }
                                    vm.selectedIds = emptySet()
                                }
                                bulkFolderDialog = false; bulkFolderPassword = ""
                            }
                        }) { Text(if (moveCopyIsCopy) "Copy" else "Move") }
                    }
                }
            }
        }
        if (showSpaceCredentialDialog) {
            AlertDialog(
                containerColor = MaterialTheme.colorScheme.surface,
                titleContentColor = MaterialTheme.colorScheme.onSurface,
                textContentColor = MaterialTheme.colorScheme.onSurface,
                onDismissRequest = {
                    showSpaceCredentialDialog = false
                    spaceCredentialInput = ""
                    vm.selectedIds = emptySet()
                },
                title = {
                    Text(
                        when (spaceCredentialAction) {
                            "MOVE_TO_PROTECTED" -> "Move to Protected Space"
                            "COPY_TO_PROTECTED" -> "Copy to Protected Space"
                            "MOVE_TO_NORMAL" -> "Move to Normal Space"
                            "COPY_TO_NORMAL" -> "Copy to Normal Space"
                            else -> "Protected Space Action"
                        }
                    )
                },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            when (spaceCredentialAction) {
                                "MOVE_TO_PROTECTED" -> "Choose a credential to encrypt and protect the selected item(s). They will only be accessible in Protected Space."
                                "COPY_TO_PROTECTED" -> "Choose a credential to encrypt a copy in Protected Space. The original item(s) will remain unencrypted in Normal Space."
                                "MOVE_TO_NORMAL" -> "Enter your protection PIN or password to decrypt and move the item(s) to Normal Space."
                                "COPY_TO_NORMAL" -> "Enter your protection PIN or password to decrypt a copy into Normal Space. The original item(s) will remain in Protected Space."
                                else -> "Enter credential to proceed."
                            },
                            style = MaterialTheme.typography.bodyMedium
                        )
                        if (spaceCredentialAction in setOf("MOVE_TO_PROTECTED", "COPY_TO_PROTECTED")) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                FilterChip(selected = spaceCredentialMethod == "PIN", onClick = { spaceCredentialMethod = "PIN"; spaceCredentialInput = "" }, label = { Text("PIN") })
                                FilterChip(selected = spaceCredentialMethod == "PASSWORD", onClick = { spaceCredentialMethod = "PASSWORD"; spaceCredentialInput = "" }, label = { Text("Password") })
                            }
                        }
                        OutlinedTextField(
                            value = spaceCredentialInput,
                            onValueChange = { spaceCredentialInput = if (spaceCredentialMethod == "PIN" && spaceCredentialAction in setOf("MOVE_TO_PROTECTED", "COPY_TO_PROTECTED")) it.filter(Char::isDigit) else it },
                            label = { Text(if (spaceCredentialMethod == "PIN") "PIN (4+ digits)" else "Password (8+ characters)") },
                            visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                },
                confirmButton = {
                    TextButton(
                        enabled = spaceCredentialInput.length >= if (spaceCredentialMethod == "PIN") 4 else 8,
                        onClick = {
                            val cred = spaceCredentialInput
                            val method = spaceCredentialMethod
                            when (spaceCredentialAction) {
                                "MOVE_TO_PROTECTED" -> {
                                    if (moveCopyNoteIds.isNotEmpty()) vm.moveToProtectedSpace(moveCopyNoteIds.toList(), cred, method) { error -> backupMessage = error ?: "${moveCopyNoteIds.size} note(s) moved to Protected Space." }
                                    if (moveCopyFolderIds.isNotEmpty()) moveCopyFolderIds.forEach { fid -> vm.moveFolderToProtectedSpace(fid, cred, method) { error -> backupMessage = error ?: "Folder moved to Protected Space." } }
                                }
                                "COPY_TO_PROTECTED" -> {
                                    if (moveCopyNoteIds.isNotEmpty()) vm.copyToProtectedSpace(moveCopyNoteIds.toList(), cred, method) { error -> backupMessage = error ?: "${moveCopyNoteIds.size} note(s) copied to Protected Space." }
                                    if (moveCopyFolderIds.isNotEmpty()) moveCopyFolderIds.forEach { fid -> vm.copyFolderToProtectedSpace(fid, cred, method) { error -> backupMessage = error ?: "Folder copied to Protected Space." } }
                                }
                                "MOVE_TO_NORMAL" -> {
                                    if (moveCopyNoteIds.isNotEmpty()) vm.moveToNormalSpace(moveCopyNoteIds.toList(), cred) { error -> backupMessage = error ?: "${moveCopyNoteIds.size} note(s) moved to Normal Space." }
                                    if (moveCopyFolderIds.isNotEmpty()) moveCopyFolderIds.forEach { fid -> vm.moveFolderToNormalSpace(fid, cred) { error -> backupMessage = error ?: "Folder moved to Normal Space." } }
                                }
                                "COPY_TO_NORMAL" -> {
                                    if (moveCopyNoteIds.isNotEmpty()) vm.copyToNormalSpace(moveCopyNoteIds.toList(), cred) { error -> backupMessage = error ?: "${moveCopyNoteIds.size} note(s) copied to Normal Space." }
                                    if (moveCopyFolderIds.isNotEmpty()) moveCopyFolderIds.forEach { fid -> vm.copyFolderToNormalSpace(fid, cred) { error -> backupMessage = error ?: "Folder copied to Normal Space." } }
                                }
                            }
                            showSpaceCredentialDialog = false
                            spaceCredentialInput = ""
                            moveCopyNoteIds = emptySet()
                            moveCopyFolderIds = emptySet()
                            vm.selectedIds = emptySet()
                            selectedFolderIds = emptySet()
                        }
                    ) {
                        Text("Confirm")
                    }
                },
                dismissButton = {
                    TextButton(onClick = {
                        showSpaceCredentialDialog = false
                        spaceCredentialInput = ""
                        moveCopyNoteIds = emptySet()
                        moveCopyFolderIds = emptySet()
                        vm.selectedIds = emptySet()
                    }) {
                        Text("Cancel")
                    }
                }
            )
        }
        if (bulkMoveFoldersDialog && bulkMoveFolderIds.isNotEmpty()) androidx.compose.ui.window.Dialog(onDismissRequest = { bulkMoveFoldersDialog = false; bulkMoveFolderIds = emptySet(); bulkMoveFolderParentId = null }) {
            val allFolderRecords = (folders + hiddenFolders + archivedFolders + trashFolders).distinctBy { it.id }
            val blockedDestinations = remember(bulkMoveFolderIds, allFolderRecords) {
                val blocked = bulkMoveFolderIds.toMutableSet()
                var changed = true
                while (changed) { changed = false; allFolderRecords.filter { it.parentFolderId in blocked && it.id !in blocked }.forEach { if (blocked.add(it.id)) changed = true } }
                blocked
            }
            Card(shape = RoundedCornerShape(26.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Move selected folders", style = MaterialTheme.typography.headlineSmall)
                    Text("Choose a parent location for ${bulkMoveFolderIds.size} folder(s). Nested contents move with their parent.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Surface(Modifier.fillMaxWidth().clickable { bulkMoveFolderParentId = null }, shape = RoundedCornerShape(14.dp), color = if (bulkMoveFolderParentId == null) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant) {
                        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) { Icon(Icons.Default.FolderOpen, null); Spacer(Modifier.width(10.dp)); Text("Root / No parent", Modifier.weight(1f)); if (bulkMoveFolderParentId == null) Icon(Icons.Default.CheckCircle, null) }
                    }
                    Column(Modifier.fillMaxWidth().heightIn(max = 330.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                        allFolderRecords.filter { it.id !in blockedDestinations && !it.isDraft && !it.encrypted && !it.hidden && !it.archived && it.deletedAt == null }.sortedBy { it.name.lowercase(Locale.ROOT) }.forEach { folder ->
                            Surface(Modifier.fillMaxWidth().clickable { bulkMoveFolderParentId = folder.id }, shape = RoundedCornerShape(14.dp), color = if (bulkMoveFolderParentId == folder.id) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant) {
                                Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) { Icon(Icons.Default.Folder, null); Spacer(Modifier.width(10.dp)); Text(folder.name, Modifier.weight(1f), maxLines = 1); if (bulkMoveFolderParentId == folder.id) Icon(Icons.Default.CheckCircle, null) }
                            }
                        }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        TextButton(onClick = { bulkMoveFoldersDialog = false; bulkMoveFolderIds = emptySet(); bulkMoveFolderParentId = null }) { Text("Cancel") }
                        TextButton(onClick = {
                            val count = bulkMoveFolderIds.size
                            vm.moveFoldersToParent(bulkMoveFolderIds.toList(), bulkMoveFolderParentId) { error -> backupMessage = error?.let { "Folder move failed: $it" } ?: "$count folder(s) moved successfully." }
                            bulkMoveFoldersDialog = false; bulkMoveFolderIds = emptySet(); bulkMoveFolderParentId = null; selectedFolderIds = emptySet()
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
        containerColor = MaterialTheme.colorScheme.surface,
        titleContentColor = MaterialTheme.colorScheme.onSurface,
        textContentColor = MaterialTheme.colorScheme.onSurface,
        
            onDismissRequest = { deleteFolderTarget = null }, title = { Text("Move folder to Trash") },
            text = { val target = deleteFolderTarget!!; Text("Move folder ${target.displayOrder}: ${target.name} and its contents to Trash? You can restore the folder later.") },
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
            androidx.compose.ui.window.Dialog(onDismissRequest = { managePinnedDialog = false }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
                Surface(
                    Modifier
                        .fillMaxWidth(0.95f)
                        .heightIn(max = 680.dp),
                    shape = RoundedCornerShape(26.dp),
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 6.dp
                ) {
                    Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                            Column(Modifier.weight(1f)) {
                                Text("Manage Pinned Items", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                                Text("Reorder or unpin notes and folders pinned to top", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            IconButton(onClick = { managePinnedDialog = false }) {
                                Icon(Icons.Default.Close, "Close")
                            }
                        }

                        TabRow(
                            selectedTabIndex = if (pinnedManagerMode == "NOTES") 0 else 1,
                            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)),
                            containerColor = MaterialTheme.colorScheme.surfaceVariant,
                            contentColor = MaterialTheme.colorScheme.primary
                        ) {
                            Tab(
                                selected = pinnedManagerMode == "NOTES",
                                onClick = { pinnedManagerMode = "NOTES" },
                                text = { Text("📌 Notes (${pinnedNotes.size})", fontWeight = FontWeight.SemiBold) }
                            )
                            Tab(
                                selected = pinnedManagerMode == "FOLDERS",
                                onClick = { pinnedManagerMode = "FOLDERS" },
                                text = { Text("📁 Folders (${pinnedFolders.size})", fontWeight = FontWeight.SemiBold) }
                            )
                        }

                        if (pinnedManagerMode == "NOTES") {
                            if (pinnedNotes.isEmpty()) {
                                Surface(
                                    modifier = Modifier.fillMaxWidth().weight(1f, fill = false).padding(vertical = 32.dp),
                                    color = Color.Transparent
                                ) {
                                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Icon(Icons.Default.PushPin, null, tint = MaterialTheme.colorScheme.outline, modifier = Modifier.size(44.dp))
                                        Text("No notes pinned to top", fontWeight = FontWeight.SemiBold)
                                        Text("Pin any note from its menu to keep it readily accessible here.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            } else {
                                Column(
                                    modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    pinnedNotes.forEachIndexed { index, note ->
                                        Surface(
                                            modifier = Modifier.fillMaxWidth(),
                                            shape = RoundedCornerShape(14.dp),
                                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                                            border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.15f))
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                Surface(
                                                    modifier = Modifier.clickable {
                                                        pinnedNumberNoteTarget = note
                                                        numberInput = (note.pinnedOrder.takeIf { it > 0 } ?: (index + 1)).toString()
                                                    },
                                                    shape = RoundedCornerShape(8.dp),
                                                    color = MaterialTheme.colorScheme.primaryContainer
                                                ) {
                                                    Text(
                                                        text = "#${note.pinnedOrder.takeIf { it > 0 } ?: (index + 1)}",
                                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                                        style = MaterialTheme.typography.labelMedium,
                                                        fontWeight = FontWeight.Bold,
                                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                                    )
                                                }

                                                Column(Modifier.weight(1f)) {
                                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                                        if (note.isProtected || note.encrypted) Icon(Icons.Default.Lock, "Protected", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(14.dp))
                                                        Text(note.title.ifBlank { "Untitled note" }, fontWeight = FontWeight.SemiBold, maxLines = 1)
                                                    }
                                                    if (note.expiresAt != null) {
                                                        ExpiryCountdown(note.expiresAt, note.expireAction, timeFormat, timeZoneId)
                                                    }
                                                }

                                                IconButton(
                                                    enabled = index > 0,
                                                    onClick = { vm.assignPinnedNoteOrder(note.id, index) },
                                                    modifier = Modifier.size(36.dp)
                                                ) {
                                                    Icon(Icons.Default.KeyboardArrowUp, "Move up", tint = if (index > 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.3f))
                                                }

                                                IconButton(
                                                    enabled = index < pinnedNotes.size - 1,
                                                    onClick = { vm.assignPinnedNoteOrder(note.id, index + 2) },
                                                    modifier = Modifier.size(36.dp)
                                                ) {
                                                    Icon(Icons.Default.KeyboardArrowDown, "Move down", tint = if (index < pinnedNotes.size - 1) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.3f))
                                                }

                                                IconButton(
                                                    onClick = { vm.pinToTop(note, false) },
                                                    modifier = Modifier.size(36.dp)
                                                ) {
                                                    Icon(Icons.Default.Close, "Unpin", tint = MaterialTheme.colorScheme.error)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        } else {
                            if (pinnedFolders.isEmpty()) {
                                Surface(
                                    modifier = Modifier.fillMaxWidth().weight(1f, fill = false).padding(vertical = 32.dp),
                                    color = Color.Transparent
                                ) {
                                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Icon(Icons.Default.Folder, null, tint = MaterialTheme.colorScheme.outline, modifier = Modifier.size(44.dp))
                                        Text("No folders pinned to top", fontWeight = FontWeight.SemiBold)
                                        Text("Pin any folder from its menu to keep it readily accessible here.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            } else {
                                Column(
                                    modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    pinnedFolders.forEachIndexed { index, folder ->
                                        Surface(
                                            modifier = Modifier.fillMaxWidth(),
                                            shape = RoundedCornerShape(14.dp),
                                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                                            border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.15f))
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                Surface(
                                                    modifier = Modifier.clickable {
                                                        pinnedNumberFolderTarget = folder
                                                        numberInput = (folder.pinnedOrder.takeIf { it > 0 } ?: (index + 1)).toString()
                                                    },
                                                    shape = RoundedCornerShape(8.dp),
                                                    color = MaterialTheme.colorScheme.primaryContainer
                                                ) {
                                                    Text(
                                                        text = "#${folder.pinnedOrder.takeIf { it > 0 } ?: (index + 1)}",
                                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                                        style = MaterialTheme.typography.labelMedium,
                                                        fontWeight = FontWeight.Bold,
                                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                                    )
                                                }

                                                Column(Modifier.weight(1f)) {
                                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                                        Icon(if (folder.encrypted) Icons.Default.Lock else Icons.Default.Folder, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                                                        Text(folder.name, fontWeight = FontWeight.SemiBold, maxLines = 1)
                                                    }
                                                    if (folder.expiresAt != null) {
                                                        ExpiryCountdown(folder.expiresAt, folder.expireAction, timeFormat, timeZoneId)
                                                    }
                                                }

                                                IconButton(
                                                    enabled = index > 0,
                                                    onClick = { vm.assignPinnedFolderOrder(folder.id, index) },
                                                    modifier = Modifier.size(36.dp)
                                                ) {
                                                    Icon(Icons.Default.KeyboardArrowUp, "Move up", tint = if (index > 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.3f))
                                                }

                                                IconButton(
                                                    enabled = index < pinnedFolders.size - 1,
                                                    onClick = { vm.assignPinnedFolderOrder(folder.id, index + 2) },
                                                    modifier = Modifier.size(36.dp)
                                                ) {
                                                    Icon(Icons.Default.KeyboardArrowDown, "Move down", tint = if (index < pinnedFolders.size - 1) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.3f))
                                                }

                                                IconButton(
                                                    onClick = { vm.setFolderPin(folder, false) },
                                                    modifier = Modifier.size(36.dp)
                                                ) {
                                                    Icon(Icons.Default.Close, "Unpin", tint = MaterialTheme.colorScheme.error)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        Button(
                            onClick = { managePinnedDialog = false },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text("Done")
                        }
                    }
                }
            }
        }
        if (pinnedNumberNoteTarget != null || pinnedNumberFolderTarget != null) AlertDialog(
        containerColor = MaterialTheme.colorScheme.surface,
        titleContentColor = MaterialTheme.colorScheme.onSurface,
        textContentColor = MaterialTheme.colorScheme.onSurface,
        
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
        containerColor = MaterialTheme.colorScheme.surface,
        titleContentColor = MaterialTheme.colorScheme.onSurface,
        textContentColor = MaterialTheme.colorScheme.onSurface,
        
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
        containerColor = MaterialTheme.colorScheme.surface,
        titleContentColor = MaterialTheme.colorScheme.onSurface,
        textContentColor = MaterialTheme.colorScheme.onSurface,
        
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
        containerColor = MaterialTheme.colorScheme.surface,
        titleContentColor = MaterialTheme.colorScheme.onSurface,
        textContentColor = MaterialTheme.colorScheme.onSurface,
        
            onDismissRequest = { bulkDeleteFoldersDialog = false; bulkFolderDeleteContents = false },
            title = { Text(if (selectedFolderIds.size > 1) "Move all selected folders to Trash?" else "Move selected folder to Trash?") },
            text = { val numbers = (folders + hiddenFolders + archivedFolders + trashFolders).filter { it.id in selectedFolderIds }.map { it.displayOrder }.filter { it > 0 }.sorted(); Text("Assigned folder number${if (numbers.size == 1) "" else "s"}: ${numbers.joinToString(", ")}. " + if (deleteRequiresAuth) "The selected folders and their contents will be moved to Trash. Authentication is required." else "The selected folders and their contents will be moved to Trash.") },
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
        containerColor = MaterialTheme.colorScheme.surface,
        titleContentColor = MaterialTheme.colorScheme.onSurface,
        textContentColor = MaterialTheme.colorScheme.onSurface,
        
            onDismissRequest = { showDeleteAll = false; dangerousAction = null },
            title = { Text(when (dangerousAction) { "SELECTED" -> if (pendingDeleteIds.size > 1) "Delete all selected notes?" else "Delete selected note?"; "PURGE" -> "Delete note permanently?"; else -> "Delete all notes and folders?" }) },
            text = { val nums = notes.filter { it.id in pendingDeleteIds }.map { it.displayOrder }.filter { it > 0 }.sorted(); Text((if (nums.isNotEmpty()) "Assigned note number${if (nums.size == 1) "" else "s"}: ${nums.joinToString(", ")}. " else "") + if (deleteRequiresAuth) "This destructive action requires authentication." else "This action cannot be undone.") },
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
                    val target = pinTarget!!
                    @Composable fun PinChoice(label: String, detail: String, icon: ImageVector, action: () -> Unit) {
                        Surface(Modifier.fillMaxWidth().clickable(onClick = action), shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surfaceVariant) {
                            Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) { Icon(icon, null, tint = MaterialTheme.colorScheme.primary); Spacer(Modifier.width(12.dp)); Column { Text(label, fontWeight = FontWeight.SemiBold); Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) } }
                        }
                    }
                    PinChoice(if (target.pinnedToTop) "Unpin top" else "Pin top", if (target.pinnedToTop) "Remove the note from the top of its list" else "Keep this note at the top of its list", Icons.Default.PushPin) { vm.pinToTop(target, !target.pinnedToTop); pinTarget = null }
                    PinChoice(if (target.pinned) "Unpin notification" else "Pin notification", if (target.pinned) "Remove its persistent notification" else "Show a persistent notification", if (target.pinned) Icons.Default.NotificationsOff else Icons.Default.NotificationsActive) { vm.setNotificationPin(target, !target.pinned); pinTarget = null }
                    val bothPinned = target.pinnedToTop && target.pinned
                    PinChoice(if (bothPinned) "Unpin both" else "Pin both", if (bothPinned) "Remove both pin locations" else "Pin at the top and in the notification bar", Icons.Default.PushPin) { vm.pinToTop(target, !bothPinned); vm.setNotificationPin(target, !bothPinned); pinTarget = null }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) { TextButton(onClick = { pinTarget = null }) { Text("Cancel") } }
                }
            }
        }
        if (numberTarget != null) AlertDialog(
        containerColor = MaterialTheme.colorScheme.surface,
        titleContentColor = MaterialTheme.colorScheme.onSurface,
        textContentColor = MaterialTheme.colorScheme.onSurface,
        
            onDismissRequest = { numberTarget = null }, title = { Text("Assign note number") },
            text = { OutlinedTextField(numberInput, { numberInput = it.filter(Char::isDigit) }, label = { Text("Position") }, singleLine = true) },
            confirmButton = { TextButton(enabled = (numberInput.toIntOrNull() ?: 0) > 0, onClick = { vm.assignNoteNumber(numberTarget!!.id, numberInput.toInt()); numberTarget = null }) { Text("Apply") } },
            dismissButton = { TextButton(onClick = { numberTarget = null }) { Text("Cancel") } }
        )
        if (folderNumberTarget != null) AlertDialog(
        containerColor = MaterialTheme.colorScheme.surface,
        titleContentColor = MaterialTheme.colorScheme.onSurface,
        textContentColor = MaterialTheme.colorScheme.onSurface,
        
            onDismissRequest = { folderNumberTarget = null }, title = { Text("Assign folder number") },
            text = { OutlinedTextField(numberInput, { numberInput = it.filter(Char::isDigit) }, label = { Text("Position") }, singleLine = true) },
            confirmButton = { TextButton(enabled = (numberInput.toIntOrNull() ?: 0) > 0, onClick = { vm.assignFolderNumber(folderNumberTarget!!.id, numberInput.toInt()); folderNumberTarget = null }) { Text("Apply") } },
            dismissButton = { TextButton(onClick = { folderNumberTarget = null }) { Text("Cancel") } }
        )
        fun scheduleTimerAction(action: String) {
            val note = timerNoteTarget
            val folder = timerFolderTarget
            val selectedNoteIds = bulkTimerNoteIds.toSet()
            val selectedFolderItems = (folders + hiddenFolders + archivedFolders + trashFolders).distinctBy { it.id }.filter { it.id in bulkTimerFolderIds }
            val selectedFolderIdsSnapshot = selectedFolderItems.map { it.id }.toSet()
            val targetLabel = note?.let { "note ${it.displayOrder}: ${it.title.ifBlank { "Untitled" }}" }
                ?: folder?.let { "folder ${it.displayOrder}: ${it.name}" }
                ?: "${selectedNoteIds.size + selectedFolderIdsSnapshot.size} selected items"
            val total = (if (note != null) 1 else 0) + (if (folder != null) 1 else 0) + selectedNoteIds.size + selectedFolderIdsSnapshot.size
            if (total == 0) {
                timerConfirmation = "No valid timer target was selected."
                return
            }
            timerNoteTarget = null; timerFolderTarget = null; bulkTimerNoteIds = emptySet(); bulkTimerFolderIds = emptySet()
            pickExpiryDateTime(context, timeFormat, timeZoneId) { at ->
                val stamp = SimpleDateFormat(if (timeFormat == "24") "EEE, dd MMM yyyy · HH:mm" else "EEE, dd MMM yyyy · hh:mm a", Locale.getDefault()).apply { timeZone = java.util.TimeZone.getTimeZone(timeZoneId) }.format(Date(at))
                var completed = 0
                val failures = mutableListOf<String>()
                fun complete(error: String?) {
                    if (!error.isNullOrBlank()) failures += error
                    completed++
                    if (completed == total) {
                        if (failures.isEmpty()) {
                            val confirmation = "${action.lowercase(Locale.ROOT).replaceFirstChar { it.uppercase() }} timer set for $targetLabel.\nExpires: $stamp"
                            backupMessage = confirmation
                            timerConfirmation = confirmation
                            android.widget.Toast.makeText(context, confirmation, android.widget.Toast.LENGTH_LONG).show()
                        } else {
                            timerConfirmation = "Timer could not be scheduled for all selected items. ${failures.joinToString("; ")}"
                            backupMessage = timerConfirmation
                        }
                    }
                }
                if (note != null) {
                    vm.scheduleNoteExpiry(note.id, at, action) { error ->
                        if (error == null && editor?.id == note.id) editor = editor?.copy(expiresAt = at, expireAction = action)
                        complete(error)
                    }
                }
                if (folder != null) vm.scheduleFolderExpiry(folder.id, at, action, ::complete)
                selectedNoteIds.forEach { id -> vm.scheduleNoteExpiry(id, at, action, ::complete) }
                selectedFolderIdsSnapshot.forEach { id -> vm.scheduleFolderExpiry(id, at, action, ::complete) }
            }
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
        if (timerConfirmation.isNotBlank()) AlertDialog(
            onDismissRequest = { timerConfirmation = "" },
            containerColor = if (theme == ThemeMode.DARK) androidx.compose.ui.graphics.Color(0xFF20252B) else androidx.compose.ui.graphics.Color(0xFFFFF7FF),
            titleContentColor = if (theme == ThemeMode.DARK) androidx.compose.ui.graphics.Color(0xFFE7E0E8) else androidx.compose.ui.graphics.Color(0xFF211F26),
            textContentColor = if (theme == ThemeMode.DARK) androidx.compose.ui.graphics.Color(0xFFE7E0E8) else androidx.compose.ui.graphics.Color(0xFF211F26),
            title = { Text("Timer scheduled") },
            text = { Text(timerConfirmation) },
            confirmButton = { TextButton(onClick = { timerConfirmation = "" }) { Text("Done") } }
        )
        if (unlockTarget == "Stop Timers") AuthGateDialog("Authenticate with Destructive Timer Lock", timerAuthMethod, unlockInput, { unlockInput = it },
            onUnlock = { supplied ->
                val stored = timerAuthCredential
                if (stored != null && CredentialHasher.verify(supplied.toCharArray(), stored)) {
                    vm.stopDeleteTimers { unlockTarget = null; unlockInput = ""; backupMessage = "All scheduled delete timers have been stopped." }
                } else backupMessage = "Incorrect timer PIN or password."
            }, onBiometric = { success -> if (success) {
                vm.stopDeleteTimers { unlockTarget = null; unlockInput = ""; backupMessage = "All scheduled delete timers have been stopped." }
            } }, onCancel = { unlockTarget = null; unlockInput = "" })
        if (appearance) AlertDialog(
        containerColor = if (theme == ThemeMode.DARK) androidx.compose.ui.graphics.Color(0xFF20252B) else androidx.compose.ui.graphics.Color(0xFFFFF7FF),
        titleContentColor = MaterialTheme.colorScheme.onSurface,
        textContentColor = MaterialTheme.colorScheme.onSurface,
        onDismissRequest = { appearance = false }, title = { Text("Appearance", style = MaterialTheme.typography.headlineSmall) }, text = {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Text("Choose your interface", color = MaterialTheme.colorScheme.onSurfaceVariant)
                val darkActive = theme == ThemeMode.DARK
                Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(22.dp), color = MaterialTheme.colorScheme.surfaceVariant, border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
                    Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Surface(Modifier.weight(1f).clickable {
                            theme = ThemeMode.LIGHT
                            prefs.edit().putString("theme", theme.name).apply()
                        }, shape = RoundedCornerShape(16.dp), color = if (!darkActive) MaterialTheme.colorScheme.primaryContainer else Color.Transparent) {
                            Row(Modifier.padding(horizontal = 10.dp, vertical = 14.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.LightMode, "Light mode", tint = if (!darkActive) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant)
                                Spacer(Modifier.width(7.dp)); Text("Light", fontWeight = if (!darkActive) FontWeight.Bold else FontWeight.Medium, color = if (!darkActive) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface)
                            }
                        }
                        Switch(checked = darkActive, onCheckedChange = { enabled ->
                            theme = if (enabled) ThemeMode.DARK else ThemeMode.LIGHT
                            prefs.edit().putString("theme", theme.name).apply()
                        }, thumbContent = {
                            Icon(if (darkActive) Icons.Default.DarkMode else Icons.Default.LightMode, null, modifier = Modifier.size(15.dp))
                        })
                        Surface(Modifier.weight(1f).clickable {
                            theme = ThemeMode.DARK
                            prefs.edit().putString("theme", theme.name).apply()
                        }, shape = RoundedCornerShape(16.dp), color = if (darkActive) MaterialTheme.colorScheme.primaryContainer else Color.Transparent) {
                            Row(Modifier.padding(horizontal = 10.dp, vertical = 14.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.DarkMode, "Dark mode", tint = if (darkActive) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant)
                                Spacer(Modifier.width(7.dp)); Text("Dark", fontWeight = if (darkActive) FontWeight.Bold else FontWeight.Medium, color = if (darkActive) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface)
                            }
                        }
                    }
                }
                Text(if (darkActive) "Dark mode is active" else "Light mode is active", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
            }
        }, confirmButton = { TextButton(onClick = { appearance = false }) { Text("Done") } })
        if (settings) androidx.compose.ui.window.Dialog(onDismissRequest = { settings = false }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            Card(shape = RoundedCornerShape(26.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), modifier = Modifier.fillMaxWidth(0.94f).heightIn(max = 720.dp)) {
                Column(Modifier.fillMaxWidth().heightIn(max = 700.dp).verticalScroll(rememberScrollState()).padding(14.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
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
                            OutlinedButton(onClick = { languageDialog = true }) { Icon(Icons.Default.Translate, null); Spacer(Modifier.width(6.dp)); Text(if (languageCode == "en") "English" else languageCode) }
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
            containerColor = MaterialTheme.colorScheme.surface,
            titleContentColor = MaterialTheme.colorScheme.onSurface,
            textContentColor = MaterialTheme.colorScheme.onSurface,
            onDismissRequest = { faqDialog = false },
            title = { Text("Frequently asked questions", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold) },
            text = {
                Column(Modifier.fillMaxWidth().heightIn(max = 480.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("How do I access Protected Space?", fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary)
                    Text("Double-tap the 'Notes' or 'Folders' tab in the bottom navigation bar to switch directly into Protected Space. Double-tap again to return to Normal Space. When in Protected Space, a lock indicator banner is shown at the top of your list.")

                    Text("How does Move and Copy between Normal and Protected Space work?", fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary)
                    Text("When you Move an item from Normal Space to Protected Space, it is AES-encrypted with your password/PIN and removed from Normal Space. When you Copy an item to Protected Space, a new encrypted copy is placed in Protected Space while keeping the original unencrypted note or folder in Normal Space (and vice versa).")

                    Text("How does Independent Notepad Screen Lock work?", fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary)
                    Text("You can lock the note editor directly using the lock icon in the editor toolbar. It has its own dedicated PIN, Password, or Biometrics and does NOT require turning on global App Lock or note protection.")

                    Text("What is Plain Mode in the Notepad?", fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary)
                    Text("Plain Mode is enabled by default. In Plain Mode, all text is typed and pasted as pure clean plain text without unexpected HTML styling. You can tap 'Plain Mode (ON)' to switch to Rich Mode for bold, italics, links, quotes, and lists at any time.")

                    Text("How do Pinned Notification Countdowns work?", fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary)
                    Text("When you pin a note or folder that has an active expiry timer, the notification in your Android status bar shows a live ticking chronometer counting down directly to expiration.")

                    Text("How are notes stored?", fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary)
                    Text("Notes are stored locally on your device in a secure Room database. Back up your notes regularly using the Backup option in the top bar.")

                    Text("What does Assigned number sorting do?", fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary)
                    Text("Assigned number sorts notes and folders by the numbered badge shown on each card. You can tap the number badge on any card to jump to a specific order position.")
                }
            },
            confirmButton = { TextButton(onClick = { faqDialog = false }) { Text("Done") } }
        )
        if (languageDialog) androidx.compose.ui.window.Dialog(onDismissRequest = { languageDialog = false }) {
            var languageSearch by remember { mutableStateOf("") }
            Card(shape = RoundedCornerShape(26.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Language", style = MaterialTheme.typography.headlineSmall)
                    OutlinedTextField(languageSearch, { languageSearch = it }, Modifier.fillMaxWidth(), singleLine = true, placeholder = { Text("Search languages") }, leadingIcon = { Icon(Icons.Default.Search, null) })
                    Surface(Modifier.fillMaxWidth().clickable { languageCode = "en"; prefs.edit().putString("language", "en").apply() }, shape = RoundedCornerShape(14.dp), color = if (languageCode == "en") MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceVariant) {
                        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                            RadioButton(selected = languageCode == "en", onClick = { languageCode = "en"; prefs.edit().putString("language", "en").apply() })
                            Spacer(Modifier.width(8.dp)); Text("English", Modifier.weight(1f)); if (languageCode == "en") Icon(Icons.Default.Check, null, tint = MaterialTheme.colorScheme.primary)
                        }
                    }
                    Text("English is currently the only translated language.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) { TextButton(onClick = { languageDialog = false }) { Text("Done") } }
                }
            }
        }
        if (aboutDialog) androidx.compose.ui.window.Dialog(onDismissRequest = { aboutDialog = false }) {
            Card(shape = RoundedCornerShape(28.dp), colors = CardDefaults.cardColors(containerColor = if (theme == ThemeMode.DARK) androidx.compose.ui.graphics.Color(0xFF20252B) else androidx.compose.ui.graphics.Color(0xFFFFF7FF)), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Image(
                        painter = androidx.compose.ui.res.painterResource(if (theme == ThemeMode.DARK) com.unique.select.notes.R.drawable.c_w else com.unique.select.notes.R.drawable.w_b),
                        contentDescription = "Unique Select brand identity",
                        modifier = Modifier.fillMaxWidth(0.78f).heightIn(max = 190.dp),
                        contentScale = ContentScale.Fit
                    )
                    HorizontalDivider()
                    AboutDataBlock("DEVELOPER", "Unique Select")
                    AboutDataBlock("REPOSITORY", "github.com/uniqueselect/Notes", onClick = { context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse("https://github.com/uniqueselect/Notes"))) })
                    AboutDataBlock("LICENSE", "GNU GPL v3.0")
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) { TextButton(onClick = { aboutDialog = false }) { Text("Close") } }
                }
            }
        }
        if (authDialog) AlertDialog(
        containerColor = MaterialTheme.colorScheme.surface,
        titleContentColor = MaterialTheme.colorScheme.onSurface,
        textContentColor = MaterialTheme.colorScheme.onSurface,
        onDismissRequest = { /* Use Cancel to reset the selected lock safely. */ }, title = { Text("${securityTarget ?: "Security"} setup") }, text = {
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
        if (backupMessage != null) AlertDialog(
        containerColor = MaterialTheme.colorScheme.surface,
        titleContentColor = MaterialTheme.colorScheme.onSurface,
        textContentColor = MaterialTheme.colorScheme.onSurface,
        onDismissRequest = { backupMessage = null }, title = { Text("Unique Select Notes") }, text = { Text(backupMessage.orEmpty()) }, confirmButton = { TextButton(onClick = { backupMessage = null }) { Text("OK") } })
    }
}

@Composable private fun AuthGateDialog(titleText: String, method: String, value: String, onValue: (String) -> Unit, onUnlock: (String) -> Unit, onBiometric: (Boolean) -> Unit, onCancel: () -> Unit = {}) {
    val activity = androidx.compose.ui.platform.LocalContext.current as? androidx.fragment.app.FragmentActivity
    AlertDialog(
        containerColor = MaterialTheme.colorScheme.surface,
        titleContentColor = MaterialTheme.colorScheme.onSurface,
        textContentColor = MaterialTheme.colorScheme.onSurface,
        onDismissRequest = onCancel, title = { Text(titleText) }, text = {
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


@Composable
private fun SelectionAction(label: String, icon: ImageVector, onClick: () -> Unit) {
    TextButton(onClick = onClick, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(5.dp))
        Text(label, maxLines = 1, style = MaterialTheme.typography.labelMedium)
    }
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
    selectionCount: Int = 0,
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
    onMove: () -> Unit = {},
    onActions: () -> Unit = {}
) {
    if (iconMode) {
        Card(Modifier.fillMaxWidth().heightIn(min = 112.dp).animateContentSize().combinedClickable(onClick = onOpen, onLongClick = onLongPress), shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = if (selected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceVariant)) {
            Column(Modifier.fillMaxWidth().padding(10.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopEnd) {
                    val cover = remember(folder.coverImagePath, folder.encrypted, showProtectedCover) { if (folder.encrypted && !showProtectedCover) null else com.unique.select.notes.attachments.AttachmentStorage.loadBitmap(folder.coverImagePath) }
                    if (cover != null) Image(cover.asImageBitmap(), "Folder cover", Modifier.fillMaxWidth().height(78.dp), contentScale = ContentScale.Crop)
                    else Surface(Modifier.fillMaxWidth().height(78.dp), shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.primaryContainer) {
                        Box(contentAlignment = Alignment.Center) { Icon(if (folder.encrypted) Icons.Default.Lock else Icons.Default.Folder, null, modifier = Modifier.size(42.dp), tint = MaterialTheme.colorScheme.onPrimaryContainer) }
                    }
                    NumberBadge(folder.displayOrder.takeIf { it > 0 } ?: fallbackNumber, onNumber)
                    if (selected) Icon(Icons.Default.CheckCircle, "Selected", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.align(Alignment.BottomEnd).padding(5.dp))
                }
                Text(folder.name + if (folder.isDraft) " · DRAFT" else "", Modifier.fillMaxWidth(), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, maxLines = 2)
                Text("$noteCount notes · $draftCount drafts · $subfolderCount folders", Modifier.fillMaxWidth(), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2)
                if (folder.pinnedToTop || folder.pinnedNotification) Icon(Icons.Default.PushPin, "Pinned folder", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                if (folder.expiresAt != null) ExpiryCountdown(folder.expiresAt, folder.expireAction, timeFormat, timeZoneId)
            }
        }
        if (selected && selectionCount == 1) Surface(
            Modifier.fillMaxWidth().clickable { onActions() },
            shape = RoundedCornerShape(10.dp),
            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.85f),
            border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f))
        ) {
            Row(Modifier.padding(vertical = 8.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.MoreVert, "Actions", modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onPrimaryContainer)
                Spacer(Modifier.width(6.dp))
                Text("Actions", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onPrimaryContainer)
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
                Spacer(Modifier.width(12.dp))
                val cover = remember(folder.coverImagePath, folder.encrypted, showProtectedCover) { if (folder.encrypted && !showProtectedCover) null else com.unique.select.notes.attachments.AttachmentStorage.loadBitmap(folder.coverImagePath) }
                if (cover != null) Image(cover.asImageBitmap(), contentDescription = "Folder cover", modifier = Modifier.size(width = 64.dp, height = 36.dp), contentScale = ContentScale.Crop)
                else Icon(Icons.Default.Folder, null, modifier = Modifier.size(30.dp), tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(folder.name + if (folder.isDraft) "  ·  DRAFT" else "", Modifier.fillMaxWidth(), fontWeight = FontWeight.SemiBold, maxLines = 2)
                    Text((if (folder.encrypted) "Protected folder" else "Folder") + " · $noteCount notes · $draftCount drafts" + if (subfolderCount > 0) " · $subfolderCount subfolders" else "", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (folder.expiresAt != null) ExpiryCountdown(folder.expiresAt, folder.expireAction, timeFormat, timeZoneId)
                }
                if (folder.pinnedToTop) Icon(Icons.Default.LocationOn, "Pinned to top", tint = MaterialTheme.colorScheme.primary)
                if (folder.encrypted) Icon(Icons.Default.Lock, "Encrypted", tint = MaterialTheme.colorScheme.secondary)
                if (selected && selectionCount > 1) Icon(Icons.Default.CheckCircle, "Selected", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(25.dp))
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TimestampChip("Created", folder.createdAt, timeFormat, timeZoneId, Modifier.weight(1f))
                TimestampChip("Updated", folder.updatedAt, timeFormat, timeZoneId, Modifier.weight(1f))
            }
            if (selected && selectionCount == 1) Surface(
                Modifier.fillMaxWidth().clickable { onActions() },
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.85f),
                border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f))
            ) {
                Row(Modifier.padding(vertical = 8.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.MoreVert, "Actions", modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onPrimaryContainer)
                    Spacer(Modifier.width(6.dp))
                    Text("Actions", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onPrimaryContainer)
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable private fun NoteCard(note: Note, page: Page, timeFormat: String, timeZoneId: String, number: Int, onNumberClick: () -> Unit, selected: Boolean, selectionCount: Int = 0, onLongPress: () -> Unit, onActions: () -> Unit = {}, onEdit: () -> Unit, onPin: () -> Unit, onShare: () -> Unit, onBackup: () -> Unit = onShare, onTimer: () -> Unit, onHide: () -> Unit, onArchive: () -> Unit, onMove: () -> Unit, onDelete: () -> Unit, onRestore: () -> Unit, onPurge: () -> Unit, iconMode: Boolean = false, horizontalMode: Boolean = false) {
    val context = androidx.compose.ui.platform.LocalContext.current
    if (horizontalMode) {
        Card(Modifier.fillMaxWidth().animateContentSize().combinedClickable(onClick = { if (page != Page.TRASH) onEdit() }, onLongClick = onLongPress), shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = if (selected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceVariant)) {
            Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                val preview = remember(note.imagePath) { com.unique.select.notes.attachments.AttachmentStorage.loadBitmap(note.imagePath) }
                if (preview != null) Image(preview.asImageBitmap(), "Post image", Modifier.size(104.dp).clip(RoundedCornerShape(14.dp)), contentScale = ContentScale.Crop)
                else Surface(Modifier.size(104.dp), shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.primaryContainer) { Box(contentAlignment = Alignment.Center) { Icon(Icons.Default.Description, null, modifier = Modifier.size(38.dp), tint = MaterialTheme.colorScheme.onPrimaryContainer) } }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) { NumberBadge(number, onNumberClick); if (note.pinnedToTop || note.pinned) Icon(Icons.Default.PushPin, "Pinned", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp)); if (note.expiresAt != null) Icon(Icons.Default.Timer, "Timed note", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp)) }
                    Text(note.title.ifBlank { "Untitled" } + if (note.isDraft) " · DRAFT" else "", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, maxLines = 2)
                    if (com.unique.select.notes.RichNoteContent.plainText(note.content).isNotBlank()) Text(com.unique.select.notes.RichNoteContent.plainText(note.content), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 3)
                    Text("Updated ${SimpleDateFormat(if (timeFormat == "24") "dd MMM · HH:mm:ss.SSS" else "dd MMM · hh:mm:ss.SSS a", Locale.getDefault()).apply { timeZone = java.util.TimeZone.getTimeZone(timeZoneId) }.format(Date(note.updatedAt))}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (note.expiresAt != null) Text("${note.expireAction?.lowercase(Locale.ROOT) ?: "Timer"} · ${SimpleDateFormat(if (timeFormat == "24") "dd MMM HH:mm:ss.SSS" else "dd MMM hh:mm:ss.SSS a", Locale.getDefault()).apply { timeZone = java.util.TimeZone.getTimeZone(timeZoneId) }.format(Date(note.expiresAt))}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                }
            }
        }
        if (selected && selectionCount == 1) Surface(
            Modifier.fillMaxWidth().clickable { onActions() },
            shape = RoundedCornerShape(10.dp),
            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.85f),
            border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f))
        ) {
            Row(Modifier.padding(vertical = 8.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.MoreVert, "Actions", modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onPrimaryContainer)
                Spacer(Modifier.width(6.dp))
                Text("Actions", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onPrimaryContainer)
            }
        }
        return
    }
    if (iconMode) {
        Card(Modifier.fillMaxWidth().heightIn(min = 112.dp).animateContentSize().combinedClickable(onClick = { if (page != Page.TRASH) onEdit() }, onLongClick = onLongPress), shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = if (selected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceVariant)) {
            Column(Modifier.fillMaxWidth().padding(10.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopEnd) {
                    val preview = remember(note.imagePath) { com.unique.select.notes.attachments.AttachmentStorage.loadBitmap(note.imagePath) }
                    if (preview != null) Image(preview.asImageBitmap(), "Note image", Modifier.fillMaxWidth().height(78.dp), contentScale = ContentScale.Crop)
                    else Surface(Modifier.fillMaxWidth().height(78.dp), shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.primaryContainer) {
                        Box(contentAlignment = Alignment.Center) { Icon(Icons.Default.Description, null, modifier = Modifier.size(38.dp), tint = MaterialTheme.colorScheme.onPrimaryContainer) }
                    }
                    NumberBadge(number, onNumberClick)
                    if (selected) Icon(Icons.Default.CheckCircle, "Selected", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.align(Alignment.BottomEnd).padding(5.dp))
                }
                Text(note.title.ifBlank { "Untitled" } + if (note.isDraft) " · DRAFT" else "", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, maxLines = 2)
                if (com.unique.select.notes.RichNoteContent.plainText(note.content).isNotBlank()) Text(com.unique.select.notes.RichNoteContent.plainText(note.content), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    if (note.pinnedToTop || note.pinned) Icon(Icons.Default.PushPin, "Pinned", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(17.dp))
                    if (note.isProtected || note.encrypted) Icon(Icons.Default.Lock, "Protected note", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(17.dp))
                    if (note.expiresAt != null) Icon(Icons.Default.Timer, "${note.expireAction ?: "Timer"} timer", tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(17.dp))
                }
                if (note.expiresAt != null) ExpiryCountdown(note.expiresAt, note.expireAction, timeFormat, timeZoneId)
            }
        }
        if (selected && selectionCount == 1) Surface(
            Modifier.fillMaxWidth().clickable { onActions() },
            shape = RoundedCornerShape(10.dp),
            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.85f),
            border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f))
        ) {
            Row(Modifier.padding(vertical = 8.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.MoreVert, "Actions", modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onPrimaryContainer)
                Spacer(Modifier.width(6.dp))
                Text("Actions", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onPrimaryContainer)
            }
        }
        return
    }
    Card((if (horizontalMode) Modifier.width(330.dp) else Modifier.fillMaxWidth()).animateContentSize().combinedClickable(onClick = { if (page != Page.TRASH) onEdit() }, onLongClick = onLongPress), shape = RoundedCornerShape(26.dp), colors = CardDefaults.cardColors(containerColor = if (selected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceVariant)) {
        Column(Modifier.padding(16.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                NumberBadge(number, onNumberClick)
                Spacer(Modifier.width(12.dp))
                Text(note.title.ifBlank { com.unique.select.notes.RichNoteContent.plainText(note.content).take(44) } + if (note.isDraft) "  ·  DRAFT" else "", Modifier.weight(1f), fontWeight = FontWeight.SemiBold, maxLines = 2)
                if (note.pinnedToTop) Icon(Icons.Default.LocationOn, "Pinned to top", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(19.dp))
                if (note.pinned) Icon(Icons.Default.NotificationsActive, "Pinned in notification bar", tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(19.dp))
                if (note.isProtected) Icon(Icons.Default.Lock, "Protected note", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                if (selected && selectionCount > 1) Icon(Icons.Default.CheckCircle, "Selected", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(25.dp))
            }
            remember(note.imagePath) { com.unique.select.notes.attachments.AttachmentStorage.loadBitmap(note.imagePath) }?.let { bitmap ->
                Image(bitmap.asImageBitmap(), contentDescription = "Note attachment", modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f), contentScale = ContentScale.Crop)
            }
            if (!note.fileAttachmentName.isNullOrBlank()) {
                Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(10.dp), color = MaterialTheme.colorScheme.surface.copy(alpha = 0.42f)) {
                    Row(Modifier.fillMaxWidth().clickable { openNoteAttachment(context, note.fileAttachmentPath, note.fileAttachmentName, note.fileAttachmentMimeType) }.padding(9.dp), verticalAlignment = Alignment.CenterVertically) { Icon(Icons.Default.InsertDriveFile, null, tint = MaterialTheme.colorScheme.primary); Spacer(Modifier.width(8.dp)); Text(note.fileAttachmentName!!, Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, maxLines = 1); Icon(Icons.Default.OpenInNew, null, tint = MaterialTheme.colorScheme.primary) }
                }
            }
            if (note.title.isNotBlank() && com.unique.select.notes.RichNoteContent.plainText(note.content).isNotBlank()) {
                Spacer(Modifier.height(8.dp))
                Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surface.copy(alpha = 0.42f)) {
                    Text(com.unique.select.notes.RichNoteContent.plainText(note.content), Modifier.padding(10.dp), style = MaterialTheme.typography.bodyMedium, maxLines = 4)
                }
            }
            if (note.expiresAt != null) ExpiryCountdown(note.expiresAt, note.expireAction, timeFormat, timeZoneId)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TimestampChip("Created", note.createdAt, timeFormat, timeZoneId, Modifier.weight(1f))
                TimestampChip("Updated", note.updatedAt, timeFormat, timeZoneId, Modifier.weight(1f))
            }
            if (selected && selectionCount == 1) Surface(
                Modifier.fillMaxWidth().clickable { onActions() },
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.85f),
                border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f))
            ) {
                Row(Modifier.padding(vertical = 8.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.MoreVert, "Actions", modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onPrimaryContainer)
                    Spacer(Modifier.width(6.dp))
                    Text("Actions", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onPrimaryContainer)
                }
            }
        }
    }
}

@Composable
private fun FastScrollRails(
    onNumber: (Char) -> Unit,
    onLetter: (Char) -> Unit,
    modifier: Modifier = Modifier
) {
    val numbers = remember { ('0'..'9').toList() }
    val letters = remember { ('A'..'Z').toList() }
    var activeNumber by remember { mutableStateOf<Char?>(null) }
    var activeLetter by remember { mutableStateOf<Char?>(null) }
    var numberTouchY by remember { mutableStateOf(0f) }
    var letterTouchY by remember { mutableStateOf(0f) }

    Box(modifier.fillMaxSize()) {
        // Left Rail: 0 to 9 in distinct bordered block
        Box(
            Modifier
                .align(Alignment.CenterStart)
                .padding(start = 3.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.96f),
                tonalElevation = 6.dp,
                shadowElevation = 3.dp,
                border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
            ) {
                Column(
                    modifier = Modifier
                        .width(22.dp)
                        .padding(vertical = 3.dp)
                        .pointerInput(numbers) {
                            detectVerticalDragGestures(
                                onDragStart = { offset ->
                                    val idx = ((offset.y / size.height) * numbers.size).toInt().coerceIn(0, numbers.lastIndex)
                                    val ch = numbers[idx]
                                    activeNumber = ch
                                    numberTouchY = offset.y
                                    onNumber(ch)
                                },
                                onDragEnd = { activeNumber = null },
                                onDragCancel = { activeNumber = null },
                                onVerticalDrag = { change, _ ->
                                    change.consume()
                                    val idx = ((change.position.y / size.height) * numbers.size).toInt().coerceIn(0, numbers.lastIndex)
                                    val ch = numbers[idx]
                                    if (activeNumber != ch) {
                                        activeNumber = ch
                                        onNumber(ch)
                                    }
                                    numberTouchY = change.position.y
                                }
                            )
                        },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(1.dp)
                ) {
                    numbers.forEach { digit ->
                        Box(
                            modifier = Modifier
                                .size(18.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .clickable { onNumber(digit); activeNumber = digit }
                                .background(if (activeNumber == digit) MaterialTheme.colorScheme.primaryContainer else Color.Transparent),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = digit.toString(),
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 10.sp,
                                    fontWeight = if (activeNumber == digit) FontWeight.Black else FontWeight.Bold
                                ),
                                color = if (activeNumber == digit) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            activeNumber?.let { num ->
                Surface(
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .offset(x = 30.dp, y = ((numberTouchY - 22.dp.value).dp))
                        .size(44.dp),
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primary,
                    shadowElevation = 8.dp
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = num.toString(),
                            color = MaterialTheme.colorScheme.onPrimary,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        // Right Rail: A to Z in distinct bordered block
        Box(
            Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 3.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.96f),
                tonalElevation = 6.dp,
                shadowElevation = 3.dp,
                border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
            ) {
                Column(
                    modifier = Modifier
                        .width(22.dp)
                        .padding(vertical = 2.dp)
                        .pointerInput(letters) {
                            detectVerticalDragGestures(
                                onDragStart = { offset ->
                                    val idx = ((offset.y / size.height) * letters.size).toInt().coerceIn(0, letters.lastIndex)
                                    val ch = letters[idx]
                                    activeLetter = ch
                                    letterTouchY = offset.y
                                    onLetter(ch)
                                },
                                onDragEnd = { activeLetter = null },
                                onDragCancel = { activeLetter = null },
                                onVerticalDrag = { change, _ ->
                                    change.consume()
                                    val idx = ((change.position.y / size.height) * letters.size).toInt().coerceIn(0, letters.lastIndex)
                                    val ch = letters[idx]
                                    if (activeLetter != ch) {
                                        activeLetter = ch
                                        onLetter(ch)
                                    }
                                    letterTouchY = change.position.y
                                }
                            )
                        },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(0.5.dp)
                ) {
                    letters.forEach { letter ->
                        Box(
                            modifier = Modifier
                                .size(width = 18.dp, height = 11.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .clickable { onLetter(letter); activeLetter = letter }
                                .background(if (activeLetter == letter) MaterialTheme.colorScheme.primaryContainer else Color.Transparent),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = letter.toString(),
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 8.sp,
                                    lineHeight = 9.sp,
                                    fontWeight = if (activeLetter == letter) FontWeight.Black else FontWeight.Bold
                                ),
                                color = if (activeLetter == letter) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            activeLetter?.let { ltr ->
                Surface(
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .offset(x = (-30).dp, y = ((letterTouchY - 22.dp.value).dp))
                        .size(44.dp),
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primary,
                    shadowElevation = 8.dp
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = ltr.toString(),
                            color = MaterialTheme.colorScheme.onPrimary,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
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
    val datePattern = "dd MMM yyyy"
    val timePattern = if (timeFormat == "24") "HH:mm:ss.SSS" else "hh:mm:ss.SSS a"
    val dateFormatter = remember(timeZoneId) { SimpleDateFormat(datePattern, Locale.getDefault()).apply { timeZone = java.util.TimeZone.getTimeZone(timeZoneId) } }
    val timeFormatter = remember(timeFormat, timeZoneId) { SimpleDateFormat(timePattern, Locale.getDefault()).apply { timeZone = java.util.TimeZone.getTimeZone(timeZoneId) } }
    val d = remember(epochMillis) { Date(epochMillis) }
    Surface(modifier, shape = RoundedCornerShape(10.dp), color = MaterialTheme.colorScheme.surface.copy(alpha = 0.72f), border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))) {
        Column(Modifier.padding(horizontal = 9.dp, vertical = 6.dp)) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
            Text(dateFormatter.format(d), style = MaterialTheme.typography.labelSmall, maxLines = 1)
            Text(timeFormatter.format(d), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Medium, maxLines = 1)
        }
    }
}

@Composable
private fun ExpiryCountdown(expiresAt: Long, action: String?, timeFormat: String, timeZoneId: String) {
    var now by remember(expiresAt) { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(expiresAt) {
        while (now < expiresAt) { kotlinx.coroutines.delay(1_000); now = System.currentTimeMillis() }
    }
    val remaining = (expiresAt - now).coerceAtLeast(0L)
    val seconds = remaining / 1_000
    val countdown = when {
        remaining <= 0L -> "Expired · processing"
        seconds < 86_400 -> {
            val hours = seconds / 3_600
            val minutes = (seconds % 3_600) / 60
            val secs = seconds % 60
            if (hours > 0) "%02d:%02d:%02d".format(hours, minutes, secs)
            else "%02d:%02d".format(minutes, secs)
        }
        else -> {
            val days = seconds / 86_400
            val hours = (seconds % 86_400) / 3_600
            val minutes = (seconds % 3_600) / 60
            val secs = seconds % 60
            "%dd %02d:%02d:%02d".format(days, hours, minutes, secs)
        }
    }
    val stamp = remember(expiresAt, timeFormat, timeZoneId) {
        SimpleDateFormat(if (timeFormat == "24") "dd MMM yyyy · HH:mm" else "dd MMM yyyy · hh:mm a", Locale.getDefault()).apply { timeZone = java.util.TimeZone.getTimeZone(timeZoneId) }.format(Date(expiresAt))
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Icon(Icons.Default.Timer, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(15.dp))
        Text("${action?.lowercase(Locale.ROOT)?.replaceFirstChar { it.uppercase() } ?: "Timer"} · $countdown · $stamp", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary, maxLines = 2)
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
            else android.widget.Toast.makeText(context, "Choose a future date and time.", android.widget.Toast.LENGTH_LONG).show()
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
    return allFolders.any { it.id in ids && it.encrypted } || allNotes.any { it.folderId != null && it.folderId in ids && (it.isProtected || it.encrypted) }
}

private fun openNoteAttachment(context: Context, path: String?, name: String?, mimeType: String?) {
    runCatching {
        val safeName = (name ?: "attachment").replace(Regex("[^A-Za-z0-9._-]"), "_").take(100).ifBlank { "attachment" }
        val directory = java.io.File(context.cacheDir, "opened-attachments").apply { mkdirs() }
        val file = java.io.File(directory, "${System.currentTimeMillis()}-$safeName")
        com.unique.select.notes.attachments.AttachmentStorage.copyPlainTo(path, file)
        val uri = androidx.core.content.FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val resolvedMime = when {
            safeName.endsWith(".apk", ignoreCase = true) -> "application/vnd.android.package-archive"
            safeName.endsWith(".zip", ignoreCase = true) -> "application/zip"
            safeName.endsWith(".pdf", ignoreCase = true) -> "application/pdf"
            mimeType?.isNotBlank() == true -> mimeType
            else -> "application/octet-stream"
        }
        val view = android.content.Intent(android.content.Intent.ACTION_VIEW).apply {
            setDataAndType(uri, resolvedMime)
            addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(android.content.Intent.createChooser(view, "Open attachment").apply {
            addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
        })
    }.onFailure { android.util.Log.e("UniqueSelectNotes", "Could not open note attachment", it) }
}

private fun shareFolderAttachments(context: Context, attachments: List<FolderAttachment>) {
    runCatching {
        require(attachments.isNotEmpty()) { "No files are selected." }
        val uris = ArrayList<android.net.Uri>()
        attachments.forEachIndexed { index, attachment ->
            val safeName = attachment.name.replace(Regex("[^A-Za-z0-9._-]"), "_").take(100).ifBlank { "attachment-$index" }
            val directory = File(context.cacheDir, "shared-attachments").apply { mkdirs() }
            val output = File(directory, "${System.currentTimeMillis()}-$safeName")
            com.unique.select.notes.attachments.AttachmentStorage.copyPlainTo(attachment.path, output)
            uris += FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", output)
        }
        val clip = android.content.ClipData.newUri(context.contentResolver, attachments.first().name, uris.first())
        uris.drop(1).forEach { clip.addItem(android.content.ClipData.Item(it)) }
        val send = android.content.Intent(android.content.Intent.ACTION_SEND_MULTIPLE).apply {
            type = "*/*"
            putParcelableArrayListExtra(android.content.Intent.EXTRA_STREAM, uris)
            clipData = clip
            addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(android.content.Intent.createChooser(send, "Share selected files"))
    }.onFailure { android.util.Log.e("UniqueSelectNotes", "Could not share selected folder files", it) }
}

private fun launchExportActivity(
    context: Context,
    noteId: Long? = null,
    folderId: Long? = null,
    noteIds: Set<Long>? = null,
    folderIds: Set<Long>? = null,
    protectedDefault: Boolean = false,
    shareMode: Boolean = true,
    preferredFormat: String? = null
) {
    val intent = android.content.Intent(context, BackupActivity::class.java)
        .putExtra("share_mode", shareMode)
        .putExtra("protected_default", protectedDefault)
    preferredFormat?.let { intent.putExtra("export_format", it) }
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
                .append(indent).append("  ").append(com.unique.select.notes.RichNoteContent.plainText(note.content)).append("\n\n")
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

data class SelectionActionItem(
    val label: String,
    val icon: ImageVector,
    val icon2: ImageVector? = null,
    val isDestructive: Boolean = false,
    val isWide: Boolean = false,
    val onClick: () -> Unit
)

@Composable
private fun SelectionBlockTile(item: SelectionActionItem, modifier: Modifier = Modifier) {
    val tint = if (item.isDestructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
    Surface(
        modifier = modifier.heightIn(min = 46.dp).clickable(onClick = item.onClick),
        shape = RoundedCornerShape(10.dp),
        color = if (item.isDestructive) MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.22f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
        border = androidx.compose.foundation.BorderStroke(1.dp, if (item.isDestructive) MaterialTheme.colorScheme.error.copy(alpha = 0.45f) else MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Start
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(item.icon, contentDescription = null, tint = tint, modifier = Modifier.size(19.dp))
                if (item.icon2 != null) {
                    Spacer(Modifier.width(3.dp))
                    Icon(item.icon2, contentDescription = null, tint = tint, modifier = Modifier.size(19.dp))
                }
            }
            Spacer(Modifier.width(10.dp))
            Text(
                text = item.label,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = if (item.isDestructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}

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
    timeFormat: String,
    timeZoneId: String,
    isDark: Boolean = false,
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
    val prefs = context.getSharedPreferences("unique_select_settings", Context.MODE_PRIVATE)
    var currentNote by remember(note?.id) { mutableStateOf(note) }
    var title by remember(note?.id) { mutableStateOf(note?.title ?: "") }
    var imagePath by remember(note?.id) { mutableStateOf(note?.imagePath) }
    var fileAttachmentPath by remember(note?.id) { mutableStateOf(note?.fileAttachmentPath) }
    var fileAttachmentName by remember(note?.id) { mutableStateOf(note?.fileAttachmentName) }
    var fileAttachmentMimeType by remember(note?.id) { mutableStateOf(note?.fileAttachmentMimeType) }
    var imageAttachmentStatus by remember(note?.id) { mutableStateOf("") }
    var bodyHtml by remember(note?.id) { mutableStateOf(com.unique.select.notes.RichNoteContent.toEditorHtml(note?.content ?: "")) }
    val content = bodyHtml
    val contentText = com.unique.select.notes.RichNoteContent.plainText(bodyHtml)
    var plainMode by rememberSaveable(note?.id) { mutableStateOf(prefs.getBoolean("notepad_plain_mode", true)) }
    var plainTextContent by remember(note?.id) { mutableStateOf(com.unique.select.notes.RichNoteContent.plainText(note?.content ?: "")) }
    var showNotepadLockSetupDialog by remember { mutableStateOf(false) }
    var notepadLockSetupMethod by remember { mutableStateOf("PIN") }
    var notepadLockSetupInput by remember { mutableStateOf("") }
    var notepadLockSetupConfirm by remember { mutableStateOf("") }
    var notepadLockSetupError by remember { mutableStateOf("") }
    var editorWebView by remember(note?.id) { mutableStateOf<android.webkit.WebView?>(null) }
    var showLinkDialog by remember { mutableStateOf(false) }
    var linkInput by remember { mutableStateOf("https://") }
    fun editorCommand(command: String, value: String? = null) {
        val encoded = value?.let { org.json.JSONObject.quote(it) } ?: "null"
        editorWebView?.evaluateJavascript("document.execCommand(${org.json.JSONObject.quote(command)},false,$encoded);USN.onChanged(document.getElementById('editor').innerHTML);", null)
    }
    fun captureEditorHtml(onCaptured: (String) -> Unit) {
        val web = editorWebView
        if (web == null) { onCaptured(bodyHtml); return }
        web.evaluateJavascript("document.getElementById('editor').innerHTML") { result ->
            val captured = runCatching { org.json.JSONObject("{\"html\":$result}").getString("html") }.getOrDefault(bodyHtml)
            val safe = com.unique.select.notes.RichNoteContent.sanitize(captured)
            bodyHtml = safe
            onCaptured(safe)
        }
    }
    var isProtected by remember(note?.id) { mutableStateOf(note?.isProtected ?: false) }
    var protectionMethod by remember(note?.id) { mutableStateOf(note?.protectionMethod ?: "PASSWORD") }
    var protectionHash by remember(note?.id) { mutableStateOf(note?.protectionHash) }
    var protectionSalt by remember(note?.id) { mutableStateOf(note?.protectionSalt) }
    var biometricWrappedKey by remember(note?.id) { mutableStateOf(note?.biometricWrappedKey) }
    var biometricKeyAlias by remember(note?.id) { mutableStateOf(note?.biometricKeyAlias) }
    var protectionCredential by remember(note?.id) { mutableStateOf("") }
    var protectDialog by remember { mutableStateOf(false) }
    var biometricStatus by remember { mutableStateOf("") }
    var editorLocked by rememberSaveable(note?.id) { mutableStateOf(false) }
    var showEditorUnlock by rememberSaveable(note?.id) { mutableStateOf(false) }
    var editorUnlockValue by remember { mutableStateOf("") }
    var editorLockMessage by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    var autosaveJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    LaunchedEffect(note?.expiresAt, note?.expireAction) {
        if (note?.expiresAt != null) currentNote = currentNote?.copy(expiresAt = note.expiresAt, expireAction = note.expireAction)
    }
    fun persistDraftNow(html: String = bodyHtml) {
        autosaveJob?.cancel()
        autosaveJob = null
        val base = currentNote ?: Note(content = "")
        onDraftChange(base.copy(title = title, content = html, imagePath = imagePath, fileAttachmentPath = fileAttachmentPath, fileAttachmentName = fileAttachmentName, fileAttachmentMimeType = fileAttachmentMimeType, isProtected = isProtected, protectionMethod = protectionMethod, protectionHash = protectionHash, protectionSalt = protectionSalt, biometricWrappedKey = biometricWrappedKey, biometricKeyAlias = biometricKeyAlias, isDraft = true), protectionCredential.takeIf { isProtected && it.isNotBlank() }) { id ->
            currentNote = base.copy(id = id, title = title, content = html, imagePath = imagePath, fileAttachmentPath = fileAttachmentPath, fileAttachmentName = fileAttachmentName, fileAttachmentMimeType = fileAttachmentMimeType, isProtected = isProtected, protectionMethod = protectionMethod, protectionHash = protectionHash, protectionSalt = protectionSalt, biometricWrappedKey = biometricWrappedKey, biometricKeyAlias = biometricKeyAlias, isDraft = true)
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
    fun insertImageInEditor(path: String) {
        scope.launch(Dispatchers.IO) {
            runCatching {
                val source = com.unique.select.notes.attachments.AttachmentStorage.loadBitmap(path) ?: error("Could not read the attached image.")
                val maxEdge = 1280
                val scale = minOf(1f, maxEdge.toFloat() / maxOf(source.width, source.height))
                val bitmap = if (scale < 1f) android.graphics.Bitmap.createScaledBitmap(source, (source.width * scale).toInt().coerceAtLeast(1), (source.height * scale).toInt().coerceAtLeast(1), true) else source
                val bytes = java.io.ByteArrayOutputStream()
                bitmap.compress(android.graphics.Bitmap.CompressFormat.JPEG, 78, bytes)
                bitmap.recycle()
                android.util.Base64.encodeToString(bytes.toByteArray(), android.util.Base64.NO_WRAP)
            }.onSuccess { encoded ->
                kotlinx.coroutines.withContext(Dispatchers.Main) {
                    val html = "<p><img src=\"data:image/jpeg;base64,$encoded\" alt=\"Photo\" /></p>"
                    editorWebView?.evaluateJavascript("document.execCommand('insertHTML',false,${org.json.JSONObject.quote(html)});USN.onChanged(document.getElementById('editor').innerHTML);", null)
                }
            }.onFailure { android.util.Log.e("UniqueSelectNotes", "Inline image insertion failed", it) }
        }
    }
    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) scope.launch(Dispatchers.IO) {
            runCatching {
                runCatching { context.contentResolver.takePersistableUriPermission(uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION) }
                com.unique.select.notes.attachments.AttachmentStorage.saveNormalizedImage(context, uri, "note-image").also { com.unique.select.notes.attachments.ImportedFileHistory.record(context, it, "Note image", "image/*") }
            }.onSuccess { path -> kotlinx.coroutines.withContext(Dispatchers.Main) { imagePath?.takeIf { it != path }?.let { java.io.File(it).delete() }; imagePath = path; imageAttachmentStatus = "Image attached and inserted."; insertImageInEditor(path); queueDraftSave() } }
                .onFailure { error -> kotlinx.coroutines.withContext(Dispatchers.Main) { imageAttachmentStatus = "Image attachment failed: ${error.message ?: "Unsupported image"}" }; android.util.Log.e("UniqueSelectNotes", "Note image attachment failed", error) }
        }
    }
    val imageDocumentPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch(Dispatchers.IO) {
            runCatching {
                runCatching { context.contentResolver.takePersistableUriPermission(uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION) }
                com.unique.select.notes.attachments.AttachmentStorage.saveNormalizedImage(context, uri, "note-image").also { com.unique.select.notes.attachments.ImportedFileHistory.record(context, it, "Note image", "image/*") }
            }.onSuccess { path -> kotlinx.coroutines.withContext(Dispatchers.Main) {
                imagePath?.takeIf { it != path }?.let { java.io.File(it).delete() }
                imagePath = path
                imageAttachmentStatus = "Image attached and inserted."
                insertImageInEditor(path)
                queueDraftSave()
            } }.onFailure { error -> kotlinx.coroutines.withContext(Dispatchers.Main) {
                imageAttachmentStatus = "Image attachment failed: ${error.message ?: "Unsupported image"}"
            } }
        }
    }
    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch(Dispatchers.IO) {
            runCatching { com.unique.select.notes.attachments.AttachmentStorage.saveFile(context, uri, "note-file") }
                .onSuccess { file -> com.unique.select.notes.attachments.ImportedFileHistory.record(context, file.path, file.name, file.mimeType); kotlinx.coroutines.withContext(Dispatchers.Main) { fileAttachmentPath?.takeIf { it != file.path }?.let { java.io.File(it).delete() }; fileAttachmentPath = file.path; fileAttachmentName = file.name; fileAttachmentMimeType = file.mimeType; queueDraftSave() } }
                .onFailure { error -> android.util.Log.e("UniqueSelectNotes", "Note file attachment failed", error) }
        }
    }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) {
                persistDraftNow()
                if (editorLocked) { editorUnlockValue = ""; showEditorUnlock = true }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    DisposableEffect(editorLocked) {
        val window = (context as? android.app.Activity)?.window
        if (editorLocked) window?.addFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE)
        else window?.clearFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE)
        onDispose { if (!editorLocked) window?.clearFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE) }
    }
    BackHandler { if (editorLocked) showEditorUnlock = true else captureEditorHtml { persistDraftNow(it); onDismiss() } }
    UniqueNotesTheme(dark = isDark) {
    androidx.compose.ui.window.Dialog(
        onDismissRequest = { if (editorLocked) showEditorUnlock = true else captureEditorHtml { persistDraftNow(it); onDismiss() } },
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = true)
    ) {
        val activityWindow = (context as? android.app.Activity)?.window
        DisposableEffect(Unit) {
            activityWindow?.setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
            onDispose {}
        }
        UniqueNotesTheme(dark = isDark) {
        val editorBg = if (isDark) Color(0xFF151219) else Color.White
        val editorFg = if (isDark) Color(0xFFE7E0E8) else Color(0xFF263238)
        Surface(
            modifier = Modifier.fillMaxSize(),
            shape = RoundedCornerShape(0.dp),
            color = editorBg,
            contentColor = editorFg,
            tonalElevation = 0.dp
        ) {
            Column(Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                var showEditorOptions by remember { mutableStateOf(false) }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    IconButton(onClick = { if (editorLocked) showEditorUnlock = true else captureEditorHtml { persistDraftNow(it); onDismiss() } }) { Icon(Icons.Default.Close, "Close note", tint = editorFg) }
                    Text(
                        if (currentNote == null || currentNote?.id == 0L) "New Note" else if (currentNote?.isDraft == true) "Draft Note" else "Edit Note",
                        Modifier.weight(1f),
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                        color = editorFg
                    )
                    IconButton(
                        onClick = {
                            plainMode = !plainMode
                            prefs.edit().putBoolean("notepad_plain_mode", plainMode).apply()
                            if (plainMode) {
                                captureEditorHtml { html ->
                                    plainTextContent = com.unique.select.notes.RichNoteContent.plainText(html)
                                    bodyHtml = com.unique.select.notes.RichNoteContent.toEditorHtml(plainTextContent)
                                    queueDraftSave()
                                }
                            } else {
                                bodyHtml = com.unique.select.notes.RichNoteContent.toEditorHtml(plainTextContent)
                                queueDraftSave()
                            }
                        }
                    ) {
                        Icon(
                            if (plainMode) Icons.Default.TextFields else Icons.Default.FormatPaint,
                            contentDescription = if (plainMode) "Plain mode ON" else "Rich mode ON",
                            tint = if (plainMode) MaterialTheme.colorScheme.primary else editorFg.copy(alpha = 0.6f)
                        )
                    }
                    IconButton(onClick = {
                        if (editorLocked) showEditorUnlock = true else {
                            val notepadLockCred = prefs.getString("notepad_lock_credential", null)
                            if (notepadLockCred == null) {
                                notepadLockSetupInput = ""
                                notepadLockSetupConfirm = ""
                                notepadLockSetupError = ""
                                showNotepadLockSetupDialog = true
                            } else {
                                editorLocked = true
                                showEditorUnlock = true
                            }
                        }
                    }) { Icon(if (editorLocked) Icons.Default.Lock else Icons.Default.LockOpen, if (editorLocked) "Editor locked" else "Lock editor", tint = editorFg) }
                    IconButton(
                        enabled = !editorLocked && (title.isNotBlank() || contentText.isNotBlank() || plainTextContent.isNotBlank()),
                        onClick = {
                            if (plainMode) {
                                autosaveJob?.cancel()
                                val base = currentNote ?: Note(content = "")
                                onSave(base.copy(title = title, content = com.unique.select.notes.RichNoteContent.toEditorHtml(plainTextContent), imagePath = imagePath, fileAttachmentPath = fileAttachmentPath, fileAttachmentName = fileAttachmentName, fileAttachmentMimeType = fileAttachmentMimeType, isDraft = false), protectionCredential.takeIf { isProtected && it.isNotBlank() })
                            } else {
                                captureEditorHtml { html ->
                                    autosaveJob?.cancel()
                                    val base = currentNote ?: Note(content = "")
                                    onSave(base.copy(title = title, content = html, imagePath = imagePath, fileAttachmentPath = fileAttachmentPath, fileAttachmentName = fileAttachmentName, fileAttachmentMimeType = fileAttachmentMimeType, isDraft = false), protectionCredential.takeIf { isProtected && it.isNotBlank() })
                                }
                            }
                        }
                    ) { Icon(Icons.Default.Check, "Save note", tint = MaterialTheme.colorScheme.primary) }
                }
                currentNote?.expiresAt?.let { expiry ->
                    val timerStamp = remember(expiry, timeFormat, timeZoneId) { SimpleDateFormat(if (timeFormat == "24") "EEEE, dd MMM yyyy · HH:mm" else "EEEE, dd MMM yyyy · hh:mm a", Locale.getDefault()).apply { timeZone = java.util.TimeZone.getTimeZone(timeZoneId) }.format(Date(expiry)) }
                    Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)) {
                        Row(Modifier.padding(horizontal = 10.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Timer, null, tint = MaterialTheme.colorScheme.primary); Spacer(Modifier.width(8.dp))
                            Column { Text("${currentNote?.expireAction?.lowercase(Locale.ROOT)} · $timerStamp", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onPrimaryContainer); ExpiryCountdown(expiry, currentNote?.expireAction, timeFormat, timeZoneId) }
                        }
                    }
                }
                androidx.compose.material3.TextField(
                    title,
                    { title = it; queueDraftSave() },
                    Modifier.fillMaxWidth(),
                    placeholder = { Text("Title", color = if (isDark) Color(0xFF938D99) else Color.Gray) },
                    singleLine = true,
                    colors = androidx.compose.material3.TextFieldDefaults.colors(
                        focusedTextColor = editorFg,
                        unfocusedTextColor = editorFg,
                        focusedPlaceholderColor = if (isDark) Color(0xFF938D99) else Color.Gray,
                        unfocusedPlaceholderColor = if (isDark) Color(0xFF938D99) else Color.Gray,
                        focusedContainerColor = editorBg,
                        unfocusedContainerColor = editorBg,
                        focusedIndicatorColor = MaterialTheme.colorScheme.primary,
                        unfocusedIndicatorColor = if (isDark) Color(0xFF49454F) else Color.LightGray
                    )
                )

                // Inline Attachment Tray (Always visible directly below Title / Timer!)
                if (imagePath != null || fileAttachmentName != null) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))
                    ) {
                        Column(Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            if (imagePath != null) {
                                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                        Icon(Icons.Default.Image, "Image", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                                        Spacer(Modifier.width(8.dp))
                                        Text("Photo attached", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                    }
                                    IconButton(onClick = { imagePath?.let { java.io.File(it).delete() }; imagePath = null; queueDraftSave() }, modifier = Modifier.size(28.dp)) {
                                        Icon(Icons.Default.Close, "Remove photo", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
                                    }
                                }
                                remember(imagePath) { com.unique.select.notes.attachments.AttachmentStorage.loadBitmap(imagePath) }?.let { bitmap ->
                                    Image(bitmap.asImageBitmap(), contentDescription = "Attached photo", modifier = Modifier.fillMaxWidth().heightIn(min = 140.dp, max = 240.dp).clip(RoundedCornerShape(10.dp)), contentScale = ContentScale.FillWidth)
                                }
                            }
                            if (fileAttachmentName != null) {
                                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                    val isApk = fileAttachmentName?.endsWith(".apk", ignoreCase = true) == true
                                    val isZip = fileAttachmentName?.endsWith(".zip", ignoreCase = true) == true
                                    Icon(if (isApk) Icons.Default.Android else if (isZip) Icons.Default.FolderZip else Icons.Default.InsertDriveFile, "File", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Column(Modifier.weight(1f).clickable { openNoteAttachment(context, fileAttachmentPath, fileAttachmentName, fileAttachmentMimeType) }) {
                                        Text(fileAttachmentName ?: "File", fontWeight = FontWeight.SemiBold, maxLines = 1, style = MaterialTheme.typography.bodyMedium)
                                        Text(if (isApk) "Android APK package" else (fileAttachmentMimeType ?: "Attached file"), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    IconButton(onClick = { fileAttachmentPath?.let { java.io.File(it).delete() }; fileAttachmentPath = null; fileAttachmentName = null; fileAttachmentMimeType = null; queueDraftSave() }, modifier = Modifier.size(28.dp)) {
                                        Icon(Icons.Default.Close, "Remove attachment", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
                                    }
                                }
                            }
                        }
                    }
                }

                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("Note", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = editorFg)
                    Text("Autosaved while writing", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }

                // Editor Body (Plain mode vs Rich mode)
                Surface(Modifier.fillMaxWidth().weight(1f).imePadding(), color = editorBg) {
                    if (plainMode) {
                        androidx.compose.material3.TextField(
                            value = plainTextContent,
                            onValueChange = {
                                plainTextContent = it
                                bodyHtml = com.unique.select.notes.RichNoteContent.toEditorHtml(it)
                                queueDraftSave()
                            },
                            placeholder = { Text("Start typing note…", color = if (isDark) Color(0xFF938D99) else Color.Gray) },
                            modifier = Modifier.fillMaxSize(),
                            colors = androidx.compose.material3.TextFieldDefaults.colors(
                                focusedTextColor = editorFg,
                                unfocusedTextColor = editorFg,
                                focusedPlaceholderColor = if (isDark) Color(0xFF938D99) else Color.Gray,
                                unfocusedPlaceholderColor = if (isDark) Color(0xFF938D99) else Color.Gray,
                                focusedContainerColor = editorBg,
                                unfocusedContainerColor = editorBg,
                                focusedIndicatorColor = Color.Transparent,
                                unfocusedIndicatorColor = Color.Transparent
                            )
                        )
                    } else {
                        RichNoteEditorView(
                            initialHtml = bodyHtml,
                            onHtmlChanged = { html ->
                                bodyHtml = html
                                plainTextContent = com.unique.select.notes.RichNoteContent.plainText(html)
                                queueDraftSave()
                            },
                            onWebViewReady = { editorWebView = it },
                            isDark = isDark,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }

                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = { showEditorOptions = !showEditorOptions }) { Text(if (showEditorOptions) "Hide options" else "More options") }
                    Spacer(Modifier.weight(1f))
                    Text("Autosaved", color = Color.Gray, style = MaterialTheme.typography.labelSmall)
                }
                if (showEditorOptions) Column(Modifier.fillMaxWidth().heightIn(max = 260.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.Start) {
                    OutlinedButton(onClick = { imageAttachmentStatus = ""; imagePicker.launch(androidx.activity.result.PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }) {
                        Icon(Icons.Default.Image, null); Spacer(Modifier.width(8.dp)); Text(if (imagePath == null) "Attach image" else "Change image")
                    }
                    OutlinedButton(onClick = { imageDocumentPicker.launch(arrayOf("image/*")) }) {
                        Icon(Icons.Default.FolderOpen, null); Spacer(Modifier.width(6.dp)); Text("Browse image")
                    }
                    OutlinedButton(onClick = { filePicker.launch(arrayOf("*/*", "application/vnd.android.package-archive", "application/octet-stream", "application/zip", "application/x-zip-compressed", "application/pdf")) }) {
                        Icon(Icons.Default.AttachFile, null); Spacer(Modifier.width(6.dp)); Text("Attach file")
                    }
                }
                if (imageAttachmentStatus.isNotBlank()) Text(imageAttachmentStatus, style = MaterialTheme.typography.labelSmall, color = if (imageAttachmentStatus.startsWith("Image attachment failed")) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary)

                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        EditorActionTile("Cancel", Icons.Default.Close, Modifier.weight(1f)) { captureEditorHtml { persistDraftNow(it); onDismiss() } }
                        EditorActionTile("Pin", Icons.Default.PushPin, Modifier.weight(1f), enabled = currentNote?.id?.let { it > 0L } == true) { currentNote?.let(onPin) }
                        EditorActionTile("Hide", Icons.Default.VisibilityOff, Modifier.weight(1f), enabled = currentNote?.id?.let { it > 0L } == true) { currentNote?.let(onHide) }
                        EditorActionTile("Backup", Icons.Default.Backup, Modifier.weight(1f), enabled = currentNote?.id?.let { it > 0L } == true) { currentNote?.let(onBackup) }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        EditorActionTile(if (isProtected) "Protected" else "Protect", if (isProtected) Icons.Default.Lock else Icons.Default.LockOpen, Modifier.weight(1f), enabled = currentNote?.encrypted != true) { protectDialog = true }
                        EditorActionTile("Share", Icons.Default.Share, Modifier.weight(1f), enabled = currentNote?.id?.let { it > 0L } == true) { currentNote?.let(onShare) }
                        EditorActionTile("Timer", Icons.Default.Timer, Modifier.weight(1f), enabled = title.isNotBlank() || contentText.isNotBlank()) {
                            captureEditorHtml { html ->
                                val base = currentNote ?: Note(content = "")
                                val draft = base.copy(title = title, content = html, imagePath = imagePath, fileAttachmentPath = fileAttachmentPath, fileAttachmentName = fileAttachmentName, fileAttachmentMimeType = fileAttachmentMimeType, isProtected = isProtected, protectionMethod = protectionMethod, protectionHash = protectionHash, protectionSalt = protectionSalt, biometricWrappedKey = biometricWrappedKey, biometricKeyAlias = biometricKeyAlias, isDraft = true)
                                onDraftChange(draft, protectionCredential.takeIf { isProtected && it.isNotBlank() }) { id -> val savedDraft = draft.copy(id = id); currentNote = savedDraft; onTimer(savedDraft) }
                            }
                        }
                        EditorActionTile("Save", Icons.Default.Save, Modifier.weight(1f), enabled = title.isNotBlank() || contentText.isNotBlank()) {
                            captureEditorHtml { html ->
                                autosaveJob?.cancel()
                                onSave((currentNote ?: Note(content = "")).copy(title = title.trim(), content = html, imagePath = imagePath, fileAttachmentPath = fileAttachmentPath, fileAttachmentName = fileAttachmentName, fileAttachmentMimeType = fileAttachmentMimeType, isProtected = isProtected, protectionMethod = protectionMethod, protectionHash = protectionHash, protectionSalt = protectionSalt, biometricWrappedKey = biometricWrappedKey, biometricKeyAlias = biometricKeyAlias, isDraft = false), protectionCredential.takeIf { isProtected && it.isNotBlank() })
                            }
                        }
                    }
                    EditorActionTile("Lock editor", Icons.Default.Lock, Modifier.fillMaxWidth(), enabled = true) {
                        val notepadLockCred = prefs.getString("notepad_lock_credential", null)
                        if (notepadLockCred == null) {
                            notepadLockSetupInput = ""
                            notepadLockSetupConfirm = ""
                            notepadLockSetupError = ""
                            showNotepadLockSetupDialog = true
                        } else {
                            editorLocked = true
                            showEditorUnlock = true
                            editorUnlockValue = ""
                        }
                    }
                }
                }
                if (!plainMode) {
                    Surface(Modifier.fillMaxWidth(), color = if (isDark) Color(0xFF1E1A22) else Color.White, shadowElevation = 3.dp) {
                        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            IconButton(onClick = { imageAttachmentStatus = ""; imagePicker.launch(androidx.activity.result.PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }) { Icon(Icons.Default.CameraAlt, "Add photo", tint = editorFg) }
                            IconButton(onClick = { imageDocumentPicker.launch(arrayOf("image/*")) }) { Icon(Icons.Default.Image, "Browse images", tint = editorFg) }
                            Spacer(Modifier.width(1.dp).height(28.dp).background(if (isDark) Color(0xFF49454F) else Color.LightGray))
                            IconButton(onClick = { editorCommand("bold") }) { Text("B", fontWeight = FontWeight.Black, fontSize = 21.sp, color = editorFg) }
                            IconButton(onClick = { editorCommand("italic") }) { Text("I", fontStyle = androidx.compose.ui.text.font.FontStyle.Italic, fontSize = 21.sp, color = editorFg) }
                            IconButton(onClick = { editorCommand("underline") }) { Text("U", textDecoration = androidx.compose.ui.text.style.TextDecoration.Underline, fontSize = 21.sp, color = editorFg) }
                            IconButton(onClick = { showLinkDialog = true; linkInput = "https://" }) { Icon(Icons.Default.Link, "Insert link", tint = editorFg) }
                            IconButton(onClick = { editorCommand("insertUnorderedList") }) { Icon(Icons.Default.FormatListBulleted, "Bulleted list", tint = editorFg) }
                            IconButton(onClick = { editorCommand("insertOrderedList") }) { Icon(Icons.Default.FormatListNumbered, "Numbered list", tint = editorFg) }
                            IconButton(onClick = { editorCommand("formatBlock", "h2") }) { Icon(Icons.Default.Title, "Heading", tint = editorFg) }
                            IconButton(onClick = { editorCommand("formatBlock", "blockquote") }) { Icon(Icons.Default.FormatQuote, "Quote", tint = editorFg) }
                            IconButton(onClick = { filePicker.launch(arrayOf("*/*", "application/vnd.android.package-archive", "application/octet-stream", "application/zip", "application/x-zip-compressed", "application/pdf")) }) { Icon(Icons.Default.AttachFile, "Attach file", tint = editorFg) }
                        }
                    }
                }
            }
        }
        }
    }
    if (showLinkDialog) AlertDialog(
        onDismissRequest = { showLinkDialog = false },
        title = { Text("Insert link") },
        text = { OutlinedTextField(linkInput, { linkInput = it }, label = { Text("Web address") }, singleLine = true) },
        confirmButton = { TextButton(onClick = { val url = linkInput.trim(); if (url.startsWith("https://") || url.startsWith("http://")) editorCommand("createLink", url); showLinkDialog = false }) { Text("Insert") } },
        dismissButton = { TextButton(onClick = { showLinkDialog = false }) { Text("Cancel") } }
    )

    if (protectDialog) AlertDialog(
        containerColor = MaterialTheme.colorScheme.surface,
        titleContentColor = MaterialTheme.colorScheme.onSurface,
        textContentColor = MaterialTheme.colorScheme.onSurface,
        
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

    if (showNotepadLockSetupDialog) {
        AlertDialog(
            containerColor = MaterialTheme.colorScheme.surface,
            titleContentColor = MaterialTheme.colorScheme.onSurface,
            textContentColor = MaterialTheme.colorScheme.onSurface,
            onDismissRequest = { showNotepadLockSetupDialog = false },
            title = { Text("Set Notepad Screen Lock") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Set a dedicated PIN or password to lock the editor screen independently without needing App Lock or Note Protection.")
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = notepadLockSetupMethod == "PIN", onClick = { notepadLockSetupMethod = "PIN"; notepadLockSetupInput = ""; notepadLockSetupConfirm = "" }, label = { Text("PIN") })
                        FilterChip(selected = notepadLockSetupMethod == "PASSWORD", onClick = { notepadLockSetupMethod = "PASSWORD"; notepadLockSetupInput = ""; notepadLockSetupConfirm = "" }, label = { Text("Password") })
                    }
                    OutlinedTextField(
                        value = notepadLockSetupInput,
                        onValueChange = { notepadLockSetupInput = if (notepadLockSetupMethod == "PIN") it.filter(Char::isDigit) else it },
                        label = { Text(if (notepadLockSetupMethod == "PIN") "Enter PIN (4+ digits)" else "Enter Password (8+ chars)") },
                        visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = notepadLockSetupConfirm,
                        onValueChange = { notepadLockSetupConfirm = if (notepadLockSetupMethod == "PIN") it.filter(Char::isDigit) else it },
                        label = { Text("Confirm PIN/Password") },
                        visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (notepadLockSetupError.isNotBlank()) Text(notepadLockSetupError, color = MaterialTheme.colorScheme.error)
                }
            },
            confirmButton = {
                TextButton(
                    enabled = notepadLockSetupInput.length >= if (notepadLockSetupMethod == "PIN") 4 else 8,
                    onClick = {
                        if (notepadLockSetupInput != notepadLockSetupConfirm) {
                            notepadLockSetupError = "Credentials do not match."
                        } else {
                            val encoded = CredentialHasher.encode(notepadLockSetupInput.toCharArray())
                            prefs.edit().putString("notepad_lock_credential", encoded).putString("notepad_lock_method", notepadLockSetupMethod).apply()
                            showNotepadLockSetupDialog = false
                            editorLocked = true
                            showEditorUnlock = true
                        }
                    }
                ) {
                    Text("Set & Lock")
                }
            },
            dismissButton = {
                TextButton(onClick = { showNotepadLockSetupDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showEditorUnlock) {
        AlertDialog(
            containerColor = MaterialTheme.colorScheme.surface,
            titleContentColor = MaterialTheme.colorScheme.onSurface,
            textContentColor = MaterialTheme.colorScheme.onSurface,
            onDismissRequest = { editorUnlockValue = "" },
            title = { Text("Unlock editor") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Enter your Notepad lock PIN/password, or use biometrics, to unlock this editor.")
                    OutlinedTextField(value = editorUnlockValue, onValueChange = { editorUnlockValue = it }, singleLine = true, label = { Text("PIN or password") }, visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation())
                    if (editorLockMessage.isNotBlank()) Text(editorLockMessage, color = MaterialTheme.colorScheme.error)
                }
            },
            confirmButton = { TextButton(onClick = {
                val lockPrefs = context.getSharedPreferences("unique_select_settings", android.content.Context.MODE_PRIVATE)
                val notepadLockCred = lockPrefs.getString("notepad_lock_credential", null)
                val notepadLockValid = notepadLockCred != null && com.unique.select.notes.security.CredentialHasher.verify(editorUnlockValue.toCharArray(), notepadLockCred)
                val stored = lockPrefs.getString("App Lock_credential", null)
                val appLockValid = stored != null && com.unique.select.notes.security.CredentialHasher.verify(editorUnlockValue.toCharArray(), stored)
                val noteLockValid = !protectionHash.isNullOrBlank() && com.unique.select.notes.security.CredentialHasher.verify(editorUnlockValue.toCharArray(), protectionHash!!)
                if (notepadLockValid || appLockValid || noteLockValid) {
                    editorLocked = false; showEditorUnlock = false; editorUnlockValue = ""; editorLockMessage = ""
                } else editorLockMessage = "Incorrect PIN or password."
            }) { Text("Unlock") } },
            dismissButton = { Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(onClick = {
                    val activity = context as? FragmentActivity
                    if (activity == null) editorLockMessage = "Biometric unlock is unavailable on this screen."
                    else {
                        val prompt = BiometricPrompt(activity, ContextCompat.getMainExecutor(activity), object : BiometricPrompt.AuthenticationCallback() {
                            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) { editorLocked = false; showEditorUnlock = false; editorUnlockValue = ""; editorLockMessage = "" }
                            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) { editorLockMessage = "Biometric unlock failed: $errString" }
                        })
                        prompt.authenticate(BiometricPrompt.PromptInfo.Builder().setTitle("Unlock note editor").setSubtitle("Verify your identity to continue").setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_STRONG).setNegativeButtonText("Cancel").build())
                    }
                }) { Text("Biometrics") }
                TextButton(onClick = { editorUnlockValue = "" }) { Text("Keep locked") }
            } }
        )
    }
    }
}
