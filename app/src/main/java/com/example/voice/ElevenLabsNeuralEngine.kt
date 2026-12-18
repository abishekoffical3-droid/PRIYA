package com.example.voice

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.os.Handler
import android.os.Looper
import android.util.Log
import com.example.data.security.SecureStorageManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

/**
 * High-performance, streaming-capable neural voice engine powered by ElevenLabs.
 * Delivers warm, natural, human-grade female voice output with minimal latency.
 */
class ElevenLabsNeuralEngine(
    private val context: Context,
    private val secureStorage: SecureStorageManager?,
    private val audioFocusManager: PriyaAudioFocusManager
) : NeuralVoiceEngine {

    private val tag = "ElevenLabsEngine"
    private val scope = CoroutineScope(Dispatchers.IO + Job())
    private val mainHandler = Handler(Looper.getMainLooper())

    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(10, TimeUnit.SECONDS)
        .build()

    override val engineName: String = "ElevenLabs Neural AI"

    companion object {
        const val PREF_KEY_API_KEY = "elevenlabs_api_key"
        const val PREF_KEY_VOICE_ID = "elevenlabs_voice_id"
        const val PREF_KEY_MODEL_ID = "elevenlabs_model_id"
        const val PREF_KEY_ENABLED = "elevenlabs_enabled"
        const val PREF_KEY_STABILITY = "elevenlabs_stability"
        const val PREF_KEY_SIMILARITY = "elevenlabs_similarity"
        const val PREF_KEY_STYLE = "elevenlabs_style"

        const val DEFAULT_MODEL = "eleven_multilingual_v2"
        const val TURBO_MODEL = "eleven_turbo_v2_5"
        const val FLASH_MODEL = "eleven_flash_v2_5"

        val SUPPORTED_MODELS = listOf(
            Pair(DEFAULT_MODEL, "Multilingual v2 (High Fidelity - Natural Warmth)"),
            Pair(TURBO_MODEL, "Turbo v2.5 (Fast Streaming - 32 Languages)"),
            Pair(FLASH_MODEL, "Flash v2.5 (Ultra-Low Latency - Real-Time)")
        )
    }

    // Config StateFlows
    private val _apiKey = MutableStateFlow(
        run {
            val saved = secureStorage?.getString(PREF_KEY_API_KEY, "") ?: ""
            if (saved.isNotBlank()) saved
            else {
                try {
                    val field = com.example.BuildConfig::class.java.getField("ELEVENLABS_API_KEY")
                    (field.get(null) as? String)?.takeIf { it.isNotBlank() && it != "MY_ELEVENLABS_API_KEY" } ?: ""
                } catch (_: Exception) { "" }
            }
        }
    )
    val apiKey: StateFlow<String> = _apiKey.asStateFlow()

    private val _voiceId = MutableStateFlow(
        secureStorage?.getString(PREF_KEY_VOICE_ID, NeuralVoicePresets.RACHEL_CLASSIC.voiceId)
            ?: NeuralVoicePresets.RACHEL_CLASSIC.voiceId
    )
    val voiceId: StateFlow<String> = _voiceId.asStateFlow()

    private val _modelId = MutableStateFlow(
        secureStorage?.getString(PREF_KEY_MODEL_ID, DEFAULT_MODEL) ?: DEFAULT_MODEL
    )
    val modelId: StateFlow<String> = _modelId.asStateFlow()

    private val _isEnabled = MutableStateFlow(
        secureStorage?.getBoolean(PREF_KEY_ENABLED, false) ?: false
    )
    val isEnabled: StateFlow<Boolean> = _isEnabled.asStateFlow()

    private val _stability = MutableStateFlow(
        secureStorage?.getString(PREF_KEY_STABILITY, "0.50")?.toFloatOrNull() ?: 0.50f
    )
    val stability: StateFlow<Float> = _stability.asStateFlow()

    private val _similarityBoost = MutableStateFlow(
        secureStorage?.getString(PREF_KEY_SIMILARITY, "0.82")?.toFloatOrNull() ?: 0.82f
    )
    val similarityBoost: StateFlow<Float> = _similarityBoost.asStateFlow()

    private val _isSynthesizing = MutableStateFlow(false)
    override val isSynthesizing: StateFlow<Boolean> = _isSynthesizing.asStateFlow()

    private val _isPlaying = MutableStateFlow(false)
    override val isPlaying: StateFlow<Boolean> = _isPlaying.asStateFlow()

    override val isAvailable: Boolean
        get() = _isEnabled.value && _apiKey.value.trim().isNotBlank() && _voiceId.value.trim().isNotBlank()

    private var mediaPlayer: MediaPlayer? = null
    private var activeJob: Job? = null
    private val sessionIdGenerator = AtomicInteger(0)

    fun updateConfig(
        newKey: String,
        newVoiceId: String,
        newModel: String,
        enabled: Boolean,
        newStability: Float = _stability.value,
        newSimilarity: Float = _similarityBoost.value
    ) {
        _apiKey.value = newKey.trim()
        _voiceId.value = newVoiceId.trim()
        _modelId.value = newModel.trim().ifBlank { DEFAULT_MODEL }
        _isEnabled.value = enabled
        _stability.value = newStability.coerceIn(0f, 1f)
        _similarityBoost.value = newSimilarity.coerceIn(0f, 1f)

        secureStorage?.saveString(PREF_KEY_API_KEY, _apiKey.value)
        secureStorage?.saveString(PREF_KEY_VOICE_ID, _voiceId.value)
        secureStorage?.saveString(PREF_KEY_MODEL_ID, _modelId.value)
        secureStorage?.saveBoolean(PREF_KEY_ENABLED, enabled)
        secureStorage?.saveString(PREF_KEY_STABILITY, "%.2f".format(_stability.value))
        secureStorage?.saveString(PREF_KEY_SIMILARITY, "%.2f".format(_similarityBoost.value))
    }

    fun setEnabled(enabled: Boolean) {
        _isEnabled.value = enabled
        secureStorage?.saveBoolean(PREF_KEY_ENABLED, enabled)
    }

    override fun speak(
        text: String,
        profile: NeuralVoiceProfile,
        speed: Float,
        onStart: (() -> Unit)?,
        onDone: (() -> Unit)?,
        onError: ((String) -> Unit)?
    ) {
        val currentKey = _apiKey.value.trim()
        val effectiveVoiceId = profile.voiceId.ifBlank { _voiceId.value.trim() }

        if (currentKey.isBlank() || effectiveVoiceId.isBlank()) {
            onError?.invoke("ElevenLabs API Key or Voice ID is missing")
            return
        }

        stop()

        val sessionId = sessionIdGenerator.incrementAndGet()

        activeJob = scope.launch {
            try {
                _isSynthesizing.value = true

                // 1. Check persistent disk cache first to minimize bandwidth and latency
                val cacheDir = File(context.cacheDir, "priya_neural_cache").apply { mkdirs() }
                val cacheKey = generateCacheKey(text, effectiveVoiceId, _modelId.value)
                val cachedFile = File(cacheDir, "$cacheKey.mp3")

                if (cachedFile.exists() && cachedFile.length() > 1024L) {
                    Log.d(tag, "Cache hit for speech: ${cachedFile.name}")
                    _isSynthesizing.value = false
                    withContext(Dispatchers.Main) {
                        if (sessionId == sessionIdGenerator.get()) {
                            playAudioFile(cachedFile, speed, onStart, onDone, onError)
                        }
                    }
                    return@launch
                }

                // 2. Stream audio directly with streaming endpoint and latency optimization
                val streamUrl = "https://api.elevenlabs.io/v1/text-to-speech/$effectiveVoiceId/stream?optimize_streaming_latency=3"

                val jsonBody = JSONObject().apply {
                    put("text", text)
                    put("model_id", _modelId.value)
                    put("voice_settings", JSONObject().apply {
                        put("stability", _stability.value.toDouble())
                        put("similarity_boost", _similarityBoost.value.toDouble())
                        put("style", profile.defaultStyle.toDouble())
                        put("use_speaker_boost", true)
                    })
                }

                val request = Request.Builder()
                    .url(streamUrl)
                    .addHeader("xi-api-key", currentKey)
                    .addHeader("Content-Type", "application/json")
                    .addHeader("Accept", "audio/mpeg")
                    .post(jsonBody.toString().toRequestBody("application/json".toMediaType()))
                    .build()

                val response = client.newCall(request).execute()

                if (!response.isSuccessful) {
                    val errorBody = response.body?.string() ?: ""
                    val parsedError = parseApiError(response.code, errorBody)
                    _isSynthesizing.value = false
                    Log.w(tag, "ElevenLabs HTTP ${response.code}: $parsedError")
                    withContext(Dispatchers.Main) {
                        onError?.invoke(parsedError)
                    }
                    return@launch
                }

                val responseBody = response.body
                if (responseBody == null) {
                    _isSynthesizing.value = false
                    withContext(Dispatchers.Main) {
                        onError?.invoke("Empty response from ElevenLabs")
                    }
                    return@launch
                }

                // Stream audio bytes into cache file
                val tempFile = File(cacheDir, "${cacheKey}_temp.mp3")
                val inputStream: InputStream = responseBody.byteStream()
                FileOutputStream(tempFile).use { output ->
                    val buffer = ByteArray(8192)
                    var read: Int
                    while (inputStream.read(buffer).also { read = it } != -1) {
                        if (sessionId != sessionIdGenerator.get()) {
                            // Cancelled mid-stream
                            tempFile.delete()
                            return@launch
                        }
                        output.write(buffer, 0, read)
                    }
                    output.flush()
                }

                // Atomic rename to final cache file
                if (tempFile.exists() && tempFile.length() > 512L) {
                    tempFile.renameTo(cachedFile)
                }

                _isSynthesizing.value = false

                withContext(Dispatchers.Main) {
                    if (sessionId == sessionIdGenerator.get()) {
                        val fileToPlay = if (cachedFile.exists()) cachedFile else tempFile
                        playAudioFile(fileToPlay, speed, onStart, onDone, onError)
                    }
                }

            } catch (e: Exception) {
                _isSynthesizing.value = false
                Log.e(tag, "Neural synthesis exception: ${e.message}", e)
                withContext(Dispatchers.Main) {
                    onError?.invoke(e.localizedMessage ?: "Network or playback error")
                }
            }
        }
    }

    private fun playAudioFile(
        file: File,
        speed: Float,
        onStart: (() -> Unit)?,
        onDone: (() -> Unit)?,
        onError: ((String) -> Unit)?
    ) {
        try {
            stopMediaPlayerOnly()

            // Request audio focus before starting playback
            val focusGranted = audioFocusManager.requestFocus()
            if (!focusGranted) {
                Log.w(tag, "Audio focus request denied; proceeding anyway")
            }

            mediaPlayer = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .build()
                )
                setDataSource(file.absolutePath)

                setOnPreparedListener { mp ->
                    try {
                        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.M) {
                            if (speed in 0.5f..2.0f && speed != 1.0f) {
                                mp.playbackParams = mp.playbackParams.setSpeed(speed)
                            }
                        }
                    } catch (e: Exception) {
                        Log.d(tag, "Could not set playback speed: ${e.message}")
                    }

                    _isPlaying.value = true
                    onStart?.invoke()
                    mp.start()
                }

                setOnCompletionListener { mp ->
                    _isPlaying.value = false
                    audioFocusManager.abandonFocus()
                    mp.release()
                    mediaPlayer = null
                    onDone?.invoke()
                }

                setOnErrorListener { mp, what, extra ->
                    _isPlaying.value = false
                    audioFocusManager.abandonFocus()
                    Log.e(tag, "MediaPlayer playback error: what=$what extra=$extra")
                    mp.release()
                    mediaPlayer = null
                    onError?.invoke("Audio playback error ($what, $extra)")
                    true
                }

                prepareAsync()
            }
        } catch (e: Exception) {
            _isPlaying.value = false
            audioFocusManager.abandonFocus()
            Log.e(tag, "Failed to start MediaPlayer: ${e.message}", e)
            onError?.invoke(e.localizedMessage ?: "MediaPlayer init failure")
        }
    }

    suspend fun testConnection(
        testKey: String,
        testVoiceId: String,
        testModel: String
    ): Pair<Boolean, String> = withContext(Dispatchers.IO) {
        val start = System.currentTimeMillis()
        try {
            val key = testKey.trim()
            val voice = testVoiceId.trim()
            if (key.isBlank()) return@withContext Pair(false, "API Key is empty! Please enter your ElevenLabs Key.")
            if (voice.isBlank()) return@withContext Pair(false, "Voice ID is empty! Please select a voice profile.")

            val url = "https://api.elevenlabs.io/v1/text-to-speech/$voice/stream?optimize_streaming_latency=3"
            val testPhrase = "Hello Boss! I am Priya, your voice assistant. Connection test successful."

            val jsonBody = JSONObject().apply {
                put("text", testPhrase)
                put("model_id", testModel.ifBlank { DEFAULT_MODEL })
                put("voice_settings", JSONObject().apply {
                    put("stability", 0.5)
                    put("similarity_boost", 0.8)
                })
            }

            val request = Request.Builder()
                .url(url)
                .addHeader("xi-api-key", key)
                .addHeader("Content-Type", "application/json")
                .addHeader("Accept", "audio/mpeg")
                .post(jsonBody.toString().toRequestBody("application/json".toMediaType()))
                .build()

            val response = client.newCall(request).execute()
            val latency = System.currentTimeMillis() - start

            if (!response.isSuccessful) {
                val errBody = response.body?.string() ?: ""
                val msg = parseApiError(response.code, errBody)
                return@withContext Pair(false, "Error (${response.code}): $msg")
            }

            val bytes = response.body?.bytes()
            if (bytes == null || bytes.isEmpty()) {
                return@withContext Pair(false, "Empty audio stream received.")
            }

            // Write test file and play sample
            val tempFile = File.createTempFile("priya_test_", ".mp3", context.cacheDir)
            FileOutputStream(tempFile).use { it.write(bytes) }

            withContext(Dispatchers.Main) {
                playAudioFile(tempFile, 1.0f, null, null, null)
            }

            return@withContext Pair(true, "Success (${latency}ms) - Priya's neural voice is connected!")
        } catch (e: Exception) {
            return@withContext Pair(false, "Connection failed: ${e.localizedMessage ?: e.message}")
        }
    }

    private fun parseApiError(code: Int, errorBody: String): String {
        return try {
            val json = JSONObject(errorBody)
            if (json.has("detail")) {
                val detail = json.get("detail")
                if (detail is JSONObject) {
                    detail.optString("message", detail.toString())
                } else {
                    detail.toString()
                }
            } else {
                when (code) {
                    401 -> "Invalid ElevenLabs API Key — check your key in Settings."
                    429 -> "ElevenLabs quota exceeded or rate limited — check account usage."
                    404 -> "Voice ID not found on ElevenLabs."
                    else -> "HTTP $code: $errorBody"
                }
            }
        } catch (e: Exception) {
            when (code) {
                401 -> "Invalid ElevenLabs API Key"
                429 -> "ElevenLabs Monthly Quota Exceeded"
                404 -> "Voice ID not found"
                else -> "HTTP error $code"
            }
        }
    }

    override fun stop() {
        sessionIdGenerator.incrementAndGet()
        activeJob?.cancel()
        activeJob = null
        _isSynthesizing.value = false
        stopMediaPlayerOnly()
        audioFocusManager.abandonFocus()
    }

    private fun stopMediaPlayerOnly() {
        try {
            mediaPlayer?.let {
                if (it.isPlaying) {
                    it.stop()
                }
                it.release()
            }
            mediaPlayer = null
        } catch (_: Exception) {
            mediaPlayer = null
        }
        _isPlaying.value = false
    }

    private fun generateCacheKey(text: String, voiceId: String, modelId: String): String {
        val input = "${text.trim().lowercase()}|$voiceId|$modelId"
        return try {
            val md = MessageDigest.getInstance("MD5")
            val digest = md.digest(input.toByteArray(Charsets.UTF_8))
            digest.joinToString("") { "%02x".format(it) }
        } catch (_: Exception) {
            "cached_${input.hashCode()}"
        }
    }

    override fun release() {
        stop()
    }
}
