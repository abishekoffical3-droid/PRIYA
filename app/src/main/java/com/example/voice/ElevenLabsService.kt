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
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.TimeUnit

data class ElevenLabsVoicePreset(
    val id: String,
    val name: String,
    val description: String,
    val previewEmoji: String
)

class ElevenLabsService(
    private val context: Context,
    private val secureStorage: SecureStorageManager?
) {
    private val tag = "ElevenLabsService"
    private val scope = CoroutineScope(Dispatchers.IO + Job())
    private val mainHandler = Handler(Looper.getMainLooper())

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    // Config keys in secure preferences
    companion object {
        const val PREF_KEY_API_KEY = "elevenlabs_api_key"
        const val PREF_KEY_VOICE_ID = "elevenlabs_voice_id"
        const val PREF_KEY_MODEL_ID = "elevenlabs_model_id"
        const val PREF_KEY_ENABLED = "elevenlabs_enabled"
        const val PREF_KEY_STABILITY = "elevenlabs_stability"
        const val PREF_KEY_SIMILARITY = "elevenlabs_similarity"

        // Popular realistic female voices presets for Priya
        val POPULAR_VOICES = listOf(
            ElevenLabsVoicePreset(
                id = "21m00Tcm4TlvDq8ikWAM",
                name = "Rachel",
                description = "Sweet, clear & natural (Sweet & Calm)",
                previewEmoji = "🌸"
            ),
            ElevenLabsVoicePreset(
                id = "EXAVITQu4vr4xnSDxMaL",
                name = "Bella",
                description = "Warm, gentle & realistic (Warm & Gentle)",
                previewEmoji = "🌺"
            ),
            ElevenLabsVoicePreset(
                id = "MF3mGyEYCl7XYWbV9V6O",
                name = "Elli",
                description = "Youthful, lively & energetic",
                previewEmoji = "✨"
            ),
            ElevenLabsVoicePreset(
                id = "jsCqWAovK2LkecY7zXl4",
                name = "Freya",
                description = "Expressive, bright & friendly",
                previewEmoji = "💫"
            ),
            ElevenLabsVoicePreset(
                id = "AZnzlk1XvdvUeBnXmlld",
                name = "Domi",
                description = "Confident, articulate & clear",
                previewEmoji = "🌟"
            ),
            ElevenLabsVoicePreset(
                id = "jBpfuIE2acCO8z3wKNLl",
                name = "Gigi",
                description = "Playful & cute female voice",
                previewEmoji = "🎀"
            )
        )

        val SUPPORTED_MODELS = listOf(
            Pair("eleven_multilingual_v2", "Multilingual v2 (Recommended - High Quality)"),
            Pair("eleven_turbo_v2_5", "Turbo v2.5 (High Speed - 32 Languages)"),
            Pair("eleven_flash_v2_5", "Flash v2.5 (Ultra Low Latency)")
        )
    }

    // State Flows
    private val _isElevenLabsEnabled = MutableStateFlow(
        secureStorage?.getBoolean(PREF_KEY_ENABLED, false) ?: false
    )
    val isElevenLabsEnabled: StateFlow<Boolean> = _isElevenLabsEnabled

    private val _apiKey = MutableStateFlow(
        secureStorage?.getString(PREF_KEY_API_KEY, "") ?: ""
    )
    val apiKey: StateFlow<String> = _apiKey

    private val _voiceId = MutableStateFlow(
        secureStorage?.getString(PREF_KEY_VOICE_ID, "21m00Tcm4TlvDq8ikWAM") ?: "21m00Tcm4TlvDq8ikWAM"
    )
    val voiceId: StateFlow<String> = _voiceId

    private val _modelId = MutableStateFlow(
        secureStorage?.getString(PREF_KEY_MODEL_ID, "eleven_multilingual_v2") ?: "eleven_multilingual_v2"
    )
    val modelId: StateFlow<String> = _modelId

    private val _stability = MutableStateFlow(
        try {
            secureStorage?.getString(PREF_KEY_STABILITY, "0.50")?.toFloatOrNull() ?: 0.50f
        } catch (e: Exception) { 0.50f }
    )
    val stability: StateFlow<Float> = _stability

    private val _similarityBoost = MutableStateFlow(
        try {
            secureStorage?.getString(PREF_KEY_SIMILARITY, "0.80")?.toFloatOrNull() ?: 0.80f
        } catch (e: Exception) { 0.80f }
    )
    val similarityBoost: StateFlow<Float> = _similarityBoost

    private val _isSynthesizing = MutableStateFlow(false)
    val isSynthesizing: StateFlow<Boolean> = _isSynthesizing

    private var mediaPlayer: MediaPlayer? = null
    private var currentPlayingJob: Job? = null

    fun isConfigured(): Boolean {
        return _apiKey.value.isNotBlank() && _voiceId.value.isNotBlank()
    }

    fun updateConfig(
        newApiKey: String,
        newVoiceId: String,
        newModelId: String,
        enabled: Boolean,
        newStability: Float = _stability.value,
        newSimilarity: Float = _similarityBoost.value
    ) {
        _apiKey.value = newApiKey.trim()
        _voiceId.value = newVoiceId.trim()
        _modelId.value = newModelId.trim().ifEmpty { "eleven_multilingual_v2" }
        _isElevenLabsEnabled.value = enabled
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
        _isElevenLabsEnabled.value = enabled
        secureStorage?.saveBoolean(PREF_KEY_ENABLED, enabled)
    }

    fun speak(
        text: String,
        onStart: (() -> Unit)? = null,
        onDone: (() -> Unit)? = null,
        onError: ((String) -> Unit)? = null
    ) {
        val currentKey = _apiKey.value.trim()
        val currentVoice = _voiceId.value.trim()

        if (currentKey.isBlank() || currentVoice.isBlank()) {
            onError?.invoke("ElevenLabs API Key or Voice ID is missing")
            return
        }

        stop()

        currentPlayingJob = scope.launch {
            try {
                _isSynthesizing.value = true

                // Check audio cache
                val cacheDir = File(context.cacheDir, "elevenlabs_cache").apply { mkdirs() }
                val cacheKey = "${text.hashCode()}_${currentVoice}_${_modelId.value}"
                val audioFile = File(cacheDir, "$cacheKey.mp3")

                if (!audioFile.exists() || audioFile.length() == 0L) {
                    val url = "https://api.elevenlabs.io/v1/text-to-speech/$currentVoice"

                    val jsonBody = JSONObject().apply {
                        put("text", text)
                        put("model_id", _modelId.value)
                        put("voice_settings", JSONObject().apply {
                            put("stability", _stability.value.toDouble())
                            put("similarity_boost", _similarityBoost.value.toDouble())
                            put("style", 0.0)
                            put("use_speaker_boost", true)
                        })
                    }

                    val request = Request.Builder()
                        .url(url)
                        .addHeader("xi-api-key", currentKey)
                        .addHeader("Content-Type", "application/json")
                        .addHeader("Accept", "audio/mpeg")
                        .post(jsonBody.toString().toRequestBody("application/json".toMediaType()))
                        .build()

                    val response = client.newCall(request).execute()

                    if (!response.isSuccessful) {
                        val errorBody = response.body?.string() ?: ""
                        val errMsg = parseElevenLabsError(response.code, errorBody)
                        _isSynthesizing.value = false
                        withContext(Dispatchers.Main) {
                            onError?.invoke(errMsg)
                        }
                        return@launch
                    }

                    val bytes = response.body?.bytes()
                    if (bytes == null || bytes.isEmpty()) {
                        _isSynthesizing.value = false
                        withContext(Dispatchers.Main) {
                            onError?.invoke("Empty audio stream received from ElevenLabs")
                        }
                        return@launch
                    }

                    FileOutputStream(audioFile).use { it.write(bytes) }
                }

                _isSynthesizing.value = false

                // Play audio with MediaPlayer
                withContext(Dispatchers.Main) {
                    playAudioFile(audioFile, onStart, onDone, onError)
                }

            } catch (e: Exception) {
                _isSynthesizing.value = false
                Log.e(tag, "ElevenLabs TTS error: ${e.message}", e)
                withContext(Dispatchers.Main) {
                    onError?.invoke(e.localizedMessage ?: "Network or playback error")
                }
            }
        }
    }

    private fun playAudioFile(
        file: File,
        onStart: (() -> Unit)?,
        onDone: (() -> Unit)?,
        onError: ((String) -> Unit)?
    ) {
        try {
            stopMediaPlayerOnly()

            mediaPlayer = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .build()
                )
                setDataSource(file.absolutePath)
                setOnPreparedListener { mp ->
                    onStart?.invoke()
                    mp.start()
                }
                setOnCompletionListener { mp ->
                    mp.release()
                    mediaPlayer = null
                    onDone?.invoke()
                }
                setOnErrorListener { mp, what, extra ->
                    Log.e(tag, "MediaPlayer playback error: what=$what extra=$extra")
                    mp.release()
                    mediaPlayer = null
                    onError?.invoke("Playback error ($what, $extra)")
                    true
                }
                prepareAsync()
            }
        } catch (e: Exception) {
            Log.e(tag, "Failed to start MediaPlayer: ${e.message}", e)
            onError?.invoke(e.localizedMessage ?: "MediaPlayer init failure")
        }
    }

    suspend fun testVoiceConnection(
        testKey: String,
        testVoiceId: String,
        testModel: String
    ): Pair<Boolean, String> = withContext(Dispatchers.IO) {
        try {
            val key = testKey.trim()
            val voice = testVoiceId.trim()
            if (key.isBlank()) return@withContext Pair(false, "API Key is empty! Please enter your ElevenLabs API Key.")
            if (voice.isBlank()) return@withContext Pair(false, "Voice ID is empty! Please select or enter a Voice ID.")

            val url = "https://api.elevenlabs.io/v1/text-to-speech/$voice"
            val testPhrase = "Hello Boss! I am Priya, your voice assistant. Audio synthesis test is working perfectly."

            val jsonBody = JSONObject().apply {
                put("text", testPhrase)
                put("model_id", testModel.ifEmpty { "eleven_multilingual_v2" })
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
            if (!response.isSuccessful) {
                val errBody = response.body?.string() ?: ""
                val msg = parseElevenLabsError(response.code, errBody)
                return@withContext Pair(false, "Error (${response.code}): $msg")
            }

            val bytes = response.body?.bytes()
            if (bytes == null || bytes.isEmpty()) {
                return@withContext Pair(false, "No audio received (Empty response)")
            }

            // Write test file and play
            val tempFile = File.createTempFile("elevenlabs_test_", ".mp3", context.cacheDir)
            FileOutputStream(tempFile).use { it.write(bytes) }

            withContext(Dispatchers.Main) {
                playAudioFile(tempFile, null, null, null)
            }

            return@withContext Pair(true, "Success! ElevenLabs voice activated, playing test audio.")
        } catch (e: Exception) {
            return@withContext Pair(false, "Connection failed: ${e.localizedMessage ?: e.message}")
        }
    }

    private fun parseElevenLabsError(code: Int, errorBody: String): String {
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
                    401 -> "Invalid ElevenLabs API Key - Please verify your key"
                    429 -> "Quota exceeded or rate limit reached - Check your ElevenLabs account"
                    404 -> "Voice ID not found"
                    else -> "HTTP $code: $errorBody"
                }
            }
        } catch (e: Exception) {
            when (code) {
                401 -> "Invalid API Key"
                429 -> "Quota Exceeded"
                404 -> "Voice ID not found"
                else -> "HTTP $code"
            }
        }
    }

    fun stop() {
        currentPlayingJob?.cancel()
        currentPlayingJob = null
        _isSynthesizing.value = false
        stopMediaPlayerOnly()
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
        } catch (e: Exception) {
            mediaPlayer = null
        }
    }

    fun destroy() {
        stop()
    }
}
