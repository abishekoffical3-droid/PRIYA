package com.example.security

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import androidx.core.content.ContextCompat
import com.example.data.security.SecureStorageManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

data class VoiceSignatureProfile(
    val ownerName: String,
    val featureVector: DoubleArray,
    val sampleCount: Int,
    val enrolledAtMs: Long,
    val consentAccepted: Boolean
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is VoiceSignatureProfile) return false
        return ownerName == other.ownerName &&
            sampleCount == other.sampleCount &&
            enrolledAtMs == other.enrolledAtMs &&
            consentAccepted == other.consentAccepted &&
            featureVector.contentEquals(other.featureVector)
    }

    override fun hashCode(): Int {
        var result = ownerName.hashCode()
        result = 31 * result + featureVector.contentHashCode()
        result = 31 * result + sampleCount
        return result
    }
}

data class VoiceVerificationResult(
    val matched: Boolean,
    val confidence: Float, // 0f..1f
    val reason: String,
    val canUnlockSensitiveActionsAlone: Boolean = false // Always false: anti-spoof security policy
)

data class VoiceProfileStatus(
    val hasConsent: Boolean = false,
    val isEnrolled: Boolean = false,
    val ownerName: String = "",
    val sampleCount: Int = 0,
    val enrolledAtMs: Long = 0L,
    val isRecordingSample: Boolean = false,
    val lastVerificationScore: Float? = null,
    val lastVerificationPassed: Boolean? = null,
    val statusMessage: String = "Voice profile not enrolled yet"
)

/**
 * Consent-First Personal Voice Recognition & Speaker Verification Engine.
 *
 * Security & Privacy Rules:
 * 1. Never enrolls voice without explicit user consent.
 * 2. Stores compact mathematical voice signature (NOT raw permanent audio files) in SecureStorage.
 * 3. Rejects non-matching voices cleanly with strict cosine + L2 similarity thresholds.
 * 4. Supports instant deletion and re-enrollment at any time.
 * 5. Anti-spoofing rule: Voice Recognition alone NEVER unlocks Developer VIP or account changes;
 *    sensitive access always requires additional verified authentication.
 */
class PersonalVoiceRecognitionManager(
    private val context: Context,
    private val secureStorage: SecureStorageManager
) {
    companion object {
        private const val KEY_VOICE_CONSENT = "priya_voice_recognition_consent"
        private const val KEY_VOICE_PROFILE_JSON = "priya_voice_recognition_profile_json"
        private const val SAMPLE_RATE_HZ = 16_000
        private const val FEATURE_DIMENSIONS = 12
        private const val MIN_COSINE_MATCH_THRESHOLD = 0.92
        private const val MAX_L2_DISTANCE_THRESHOLD = 0.38
    }

    private val _status = MutableStateFlow(loadStatus())
    val status: StateFlow<VoiceProfileStatus> = _status.asStateFlow()

    @Volatile
    private var lastVerifiedSpeakerMatch: Boolean = false

    @Volatile
    private var lastVerifiedTimestampMs: Long = 0L

    fun hasConsent(): Boolean = secureStorage.getBoolean(KEY_VOICE_CONSENT, false)

    fun grantConsent() {
        secureStorage.saveBoolean(KEY_VOICE_CONSENT, true)
        _status.value = loadStatus().copy(
            hasConsent = true,
            statusMessage = "Consent recorded. Record 2-3 clear voice samples to enroll."
        )
    }

    fun hasEnrolledProfile(): Boolean = getStoredProfile() != null

    fun isRecentlyMatchedForPrimaryUser(maxAgeMs: Long = 10 * 60_000L): Boolean {
        if (!hasEnrolledProfile()) return false
        return lastVerifiedSpeakerMatch && (System.currentTimeMillis() - lastVerifiedTimestampMs) <= maxAgeMs
    }

    fun clearSessionMatch() {
        lastVerifiedSpeakerMatch = false
        lastVerifiedTimestampMs = 0L
    }

    fun getStoredProfile(): VoiceSignatureProfile? {
        val raw = secureStorage.getString(KEY_VOICE_PROFILE_JSON, "")
        if (raw.isBlank()) return null
        return try {
            val json = JSONObject(raw)
            val arr = json.getJSONArray("features")
            val vec = DoubleArray(arr.length()) { idx -> arr.getDouble(idx) }
            if (vec.size != FEATURE_DIMENSIONS) return null
            VoiceSignatureProfile(
                ownerName = json.optString("ownerName", "Primary User"),
                featureVector = vec,
                sampleCount = json.optInt("sampleCount", 1),
                enrolledAtMs = json.optLong("enrolledAtMs", 0L),
                consentAccepted = json.optBoolean("consentAccepted", false)
            )
        } catch (_: Exception) {
            null
        }
    }

    private fun loadStatus(): VoiceProfileStatus {
        val consent = hasConsent()
        val profile = getStoredProfile()
        return if (profile != null) {
            VoiceProfileStatus(
                hasConsent = consent,
                isEnrolled = true,
                ownerName = profile.ownerName,
                sampleCount = profile.sampleCount,
                enrolledAtMs = profile.enrolledAtMs,
                statusMessage = "Enrolled for ${profile.ownerName} (${profile.sampleCount} samples)"
            )
        } else {
            VoiceProfileStatus(
                hasConsent = consent,
                isEnrolled = false,
                statusMessage = if (consent) "Ready to record voice sample" else "Requires explicit user consent before enrollment"
            )
        }
    }

    fun deleteVoiceProfile() {
        secureStorage.saveString(KEY_VOICE_PROFILE_JSON, "")
        secureStorage.saveBoolean(KEY_VOICE_CONSENT, false)
        clearSessionMatch()
        _status.value = VoiceProfileStatus(
            hasConsent = false,
            isEnrolled = false,
            statusMessage = "Voice Profile deleted. You can re-enroll anytime."
        )
    }

    /**
     * Records ~2.2 seconds of microphone audio for voice enrollment or live speaker verification.
     */
    @SuppressLint("MissingPermission")
    suspend fun captureVoiceSamples(durationMs: Long = 2200L): ShortArray? = withContext(Dispatchers.IO) {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            return@withContext null
        }
        val minBuf = AudioRecord.getMinBufferSize(
            SAMPLE_RATE_HZ,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(SAMPLE_RATE_HZ / 2)

        _status.value = _status.value.copy(isRecordingSample = true, statusMessage = "Listening... speak naturally")
        var recorder: AudioRecord? = null
        try {
            recorder = AudioRecord(
                MediaRecorder.AudioSource.VOICE_RECOGNITION,
                SAMPLE_RATE_HZ,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                minBuf * 2
            )
            if (recorder.state != AudioRecord.STATE_INITIALIZED) {
                return@withContext null
            }
            val totalSamplesTarget = ((SAMPLE_RATE_HZ * durationMs) / 1000L).toInt()
            val captured = ShortArray(totalSamplesTarget)
            var offset = 0
            val chunk = ShortArray(1024)
            recorder.startRecording()
            val deadline = System.currentTimeMillis() + durationMs + 500L
            while (offset < totalSamplesTarget && System.currentTimeMillis() < deadline) {
                val read = recorder.read(chunk, 0, minOf(chunk.size, totalSamplesTarget - offset))
                if (read > 0) {
                    System.arraycopy(chunk, 0, captured, offset, read)
                    offset += read
                } else {
                    break
                }
            }
            if (offset < SAMPLE_RATE_HZ / 3) return@withContext null
            captured.copyOf(offset)
        } catch (_: Exception) {
            null
        } finally {
            try {
                recorder?.stop()
            } catch (_: Exception) {}
            try {
                recorder?.release()
            } catch (_: Exception) {}
            _status.value = _status.value.copy(isRecordingSample = false)
        }
    }

    /**
     * Enrolls or updates the primary user's Voice Profile using captured PCM samples.
     * Enforces explicit consent before persisting.
     */
    fun enrollFromSamples(
        ownerName: String,
        samples: ShortArray,
        sampleRateHz: Int = SAMPLE_RATE_HZ
    ): Pair<Boolean, String> {
        if (!hasConsent()) {
            return false to "Voice enrollment blocked: explicit user consent is required first."
        }
        val extracted = extractAcousticSignature(samples, sampleRateHz)
            ?: return false to "Voice sample was too quiet or short. Please speak clearly near the mic."

        val existing = getStoredProfile()
        val combinedVector: DoubleArray
        val newSampleCount: Int
        if (existing != null && existing.ownerName.equals(ownerName.trim(), ignoreCase = true)) {
            val n = existing.sampleCount.coerceAtLeast(1)
            val blended = DoubleArray(FEATURE_DIMENSIONS) { i ->
                ((existing.featureVector[i] * n) + extracted[i]) / (n + 1)
            }
            combinedVector = l2Normalize(blended)
            newSampleCount = n + 1
        } else {
            combinedVector = extracted
            newSampleCount = 1
        }

        val finalOwner = ownerName.trim().ifBlank { "Primary User" }
        val json = JSONObject().apply {
            put("ownerName", finalOwner)
            put("sampleCount", newSampleCount)
            put("enrolledAtMs", System.currentTimeMillis())
            put("consentAccepted", true)
            put("features", JSONArray().apply {
                combinedVector.forEach { put(it) }
            })
        }
        secureStorage.saveString(KEY_VOICE_PROFILE_JSON, json.toString())
        lastVerifiedSpeakerMatch = true
        lastVerifiedTimestampMs = System.currentTimeMillis()
        _status.value = loadStatus().copy(
            lastVerificationScore = 1.0f,
            lastVerificationPassed = true,
            statusMessage = "Voice sample #$newSampleCount saved for $finalOwner!"
        )
        return true to "Voice Profile enrolled for $finalOwner ($newSampleCount sample(s))."
    }

    /**
     * Compares candidate audio samples against the stored primary user Voice Profile.
     */
    fun verifyVoiceSample(
        samples: ShortArray,
        sampleRateHz: Int = SAMPLE_RATE_HZ
    ): VoiceVerificationResult {
        val profile = getStoredProfile()
            ?: return VoiceVerificationResult(
                matched = false,
                confidence = 0f,
                reason = "No personal voice profile enrolled yet.",
                canUnlockSensitiveActionsAlone = false
            )

        val candidate = extractAcousticSignature(samples, sampleRateHz)
            ?: return VoiceVerificationResult(
                matched = false,
                confidence = 0f,
                reason = "Audio too quiet or too short to verify speaker.",
                canUnlockSensitiveActionsAlone = false
            )

        val cosine = cosineSimilarity(profile.featureVector, candidate)
        val distance = euclideanDistance(profile.featureVector, candidate)
        val matched = cosine >= MIN_COSINE_MATCH_THRESHOLD && distance <= MAX_L2_DISTANCE_THRESHOLD
        val score = ((cosine * 0.7) + ((1.0 - (distance / 2.0)).coerceIn(0.0, 1.0) * 0.3)).toFloat().coerceIn(0f, 1f)

        lastVerifiedSpeakerMatch = matched
        lastVerifiedTimestampMs = if (matched) System.currentTimeMillis() else 0L
        _status.value = _status.value.copy(
            lastVerificationScore = score,
            lastVerificationPassed = matched,
            statusMessage = if (matched) {
                "Verified ${profile.ownerName} (${(score * 100).toInt()}% match)"
            } else {
                "Speaker did NOT match ${profile.ownerName} (${(score * 100).toInt()}% match)"
            }
        )

        return VoiceVerificationResult(
            matched = matched,
            confidence = score,
            reason = if (matched) {
                "Matched voice profile of ${profile.ownerName} (${(score * 100).toInt()}%)."
            } else {
                "Voice did not match primary profile (${(score * 100).toInt()}%)."
            },
            canUnlockSensitiveActionsAlone = false
        )
    }

    /**
     * Extracts a normalized 12-D speaker feature vector:
     * - 8 Goertzel spectral band log-energies across vocal frequencies (110Hz..3400Hz)
     * - Fundamental pitch-band autocorrelation peak strength & frequency ratio
     * - Zero-crossing rate & dynamic amplitude crest factor
     */
    internal fun extractAcousticSignature(
        rawSamples: ShortArray,
        sampleRateHz: Int = SAMPLE_RATE_HZ
    ): DoubleArray? {
        if (rawSamples.size < (sampleRateHz / 4)) return null

        // Compute overall RMS and trim leading/trailing near-silence
        var totalSq = 0.0
        for (s in rawSamples) {
            val v = s / 32768.0
            totalSq += v * v
        }
        val overallRms = sqrt(totalSq / rawSamples.size)
        if (overallRms < 0.008) return null

        val absMax = rawSamples.maxOfOrNull { kotlin.math.abs(it.toInt()) }?.coerceAtLeast(1) ?: 1
        val normalized = DoubleArray(rawSamples.size) { i -> rawSamples[i] / 32768.0 }

        // Select high-energy active window of up to 4096 samples for clean spectral analysis
        val winSize = minOf(2048, normalized.size)
        var bestStart = 0
        var bestEnergy = -1.0
        var step = 0
        while (step + winSize <= normalized.size) {
            var e = 0.0
            for (k in step until step + winSize) {
                e += normalized[k] * normalized[k]
            }
            if (e > bestEnergy) {
                bestEnergy = e
                bestStart = step
            }
            step += (winSize / 2).coerceAtLeast(256)
        }
        val window = normalized.copyOfRange(bestStart, bestStart + winSize)

        // 8 vocal spectral bands using exact Goertzel DFT bin power
        val targetFreqs = doubleArrayOf(125.0, 210.0, 320.0, 480.0, 720.0, 1100.0, 1800.0, 2800.0)
        val features = DoubleArray(FEATURE_DIMENSIONS)
        for (b in targetFreqs.indices) {
            features[b] = kotlin.math.ln(1.0 + goertzelMagnitude(window, targetFreqs[b], sampleRateHz) * 16.0)
        }

        // Pitch autocorrelation summary (85Hz to 340Hz)
        val minLag = (sampleRateHz / 340).coerceAtLeast(20)
        val maxLag = (sampleRateHz / 85).coerceAtMost(winSize / 2)
        var bestLag = minLag
        var bestCorr = -1.0
        var zeroLagEnergy = 0.0
        for (n in window.indices) zeroLagEnergy += window[n] * window[n]
        val denom = zeroLagEnergy.coerceAtLeast(1e-9)

        for (lag in minLag..maxLag) {
            var corr = 0.0
            for (n in 0 until (winSize - lag)) {
                corr += window[n] * window[n + lag]
            }
            val normCorr = corr / denom
            if (normCorr > bestCorr) {
                bestCorr = normCorr
                bestLag = lag
            }
        }
        val estPitchHz = sampleRateHz.toDouble() / bestLag.coerceAtLeast(1)
        features[8] = (estPitchHz / 180.0).coerceIn(0.25, 2.0)
        features[9] = bestCorr.coerceIn(0.0, 1.0) * 0.45

        // Zero crossing rate & crest factor
        var zc = 0
        for (i in 1 until window.size) {
            if ((window[i - 1] >= 0.0) != (window[i] >= 0.0)) zc++
        }
        features[10] = (zc.toDouble() / window.size) * 8.0
        features[11] = (((absMax / 32768.0) / overallRms.coerceAtLeast(1e-4)).coerceIn(0.5, 10.0) / 10.0) * 0.45

        return l2Normalize(features)
    }

    private fun goertzelMagnitude(samples: DoubleArray, targetFreqHz: Double, sampleRateHz: Int): Double {
        val k = (0.5 + (samples.size * targetFreqHz) / sampleRateHz).toInt()
        val omega = (2.0 * Math.PI * k) / samples.size
        val coeff = 2.0 * cos(omega)
        var q0 = 0.0
        var q1 = 0.0
        var q2 = 0.0
        for (i in samples.indices) {
            // Apply Hann window
            val hann = 0.5 * (1.0 - cos((2.0 * Math.PI * i) / (samples.size - 1).coerceAtLeast(1)))
            q0 = coeff * q1 - q2 + (samples[i] * hann)
            q2 = q1
            q1 = q0
        }
        val real = q1 - q2 * cos(omega)
        val imag = q2 * sin(omega)
        return sqrt(real * real + imag * imag) / samples.size.coerceAtLeast(1)
    }

    private fun l2Normalize(vec: DoubleArray): DoubleArray {
        var normSq = 0.0
        for (v in vec) normSq += v * v
        val norm = sqrt(normSq).coerceAtLeast(1e-9)
        return DoubleArray(vec.size) { i -> vec[i] / norm }
    }

    private fun cosineSimilarity(a: DoubleArray, b: DoubleArray): Double {
        if (a.size != b.size) return 0.0
        var dot = 0.0
        var na = 0.0
        var nb = 0.0
        for (i in a.indices) {
            dot += a[i] * b[i]
            na += a[i] * a[i]
            nb += b[i] * b[i]
        }
        val denom = sqrt(na) * sqrt(nb)
        return if (denom <= 1e-9) 0.0 else (dot / denom).coerceIn(-1.0, 1.0)
    }

    private fun euclideanDistance(a: DoubleArray, b: DoubleArray): Double {
        if (a.size != b.size) return Double.MAX_VALUE
        var sum = 0.0
        for (i in a.indices) {
            val d = a[i] - b[i]
            sum += d * d
        }
        return sqrt(sum)
    }
}
