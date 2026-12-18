package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        ConversationEntity::class,
        ChatMessageEntity::class,
        UserPreferenceEntity::class,
        MemoryEntity::class,
        ConversationSummaryEntity::class,
        AttachmentEntity::class,
        ProjectMemoryEntity::class,
        MemoryAuditEntity::class,
        ProjectEntity::class,
        TaskEntity::class,
        NoteEntity::class,
        CustomCommandEntity::class,
        AutomationEntity::class,
        LearningDatasetEntity::class,
        LocalModelEntity::class
    ],
    version = 3,
    exportSchema = false
)
abstract class PriyaDatabase : RoomDatabase() {
    abstract fun priyaDao(): PriyaDao

    companion object {
        @Volatile
        private var INSTANCE: PriyaDatabase? = null

        /**
         * Explicit Migration from Room Schema v1 to v2 (PRIYA CONTINUUM).
         * Preserves 100% of existing user conversations, messages, memories, and projects.
         */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // 1. Upgrade conversations table
                db.execSQL("ALTER TABLE conversations ADD COLUMN description TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE conversations ADD COLUMN isDeleted INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE conversations ADD COLUMN category TEXT NOT NULL DEFAULT 'general'")
                db.execSQL("ALTER TABLE conversations ADD COLUMN projectId INTEGER DEFAULT NULL")
                db.execSQL("ALTER TABLE conversations ADD COLUMN messageCount INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE conversations ADD COLUMN lastMessageTimestamp INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE conversations ADD COLUMN metadataJson TEXT NOT NULL DEFAULT '{}'")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_conversations_updatedAt ON conversations(updatedAt)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_conversations_isPinned_updatedAt ON conversations(isPinned, updatedAt)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_conversations_isArchived ON conversations(isArchived)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_conversations_isDeleted ON conversations(isDeleted)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_conversations_projectId ON conversations(projectId)")

                // 2. Upgrade chat_messages table
                db.execSQL("ALTER TABLE chat_messages ADD COLUMN contentType TEXT NOT NULL DEFAULT 'text'")
                db.execSQL("ALTER TABLE chat_messages ADD COLUMN model TEXT NOT NULL DEFAULT 'gemini-2.5-flash'")
                db.execSQL("ALTER TABLE chat_messages ADD COLUMN editTimestamp INTEGER DEFAULT NULL")
                db.execSQL("ALTER TABLE chat_messages ADD COLUMN status TEXT NOT NULL DEFAULT 'completed'")
                db.execSQL("ALTER TABLE chat_messages ADD COLUMN tokenUsage INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE chat_messages ADD COLUMN latencyMs INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE chat_messages ADD COLUMN errorMessage TEXT DEFAULT NULL")
                db.execSQL("ALTER TABLE chat_messages ADD COLUMN parentMessageId TEXT DEFAULT NULL")
                db.execSQL("ALTER TABLE chat_messages ADD COLUMN toolCallMetadata TEXT DEFAULT NULL")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_chat_messages_conversationId ON chat_messages(conversationId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_chat_messages_timestamp ON chat_messages(timestamp)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_chat_messages_conversationId_timestamp ON chat_messages(conversationId, timestamp)")

                // 3. Upgrade memories table
                db.execSQL("ALTER TABLE memories ADD COLUMN normalizedSearchText TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE memories ADD COLUMN sourceConversationId TEXT DEFAULT NULL")
                db.execSQL("ALTER TABLE memories ADD COLUMN sourceMessageId TEXT DEFAULT NULL")
                db.execSQL("ALTER TABLE memories ADD COLUMN updatedAt INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE memories ADD COLUMN lastAccessedAt INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE memories ADD COLUMN expiresAt INTEGER DEFAULT NULL")
                db.execSQL("ALTER TABLE memories ADD COLUMN isUserConfirmed INTEGER NOT NULL DEFAULT 1")
                db.execSQL("ALTER TABLE memories ADD COLUMN confidence REAL NOT NULL DEFAULT 1.0")
                db.execSQL("ALTER TABLE memories ADD COLUMN importanceScore REAL NOT NULL DEFAULT 1.0")
                db.execSQL("ALTER TABLE memories ADD COLUMN isArchived INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE memories ADD COLUMN isDeleted INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE memories ADD COLUMN provenance TEXT NOT NULL DEFAULT 'user_approved'")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_memories_category ON memories(category)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_memories_createdAt ON memories(createdAt)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_memories_isEnabled ON memories(isEnabled)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_memories_isDeleted ON memories(isDeleted)")

                // 4. Create new table: user_preferences
                db.execSQL("""
                    CREATE TABLE IF NOT EXISTS user_preferences (
                        preferenceKey TEXT PRIMARY KEY NOT NULL,
                        typedValue TEXT NOT NULL,
                        category TEXT NOT NULL,
                        createdAt INTEGER NOT NULL,
                        updatedAt INTEGER NOT NULL,
                        source TEXT NOT NULL,
                        confidence REAL NOT NULL,
                        isUserConfirmed INTEGER NOT NULL,
                        expiresAt INTEGER DEFAULT NULL
                    )
                """)
                db.execSQL("CREATE INDEX IF NOT EXISTS index_user_preferences_category ON user_preferences(category)")

                // 5. Create new table: conversation_summaries
                db.execSQL("""
                    CREATE TABLE IF NOT EXISTS conversation_summaries (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        conversationId TEXT NOT NULL,
                        summaryText TEXT NOT NULL,
                        coveredMessageRange TEXT NOT NULL,
                        summaryType TEXT NOT NULL,
                        tokenEstimate INTEGER NOT NULL,
                        createdAt INTEGER NOT NULL,
                        updatedAt INTEGER NOT NULL
                    )
                """)
                db.execSQL("CREATE INDEX IF NOT EXISTS index_conversation_summaries_conversationId ON conversation_summaries(conversationId)")

                // 6. Create new table: attachments
                db.execSQL("""
                    CREATE TABLE IF NOT EXISTS attachments (
                        id TEXT PRIMARY KEY NOT NULL,
                        messageId TEXT NOT NULL,
                        mediaType TEXT NOT NULL,
                        mimeType TEXT NOT NULL,
                        localUri TEXT NOT NULL,
                        fileName TEXT NOT NULL,
                        fileSize INTEGER NOT NULL,
                        checksum TEXT DEFAULT NULL,
                        createdAt INTEGER NOT NULL
                    )
                """)
                db.execSQL("CREATE INDEX IF NOT EXISTS index_attachments_messageId ON attachments(messageId)")

                // 7. Create new table: project_memories
                db.execSQL("""
                    CREATE TABLE IF NOT EXISTS project_memories (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        projectId INTEGER NOT NULL,
                        projectName TEXT NOT NULL,
                        keyPreference TEXT NOT NULL,
                        content TEXT NOT NULL,
                        isUserConfirmed INTEGER NOT NULL,
                        createdAt INTEGER NOT NULL,
                        updatedAt INTEGER NOT NULL
                    )
                """)
                db.execSQL("CREATE INDEX IF NOT EXISTS index_project_memories_projectId ON project_memories(projectId)")

                // 8. Create new table: memory_audit_logs
                db.execSQL("""
                    CREATE TABLE IF NOT EXISTS memory_audit_logs (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        actionType TEXT NOT NULL,
                        memoryId INTEGER DEFAULT NULL,
                        entityType TEXT NOT NULL,
                        detailsRedacted TEXT NOT NULL,
                        timestamp INTEGER NOT NULL
                    )
                """)
                db.execSQL("CREATE INDEX IF NOT EXISTS index_memory_audit_logs_timestamp ON memory_audit_logs(timestamp)")

                // 9. Indices for existing tables
                db.execSQL("CREATE INDEX IF NOT EXISTS index_tasks_projectId ON tasks(projectId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_notes_projectId ON notes(projectId)")
            }
        }

        /**
         * Explicit Migration from Room Schema v2 to v3 (Continuous Learning & Local AI Engine).
         * Adds learning_dataset and local_models tables with indices.
         */
        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // 1. Create table learning_dataset
                db.execSQL("""
                    CREATE TABLE IF NOT EXISTS learning_dataset (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        userPrompt TEXT NOT NULL,
                        assistantResponse TEXT NOT NULL,
                        language TEXT NOT NULL DEFAULT 'hi',
                        topic TEXT NOT NULL DEFAULT 'general',
                        contextReferences TEXT NOT NULL DEFAULT '',
                        userFeedback TEXT NOT NULL DEFAULT 'none',
                        qualityScore REAL NOT NULL DEFAULT 1.0,
                        approvalStatus TEXT NOT NULL DEFAULT 'PENDING',
                        rejectionReason TEXT DEFAULT NULL,
                        fingerprint TEXT NOT NULL,
                        sourceConversationId TEXT DEFAULT NULL,
                        timestamp INTEGER NOT NULL
                    )
                """)
                db.execSQL("CREATE INDEX IF NOT EXISTS index_learning_dataset_approvalStatus ON learning_dataset(approvalStatus)")
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_learning_dataset_fingerprint ON learning_dataset(fingerprint)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_learning_dataset_timestamp ON learning_dataset(timestamp)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_learning_dataset_language ON learning_dataset(language)")

                // 2. Create table local_models
                db.execSQL("""
                    CREATE TABLE IF NOT EXISTS local_models (
                        modelId TEXT PRIMARY KEY NOT NULL,
                        displayName TEXT NOT NULL,
                        architecture TEXT NOT NULL,
                        format TEXT NOT NULL,
                        localPath TEXT NOT NULL,
                        fileSizeBytes INTEGER NOT NULL DEFAULT 0,
                        parameterCount TEXT NOT NULL DEFAULT '1.5B',
                        quantization TEXT NOT NULL DEFAULT 'Q4_K_M',
                        sha256Checksum TEXT NOT NULL DEFAULT '',
                        license TEXT NOT NULL DEFAULT 'Apache-2.0 / Open-Weight',
                        isActive INTEGER NOT NULL DEFAULT 0,
                        compatibilityStatus TEXT NOT NULL DEFAULT 'COMPATIBLE',
                        lastEvaluatedScore REAL NOT NULL DEFAULT 0.0,
                        installedAt INTEGER NOT NULL
                    )
                """)
                db.execSQL("CREATE INDEX IF NOT EXISTS index_local_models_isActive ON local_models(isActive)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_local_models_format ON local_models(format)")
            }
        }

        fun getDatabase(context: Context): PriyaDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    PriyaDatabase::class.java,
                    "priya_ai_database"
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                    .fallbackToDestructiveMigrationOnDowngrade()
                    .build()
                INSTANCE = instance
                instance
            }
        }
    }
}
