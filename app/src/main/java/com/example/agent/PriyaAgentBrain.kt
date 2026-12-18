package com.example.agent

import android.content.Context
import android.util.Log
import com.example.accessibility.PriyaAccessibilityService
import com.example.ai.AIProviderManager
import com.example.data.local.ChatMessageEntity
import com.example.data.local.MemoryEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext

/**
 * PRIYA AI Unified Agent Brain.
 * Combines instant zero-latency offline rule matching for unambiguous quick commands
 * with Gemini 4 Hydrogen Structured Multi-Step Tool Planning for natural language & chained tasks.
 */
class PriyaAgentBrain(
    private val context: Context,
    val actionExecutor: ActionExecutor,
    private val aiProviderManager: AIProviderManager
) {
    private val tag = "PriyaAgentBrain"

    private val _isProcessing = MutableStateFlow(false)
    val isProcessing: StateFlow<Boolean> = _isProcessing.asStateFlow()

    private val _lastTaskSummary = MutableStateFlow<String?>(null)
    val lastTaskSummary: StateFlow<String?> = _lastTaskSummary.asStateFlow()

    init {
        actionExecutor.uiStepDecider = { goal, screenContext, history, stepNumber ->
            aiProviderManager.decideNextUiStep(goal, screenContext, history, stepNumber)
        }
    }

    private fun stripWakePrefix(raw: String): String {
        val cleaned = raw.trim()
            .replace(Regex("^(?i)(hey\\s+|oi\\s+|ok\\s+|suna\\s+|hello\\s+|hi\\s+)?(priya|प्रिया)[,!:\\s]*"), "")
            .trim()
        return cleaned.ifBlank { raw.trim() }
    }

    private fun extractCleanSearchQuery(rawSegment: String): String {
        return rawSegment
            .replace(Regex("(?i)\\b(yo|yei|tyo|song|geet|gana|gaana|video|search\\s+garera|search\\s+gara|search\\s+gari|khojera|khoja|garera|gara|garideu|gardeu|play\\s+gara|play\\s+garideu|bajau|bajaideu|baja|chalau|chalaideu|chala|dekhau|dekha|please|ani|then|and|open\\s+gara|khola|kholera)\\b"), " ")
            .replace(Regex("[.,!?]+"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    /**
     * Fast deterministic planner for explicit quick & in-app commands (zero network latency).
     */
    fun planTask(userInput: String): List<ToolInvocation> {
        val stripped = stripWakePrefix(userInput)
        val lower = stripped.lowercase().replace(Regex("[.,!?।]+$"), "").trim()

        // 1. Screen reading & visual intelligence inspection (instant zero-planner dispatch)
        if (lower.contains("read screen") || lower.contains("read my screen") ||
            lower.contains("read the screen") || lower.contains("screen read") ||
            lower.contains("स्क्रीन पढ") || lower.contains("स्क्रिन पढ") ||
            lower.contains("स्क्रीनमा के छ") || lower.contains("स्क्रिनमा के छ") ||
            lower.contains("screen ma k cha") || lower.contains("screen ma k xa") ||
            lower.contains("screen k chha") || lower.contains("screen k xa") ||
            lower.contains("screen padh") || lower.contains("screen dekha") ||
            lower.contains("screen analyze") || lower.contains("inspect screen") ||
            lower.contains("what is on my screen") || lower.contains("what's on my screen") ||
            lower.contains("what is on screen") || lower.contains("screen scan") ||
            lower.contains("स्क्रीन स्क्यान") || lower.contains("what should i do next") ||
            lower.contains("aba k garne") || lower.contains("yesma k garne")
        ) {
            return listOf(ToolInvocation(ToolName.READ_SCREEN, emptyMap(), rationale = "Read and analyze visible screen with contextual visual intelligence."))
        }

        if (lower.contains("summarize screen") || lower.contains("screen summary") || lower.contains("स्क्रीनको सारांश")) {
            return listOf(ToolInvocation(ToolName.SUMMARIZE_SCREEN, emptyMap(), rationale = "Summarize visible screen."))
        }

        // 2. Chained or direct Inside-App Search + Action/Play (e.g. "youtube open gara ani kesariya search garera play gara" or "spotify ma Arijit Singh bajau")
        val openAndQueryRegex = Regex(
            "(?i)^([a-z0-9 ._+-]+?)\\s+(?:open\\s+garera|open\\s+gara|kholera|khola|kholdeu|chalayera|ma|on|in)\\s+(?:ani\\s+|and\\s+|then\\s+)?(.+?)\\s+(?:search\\s+garera|search\\s+gara|search|khojera|khoja|khoj|play\\s+garideu|play\\s+gara|play|bajau|bajaideu|baja|chalaideu|chala|dekhau|dekha)(?:\\s+(?:gara|garideu|gar|na))?.*$"
        )
        val openAndQueryMatch = openAndQueryRegex.find(stripped)
        if (openAndQueryMatch != null) {
            val rawApp = openAndQueryMatch.groupValues[1].trim()
            val middleQuery = openAndQueryMatch.groupValues[2].trim()
            val cleanedQuery = extractCleanSearchQuery(middleQuery)
            val wantsPlayOrSelect = lower.contains("play") || lower.contains("bajau") ||
                lower.contains("baja") || lower.contains("chala") || lower.contains("gana") ||
                lower.contains("song") || lower.contains("video") || lower.contains("select") ||
                lower.contains("dekhau") || lower.contains("open")
            if (rawApp.isNotBlank() && cleanedQuery.isNotBlank() && !rawApp.contains("screen", ignoreCase = true)) {
                return listOf(
                    ToolInvocation(
                        ToolName.IN_APP_SEARCH_AND_ACTION,
                        mapOf(
                            "appName" to rawApp.lowercase(),
                            "query" to cleanedQuery,
                            "autoSelect" to wantsPlayOrSelect
                        ),
                        rationale = "Open '$rawApp', search '$cleanedQuery', and ${if (wantsPlayOrSelect) "select/play result" else "show results"}."
                    )
                )
            }
        }

        // Pattern: "search <query> on <app>" or "<app> ma <query> search gara"
        val searchOnAppRegex = Regex("(?i)^(?:search|khoja)\\s+(.+?)\\s+(?:on|in|ma)\\s+([a-z0-9 ._+-]+?)(?:\\s+(?:gara|garideu|and play|play))?$")
        val searchOnMatch = searchOnAppRegex.find(stripped)
        if (searchOnMatch != null) {
            val q = extractCleanSearchQuery(searchOnMatch.groupValues[1])
            val app = searchOnMatch.groupValues[2].trim().lowercase()
            if (q.isNotBlank() && app.isNotBlank()) {
                return listOf(
                    ToolInvocation(
                        ToolName.IN_APP_SEARCH_AND_ACTION,
                        mapOf("appName" to app, "query" to q, "autoSelect" to true),
                        rationale = "Search '$q' inside '$app'."
                    )
                )
            }
        }

        // Pattern: "<song/item> search garera play gara" (in current app or YouTube for media)
        val searchAndPlayRegex = Regex("(?i)^(.+?)\\s+(?:search\\s+garera|khojera)\\s+(?:yo\\s+)?(?:gana|song|video|it|this|first)?\\s*(?:play|bajau|bajaideu|open|tap|click)\\s*(?:gara|garideu)?$")
        val searchAndPlayMatch = searchAndPlayRegex.find(stripped)
        if (searchAndPlayMatch != null) {
            val q = extractCleanSearchQuery(searchAndPlayMatch.groupValues[1])
            if (q.isNotBlank()) {
                val isMediaIntent = lower.contains("song") || lower.contains("gana") ||
                    lower.contains("geet") || lower.contains("bajau") || lower.contains("music")
                val targetApp = if (isMediaIntent) "youtube" else ""
                return listOf(
                    ToolInvocation(
                        ToolName.IN_APP_SEARCH_AND_ACTION,
                        mapOf("appName" to targetApp, "query" to q, "autoSelect" to true),
                        rationale = "Search '$q'${if (targetApp.isNotBlank()) " in $targetApp" else ""} and play."
                    )
                )
            }
        }

        // 3. Element search on current screen
        if ((lower.startsWith("find ") || lower.contains("search element")) && !lower.contains(" on ")) {
            val q = lower.substringAfter("find ").substringAfter("search element").trim()
            if (q.isNotBlank()) {
                return listOf(ToolInvocation(ToolName.SEARCH_UI_ELEMENTS, mapOf("query" to q), rationale = "Find '$q' on screen."))
            }
        }

        // 4. Tapping / Clicking UI elements (English + Romanized Nepali + Devanagari)
        if (lower.startsWith("click ") || lower.startsWith("tap ") ||
            lower.contains("मा थिच") || lower.contains("दबाउ") ||
            lower.endsWith(" tap gara") || lower.endsWith(" click gara") ||
            lower.endsWith(" ma click gara") || lower.endsWith(" ma tap gara") ||
            lower.endsWith(" ma thicha") || lower.endsWith(" thicha") ||
            lower.endsWith(" button tap") || lower.endsWith(" button click")
        ) {
            val target = lower
                .removePrefix("click on ")
                .removePrefix("tap on ")
                .removePrefix("click ")
                .removePrefix("tap ")
                .replace(Regex("\\s+(ma\\s+)?(button\\s+)?(tap|click|thicha)\\s*(gara|garideu)?$"), "")
                .replace(Regex("\\s+button$"), "")
                .replace("मा थिच", "")
                .replace("दबाउ", "")
                .trim()
            if (target.isNotBlank()) {
                return listOf(ToolInvocation(ToolName.TAP_ELEMENT, mapOf("target" to target), rationale = "Tap '$target' on screen."))
            }
        }

        // 5. Typing into fields (supports optional "... ani search gara" submit)
        if (lower.startsWith("type ") || lower.startsWith("write ") || lower.startsWith("लेख ")) {
            val wantsSubmit = lower.contains("submit") || lower.contains("enter") || lower.endsWith(" search gara")
            val text = stripped
                .replace(Regex("^(?i)(type|write|लेख)\\s+"), "")
                .replace(Regex("(?i)\\s*(and\\s+submit|and\\s+search|ani\\s+search\\s+gara)$"), "")
                .trim()
            if (text.isNotBlank()) {
                return listOf(
                    ToolInvocation(
                        ToolName.TYPE_TEXT,
                        mapOf("text" to text, "submit" to wantsSubmit, "clearExisting" to false),
                        rationale = "Type text."
                    )
                )
            }
        }

        // 6. System Navigation
        if (lower == "back" || lower == "go back" || lower == "back gara" || lower == "पछाडि जाउ" || lower == "ब्याक जाउ" || lower == "peeche jao") {
            return listOf(ToolInvocation(ToolName.SYSTEM_NAVIGATION, mapOf("action" to "back"), rationale = "Navigate back."))
        }
        if (lower == "home" || lower == "go home" || lower == "home jaau" || lower == "होम स्क्रिन" || lower == "होम जाउ" || lower == "ghar jao") {
            return listOf(ToolInvocation(ToolName.SYSTEM_NAVIGATION, mapOf("action" to "home"), rationale = "Navigate home."))
        }
        if (lower == "recent apps" || lower == "recents" || lower == "टास्क स्वीचर") {
            return listOf(ToolInvocation(ToolName.SYSTEM_NAVIGATION, mapOf("action" to "recents"), rationale = "Open recent apps."))
        }
        if (lower == "open notifications" || lower == "notifications") {
            return listOf(ToolInvocation(ToolName.SYSTEM_NAVIGATION, mapOf("action" to "notifications"), rationale = "Open notifications."))
        }

        // 7. Scrolling & Swiping (English + Romanized Nepali + Devanagari)
        if (lower == "scroll down" || lower == "tala scroll" || lower == "tala scroll gara" || lower == "scroll tala" || lower == "tala sara" || lower == "तल सार" || lower == "neeche karo") {
            return listOf(ToolInvocation(ToolName.SCROLL_SCREEN, mapOf("direction" to "down"), rationale = "Scroll down."))
        }
        if (lower == "scroll up" || lower == "mathi scroll" || lower == "mathi scroll gara" || lower == "scroll mathi" || lower == "mathi sara" || lower == "माथि सार" || lower == "upar karo") {
            return listOf(ToolInvocation(ToolName.SCROLL_SCREEN, mapOf("direction" to "up"), rationale = "Scroll up."))
        }
        if (lower == "swipe left" || lower == "left swipe" || lower == "next reel" || lower == "next video") {
            return listOf(ToolInvocation(ToolName.SCROLL_SCREEN, mapOf("direction" to "left"), rationale = "Swipe left."))
        }
        if (lower == "swipe right" || lower == "right swipe" || lower == "previous reel" || lower == "previous video") {
            return listOf(ToolInvocation(ToolName.SCROLL_SCREEN, mapOf("direction" to "right"), rationale = "Swipe right."))
        }

        // 8. Single unambiguous app launch ("open youtube", "youtube open gar", "youtube kholna", "khol whatsapp", "युट्युब खोल")
        val hasMultiStepConnector = lower.contains(" ani ") || lower.contains(" and ") || lower.contains(" then ") || lower.contains(" अनि ") || lower.contains(" पछि ")
        if (!hasMultiStepConnector) {
            val verbStartMatch = Regex("^(?:please\\s+|plz\\s+|kripaya\\s+)?(?:open|launch|khol|khola|kholdeu|kholideu|chalau)\\s+(.+)$").find(lower)
            val suffixVerbMatch = Regex("^(.+?)\\s+(?:app\\s+)?(?:open\\s+(?:gar|gara|gardeu|garide|garideu|garinu|garnus)(?:\\s+na)?|open|khol\\s+deu|kholdeu|kholde|kholideu|kholide|kholna|kholnu|kholnus|khola|khol|chalau|chalaideu|chalaide|खोल|खोल्देउ|खोलिदेउ|खोल्नुस्|चलाउ|चलाइदेउ)(?:\\s+(?:na|please|plz))?$").find(lower)

            val rawAppTarget = when {
                verbStartMatch != null -> verbStartMatch.groupValues[1]
                suffixVerbMatch != null -> suffixVerbMatch.groupValues[1]
                else -> null
            }

            if (rawAppTarget != null) {
                val cleanedAppTarget = actionExecutor.actionManager.cleanAppQuery(rawAppTarget, stripModifiers = false)
                    .ifBlank { actionExecutor.actionManager.cleanAppQuery(rawAppTarget, stripModifiers = true) }
                if (cleanedAppTarget.isNotBlank() &&
                    !cleanedAppTarget.contains("alarm") &&
                    !cleanedAppTarget.contains("notification") &&
                    !cleanedAppTarget.contains("screen") &&
                    !cleanedAppTarget.contains("स्क्रिन") &&
                    !cleanedAppTarget.contains("स्क्रीन")
                ) {
                    return listOf(ToolInvocation(ToolName.LAUNCH_APP, mapOf("appName" to cleanedAppTarget), rationale = "Launch '$cleanedAppTarget'."))
                }
            }
        }

        // 9.5. Read Recent Messages / Notifications (WhatsApp, Messenger, SMS, etc.)
        if (lower.contains("read notification") || lower.contains("read message") ||
            lower.contains("unread message") || lower.contains("naya message") ||
            lower.contains("last message") || lower.contains("whatsapp ma k") ||
            lower.contains("messenger ma k") || lower.contains("message padh") ||
            lower.contains("कुनै म्यासेज") || lower.contains("म्यासेज पढ")
        ) {
            val appFilter = when {
                lower.contains("whatsapp") -> "whatsapp"
                lower.contains("messenger") -> "messenger"
                lower.contains("telegram") -> "telegram"
                lower.contains("instagram") -> "instagram"
                lower.contains("sms") || lower.contains("messages") -> "messages"
                else -> ""
            }
            val args = if (appFilter.isNotBlank()) mapOf("appName" to appFilter) else emptyMap()
            return listOf(ToolInvocation(ToolName.READ_NOTIFICATIONS, args, rationale = "Read incoming messages/notifications."))
        }

        // 9.6. Quick Python Preset Automation
        if (lower.contains("python") && (lower.contains("run") || lower.contains("chalau") || lower.contains("execute") || lower.contains("script"))) {
            val presetId = when {
                lower.contains("youtube") || lower.contains("song") -> "youtube_music_routine"
                lower.contains("web") || lower.contains("news") -> "web_digest_loop"
                lower.contains("screen") -> "screen_inspect_scroll"
                else -> "morning_status_digest"
            }
            return listOf(ToolInvocation(ToolName.RUN_PYTHON_AUTOMATION, mapOf("script" to presetId), rationale = "Run Python automation preset $presetId."))
        }

        // 10. Utilities: Torch, Battery
        if (lower == "torch on" || lower == "flashlight on" || lower == "बत्ती बाल" || lower == "torch bal") {
            return listOf(ToolInvocation(ToolName.DEVICE_UTILITY, mapOf("command" to "torch_on"), rationale = "Turn on flashlight."))
        }
        if (lower == "torch off" || lower == "flashlight off" || lower == "बत्ती निभाउ" || lower == "torch nibhaau") {
            return listOf(ToolInvocation(ToolName.DEVICE_UTILITY, mapOf("command" to "torch_off"), rationale = "Turn off flashlight."))
        }
        if (lower == "battery" || lower == "battery status" || lower == "ब्याट्री कति छ") {
            return listOf(ToolInvocation(ToolName.DEVICE_UTILITY, mapOf("command" to "battery_status"), rationale = "Check battery status."))
        }

        return emptyList()
    }

    /**
     * Heuristic intent classifier separating real-time pure conversation from device/app/tool commands
     * so casual chat streams in < 500ms without paying heavy JSON-planner overhead.
     */
    fun isLikelyToolCommand(userInput: String): Boolean {
        if (com.example.config.DeveloperIdentityConfig.isDeveloperInquiry(userInput)) {
            return false
        }
        val lower = stripWakePrefix(userInput).lowercase()
        val actionMarkers = listOf(
            "open ", "launch ", "khol", "खोल", "chala", "play ", "bajau", "geet", "gana", "song", "music",
            "call ", "phone ", "dial ", "फोन", "message ", "whatsapp", "messenger", "viber", "telegram",
            "sms", "email", "mail", "pathau", "alarm", "timer", "अलार्म", "टाइमर", "search", "khoj", "खोज",
            "google", "youtube", "instagram", "facebook", "tiktok", "chrome", "browser", "website", "webpage",
            "url", "http", "python", "script", "spotify", "settings", "wifi", "bluetooth", "torch",
            "flashlight", "volume", "brightness", "battery", "screenshot", "click", "tap", "thich", "type",
            "write", "scroll", "swipe", "screen", "स्क्रीन", "स्क्रिन", "lock", "pc ", "windows", "computer",
            "back", "home", "recents", "notification", "reply", "remind", "weather", "news", "map", "button",
            "select", "next video", "next reel", "unread", "म्यासेज"
        )
        return actionMarkers.any { lower.contains(it) }
    }

    /**
     * Unified brain entry point:
     * 1. Instant local rule plan (and Visual Screen Intelligence analysis when inspecting screen).
     * 2. Ultra-low-latency streaming conversational path (voice + text chat) skipping JSON planner overhead.
     * 3. Structured Multi-Step Tool Planning for complex commands.
     */
    suspend fun processRequest(
        userInput: String,
        bossSalutationHindi: String = "Boss",
        history: List<ChatMessageEntity> = emptyList(),
        memories: List<MemoryEntity> = emptyList(),
        continuumContext: com.example.data.continuum.ContinuumContextPayload? = null,
        personaMode: PriyaPersonaMode = PriyaPersonaMode.GF_MODE,
        emotionState: PriyaEmotionState = PriyaEmotionState.DEEP_LOVE,
        nakharaLevel: Int = 1,
        onStreamText: ((String) -> Unit)? = null,
        onSentenceReady: ((String) -> Unit)? = null
    ): Pair<String, ActionResult?> = withContext(Dispatchers.Default) {
        _isProcessing.value = true
        try {
            com.example.accessibility.ScreenContextTracker.recordUserGoal(userInput)

            // 1. Fast path for exact low-latency deterministic commands (including instant screen read & in-app search/play!)
            val quickPlan = planTask(userInput)
            if (quickPlan.isNotEmpty()) {
                val firstTool = quickPlan.first().tool
                if (firstTool == ToolName.READ_SCREEN || firstTool == ToolName.SUMMARIZE_SCREEN) {
                    val execResult = actionExecutor.execute(quickPlan.first())
                    val snapshot = actionExecutor.automationEngine.captureScreenSnapshot()
                    if (snapshot.failureReason == null || firstTool == ToolName.READ_SCREEN) {
                        val insight = aiProviderManager.analyzeScreenWithIntelligence(
                            snapshot = snapshot,
                            userQuestion = userInput,
                            history = history,
                            personaMode = personaMode,
                            emotionState = emotionState
                        )
                        val richText = insight.spokenGuidance.ifBlank {
                            if (execResult is ActionResult.Success) execResult.output
                            else (execResult as? ActionResult.Failure)?.error ?: snapshot.summary
                        }
                        onStreamText?.invoke(richText)
                        onSentenceReady?.invoke(richText)
                        _lastTaskSummary.value = richText
                        return@withContext Pair(richText, execResult)
                    }
                }
                return@withContext executeInvocations(quickPlan, bossSalutationHindi, spokenPrefix = null, onStreamText = onStreamText, onSentenceReady = onSentenceReady)
            }

            // 2. Ultra-Low-Latency Streaming Conversational Path (Voice & Chat) without JSON planner delay
            if (!isLikelyToolCommand(userInput)) {
                if (onSentenceReady != null) {
                    val streamed = aiProviderManager.generateFastVoiceStream(
                        prompt = userInput,
                        history = history,
                        memories = memories,
                        continuumContext = continuumContext,
                        personaMode = personaMode,
                        emotionState = emotionState,
                        nakharaLevel = nakharaLevel,
                        onPartialText = onStreamText,
                        onSentenceReady = onSentenceReady
                    )
                    _lastTaskSummary.value = streamed.text
                    return@withContext Pair(streamed.text, null)
                } else {
                    val streamedChat = aiProviderManager.generateResponse(
                        prompt = userInput,
                        history = history,
                        memories = memories,
                        continuumContext = continuumContext,
                        personaMode = personaMode,
                        emotionState = emotionState,
                        nakharaLevel = nakharaLevel,
                        onStreamChunk = onStreamText
                    )
                    _lastTaskSummary.value = streamedChat.text
                    return@withContext Pair(streamedChat.text, null)
                }
            }

            // 3. AI-Driven Multi-Step Planning & In-App Automation
            val screenSnapshotText = if (PriyaAccessibilityService.isServiceRunning) {
                runCatching {
                    val snap = actionExecutor.automationEngine.captureScreenSnapshot()
                    val histCtx = com.example.accessibility.ScreenContextTracker.buildContextSummaryForPrompt()
                    val actionable = actionExecutor.automationEngine.buildActionableScreenContext(snap)
                    if (snap.failureReason == null) {
                        actionable + (if (histCtx.isNotBlank()) "\n$histCtx" else "")
                    } else null
                }.getOrNull()
            } else null

            val aiPlan = aiProviderManager.planAgentActions(
                prompt = userInput,
                history = history,
                memories = memories,
                continuumContext = continuumContext,
                personaMode = personaMode,
                emotionState = emotionState,
                nakharaLevel = nakharaLevel,
                screenSummary = screenSnapshotText
            )

            if (aiPlan.error == null && aiPlan.mode == "execute_tools" && aiPlan.steps.isNotEmpty()) {
                val invocations = aiPlan.steps.mapNotNull { step ->
                    val toolName = ToolName.fromId(step.toolId) ?: return@mapNotNull null
                    ToolInvocation(
                        tool = toolName,
                        arguments = step.arguments,
                        userConfirmed = false,
                        rationale = step.rationale
                    )
                }
                if (invocations.isNotEmpty()) {
                    return@withContext executeInvocations(
                        invocations = invocations,
                        bossSalutation = bossSalutationHindi,
                        spokenPrefix = aiPlan.spokenReply.takeIf { it.isNotBlank() },
                        onStreamText = onStreamText,
                        onSentenceReady = onSentenceReady
                    )
                }
            }

            if (aiPlan.error == null && aiPlan.spokenReply.isNotBlank()) {
                onStreamText?.invoke(aiPlan.spokenReply)
                onSentenceReady?.invoke(aiPlan.spokenReply)
                _lastTaskSummary.value = aiPlan.spokenReply
                return@withContext Pair(aiPlan.spokenReply, null)
            }

            // Streaming fallback
            if (onSentenceReady != null) {
                val fastFallback = aiProviderManager.generateFastVoiceStream(
                    prompt = userInput,
                    history = history,
                    memories = memories,
                    continuumContext = continuumContext,
                    personaMode = personaMode,
                    emotionState = emotionState,
                    nakharaLevel = nakharaLevel,
                    onPartialText = onStreamText,
                    onSentenceReady = onSentenceReady
                )
                _lastTaskSummary.value = fastFallback.text
                return@withContext Pair(fastFallback.text, null)
            }

            val response = aiProviderManager.generateResponse(
                prompt = userInput,
                history = history,
                memories = memories,
                continuumContext = continuumContext,
                personaMode = personaMode,
                emotionState = emotionState,
                nakharaLevel = nakharaLevel,
                onStreamChunk = onStreamText
            )
            _lastTaskSummary.value = response.text
            Pair(response.text, null)
        } finally {
            _isProcessing.value = false
        }
    }

    private suspend fun executeInvocations(
        invocations: List<ToolInvocation>,
        bossSalutation: String,
        spokenPrefix: String?,
        onStreamText: ((String) -> Unit)? = null,
        onSentenceReady: ((String) -> Unit)? = null
    ): Pair<String, ActionResult?> {
        val completedOutputs = mutableListOf<String>()
        var lastResult: ActionResult? = null
        var lastStepOutput = ""

        for (index in invocations.indices) {
            val rawStep = invocations[index]
            // Cross-App Relay: substitute {LAST_OUTPUT} in string arguments from previous step's result
            val resolvedArgs = if (lastStepOutput.isNotBlank()) {
                rawStep.arguments.mapValues { (_, v) ->
                    if (v is String && v.contains("{LAST_OUTPUT}")) {
                        v.replace("{LAST_OUTPUT}", lastStepOutput.take(600))
                    } else v
                }
            } else rawStep.arguments
            val step = rawStep.copy(arguments = resolvedArgs)

            val result = actionExecutor.execute(step)
            lastResult = result

            when (result) {
                is ActionResult.ConfirmationRequired -> {
                    val remaining = invocations.drop(index + 1).map { rem ->
                        if (lastStepOutput.isNotBlank()) {
                            rem.copy(arguments = rem.arguments.mapValues { (_, v) ->
                                if (v is String && v.contains("{LAST_OUTPUT}")) v.replace("{LAST_OUTPUT}", lastStepOutput.take(600)) else v
                            })
                        } else rem
                    }
                    actionExecutor.setQueuedFollowUpSteps(remaining)
                    val prompt = result.promptNepali
                    onStreamText?.invoke(prompt)
                    onSentenceReady?.invoke(prompt)
                    _lastTaskSummary.value = prompt
                    return Pair(prompt, result)
                }
                is ActionResult.Failure -> {
                    val failureMsg = "माफ गर्नुहोला $bossSalutation, ${result.error}${result.recoverySuggestion?.let { " ($it)" } ?: ""}"
                    onStreamText?.invoke(failureMsg)
                    onSentenceReady?.invoke(failureMsg)
                    _lastTaskSummary.value = failureMsg
                    return Pair(failureMsg, result)
                }
                is ActionResult.Success -> {
                    lastStepOutput = result.output
                    completedOutputs.add(result.output)
                }
            }
        }

        val combinedReply = if (!spokenPrefix.isNullOrBlank() && invocations.size > 1) {
            "$spokenPrefix\n${completedOutputs.joinToString(" • ")}"
        } else if (!spokenPrefix.isNullOrBlank()) {
            spokenPrefix
        } else {
            "हाँ $bossSalutation! ${completedOutputs.joinToString(" • ")}"
        }
        onStreamText?.invoke(combinedReply)
        onSentenceReady?.invoke(combinedReply)
        _lastTaskSummary.value = combinedReply
        return Pair(combinedReply, lastResult)
    }

    /**
     * Resumes a high-risk action (plus any queued follow-up steps) after user confirms or declines.
     */
    suspend fun handleUserConfirmation(confirmed: Boolean): Pair<String, ActionResult> = withContext(Dispatchers.Default) {
        val pending = actionExecutor.pendingConfirmation.value
        if (pending == null) {
            return@withContext Pair("कुनै पनि पेन्डिङ कार्य भेटिएन, Boss।", ActionResult.Failure(ToolName.COMPOSE_MESSAGE, "No pending action"))
        }

        if (!confirmed) {
            actionExecutor.cancelActiveExecution()
            val cancelMsg = "रद्द गरियो, Boss! कार्य कार्यान्वयन भएन।"
            _lastTaskSummary.value = cancelMsg
            return@withContext Pair(cancelMsg, ActionResult.Failure(pending.tool, "User declined confirmation"))
        }

        val confirmedInvocation = pending.copy(userConfirmed = true)
        val result = actionExecutor.execute(confirmedInvocation)
        val followUpSteps = actionExecutor.consumeQueuedFollowUpSteps()
        val extraOutputs = mutableListOf<String>()

        if (result is ActionResult.Success && followUpSteps.isNotEmpty()) {
            for (next in followUpSteps) {
                val followRes = actionExecutor.execute(next)
                if (followRes is ActionResult.Success) {
                    extraOutputs.add(followRes.output)
                }
            }
        }

        val reply = when (result) {
            is ActionResult.Success -> {
                val tail = if (extraOutputs.isNotEmpty()) " • ${extraOutputs.joinToString(" • ")}" else ""
                "हाँ Boss! स्वीकृत कार्य सम्पन्न भयो: ${result.output}$tail"
            }
            is ActionResult.Failure -> "माफ गर्नुहोला Boss, त्रुटि आयो: ${result.error}"
            else -> "कार्य सम्पन्न भयो, Boss।"
        }
        _lastTaskSummary.value = reply
        return@withContext Pair(reply, result)
    }
}
