package com.unique.select.notes.data

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import android.content.Context
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.flow.first
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DatabaseBehaviorTest {
    private lateinit var database: NotesDatabase

    @Before fun createDatabase() {
        database = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext<Context>(),
            NotesDatabase::class.java
        ).allowMainThreadQueries().build()
    }

    @After fun closeDatabase() { database.close() }



    @Test fun activeSavedItemsAndDraftsRemainObservable() = runBlocking {
        val noteDao = database.noteDao()
        noteDao.insert(Note(title = "Saved note", content = "saved", isDraft = false))
        noteDao.insert(Note(title = "Draft note", content = "draft", isDraft = true))
        val folderDao = database.folderDao()
        folderDao.insert(NoteFolder(name = "Saved folder", isDraft = false))
        folderDao.insert(NoteFolder(name = "Draft folder", isDraft = true))

        val activeNotes = noteDao.activeNotes().first()
        val activeFolders = folderDao.observeAll().first()
        assertEquals(setOf("Saved note", "Draft note"), activeNotes.map { it.title }.toSet())
        assertEquals(setOf(false, true), activeNotes.map { it.isDraft }.toSet())
        assertEquals(setOf("Saved folder", "Draft folder"), activeFolders.map { it.name }.toSet())
        assertEquals(setOf(false, true), activeFolders.map { it.isDraft }.toSet())
    }

    @Test fun attachmentOnlyNotesArePersistedAsDrafts() = runBlocking {
        val noteDao = database.noteDao()
        val repo = NoteRepository(noteDao, database.folderDao(), database)
        val imageDraftId = repo.saveDraft(Note(content = "", imagePath = "/private/attachments/image.usnimg"))
        val fileDraftId = repo.saveDraft(Note(content = "", fileAttachmentPath = "/private/attachments/file.usnfile", fileAttachmentName = "document.pdf"))
        assertEquals(true, requireNotNull(noteDao.getById(imageDraftId)).isDraft)
        assertEquals(true, requireNotNull(noteDao.getById(fileDraftId)).isDraft)
    }

    @Test fun duplicateOrderNumbersAreNormalizedWithoutClampingCustomValues() = runBlocking {
        val noteDao = database.noteDao()
        noteDao.insert(Note(title = "Newest", content = "", displayOrder = 1, createdAt = 300L, updatedAt = 300L))
        noteDao.insert(Note(title = "Older duplicate", content = "", displayOrder = 1, createdAt = 200L, updatedAt = 200L))
        noteDao.insert(Note(title = "Custom", content = "", displayOrder = 100, createdAt = 100L, updatedAt = 100L))
        val folderDao = database.folderDao()
        folderDao.insert(NoteFolder(name = "Newest folder", displayOrder = 1, createdAt = 300L, updatedAt = 300L))
        folderDao.insert(NoteFolder(name = "Older duplicate folder", displayOrder = 1, createdAt = 200L, updatedAt = 200L))
        folderDao.insert(NoteFolder(name = "Custom folder", displayOrder = 100, createdAt = 100L, updatedAt = 100L))

        NoteRepository(noteDao, folderDao, database).normalizeOrderNumbers()
        assertEquals(listOf(1, 2, 100), noteDao.activeNotes().first().map { it.displayOrder })
        assertEquals(listOf(1, 2, 100), folderDao.observeAll().first().map { it.displayOrder })
    }

    @Test fun noteAndDraftNumberingAreIndependentAndUniquePerFolder() = runBlocking {
        val noteDao = database.noteDao()
        val folderDao = database.folderDao()
        val firstFolder = folderDao.insert(NoteFolder(name = "First folder", displayOrder = 1))
        val secondFolder = folderDao.insert(NoteFolder(name = "Second folder", displayOrder = 1))
        noteDao.insert(Note(title = "Saved one", content = "", displayOrder = 1, createdAt = 500L))
        noteDao.insert(Note(title = "Saved two", content = "", displayOrder = 1, createdAt = 400L))
        noteDao.insert(Note(title = "Draft one", content = "", isDraft = true, displayOrder = 1, createdAt = 300L))
        noteDao.insert(Note(title = "Draft two", content = "", isDraft = true, displayOrder = 1, createdAt = 200L))
        noteDao.insert(Note(title = "Folder note", content = "", folderId = firstFolder, displayOrder = 1, createdAt = 100L))
        noteDao.insert(Note(title = "Other folder note", content = "", folderId = secondFolder, displayOrder = 1, createdAt = 50L))

        NoteRepository(noteDao, folderDao, database).normalizeOrderNumbers()
        val all = noteDao.allForBackup().associateBy { it.title }
        assertEquals(1, all.getValue("Saved one").displayOrder)
        assertEquals(2, all.getValue("Saved two").displayOrder)
        assertEquals(1, all.getValue("Draft one").displayOrder)
        assertEquals(2, all.getValue("Draft two").displayOrder)
        assertEquals(1, all.getValue("Folder note").displayOrder)
        assertEquals(1, all.getValue("Other folder note").displayOrder)
    }

    @Test fun assigningCustomNumberOnlyReordersItsOwnList() = runBlocking {
        val noteDao = database.noteDao()
        val folderDao = database.folderDao()
        val folderId = folderDao.insert(NoteFolder(name = "Container", displayOrder = 1))
        val a = noteDao.insert(Note(title = "A", content = "", displayOrder = 1, createdAt = 300L))
        val b = noteDao.insert(Note(title = "B", content = "", displayOrder = 2, createdAt = 200L))
        val child = noteDao.insert(Note(title = "Child", content = "", folderId = folderId, displayOrder = 1, createdAt = 100L))
        val repo = NoteRepository(noteDao, folderDao, database)

        repo.assignNoteNumber(b, 100)
        val all = noteDao.allForBackup().associateBy { it.id }
        assertEquals(1, all.getValue(a).displayOrder)
        assertEquals(100, all.getValue(b).displayOrder)
        assertEquals(1, all.getValue(child).displayOrder)
    }

    @Test fun savingDraftMovesItIntoSavedListWithoutDuplicateOne() = runBlocking {
        val noteDao = database.noteDao()
        val folderDao = database.folderDao()
        val repo = NoteRepository(noteDao, folderDao, database)
        val savedId = noteDao.insert(Note(title = "Existing saved", content = "", displayOrder = 1, createdAt = 100L))
        val firstDraftId = repo.saveDraft(Note(title = "First draft", content = "draft one"))
        val secondDraftId = repo.saveDraft(Note(title = "Second draft", content = "draft two"))
        repo.save(requireNotNull(noteDao.getById(secondDraftId)))
        assertEquals(1, requireNotNull(noteDao.getById(firstDraftId)).displayOrder)
        repo.save(requireNotNull(noteDao.getById(firstDraftId)))
        val all = noteDao.allForBackup().associateBy { it.id }
        assertEquals(1, all.getValue(firstDraftId).displayOrder)
        assertEquals(2, all.getValue(secondDraftId).displayOrder)
        assertEquals(3, all.getValue(savedId).displayOrder)
        assertEquals(false, all.getValue(firstDraftId).isDraft)
        assertEquals(false, all.getValue(secondDraftId).isDraft)
    }

    @Test fun savingFolderDraftMovesItIntoSavedFolderListWithoutDuplicateOne() = runBlocking {
        val noteDao = database.noteDao()
        val folderDao = database.folderDao()
        val repo = NoteRepository(noteDao, folderDao, database)
        val savedId = folderDao.insert(NoteFolder(name = "Existing", displayOrder = 1, createdAt = 100L))
        val firstDraftId = repo.saveFolderDraft("First draft folder")
        val secondDraftId = repo.saveFolderDraft("Second draft folder")
        repo.createFolder("Second draft folder", draftId = secondDraftId)
        assertEquals(1, requireNotNull(folderDao.getById(firstDraftId)).displayOrder)
        repo.createFolder("First draft folder", draftId = firstDraftId)
        val all = folderDao.getAll().associateBy { it.id }
        assertEquals(1, all.getValue(firstDraftId).displayOrder)
        assertEquals(2, all.getValue(secondDraftId).displayOrder)
        assertEquals(3, all.getValue(savedId).displayOrder)
        assertEquals(false, all.getValue(firstDraftId).isDraft)
        assertEquals(false, all.getValue(secondDraftId).isDraft)
    }

    @Test fun movingProtectedNoteAcrossEncryptedFolderBoundariesPreservesBothEncryptionLayers() = runBlocking {
        val noteDao = database.noteDao()
        val folderDao = database.folderDao()
        val repo = NoteRepository(noteDao, folderDao, database)
        val sourceId = repo.createFolder("Encrypted source")
        val targetId = repo.createFolder("Encrypted target")
        repo.encryptFolders(setOf(sourceId), "source-folder-pass".toCharArray(), "PASSWORD")
        repo.encryptFolders(setOf(targetId), "target-folder-pass".toCharArray(), "PASSWORD")

        val noteSalt = com.unique.select.notes.security.FolderCrypto.newSalt()
        val notePassword = "note-secret".toCharArray()
        val protected = Note(
            title = "Private title", content = "Private body", folderId = sourceId, encrypted = true,
            isProtected = true, protectionMethod = "PASSWORD",
            protectionHash = com.unique.select.notes.security.CredentialHasher.encode(notePassword),
            protectionSalt = noteSalt, displayOrder = 1
        )
        repo.save(protected, notePassword)
        val saved = noteDao.allForBackup().single()

        repo.moveToFolder(listOf(saved.id), null)
        val movedOut = requireNotNull(noteDao.getById(saved.id))
        val noteKey = com.unique.select.notes.security.FolderCrypto.deriveKey(notePassword, noteSalt)
        assertEquals("Private title", com.unique.select.notes.security.FolderCrypto.decrypt(movedOut.title, noteKey))
        assertEquals("Private body", com.unique.select.notes.security.FolderCrypto.decrypt(movedOut.content, noteKey))
        assertEquals(false, movedOut.encrypted)

        repo.moveToFolder(listOf(saved.id), targetId, "target-folder-pass".toCharArray())
        val movedIn = requireNotNull(noteDao.getById(saved.id))
        val folderKey = com.unique.select.notes.security.FolderCrypto.deriveKey("target-folder-pass".toCharArray(), requireNotNull(folderDao.getById(targetId)).salt!!)
        val noteCipherTitle = com.unique.select.notes.security.FolderCrypto.decrypt(movedIn.title, folderKey)
        val noteCipherBody = com.unique.select.notes.security.FolderCrypto.decrypt(movedIn.content, folderKey)
        assertEquals("Private title", com.unique.select.notes.security.FolderCrypto.decrypt(noteCipherTitle, noteKey))
        assertEquals("Private body", com.unique.select.notes.security.FolderCrypto.decrypt(noteCipherBody, noteKey))
        assertEquals(true, movedIn.encrypted)
    }

    @Test fun permanentDeletionCompactsRemainingNoteAndFolderNumbers() = runBlocking {
        val noteDao = database.noteDao()
        val folderDao = database.folderDao()
        val repo = NoteRepository(noteDao, folderDao, database)
        val firstNote = noteDao.insert(Note(title = "Delete me", content = "", displayOrder = 1, createdAt = 200L))
        val secondNote = noteDao.insert(Note(title = "Keep me", content = "", displayOrder = 2, createdAt = 100L))
        val firstFolder = folderDao.insert(NoteFolder(name = "Delete folder", displayOrder = 1, createdAt = 200L))
        val secondFolder = folderDao.insert(NoteFolder(name = "Keep folder", displayOrder = 2, createdAt = 100L))

        repo.permanentlyDelete(requireNotNull(noteDao.getById(firstNote)))
        repo.permanentlyDeleteFolder(requireNotNull(folderDao.getById(firstFolder)))

        assertEquals(1, requireNotNull(noteDao.getById(secondNote)).displayOrder)
        assertEquals(1, requireNotNull(folderDao.getById(secondFolder)).displayOrder)
    }

    @Test fun restoringHiddenOrTrashedNoteReinsertsAtTopWithoutDuplicateNumbers() = runBlocking {
        val noteDao = database.noteDao()
        val folderDao = database.folderDao()
        val repo = NoteRepository(noteDao, folderDao, database)
        val first = noteDao.insert(Note(title = "Existing", content = "", displayOrder = 1, createdAt = 200L))
        val second = noteDao.insert(Note(title = "Moved", content = "", displayOrder = 2, createdAt = 100L))

        repo.hide(requireNotNull(noteDao.getById(first)))
        assertEquals(1, requireNotNull(noteDao.getById(second)).displayOrder)
        repo.restore(requireNotNull(noteDao.getById(first)))
        val all = noteDao.allForBackup().associateBy { it.id }
        assertEquals(1, all.getValue(first).displayOrder)
        assertEquals(2, all.getValue(second).displayOrder)
        assertEquals(false, all.getValue(first).hidden)
    }

    @Test fun restoringFolderDraftAndArchivedFolderDoesNotDuplicatePositions() = runBlocking {
        val noteDao = database.noteDao()
        val folderDao = database.folderDao()
        val repo = NoteRepository(noteDao, folderDao, database)
        val first = folderDao.insert(NoteFolder(name = "Existing", displayOrder = 1, createdAt = 200L))
        val second = folderDao.insert(NoteFolder(name = "Archived", displayOrder = 2, createdAt = 100L))

        repo.archiveFolder(requireNotNull(folderDao.getById(first)))
        assertEquals(1, requireNotNull(folderDao.getById(second)).displayOrder)
        repo.restoreFolder(requireNotNull(folderDao.getById(first)))
        val all = folderDao.getAll().associateBy { it.id }
        assertEquals(1, all.getValue(first).displayOrder)
        assertEquals(2, all.getValue(second).displayOrder)
        assertEquals(false, all.getValue(first).archived)
    }

    @Test fun pinnedItemsReorderAcrossFoldersWithoutChangingListNumbers() = runBlocking {
        val noteDao = database.noteDao()
        val folderDao = database.folderDao()
        val firstFolder = folderDao.insert(NoteFolder(name = "Pinned parent one", displayOrder = 1))
        val secondFolder = folderDao.insert(NoteFolder(name = "Pinned parent two", displayOrder = 2))
        val first = noteDao.insert(Note(title = "Pinned one", content = "", folderId = firstFolder, pinnedToTop = true, pinnedOrder = 1, displayOrder = 1))
        val second = noteDao.insert(Note(title = "Pinned two", content = "", folderId = secondFolder, pinnedToTop = true, pinnedOrder = 2, displayOrder = 1))
        val repo = NoteRepository(noteDao, folderDao, database)

        repo.assignPinnedNoteOrder(second, 1)
        val items = noteDao.allForBackup().associateBy { it.id }
        assertEquals(2, items.getValue(first).pinnedOrder)
        assertEquals(1, items.getValue(second).pinnedOrder)
        assertEquals(1, items.getValue(first).displayOrder)
        assertEquals(1, items.getValue(second).displayOrder)
    }

    @Test fun deleteAllImmediatelyInvalidatesEveryRoomBackedCountSource() = runBlocking {
        val noteDao = database.noteDao()
        val folderDao = database.folderDao()
        val repo = NoteRepository(noteDao, folderDao, database)
        noteDao.insert(Note(title = "Saved", content = "", displayOrder = 1))
        noteDao.insert(Note(title = "Draft", content = "", isDraft = true, displayOrder = 1))
        folderDao.insert(NoteFolder(name = "Folder", displayOrder = 1))
        assertEquals(2, noteDao.activeNotes().first().size)
        assertEquals(1, folderDao.observeAll().first().size)

        repo.deleteAllNotes()

        assertEquals(0, noteDao.activeNotes().first().size)
        assertEquals(0, noteDao.hiddenNotes().first().size)
        assertEquals(0, noteDao.archivedNotes().first().size)
        assertEquals(0, noteDao.trashNotes().first().size)
        assertEquals(0, folderDao.observeAll().first().size)
    }


    @Test fun folderAttachmentsPersistAndAreScopedToTheirFolder() = runBlocking {
        val folderDao = database.folderDao()
        val attachmentDao = database.folderAttachmentDao()
        val folderId = folderDao.insert(NoteFolder(name = "Files", displayOrder = 1))
        attachmentDao.insert(FolderAttachment(folderId = folderId, name = "manual.pdf", mimeType = "application/pdf", path = "/tmp/manual.pdf", sizeBytes = 2048L))
        val saved = attachmentDao.getForFolder(folderId).single()
        assertEquals("manual.pdf", saved.name)
        assertEquals("application/pdf", saved.mimeType)
        assertEquals(2048L, saved.sizeBytes)
        attachmentDao.deleteForFolder(folderId)
        assertEquals(0, attachmentDao.getForFolder(folderId).size)
    }

    @Test fun folderPinToTopPersistsAndAppearsInPinnedOrder() = runBlocking {
        val folderDao = database.folderDao()
        val firstId = folderDao.insert(NoteFolder(name = "First", displayOrder = 1))
        val secondId = folderDao.insert(NoteFolder(name = "Second", displayOrder = 2))
        val repo = NoteRepository(database.noteDao(), folderDao, database)

        repo.setFolderPin(requireNotNull(folderDao.getById(secondId)), true)
        val pinned = folderDao.observeAll().first()
        assertEquals(true, requireNotNull(folderDao.getById(secondId)).pinnedToTop)
        assertEquals(secondId, pinned.first().id)
        repo.setFolderPin(requireNotNull(folderDao.getById(secondId)), false)
        assertEquals(false, requireNotNull(folderDao.getById(secondId)).pinnedToTop)
        assertEquals(firstId, folderDao.observeAll().first().first().id)
    }

}
