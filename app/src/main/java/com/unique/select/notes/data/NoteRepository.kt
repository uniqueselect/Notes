package com.unique.select.notes.data

import com.unique.select.notes.security.CredentialHasher
import com.unique.select.notes.security.FolderCrypto
import androidx.room.withTransaction

class NoteRepository(
    private val dao: NoteDao,
    private val folderDao: FolderDao? = null,
    private val database: NotesDatabase? = null
) {
    val notes = dao.activeNotes()
    val hidden = dao.hiddenNotes()
    val trash = dao.trashNotes()
    val archived = dao.archivedNotes()
    val folders = folderDao?.observeAll()
    val hiddenFolders = folderDao?.observeHidden()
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
                updatedAt = now,
                isDraft = false
            )
        } else note.copy(updatedAt = now, isDraft = false)
        if (note.id == 0L) {
            requireNotNull(database).withTransaction {
                val all = dao.allForBackup().filter { it.deletedAt == null }
                all.forEach { dao.setDisplayOrder(it.id, it.displayOrder + 1) }
                dao.insert(toStore.copy(createdAt = now, displayOrder = 1))
            }
        } else dao.update(toStore)
    }

    suspend fun saveDraft(note: Note, suppliedPassword: CharArray? = null): Long {
        if (note.title.isBlank() && note.content.isBlank()) return note.id
        val now = System.currentTimeMillis()
        val draft = if (note.encrypted) {
            val folder = note.folderId?.let { requireNotNull(folderDao).getById(it) }
                ?: error("The encrypted folder no longer exists.")
            val password = suppliedPassword ?: pendingFolderPasswords[folder.id]
                ?: error("Unlock the encrypted folder before saving this draft.")
            val key = FolderCrypto.deriveKey(password, requireNotNull(folder.salt))
            note.copy(title = FolderCrypto.encrypt(note.title, key), content = FolderCrypto.encrypt(note.content, key), updatedAt = now, isDraft = true)
        } else note.copy(updatedAt = now, isDraft = true)
        return if (draft.id == 0L) {
            requireNotNull(database).withTransaction {
                val all = dao.allForBackup().filter { it.deletedAt == null }
                all.forEach { dao.setDisplayOrder(it.id, it.displayOrder + 1) }
                dao.insert(draft.copy(createdAt = now, displayOrder = 1))
            }
        } else draft.id.also { dao.update(draft) }
    }

    suspend fun pin(note: Note) = dao.setPinned(note.id, !note.pinned, System.currentTimeMillis())
    suspend fun pinToTop(note: Note, pinned: Boolean) = dao.setPinnedToTop(note.id, pinned, System.currentTimeMillis())
    suspend fun hide(note: Note) = dao.setHidden(note.id, !note.hidden, System.currentTimeMillis())
    suspend fun archive(note: Note) = dao.setArchived(note.id, !note.archived, System.currentTimeMillis())
    suspend fun delete(note: Note) = dao.moveToTrash(note.id, System.currentTimeMillis())
    suspend fun restore(note: Note) = dao.restore(note.id, System.currentTimeMillis())
    suspend fun permanentlyDelete(note: Note) = dao.permanentlyDelete(note.id)
    suspend fun allForBackup() = dao.allForBackup()
    suspend fun clearDeleteTimers() { dao.clearDeleteTimers(); folderDao?.clearDeleteTimers() }
    suspend fun setNoteExpiry(id: Long, at: Long, action: String) = dao.setExpiry(id, at, action, System.currentTimeMillis())
    suspend fun setFolderExpiry(id: Long, at: Long, action: String) = requireNotNull(folderDao).setExpiry(id, at, action, System.currentTimeMillis())
    suspend fun get(id: Long) = dao.getById(id)

    suspend fun saveFolderDraft(name: String, draftId: Long = 0L): Long {
        if (name.isBlank()) return draftId
        val db = requireNotNull(database)
        return db.withTransaction {
            val folders = requireNotNull(folderDao) { "Folder storage is unavailable." }
            val now = System.currentTimeMillis()
            if (draftId > 0L) {
                val existing = folders.getById(draftId) ?: return@withTransaction draftId
                folders.update(existing.copy(name = name.trim(), isDraft = true, updatedAt = now))
                draftId
            } else {
                folders.getAll().forEach { folders.setDisplayOrder(it.id, it.displayOrder + 1) }
                folders.insert(NoteFolder(name = name.trim(), isDraft = true, displayOrder = 1, createdAt = now, updatedAt = now))
            }
        }
    }

    suspend fun createFolder(name: String, encrypted: Boolean = false, passwordHash: String? = null, salt: String? = null, authMethod: String = "PASSWORD", draftId: Long = 0L): Long {
        require(name.isNotBlank()) { "Folder name cannot be empty." }
        val db = requireNotNull(database)
        return db.withTransaction {
            val folders = requireNotNull(folderDao) { "Folder storage is unavailable." }
            if (draftId > 0L) {
                val existing = folders.getById(draftId) ?: error("The folder draft no longer exists.")
                folders.update(existing.copy(name = name.trim(), encrypted = encrypted, authMethod = authMethod, passwordHash = passwordHash, salt = salt, isDraft = false, updatedAt = System.currentTimeMillis()))
                draftId
            } else {
                folders.getAll().forEach { folders.setDisplayOrder(it.id, it.displayOrder + 1) }
                folders.insert(NoteFolder(name = name.trim(), encrypted = encrypted, authMethod = authMethod, passwordHash = passwordHash, salt = salt, displayOrder = 1))
            }
        }
    }

    suspend fun allFolders(): List<NoteFolder> = requireNotNull(folderDao).getAll()

    suspend fun encryptFolders(folderIds: Set<Long>, credential: CharArray, authMethod: String) {
        require(credential.size >= if (authMethod == "PIN") 4 else 8) { "The folder credential is too short." }
        val db = requireNotNull(database) { "Transactional database access is required for folder encryption." }
        db.withTransaction {
            val folders = requireNotNull(folderDao)
            folderIds.forEach { id ->
                val folder = folders.getById(id) ?: return@forEach
                if (folder.encrypted) return@forEach
                val salt = FolderCrypto.newSalt()
                val key = FolderCrypto.deriveKey(credential, salt)
                dao.allForBackup().filter { it.folderId == id && !it.encrypted }.forEach { note ->
                    dao.update(note.copy(title = FolderCrypto.encrypt(note.title, key), content = FolderCrypto.encrypt(note.content, key), encrypted = true, updatedAt = System.currentTimeMillis()))
                }
                folders.update(folder.copy(encrypted = true, authMethod = authMethod, passwordHash = CredentialHasher.encode(credential), salt = salt, updatedAt = System.currentTimeMillis()))
            }
        }
    }

    suspend fun moveToFolder(ids: List<Long>, folderId: Long?, targetPassword: CharArray? = null, sourcePasswords: Map<Long, CharArray> = emptyMap()) {
        val db = requireNotNull(database) { "Transactional database access is required to move notes." }
        db.withTransaction {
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
    }

    suspend fun assignNoteNumber(noteId: Long, requested: Int) {
        require(requested >= 1) { "Number must be at least 1." }
        requireNotNull(database).withTransaction {
            val active = dao.allForBackup().filter { it.deletedAt == null }
            val moving = active.firstOrNull { it.id == noteId } ?: return@withTransaction
            val old = moving.displayOrder.coerceAtLeast(1)
            if (requested < old) active.filter { it.id != noteId && it.displayOrder in requested until old }
                .forEach { dao.setDisplayOrder(it.id, it.displayOrder + 1) }
            else if (requested > old) active.filter { it.id != noteId && it.displayOrder in (old + 1)..requested }
                .forEach { dao.setDisplayOrder(it.id, it.displayOrder - 1) }
            dao.setDisplayOrder(noteId, requested)
        }
    }

    suspend fun assignFolderNumber(folderId: Long, requested: Int) {
        require(requested >= 1) { "Number must be at least 1." }
        requireNotNull(database).withTransaction {
            val folders = requireNotNull(folderDao)
            val all = folders.getAll()
            val moving = all.firstOrNull { it.id == folderId } ?: return@withTransaction
            val old = moving.displayOrder.coerceAtLeast(1)
            if (requested < old) all.filter { it.id != folderId && it.displayOrder in requested until old }
                .forEach { folders.setDisplayOrder(it.id, it.displayOrder + 1) }
            else if (requested > old) all.filter { it.id != folderId && it.displayOrder in (old + 1)..requested }
                .forEach { folders.setDisplayOrder(it.id, it.displayOrder - 1) }
            folders.setDisplayOrder(folderId, requested)
        }
    }

    suspend fun hideFolder(folder: NoteFolder, hidden: Boolean) {
        requireNotNull(folderDao).setHidden(folder.id, hidden, System.currentTimeMillis())
    }

    suspend fun toggleFolderPin(folder: NoteFolder) {
        requireNotNull(folderDao).update(folder.copy(pinnedToTop = !folder.pinnedToTop, updatedAt = System.currentTimeMillis()))
    }

    suspend fun deleteFolder(folder: NoteFolder, deleteContents: Boolean) {
        requireNotNull(database).withTransaction {
            val folders = requireNotNull(folderDao)
            if (deleteContents) dao.deleteFolderNotes(folder.id) else folders.detachNotes(folder.id, System.currentTimeMillis())
            folders.delete(folder)
        }
    }

    suspend fun deleteAllNotes() {
        requireNotNull(database).withTransaction {
            dao.deleteAll()
            folderDao?.deleteAll()
        }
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
