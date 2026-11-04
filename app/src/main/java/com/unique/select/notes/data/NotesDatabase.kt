package com.unique.select.notes.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(entities = [Note::class, NoteFolder::class], version = 7, exportSchema = true)
abstract class NotesDatabase : RoomDatabase() {
    abstract fun noteDao(): NoteDao
    abstract fun folderDao(): FolderDao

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

        fun get(context: Context): NotesDatabase = INSTANCE ?: synchronized(this) {
            INSTANCE ?: Room.databaseBuilder(
                context.applicationContext,
                NotesDatabase::class.java,
                "inotify.db" // Retained for backup-era continuity; the new applicationId has a separate Android data sandbox.
            ).addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7).build().also { INSTANCE = it }
        }
    }
}
