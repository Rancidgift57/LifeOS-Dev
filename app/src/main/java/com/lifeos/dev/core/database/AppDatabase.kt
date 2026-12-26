package com.lifeos.dev.core.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.lifeos.dev.core.automation.createEventTriggers
import com.lifeos.dev.data.local.dao.AutomationDao
import com.lifeos.dev.data.local.dao.KnowledgeDao
import com.lifeos.dev.data.local.dao.MonitoringDao
import com.lifeos.dev.data.local.dao.MusicDao
import com.lifeos.dev.data.local.entity.MusicTrackEntity
import com.lifeos.dev.data.local.entity.CheckEntity
import com.lifeos.dev.data.local.entity.EndpointEntity
import com.lifeos.dev.data.local.dao.NoteDao
import com.lifeos.dev.data.local.dao.ReminderDao
import com.lifeos.dev.data.local.dao.TaskDao
import com.lifeos.dev.data.local.entity.EventEntity
import com.lifeos.dev.data.local.entity.KnowledgeEntity
import com.lifeos.dev.data.local.entity.RuleEntity
import com.lifeos.dev.data.local.entity.NoteEntity
import com.lifeos.dev.data.local.entity.ReminderEntity
import com.lifeos.dev.data.local.entity.TaskEntity

@Database(entities = [NoteEntity::class, TaskEntity::class, ReminderEntity::class, KnowledgeEntity::class,
    EventEntity::class, RuleEntity::class,
    EndpointEntity::class, CheckEntity::class,
    MusicTrackEntity::class], version = 6, exportSchema = true)
abstract class AppDatabase : RoomDatabase() {
    abstract fun noteDao(): NoteDao
    abstract fun musicDao(): MusicDao
    abstract fun monitoringDao(): MonitoringDao
    abstract fun automationDao(): AutomationDao
    abstract fun knowledgeDao(): KnowledgeDao
    abstract fun taskDao(): TaskDao
    abstract fun reminderDao(): ReminderDao

    companion object {
        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS music_tracks (trackKey TEXT NOT NULL, title TEXT NOT NULL, " +
                            "artist TEXT NOT NULL, listenedMs INTEGER NOT NULL, sessions INTEGER NOT NULL, " +
                            "score REAL NOT NULL, skips INTEGER NOT NULL, replays INTEGER NOT NULL, " +
                            "lastPlayedAt INTEGER NOT NULL, lastSlot INTEGER NOT NULL, PRIMARY KEY(trackKey))"
                )
            }
        }

        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS endpoints (id TEXT NOT NULL, name TEXT NOT NULL, " +
                            "url TEXT NOT NULL, state TEXT NOT NULL, lastMillis INTEGER NOT NULL, " +
                            "lastCheckedAt INTEGER, PRIMARY KEY(id))"
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS checks (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                            "endpointId TEXT NOT NULL, state TEXT NOT NULL, millis INTEGER NOT NULL, " +
                            "checkedAt INTEGER NOT NULL)"
                )
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS events (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                            "type TEXT NOT NULL, subject TEXT NOT NULL, createdAt INTEGER NOT NULL, " +
                            "status TEXT NOT NULL, attempts INTEGER NOT NULL, result TEXT NOT NULL)"
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS rules (id TEXT NOT NULL, `trigger` TEXT NOT NULL, " +
                            "containsText TEXT NOT NULL, action TEXT NOT NULL, actionText TEXT NOT NULL, " +
                            "enabled INTEGER NOT NULL, lastRunAt INTEGER, PRIMARY KEY(id))"
                )
                createEventTriggers(db)
            }
        }

        // New installs skip migrations, so they need the triggers too
        private val onNewDatabase = object : RoomDatabase.Callback() {
            override fun onCreate(db: SupportSQLiteDatabase) = createEventTriggers(db)
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS knowledge (id TEXT NOT NULL, title TEXT NOT NULL, " +
                            "content TEXT NOT NULL, tags TEXT NOT NULL, category TEXT NOT NULL, " +
                            "source TEXT NOT NULL, createdAt INTEGER NOT NULL, " +
                            "updatedAt INTEGER NOT NULL, PRIMARY KEY(id))"
                )
            }
        }

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE notes ADD COLUMN pinned INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE notes ADD COLUMN favorite INTEGER NOT NULL DEFAULT 0")
            }
        }

        @Volatile
        private var instance: AppDatabase? = null

        fun get(context: Context): AppDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(
                context.applicationContext,
                AppDatabase::class.java,
                "lifeos.db"
            ).addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6)
                .addCallback(onNewDatabase).build().also { instance = it }
        }
    }
}
