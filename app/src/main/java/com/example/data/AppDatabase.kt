package com.example.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

private val MIGRATION_2_3 = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE video_projects ADD COLUMN voiceoverVolume REAL NOT NULL DEFAULT 1.0")
        db.execSQL("ALTER TABLE video_projects ADD COLUMN bgmUri TEXT")
        db.execSQL("ALTER TABLE video_projects ADD COLUMN bgmTitle TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE video_projects ADD COLUMN bgmVolume REAL NOT NULL DEFAULT 0.35")
        db.execSQL("ALTER TABLE video_projects ADD COLUMN autoDuckBgm INTEGER NOT NULL DEFAULT 1")
        db.execSQL("ALTER TABLE video_projects ADD COLUMN clipTransition TEXT NOT NULL DEFAULT 'NONE'")
        db.execSQL("ALTER TABLE video_projects ADD COLUMN watermarkText TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE video_projects ADD COLUMN watermarkPosition TEXT NOT NULL DEFAULT 'TOP_RIGHT'")
        db.execSQL("ALTER TABLE video_projects ADD COLUMN watermarkOpacity REAL NOT NULL DEFAULT 0.75")
        db.execSQL("ALTER TABLE video_projects ADD COLUMN exportQuality TEXT NOT NULL DEFAULT '720P'")
    }
}

@Database(
    entities = [VideoProjectEntity::class],
    version = 3,
    exportSchema = false,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun projectDao(): ProjectDao

    companion object {
        @Volatile
        private var instance: AppDatabase? = null

        fun getInstance(context: Context): AppDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "framecut_studio.db",
                )
                    .addMigrations(MIGRATION_2_3)
                    .fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { instance = it }
            }
        }
    }
}
