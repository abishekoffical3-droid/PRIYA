package com.example.agent

import org.json.JSONArray

/**
 * Centralized registry of all agent tools in PRIYA AI.
 * Validates JSON arguments, enforces schemas, and provides compact prompt specs for Gemini tool planning.
 */
object AgentToolRegistry {

    private val tools = mutableMapOf<ToolName, AgentToolDefinition>()

    init {
        registerTools()
    }

    private fun registerTools() {
        register(
            AgentToolDefinition(
                name = ToolName.READ_SCREEN,
                displayName = "Read Visible Screen",
                description = "Inspects the active visible screen using AccessibilityService. Returns package name, visible texts, buttons, and editable fields.",
                riskLevel = ActionRiskLevel.LOW_RISK_REVERSIBLE,
                requiredPermissions = listOf("android.permission.BIND_ACCESSIBILITY_SERVICE")
            )
        )

        register(
            AgentToolDefinition(
                name = ToolName.SUMMARIZE_SCREEN,
                displayName = "Summarize Screen",
                description = "Generates a concise plain-language summary of what is currently open on the user's screen.",
                riskLevel = ActionRiskLevel.LOW_RISK_REVERSIBLE,
                requiredPermissions = listOf("android.permission.BIND_ACCESSIBILITY_SERVICE")
            )
        )

        register(
            AgentToolDefinition(
                name = ToolName.SEARCH_UI_ELEMENTS,
                displayName = "Search UI Elements",
                description = "Searches for interactive buttons or text fields on the current screen matching a query.",
                riskLevel = ActionRiskLevel.LOW_RISK_REVERSIBLE,
                parameters = listOf(
                    ToolParam("query", "string", "Text, label, or view ID keyword to find on screen", required = true)
                )
            )
        )

        register(
            AgentToolDefinition(
                name = ToolName.TAP_ELEMENT,
                displayName = "Tap UI Element",
                description = "Clicks a button, video, result, or UI element matching target text or position ('first', 'second') on the current screen, auto-scrolling if needed.",
                riskLevel = ActionRiskLevel.MEDIUM_RISK,
                parameters = listOf(
                    ToolParam("target", "string", "Visible text, label, icon description, or ordinal ('first', 'second') to click", required = true)
                )
            )
        )

        register(
            AgentToolDefinition(
                name = ToolName.TYPE_TEXT,
                displayName = "Type Text",
                description = "Types text into a focused, hinted, or search input field on screen and optionally submits it.",
                riskLevel = ActionRiskLevel.MEDIUM_RISK,
                parameters = listOf(
                    ToolParam("text", "string", "The exact text to type into the field", required = true),
                    ToolParam("targetField", "string", "Optional label/hint of the field or search box to open and type into", required = false),
                    ToolParam("submit", "boolean", "Whether to submit/press Search or Enter after typing", required = false),
                    ToolParam("clearExisting", "boolean", "Whether to replace existing text in the field", required = false)
                )
            )
        )

        register(
            AgentToolDefinition(
                name = ToolName.SCROLL_SCREEN,
                displayName = "Scroll Screen",
                description = "Scrolls the currently active scrollable view up or down.",
                riskLevel = ActionRiskLevel.LOW_RISK_REVERSIBLE,
                parameters = listOf(
                    ToolParam("direction", "string", "Direction to scroll", required = true, allowedValues = listOf("up", "down", "forward", "backward"))
                )
            )
        )

        register(
            AgentToolDefinition(
                name = ToolName.SYSTEM_NAVIGATION,
                displayName = "System Navigation",
                description = "Performs Android global navigation actions (back, home, recents, notifications, quick_settings).",
                riskLevel = ActionRiskLevel.LOW_RISK_REVERSIBLE,
                parameters = listOf(
                    ToolParam("action", "string", "Navigation action", required = true, allowedValues = listOf("back", "home", "recents", "notifications", "quick_settings"))
                )
            )
        )

        register(
            AgentToolDefinition(
                name = ToolName.LAUNCH_APP,
                displayName = "Launch Installed App",
                description = "Launches any installed Android application by name or package identifier (e.g. YouTube, Instagram, Snapchat, WhatsApp, Camera, Calculator, Settings, Free Fire).",
                riskLevel = ActionRiskLevel.MEDIUM_RISK,
                parameters = listOf(
                    ToolParam("appName", "string", "Exact name or package of the app to launch", required = true)
                )
            )
        )

        register(
            AgentToolDefinition(
                name = ToolName.OPEN_URL,
                displayName = "Open Web URL",
                description = "Opens a verified web URL in the browser.",
                riskLevel = ActionRiskLevel.MEDIUM_RISK,
                parameters = listOf(
                    ToolParam("url", "string", "Full HTTPS web URL to open", required = true)
                )
            )
        )

        register(
            AgentToolDefinition(
                name = ToolName.COMPOSE_MESSAGE,
                displayName = "Compose & Send Message",
                description = "Prepares and sends a message via WhatsApp, SMS, Messenger, or Email to a contact name, number, or email. HIGH-RISK: asks user confirmation first.",
                riskLevel = ActionRiskLevel.HIGH_RISK_CONSEQUENTIAL,
                parameters = listOf(
                    ToolParam("platform", "string", "Messaging platform", required = true, allowedValues = listOf("whatsapp", "sms", "messenger", "email")),
                    ToolParam("recipient", "string", "Recipient contact name, phone number, or email", required = true),
                    ToolParam("message", "string", "Body of the message to send", required = true)
                )
            )
        )

        register(
            AgentToolDefinition(
                name = ToolName.CALL_CONTACT,
                displayName = "Phone Call",
                description = "Calls a contact by name or phone number using phonebook lookup. HIGH-RISK: asks user confirmation first.",
                riskLevel = ActionRiskLevel.HIGH_RISK_CONSEQUENTIAL,
                parameters = listOf(
                    ToolParam("contactNameOrNumber", "string", "Contact name or phone number to call", required = true)
                )
            )
        )

        register(
            AgentToolDefinition(
                name = ToolName.SEND_NOTIFICATION_REPLY,
                displayName = "Reply to Message / Notification",
                description = "Hands-free reply to incoming WhatsApp, Messenger, SMS, Telegram, or Instagram notifications (or active foreground chat). Supports optional appName & sender filters. HIGH-RISK: asks confirmation first.",
                riskLevel = ActionRiskLevel.HIGH_RISK_CONSEQUENTIAL,
                parameters = listOf(
                    ToolParam("message", "string", "Reply text to send", required = true),
                    ToolParam("appName", "string", "Optional messaging app name (whatsapp, messenger, messages, telegram, instagram)", required = false),
                    ToolParam("sender", "string", "Optional contact or sender name to match", required = false)
                )
            )
        )

        register(
            AgentToolDefinition(
                name = ToolName.READ_NOTIFICATIONS,
                displayName = "Read Recent Messages & Notifications",
                description = "Reads recent incoming messages and notifications from WhatsApp, Messenger, SMS, Instagram, or all apps aloud without touching the screen.",
                riskLevel = ActionRiskLevel.LOW_RISK_REVERSIBLE,
                parameters = listOf(
                    ToolParam("appName", "string", "Optional app filter (e.g. whatsapp, messenger, messages)", required = false)
                )
            )
        )

        register(
            AgentToolDefinition(
                name = ToolName.BROWSER_AUTOMATION,
                displayName = "Browser Control & Live Web Reader",
                description = "Searches the web, opens websites in browser, or fetches and summarizes live webpage content hands-free.",
                riskLevel = ActionRiskLevel.LOW_RISK_REVERSIBLE,
                parameters = listOf(
                    ToolParam("action", "string", "Browser operation", required = true, allowedValues = listOf("search_and_summarize", "read_url", "open_url", "open_search")),
                    ToolParam("targetOrQuery", "string", "Search query or website URL", required = true),
                    ToolParam("engine", "string", "Optional search engine (google, youtube, wikipedia, maps)", required = false)
                )
            )
        )

        register(
            AgentToolDefinition(
                name = ToolName.RUN_PYTHON_AUTOMATION,
                displayName = "Run Python 3 Automation Script",
                description = "Executes a Python 3 automation script inside PRIYA's safe interpreter with access to open_app, tap, type_text, scroll, read_screen, search_web, fetch_url, read_notifications, battery, and speak.",
                riskLevel = ActionRiskLevel.MEDIUM_RISK,
                parameters = listOf(
                    ToolParam("script", "string", "Python 3 script code or preset id (morning_status_digest, web_digest_loop, youtube_music_routine, screen_inspect_scroll)", required = true)
                )
            )
        )

        register(
            AgentToolDefinition(
                name = ToolName.TAKE_SCREENSHOT,
                displayName = "Capture Screen Snapshot",
                description = "Captures current screen accessibility summary and active package details.",
                riskLevel = ActionRiskLevel.LOW_RISK_REVERSIBLE
            )
        )

        register(
            AgentToolDefinition(
                name = ToolName.DEVICE_UTILITY,
                displayName = "Device Utilities",
                description = "Controls flashlight, battery status, volume (up, down, mute, or exact percentage via value), settings panels, or locks screen.",
                riskLevel = ActionRiskLevel.LOW_RISK_REVERSIBLE,
                parameters = listOf(
                    ToolParam(
                        "command",
                        "string",
                        "Utility command",
                        required = true,
                        allowedValues = listOf(
                            "battery_status", "torch_on", "torch_off", "open_settings", "device_health",
                            "volume_up", "volume_down", "volume_mute", "volume_set",
                            "wifi_settings", "bluetooth_settings", "display_settings", "lock_screen"
                        )
                    ),
                    ToolParam("value", "string", "Optional percentage value (0-100) for volume_set", required = false)
                )
            )
        )

        register(
            AgentToolDefinition(
                name = ToolName.MEDIA_CONTROL,
                displayName = "Media Playback Control",
                description = "Plays or searches songs/videos on YouTube, Spotify, or controls media playback.",
                riskLevel = ActionRiskLevel.LOW_RISK_REVERSIBLE,
                parameters = listOf(
                    ToolParam("action", "string", "Media action", required = true, allowedValues = listOf("play", "pause", "stop", "search_youtube", "play_spotify", "next", "previous")),
                    ToolParam("query", "string", "Song, artist, or video search query", required = false)
                )
            )
        )

        register(
            AgentToolDefinition(
                name = ToolName.ALARM_TIMER,
                displayName = "Alarms & Timers",
                description = "Sets a morning/reminder alarm (hour 0-23, minute 0-59), starts a countdown timer (seconds), or shows alarms.",
                riskLevel = ActionRiskLevel.LOW_RISK_REVERSIBLE,
                parameters = listOf(
                    ToolParam("action", "string", "Alarm or timer action", required = true, allowedValues = listOf("set_alarm", "set_timer", "show_alarms")),
                    ToolParam("hour", "number", "Hour in 24-hour format (0-23) for set_alarm", required = false),
                    ToolParam("minute", "number", "Minute (0-59) for set_alarm", required = false),
                    ToolParam("seconds", "number", "Duration in seconds for set_timer", required = false),
                    ToolParam("label", "string", "Optional alarm or timer label", required = false)
                )
            )
        )

        register(
            AgentToolDefinition(
                name = ToolName.WEB_SEARCH,
                displayName = "Web & Maps Search",
                description = "Searches Google web, YouTube videos, or Google Maps locations.",
                riskLevel = ActionRiskLevel.LOW_RISK_REVERSIBLE,
                parameters = listOf(
                    ToolParam("engine", "string", "Search target", required = true, allowedValues = listOf("google", "youtube", "maps")),
                    ToolParam("query", "string", "Clean search query", required = true)
                )
            )
        )

        register(
            AgentToolDefinition(
                name = ToolName.WINDOWS_PC_ACTION,
                displayName = "Windows PC Companion Control",
                description = "Sends an authorized command to a paired Windows PC companion service over local Wi-Fi. HIGH-RISK: asks confirmation first.",
                riskLevel = ActionRiskLevel.HIGH_RISK_CONSEQUENTIAL,
                parameters = listOf(
                    ToolParam("command", "string", "Action on Windows PC", required = true, allowedValues = listOf("status", "lock", "launch_app", "media_play_pause", "media_next", "media_previous", "volume_up", "volume_down", "open_url")),
                    ToolParam("param", "string", "Additional parameter for command", required = false)
                )
            )
        )

        register(
            AgentToolDefinition(
                name = ToolName.IN_APP_SEARCH_AND_ACTION,
                displayName = "In-App Search & Select",
                description = "Opens any app (or uses current foreground app), taps its search bar, types the query, submits, and optionally selects/plays the top result (works for YouTube, Spotify, Chrome, Instagram, TikTok, Settings, Play Store, etc.).",
                riskLevel = ActionRiskLevel.MEDIUM_RISK,
                parameters = listOf(
                    ToolParam("appName", "string", "App name to open first (empty to search inside currently active app)", required = false),
                    ToolParam("query", "string", "Clean search query, song, video, creator, or item name", required = true),
                    ToolParam("autoSelect", "boolean", "Whether to tap/play the matching or first result after searching (default true)", required = false)
                )
            )
        )

        register(
            AgentToolDefinition(
                name = ToolName.AUTONOMOUS_UI_TASK,
                displayName = "Autonomous Inside-App UI Operator",
                description = "Performs complex multi-step inside-app interactions (navigating menus, tapping tabs, filling forms, scrolling to find options, playing/liking/subscribing) using live Observe-Think-Act UI vision.",
                riskLevel = ActionRiskLevel.MEDIUM_RISK,
                parameters = listOf(
                    ToolParam("goal", "string", "Clear description of the inside-app goal the user wants completed", required = true),
                    ToolParam("targetApp", "string", "Optional app name to launch before starting the UI loop", required = false)
                )
            )
        )
    }

    private fun register(def: AgentToolDefinition) {
        tools[def.name] = def
    }

    fun getTool(name: ToolName): AgentToolDefinition? = tools[name]

    fun getAllTools(): List<AgentToolDefinition> = tools.values.toList()

    fun getToolsJsonSchema(): JSONArray {
        val array = JSONArray()
        tools.values.forEach { tool ->
            array.put(tool.toJsonSchema())
        }
        return array
    }

    fun getCompactPromptCatalog(): String {
        return tools.values.joinToString("\n") { tool ->
            val paramsStr = if (tool.parameters.isEmpty()) {
                "none"
            } else {
                tool.parameters.joinToString(", ") { p ->
                    val enums = p.allowedValues?.joinToString("|", prefix = "[", postfix = "]") ?: p.type
                    val req = if (p.required) "*" else ""
                    "${p.name}$req:$enums"
                }
            }
            "- ${tool.name.id} (${tool.riskLevel.name}): ${tool.description} | args: $paramsStr"
        }
    }

    /**
     * Validates an invocation against the registered tool specification
     */
    fun validateInvocation(invocation: ToolInvocation): Result<Unit> {
        val def = tools[invocation.tool]
            ?: return Result.failure(IllegalArgumentException("Unknown tool: ${invocation.tool.id}"))

        def.parameters.filter { it.required }.forEach { reqParam ->
            if (!invocation.arguments.containsKey(reqParam.name)) {
                return Result.failure(IllegalArgumentException("Missing required parameter '${reqParam.name}' for tool ${invocation.tool.id}"))
            }
        }

        def.parameters.forEach { param ->
            val value = invocation.arguments[param.name]?.toString()
            if (value != null && param.allowedValues != null) {
                if (param.allowedValues.none { it.equals(value, ignoreCase = true) }) {
                    return Result.failure(IllegalArgumentException("Invalid value '$value' for parameter '${param.name}'. Allowed: ${param.allowedValues}"))
                }
            }
        }

        return Result.success(Unit)
    }
}
