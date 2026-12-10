package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        ChatMessageEntity::class,
        OfflineNoteEntity::class,
        OfflineTransactionEntity::class,
        OfflineKnowledgeEntity::class
    ],
    version = 3,
    exportSchema = false
)
abstract class BondhuDatabase : RoomDatabase() {
    abstract fun chatMessageDao(): ChatMessageDao
    abstract fun offlineNoteDao(): OfflineNoteDao
    abstract fun offlineTransactionDao(): OfflineTransactionDao
    abstract fun offlineKnowledgeDao(): OfflineKnowledgeDao

    companion object {
        @Volatile
        private var INSTANCE: BondhuDatabase? = null

        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE chat_messages ADD COLUMN imagePath TEXT")
            }
        }

        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS offline_notes (
                        id TEXT NOT NULL PRIMARY KEY,
                        title TEXT NOT NULL,
                        content TEXT NOT NULL,
                        category TEXT NOT NULL,
                        updatedAt INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS offline_transactions (
                        id TEXT NOT NULL PRIMARY KEY,
                        type TEXT NOT NULL,
                        provider TEXT NOT NULL,
                        recipient TEXT NOT NULL,
                        amount REAL NOT NULL,
                        note TEXT NOT NULL,
                        createdAt INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS offline_knowledge (
                        id TEXT NOT NULL PRIMARY KEY,
                        keywords TEXT NOT NULL,
                        question TEXT NOT NULL,
                        answerBn TEXT NOT NULL,
                        answerEn TEXT NOT NULL,
                        category TEXT NOT NULL,
                        isUserTaught INTEGER NOT NULL,
                        updatedAt INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        fun getInstance(context: Context): BondhuDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    BondhuDatabase::class.java,
                    "bondhu_ai_database"
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                    .fallbackToDestructiveMigration(dropAllTables = true)
                    .fallbackToDestructiveMigrationOnDowngrade(dropAllTables = true)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
