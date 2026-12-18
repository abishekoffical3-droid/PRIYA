package com.example.jarvis

import android.util.Log

/**
 * Audio effects manager. Kept silent to prevent irritating beep/pip tones on clicks and actions.
 */
object JarvisAudioEffects {
    private const val TAG = "JarvisAudioEffects"
    var isSoundEffectsEnabled: Boolean = false

    fun playProtocolEngaged() {
        // Silenced: Avoid annoying beep sounds on screen clicks
    }

    fun playActionConfirmed() {
        // Silenced: Avoid annoying beep sounds on screen clicks
    }

    fun playTelemetryPing() {
        // Silenced: Avoid annoying beep sounds on screen clicks
    }

    fun playWarningBeep() {
        // Silenced
    }

    fun playWarningAlarm() {
        // Silenced
    }
}
