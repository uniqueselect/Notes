package com.inotify.notes.notifications

import android.os.Bundle
import androidx.fragment.app.FragmentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.inotify.notes.UniqueNotesTheme
import com.inotify.notes.security.AppLockGate
import com.inotify.notes.data.Note
import com.inotify.notes.data.NoteRepository
import com.inotify.notes.data.NotesDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class QuickNoteActivity : FragmentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val repo = NoteRepository(NotesDatabase.get(application).noteDao())
        val noteId = intent.getLongExtra(NoteNotifications.EXTRA_NOTE_ID, 0L)
        setContent {
            var title by remember { mutableStateOf("") }
            var body by remember { mutableStateOf("") }
            var loaded by remember { mutableStateOf(noteId == 0L) }
            LaunchedEffect(noteId) { if (noteId != 0L) { repo.get(noteId)?.let { title = it.title; body = it.content }; loaded = true } }
            val dark = getSharedPreferences("unique_select_settings", MODE_PRIVATE).getString("theme", "DARK") != "LIGHT"
            UniqueNotesTheme(dark = dark) {
                AppLockGate {
                Surface(Modifier.fillMaxSize()) {
                    Column(Modifier.fillMaxWidth().padding(24.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        Text(if (noteId == 0L) "New Note" else "Edit Note", style = MaterialTheme.typography.headlineSmall)
                        OutlinedTextField(title, { title = it }, Modifier.fillMaxWidth(), label = { Text("Title") }, singleLine = true)
                        OutlinedTextField(body, { body = it }, Modifier.fillMaxWidth().weight(1f, fill = false), label = { Text("Description / Note") }, minLines = 6)
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                            TextButton(onClick = { finish() }) { Text("Cancel") }
                            Button(enabled = loaded && (title.isNotBlank() || body.isNotBlank()), onClick = {
                                CoroutineScope(Dispatchers.IO).launch {
                                    val old = if (noteId != 0L) repo.get(noteId) else null
                                    repo.save((old ?: Note(content = "")).copy(title = title.trim(), content = body.trim()))
                                    NoteNotifications.refreshPinned(applicationContext, repo)
                                    runOnUiThread { NoteNotifications.show(this@QuickNoteActivity); finish() }
                                }
                            }) { Text("Save") }
                        }
                    }
                }
                }
            }
        }
    }
}
