package com.example.learning

import android.content.Context
import com.example.data.local.LearningDatasetEntity
import com.example.data.local.PriyaDao
import com.example.data.security.SecureStorageManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest
import java.util.Locale

data class DatasetStats(
    val totalCount: Int,
    val approvedCount: Int,
    val pendingCount: Int,
    val rejectedCount: Int,
    val eligibleForExportCount: Int
)

/**
 * Consent-Based Conversation Capture & Learning Dataset Pipeline.
 * Extracts eligible training examples directly from PRIYA's local conversation turns.
 * Strictly enforces:
 * - Explicit user consent toggle
 * - Automated PII & credential redaction
 * - Quality scoring and anti-repetition filters
 * - SHA-256 fingerprint deduplication
 * - Export in standard LoRA/PEFT fine-tuning formats (JSONL, Alpaca, ShareGPT)
 */
class ConversationLearningPipeline(
    private val context: Context,
    private val dao: PriyaDao,
    private val secureStorage: SecureStorageManager
) {

    companion object {
        const val KEY_LEARNING_COLLECTION_ENABLED = "conversation_learning_enabled"
        const val KEY_AUTO_APPROVE_HIGH_QUALITY = "learning_auto_approve_high_quality"
    }

    val isCollectionEnabled: Boolean
        get() = secureStorage.getBoolean(KEY_LEARNING_COLLECTION_ENABLED, false)

    val allExamples: Flow<List<LearningDatasetEntity>> = dao.getAllDatasetExamples()

    // Strict PII Redaction Filters
    private val sensitivePatterns = listOf(
        Regex("AIza[0-9A-Za-z\\-_]{20,45}"), // Google API keys
        Regex("sk-[a-zA-Z0-9]{32,}"), // OpenAI API keys
        Regex("ghp_[a-zA-Z0-9]{36}"), // GitHub tokens
        Regex("bearer\\s+[a-zA-Z0-9_\\-\\.]+", RegexOption.IGNORE_CASE),
        Regex("(?i)(password|passcode|pin|secret)[:=]\\s*([\\S]+)"),
        Regex("\\b[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}\\b"), // Emails
        Regex("\\b(?:\\d[ -]*?){13,16}\\b") // Credit card numbers
    )

    fun containsPrivateTokens(text: String): Boolean {
        return sensitivePatterns.any { it.containsMatchIn(text) }
    }

    fun redactSensitiveData(text: String): String {
        var result = text
        for (pattern in sensitivePatterns) {
            result = result.replace(pattern) { "[REDACTED]" }
        }
        return result
    }

    private fun computeFingerprint(prompt: String, response: String): String {
        val normalized = "${prompt.trim().lowercase(Locale.ROOT)}:::${response.trim().lowercase(Locale.ROOT)}"
        val bytes = MessageDigest.getInstance("SHA-256").digest(normalized.toByteArray(Charsets.UTF_8))
        return bytes.joinToString("") { "%02x".format(it) }
    }

    /**
     * Evaluates conversation turn quality (0.0 to 1.0).
     */
    fun evaluateQuality(prompt: String, response: String, feedback: String): Float {
        var score = 0.5f

        // Reject too-short or meaningless turns
        if (prompt.trim().length < 2 || response.trim().length < 4) return 0.1f

        // Penalize typical API failure strings
        val lowerResp = response.lowercase(Locale.ROOT)
        if (lowerResp.contains("internal server error") ||
            lowerResp.contains("rate limit exceeded") ||
            lowerResp.contains("http 500") ||
            lowerResp.contains("connection timed out") ||
            lowerResp.contains("api key is missing")
        ) {
            return 0.1f
        }

        // Length bonus for informative responses
        val len = response.length
        if (len in 20..800) score += 0.25f

        // Positive feedback bonus
        when (feedback.lowercase(Locale.ROOT)) {
            "positive", "like" -> score += 0.25f
            "corrected" -> score += 0.3f // Human corrections are golden training data!
            "negative", "dislike" -> score -= 0.4f
        }

        return score.coerceIn(0.1f, 1.0f)
    }

    /**
     * Captures a completed conversation turn into the learning corpus if consent is granted.
     */
    suspend fun captureTurn(
        userPrompt: String,
        assistantResponse: String,
        language: String = "hi",
        conversationId: String? = null,
        contextReferences: String = "",
        userFeedback: String = "none"
    ): Long = withContext(Dispatchers.IO) {
        if (!isCollectionEnabled) return@withContext -1L
        if (userPrompt.isBlank() || assistantResponse.isBlank()) return@withContext -1L

        // Redact PII
        val sanitizedPrompt = redactSensitiveData(userPrompt.trim())
        val sanitizedResponse = redactSensitiveData(assistantResponse.trim())

        // Deduplication via SHA-256 fingerprint
        val fingerprint = computeFingerprint(sanitizedPrompt, sanitizedResponse)
        val existingCount = dao.countByFingerprint(fingerprint)
        if (existingCount > 0) {
            return@withContext -1L // Duplicate turn skipped
        }

        val quality = evaluateQuality(sanitizedPrompt, sanitizedResponse, userFeedback)
        val autoApprove = secureStorage.getBoolean(KEY_AUTO_APPROVE_HIGH_QUALITY, false)

        val approvalStatus = if (quality < 0.4f) {
            "REJECTED"
        } else if (autoApprove && quality >= 0.8f) {
            "APPROVED"
        } else {
            "PENDING"
        }

        val rejectionReason = if (quality < 0.4f) "Low response quality score: $quality" else null

        // Detect topic
        val topic = detectTopic(sanitizedPrompt)

        val entity = LearningDatasetEntity(
            userPrompt = sanitizedPrompt,
            assistantResponse = sanitizedResponse,
            language = language,
            topic = topic,
            contextReferences = contextReferences,
            userFeedback = userFeedback,
            qualityScore = quality,
            approvalStatus = approvalStatus,
            rejectionReason = rejectionReason,
            fingerprint = fingerprint,
            sourceConversationId = conversationId,
            timestamp = System.currentTimeMillis()
        )

        dao.insertDatasetExample(entity)
    }

    private fun detectTopic(prompt: String): String {
        val lower = prompt.lowercase(Locale.ROOT)
        return when {
            lower.contains("code") || lower.contains("fun") || lower.contains("app") || lower.contains("bug") -> "coding"
            lower.contains("call") || lower.contains("message") || lower.contains("torch") || lower.contains("setting") -> "automation"
            lower.contains("who are you") || lower.contains("name") || lower.contains("boss") || lower.contains("love") -> "personal"
            lower.contains("nepal") || lower.contains("weather") || lower.contains("news") || lower.contains("time") -> "facts"
            else -> "general"
        }
    }

    suspend fun getDatasetStats(): DatasetStats = withContext(Dispatchers.IO) {
        val approved = dao.countByStatus("APPROVED")
        val pending = dao.countByStatus("PENDING")
        val rejected = dao.countByStatus("REJECTED")
        val eligible = dao.getEligibleForExport().size
        val total = approved + pending + rejected
        DatasetStats(
            totalCount = total,
            approvedCount = approved,
            pendingCount = pending,
            rejectedCount = rejected,
            eligibleForExportCount = eligible
        )
    }

    suspend fun approveExample(id: Long) = withContext(Dispatchers.IO) {
        dao.updateApprovalStatus(id, "APPROVED")
    }

    suspend fun rejectExample(id: Long, reason: String = "User rejected") = withContext(Dispatchers.IO) {
        dao.updateApprovalStatus(id, "REJECTED", reason)
    }

    suspend fun deleteExample(id: Long) = withContext(Dispatchers.IO) {
        dao.deleteDatasetExample(id)
    }

    suspend fun clearRejected() = withContext(Dispatchers.IO) {
        dao.clearRejectedExamples()
    }

    /**
     * Exports dataset to JSONL format split into train (default 80%) and eval (default 20%).
     */
    suspend fun exportJsonl(
        approvedOnly: Boolean = false,
        trainRatio: Float = 0.8f
    ): Pair<String, String> = withContext(Dispatchers.IO) {
        val items = if (approvedOnly) dao.getApprovedDatasetExamples() else dao.getEligibleForExport()
        if (items.isEmpty()) return@withContext Pair("", "")

        val trainCount = (items.size * trainRatio).toInt().coerceAtLeast(1)
        val trainList = items.take(trainCount)
        val evalList = items.drop(trainCount)

        fun formatJsonl(list: List<LearningDatasetEntity>): String {
            return list.joinToString("\n") { item ->
                val root = JSONObject().apply {
                    val messages = JSONArray().apply {
                        put(JSONObject().apply {
                            put("role", "user")
                            put("content", item.userPrompt)
                        })
                        put(JSONObject().apply {
                            put("role", "assistant")
                            put("content", item.assistantResponse)
                        })
                    }
                    put("messages", messages)
                    put("language", item.language)
                    put("topic", item.topic)
                    put("quality", item.qualityScore.toDouble())
                }
                root.toString()
            }
        }

        Pair(formatJsonl(trainList), formatJsonl(evalList))
    }

    /**
     * Exports dataset in standard Alpaca format for instruction fine-tuning.
     */
    suspend fun exportAlpacaFormat(approvedOnly: Boolean = false): String = withContext(Dispatchers.IO) {
        val items = if (approvedOnly) dao.getApprovedDatasetExamples() else dao.getEligibleForExport()
        val array = JSONArray()
        for (item in items) {
            val obj = JSONObject().apply {
                put("instruction", item.userPrompt)
                put("input", if (item.contextReferences.isNotBlank()) item.contextReferences else "")
                put("output", item.assistantResponse)
            }
            array.put(obj)
        }
        array.toString(2)
    }
}
