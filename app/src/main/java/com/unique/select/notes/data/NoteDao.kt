package com.unique.select.notes.data

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Dao
interface NoteDao {
    @Query("SELECT * FROM notes WHERE deletedAt IS NULL AND hidden = 0 AND archived = 0 ORDER BY pinnedToTop DESC, displayOrder ASC, createdAt DESC, id DESC")
    fun activeNotes(): Flow<List<Note>>

    @Query("SELECT * FROM notes WHERE deletedAt IS NULL AND hidden = 1 ORDER BY updatedAt DESC")
    fun hiddenNotes(): Flow<List<Note>>

    @Query("SELECT * FROM notes WHERE deletedAt IS NOT NULL ORDER BY deletedAt DESC")
    fun trashNotes(): Flow<List<Note>>

    @Query("SELECT * FROM notes WHERE deletedAt IS NULL AND archived = 1 ORDER BY updatedAt DESC")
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

    @Query("UPDATE notes SET pinned = :pinned, updatedAt = :now WHERE id = :id AND deletedAt IS NULL")
    suspend fun setPinned(id: Long, pinned: Boolean, now: Long)

    @Query("UPDATE notes SET pinnedToTop = :pinned, updatedAt = :now WHERE id = :id AND deletedAt IS NULL")
    suspend fun setPinnedToTop(id: Long, pinned: Boolean, now: Long)

    @Query("UPDATE notes SET displayOrder = :order WHERE id = :id")
    suspend fun setDisplayOrder(id: Long, order: Int)

    @Query("UPDATE notes SET hidden = :hidden, updatedAt = :now, expiresAt = NULL, expireAction = NULL WHERE id = :id AND deletedAt IS NULL")
    suspend fun setHidden(id: Long, hidden: Boolean, now: Long)

    @Query("UPDATE notes SET expiresAt = :at, expireAction = :action, updatedAt = :now WHERE id = :id")
    suspend fun setExpiry(id: Long, at: Long, action: String, now: Long)

    @Query("UPDATE notes SET archived = :archived, updatedAt = :now WHERE id = :id AND deletedAt IS NULL")
    suspend fun setArchived(id: Long, archived: Boolean, now: Long)

    @Query("UPDATE notes SET deletedAt = :now, pinned = 0, hidden = 0, archived = 0, expiresAt = NULL, expireAction = NULL, updatedAt = :now WHERE id = :id")
    suspend fun moveToTrash(id: Long, now: Long)

    @Query("UPDATE notes SET deletedAt = NULL, updatedAt = :now WHERE id = :id")
    suspend fun restore(id: Long, now: Long)

    @Query("DELETE FROM notes WHERE id = :id")
    suspend fun permanentlyDelete(id: Long)

    @Query("UPDATE notes SET folderId = :folderId, updatedAt = :now WHERE id IN (:ids)")
    suspend fun moveToFolder(ids: List<Long>, folderId: Long?, now: Long)

    @Query("DELETE FROM notes WHERE folderId = :folderId")
    suspend fun deleteFolderNotes(folderId: Long)

    @Query("DELETE FROM notes")
    suspend fun deleteAll()

    @Query("UPDATE notes SET expiresAt = NULL, expireAction = NULL WHERE expireAction = 'DELETE'")
    suspend fun clearDeleteTimers()

    @Query("SELECT * FROM notes ORDER BY id ASC")
    suspend fun allForBackup(): List<Note>

    @Query("SELECT EXISTS(SELECT 1 FROM notes WHERE deletedAt IS NULL AND lower(title) = lower(:title) AND content = :content)")
    suspend fun duplicateExists(title: String, content: String): Boolean

    @Insert
    suspend fun insertAll(notes: List<Note>)
}
