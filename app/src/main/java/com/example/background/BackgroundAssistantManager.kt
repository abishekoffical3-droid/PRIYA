package com.example.background

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import com.example.data.security.SecureStorageManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

class BackgroundAssistantManager(
    private val context: Context,
    private val secureStorage: SecureStorageManager
) {
    companion object {
        private const val KEY_BG_ENABLED = "priya_bg_service_enabled"
        private const val KEY_BATTERY_SAVER = "priya_bg_battery_saver"
        private const val KEY_FLOATING_BUBBLE = "priya_floating_bubble_enabled"
    }

    private val _isServiceActive = MutableStateFlow(PriyaBackgroundService.isRunning)
    val isServiceActive: StateFlow<Boolean> = _isServiceActive

    private val _isBatterySaver = MutableStateFlow(secureStorage.getBoolean(KEY_BATTERY_SAVER, true))
    val isBatterySaver: StateFlow<Boolean> = _isBatterySaver

    private val _isFloatingActive = MutableStateFlow(FloatingAssistantService.isFloatingActive)
    val isFloatingActive: StateFlow<Boolean> = _isFloatingActive

    init {
        // Keep initialization side-effect free in Application.onCreate();
        // MainActivity starts the foreground service safely once UI is active.
        _isServiceActive.value = PriyaBackgroundService.isRunning
    }

    fun startIfEnabledFromForeground() {
        val shouldStart = secureStorage.getBoolean(KEY_BG_ENABLED, true)
        if (shouldStart && !PriyaBackgroundService.isRunning) {
            startService()
        }
    }

    fun setBackgroundEnabled(enable: Boolean) {
        secureStorage.saveBoolean(KEY_BG_ENABLED, enable)
        if (enable) {
            startService()
        } else {
            stopService()
        }
    }

    fun setBatterySaver(enabled: Boolean) {
        _isBatterySaver.value = enabled
        secureStorage.saveBoolean(KEY_BATTERY_SAVER, enabled)
    }

    fun startService() {
        try {
            val intent = Intent(context, PriyaBackgroundService::class.java).apply {
                action = PriyaBackgroundService.ACTION_START
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
            _isServiceActive.value = true
        } catch (e: Exception) {
            e.printStackTrace()
            _isServiceActive.value = false
        }
    }

    fun stopService() {
        try {
            val intent = Intent(context, PriyaBackgroundService::class.java).apply {
                action = PriyaBackgroundService.ACTION_STOP
            }
            context.startService(intent)
            _isServiceActive.value = false
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    fun isIgnoringBatteryOptimizations(): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
            return pm?.isIgnoringBatteryOptimizations(context.packageName) ?: false
        }
        return true
    }

    fun createBatteryOptimizationIntent(): Intent? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            return Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                data = Uri.parse("package:${context.packageName}")
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
        }
        return null
    }

    fun hasOverlayPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            Settings.canDrawOverlays(context)
        } else {
            true
        }
    }

    fun createOverlaySettingsIntent(): Intent? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            return Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION).apply {
                data = Uri.parse("package:${context.packageName}")
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
        }
        return null
    }

    fun toggleFloatingBubble(enable: Boolean) {
        secureStorage.saveBoolean(KEY_FLOATING_BUBBLE, enable)
        try {
            if (enable) {
                if (hasOverlayPermission()) {
                    val intent = Intent(context, FloatingAssistantService::class.java).apply {
                        action = FloatingAssistantService.ACTION_START_FLOATING
                    }
                    context.startService(intent)
                    _isFloatingActive.value = true
                }
            } else {
                val intent = Intent(context, FloatingAssistantService::class.java).apply {
                    action = FloatingAssistantService.ACTION_STOP_FLOATING
                }
                context.startService(intent)
                _isFloatingActive.value = false
            }
        } catch (e: Exception) {
            e.printStackTrace()
            _isFloatingActive.value = false
        }
    }
}
