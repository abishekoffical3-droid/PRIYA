package com.example.notifications

import android.content.Context
import com.example.accessibility.PriyaAccessibilityService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class PendingMessageReply(
    val notification: IncomingNotification,
    val draftReply: String,
    val timestamp: Long = System.currentTimeMillis()
)

class MessageAssistantManager(private val context: Context) {

    private val _pendingReply = MutableStateFlow<PendingMessageReply?>(null)
    val pendingReply: StateFlow<PendingMessageReply?> = _pendingReply.asStateFlow()

    private val _lastActionStatus = MutableStateFlow<String>("")
    val lastActionStatus: StateFlow<String> = _lastActionStatus.asStateFlow()

    /**
     * Reads the most recent notification in natural speech format.
     */
    fun getRecentNotificationSummary(): String? {
        val notif = PriyaNotificationListenerService.latestNotification.value
            ?: PriyaNotificationListenerService.recentNotifications.value.firstOrNull()
            ?: return null

        return "Boss, ${notif.appName} par ${notif.sender} ka message aaya hai: \"${notif.text}\". Kya main iska reply bhej dun?"
    }

    /**
     * Prepares a draft reply and requires user confirmation before sending.
     */
    fun prepareReply(rawReplyCommand: String): Pair<Boolean, String> {
        val notif = PriyaNotificationListenerService.latestNotification.value
            ?: PriyaNotificationListenerService.recentNotifications.value.firstOrNull()

        if (notif == null) {
            return Pair(false, "No new messages found to reply to right now, Boss.")
        }

        // Clean user speech to extract only message body
        val cleanedReply = cleanReplyText(rawReplyCommand)
        if (cleanedReply.isBlank()) {
            return Pair(false, "Please say clearly what message you would like to send.")
        }

        _pendingReply.value = PendingMessageReply(
            notification = notif,
            draftReply = cleanedReply
        )

        return Pair(
            true,
            "Main ${notif.sender} ko '${cleanedReply}' bhej rahi hoon. Kya bhej dun Boss? (Boliye: Haan ya Send kar do)"
        )
    }

    /**
     * Executes the pending reply after user confirmation.
     */
    suspend fun confirmAndSend(): Pair<Boolean, String> {
        val pending = _pendingReply.value
            ?: return Pair(false, "No message ready to send, Boss.")

        _lastActionStatus.value = "Sending reply to ${pending.notification.sender}..."

        // Strategy 1: Direct RemoteInput notification reply (official, fastest, background-friendly)
        val sentDirect = PriyaNotificationListenerService.sendReply(
            context,
            pending.notification,
            pending.draftReply
        )

        if (sentDirect) {
            _pendingReply.value = null
            _lastActionStatus.value = "Reply sent to ${pending.notification.sender}"
            return Pair(true, "Haan Boss, message bhej diya! (Reply sent: '${pending.draftReply}')")
        }

        // Strategy 2: If notification direct reply is not possible, use Accessibility Engine
        // to open app, find input field, type, and tap Send
        val sentViaAccessibility = sendViaAccessibility(pending.notification, pending.draftReply)
        _pendingReply.value = null

        return if (sentViaAccessibility) {
            _lastActionStatus.value = "Reply sent via accessibility to ${pending.notification.sender}"
            return Pair(true, "Haan Boss, app ke through message bhej diya! (Reply sent: '${pending.draftReply}')")
        } else {
            _lastActionStatus.value = "Failed to send reply to ${pending.notification.sender}"
            Pair(false, "Could not send message. Please ensure Notification Access or Accessibility is enabled.")
        }
    }

    fun cancelPendingReply(): String {
        _pendingReply.value = null
        _lastActionStatus.value = "Reply cancelled"
        return "Theek hai Boss, message cancel kar diya."
    }

    private suspend fun sendViaAccessibility(notification: IncomingNotification, replyText: String): Boolean {
        if (!PriyaAccessibilityService.isAccessibilityEnabled.value) return false

        try {
            // Launch target messaging app
            val pm = context.packageManager
            val intent = pm.getLaunchIntentForPackage(notification.packageName) ?: return false
            intent.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)

            kotlinx.coroutines.delay(2000)

            // Look for editable message field
            val typed = PriyaAccessibilityService.typeTextInFocusedOrEditable(replyText)
            if (typed) {
                kotlinx.coroutines.delay(500)
                // Tap Send button (common IDs or descriptions)
                val sent = PriyaAccessibilityService.clickElementByText("send") ||
                        PriyaAccessibilityService.clickElementByText("पठाउनुहोस्") ||
                        PriyaAccessibilityService.clickElementByText("पठाउ")
                return sent
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
        return false
    }

    private fun cleanReplyText(input: String): String {
        return input
            .replace("tell him", "", ignoreCase = true)
            .replace("tell her", "", ignoreCase = true)
            .replace("tell them", "", ignoreCase = true)
            .replace("reply that", "", ignoreCase = true)
            .replace("reply", "", ignoreCase = true)
            .replace("bhandeu", "", ignoreCase = true)
            .replace("bhandeu na", "", ignoreCase = true)
            .replace("bhanideu", "", ignoreCase = true)
            .replace("bhana", "", ignoreCase = true)
            .replace("भन्दै देउ", "", ignoreCase = true)
            .replace("भनिदेउ", "", ignoreCase = true)
            .replace("भन", "", ignoreCase = true)
            .replace("जवाफ देउ", "", ignoreCase = true)
            .replace("यसको जवाफ", "", ignoreCase = true)
            .replace("lekhideu", "", ignoreCase = true)
            .replace("lekhi deu", "", ignoreCase = true)
            .replace("लेखिदेउ", "", ignoreCase = true)
            .trim()
    }
}
