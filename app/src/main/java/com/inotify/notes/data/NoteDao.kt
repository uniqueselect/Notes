package com.inotify.notes.data

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Dao
interface NoteDao {
    @Query("SELECT * FROM notes WHERE deletedAt IS NULL AND hidden = 0 AND archived = 0 ORDER BY pinned DESC, updatedAt DESC")
    fun activeNotes(): Flow<List<Note>>

    @Query("SELECT * FROM notes WHERE deletedAt IS NULL AND hidden = 1 ORDER BY updatedAt DESC")
    fun hiddenNotes(): Flow<List<Note>>

    @Query("SELECT * FROM notes WHERE deletedAt IS NOT NULL ORDER BY deletedAt DESC")
    fun trashNotes(): Flow<List<Note>>

    @Query("SELECT * FROM notes WHERE deletedAt IS NULL AND archived = 1 ORDER BY updatedAt DESC")
    fun archivedNotes(): Flow<List<Note>>

    @Query("SELECT * FROM notes WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): Note?

    @Insert
    suspend fun insert(note: Note): Long

    @Update
    suspend fun update(note: Note)

    @Query("UPDATE notes SET pinned = :pinned, updatedAt = :now WHERE id = :id AND deletedAt IS NULL")
    suspend fun setPinned(id: Long, pinned: Boolean, now: Long)

    @Query("UPDATE notes SET hidden = :hidden, updatedAt = :now WHERE id = :id AND deletedAt IS NULL")
    suspend fun setHidden(id: Long, hidden: Boolean, now: Long)

    @Query("UPDATE notes SET archived = :archived, updatedAt = :now WHERE id = :id AND deletedAt IS NULL")
    suspend fun setArchived(id: Long, archived: Boolean, now: Long)

    @Query("UPDATE notes SET deletedAt = :now, pinned = 0, hidden = 0, archived = 0, updatedAt = :now WHERE id = :id")
    suspend fun moveToTrash(id: Long, now: Long)

    @Query("UPDATE notes SET deletedAt = NULL, updatedAt = :now WHERE id = :id")
    suspend fun restore(id: Long, now: Long)

    @Query("DELETE FROM notes WHERE id = :id")
    suspend fun permanentlyDelete(id: Long)

    @Query("SELECT * FROM notes ORDER BY id ASC")
    suspend fun allForBackup(): List<Note>

    @Query("SELECT EXISTS(SELECT 1 FROM notes WHERE lower(title) = lower(:title) AND content = :content)")
    suspend fun duplicateExists(title: String, content: String): Boolean

    @Insert
    suspend fun insertAll(notes: List<Note>)
}
