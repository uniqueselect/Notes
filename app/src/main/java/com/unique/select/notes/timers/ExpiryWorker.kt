package com.unique.select.notes.timers

import android.app.NotificationManager
import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.unique.select.notes.data.NotesDatabase
import com.unique.select.notes.notifications.NoteNotifications

class ExpiryWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val id = inputData.getLong("item_id", -1L)
        val type = inputData.getString("item_type") ?: return Result.failure()
        val action = inputData.getString("expire_action") ?: return Result.failure()
        if (id <= 0L || action !in setOf("HIDE", "DELETE")) return Result.failure()

        return try {
            val db = NotesDatabase.get(applicationContext)
            val now = System.currentTimeMillis()
            when (type) {
                "NOTE" -> {
                    val note = db.noteDao().getById(id) ?: return Result.success()
                    if (note.expiresAt == null || note.expiresAt > now || note.expireAction != action) return Result.success()
                    if (action == "HIDE") db.noteDao().setHidden(id, true, now) else db.noteDao().moveToTrash(id, now)
                    applicationContext.getSystemService(NotificationManager::class.java).cancel(NoteNotifications.notificationId(id))
                }
                "FOLDER" -> {
                    val folder = db.folderDao().getById(id) ?: return Result.success()
                    if (folder.expiresAt == null || folder.expiresAt > now || folder.expireAction != action) return Result.success()
                    if (action == "HIDE") {
                        db.folderDao().setHidden(id, true, now)
                    } else {
                        db.noteDao().allForBackup().filter { it.folderId == id }.forEach { note ->
                            applicationContext.getSystemService(NotificationManager::class.java).cancel(NoteNotifications.notificationId(note.id))
                        }
                        db.noteDao().deleteFolderNotes(id)
                        db.folderDao().delete(folder)
                    }
                }
                else -> return Result.failure()
            }
            Result.success()
        } catch (error: Exception) {
            android.util.Log.e("UniqueSelectNotes", "Expiry worker failed for $type:$id", error)
            Result.retry()
        }
    }
}
