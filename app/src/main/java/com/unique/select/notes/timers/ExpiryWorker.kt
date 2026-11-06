package com.unique.select.notes.timers

import android.app.NotificationManager
import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.unique.select.notes.data.NoteRepository
import com.unique.select.notes.data.NotesDatabase
import com.unique.select.notes.notifications.NoteNotifications

class ExpiryWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val id = inputData.getLong("item_id", -1L)
        val type = inputData.getString("item_type") ?: return Result.failure()
        val action = inputData.getString("expire_action") ?: return Result.failure()
        if (id <= 0L || action !in setOf("SAVE", "HIDE", "ARCHIVE", "TRASH", "DELETE")) return Result.failure()

        return try {
            val db = NotesDatabase.get(applicationContext)
            val repo = NoteRepository(db.noteDao(), db.folderDao(), db)
            val now = System.currentTimeMillis()
            when (type) {
                "NOTE" -> {
                    val note = db.noteDao().getById(id) ?: return Result.success()
                    if (note.expiresAt == null || note.expiresAt > now || note.expireAction != action) return Result.success()
                    when (action) {
                        "SAVE" -> repo.markSaved(note)
                        "HIDE" -> repo.hide(note)
                        "ARCHIVE" -> repo.archive(note)
                        "TRASH" -> repo.delete(note)
                        "DELETE" -> repo.permanentlyDelete(note)
                    }
                    if (action != "SAVE") applicationContext.getSystemService(NotificationManager::class.java).let { NoteNotifications.cancelNote(it, id) }
                }
                "FOLDER" -> {
                    val folder = db.folderDao().getById(id) ?: return Result.success()
                    if (folder.expiresAt == null || folder.expiresAt > now || folder.expireAction != action) return Result.success()
                    val allFoldersBefore = db.folderDao().getAll()
                    val affectedFolderIds = mutableSetOf<Long>(id)
                    var changed = true
                    while (changed) {
                        changed = false
                        allFoldersBefore.filter { it.parentFolderId in affectedFolderIds && it.id !in affectedFolderIds }.forEach { if (affectedFolderIds.add(it.id)) changed = true }
                    }
                    val affectedNoteIds = db.noteDao().allForBackup().filter { it.folderId in affectedFolderIds }.map { it.id }
                    when (action) {
                        "SAVE" -> repo.markFolderSaved(folder)
                        "HIDE" -> repo.hideFolder(folder, true)
                        "ARCHIVE" -> repo.archiveFolder(folder)
                        "TRASH" -> repo.moveFolderToTrash(folder)
                        "DELETE" -> repo.permanentlyDeleteFolder(folder)
                    }
                    if (action in setOf("HIDE", "ARCHIVE", "TRASH", "DELETE")) {
                        affectedFolderIds.forEach { folderId ->
                            ExpiryScheduler.cancel(applicationContext, "FOLDER", folderId)
                            applicationContext.getSystemService(NotificationManager::class.java).let { NoteNotifications.cancelFolder(it, folderId) }
                        }
                        affectedNoteIds.forEach { noteId ->
                            ExpiryScheduler.cancel(applicationContext, "NOTE", noteId)
                            applicationContext.getSystemService(NotificationManager::class.java).let { NoteNotifications.cancelNote(it, noteId) }
                        }
                    }
                }
                else -> return Result.failure()
            }
            ExpiryScheduler.cancelTimerNotification(applicationContext, type, id)
            NoteNotifications.refreshPinned(applicationContext, repo)
            Result.success()
        } catch (error: Exception) {
            android.util.Log.e("UniqueSelectNotes", "Expiry worker failed for $type:$id", error)
            Result.retry()
        }
    }
}
