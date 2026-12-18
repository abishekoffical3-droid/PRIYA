package com.example.jarvis

import android.content.Context
import android.content.Intent
import android.provider.AlarmClock

/**
 * J.A.R.V.I.S. Hands-Free Voice Alarms & Quick Timers Dispatcher.
 * Uses official Android AlarmClock intents with zero manual UI taps.
 */
class JarvisAlarmTimerManager(
    private val context: Context,
    private val audioEffects: JarvisAudioEffects
) {
    /**
     * Attempts to parse and execute Alarm or Timer commands from spoken query.
     * Returns Pair(isHandled, spokenFeedback)
     */
    fun parseAndExecute(query: String): Pair<Boolean, String>? {
        val normalized = normalizeDigits(query.lowercase().trim())

        // 0. Show/Open existing Alarms
        if (normalized.contains("alarm dekha") || normalized.contains("alarm khol") ||
            normalized.contains("show alarm") || normalized.contains("open alarm") ||
            normalized.contains("अलार्म देखा") || normalized.contains("अलार्म खोल")
        ) {
            return showAlarms()
        }

        // 1. Timer Intent Check ("timer lagaide 5 minute", "५ मिनेटको टाइमर", "timer 10 min")
        if (normalized.contains("timer") || normalized.contains("टाइम") || normalized.contains("काउन्टडाउन")) {
            val seconds = extractTimerSeconds(normalized)
            if (seconds > 0) {
                return setTimer(seconds, "Priya Voice Timer")
            }
        }

        // 2. Alarm Intent Check ("alarm lagaide 6 baje", "set alarm 7:30", "६ बजेको अलार्म लगाऊ", "wake me up at 6")
        val isAlarmTrigger = normalized.contains("alarm") || normalized.contains("अलार्म") ||
                normalized.contains("उठाउ") || normalized.contains("ब्युझाउ") ||
                normalized.contains("wake me up") || normalized.contains("baje") || normalized.contains("बजे")

        if (isAlarmTrigger) {
            val time = extractAlarmTime(normalized)
            if (time != null) {
                return setAlarm(time.first, time.second, "Priya Alarm")
            }
        }

        return null
    }

    fun showAlarms(): Pair<Boolean, String> {
        return try {
            val intent = Intent(AlarmClock.ACTION_SHOW_ALARMS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            audioEffects.playActionConfirmed()
            Pair(true, "Opening your alarms, Boss! ⏰")
        } catch (e: Exception) {
            Pair(false, "Could not open alarms: ${e.message}")
        }
    }

    fun setAlarm(hour: Int, minutes: Int, message: String = "Priya Alarm"): Pair<Boolean, String> {
        return try {
            val intent = Intent(AlarmClock.ACTION_SET_ALARM).apply {
                putExtra(AlarmClock.EXTRA_HOUR, hour)
                putExtra(AlarmClock.EXTRA_MINUTES, minutes)
                putExtra(AlarmClock.EXTRA_MESSAGE, message)
                putExtra(AlarmClock.EXTRA_SKIP_UI, false)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            audioEffects.playActionConfirmed()
            val formattedTime = String.format(java.util.Locale.ROOT, "%02d:%02d", hour, minutes)
            Pair(true, "Alarm set for $formattedTime, Boss! Timely uthnus hai! ⏰💕")
        } catch (e: Exception) {
            Pair(false, "Could not set alarm: ${e.message}")
        }
    }

    fun setTimer(lengthSeconds: Int, message: String = "Priya Timer"): Pair<Boolean, String> {
        return try {
            val intent = Intent(AlarmClock.ACTION_SET_TIMER).apply {
                putExtra(AlarmClock.EXTRA_LENGTH, lengthSeconds)
                putExtra(AlarmClock.EXTRA_MESSAGE, message)
                putExtra(AlarmClock.EXTRA_SKIP_UI, false)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            audioEffects.playActionConfirmed()
            val mins = lengthSeconds / 60
            val secRemaining = lengthSeconds % 60
            val timeLabel = if (mins > 0 && secRemaining > 0) "$mins min $secRemaining sec"
            else if (mins > 0) "$mins minutes"
            else "$lengthSeconds seconds"
            Pair(true, "Timer started for $timeLabel, Boss! ⏳")
        } catch (e: Exception) {
            Pair(false, "Could not set timer: ${e.message}")
        }
    }

    private fun normalizeDigits(text: String): String {
        val nepaliDigits = charArrayOf('०', '१', '२', '३', '४', '५', '६', '७', '८', '९')
        var result = text
        for (i in nepaliDigits.indices) {
            result = result.replace(nepaliDigits[i], ('0' + i))
        }
        return result
    }

    private fun extractTimerSeconds(text: String): Int {
        val minuteRegex = Regex("(\\d+)\\s*(?:min|minute|मिनेट)")
        val match = minuteRegex.find(text)
        if (match != null) {
            return match.groupValues[1].toIntOrNull()?.times(60) ?: 0
        }
        val secondRegex = Regex("(\\d+)\\s*(?:sec|second|सेकेन्ड)")
        val secMatch = secondRegex.find(text)
        if (secMatch != null) {
            return secMatch.groupValues[1].toIntOrNull() ?: 0
        }
        // Generic digit fallback if word "timer" is present (e.g. "timer 5")
        val genericDigit = Regex("timer\\s*(?:lagaide|lagau|for)?\\s*(\\d+)").find(text)
        if (genericDigit != null) {
            return genericDigit.groupValues[1].toIntOrNull()?.times(60) ?: 0
        }
        return 0
    }

    private fun extractAlarmTime(text: String): Pair<Int, Int>? {
        val isAm = text.contains("am") || text.contains("bihana") || text.contains("bihaan") ||
                text.contains("बिहान") || text.contains("morning") || text.contains("प्रभात")
        val isPm = text.contains("pm") || text.contains("दिउँसो") || text.contains("साँझ") ||
                text.contains("राति") || text.contains("sanjha") || text.contains("saajha") ||
                text.contains("rati") || text.contains("night") || text.contains("evening") ||
                text.contains("diuso")

        // 1. e.g. "6:30", "07:45", "6.30"
        val colonRegex = Regex("(\\d{1,2})[:.](\\d{2})")
        val colonMatch = colonRegex.find(text)
        if (colonMatch != null) {
            var hour = colonMatch.groupValues[1].toIntOrNull() ?: return null
            val min = colonMatch.groupValues[2].toIntOrNull() ?: 0
            if (isPm && hour < 12) hour += 12
            if (isAm && hour == 12) hour = 0
            return Pair(hour.coerceIn(0, 23), min.coerceIn(0, 59))
        }

        // 2. e.g. "6 baje", "7 am", "8 pm", "६ बजे"
        val hourRegex = Regex("(\\d{1,2})\\s*(?:baje|am|pm|बजे|o'clock)")
        val hourMatch = hourRegex.find(text)
        if (hourMatch != null) {
            var hour = hourMatch.groupValues[1].toIntOrNull() ?: return null
            if (isPm && hour < 12) hour += 12
            if (isAm && hour == 12) hour = 0
            return Pair(hour.coerceIn(0, 23), 0)
        }

        // 3. e.g. "alarm 6", "alarm lagaide 7", "set alarm for 6"
        val directAlarmRegex = Regex("(?:alarm|अलार्म)\\s*(?:lagaide|lagau|rakhide|set gara|set|for|at)?\\s*(\\d{1,2})")
        val directMatch = directAlarmRegex.find(text)
        if (directMatch != null) {
            var hour = directMatch.groupValues[1].toIntOrNull() ?: return null
            if (isPm && hour < 12) hour += 12
            if (isAm && hour == 12) hour = 0
            return Pair(hour.coerceIn(0, 23), 0)
        }

        return null
    }
}
