package com.example.accessibility

import android.accessibilityservice.GestureDescription
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Path
import android.graphics.Rect
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.util.Log
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class AccessibleNodeInfo(
    val packageName: String,
    val className: String,
    val text: String,
    val contentDescription: String,
    val viewId: String,
    val isClickable: Boolean,
    val isLongClickable: Boolean,
    val isEditable: Boolean,
    val isScrollable: Boolean,
    val isEnabled: Boolean,
    val isFocused: Boolean,
    val bounds: Rect,
    val nodeRef: AccessibilityNodeInfo? = null
)

data class EditableFieldState(
    val labelOrHint: String,
    val currentText: String,
    val isFocused: Boolean,
    val isEmpty: Boolean
)

data class ScreenSnapshot(
    val packageName: String,
    val windowCount: Int,
    val nodes: List<AccessibleNodeInfo>,
    val visibleTexts: List<String>,
    val interactiveButtons: List<AccessibleNodeInfo>,
    val editableFields: List<AccessibleNodeInfo>,
    val summary: String,
    val failureReason: String? = null,
    val appDisplayName: String = "",
    val windowTitle: String = "",
    val headings: List<String> = emptyList(),
    val buttonLabels: List<String> = emptyList(),
    val dialogsAndAlerts: List<String> = emptyList(),
    val detectedErrors: List<String> = emptyList(),
    val editableFieldStates: List<EditableFieldState> = emptyList(),
    val hasScrollableArea: Boolean = false,
    val unlabeledClickableCount: Int = 0,
    val confidenceScore: Float = 1.0f,
    val uncertaintyNotes: List<String> = emptyList(),
    val capturedAtMs: Long = System.currentTimeMillis()
)

sealed class TaskResult {
    data class Success(val message: String, val details: String? = null) : TaskResult()
    data class Failure(val stepFailed: String, val reason: String) : TaskResult()
}

class AccessibilityAutomationEngine(private val context: Context) {

    companion object {
        private val ERROR_KEYWORDS = listOf(
            "error", "failed", "failure", "invalid", "incorrect", "wrong", "required",
            "try again", "retry", "cannot", "unable to", "not found", "no internet",
            "offline", "connection lost", "timed out", "timeout", "denied", "blocked",
            "त्रुटि", "असफल", "मिलेन", "भएन", "गलत", "समस्या"
        )
        private val DIALOG_CLASS_MARKERS = listOf("Dialog", "AlertDialog", "BottomSheet", "PopupWindow")
    }

    private val _lastAction = MutableStateFlow("Ready")
    val lastAction: StateFlow<String> = _lastAction.asStateFlow()

    private val _lastActionResult = MutableStateFlow("None")
    val lastActionResult: StateFlow<String> = _lastActionResult.asStateFlow()

    private val _lastError = MutableStateFlow<String?>(null)
    val lastError: StateFlow<String?> = _lastError.asStateFlow()

    private val _currentActivePackage = MutableStateFlow("")
    val currentActivePackage: StateFlow<String> = _currentActivePackage.asStateFlow()

    private val _nodeCount = MutableStateFlow(0)
    val nodeCount: StateFlow<Int> = _nodeCount.asStateFlow()

    private var isTaskCancelled = false

    fun cancelActiveTask() {
        isTaskCancelled = true
        _lastAction.value = "Task Cancelled"
        _lastActionResult.value = "Cancelled by user"
    }

    private fun getService(): PriyaAccessibilityService? {
        return PriyaAccessibilityService.instance
    }

    private fun resolveAppDisplayName(packageName: String): String {
        if (packageName.isBlank()) return "Unknown Screen"
        return try {
            val pm = context.packageManager
            val appInfo = pm.getApplicationInfo(packageName, 0)
            pm.getApplicationLabel(appInfo).toString()
        } catch (_: Exception) {
            packageName.substringAfterLast('.').replaceFirstChar { it.uppercase() }
        }
    }

    // =========================================================================
    // 1. REAL SCREEN UNDERSTANDING & STRUCTURED SNAPSHOT
    // =========================================================================

    /**
     * Inspects active windows to extract full visual UI structure:
     * texts, buttons, icons, dialogs, input fields, errors, confidence & explicit uncertainties.
     */
    fun captureScreenSnapshot(): ScreenSnapshot {
        val service = getService()
        if (service == null) {
            return ScreenSnapshot(
                packageName = "",
                windowCount = 0,
                nodes = emptyList(),
                visibleTexts = emptyList(),
                interactiveButtons = emptyList(),
                editableFields = emptyList(),
                summary = "Accessibility Service is not active. Please enable PRIYA AI in Settings > Accessibility.",
                failureReason = "ACCESSIBILITY_SERVICE_OFF",
                confidenceScore = 0f,
                uncertaintyNotes = listOf("Accessibility Service is disabled so screen elements cannot be observed.")
            )
        }

        val candidateRoots = mutableListOf<android.view.accessibility.AccessibilityNodeInfo>()
        var windowCount = 1
        var activeTitle = PriyaAccessibilityService.activeWindowTitle.value
        val selfPkg = context.packageName

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            val windows = service.windows.sortedWith(
                compareByDescending<AccessibilityWindowInfo> { it.isActive }
                    .thenByDescending { it.isFocused }
                    .thenBy { if (it.type == AccessibilityWindowInfo.TYPE_APPLICATION) 0 else 1 }
            )
            val nonPriyaWindows = windows.filter { w ->
                val pkg = w.root?.packageName?.toString().orEmpty()
                w.type != AccessibilityWindowInfo.TYPE_SYSTEM &&
                    w.type != AccessibilityWindowInfo.TYPE_ACCESSIBILITY_OVERLAY &&
                    w.type != AccessibilityWindowInfo.TYPE_SPLIT_SCREEN_DIVIDER &&
                    pkg != selfPkg
            }
            val chosenWindows = nonPriyaWindows.ifEmpty { windows }
            windowCount = chosenWindows.size.coerceAtLeast(if (service.rootInActiveWindow != null) 1 else 0)
            chosenWindows.forEach { w ->
                w.root?.let { r ->
                    if (candidateRoots.none { it == r }) candidateRoots.add(r)
                }
                if (activeTitle.isBlank()) {
                    activeTitle = w.title?.toString().orEmpty()
                }
            }
        }
        service.rootInActiveWindow?.let { activeRoot ->
            if (candidateRoots.isEmpty()) {
                candidateRoots.add(activeRoot)
            } else if (activeRoot.packageName?.toString() != selfPkg && candidateRoots.none { it == activeRoot }) {
                candidateRoots.add(0, activeRoot)
            }
        }

        val primaryRoot = candidateRoots.firstOrNull()
        if (primaryRoot == null) {
            return ScreenSnapshot(
                packageName = "",
                windowCount = windowCount,
                nodes = emptyList(),
                visibleTexts = emptyList(),
                interactiveButtons = emptyList(),
                editableFields = emptyList(),
                summary = "Screen content is currently inaccessible (no active window found or protected secure window).",
                failureReason = "NO_ACTIVE_WINDOW_OR_SECURE",
                confidenceScore = 0f,
                uncertaintyNotes = listOf("No active window root returned; the app may use FLAG_SECURE privacy protection or be mid-transition.")
            )
        }

        val detectedPkg = primaryRoot.packageName?.toString() ?: ""
        val appLabel = resolveAppDisplayName(detectedPkg)
        _currentActivePackage.value = detectedPkg

        val nodeList = mutableListOf<AccessibleNodeInfo>()
        val visibleTextList = mutableListOf<String>()
        val headingList = mutableListOf<String>()
        val buttonLabelList = mutableListOf<String>()
        val dialogAlertList = mutableListOf<String>()
        val errorList = mutableListOf<String>()
        val editableStateList = mutableListOf<EditableFieldState>()
        var unlabeledClickables = 0
        var hasWebViewOrSurface = false

        fun walk(node: AccessibilityNodeInfo?, insideDialog: Boolean = false) {
            if (node == null) return

            val rect = Rect()
            node.getBoundsInScreen(rect)

            val text = node.text?.toString()?.trim() ?: ""
            val desc = node.contentDescription?.toString()?.trim() ?: ""
            val viewId = node.viewIdResourceName?.toString() ?: ""
            val className = node.className?.toString() ?: ""
            val hint = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                node.hintText?.toString()?.trim() ?: ""
            } else ""

            val isClickable = node.isClickable
            val isLongClickable = node.isLongClickable
            val isEditable = node.isEditable
            val isScrollable = node.isScrollable
            val isEnabled = node.isEnabled
            val isFocused = node.isFocused
            val isHeading = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) node.isHeading else false

            if (className.contains("WebView", ignoreCase = true) || className.contains("SurfaceView", ignoreCase = true)) {
                hasWebViewOrSurface = true
            }
            val nowInDialog = insideDialog ||
                DIALOG_CLASS_MARKERS.any { className.contains(it, ignoreCase = true) } ||
                viewId.contains("alert", ignoreCase = true) ||
                viewId.contains("dialog", ignoreCase = true)

            val info = AccessibleNodeInfo(
                packageName = node.packageName?.toString() ?: detectedPkg,
                className = className,
                text = text,
                contentDescription = desc,
                viewId = viewId,
                isClickable = isClickable,
                isLongClickable = isLongClickable,
                isEditable = isEditable,
                isScrollable = isScrollable,
                isEnabled = isEnabled,
                isFocused = isFocused,
                bounds = rect,
                nodeRef = node
            )
            nodeList.add(info)

            val label = text.ifBlank { desc }.ifBlank { hint }
            if (isHeading && label.isNotBlank()) {
                headingList.add(label)
            }
            if (isEditable) {
                editableStateList.add(
                    EditableFieldState(
                        labelOrHint = hint.ifBlank { desc }.ifBlank { viewId.substringAfterLast('/') }.ifBlank { "Text field" },
                        currentText = text,
                        isFocused = isFocused,
                        isEmpty = text.isBlank()
                    )
                )
            }
            if (isClickable || isLongClickable) {
                if (label.isNotBlank()) {
                    val stateSuffix = if (!isEnabled) " (disabled)" else ""
                    buttonLabelList.add("$label$stateSuffix")
                } else {
                    unlabeledClickables++
                }
            }

            if (label.isNotBlank()) {
                visibleTextList.add(if (text.isNotBlank()) text else "[$desc]")
                val lowerLabel = label.lowercase()
                if (nowInDialog) {
                    dialogAlertList.add(label)
                }
                if (ERROR_KEYWORDS.any { lowerLabel.contains(it) } ||
                    viewId.contains("error", ignoreCase = true) ||
                    (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP && !node.error.isNullOrBlank())
                ) {
                    val nodeErr = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) node.error?.toString() else null
                    errorList.add(nodeErr?.takeIf { it.isNotBlank() } ?: label)
                }
            }

            for (i in 0 until node.childCount) {
                walk(node.getChild(i), nowInDialog)
            }
        }

        try {
            candidateRoots.forEach { walk(it) }
        } catch (e: Exception) {
            Log.e("AutomationEngine", "Tree walk error: ${e.message}")
        }

        _nodeCount.value = nodeList.size

        val interactive = nodeList.filter { it.isClickable || it.isLongClickable }
        val editables = nodeList.filter { it.isEditable }
        val distinctTexts = visibleTextList.distinct()
        val distinctButtons = buttonLabelList.distinct()
        val distinctErrors = errorList.distinct()
        val distinctDialogs = dialogAlertList.distinct()
        val distinctHeadings = headingList.distinct()
        val hasScroll = nodeList.any { it.isScrollable }

        // Confidence & honest uncertainty computation (never pretend certainty when UI lacks labels)
        val uncertainties = mutableListOf<String>()
        var confidence = 0.96f
        if (distinctTexts.isEmpty()) {
            confidence = 0.2f
            uncertainties.add("No readable text labels were exposed by this app screen.")
        } else if (distinctTexts.size <= 2 && nodeList.size > 8) {
            confidence -= 0.3f
            uncertainties.add("Very few labeled UI elements found despite ${nodeList.size} layout nodes.")
        }
        if (unlabeledClickables > 0) {
            confidence -= (unlabeledClickables.coerceAtMost(5) * 0.06f)
            uncertainties.add("$unlabeledClickables clickable icon(s) lack text or contentDescription labels.")
        }
        if (hasWebViewOrSurface && distinctButtons.isEmpty()) {
            confidence -= 0.25f
            uncertainties.add("Screen uses rendered WebView/Canvas/SurfaceView whose internal buttons are only partially exposed.")
        }
        confidence = confidence.coerceIn(0.15f, 1.0f)

        val summaryBuilder = StringBuilder()
        summaryBuilder.append("Active App: $appLabel ($detectedPkg)")
        if (activeTitle.isNotBlank()) summaryBuilder.append(" • $activeTitle")
        summaryBuilder.append(" (${nodeList.size} nodes)\n")
        if (distinctErrors.isNotEmpty()) {
            summaryBuilder.append("Errors/Warnings: ${distinctErrors.take(4).joinToString(" | ")}\n")
        }
        if (distinctDialogs.isNotEmpty()) {
            summaryBuilder.append("Popup/Dialog: ${distinctDialogs.take(4).joinToString(" | ")}\n")
        }
        if (distinctTexts.isNotEmpty()) {
            summaryBuilder.append("Visible items: ")
            summaryBuilder.append(distinctTexts.take(14).joinToString(", "))
        } else {
            summaryBuilder.append("No readable text nodes found on this screen.")
        }

        val snapshot = ScreenSnapshot(
            packageName = detectedPkg,
            windowCount = windowCount,
            nodes = nodeList,
            visibleTexts = distinctTexts,
            interactiveButtons = interactive,
            editableFields = editables,
            summary = summaryBuilder.toString(),
            appDisplayName = appLabel,
            windowTitle = activeTitle,
            headings = distinctHeadings,
            buttonLabels = distinctButtons,
            dialogsAndAlerts = distinctDialogs,
            detectedErrors = distinctErrors,
            editableFieldStates = editableStateList,
            hasScrollableArea = hasScroll,
            unlabeledClickableCount = unlabeledClickables,
            confidenceScore = confidence,
            uncertaintyNotes = uncertainties
        )

        ScreenContextTracker.recordObservation(snapshot)
        return snapshot
    }

    // =========================================================================
    // 2. CORE ACTIONS: TAP, LONG_PRESS, TYPE, SCROLL, GESTURES
    // =========================================================================

    /**
     * Taps an element using dual-strategy:
     * 1. Accessibility ACTION_CLICK on node or parent.
     * 2. Physical coordinate tap via dispatchGesture at center of element.
     */
    fun tap(target: AccessibleNodeInfo): Boolean {
        _lastAction.value = "TAP on '${target.text.ifBlank { target.contentDescription }}'"
        val service = getService() ?: return false

        // Strategy 1: Node action click
        var clicked = false
        target.nodeRef?.let { node ->
            var curr: AccessibilityNodeInfo? = node
            while (curr != null && !curr.isClickable) {
                curr = curr.parent
            }
            if (curr != null && curr.isClickable) {
                clicked = curr.performAction(AccessibilityNodeInfo.ACTION_CLICK)
            }
        }

        // Strategy 2: Gesture coordinate tap (works even on Compose, Canvas, WebView)
        if (!clicked && Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && !target.bounds.isEmpty) {
            val centerX = target.bounds.centerX().toFloat()
            val centerY = target.bounds.centerY().toFloat()
            clicked = tapCoordinates(centerX, centerY)
        }

        _lastActionResult.value = if (clicked) "TAP Success" else "TAP Failed"
        return clicked
    }

    fun tapCoordinates(x: Float, y: Float): Boolean {
        val service = getService() ?: return false
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N) return false

        val path = Path().apply { moveTo(x, y) }
        val stroke = GestureDescription.StrokeDescription(path, 0, 50)
        val gesture = GestureDescription.Builder().addStroke(stroke).build()
        return service.dispatchGesture(gesture, null, null)
    }

    fun longPress(target: AccessibleNodeInfo): Boolean {
        _lastAction.value = "LONG_PRESS on '${target.text.ifBlank { target.contentDescription }}'"
        val service = getService() ?: return false

        var success = target.nodeRef?.performAction(AccessibilityNodeInfo.ACTION_LONG_CLICK) ?: false

        if (!success && Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && !target.bounds.isEmpty) {
            val path = Path().apply {
                moveTo(target.bounds.centerX().toFloat(), target.bounds.centerY().toFloat())
            }
            val stroke = GestureDescription.StrokeDescription(path, 0, 1000)
            val gesture = GestureDescription.Builder().addStroke(stroke).build()
            success = service.dispatchGesture(gesture, null, null)
        }

        _lastActionResult.value = if (success) "LONG_PRESS Success" else "LONG_PRESS Failed"
        return success
    }

    /**
     * Types text into target editable field using ACTION_SET_TEXT or clipboard paste fallback.
     */
    fun typeText(target: AccessibleNodeInfo, text: String): Boolean {
        _lastAction.value = "TYPE_TEXT '$text'"
        var typed = false

        // Strategy 1: ACTION_SET_TEXT
        target.nodeRef?.let { node ->
            node.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
            val args = Bundle().apply {
                putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
            }
            typed = node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
        }

        // Strategy 2: Focus via tap, copy to clipboard, perform paste
        if (!typed) {
            tap(target)
            try {
                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                val clip = ClipData.newPlainText("priya_text", text)
                clipboard.setPrimaryClip(clip)

                target.nodeRef?.let { node ->
                    typed = node.performAction(AccessibilityNodeInfo.ACTION_PASTE)
                }
            } catch (e: Exception) {
                Log.w("AutomationEngine", "Clipboard paste failed: ${e.message}")
            }
        }

        _lastActionResult.value = if (typed) "TYPE_TEXT Success" else "TYPE_TEXT Failed"
        return typed
    }

    fun scroll(forward: Boolean = true): Boolean {
        _lastAction.value = if (forward) "SCROLL_DOWN" else "SCROLL_UP"
        val service = getService() ?: return false
        val snapshot = captureScreenSnapshot()

        // 1. Try node scroll on any scrollable element
        val scrollableNode = snapshot.nodes.firstOrNull { it.isScrollable }
        var scrolled = false
        if (scrollableNode != null) {
            val action = if (forward) AccessibilityNodeInfo.ACTION_SCROLL_FORWARD else AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD
            scrolled = scrollableNode.nodeRef?.performAction(action) ?: false
        }

        // 2. Gesture swipe fallback
        if (!scrolled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            val dm = service.resources.displayMetrics
            val w = dm.widthPixels.toFloat()
            val h = dm.heightPixels.toFloat()
            val startX = w / 2f
            val startY = if (forward) h * 0.75f else h * 0.25f
            val endY = if (forward) h * 0.25f else h * 0.75f

            val path = Path().apply {
                moveTo(startX, startY)
                lineTo(startX, endY)
            }
            val stroke = GestureDescription.StrokeDescription(path, 0, 300)
            val gesture = GestureDescription.Builder().addStroke(stroke).build()
            scrolled = service.dispatchGesture(gesture, null, null)
        }

        _lastActionResult.value = if (scrolled) "SCROLL Success" else "SCROLL Failed"
        return scrolled
    }

    private val actionManager by lazy {
        com.example.actions.ActionManager(context)
    }

    // =========================================================================
    // 3. FIND & WAIT PRIMITIVES (tight 160ms polling: find -> act -> wait -> verify)
    // =========================================================================

    suspend fun waitForPackage(pkg: String, timeoutMs: Long = 6000): Boolean {
        _lastAction.value = "WAIT_FOR_PACKAGE '$pkg'"
        val start = System.currentTimeMillis()
        while (System.currentTimeMillis() - start < timeoutMs) {
            if (isTaskCancelled) return false
            val snap = captureScreenSnapshot()
            if (snap.packageName.equals(pkg, ignoreCase = true) || snap.packageName.contains(pkg, ignoreCase = true)) {
                return true
            }
            delay(160)
        }
        return false
    }

    suspend fun waitForWindowChangeOrContent(previousPkg: String, timeoutMs: Long = 4500): ScreenSnapshot {
        val start = System.currentTimeMillis()
        var latest = captureScreenSnapshot()
        while (System.currentTimeMillis() - start < timeoutMs) {
            if (isTaskCancelled) return latest
            latest = captureScreenSnapshot()
            if (latest.packageName.isNotBlank() &&
                (latest.packageName != previousPkg || latest.nodes.size >= 5) &&
                latest.failureReason == null
            ) {
                return latest
            }
            delay(160)
        }
        return latest
    }

    suspend fun waitForNode(
        predicate: (AccessibleNodeInfo) -> Boolean,
        timeoutMs: Long = 4500
    ): AccessibleNodeInfo? {
        val start = System.currentTimeMillis()
        while (System.currentTimeMillis() - start < timeoutMs) {
            if (isTaskCancelled) return null
            val snap = captureScreenSnapshot()
            val match = snap.nodes.firstOrNull(predicate)
            if (match != null) return match
            delay(160)
        }
        return null
    }

    fun findNodeByText(text: String): AccessibleNodeInfo? {
        val snap = captureScreenSnapshot()
        return snap.nodes.firstOrNull {
            it.text.contains(text, ignoreCase = true) || it.contentDescription.contains(text, ignoreCase = true)
        }
    }

    fun findNodeByViewId(viewIdSubstr: String): AccessibleNodeInfo? {
        val snap = captureScreenSnapshot()
        return snap.nodes.firstOrNull {
            it.viewId.contains(viewIdSubstr, ignoreCase = true)
        }
    }

    /**
     * Universal smart element tap:
     * 1. Supports positional targets ("first", "1st", "pahilo", "second", "2nd", "dosro")
     * 2. Supports exact/contains/token/synonym matches across text, contentDescription, viewId
     * 3. Auto-scrolls down up to [maxScrolls] times when element is below the fold!
     */
    suspend fun smartTapElement(targetQuery: String, maxScrolls: Int = 2): Boolean {
        val clean = targetQuery.trim().lowercase()
        if (clean.isBlank()) return false

        // Positional shortcuts ("first", "first video", "pahilo", "second", "top result")
        val positionalIdx = when {
            clean == "1" || clean.contains("first") || clean.contains("1st") ||
                clean.contains("pahilo") || clean.contains("top result") || clean.contains("पहिलो") -> 0
            clean == "2" || clean.contains("second") || clean.contains("2nd") ||
                clean.contains("dosro") || clean.contains("दोस्रो") -> 1
            clean == "3" || clean.contains("third") || clean.contains("3rd") ||
                clean.contains("tesro") -> 2
            else -> null
        }

        if (positionalIdx != null) {
            val snap = captureScreenSnapshot()
            val mainCards = snap.interactiveButtons.filter {
                it.isEnabled && it.bounds.centerY() > 210 && it.bounds.width() > 140 && it.bounds.height() > 55
            }
            val chosen = mainCards.getOrNull(positionalIdx) ?: snap.interactiveButtons.getOrNull(positionalIdx)
            if (chosen != null && tap(chosen)) return true
        }

        val synonyms = expandActionSynonyms(clean)
        repeat(maxScrolls + 1) { attempt ->
            if (isTaskCancelled) return false

            // Direct exact/contains click
            for (candidate in synonyms) {
                if (PriyaAccessibilityService.clickElementByText(candidate)) {
                    return true
                }
            }

            // Token similarity fallback on nodes
            val snap = captureScreenSnapshot()
            val tokens = clean.split(Regex("\\s+")).filter { it.length >= 3 }
            if (tokens.isNotEmpty()) {
                val bestNode = snap.nodes
                    .filter { it.isClickable || it.text.isNotBlank() || it.contentDescription.isNotBlank() }
                    .maxByOrNull { node ->
                        val hay = "${node.text} ${node.contentDescription} ${node.viewId}".lowercase()
                        tokens.count { hay.contains(it) }
                    }
                if (bestNode != null) {
                    val hay = "${bestNode.text} ${bestNode.contentDescription} ${bestNode.viewId}".lowercase()
                    if (tokens.any { hay.contains(it) } && tap(bestNode)) {
                        return true
                    }
                }
            }

            if (attempt < maxScrolls) {
                scroll(forward = true)
                delay(280)
            }
        }
        return false
    }

    /**
     * Finds or opens an editable input/search bar in ANY app, types [text], and optionally submits
     * via IME Enter, search suggestion, or Go/Search button.
     */
    suspend fun smartTypeAndSubmit(
        text: String,
        fieldHint: String? = null,
        submit: Boolean = true
    ): Boolean {
        var editNode = findTargetEditableNode(fieldHint)

        // If no editable input box is currently open, try opening the app's search bar first
        if (editNode == null) {
            val searchTrigger = waitForNode({ n ->
                val combined = "${n.text} ${n.contentDescription} ${n.viewId}".lowercase()
                (n.isClickable || n.className.contains("EditText", ignoreCase = true)) && (
                    combined.contains("search") || combined.contains("find") ||
                        combined.contains("url_bar") || combined.contains("search_box") ||
                        combined.contains("explore") || combined.contains("खोज")
                    )
            }, timeoutMs = 1500)
            if (searchTrigger != null) {
                tap(searchTrigger)
                delay(320)
                editNode = findTargetEditableNode(fieldHint)
                    ?: waitForNode({ it.isEditable || it.className.contains("EditText", ignoreCase = true) }, timeoutMs = 1600)
            }
        }

        val typed = if (editNode != null) {
            typeText(editNode, text)
        } else {
            PriyaAccessibilityService.typeTextInFocusedOrEditable(text)
        }
        if (!typed) return false

        if (!submit) return true

        delay(220)
        // 1. Try hardware/IME Search/Enter directly on active field (API 30+)
        if (PriyaAccessibilityService.imeEnterOnFocusedOrEditable()) {
            delay(450)
            return true
        }

        // 2. Tap matching live suggestion or Search/Go/Send button on screen
        val suggestion = waitForNode({ n ->
            n.isClickable && !n.isEditable && (
                n.text.equals(text, ignoreCase = true) ||
                    n.text.contains(text, ignoreCase = true)
                )
        }, timeoutMs = 1100)
        if (suggestion != null && tap(suggestion)) {
            delay(450)
            return true
        }

        val submitBtn = findNodeByText("Search")
            ?: findNodeByText("Go")
            ?: findNodeByText("Submit")
            ?: findNodeByViewId("search_go")
            ?: findNodeByViewId("search_btn")
        if (submitBtn != null) {
            tap(submitBtn)
        }
        return true
    }

    private fun findTargetEditableNode(fieldHint: String?): AccessibleNodeInfo? {
        val snap = captureScreenSnapshot()
        if (!fieldHint.isNullOrBlank()) {
            val hinted = snap.editableFields.firstOrNull {
                it.text.contains(fieldHint, ignoreCase = true) ||
                    it.contentDescription.contains(fieldHint, ignoreCase = true) ||
                    it.viewId.contains(fieldHint, ignoreCase = true)
            }
            if (hinted != null) return hinted
        }
        return snap.editableFields.firstOrNull { it.isFocused } ?: snap.editableFields.firstOrNull()
    }

    private fun expandActionSynonyms(cleanQuery: String): List<String> {
        val list = mutableListOf(cleanQuery)
        when {
            cleanQuery.contains("khoj") || cleanQuery.contains("खोज") -> list.addAll(listOf("search", "find", "explore"))
            cleanQuery == "search" -> list.addAll(listOf("search", "find", "खोज"))
            cleanQuery.contains("baja") || cleanQuery.contains("play") || cleanQuery.contains("बजा") -> list.addAll(listOf("play", "watch", "listen"))
            cleanQuery.contains("pathau") || cleanQuery.contains("पठा") -> list.addAll(listOf("send", "post", "submit"))
            cleanQuery.contains("setting") || cleanQuery.contains("सेटिङ") -> list.addAll(listOf("settings", "more options"))
            cleanQuery.contains("like") || cleanQuery.contains("मन") -> list.addAll(listOf("like", "heart"))
            cleanQuery.contains("share") -> list.addAll(listOf("share", "forward"))
            cleanQuery.contains("next") || cleanQuery.contains("aruko") -> list.addAll(listOf("next", "skip", "continue"))
        }
        return list.distinct()
    }

    /**
     * Generates a compact structured actionable UI inventory for Gemini's live UI step-by-step agent.
     */
    fun buildActionableScreenContext(snapshot: ScreenSnapshot): String {
        val sb = StringBuilder()
        sb.append("ACTIVE APP: ${snapshot.appDisplayName.ifBlank { snapshot.packageName }} (${snapshot.packageName})\n")
        if (snapshot.windowTitle.isNotBlank()) sb.append("WINDOW: ${snapshot.windowTitle}\n")
        sb.append("SCROLLABLE: ${snapshot.hasScrollableArea}\n")
        if (snapshot.editableFieldStates.isNotEmpty()) {
            sb.append("EDITABLE INPUTS:\n")
            snapshot.editableFieldStates.take(5).forEachIndexed { i, f ->
                sb.append("  Input#${i + 1} '${f.labelOrHint}': ${if (f.isEmpty) "EMPTY" else "\"${f.currentText.take(30)}\""}${if (f.isFocused) " [FOCUSED]" else ""}\n")
            }
        }
        val labeledClickables = snapshot.interactiveButtons
            .mapNotNull { node ->
                val lbl = node.text.ifBlank { node.contentDescription }.trim()
                if (lbl.isNotBlank()) lbl else null
            }
            .distinct()
            .take(22)
        if (labeledClickables.isNotEmpty()) {
            sb.append("CLICKABLE ELEMENTS: ${labeledClickables.joinToString(" | ")}\n")
        }
        if (snapshot.visibleTexts.isNotEmpty()) {
            sb.append("VISIBLE TEXTS: ${snapshot.visibleTexts.take(18).joinToString(" | ")}")
        }
        return sb.toString()
    }

    // =========================================================================
    // 4. UNIVERSAL MULTI-STEP IN-APP AUTOMATION (ANY APP, YOUTUBE, CHROME, SETTINGS)
    // =========================================================================

    /**
     * Universal any-app search & open/play executor:
     * Opens [appName] (or operates on active app if blank), finds its search bar,
     * types [query], submits search, and optionally taps the first matching result!
     */
    suspend fun executeUniversalAppSearchAndSelect(
        appName: String,
        query: String,
        autoSelectFirst: Boolean = true
    ): TaskResult {
        isTaskCancelled = false
        val targetAppLower = appName.trim().lowercase()
        val currentPkg = captureScreenSnapshot().packageName.lowercase()

        val isYouTube = targetAppLower.contains("youtube") ||
            targetAppLower == "yt" ||
            (targetAppLower.isBlank() && currentPkg.contains("youtube"))
        if (isYouTube && autoSelectFirst) {
            return executeYouTubeSearchAndPlay(query)
        }

        if (targetAppLower.isNotBlank()) {
            _lastAction.value = "Opening $appName & searching '$query'"
            val prevPkg = currentPkg
            val launchRes = actionManager.openAppOrService(appName)
            if (!launchRes.first) {
                return TaskResult.Failure("OPEN_APP", launchRes.second)
            }
            waitForWindowChangeOrContent(prevPkg, timeoutMs = 4500)
            delay(350)
        }

        val submitted = smartTypeAndSubmit(text = query, fieldHint = "search", submit = true)
        if (!submitted) {
            return TaskResult.Failure(
                "SEARCH_IN_APP",
                "Opened ${appName.ifBlank { "app" }}, tara screen ma search box bhetiyena."
            )
        }

        if (!autoSelectFirst) {
            return TaskResult.Success("Searched '$query' inside ${appName.ifBlank { "current app" }}")
        }

        delay(950)
        val tappedResult = smartTapElement(query, maxScrolls = 1) || smartTapElement("first", maxScrolls = 0)
        return if (tappedResult) {
            TaskResult.Success("Opened ${appName.ifBlank { "app" }}, searched '$query', and selected the top result")
        } else {
            TaskResult.Success("Opened ${appName.ifBlank { "app" }} and searched '$query'")
        }
    }

    /**
     * Fast multi-step YouTube automation:
     * Open YouTube -> Find Search -> Type Query -> IME Enter / Search -> Wait Results -> Play Video.
     */
    suspend fun executeYouTubeSearchAndPlay(songQuery: String): TaskResult {
        isTaskCancelled = false
        _lastAction.value = "AUTOMATING: YouTube Play '$songQuery'"

        val currentSnap = captureScreenSnapshot()
        if (!currentSnap.packageName.contains("youtube", ignoreCase = true)) {
            val pm = context.packageManager
            val ytIntent = pm.getLaunchIntentForPackage("com.google.android.youtube")
                ?: return TaskResult.Failure("OPEN_APP", "YouTube app is not installed on this device.")

            ytIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
            context.startActivity(ytIntent)

            val packageReached = waitForPackage("com.google.android.youtube", timeoutMs = 5000)
            if (!packageReached) {
                return TaskResult.Failure("WAIT_FOR_PACKAGE", "Could not reach YouTube app within 5s timeout.")
            }
            delay(450)
        }

        // Find & Tap Search icon or open box immediately
        val alreadyEditable = findTargetEditableNode(null)
        if (alreadyEditable == null) {
            val searchButton = waitForNode({
                it.contentDescription.contains("search", ignoreCase = true) ||
                    it.text.contains("search", ignoreCase = true) ||
                    it.viewId.contains("menu_item_0") ||
                    it.viewId.contains("search")
            }, timeoutMs = 3000)

            if (searchButton != null) {
                tap(searchButton)
                delay(280)
            } else {
                val searchIntent = Intent(Intent.ACTION_SEARCH).apply {
                    setPackage("com.google.android.youtube")
                    putExtra("query", songQuery)
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK
                }
                try {
                    context.startActivity(searchIntent)
                    delay(1100)
                } catch (_: Exception) {
                    return TaskResult.Failure("FIND_SEARCH", "Could not find YouTube search button.")
                }
            }
        }

        // Type & submit search query if search box is open
        val searchBox = waitForNode({
            it.isEditable || it.className.contains("EditText") || it.viewId.contains("search_edit_text")
        }, timeoutMs = 2200)

        if (searchBox != null) {
            typeText(searchBox, songQuery)
            delay(220)
            val entered = PriyaAccessibilityService.imeEnterOnFocusedOrEditable()
            if (!entered) {
                val suggestion = waitForNode({
                    it.isClickable && !it.isEditable && it.text.contains(songQuery, ignoreCase = true)
                }, timeoutMs = 1300)
                if (suggestion != null) {
                    tap(suggestion)
                } else {
                    val searchGo = findNodeByText("Search") ?: findNodeByViewId("search")
                    if (searchGo != null) tap(searchGo)
                }
            }
        }
        delay(1050)

        // Find and tap the top matching video card (ignoring ad/filter chips near top bar)
        val videoResult = waitForNode({ node ->
            val boundsOk = node.bounds.height() > 90 && node.bounds.centerY() > 260
            val textHit = node.text.contains(songQuery, ignoreCase = true) ||
                node.contentDescription.contains(songQuery, ignoreCase = true)
            val notSponsored = !node.text.contains("Sponsored", ignoreCase = true) &&
                !node.contentDescription.contains("Sponsored", ignoreCase = true)
            node.isClickable && notSponsored && (
                (boundsOk && textHit) ||
                    (boundsOk && (node.contentDescription.contains("play video", ignoreCase = true) ||
                        node.viewId.contains("thumbnail") ||
                        node.viewId.contains("video_info")))
                )
        }, timeoutMs = 3500)

        if (videoResult != null) {
            tap(videoResult)
            delay(650)
            return TaskResult.Success("YouTube ma '$songQuery' search garera play gare!")
        }

        val firstClickable = captureScreenSnapshot().interactiveButtons.firstOrNull {
            it.bounds.height() > 95 && it.bounds.centerY() > 280 && it.bounds.width() > 200
        }
        if (firstClickable != null) {
            tap(firstClickable)
            return TaskResult.Success("YouTube ma '$songQuery' ko top video play gare!")
        }

        return TaskResult.Failure("SELECT_VIDEO", "YouTube ma '$songQuery' search bhayo, tara video tap garna sakiyena.")
    }

    /**
     * Executes Chrome browser search.
     */
    suspend fun executeChromeSearch(query: String): TaskResult {
        isTaskCancelled = false
        _lastAction.value = "AUTOMATING: Chrome Search '$query'"

        val pm = context.packageManager
        val intent = pm.getLaunchIntentForPackage("com.android.chrome")
            ?: return TaskResult.Failure("OPEN_APP", "Chrome is not installed.")

        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)

        val reached = waitForPackage("com.android.chrome", timeoutMs = 5000)
        if (!reached) {
            return TaskResult.Failure("WAIT_FOR_PACKAGE", "Could not reach Chrome.")
        }
        delay(450)

        val urlBar = waitForNode({
            it.viewId.contains("url_bar") || it.viewId.contains("search_box") || it.isEditable
        }, timeoutMs = 2500)

        if (urlBar != null) {
            typeText(urlBar, query)
            delay(250)
            if (!PriyaAccessibilityService.imeEnterOnFocusedOrEditable()) {
                val goBtn = findNodeByText("Go") ?: findNodeByText("Search")
                if (goBtn != null) tap(goBtn)
            }
            return TaskResult.Success("Searching '$query' on Chrome")
        }

        // Fallback: Open directly with intent
        val directSearchIntent = Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/search?q=${Uri.encode(query)}")).apply {
            setPackage("com.android.chrome")
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        context.startActivity(directSearchIntent)
        return TaskResult.Success("Searching '$query' in Chrome via web runner")
    }

    /**
     * Executes Settings Wi-Fi/section navigation with auto-scroll.
     */
    suspend fun executeSettingsNavigate(section: String): TaskResult {
        isTaskCancelled = false
        val intent = Intent(android.provider.Settings.ACTION_SETTINGS).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        context.startActivity(intent)
        delay(550)

        return if (smartTapElement(section, maxScrolls = 2)) {
            TaskResult.Success("Opened Settings > $section")
        } else {
            TaskResult.Success("Opened Settings")
        }
    }
}
