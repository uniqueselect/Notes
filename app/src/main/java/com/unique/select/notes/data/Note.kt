package com.unique.select.notes.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "notes", indices = [Index("folderId")])
data class Note(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String = "",
    val content: String,
    val pinned: Boolean = false,
    @androidx.room.ColumnInfo(defaultValue = "0") val pinnedToTop: Boolean = false,
    val hidden: Boolean = false,
    val archived: Boolean = false,
    val deletedAt: Long? = null,
    val color: Long = 0,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val folderId: Long? = null,
    @androidx.room.ColumnInfo(defaultValue = "0") val encrypted: Boolean = false,
    @androidx.room.ColumnInfo(defaultValue = "0") val isDraft: Boolean = false,
    @androidx.room.ColumnInfo(defaultValue = "0") val displayOrder: Int = 0,
    val expiresAt: Long? = null,
    val expireAction: String? = null
)
