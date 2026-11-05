package com.unique.select.notes.data

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Dao
interface NoteDao {
    @Query("SELECT * FROM notes WHERE pinned = 1 AND isDraft = 0")
    suspend fun getPinnedNotes(): List<Note>

    @Query("SELECT COUNT(*) FROM notes WHERE folderId = :folderId")
    suspend fun countForFolder(folderId: Long): Int

    @Query("SELECT * FROM notes WHERE deletedAt IS NULL AND hidden = 0 AND archived = 0 AND (folderId IS NULL OR folderId NOT IN (SELECT id FROM note_folders WHERE hidden = 1 OR archived = 1 OR deletedAt IS NOT NULL)) ORDER BY pinnedToTop DESC, CASE WHEN pinnedOrder > 0 THEN pinnedOrder ELSE 2147483647 END ASC, displayOrder ASC, createdAt DESC, id DESC")
    fun activeNotes(): Flow<List<Note>>

    @Query("SELECT * FROM notes WHERE deletedAt IS NULL AND (hidden = 1 OR folderId IN (SELECT id FROM note_folders WHERE hidden = 1)) AND (folderId IS NULL OR folderId NOT IN (SELECT id FROM note_folders WHERE archived = 1 OR deletedAt IS NOT NULL)) ORDER BY updatedAt DESC")
    fun hiddenNotes(): Flow<List<Note>>

    @Query("SELECT * FROM notes WHERE deletedAt IS NOT NULL OR folderId IN (SELECT id FROM note_folders WHERE deletedAt IS NOT NULL) ORDER BY COALESCE(deletedAt, updatedAt) DESC")
    fun trashNotes(): Flow<List<Note>>

    @Query("SELECT * FROM notes WHERE deletedAt IS NULL AND (archived = 1 OR folderId IN (SELECT id FROM note_folders WHERE archived = 1)) AND (folderId IS NULL OR folderId NOT IN (SELECT id FROM note_folders WHERE hidden = 1 OR deletedAt IS NOT NULL)) ORDER BY updatedAt DESC")
    fun archivedNotes(): Flow<List<Note>>

    @Query("SELECT * FROM notes WHERE folderId = :folderId AND deletedAt IS NULL ORDER BY updatedAt DESC, id DESC")
    fun notesInFolder(folderId: Long): Flow<List<Note>>

    @Query("SELECT * FROM notes WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): Note?

    @Insert
    suspend fun insert(note: Note): Long

    @Query("UPDATE notes SET isDraft = :isDraft, updatedAt = :now WHERE id = :id")
    suspend fun setDraft(id: Long, isDraft: Boolean, now: Long)

    @Update
    suspend fun update(note: Note)

    @Query("UPDATE notes SET pinned = :pinned, updatedAt = :now WHERE id = :id")
    suspend fun setPinned(id: Long, pinned: Boolean, now: Long)

    @Query("UPDATE notes SET pinnedToTop = :pinned, pinnedOrder = :order, updatedAt = :now WHERE id = :id")
    suspend fun setPinnedToTop(id: Long, pinned: Boolean, order: Int, now: Long)

    @Query("UPDATE notes SET pinnedOrder = :order WHERE id = :id")
    suspend fun setPinnedOrder(id: Long, order: Int)

    @Query("UPDATE notes SET displayOrder = :order WHERE id = :id")
    suspend fun setDisplayOrder(id: Long, order: Int)

    @Query("UPDATE notes SET hidden = :hidden, archived = 0, deletedAt = NULL, isDraft = 0, updatedAt = :now, expiresAt = NULL, expireAction = NULL WHERE id = :id")
    suspend fun setHidden(id: Long, hidden: Boolean, now: Long)

    @Query("UPDATE notes SET expiresAt = :at, expireAction = :action, updatedAt = :now WHERE id = :id")
    suspend fun setExpiry(id: Long, at: Long, action: String, now: Long)

    @Query("UPDATE notes SET archived = :archived, hidden = 0, deletedAt = NULL, isDraft = 0, expiresAt = NULL, expireAction = NULL, updatedAt = :now WHERE id = :id")
    suspend fun setArchived(id: Long, archived: Boolean, now: Long)

    @Query("UPDATE notes SET deletedAt = :now, isDraft = 0, pinned = 0, hidden = 0, archived = 0, expiresAt = NULL, expireAction = NULL, updatedAt = :now WHERE id = :id")
    suspend fun moveToTrash(id: Long, now: Long)

    @Query("UPDATE notes SET deletedAt = NULL, hidden = 0, archived = 0, expiresAt = NULL, expireAction = NULL, updatedAt = :now WHERE id = :id")
    suspend fun restore(id: Long, now: Long)

    @Query("UPDATE notes SET deletedAt = NULL, hidden = 0, archived = 1, expiresAt = NULL, expireAction = NULL, updatedAt = :now WHERE id = :id")
    suspend fun restoreToArchive(id: Long, now: Long)

    @Query("DELETE FROM notes WHERE id = :id")
    suspend fun permanentlyDelete(id: Long)

    @Query("UPDATE notes SET isDraft = 0, hidden = 0, archived = 0, deletedAt = NULL, expiresAt = NULL, expireAction = NULL, updatedAt = :now WHERE id = :id")
    suspend fun markSaved(id: Long, now: Long)

    @Query("UPDATE notes SET folderId = :folderId, updatedAt = :now WHERE id IN (:ids)")
    suspend fun moveToFolder(ids: List<Long>, folderId: Long?, now: Long)

    @Query("DELETE FROM notes WHERE folderId = :folderId")
    suspend fun deleteFolderNotes(folderId: Long)

    @Query("DELETE FROM notes")
    suspend fun deleteAll()

    @Query("UPDATE notes SET expiresAt = NULL, expireAction = NULL WHERE expireAction IN ('TRASH', 'DELETE')")
    suspend fun clearDeleteTimers()

    @Query("SELECT * FROM notes ORDER BY id ASC")
    suspend fun allForBackup(): List<Note>

    @Query("SELECT EXISTS(SELECT 1 FROM notes WHERE deletedAt IS NULL AND lower(title) = lower(:title) AND content = :content)")
    suspend fun duplicateExists(title: String, content: String): Boolean

    @Insert
    suspend fun insertAll(notes: List<Note>)
}
