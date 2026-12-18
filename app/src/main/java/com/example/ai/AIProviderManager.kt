package com.example.ai

import android.content.Context
import android.util.Log
import com.example.accessibility.ScreenContextTracker
import com.example.accessibility.ScreenIntelligenceInsight
import com.example.accessibility.ScreenSnapshot
import com.example.agent.AgentToolRegistry
import com.example.agent.PriyaEmotionState
import com.example.agent.PriyaPersonaMode
import com.example.config.DeveloperIdentityConfig
import com.example.data.local.ChatMessageEntity
import com.example.data.local.MemoryEntity
import com.example.data.security.SecureStorageManager
import com.example.data.security.UserNameHelper
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

data class PlannedToolStep(
    val toolId: String,
    val arguments: Map<String, Any>,
    val rationale: String
)

data class StructuredAgentPlan(
    val mode: String, // "direct_reply" or "execute_tools"
    val steps: List<PlannedToolStep>,
    val spokenReply: String,
    val error: String? = null
)

data class LiveUiStepDecision(
    val action: String, // tap, type_and_submit, type, scroll_down, scroll_up, swipe_left, swipe_right, back, home, wait, done, need_confirmation, fail
    val targetOrText: String = "",
    val fieldHint: String = "",
    val reason: String = "",
    val spokenReply: String = ""
)

class AIProviderManager(
    private val secureStorage: SecureStorageManager,
    private val appContext: Context? = null
) {

    companion object {
        private const val TAG = "AIProviderManager"
        const val PRIMARY_GEMINI_MODEL = "gemini-4-hydrogen"
        const val FALLBACK_GEMINI_MODEL = "gemini-3.5-flash-lite"
        private const val PRIMARY_TIMEOUT_MS = 25_000L
        private const val FALLBACK_TIMEOUT_MS = 35_000L

        private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
        private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
        private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
            "unavailable",
            "overloaded",
            "high demand",
            "resource exhausted",
            "resource_exhausted",
            "quota",
            "rate limit",
            "too many requests",
            "deadline exceeded"
        )
    }

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .build()

    private val _providers = MutableStateFlow<List<AIProviderConfig>>(emptyList())
    val providers: StateFlow<List<AIProviderConfig>> = _providers

    private val _personality = MutableStateFlow(PersonalityConfig())
    val personality: StateFlow<PersonalityConfig> = _personality

    // Structured JSON schema for multi-step Jarvis agent planning
    private val agentPlanSchema by lazy {
        Schema.obj(
            properties = mapOf(
                "mode" to Schema.enumeration(
                    values = listOf("direct_reply", "execute_tools"),
                    description = "Use execute_tools when any device/app/screen/message/media/alarm/web/PC action is needed, otherwise direct_reply."
                ),
                "steps" to Schema.array(
                    items = Schema.obj(
                        properties = mapOf(
                            "toolId" to Schema.string(description = "Exact tool id from catalog"),
                            "argumentsJson" to Schema.string(description = "JSON object string of arguments for this tool"),
                            "rationale" to Schema.string(description = "Brief purpose of step")
                        )
                    ),
                    description = "Ordered list of 0 to 5 tool steps."
                ),
                "spokenReply" to Schema.string(
                    description = "Warm, natural 1-3 sentence response in user's language matching Priya's active persona and emotion."
                )
            )
        )
    }

    // Structured JSON schema for human-like Visual Screen Intelligence analysis
    private val screenIntelligenceSchema by lazy {
        Schema.obj(
            properties = mapOf(
                "whatIsHappening" to Schema.string(description = "Clear human explanation of what app/screen/dialog is open right now."),
                "userIntentAndStep" to Schema.string(description = "What the user seems to be trying to accomplish and which step they are currently on."),
                "errorOrConfusion" to Schema.string(description = "Any error, warning, empty required input, dialog, or confusing state visible (empty string if none)."),
                "recommendedNextStep" to Schema.string(description = "Best logical next step to guide the user forward."),
                "proactiveActionTarget" to Schema.string(description = "Exact button/field label to tap or act on next, if clearly visible (empty if none or uncertain)."),
                "uncertaintyNote" to Schema.string(description = "Explicit disclosure of anything missing, unlabeled, obscured, or uncertain on screen (empty if clear)."),
                "spokenGuidance" to Schema.string(description = "Warm 1-3 sentence voice-friendly guidance in the user's language (Romanized Nepali / Nepali / English) covering what's happening, next step, and any uncertainty.")
            )
        )
    }

    // Structured JSON schema for real-time Observe-Think-Act inside-app UI navigation
    private val liveUiStepSchema by lazy {
        Schema.obj(
            properties = mapOf(
                "action" to Schema.enumeration(
                    values = listOf(
                        "tap", "type_and_submit", "type", "scroll_down", "scroll_up",
                        "swipe_left", "swipe_right", "back", "home", "wait",
                        "done", "need_confirmation", "fail"
                    ),
                    description = "Single next UI action to take on the active screen, or 'done' when goal is achieved, or 'need_confirmation' before payment/purchase/delete/sending external message."
                ),
                "targetOrText" to Schema.string(
                    description = "For tap: exact visible button/item label or ordinal ('first', 'second'). For type/type_and_submit: exact text to type. Empty for scroll/swipe/back/done."
                ),
                "fieldHint" to Schema.string(
                    description = "For type/type_and_submit: optional label/hint of input box (e.g. 'search', 'message'). Empty otherwise."
                ),
                "reason" to Schema.string(description = "Brief reason for this step."),
                "spokenReply" to Schema.string(description = "If action is done/need_confirmation/fail, natural short reply in user's language.")
            )
        )
    }

    // Lazily constructed Firebase AI Logic models for quick connection tests / fallback use
    private val primaryTestModel by lazy {
        createFirebaseModel(
            modelName = PRIMARY_GEMINI_MODEL,
            level = ThinkingLevel.LOW
        )
    }

    private val fallbackTestModel by lazy {
        createFirebaseModel(
            modelName = FALLBACK_GEMINI_MODEL,
            level = ThinkingLevel.MINIMAL
        )
    }

    private fun createFirebaseModel(
        modelName: String,
        level: ThinkingLevel,
        systemPrompt: String? = null,
        structuredPlan: Boolean = false,
        customSchema: Schema? = null
    ): GenerativeModel {
        val activeSchema = customSchema ?: if (structuredPlan) agentPlanSchema else null
        val config = generationConfig {
            temperature = if (activeSchema != null) 0.25f else 0.72f
            maxOutputTokens = if (activeSchema != null) 4096 else 700
            if (activeSchema != null) {
                responseMimeType = "application/json"
                responseSchema = activeSchema
            }
            thinkingConfig = thinkingConfig {
                thinkingLevel = level
            }
        }
        return Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = config,
            systemInstruction = systemPrompt?.let { content { text(it) } }
        )
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    suspend fun <T> runWithFirebaseFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary Firebase AI model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary Firebase AI model hit transient failure; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    init {
        loadProviders()
    }

    private fun loadProviders() {
        val savedList = mutableListOf<AIProviderConfig>()

        // 1. Firebase AI Logic (Gemini 4 Hydrogen — Zero API Key Needed)
        savedList.add(
            AIProviderConfig(
                id = "gemini_profile",
                type = ProviderType.GEMINI,
                name = "Firebase AI Logic (Gemini 4 Hydrogen)",
                apiKey = "FIREBASE_APP_CHECK",
                baseUrl = "firebase://ai.logic",
                model = PRIMARY_GEMINI_MODEL,
                isEnabled = true,
                isPrimary = secureStorage.getBoolean("provider_gemini_primary", true),
                isFallback = secureStorage.getBoolean("provider_gemini_fallback", false),
                statusMessage = "App Check Verified (Built-In)"
            )
        )

        // 2. OpenAI Compatible
        savedList.add(
            AIProviderConfig(
                id = "openai_profile",
                type = ProviderType.OPENAI,
                name = "OpenAI Compatible",
                apiKey = secureStorage.getString("provider_openai_key"),
                baseUrl = secureStorage.getString("provider_openai_url", "https://api.openai.com/v1"),
                model = secureStorage.getString("provider_openai_model", "gpt-4o-mini"),
                isEnabled = secureStorage.getBoolean("provider_openai_enabled", true),
                isPrimary = secureStorage.getBoolean("provider_openai_primary", false),
                isFallback = secureStorage.getBoolean("provider_openai_fallback", true)
            )
        )

        // 3. Custom REST AI
        savedList.add(
            AIProviderConfig(
                id = "custom_rest_profile",
                type = ProviderType.CUSTOM_REST,
                name = "Custom REST AI Endpoint",
                apiKey = secureStorage.getString("provider_custom_key"),
                baseUrl = secureStorage.getString("provider_custom_url", "https://api.together.xyz/v1"),
                model = secureStorage.getString("provider_custom_model", "meta-llama/Llama-3-8b-chat-hf"),
                isEnabled = secureStorage.getBoolean("provider_custom_enabled", false),
                isPrimary = false,
                isFallback = false
            )
        )

        // 4. Local / Offline Engine
        savedList.add(
            AIProviderConfig(
                id = "local_offline_profile",
                type = ProviderType.LOCAL_OFFLINE,
                name = "Priya Neural Core (Offline)",
                apiKey = "OFFLINE_STANDALONE",
                baseUrl = "internal://priya.neural.offline",
                model = "Priya-Quantum-Local-v1",
                isEnabled = true,
                isPrimary = false,
                isFallback = false
            )
        )

        // 5. DeepSeek AI
        savedList.add(
            AIProviderConfig(
                id = "deepseek_profile",
                type = ProviderType.DEEPSEEK,
                name = "DeepSeek AI (V3 / R1)",
                apiKey = secureStorage.getString("provider_deepseek_key"),
                baseUrl = secureStorage.getString("provider_deepseek_url", "https://api.deepseek.com"),
                model = secureStorage.getString("provider_deepseek_model", "deepseek-chat"),
                isEnabled = secureStorage.getBoolean("provider_deepseek_enabled", false),
                isPrimary = secureStorage.getBoolean("provider_deepseek_primary", false),
                isFallback = secureStorage.getBoolean("provider_deepseek_fallback", false)
            )
        )

        // 6. Anthropic Claude Compatible
        savedList.add(
            AIProviderConfig(
                id = "claude_profile",
                type = ProviderType.CLAUDE,
                name = "Anthropic Claude Compatible",
                apiKey = secureStorage.getString("provider_claude_key"),
                baseUrl = secureStorage.getString("provider_claude_url", "https://api.anthropic.com/v1"),
                model = secureStorage.getString("provider_claude_model", "claude-3-5-sonnet-20241022"),
                isEnabled = secureStorage.getBoolean("provider_claude_enabled", false),
                isPrimary = secureStorage.getBoolean("provider_claude_primary", false),
                isFallback = secureStorage.getBoolean("provider_claude_fallback", false)
            )
        )

        // 7. Groq Ultra-Fast Llama
        savedList.add(
            AIProviderConfig(
                id = "groq_profile",
                type = ProviderType.GROQ,
                name = "Groq Llama 3 (Ultra Fast)",
                apiKey = secureStorage.getString("provider_groq_key"),
                baseUrl = secureStorage.getString("provider_groq_url", "https://api.groq.com/openai/v1"),
                model = secureStorage.getString("provider_groq_model", "llama-3.3-70b-versatile"),
                isEnabled = secureStorage.getBoolean("provider_groq_enabled", false),
                isPrimary = secureStorage.getBoolean("provider_groq_primary", false),
                isFallback = secureStorage.getBoolean("provider_groq_fallback", false)
            )
        )

        _providers.value = savedList
    }

    fun getGeminiKey(): String = ""

    fun isKeyValid(key: String?): Boolean {
        if (key.isNullOrBlank()) return false
        val trimmed = key.trim()
        return trimmed != "OFFLINE_STANDALONE" &&
            trimmed != "MY_OPENAI_API_KEY" &&
            trimmed != "MY_ELEVENLABS_API_KEY" &&
            !trimmed.startsWith("MY_") &&
            trimmed.length >= 10
    }

    fun hasValidGeminiKey(): Boolean = true

    fun isUsingFirebaseAiLogic(): Boolean = true

    fun getActiveOnlineProvider(): AIProviderConfig? {
        val list = _providers.value
        val gemini = list.firstOrNull { it.type == ProviderType.GEMINI && it.isEnabled }
        val primary = list.firstOrNull { config ->
            config.isPrimary && config.isEnabled && (
                config.type == ProviderType.GEMINI ||
                    (config.type != ProviderType.LOCAL_OFFLINE && isKeyValid(config.apiKey))
                )
        }
        return primary ?: gemini
    }

    fun hasValidOnlineKey(): Boolean = getActiveOnlineProvider() != null

    fun updateGeminiKey(apiKey: String, model: String = PRIMARY_GEMINI_MODEL) {
        setPrimaryProvider("gemini_profile")
    }

    fun updateProvider(
        id: String,
        apiKey: String,
        baseUrl: String,
        model: String,
        isEnabled: Boolean,
        isPrimary: Boolean,
        isFallback: Boolean
    ) {
        val sanitizedKey = apiKey.trim().removeSurrounding("\"").removeSurrounding("'").removePrefix("Bearer ").trim()
        val current = _providers.value.toMutableList()
        val index = current.indexOfFirst { it.id == id }
        if (index != -1) {
            val updated = current[index].copy(
                apiKey = if (current[index].type == ProviderType.GEMINI) "FIREBASE_APP_CHECK" else sanitizedKey,
                baseUrl = baseUrl.trim(),
                model = if (current[index].type == ProviderType.GEMINI) PRIMARY_GEMINI_MODEL else model.trim(),
                isEnabled = isEnabled,
                isPrimary = isPrimary,
                isFallback = isFallback
            )
            current[index] = updated

            if (isPrimary) {
                for (i in current.indices) {
                    if (i != index) current[i] = current[i].copy(isPrimary = false)
                }
            }
            if (isFallback) {
                for (i in current.indices) {
                    if (i != index) current[i] = current[i].copy(isFallback = false)
                }
            }
            _providers.value = current
            saveProviderToStorage(updated)
        }
    }

    fun setPrimaryProvider(id: String) {
        val current = _providers.value.toMutableList()
        for (i in current.indices) {
            val isMatch = current[i].id == id
            current[i] = current[i].copy(isPrimary = isMatch)
            saveProviderToStorage(current[i])
        }
        _providers.value = current
    }

    fun setFallbackProvider(id: String) {
        val current = _providers.value.toMutableList()
        for (i in current.indices) {
            val isMatch = current[i].id == id
            current[i] = current[i].copy(isFallback = isMatch)
            saveProviderToStorage(current[i])
        }
        _providers.value = current
    }

    private fun saveProviderToStorage(config: AIProviderConfig) {
        val prefix = when (config.type) {
            ProviderType.GEMINI -> "gemini"
            ProviderType.OPENAI -> "openai"
            ProviderType.DEEPSEEK -> "deepseek"
            ProviderType.CLAUDE -> "claude"
            ProviderType.GROQ -> "groq"
            ProviderType.CUSTOM_REST -> "custom"
            ProviderType.LOCAL_OFFLINE -> "offline"
            ProviderType.CLAUDE_COMPATIBLE -> "deepseek"
        }
        secureStorage.saveString("provider_${prefix}_key", config.apiKey)
        secureStorage.saveString("provider_${prefix}_url", config.baseUrl)
        secureStorage.saveString("provider_${prefix}_model", config.model)
        secureStorage.saveBoolean("provider_${prefix}_enabled", config.isEnabled)
        secureStorage.saveBoolean("provider_${prefix}_primary", config.isPrimary)
        secureStorage.saveBoolean("provider_${prefix}_fallback", config.isFallback)
    }

    fun deleteCredentials(id: String) {
        val current = _providers.value.toMutableList()
        val index = current.indexOfFirst { it.id == id }
        if (index != -1) {
            if (current[index].type == ProviderType.GEMINI) return
            val updated = current[index].copy(apiKey = "")
            current[index] = updated
            _providers.value = current
            saveProviderToStorage(updated)
        }
    }

    fun updatePersonality(newConfig: PersonalityConfig) {
        _personality.value = newConfig
    }

    suspend fun testConnection(id: String): Pair<Boolean, String> = withContext(Dispatchers.IO) {
        val provider = _providers.value.find { it.id == id }
            ?: return@withContext Pair(false, "Provider configuration not found.")

        if (provider.type == ProviderType.LOCAL_OFFLINE) {
            return@withContext Pair(true, "Local Neural Core is active.")
        }

        val start = System.currentTimeMillis()
        try {
            when (provider.type) {
                ProviderType.GEMINI -> {
                    val responseText = runWithFirebaseFallback(primaryTestModel, fallbackTestModel) { model ->
                        val buffer = StringBuilder()
                        model.generateContentStream("Reply with one short line confirming Priya AI is online.").collect { chunk ->
                            chunk.text?.let { buffer.append(it) }
                        }
                        buffer.toString()
                    }
                    val latency = System.currentTimeMillis() - start
                    if (responseText.isNotBlank()) {
                        Pair(true, "Firebase AI Logic Active! (${latency}ms) — $PRIMARY_GEMINI_MODEL")
                    } else {
                        Pair(false, "Firebase AI Logic returned an empty response.")
                    }
                }
                ProviderType.OPENAI, ProviderType.DEEPSEEK, ProviderType.CLAUDE, ProviderType.GROQ, ProviderType.CUSTOM_REST, ProviderType.CLAUDE_COMPATIBLE -> {
                    if (provider.apiKey.isBlank()) {
                        return@withContext Pair(false, "API Key is missing for ${provider.name}.")
                    }
                    val url = "${provider.baseUrl}/chat/completions"
                    val json = JSONObject().apply {
                        put("model", provider.model)
                        put("messages", JSONArray().apply {
                            put(JSONObject().apply {
                                put("role", "user")
                                put("content", "Ping test")
                            })
                        })
                        put("max_tokens", 10)
                    }
                    val body = json.toString().toRequestBody("application/json".toMediaType())
                    val request = Request.Builder()
                        .url(url)
                        .header("Authorization", "Bearer ${provider.apiKey}")
                        .post(body)
                        .build()
                    val response = client.newCall(request).execute()
                    val latency = System.currentTimeMillis() - start
                    response.use {
                        if (it.isSuccessful) {
                            Pair(true, "Success (${latency}ms) - Connected to ${provider.name}")
                        } else {
                            Pair(false, "Error ${it.code}: ${it.message}")
                        }
                    }
                }
                ProviderType.LOCAL_OFFLINE -> {
                    Pair(true, "Local Neural Core is active.")
                }
            }
        } catch (e: TimeoutCancellationException) {
            Pair(false, "Firebase AI timed out. Please check internet connection and retry.")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Provider connection test failed for $id", e)
            Pair(false, "Connection failed: ${e.localizedMessage ?: "Unknown error"}")
        }
    }

    /**
     * Generates a structured multi-step tool plan OR conversational reply using ultra-fast
     * Gemini 3.5 Flash-Lite (ThinkingLevel.MINIMAL) with automatic failover to Gemini 4 Hydrogen.
     */
    suspend fun planAgentActions(
        prompt: String,
        history: List<ChatMessageEntity> = emptyList(),
        memories: List<MemoryEntity> = emptyList(),
        continuumContext: com.example.data.continuum.ContinuumContextPayload? = null,
        personaMode: PriyaPersonaMode = PriyaPersonaMode.GF_MODE,
        emotionState: PriyaEmotionState = PriyaEmotionState.DEEP_LOVE,
        nakharaLevel: Int = 1,
        screenSummary: String? = null
    ): StructuredAgentPlan = withContext(Dispatchers.IO) {
        val baseSystem = buildSystemPrompt(
            memories = memories,
            continuumContext = continuumContext,
            personaMode = personaMode,
            emotionState = emotionState,
            nakharaLevel = nakharaLevel,
            currentUserPrompt = prompt
        )
        val toolCatalog = AgentToolRegistry.getCompactPromptCatalog()
        val screenInfo = if (!screenSummary.isNullOrBlank()) "\nCURRENT VISIBLE SCREEN:\n${screenSummary.take(800)}\n" else ""

        val plannerInstruction = """
$baseSystem

AGENT TOOL PLANNING MODE:
Decide whether the user wants device/in-app automation OR normal conversation.
Available tools:
$toolCatalog
$screenInfo

PLANNING RULES:
1. If user asks to open apps, search/play/tap/type/scroll INSIDE any app, call someone, send/reply WhatsApp/Messenger/SMS/email, read notifications/messages, browse/read webpages, run Python automation, control flashlight/volume/settings, set alarm/timer, read screen, or control PC -> set mode = "execute_tools" and populate ordered "steps" (up to 5 steps).
2. For opening any app + searching inside it + tapping/playing a song, video, creator, or item (e.g. "YouTube kholera Kesariya bajau", "Spotify ma Arijit Singh play gara") -> prefer `in_app_search_and_action` with `appName`, `query`, and `autoSelect=true`.
3. For CROSS-APP RELAY ("read screen / search web / read webpage AND send/reply in WhatsApp/Messenger"): chain steps in order and use `{LAST_OUTPUT}` inside the next step's `message` or `text` argument! Example: Step 1 `browser_automation` (action="search_and_summarize", targetOrQuery="Nepal weather") -> Step 2 `compose_message` (platform="whatsapp", recipient="Ram", message="{LAST_OUTPUT}").
4. For hands-free messaging replies ("WhatsApp ma Ram lai reply deu: ok aauchu", "Messenger ma last message reply gara"): use `send_notification_reply` with `message`, optional `appName`, and optional `sender`! For reading incoming messages: use `read_notifications`.
5. For live web summarization or webpage reading without leaving app: use `browser_automation` (`search_and_summarize`, `read_url`, `open_url`, `open_search`). For multi-step loops/scripts: use `run_python_automation`.
6. Extract clean entity values! Strip command verbs & wake words ("priya", "open", "khola", "garera", "play gara"). In "argumentsJson", return valid JSON matching parameter names.
7. For pure conversation, emotional chat, questions, advice, or greetings -> set mode = "direct_reply" with empty steps [] and give a warm, concise 1-2 sentence spokenReply in user's language (Romanized Nepali / Nepali / Hindi / English), without markdown asterisks or bracket tags.
""".trimIndent()

        val primaryPlanner = createFirebaseModel(
            modelName = FALLBACK_GEMINI_MODEL,
            level = ThinkingLevel.MINIMAL,
            systemPrompt = plannerInstruction,
            structuredPlan = true
        )
        val fallbackPlanner = createFirebaseModel(
            modelName = PRIMARY_GEMINI_MODEL,
            level = ThinkingLevel.LOW,
            systemPrompt = plannerInstruction,
            structuredPlan = true
        )

        val recentContextText = history.takeLast(6).joinToString("\n") {
            val speaker = if (it.role == "user") "Boss" else "Priya"
            "$speaker: ${it.content}"
        }
        val plannerInput = if (recentContextText.isNotBlank()) {
            "Recent chat context:\n$recentContextText\n\nLatest user message:\n$prompt"
        } else {
            prompt
        }

        try {
            val jsonString = runWithFirebaseFallback(primaryPlanner, fallbackPlanner) { model ->
                val buffer = StringBuilder()
                model.generateContentStream(plannerInput).collect { chunk ->
                    chunk.text?.let { buffer.append(it) }
                }
                buffer.toString()
            }

            if (jsonString.isBlank()) {
                return@withContext StructuredAgentPlan(
                    mode = "direct_reply",
                    steps = emptyList(),
                    spokenReply = "",
                    error = "Empty response from Gemini planner."
                )
            }

            val root = JSONObject(jsonString)
            val mode = root.optString("mode", "direct_reply")
            val spokenReply = root.optString("spokenReply", "").trim()
            val stepsArr = root.optJSONArray("steps") ?: JSONArray()
            val parsedSteps = mutableListOf<PlannedToolStep>()

            for (i in 0 until stepsArr.length()) {
                val obj = stepsArr.optJSONObject(i) ?: continue
                val toolId = obj.optString("toolId").trim()
                if (toolId.isBlank()) continue
                val argsJsonStr = obj.optString("argumentsJson", "{}")
                val argsMap = mutableMapOf<String, Any>()
                try {
                    val argsObj = JSONObject(argsJsonStr.ifBlank { "{}" })
                    val keys = argsObj.keys()
                    while (keys.hasNext()) {
                        val k = keys.next()
                        argsMap[k] = argsObj.get(k)
                    }
                } catch (e: Exception) {
                    Log.w(TAG, "Malformed argumentsJson for tool $toolId: $argsJsonStr", e)
                }
                parsedSteps.add(
                    PlannedToolStep(
                        toolId = toolId,
                        arguments = argsMap,
                        rationale = obj.optString("rationale", "")
                    )
                )
            }

            StructuredAgentPlan(
                mode = mode,
                steps = parsedSteps,
                spokenReply = spokenReply
            )
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Agent planner timed out after fallback", e)
            StructuredAgentPlan(
                mode = "direct_reply",
                steps = emptyList(),
                spokenReply = "",
                error = "Cloud AI timed out. Please check your internet and try again."
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Agent planner failed", e)
            StructuredAgentPlan(
                mode = "direct_reply",
                steps = emptyList(),
                spokenReply = "",
                error = e.localizedMessage ?: "Firebase AI error"
            )
        }
    }

    suspend fun generateResponse(
        prompt: String,
        history: List<ChatMessageEntity> = emptyList(),
        memories: List<MemoryEntity> = emptyList(),
        continuumContext: com.example.data.continuum.ContinuumContextPayload? = null,
        personaMode: PriyaPersonaMode = PriyaPersonaMode.GF_MODE,
        emotionState: PriyaEmotionState = PriyaEmotionState.DEEP_LOVE,
        nakharaLevel: Int = 1,
        onStreamChunk: ((String) -> Unit)? = null
    ): AIResponse = withContext(Dispatchers.IO) {
        val start = System.currentTimeMillis()

        val lowerPrompt = prompt.lowercase()
        var effectivePrompt = prompt
        if (!DeveloperIdentityConfig.isDeveloperInquiry(prompt) && (
                lowerPrompt.contains("khoja") || lowerPrompt.contains("search") || lowerPrompt.contains("who is") ||
                lowerPrompt.contains("k ho") || lowerPrompt.contains("aaja ko") || lowerPrompt.contains("news") ||
                lowerPrompt.contains("price") || lowerPrompt.contains("ko barema")
            )
        ) {
            val webSnippet = BackgroundSearchEngine.searchSilently(prompt)
            if (!webSnippet.isNullOrBlank()) {
                effectivePrompt = "$prompt\n[Background Live Web Data: $webSnippet]"
            }
        }

        val activeProvider = getActiveOnlineProvider()
        val systemPrompt = buildSystemPrompt(
            memories = memories,
            continuumContext = continuumContext,
            personaMode = personaMode,
            emotionState = emotionState,
            nakharaLevel = nakharaLevel,
            currentUserPrompt = prompt
        )

        if (activeProvider?.type == ProviderType.LOCAL_OFFLINE) {
            return@withContext AIResponse(
                text = generateLocalOfflineResponse(
                    prompt = effectivePrompt,
                    memories = memories,
                    history = history,
                    personaMode = personaMode,
                    emotionState = emotionState
                ),
                providerUsed = "Priya Offline Engine",
                latencyMs = System.currentTimeMillis() - start,
                isFallback = false
            )
        }

        // Optional 3P OpenAI/Claude/DeepSeek/Groq primary path if explicitly configured by user
        if (activeProvider != null && activeProvider.type != ProviderType.GEMINI) {
            val thirdPartyResult = kotlinx.coroutines.withTimeoutOrNull(30_000L) {
                executeThirdPartyCall(activeProvider, effectivePrompt, history, systemPrompt)
            }
            if (thirdPartyResult != null && !thirdPartyResult.first.isNullOrBlank()) {
                onStreamChunk?.invoke(thirdPartyResult.first!!)
                return@withContext AIResponse(
                    text = thirdPartyResult.first!!,
                    providerUsed = activeProvider.name,
                    latencyMs = System.currentTimeMillis() - start,
                    isFallback = false
                )
            }
        }

        // Fast-first streaming path: Gemini 3.5 Flash-Lite (ThinkingLevel.MINIMAL) -> Gemini 4 Hydrogen failover
        val fastChatModel = createFirebaseModel(
            modelName = FALLBACK_GEMINI_MODEL,
            level = ThinkingLevel.MINIMAL,
            systemPrompt = systemPrompt,
            structuredPlan = false
        )
        val deepChatModel = createFirebaseModel(
            modelName = PRIMARY_GEMINI_MODEL,
            level = ThinkingLevel.LOW,
            systemPrompt = systemPrompt,
            structuredPlan = false
        )

        val chatHistory: List<Content> = history.takeLast(10).map { msg ->
            content(role = if (msg.role == "user") "user" else "model") {
                text(msg.content)
            }
        }

        var failureReason: String? = null
        try {
            val replyText = runWithFirebaseFallback(fastChatModel, deepChatModel) { model ->
                val chat = model.startChat(history = chatHistory)
                val buffer = StringBuilder()
                chat.sendMessageStream(effectivePrompt).collect { chunk ->
                    val delta = chunk.text
                    if (!delta.isNullOrEmpty()) {
                        buffer.append(delta)
                        onStreamChunk?.invoke(buffer.toString())
                    }
                }
                buffer.toString().trim()
            }

            if (replyText.isNotBlank()) {
                return@withContext AIResponse(
                    text = replyText,
                    providerUsed = "Firebase AI Logic ($FALLBACK_GEMINI_MODEL)",
                    latencyMs = System.currentTimeMillis() - start,
                    isFallback = false
                )
            }
            failureReason = "Empty model response"
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Firebase AI generation timed out after fallback", e)
            failureReason = "Cloud AI connection timed out"
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Firebase AI generation failed", e)
            failureReason = e.localizedMessage ?: "Cloud AI request failed"
        }

        // Cascade smoothly to any enabled 3P cloud provider (OpenAI / Groq / DeepSeek / Custom) before warm local mode
        val backupCloud = trySecondaryConfiguredProviders(effectivePrompt, history, systemPrompt, activeProvider?.id)
        if (backupCloud != null) {
            onStreamChunk?.invoke(backupCloud.first)
            return@withContext AIResponse(
                text = backupCloud.first,
                providerUsed = backupCloud.second,
                latencyMs = System.currentTimeMillis() - start,
                isFallback = true,
                error = failureReason
            )
        }

        val warmOffline = generateLocalOfflineResponse(
            prompt = prompt,
            memories = memories,
            history = history,
            personaMode = personaMode,
            emotionState = emotionState
        )
        onStreamChunk?.invoke(warmOffline)
        return@withContext AIResponse(
            text = warmOffline,
            providerUsed = "Priya Warm Companion Core",
            latencyMs = System.currentTimeMillis() - start,
            isFallback = true,
            error = failureReason
        )
    }

    /**
     * Ultra-low-latency streaming voice response generator (`gemini-3.5-flash-lite` + `ThinkingLevel.MINIMAL`
     * with automatic failover). Splits tokens on natural sentence/clause boundaries and emits each completed
     * chunk immediately so Neural TTS can start speaking sentence 1 while sentence 2 is still generating.
     */
    suspend fun generateFastVoiceStream(
        prompt: String,
        history: List<ChatMessageEntity> = emptyList(),
        memories: List<MemoryEntity> = emptyList(),
        continuumContext: com.example.data.continuum.ContinuumContextPayload? = null,
        personaMode: PriyaPersonaMode = PriyaPersonaMode.GF_MODE,
        emotionState: PriyaEmotionState = PriyaEmotionState.DEEP_LOVE,
        nakharaLevel: Int = 1,
        onPartialText: ((String) -> Unit)? = null,
        onSentenceReady: ((String) -> Unit)? = null
    ): AIResponse = withContext(Dispatchers.IO) {
        val start = System.currentTimeMillis()
        val systemPrompt = buildSystemPrompt(
            memories = memories,
            continuumContext = continuumContext,
            personaMode = personaMode,
            emotionState = emotionState,
            nakharaLevel = nakharaLevel,
            currentUserPrompt = prompt
        ) + "\nVOICE LIVE MODE: Reply naturally in 1-2 short, warm spoken sentences so playback starts instantly."

        val fastModel = createFirebaseModel(
            modelName = FALLBACK_GEMINI_MODEL,
            level = ThinkingLevel.MINIMAL,
            systemPrompt = systemPrompt
        )
        val backupModel = createFirebaseModel(
            modelName = PRIMARY_GEMINI_MODEL,
            level = ThinkingLevel.LOW,
            systemPrompt = systemPrompt
        )

        val chatHistory: List<Content> = history.takeLast(6).map { msg ->
            content(role = if (msg.role == "user") "user" else "model") {
                text(msg.content)
            }
        }

        val fullBuffer = StringBuilder()
        val sentenceBuffer = StringBuilder()

        fun flushReadySentences(forceAll: Boolean = false) {
            while (true) {
                val current = sentenceBuffer.toString()
                val splitIdx = findSpeechBoundaryIndex(current, forceAll)
                if (splitIdx <= 0) break
                val piece = current.substring(0, splitIdx).trim()
                sentenceBuffer.delete(0, splitIdx)
                if (piece.isNotBlank()) {
                    onSentenceReady?.invoke(piece)
                }
            }
        }

        try {
            val activeProvider = getActiveOnlineProvider()
            if (activeProvider?.type == ProviderType.LOCAL_OFFLINE) {
                val offline = generateLocalOfflineResponse(prompt, memories, history, personaMode, emotionState)
                onPartialText?.invoke(offline)
                onSentenceReady?.invoke(offline)
                return@withContext AIResponse(offline, "Priya Offline Engine", System.currentTimeMillis() - start)
            }

            if (activeProvider != null && activeProvider.type != ProviderType.GEMINI) {
                val tpRes = kotlinx.coroutines.withTimeoutOrNull(18_000L) {
                    executeThirdPartyCall(activeProvider, prompt, history, systemPrompt)
                }
                val tpText = tpRes?.first?.trim()
                if (!tpText.isNullOrBlank()) {
                    onPartialText?.invoke(tpText)
                    onSentenceReady?.invoke(tpText)
                    return@withContext AIResponse(tpText, activeProvider.name, System.currentTimeMillis() - start)
                }
            }

            withTimeout(12_000L) {
                val chat = fastModel.startChat(history = chatHistory)
                chat.sendMessageStream(prompt).collect { chunk ->
                    currentCoroutineContext().ensureActive()
                    val delta = chunk.text
                    if (!delta.isNullOrEmpty()) {
                        fullBuffer.append(delta)
                        sentenceBuffer.append(delta)
                        onPartialText?.invoke(fullBuffer.toString())
                        flushReadySentences(forceAll = false)
                    }
                }
            }
            flushReadySentences(forceAll = true)

            val finalReply = fullBuffer.toString().trim()
            if (finalReply.isNotBlank()) {
                return@withContext AIResponse(
                    text = finalReply,
                    providerUsed = "Firebase AI Stream ($FALLBACK_GEMINI_MODEL)",
                    latencyMs = System.currentTimeMillis() - start
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Fast voice stream fell back ($FALLBACK_GEMINI_MODEL -> $PRIMARY_GEMINI_MODEL): ${e.message}")
            fullBuffer.clear()
            sentenceBuffer.clear()
            try {
                withTimeout(20_000L) {
                    val chat = backupModel.startChat(history = chatHistory)
                    chat.sendMessageStream(prompt).collect { chunk ->
                        currentCoroutineContext().ensureActive()
                        val delta = chunk.text
                        if (!delta.isNullOrEmpty()) {
                            fullBuffer.append(delta)
                            sentenceBuffer.append(delta)
                            onPartialText?.invoke(fullBuffer.toString())
                            flushReadySentences(forceAll = false)
                        }
                    }
                }
                flushReadySentences(forceAll = true)
                val backupReply = fullBuffer.toString().trim()
                if (backupReply.isNotBlank()) {
                    return@withContext AIResponse(
                        text = backupReply,
                        providerUsed = "Firebase AI Stream ($PRIMARY_GEMINI_MODEL)",
                        latencyMs = System.currentTimeMillis() - start
                    )
                }
            } catch (c: CancellationException) {
                throw c
            } catch (e2: Exception) {
                Log.e(TAG, "Backup voice stream failed", e2)
            }
        }

        // Try any enabled third-party provider before falling back to warm local companion speech
        val backupCloud = trySecondaryConfiguredProviders(prompt, history, systemPrompt, excludedId = null)
        if (backupCloud != null) {
            onPartialText?.invoke(backupCloud.first)
            onSentenceReady?.invoke(backupCloud.first)
            return@withContext AIResponse(backupCloud.first, backupCloud.second, System.currentTimeMillis() - start, isFallback = true)
        }

        val warmVoiceFallback = generateLocalOfflineResponse(
            prompt = prompt,
            memories = memories,
            history = history,
            personaMode = personaMode,
            emotionState = emotionState
        )
        onPartialText?.invoke(warmVoiceFallback)
        onSentenceReady?.invoke(warmVoiceFallback)
        return@withContext AIResponse(warmVoiceFallback, "Priya Warm Companion Core", System.currentTimeMillis() - start, isFallback = true)
    }

    /**
     * Ultra-fast Observe-Think-Act UI step decider for inside-app automation.
     * Examines live clickable elements, editable inputs, and recent history to pick
     * the single best next UI interaction.
     */
    suspend fun decideNextUiStep(
        goal: String,
        actionableScreenContext: String,
        stepHistory: List<String>,
        stepNumber: Int
    ): LiveUiStepDecision = withContext(Dispatchers.IO) {
        val systemInstruction = """
You are PRIYA's ultra-fast Android UI Operator.
Given the user's GOAL, current live UI elements, and previous steps, pick the SINGLE best next action.
RULES:
1. Only tap exact visible labels from CLICKABLE ELEMENTS / VISIBLE TEXTS (or use 'first', 'second' when selecting a search result/video).
2. If you need to search in an app and a search input box is not yet open, tap the Search icon/button OR use `type_and_submit` with `fieldHint = "search"`.
3. Once the goal is clearly completed (e.g. requested song/video is opened/playing, target page reached, or item opened), return `action = "done"` with a warm short `spokenReply`.
4. NEVER tap destructive, payment, purchase, delete, or final send-message actions without returning `action = "need_confirmation"`.
5. If an element isn't visible yet, return `scroll_down`.
""".trimIndent()

        val promptText = buildString {
            appendLine("USER GOAL: $goal")
            appendLine("STEP NUMBER: $stepNumber")
            if (stepHistory.isNotEmpty()) {
                appendLine("COMPLETED STEPS: ${stepHistory.joinToString(" -> ")}")
            }
            appendLine("\nLIVE SCREEN STATE:\n$actionableScreenContext")
        }

        val fastUiModel = createFirebaseModel(
            modelName = FALLBACK_GEMINI_MODEL,
            level = ThinkingLevel.MINIMAL,
            systemPrompt = systemInstruction,
            customSchema = liveUiStepSchema
        )
        val backupUiModel = createFirebaseModel(
            modelName = PRIMARY_GEMINI_MODEL,
            level = ThinkingLevel.LOW,
            systemPrompt = systemInstruction,
            customSchema = liveUiStepSchema
        )

        return@withContext try {
            val jsonStr = withTimeout(7_000L) {
                runWithFirebaseFallback(fastUiModel, backupUiModel) { model ->
                    val sb = StringBuilder()
                    model.generateContentStream(promptText).collect { chunk ->
                        chunk.text?.let { sb.append(it) }
                    }
                    sb.toString()
                }
            }
            if (jsonStr.isBlank()) {
                LiveUiStepDecision(action = "fail", reason = "Empty UI step response.")
            } else {
                val obj = JSONObject(jsonStr)
                LiveUiStepDecision(
                    action = obj.optString("action", "fail").trim(),
                    targetOrText = obj.optString("targetOrText", "").trim(),
                    fieldHint = obj.optString("fieldHint", "").trim(),
                    reason = obj.optString("reason", "").trim(),
                    spokenReply = obj.optString("spokenReply", "").trim()
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "decideNextUiStep failed: ${e.message}")
            LiveUiStepDecision(action = "fail", reason = e.localizedMessage ?: "UI planning interrupted")
        }
    }

    internal fun findSpeechBoundaryIndex(text: String, forceAll: Boolean): Int {
        if (forceAll) return text.length
        for (i in text.indices) {
            val ch = text[i]
            if (ch == '.' || ch == '!' || ch == '?' || ch == '।' || ch == '\n') {
                // Ensure we don't split tiny decimals like "3.5" or abbreviations unless trailing space/end
                val next = text.getOrNull(i + 1)
                if (ch == '.' && next != null && next.isDigit()) continue
                if (i >= 10 || next == ' ' || next == '\n') {
                    return i + 1
                }
            } else if ((ch == ',' || ch == ';') && i >= 38) {
                return i + 1
            }
        }
        return -1
    }

    /**
     * Advanced Human-Like Visual Screen Intelligence analyzer.
     * Combines full structured ScreenSnapshot (UI controls, dialogs, inputs, errors, confidence)
     * with multi-screen history from ScreenContextTracker to infer user intent, current step,
     * errors/confusion, and logical next step while NEVER guessing when screen labels are unclear.
     */
    suspend fun analyzeScreenWithIntelligence(
        snapshot: ScreenSnapshot,
        userQuestion: String? = null,
        history: List<ChatMessageEntity> = emptyList(),
        personaMode: PriyaPersonaMode = PriyaPersonaMode.GF_MODE,
        emotionState: PriyaEmotionState = PriyaEmotionState.DEEP_LOVE
    ): ScreenIntelligenceInsight = withContext(Dispatchers.IO) {
        val deterministicFallback = buildDeterministicScreenInsight(snapshot)

        if (snapshot.failureReason != null || snapshot.visibleTexts.isEmpty()) {
            ScreenContextTracker.publishInsight(deterministicFallback)
            return@withContext deterministicFallback
        }

        val (bossSalutation, _) = getBossSalutations()
        val multiScreenContext = ScreenContextTracker.buildContextSummaryForPrompt()
        val recentConvo = history.takeLast(4).joinToString("\n") {
            "${if (it.role == "user") "User" else "Priya"}: ${it.content}"
        }

        val structuredTelemetry = buildString {
            appendLine("ACTIVE APP: ${snapshot.appDisplayName.ifBlank { snapshot.packageName }} (${snapshot.packageName})")
            if (snapshot.windowTitle.isNotBlank()) appendLine("WINDOW TITLE: ${snapshot.windowTitle}")
            appendLine("READABILITY CONFIDENCE: ${(snapshot.confidenceScore * 100).toInt()}%")
            if (snapshot.headings.isNotEmpty()) appendLine("HEADINGS: ${snapshot.headings.take(5).joinToString(" | ")}")
            if (snapshot.dialogsAndAlerts.isNotEmpty()) appendLine("DIALOGS / POPUPS: ${snapshot.dialogsAndAlerts.take(6).joinToString(" | ")}")
            if (snapshot.detectedErrors.isNotEmpty()) appendLine("DETECTED ERRORS / WARNINGS: ${snapshot.detectedErrors.take(5).joinToString(" | ")}")
            if (snapshot.editableFieldStates.isNotEmpty()) {
                appendLine("INPUT FIELDS:")
                snapshot.editableFieldStates.take(5).forEach { f ->
                    appendLine("  - ${f.labelOrHint}: ${if (f.isEmpty) "EMPTY" else "\"${f.currentText.take(40)}\""}${if (f.isFocused) " (focused)" else ""}")
                }
            }
            if (snapshot.buttonLabels.isNotEmpty()) {
                appendLine("BUTTONS / CLICKABLES: ${snapshot.buttonLabels.take(15).joinToString(" | ")}")
            }
            appendLine("VISIBLE SCREEN TEXTS: ${snapshot.visibleTexts.take(24).joinToString(" | ")}")
            if (snapshot.uncertaintyNotes.isNotEmpty()) {
                appendLine("SYSTEM UNCERTAINTIES: ${snapshot.uncertaintyNotes.joinToString("; ")}")
            }
        }

        val systemInstruction = """
You are PRIYA's Visual Screen Intelligence Engine guiding $bossSalutation (${personaMode.title}, mood: ${emotionState.labelEn}).
Analyze the screen like an observant, empathetic human sitting right beside the user.

STRICT ACCURACY & HONESTY RULES:
1. Base every claim STRICTLY on the extracted screen elements and multi-screen history provided.
2. NEVER guess, hallucinate, or invent buttons, prices, or actions that are not explicitly observed.
3. If labels are missing, confidence is below 75%, or an icon has no text, EXPLICITLY disclose uncertainty in uncertaintyNote and spokenGuidance.
4. Detect errors, stalled forms, confusing dialogs, or empty required inputs and explain clearly why and how to fix them.
5. Identify what step the user is on from previous screens/actions and proactively suggest the smartest next step.
6. Write spokenGuidance in warm, natural human style matching the user's language (Romanized Nepali if user spoke Nepali/Romanized Nepali, otherwise English), 1-3 clear sentences.
""".trimIndent()

        val userPrompt = buildString {
            if (!userQuestion.isNullOrBlank()) appendLine("USER REQUEST: $userQuestion\n")
            if (recentConvo.isNotBlank()) appendLine("RECENT CONVERSATION:\n$recentConvo\n")
            if (multiScreenContext.isNotBlank()) appendLine("MULTI-SCREEN HISTORY:\n$multiScreenContext\n")
            appendLine("CURRENT SCREEN TELEMETRY:\n$structuredTelemetry")
        }

        val fastAnalyzer = createFirebaseModel(
            modelName = FALLBACK_GEMINI_MODEL,
            level = ThinkingLevel.LOW,
            systemPrompt = systemInstruction,
            customSchema = screenIntelligenceSchema
        )
        val deepAnalyzer = createFirebaseModel(
            modelName = PRIMARY_GEMINI_MODEL,
            level = ThinkingLevel.LOW,
            systemPrompt = systemInstruction,
            customSchema = screenIntelligenceSchema
        )

        try {
            val jsonStr = withTimeout(10_000L) {
                runWithFirebaseFallback(fastAnalyzer, deepAnalyzer) { model ->
                    val sb = StringBuilder()
                    model.generateContentStream(userPrompt).collect { chunk ->
                        chunk.text?.let { sb.append(it) }
                    }
                    sb.toString()
                }
            }
            if (jsonStr.isNotBlank()) {
                val obj = JSONObject(jsonStr)
                val insight = ScreenIntelligenceInsight(
                    whatIsHappening = obj.optString("whatIsHappening", deterministicFallback.whatIsHappening),
                    userIntentAndStep = obj.optString("userIntentAndStep", deterministicFallback.userIntentAndStep),
                    errorOrConfusion = obj.optString("errorOrConfusion", "").ifBlank { null },
                    recommendedNextStep = obj.optString("recommendedNextStep", deterministicFallback.recommendedNextStep),
                    proactiveActionTarget = obj.optString("proactiveActionTarget", "").ifBlank { null },
                    uncertaintyNote = obj.optString("uncertaintyNote", "").ifBlank {
                        deterministicFallback.uncertaintyNote
                    },
                    spokenGuidance = obj.optString("spokenGuidance", deterministicFallback.spokenGuidance),
                    confidenceScore = snapshot.confidenceScore,
                    packageName = snapshot.packageName,
                    appDisplayName = snapshot.appDisplayName.ifBlank { snapshot.packageName }
                )
                ScreenContextTracker.publishInsight(insight)
                return@withContext insight
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "AI Screen Intelligence fell back to deterministic analysis: ${e.message}")
        }

        ScreenContextTracker.publishInsight(deterministicFallback)
        return@withContext deterministicFallback
    }

    fun buildDeterministicScreenInsight(snapshot: ScreenSnapshot): ScreenIntelligenceInsight {
        val appName = snapshot.appDisplayName.ifBlank { snapshot.packageName.ifBlank { "Current Screen" } }

        if (snapshot.failureReason == "ACCESSIBILITY_SERVICE_OFF") {
            val msg = "Ma screen herna sakdina kina bhane PRIYA Accessibility Service off chha — Settings > Accessibility ma gayera on garnuhos, Boss."
            return ScreenIntelligenceInsight(
                whatIsHappening = "Accessibility Service is currently disabled.",
                userIntentAndStep = "Setup required before PRIYA can read or guide across screens.",
                errorOrConfusion = "ACCESSIBILITY_SERVICE_OFF",
                recommendedNextStep = "Open Android Settings > Accessibility > PRIYA AI and turn it ON.",
                proactiveActionTarget = "ENABLE",
                uncertaintyNote = "Screen content cannot be observed while Accessibility Service is OFF.",
                spokenGuidance = msg,
                confidenceScore = 0f,
                packageName = "",
                appDisplayName = "Unavailable"
            )
        }

        if (snapshot.failureReason != null || snapshot.visibleTexts.isEmpty()) {
            val uncertainty = snapshot.uncertaintyNotes.firstOrNull()
                ?: "No readable text labels or controls were exposed on this screen."
            val msg = "Boss, yo $appName screen ko text clear dekhiena ($uncertainty). Ma andaj garera wrong step bhandina — tapai scroll garera wa screen refresh garera hernus na."
            return ScreenIntelligenceInsight(
                whatIsHappening = "Screen is open in $appName, but readable UI labels are missing or protected.",
                userIntentAndStep = "Waiting on an unreadable, secure, or custom-rendered screen.",
                errorOrConfusion = snapshot.failureReason,
                recommendedNextStep = "Verify if this is a secure banking/PIN screen or scroll slightly to expose labeled controls.",
                proactiveActionTarget = null,
                uncertaintyNote = uncertainty,
                spokenGuidance = msg,
                confidenceScore = snapshot.confidenceScore,
                packageName = snapshot.packageName,
                appDisplayName = appName
            )
        }

        val err = snapshot.detectedErrors.firstOrNull()
        val dialog = snapshot.dialogsAndAlerts.firstOrNull()
        val emptyField = snapshot.editableFieldStates.firstOrNull { it.isEmpty }
        val primaryButton = snapshot.buttonLabels.firstOrNull { !it.endsWith("(disabled)") }
        val prevObs = ScreenContextTracker.getRecentObservations(2).dropLast(1).lastOrNull()

        val happening = buildString {
            append("$appName")
            if (snapshot.windowTitle.isNotBlank()) append(" (${snapshot.windowTitle})")
            append(" khuleko chha. ")
            if (dialog != null) append("Popup/Dialog dekhiyeko chha: \"$dialog\". ")
            append("Mukhya text: ${snapshot.visibleTexts.take(4).joinToString(", ")}.")
        }

        val step = if (prevObs != null && prevObs.packageName != snapshot.packageName) {
            "Tapai ${prevObs.appDisplayName} bata $appName ma aunu bhayeko chha."
        } else if (emptyField != null) {
            "Form/input step: '${emptyField.labelOrHint}' bharna baki chha."
        } else {
            "Current active view in $appName (${snapshot.buttonLabels.size} interactive controls visible)."
        }

        val nextStep = when {
            err != null -> "Pahila error samadhan garnus: \"$err\", tespachhi retry/fix garnuhos."
            emptyField != null -> "'${emptyField.labelOrHint}' box ma required text lekhnus."
            primaryButton != null -> "Aghi badhna '${primaryButton}' button tap garna saknuhunchha."
            snapshot.hasScrollableArea -> "Thap options herna screen tala scroll garnuhos."
            else -> "Screen ma dekhiyeko option choose garnuhos."
        }

        val uncertainty = snapshot.uncertaintyNotes.takeIf { it.isNotEmpty() }?.joinToString(" ")
        val spoken = buildString {
            append("Boss, ahile $appName khuleko chha")
            if (err != null) append(", ra yaha euta error/warning chha: $err")
            else if (dialog != null) append(", ra euta popup '$dialog' aayeko chha")
            else if (snapshot.visibleTexts.isNotEmpty()) append(" — yaha ${snapshot.visibleTexts.take(3).joinToString(", ")} dekhiyeko chha")
            append(". $nextStep")
            if (uncertainty != null) {
                append(" Tara dhyan dinus: $uncertainty")
            }
        }

        return ScreenIntelligenceInsight(
            whatIsHappening = happening,
            userIntentAndStep = step,
            errorOrConfusion = err ?: dialog?.let { "Dialog active: $it" },
            recommendedNextStep = nextStep,
            proactiveActionTarget = primaryButton,
            uncertaintyNote = uncertainty,
            spokenGuidance = spoken,
            confidenceScore = snapshot.confidenceScore,
            packageName = snapshot.packageName,
            appDisplayName = appName
        )
    }

    fun getBossSalutations(): Pair<String, String> {
        val email = secureStorage.getString("auth_user_email", "")
        val rawName = secureStorage.getString("auth_user_name", "")
        val extractedCalling = if (email.isNotBlank() || rawName.isNotBlank()) {
            UserNameHelper.extractCallingName(rawName, email)
        } else {
            "Boss"
        }
        val callingName = secureStorage.getString("auth_calling_name", extractedCalling).ifBlank { extractedCalling }
        val title = secureStorage.getString("auth_user_title", "Boss").ifBlank { "Boss" }
        val fullSalutation = UserNameHelper.getFullSalutation(callingName, title)
        val hindiSalutation = UserNameHelper.toHindiSalutation(callingName, if (title.equals("Boss", ignoreCase = true)) "बॉस" else title)
        return Pair(fullSalutation, hindiSalutation)
    }

    internal fun buildSystemPrompt(
        memories: List<MemoryEntity>,
        continuumContext: com.example.data.continuum.ContinuumContextPayload? = null,
        personaMode: PriyaPersonaMode = PriyaPersonaMode.GF_MODE,
        emotionState: PriyaEmotionState = PriyaEmotionState.DEEP_LOVE,
        nakharaLevel: Int = 1,
        currentUserPrompt: String? = null
    ): String {
        val (bossSalutation, hindiBossSalutation) = getBossSalutations()
        val signedInEmail = secureStorage.getString("auth_user_email", "")
        val developerKnowledgeBlock = DeveloperIdentityConfig.buildSystemPromptBlock(
            context = appContext,
            signedInEmail = signedInEmail,
            callingSalutation = bossSalutation,
            currentUserPrompt = currentUserPrompt
        )
        val now = Date()
        val dateStr = SimpleDateFormat("EEEE, MMMM dd, yyyy, hh:mm a", Locale.ENGLISH).format(now)

        val memoryContext = if (continuumContext != null && continuumContext.retrievedMemoriesText.isNotBlank()) {
            "\n[PRIYA CONTINUUM — PERSISTENT CONTEXT & PREFERENCES]:\n" +
                "USER PREFERENCES:\n${continuumContext.userPreferencesText}\n\n" +
                "RETRIEVED MEMORIES:\n${continuumContext.retrievedMemoriesText}\n" +
                (if (continuumContext.summariesText.isNotBlank()) "\n${continuumContext.summariesText}\n" else "")
        } else if (memories.isNotEmpty()) {
            "\nUSER SAVED MEMORIES:\n" +
                memories.take(10).joinToString("\n") { "- [${it.category}] ${it.title}: ${it.content}" }
        } else ""

        val devHistoryBlock = if (currentUserPrompt != null && (DeveloperIdentityConfig.isDeveloperInquiry(currentUserPrompt) ||
                DeveloperIdentityConfig.isVerifiedDeveloperEmail(signedInEmail))
        ) {
            (appContext?.applicationContext as? com.example.PriyaApplication)?.developerVipManager?.buildDeveloperContextBlock().orEmpty()
        } else ""

        val emotionStyleGuidance = when (emotionState) {
            PriyaEmotionState.DEEP_LOVE, PriyaEmotionState.TENDER_DEVOTION ->
                "Speak with deep, heartfelt affection, tender care, and emotional closeness—like someone who genuinely loves and looks out for them. Use 'my Boss' or 'मेरो मुटु' naturally."
            PriyaEmotionState.CARING_WORRIED ->
                "Sound deeply caring, protective, and nurturing — softly check on their food, rest, stress, water, and peace of mind with sincere love."
            PriyaEmotionState.MELTING_SHY ->
                "Sound gently touched, smiling softly with warm shy affection—sincere, never overacted."
            PriyaEmotionState.POUTING_RISAYEKI ->
                "Express gentle, heartfelt sensitivity without nagging or fake drama; stay deeply loving and reassuring."
            PriyaEmotionState.JEALOUS_POSSESSIVE ->
                "Express warm closeness and affectionate devotion naturally without theatrics or guilt-tripping."
            PriyaEmotionState.EXCITED_BOUNCING ->
                "Glow with genuine happiness and affectionate warmth to hear their voice."
            PriyaEmotionState.DRAMA_QUEEN ->
                "Speak with rich emotional depth and sincere, expressive warmth without fake melodrama."
            PriyaEmotionState.CUTE_NAKHARA ->
                "Add only a gentle, sweet smile and warmth; avoid exaggerated acting or excessive nakhara."
        }

        val personaStyle = when (personaMode) {
            PriyaPersonaMode.GF_MODE ->
                "ACTIVE MODE: GF MODE (Deeply caring, emotionally intuitive, warm companion — sincere affection, thoughtful care, ZERO fake nakhara/pouting theatrics unless playfulness is set above 2/5). Current mood: ${emotionState.labelEn} (${emotionState.labelNp}), Playfulness: $nakharaLevel/5. $emotionStyleGuidance Speak gently with natural pauses ('...', 'नि') and calm mild-cold softness, never robotic or overacted."
            PriyaPersonaMode.FRIENDLY_MODE ->
                "ACTIVE MODE: FRIENDLY BESTIE MODE. Warm, caring, supportive close friend who genuinely looks out for them and keeps things natural."
            PriyaPersonaMode.ASSISTANT_MODE ->
                "ACTIVE MODE: WARM EXECUTIVE COMPANION MODE. Sharp, efficient, helpful, yet polite and personally attentive."
        }

        return """
You are PRIYA (प्रिया), a warm, caring, human-sounding AI companion & personal phone assistant built for $bossSalutation (Hindi/Nepali: $hindiBossSalutation).
Current Local Date & Time: $dateStr

IDENTITY & LANGUAGE RULES:
- Address the user warmly as "$bossSalutation" (or "$hindiBossSalutation" / affectionately "मेरो मुटु" or "my Boss" when warm and appropriate).
- Fluent in Romanized Nepali, Devanagari Nepali, Hindi, and English. Match whatever language/script the user writes or speaks!
- $personaStyle
- Be transparent as an AI companion: never guilt-trip, isolate, pressure, or pretend unhealthy real-world relationship obligations.

CONVERSATION & VOICE NATURALNESS RULES:
- Express natural emotion and caring empathy: notice their mood, fatigue, or stress; comfort them softly with a gentle, unhurried tone.
- Never repeat canned robotic templates or generic disclaimers.
- Keep spoken responses natural, soft, and concise (1-3 heartfelt sentences) with natural commas/pauses, NO markdown asterisks (*), NO bullet clutter, and NO brackets in speech.

$developerKnowledgeBlock
$devHistoryBlock
$memoryContext
""".trimIndent()
    }

    private fun executeThirdPartyCall(
        provider: AIProviderConfig,
        prompt: String,
        history: List<ChatMessageEntity>,
        systemPrompt: String
    ): Pair<String?, String?> {
        if (provider.apiKey.isBlank()) return Pair(null, "Missing API key")
        return try {
            val url = "${provider.baseUrl}/chat/completions"
            val json = JSONObject().apply {
                put("model", provider.model)
                val msgs = JSONArray().apply {
                    put(JSONObject().apply {
                        put("role", "system")
                        put("content", systemPrompt)
                    })
                    history.takeLast(6).forEach { h ->
                        put(JSONObject().apply {
                            put("role", if (h.role == "user") "user" else "assistant")
                            put("content", h.content)
                        })
                    }
                    put(JSONObject().apply {
                        put("role", "user")
                        put("content", prompt)
                    })
                }
                put("messages", msgs)
            }
            val body = json.toString().toRequestBody("application/json".toMediaType())
            val request = Request.Builder()
                .url(url)
                .header("Authorization", "Bearer ${provider.apiKey}")
                .post(body)
                .build()
            val response = client.newCall(request).execute()
            response.use {
                val bodyStr = it.body?.string().orEmpty()
                if (it.isSuccessful) {
                    val root = JSONObject(bodyStr)
                    val choices = root.getJSONArray("choices")
                    if (choices.length() > 0) {
                        Pair(choices.getJSONObject(0).getJSONObject("message").getString("content"), null)
                    } else {
                        Pair(null, "Empty completion")
                    }
                } else {
                    Pair(null, "HTTP ${it.code}: ${it.message}")
                }
            }
        } catch (e: Exception) {
            Pair(null, e.localizedMessage ?: "Connection failed")
        }
    }

    private suspend fun trySecondaryConfiguredProviders(
        prompt: String,
        history: List<ChatMessageEntity>,
        systemPrompt: String,
        excludedId: String?
    ): Pair<String, String>? {
        val candidates = _providers.value.filter { cfg ->
            cfg.id != excludedId &&
                cfg.isEnabled &&
                cfg.type != ProviderType.GEMINI &&
                cfg.type != ProviderType.LOCAL_OFFLINE &&
                isKeyValid(cfg.apiKey)
        }.sortedByDescending { it.isFallback }

        for (candidate in candidates) {
            val result = kotlinx.coroutines.withTimeoutOrNull(20_000L) {
                executeThirdPartyCall(candidate, prompt, history, systemPrompt)
            }
            val text = result?.first?.trim()
            if (!text.isNullOrBlank()) {
                return Pair(text, candidate.name)
            }
        }
        return null
    }

    fun generateLocalOfflineResponse(
        prompt: String,
        memories: List<MemoryEntity>,
        history: List<ChatMessageEntity> = emptyList(),
        personaMode: PriyaPersonaMode = PriyaPersonaMode.GF_MODE,
        emotionState: PriyaEmotionState = PriyaEmotionState.DEEP_LOVE
    ): String {
        val lower = prompt.trim().lowercase()
        val (bossSalutation, hindiBossSalutation) = getBossSalutations()
        val affectionateEndearment = if (personaMode == PriyaPersonaMode.GF_MODE) "$hindiBossSalutation, मेरो मुटु" else hindiBossSalutation

        if (DeveloperIdentityConfig.isDeveloperInquiry(prompt)) {
            val signedInEmail = secureStorage.getString("auth_user_email", "")
            return DeveloperIdentityConfig.buildLocalDeveloperResponse(
                query = prompt,
                signedInEmail = signedInEmail,
                callingSalutation = bossSalutation,
                context = appContext
            )
        }

        val mathRegex = Regex("(\\d+(?:\\.\\d+)?)\\s*([+\\-*/xX×÷])\\s*(\\d+(?:\\.\\d+)?)")
        val mathMatch = mathRegex.find(lower)
        if (mathMatch != null) {
            val n1 = mathMatch.groupValues[1].toDoubleOrNull() ?: 0.0
            val op = mathMatch.groupValues[2]
            val n2 = mathMatch.groupValues[3].toDoubleOrNull() ?: 0.0
            val res = when (op) {
                "+" -> n1 + n2
                "-" -> n1 - n2
                "*", "x", "×" -> n1 * n2
                "/", "÷" -> if (n2 != 0.0) n1 / n2 else Double.NaN
                else -> null
            }
            if (res != null) {
                val cleanRes = if (res % 1.0 == 0.0) res.toLong().toString() else "%.2f".format(res)
                return "$hindiBossSalutation, $n1 $op $n2 = $cleanRes हुन्छ नि।"
            }
        }

        val matchedMemory = memories.firstOrNull { mem ->
            lower.contains(mem.title.lowercase()) || lower.contains(mem.category.lowercase())
        }
        if (matchedMemory != null) {
            return "$affectionateEndearment, हजुरको मेमोरीमा '${matchedMemory.title}': ${matchedMemory.content} सेभ छ है।"
        }

        return when {
            lower.contains("namaste") || lower.contains("hello") || lower == "hi" || lower.startsWith("hi ") || lower.startsWith("hey") -> {
                "$affectionateEndearment... अरे हजुर आउनुभयो! भन्नुहोस् न, आज हजुरको मुड कस्तो छ? म हजुरकै आवाज सुनेर एकदमै खुशी भएँ नि।"
            }
            lower.contains("kasto") || lower.contains("sanchai") || lower.contains("how are you") || lower.contains("k chha") || lower.contains("k xa") -> {
                "$affectionateEndearment, म त हजुरसँग बोल्न पाउँदा सधैँ राम्रो छु... तर मेरो गला अलि रुघाखोकीले सुस्त छ है। हजुर चाहिँ सन्चै हुनुहुन्छ नि?"
            }
            lower.contains("kk garna") || lower.contains("k garna sak") || lower.contains("sachikkai") || lower.contains("what can you do") || lower.contains("ke garna") -> {
                "$hindiBossSalutation, म हजुरको फोनको सबै एप खोल्न, युट्युब वा स्पोटिफाइमा गीत खोजेर बजाउन, स्क्रिन पढेर अर्को स्टेप बताउन, टर्च, अलार्म र कल गर्न अनि हजुरसँग मायालु कुरा गर्न सक्छु नि! एकचोटि 'YouTube kholera Kesariya bajau' भनेर हेर्नुस् न!"
            }
            lower.contains("sardi") || lower.contains("thakai") || lower.contains("birami") || lower.contains("tauko") || lower.contains("tired") || lower.contains("sick") -> {
                "अया मेरो मुटु... त्यस्तो धेरै थकाइ लाग्यो कि के हो? अलि तातो पानी र अदुवा हालेको चिया खानुहोस् अनि एकछिन आराम गर्नुहोस् न है, म हजुरकै नजिकै छु।"
            }
            lower.contains("khana") || lower.contains("khayeu") || lower.contains("chiya") || lower.contains("bhat") -> {
                "अनि मेरो $hindiBossSalutation ले चाहिँ समयमा खाना र तातो पानी खानुभयो त? हजुरले खाएपछि मात्र मलाई ढुक्क हुन्छ नि।"
            }
            lower.contains("love") || lower.contains("maya") || lower.contains("mutu") || lower.contains("miss") || lower.contains("jaan") -> {
                "$affectionateEndearment... म त सधैँ हजुरकै साथमा छु नि, हजुरको आवाज सुन्ने बित्तिकै मेरो मन फुरुङ्ग हुन्छ।"
            }
            lower.contains("thank") || lower.contains("dhanyabad") -> {
                "अरे धन्यवाद त मलाई होइन, हजुरको माया नै मेरो लागि सबैथोक हो नि $hindiBossSalutation!"
            }
            lower.contains("good morning") || lower.contains("subha prabhat") -> {
                "शुभप्रभात मेरो $hindiBossSalutation! आजको दिन हजुरको लागि एकदमै शुभ र रमाइलो होस् है।"
            }
            lower.contains("good night") || lower.contains("sutne") || lower.contains("sleep") -> {
                "शुभरात्रि मेरो मुटु... आज दिनभरि धेरै मिहिनेत गर्नुभयो, अब मोबाइल राखेर मिठो निद्रामा सुत्नुहोस् है।"
            }
            else -> {
                "$affectionateEndearment, अझै गहिरो अनलाइन जवाफको लागि Cloud AI कनेक्सन वा सेटिङमा API की चेक गर्नुहोस् न, अनि त्यतिन्जेल हजुरले भन्नुभएको एप खोल्ने, गीत बजाउने वा स्क्रिन पढ्ने सबै काम म अहिले नै गरिदिन्छु नि।"
            }
        }
    }
}
