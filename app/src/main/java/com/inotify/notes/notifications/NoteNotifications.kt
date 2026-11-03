package com.inotify.notes.notifications

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.RemoteInput
import com.inotify.notes.MainActivity
import com.inotify.notes.R

object NoteNotifications {
    const val CHANNEL = "inotify_quick_capture"
    const val KEY_TEXT = "inotify_note_text"
    const val ACTION_SAVE = "com.inotify.notes.SAVE_QUICK_NOTE"
    const val ACTION_BACKUP = "com.inotify.notes.CREATE_BACKUP"
    const val NOTIFICATION_ID = 4101

    fun show(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= 26) {
            manager.createNotificationChannel(NotificationChannel(
                CHANNEL, "Quick capture", NotificationManager.IMPORTANCE_DEFAULT
            ).apply { description = "Create notes and back up your notes from notifications." })
        }
        val open = PendingIntent.getActivity(
            context, 1, Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val saveIntent = PendingIntent.getBroadcast(
            context, 2, Intent(context, NoteActionReceiver::class.java).setAction(ACTION_SAVE),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
        )
        val input = RemoteInput.Builder(KEY_TEXT).setLabel("Write a note…").build()
        val save = NotificationCompat.Action.Builder(
            android.R.drawable.ic_menu_save, "Save note", saveIntent
        ).addRemoteInput(input).setAllowGeneratedReplies(false).build()

        val backupIntent = PendingIntent.getBroadcast(
            context, 3, Intent(context, NoteActionReceiver::class.java).setAction(ACTION_BACKUP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val backup = NotificationCompat.Action.Builder(
            android.R.drawable.ic_menu_save, "Back up", backupIntent
        ).build()

        val notification = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_menu_edit)
            .setContentTitle("iNotify · Quick capture")
            .setContentText("Add a note or create a backup without opening the app.")
            .setContentIntent(open).setOngoing(true).setOnlyAlertOnce(true)
            .addAction(save).addAction(backup)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .build()
        manager.notify(NOTIFICATION_ID, notification)
    }
}
