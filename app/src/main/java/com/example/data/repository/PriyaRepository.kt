package com.example.data.repository

import android.content.Context
import com.example.data.continuum.PriyaContinuumEngine
import com.example.data.local.*
import kotlinx.coroutines.flow.Flow

class PriyaRepository(
    private val dao: PriyaDao,
    context: Context? = null
) {

    // CONTINUUM Memory Intelligence Engine
    val continuumEngine: PriyaContinuumEngine? = context?.let { PriyaContinuumEngine(it, dao) }

    // Firebase Firestore Cloud Sync Engine
    val firestoreSync: PriyaFirestoreSync = PriyaFirestoreSync(context)

    // =========================================================================
    // CONVERSATIONS
    // =========================================================================

    val activeConversations: Flow<List<ConversationEntity>> = dao.getActiveConversations()
    val archivedConversations: Flow<List<ConversationEntity>> = dao.getArchivedConversations()

    suspend fun getConversationById(id: String) = dao.getConversationById(id)
    fun getConversationsForProject(projectId: Long) = dao.getConversationsForProject(projectId)
    fun searchConversations(query: String) = dao.searchConversations(query)
    
    suspend fun insertConversation(conversation: ConversationEntity) {
        dao.insertConversation(conversation)
        firestoreSync.syncConversation(conversation)
    }

    suspend fun updateConversation(conversation: ConversationEntity) {
        dao.updateConversation(conversation)
        firestoreSync.syncConversation(conversation)
    }

    suspend fun softDeleteConversation(id: String) {
        dao.softDeleteConversation(id)
        firestoreSync.deleteCloudConversation(id)
    }

    suspend fun incrementConversationMessageStats(id: String, timestamp: Long = System.currentTimeMillis()) =
        dao.incrementConversationMessageStats(id, timestamp)

    suspend fun deleteConversation(id: String) {
        dao.deleteConversation(id)
        firestoreSync.deleteCloudConversation(id)
    }

    suspend fun clearAllConversations() = dao.clearAllConversations()

    /**
     * Restores conversation history and messages from Firebase Firestore into local Room cache.
     */
    suspend fun syncCloudConversations(explicitUserId: String? = null): Result<Int> {
        return firestoreSync.restoreConversationsFromCloud(
            onConversationRestored = { conv ->
                dao.insertConversation(conv)
            },
            onMessageRestored = { msg ->
                dao.insertMessage(msg)
            },
            explicitUserId = explicitUserId
        )
    }

    // =========================================================================
    // CHAT MESSAGES
    // =========================================================================

    fun getMessagesForConversation(convId: String): Flow<List<ChatMessageEntity>> =
        dao.getMessagesForConversation(convId)

    suspend fun getRecentMessages(convId: String, limit: Int = 20) =
        dao.getRecentMessages(convId, limit)

    suspend fun searchMessages(query: String) = dao.searchMessages(query)
    suspend fun getMessageById(id: String) = dao.getMessageById(id)

    suspend fun insertMessage(message: ChatMessageEntity) {
        dao.insertMessage(message)
        firestoreSync.syncChatMessage(message)
    }

    suspend fun updateMessage(message: ChatMessageEntity) {
        dao.updateMessage(message)
        firestoreSync.syncChatMessage(message)
    }

    suspend fun updateMessageStatus(id: String, status: String, latencyMs: Long = 0L, errorMessage: String? = null) {
        dao.updateMessageStatus(id, status, latencyMs, errorMessage)
        val updated = dao.getMessageById(id)
        if (updated != null) {
            firestoreSync.syncChatMessage(updated)
        }
    }

    suspend fun deleteMessagesForConversation(convId: String) = dao.deleteMessagesForConversation(convId)
    suspend fun clearAllMessages() = dao.clearAllMessages()

    // =========================================================================
    // USER PREFERENCES (CONTINUUM)
    // =========================================================================

    val allPreferences: Flow<List<UserPreferenceEntity>> = dao.getAllPreferences()
    suspend fun getPreference(key: String) = dao.getPreference(key)
    suspend fun getPreferencesByCategory(category: String) = dao.getPreferencesByCategory(category)
    suspend fun insertPreference(pref: UserPreferenceEntity) = dao.insertPreference(pref)
    suspend fun deletePreference(key: String) = dao.deletePreference(key)
    suspend fun clearAllPreferences() = dao.clearAllPreferences()

    // =========================================================================
    // MEMORIES (CONTINUUM)
    // =========================================================================

    val allMemories: Flow<List<MemoryEntity>> = dao.getAllMemories()
    suspend fun getActiveMemoriesList(): List<MemoryEntity> = dao.getActiveMemoriesList()
    suspend fun getActiveApprovedMemories(): List<MemoryEntity> = dao.getActiveApprovedMemories()
    fun getMemoriesByCategory(category: String) = dao.getMemoriesByCategory(category)
    suspend fun searchMemories(query: String) = dao.searchMemories(query)
    suspend fun insertMemory(memory: MemoryEntity) = dao.insertMemory(memory)
    suspend fun updateMemory(memory: MemoryEntity) = dao.updateMemory(memory)
    suspend fun markMemoryAccessed(id: Long) = dao.markMemoryAccessed(id)
    suspend fun softDeleteMemory(id: Long) = dao.softDeleteMemory(id)
    suspend fun deleteMemory(memory: MemoryEntity) = dao.deleteMemory(memory)
    suspend fun deleteMemoryById(id: Long) = dao.deleteMemoryById(id)
    suspend fun clearAllMemories() = dao.clearAllMemories()

    // =========================================================================
    // CONVERSATION SUMMARIES
    // =========================================================================

    fun getSummariesForConversation(convId: String) = dao.getSummariesForConversation(convId)
    suspend fun getLatestSummaryForConversation(convId: String) = dao.getLatestSummaryForConversation(convId)
    suspend fun insertSummary(summary: ConversationSummaryEntity) = dao.insertSummary(summary)
    suspend fun deleteSummariesForConversation(convId: String) = dao.deleteSummariesForConversation(convId)

    // =========================================================================
    // ATTACHMENTS
    // =========================================================================

    suspend fun getAttachmentsForMessage(messageId: String) = dao.getAttachmentsForMessage(messageId)
    suspend fun insertAttachment(attachment: AttachmentEntity) = dao.insertAttachment(attachment)
    suspend fun deleteAttachmentsForMessage(messageId: String) = dao.deleteAttachmentsForMessage(messageId)

    // =========================================================================
    // PROJECT MEMORIES
    // =========================================================================

    fun getMemoriesForProject(projectId: Long) = dao.getMemoriesForProject(projectId)
    suspend fun getApprovedMemoriesForProject(projectId: Long) = dao.getApprovedMemoriesForProject(projectId)
    suspend fun insertProjectMemory(pm: ProjectMemoryEntity) = dao.insertProjectMemory(pm)
    suspend fun deleteProjectMemory(id: Long) = dao.deleteProjectMemory(id)

    // =========================================================================
    // MEMORY AUDIT LOGS
    // =========================================================================

    fun getRecentAuditLogs(limit: Int = 50) = dao.getRecentAuditLogs(limit)
    suspend fun insertAuditLog(log: MemoryAuditEntity) = dao.insertAuditLog(log)
    suspend fun clearAuditLogs() = dao.clearAuditLogs()

    // =========================================================================
    // PROJECTS, TASKS, NOTES, COMMANDS, AUTOMATIONS (CORE PRESERVED)
    // =========================================================================

    val allProjects: Flow<List<ProjectEntity>> = dao.getAllProjects()
    suspend fun getProjectById(id: Long) = dao.getProjectById(id)
    suspend fun insertProject(project: ProjectEntity) = dao.insertProject(project)
    suspend fun updateProject(project: ProjectEntity) = dao.updateProject(project)
    suspend fun deleteProject(project: ProjectEntity) = dao.deleteProject(project)

    val allTasks: Flow<List<TaskEntity>> = dao.getAllTasks()
    fun getTasksForProject(projId: Long) = dao.getTasksForProject(projId)
    suspend fun insertTask(task: TaskEntity) = dao.insertTask(task)
    suspend fun updateTask(task: TaskEntity) = dao.updateTask(task)
    suspend fun deleteTask(task: TaskEntity) = dao.deleteTask(task)

    val allNotes: Flow<List<NoteEntity>> = dao.getAllNotes()
    suspend fun insertNote(note: NoteEntity) = dao.insertNote(note)
    suspend fun updateNote(note: NoteEntity) = dao.updateNote(note)
    suspend fun deleteNote(note: NoteEntity) = dao.deleteNote(note)

    val allCustomCommands: Flow<List<CustomCommandEntity>> = dao.getAllCustomCommands()
    suspend fun insertCustomCommand(cmd: CustomCommandEntity) = dao.insertCustomCommand(cmd)
    suspend fun deleteCustomCommand(cmd: CustomCommandEntity) = dao.deleteCustomCommand(cmd)

    val allAutomations: Flow<List<AutomationEntity>> = dao.getAllAutomations()
    suspend fun insertAutomation(automation: AutomationEntity) = dao.insertAutomation(automation)
    suspend fun updateAutomation(automation: AutomationEntity) = dao.updateAutomation(automation)
    suspend fun deleteAutomation(automation: AutomationEntity) = dao.deleteAutomation(automation)

    // =========================================================================
    // LEARNING DATASET & LOCAL MODELS
    // =========================================================================

    val allDatasetExamples: Flow<List<LearningDatasetEntity>> = dao.getAllDatasetExamples()
    fun getDatasetByStatus(status: String): Flow<List<LearningDatasetEntity>> = dao.getDatasetByStatus(status)
    suspend fun getApprovedDatasetExamples() = dao.getApprovedDatasetExamples()
    suspend fun getEligibleForExport() = dao.getEligibleForExport()
    suspend fun insertDatasetExample(item: LearningDatasetEntity) = dao.insertDatasetExample(item)
    suspend fun updateDatasetExample(item: LearningDatasetEntity) = dao.updateDatasetExample(item)
    suspend fun updateApprovalStatus(id: Long, status: String, reason: String? = null) = dao.updateApprovalStatus(id, status, reason)
    suspend fun deleteDatasetExample(id: Long) = dao.deleteDatasetExample(id)
    suspend fun clearRejectedExamples() = dao.clearRejectedExamples()
    suspend fun countByStatus(status: String) = dao.countByStatus(status)
    fun countByStatusFlow(status: String) = dao.countByStatusFlow(status)
    fun countAllDatasetFlow() = dao.countAllDatasetFlow()
    suspend fun countByFingerprint(fingerprint: String) = dao.countByFingerprint(fingerprint)

    val allLocalModels: Flow<List<LocalModelEntity>> = dao.getAllLocalModels()
    suspend fun getActiveLocalModel() = dao.getActiveLocalModel()
    fun getActiveLocalModelFlow(): Flow<LocalModelEntity?> = dao.getActiveLocalModelFlow()
    suspend fun getLocalModelById(modelId: String) = dao.getLocalModelById(modelId)
    suspend fun insertLocalModel(model: LocalModelEntity) = dao.insertLocalModel(model)
    suspend fun updateLocalModel(model: LocalModelEntity) = dao.updateLocalModel(model)
    suspend fun setActiveModel(modelId: String) = dao.setActiveModel(modelId)
    suspend fun deleteLocalModel(modelId: String) = dao.deleteLocalModel(modelId)
}
