package com.inotify.notes.notifications

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import com.inotify.notes.MainActivity
import com.inotify.notes.R
import com.inotify.notes.data.NoteRepository

object NoteNotifications {
    const val CHANNEL = "unique_select_quick_capture"
    const val PINNED_CHANNEL = "unique_select_pinned_notes"
    const val ACTION_CLOSE = "com.inotify.notes.CLOSE_QUICK_NOTIFICATION"
    const val ACTION_UNPIN = "com.inotify.notes.UNPIN_NOTE"
    const val ACTION_REMOVE = "com.inotify.notes.REMOVE_NOTE_NOTIFICATION"
    const val ACTION_SAVE = "com.inotify.notes.SAVE_QUICK_NOTE"
    const val ACTION_BACKUP = "com.inotify.notes.CREATE_BACKUP"
    const val EXTRA_NOTE_ID = "note_id"
    const val QUICK_ID = 4101
    const val FIRST_PINNED_ID = 4200

    fun show(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= 26) {
            manager.createNotificationChannel(NotificationChannel(CHANNEL, "Quick capture", NotificationManager.IMPORTANCE_DEFAULT).apply { description = "Create notes and start backups." })
            manager.createNotificationChannel(NotificationChannel(PINNED_CHANNEL, "Pinned notes", NotificationManager.IMPORTANCE_DEFAULT).apply { description = "Individual notifications for pinned notes." })
        }
        val open = PendingIntent.getActivity(context, 1, Intent(context, MainActivity::class.java), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val newNote = PendingIntent.getActivity(context, 2, Intent(context, QuickNoteActivity::class.java), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val backup = PendingIntent.getActivity(context, 3, Intent(context, BackupActivity::class.java), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val close = PendingIntent.getBroadcast(context, 4, Intent(context, NoteActionReceiver::class.java).setAction(ACTION_CLOSE), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val notification = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_menu_edit)
            .setContentTitle("Unique Select Notes")
            .setContentText("Quick capture and backup")
            .setContentIntent(open).setOngoing(true).setOnlyAlertOnce(true).setAutoCancel(false).setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .addAction(android.R.drawable.ic_input_add, "+ New Note", newNote)
            .addAction(android.R.drawable.ic_menu_save, "Backup All", backup)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Close", close)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT).build()
        manager.notify(QUICK_ID, notification)
    }

    suspend fun refreshPinned(context: Context, repo: NoteRepository) {
        val manager = context.getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= 26) manager.createNotificationChannel(NotificationChannel(PINNED_CHANNEL, "Pinned notes", NotificationManager.IMPORTANCE_DEFAULT))
        val allNotes = repo.allForBackup()
        val pinned = allNotes.filter { it.pinned && it.deletedAt == null && !it.hidden && !it.archived }
        val activeIds = pinned.map { it.id }.toSet()
        allNotes.filter { it.id !in activeIds }.forEach { manager.cancel(notificationId(it.id)) }
        pinned.forEach { note ->
            val edit = PendingIntent.getActivity(context, (note.id * 3).toInt(), Intent(context, QuickNoteActivity::class.java).putExtra(EXTRA_NOTE_ID, note.id), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            val backup = PendingIntent.getActivity(context, (note.id * 3 + 1).toInt(), Intent(context, BackupActivity::class.java).putExtra(EXTRA_NOTE_ID, note.id), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            val unpin = PendingIntent.getBroadcast(context, (note.id * 3 + 2).toInt(), Intent(context, NoteActionReceiver::class.java).setAction(ACTION_UNPIN).putExtra(EXTRA_NOTE_ID, note.id), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            val remove = PendingIntent.getBroadcast(context, (note.id * 3 + 3).toInt(), Intent(context, NoteActionReceiver::class.java).setAction(ACTION_REMOVE).putExtra(EXTRA_NOTE_ID, note.id), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            val notification = NotificationCompat.Builder(context, PINNED_CHANNEL)
                .setSmallIcon(android.R.drawable.ic_menu_edit).setContentTitle(note.title.ifBlank { "Unique Select Notes" })
                .setContentText(note.content.ifBlank { "Pinned note" }).setStyle(NotificationCompat.BigTextStyle().bigText(note.content))
                .setContentIntent(edit).setOngoing(true).setOnlyAlertOnce(true).setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
                .addAction(android.R.drawable.ic_menu_edit, "Edit", edit)
                .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Unpin", unpin)
                .addAction(android.R.drawable.ic_menu_save, "Backup This Note", backup)
                .addAction(android.R.drawable.ic_menu_save, "Backup All", PendingIntent.getActivity(context, (note.id * 3 + 4).toInt(), Intent(context, BackupActivity::class.java), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE))
                .addAction(android.R.drawable.ic_menu_delete, "Remove", remove).build()
            manager.notify(notificationId(note.id), notification)
        }
    }

    fun notificationId(noteId: Long): Int = (FIRST_PINNED_ID + (noteId % 1_000_000L)).toInt()
}
