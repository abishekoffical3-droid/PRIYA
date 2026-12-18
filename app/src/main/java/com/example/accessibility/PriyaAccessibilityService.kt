package com.example.accessibility

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.graphics.Rect
import android.os.Build
import android.os.Bundle
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class ScreenElement(
    val text: String,
    val contentDescription: String,
    val className: String,
    val isClickable: Boolean,
    val bounds: Rect
)

class PriyaAccessibilityService : AccessibilityService() {

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        _isAccessibilityEnabled.value = true
        _statusMessage.value = "Priya Accessibility Engine Online"
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        val pkg = event.packageName?.toString() ?: ""
        if (pkg.isNotEmpty()) {
            _activePackageName.value = pkg
        }
        if (event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            val title = event.text?.firstOrNull()?.toString()?.trim().orEmpty()
            if (title.isNotBlank()) {
                _activeWindowTitle.value = title
            }
        }
    }

    override fun onInterrupt() {
        _statusMessage.value = "Accessibility Interrupted"
    }

    override fun onDestroy() {
        super.onDestroy()
        if (instance == this) {
            instance = null
            _isAccessibilityEnabled.value = false
        }
    }

    companion object {
        var instance: PriyaAccessibilityService? = null
            private set

        private val _isAccessibilityEnabled = MutableStateFlow(false)
        val isAccessibilityEnabled: StateFlow<Boolean> = _isAccessibilityEnabled.asStateFlow()

        private val _statusMessage = MutableStateFlow("Service Standby")
        val statusMessage: StateFlow<String> = _statusMessage.asStateFlow()

        private val _activePackageName = MutableStateFlow("")
        val activePackageName: StateFlow<String> = _activePackageName.asStateFlow()

        private val _activeWindowTitle = MutableStateFlow("")
        val activeWindowTitle: StateFlow<String> = _activeWindowTitle.asStateFlow()

        val isServiceRunning: Boolean
            get() = instance != null

        private fun collectCandidateRoots(service: AccessibilityService, excludePackage: String? = null): List<AccessibilityNodeInfo> {
            val roots = mutableListOf<AccessibilityNodeInfo>()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                val sortedWindows = service.windows.sortedWith(
                    compareByDescending<android.view.accessibility.AccessibilityWindowInfo> { it.isActive }
                        .thenByDescending { it.isFocused }
                        .thenBy { if (it.type == android.view.accessibility.AccessibilityWindowInfo.TYPE_APPLICATION) 0 else 1 }
                )
                for (w in sortedWindows) {
                    val r = w.root ?: continue
                    val pkg = r.packageName?.toString().orEmpty()
                    if (excludePackage != null && pkg == excludePackage) continue
                    if (roots.none { it == r }) roots.add(r)
                }
            }
            service.rootInActiveWindow?.let { activeRoot ->
                val pkg = activeRoot.packageName?.toString().orEmpty()
                if ((excludePackage == null || pkg != excludePackage) && roots.none { it == activeRoot }) {
                    roots.add(0, activeRoot)
                }
            }
            if (roots.isEmpty()) {
                service.rootInActiveWindow?.let { roots.add(it) }
            }
            return roots
        }

        /**
         * Reads all text content, headings, editable fields, and clickable controls from active windows.
         * Explicitly reports why a screen cannot be inspected when blocked or unreadable.
         */
        fun readCurrentScreen(): String {
            val service = instance ?: return "Accessibility Service is not active. Please enable PRIYA AI in Settings > Accessibility."
            val roots = collectCandidateRoots(service)
            if (roots.isEmpty()) {
                return "Screen content is currently inaccessible (no active window found or protected secure window)."
            }

            val stringBuilder = StringBuilder()
            val elements = mutableListOf<String>()
            var unlabeledClickables = 0

            fun traverse(node: AccessibilityNodeInfo?) {
                if (node == null) return

                val text = node.text?.toString()?.trim()
                val desc = node.contentDescription?.toString()?.trim()
                val hint = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    node.hintText?.toString()?.trim()
                } else null
                val clickable = node.isClickable
                val editable = node.isEditable

                when {
                    editable -> {
                        val fieldDesc = hint ?: desc ?: "Input field"
                        val currentVal = if (!text.isNullOrBlank()) "\"$text\"" else "empty"
                        elements.add("[Input $fieldDesc: $currentVal]")
                    }
                    !text.isNullOrBlank() -> {
                        elements.add(if (clickable) "[Button: $text]" else text)
                    }
                    !desc.isNullOrBlank() -> {
                        elements.add(if (clickable) "[Action: $desc]" else desc)
                    }
                    clickable -> {
                        unlabeledClickables++
                    }
                }

                for (i in 0 until node.childCount) {
                    traverse(node.getChild(i))
                }
            }

            roots.forEach { traverse(it) }

            if (elements.isEmpty()) {
                return if (unlabeledClickables > 0) {
                    "Screen has $unlabeledClickables unlabeled clickable element(s), but no readable text labels."
                } else {
                    "Screen examined, but no readable text or buttons were detected on this screen."
                }
            }

            val pkg = roots.firstOrNull()?.packageName?.toString().orEmpty()
            val title = _activeWindowTitle.value
            if (pkg.isNotBlank() || title.isNotBlank()) {
                stringBuilder.append("Screen ($pkg${if (title.isNotBlank()) " • $title" else ""}):\n")
            } else {
                stringBuilder.append("Current Screen Content:\n")
            }
            elements.distinct().take(32).forEachIndexed { index, item ->
                stringBuilder.append("${index + 1}. $item\n")
            }
            if (unlabeledClickables > 0) {
                stringBuilder.append("Note: $unlabeledClickables icon/canvas control(s) have no text label.\n")
            }
            return stringBuilder.toString()
        }

        /**
         * Finds an element matching the given text, description, hint, or viewId and performs a Click on it.
         * Prioritizes exact matches before partial substring matches, with coordinate gesture tap fallback.
         */
        fun clickElementByText(query: String): Boolean {
            val service = instance ?: return false
            val roots = collectCandidateRoots(service)
            if (roots.isEmpty()) return false

            val lowerQuery = query.lowercase().trim()
            if (lowerQuery.isBlank()) return false

            val exactCandidates = mutableListOf<AccessibilityNodeInfo>()
            val partialCandidates = mutableListOf<AccessibilityNodeInfo>()

            fun collect(node: AccessibilityNodeInfo?) {
                if (node == null) return
                val text = node.text?.toString()?.lowercase()?.trim() ?: ""
                val desc = node.contentDescription?.toString()?.lowercase()?.trim() ?: ""
                val hint = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    node.hintText?.toString()?.lowercase()?.trim() ?: ""
                } else ""
                val viewId = node.viewIdResourceName?.lowercase() ?: ""

                when {
                    text == lowerQuery || desc == lowerQuery || hint == lowerQuery -> exactCandidates.add(node)
                    text.contains(lowerQuery) || desc.contains(lowerQuery) ||
                        hint.contains(lowerQuery) || viewId.endsWith(lowerQuery) ||
                        viewId.contains(lowerQuery) -> partialCandidates.add(node)
                }

                for (i in 0 until node.childCount) {
                    collect(node.getChild(i))
                }
            }

            roots.forEach { collect(it) }

            for (node in exactCandidates + partialCandidates) {
                var target: AccessibilityNodeInfo? = node
                while (target != null && !target.isClickable) {
                    target = target.parent
                }
                if (target != null && target.isClickable && target.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
                    return true
                }
                val rect = Rect()
                node.getBoundsInScreen(rect)
                if (!rect.isEmpty && tapCoordinates(rect.centerX().toFloat(), rect.centerY().toFloat())) {
                    return true
                }
            }

            return false
        }

        /**
         * Types text into the currently focused or first available editable field.
         */
        fun typeTextInFocusedOrEditable(text: String): Boolean {
            val service = instance ?: return false
            val roots = collectCandidateRoots(service)
            if (roots.isEmpty()) return false

            var typed = false

            fun findAndType(node: AccessibilityNodeInfo?, requireFocused: Boolean): Boolean {
                if (node == null || typed) return false

                val isEdit = node.isEditable || node.className?.contains("EditText", ignoreCase = true) == true
                if (isEdit && (!requireFocused || node.isFocused)) {
                    node.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
                    val args = Bundle().apply {
                        putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
                    }
                    typed = node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
                    if (typed) return true
                }

                for (i in 0 until node.childCount) {
                    if (findAndType(node.getChild(i), requireFocused)) return true
                }
                return false
            }

            // Try focused editable first across all active windows, then any editable
            for (r in roots) {
                if (findAndType(r, requireFocused = true)) return true
            }
            for (r in roots) {
                if (findAndType(r, requireFocused = false)) return true
            }
            return typed
        }

        /**
         * Triggers IME Enter / Search / Go action on the currently focused or editable input field.
         */
        fun imeEnterOnFocusedOrEditable(): Boolean {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return false
            val service = instance ?: return false
            val root = service.rootInActiveWindow ?: service.windows.firstOrNull()?.root ?: return false

            fun trigger(node: AccessibilityNodeInfo?): Boolean {
                if (node == null) return false
                if ((node.isFocused || node.isEditable) &&
                    node.performAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_IME_ENTER.id)
                ) {
                    return true
                }
                for (i in 0 until node.childCount) {
                    if (trigger(node.getChild(i))) return true
                }
                return false
            }
            return trigger(root)
        }

        /**
         * Types a reply message into the active messaging app input box and automatically clicks Send.
         */
        fun typeAndSendReply(replyText: String): Boolean {
            val service = instance ?: return false
            val roots = collectCandidateRoots(service)
            if (roots.isEmpty()) return false

            val typed = typeTextInFocusedOrEditable(replyText)
            if (!typed) return false

            // Delay briefly for messaging apps to reveal dynamic Send button
            try {
                Thread.sleep(400)
            } catch (_: Exception) {}

            val updatedRoots = collectCandidateRoots(service).ifEmpty { roots }
            val sendIdentifiers = listOf("send", "send message", "पठाउनुहोस्", "पठाउ", "bhejo", "bheje", "submit", "post")

            var sent = false
            fun findAndClickSend(node: AccessibilityNodeInfo?): Boolean {
                if (node == null || sent) return false
                val text = node.text?.toString()?.lowercase() ?: ""
                val desc = node.contentDescription?.toString()?.lowercase() ?: ""
                val resId = node.viewIdResourceName?.lowercase() ?: ""

                val matches = sendIdentifiers.any { kw ->
                    text.contains(kw) || desc.contains(kw) || resId.contains(kw)
                }

                if (matches) {
                    var clickableTarget: AccessibilityNodeInfo? = node
                    while (clickableTarget != null && !clickableTarget.isClickable) {
                        clickableTarget = clickableTarget.parent
                    }
                    if (clickableTarget != null && clickableTarget.isClickable) {
                        sent = clickableTarget.performAction(AccessibilityNodeInfo.ACTION_CLICK)
                        if (sent) return true
                    }
                }

                for (i in 0 until node.childCount) {
                    if (findAndClickSend(node.getChild(i))) return true
                }
                return false
            }

            updatedRoots.forEach { if (!sent) findAndClickSend(it) }

            if (!sent) {
                sent = clickElementByText("send") || clickElementByText("पठाउनुहोस्") || clickElementByText("पठाउ")
            }

            return sent
        }

        /**
         * Performs a physical screen tap at the specified (x, y) coordinates using gesture simulation.
         */
        fun tapCoordinates(x: Float, y: Float): Boolean {
            val service = instance ?: return false
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N) return false

            val path = Path().apply {
                moveTo(x, y)
            }
            val stroke = GestureDescription.StrokeDescription(path, 0, 50)
            val gesture = GestureDescription.Builder().addStroke(stroke).build()
            return service.dispatchGesture(gesture, null, null)
        }

        /**
         * Performs vertical scroll on the current screen.
         */
        fun scroll(forward: Boolean = true): Boolean {
            val service = instance ?: return false
            val root = service.rootInActiveWindow ?: return false

            var scrolled = false
            fun findAndScroll(node: AccessibilityNodeInfo?): Boolean {
                if (node == null || scrolled) return false

                if (node.isScrollable) {
                    val action = if (forward) {
                        AccessibilityNodeInfo.ACTION_SCROLL_FORWARD
                    } else {
                        AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD
                    }
                    scrolled = node.performAction(action)
                    if (scrolled) return true
                }

                for (i in 0 until node.childCount) {
                    if (findAndScroll(node.getChild(i))) return true
                }
                return false
            }

            findAndScroll(root)

            // If node scroll didn't work, perform gesture swipe
            if (!scrolled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                val displayMetrics = service.resources.displayMetrics
                val width = displayMetrics.widthPixels.toFloat()
                val height = displayMetrics.heightPixels.toFloat()
                val startX = width / 2
                val startY = if (forward) height * 0.75f else height * 0.25f
                val endY = if (forward) height * 0.25f else height * 0.75f

                val path = Path().apply {
                    moveTo(startX, startY)
                    lineTo(startX, endY)
                }
                val stroke = GestureDescription.StrokeDescription(path, 0, 300)
                val gesture = GestureDescription.Builder().addStroke(stroke).build()
                scrolled = service.dispatchGesture(gesture, null, null)
            }

            return scrolled
        }

        /**
         * Global navigation actions: Back, Home, Recents, Notifications, Lock
         */
        fun performBack(): Boolean = instance?.performGlobalAction(GLOBAL_ACTION_BACK) ?: false
        fun performHome(): Boolean = instance?.performGlobalAction(GLOBAL_ACTION_HOME) ?: false
        fun performRecents(): Boolean = instance?.performGlobalAction(GLOBAL_ACTION_RECENTS) ?: false
        fun performNotifications(): Boolean = instance?.performGlobalAction(GLOBAL_ACTION_NOTIFICATIONS) ?: false
        fun performQuickSettings(): Boolean = instance?.performGlobalAction(GLOBAL_ACTION_QUICK_SETTINGS) ?: false

        /**
         * Lock Screen without touching power button (Android 9+)
         */
        fun performLockScreen(): Boolean {
            val service = instance ?: return false
            return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                service.performGlobalAction(GLOBAL_ACTION_LOCK_SCREEN)
            } else {
                performHome()
            }
        }

        /**
         * Performs horizontal swipe gesture (Next/Previous video in TikTok, Shorts, Reels)
         */
        fun performHorizontalSwipe(toLeft: Boolean = true): Boolean {
            val service = instance ?: return false
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N) return false

            val displayMetrics = service.resources.displayMetrics
            val width = displayMetrics.widthPixels.toFloat()
            val height = displayMetrics.heightPixels.toFloat()
            val centerY = height / 2

            val startX = if (toLeft) width * 0.85f else width * 0.15f
            val endX = if (toLeft) width * 0.15f else width * 0.85f

            val path = Path().apply {
                moveTo(startX, centerY)
                lineTo(endX, centerY)
            }
            val stroke = GestureDescription.StrokeDescription(path, 0, 250)
            val gesture = GestureDescription.Builder().addStroke(stroke).build()
            return service.dispatchGesture(gesture, null, null)
        }

        /**
         * Scan interactive clickable elements on the current active screen
         */
        fun getInteractiveElements(): List<ScreenElement> {
            val service = instance ?: return emptyList()
            val root = service.rootInActiveWindow ?: return emptyList()
            val list = mutableListOf<ScreenElement>()
            fun traverse(node: AccessibilityNodeInfo?) {
                if (node == null) return
                if (node.isClickable && node.isVisibleToUser) {
                    val rect = Rect()
                    node.getBoundsInScreen(rect)
                    if (rect.width() > 0 && rect.height() > 0) {
                        list.add(
                            ScreenElement(
                                text = node.text?.toString() ?: "",
                                contentDescription = node.contentDescription?.toString() ?: "",
                                className = node.className?.toString() ?: "",
                                isClickable = true,
                                bounds = rect
                            )
                        )
                    }
                }
                for (i in 0 until node.childCount) {
                    traverse(node.getChild(i))
                }
            }
            traverse(root)
            return list
        }

        /**
         * Click element by visual index on screen
         */
        fun clickElementByNumber(number: Int): Boolean {
            val elements = getInteractiveElements()
            val target = elements.getOrNull(number - 1) ?: return false
            return tapCoordinates(target.bounds.centerX().toFloat(), target.bounds.centerY().toFloat())
        }
    }
}
