package com.example.actions

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.CountDownTimer
import android.provider.AlarmClock
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Calendar

data class ActiveTimerState(
    val label: String,
    val durationSeconds: Int,
    var remainingSeconds: Int,
    val startTimestamp: Long,
    val isRunning: Boolean
)

data class ScheduledReminderItem(
    val id: Int,
    val note: String,
    val triggerTimeMs: Long,
    val timeLabel: String
)

class TimerReminderManager(private val context: Context) {

    private val _activeTimer = MutableStateFlow<ActiveTimerState?>(null)
    val activeTimer: StateFlow<ActiveTimerState?> = _activeTimer.asStateFlow()

    private val _scheduledReminders = MutableStateFlow<List<ScheduledReminderItem>>(emptyList())
    val scheduledReminders: StateFlow<List<ScheduledReminderItem>> = _scheduledReminders.asStateFlow()

    private var inAppCountDown: CountDownTimer? = null
    var onTimerFinishedCallback: ((String) -> Unit)? = null

    /**
     * Parses natural language timer command and sets a timer using Android AlarmClock API
     * and in-app countdown tracker.
     */
    fun parseAndSetTimer(query: String): Pair<Boolean, String> {
        val lower = query.lowercase().trim()
        val seconds = extractSecondsFromQuery(lower)

        if (seconds <= 0) {
            return Pair(false, "Please specify the timer duration (e.g. '10 minutes' or '30 seconds').")
        }

        val minutes = seconds / 60
        val remainingSecs = seconds % 60
        val durationLabel = if (minutes > 0 && remainingSecs > 0) {
            "$minutes min $remainingSecs sec"
        } else if (minutes > 0) {
            "$minutes min"
        } else {
            "$seconds sec"
        }

        // 1. Launch official Android Clock Timer
        try {
            val intent = Intent(AlarmClock.ACTION_SET_TIMER).apply {
                putExtra(AlarmClock.EXTRA_LENGTH, seconds)
                putExtra(AlarmClock.EXTRA_MESSAGE, "PRIYA AI: $durationLabel Timer")
                putExtra(AlarmClock.EXTRA_SKIP_UI, true)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        } catch (e: Exception) {
            Log.w("TimerReminder", "AlarmClock intent failed, using in-app timer fallback: ${e.message}")
        }

        // 2. Start internal in-app countdown for Priya voice alerting & state tracking
        inAppCountDown?.cancel()
        val timerState = ActiveTimerState(
            label = durationLabel,
            durationSeconds = seconds,
            remainingSeconds = seconds,
            startTimestamp = System.currentTimeMillis(),
            isRunning = true
        )
        _activeTimer.value = timerState

        inAppCountDown = object : CountDownTimer((seconds * 1000).toLong(), 1000) {
            override fun onTick(millisUntilFinished: Long) {
                val rem = (millisUntilFinished / 1000).toInt()
                _activeTimer.value = _activeTimer.value?.copy(remainingSeconds = rem)
            }

            override fun onFinish() {
                _activeTimer.value = null
                onTimerFinishedCallback?.invoke("Boss! Aapka $durationLabel timer pura ho gaya!")
            }
        }.start()

        return Pair(true, "Timer set for $durationLabel, Boss!")
    }

    /**
     * Checks remaining time on current timer.
     */
    fun checkTimerRemaining(): Pair<Boolean, String> {
        val timer = _activeTimer.value
        if (timer == null || !timer.isRunning || timer.remainingSeconds <= 0) {
            return Pair(false, "No active timer is currently running, Boss.")
        }

        val rem = timer.remainingSeconds
        val mins = rem / 60
        val secs = rem % 60
        val text = if (mins > 0) "$mins min $secs sec" else "$secs sec"
        return Pair(true, "$text remaining on the timer, Boss!")
    }

    /**
     * Cancels active timer.
     */
    fun cancelActiveTimer(): Pair<Boolean, String> {
        if (_activeTimer.value == null) {
            return Pair(false, "No active timer to cancel, Boss.")
        }
        inAppCountDown?.cancel()
        inAppCountDown = null
        _activeTimer.value = null
        return Pair(true, "Timer cancelled, Boss!")
    }

    /**
     * Parses natural language reminder (e.g. "Remind me at 7 PM", "बेलुका ७ बजे सम्झाउ").
     */
    fun parseAndSetReminder(query: String): Pair<Boolean, String> {
        val lower = query.lowercase().trim()
        val calendar = Calendar.getInstance()

        // Extract hour
        var targetHour = -1
        var targetMinute = 0

        val timeRegex = Regex("(\\d{1,2})(?::(\\d{2}))?\\s*(am|pm|बजे)?")
        val match = timeRegex.find(lower)

        if (match != null) {
            val hourRaw = match.groupValues[1].toIntOrNull() ?: 12
            val minRaw = match.groupValues[2].toIntOrNull() ?: 0
            val amPm = match.groupValues[3]

            targetHour = hourRaw
            targetMinute = minRaw

            if (amPm.equals("pm", ignoreCase = true) || lower.contains("बेलुका") || lower.contains("दिउँसो")) {
                if (targetHour < 12) targetHour += 12
            } else if (amPm.equals("am", ignoreCase = true) || lower.contains("बिहान")) {
                if (targetHour == 12) targetHour = 0
            }
        } else {
            // Default 1 hour later
            calendar.add(Calendar.HOUR_OF_DAY, 1)
            targetHour = calendar.get(Calendar.HOUR_OF_DAY)
            targetMinute = calendar.get(Calendar.MINUTE)
        }

        calendar.set(Calendar.HOUR_OF_DAY, targetHour)
        calendar.set(Calendar.MINUTE, targetMinute)
        calendar.set(Calendar.SECOND, 0)

        // If time already passed today, schedule for tomorrow
        if (calendar.timeInMillis <= System.currentTimeMillis()) {
            calendar.add(Calendar.DAY_OF_YEAR, 1)
        }

        val note = query
            .replace(Regex("remind me (to|at|about)?", RegexOption.IGNORE_CASE), "")
            .replace(Regex("सम्झाउ|सम्झाइदेउ|याद दिलाउ", RegexOption.IGNORE_CASE), "")
            .trim()
            .ifBlank { "Reminder" }

        val formattedTime = String.format("%02d:%02d", targetHour, targetMinute)

        // Launch AlarmClock set alarm intent
        try {
            val intent = Intent(AlarmClock.ACTION_SET_ALARM).apply {
                putExtra(AlarmClock.EXTRA_HOUR, targetHour)
                putExtra(AlarmClock.EXTRA_MINUTES, targetMinute)
                putExtra(AlarmClock.EXTRA_MESSAGE, "PRIYA: $note")
                putExtra(AlarmClock.EXTRA_SKIP_UI, true)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        } catch (e: Exception) {
            Log.w("TimerReminder", "AlarmClock intent failed: ${e.message}")
        }

        val item = ScheduledReminderItem(
            id = (System.currentTimeMillis() % 100000).toInt(),
            note = note,
            triggerTimeMs = calendar.timeInMillis,
            timeLabel = formattedTime
        )

        _scheduledReminders.value = _scheduledReminders.value + item

        return Pair(true, "Reminder set for $formattedTime: '$note', Boss!")
    }

    private fun extractSecondsFromQuery(query: String): Int {
        var totalSecs = 0

        // Hours
        val hourMatch = Regex("(\\d+)\\s*(hour|घण्टा|घन्टा|hr)").find(query)
        if (hourMatch != null) {
            totalSecs += (hourMatch.groupValues[1].toIntOrNull() ?: 0) * 3600
        }

        // Minutes
        val minMatch = Regex("(\\d+)\\s*(minute|मिनेट|min|m)").find(query)
        if (minMatch != null) {
            totalSecs += (minMatch.groupValues[1].toIntOrNull() ?: 0) * 60
        }

        // Seconds
        val secMatch = Regex("(\\d+)\\s*(second|सेकेन्ड|सेकेण्ड|sec|s)").find(query)
        if (secMatch != null) {
            totalSecs += (secMatch.groupValues[1].toIntOrNull() ?: 0)
        }

        // Standalone number check if minutes implied (e.g. "10 timer")
        if (totalSecs == 0) {
            val plainNum = Regex("(\\d+)").find(query)
            if (plainNum != null) {
                totalSecs = (plainNum.groupValues[1].toIntOrNull() ?: 0) * 60
            }
        }

        return totalSecs
    }
}
