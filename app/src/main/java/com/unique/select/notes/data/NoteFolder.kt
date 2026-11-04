package com.unique.select.notes.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "note_folders")
data class NoteFolder(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val pinned: Boolean = false,
    val encrypted: Boolean = false,
    @androidx.room.ColumnInfo(defaultValue = "'PASSWORD'") val authMethod: String = "PASSWORD",
    @androidx.room.ColumnInfo(defaultValue = "0") val pinnedToTop: Boolean = false,
    @androidx.room.ColumnInfo(defaultValue = "0") val isDraft: Boolean = false,
    @androidx.room.ColumnInfo(defaultValue = "0") val displayOrder: Int = 0,
    @androidx.room.ColumnInfo(defaultValue = "0") val hidden: Boolean = false,
    val expiresAt: Long? = null,
    val expireAction: String? = null,
    val passwordHash: String? = null,
    val salt: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)
