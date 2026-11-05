package com.unique.select.notes.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "note_folders", indices = [
    Index(value = ["hidden", "archived", "deletedAt", "pinnedToTop", "displayOrder"]),
    Index(value = ["pinnedNotification", "deletedAt"]),
    Index(value = ["name"]),
    Index(value = ["parentFolderId"]),
    Index(value = ["pinnedToTop", "pinnedOrder"])
])
data class NoteFolder(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val pinned: Boolean = false,
    val encrypted: Boolean = false,
    @androidx.room.ColumnInfo(defaultValue = "'PASSWORD'") val authMethod: String = "PASSWORD",
    @androidx.room.ColumnInfo(defaultValue = "0") val pinnedToTop: Boolean = false,
    @androidx.room.ColumnInfo(defaultValue = "0") val pinnedOrder: Int = 0,
    @androidx.room.ColumnInfo(defaultValue = "0") val pinnedNotification: Boolean = false,
    @androidx.room.ColumnInfo(defaultValue = "0") val isDraft: Boolean = false,
    @androidx.room.ColumnInfo(defaultValue = "0") val displayOrder: Int = 0,
    @androidx.room.ColumnInfo(defaultValue = "0") val hidden: Boolean = false,
    @androidx.room.ColumnInfo(defaultValue = "0") val archived: Boolean = false,
    val deletedAt: Long? = null,
    val expiresAt: Long? = null,
    val expireAction: String? = null,
    val passwordHash: String? = null,
    val salt: String? = null,
    @androidx.room.ColumnInfo(defaultValue = "") val biometricWrappedKey: String = "",
    @androidx.room.ColumnInfo(defaultValue = "") val biometricKeyAlias: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val coverImagePath: String? = null,
    val parentFolderId: Long? = null
)
