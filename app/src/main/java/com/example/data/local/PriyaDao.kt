package com.example.data.local

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Dao
interface PriyaDao {

    // =========================================================================
    // CONVERSATIONS
    // =========================================================================

    @Query("SELECT * FROM conversations WHERE isArchived = 0 AND isDeleted = 0 ORDER BY isPinned DESC, updatedAt DESC")
    fun getActiveConversations(): Flow<List<ConversationEntity>>

    @Query("SELECT * FROM conversations WHERE isArchived = 1 AND isDeleted = 0 ORDER BY updatedAt DESC")
    fun getArchivedConversations(): Flow<List<ConversationEntity>>

    @Query("SELECT * FROM conversations WHERE id = :id AND isDeleted = 0 LIMIT 1")
    suspend fun getConversationById(id: String): ConversationEntity?

    @Query("SELECT * FROM conversations WHERE projectId = :projectId AND isDeleted = 0 ORDER BY updatedAt DESC")
    fun getConversationsForProject(projectId: Long): Flow<List<ConversationEntity>>

    @Query("SELECT * FROM conversations WHERE isDeleted = 0 AND (title LIKE '%' || :query || '%' OR description LIKE '%' || :query || '%') ORDER BY updatedAt DESC")
    fun searchConversations(query: String): Flow<List<ConversationEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertConversation(conversation: ConversationEntity)

    @Update
    suspend fun updateConversation(conversation: ConversationEntity)

    @Query("UPDATE conversations SET isDeleted = 1, updatedAt = :timestamp WHERE id = :id")
    suspend fun softDeleteConversation(id: String, timestamp: Long = System.currentTimeMillis())

    @Query("UPDATE conversations SET messageCount = messageCount + 1, lastMessageTimestamp = :lastTimestamp, updatedAt = :lastTimestamp WHERE id = :id")
    suspend fun incrementConversationMessageStats(id: String, lastTimestamp: Long)

    @Query("DELETE FROM conversations WHERE id = :id")
    suspend fun deleteConversation(id: String)

    @Query("DELETE FROM conversations")
    suspend fun clearAllConversations()

    // =========================================================================
    // CHAT MESSAGES
    // =========================================================================

    @Query("SELECT * FROM chat_messages WHERE conversationId = :convId ORDER BY timestamp ASC")
    fun getMessagesForConversation(convId: String): Flow<List<ChatMessageEntity>>

    @Query("SELECT * FROM chat_messages WHERE conversationId = :convId ORDER BY timestamp DESC LIMIT :limit")
    suspend fun getRecentMessages(convId: String, limit: Int = 20): List<ChatMessageEntity>

    @Query("SELECT * FROM chat_messages WHERE content LIKE '%' || :query || '%' ORDER BY timestamp DESC LIMIT 50")
    suspend fun searchMessages(query: String): List<ChatMessageEntity>

    @Query("SELECT * FROM chat_messages WHERE id = :messageId LIMIT 1")
    suspend fun getMessageById(messageId: String): ChatMessageEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMessage(message: ChatMessageEntity)

    @Update
    suspend fun updateMessage(message: ChatMessageEntity)

    @Query("UPDATE chat_messages SET status = :status, latencyMs = :latencyMs, errorMessage = :errorMessage WHERE id = :id")
    suspend fun updateMessageStatus(id: String, status: String, latencyMs: Long = 0L, errorMessage: String? = null)

    @Query("DELETE FROM chat_messages WHERE conversationId = :convId")
    suspend fun deleteMessagesForConversation(convId: String)

    @Query("DELETE FROM chat_messages")
    suspend fun clearAllMessages()

    // =========================================================================
    // USER PREFERENCES (CONTINUUM)
    // =========================================================================

    @Query("SELECT * FROM user_preferences ORDER BY category ASC, preferenceKey ASC")
    fun getAllPreferences(): Flow<List<UserPreferenceEntity>>

    @Query("SELECT * FROM user_preferences WHERE preferenceKey = :key LIMIT 1")
    suspend fun getPreference(key: String): UserPreferenceEntity?

    @Query("SELECT * FROM user_preferences WHERE category = :category")
    suspend fun getPreferencesByCategory(category: String): List<UserPreferenceEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPreference(pref: UserPreferenceEntity)

    @Query("DELETE FROM user_preferences WHERE preferenceKey = :key")
    suspend fun deletePreference(key: String)

    @Query("DELETE FROM user_preferences")
    suspend fun clearAllPreferences()

    // =========================================================================
    // MEMORIES (CONTINUUM)
    // =========================================================================

    @Query("SELECT * FROM memories WHERE isDeleted = 0 ORDER BY isEnabled DESC, createdAt DESC")
    fun getAllMemories(): Flow<List<MemoryEntity>>

    @Query("SELECT * FROM memories WHERE isEnabled = 1 AND isDeleted = 0 AND isArchived = 0 ORDER BY importanceScore DESC, lastAccessedAt DESC")
    suspend fun getActiveMemoriesList(): List<MemoryEntity>

    @Query("SELECT * FROM memories WHERE isEnabled = 1 AND isDeleted = 0 AND isUserConfirmed = 1 ORDER BY importanceScore DESC, lastAccessedAt DESC")
    suspend fun getActiveApprovedMemories(): List<MemoryEntity>

    @Query("SELECT * FROM memories WHERE isEnabled = 1 AND isDeleted = 0 AND isUserConfirmed = 1 ORDER BY importanceScore DESC, lastAccessedAt DESC")
    fun getActiveApprovedMemoriesFlow(): Flow<List<MemoryEntity>>

    @Query("SELECT * FROM memories WHERE category = :category AND isDeleted = 0 ORDER BY createdAt DESC")
    fun getMemoriesByCategory(category: String): Flow<List<MemoryEntity>>

    @Query("SELECT * FROM memories WHERE isDeleted = 0 AND (title LIKE '%' || :query || '%' OR content LIKE '%' || :query || '%' OR normalizedSearchText LIKE '%' || :query || '%')")
    suspend fun searchMemories(query: String): List<MemoryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMemory(memory: MemoryEntity): Long

    @Update
    suspend fun updateMemory(memory: MemoryEntity)

    @Query("UPDATE memories SET lastAccessedAt = :timestamp WHERE id = :id")
    suspend fun markMemoryAccessed(id: Long, timestamp: Long = System.currentTimeMillis())

    @Query("UPDATE memories SET isDeleted = 1, updatedAt = :timestamp WHERE id = :id")
    suspend fun softDeleteMemory(id: Long, timestamp: Long = System.currentTimeMillis())

    @Delete
    suspend fun deleteMemory(memory: MemoryEntity)

    @Query("DELETE FROM memories WHERE id = :id")
    suspend fun deleteMemoryById(id: Long)

    @Query("DELETE FROM memories")
    suspend fun clearAllMemories()

    // =========================================================================
    // CONVERSATION SUMMARIES
    // =========================================================================

    @Query("SELECT * FROM conversation_summaries WHERE conversationId = :convId ORDER BY createdAt DESC")
    fun getSummariesForConversation(convId: String): Flow<List<ConversationSummaryEntity>>

    @Query("SELECT * FROM conversation_summaries WHERE conversationId = :convId ORDER BY createdAt DESC LIMIT 1")
    suspend fun getLatestSummaryForConversation(convId: String): ConversationSummaryEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSummary(summary: ConversationSummaryEntity): Long

    @Query("DELETE FROM conversation_summaries WHERE conversationId = :convId")
    suspend fun deleteSummariesForConversation(convId: String)

    // =========================================================================
    // ATTACHMENTS
    // =========================================================================

    @Query("SELECT * FROM attachments WHERE messageId = :messageId")
    suspend fun getAttachmentsForMessage(messageId: String): List<AttachmentEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAttachment(attachment: AttachmentEntity)

    @Query("DELETE FROM attachments WHERE messageId = :messageId")
    suspend fun deleteAttachmentsForMessage(messageId: String)

    // =========================================================================
    // PROJECT MEMORIES
    // =========================================================================

    @Query("SELECT * FROM project_memories WHERE projectId = :projectId ORDER BY updatedAt DESC")
    fun getMemoriesForProject(projectId: Long): Flow<List<ProjectMemoryEntity>>

    @Query("SELECT * FROM project_memories WHERE projectId = :projectId AND isUserConfirmed = 1 ORDER BY updatedAt DESC")
    suspend fun getApprovedMemoriesForProject(projectId: Long): List<ProjectMemoryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertProjectMemory(projectMemory: ProjectMemoryEntity): Long

    @Query("DELETE FROM project_memories WHERE id = :id")
    suspend fun deleteProjectMemory(id: Long)

    // =========================================================================
    // MEMORY AUDIT LOGS
    // =========================================================================

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAuditLog(log: MemoryAuditEntity)

    @Query("SELECT * FROM memory_audit_logs ORDER BY timestamp DESC LIMIT :limit")
    fun getRecentAuditLogs(limit: Int = 50): Flow<List<MemoryAuditEntity>>

    @Query("DELETE FROM memory_audit_logs")
    suspend fun clearAuditLogs()

    // =========================================================================
    // EXISTING ENTITIES (PROJECTS, TASKS, NOTES, COMMANDS, AUTOMATIONS)
    // =========================================================================

    @Query("SELECT * FROM projects ORDER BY createdAt DESC")
    fun getAllProjects(): Flow<List<ProjectEntity>>

    @Query("SELECT * FROM projects WHERE id = :id LIMIT 1")
    suspend fun getProjectById(id: Long): ProjectEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertProject(project: ProjectEntity): Long

    @Update
    suspend fun updateProject(project: ProjectEntity)

    @Delete
    suspend fun deleteProject(project: ProjectEntity)

    @Query("SELECT * FROM tasks ORDER BY isCompleted ASC, createdAt DESC")
    fun getAllTasks(): Flow<List<TaskEntity>>

    @Query("SELECT * FROM tasks WHERE projectId = :projId ORDER BY isCompleted ASC, createdAt DESC")
    fun getTasksForProject(projId: Long): Flow<List<TaskEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTask(task: TaskEntity): Long

    @Update
    suspend fun updateTask(task: TaskEntity)

    @Delete
    suspend fun deleteTask(task: TaskEntity)

    @Query("SELECT * FROM notes ORDER BY updatedAt DESC")
    fun getAllNotes(): Flow<List<NoteEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertNote(note: NoteEntity): Long

    @Update
    suspend fun updateNote(note: NoteEntity)

    @Delete
    suspend fun deleteNote(note: NoteEntity)

    @Query("SELECT * FROM custom_commands ORDER BY isFavorite DESC, createdAt DESC")
    fun getAllCustomCommands(): Flow<List<CustomCommandEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCustomCommand(cmd: CustomCommandEntity): Long

    @Delete
    suspend fun deleteCustomCommand(cmd: CustomCommandEntity)

    @Query("SELECT * FROM automations ORDER BY isEnabled DESC")
    fun getAllAutomations(): Flow<List<AutomationEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAutomation(automation: AutomationEntity): Long

    @Update
    suspend fun updateAutomation(automation: AutomationEntity)

    @Delete
    suspend fun deleteAutomation(automation: AutomationEntity)

    // =========================================================================
    // LEARNING DATASET (Consent-Based Fine-Tuning Corpus)
    // =========================================================================

    @Query("SELECT * FROM learning_dataset ORDER BY timestamp DESC")
    fun getAllDatasetExamples(): Flow<List<LearningDatasetEntity>>

    @Query("SELECT * FROM learning_dataset WHERE approvalStatus = :status ORDER BY timestamp DESC")
    fun getDatasetByStatus(status: String): Flow<List<LearningDatasetEntity>>

    @Query("SELECT * FROM learning_dataset WHERE approvalStatus = 'APPROVED' ORDER BY timestamp ASC")
    suspend fun getApprovedDatasetExamples(): List<LearningDatasetEntity>

    @Query("SELECT * FROM learning_dataset WHERE approvalStatus IN ('APPROVED', 'PENDING') AND qualityScore >= 0.6 ORDER BY timestamp ASC")
    suspend fun getEligibleForExport(): List<LearningDatasetEntity>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertDatasetExample(item: LearningDatasetEntity): Long

    @Update
    suspend fun updateDatasetExample(item: LearningDatasetEntity)

    @Query("UPDATE learning_dataset SET approvalStatus = :status, rejectionReason = :reason WHERE id = :id")
    suspend fun updateApprovalStatus(id: Long, status: String, reason: String? = null)

    @Query("DELETE FROM learning_dataset WHERE id = :id")
    suspend fun deleteDatasetExample(id: Long)

    @Query("DELETE FROM learning_dataset WHERE approvalStatus = 'REJECTED'")
    suspend fun clearRejectedExamples()

    @Query("SELECT COUNT(*) FROM learning_dataset WHERE approvalStatus = :status")
    suspend fun countByStatus(status: String): Int

    @Query("SELECT COUNT(*) FROM learning_dataset WHERE approvalStatus = :status")
    fun countByStatusFlow(status: String): Flow<Int>

    @Query("SELECT COUNT(*) FROM learning_dataset")
    fun countAllDatasetFlow(): Flow<Int>

    @Query("SELECT COUNT(*) FROM learning_dataset WHERE fingerprint = :fingerprint")
    suspend fun countByFingerprint(fingerprint: String): Int

    // =========================================================================
    // LOCAL MODELS (Open-Weight Local AI Models Registry)
    // =========================================================================

    @Query("SELECT * FROM local_models ORDER BY installedAt DESC")
    fun getAllLocalModels(): Flow<List<LocalModelEntity>>

    @Query("SELECT * FROM local_models WHERE isActive = 1 LIMIT 1")
    suspend fun getActiveLocalModel(): LocalModelEntity?

    @Query("SELECT * FROM local_models WHERE isActive = 1 LIMIT 1")
    fun getActiveLocalModelFlow(): Flow<LocalModelEntity?>

    @Query("SELECT * FROM local_models WHERE modelId = :modelId LIMIT 1")
    suspend fun getLocalModelById(modelId: String): LocalModelEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertLocalModel(model: LocalModelEntity)

    @Update
    suspend fun updateLocalModel(model: LocalModelEntity)

    @Query("UPDATE local_models SET isActive = CASE WHEN modelId = :modelId THEN 1 ELSE 0 END")
    suspend fun setActiveModel(modelId: String)

    @Query("DELETE FROM local_models WHERE modelId = :modelId")
    suspend fun deleteLocalModel(modelId: String)
}
