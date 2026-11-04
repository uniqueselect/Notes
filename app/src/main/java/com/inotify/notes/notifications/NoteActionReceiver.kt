package com.inotify.notes.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.inotify.notes.data.NotesDatabase
import com.inotify.notes.data.NoteRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class NoteActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext
        when (intent.action) {
            NoteNotifications.ACTION_CLOSE -> app.getSystemService(android.app.NotificationManager::class.java).cancel(NoteNotifications.QUICK_ID)
            else -> {
                val pending = goAsync()
                CoroutineScope(Dispatchers.IO).launch {
                    try {
                        val repo = NoteRepository(NotesDatabase.get(app).noteDao())
                        val id = intent.getLongExtra(NoteNotifications.EXTRA_NOTE_ID, -1L)
                        val note = repo.get(id)
                        when (intent.action) {
                            NoteNotifications.ACTION_UNPIN -> if (note != null) repo.pin(note)
                            NoteNotifications.ACTION_REMOVE -> if (note != null) repo.delete(note)
                        }
                        NoteNotifications.refreshPinned(app, repo)
                    } finally { pending.finish() }
                }
            }
        }
    }
}
