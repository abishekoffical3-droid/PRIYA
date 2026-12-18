package com.example.jarvis

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.BatteryManager
import android.util.Log
import com.example.voice.VoiceManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class IntruderLog(
    val id: String,
    val timestamp: Long,
    val formattedTime: String,
    val reason: String,
    val imageUri: String? = null
)

/**
 * Iron Armor Anti-Theft Guard.
 * Implements Pocket Pickpocket Guard, Charger Unplug Siren, and Intruder Logging.
 */
class JarvisAntiTheftManager(
    private val context: Context,
    private val voiceManager: VoiceManager,
    private val sentryManager: JarvisSentryManager
) : SensorEventListener {

    private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
    private val proximitySensor: Sensor? = sensorManager?.getDefaultSensor(Sensor.TYPE_PROXIMITY)

    // Pocket Guard State
    private val _isPocketGuardArmed = MutableStateFlow(false)
    val isPocketGuardArmed: StateFlow<Boolean> = _isPocketGuardArmed.asStateFlow()

    // Charger Unplug Guard State
    private val _isChargerGuardArmed = MutableStateFlow(false)
    val isChargerGuardArmed: StateFlow<Boolean> = _isChargerGuardArmed.asStateFlow()

    // Intruder Logs
    private val _intruderLogs = MutableStateFlow<List<IntruderLog>>(emptyList())
    val intruderLogs: StateFlow<List<IntruderLog>> = _intruderLogs.asStateFlow()

    private var wasInPocket = false
    private var isReceiverRegistered = false

    private val powerReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (!_isChargerGuardArmed.value || intent == null) return
            if (intent.action == Intent.ACTION_POWER_DISCONNECTED) {
                triggerChargerTheftAlarm()
            }
        }
    }

    init {
        registerPowerReceiver()
    }

    private fun registerPowerReceiver() {
        if (isReceiverRegistered) return
        try {
            val filter = IntentFilter(Intent.ACTION_POWER_DISCONNECTED)
            androidx.core.content.ContextCompat.registerReceiver(
                context,
                powerReceiver,
                filter,
                androidx.core.content.ContextCompat.RECEIVER_EXPORTED
            )
            isReceiverRegistered = true
        } catch (_: Exception) {
            isReceiverRegistered = false
        }
    }

    /**
     * Arms or disarms the Pocket Pickpocket Guard.
     */
    fun togglePocketGuard(arm: Boolean) {
        _isPocketGuardArmed.value = arm
        if (arm) {
            wasInPocket = false
            proximitySensor?.let {
                sensorManager?.registerListener(this, it, SensorManager.SENSOR_DELAY_UI)
            }
            JarvisAudioEffects.playProtocolEngaged()
            voiceManager.speak("Pocket Guard active ho gaya Boss! Phone jeb me rakhiye, koi nikalega toh siren bajega!")
        } else {
            sensorManager?.unregisterListener(this)
            JarvisAudioEffects.playActionConfirmed()
            voiceManager.speak("Pocket Guard off kar diya Boss.")
        }
    }

    /**
     * Arms or disarms the Charger Unplug Siren.
     */
    fun toggleChargerGuard(arm: Boolean) {
        _isChargerGuardArmed.value = arm
        if (arm) {
            JarvisAudioEffects.playProtocolEngaged()
            voiceManager.speak("Charger Unplug Guard active ho gaya Boss! Charger nikalte hi siren bajega.")
        } else {
            JarvisAudioEffects.playActionConfirmed()
            voiceManager.speak("Charger Guard off kar diya Boss.")
        }
    }

    private fun triggerChargerTheftAlarm() {
        JarvisAudioEffects.playWarningAlarm()
        voiceManager.speak("Mera charger mat chhuo! Chor chor! Turant charger wapas lagao!")
        recordIntruderEvent("Unauthorized Charger Unplug")
    }

    fun triggerPocketPickpocketAlarm() {
        JarvisAudioEffects.playWarningAlarm()
        voiceManager.speak("Chor chor! Kisi ne jeb se phone nikala! Pakdo pakdo!")
        recordIntruderEvent("Pocket Pickpocket Extraction Detected")
    }

    /**
     * Records an intruder attempt (e.g. wrong pin, sentry trip, or pickpocket).
     */
    fun recordIntruderEvent(reason: String, imageUri: String? = null) {
        val now = System.currentTimeMillis()
        val format = SimpleDateFormat("yyyy-MM-dd hh:mm a", Locale.getDefault())
        val newLog = IntruderLog(
            id = "intruder_$now",
            timestamp = now,
            formattedTime = format.format(Date(now)),
            reason = reason,
            imageUri = imageUri
        )
        val list = _intruderLogs.value.toMutableList()
        list.add(0, newLog)
        _intruderLogs.value = list
    }

    override fun onSensorChanged(event: SensorEvent?) {
        if (event == null || !_isPocketGuardArmed.value) return
        if (event.sensor.type == Sensor.TYPE_PROXIMITY) {
            val distance = event.values[0]
            val maxRange = event.sensor.maximumRange
            val isNear = distance < maxRange

            if (isNear) {
                // Phone is now inside the pocket/bag
                wasInPocket = true
            } else if (wasInPocket) {
                // Phone was in pocket and now suddenly pulled out!
                wasInPocket = false
                triggerPocketPickpocketAlarm()
            }
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
}
