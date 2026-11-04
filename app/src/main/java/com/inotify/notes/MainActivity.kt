package com.inotify.notes

import android.Manifest
import android.content.Context
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewModelScope
import com.inotify.notes.backup.BackupManager
import com.inotify.notes.data.*
import com.inotify.notes.notifications.NoteNotifications
import com.inotify.notes.notifications.BackupActivity
import com.inotify.notes.security.CredentialHasher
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
                val repo = NoteRepository(NotesDatabase.get(application).noteDao())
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
    fun save(note: Note) = viewModelScope.launch { repo.save(note); NoteNotifications.refreshPinned(app, repo) }
    fun pin(note: Note) = viewModelScope.launch { repo.pin(note); NoteNotifications.refreshPinned(app, repo) }
    fun hide(note: Note) = viewModelScope.launch { repo.hide(note); NoteNotifications.refreshPinned(app, repo) }
    fun archive(note: Note) = viewModelScope.launch { repo.archive(note); NoteNotifications.refreshPinned(app, repo) }
    fun delete(note: Note) = viewModelScope.launch { repo.delete(note); NoteNotifications.refreshPinned(app, repo) }
    fun restore(note: Note) = viewModelScope.launch { repo.restore(note) }
    fun purge(note: Note) = viewModelScope.launch { repo.permanentlyDelete(note); app.getSystemService(android.app.NotificationManager::class.java).cancel(NoteNotifications.notificationId(note.id)) }
    fun backup() = viewModelScope.launch { BackupManager.createInternal(app, repo) }
    fun export(uri: android.net.Uri, password: CharArray? = null) = viewModelScope.launch { BackupManager.writeToUri(app, uri, repo, password) }
    fun import(json: String, password: CharArray? = null) = viewModelScope.launch { runCatching { repo.import(BackupManager.parse(json, password)) } }
    class Factory(private val app: android.app.Application) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST") override fun <T : ViewModel> create(modelClass: Class<T>): T = NotesViewModel(NoteRepository(NotesDatabase.get(app).noteDao()), app) as T
    }
}

private enum class Page { NOTES, HIDDEN, ARCHIVE, TRASH }
private enum class ThemeMode { LIGHT, DARK }
private enum class AuthMethod { PIN, PASSWORD, BIOMETRIC }

@OptIn(ExperimentalMaterial3Api::class)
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
    var unlockTarget by remember { mutableStateOf<String?>(if (prefs.getBoolean("app_lock", false)) "App Lock" else null) }
    var unlockInput by remember { mutableStateOf("") }
    var appUnlocked by remember { mutableStateOf(!prefs.getBoolean("app_lock", false) || (prefs.getString("App Lock_method", null) != "BIOMETRIC" && prefs.getString("App Lock_credential", null) == null)) }
    var appearance by remember { mutableStateOf(false) }
    var backupRestore by remember { mutableStateOf(false) }
    var backupMessage by remember { mutableStateOf<String?>(null) }
    var securityTarget by remember { mutableStateOf<String?>(null) }
    var authDialog by remember { mutableStateOf(false) }
    var authMethod by remember { mutableStateOf(AuthMethod.PIN) }
    var credential by remember { mutableStateOf("") }
    val folderPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) { context.contentResolver.takePersistableUriPermission(uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION); prefs.edit().putString("backup_tree", uri.toString()).apply(); backupMessage = "Backup folder saved." }
    }
    val notes by when(page) {
        Page.NOTES -> vm.notes.collectAsState(); Page.HIDDEN -> vm.hidden.collectAsState()
        Page.ARCHIVE -> vm.archived.collectAsState(); Page.TRASH -> vm.trash.collectAsState()
    }
    UniqueNotesTheme(dark = theme == ThemeMode.DARK) {
        Scaffold(
            topBar = { TopAppBar(
                title = { Text("Unique Select Notes", fontWeight = FontWeight.Bold, maxLines = 1) },
                actions = {
                    IconButton(onClick = { appearance = true }) { Icon(Icons.Default.Palette, "Appearance") }
                    Box {
                        var menu by remember { mutableStateOf(false) }
                        IconButton(onClick = { menu = true }) { Icon(Icons.Default.Backup, "Backup and restore") }
                        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                            DropdownMenuItem(text = { Text("Export backup") }, onClick = { menu = false; context.startActivity(android.content.Intent(context, BackupActivity::class.java)) })
                            DropdownMenuItem(text = { Text("Create protected backup") }, onClick = { menu = false; context.startActivity(android.content.Intent(context, BackupActivity::class.java).putExtra("protected_default", true)) })
                            DropdownMenuItem(text = { Text("Import backup") }, onClick = { menu = false; context.startActivity(android.content.Intent(context, com.inotify.notes.notifications.RestoreActivity::class.java)) })
                        }
                    }
                    IconButton(onClick = { settings = true }) { Icon(Icons.Default.Settings, "Settings") }
                }
            ) },
            floatingActionButton = { if (page != Page.TRASH) FloatingActionButton(onClick = { editor = null; showEditor = true }) { Icon(Icons.Default.Add, "Add note") } },
            bottomBar = { NavigationBar {
                NavigationBarItem(page == Page.NOTES, { page = Page.NOTES }, icon = { Icon(Icons.Default.Description, null) }, label = { Text("Notes") })
                NavigationBarItem(page == Page.HIDDEN, { if (prefs.getBoolean("hidden_lock", false)) unlockTarget = "Hidden Lock" else page = Page.HIDDEN }, icon = { Icon(Icons.Default.VisibilityOff, null) }, label = { Text("Hidden") })
                NavigationBarItem(page == Page.ARCHIVE, { page = Page.ARCHIVE }, icon = { Icon(Icons.Default.Archive, null) }, label = { Text("Archive") })
                NavigationBarItem(page == Page.TRASH, { page = Page.TRASH }, icon = { Icon(Icons.Default.Delete, null) }, label = { Text("Trash") })
            } }
        ) { padding ->
            Column(Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp)) {
                OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth().padding(top = 8.dp), placeholder = { Text("Search notes") }, leadingIcon = { Icon(Icons.Default.Search, null) }, singleLine = true)
                val filtered = notes.filter { it.title.contains(query, true) || it.content.contains(query, true) }
                if (filtered.isEmpty()) Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text(if (page == Page.NOTES) "Nothing here yet." else "Nothing here yet.") }
                else LazyColumn(contentPadding = PaddingValues(vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(filtered, key = { it.id }) { note -> NoteCard(note, page,
                        onEdit = { editor = note; showEditor = true }, onPin = { vm.pin(note) }, onHide = { vm.hide(note) },
                        onArchive = { vm.archive(note) }, onDelete = { vm.delete(note) }, onRestore = { vm.restore(note) }, onPurge = { vm.purge(note) }) }
                }
            }
        }
        if (showEditor) NoteEditor(editor, { showEditor = false }, onBackup = { note -> context.startActivity(android.content.Intent(context, BackupActivity::class.java).putExtra(NoteNotifications.EXTRA_NOTE_ID, note.id)) }) { vm.save(it); showEditor = false }
        if (!appUnlocked && unlockTarget == "App Lock") {
            AuthGateDialog(prefs.getString("App Lock_method", "PIN") ?: "PIN", unlockInput, { unlockInput = it },
                onUnlock = { supplied ->
                    val stored = prefs.getString("App Lock_credential", null)
                    if (stored != null && CredentialHasher.verify(supplied.toCharArray(), stored)) { appUnlocked = true; unlockTarget = null; unlockInput = "" }
                    else backupMessage = "Incorrect PIN or password."
                }, onBiometric = { success -> if (success) { appUnlocked = true; unlockTarget = null } })
        }
        if (unlockTarget == "Hidden Lock") {
            AuthGateDialog(prefs.getString("Hidden Lock_method", "PIN") ?: "PIN", unlockInput, { unlockInput = it },
                onUnlock = { supplied ->
                    val stored = prefs.getString("Hidden Lock_credential", null)
                    if (stored != null && CredentialHasher.verify(supplied.toCharArray(), stored)) { page = Page.HIDDEN; unlockTarget = null; unlockInput = "" }
                    else backupMessage = "Incorrect PIN or password."
                }, onBiometric = { success -> if (success) { page = Page.HIDDEN; unlockTarget = null } })
        }
        if (appearance) AlertDialog(onDismissRequest = { appearance = false }, title = { Text("Appearance") }, text = {
            Column { Text("Choose an interface"); listOf(ThemeMode.LIGHT, ThemeMode.DARK).forEach { m -> Row(Modifier.fillMaxWidth().clickable { theme = m; prefs.edit().putString("theme", m.name).apply() }.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) { RadioButton(theme == m, { theme = m; prefs.edit().putString("theme", m.name).apply() }); Text(if (m == ThemeMode.LIGHT) "Light" else "Dark") } } }
        }, confirmButton = { TextButton(onClick = { appearance = false }) { Text("Done") } })
        if (settings) AlertDialog(onDismissRequest = { settings = false }, title = { Text("Settings") }, text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SettingRow("App Lock", "Require authentication to open the app", prefs.getBoolean("app_lock", false)) { enabled -> prefs.edit().putBoolean("app_lock", enabled).apply(); if (enabled) { securityTarget = "App Lock"; authDialog = true } }
                SettingRow("Hidden Lock", "Require authentication to open Hidden", prefs.getBoolean("hidden_lock", false)) { enabled -> prefs.edit().putBoolean("hidden_lock", enabled).apply(); if (enabled) { securityTarget = "Hidden Lock"; authDialog = true } }
                HorizontalDivider()
                Text("Backup and Restore", style = MaterialTheme.typography.titleMedium, modifier = Modifier.clickable { settings = false; backupRestore = true }.padding(vertical = 8.dp))
                Text("Choose backup folder", modifier = Modifier.clickable { settings = false; folderPicker.launch(null) }.padding(vertical = 8.dp))
                Text("About Us", style = MaterialTheme.typography.titleMedium, modifier = Modifier.clickable { settings = false; backupMessage = "Unique Select Notes\nVersion 1.2\nDeveloper: Unique Select\nLicense: Apache License 2.0\nOpen-source Android notes application. The canonical GitHub repository URL and contributor acknowledgements will be added once the repository is linked." }.padding(vertical = 8.dp))
            }
        }, confirmButton = { TextButton(onClick = { settings = false }) { Text("Done") } })
        if (backupRestore) AlertDialog(onDismissRequest = { backupRestore = false }, title = { Text("Backup and Restore") }, text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Backup all notes")
                Text("Normal backup", Modifier.clickable { backupRestore = false; context.startActivity(android.content.Intent(context, BackupActivity::class.java)) }.padding(6.dp))
                Text("Create protected backup", Modifier.clickable { backupRestore = false; context.startActivity(android.content.Intent(context, BackupActivity::class.java).putExtra("protected_default", true)) }.padding(6.dp))
                HorizontalDivider(); Text("Restore backup", Modifier.clickable { backupRestore = false; context.startActivity(android.content.Intent(context, com.inotify.notes.notifications.RestoreActivity::class.java)) }.padding(6.dp))
                Text("Choose backup folder", Modifier.clickable { backupRestore = false; folderPicker.launch(null) }.padding(6.dp))
                Text("Saved folder: ${prefs.getString("backup_tree", "Not selected") ?: "Not selected"}", style = MaterialTheme.typography.bodySmall)
            }
        }, confirmButton = { TextButton(onClick = { backupRestore = false }) { Text("Done") } })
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
                if (available == BiometricManager.BIOMETRIC_SUCCESS) { prefs.edit().putString("${securityTarget}_method", "BIOMETRIC").apply(); authDialog = false }
                else backupMessage = "No supported enrolled fingerprint or biometric is available."
            } else if (credential.length >= if (authMethod == AuthMethod.PIN) 4 else 8) {
                prefs.edit().putString("${securityTarget}_method", authMethod.name).putString("${securityTarget}_credential", CredentialHasher.encode(credential.toCharArray())).apply(); credential = ""; authDialog = false
            } else backupMessage = if (authMethod == AuthMethod.PIN) "PIN must contain at least 4 characters." else "Password must contain at least 8 characters."
        }) { Text("Save") } }, dismissButton = { TextButton(onClick = { if (securityTarget == "App Lock") prefs.edit().putBoolean("app_lock", false).apply() else if (securityTarget == "Hidden Lock") prefs.edit().putBoolean("hidden_lock", false).apply(); authDialog = false }) { Text("Cancel") } })
        if (backupMessage != null) AlertDialog(onDismissRequest = { backupMessage = null }, title = { Text("Unique Select Notes") }, text = { Text(backupMessage.orEmpty()) }, confirmButton = { TextButton(onClick = { backupMessage = null }) { Text("OK") } })
    }
}

@Composable private fun AuthGateDialog(method: String, value: String, onValue: (String) -> Unit, onUnlock: (String) -> Unit, onBiometric: (Boolean) -> Unit) {
    val activity = androidx.compose.ui.platform.LocalContext.current as? androidx.fragment.app.FragmentActivity
    AlertDialog(onDismissRequest = {}, title = { Text("Unlock Unique Select Notes") }, text = {
        if (method == "BIOMETRIC") Text("Authenticate using your enrolled fingerprint or device biometric.")
        else OutlinedTextField(value, onValue, label = { Text(if (method == "PIN") "PIN" else "Password") }, singleLine = true)
    }, confirmButton = {
        TextButton(onClick = {
            if (method == "BIOMETRIC") {
                if (activity == null) onBiometric(false) else {
                    val prompt = BiometricPrompt(activity, ContextCompat.getMainExecutor(activity), object : BiometricPrompt.AuthenticationCallback() {
                        override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) { onBiometric(true) }
                        override fun onAuthenticationError(errorCode: Int, errString: CharSequence) { onBiometric(false) }
                    })
                    prompt.authenticate(BiometricPrompt.PromptInfo.Builder().setTitle("Unlock Unique Select Notes").setSubtitle("Confirm your identity").setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_STRONG or BiometricManager.Authenticators.DEVICE_CREDENTIAL).build())
                }
            } else onUnlock(value)
        }) { Text(if (method == "BIOMETRIC") "Authenticate" else "Unlock") }
    })
}

@Composable private fun SettingRow(title: String, subtitle: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) { Column(Modifier.weight(1f)) { Text(title, fontWeight = FontWeight.SemiBold); Text(subtitle, style = MaterialTheme.typography.bodySmall) }; Switch(checked, onChange) }
}

@Composable private fun NoteCard(note: Note, page: Page, onEdit: () -> Unit, onPin: () -> Unit, onHide: () -> Unit, onArchive: () -> Unit, onDelete: () -> Unit, onRestore: () -> Unit, onPurge: () -> Unit) {
    Card(Modifier.fillMaxWidth().animateContentSize().clickable(enabled = page != Page.TRASH) { onEdit() }, shape = RoundedCornerShape(26.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
        Column(Modifier.padding(16.dp)) {
            Text(note.title.ifBlank { note.content.take(44) }, Modifier.fillMaxWidth(), fontWeight = FontWeight.SemiBold, maxLines = 2)
            if (note.title.isNotBlank() && note.content.isNotBlank()) Text(note.content, style = MaterialTheme.typography.bodyMedium, maxLines = 4)
            Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
                if (page == Page.TRASH) { IconButton(onClick = onRestore) { Icon(Icons.Default.Restore, "Restore") }; IconButton(onClick = onPurge) { Icon(Icons.Default.DeleteForever, "Delete permanently") } }
                else { IconButton(onClick = onPin) { Icon(Icons.Default.PushPin, if (note.pinned) "Unpin" else "Pin") }; IconButton(onClick = onHide) { Icon(Icons.Default.VisibilityOff, "Hide") }; IconButton(onClick = onArchive) { Icon(Icons.Default.Archive, "Archive") }; IconButton(onClick = onDelete) { Icon(Icons.Default.Delete, "Move to trash") } }
            }
        }
    }
}

@Composable private fun NoteEditor(note: Note?, onDismiss: () -> Unit, onBackup: (Note) -> Unit, onSave: (Note) -> Unit) {
    var title by remember(note?.id) { mutableStateOf(note?.title ?: "") }; var content by remember(note?.id) { mutableStateOf(note?.content ?: "") }
    AlertDialog(onDismissRequest = onDismiss, title = { Text(if (note == null) "New note" else "Edit note") }, text = {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) { OutlinedTextField(title, { title = it }, Modifier.fillMaxWidth(), label = { Text("Title") }, singleLine = true); OutlinedTextField(content, { content = it }, Modifier.fillMaxWidth().heightIn(min = 130.dp), label = { Text("Note") }, minLines = 5) }
    }, confirmButton = { Row {
        if (note != null) TextButton(onClick = { onBackup(note) }) { Text("Backup this note") }
        TextButton(enabled = title.isNotBlank() || content.isNotBlank(), onClick = { onSave((note ?: Note(content = "")).copy(title = title.trim(), content = content.trim())) }) { Text("Save") }
    } }, dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } })
}
