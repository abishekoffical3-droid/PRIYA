package com.example.jarvis

import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.net.Uri
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * J.A.R.V.I.S. Emergency "Red Alert" & SOS Safety Protocol Manager.
 * Instantly triggers acoustic siren, SOS flashlight strobe, and initiates emergency call/SMS.
 */
class JarvisEmergencyManager(
    private val context: Context,
    private val audioEffects: JarvisAudioEffects,
    private val protocolManager: JarvisProtocolManager
) {
    private val prefs: SharedPreferences =
        context.getSharedPreferences("jarvis_emergency_prefs", Context.MODE_PRIVATE)

    private val coroutineScope = CoroutineScope(Dispatchers.Main + SupervisorJob())
    private var strobeJob: Job? = null

    private val _isRedAlertActive = MutableStateFlow(false)
    val isRedAlertActive: StateFlow<Boolean> = _isRedAlertActive

    private val _emergencyContactPhone = MutableStateFlow(
        prefs.getString(KEY_EMERGENCY_PHONE, "100") ?: "100"
    )
    val emergencyContactPhone: StateFlow<String> = _emergencyContactPhone

    companion object {
        private const val KEY_EMERGENCY_PHONE = "emergency_phone"
        const val DEFAULT_EMERGENCY_MSG = "EMERGENCY ALERT: I need immediate assistance! Please send help."
    }

    fun setEmergencyContactPhone(phone: String) {
        val clean = phone.trim()
        _emergencyContactPhone.value = clean
        prefs.edit().putString(KEY_EMERGENCY_PHONE, clean).apply()
    }

    /**
     * Engages J.A.R.V.I.S. Red Alert SOS Protocol.
     */
    fun triggerRedAlert(customMessage: String? = null): Pair<Boolean, String> {
        _isRedAlertActive.value = true

        // 1. Play high-urgency siren/warning sound
        audioEffects.playWarningAlarm()

        // 2. Start Flashlight Strobe SOS pattern in background
        startFlashlightStrobe()

        // 3. Initiate Emergency Dispatch Call
        val targetPhone = _emergencyContactPhone.value.ifBlank { "100" }
        dialEmergencyNumber(targetPhone)

        // 4. Send or prepare Emergency SMS
        val msg = customMessage ?: DEFAULT_EMERGENCY_MSG
        dispatchEmergencySms(targetPhone, msg)

        return Pair(
            true,
            "🚨 RED ALERT ACTIVATED BOSS! Emergency SOS protocol engaged. Emergency call and SMS dispatched."
        )
    }

    /**
     * Disarms Red Alert and turns off strobe flashlight.
     */
    fun disarmRedAlert(): String {
        _isRedAlertActive.value = false
        strobeJob?.cancel()
        strobeJob = null
        protocolManager.toggleFlashlight(false)
        audioEffects.playActionConfirmed()
        return "RED ALERT DISARMED: All emergency services normalized, Boss."
    }

    private fun startFlashlightStrobe() {
        strobeJob?.cancel()
        strobeJob = coroutineScope.launch {
            try {
                // Flash in SOS pattern: 3 short, 3 long, 3 short
                while (_isRedAlertActive.value) {
                    repeat(3) {
                        protocolManager.toggleFlashlight(true)
                        delay(150)
                        protocolManager.toggleFlashlight(false)
                        delay(150)
                    }
                    delay(300)
                    repeat(3) {
                        protocolManager.toggleFlashlight(true)
                        delay(400)
                        protocolManager.toggleFlashlight(false)
                        delay(200)
                    }
                    delay(300)
                    repeat(3) {
                        protocolManager.toggleFlashlight(true)
                        delay(150)
                        protocolManager.toggleFlashlight(false)
                        delay(150)
                    }
                    delay(1000)
                }
            } catch (_: Exception) {
            } finally {
                protocolManager.toggleFlashlight(false)
            }
        }
    }

    private fun dialEmergencyNumber(phone: String) {
        try {
            val intent = Intent(Intent.ACTION_CALL, Uri.parse("tel:$phone")).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        } catch (e: SecurityException) {
            // Fallback to dialer if CALL_PHONE permission not yet granted
            val dialIntent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:$phone")).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(dialIntent)
        } catch (_: Exception) {}
    }

    private fun dispatchEmergencySms(phone: String, message: String) {
        try {
            val smsIntent = Intent(Intent.ACTION_SENDTO).apply {
                data = Uri.parse("smsto:$phone")
                putExtra("sms_body", message)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(smsIntent)
        } catch (_: Exception) {}
    }
}
