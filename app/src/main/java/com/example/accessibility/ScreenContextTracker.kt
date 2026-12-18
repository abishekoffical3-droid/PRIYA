package com.example.accessibility

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class ScreenObservation(
    val timestampMs: Long,
    val packageName: String,
    val appDisplayName: String,
    val windowTitle: String,
    val keyTexts: List<String>,
    val buttonLabels: List<String>,
    val detectedErrors: List<String>,
    val dialogsAndAlerts: List<String>,
    val confidenceScore: Float,
    val precedingAction: String? = null
)

data class ScreenIntelligenceInsight(
    val whatIsHappening: String,
    val userIntentAndStep: String,
    val errorOrConfusion: String?,
    val recommendedNextStep: String,
    val proactiveActionTarget: String?,
    val uncertaintyNote: String?,
    val spokenGuidance: String,
    val confidenceScore: Float,
    val packageName: String,
    val appDisplayName: String
)

/**
 * Maintains multi-screen contextual awareness across screens and user actions:
 * - Remembers previous screens observed (rolling window of 8)
 * - Tracks actions executed and explicit user goals
 * - Detects screen changes, stalls, error loops, and multi-step flows
 */
object ScreenContextTracker {

    private const val MAX_HISTORY = 8
    private val history = ArrayDeque<ScreenObservation>()
    private val actionHistory = ArrayDeque<String>()
    private var currentUserGoal: String? = null

    private val _latestInsight = MutableStateFlow<ScreenIntelligenceInsight?>(null)
    val latestInsight: StateFlow<ScreenIntelligenceInsight?> = _latestInsight.asStateFlow()

    @Synchronized
    fun recordUserGoal(goal: String) {
        val cleaned = goal.trim()
        if (cleaned.isNotBlank()) {
            currentUserGoal = cleaned
        }
    }

    @Synchronized
    fun recordAction(actionDescription: String) {
        val cleaned = actionDescription.trim()
        if (cleaned.isNotBlank()) {
            if (actionHistory.size >= MAX_HISTORY) actionHistory.removeFirst()
            actionHistory.addLast(cleaned)
        }
    }

    @Synchronized
    fun recordObservation(snapshot: ScreenSnapshot): ScreenObservation? {
        if (snapshot.failureReason != null) return null
        val obs = ScreenObservation(
            timestampMs = snapshot.capturedAtMs,
            packageName = snapshot.packageName,
            appDisplayName = snapshot.appDisplayName.ifBlank { snapshot.packageName },
            windowTitle = snapshot.windowTitle,
            keyTexts = snapshot.visibleTexts.take(12),
            buttonLabels = snapshot.buttonLabels.take(12),
            detectedErrors = snapshot.detectedErrors,
            dialogsAndAlerts = snapshot.dialogsAndAlerts,
            confidenceScore = snapshot.confidenceScore,
            precedingAction = actionHistory.lastOrNull()
        )
        val last = history.lastOrNull()
        val isDuplicateSameScreen = last != null &&
            last.packageName == obs.packageName &&
            last.keyTexts.take(5) == obs.keyTexts.take(5) &&
            last.detectedErrors == obs.detectedErrors
        if (!isDuplicateSameScreen) {
            if (history.size >= MAX_HISTORY) history.removeFirst()
            history.addLast(obs)
        }
        return obs
    }

    @Synchronized
    fun getRecentObservations(limit: Int = 5): List<ScreenObservation> {
        return history.toList().takeLast(limit)
    }

    @Synchronized
    fun getRecentActions(limit: Int = 5): List<String> {
        return actionHistory.toList().takeLast(limit)
    }

    @Synchronized
    fun getUserGoal(): String? = currentUserGoal

    @Synchronized
    fun buildContextSummaryForPrompt(): String {
        val sb = StringBuilder()
        currentUserGoal?.let {
            sb.append("Inferred/Stated User Goal: $it\n")
        }
        if (actionHistory.isNotEmpty()) {
            sb.append("Recent Actions Taken:\n")
            actionHistory.takeLast(4).forEachIndexed { i, act ->
                sb.append("  ${i + 1}. $act\n")
            }
        }
        if (history.isNotEmpty()) {
            sb.append("Previous Screens Visited:\n")
            history.takeLast(4).forEachIndexed { i, obs ->
                val titlePart = if (obs.windowTitle.isNotBlank()) " (${obs.windowTitle})" else ""
                val errPart = if (obs.detectedErrors.isNotEmpty()) " [Errors: ${obs.detectedErrors.joinToString("; ")}]" else ""
                sb.append("  ${i + 1}. ${obs.appDisplayName}$titlePart — key text: ${obs.keyTexts.take(4).joinToString(", ")}$errPart\n")
            }
        }
        return sb.toString().trim()
    }

    fun publishInsight(insight: ScreenIntelligenceInsight) {
        _latestInsight.value = insight
    }

    @Synchronized
    fun clear() {
        history.clear()
        actionHistory.clear()
        currentUserGoal = null
        _latestInsight.value = null
    }
}
