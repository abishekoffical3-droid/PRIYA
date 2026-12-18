package com.example.jarvis

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.hardware.camera2.CameraManager
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.util.Log
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlin.math.sqrt

/**
 * Anti-Theft AI Phone Sentry ("Don't Touch My Phone" Motion Guard).
 * When armed, detects if anyone picks up or moves the phone and sounds an intruder alert.
 */
class JarvisSentryManager(private val context: Context) : SensorEventListener {

    private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
    private val accelerometer: Sensor? = sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
    private val vibrator = context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
    private val cameraManager = context.getSystemService(Context.CAMERA_SERVICE) as? CameraManager

    private val _isSentryArmed = MutableStateFlow(false)
    val isSentryArmed: StateFlow<Boolean> = _isSentryArmed

    private val _isArmingCountdown = MutableStateFlow(false)
    val isArmingCountdown: StateFlow<Boolean> = _isArmingCountdown

    private val _countdownSeconds = MutableStateFlow(5)
    val countdownSeconds: StateFlow<Int> = _countdownSeconds

    private val _isIntruderTriggered = MutableStateFlow(false)
    val isIntruderTriggered: StateFlow<Boolean> = _isIntruderTriggered

    var onIntruderDetected: (() -> Unit)? = null
    var onSentryArmedConfirmed: (() -> Unit)? = null

    private var scope = CoroutineScope(Dispatchers.Main + Job())
    private var baseGForce: Float = 1.0f
    private var isCalibrated = false
    private var flashJob: Job? = null

    fun armSentry(delaySeconds: Int = 5) {
        if (_isSentryArmed.value || _isArmingCountdown.value) return

        _isArmingCountdown.value = true
        _countdownSeconds.value = delaySeconds
        _isIntruderTriggered.value = false

        scope.launch {
            for (sec in delaySeconds downTo 1) {
                _countdownSeconds.value = sec
                JarvisAudioEffects.playTelemetryPing()
                delay(1000)
            }
            _isArmingCountdown.value = false
            _isSentryArmed.value = true
            isCalibrated = false
            startMonitoring()
            JarvisAudioEffects.playProtocolEngaged()
            onSentryArmedConfirmed?.invoke()
        }
    }

    fun disarmSentry(): String {
        _isSentryArmed.value = false
        _isArmingCountdown.value = false
        _isIntruderTriggered.value = false
        stopMonitoring()
        stopAlarmEffects()
        JarvisAudioEffects.playActionConfirmed()
        return "🛡️ AI Sentry Disarmed. Phone is secure, Boss!"
    }

    private fun startMonitoring() {
        try {
            accelerometer?.let {
                sensorManager?.registerListener(this, it, SensorManager.SENSOR_DELAY_NORMAL)
            }
        } catch (e: Exception) {
            Log.e("JarvisSentry", "Error registering sensor: ${e.message}")
        }
    }

    private fun stopMonitoring() {
        try {
            sensorManager?.unregisterListener(this)
        } catch (e: Exception) {
            Log.e("JarvisSentry", "Error unregistering sensor: ${e.message}")
        }
    }

    override fun onSensorChanged(event: SensorEvent?) {
        if (event == null || !_isSentryArmed.value || _isIntruderTriggered.value) return

        val x = event.values[0]
        val y = event.values[1]
        val z = event.values[2]

        val magnitude = sqrt((x * x + y * y + z * z).toDouble()).toFloat() / SensorManager.GRAVITY_EARTH

        if (!isCalibrated) {
            baseGForce = magnitude
            isCalibrated = true
            return
        }

        // Detect significant physical delta / movement (e.g. phone lifted or touched)
        val delta = kotlin.math.abs(magnitude - baseGForce)
        if (delta > 0.35f) {
            triggerIntruderAlert()
        }
    }

    private fun triggerIntruderAlert() {
        _isIntruderTriggered.value = true
        startAlarmEffects()
        onIntruderDetected?.invoke()
    }

    private fun startAlarmEffects() {
        flashJob = scope.launch(Dispatchers.Default) {
            val cameraId = try {
                cameraManager?.cameraIdList?.firstOrNull()
            } catch (e: Exception) { null }

            while (_isIntruderTriggered.value) {
                // Haptic pulse
                try {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        vibrator?.vibrate(VibrationEffect.createOneShot(120, VibrationEffect.DEFAULT_AMPLITUDE))
                    } else {
                        @Suppress("DEPRECATION")
                        vibrator?.vibrate(120)
                    }
                } catch (e: Exception) {}

                // Strobe flashlight
                try {
                    if (cameraId != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                        cameraManager?.setTorchMode(cameraId, true)
                        delay(120)
                        cameraManager?.setTorchMode(cameraId, false)
                    }
                } catch (e: Exception) {}

                delay(200)
            }
        }
    }

    private fun stopAlarmEffects() {
        flashJob?.cancel()
        flashJob = null
        try {
            val cameraId = cameraManager?.cameraIdList?.firstOrNull()
            if (cameraId != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                cameraManager?.setTorchMode(cameraId, false)
            }
        } catch (e: Exception) {}
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
}
