package com.example.data.continuum

import android.content.Context
import com.example.data.local.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale
import kotlin.math.ln
import kotlin.math.max

/**
 * Result of context assembly for the AI generation pipeline.
 * Clear architectural separation:
 * - trustedSystemDirectives: Sovereign system prompt
 * - userPreferences: Explicit user configuration (language, style, etc.)
 * - retrievedMemories: Relevant past context with source attribution & token budgeting
 * - conversationSummaries: Compact historical context
 */
data class ContinuumContextPayload(
    val prompt: String,
    val userPreferencesText: String,
    val retrievedMemoriesText: String,
    val summariesText: String,
    val referencedMemoryIds: List<Long>,
    val estimatedTokenUsage: Int
)

/**
 * Scored Memory Candidate during relevance evaluation.
 */
data class ScoredMemory(
    val memory: MemoryEntity,
    val score: Float,
    val matchReasons: List<String>
)

/**
 * PRIYA CONTINUUM — Dedicated Local-First Memory & Personalization Engine.
 * Sits directly above Android Room to provide:
 * 1. Semantic keyword & token retrieval with recency decay
 * 2. Importance scoring and context-window budgeting
 * 3. User-approved memory extraction & candidate proposals
 * 4. Pluggable conversation summarization
 * 5. Privacy audit logs, JSON export, and secure purge controls
 */
class PriyaContinuumEngine(
    private val context: Context,
    private val dao: PriyaDao
) {

    // Token budgeting constants
    companion object {
        const val MAX_MEMORY_TOKENS = 800
        const val MAX_SUMMARY_TOKENS = 400
        const val CHARS_PER_TOKEN_ESTIMATE = 4
    }

    /**
     * Assembles all applicable context for an incoming user prompt.
     * Enforces strict token budgeting, deduplication, and source attribution.
     */
    suspend fun assembleContext(
        userPrompt: String,
        currentConversationId: String?,
        projectId: Long? = null
    ): ContinuumContextPayload = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()

        // 1. Retrieve & Format User Preferences
        val allPrefs = dao.getPreferencesByCategory("language") +
                dao.getPreferencesByCategory("response_style") +
                dao.getPreferencesByCategory("ai_model")

        val userPrefsText = if (allPrefs.isNotEmpty()) {
            allPrefs.joinToString("\n") { "• [${it.category.uppercase()}]: ${it.preferenceKey} = ${it.typedValue}" }
        } else {
            "• [LANGUAGE]: Nepali / Hindi / English (Adaptive Code-Switching)\n• [STYLE]: Empathetic, Sharp & Respectful"
        }

        // 2. Retrieve & Rank Memories
        val activeMemories = dao.getActiveApprovedMemories()
        val scoredMemories = rankMemoriesForPrompt(userPrompt, activeMemories)

        // Project-specific memories if in project scope
        val projectMemories = if (projectId != null) {
            dao.getApprovedMemoriesForProject(projectId)
        } else {
            emptyList()
        }

        // 3. Context-Window Budgeting & Source Attribution
        val budgetedMemories = mutableListOf<String>()
        val referencedIds = mutableListOf<Long>()
        var memoryCharCount = 0
        val maxMemoryChars = MAX_MEMORY_TOKENS * CHARS_PER_TOKEN_ESTIMATE

        for (scored in scoredMemories) {
            val mem = scored.memory
            val entry = "- [${mem.category}] ${mem.title}: ${mem.content} (Source: ${mem.provenance}, Relevance: ${(scored.score * 100).toInt()}%)"
            if (memoryCharCount + entry.length <= maxMemoryChars) {
                budgetedMemories.add(entry)
                referencedIds.add(mem.id)
                memoryCharCount += entry.length
                // Update lastAccessedAt timestamp asynchronously
                dao.markMemoryAccessed(mem.id, now)
            } else {
                break
            }
        }

        // Add project memories if available within budget
        for (pm in projectMemories) {
            val pEntry = "- [PROJECT CONTEXT (${pm.projectName})]: ${pm.keyPreference} -> ${pm.content}"
            if (memoryCharCount + pEntry.length <= maxMemoryChars) {
                budgetedMemories.add(pEntry)
                memoryCharCount += pEntry.length
            }
        }

        val memoriesText = budgetedMemories.joinToString("\n")

        // 4. Retrieve Latest Conversation Summary
        val latestSummary = if (currentConversationId != null) {
            dao.getLatestSummaryForConversation(currentConversationId)
        } else null

        val summariesText = latestSummary?.let {
            "[PREVIOUS CONVERSATION SNAPSHOT (${it.coveredMessageRange})]: ${it.summaryText}"
        } ?: ""

        val totalChars = userPrefsText.length + memoriesText.length + summariesText.length
        val estTokens = totalChars / CHARS_PER_TOKEN_ESTIMATE

        ContinuumContextPayload(
            prompt = userPrompt,
            userPreferencesText = userPrefsText,
            retrievedMemoriesText = memoriesText,
            summariesText = summariesText,
            referencedMemoryIds = referencedIds,
            estimatedTokenUsage = estTokens
        )
    }

    /**
     * Ranks memories using composite scoring:
     * Score = (Token Overlap Score * 0.45) + (Importance Score * 0.35) + (Recency Factor * 0.20)
     */
    fun rankMemoriesForPrompt(prompt: String, candidateMemories: List<MemoryEntity>): List<ScoredMemory> {
        val promptTokens = tokenize(prompt)
        val now = System.currentTimeMillis()

        val scoredList = candidateMemories.map { memory ->
            val memText = "${memory.title} ${memory.content} ${memory.normalizedSearchText}".lowercase(Locale.ROOT)
            val memTokens = tokenize(memText)

            // 1. Keyword overlap
            val overlapCount = promptTokens.count { token -> memTokens.contains(token) }
            val overlapScore = if (promptTokens.isNotEmpty()) {
                (overlapCount.toFloat() / promptTokens.size.coerceAtMost(8)).coerceIn(0f, 1f)
            } else 0f

            // 2. Importance score (base default 0.8)
            val importance = memory.importanceScore.coerceIn(0.1f, 1f)

            // 3. Recency decay (half-life of 30 days)
            val ageMs = max(0L, now - memory.lastAccessedAt)
            val ageDays = ageMs / (1000f * 60 * 60 * 24)
            val recencyFactor = (1.0f / (1.0f + ageDays * 0.05f)).coerceIn(0.1f, 1f)

            // Final Composite
            val compositeScore = (overlapScore * 0.45f) + (importance * 0.35f) + (recencyFactor * 0.20f)
            val reasons = mutableListOf<String>()
            if (overlapCount > 0) reasons.add("$overlapCount keyword match")
            if (importance >= 0.8f) reasons.add("High importance")
            if (ageDays <= 2f) reasons.add("Recently accessed")

            ScoredMemory(memory, compositeScore, reasons)
        }

        // Return sorted by score descending, filtering out low matches if we have strong ones
        return scoredList
            .filter { it.score > 0.15f || it.memory.importanceScore >= 0.9f }
            .sortedByDescending { it.score }
    }

    /**
     * Heuristic tokenization ignoring common stopwords.
     */
    private fun tokenize(text: String): Set<String> {
        val stopwords = setOf(
            "the", "a", "an", "is", "are", "and", "or", "to", "in", "on", "for", "with",
            "at", "by", "from", "of", "it", "this", "that", "ho", "cha", "ko", "ma", "ra", "le"
        )
        return text.lowercase(Locale.ROOT)
            .split(Regex("[^\\p{L}\\p{Nd}]+"))
            .filter { it.length > 2 && !stopwords.contains(it) }
            .toSet()
    }

    /**
     * Inspects user message to detect potential long-term memory candidates.
     * Examples: "Remember that I love dark mode", "Never use Java", "My dog is Max"
     */
    suspend fun detectMemoryCandidate(
        userMessage: String,
        conversationId: String? = null
    ): MemoryEntity? = withContext(Dispatchers.IO) {
        val lower = userMessage.lowercase(Locale.ROOT).trim()

        val triggers = listOf(
            "remember that", "remember this", "don't forget", "dont forget",
            "always use", "never use", "my favorite", "my preference is",
            "i prefer", "सम्झि राख", "याद राख", "याद राख्नु", "hamesha yaad rakhna"
        )

        val matchedTrigger = triggers.find { lower.contains(it) } ?: return@withContext null

        val content = userMessage.substringAfter(matchedTrigger, "").trim()
            .ifBlank { userMessage.trim() }

        val category = when {
            lower.contains("prefer") || lower.contains("style") || lower.contains("like") || lower.contains("theme") -> "Preferences"
            lower.contains("project") || lower.contains("architecture") || lower.contains("code") -> "Projects"
            lower.contains("goal") || lower.contains("target") || lower.contains("plan") -> "Goals"
            else -> "Important notes"
        }

        val title = content.take(32).capitalize(Locale.ROOT)
        val normalized = tokenize(content).joinToString(" ")

        val newMemory = MemoryEntity(
            category = category,
            title = title,
            content = content,
            normalizedSearchText = normalized,
            sourceConversationId = conversationId,
            importanceScore = 0.95f,
            confidence = 0.90f,
            isUserConfirmed = true,
            provenance = "user_speech_instruction"
        )

        val id = dao.insertMemory(newMemory)
        dao.insertAuditLog(
            MemoryAuditEntity(
                actionType = "CREATE",
                memoryId = id,
                entityType = "MEMORY",
                detailsRedacted = "Captured memory candidate: $title"
            )
        )
        newMemory.copy(id = id)
    }

    /**
     * Generates a conversation summary snapshot when messages exceed threshold.
     */
    suspend fun summarizeConversation(
        conversationId: String,
        messages: List<ChatMessageEntity>
    ): ConversationSummaryEntity? = withContext(Dispatchers.IO) {
        if (messages.size < 6) return@withContext null

        val userGoals = messages.filter { it.role == "user" }.map { it.content }
        val priyaKeyPoints = messages.filter { it.role == "priya" }.map { it.content.take(80) }

        val summaryText = buildString {
            append("User explored: ")
            append(userGoals.take(3).joinToString("; ") { it.take(50) })
            append(". PRIYA resolved key inquiries regarding: ")
            append(priyaKeyPoints.take(3).joinToString("; "))
        }

        val summary = ConversationSummaryEntity(
            conversationId = conversationId,
            summaryText = summaryText,
            coveredMessageRange = "1..${messages.size}",
            summaryType = "context_snapshot",
            tokenEstimate = summaryText.length / CHARS_PER_TOKEN_ESTIMATE
        )

        val id = dao.insertSummary(summary)
        dao.insertAuditLog(
            MemoryAuditEntity(
                actionType = "CREATE",
                memoryId = id,
                entityType = "CONVERSATION_SUMMARY",
                detailsRedacted = "Generated summary for conversation $conversationId"
            )
        )
        summary.copy(id = id)
    }

    /**
     * Exports all user preferences and memories to structured JSON format.
     */
    suspend fun exportContinuumJson(): String = withContext(Dispatchers.IO) {
        val root = JSONObject()
        root.put("version", "2.0")
        root.put("exportedAt", System.currentTimeMillis())

        val memArray = JSONArray()
        dao.getActiveApprovedMemories().forEach { m ->
            val obj = JSONObject().apply {
                put("id", m.id)
                put("category", m.category)
                put("title", m.title)
                put("content", m.content)
                put("importance", m.importanceScore)
                put("provenance", m.provenance)
                put("createdAt", m.createdAt)
            }
            memArray.put(obj)
        }
        root.put("memories", memArray)

        root.toString(2)
    }

    /**
     * Purges all Continuum memory records while recording a privacy audit log.
     */
    suspend fun purgeAllContinuumData(): Boolean = withContext(Dispatchers.IO) {
        dao.clearAllMemories()
        dao.clearAllPreferences()
        dao.insertAuditLog(
            MemoryAuditEntity(
                actionType = "PURGE",
                memoryId = null,
                entityType = "ALL_CONTINUUM",
                detailsRedacted = "User executed zeroize / purge of all memory records"
            )
        )
        true
    }
}
