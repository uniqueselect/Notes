package com.inotify.notes.data

class NoteRepository(private val dao: NoteDao) {
    val notes = dao.activeNotes()
    val hidden = dao.hiddenNotes()
    val trash = dao.trashNotes()
    val archived = dao.archivedNotes()

    suspend fun save(note: Note) {
        val now = System.currentTimeMillis()
        if (note.id == 0L) dao.insert(note.copy(updatedAt = now, createdAt = now))
        else dao.update(note.copy(updatedAt = now))
    }
    suspend fun pin(note: Note) = dao.setPinned(note.id, !note.pinned, System.currentTimeMillis())
    suspend fun hide(note: Note) = dao.setHidden(note.id, !note.hidden, System.currentTimeMillis())
    suspend fun archive(note: Note) = dao.setArchived(note.id, !note.archived, System.currentTimeMillis())
    suspend fun delete(note: Note) = dao.moveToTrash(note.id, System.currentTimeMillis())
    suspend fun restore(note: Note) = dao.restore(note.id, System.currentTimeMillis())
    suspend fun permanentlyDelete(note: Note) = dao.permanentlyDelete(note.id)
    suspend fun allForBackup() = dao.allForBackup()
    suspend fun import(notes: List<Note>) {
        notes.forEach { imported ->
            if (!dao.duplicateExists(imported.title, imported.content)) {
                dao.insert(imported.copy(id = 0))
            }
        }
    }
    suspend fun get(id: Long) = dao.getById(id)
}
