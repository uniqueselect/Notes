package com.inotify.notes.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.RemoteInput
import com.inotify.notes.backup.BackupManager
import com.inotify.notes.data.Note
import com.inotify.notes.data.NotesDatabase
import com.inotify.notes.data.NoteRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class NoteActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        val app = context.applicationContext
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val repo = NoteRepository(NotesDatabase.get(app).noteDao())
                when (intent.action) {
                    NoteNotifications.ACTION_SAVE -> {
                        val text = RemoteInput.getResultsFromIntent(intent)
                            ?.getCharSequence(NoteNotifications.KEY_TEXT)?.toString()?.trim()
                        if (!text.isNullOrBlank()) repo.save(Note(content = text))
                        NoteNotifications.show(app)
                    }
                    NoteNotifications.ACTION_BACKUP -> {
                        val file = BackupManager.createInternal(app, repo)
                        val nm = app.getSystemService(android.app.NotificationManager::class.java)
                        val result = androidx.core.app.NotificationCompat.Builder(app, NoteNotifications.CHANNEL)
                            .setSmallIcon(android.R.drawable.ic_menu_save)
                            .setContentTitle("iNotify backup created")
                            .setContentText("${file.name} · ${repo.allForBackup().size} notes")
                            .setAutoCancel(true).build()
                        nm.notify(4102, result)
                        NoteNotifications.show(app)
                    }
                }
            } finally { pending.finish() }
        }
    }
}
