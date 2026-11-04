package com.unique.select.notes.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface FolderDao {
    @Query("SELECT * FROM note_folders ORDER BY pinned DESC, name COLLATE NOCASE ASC")
    fun observeAll(): Flow<List<NoteFolder>>

    @Query("SELECT * FROM note_folders ORDER BY pinned DESC, name COLLATE NOCASE ASC")
    suspend fun getAll(): List<NoteFolder>

    @Query("SELECT * FROM note_folders WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): NoteFolder?

    @Insert
    suspend fun insert(folder: NoteFolder): Long

    @Update
    suspend fun update(folder: NoteFolder)

    @Delete
    suspend fun delete(folder: NoteFolder)

    @Query("DELETE FROM note_folders")
    suspend fun deleteAll()

    @Query("UPDATE notes SET folderId = NULL, updatedAt = :now WHERE folderId = :folderId")
    suspend fun detachNotes(folderId: Long, now: Long)
}
