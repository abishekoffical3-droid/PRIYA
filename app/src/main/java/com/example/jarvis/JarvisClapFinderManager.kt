package com.example.jarvis

import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.camera2.CameraManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Build
import android.util.Log
import androidx.core.content.ContextCompat
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlin.math.abs

/**
 * 👏 Clap to Find Phone Detector.
 * When armed, listens for 2 consecutive loud claps or sound spikes,
 * turns on flashlight, and shouts out Priya's location!
 */
class JarvisClapFinderManager(private val context: Context) {

    private val _isClapFinderActive = MutableStateFlow(false)
    val isClapFinderActive: StateFlow<Boolean> = _isClapFinderActive

    private val _isLocatorAlertRinging = MutableStateFlow(false)
    val isLocatorAlertRinging: StateFlow<Boolean> = _isLocatorAlertRinging

    var onClapDetected: (() -> Unit)? = null

    private var audioRecord: AudioRecord? = null
    private var recordingJob: Job? = null
    private var strobeJob: Job? = null
    private val scope = CoroutineScope(Dispatchers.Default + Job())

    private val sampleRate = 44100
    private val bufferSize = AudioRecord.getMinBufferSize(
        sampleRate,
        AudioFormat.CHANNEL_IN_MONO,
        AudioFormat.ENCODING_PCM_16BIT
    )

    fun toggleClapFinder(enable: Boolean): Boolean {
        return if (enable) startListening() else {
            stopListening()
            false
        }
    }

    @SuppressLint("MissingPermission")
    fun startListening(): Boolean {
        if (_isClapFinderActive.value) return true
        if (ContextCompat.checkSelfPermission(context, android.Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            return false
        }

        try {
            audioRecord = AudioRecord(
                MediaRecorder.AudioSource.MIC,
                sampleRate,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                bufferSize
            )

            if (audioRecord?.state != AudioRecord.STATE_INITIALIZED) {
                return false
            }

            audioRecord?.startRecording()
            _isClapFinderActive.value = true

            recordingJob = scope.launch {
                val buffer = ShortArray(bufferSize / 2)
                var lastSpikeTime = 0L
                var spikeCount = 0

                val thresholdAmplitude = 18000 // Clap sound threshold

                while (isActive && _isClapFinderActive.value) {
                    val read = audioRecord?.read(buffer, 0, buffer.size) ?: 0
                    if (read > 0) {
                        var maxAmp = 0
                        for (i in 0 until read) {
                            val amp = abs(buffer[i].toInt())
                            if (amp > maxAmp) maxAmp = amp
                        }

                        if (maxAmp > thresholdAmplitude) {
                            val now = System.currentTimeMillis()
                            if (now - lastSpikeTime < 1400 && now - lastSpikeTime > 200) {
                                spikeCount++
                                if (spikeCount >= 2) {
                                    spikeCount = 0
                                    triggerLocator()
                                    delay(4000) // Cooldown
                                }
                            } else {
                                spikeCount = 1
                            }
                            lastSpikeTime = now
                        }
                    }
                    delay(40)
                }
            }
            return true
        } catch (e: Exception) {
            Log.e("ClapFinder", "Error starting clap detector: ${e.message}")
            stopListening()
            return false
        }
    }

    fun stopListening() {
        _isClapFinderActive.value = false
        stopLocatorAlert()
        recordingJob?.cancel()
        recordingJob = null
        try {
            audioRecord?.stop()
            audioRecord?.release()
        } catch (e: Exception) {}
        audioRecord = null
    }

    private fun triggerLocator() {
        _isLocatorAlertRinging.value = true
        with(scope) {
            launch(Dispatchers.Main) {
                onClapDetected?.invoke()
            }
        }
        startStrobeFlashlight()
    }

    fun stopLocatorAlert() {
        _isLocatorAlertRinging.value = false
        strobeJob?.cancel()
        strobeJob = null
        try {
            val cameraManager = context.getSystemService(Context.CAMERA_SERVICE) as? CameraManager
            val cameraId = cameraManager?.cameraIdList?.firstOrNull()
            if (cameraId != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                cameraManager?.setTorchMode(cameraId, false)
            }
        } catch (e: Exception) {}
    }

    private fun startStrobeFlashlight() {
        strobeJob = scope.launch {
            val cameraManager = context.getSystemService(Context.CAMERA_SERVICE) as? CameraManager
            val cameraId = try { cameraManager?.cameraIdList?.firstOrNull() } catch (e: Exception) { null }

            var count = 0
            while (isActive && _isLocatorAlertRinging.value && count < 15) {
                try {
                    if (cameraId != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                        cameraManager?.setTorchMode(cameraId, true)
                        delay(150)
                        cameraManager?.setTorchMode(cameraId, false)
                        delay(150)
                    }
                } catch (e: Exception) {}
                count++
            }
            _isLocatorAlertRinging.value = false
        }
    }
}
