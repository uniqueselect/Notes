package com.unique.select.notes.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(entities = [Note::class, NoteFolder::class, FolderAttachment::class], version = 17, exportSchema = true)
abstract class NotesDatabase : RoomDatabase() {
    abstract fun noteDao(): NoteDao
    abstract fun folderDao(): FolderDao
    abstract fun folderAttachmentDao(): FolderAttachmentDao

    companion object {
        @Volatile private var INSTANCE: NotesDatabase? = null
        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE notes ADD COLUMN folderId INTEGER")
                db.execSQL("CREATE TABLE IF NOT EXISTS note_folders (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, name TEXT NOT NULL, pinned INTEGER NOT NULL, encrypted INTEGER NOT NULL, passwordHash TEXT, salt TEXT, createdAt INTEGER NOT NULL, updatedAt INTEGER NOT NULL)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_notes_folderId ON notes(folderId)")
            }
        }

        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE notes ADD COLUMN encrypted INTEGER NOT NULL DEFAULT 0")
            }
        }

        private val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE notes ADD COLUMN pinnedToTop INTEGER NOT NULL DEFAULT 0")
            }
        }

        private val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE notes ADD COLUMN isDraft INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE note_folders ADD COLUMN authMethod TEXT NOT NULL DEFAULT 'PASSWORD'")
                db.execSQL("ALTER TABLE note_folders ADD COLUMN pinnedToTop INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE note_folders ADD COLUMN isDraft INTEGER NOT NULL DEFAULT 0")
            }
        }

        private val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE notes ADD COLUMN displayOrder INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE note_folders ADD COLUMN displayOrder INTEGER NOT NULL DEFAULT 0")
                db.execSQL("UPDATE notes SET displayOrder = (SELECT COUNT(*) + 1 FROM notes AS newer WHERE newer.createdAt > notes.createdAt OR (newer.createdAt = notes.createdAt AND newer.id > notes.id))")
                db.execSQL("UPDATE note_folders SET displayOrder = (SELECT COUNT(*) + 1 FROM note_folders AS newer WHERE newer.createdAt > note_folders.createdAt OR (newer.createdAt = note_folders.createdAt AND newer.id > note_folders.id))")
            }
        }

        private val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE notes ADD COLUMN expiresAt INTEGER")
                db.execSQL("ALTER TABLE notes ADD COLUMN expireAction TEXT")
                db.execSQL("ALTER TABLE note_folders ADD COLUMN hidden INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE note_folders ADD COLUMN expiresAt INTEGER")
                db.execSQL("ALTER TABLE note_folders ADD COLUMN expireAction TEXT")
            }
        }

        private val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE note_folders ADD COLUMN biometricWrappedKey TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE note_folders ADD COLUMN biometricKeyAlias TEXT NOT NULL DEFAULT ''")
            }
        }

        private val MIGRATION_8_9 = object : Migration(8, 9) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE note_folders ADD COLUMN archived INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE note_folders ADD COLUMN deletedAt INTEGER")
            }
        }

        private val MIGRATION_9_10 = object : Migration(9, 10) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE note_folders ADD COLUMN pinnedNotification INTEGER NOT NULL DEFAULT 0")
            }
        }

        private val MIGRATION_10_11 = object : Migration(10, 11) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE notes ADD COLUMN imagePath TEXT")
                db.execSQL("ALTER TABLE note_folders ADD COLUMN coverImagePath TEXT")
            }
        }

        private val MIGRATION_11_12 = object : Migration(11, 12) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE notes ADD COLUMN isProtected INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE notes ADD COLUMN protectionMethod TEXT NOT NULL DEFAULT 'PASSWORD'")
                db.execSQL("ALTER TABLE notes ADD COLUMN protectionHash TEXT")
                db.execSQL("ALTER TABLE notes ADD COLUMN protectionSalt TEXT")
                db.execSQL("ALTER TABLE notes ADD COLUMN biometricWrappedKey TEXT")
                db.execSQL("ALTER TABLE notes ADD COLUMN biometricKeyAlias TEXT")
            }
        }

        private val MIGRATION_12_13 = object : Migration(12, 13) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE INDEX IF NOT EXISTS index_notes_deletedAt_hidden_archived_pinnedToTop_displayOrder_createdAt ON notes(deletedAt, hidden, archived, pinnedToTop, displayOrder, createdAt)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_notes_folderId_deletedAt ON notes(folderId, deletedAt)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_notes_isProtected_isDraft_deletedAt ON notes(isProtected, isDraft, deletedAt)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_note_folders_hidden_archived_deletedAt_pinnedToTop_displayOrder ON note_folders(hidden, archived, deletedAt, pinnedToTop, displayOrder)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_note_folders_pinnedNotification_deletedAt ON note_folders(pinnedNotification, deletedAt)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_note_folders_name ON note_folders(name)")
            }
        }

        private val MIGRATION_13_14 = object : Migration(13, 14) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE note_folders ADD COLUMN parentFolderId INTEGER")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_note_folders_parentFolderId ON note_folders(parentFolderId)")
            }
        }

        private val MIGRATION_14_15 = object : Migration(14, 15) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE notes ADD COLUMN pinnedOrder INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE note_folders ADD COLUMN pinnedOrder INTEGER NOT NULL DEFAULT 0")
                db.execSQL("UPDATE notes SET pinnedOrder = displayOrder WHERE pinnedToTop = 1")
                db.execSQL("UPDATE note_folders SET pinnedOrder = displayOrder WHERE pinnedToTop = 1")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_notes_pinnedToTop_pinnedOrder ON notes(pinnedToTop, pinnedOrder)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_note_folders_pinnedToTop_pinnedOrder ON note_folders(pinnedToTop, pinnedOrder)")
            }
        }

        private val MIGRATION_15_16 = object : Migration(15, 16) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE notes ADD COLUMN fileAttachmentPath TEXT")
                db.execSQL("ALTER TABLE notes ADD COLUMN fileAttachmentName TEXT")
                db.execSQL("ALTER TABLE notes ADD COLUMN fileAttachmentMimeType TEXT")
            }
        }

        private val MIGRATION_16_17 = object : Migration(16, 17) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS folder_attachments (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, folderId INTEGER NOT NULL, name TEXT NOT NULL, mimeType TEXT NOT NULL, path TEXT NOT NULL, sizeBytes INTEGER NOT NULL, createdAt INTEGER NOT NULL)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_folder_attachments_folderId_createdAt ON folder_attachments(folderId, createdAt)")
            }
        }

        private fun resolveDatabaseName(context: Context): String {
            val oldFile = context.getDatabasePath("inotify.db")
            val newFile = context.getDatabasePath("unique.select.notes.db")
            if (newFile.exists() || !oldFile.exists()) return "unique.select.notes.db"

            // Migrate the physical file only after SQLite has checkpointed its WAL.
            // If the checkpoint or rename fails, keep using the original file rather
            // than risk losing notes during an in-place update.
            val migrated = runCatching {
                SQLiteDatabase.openDatabase(oldFile.absolutePath, null, SQLiteDatabase.OPEN_READWRITE).use { sqlite ->
                    sqlite.rawQuery("PRAGMA wal_checkpoint(TRUNCATE)", null).use { cursor ->
                        check(cursor.moveToFirst() && cursor.getInt(0) == 0) { "Database WAL checkpoint is busy." }
                    }
                }
                val wal = java.io.File(oldFile.absolutePath + "-wal")
                val shm = java.io.File(oldFile.absolutePath + "-shm")
                val journal = java.io.File(oldFile.absolutePath + "-journal")
                check(!wal.exists() || wal.length() == 0L) { "Database WAL is not empty after checkpoint." }
                check(!journal.exists()) { "A rollback journal remains after database recovery." }
                if (wal.exists()) check(wal.delete()) { "Could not remove the empty database WAL." }
                if (shm.exists()) check(shm.delete()) { "Could not remove the database shared-memory file." }
                check(oldFile.renameTo(newFile)) { "Could not rename the existing database." }
                true
            }.getOrElse { error ->
                android.util.Log.e("UniqueSelectNotes", "Keeping legacy database filename to protect user data", error)
                false
            }
            return if (migrated || newFile.exists()) "unique.select.notes.db" else "inotify.db"
        }

        fun get(context: Context): NotesDatabase = INSTANCE ?: synchronized(this) {
            INSTANCE ?: Room.databaseBuilder(
                context.applicationContext,
                NotesDatabase::class.java,
                resolveDatabaseName(context)
            ).addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8, MIGRATION_8_9, MIGRATION_9_10, MIGRATION_10_11, MIGRATION_11_12, MIGRATION_12_13, MIGRATION_13_14, MIGRATION_14_15, MIGRATION_15_16, MIGRATION_16_17).build().also { INSTANCE = it }
        }
    }
}
