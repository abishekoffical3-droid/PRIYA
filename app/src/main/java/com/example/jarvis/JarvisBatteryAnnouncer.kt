package com.example.jarvis

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.os.BatteryManager
import com.example.voice.VoiceManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * J.A.R.V.I.S. Smart Battery & Charging Voice Announcer.
 * Automatically detects charger connection/disconnection, 100% full charge,
 * and low battery warnings, speaking aloud in authentic JARVIS fashion.
 */
class JarvisBatteryAnnouncer(
    private val context: Context,
    private val voiceManager: VoiceManager,
    private val audioEffects: JarvisAudioEffects
) {
    private val prefs: SharedPreferences =
        context.getSharedPreferences("jarvis_battery_prefs", Context.MODE_PRIVATE)

    private val _isVoiceAnnouncerEnabled = MutableStateFlow(
        prefs.getBoolean(KEY_ANNOUNCER_ENABLED, true)
    )
    val isVoiceAnnouncerEnabled: StateFlow<Boolean> = _isVoiceAnnouncerEnabled

    private val _chargingVoiceText = MutableStateFlow(
        prefs.getString(KEY_CHARGING_TEXT, "हाँ मेरे Boss! फोन चार्ज में लगा दिया गया है, फास्ट चार्जिंग शुरू!") ?: "हाँ मेरे Boss! फोन चार्ज में लगा दिया गया है, फास्ट चार्जिंग शुरू!"
    )
    val chargingVoiceText: StateFlow<String> = _chargingVoiceText

    private val _dischargingVoiceText = MutableStateFlow(
        prefs.getString(KEY_DISCHARGING_TEXT, "Boss! चार्जर निकाल दिया गया, बैटरी रिजर्व पर चल रही है।") ?: "Boss! चार्जर निकाल दिया गया, बैटरी रिजर्व पर चल रही है।"
    )
    val dischargingVoiceText: StateFlow<String> = _dischargingVoiceText

    private val _fullChargeVoiceText = MutableStateFlow(
        prefs.getString(KEY_FULL_CHARGE_TEXT, "Boss, बैटरी 100% फुल चार्ज हो गई है! कृपया चार्जर निकाल लीजिए।") ?: "Boss, बैटरी 100% फुल चार्ज हो गई है! कृपया चार्जर निकाल लीजिए।"
    )
    val fullChargeVoiceText: StateFlow<String> = _fullChargeVoiceText

    private val _lowBatteryVoiceText = MutableStateFlow(
        prefs.getString(KEY_LOW_BATTERY_TEXT, "चेतावनी Boss: बैटरी बहुत कम है, फोन बंद होने से पहले चार्ज पर लगाइए!") ?: "चेतावनी Boss: बैटरी बहुत कम है, फोन बंद होने से पहले चार्ज पर लगाइए!"
    )
    val lowBatteryVoiceText: StateFlow<String> = _lowBatteryVoiceText

    private var lastFullChargeAlertTime: Long = 0
    private var lastLowBatteryAlertTime: Long = 0
    private var isReceiverRegistered = false

    companion object {
        private const val KEY_ANNOUNCER_ENABLED = "announcer_enabled"
        private const val KEY_CHARGING_TEXT = "charging_text"
        private const val KEY_DISCHARGING_TEXT = "discharging_text"
        private const val KEY_FULL_CHARGE_TEXT = "full_charge_text"
        private const val KEY_LOW_BATTERY_TEXT = "low_battery_text"
        private const val ALERT_COOLDOWN_MS = 10 * 60 * 1000L // 10 minutes cooldown
    }

    private val batteryReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (!_isVoiceAnnouncerEnabled.value || intent == null) return

            when (intent.action) {
                Intent.ACTION_POWER_CONNECTED -> {
                    audioEffects.playActionConfirmed()
                    voiceManager.speak(_chargingVoiceText.value)
                }
                Intent.ACTION_POWER_DISCONNECTED -> {
                    audioEffects.playProtocolEngaged()
                    voiceManager.speak(_dischargingVoiceText.value)
                }
                Intent.ACTION_BATTERY_CHANGED -> {
                    val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
                    val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
                    val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
                    val isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
                            status == BatteryManager.BATTERY_STATUS_FULL

                    if (level != -1 && scale != -1) {
                        val percent = (level * 100) / scale
                        val now = System.currentTimeMillis()

                        // Full Charge Alert
                        if (percent >= 100 && isCharging && (now - lastFullChargeAlertTime > ALERT_COOLDOWN_MS)) {
                            lastFullChargeAlertTime = now
                            audioEffects.playActionConfirmed()
                            voiceManager.speak(_fullChargeVoiceText.value)
                        }

                        // Low Battery Warning
                        if (percent <= 15 && !isCharging && (now - lastLowBatteryAlertTime > ALERT_COOLDOWN_MS)) {
                            lastLowBatteryAlertTime = now
                            audioEffects.playWarningAlarm()
                            voiceManager.speak(_lowBatteryVoiceText.value)
                        }
                    }
                }
            }
        }
    }

    fun startListening() {
        if (isReceiverRegistered) return
        try {
            val filter = IntentFilter().apply {
                addAction(Intent.ACTION_POWER_CONNECTED)
                addAction(Intent.ACTION_POWER_DISCONNECTED)
                addAction(Intent.ACTION_BATTERY_CHANGED)
            }
            androidx.core.content.ContextCompat.registerReceiver(
                context,
                batteryReceiver,
                filter,
                androidx.core.content.ContextCompat.RECEIVER_EXPORTED
            )
            isReceiverRegistered = true
        } catch (_: Exception) {
            isReceiverRegistered = false
        }
    }

    fun stopListening() {
        if (!isReceiverRegistered) return
        try {
            context.unregisterReceiver(batteryReceiver)
        } catch (_: Exception) {}
        isReceiverRegistered = false
    }

    fun setAnnouncerEnabled(enabled: Boolean) {
        _isVoiceAnnouncerEnabled.value = enabled
        prefs.edit().putBoolean(KEY_ANNOUNCER_ENABLED, enabled).apply()
        if (enabled) {
            audioEffects.playActionConfirmed()
            voiceManager.speak("Battery voice announcer activated, Boss.")
        }
    }

    fun setChargingVoiceText(text: String) {
        _chargingVoiceText.value = text
        prefs.edit().putString(KEY_CHARGING_TEXT, text).apply()
    }

    fun setDischargingVoiceText(text: String) {
        _dischargingVoiceText.value = text
        prefs.edit().putString(KEY_DISCHARGING_TEXT, text).apply()
    }

    fun setFullChargeVoiceText(text: String) {
        _fullChargeVoiceText.value = text
        prefs.edit().putString(KEY_FULL_CHARGE_TEXT, text).apply()
    }

    fun setLowBatteryVoiceText(text: String) {
        _lowBatteryVoiceText.value = text
        prefs.edit().putString(KEY_LOW_BATTERY_TEXT, text).apply()
    }

    fun testChargingAlert() {
        audioEffects.playActionConfirmed()
        voiceManager.speak(_chargingVoiceText.value)
    }

    fun testDischargingAlert() {
        audioEffects.playProtocolEngaged()
        voiceManager.speak(_dischargingVoiceText.value)
    }

    fun testFullChargeAlert() {
        audioEffects.playActionConfirmed()
        voiceManager.speak(_fullChargeVoiceText.value)
    }

    fun testLowBatteryAlert() {
        audioEffects.playWarningAlarm()
        voiceManager.speak(_lowBatteryVoiceText.value)
    }
}
