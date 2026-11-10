package com.unique.select.notes.data

import com.unique.select.notes.security.CredentialHasher
import com.unique.select.notes.security.FolderCrypto
import androidx.room.withTransaction
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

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
    val archivedFolders = folderDao?.observeArchived()
    val trashFolders = folderDao?.observeTrash()
    val folderAttachments: Flow<List<FolderAttachment>> = database?.folderAttachmentDao()?.observeAll() ?: flowOf(emptyList())

    suspend fun addFolderAttachment(folderId: Long, attachment: com.unique.select.notes.attachments.AttachmentStorage.StoredFile) {
        if (folderId > 0L) {
            val target = requireNotNull(folderDao).getById(folderId) ?: error("Folder no longer exists.")
            require(target.deletedAt == null) { "Files cannot be added to a folder in Trash." }
        }
        val file = java.io.File(attachment.path)
        require(file.isFile) { "The selected file could not be stored." }
        requireNotNull(database).folderAttachmentDao().insert(FolderAttachment(folderId = folderId, name = attachment.name, mimeType = attachment.mimeType, path = attachment.path, sizeBytes = file.length()))
    }

    suspend fun moveAttachmentsToFolder(ids: List<Long>, targetFolderId: Long) {
        if (ids.isEmpty()) return
        requireNotNull(database).folderAttachmentDao().moveToFolder(ids, targetFolderId)
    }

    suspend fun removeFolderAttachment(attachment: FolderAttachment) {
        requireNotNull(database).folderAttachmentDao().delete(attachment.id)
        java.io.File(attachment.path).delete()
    }
    private val pendingFolderPasswords = mutableMapOf<Long, CharArray>()
    private val pendingFolderKeys = mutableMapOf<Long, javax.crypto.spec.SecretKeySpec>()
    private val pendingNoteKeys = mutableMapOf<Long, javax.crypto.spec.SecretKeySpec>()

    private data class NoteOrderGroup(
        val folderId: Long?, val hidden: Boolean, val archived: Boolean,
        val trashed: Boolean, val draft: Boolean, val protected: Boolean, val encrypted: Boolean
    )
    private data class FolderOrderGroup(
        val parentId: Long?, val hidden: Boolean, val archived: Boolean,
        val trashed: Boolean, val draft: Boolean, val encrypted: Boolean
    )
    private fun Note.orderGroup() = NoteOrderGroup(folderId, hidden, archived, deletedAt != null, isDraft, isProtected, encrypted)
    private fun NoteFolder.orderGroup() = FolderOrderGroup(parentFolderId, hidden, archived, deletedAt != null, isDraft, encrypted)

    fun rememberFolderKey(folderId: Long, key: javax.crypto.spec.SecretKeySpec) { pendingFolderKeys[folderId] = key }
    fun forgetFolderKey(folderId: Long) { pendingFolderKeys.remove(folderId) }
    fun rememberNoteKey(noteId: Long, key: javax.crypto.spec.SecretKeySpec) { pendingNoteKeys[noteId] = key }
    fun forgetNoteKey(noteId: Long) { pendingNoteKeys.remove(noteId) }
    suspend fun setNoteBiometricKey(noteId: Long, wrappedKey: String, alias: String) {
        val note = dao.getById(noteId) ?: error("Note not found")
        dao.update(note.copy(biometricWrappedKey = wrappedKey, biometricKeyAlias = alias, updatedAt = System.currentTimeMillis()))
    }
    suspend fun setFolderBiometricKey(folderId: Long, wrappedKey: String, alias: String) {
        val folder = requireNotNull(folderDao).getById(folderId) ?: error("Folder not found")
        requireNotNull(folderDao).update(folder.copy(biometricWrappedKey = wrappedKey, biometricKeyAlias = alias, updatedAt = System.currentTimeMillis()))
    }

    fun rememberFolderPassword(folderId: Long, password: CharArray) { pendingFolderPasswords[folderId] = password.copyOf() }
    fun forgetFolderPassword(folderId: Long) { pendingFolderPasswords.remove(folderId)?.fill('\u0000'); pendingFolderKeys.remove(folderId) }

    suspend fun allForBackup(): List<Note> = dao.allForBackup()
    suspend fun allFolderAttachments(): List<FolderAttachment> = requireNotNull(database).folderAttachmentDao().observeAll().first()
    suspend fun pinnedNotes(): List<Note> = dao.getPinnedNotes()
    suspend fun pinnedNotificationFolders(): List<NoteFolder> = requireNotNull(folderDao).getNotificationPinnedFolders()
    suspend fun countNotesInFolder(folderId: Long): Int = dao.countForFolder(folderId)
    suspend fun get(id: Long): Note? = dao.getById(id)

    suspend fun startNotifications(context: android.content.Context) {
        com.unique.select.notes.notifications.NoteNotifications.show(context)
        com.unique.select.notes.notifications.NoteNotifications.refreshPinned(context, this)
    }

    suspend fun pin(note: Note) = dao.setPinned(note.id, !note.pinned, System.currentTimeMillis())
    suspend fun setNotificationPin(note: Note, pinned: Boolean) = dao.setPinned(note.id, pinned, System.currentTimeMillis())
    suspend fun pinToTop(note: Note, enabled: Boolean) {
        val activeFolderIds = requireNotNull(folderDao).getAll().filter { it.deletedAt == null && !it.hidden && !it.archived }.map { it.id }.toSet()
        val order = if (enabled) (dao.allForBackup().filter { it.pinnedToTop && it.deletedAt == null && !it.hidden && !it.archived && (it.folderId == null || it.folderId in activeFolderIds) }.maxOfOrNull { it.pinnedOrder } ?: 0) + 1 else 0
        dao.setPinnedToTop(note.id, enabled, order, System.currentTimeMillis())
    }

    suspend fun assignPinnedNoteOrder(noteId: Long, requested: Int) {
        require(requested >= 1)
        requireNotNull(database).withTransaction {
            val activeFolderIds = requireNotNull(folderDao).getAll().filter { it.deletedAt == null && !it.hidden && !it.archived }.map { it.id }.toSet()
            val pinned = dao.allForBackup().filter { it.pinnedToTop && it.deletedAt == null && !it.hidden && !it.archived && (it.folderId == null || it.folderId in activeFolderIds) && it.id != noteId }
                .sortedWith(compareBy<Note> { it.pinnedOrder.takeIf { n -> n > 0 } ?: Int.MAX_VALUE }.thenByDescending { it.createdAt })
            val moving = dao.getById(noteId) ?: return@withTransaction
            if (!moving.pinnedToTop || moving.deletedAt != null) return@withTransaction
            val target = (requested - 1).coerceIn(0, pinned.size)
            val reordered = pinned.toMutableList().apply { add(target, moving) }
            reordered.forEachIndexed { index, item -> dao.setPinnedOrder(item.id, index + 1) }
        }
    }

    suspend fun assignPinnedFolderOrder(folderId: Long, requested: Int) {
        require(requested >= 1)
        requireNotNull(database).withTransaction {
            val folders = requireNotNull(folderDao)
            val pinned = folders.getAll().filter { it.pinnedToTop && it.deletedAt == null && !it.hidden && !it.archived && !it.isDraft && it.id != folderId }
                .sortedWith(compareBy<NoteFolder> { it.pinnedOrder.takeIf { n -> n > 0 } ?: Int.MAX_VALUE }.thenByDescending { it.createdAt })
            val moving = folders.getById(folderId) ?: return@withTransaction
            if (!moving.pinnedToTop || moving.deletedAt != null) return@withTransaction
            val target = (requested - 1).coerceIn(0, pinned.size)
            val reordered = pinned.toMutableList().apply { add(target, moving) }
            reordered.forEachIndexed { index, item -> folders.setPinnedOrder(item.id, index + 1) }
        }
    }
    private suspend fun moveNoteToGroup(noteId: Long, target: Note, mutation: suspend () -> Unit) {
        requireNotNull(database).withTransaction {
            val current = dao.getById(noteId)
            if (current != null && current.orderGroup() != target.orderGroup()) {
                dao.allForBackup().filter { it.id != noteId && it.orderGroup() == current.orderGroup() && it.displayOrder > current.displayOrder }
                    .forEach { dao.setDisplayOrder(it.id, (it.displayOrder - 1).coerceAtLeast(1)) }
                dao.allForBackup().filter { it.id != noteId && it.orderGroup() == target.orderGroup() }
                    .forEach { dao.setDisplayOrder(it.id, it.displayOrder.coerceAtLeast(1) + 1) }
                dao.setDisplayOrder(noteId, 1)
            }
            mutation()
        }
    }

    suspend fun hide(note: Note) {
        val now = System.currentTimeMillis()
        moveNoteToGroup(note.id, note.copy(hidden = true, archived = false, deletedAt = null, isDraft = false)) { dao.setHidden(note.id, true, now) }
    }
    suspend fun archive(note: Note) {
        val now = System.currentTimeMillis()
        moveNoteToGroup(note.id, note.copy(hidden = false, archived = true, deletedAt = null, isDraft = false)) { dao.setArchived(note.id, true, now) }
    }
    suspend fun delete(note: Note) {
        val now = System.currentTimeMillis()
        moveNoteToGroup(note.id, note.copy(hidden = false, archived = false, deletedAt = now, isDraft = false)) { dao.moveToTrash(note.id, now) }
    }
    suspend fun restore(note: Note) {
        val now = System.currentTimeMillis()
        moveNoteToGroup(note.id, note.copy(hidden = false, archived = false, deletedAt = null, isDraft = false)) { dao.restore(note.id, now) }
    }
    suspend fun restoreToArchive(note: Note) {
        val now = System.currentTimeMillis()
        moveNoteToGroup(note.id, note.copy(hidden = false, archived = true, deletedAt = null, isDraft = false)) { dao.restoreToArchive(note.id, now) }
    }
    suspend fun markSaved(note: Note) {
        val now = System.currentTimeMillis()
        moveNoteToGroup(note.id, note.copy(hidden = false, archived = false, deletedAt = null, isDraft = false)) { dao.markSaved(note.id, now) }
    }
    suspend fun permanentlyDelete(note: Note) {
        requireNotNull(database).withTransaction {
            val current = dao.getById(note.id) ?: note
            dao.allForBackup().filter { it.id != note.id && it.orderGroup() == current.orderGroup() && it.displayOrder > current.displayOrder }
                .forEach { dao.setDisplayOrder(it.id, (it.displayOrder - 1).coerceAtLeast(1)) }
            dao.permanentlyDelete(note.id)
        }
        note.imagePath?.let { runCatching { java.io.File(it).delete() } }
                    note.fileAttachmentPath?.let { runCatching { java.io.File(it).delete() } }
        com.unique.select.notes.security.BiometricFolderKey.deleteNote(note.id)
        pendingNoteKeys.remove(note.id)
    }
    suspend fun setNoteExpiry(id: Long, at: Long, action: String) = dao.setExpiry(id, at, action, System.currentTimeMillis())
    suspend fun setFolderExpiry(id: Long, at: Long, action: String) = requireNotNull(folderDao).setExpiry(id, at, action, System.currentTimeMillis())
    suspend fun clearDeleteTimers() {
        dao.clearDeleteTimers()
        requireNotNull(folderDao).clearDeleteTimers()
    }

    suspend fun save(note: Note, noteCredential: CharArray? = null) {
        val now = System.currentTimeMillis()
        var title = note.title
        var content = note.content
        var noteKey: javax.crypto.spec.SecretKeySpec? = null
        if (note.isProtected) {
            noteKey = noteCredential?.let { FolderCrypto.deriveKey(it, requireNotNull(note.protectionSalt)) }
                ?: pendingNoteKeys[note.id] ?: error("Unlock this protected note before saving.")
            title = FolderCrypto.encrypt(title, noteKey)
            content = FolderCrypto.encrypt(content, noteKey)
            if (note.id > 0L) pendingNoteKeys[note.id] = noteKey
            if (noteCredential != null && note.id > 0L) com.unique.select.notes.security.BiometricFolderKey.deleteNote(note.id)
        }
        if (note.encrypted) {
            val folderId = requireNotNull(note.folderId)
            val folderKey = pendingFolderKeys[folderId] ?: error("Unlock this folder before saving its notes.")
            title = FolderCrypto.encrypt(title, folderKey)
            content = FolderCrypto.encrypt(content, folderKey)
        }
        val toStore = note.copy(
            title = title,
            content = content,
            biometricWrappedKey = if (!note.isProtected || noteCredential != null) null else note.biometricWrappedKey,
            biometricKeyAlias = if (!note.isProtected || noteCredential != null) null else note.biometricKeyAlias,
            updatedAt = now,
            isDraft = false
        )
        if (note.id == 0L) {
            val newId = requireNotNull(database).withTransaction {
                dao.allForBackup().filter { it.orderGroup() == note.orderGroup() }.forEach { dao.setDisplayOrder(it.id, it.displayOrder.coerceAtLeast(1) + 1) }
                dao.insert(toStore.copy(createdAt = now, displayOrder = 1))
            }
            if (note.isProtected && noteKey != null) pendingNoteKeys[newId] = noteKey
        } else {
            if (!note.isProtected) com.unique.select.notes.security.BiometricFolderKey.deleteNote(note.id)
            requireNotNull(database).withTransaction {
                val existing = dao.getById(note.id)
                if (existing?.isDraft == true && !toStore.isDraft) {
                    dao.allForBackup().filter { it.id != note.id && it.orderGroup() == existing.orderGroup() && it.displayOrder > existing.displayOrder }
                        .forEach { dao.setDisplayOrder(it.id, (it.displayOrder - 1).coerceAtLeast(1)) }
                    dao.allForBackup().filter { it.id != note.id && it.orderGroup() == toStore.orderGroup() }
                        .forEach { dao.setDisplayOrder(it.id, it.displayOrder.coerceAtLeast(1) + 1) }
                    dao.update(toStore.copy(displayOrder = 1))
                } else dao.update(toStore)
            }
            if (!note.isProtected) pendingNoteKeys.remove(note.id)
        }
    }

    suspend fun saveDraft(note: Note, suppliedPassword: CharArray? = null, noteCredential: CharArray? = null): Long {
        if (note.title.isBlank() && note.content.isBlank() && note.imagePath.isNullOrBlank() && note.fileAttachmentPath.isNullOrBlank()) return note.id
        val now = System.currentTimeMillis()
        var title = note.title
        var content = note.content
        var noteKey: javax.crypto.spec.SecretKeySpec? = null
        if (note.isProtected) {
            noteKey = noteCredential?.let { FolderCrypto.deriveKey(it, requireNotNull(note.protectionSalt)) }
                ?: pendingNoteKeys[note.id] ?: error("Unlock this protected note before saving its draft.")
            title = FolderCrypto.encrypt(title, noteKey)
            content = FolderCrypto.encrypt(content, noteKey)
            if (note.id > 0L) pendingNoteKeys[note.id] = noteKey
            if (noteCredential != null && note.id > 0L) com.unique.select.notes.security.BiometricFolderKey.deleteNote(note.id)
        }
        if (note.encrypted) {
            val folderId = requireNotNull(note.folderId)
            val key = pendingFolderKeys[folderId] ?: (suppliedPassword ?: error("Unlock this folder before saving its notes.")).let { password ->
                val folder = requireNotNull(folderDao).getById(folderId) ?: error("Folder not found.")
                val derived = FolderCrypto.deriveKey(password, requireNotNull(folder.salt))
                pendingFolderKeys[folderId] = derived
                derived
            }
            title = FolderCrypto.encrypt(title, key)
            content = FolderCrypto.encrypt(content, key)
        }
        val draft = note.copy(
            title = title,
            content = content,
            biometricWrappedKey = if (!note.isProtected || noteCredential != null) null else note.biometricWrappedKey,
            biometricKeyAlias = if (!note.isProtected || noteCredential != null) null else note.biometricKeyAlias,
            updatedAt = now,
            isDraft = true
        )
        return if (draft.id == 0L) {
            val newId = requireNotNull(database).withTransaction {
                dao.allForBackup().filter { it.orderGroup() == draft.orderGroup() }.forEach { dao.setDisplayOrder(it.id, it.displayOrder.coerceAtLeast(1) + 1) }
                dao.insert(draft.copy(createdAt = now, displayOrder = 1))
            }
            if (note.isProtected && noteKey != null) pendingNoteKeys[newId] = noteKey
            newId
        } else {
            if (!note.isProtected || noteCredential != null) com.unique.select.notes.security.BiometricFolderKey.deleteNote(note.id)
            dao.update(if (note.isProtected) draft else draft.copy(biometricWrappedKey = null, biometricKeyAlias = null))
            if (!note.isProtected) pendingNoteKeys.remove(note.id)
            draft.id
        }
    }

    suspend fun saveFolderDraft(name: String, draftId: Long = 0L, coverImagePath: String? = null, parentFolderId: Long? = null): Long {
        if (name.isBlank()) return draftId
        val db = requireNotNull(database)
        return db.withTransaction {
            val folders = requireNotNull(folderDao) { "Folder storage is unavailable." }
            val now = System.currentTimeMillis()
            if (draftId > 0L) {
                val existing = folders.getById(draftId) ?: return@withTransaction draftId
                folders.update(existing.copy(name = name.trim(), isDraft = true, coverImagePath = coverImagePath ?: existing.coverImagePath, parentFolderId = parentFolderId ?: existing.parentFolderId, updatedAt = now))
                draftId
            } else {
                val draft = NoteFolder(name = name.trim(), isDraft = true, coverImagePath = coverImagePath, parentFolderId = parentFolderId, displayOrder = 1, createdAt = now, updatedAt = now)
                folders.getAll().filter { it.orderGroup() == draft.orderGroup() }.forEach { folders.setDisplayOrder(it.id, it.displayOrder.coerceAtLeast(1) + 1) }
                folders.insert(draft)
            }
        }
    }

    suspend fun createFolder(name: String, encrypted: Boolean = false, passwordHash: String? = null, salt: String? = null, authMethod: String = "PASSWORD", draftId: Long = 0L, coverImagePath: String? = null, parentFolderId: Long? = null): Long {
        require(name.isNotBlank()) { "Folder name cannot be empty." }
        val db = requireNotNull(database)
        return db.withTransaction {
            val folders = requireNotNull(folderDao) { "Folder storage is unavailable." }
            if (draftId > 0L) {
                val existing = folders.getById(draftId) ?: error("The folder draft no longer exists.")
                val committed = existing.copy(name = name.trim(), encrypted = encrypted, authMethod = authMethod, passwordHash = passwordHash, salt = salt, isDraft = false, coverImagePath = coverImagePath ?: existing.coverImagePath, parentFolderId = parentFolderId ?: existing.parentFolderId, updatedAt = System.currentTimeMillis(), displayOrder = if (existing.isDraft) 1 else existing.displayOrder)
                if (existing.isDraft) {
                    folders.getAll().filter { it.id != draftId && it.orderGroup() == existing.orderGroup() && it.displayOrder > existing.displayOrder }
                        .forEach { folders.setDisplayOrder(it.id, (it.displayOrder - 1).coerceAtLeast(1)) }
                    folders.getAll().filter { it.id != draftId && it.orderGroup() == committed.orderGroup() }
                        .forEach { folders.setDisplayOrder(it.id, it.displayOrder.coerceAtLeast(1) + 1) }
                }
                folders.update(committed)
                draftId
            } else {
                val created = NoteFolder(name = name.trim(), encrypted = encrypted, authMethod = authMethod, passwordHash = passwordHash, salt = salt, coverImagePath = coverImagePath, parentFolderId = parentFolderId, displayOrder = 1)
                folders.getAll().filter { it.orderGroup() == created.orderGroup() }.forEach { folders.setDisplayOrder(it.id, it.displayOrder.coerceAtLeast(1) + 1) }
                folders.insert(created)
            }
        }
    }

    suspend fun allFolders(): List<NoteFolder> = requireNotNull(folderDao).getAll()

    suspend fun encryptFolders(folderIds: Set<Long>, credential: CharArray, authMethod: String) {
        require(credential.size >= if (authMethod == "PIN") 4 else 8) { "The folder credential is too short." }
        val db = requireNotNull(database) { "Transactional database access is required for folder encryption." }
        db.withTransaction {
            val folders = requireNotNull(folderDao)
            val all = folders.getAll()
            val expanded = folderIds.toMutableSet()
            var changed: Boolean
            do {
                changed = false
                all.filter { it.parentFolderId?.let { parent -> parent in expanded } == true && it.id !in expanded }.forEach { if (expanded.add(it.id)) changed = true }
            } while (changed)
            expanded.forEach { id ->
                val folder = folders.getById(id) ?: return@forEach
                if (folder.encrypted) return@forEach
                val salt = FolderCrypto.newSalt()
                val key = FolderCrypto.deriveKey(credential, salt)
                dao.allForBackup().filter { it.folderId == id && !it.encrypted }.forEach { note ->
                    dao.update(note.copy(title = FolderCrypto.encrypt(note.title, key), content = FolderCrypto.encrypt(note.content, key), encrypted = true, updatedAt = System.currentTimeMillis()))
                }
                folders.update(folder.copy(encrypted = true, authMethod = authMethod, passwordHash = CredentialHasher.encode(credential), salt = salt, updatedAt = System.currentTimeMillis()))
                rememberFolderPassword(id, credential)
                pendingFolderKeys[id] = key
            }
        }
    }

    suspend fun moveToFolder(ids: List<Long>, folderId: Long?, targetPassword: CharArray? = null, sourcePasswords: Map<Long, CharArray> = emptyMap()) {
        val db = requireNotNull(database) { "Transactional database access is required to move notes." }
        db.withTransaction {
            val folders = requireNotNull(folderDao)
            val target = folderId?.let { folders.getById(it) }
            val targetKey = if (target?.encrypted == true) {
                pendingFolderKeys[target.id] ?: run {
                    require(targetPassword != null && target.salt != null && target.passwordHash != null) { "Unlock the destination folder first." }
                    require(CredentialHasher.verify(targetPassword, target.passwordHash)) { "Incorrect destination folder password." }
                    rememberFolderPassword(target.id, targetPassword)
                    FolderCrypto.deriveKey(targetPassword, target.salt)
                }
            } else null
            ids.forEach { id ->
                val note = dao.getById(id) ?: return@forEach
                var title = note.title
                var content = note.content
                if (note.encrypted) {
                    val source = note.folderId?.let { folders.getById(it) }
                        ?: error("The source encrypted folder no longer exists.")
                    val sourceKey = pendingFolderKeys[source.id] ?: run {
                        val sourcePassword = sourcePasswords[source.id] ?: pendingFolderPasswords[source.id]
                            ?: error("The source folder must be unlocked before moving this note.")
                        FolderCrypto.deriveKey(sourcePassword, requireNotNull(source.salt))
                    }
                    title = FolderCrypto.decrypt(title, sourceKey)
                    content = FolderCrypto.decrypt(content, sourceKey)
                }
                if (note.isProtected) {
                    val noteKey = pendingNoteKeys[note.id] ?: error("Unlock this protected note before moving it.")
                    title = FolderCrypto.decrypt(title, noteKey)
                    content = FolderCrypto.decrypt(content, noteKey)
                }
                if (note.isProtected) {
                    val noteKey = pendingNoteKeys[note.id] ?: error("Unlock this protected note before moving it.")
                    title = FolderCrypto.encrypt(title, noteKey)
                    content = FolderCrypto.encrypt(content, noteKey)
                }
                if (targetKey != null) {
                    title = FolderCrypto.encrypt(title, targetKey)
                    content = FolderCrypto.encrypt(content, targetKey)
                }
                val moved = note.copy(title = title, content = content, folderId = folderId, encrypted = target?.encrypted == true, hidden = false, archived = false, deletedAt = null, isDraft = false, expiresAt = null, expireAction = null, updatedAt = System.currentTimeMillis(), displayOrder = 1)
                if (note.orderGroup() != moved.orderGroup()) {
                    dao.allForBackup().filter { it.id != note.id && it.orderGroup() == note.orderGroup() && it.displayOrder > note.displayOrder }
                        .forEach { dao.setDisplayOrder(it.id, (it.displayOrder - 1).coerceAtLeast(1)) }
                    dao.allForBackup().filter { it.id != note.id && it.orderGroup() == moved.orderGroup() }
                        .forEach { dao.setDisplayOrder(it.id, it.displayOrder.coerceAtLeast(1) + 1) }
                }
                dao.update(moved)
            }
        }
    }

    suspend fun copyToFolder(ids: List<Long>, folderId: Long?, targetPassword: CharArray? = null, sourcePasswords: Map<Long, CharArray> = emptyMap()) {
        val db = requireNotNull(database) { "Transactional database access is required to copy notes." }
        db.withTransaction {
            val folders = requireNotNull(folderDao)
            val target = folderId?.let { folders.getById(it) }
            val targetKey = if (target?.encrypted == true) {
                pendingFolderKeys[target.id] ?: run {
                    require(targetPassword != null && target.salt != null && target.passwordHash != null) { "Unlock the destination folder first." }
                    require(CredentialHasher.verify(targetPassword, target.passwordHash)) { "Incorrect destination folder password." }
                    rememberFolderPassword(target.id, targetPassword)
                    FolderCrypto.deriveKey(targetPassword, target.salt)
                }
            } else null
            ids.forEach { id ->
                val note = dao.getById(id) ?: return@forEach
                var title = note.title
                var content = note.content
                if (note.encrypted) {
                    val source = note.folderId?.let { folders.getById(it) } ?: error("The source encrypted folder no longer exists.")
                    val sourceKey = pendingFolderKeys[source.id] ?: run {
                        val sourcePassword = sourcePasswords[source.id] ?: pendingFolderPasswords[source.id] ?: error("The source folder must be unlocked.")
                        FolderCrypto.deriveKey(sourcePassword, requireNotNull(source.salt))
                    }
                    title = FolderCrypto.decrypt(title, sourceKey)
                    content = FolderCrypto.decrypt(content, sourceKey)
                }
                if (note.isProtected) {
                    val noteKey = pendingNoteKeys[note.id] ?: error("Unlock this protected note before copying it.")
                    title = FolderCrypto.decrypt(title, noteKey)
                    content = FolderCrypto.decrypt(content, noteKey)
                }
                if (targetKey != null) {
                    title = FolderCrypto.encrypt(title, targetKey)
                    content = FolderCrypto.encrypt(content, targetKey)
                }
                val clone = note.copy(
                    id = 0,
                    title = title,
                    content = content,
                    folderId = folderId,
                    encrypted = target?.encrypted == true,
                    isProtected = false,
                    protectionMethod = "PASSWORD",
                    protectionHash = null,
                    protectionSalt = null,
                    biometricWrappedKey = null,
                    biometricKeyAlias = null,
                    hidden = false,
                    archived = false,
                    deletedAt = null,
                    isDraft = false,
                    expiresAt = null,
                    expireAction = null,
                    createdAt = System.currentTimeMillis(),
                    updatedAt = System.currentTimeMillis(),
                    displayOrder = 1
                )
                dao.insert(clone)
            }
        }
    }

    suspend fun moveToProtectedSpace(noteIds: List<Long>, credential: CharArray, method: String = "PASSWORD") {
        val db = requireNotNull(database) { "Database required." }
        db.withTransaction {
            val salt = FolderCrypto.newSalt()
            val hash = CredentialHasher.encode(credential)
            val key = FolderCrypto.deriveKey(credential, salt)
            noteIds.forEach { id ->
                val note = dao.getById(id) ?: return@forEach
                var title = note.title
                var content = note.content
                if (note.isProtected) {
                    val oldKey = pendingNoteKeys[note.id]
                    if (oldKey != null) {
                        title = FolderCrypto.decrypt(title, oldKey)
                        content = FolderCrypto.decrypt(content, oldKey)
                    }
                }
                title = FolderCrypto.encrypt(title, key)
                content = FolderCrypto.encrypt(content, key)
                val protected = note.copy(
                    title = title,
                    content = content,
                    isProtected = true,
                    protectionMethod = method,
                    protectionHash = hash,
                    protectionSalt = salt,
                    encrypted = false,
                    folderId = null,
                    updatedAt = System.currentTimeMillis()
                )
                pendingNoteKeys[note.id] = key
                dao.update(protected)
            }
        }
    }

    suspend fun moveToNormalSpace(noteIds: List<Long>, credential: CharArray) {
        val db = requireNotNull(database) { "Database required." }
        db.withTransaction {
            noteIds.forEach { id ->
                val note = dao.getById(id) ?: return@forEach
                if (note.isProtected && note.protectionSalt != null && note.protectionHash != null) {
                    require(CredentialHasher.verify(credential, note.protectionHash)) { "Incorrect password or PIN." }
                    val key = FolderCrypto.deriveKey(credential, note.protectionSalt)
                    val title = FolderCrypto.decrypt(note.title, key)
                    val content = FolderCrypto.decrypt(note.content, key)
                    val normal = note.copy(
                        title = title,
                        content = content,
                        isProtected = false,
                        protectionMethod = "PASSWORD",
                        protectionHash = null,
                        protectionSalt = null,
                        biometricWrappedKey = null,
                        biometricKeyAlias = null,
                        updatedAt = System.currentTimeMillis()
                    )
                    pendingNoteKeys.remove(note.id)
                    dao.update(normal)
                }
            }
        }
    }

    suspend fun copyToProtectedSpace(noteIds: List<Long>, credential: CharArray, method: String = "PASSWORD") {
        val db = requireNotNull(database) { "Database required." }
        db.withTransaction {
            val salt = FolderCrypto.newSalt()
            val hash = CredentialHasher.encode(credential)
            val key = FolderCrypto.deriveKey(credential, salt)
            noteIds.forEach { id ->
                val note = dao.getById(id) ?: return@forEach
                var title = note.title
                var content = note.content
                if (note.isProtected && note.protectionSalt != null) {
                    val oldKey = pendingNoteKeys[note.id] ?: FolderCrypto.deriveKey(credential, note.protectionSalt)
                    title = FolderCrypto.decrypt(title, oldKey)
                    content = FolderCrypto.decrypt(content, oldKey)
                }
                val encTitle = FolderCrypto.encrypt(title, key)
                val encContent = FolderCrypto.encrypt(content, key)
                val protectedClone = note.copy(
                    id = 0,
                    title = encTitle,
                    content = encContent,
                    isProtected = true,
                    protectionMethod = method,
                    protectionHash = hash,
                    protectionSalt = salt,
                    encrypted = false,
                    folderId = null,
                    createdAt = System.currentTimeMillis(),
                    updatedAt = System.currentTimeMillis()
                )
                val newId = dao.insert(protectedClone)
                pendingNoteKeys[newId] = key
            }
        }
    }

    suspend fun copyToNormalSpace(noteIds: List<Long>, credential: CharArray) {
        val db = requireNotNull(database) { "Database required." }
        db.withTransaction {
            noteIds.forEach { id ->
                val note = dao.getById(id) ?: return@forEach
                if (note.isProtected && note.protectionSalt != null && note.protectionHash != null) {
                    require(CredentialHasher.verify(credential, note.protectionHash)) { "Incorrect password or PIN." }
                    val key = FolderCrypto.deriveKey(credential, note.protectionSalt)
                    val title = FolderCrypto.decrypt(note.title, key)
                    val content = FolderCrypto.decrypt(note.content, key)
                    val normalClone = note.copy(
                        id = 0,
                        title = title,
                        content = content,
                        isProtected = false,
                        protectionMethod = "PASSWORD",
                        protectionHash = null,
                        protectionSalt = null,
                        biometricWrappedKey = null,
                        biometricKeyAlias = null,
                        createdAt = System.currentTimeMillis(),
                        updatedAt = System.currentTimeMillis()
                    )
                    dao.insert(normalClone)
                }
            }
        }
    }

    suspend fun moveFolderToProtectedSpace(folderId: Long, credential: CharArray, method: String = "PASSWORD") {
        encryptFolders(setOf(folderId), credential, method)
    }

    suspend fun moveFolderToNormalSpace(folderId: Long, credential: CharArray) {
        val db = requireNotNull(database) { "Database required." }
        db.withTransaction {
            val folders = requireNotNull(folderDao)
            val folder = folders.getById(folderId) ?: return@withTransaction
            if (folder.encrypted && folder.salt != null && folder.passwordHash != null) {
                require(CredentialHasher.verify(credential, folder.passwordHash)) { "Incorrect password or PIN." }
                val key = FolderCrypto.deriveKey(credential, folder.salt)
                dao.allForBackup().filter { it.folderId == folderId && it.encrypted }.forEach { note ->
                    val plainTitle = FolderCrypto.decrypt(note.title, key)
                    val plainContent = FolderCrypto.decrypt(note.content, key)
                    dao.update(note.copy(title = plainTitle, content = plainContent, encrypted = false, updatedAt = System.currentTimeMillis()))
                }
                folders.update(folder.copy(encrypted = false, passwordHash = null, salt = null, updatedAt = System.currentTimeMillis()))
                forgetFolderPassword(folderId)
                forgetFolderKey(folderId)
            }
        }
    }

    suspend fun copyFolderToProtectedSpace(folderId: Long, credential: CharArray, method: String = "PASSWORD") {
        val db = requireNotNull(database) { "Database required." }
        db.withTransaction {
            val folders = requireNotNull(folderDao)
            val folder = folders.getById(folderId) ?: return@withTransaction
            val salt = FolderCrypto.newSalt()
            val hash = CredentialHasher.encode(credential)
            val key = FolderCrypto.deriveKey(credential, salt)
            val newFolder = folder.copy(
                id = 0,
                name = "${folder.name} (Protected)",
                encrypted = true,
                authMethod = method,
                passwordHash = hash,
                salt = salt,
                createdAt = System.currentTimeMillis(),
                updatedAt = System.currentTimeMillis()
            )
            val newFolderId = folders.insert(newFolder)
            pendingFolderKeys[newFolderId] = key
            dao.allForBackup().filter { it.folderId == folderId }.forEach { note ->
                var title = note.title
                var content = note.content
                if (note.encrypted && folder.salt != null) {
                    val oldKey = pendingFolderKeys[folderId] ?: FolderCrypto.deriveKey(credential, folder.salt)
                    title = FolderCrypto.decrypt(title, oldKey)
                    content = FolderCrypto.decrypt(content, oldKey)
                }
                val encTitle = FolderCrypto.encrypt(title, key)
                val encContent = FolderCrypto.encrypt(content, key)
                val cloneNote = note.copy(
                    id = 0,
                    title = encTitle,
                    content = encContent,
                    folderId = newFolderId,
                    encrypted = true,
                    createdAt = System.currentTimeMillis(),
                    updatedAt = System.currentTimeMillis()
                )
                dao.insert(cloneNote)
            }
        }
    }

    suspend fun copyFolderToNormalSpace(folderId: Long, credential: CharArray) {
        val db = requireNotNull(database) { "Database required." }
        db.withTransaction {
            val folders = requireNotNull(folderDao)
            val folder = folders.getById(folderId) ?: return@withTransaction
            val key = if (folder.encrypted && folder.salt != null && folder.passwordHash != null) {
                require(CredentialHasher.verify(credential, folder.passwordHash)) { "Incorrect password or PIN." }
                FolderCrypto.deriveKey(credential, folder.salt)
            } else null
            val newFolder = folder.copy(
                id = 0,
                name = "${folder.name} (Copy)",
                encrypted = false,
                passwordHash = null,
                salt = null,
                createdAt = System.currentTimeMillis(),
                updatedAt = System.currentTimeMillis()
            )
            val newFolderId = folders.insert(newFolder)
            dao.allForBackup().filter { it.folderId == folderId }.forEach { note ->
                var title = note.title
                var content = note.content
                if (key != null && note.encrypted) {
                    title = FolderCrypto.decrypt(title, key)
                    content = FolderCrypto.decrypt(content, key)
                }
                val cloneNote = note.copy(
                    id = 0,
                    title = title,
                    content = content,
                    folderId = newFolderId,
                    encrypted = false,
                    createdAt = System.currentTimeMillis(),
                    updatedAt = System.currentTimeMillis()
                )
                dao.insert(cloneNote)
            }
        }
    }

    suspend fun normalizeOrderNumbers() {
        requireNotNull(database).withTransaction {
            val allNotes = dao.allForBackup()
            allNotes.groupBy { it.orderGroup() }.values.forEach { group ->
                var last = 0
                group.sortedWith(compareBy<Note> { it.displayOrder.takeIf { n -> n > 0 } ?: Int.MAX_VALUE }
                    .thenByDescending { it.createdAt }.thenByDescending { it.id }).forEach { note ->
                    val desired = note.displayOrder.takeIf { it > 0 } ?: (last + 1)
                    val normalized = if (desired <= last) last + 1 else desired
                    if (normalized != note.displayOrder) dao.setDisplayOrder(note.id, normalized)
                    last = normalized
                }
            }
            val allFolders = requireNotNull(folderDao).getAll()
            allFolders.groupBy { it.orderGroup() }.values.forEach { group ->
                var last = 0
                group.sortedWith(compareBy<NoteFolder> { it.displayOrder.takeIf { n -> n > 0 } ?: Int.MAX_VALUE }
                    .thenByDescending { it.createdAt }.thenByDescending { it.id }).forEach { folder ->
                    val desired = folder.displayOrder.takeIf { it > 0 } ?: (last + 1)
                    val normalized = if (desired <= last) last + 1 else desired
                    if (normalized != folder.displayOrder) requireNotNull(folderDao).setDisplayOrder(folder.id, normalized)
                    last = normalized
                }
            }
            allNotes.filter { it.pinnedToTop }.sortedWith(compareBy<Note> { it.pinnedOrder.takeIf { n -> n > 0 } ?: Int.MAX_VALUE }.thenByDescending { it.createdAt }.thenByDescending { it.id })
                .forEachIndexed { index, note -> if (note.pinnedOrder != index + 1) dao.setPinnedOrder(note.id, index + 1) }
            allFolders.filter { it.pinnedToTop }.sortedWith(compareBy<NoteFolder> { it.pinnedOrder.takeIf { n -> n > 0 } ?: Int.MAX_VALUE }.thenByDescending { it.createdAt }.thenByDescending { it.id })
                .forEachIndexed { index, folder -> if (folder.pinnedOrder != index + 1) requireNotNull(folderDao).setPinnedOrder(folder.id, index + 1) }
        }
    }

    suspend fun assignNoteNumber(noteId: Long, requested: Int) {
        require(requested >= 1) { "Number must be at least 1." }
        requireNotNull(database).withTransaction {
            val all = dao.allForBackup()
            val moving = all.firstOrNull { it.id == noteId } ?: return@withTransaction
            val group = all.filter { it.orderGroup() == moving.orderGroup() }
            val old = moving.displayOrder.coerceAtLeast(1)
            if (requested < old) group.filter { it.id != noteId && it.displayOrder in requested until old }
                .forEach { dao.setDisplayOrder(it.id, it.displayOrder + 1) }
            else if (requested > old) group.filter { it.id != noteId && it.displayOrder in (old + 1)..requested }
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
            val group = all.filter { it.orderGroup() == moving.orderGroup() }
            val old = moving.displayOrder.coerceAtLeast(1)
            if (requested < old) group.filter { it.id != folderId && it.displayOrder in requested until old }
                .forEach { folders.setDisplayOrder(it.id, it.displayOrder + 1) }
            else if (requested > old) group.filter { it.id != folderId && it.displayOrder in (old + 1)..requested }
                .forEach { folders.setDisplayOrder(it.id, it.displayOrder - 1) }
            folders.setDisplayOrder(folderId, requested)
        }
    }

    private suspend fun folderDescendants(rootId: Long): List<NoteFolder> {
        val all = requireNotNull(folderDao).getAll()
        val result = mutableListOf<NoteFolder>()
        val queue = ArrayDeque<Long>().apply { add(rootId) }
        val seen = mutableSetOf<Long>()
        while (queue.isNotEmpty()) {
            val parent = queue.removeFirst()
            if (!seen.add(parent)) continue
            all.filter { it.parentFolderId == parent }.forEach { child -> result += child; queue.add(child.id) }
        }
        return result
    }

    private suspend fun moveFolderToGroup(folderId: Long, target: NoteFolder, mutation: suspend () -> Unit) {
        requireNotNull(database).withTransaction {
            val folders = requireNotNull(folderDao)
            val current = folders.getById(folderId)
            if (current != null && current.orderGroup() != target.orderGroup()) {
                folders.getAll().filter { it.id != folderId && it.orderGroup() == current.orderGroup() && it.displayOrder > current.displayOrder }
                    .forEach { folders.setDisplayOrder(it.id, (it.displayOrder - 1).coerceAtLeast(1)) }
                folders.getAll().filter { it.id != folderId && it.orderGroup() == target.orderGroup() }
                    .forEach { folders.setDisplayOrder(it.id, it.displayOrder.coerceAtLeast(1) + 1) }
                folders.setDisplayOrder(folderId, 1)
            }
            mutation()
        }
    }

    suspend fun hideFolder(folder: NoteFolder, hidden: Boolean) {
        val folders = requireNotNull(folderDao)
        val now = System.currentTimeMillis()
        (listOf(folder) + folderDescendants(folder.id)).forEach { item ->
            val target = item.copy(hidden = hidden, archived = false, deletedAt = null, isDraft = false)
            moveFolderToGroup(item.id, target) { folders.setHidden(item.id, hidden, now) }
        }
    }

    suspend fun archiveFolder(folder: NoteFolder) {
        val folders = requireNotNull(folderDao)
        val now = System.currentTimeMillis()
        (listOf(folder) + folderDescendants(folder.id)).forEach { item ->
            val target = item.copy(hidden = false, archived = true, deletedAt = null, isDraft = false)
            moveFolderToGroup(item.id, target) { folders.setArchived(item.id, true, now) }
        }
    }

    suspend fun moveFolderToTrash(folder: NoteFolder) {
        val folders = requireNotNull(folderDao)
        val now = System.currentTimeMillis()
        (listOf(folder) + folderDescendants(folder.id)).forEach { item ->
            val target = item.copy(hidden = false, archived = false, deletedAt = now, isDraft = false)
            moveFolderToGroup(item.id, target) { folders.setDeletedAt(item.id, now) }
        }
    }

    suspend fun moveFolderToParent(folderId: Long, parentFolderId: Long?) {
        val folders = requireNotNull(folderDao)
        val folder = folders.getById(folderId) ?: return
        val descendants = folderDescendants(folderId).map { it.id }.toSet()
        require(parentFolderId != folderId && parentFolderId !in descendants) { "A folder cannot be moved inside itself or one of its descendants." }
        if (parentFolderId != null) require(folders.getById(parentFolderId) != null) { "Destination folder does not exist." }
        val treeIds = (listOf(folder) + folderDescendants(folderId)).map { it.id }.toSet()
        dao.allForBackup().filter { it.folderId != null && it.folderId in treeIds && (it.hidden || it.archived || it.deletedAt != null) }.forEach { restore(it) }
        restoreFolder(folder)
        val restored = folders.getById(folderId) ?: return
        val target = restored.copy(parentFolderId = parentFolderId, hidden = false, archived = false, deletedAt = null, isDraft = false)
        moveFolderToGroup(folderId, target) { folders.update(target.copy(updatedAt = System.currentTimeMillis())) }
    }

    suspend fun restoreFolder(folder: NoteFolder) {
        val folders = requireNotNull(folderDao)
        val now = System.currentTimeMillis()
        (listOf(folder) + folderDescendants(folder.id)).forEach { item ->
            val target = item.copy(hidden = false, archived = false, deletedAt = null, isDraft = false)
            moveFolderToGroup(item.id, target) { folders.restore(item.id, now) }
        }
    }

    suspend fun markFolderSaved(folder: NoteFolder) {
        val folders = requireNotNull(folderDao)
        val now = System.currentTimeMillis()
        moveFolderToGroup(folder.id, folder.copy(hidden = false, archived = false, deletedAt = null, isDraft = false)) { folders.markSaved(folder.id, now) }
    }

    suspend fun permanentlyDeleteFolder(folder: NoteFolder) {
        requireNotNull(database).withTransaction {
            val folders = requireNotNull(folderDao)
            (folderDescendants(folder.id).asReversed() + folder).forEach { child ->
                val current = folders.getById(child.id) ?: child
                folders.getAll().filter { it.id != child.id && it.orderGroup() == current.orderGroup() && it.displayOrder > current.displayOrder }
                    .forEach { folders.setDisplayOrder(it.id, (it.displayOrder - 1).coerceAtLeast(1)) }
                dao.allForBackup().filter { it.folderId == child.id }.forEach { note ->
                    note.imagePath?.let { runCatching { java.io.File(it).delete() } }
                    note.fileAttachmentPath?.let { runCatching { java.io.File(it).delete() } }
                    if (note.isProtected) com.unique.select.notes.security.BiometricFolderKey.deleteNote(note.id)
                    pendingNoteKeys.remove(note.id)
                }
                child.coverImagePath?.let { runCatching { java.io.File(it).delete() } }
                val attachmentDao = requireNotNull(database).folderAttachmentDao()
                attachmentDao.getForFolder(child.id).forEach { runCatching { java.io.File(it.path).delete() } }
                attachmentDao.deleteForFolder(child.id)
                com.unique.select.notes.security.BiometricFolderKey.delete(child.id)
                forgetFolderPassword(child.id)
                dao.deleteFolderNotes(child.id)
                folders.delete(child)
            }
        }
    }

    suspend fun toggleFolderPin(folder: NoteFolder) = setFolderPin(folder, !folder.pinnedToTop)

    suspend fun setFolderPin(folder: NoteFolder, enabled: Boolean) {
        val folders = requireNotNull(folderDao)
        val current = folders.getById(folder.id) ?: return
        if (current.pinnedToTop == enabled) return
        val order = if (enabled) (folders.getAll().filter { it.pinnedToTop && it.deletedAt == null && !it.hidden && !it.archived && !it.isDraft }.maxOfOrNull { it.pinnedOrder } ?: 0) + 1 else 0
        folders.setPinnedToTop(folder.id, enabled, order, System.currentTimeMillis())
    }

    suspend fun setFolderNotificationPin(folder: NoteFolder, pinned: Boolean) {
        requireNotNull(folderDao).setPinnedNotification(folder.id, pinned, System.currentTimeMillis())
    }

    suspend fun deleteFolder(folder: NoteFolder, deleteContents: Boolean) {
        if (deleteContents) permanentlyDeleteFolder(folder)
        else requireNotNull(database).withTransaction {
            val folders = requireNotNull(folderDao)
            folders.detachNotes(folder.id, System.currentTimeMillis())
            folders.getAll().filter { it.parentFolderId == folder.id }.forEach { child -> folders.update(child.copy(parentFolderId = folder.parentFolderId)) }
            val attachmentDao = requireNotNull(database).folderAttachmentDao()
            attachmentDao.getForFolder(folder.id).forEach { runCatching { java.io.File(it.path).delete() } }
            attachmentDao.deleteForFolder(folder.id)
            folders.delete(folder)
        }
    }

    suspend fun deleteAllNotes() {
        val noteImages = dao.allForBackup().flatMap { listOfNotNull(it.imagePath, it.fileAttachmentPath) }
        val folderImages = requireNotNull(folderDao).getAll().mapNotNull { it.coverImagePath }
        val folderFiles = requireNotNull(database).folderAttachmentDao().observeAll().first().map { it.path }
        val db = requireNotNull(database)
        db.withTransaction {
            dao.deleteAll()
            folderDao?.deleteAll()
            db.openHelper.writableDatabase.execSQL("DELETE FROM folder_attachments")
        }
        (noteImages + folderImages + folderFiles).distinct().forEach { path -> runCatching { java.io.File(path).delete() } }
    }

    suspend fun import(notes: List<Note>) {
        requireNotNull(database).withTransaction {
            notes.forEach { imported ->
                if (!dao.duplicateExists(imported.title, imported.content)) dao.insert(imported.copy(id = 0, folderId = null))
            }
        }
        normalizeOrderNumbers()
    }

    suspend fun importPayload(payload: com.unique.select.notes.backup.BackupManager.BackupPayload) {
        val folderMap = mutableMapOf<Long, Long>()
        payload.folders.forEach { folder ->
            val newId = requireNotNull(folderDao).insert(folder.copy(id = 0, parentFolderId = null))
            folderMap[folder.id] = newId
        }
        payload.folders.forEach { folder ->
            val newId = folderMap[folder.id] ?: return@forEach
            requireNotNull(folderDao).getById(newId)?.let { inserted ->
                requireNotNull(folderDao).update(inserted.copy(parentFolderId = folder.parentFolderId?.let { folderMap[it] }))
            }
        }
        payload.notes.forEach { imported ->
            if (!dao.duplicateExists(imported.title, imported.content)) {
                val mappedFolder = imported.folderId?.let { folderMap[it] }
                dao.insert(imported.copy(id = 0, folderId = mappedFolder))
            }
        }
        payload.folderAttachments.forEach { attachment ->
            val newFolderId = folderMap[attachment.folderId] ?: return@forEach
            requireNotNull(database).folderAttachmentDao().insert(attachment.copy(id = 0, folderId = newFolderId))
        }
        normalizeOrderNumbers()
    }
}
