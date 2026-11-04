package com.unique.select.notes.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.RemoteInput
import com.unique.select.notes.data.Note
import com.unique.select.notes.data.NotesDatabase
import com.unique.select.notes.data.NoteRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class NoteActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext
        if (intent.action == NoteNotifications.ACTION_CLOSE) {
            app.getSystemService(android.app.NotificationManager::class.java).cancel(NoteNotifications.QUICK_ID)
            return
        }
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val db = NotesDatabase.get(app)
                val repo = NoteRepository(db.noteDao(), db.folderDao())
                val id = intent.getLongExtra(NoteNotifications.EXTRA_NOTE_ID, -1L)
                val note = if (id > 0) repo.get(id) else null
                when (intent.action) {
                    NoteNotifications.ACTION_CREATE_FOLDER -> {
                        val name = RemoteInput.getResultsFromIntent(intent)?.getCharSequence(NoteNotifications.EXTRA_FOLDER_NAME)?.toString()
                        if (!name.isNullOrBlank()) repo.createFolder(name)
                    }
                    NoteNotifications.ACTION_QUICK_CREATE, NoteNotifications.ACTION_EDIT_NOTE -> {
                        if (note?.encrypted == true) return@launch
                        val results = RemoteInput.getResultsFromIntent(intent)
                        val title = results?.getCharSequence(NoteNotifications.EXTRA_TITLE)?.toString()
                        val body = results?.getCharSequence(NoteNotifications.EXTRA_BODY)?.toString()
                        if (!title.isNullOrBlank() || !body.isNullOrBlank()) {
                            val base = note ?: Note(content = "")
                            repo.save(base.copy(title = title ?: base.title, content = body ?: base.content))
                        }
                    }
                    NoteNotifications.ACTION_UNPIN -> if (note != null) repo.pin(note)
                    NoteNotifications.ACTION_REMOVE -> if (note != null) repo.delete(note)
                }
                NoteNotifications.refreshPinned(app, repo)
                if (intent.action == NoteNotifications.ACTION_QUICK_CREATE) NoteNotifications.show(app)
            } finally {
                pending.finish()
            }
        }
    }
}
