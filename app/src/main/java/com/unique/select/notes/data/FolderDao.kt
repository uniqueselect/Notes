package com.unique.select.notes.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface FolderDao {
    @Query("SELECT * FROM note_folders WHERE hidden = 0 ORDER BY pinnedToTop DESC, displayOrder ASC, pinned DESC, name COLLATE NOCASE ASC")
    fun observeAll(): Flow<List<NoteFolder>>

    @Query("SELECT * FROM note_folders WHERE hidden = 1 ORDER BY displayOrder ASC, name COLLATE NOCASE ASC")
    fun observeHidden(): Flow<List<NoteFolder>>

    @Query("SELECT * FROM note_folders ORDER BY pinnedToTop DESC, displayOrder ASC, pinned DESC, name COLLATE NOCASE ASC")
    suspend fun getAll(): List<NoteFolder>

    @Query("SELECT * FROM note_folders WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): NoteFolder?

    @Insert
    suspend fun insert(folder: NoteFolder): Long

    @Update
    suspend fun update(folder: NoteFolder)

    @Query("UPDATE note_folders SET displayOrder = :order WHERE id = :id")
    suspend fun setDisplayOrder(id: Long, order: Int)

    @Query("UPDATE note_folders SET hidden = :hidden, updatedAt = :now, expiresAt = NULL, expireAction = NULL WHERE id = :id")
    suspend fun setHidden(id: Long, hidden: Boolean, now: Long)

    @Query("UPDATE note_folders SET expiresAt = :at, expireAction = :action, updatedAt = :now WHERE id = :id")
    suspend fun setExpiry(id: Long, at: Long, action: String, now: Long)

    @Query("UPDATE note_folders SET expiresAt = NULL, expireAction = NULL WHERE expireAction = 'DELETE'")
    suspend fun clearDeleteTimers()

    @Delete
    suspend fun delete(folder: NoteFolder)

    @Query("DELETE FROM note_folders")
    suspend fun deleteAll()

    @Query("UPDATE notes SET folderId = NULL, updatedAt = :now WHERE folderId = :folderId")
    suspend fun detachNotes(folderId: Long, now: Long)
}
