package com.example.notifications

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.R
import com.example.data.security.SecureStorageManager
import java.util.Calendar

/**
 * Metadata and specifications for PRIYA AI's 5 daily companion notifications.
 */
enum class NotificationSlot(
    val slotId: Int,
    val hour: Int,
    val minute: Int,
    val slotNameNepali: String,
    val slotNameEnglish: String,
    val emoji: String,
    val timeLabel: String,
    val sampleTitle: String,
    val sampleBody: String
) {
    MORNING(
        slotId = 101,
        hour = 8,
        minute = 0,
        slotNameNepali = "Morning Energy & Motivation",
        slotNameEnglish = "Morning Wakeup & Goals",
        emoji = "🌅",
        timeLabel = "08:00 AM",
        sampleTitle = "Good Morning, Boss! 🌅",
        sampleBody = "Start your day with high energy! What is your main priority today? Tell me anytime!"
    ),
    MIDDAY(
        slotId = 102,
        hour = 11,
        minute = 30,
        slotNameNepali = "Midday Focus & Wellness",
        slotNameEnglish = "Midday Focus & Hydration",
        emoji = "⚡",
        timeLabel = "11:30 AM",
        sampleTitle = "How is your focus, Boss? ⚡",
        sampleBody = "Take a short screen break and stay hydrated. Need any reminder or timer set?"
    ),
    AFTERNOON(
        slotId = 103,
        hour = 14,
        minute = 30,
        slotNameNepali = "Afternoon Boost & Music",
        slotNameEnglish = "Afternoon Boost & Music",
        emoji = "🎶",
        timeLabel = "02:30 PM",
        sampleTitle = "Afternoon Recharge, Boss! 💡",
        sampleBody = "Feeling a dip in energy? Say 'Priya play music' and enjoy your favorite tracks hands-free!"
    ),
    EVENING(
        slotId = 104,
        hour = 18,
        minute = 30,
        slotNameNepali = "Evening Care & Reflection",
        slotNameEnglish = "Evening Care & Reflection",
        emoji = "🌆",
        timeLabel = "06:30 PM",
        sampleTitle = "Good Evening, Boss! 🌆",
        sampleBody = "Great job on your hard work today! Take some time to unwind and relax."
    ),
    NIGHT(
        slotId = 105,
        hour = 22,
        minute = 0,
        slotNameNepali = "Night Wind-Down & Sleep",
        slotNameEnglish = "Night Wind-Down & Sleep",
        emoji = "🌙",
        timeLabel = "10:00 PM",
        sampleTitle = "Good Night, Boss! 🌙✨",
        sampleBody = "Rest well and recharge for tomorrow. Have peaceful dreams! Sleep tight!"
    );

    companion object {
        fun fromId(id: Int): NotificationSlot? = entries.firstOrNull { it.slotId == id }
    }
}

data class DailyNotificationMessage(
    val title: String,
    val body: String
)

/**
 * Manages scheduling, rendering, and lifecycle of PRIYA AI's 5 daily companion notifications.
 */
class DailyNotificationManager(
    private val context: Context,
    private val secureStorage: SecureStorageManager
) {
    private val notificationManager =
        context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    private val alarmManager =
        context.getSystemService(Context.ALARM_SERVICE) as AlarmManager

    init {
        createNotificationChannel()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                CHANNEL_NAME,
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = CHANNEL_DESC
                enableLights(true)
                lightColor = Color.parseColor("#E50914") // Priya Crimson
                enableVibration(true)
                vibrationPattern = longArrayOf(0, 250, 150, 250)
                setShowBadge(true)
            }
            notificationManager.createNotificationChannel(channel)
        }
    }

    fun isDailyNotificationsEnabled(): Boolean {
        return secureStorage.getBoolean(KEY_DAILY_NOTIFICATIONS_ENABLED, true)
    }

    fun setDailyNotificationsEnabled(enabled: Boolean) {
        secureStorage.saveBoolean(KEY_DAILY_NOTIFICATIONS_ENABLED, enabled)
        if (enabled) {
            scheduleAllDailyNotifications()
        } else {
            cancelAllDailyNotifications()
        }
    }

    /**
     * Schedules all 5 daily notification slots.
     */
    fun scheduleAllDailyNotifications() {
        if (!isDailyNotificationsEnabled()) {
            Log.d(TAG, "Daily notifications are disabled by user.")
            return
        }

        NotificationSlot.entries.forEach { slot ->
            scheduleNotificationForSlot(slot)
        }
        Log.d(TAG, "All 5 daily notifications successfully scheduled.")
    }

    /**
     * Schedules a single slot for its upcoming scheduled time (today or tomorrow).
     */
    fun scheduleNotificationForSlot(slot: NotificationSlot) {
        try {
            val now = Calendar.getInstance()
            val target = Calendar.getInstance().apply {
                set(Calendar.HOUR_OF_DAY, slot.hour)
                set(Calendar.MINUTE, slot.minute)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
                if (before(now)) {
                    add(Calendar.DAY_OF_YEAR, 1)
                }
            }

            val intent = Intent(context, DailyNotificationReceiver::class.java).apply {
                action = ACTION_FIRE_DAILY_NOTIFICATION
                putExtra(EXTRA_SLOT_ID, slot.slotId)
            }

            val pendingIntent = PendingIntent.getBroadcast(
                context,
                slot.slotId,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                if (alarmManager.canScheduleExactAlarms()) {
                    try {
                        alarmManager.setExactAndAllowWhileIdle(
                            AlarmManager.RTC_WAKEUP,
                            target.timeInMillis,
                            pendingIntent
                        )
                    } catch (se: SecurityException) {
                        alarmManager.setAndAllowWhileIdle(
                            AlarmManager.RTC_WAKEUP,
                            target.timeInMillis,
                            pendingIntent
                        )
                    }
                } else {
                    alarmManager.setAndAllowWhileIdle(
                        AlarmManager.RTC_WAKEUP,
                        target.timeInMillis,
                        pendingIntent
                    )
                }
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                try {
                    alarmManager.setExactAndAllowWhileIdle(
                        AlarmManager.RTC_WAKEUP,
                        target.timeInMillis,
                        pendingIntent
                    )
                } catch (se: SecurityException) {
                    alarmManager.setAndAllowWhileIdle(
                        AlarmManager.RTC_WAKEUP,
                        target.timeInMillis,
                        pendingIntent
                    )
                }
            } else {
                try {
                    alarmManager.setExact(
                        AlarmManager.RTC_WAKEUP,
                        target.timeInMillis,
                        pendingIntent
                    )
                } catch (se: SecurityException) {
                    alarmManager.set(
                        AlarmManager.RTC_WAKEUP,
                        target.timeInMillis,
                        pendingIntent
                    )
                }
            }

            Log.d(TAG, "Scheduled ${slot.name} for ${target.time}")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to schedule slot ${slot.name}", e)
        }
    }

    /**
     * Cancels all 5 scheduled alarms.
     */
    fun cancelAllDailyNotifications() {
        NotificationSlot.entries.forEach { slot ->
            try {
                val intent = Intent(context, DailyNotificationReceiver::class.java).apply {
                    action = ACTION_FIRE_DAILY_NOTIFICATION
                    putExtra(EXTRA_SLOT_ID, slot.slotId)
                }
                val pendingIntent = PendingIntent.getBroadcast(
                    context,
                    slot.slotId,
                    intent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                alarmManager.cancel(pendingIntent)
            } catch (e: Exception) {
                Log.e(TAG, "Error cancelling slot ${slot.name}", e)
            }
        }
        Log.d(TAG, "All 5 daily notifications cancelled.")
    }

    /**
     * Shows the notification for the given slot with personalized, rotating text.
     */
    fun showNotificationForSlot(slot: NotificationSlot) {
        val message = getRotatingMessage(slot)
        showNotification(slot.slotId, message.title, message.body, slot)
    }

    /**
     * Instant test notification triggering so the user can verify immediately.
     */
    fun sendTestNotification(slot: NotificationSlot? = null): NotificationSlot {
        val targetSlot = slot ?: run {
            // Pick slot based on current hour
            val currentHour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
            when {
                currentHour < 10 -> NotificationSlot.MORNING
                currentHour < 13 -> NotificationSlot.MIDDAY
                currentHour < 16 -> NotificationSlot.AFTERNOON
                currentHour < 21 -> NotificationSlot.EVENING
                else -> NotificationSlot.NIGHT
            }
        }

        val message = getRotatingMessage(targetSlot)
        showNotification(
            notificationId = TEST_NOTIFICATION_ID,
            title = "🔔 [Test] ${message.title}",
            body = message.body,
            slot = targetSlot
        )
        return targetSlot
    }

    private fun showNotification(
        notificationId: Int,
        title: String,
        body: String,
        slot: NotificationSlot
    ) {
        try {
            // Intent when clicking the notification body
            val tapIntent = Intent(context, MainActivity::class.java).apply {
                action = ACTION_DAILY_NOTIFICATION
                putExtra(EXTRA_SLOT_ID, slot.slotId)
                putExtra(EXTRA_NOTIFICATION_TITLE, title)
                putExtra(EXTRA_NOTIFICATION_BODY, body)
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val tapPendingIntent = PendingIntent.getActivity(
                context,
                notificationId,
                tapIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            // Quick Action 1: Start Voice Mode
            val voiceIntent = Intent(context, MainActivity::class.java).apply {
                action = ACTION_DAILY_NOTIFICATION
                putExtra(EXTRA_START_VOICE, true)
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val voicePendingIntent = PendingIntent.getActivity(
                context,
                notificationId + 1000,
                voiceIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            // Quick Action 2: Open Chat
            val chatIntent = Intent(context, MainActivity::class.java).apply {
                action = ACTION_DAILY_NOTIFICATION
                putExtra(EXTRA_OPEN_CHAT, true)
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val chatPendingIntent = PendingIntent.getActivity(
                context,
                notificationId + 2000,
                chatIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val builder = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.mipmap.ic_launcher)
                .setContentTitle(title)
                .setContentText(body)
                .setStyle(NotificationCompat.BigTextStyle().bigText(body))
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .setColor(Color.parseColor("#E50914"))
                .setAutoCancel(true)
                .setContentIntent(tapPendingIntent)
                .addAction(
                    android.R.drawable.ic_btn_speak_now,
                    "Speak with Priya 🎙️",
                    voicePendingIntent
                )
                .addAction(
                    android.R.drawable.ic_menu_send,
                    "Open Chat 💬",
                    chatPendingIntent
                )

            notificationManager.notify(notificationId, builder.build())
            Log.d(TAG, "Notification shown successfully: $title")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to display notification", e)
        }
    }

    /**
     * Resolves rotating personalized messages for a given slot.
     */
    fun getRotatingMessage(slot: NotificationSlot): DailyNotificationMessage {
        val userName = secureStorage.getString("auth_user_name", "").ifBlank {
            "Boss"
        }
        val dayOfYear = Calendar.getInstance().get(Calendar.DAY_OF_YEAR)

        val messages = when (slot) {
            NotificationSlot.MORNING -> listOf(
                DailyNotificationMessage(
                    title = "Good Morning, $userName! 🌅",
                    body = "Start your day with high energy! What is your main priority today? Tell me anytime!"
                ),
                DailyNotificationMessage(
                    title = "Fresh Morning, New Potential! ☀️",
                    body = "Good morning $userName! The day is wide open for success. Let's make it productive!"
                ),
                DailyNotificationMessage(
                    title = "Morning Coffee & Focus, $userName ☕",
                    body = "Grab your favorite morning beverage and set your priorities. I'm ready to assist you!"
                ),
                DailyNotificationMessage(
                    title = "Positive Energy Morning 🌸",
                    body = "Step into the day with determination, $userName! You've got this!"
                )
            )

            NotificationSlot.MIDDAY -> listOf(
                DailyNotificationMessage(
                    title = "How is your focus, $userName? ⚡",
                    body = "Take a short screen break, stretch, and stay hydrated. Wellness comes first!"
                ),
                DailyNotificationMessage(
                    title = "Midday Focus Time 🎯",
                    body = "Any pending tasks or meetings? Priya can set timers and reminders hands-free!"
                ),
                DailyNotificationMessage(
                    title = "Hydration Check, $userName 💧",
                    body = "Working hard? Remember to drink a glass of fresh water to keep your mind sharp!"
                ),
                DailyNotificationMessage(
                    title = "Halfway Through the Day 🚀",
                    body = "Great progress so far! Keep up the momentum, Priya is right here with you."
                )
            )

            NotificationSlot.AFTERNOON -> listOf(
                DailyNotificationMessage(
                    title = "Afternoon Energy Boost, $userName! 💡",
                    body = "Mid-afternoon slump? Say 'Priya play music' and re-energize your focus!"
                ),
                DailyNotificationMessage(
                    title = "Hands-Free Voice Action 🎙️",
                    body = "Did you know? Priya can open apps, make calls, and send messages hands-free!"
                ),
                DailyNotificationMessage(
                    title = "Quick Refresh Break ☕",
                    body = "Take 5 minutes away from the screen. Ask Priya any curious question or trivia!"
                ),
                DailyNotificationMessage(
                    title = "Power Through the Afternoon 🎶",
                    body = "Let's finish today's to-do list strong. Tell Priya what you need next!"
                )
            )

            NotificationSlot.EVENING -> listOf(
                DailyNotificationMessage(
                    title = "Good Evening, $userName! 🌆",
                    body = "Great job on your hard work today! Take some time to unwind and relax."
                ),
                DailyNotificationMessage(
                    title = "Reflect & Unwind 🛋️",
                    body = "Review what went well today, $userName. Proud of your dedication!"
                ),
                DailyNotificationMessage(
                    title = "Peaceful Evening Hours 🌇",
                    body = "Time to step away from intense work and enjoy quality evening time."
                ),
                DailyNotificationMessage(
                    title = "Rest & Reconnect ☕",
                    body = "End of another productive day. If anything remains, tomorrow brings fresh opportunities!"
                )
            )

            NotificationSlot.NIGHT -> listOf(
                DailyNotificationMessage(
                    title = "Good Night, $userName! 🌙✨",
                    body = "Rest well and recharge for tomorrow. Have peaceful dreams! Sleep tight!"
                ),
                DailyNotificationMessage(
                    title = "Restful Sleep Awaits 😴",
                    body = "Turn off screens and let your eyes rest, $userName. Tomorrow is another great day."
                ),
                DailyNotificationMessage(
                    title = "Sweet Dreams, $userName 💫",
                    body = "Sleep with a peaceful mind. I'll be right here ready to assist you tomorrow morning!"
                ),
                DailyNotificationMessage(
                    title = "Night Reflection 🌌",
                    body = "Thank you for spending time with Priya today. May all your dreams succeed. Good night!"
                )
            )
        }

        val index = (dayOfYear + slot.slotId) % messages.size
        return messages[index]
    }

    companion object {
        const val TAG = "DailyNotificationMgr"
        const val CHANNEL_ID = "priya_daily_companion_channel"
        const val CHANNEL_NAME = "PRIYA AI Daily Companion"
        const val CHANNEL_DESC = "PRIYA AI 5 daily motivational and lifestyle notifications"

        const val KEY_DAILY_NOTIFICATIONS_ENABLED = "daily_notifications_enabled"

        const val ACTION_FIRE_DAILY_NOTIFICATION = "com.example.action.FIRE_DAILY_NOTIFICATION"
        const val ACTION_DAILY_NOTIFICATION = "com.example.action.DAILY_NOTIFICATION"

        const val EXTRA_SLOT_ID = "extra_slot_id"
        const val EXTRA_NOTIFICATION_TITLE = "extra_notification_title"
        const val EXTRA_NOTIFICATION_BODY = "extra_notification_body"
        const val EXTRA_START_VOICE = "extra_start_voice"
        const val EXTRA_OPEN_CHAT = "extra_open_chat"

        const val TEST_NOTIFICATION_ID = 999
    }
}
