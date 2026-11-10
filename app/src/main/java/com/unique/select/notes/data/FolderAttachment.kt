package com.unique.select.notes.data

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "folder_attachments", indices = [Index(value = ["folderId", "createdAt"])])
data class FolderAttachment(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val folderId: Long,
    val name: String,
    val mimeType: String,
    val path: String,
    val sizeBytes: Long,
    val createdAt: Long = System.currentTimeMillis()
)

@Dao
interface FolderAttachmentDao {
    @Query("SELECT * FROM folder_attachments ORDER BY createdAt DESC, id DESC")
    fun observeAll(): Flow<List<FolderAttachment>>

    @Query("SELECT * FROM folder_attachments WHERE folderId = :folderId ORDER BY createdAt DESC, id DESC")
    suspend fun getForFolder(folderId: Long): List<FolderAttachment>

    @Insert
    suspend fun insert(attachment: FolderAttachment): Long

    @Query("DELETE FROM folder_attachments WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("DELETE FROM folder_attachments WHERE folderId = :folderId")
    suspend fun deleteForFolder(folderId: Long)

    @Query("UPDATE folder_attachments SET folderId = :newFolderId WHERE id IN (:ids)")
    suspend fun moveToFolder(ids: List<Long>, newFolderId: Long)

}
