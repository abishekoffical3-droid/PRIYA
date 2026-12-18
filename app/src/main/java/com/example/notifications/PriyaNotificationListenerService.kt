package com.example.notifications

import android.app.Notification
import android.app.PendingIntent
import android.app.RemoteInput
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class IncomingNotification(
    val id: String,
    val sender: String,
    val text: String,
    val appName: String,
    val packageName: String,
    val postTime: Long = System.currentTimeMillis(),
    val replyPendingIntent: PendingIntent? = null,
    val remoteInput: RemoteInput? = null
)

class PriyaNotificationListenerService : NotificationListenerService() {

    override fun onListenerConnected() {
        super.onListenerConnected()
        instance = this
        _isConnected.value = true
        Log.d(TAG, "PriyaNotificationListenerService connected")
    }

    override fun onListenerDisconnected() {
        super.onListenerDisconnected()
        if (instance == this) {
            instance = null
            _isConnected.value = false
        }
        Log.d(TAG, "PriyaNotificationListenerService disconnected")
    }

    override fun onDestroy() {
        super.onDestroy()
        if (instance == this) {
            instance = null
            _isConnected.value = false
        }
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn == null) return

        val pkg = sbn.packageName ?: return
        if (pkg == packageName) return // Ignore self

        val notification = sbn.notification ?: return

        // Ignore ongoing / non-clearable media, foreground services or download progress
        val isOngoing = (notification.flags and Notification.FLAG_ONGOING_EVENT) != 0
        if (isOngoing) return

        val extras = notification.extras ?: return
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim() ?: ""
        val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim()
            ?: extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()?.trim()
            ?: ""

        if (title.isBlank() && text.isBlank()) return

        // Friendly App Name resolution
        val appName = when {
            pkg.contains("whatsapp") -> "WhatsApp"
            pkg.contains("messaging") || pkg.contains("mms") -> "Messages"
            pkg.contains("facebook.orca") -> "Messenger"
            pkg.contains("telegram") -> "Telegram"
            pkg.contains("instagram") -> "Instagram"
            pkg.contains("viber") -> "Viber"
            pkg.contains("signal") -> "Signal"
            else -> {
                try {
                    packageManager.getApplicationLabel(packageManager.getApplicationInfo(pkg, 0)).toString()
                } catch (e: Exception) {
                    pkg
                }
            }
        }

        // Search actions for quick-reply RemoteInput
        var foundReplyPendingIntent: PendingIntent? = null
        var foundRemoteInput: RemoteInput? = null

        notification.actions?.forEach { action ->
            action.remoteInputs?.forEach { ri ->
                if (ri.resultKey != null && ri.allowFreeFormInput) {
                    foundReplyPendingIntent = action.actionIntent
                    foundRemoteInput = ri
                }
            }
        }

        val incoming = IncomingNotification(
            id = "${sbn.key}_${sbn.postTime}",
            sender = if (title.isNotBlank()) title else appName,
            text = text,
            appName = appName,
            packageName = pkg,
            postTime = sbn.postTime,
            replyPendingIntent = foundReplyPendingIntent,
            remoteInput = foundRemoteInput
        )

        _latestNotification.value = incoming

        val currentList = _recentNotifications.value.toMutableList()
        currentList.removeAll { it.id == incoming.id }
        currentList.add(0, incoming)
        if (currentList.size > 20) {
            _recentNotifications.value = currentList.take(20)
        } else {
            _recentNotifications.value = currentList
        }

        Log.d(TAG, "Notification received from ${incoming.sender} ($appName): $text")
    }

    companion object {
        private const val TAG = "PriyaNotification"

        var instance: PriyaNotificationListenerService? = null
            private set

        private val _isConnected = MutableStateFlow(false)
        val isConnected: StateFlow<Boolean> = _isConnected.asStateFlow()

        private val _latestNotification = MutableStateFlow<IncomingNotification?>(null)
        val latestNotification: StateFlow<IncomingNotification?> = _latestNotification.asStateFlow()

        private val _recentNotifications = MutableStateFlow<List<IncomingNotification>>(emptyList())
        val recentNotifications: StateFlow<List<IncomingNotification>> = _recentNotifications.asStateFlow()

        /**
         * Sends a direct reply to the notification without launching the app, using Android RemoteInput.
         */
        fun sendReply(context: Context, notification: IncomingNotification, replyText: String): Boolean {
            val pendingIntent = notification.replyPendingIntent ?: return false
            val remoteInput = notification.remoteInput ?: return false

            return try {
                val intent = Intent()
                val bundle = Bundle().apply {
                    putCharSequence(remoteInput.resultKey, replyText)
                }
                RemoteInput.addResultsToIntent(arrayOf(remoteInput), intent, bundle)
                pendingIntent.send(context, 0, intent)
                Log.d(TAG, "Reply '$replyText' successfully sent to ${notification.sender}")
                true
            } catch (e: Exception) {
                Log.e(TAG, "Error sending notification reply: ${e.message}", e)
                false
            }
        }

        fun findMatchingNotification(
            appFilter: String? = null,
            senderFilter: String? = null
        ): IncomingNotification? {
            val pool = _recentNotifications.value.ifEmpty {
                listOfNotNull(_latestNotification.value)
            }
            if (pool.isEmpty()) return null
            val cleanApp = appFilter?.trim()?.lowercase()?.takeIf { it.isNotBlank() }
            val cleanSender = senderFilter?.trim()?.lowercase()?.takeIf { it.isNotBlank() }

            return pool.firstOrNull { n ->
                val appMatch = cleanApp == null ||
                    n.appName.lowercase().contains(cleanApp) ||
                    n.packageName.lowercase().contains(cleanApp)
                val senderMatch = cleanSender == null ||
                    n.sender.lowercase().contains(cleanSender) ||
                    n.text.lowercase().contains(cleanSender)
                appMatch && senderMatch && n.replyPendingIntent != null && n.remoteInput != null
            } ?: pool.firstOrNull { n ->
                val appMatch = cleanApp == null || n.appName.lowercase().contains(cleanApp) || n.packageName.lowercase().contains(cleanApp)
                val senderMatch = cleanSender == null || n.sender.lowercase().contains(cleanSender)
                appMatch && senderMatch
            }
        }

        fun getRecentNotificationsSummary(appFilter: String? = null, limit: Int = 4): String {
            val pool = _recentNotifications.value.ifEmpty { listOfNotNull(_latestNotification.value) }
            val cleanApp = appFilter?.trim()?.lowercase()?.takeIf { it.isNotBlank() }
            val filtered = if (cleanApp != null) {
                pool.filter { it.appName.lowercase().contains(cleanApp) || it.packageName.lowercase().contains(cleanApp) }
            } else pool

            if (filtered.isEmpty()) {
                return if (cleanApp != null) "No recent messages found for $appFilter." else "No new unread notifications right now."
            }
            return filtered.take(limit).joinToString(" • ") { n ->
                "${n.appName} (${n.sender}): ${n.text.take(90)}"
            }
        }

        fun clearLatest() {
            _latestNotification.value = null
        }
    }
}
