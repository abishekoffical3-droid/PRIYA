package com.example.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

// =========================================================================
// 1. CONVERSATION ENTITY (Normalized & Indexed)
// =========================================================================

@Entity(
    tableName = "conversations",
    indices = [
        Index(value = ["updatedAt"]),
        Index(value = ["isPinned", "updatedAt"]),
        Index(value = ["isArchived"]),
        Index(value = ["isDeleted"]),
        Index(value = ["projectId"])
    ]
)
data class ConversationEntity(
    @PrimaryKey val id: String,
    val title: String,
    val description: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val isPinned: Boolean = false,
    val isArchived: Boolean = false,
    val isDeleted: Boolean = false, // Soft-delete support
    val category: String = "general",
    val projectId: Long? = null,
    val messageCount: Int = 0,
    val lastMessageTimestamp: Long = 0L,
    val metadataJson: String = "{}"
)

// =========================================================================
// 2. CHAT MESSAGE ENTITY (Normalized with Telemetry & Metadata)
// =========================================================================

@Entity(
    tableName = "chat_messages",
    indices = [
        Index(value = ["conversationId"]),
        Index(value = ["timestamp"]),
        Index(value = ["conversationId", "timestamp"])
    ]
)
data class ChatMessageEntity(
    @PrimaryKey val id: String,
    val conversationId: String,
    val role: String, // "user", "priya", "system", "tool"
    val content: String,
    val contentType: String = "text", // "text", "image", "audio", "tool_call"
    val provider: String = "Gemini",
    val model: String = "gemini-2.5-flash",
    val timestamp: Long = System.currentTimeMillis(),
    val editTimestamp: Long? = null,
    val status: String = "completed", // "pending", "streaming", "completed", "failed", "cancelled"
    val tokenUsage: Int = 0,
    val latencyMs: Long = 0L,
    val errorMessage: String? = null,
    val parentMessageId: String? = null,
    val toolCallMetadata: String? = null,
    val isVoice: Boolean = false
)

// =========================================================================
// 3. USER PREFERENCE ENTITY (Explicit User Controls & Settings)
// =========================================================================

@Entity(
    tableName = "user_preferences",
    indices = [
        Index(value = ["category"])
    ]
)
data class UserPreferenceEntity(
    @PrimaryKey val preferenceKey: String,
    val typedValue: String,
    val category: String, // "language", "response_style", "theme", "accessibility", "ai_model"
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val source: String = "user", // "user", "inferred", "default"
    val confidence: Float = 1.0f,
    val isUserConfirmed: Boolean = true,
    val expiresAt: Long? = null
)

// =========================================================================
// 4. MEMORY ENTITY (Long-Term Scored & Ranked Memory)
// =========================================================================

@Entity(
    tableName = "memories",
    indices = [
        Index(value = ["category"]),
        Index(value = ["createdAt"]),
        Index(value = ["isEnabled"]),
        Index(value = ["isDeleted"])
    ]
)
data class MemoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val category: String, // "Preferences", "Projects", "Goals", "Important notes", "Favorites", "Routines", "Custom commands", "conversation_summary"
    val title: String,
    val content: String,
    val normalizedSearchText: String = "",
    val sourceConversationId: String? = null,
    val sourceMessageId: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val lastAccessedAt: Long = System.currentTimeMillis(),
    val expiresAt: Long? = null,
    val isUserConfirmed: Boolean = true,
    val confidence: Float = 1.0f,
    val importanceScore: Float = 1.0f, // 0.0 to 1.0
    val isEnabled: Boolean = true,
    val isArchived: Boolean = false,
    val isDeleted: Boolean = false,
    val provenance: String = "user_approved"
)

// =========================================================================
// 5. CONVERSATION SUMMARY ENTITY (Context Snapshot & Compression)
// =========================================================================

@Entity(
    tableName = "conversation_summaries",
    indices = [
        Index(value = ["conversationId"])
    ]
)
data class ConversationSummaryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val conversationId: String,
    val summaryText: String,
    val coveredMessageRange: String, // e.g. "msg_1..msg_20"
    val summaryType: String = "short", // "short", "detailed", "context_snapshot"
    val tokenEstimate: Int = 0,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

// =========================================================================
// 6. ATTACHMENT ENTITY (File References Outside Database Blobs)
// =========================================================================

@Entity(
    tableName = "attachments",
    indices = [
        Index(value = ["messageId"])
    ]
)
data class AttachmentEntity(
    @PrimaryKey val id: String,
    val messageId: String,
    val mediaType: String, // "image", "audio", "document", "file"
    val mimeType: String,
    val localUri: String,
    val fileName: String,
    val fileSize: Long,
    val checksum: String? = null,
    val createdAt: Long = System.currentTimeMillis()
)

// =========================================================================
// 7. PROJECT MEMORY ENTITY (Scoped Project Context)
// =========================================================================

@Entity(
    tableName = "project_memories",
    indices = [
        Index(value = ["projectId"])
    ]
)
data class ProjectMemoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val projectId: Long,
    val projectName: String,
    val keyPreference: String,
    val content: String,
    val isUserConfirmed: Boolean = true,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

// =========================================================================
// 8. MEMORY AUDIT ENTITY (Privacy-Conscious Audit Log)
// =========================================================================

@Entity(
    tableName = "memory_audit_logs",
    indices = [
        Index(value = ["timestamp"])
    ]
)
data class MemoryAuditEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val actionType: String, // "CREATE", "EDIT", "CONFIRM", "DELETE", "PURGE"
    val memoryId: Long? = null,
    val entityType: String = "MEMORY",
    val detailsRedacted: String,
    val timestamp: Long = System.currentTimeMillis()
)

// =========================================================================
// 9. EXISTING CORE ENTITIES (PRESERVED)
// =========================================================================

@Entity(tableName = "projects")
data class ProjectEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val description: String,
    val progress: Int = 0, // 0..100
    val category: String = "General",
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "tasks",
    indices = [
        Index(value = ["projectId"])
    ]
)
data class TaskEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val projectId: Long? = null,
    val title: String,
    val description: String = "",
    val isCompleted: Boolean = false,
    val priority: String = "MEDIUM", // HIGH, MEDIUM, LOW
    val category: String = "General",
    val dueDate: String = "",
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "notes",
    indices = [
        Index(value = ["projectId"])
    ]
)
data class NoteEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val projectId: Long? = null,
    val title: String,
    val content: String,
    val isVoiceNote: Boolean = false,
    val category: String = "General",
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "custom_commands")
data class CustomCommandEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val triggerPhrase: String,
    val actionType: String, // LAUNCH_APP, OPEN_URL, AI_PROMPT
    val actionPayload: String,
    val isFavorite: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "automations")
data class AutomationEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val trigger: String,
    val condition: String,
    val action: String,
    val isEnabled: Boolean = true
)

// =========================================================================
// 14. LEARNING DATASET ENTITY (Consent-Based Fine-Tuning Corpus)
// =========================================================================

@Entity(
    tableName = "learning_dataset",
    indices = [
        Index(value = ["approvalStatus"]),
        Index(value = ["fingerprint"], unique = true),
        Index(value = ["timestamp"]),
        Index(value = ["language"])
    ]
)
data class LearningDatasetEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val userPrompt: String,
    val assistantResponse: String,
    val language: String = "hi", // "hi", "ne", "en"
    val topic: String = "general", // "general", "coding", "personal", "automation", "device"
    val contextReferences: String = "", // memory IDs or summary references
    val userFeedback: String = "none", // "none", "positive", "negative", "corrected"
    val qualityScore: Float = 1.0f, // 0.0 to 1.0
    val approvalStatus: String = "PENDING", // "PENDING", "APPROVED", "REJECTED", "EXPORTED"
    val rejectionReason: String? = null,
    val fingerprint: String, // SHA256 of normalized userPrompt + assistantResponse
    val sourceConversationId: String? = null,
    val timestamp: Long = System.currentTimeMillis()
)

// =========================================================================
// 15. LOCAL MODEL ENTITY (Open-Weight Model Metadata & Registry)
// =========================================================================

@Entity(
    tableName = "local_models",
    indices = [
        Index(value = ["isActive"]),
        Index(value = ["format"])
    ]
)
data class LocalModelEntity(
    @PrimaryKey val modelId: String,
    val displayName: String,
    val architecture: String, // "Gemma 2B IT", "Llama 3.2 1B", "SmolLM2 1.7B", "Qwen 2.5 1.5B"
    val format: String, // "GGUF", "ONNX", "TFLITE", "BIN"
    val localPath: String,
    val fileSizeBytes: Long = 0L,
    val parameterCount: String = "1.5B",
    val quantization: String = "Q4_K_M",
    val sha256Checksum: String = "",
    val license: String = "Apache-2.0 / Open-Weight",
    val isActive: Boolean = false,
    val compatibilityStatus: String = "COMPATIBLE", // "COMPATIBLE", "WARNING_LOW_RAM", "INCOMPATIBLE"
    val lastEvaluatedScore: Float = 0.0f,
    val installedAt: Long = System.currentTimeMillis()
)
