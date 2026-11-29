package com.chaosnoteviewer.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

// Version 5 = PRAGMA user_version of the latest core/storage/migrations file. A new migration there
// means a new version here plus a Room Migration that runs the same SQL.
@Database(entities = [NoteEntity::class, SyncStateEntity::class], version = 5, exportSchema = true)
abstract class AppDatabase : RoomDatabase() {
    abstract fun notes(): NoteDao
    abstract fun syncState(): SyncStateDao

    companion object {
        const val FILE_NAME = "notes.db"

        fun open(context: Context): AppDatabase =
            Room.databaseBuilder(context.applicationContext, AppDatabase::class.java, FILE_NAME)
                .addMigrations(MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5)
                .build()

        // core/storage/migrations/003_starred.sql (the stars other devices already set are fetched by
        // NotesRepository.repairStarsOnce at the next start)
        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE notes ADD COLUMN starred INTEGER NOT NULL DEFAULT 0 CHECK (starred IN (0, 1))")
            }
        }

        // core/storage/migrations/004_tags.sql (tags other devices already set: NotesRepository.repairPulledFieldsOnce)
        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE notes ADD COLUMN tags TEXT NOT NULL DEFAULT '[]'")
            }
        }

        // core/storage/migrations/005_images.sql (pictures likewise)
        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE notes ADD COLUMN images TEXT NOT NULL DEFAULT '{}'")
            }
        }
    }
}
