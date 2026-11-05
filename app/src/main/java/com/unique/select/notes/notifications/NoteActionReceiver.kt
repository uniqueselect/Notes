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
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val db = NotesDatabase.get(app)
                val repo = NoteRepository(db.noteDao(), db.folderDao(), db)
                val explicitId = intent.getLongExtra(NoteNotifications.EXTRA_NOTE_ID, -1L)
                val prefs = app.getSharedPreferences("unique_select_settings", Context.MODE_PRIVATE)
                val quickDraftId = prefs.getLong("quick_draft_id", -1L)
                val id = if (explicitId > 0L) explicitId else if (intent.action == NoteNotifications.ACTION_QUICK_TITLE || intent.action == NoteNotifications.ACTION_QUICK_BODY || intent.action == NoteNotifications.ACTION_QUICK_CREATE) quickDraftId else -1L
                val note = if (id > 0) repo.get(id) else null
                val folderId = intent.getLongExtra(NoteNotifications.EXTRA_FOLDER_ID, -1L)
                val folder = if (folderId > 0) db.folderDao().getById(folderId) else null
                when (intent.action) {
                    NoteNotifications.ACTION_REPOST_QUICK -> NoteNotifications.show(app)
                    android.content.Intent.ACTION_BOOT_COMPLETED, android.content.Intent.ACTION_MY_PACKAGE_REPLACED -> NoteNotifications.show(app)
                    NoteNotifications.ACTION_CREATE_FOLDER -> {
                        val name = RemoteInput.getResultsFromIntent(intent)?.getCharSequence(NoteNotifications.EXTRA_FOLDER_NAME)?.toString()
                        if (!name.isNullOrBlank()) repo.createFolder(name)
                    }
                    NoteNotifications.ACTION_QUICK_TITLE, NoteNotifications.ACTION_QUICK_BODY, NoteNotifications.ACTION_QUICK_CREATE, NoteNotifications.ACTION_EDIT_NOTE -> {
                        if (note?.encrypted == true || note?.isProtected == true) return@launch
                        val results = RemoteInput.getResultsFromIntent(intent)
                        val title = results?.getCharSequence(NoteNotifications.EXTRA_TITLE)?.toString()
                        val body = results?.getCharSequence(NoteNotifications.EXTRA_BODY)?.toString()
                        if (!title.isNullOrBlank() || !body.isNullOrBlank()) {
                            val base = note ?: Note(content = "")
                            val changed = base.copy(title = title ?: base.title, content = body ?: base.content)
                            if (explicitId > 0L) {
                                repo.save(changed)
                            } else {
                                val draftId = repo.saveDraft(changed)
                                if (draftId > 0L) prefs.edit().putLong("quick_draft_id", draftId).apply()
                            }
                        }
                    }
                    NoteNotifications.ACTION_UNPIN -> if (note != null) repo.pin(note)
                    NoteNotifications.ACTION_REMOVE -> if (note != null) repo.delete(note)
                    NoteNotifications.ACTION_UNPIN_FOLDER -> if (folder != null) repo.setFolderNotificationPin(folder, false)
                }
                NoteNotifications.refreshPinned(app, repo)
                if (intent.action == NoteNotifications.ACTION_QUICK_TITLE || intent.action == NoteNotifications.ACTION_QUICK_BODY || intent.action == NoteNotifications.ACTION_QUICK_CREATE) NoteNotifications.show(app)
            } catch (error: Throwable) {
                android.util.Log.e("UniqueSelectNotes", "Notification action failed: ${intent.action}", error)
            } finally {
                pending.finish()
            }
        }
    }
}
