package com.unique.select.notes.notifications

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.RemoteInput
import com.unique.select.notes.MainActivity
import com.unique.select.notes.data.NoteRepository
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object NoteNotifications {
    const val CHANNEL = "unique_select_quick_capture"
    const val PINNED_CHANNEL = "unique_select_pinned_notes"
    const val ACTION_UNPIN = "com.unique.select.notes.UNPIN_NOTE"
    const val ACTION_REMOVE = "com.unique.select.notes.REMOVE_NOTE_NOTIFICATION"
    const val ACTION_UNPIN_FOLDER = "com.unique.select.notes.UNPIN_FOLDER_NOTIFICATION"
    const val ACTION_QUICK_CREATE = "com.unique.select.notes.QUICK_CREATE_NOTE"
    const val ACTION_QUICK_TITLE = "com.unique.select.notes.QUICK_TITLE"
    const val ACTION_QUICK_BODY = "com.unique.select.notes.QUICK_BODY"
    const val ACTION_REPOST_QUICK = "com.unique.select.notes.REPOST_QUICK"
    const val ACTION_EDIT_NOTE = "com.unique.select.notes.EDIT_NOTE_INLINE"
    const val ACTION_CREATE_FOLDER = "com.unique.select.notes.CREATE_FOLDER_INLINE"
    const val EXTRA_FOLDER_NAME = "folder_name"
    const val EXTRA_NOTE_ID = "note_id"
    const val EXTRA_FOLDER_ID = "folder_id"
    const val EXTRA_TITLE = "note_title"
    const val EXTRA_BODY = "note_body"
    const val QUICK_ID = 4101
    const val FIRST_PINNED_ID = 4200
    const val FIRST_FOLDER_PINNED_ID = 1_100_000
    const val FOLDER_PINNED_CHANNEL = "unique_select_pinned_folders"

    private fun titleInput() = RemoteInput.Builder(EXTRA_TITLE).setLabel("Title").build()
    private fun bodyInput() = RemoteInput.Builder(EXTRA_BODY).setLabel("Description / Note").build()

    fun show(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= 26) {
            manager.createNotificationChannel(NotificationChannel(CHANNEL, "Quick capture", NotificationManager.IMPORTANCE_LOW).apply { description = "Create notes and start backups." })
            manager.createNotificationChannel(NotificationChannel(PINNED_CHANNEL, "Pinned notes", NotificationManager.IMPORTANCE_DEFAULT).apply { description = "Individual notifications for pinned notes." })
        }
        val open = PendingIntent.getActivity(context, 1, Intent(context, MainActivity::class.java), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val titleEntry = PendingIntent.getBroadcast(context, 20, Intent(context, NoteActionReceiver::class.java).setAction(ACTION_QUICK_TITLE), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE)
        val bodyEntry = PendingIntent.getBroadcast(context, 21, Intent(context, NoteActionReceiver::class.java).setAction(ACTION_QUICK_BODY), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE)
        val backup = PendingIntent.getActivity(context, 3, Intent(context, BackupActivity::class.java), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val deleteAll = PendingIntent.getActivity(context, 5, Intent(context, MainActivity::class.java).putExtra("confirm_delete_all", true), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val newFolder = PendingIntent.getBroadcast(context, 6, Intent(context, NoteActionReceiver::class.java).setAction(ACTION_CREATE_FOLDER), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE)
        val folderInput = RemoteInput.Builder(EXTRA_FOLDER_NAME).setLabel("Folder name").build()
        val sticky = context.getSharedPreferences("unique_select_settings", Context.MODE_PRIVATE).getBoolean("sticky_notification", true)
        val repost = PendingIntent.getBroadcast(context, 22, Intent(context, NoteActionReceiver::class.java).setAction(ACTION_REPOST_QUICK), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val notification = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_menu_edit)
            .setContentTitle("Unique Select Notes")
            .setContentText("Quick capture and backup")
            .setContentIntent(open).setOngoing(sticky).setOnlyAlertOnce(true).setAutoCancel(false).setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setDeleteIntent(if (sticky) repost else null)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .addAction(NotificationCompat.Action.Builder(android.R.drawable.ic_menu_edit, "Note title", titleEntry).addRemoteInput(titleInput()).build())
            .addAction(NotificationCompat.Action.Builder(android.R.drawable.ic_input_add, "Description", bodyEntry).addRemoteInput(bodyInput()).build())
            .addAction(android.R.drawable.ic_menu_save, "Backup All", backup)
            .addAction(android.R.drawable.ic_menu_delete, "Delete All", deleteAll)
            .addAction(NotificationCompat.Action.Builder(android.R.drawable.ic_menu_add, "New Folder", newFolder).addRemoteInput(folderInput).build())
            .setPriority(NotificationCompat.PRIORITY_DEFAULT).build()
        if (sticky) notification.flags = notification.flags or android.app.Notification.FLAG_NO_CLEAR or android.app.Notification.FLAG_ONGOING_EVENT
        manager.notify(QUICK_ID, notification)
    }

    suspend fun refreshPinned(context: Context, repo: NoteRepository) {
        val manager = context.getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= 26) manager.createNotificationChannel(NotificationChannel(PINNED_CHANNEL, "Pinned notes", NotificationManager.IMPORTANCE_DEFAULT))
        val allNotes = repo.allForBackup()
        val visibleFolderIds = repo.allFolders().filter { it.deletedAt == null && !it.hidden && !it.archived }.map { it.id }.toSet()
        val pinned = allNotes.filter { it.pinned && it.deletedAt == null && !it.hidden && !it.archived && (it.folderId == null || it.folderId in visibleFolderIds) }
        val activeIds = pinned.map { it.id }.toSet()
        allNotes.filter { it.id !in activeIds }.forEach { manager.cancel(notificationId(it.id)) }
        pinned.forEach { note ->
            val edit = PendingIntent.getBroadcast(context, (note.id * 7 + 1).toInt(), Intent(context, NoteActionReceiver::class.java).setAction(ACTION_EDIT_NOTE).putExtra(EXTRA_NOTE_ID, note.id), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE)
            val backup = PendingIntent.getActivity(context, (note.id * 7 + 2).toInt(), Intent(context, BackupActivity::class.java).putExtra(EXTRA_NOTE_ID, note.id), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            val unpin = PendingIntent.getBroadcast(context, (note.id * 7 + 3).toInt(), Intent(context, NoteActionReceiver::class.java).setAction(ACTION_UNPIN).putExtra(EXTRA_NOTE_ID, note.id), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            val remove = PendingIntent.getBroadcast(context, (note.id * 7 + 4).toInt(), Intent(context, NoteActionReceiver::class.java).setAction(ACTION_REMOVE).putExtra(EXTRA_NOTE_ID, note.id), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            val backupAll = PendingIntent.getActivity(context, (note.id * 7 + 5).toInt(), Intent(context, BackupActivity::class.java), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            val editTitle = PendingIntent.getBroadcast(context, (note.id * 11 + 1).toInt(), Intent(context, NoteActionReceiver::class.java).setAction(ACTION_QUICK_TITLE).putExtra(EXTRA_NOTE_ID, note.id), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE)
            val editBody = PendingIntent.getBroadcast(context, (note.id * 11 + 2).toInt(), Intent(context, NoteActionReceiver::class.java).setAction(ACTION_QUICK_BODY).putExtra(EXTRA_NOTE_ID, note.id), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE)
            val editActions = if (note.encrypted || note.isProtected) {
                val openApp = PendingIntent.getActivity(context, (note.id * 7 + 8).toInt(), Intent(context, MainActivity::class.java), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
                listOf(NotificationCompat.Action.Builder(android.R.drawable.ic_menu_edit, "Unlock to Edit", openApp).build())
            } else listOf(
                NotificationCompat.Action.Builder(android.R.drawable.ic_menu_edit, "Title", editTitle).addRemoteInput(titleInput()).build(),
                NotificationCompat.Action.Builder(android.R.drawable.ic_menu_edit, "Description", editBody).addRemoteInput(bodyInput()).build()
            )
            val timePrefs = context.getSharedPreferences("unique_select_settings", Context.MODE_PRIVATE)
            val timePattern = if (timePrefs.getString("time_format", "12") == "24") "dd MMM yyyy, HH:mm:ss.SSS" else "dd MMM yyyy, hh:mm:ss.SSS a"
            val stamp = SimpleDateFormat(timePattern, Locale.getDefault()).apply { timeZone = java.util.TimeZone.getTimeZone(timePrefs.getString("time_zone", java.util.TimeZone.getDefault().id)) }.format(Date(note.updatedAt))
            val protected = note.encrypted || note.isProtected
            val safeTitle = if (protected) "Protected note" else note.title.ifBlank { "Unique Select Notes" }
            val safeBody = if (protected) "Open Unique Select Notes and unlock this note or its folder." else note.content.ifBlank { "Pinned note" }
            val notification = NotificationCompat.Builder(context, PINNED_CHANNEL)
                .setSmallIcon(android.R.drawable.ic_menu_edit)
                .setContentTitle(safeTitle)
                .setContentText("$safeBody · $stamp")
                .setStyle(NotificationCompat.BigTextStyle().bigText("$safeBody\n\nUpdated: $stamp"))
                .setContentIntent(PendingIntent.getActivity(context, (note.id * 7 + 6).toInt(), Intent(context, MainActivity::class.java), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE))
                .setOngoing(true).setOnlyAlertOnce(true).setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
                .apply { editActions.forEach { addAction(it) } }
                .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Unpin", unpin)
                .addAction(android.R.drawable.ic_menu_save, "Backup This Note", backup)
                .addAction(android.R.drawable.ic_menu_save, "Backup All", backupAll)
                .addAction(android.R.drawable.ic_menu_delete, "Remove", remove)
                .build()
            manager.notify(notificationId(note.id), notification)
        }

        if (Build.VERSION.SDK_INT >= 26) manager.createNotificationChannel(NotificationChannel(FOLDER_PINNED_CHANNEL, "Pinned folders", NotificationManager.IMPORTANCE_LOW).apply { description = "Persistent notifications for pinned folders." })
        val allFolders = repo.allFolders()
        val pinnedFolders = allFolders.filter { it.pinnedNotification && it.deletedAt == null && !it.hidden && !it.archived }
        val activeFolderIds = pinnedFolders.map { it.id }.toSet()
        allFolders.filter { it.id !in activeFolderIds }.forEach { manager.cancel(folderNotificationId(it.id)) }
        val allItems = repo.allForBackup()
        pinnedFolders.forEach { folder ->
            val unpin = PendingIntent.getBroadcast(context, (folder.id % 1_000_000L).toInt() + 31, Intent(context, NoteActionReceiver::class.java).setAction(ACTION_UNPIN_FOLDER).putExtra(EXTRA_FOLDER_ID, folder.id), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            val open = PendingIntent.getActivity(context, (folder.id % 1_000_000L).toInt() + 32, Intent(context, MainActivity::class.java), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            val count = allItems.count { it.folderId == folder.id && it.deletedAt == null }
            val title = if (folder.encrypted) "Protected folder" else folder.name
            val body = if (folder.encrypted) "Unlock Unique Select Notes to view this folder · $count items" else "$count items · Pinned folder"
            val notification = NotificationCompat.Builder(context, FOLDER_PINNED_CHANNEL)
                .setSmallIcon(android.R.drawable.ic_menu_agenda)
                .setContentTitle(title)
                .setContentText(body)
                .setContentIntent(open)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
                .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Unpin", unpin)
                .build()
            manager.notify(folderNotificationId(folder.id), notification)
        }
    }

    fun notificationId(noteId: Long): Int = (FIRST_PINNED_ID + (noteId % 1_000_000L)).toInt()
    fun folderNotificationId(folderId: Long): Int = (FIRST_FOLDER_PINNED_ID + (folderId % 1_000_000L)).toInt()
}
