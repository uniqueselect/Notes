package com.unique.select.notes.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "notes", indices = [
    Index("folderId"),
    Index(value = ["deletedAt", "hidden", "archived", "pinnedToTop", "displayOrder", "createdAt"]),
    Index(value = ["folderId", "deletedAt"]),
    Index(value = ["isProtected", "isDraft", "deletedAt"]),
    Index(value = ["pinnedToTop", "pinnedOrder"])
])
data class Note(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String = "",
    val content: String,
    val pinned: Boolean = false,
    @androidx.room.ColumnInfo(defaultValue = "0") val pinnedToTop: Boolean = false,
    @androidx.room.ColumnInfo(defaultValue = "0") val pinnedOrder: Int = 0,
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
    val expireAction: String? = null,
    val imagePath: String? = null,
    val fileAttachmentPath: String? = null,
    val fileAttachmentName: String? = null,
    val fileAttachmentMimeType: String? = null,
    @androidx.room.ColumnInfo(defaultValue = "0") val isProtected: Boolean = false,
    val protectionMethod: String = "PASSWORD",
    val protectionHash: String? = null,
    val protectionSalt: String? = null,
    val biometricWrappedKey: String? = null,
    val biometricKeyAlias: String? = null
)
