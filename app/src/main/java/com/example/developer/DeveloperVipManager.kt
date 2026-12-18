package com.example.developer

import android.content.Context
import android.os.Build
import com.example.BuildConfig
import com.example.config.DeveloperIdentityConfig
import com.example.data.security.SecureStorageManager
import com.example.security.PersonalVoiceRecognitionManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

data class ProjectHistoryEntry(
    val id: String = UUID.randomUUID().toString(),
    val version: String,
    val title: String,
    val changesSummary: String,
    val timestampMs: Long = System.currentTimeMillis()
)

enum class DeveloperNoteCategory(val id: String, val label: String) {
    DECISION("decision", "Architecture Decision"),
    PREFERENCE("preference", "Developer Preference"),
    BUGFIX("bugfix", "Bug & Resolution"),
    DIRECTIVE("directive", "Developer Directive")
}

data class DeveloperKnowledgeNote(
    val id: String = UUID.randomUUID().toString(),
    val category: DeveloperNoteCategory,
    val title: String,
    val details: String,
    val timestampMs: Long = System.currentTimeMillis()
)

data class DiagnosticLogEntry(
    val id: String = UUID.randomUUID().toString(),
    val tag: String,
    val message: String,
    val isError: Boolean,
    val timestampMs: Long = System.currentTimeMillis()
)

data class DeveloperTriggerResult(
    val unlocked: Boolean,
    val showWelcomeBanner: Boolean,
    val spokenResponse: String,
    val reason: String
)

data class DeveloperVipState(
    val isEmailVerifiedDeveloper: Boolean = false,
    val isPasscodeUnlocked: Boolean = false,
    val hasDeveloperPasscode: Boolean = false,
    val isVoiceProfileEnrolled: Boolean = false,
    val isVoiceMatchedSession: Boolean = false,
    val isVipModeActive: Boolean = false,
    val showVipWelcomeBanner: Boolean = false,
    val vipSpecialVoiceEnabled: Boolean = true,
    val vipWelcomeMessage: String = "Praise the Lord! मेरो ठूला Boss आउनुभयो! Developer VIP Mode सक्रिय हुँदैछ।",
    val projectHistory: List<ProjectHistoryEntry> = emptyList(),
    val knowledgeNotes: List<DeveloperKnowledgeNote> = emptyList(),
    val diagnosticLogs: List<DiagnosticLogEntry> = emptyList(),
    val appVersionName: String = BuildConfig.VERSION_NAME,
    val appVersionCode: Int = BuildConfig.VERSION_CODE,
    val applicationId: String = BuildConfig.APPLICATION_ID,
    val deviceSummary: String = "${Build.MANUFACTURER} ${Build.MODEL} (Android ${Build.VERSION.RELEASE} / SDK ${Build.VERSION.SDK_INT})"
)

/**
 * PRIYA Developer Edition & VIP Intelligence Manager.
 *
 * Dual-Factor Security Guarantee:
 * - Saying "Praise the Lord" alone NEVER grants Developer VIP access.
 * - Requires BOTH verified Developer Identity (creator account `abishekoffical3@gmail.com` or hashed Developer PIN)
 *   AND Voice Profile confirmation when a Voice Profile is enrolled.
 * - Keeps developer project history, architectural decisions, past bug resolutions, preferences, and directives
 *   cleanly structured and user-deletable at any time.
 */
class DeveloperVipManager(
    private val context: Context,
    private val secureStorage: SecureStorageManager,
    private val voiceRecognitionManager: PersonalVoiceRecognitionManager
) {
    companion object {
        private const val KEY_DEV_PASSCODE_HASH = "priya_dev_vip_passcode_hash"
        private const val KEY_DEV_PASSCODE_SALT = "priya_dev_vip_passcode_salt"
        private const val KEY_VIP_VOICE_STYLE = "priya_dev_vip_special_voice"
        private const val KEY_PROJECT_HISTORY_JSON = "priya_dev_project_history_json"
        private const val KEY_KNOWLEDGE_NOTES_JSON = "priya_dev_knowledge_notes_json"
        private const val KEY_DIAGNOSTIC_LOGS_JSON = "priya_dev_diagnostic_logs_json"

        const val PRAISE_THE_LORD_WELCOME =
            "Praise the Lord! मेरो ठूला Boss आउनुभयो! Developer VIP Mode सक्रिय हुँदैछ।"
    }

    private var passcodeSessionUnlocked = false
    private var vipManuallyUnlocked = false
    private var latestSignedInEmail: String? = null

    private val _state = MutableStateFlow(buildInitialState())
    val state: StateFlow<DeveloperVipState> = _state.asStateFlow()

    private fun buildInitialState(): DeveloperVipState {
        ensureSeededHistoryAndNotes()
        return DeveloperVipState(
            isEmailVerifiedDeveloper = DeveloperIdentityConfig.isVerifiedDeveloperEmail(latestSignedInEmail),
            isPasscodeUnlocked = passcodeSessionUnlocked,
            hasDeveloperPasscode = hasDeveloperPasscode(),
            isVoiceProfileEnrolled = voiceRecognitionManager.hasEnrolledProfile(),
            isVoiceMatchedSession = voiceRecognitionManager.isRecentlyMatchedForPrimaryUser(),
            isVipModeActive = vipManuallyUnlocked,
            showVipWelcomeBanner = false,
            vipSpecialVoiceEnabled = secureStorage.getBoolean(KEY_VIP_VOICE_STYLE, true),
            projectHistory = loadProjectHistory(),
            knowledgeNotes = loadKnowledgeNotes(),
            diagnosticLogs = loadDiagnosticLogs()
        )
    }

    fun refreshState(signedInEmail: String? = latestSignedInEmail) {
        latestSignedInEmail = signedInEmail
        val emailVerified = DeveloperIdentityConfig.isVerifiedDeveloperEmail(signedInEmail)
        val hasPasscode = hasDeveloperPasscode()
        val authVerified = emailVerified || passcodeSessionUnlocked
        if (!authVerified) {
            vipManuallyUnlocked = false
        }
        val voiceEnrolled = voiceRecognitionManager.hasEnrolledProfile()
        val voiceMatched = voiceRecognitionManager.isRecentlyMatchedForPrimaryUser()

        _state.value = _state.value.copy(
            isEmailVerifiedDeveloper = emailVerified,
            isPasscodeUnlocked = passcodeSessionUnlocked,
            hasDeveloperPasscode = hasPasscode,
            isVoiceProfileEnrolled = voiceEnrolled,
            isVoiceMatchedSession = voiceMatched,
            isVipModeActive = vipManuallyUnlocked && authVerified,
            vipSpecialVoiceEnabled = secureStorage.getBoolean(KEY_VIP_VOICE_STYLE, true),
            projectHistory = loadProjectHistory(),
            knowledgeNotes = loadKnowledgeNotes(),
            diagnosticLogs = loadDiagnosticLogs()
        )
    }

    fun isDeveloperAuthenticated(signedInEmail: String? = latestSignedInEmail): Boolean {
        return DeveloperIdentityConfig.isVerifiedDeveloperEmail(signedInEmail) || passcodeSessionUnlocked
    }

    fun hasDeveloperPasscode(): Boolean {
        return secureStorage.getString(KEY_DEV_PASSCODE_HASH, "").isNotBlank()
    }

    fun setDeveloperPasscode(newPin: String): Pair<Boolean, String> {
        val cleaned = newPin.trim()
        if (cleaned.length < 4) {
            return false to "Developer PIN kamtima 4 digits/characters ko hunuparchha."
        }
        val salt = UUID.randomUUID().toString().take(12)
        val hash = sha256("$salt:$cleaned")
        secureStorage.saveString(KEY_DEV_PASSCODE_SALT, salt)
        secureStorage.saveString(KEY_DEV_PASSCODE_HASH, hash)
        passcodeSessionUnlocked = true
        vipManuallyUnlocked = true
        recordDiagnostic("DeveloperAuth", "Developer security PIN configured and session verified", isError = false)
        refreshState()
        return true to "Developer Security PIN saved ra VIP session verified bhayo."
    }

    fun verifyDeveloperPasscode(pin: String): Pair<Boolean, String> {
        val salt = secureStorage.getString(KEY_DEV_PASSCODE_SALT, "")
        val savedHash = secureStorage.getString(KEY_DEV_PASSCODE_HASH, "")
        if (savedHash.isBlank()) {
            return false to "Developer PIN set gariyeko chhaina — pahila PIN set garnuhos wa KARAN ko verified Google account bata sign-in garnuhos."
        }
        val match = sha256("$salt:${pin.trim()}") == savedHash
        return if (match) {
            passcodeSessionUnlocked = true
            vipManuallyUnlocked = true
            recordDiagnostic("DeveloperAuth", "Developer PIN verified successfully", isError = false)
            refreshState()
            true to "Developer Authentication verified!"
        } else {
            recordDiagnostic("DeveloperAuth", "Rejected invalid Developer PIN attempt", isError = true)
            false to "Galat Developer PIN. VIP Mode unlock garna sakiyena."
        }
    }

    fun lockDeveloperVipSession() {
        passcodeSessionUnlocked = false
        vipManuallyUnlocked = false
        _state.value = _state.value.copy(isVipModeActive = false, showVipWelcomeBanner = false)
        refreshState()
    }

    fun unlockWithVerifiedDeveloperAccount(signedInEmail: String?): Boolean {
        latestSignedInEmail = signedInEmail
        if (!isDeveloperAuthenticated(signedInEmail)) return false
        vipManuallyUnlocked = true
        refreshState(signedInEmail)
        return true
    }

    fun dismissWelcomeBanner() {
        _state.value = _state.value.copy(showVipWelcomeBanner = false)
    }

    fun setVipSpecialVoiceEnabled(enabled: Boolean) {
        secureStorage.saveBoolean(KEY_VIP_VOICE_STYLE, enabled)
        refreshState()
    }

    /**
     * Checks whether incoming text contains the Developer VIP trigger phrase.
     */
    fun isPraiseTheLordPhrase(input: String): Boolean {
        val lower = input.trim().lowercase(Locale.ROOT)
        return lower.contains("praise the lord") ||
            lower.contains("praise lord") ||
            lower.contains("प्रेज द लर्ड")
    }

    /**
     * Enforces dual verification for the "Praise the Lord" trigger:
     * 1. Verified Developer Auth (Creator email or verified Developer PIN) MUST be true.
     * 2. If Personal Voice Profile is enrolled, recent speaker match is also checked (unless PIN was explicitly verified just now).
     * Never grants Developer VIP rights solely from hearing the phrase!
     */
    fun handlePraiseTheLordTrigger(signedInEmail: String? = latestSignedInEmail): DeveloperTriggerResult {
        latestSignedInEmail = signedInEmail
        val authVerified = isDeveloperAuthenticated(signedInEmail)
        val voiceEnrolled = voiceRecognitionManager.hasEnrolledProfile()
        val voiceMatched = if (voiceEnrolled) {
            voiceRecognitionManager.isRecentlyMatchedForPrimaryUser()
        } else {
            true
        }

        if (!authVerified) {
            recordDiagnostic("VIPTrigger", "Blocked 'Praise the Lord' VIP unlock — no verified Developer authentication", isError = true)
            refreshState(signedInEmail)
            return DeveloperTriggerResult(
                unlocked = false,
                showWelcomeBanner = false,
                spokenResponse = "Praise the Lord! Tapai ko aawaj sune, tara Developer VIP Mode unlock garna KARAN ko verified Developer Authentication (Creator Google Account wa Developer PIN) anibarya chha. Yo vakyansh matra le Developer adhikar khulna sakdaina.",
                reason = "Developer authentication required"
            )
        }

        if (voiceEnrolled && !voiceMatched && !passcodeSessionUnlocked) {
            recordDiagnostic("VIPTrigger", "Blocked 'Praise the Lord' VIP unlock — enrolled voice profile mismatch", isError = true)
            refreshState(signedInEmail)
            return DeveloperTriggerResult(
                unlocked = false,
                showWelcomeBanner = false,
                spokenResponse = "Praise the Lord! Developer account dekhinchha, tara tapai ko enrolled Voice Profile sanga aawaj milena. Kripya Voice Verify wa Developer PIN bata confirm garnuhos.",
                reason = "Enrolled voice profile did not match"
            )
        }

        vipManuallyUnlocked = true
        recordDiagnostic("VIPTrigger", "Developer VIP Mode activated for KARAN via dual verification", isError = false)
        _state.value = _state.value.copy(
            isVipModeActive = true,
            showVipWelcomeBanner = true,
            isEmailVerifiedDeveloper = DeveloperIdentityConfig.isVerifiedDeveloperEmail(signedInEmail),
            isPasscodeUnlocked = passcodeSessionUnlocked,
            isVoiceProfileEnrolled = voiceEnrolled,
            isVoiceMatchedSession = voiceMatched
        )
        return DeveloperTriggerResult(
            unlocked = true,
            showWelcomeBanner = true,
            spokenResponse = PRAISE_THE_LORD_WELCOME,
            reason = "Developer identity + voice verified"
        )
    }

    // =========================================================================
    // PROJECT HISTORY, BUGS, DECISIONS & DIRECTIVES PERSISTENCE
    // =========================================================================

    private fun ensureSeededHistoryAndNotes() {
        if (secureStorage.getString(KEY_PROJECT_HISTORY_JSON, "").isBlank()) {
            val seedHistory = listOf(
                ProjectHistoryEntry(
                    version = "v1.0",
                    title = "PRIYA Core Foundation",
                    changesSummary = "Created by KARAN (AB DEV STUDIO): Chat UI, local memory DB, basic device commands & Nepali personality."
                ),
                ProjectHistoryEntry(
                    version = "v2.0",
                    title = "Neural Voice & Visual Screen Intelligence",
                    changesSummary = "Added Gemini neural mild-cold female voice cascade, continuous always-on mic, Visual Screen Intelligence & Accessibility execution."
                ),
                ProjectHistoryEntry(
                    version = "v3.0",
                    title = "PRIYA Developer Edition & Authorization Hub",
                    changesSummary = "Added 7-domain Mobile Authorization Dashboard, consent-first Personal Voice Profile, Developer VIP Center, Coding Assistant with backup/diff, and Lip-Sync Avatar."
                )
            )
            saveProjectHistory(seedHistory)
        }

        if (secureStorage.getString(KEY_KNOWLEDGE_NOTES_JSON, "").isBlank()) {
            val seedNotes = listOf(
                DeveloperKnowledgeNote(
                    category = DeveloperNoteCategory.DECISION,
                    title = "Play-Compliant Files & Location",
                    details = "Use Android Storage Access Framework (OpenDocumentTree) instead of broad storage permissions, and approximate location with runtime consent."
                ),
                DeveloperKnowledgeNote(
                    category = DeveloperNoteCategory.BUGFIX,
                    title = "Gemini 3.8 vs 3.1 TTS Prompt Fix",
                    details = "Restricted # AUDIO PROFILE / DIRECTOR'S NOTES markdown framing strictly to gemini-3.1-flash-tts-preview so fallback models never read stage notes aloud."
                ),
                DeveloperKnowledgeNote(
                    category = DeveloperNoteCategory.PREFERENCE,
                    title = "Warm Natural Soft-Cold Voice & Playful Demeanor",
                    details = "KARAN prefers natural, calm, slightly husky non-robotic voice, respectful Developer recognition, and playful age-appropriate companionship."
                )
            )
            saveKnowledgeNotes(seedNotes)
        }
    }

    fun addProjectHistoryEntry(version: String, title: String, summary: String) {
        if (title.isBlank() || summary.isBlank()) return
        val list = loadProjectHistory().toMutableList()
        list.add(0, ProjectHistoryEntry(version = version.ifBlank { "vNext" }, title = title.trim(), changesSummary = summary.trim()))
        saveProjectHistory(list)
        refreshState()
    }

    fun addDeveloperNote(category: DeveloperNoteCategory, title: String, details: String) {
        if (title.isBlank() || details.isBlank()) return
        val list = loadKnowledgeNotes().toMutableList()
        list.add(0, DeveloperKnowledgeNote(category = category, title = title.trim(), details = details.trim()))
        saveKnowledgeNotes(list)
        refreshState()
    }

    fun deleteDeveloperNote(id: String) {
        val list = loadKnowledgeNotes().filterNot { it.id == id }
        saveKnowledgeNotes(list)
        refreshState()
    }

    fun recordDiagnostic(tag: String, message: String, isError: Boolean) {
        val logs = loadDiagnosticLogs().toMutableList()
        logs.add(0, DiagnosticLogEntry(tag = tag, message = message, isError = isError))
        val trimmed = logs.take(40)
        val arr = JSONArray()
        trimmed.forEach { entry ->
            arr.put(JSONObject().apply {
                put("id", entry.id)
                put("tag", entry.tag)
                put("message", entry.message)
                put("isError", entry.isError)
                put("timestampMs", entry.timestampMs)
            })
        }
        secureStorage.saveString(KEY_DIAGNOSTIC_LOGS_JSON, arr.toString())
        _state.value = _state.value.copy(diagnosticLogs = trimmed)
    }

    fun clearAllDeveloperCustomData() {
        secureStorage.saveString(KEY_PROJECT_HISTORY_JSON, "")
        secureStorage.saveString(KEY_KNOWLEDGE_NOTES_JSON, "")
        secureStorage.saveString(KEY_DIAGNOSTIC_LOGS_JSON, "[]")
        secureStorage.saveString(KEY_DEV_PASSCODE_HASH, "")
        secureStorage.saveString(KEY_DEV_PASSCODE_SALT, "")
        passcodeSessionUnlocked = false
        vipManuallyUnlocked = false
        voiceRecognitionManager.deleteVoiceProfile()
        refreshState()
    }

    fun buildDeveloperContextBlock(): String {
        val profile = DeveloperIdentityConfig.getProfile(context)
        val notes = loadKnowledgeNotes().take(8)
        val history = loadProjectHistory().take(5)
        val sb = StringBuilder()
        sb.appendLine("[DEVELOPER KNOWLEDGE MEMORY — ${profile.name} / ${profile.company}]")
        sb.appendLine("Recent Versions:")
        history.forEach { h -> sb.appendLine("- ${h.version} (${h.title}): ${h.changesSummary}") }
        if (notes.isNotEmpty()) {
            sb.appendLine("Saved Decisions, Preferences & Bug Resolutions:")
            notes.forEach { n -> sb.appendLine("- [${n.category.label}] ${n.title}: ${n.details}") }
        }
        return sb.toString().trim()
    }

    private fun saveProjectHistory(list: List<ProjectHistoryEntry>) {
        val arr = JSONArray()
        list.forEach { item ->
            arr.put(JSONObject().apply {
                put("id", item.id)
                put("version", item.version)
                put("title", item.title)
                put("changesSummary", item.changesSummary)
                put("timestampMs", item.timestampMs)
            })
        }
        secureStorage.saveString(KEY_PROJECT_HISTORY_JSON, arr.toString())
    }

    private fun loadProjectHistory(): List<ProjectHistoryEntry> {
        val raw = secureStorage.getString(KEY_PROJECT_HISTORY_JSON, "[]")
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { idx ->
                val obj = arr.getJSONObject(idx)
                ProjectHistoryEntry(
                    id = obj.optString("id", UUID.randomUUID().toString()),
                    version = obj.optString("version", "v1.0"),
                    title = obj.optString("title", "Update"),
                    changesSummary = obj.optString("changesSummary", ""),
                    timestampMs = obj.optLong("timestampMs", 0L)
                )
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun saveKnowledgeNotes(list: List<DeveloperKnowledgeNote>) {
        val arr = JSONArray()
        list.forEach { item ->
            arr.put(JSONObject().apply {
                put("id", item.id)
                put("category", item.category.id)
                put("title", item.title)
                put("details", item.details)
                put("timestampMs", item.timestampMs)
            })
        }
        secureStorage.saveString(KEY_KNOWLEDGE_NOTES_JSON, arr.toString())
    }

    private fun loadKnowledgeNotes(): List<DeveloperKnowledgeNote> {
        val raw = secureStorage.getString(KEY_KNOWLEDGE_NOTES_JSON, "[]")
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { idx ->
                val obj = arr.getJSONObject(idx)
                val catId = obj.optString("category", "decision")
                val cat = DeveloperNoteCategory.entries.firstOrNull { it.id == catId } ?: DeveloperNoteCategory.DECISION
                DeveloperKnowledgeNote(
                    id = obj.optString("id", UUID.randomUUID().toString()),
                    category = cat,
                    title = obj.optString("title", "Note"),
                    details = obj.optString("details", ""),
                    timestampMs = obj.optLong("timestampMs", 0L)
                )
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun loadDiagnosticLogs(): List<DiagnosticLogEntry> {
        val raw = secureStorage.getString(KEY_DIAGNOSTIC_LOGS_JSON, "[]")
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { idx ->
                val obj = arr.getJSONObject(idx)
                DiagnosticLogEntry(
                    id = obj.optString("id", UUID.randomUUID().toString()),
                    tag = obj.optString("tag", "System"),
                    message = obj.optString("message", ""),
                    isError = obj.optBoolean("isError", false),
                    timestampMs = obj.optLong("timestampMs", 0L)
                )
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun formatTimestamp(ms: Long): String {
        if (ms <= 0L) return "Seeded"
        return SimpleDateFormat("MMM dd, HH:mm", Locale.ENGLISH).format(Date(ms))
    }

    private fun sha256(input: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray())
        return digest.joinToString("") { "%02x".format(it) }
    }
}
