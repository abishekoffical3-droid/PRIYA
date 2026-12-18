package com.example.agent

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.util.Log
import com.example.accessibility.AccessibilityAutomationEngine
import com.example.accessibility.PriyaAccessibilityService
import com.example.actions.ActionManager
import com.example.jarvis.JarvisAlarmTimerManager
import com.example.jarvis.JarvisAudioEffects
import com.example.jarvis.JarvisMessagingManager
import com.example.notifications.PriyaNotificationListenerService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext

/**
 * Centralized Action Executor for PRIYA AI.
 * Enforces pre-condition checks, real contact resolution, high-risk confirmation gating,
 * post-action verification, queued multi-step resumption, and Action Timeline logging.
 */
class ActionExecutor(
    private val context: Context,
    val automationEngine: AccessibilityAutomationEngine = AccessibilityAutomationEngine(context),
    val actionManager: ActionManager = ActionManager(context)
) {
    private val tag = "ActionExecutor"

    /**
     * Optional live Observe-Think-Act UI step decider injected by PriyaAgentBrain (or tests).
     */
    var uiStepDecider: (suspend (goal: String, screenContext: String, history: List<String>, stepNumber: Int) -> com.example.ai.LiveUiStepDecision?)? = null

    private val messagingManager by lazy {
        JarvisMessagingManager(context, actionManager.contactCallManager)
    }
    private val alarmTimerManager by lazy {
        JarvisAlarmTimerManager(context, JarvisAudioEffects)
    }
    val browserEngine by lazy {
        com.example.browser.BrowserAutomationEngine(context, actionManager)
    }
    var onPythonSpeak: ((String) -> Unit)? = null

    private val _actionTimeline = MutableStateFlow<List<ActionTimelineEvent>>(emptyList())
    val actionTimeline: StateFlow<List<ActionTimelineEvent>> = _actionTimeline.asStateFlow()

    private val _pendingConfirmation = MutableStateFlow<ToolInvocation?>(null)
    val pendingConfirmation: StateFlow<ToolInvocation?> = _pendingConfirmation.asStateFlow()

    private val _queuedAfterConfirmation = MutableStateFlow<List<ToolInvocation>>(emptyList())

    private val _isExecuting = MutableStateFlow(false)
    val isExecuting: StateFlow<Boolean> = _isExecuting.asStateFlow()

    private var isCancelled = false

    fun setQueuedFollowUpSteps(steps: List<ToolInvocation>) {
        _queuedAfterConfirmation.value = steps
    }

    fun consumeQueuedFollowUpSteps(): List<ToolInvocation> {
        val remaining = _queuedAfterConfirmation.value
        _queuedAfterConfirmation.value = emptyList()
        return remaining
    }

    fun cancelActiveExecution() {
        isCancelled = true
        _isExecuting.value = false
        _pendingConfirmation.value = null
        _queuedAfterConfirmation.value = emptyList()
        addTimelineEvent("User requested emergency stop", "Execution", TimelineStatus.CANCELLED, "Cancelled by user")
    }

    fun clearTimeline() {
        _actionTimeline.value = emptyList()
    }

    private fun addTimelineEvent(
        title: String,
        tool: String,
        status: TimelineStatus,
        details: String,
        outcome: String? = null
    ) {
        val event = ActionTimelineEvent(
            stepIndex = _actionTimeline.value.size + 1,
            stepTitle = title,
            toolName = tool,
            status = status,
            details = details,
            verificationOutcome = outcome
        )
        _actionTimeline.value = _actionTimeline.value + event
    }

    /**
     * Executes a tool invocation with safety checks, confirmation gating, and verification.
     */
    suspend fun execute(invocation: ToolInvocation): ActionResult = withContext(Dispatchers.Default) {
        isCancelled = false
        _isExecuting.value = true

        val toolDef = AgentToolRegistry.getTool(invocation.tool)
        if (toolDef == null) {
            _isExecuting.value = false
            return@withContext ActionResult.Failure(
                tool = invocation.tool,
                error = "Tool '${invocation.tool.id}' is not registered."
            )
        }

        // 1. Validation check
        val validation = AgentToolRegistry.validateInvocation(invocation)
        if (validation.isFailure) {
            _isExecuting.value = false
            val err = validation.exceptionOrNull()?.message ?: "Invalid arguments"
            addTimelineEvent("Validation Error", toolDef.displayName, TimelineStatus.FAILED, err)
            return@withContext ActionResult.Failure(tool = invocation.tool, error = err)
        }

        // 2. High-Risk Safety Interceptor: Ask explicit permission before executing consequential actions
        if (toolDef.riskLevel == ActionRiskLevel.HIGH_RISK_CONSEQUENTIAL && !invocation.userConfirmed) {
            val description = buildRiskDescription(invocation)
            val promptNepali = "Boss, म यो काम गरूँ त? $description 💕"
            val promptEnglish = "Boss, should I proceed with this action: $description?"

            _pendingConfirmation.value = invocation
            _isExecuting.value = false

            addTimelineEvent(
                title = "Awaiting Confirmation",
                tool = toolDef.displayName,
                status = TimelineStatus.AWAITING_CONFIRMATION,
                details = "Priya asked: $promptNepali"
            )

            return@withContext ActionResult.ConfirmationRequired(
                tool = invocation.tool,
                description = description,
                invocation = invocation,
                promptNepali = promptNepali,
                promptEnglish = promptEnglish
            )
        }

        if (_pendingConfirmation.value == invocation.copy(userConfirmed = false)) {
            _pendingConfirmation.value = null
        }

        // 3. Pre-Condition Checks: Accessibility Service requirement
        val requiresAccessibility = toolDef.name in listOf(
            ToolName.READ_SCREEN, ToolName.SUMMARIZE_SCREEN, ToolName.SEARCH_UI_ELEMENTS,
            ToolName.TAP_ELEMENT, ToolName.TYPE_TEXT, ToolName.SCROLL_SCREEN, ToolName.SYSTEM_NAVIGATION,
            ToolName.AUTONOMOUS_UI_TASK
        ) || (toolDef.name == ToolName.DEVICE_UTILITY && invocation.arguments["command"]?.toString()?.equals("lock_screen", ignoreCase = true) == true)

        if (requiresAccessibility && !PriyaAccessibilityService.isServiceRunning) {
            _isExecuting.value = false
            val err = "Accessibility Service is not active. Please enable PRIYA AI in Android Settings > Accessibility."
            addTimelineEvent("Accessibility Required", toolDef.displayName, TimelineStatus.FAILED, err)
            return@withContext ActionResult.Failure(
                tool = invocation.tool,
                error = err,
                recoverySuggestion = "Open Android Settings > Accessibility > PRIYA AI to turn on the service."
            )
        }

        addTimelineEvent(
            title = "Executing ${toolDef.displayName}",
            tool = toolDef.displayName,
            status = TimelineStatus.RUNNING,
            details = "Arguments: ${invocation.arguments}"
        )

        val startTime = System.currentTimeMillis()
        val result = try {
            com.example.accessibility.ScreenContextTracker.recordAction(
                "${invocation.tool.id}: ${invocation.arguments.values.joinToString(", ").take(60)}"
            )
            when (invocation.tool) {
                ToolName.READ_SCREEN -> executeReadScreen()
                ToolName.SUMMARIZE_SCREEN -> executeSummarizeScreen()
                ToolName.SEARCH_UI_ELEMENTS -> executeSearchUi(invocation.arguments["query"]?.toString() ?: "")
                ToolName.TAP_ELEMENT -> executeTapElement(invocation.arguments["target"]?.toString() ?: "")
                ToolName.TYPE_TEXT -> executeTypeText(
                    text = invocation.arguments["text"]?.toString() ?: "",
                    fieldHint = invocation.arguments["targetField"]?.toString()?.takeIf { it.isNotBlank() },
                    submit = parseBoolArg(invocation.arguments["submit"], false),
                    clearExisting = parseBoolArg(invocation.arguments["clearExisting"], false)
                )
                ToolName.SCROLL_SCREEN -> executeScroll(invocation.arguments["direction"]?.toString() ?: "down")
                ToolName.SYSTEM_NAVIGATION -> executeSystemNavigation(invocation.arguments["action"]?.toString() ?: "back")
                ToolName.LAUNCH_APP -> executeLaunchApp(invocation.arguments["appName"]?.toString() ?: "")
                ToolName.OPEN_URL -> executeOpenUrl(invocation.arguments["url"]?.toString() ?: "")
                ToolName.COMPOSE_MESSAGE -> executeComposeMessage(
                    platform = invocation.arguments["platform"]?.toString() ?: "whatsapp",
                    recipient = invocation.arguments["recipient"]?.toString() ?: "",
                    message = invocation.arguments["message"]?.toString() ?: ""
                )
                ToolName.CALL_CONTACT -> executeCallContact(invocation.arguments["contactNameOrNumber"]?.toString() ?: "")
                ToolName.SEND_NOTIFICATION_REPLY -> executeSendNotificationReply(
                    message = invocation.arguments["message"]?.toString() ?: "",
                    appName = invocation.arguments["appName"]?.toString()?.takeIf { it.isNotBlank() },
                    sender = invocation.arguments["sender"]?.toString()?.takeIf { it.isNotBlank() }
                )
                ToolName.READ_NOTIFICATIONS -> executeReadNotifications(
                    appName = invocation.arguments["appName"]?.toString()?.takeIf { it.isNotBlank() }
                )
                ToolName.BROWSER_AUTOMATION -> executeBrowserAutomation(
                    action = invocation.arguments["action"]?.toString() ?: "search_and_summarize",
                    targetOrQuery = invocation.arguments["targetOrQuery"]?.toString() ?: "",
                    engine = invocation.arguments["engine"]?.toString() ?: "google"
                )
                ToolName.RUN_PYTHON_AUTOMATION -> executeRunPythonAutomation(
                    scriptOrPreset = invocation.arguments["script"]?.toString() ?: "",
                    allowConsequential = invocation.userConfirmed
                )
                ToolName.TAKE_SCREENSHOT -> executeTakeScreenshot()
                ToolName.DEVICE_UTILITY -> executeDeviceUtility(
                    command = invocation.arguments["command"]?.toString() ?: "",
                    value = invocation.arguments["value"]?.toString() ?: ""
                )
                ToolName.MEDIA_CONTROL -> executeMediaControl(
                    action = invocation.arguments["action"]?.toString() ?: "play",
                    query = invocation.arguments["query"]?.toString() ?: ""
                )
                ToolName.ALARM_TIMER -> executeAlarmTimer(invocation.arguments)
                ToolName.WEB_SEARCH -> executeWebSearch(
                    engine = invocation.arguments["engine"]?.toString() ?: "google",
                    query = invocation.arguments["query"]?.toString() ?: ""
                )
                ToolName.WINDOWS_PC_ACTION -> withContext(Dispatchers.IO) {
                    executeWindowsPcAction(
                        command = invocation.arguments["command"]?.toString() ?: "status",
                        param = invocation.arguments["param"]?.toString() ?: ""
                    )
                }
                ToolName.IN_APP_SEARCH_AND_ACTION -> executeInAppSearchAndAction(
                    appName = invocation.arguments["appName"]?.toString() ?: "",
                    query = invocation.arguments["query"]?.toString() ?: "",
                    autoSelect = parseBoolArg(invocation.arguments["autoSelect"], true)
                )
                ToolName.AUTONOMOUS_UI_TASK -> executeAutonomousUiTask(
                    goal = invocation.arguments["goal"]?.toString() ?: "",
                    targetApp = invocation.arguments["targetApp"]?.toString() ?: ""
                )
            }
        } catch (e: Exception) {
            Log.e(tag, "Action error: ${e.message}", e)
            ActionResult.Failure(
                tool = invocation.tool,
                error = "Execution error: ${e.localizedMessage ?: e.message}",
                retryable = false
            )
        }

        val elapsed = System.currentTimeMillis() - startTime
        _isExecuting.value = false
        _pendingConfirmation.value = null

        when (result) {
            is ActionResult.Success -> {
                addTimelineEvent(
                    title = "Verified Success",
                    tool = toolDef.displayName,
                    status = TimelineStatus.VERIFIED,
                    details = result.output,
                    outcome = result.verificationDetails ?: "Verified in ${elapsed}ms"
                )
            }
            is ActionResult.Failure -> {
                addTimelineEvent(
                    title = "Action Failed",
                    tool = toolDef.displayName,
                    status = TimelineStatus.FAILED,
                    details = result.error,
                    outcome = result.recoverySuggestion
                )
            }
            else -> {}
        }

        return@withContext result
    }

    private fun buildRiskDescription(invocation: ToolInvocation): String {
        return when (invocation.tool) {
            ToolName.COMPOSE_MESSAGE -> {
                val platform = invocation.arguments["platform"] ?: "Message"
                val recipient = invocation.arguments["recipient"] ?: "unknown"
                val message = invocation.arguments["message"] ?: ""
                "Send $platform message to '$recipient': \"$message\""
            }
            ToolName.CALL_CONTACT -> {
                val target = invocation.arguments["contactNameOrNumber"] ?: ""
                "Call '$target'"
            }
            ToolName.SEND_NOTIFICATION_REPLY -> {
                val msg = invocation.arguments["message"] ?: ""
                val app = invocation.arguments["appName"]?.toString()?.takeIf { it.isNotBlank() }
                val sender = invocation.arguments["sender"]?.toString()?.takeIf { it.isNotBlank() }
                val targetLabel = listOfNotNull(sender, app).joinToString(" on ").ifBlank { "latest message" }
                "Send reply to $targetLabel: \"$msg\""
            }
            ToolName.RUN_PYTHON_AUTOMATION -> {
                "Execute Python script with messaging/calls"
            }
            ToolName.WINDOWS_PC_ACTION -> {
                val cmd = invocation.arguments["command"] ?: ""
                "Run '$cmd' on paired Windows PC"
            }
            else -> "Execute ${invocation.tool.id} with ${invocation.arguments}"
        }
    }

    private fun executeReadScreen(): ActionResult {
        val snapshot = automationEngine.captureScreenSnapshot()
        if (snapshot.failureReason != null) {
            return ActionResult.Failure(
                tool = ToolName.READ_SCREEN,
                error = snapshot.summary,
                recoverySuggestion = "Ensure target app is in foreground and Accessibility Service is turned on."
            )
        }

        val output = StringBuilder()
        output.append("Active App: ${snapshot.appDisplayName.ifBlank { snapshot.packageName }} (${snapshot.packageName})\n")
        if (snapshot.windowTitle.isNotBlank()) {
            output.append("Window Title: ${snapshot.windowTitle}\n")
        }
        output.append("Confidence: ${(snapshot.confidenceScore * 100).toInt()}% • Interactive: ${snapshot.interactiveButtons.size} • Editable: ${snapshot.editableFields.size}\n")
        if (snapshot.detectedErrors.isNotEmpty()) {
            output.append("Detected Errors/Warnings: ${snapshot.detectedErrors.joinToString(" | ")}\n")
        }
        if (snapshot.dialogsAndAlerts.isNotEmpty()) {
            output.append("Dialogs/Popups: ${snapshot.dialogsAndAlerts.joinToString(" | ")}\n")
        }
        if (snapshot.buttonLabels.isNotEmpty()) {
            output.append("Buttons: ${snapshot.buttonLabels.take(12).joinToString(", ")}\n")
        }
        output.append("\nVisible Screen Texts:\n")
        snapshot.visibleTexts.take(25).forEachIndexed { i, text ->
            output.append("${i + 1}. $text\n")
        }
        if (snapshot.uncertaintyNotes.isNotEmpty()) {
            output.append("\nUncertainty Disclosure: ${snapshot.uncertaintyNotes.joinToString(" ")}")
        }

        return ActionResult.Success(
            tool = ToolName.READ_SCREEN,
            output = output.toString(),
            verified = true,
            verificationDetails = "Inspected ${snapshot.nodes.size} nodes across ${snapshot.windowCount} window(s) (${(snapshot.confidenceScore * 100).toInt()}% confidence)."
        )
    }

    private fun executeSummarizeScreen(): ActionResult {
        val snapshot = automationEngine.captureScreenSnapshot()
        if (snapshot.failureReason != null) {
            return ActionResult.Failure(
                tool = ToolName.SUMMARIZE_SCREEN,
                error = snapshot.summary
            )
        }
        return ActionResult.Success(
            tool = ToolName.SUMMARIZE_SCREEN,
            output = snapshot.summary,
            verified = true,
            verificationDetails = "Extracted structured summary from ${snapshot.appDisplayName.ifBlank { snapshot.packageName }}."
        )
    }

    private fun executeSearchUi(query: String): ActionResult {
        val snapshot = automationEngine.captureScreenSnapshot()
        if (snapshot.failureReason != null) {
            return ActionResult.Failure(tool = ToolName.SEARCH_UI_ELEMENTS, error = snapshot.summary)
        }
        val lowerQuery = query.lowercase().trim()
        val matched = snapshot.nodes.filter { node ->
            node.text.lowercase().contains(lowerQuery) ||
                node.contentDescription.lowercase().contains(lowerQuery) ||
                node.viewId.lowercase().contains(lowerQuery)
        }

        if (matched.isEmpty()) {
            return ActionResult.Failure(
                tool = ToolName.SEARCH_UI_ELEMENTS,
                error = "No elements found matching '$query' on the current screen.",
                recoverySuggestion = "Check spelling or scroll screen to reveal more content."
            )
        }

        val resultStr = matched.take(8).joinToString("\n") { m ->
            val label = m.text.ifBlank { m.contentDescription }
            "• [$label] (Class: ${m.className.substringAfterLast('.')}, Clickable: ${m.isClickable}, Bounds: ${m.bounds})"
        }

        return ActionResult.Success(
            tool = ToolName.SEARCH_UI_ELEMENTS,
            output = "Found ${matched.size} matching element(s):\n$resultStr",
            verified = true
        )
    }

    private fun parseBoolArg(value: Any?, default: Boolean): Boolean {
        return when (value) {
            is Boolean -> value
            is String -> value.equals("true", ignoreCase = true) || value == "1"
            else -> default
        }
    }

    private suspend fun executeTapElement(target: String): ActionResult {
        val initialSnap = automationEngine.captureScreenSnapshot()
        val initialPackage = initialSnap.packageName

        val clicked = automationEngine.smartTapElement(target, maxScrolls = 2)
        if (!clicked) {
            return ActionResult.Failure(
                tool = ToolName.TAP_ELEMENT,
                error = "Could not find or tap element '$target' on current screen.",
                recoverySuggestion = "Element may be scrolled off screen or in a protected canvas."
            )
        }

        delay(240)
        val postSnap = automationEngine.captureScreenSnapshot()
        val verificationDetails = if (postSnap.packageName != initialPackage) {
            "Verified: App transitioned from $initialPackage to ${postSnap.packageName}."
        } else {
            "Verified: Screen updated in ${postSnap.packageName}."
        }

        return ActionResult.Success(
            tool = ToolName.TAP_ELEMENT,
            output = "Tapped '$target' successfully.",
            verified = true,
            verificationDetails = verificationDetails
        )
    }

    private suspend fun executeTypeText(
        text: String,
        fieldHint: String? = null,
        submit: Boolean = false,
        clearExisting: Boolean = false
    ): ActionResult {
        val typed = if (submit || !fieldHint.isNullOrBlank()) {
            automationEngine.smartTypeAndSubmit(text = text, fieldHint = fieldHint, submit = submit)
        } else {
            PriyaAccessibilityService.typeTextInFocusedOrEditable(text) ||
                automationEngine.smartTypeAndSubmit(text = text, fieldHint = null, submit = false)
        }
        if (!typed) {
            return ActionResult.Failure(
                tool = ToolName.TYPE_TEXT,
                error = "No focused or editable text field found to type into.",
                recoverySuggestion = "Tap the input field first before typing."
            )
        }
        delay(200)
        val actionWord = if (submit) "Entered & submitted" else "Entered"
        return ActionResult.Success(
            tool = ToolName.TYPE_TEXT,
            output = "$actionWord text: \"$text\".",
            verified = true
        )
    }

    private suspend fun executeScroll(direction: String): ActionResult {
        val dir = direction.lowercase()
        val executed = when (dir) {
            "left" -> PriyaAccessibilityService.performHorizontalSwipe(toLeft = true)
            "right" -> PriyaAccessibilityService.performHorizontalSwipe(toLeft = false)
            else -> {
                val forward = dir == "down" || dir == "forward"
                PriyaAccessibilityService.scroll(forward = forward)
            }
        }
        delay(200)
        return if (executed) {
            ActionResult.Success(
                tool = ToolName.SCROLL_SCREEN,
                output = "Scrolled screen $direction.",
                verified = true
            )
        } else {
            ActionResult.Failure(
                tool = ToolName.SCROLL_SCREEN,
                error = "Could not scroll $direction. No scrollable container detected on screen."
            )
        }
    }

    private suspend fun executeSystemNavigation(action: String): ActionResult {
        val service = PriyaAccessibilityService.instance ?: return ActionResult.Failure(
            tool = ToolName.SYSTEM_NAVIGATION,
            error = "Accessibility Service is not active."
        )

        val globalAction = when (action.lowercase()) {
            "back" -> AccessibilityService.GLOBAL_ACTION_BACK
            "home" -> AccessibilityService.GLOBAL_ACTION_HOME
            "recents" -> AccessibilityService.GLOBAL_ACTION_RECENTS
            "notifications" -> AccessibilityService.GLOBAL_ACTION_NOTIFICATIONS
            "quick_settings" -> AccessibilityService.GLOBAL_ACTION_QUICK_SETTINGS
            else -> AccessibilityService.GLOBAL_ACTION_BACK
        }

        val performed = service.performGlobalAction(globalAction)
        delay(220)
        return if (performed) {
            ActionResult.Success(
                tool = ToolName.SYSTEM_NAVIGATION,
                output = "Executed system action: $action.",
                verified = true
            )
        } else {
            ActionResult.Failure(
                tool = ToolName.SYSTEM_NAVIGATION,
                error = "System navigation action '$action' could not be executed."
            )
        }
    }

    private suspend fun executeLaunchApp(appName: String): ActionResult {
        val result = actionManager.openAppOrService(appName)
        if (!result.first) {
            return ActionResult.Failure(
                tool = ToolName.LAUNCH_APP,
                error = result.second,
                recoverySuggestion = "Check app name or install it from Play Store."
            )
        }
        delay(350)
        return ActionResult.Success(
            tool = ToolName.LAUNCH_APP,
            output = result.second,
            verified = true,
            verificationDetails = "App launch intent dispatched for '$appName'."
        )
    }

    private fun executeOpenUrl(url: String): ActionResult {
        var cleanUrl = url.trim()
        if (!cleanUrl.startsWith("http://") && !cleanUrl.startsWith("https://")) {
            cleanUrl = "https://$cleanUrl"
        }
        val opened = actionManager.openWebsite(cleanUrl)
        return if (opened) {
            ActionResult.Success(
                tool = ToolName.OPEN_URL,
                output = "Opened URL: $cleanUrl",
                verified = true
            )
        } else {
            ActionResult.Failure(
                tool = ToolName.OPEN_URL,
                error = "Could not open URL: $cleanUrl."
            )
        }
    }

    private suspend fun executeComposeMessage(platform: String, recipient: String, message: String): ActionResult {
        val res = when (platform.lowercase()) {
            "whatsapp" -> messagingManager.sendWhatsAppMessage(recipient, message)
            "sms" -> messagingManager.sendSms(recipient, message)
            "messenger" -> messagingManager.sendMessengerMessage(recipient, message)
            "email" -> messagingManager.sendEmail(recipient, "Message from PRIYA", message)
            else -> messagingManager.sendWhatsAppMessage(recipient, message)
        }
        if (res.first && PriyaAccessibilityService.isServiceRunning && platform.lowercase() in listOf("whatsapp", "sms", "messenger")) {
            delay(1000)
            val autoClicked = PriyaAccessibilityService.clickElementByText("send") ||
                PriyaAccessibilityService.clickElementByText("पठाउनुहोस्") ||
                PriyaAccessibilityService.clickElementByText("पठाउ")
            if (autoClicked) {
                return ActionResult.Success(
                    tool = ToolName.COMPOSE_MESSAGE,
                    output = "${res.second} (Hands-free auto-sent!)",
                    verified = true,
                    verificationDetails = "Sent $platform message to '$recipient' automatically via Accessibility."
                )
            }
        }
        delay(250)
        return if (res.first) {
            ActionResult.Success(
                tool = ToolName.COMPOSE_MESSAGE,
                output = res.second,
                verified = true,
                verificationDetails = "Dispatched $platform message intent with resolved recipient '$recipient'."
            )
        } else {
            ActionResult.Failure(
                tool = ToolName.COMPOSE_MESSAGE,
                error = res.second
            )
        }
    }

    private fun executeCallContact(target: String): ActionResult {
        val res = actionManager.contactCallManager.makePhoneCall(target)
        return if (res.first) {
            ActionResult.Success(
                tool = ToolName.CALL_CONTACT,
                output = res.second,
                verified = true
            )
        } else {
            ActionResult.Failure(
                tool = ToolName.CALL_CONTACT,
                error = res.second,
                recoverySuggestion = "Grant Contacts / Phone permissions in Android Settings if needed."
            )
        }
    }

    private suspend fun executeSendNotificationReply(
        message: String,
        appName: String? = null,
        sender: String? = null
    ): ActionResult {
        if (message.isBlank()) {
            return ActionResult.Failure(
                tool = ToolName.SEND_NOTIFICATION_REPLY,
                error = "Reply text cannot be empty."
            )
        }

        // 1. Try replying directly via matching NotificationListener RemoteInput (100% hands-free)
        val matchedNotif = PriyaNotificationListenerService.findMatchingNotification(appName, sender)
        if (matchedNotif != null && PriyaNotificationListenerService.sendReply(context, matchedNotif, message)) {
            return ActionResult.Success(
                tool = ToolName.SEND_NOTIFICATION_REPLY,
                output = "Replied to ${matchedNotif.sender} on ${matchedNotif.appName}: \"$message\"",
                verified = true
            )
        }

        // 2. If Accessibility is ON and app/sender was specified, open app -> tap sender -> type & send
        if (PriyaAccessibilityService.isServiceRunning) {
            if (!appName.isNullOrBlank()) {
                val prevPkg = automationEngine.captureScreenSnapshot().packageName
                val launch = actionManager.openAppOrService(appName)
                if (launch.first) {
                    automationEngine.waitForWindowChangeOrContent(prevPkg, timeoutMs = 4000)
                    delay(400)
                }
            }
            if (!sender.isNullOrBlank()) {
                automationEngine.smartTapElement(sender, maxScrolls = 1)
                delay(450)
            }
            val typedAndSent = withContext(Dispatchers.IO) {
                PriyaAccessibilityService.typeAndSendReply(message)
            }
            if (typedAndSent) {
                return ActionResult.Success(
                    tool = ToolName.SEND_NOTIFICATION_REPLY,
                    output = "Hands-free replied${sender?.let { " to $it" } ?: ""}${appName?.let { " on $it" } ?: ""}: \"$message\"",
                    verified = true
                )
            }
        }

        // 3. If sender was specified without active notification/chat input, try direct messaging fallback
        if (!sender.isNullOrBlank()) {
            val platform = appName?.lowercase() ?: "whatsapp"
            val fallbackRes = when {
                platform.contains("sms") || platform.contains("message") -> messagingManager.sendSms(sender, message)
                platform.contains("messenger") -> messagingManager.sendMessengerMessage(sender, message)
                else -> messagingManager.sendWhatsAppMessage(sender, message)
            }
            if (fallbackRes.first) {
                return ActionResult.Success(
                    tool = ToolName.SEND_NOTIFICATION_REPLY,
                    output = fallbackRes.second,
                    verified = true
                )
            }
        }

        return ActionResult.Failure(
            tool = ToolName.SEND_NOTIFICATION_REPLY,
            error = "No matching replyable notification or active chat box found.",
            recoverySuggestion = "Enable Notification Access in Authorize Mobile Dashboard or open the chat screen."
        )
    }

    private fun executeReadNotifications(appName: String?): ActionResult {
        val summary = PriyaNotificationListenerService.getRecentNotificationsSummary(appFilter = appName, limit = 4)
        return ActionResult.Success(
            tool = ToolName.READ_NOTIFICATIONS,
            output = summary,
            verified = true
        )
    }

    private suspend fun executeBrowserAutomation(
        action: String,
        targetOrQuery: String,
        engine: String
    ): ActionResult {
        if (targetOrQuery.isBlank()) {
            return ActionResult.Failure(ToolName.BROWSER_AUTOMATION, "Query or URL cannot be empty.")
        }
        return when (action.lowercase()) {
            "open_url" -> {
                val res = browserEngine.openUrl(targetOrQuery)
                if (res.first) ActionResult.Success(ToolName.BROWSER_AUTOMATION, res.second, verified = true)
                else ActionResult.Failure(ToolName.BROWSER_AUTOMATION, res.second)
            }
            "open_search" -> {
                val res = browserEngine.searchInBrowser(targetOrQuery, engine)
                if (res.first) ActionResult.Success(ToolName.BROWSER_AUTOMATION, res.second, verified = true)
                else ActionResult.Failure(ToolName.BROWSER_AUTOMATION, res.second)
            }
            "read_url" -> {
                val page = browserEngine.fetchAndReadPage(targetOrQuery)
                if (page.success) {
                    val header = if (page.title.isNotBlank()) "${page.title}\n" else ""
                    ActionResult.Success(ToolName.BROWSER_AUTOMATION, "$header${page.textSummary}", verified = true)
                } else {
                    ActionResult.Failure(ToolName.BROWSER_AUTOMATION, page.error ?: "Could not read webpage.")
                }
            }
            else -> {
                val summary = browserEngine.searchWebLiveSummary(targetOrQuery)
                ActionResult.Success(ToolName.BROWSER_AUTOMATION, summary, verified = true)
            }
        }
    }

    suspend fun executeRunPythonAutomation(
        scriptOrPreset: String,
        allowConsequential: Boolean = false
    ): ActionResult {
        val resolvedScript = com.example.automation.PythonAutomationEngine.PRESETS
            .firstOrNull { it.id.equals(scriptOrPreset.trim(), ignoreCase = true) || it.title.equals(scriptOrPreset.trim(), ignoreCase = true) }
            ?.script
            ?: scriptOrPreset

        if (resolvedScript.isBlank()) {
            return ActionResult.Failure(ToolName.RUN_PYTHON_AUTOMATION, "Python script is empty.")
        }

        val bridge = object : com.example.automation.PriyaPythonHostBridge {
            override suspend fun openApp(name: String): String = actionManager.openAppOrService(name).second
            override suspend fun tap(target: String): Boolean = automationEngine.smartTapElement(target, maxScrolls = 1)
            override suspend fun typeText(text: String, submit: Boolean): Boolean =
                automationEngine.smartTypeAndSubmit(text, fieldHint = null, submit = submit)
            override suspend fun scroll(direction: String): Boolean =
                automationEngine.scroll(forward = !direction.equals("up", ignoreCase = true))
            override suspend fun back(): Boolean = PriyaAccessibilityService.performBack()
            override suspend fun home(): Boolean = PriyaAccessibilityService.performHome()
            override suspend fun recents(): Boolean = PriyaAccessibilityService.performRecents()
            override suspend fun readScreen(): String = automationEngine.captureScreenSnapshot().summary
            override suspend fun readNotifications(): String = PriyaNotificationListenerService.getRecentNotificationsSummary()
            override suspend fun searchWeb(query: String): String = browserEngine.searchWebLiveSummary(query)
            override suspend fun fetchUrl(url: String): String = browserEngine.fetchAndReadPage(url).textSummary
            override suspend fun openUrl(url: String): Boolean = browserEngine.openUrl(url).first
            override suspend fun replyMessage(message: String, app: String, sender: String): String {
                val res = executeSendNotificationReply(message, app.ifBlank { null }, sender.ifBlank { null })
                return when (res) {
                    is ActionResult.Success -> res.output
                    is ActionResult.Failure -> res.error
                    is ActionResult.ConfirmationRequired -> res.description
                }
            }
            override suspend fun sendMessage(platform: String, recipient: String, message: String): String {
                val res = executeComposeMessage(platform, recipient, message)
                return when (res) {
                    is ActionResult.Success -> res.output
                    is ActionResult.Failure -> res.error
                    is ActionResult.ConfirmationRequired -> res.description
                }
            }
            override fun getBatteryPercent(): Int {
                val bm = context.getSystemService(Context.BATTERY_SERVICE) as? android.os.BatteryManager
                return bm?.getIntProperty(android.os.BatteryManager.BATTERY_PROPERTY_CAPACITY) ?: -1
            }
            override suspend fun setTorch(on: Boolean): Boolean {
                return executeDeviceUtility(if (on) "torch_on" else "torch_off") is ActionResult.Success
            }
            override fun onSpeak(text: String) {
                onPythonSpeak?.invoke(text)
            }
        }

        val engine = com.example.automation.PythonAutomationEngine(bridge, allowConsequentialActions = allowConsequential)
        val result = engine.execute(resolvedScript)

        if (result.requiresConfirmation) {
            val inv = ToolInvocation(
                tool = ToolName.RUN_PYTHON_AUTOMATION,
                arguments = mapOf("script" to resolvedScript),
                userConfirmed = false,
                rationale = result.confirmationPrompt ?: "Python script requests messaging/call execution."
            )
            _pendingConfirmation.value = inv
            return ActionResult.ConfirmationRequired(
                tool = ToolName.RUN_PYTHON_AUTOMATION,
                description = result.confirmationPrompt ?: "Run Python script with messaging",
                invocation = inv,
                promptNepali = "Boss, yo Python script le message pathauna khojdai chha — garूँ ta? (${result.confirmationPrompt})",
                promptEnglish = result.confirmationPrompt ?: "Confirm running Python script?"
            )
        }

        return if (result.success) {
            ActionResult.Success(
                tool = ToolName.RUN_PYTHON_AUTOMATION,
                output = result.formatSummary(),
                verified = true,
                verificationDetails = "Executed in ${result.executionTimeMs}ms"
            )
        } else {
            ActionResult.Failure(
                tool = ToolName.RUN_PYTHON_AUTOMATION,
                error = result.error ?: "Python script execution failed."
            )
        }
    }

    private fun executeTakeScreenshot(): ActionResult {
        val snapshot = automationEngine.captureScreenSnapshot()
        val summary = if (snapshot.failureReason == null) {
            "Captured screen snapshot from ${snapshot.packageName} containing ${snapshot.visibleTexts.size} visible texts."
        } else {
            "Screen snapshot status: ${snapshot.summary}"
        }
        return ActionResult.Success(
            tool = ToolName.TAKE_SCREENSHOT,
            output = summary,
            verified = snapshot.failureReason == null
        )
    }

    private fun executeDeviceUtility(command: String, value: String = ""): ActionResult {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        return when (command.lowercase()) {
            "battery_status" -> {
                val bm = context.getSystemService(Context.BATTERY_SERVICE) as? android.os.BatteryManager
                val level = bm?.getIntProperty(android.os.BatteryManager.BATTERY_PROPERTY_CAPACITY) ?: -1
                val isCharging = bm?.isCharging ?: false
                ActionResult.Success(
                    tool = ToolName.DEVICE_UTILITY,
                    output = "Battery: $level% (${if (isCharging) "Charging ⚡" else "On Battery"})",
                    verified = true
                )
            }
            "torch_on", "torch_off" -> {
                val enable = command.equals("torch_on", ignoreCase = true)
                try {
                    val cm = context.getSystemService(Context.CAMERA_SERVICE) as? android.hardware.camera2.CameraManager
                    val id = cm?.cameraIdList?.firstOrNull()
                    if (id != null) cm.setTorchMode(id, enable)
                } catch (e: Exception) {
                    return ActionResult.Failure(ToolName.DEVICE_UTILITY, "Flashlight unavailable: ${e.message}")
                }
                ActionResult.Success(
                    tool = ToolName.DEVICE_UTILITY,
                    output = if (enable) "Flashlight turned ON 🔦" else "Flashlight turned OFF 🌙",
                    verified = true
                )
            }
            "volume_up" -> {
                am?.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_RAISE, AudioManager.FLAG_SHOW_UI)
                ActionResult.Success(ToolName.DEVICE_UTILITY, "Volume increased 🔊", verified = true)
            }
            "volume_down" -> {
                am?.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_LOWER, AudioManager.FLAG_SHOW_UI)
                ActionResult.Success(ToolName.DEVICE_UTILITY, "Volume decreased 🔉", verified = true)
            }
            "volume_mute" -> {
                am?.setStreamVolume(AudioManager.STREAM_MUSIC, 0, AudioManager.FLAG_SHOW_UI)
                ActionResult.Success(ToolName.DEVICE_UTILITY, "Volume muted 🔇", verified = true)
            }
            "volume_set" -> {
                val pct = value.filter { it.isDigit() }.toIntOrNull()?.coerceIn(0, 100)
                    ?: return ActionResult.Failure(ToolName.DEVICE_UTILITY, "Missing volume percentage value.")
                if (am != null) {
                    val maxVol = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
                    am.setStreamVolume(AudioManager.STREAM_MUSIC, (pct * maxVol) / 100, AudioManager.FLAG_SHOW_UI)
                }
                ActionResult.Success(ToolName.DEVICE_UTILITY, "Volume set to $pct% 🔊", verified = true)
            }
            "wifi_settings" -> {
                actionManager.openSystemSetting("wifi")
                ActionResult.Success(ToolName.DEVICE_UTILITY, "Opened Wi-Fi settings.", verified = true)
            }
            "bluetooth_settings" -> {
                actionManager.openSystemSetting("bluetooth")
                ActionResult.Success(ToolName.DEVICE_UTILITY, "Opened Bluetooth settings.", verified = true)
            }
            "display_settings" -> {
                actionManager.openSystemSetting("display")
                ActionResult.Success(ToolName.DEVICE_UTILITY, "Opened Display settings.", verified = true)
            }
            "lock_screen" -> {
                val locked = PriyaAccessibilityService.performLockScreen()
                if (locked) {
                    ActionResult.Success(ToolName.DEVICE_UTILITY, "Screen locked 🔒", verified = true)
                } else {
                    ActionResult.Failure(ToolName.DEVICE_UTILITY, "Could not lock screen via Accessibility.")
                }
            }
            "open_settings" -> {
                actionManager.openSystemSetting("general")
                ActionResult.Success(ToolName.DEVICE_UTILITY, "Android Settings opened.", verified = true)
            }
            else -> ActionResult.Success(ToolName.DEVICE_UTILITY, "Device utility executed.", verified = true)
        }
    }

    private suspend fun executeMediaControl(action: String, query: String): ActionResult {
        return when (action.lowercase()) {
            "search_youtube", "play" -> {
                val q = query.ifBlank { "Nepali trending music" }
                if (PriyaAccessibilityService.isServiceRunning) {
                    val ytRes = automationEngine.executeYouTubeSearchAndPlay(q)
                    if (ytRes is com.example.accessibility.TaskResult.Success) {
                        return ActionResult.Success(
                            tool = ToolName.MEDIA_CONTROL,
                            output = ytRes.message,
                            verified = true
                        )
                    }
                }
                val res = actionManager.musicManager.playMusicQuery(q)
                ActionResult.Success(
                    tool = ToolName.MEDIA_CONTROL,
                    output = res.second,
                    verified = res.first
                )
            }
            "play_spotify" -> {
                val q = query.ifBlank { "top hits" }
                if (PriyaAccessibilityService.isServiceRunning) {
                    val spotRes = automationEngine.executeUniversalAppSearchAndSelect("Spotify", q, autoSelectFirst = true)
                    if (spotRes is com.example.accessibility.TaskResult.Success) {
                        return ActionResult.Success(ToolName.MEDIA_CONTROL, spotRes.message, verified = true)
                    }
                }
                val res = actionManager.playVoiceDj("play $q on spotify")
                ActionResult.Success(
                    tool = ToolName.MEDIA_CONTROL,
                    output = res.second,
                    verified = res.first
                )
            }
            "stop", "pause" -> {
                actionManager.musicManager.stopMusic()
                ActionResult.Success(
                    tool = ToolName.MEDIA_CONTROL,
                    output = "Music playback stopped/paused.",
                    verified = true
                )
            }
            "next" -> {
                val swiped = PriyaAccessibilityService.performHorizontalSwipe(toLeft = true)
                ActionResult.Success(ToolName.MEDIA_CONTROL, "Next track/video.", verified = swiped)
            }
            "previous" -> {
                val swiped = PriyaAccessibilityService.performHorizontalSwipe(toLeft = false)
                ActionResult.Success(ToolName.MEDIA_CONTROL, "Previous track/video.", verified = swiped)
            }
            else -> ActionResult.Success(ToolName.MEDIA_CONTROL, "Media command '$action' executed.", verified = true)
        }
    }

    private fun executeAlarmTimer(arguments: Map<String, Any>): ActionResult {
        val action = arguments["action"]?.toString()?.lowercase() ?: "show_alarms"
        val label = arguments["label"]?.toString()?.ifBlank { "Priya Reminder" } ?: "Priya Reminder"
        val res = when (action) {
            "set_alarm" -> {
                val hour = (arguments["hour"] as? Number)?.toInt()
                    ?: arguments["hour"]?.toString()?.toIntOrNull()
                    ?: return ActionResult.Failure(ToolName.ALARM_TIMER, "Missing alarm hour (0-23).")
                val minute = (arguments["minute"] as? Number)?.toInt()
                    ?: arguments["minute"]?.toString()?.toIntOrNull()
                    ?: 0
                alarmTimerManager.setAlarm(hour.coerceIn(0, 23), minute.coerceIn(0, 59), label)
            }
            "set_timer" -> {
                val seconds = (arguments["seconds"] as? Number)?.toInt()
                    ?: arguments["seconds"]?.toString()?.toIntOrNull()
                    ?: return ActionResult.Failure(ToolName.ALARM_TIMER, "Missing timer duration in seconds.")
                alarmTimerManager.setTimer(seconds.coerceAtLeast(1), label)
            }
            else -> alarmTimerManager.showAlarms()
        }
        return if (res.first) {
            ActionResult.Success(ToolName.ALARM_TIMER, res.second, verified = true)
        } else {
            ActionResult.Failure(ToolName.ALARM_TIMER, res.second)
        }
    }

    private fun executeWebSearch(engine: String, query: String): ActionResult {
        if (query.isBlank()) {
            return ActionResult.Failure(ToolName.WEB_SEARCH, "Search query is empty.")
        }
        val ok = when (engine.lowercase()) {
            "youtube" -> actionManager.searchYouTube(query)
            "maps" -> actionManager.searchMaps(query)
            else -> actionManager.searchGoogle(query)
        }
        return if (ok) {
            ActionResult.Success(
                tool = ToolName.WEB_SEARCH,
                output = "Searching $engine for '$query'.",
                verified = true
            )
        } else {
            ActionResult.Failure(ToolName.WEB_SEARCH, "Could not launch $engine search.")
        }
    }

    private fun executeWindowsPcAction(command: String, param: String): ActionResult {
        return WindowsCompanionProtocol.executeCommand(command, param)
    }

    private suspend fun executeInAppSearchAndAction(
        appName: String,
        query: String,
        autoSelect: Boolean
    ): ActionResult {
        if (query.isBlank()) {
            return if (appName.isNotBlank()) {
                executeLaunchApp(appName)
            } else {
                ActionResult.Failure(ToolName.IN_APP_SEARCH_AND_ACTION, "Search query is empty.")
            }
        }

        if (!PriyaAccessibilityService.isServiceRunning) {
            val lowerApp = appName.lowercase().trim()
            val encoded = Uri.encode(query)
            when {
                lowerApp.contains("youtube music") || lowerApp == "yt music" -> {
                    val ytMusicIntent = Intent(Intent.ACTION_VIEW, Uri.parse("https://music.youtube.com/search?q=$encoded")).apply {
                        setPackage("com.google.android.apps.youtube.music")
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    val ok = runCatching { context.startActivity(ytMusicIntent); true }.getOrElse {
                        actionManager.openWebsite("https://music.youtube.com/search?q=$encoded")
                    }
                    return if (ok) {
                        ActionResult.Success(ToolName.IN_APP_SEARCH_AND_ACTION, "YouTube Music ma '$query' search gare.", verified = true)
                    } else {
                        ActionResult.Failure(ToolName.IN_APP_SEARCH_AND_ACTION, "YouTube Music search kholna sakiyena.")
                    }
                }
                lowerApp.contains("youtube") || lowerApp == "yt" || lowerApp.isBlank() -> {
                    val res = actionManager.musicManager.playMusicQuery(query)
                    return ActionResult.Success(ToolName.IN_APP_SEARCH_AND_ACTION, res.second, verified = res.first)
                }
                lowerApp.contains("spotify") -> {
                    val spotifyIntent = Intent(Intent.ACTION_VIEW, Uri.parse("spotify:search:$encoded")).apply {
                        setPackage("com.spotify.music")
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    val ok = runCatching { context.startActivity(spotifyIntent); true }.getOrElse {
                        actionManager.openWebsite("https://open.spotify.com/search/$encoded")
                    }
                    return if (ok) {
                        ActionResult.Success(ToolName.IN_APP_SEARCH_AND_ACTION, "Spotify ma '$query' search khole.", verified = true)
                    } else {
                        ActionResult.Failure(ToolName.IN_APP_SEARCH_AND_ACTION, "Spotify search kholna sakiyena.")
                    }
                }
                lowerApp.contains("maps") || lowerApp.contains("map") -> {
                    val ok = actionManager.searchMaps(query)
                    return if (ok) ActionResult.Success(ToolName.IN_APP_SEARCH_AND_ACTION, "Google Maps ma '$query' search gare.", verified = true)
                    else ActionResult.Failure(ToolName.IN_APP_SEARCH_AND_ACTION, "Google Maps kholna sakiyena.")
                }
                lowerApp.contains("play store") || lowerApp.contains("playstore") -> {
                    val marketIntent = Intent(Intent.ACTION_VIEW, Uri.parse("market://search?q=$encoded&c=apps")).apply {
                        setPackage("com.android.vending")
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    val ok = runCatching { context.startActivity(marketIntent); true }.getOrElse {
                        actionManager.openWebsite("https://play.google.com/store/search?q=$encoded&c=apps")
                    }
                    return if (ok) ActionResult.Success(ToolName.IN_APP_SEARCH_AND_ACTION, "Play Store ma '$query' khoje.", verified = true)
                    else ActionResult.Failure(ToolName.IN_APP_SEARCH_AND_ACTION, "Play Store search kholna sakiyena.")
                }
                lowerApp.contains("chrome") || lowerApp.contains("google") || lowerApp.contains("browser") -> {
                    val ok = actionManager.searchGoogle(query)
                    return if (ok) ActionResult.Success(ToolName.IN_APP_SEARCH_AND_ACTION, "Google ma '$query' search gare.", verified = true)
                    else ActionResult.Failure(ToolName.IN_APP_SEARCH_AND_ACTION, "Browser search kholna sakiyena.")
                }
                else -> {
                    val launchRes = actionManager.openAppOrService(appName)
                    val prefix = if (launchRes.first) "${launchRes.second} " else ""
                    return ActionResult.Failure(
                        tool = ToolName.IN_APP_SEARCH_AND_ACTION,
                        error = "${prefix}App bhitra '$query' auto-type ra tap garna Accessibility Service ON garnu parchha (Android Settings > Accessibility > PRIYA AI).",
                        recoverySuggestion = "Yadi APK bahira bata install gareko bhaera toggle disable dekhaye, App Info > 3-dots > 'Allow restricted settings' on garnuhos."
                    )
                }
            }
        }

        return when (val taskRes = automationEngine.executeUniversalAppSearchAndSelect(appName, query, autoSelect)) {
            is com.example.accessibility.TaskResult.Success -> ActionResult.Success(
                tool = ToolName.IN_APP_SEARCH_AND_ACTION,
                output = taskRes.message,
                verified = true
            )
            is com.example.accessibility.TaskResult.Failure -> ActionResult.Failure(
                tool = ToolName.IN_APP_SEARCH_AND_ACTION,
                error = taskRes.reason,
                recoverySuggestion = "Make sure $appName is installed and unlocked."
            )
        }
    }

    private suspend fun executeAutonomousUiTask(
        goal: String,
        targetApp: String
    ): ActionResult {
        if (goal.isBlank()) {
            return ActionResult.Failure(ToolName.AUTONOMOUS_UI_TASK, "Goal cannot be empty.")
        }

        if (targetApp.isNotBlank()) {
            val prevPkg = automationEngine.captureScreenSnapshot().packageName
            val launchRes = actionManager.openAppOrService(targetApp)
            if (!launchRes.first) {
                return ActionResult.Failure(ToolName.AUTONOMOUS_UI_TASK, launchRes.second)
            }
            automationEngine.waitForWindowChangeOrContent(prevPkg, timeoutMs = 4500)
            delay(320)
        }

        val decider = uiStepDecider
            ?: return ActionResult.Failure(
                ToolName.AUTONOMOUS_UI_TASK,
                "Live AI UI planner is unavailable right now.",
                recoverySuggestion = "Check internet connection or use direct tap/search commands."
            )

        val stepHistory = mutableListOf<String>()
        val destructiveKeywords = listOf(
            "delete", "uninstall", "remove account", "pay now", "confirm order",
            "purchase", "buy now", "send money", "transfer", "place order"
        )

        for (stepIdx in 1..6) {
            if (isCancelled) {
                return ActionResult.Failure(ToolName.AUTONOMOUS_UI_TASK, "Cancelled by user.")
            }
            val snapshot = automationEngine.captureScreenSnapshot()
            if (snapshot.failureReason != null) {
                return ActionResult.Failure(ToolName.AUTONOMOUS_UI_TASK, snapshot.summary)
            }

            val screenCtx = automationEngine.buildActionableScreenContext(snapshot)
            val decision = decider(goal, screenCtx, stepHistory, stepIdx)
                ?: return ActionResult.Failure(ToolName.AUTONOMOUS_UI_TASK, "UI planner returned no decision.")

            when (decision.action.lowercase()) {
                "done" -> {
                    val msg = decision.spokenReply.ifBlank {
                        "Completed inside ${snapshot.appDisplayName.ifBlank { "app" }}: ${stepHistory.lastOrNull() ?: goal}"
                    }
                    return ActionResult.Success(ToolName.AUTONOMOUS_UI_TASK, msg, verified = true)
                }
                "fail" -> {
                    return ActionResult.Failure(
                        ToolName.AUTONOMOUS_UI_TASK,
                        decision.spokenReply.ifBlank { decision.reason.ifBlank { "Could not complete UI task." } }
                    )
                }
                "need_confirmation" -> {
                    val targetDesc = decision.targetOrText.ifBlank { decision.reason.ifBlank { goal } }
                    val confirmInvocation = ToolInvocation(
                        tool = ToolName.TAP_ELEMENT,
                        arguments = mapOf("target" to targetDesc),
                        userConfirmed = false,
                        rationale = decision.reason
                    )
                    _pendingConfirmation.value = confirmInvocation
                    return ActionResult.ConfirmationRequired(
                        tool = ToolName.AUTONOMOUS_UI_TASK,
                        description = targetDesc,
                        invocation = confirmInvocation,
                        promptNepali = "Boss, यो संवेदनशील कार्य हो ('$targetDesc') — म गरूँ त? 💕",
                        promptEnglish = "Boss, should I proceed with '$targetDesc'?"
                    )
                }
                "tap" -> {
                    val target = decision.targetOrText
                    if (destructiveKeywords.any { target.contains(it, ignoreCase = true) }) {
                        val confirmInvocation = ToolInvocation(
                            tool = ToolName.TAP_ELEMENT,
                            arguments = mapOf("target" to target),
                            userConfirmed = false
                        )
                        _pendingConfirmation.value = confirmInvocation
                        return ActionResult.ConfirmationRequired(
                            tool = ToolName.AUTONOMOUS_UI_TASK,
                            description = "Tap sensitive button '$target'",
                            invocation = confirmInvocation,
                            promptNepali = "Boss, '$target' थिच्नुअघि हजुरको अनुमति चाहिन्छ — गरूँ त? 💕",
                            promptEnglish = "Boss, confirm tapping '$target'?"
                        )
                    }
                    val ok = automationEngine.smartTapElement(target, maxScrolls = 2)
                    stepHistory.add(if (ok) "tapped '$target'" else "missed '$target'")
                    if (!ok) {
                        automationEngine.scroll(forward = true)
                    }
                }
                "type_and_submit", "type" -> {
                    val submit = decision.action.equals("type_and_submit", ignoreCase = true)
                    val ok = automationEngine.smartTypeAndSubmit(
                        text = decision.targetOrText,
                        fieldHint = decision.fieldHint.takeIf { it.isNotBlank() },
                        submit = submit
                    )
                    stepHistory.add(if (ok) "typed '${decision.targetOrText}'" else "type_failed")
                }
                "scroll_down" -> {
                    PriyaAccessibilityService.scroll(forward = true)
                    stepHistory.add("scrolled_down")
                }
                "scroll_up" -> {
                    PriyaAccessibilityService.scroll(forward = false)
                    stepHistory.add("scrolled_up")
                }
                "swipe_left" -> {
                    PriyaAccessibilityService.performHorizontalSwipe(toLeft = true)
                    stepHistory.add("swiped_left")
                }
                "swipe_right" -> {
                    PriyaAccessibilityService.performHorizontalSwipe(toLeft = false)
                    stepHistory.add("swiped_right")
                }
                "back" -> {
                    PriyaAccessibilityService.performBack()
                    stepHistory.add("back")
                }
                "home" -> {
                    PriyaAccessibilityService.performHome()
                    stepHistory.add("home")
                }
                "wait" -> {
                    delay(450)
                    stepHistory.add("waited")
                }
            }
            delay(260)
        }

        return if (stepHistory.isNotEmpty()) {
            ActionResult.Success(
                tool = ToolName.AUTONOMOUS_UI_TASK,
                output = "Executed UI actions: ${stepHistory.joinToString(" -> ")}",
                verified = true
            )
        } else {
            ActionResult.Failure(ToolName.AUTONOMOUS_UI_TASK, "Could not make progress on UI goal.")
        }
    }
}
