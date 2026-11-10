package com.unique.select.notes.notifications

import com.unique.select.notes.RichNoteContent

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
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
        val backup = PendingIntent.getActivity(context, 3, Intent(context, BackupActivity::class.java).setData(Uri.parse("unique-select://quick/backup")).putExtra("protected_default", false), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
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
        val prefs = context.getSharedPreferences("unique_select_settings", Context.MODE_PRIVATE)
        if (!prefs.getBoolean("tagged_pin_notifications_v17", false)) {
            // One-time cleanup of integer-ID notifications from earlier releases.
            repo.allForBackup().forEach { manager.cancel(notificationId(it.id)) }
            repo.allFolders().forEach { manager.cancel(folderNotificationId(it.id)) }
            prefs.edit().putBoolean("tagged_pin_notifications_v17", true).apply()
        }
        val pinned = repo.pinnedNotes()
        val activeNoteTags = pinned.map { "unique-select-note-${it.id}" }.toSet()
        manager.activeNotifications.orEmpty().filter { it.tag?.startsWith("unique-select-note-") == true && it.tag !in activeNoteTags }.forEach { manager.cancel(it.tag, it.id) }
        pinned.forEach { note ->
            val protected = note.encrypted || note.isProtected
            fun noteIntent(action: String, target: Class<*>, suffix: String, mutable: Boolean = false, extra: String = EXTRA_NOTE_ID): PendingIntent {
                val intent = Intent(context, target).setAction(action).setData(Uri.parse("unique-select://note/${note.id}/$suffix")).putExtra(extra, note.id).putExtra("protected_default", protected)
                val flags = PendingIntent.FLAG_UPDATE_CURRENT or if (mutable) PendingIntent.FLAG_MUTABLE else PendingIntent.FLAG_IMMUTABLE
                return if (target == BackupActivity::class.java || target == MainActivity::class.java) PendingIntent.getActivity(context, 0, intent, flags) else PendingIntent.getBroadcast(context, 0, intent, flags)
            }
            val backup = noteIntent("unique-select-backup", BackupActivity::class.java, "backup")
            val unpin = noteIntent(ACTION_UNPIN, NoteActionReceiver::class.java, "unpin")
            val remove = noteIntent(ACTION_REMOVE, NoteActionReceiver::class.java, "remove")
            val backupAll = PendingIntent.getActivity(context, 0, Intent(context, BackupActivity::class.java).setData(Uri.parse("unique-select://note/${note.id}/backup-all")), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            val editTitle = noteIntent(ACTION_QUICK_TITLE, NoteActionReceiver::class.java, "title", true)
            val editBody = noteIntent(ACTION_QUICK_BODY, NoteActionReceiver::class.java, "body", true)
            val editActions = if (note.encrypted || note.isProtected) {
                val openApp = PendingIntent.getActivity(context, 0, Intent(context, MainActivity::class.java).setData(Uri.parse("unique-select://note/${note.id}/open")), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
                listOf(NotificationCompat.Action.Builder(android.R.drawable.ic_menu_edit, "Unlock to Edit", openApp).build())
            } else listOf(
                NotificationCompat.Action.Builder(android.R.drawable.ic_menu_edit, "Title", editTitle).addRemoteInput(titleInput()).build(),
                NotificationCompat.Action.Builder(android.R.drawable.ic_menu_edit, "Description", editBody).addRemoteInput(bodyInput()).build()
            )
            val timePrefs = context.getSharedPreferences("unique_select_settings", Context.MODE_PRIVATE)
            val timePattern = if (timePrefs.getString("time_format", "12") == "24") "EEE, dd MMM yyyy · HH:mm:ss.SSS" else "EEEE, dd MMM yyyy · hh:mm:ss.SSS a"
            val stamp = SimpleDateFormat(timePattern, Locale.getDefault()).apply { timeZone = java.util.TimeZone.getTimeZone(timePrefs.getString("time_zone", java.util.TimeZone.getDefault().id)) }.format(Date(note.updatedAt))
            val locationLabel = when { note.deletedAt != null -> "Trash"; note.archived -> "Archive"; note.hidden -> "Hidden"; else -> "Notes" }
            val safeTitle = if (protected) "Protected note · $locationLabel" else "${note.title.ifBlank { "Unique Select Notes" }} · $locationLabel"
            val now = System.currentTimeMillis()
            val hasActiveCountdown = note.expiresAt != null && note.expiresAt > now
            val timerLabel = note.expiresAt?.let { expiry ->
                val timerStamp = SimpleDateFormat(if (timePrefs.getString("time_format", "12") == "24") "EEE, dd MMM yyyy · HH:mm" else "EEEE, dd MMM yyyy · hh:mm a", Locale.getDefault()).apply { timeZone = java.util.TimeZone.getTimeZone(timePrefs.getString("time_zone", java.util.TimeZone.getDefault().id)) }.format(Date(expiry))
                val prefix = if (hasActiveCountdown) "⏳ Timer" else "Timer"
                "$prefix: ${note.expireAction?.lowercase(Locale.ROOT)} · $timerStamp"
            }
            val safeBody = if (protected) "Open Unique Select Notes and unlock this note or its folder." else RichNoteContent.plainText(note.content).ifBlank { "Pinned note" }
            val notificationText = listOf(safeBody, timerLabel, "Updated: $stamp").filterNotNull().joinToString(" · ")
            val notificationBuilder = NotificationCompat.Builder(context, PINNED_CHANNEL)
                .setSmallIcon(android.R.drawable.ic_menu_edit)
                .setContentTitle(safeTitle)
                .setContentText(notificationText)
                .setStyle(NotificationCompat.BigTextStyle().bigText(notificationText.replace(" · ", "\n")))
                .setContentIntent(PendingIntent.getActivity(context, 0, Intent(context, MainActivity::class.java).setData(Uri.parse("unique-select://note/${note.id}/content")), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE))
                .setOngoing(true).setOnlyAlertOnce(true).setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
                .apply { editActions.forEach { addAction(it) } }
                .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Unpin", unpin)
                .addAction(android.R.drawable.ic_menu_save, "Backup This Note", backup)
                .addAction(android.R.drawable.ic_menu_save, "Backup All", backupAll)
                .addAction(android.R.drawable.ic_menu_delete, "Remove", remove)

            if (hasActiveCountdown) {
                notificationBuilder
                    .setWhen(note.expiresAt!!)
                    .setUsesChronometer(true)
                    .setChronometerCountDown(true)
                    .setShowWhen(true)
            }
            val notification = notificationBuilder.build()
            manager.notify("unique-select-note-${note.id}", 0, notification)
        }

        if (Build.VERSION.SDK_INT >= 26) manager.createNotificationChannel(NotificationChannel(FOLDER_PINNED_CHANNEL, "Pinned folders", NotificationManager.IMPORTANCE_LOW).apply { description = "Persistent notifications for pinned folders." })
        val pinnedFolders = repo.pinnedNotificationFolders()
        val activeFolderTags = pinnedFolders.map { "unique-select-folder-${it.id}" }.toSet()
        manager.activeNotifications.orEmpty().filter { it.tag?.startsWith("unique-select-folder-") == true && it.tag !in activeFolderTags }.forEach { manager.cancel(it.tag, it.id) }
        pinnedFolders.forEach { folder ->
            val unpin = PendingIntent.getBroadcast(context, 0, Intent(context, NoteActionReceiver::class.java).setAction(ACTION_UNPIN_FOLDER).setData(Uri.parse("unique-select://folder/${folder.id}/unpin")).putExtra(EXTRA_FOLDER_ID, folder.id), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            val open = PendingIntent.getActivity(context, 0, Intent(context, MainActivity::class.java).setData(Uri.parse("unique-select://folder/${folder.id}/open")), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            val count = repo.countNotesInFolder(folder.id)
            val locationLabel = when { folder.deletedAt != null -> "Trash"; folder.archived -> "Archive"; folder.hidden -> "Hidden"; else -> "Folders" }
            val title = if (folder.encrypted) "Protected folder · $locationLabel" else "${folder.name} · $locationLabel"
            val timePrefs = context.getSharedPreferences("unique_select_settings", Context.MODE_PRIVATE)
            val now = System.currentTimeMillis()
            val hasActiveCountdown = folder.expiresAt != null && folder.expiresAt > now
            val timerLabel = folder.expiresAt?.let { expiry ->
                val timerStamp = SimpleDateFormat(if (timePrefs.getString("time_format", "12") == "24") "EEE, dd MMM yyyy · HH:mm" else "EEEE, dd MMM yyyy · hh:mm a", Locale.getDefault()).apply { timeZone = java.util.TimeZone.getTimeZone(timePrefs.getString("time_zone", java.util.TimeZone.getDefault().id)) }.format(Date(expiry))
                val prefix = if (hasActiveCountdown) "⏳ Timer" else "Timer"
                "$prefix: ${folder.expireAction?.lowercase(Locale.ROOT)} · $timerStamp"
            }
            val body = if (folder.encrypted) "Unlock Unique Select Notes to view this folder · $count items" else "$count items · Pinned folder"
            val notificationBuilder = NotificationCompat.Builder(context, FOLDER_PINNED_CHANNEL)
                .setSmallIcon(android.R.drawable.ic_menu_agenda)
                .setContentTitle(title)
                .setContentText(listOf(body, timerLabel).filterNotNull().joinToString(" · "))
                .setStyle(NotificationCompat.BigTextStyle().bigText(listOf(body, timerLabel).filterNotNull().joinToString("\n")))
                .setContentIntent(open)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
                .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Unpin", unpin)

            if (hasActiveCountdown) {
                notificationBuilder
                    .setWhen(folder.expiresAt!!)
                    .setUsesChronometer(true)
                    .setChronometerCountDown(true)
                    .setShowWhen(true)
            }
            val notification = notificationBuilder.build()
            manager.notify("unique-select-folder-${folder.id}", 0, notification)
        }
    }

    fun cancelNote(manager: NotificationManager, noteId: Long) = manager.cancel("unique-select-note-$noteId", 0)
    fun cancelFolder(manager: NotificationManager, folderId: Long) = manager.cancel("unique-select-folder-$folderId", 0)

    // Retained for compatibility with older call sites; new notifications use collision-free tags.
    fun notificationId(noteId: Long): Int = (FIRST_PINNED_ID + (noteId % 1_000_000L)).toInt()
    fun folderNotificationId(folderId: Long): Int = (FIRST_FOLDER_PINNED_ID + (folderId % 1_000_000L)).toInt()
}
