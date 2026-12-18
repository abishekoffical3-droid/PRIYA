package com.example.memory

import android.content.Context
import com.example.data.local.MemoryAuditEntity
import com.example.data.local.MemoryEntity
import com.example.data.local.PriyaDao
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest
import java.util.Locale

/**
 * Strong Local Memory Management Engine for PRIYA AI.
 * Sits directly above Room/SQLite with:
 * 1. Automatic PII redaction before persistence (passwords, API keys, tokens, credit cards).
 * 2. Contradiction & obsolescence resolution (supersedes outdated memories).
 * 3. Fast relevance-scored retrieval with recency decay and token budgeting.
 * 4. Full CRUD: search, edit, export (JSON/CSV), and delete.
 * 
 * NOTE: Retrieval-based memory retrieval is strictly context augmentation, NOT model training.
 */
class LocalMemoryManager(
    private val context: Context,
    private val dao: PriyaDao
) {

    // Regex patterns for automatic PII redaction
    private val piiPatterns = listOf(
        Regex("AIza[0-9A-Za-z\\-_]{20,45}"), // Google API key
        Regex("sk-[a-zA-Z0-9]{32,}"), // OpenAI API key
        Regex("ghp_[a-zA-Z0-9]{36}"), // GitHub PAT
        Regex("bearer\\s+[a-zA-Z0-9_\\-\\.]+", RegexOption.IGNORE_CASE), // Bearer tokens
        Regex("\\b[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}\\b"), // Email addresses
        Regex("\\b(?:\\d[ -]*?){13,16}\\b"), // Credit card numbers
        Regex("(?i)(password|passcode|pin|secret)[:=]\\s*([\\S]+)") // Passwords/secrets
    )

    val activeMemories: Flow<List<MemoryEntity>> = dao.getActiveApprovedMemoriesFlow()

    /**
     * Redacts sensitive credentials, API keys, and private data from raw text.
     */
    fun redactPii(text: String): String {
        var clean = text
        for (pattern in piiPatterns) {
            clean = clean.replace(pattern) { matchResult ->
                if (matchResult.groups.size > 2 && matchResult.groups[2] != null) {
                    "${matchResult.groups[1]?.value ?: "secret"}: [REDACTED]"
                } else {
                    "[REDACTED_CREDENTIAL]"
                }
            }
        }
        return clean
    }

    /**
     * Stores a new structured memory item, redacting PII and superseding conflicting older records.
     */
    suspend fun saveMemory(
        category: String,
        title: String,
        content: String,
        confidence: Float = 1.0f,
        importanceScore: Float = 1.0f,
        sourceConversationId: String? = null,
        provenance: String = "user_approved"
    ): Long = withContext(Dispatchers.IO) {
        val sanitizedTitle = redactPii(title.trim())
        val sanitizedContent = redactPii(content.trim())
        val normalizedSearch = "${sanitizedTitle.lowercase(Locale.ROOT)} ${sanitizedContent.lowercase(Locale.ROOT)}"

        // Supersede older contradictory or duplicate memories in the same category & title
        val existingMemories = dao.getActiveApprovedMemories()
        val conflicting = existingMemories.filter {
            it.category.equals(category, ignoreCase = true) &&
                    (it.title.equals(sanitizedTitle, ignoreCase = true) ||
                            (sanitizedTitle.length > 5 && it.title.contains(sanitizedTitle, ignoreCase = true)))
        }

        for (old in conflicting) {
            dao.softDeleteMemory(old.id)
            dao.insertAuditLog(
                MemoryAuditEntity(
                    actionType = "SUPERSEDED",
                    memoryId = old.id,
                    entityType = "MemoryEntity",
                    detailsRedacted = "Superseded by newer memory: '$sanitizedTitle'"
                )
            )
        }

        val entity = MemoryEntity(
            category = category,
            title = sanitizedTitle,
            content = sanitizedContent,
            normalizedSearchText = normalizedSearch,
            sourceConversationId = sourceConversationId,
            confidence = confidence.coerceIn(0.1f, 1.0f),
            importanceScore = importanceScore.coerceIn(0.1f, 1.0f),
            provenance = provenance,
            isUserConfirmed = true,
            isEnabled = true
        )

        val newId = dao.insertMemory(entity)
        dao.insertAuditLog(
            MemoryAuditEntity(
                actionType = "INSERT",
                memoryId = newId,
                entityType = "MemoryEntity",
                detailsRedacted = "Saved category=$category, title=$sanitizedTitle"
            )
        )
        newId
    }

    /**
     * Retrieves top-K relevant memories scored by query relevance, importance, and recency decay.
     */
    suspend fun retrieveRelevantMemories(
        query: String,
        limit: Int = 8
    ): List<MemoryEntity> = withContext(Dispatchers.IO) {
        val allMemories = dao.getActiveApprovedMemories()
        if (allMemories.isEmpty()) return@withContext emptyList()

        val queryTerms = query.lowercase(Locale.ROOT)
            .split(Regex("[\\s,;!?.]+"))
            .filter { it.length >= 2 }

        val now = System.currentTimeMillis()

        val scored = allMemories.map { memory ->
            var score = 0.0f

            // Keyword matching
            val contentLower = memory.normalizedSearchText
            for (term in queryTerms) {
                if (memory.title.lowercase(Locale.ROOT).contains(term)) {
                    score += 3.0f
                }
                if (contentLower.contains(term)) {
                    score += 1.5f
                }
            }

            // Importance weighting
            score *= memory.importanceScore

            // Recency decay (half-life of 30 days)
            val ageDays = (now - memory.updatedAt).coerceAtLeast(0L) / (1000f * 60 * 60 * 24)
            val recencyMultiplier = (1.0f / (1.0f + (ageDays / 30f))).coerceIn(0.2f, 1.0f)
            val finalScore = score * recencyMultiplier

            Pair(memory, finalScore)
        }

        // Return top items with positive relevance score, or fallback to most important if no match
        val matches = scored.filter { it.second > 0f }
            .sortedByDescending { it.second }
            .take(limit)
            .map { it.first }

        if (matches.isNotEmpty()) {
            matches
        } else {
            // Return top highest importance general preferences
            allMemories.sortedByDescending { it.importanceScore }.take(3)
        }
    }

    suspend fun updateMemory(memory: MemoryEntity) = withContext(Dispatchers.IO) {
        val sanitized = memory.copy(
            title = redactPii(memory.title),
            content = redactPii(memory.content),
            normalizedSearchText = "${redactPii(memory.title).lowercase(Locale.ROOT)} ${redactPii(memory.content).lowercase(Locale.ROOT)}",
            updatedAt = System.currentTimeMillis()
        )
        dao.updateMemory(sanitized)
        dao.insertAuditLog(
            MemoryAuditEntity(
                actionType = "UPDATE",
                memoryId = memory.id,
                entityType = "MemoryEntity",
                detailsRedacted = "Updated title='${sanitized.title}'"
            )
        )
    }

    suspend fun deleteMemory(memoryId: Long) = withContext(Dispatchers.IO) {
        dao.softDeleteMemory(memoryId)
        dao.insertAuditLog(
            MemoryAuditEntity(
                actionType = "DELETE",
                memoryId = memoryId,
                entityType = "MemoryEntity",
                detailsRedacted = "Soft-deleted memory ID=$memoryId"
            )
        )
    }

    suspend fun searchMemories(query: String): List<MemoryEntity> = withContext(Dispatchers.IO) {
        dao.searchMemories(query.trim())
    }

    /**
     * Exports all approved memories to formatted JSON for offline backup or transparency inspection.
     */
    suspend fun exportMemoriesJson(): String = withContext(Dispatchers.IO) {
        val memories = dao.getActiveApprovedMemories()
        val array = JSONArray()
        for (m in memories) {
            val obj = JSONObject().apply {
                put("id", m.id)
                put("category", m.category)
                put("title", m.title)
                put("content", m.content)
                put("confidence", m.confidence.toDouble())
                put("importanceScore", m.importanceScore.toDouble())
                put("provenance", m.provenance)
                put("createdAt", m.createdAt)
                put("updatedAt", m.updatedAt)
            }
            array.put(obj)
        }
        array.toString(2)
    }
}
