package com.unique.select.notes.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface FolderDao {
    @Query("SELECT * FROM note_folders WHERE pinnedNotification = 1 AND isDraft = 0")
    suspend fun getNotificationPinnedFolders(): List<NoteFolder>

    @Query("SELECT * FROM note_folders WHERE hidden = 0 AND archived = 0 AND deletedAt IS NULL ORDER BY pinnedToTop DESC, CASE WHEN pinnedOrder > 0 THEN pinnedOrder ELSE 2147483647 END ASC, displayOrder ASC, pinned DESC, name COLLATE NOCASE ASC")
    fun observeAll(): Flow<List<NoteFolder>>

    @Query("SELECT * FROM note_folders WHERE hidden = 1 AND deletedAt IS NULL AND archived = 0 ORDER BY displayOrder ASC, name COLLATE NOCASE ASC")
    fun observeHidden(): Flow<List<NoteFolder>>

    @Query("SELECT * FROM note_folders ORDER BY pinnedToTop DESC, CASE WHEN pinnedOrder > 0 THEN pinnedOrder ELSE 2147483647 END ASC, displayOrder ASC, pinned DESC, name COLLATE NOCASE ASC")
    suspend fun getAll(): List<NoteFolder>

    @Query("SELECT * FROM note_folders WHERE archived = 1 AND deletedAt IS NULL ORDER BY updatedAt DESC")
    fun observeArchived(): Flow<List<NoteFolder>>

    @Query("SELECT * FROM note_folders WHERE deletedAt IS NOT NULL ORDER BY deletedAt DESC")
    fun observeTrash(): Flow<List<NoteFolder>>

    @Query("SELECT * FROM note_folders WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): NoteFolder?

    @Insert
    suspend fun insert(folder: NoteFolder): Long

    @Update
    suspend fun update(folder: NoteFolder)

    @Query("UPDATE note_folders SET displayOrder = :order WHERE id = :id")
    suspend fun setDisplayOrder(id: Long, order: Int)

    @Query("UPDATE note_folders SET pinnedOrder = :order WHERE id = :id")
    suspend fun setPinnedOrder(id: Long, order: Int)

    @Query("UPDATE note_folders SET pinnedToTop = :pinned, pinnedOrder = :order, updatedAt = :now WHERE id = :id")
    suspend fun setPinnedToTop(id: Long, pinned: Boolean, order: Int, now: Long)

    @Query("UPDATE note_folders SET pinnedNotification = :pinned, updatedAt = :now WHERE id = :id")
    suspend fun setPinnedNotification(id: Long, pinned: Boolean, now: Long)

    @Query("UPDATE note_folders SET hidden = :hidden, archived = 0, deletedAt = NULL, isDraft = 0, updatedAt = :now, expiresAt = NULL, expireAction = NULL WHERE id = :id")
    suspend fun setHidden(id: Long, hidden: Boolean, now: Long)

    @Query("UPDATE note_folders SET archived = :archived, isDraft = 0, hidden = 0, deletedAt = NULL, expiresAt = NULL, expireAction = NULL, updatedAt = :now WHERE id = :id")
    suspend fun setArchived(id: Long, archived: Boolean, now: Long)

    @Query("UPDATE note_folders SET deletedAt = :now, isDraft = 0, hidden = 0, archived = 0, expiresAt = NULL, expireAction = NULL, updatedAt = :now WHERE id = :id")
    suspend fun setDeletedAt(id: Long, now: Long)

    @Query("UPDATE note_folders SET deletedAt = NULL, archived = 0, hidden = 0, updatedAt = :now WHERE id = :id")
    suspend fun restore(id: Long, now: Long)

    @Query("UPDATE note_folders SET expiresAt = :at, expireAction = :action, updatedAt = :now WHERE id = :id")
    suspend fun setExpiry(id: Long, at: Long, action: String, now: Long)

    @Query("UPDATE note_folders SET isDraft = 0, hidden = 0, archived = 0, deletedAt = NULL, expiresAt = NULL, expireAction = NULL, updatedAt = :now WHERE id = :id")
    suspend fun markSaved(id: Long, now: Long)

    @Query("UPDATE note_folders SET expiresAt = NULL, expireAction = NULL WHERE expireAction IN ('TRASH', 'DELETE')")
    suspend fun clearDeleteTimers()

    @Delete
    suspend fun delete(folder: NoteFolder)

    @Query("DELETE FROM note_folders")
    suspend fun deleteAll()

    @Query("UPDATE notes SET folderId = NULL, updatedAt = :now WHERE folderId = :folderId")
    suspend fun detachNotes(folderId: Long, now: Long)
}
