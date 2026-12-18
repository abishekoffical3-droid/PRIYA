package com.example.jarvis

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlin.math.sqrt

/**
 * 100% Hands-Free Sensor Engine for J.A.R.V.I.S. & Priya.
 * Controls Wave-to-Wake (Proximity Wave), Shake-to-Wake, and Smart Inversion.
 */
class JarvisHandsFreeSensorEngine(private val context: Context) : SensorEventListener {

    private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
    private val proximitySensor: Sensor? = sensorManager?.getDefaultSensor(Sensor.TYPE_PROXIMITY)
    private val accelerometer: Sensor? = sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)

    private val _isWaveToWakeEnabled = MutableStateFlow(false)
    val isWaveToWakeEnabled: StateFlow<Boolean> = _isWaveToWakeEnabled

    private val _isShakeToWakeEnabled = MutableStateFlow(false)
    val isShakeToWakeEnabled: StateFlow<Boolean> = _isShakeToWakeEnabled

    private val _isPocketModeActive = MutableStateFlow(false)
    val isPocketModeActive: StateFlow<Boolean> = _isPocketModeActive

    // Callbacks
    var onWaveDetected: (() -> Unit)? = null
    var onShakeDetected: (() -> Unit)? = null

    // Wave detection debounce
    private var lastWaveTimestamp: Long = 0
    private var lastDistance: Float = 999f

    // Shake detection tracking
    private var lastShakeTimestamp: Long = 0
    private var shakeCount = 0

    fun start() {
        try {
            proximitySensor?.let {
                sensorManager?.registerListener(this, it, SensorManager.SENSOR_DELAY_UI)
            }
            accelerometer?.let {
                sensorManager?.registerListener(this, it, SensorManager.SENSOR_DELAY_UI)
            }
        } catch (e: Exception) {
            Log.e("HandsFreeSensors", "Error starting sensors: ${e.message}")
        }
    }

    fun stop() {
        try {
            sensorManager?.unregisterListener(this)
        } catch (e: Exception) {
            Log.e("HandsFreeSensors", "Error stopping sensors: ${e.message}")
        }
    }

    fun setWaveToWake(enabled: Boolean) {
        _isWaveToWakeEnabled.value = enabled
    }

    fun setShakeToWake(enabled: Boolean) {
        _isShakeToWakeEnabled.value = enabled
    }

    override fun onSensorChanged(event: SensorEvent?) {
        if (event == null) return

        when (event.sensor.type) {
            Sensor.TYPE_PROXIMITY -> handleProximity(event)
            Sensor.TYPE_ACCELEROMETER -> handleAccelerometer(event)
        }
    }

    private fun handleProximity(event: SensorEvent) {
        if (!_isWaveToWakeEnabled.value) return

        val distance = event.values.firstOrNull() ?: return
        val maxRange = proximitySensor?.maximumRange ?: 5f
        val isNear = distance < maxRange && distance < 4.5f

        val now = System.currentTimeMillis()

        // Detect a Wave motion: Hand crossed above sensor and moved away, or hovered close
        if (isNear && lastDistance >= maxRange) {
            if (now - lastWaveTimestamp > 1800) { // 1.8s cooldown
                lastWaveTimestamp = now
                triggerHapticPulse()
                onWaveDetected?.invoke()
            }
        }

        _isPocketModeActive.value = isNear
        lastDistance = distance
    }

    private fun handleAccelerometer(event: SensorEvent) {
        if (!_isShakeToWakeEnabled.value) return

        val x = event.values[0]
        val y = event.values[1]
        val z = event.values[2]

        // Calculate G-force / acceleration magnitude without standard gravity
        val gForce = sqrt((x * x + y * y + z * z).toDouble()).toFloat() / SensorManager.GRAVITY_EARTH

        if (gForce > 2.2f) { // Shake detected
            val now = System.currentTimeMillis()
            if (now - lastShakeTimestamp > 500) {
                shakeCount = 0
            }
            lastShakeTimestamp = now
            shakeCount++

            if (shakeCount >= 2) {
                shakeCount = 0
                triggerHapticPulse()
                onShakeDetected?.invoke()
            }
        }
    }

    private fun triggerHapticPulse() {
        try {
            val vibrator = context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator?.vibrate(VibrationEffect.createOneShot(45, VibrationEffect.DEFAULT_AMPLITUDE))
            } else {
                @Suppress("DEPRECATION")
                vibrator?.vibrate(45)
            }
        } catch (e: Exception) {
            // ignore
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
}
