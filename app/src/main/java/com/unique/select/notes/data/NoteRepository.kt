package com.unique.select.notes.data

import com.unique.select.notes.security.CredentialHasher
import com.unique.select.notes.security.FolderCrypto

class NoteRepository(
    private val dao: NoteDao,
    private val folderDao: FolderDao? = null
) {
    val notes = dao.activeNotes()
    val hidden = dao.hiddenNotes()
    val trash = dao.trashNotes()
    val archived = dao.archivedNotes()
    val folders = folderDao?.observeAll()
    private val pendingFolderPasswords = mutableMapOf<Long, CharArray>()

    fun rememberFolderPassword(folderId: Long, password: CharArray) { pendingFolderPasswords[folderId] = password.copyOf() }
    fun forgetFolderPassword(folderId: Long) { pendingFolderPasswords.remove(folderId)?.fill('\u0000') }

    suspend fun save(note: Note) {
        val now = System.currentTimeMillis()
        val toStore = if (note.encrypted) {
            val folder = note.folderId?.let { requireNotNull(folderDao).getById(it) }
                ?: error("The encrypted folder no longer exists.")
            val salt = requireNotNull(folder.salt)
            val password = pendingFolderPasswords[folder.id]
                ?: error("Unlock the encrypted folder before editing this note.")
            val key = FolderCrypto.deriveKey(password, salt)
            note.copy(
                title = FolderCrypto.encrypt(note.title, key),
                content = FolderCrypto.encrypt(note.content, key),
                updatedAt = now
            )
        } else note.copy(updatedAt = now)
        if (note.id == 0L) dao.insert(toStore.copy(createdAt = now)) else dao.update(toStore)
    }

    suspend fun pin(note: Note) = dao.setPinned(note.id, !note.pinned, System.currentTimeMillis())
    suspend fun pinToTop(note: Note, pinned: Boolean) = dao.setPinnedToTop(note.id, pinned, System.currentTimeMillis())
    suspend fun hide(note: Note) = dao.setHidden(note.id, !note.hidden, System.currentTimeMillis())
    suspend fun archive(note: Note) = dao.setArchived(note.id, !note.archived, System.currentTimeMillis())
    suspend fun delete(note: Note) = dao.moveToTrash(note.id, System.currentTimeMillis())
    suspend fun restore(note: Note) = dao.restore(note.id, System.currentTimeMillis())
    suspend fun permanentlyDelete(note: Note) = dao.permanentlyDelete(note.id)
    suspend fun allForBackup() = dao.allForBackup()
    suspend fun get(id: Long) = dao.getById(id)

    suspend fun createFolder(name: String, encrypted: Boolean = false, passwordHash: String? = null, salt: String? = null): Long {
        require(name.isNotBlank()) { "Folder name cannot be empty." }
        return requireNotNull(folderDao) { "Folder storage is unavailable." }.insert(
            NoteFolder(name = name.trim(), encrypted = encrypted, passwordHash = passwordHash, salt = salt)
        )
    }

    suspend fun allFolders(): List<NoteFolder> = requireNotNull(folderDao).getAll()

    suspend fun moveToFolder(ids: List<Long>, folderId: Long?, targetPassword: CharArray? = null, sourcePasswords: Map<Long, CharArray> = emptyMap()) {
        val folders = requireNotNull(folderDao)
        val target = folderId?.let { folders.getById(it) }
        val targetKey = if (target?.encrypted == true) {
            require(targetPassword != null && target.salt != null && target.passwordHash != null) { "The encrypted folder requires its password." }
            require(CredentialHasher.verify(targetPassword, target.passwordHash)) { "Incorrect destination folder password." }
            rememberFolderPassword(target.id, targetPassword)
            FolderCrypto.deriveKey(targetPassword, target.salt)
        } else null
        ids.forEach { id ->
            val note = dao.getById(id) ?: return@forEach
            var title = note.title
            var content = note.content
            if (note.encrypted) {
                val source = note.folderId?.let { folders.getById(it) }
                    ?: error("The source encrypted folder no longer exists.")
                val sourcePassword = sourcePasswords[source.id] ?: pendingFolderPasswords[source.id]
                    ?: error("The source folder must be unlocked before moving this note.")
                val salt = requireNotNull(source.salt)
                val sourceKey = FolderCrypto.deriveKey(sourcePassword, salt)
                title = FolderCrypto.decrypt(title, sourceKey)
                content = FolderCrypto.decrypt(content, sourceKey)
            }
            if (targetKey != null) {
                title = FolderCrypto.encrypt(title, targetKey)
                content = FolderCrypto.encrypt(content, targetKey)
            }
            dao.update(note.copy(title = title, content = content, folderId = folderId, encrypted = target?.encrypted == true, updatedAt = System.currentTimeMillis()))
        }
    }

    suspend fun toggleFolderPin(folder: NoteFolder) {
        requireNotNull(folderDao).update(folder.copy(pinned = !folder.pinned, updatedAt = System.currentTimeMillis()))
    }

    suspend fun deleteFolder(folder: NoteFolder, deleteContents: Boolean) {
        val folders = requireNotNull(folderDao)
        if (deleteContents) dao.deleteFolderNotes(folder.id) else folders.detachNotes(folder.id, System.currentTimeMillis())
        folders.delete(folder)
    }

    suspend fun deleteAllNotes() {
        dao.deleteAll()
        folderDao?.deleteAll()
    }

    suspend fun import(notes: List<Note>) {
        notes.forEach { imported ->
            if (!dao.duplicateExists(imported.title, imported.content)) dao.insert(imported.copy(id = 0, folderId = null))
        }
    }

    suspend fun importPayload(payload: com.unique.select.notes.backup.BackupManager.BackupPayload) {
        val folderMap = mutableMapOf<Long, Long>()
        payload.folders.forEach { folder ->
            val newId = requireNotNull(folderDao).insert(folder.copy(id = 0))
            folderMap[folder.id] = newId
        }
        payload.notes.forEach { imported ->
            if (!dao.duplicateExists(imported.title, imported.content)) {
                val mappedFolder = imported.folderId?.let { folderMap[it] }
                dao.insert(imported.copy(id = 0, folderId = mappedFolder))
            }
        }
    }
}
