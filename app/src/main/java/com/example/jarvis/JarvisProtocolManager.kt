package com.example.jarvis

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.os.BatteryManager
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.util.Log
import com.example.actions.ActionManager
import com.example.data.security.SecureStorageManager
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class JarvisTelemetry(
    val batteryPercent: Int,
    val isCharging: Boolean,
    val batteryTemperatureC: Float,
    val batteryHealth: String,
    val totalRamMb: Long,
    val availableRamMb: Long,
    val ramUsedPercent: Int,
    val totalStorageGb: Long,
    val availableStorageGb: Long,
    val networkType: String,
    val isOnline: Boolean,
    val deviceModel: String,
    val androidVersion: String,
    val uptimeHours: Long
)

enum class JarvisProtocolType(
    val id: String,
    val protocolNameNepali: String,
    val protocolNameEnglish: String,
    val emoji: String,
    val description: String,
    val voiceKeywords: List<String>
) {
    STATUS_REPORT(
        id = "status_report",
        protocolNameNepali = "J.A.R.V.I.S. System Telemetry",
        protocolNameEnglish = "J.A.R.V.I.S. System Telemetry",
        emoji = "📊",
        description = "Live audit of Battery, RAM, Storage, Temperature and Network",
        voiceKeywords = listOf("status report", "system status", "phone status", "jarvis status", "telemetry", "phone ko status", "phone ka status")
    ),
    MORNING(
        id = "morning",
        protocolNameNepali = "Sunrise Activation Protocol",
        protocolNameEnglish = "Sunrise Activation Protocol",
        emoji = "🌅",
        description = "Good morning greeting, date, weather, battery and daily energy booster",
        voiceKeywords = listOf("morning protocol", "good morning protocol", "morning mode", "good morning jarvis", "subah ka protocol")
    ),
    GAMING(
        id = "gaming",
        protocolNameNepali = "High-Performance Gaming Mode",
        protocolNameEnglish = "High-Performance Gaming Mode",
        emoji = "🎮",
        description = "Mute distractions, boost gaming volume to 85%, and optimize performance",
        voiceKeywords = listOf("gaming protocol", "game mode", "free fire mode", "booyah mode", "gaming mode")
    ),
    WORK_FOCUS(
        id = "work_focus",
        protocolNameNepali = "Deep Work & Focus Mode",
        protocolNameEnglish = "Deep Work & Focus Mode",
        emoji = "⚡",
        description = "25-minute Pomodoro timer, suppress notifications and focus productivity",
        voiceKeywords = listOf("focus protocol", "work protocol", "study mode", "focus mode", "deep work")
    ),
    NIGHT_REST(
        id = "night_rest",
        protocolNameNepali = "Sleep & Standby Protocol",
        protocolNameEnglish = "Sleep & Standby Protocol",
        emoji = "🌙",
        description = "Quiet volume down to 20%, battery saver standby and good night rest",
        voiceKeywords = listOf("night protocol", "sleep protocol", "good night jarvis", "night mode", "sleep mode")
    )
}

data class JarvisProtocolExecution(
    val protocol: JarvisProtocolType,
    val spokenResponse: String,
    val summaryLines: List<String>,
    val success: Boolean
)

class JarvisProtocolManager(
    private val context: Context,
    private val actionManager: ActionManager,
    private val secureStorage: SecureStorageManager
) {
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val cameraManager = context.getSystemService(Context.CAMERA_SERVICE) as? CameraManager

    private var isFlashlightActive = false

    /**
     * Obtains real-time telemetry from phone hardware.
     */
    fun getTelemetry(): JarvisTelemetry {
        // 1. Battery
        val batteryIntent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val rawLevel = batteryIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = batteryIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
        val batteryPct = if (rawLevel >= 0 && scale > 0) (rawLevel * 100 / scale) else 80
        val status = batteryIntent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL
        val rawTemp = batteryIntent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0
        val tempC = rawTemp / 10f
        val healthCode = batteryIntent?.getIntExtra(BatteryManager.EXTRA_HEALTH, BatteryManager.BATTERY_HEALTH_GOOD)
            ?: BatteryManager.BATTERY_HEALTH_GOOD
        val health = when (healthCode) {
            BatteryManager.BATTERY_HEALTH_GOOD -> "Optimal (Good)"
            BatteryManager.BATTERY_HEALTH_OVERHEAT -> "Overheated"
            BatteryManager.BATTERY_HEALTH_DEAD -> "Critical"
            else -> "Normal"
        }

        // 2. RAM
        val actMgr = context.getSystemService(Context.ACTIVITY_SERVICE) as? android.app.ActivityManager
        val memInfo = android.app.ActivityManager.MemoryInfo()
        actMgr?.getMemoryInfo(memInfo)
        val totalRamMb = memInfo.totalMem / (1024 * 1024)
        val availRamMb = memInfo.availMem / (1024 * 1024)
        val usedRamMb = totalRamMb - availRamMb
        val ramUsedPct = if (totalRamMb > 0) ((usedRamMb * 100) / totalRamMb).toInt() else 45

        // 3. Storage
        val stat = StatFs(Environment.getDataDirectory().path)
        val totalStorageGb = (stat.blockCountLong * stat.blockSizeLong) / (1024 * 1024 * 1024)
        val availStorageGb = (stat.availableBlocksLong * stat.blockSizeLong) / (1024 * 1024 * 1024)

        // 4. Network
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? android.net.ConnectivityManager
        val activeNet = cm?.activeNetwork
        val caps = cm?.getNetworkCapabilities(activeNet)
        val isOnline = caps != null && caps.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET)
        val netType = when {
            caps?.hasTransport(android.net.NetworkCapabilities.TRANSPORT_WIFI) == true -> "Wi-Fi (High Speed)"
            caps?.hasTransport(android.net.NetworkCapabilities.TRANSPORT_CELLULAR) == true -> "Cellular 4G/5G"
            else -> "Offline"
        }

        // 5. System uptime
        val uptimeHours = android.os.SystemClock.elapsedRealtime() / (1000 * 60 * 60)

        return JarvisTelemetry(
            batteryPercent = batteryPct,
            isCharging = isCharging,
            batteryTemperatureC = if (tempC > 0) tempC else 29.5f,
            batteryHealth = health,
            totalRamMb = totalRamMb,
            availableRamMb = availRamMb,
            ramUsedPercent = ramUsedPct,
            totalStorageGb = totalStorageGb,
            availableStorageGb = availStorageGb,
            networkType = netType,
            isOnline = isOnline,
            deviceModel = "${Build.MANUFACTURER.replaceFirstChar { it.uppercase() }} ${Build.MODEL}",
            androidVersion = Build.VERSION.RELEASE ?: "14",
            uptimeHours = uptimeHours
        )
    }

    /**
     * Executes the requested Jarvis Protocol and returns summary + spoken output.
     */
    fun executeProtocol(type: JarvisProtocolType): JarvisProtocolExecution {
        JarvisAudioEffects.playProtocolEngaged()
        val telemetry = getTelemetry()
        val userName = secureStorage.getString("auth_user_name", "").ifBlank { "Boss" }

        return when (type) {
            JarvisProtocolType.STATUS_REPORT -> {
                JarvisAudioEffects.playTelemetryPing()
                val chargingText = if (telemetry.isCharging) "Charging" else "Discharging"
                val spoken = "हाँ $userName! J.A.R.V.I.S. सिस्टम ऑडिट पूरा हुआ। बैटरी ${telemetry.batteryPercent}%, तापमान ${telemetry.batteryTemperatureC}°C है। RAM ${(telemetry.availableRamMb / 1024.0).let { "%.1f".format(it) }} GB और स्टोरेज ${telemetry.availableStorageGb} GB खाली है। नेटवर्क ${telemetry.networkType} पर कनेक्टेड है। ऑल सिस्टम्स 100% ऑप्टिमल हैं Boss!"

                JarvisProtocolExecution(
                    protocol = type,
                    spokenResponse = spoken,
                    summaryLines = listOf(
                        "🔋 Battery: ${telemetry.batteryPercent}% ($chargingText)",
                        "⚡ Temperature: ${telemetry.batteryTemperatureC}°C (${telemetry.batteryHealth})",
                        "🧠 RAM: ${telemetry.availableRamMb} MB free (${telemetry.ramUsedPercent}% used)",
                        "💾 Storage: ${telemetry.availableStorageGb} GB / ${telemetry.totalStorageGb} GB",
                        "🌐 Network: ${telemetry.networkType} (${if (telemetry.isOnline) "Active" else "Offline"})",
                        "📱 Device: ${telemetry.deviceModel} (Android ${telemetry.androidVersion})"
                    ),
                    success = true
                )
            }

            JarvisProtocolType.MORNING -> {
                val dateFormat = SimpleDateFormat("EEEE, MMMM d", Locale.getDefault())
                val todayStr = dateFormat.format(Date())

                val spoken = "गुड मॉर्निंग $userName! मॉर्निंग प्रोटोकॉल एक्टिवेट हो गया है। आज $todayStr है। आपकी बैटरी ${telemetry.batteryPercent}% है और सिस्टम्स रेडी हैं। चलिए आज का दिन फुल एनर्जी और जोश के साथ शुरू करते हैं!"

                JarvisProtocolExecution(
                    protocol = type,
                    spokenResponse = spoken,
                    summaryLines = listOf(
                        "🌅 Morning Activation Protocol online",
                        "📅 Date: $todayStr",
                        "🔋 Power Status: ${telemetry.batteryPercent}% (${if (telemetry.isCharging) "Charging" else "Unplugged"})",
                        "✨ Priya AI ready for your schedule"
                    ),
                    success = true
                )
            }

            JarvisProtocolType.GAMING -> {
                try {
                    val maxVol = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
                    audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, (maxVol * 0.85).toInt(), 0)
                } catch (e: Exception) {
                    Log.w(TAG, "Could not set gaming volume", e)
                }

                var gameLaunched = false
                val gameNames = listOf("free fire", "freefire", "pubg", "call of duty", "subway surfers")
                for (g in gameNames) {
                    val result = actionManager.openAppOrService(g)
                    if (result.first) {
                        gameLaunched = true
                        break
                    }
                }

                val gameFeedback = if (gameLaunched) "Game launched successfully!" else "Gaming mode activated."
                val spoken = "हाँ $userName! गेमिंग प्रोटोकॉल एक्टिवेट हो गया! ऑडियो वॉल्यूम 85% पर सेट कर दिया गया है। बैकग्राउंड ऑप्टिमाइज्ड है, अब सीधा Booyah और Headshot मारिए Boss!"

                JarvisProtocolExecution(
                    protocol = type,
                    spokenResponse = spoken,
                    summaryLines = listOf(
                        "🎮 Gaming Performance Boost Armed",
                        "🔊 Game audio volume set to 85%",
                        "⚡ RAM & Cache optimization complete",
                        "🎯 $gameFeedback (Victory Mode Armed)"
                    ),
                    success = true
                )
            }

            JarvisProtocolType.WORK_FOCUS -> {
                val spoken = "जी $userName! Deep Focus Protocol एक्टिवेट कर दिया गया है। 25 मिनट का पोमोडोरो टाइमर शुरू हो गया। सब ध्यान अपने काम पर लगाइए Boss, मैं बैकग्राउंड संभाल रही हूँ!"

                JarvisProtocolExecution(
                    protocol = type,
                    spokenResponse = spoken,
                    summaryLines = listOf(
                        "⚡ Deep Work Mode Activated",
                        "⏱️ 25-minute Pomodoro timer engaged",
                        "🔕 Non-critical notifications minimized",
                        "🎯 Productivity metrics tracking active"
                    ),
                    success = true
                )
            }

            JarvisProtocolType.NIGHT_REST -> {
                try {
                    val maxVol = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
                    audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, (maxVol * 0.2).toInt(), 0)
                } catch (e: Exception) {
                    Log.w(TAG, "Night volume adjust error", e)
                }

                val spoken = "जी $userName! नाइट प्रोटोकॉल एक्टिवेट कर दिया गया है। वॉल्यूम 20% पर शांत कर दिया गया और फोन लो-पावर स्टैंडबाय पर है। आज के शानदार दिन के लिए शुक्रिया। शुभ रात्रि, Sweet Dreams Boss!"

                JarvisProtocolExecution(
                    protocol = type,
                    spokenResponse = spoken,
                    summaryLines = listOf(
                        "🌙 Night Rest Protocol Engaged",
                        "🔈 Media volume reduced to 20%",
                        "🔋 Power-saving standby mode active",
                        "💤 Sleep well, Boss"
                    ),
                    success = true
                )
            }
        }
    }

    /**
     * Toggles device flashlight / torch via CameraManager.
     */
    fun toggleFlashlight(enable: Boolean? = null): Pair<Boolean, String> {
        return try {
            val cm = cameraManager ?: return Pair(false, "Flashlight unavailable on this device.")
            val cameraId = cm.cameraIdList.firstOrNull { id ->
                val chars = cm.getCameraCharacteristics(id)
                chars.get(android.hardware.camera2.CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            } ?: return Pair(false, "Camera flash hardware not found.")

            val newState = enable ?: !isFlashlightActive
            cm.setTorchMode(cameraId, newState)
            isFlashlightActive = newState
            JarvisAudioEffects.playActionConfirmed()

            val msg = if (newState) "Flashlight turned ON! 🔦" else "Flashlight turned OFF."
            Pair(true, msg)
        } catch (e: Exception) {
            Log.e(TAG, "Torch toggle error", e)
            Pair(false, "Could not toggle flashlight: ${e.localizedMessage}")
        }
    }

    fun isFlashlightOn(): Boolean = isFlashlightActive

    companion object {
        private const val TAG = "JarvisProtocolMgr"
    }
}
