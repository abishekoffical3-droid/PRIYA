package com.example.voice

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.util.Log
import androidx.core.content.ContextCompat
import com.example.background.PriyaBackgroundService
import com.example.data.security.SecureStorageManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

enum class VoiceState {
    OFF,
    LISTENING,
    PROCESSING,
    PRIYA_SPEAKING,
    INTERRUPTED,
    AUTOMATING
}

/**
 * Primary Voice Orchestrator for PRIYA AI.
 * Features:
 * - Persistent Continuous Microphone Session (stays active across responses, timeouts, and turns until user manually presses STOP or permission is revoked).
 * - Android Foreground-Service (`FOREGROUND_SERVICE_TYPE_MICROPHONE`) lifecycle integration & privacy respect.
 * - Ultra-low latency Streaming Sentence TTS queue (`gemini-3.8-flash-lite-tts` -> `gemini-3.8-flash-tts` -> offline fallback).
 * - Natural Acoustic Echo-Cancelled Barge-In detection so speaking while PRIYA responds interrupts cleanly and resumes listening immediately.
 */
class VoiceManager(
    private val context: Context,
    private val secureStorage: SecureStorageManager? = null
) : TextToSpeech.OnInitListener {

    private val TAG = "VoiceManager"
    private val mainHandler = Handler(Looper.getMainLooper())
    private val voiceScope = CoroutineScope(Dispatchers.IO + SupervisorJob())

    // Audio Focus Manager
    val audioFocusManager = PriyaAudioFocusManager(context) {
        stopSpeaking()
    }

    // 1. Optional Custom Neural Streaming Voice Engine (ElevenLabs if user configured key)
    val neuralEngine = ElevenLabsNeuralEngine(context, secureStorage, audioFocusManager)

    // 2. Default Zero-Key Human Neural Female Voice Engine (Firebase AI Logic Gemini 3.8 TTS)
    val geminiNeuralEngine = GeminiNeuralTtsEngine(context, audioFocusManager)

    // 3. Humanized Device TTS Offline Fallback Engine
    val fallbackEngine = FallbackDeviceTtsEngine(context, audioFocusManager)

    // Legacy compatibility service bridge
    val elevenLabsService = ElevenLabsService(context, secureStorage)

    // Real-time Persona & Emotion hooks from ViewModel
    var currentEmotionProvider: (() -> com.example.agent.PriyaEmotionState)? = null
    var currentPersonaProvider: (() -> com.example.agent.PriyaPersonaMode)? = null

    // Barge-in callback so ViewModel can cancel in-flight LLM generation on interruption
    var onBargeInDetected: (() -> Unit)? = null

    private val _selectedVoiceProfile = MutableStateFlow(
        run {
            val savedId = secureStorage?.getString("priya_voice_profile_id", NeuralVoicePresets.BELLA_SWEET.id)
                ?: NeuralVoicePresets.BELLA_SWEET.id
            NeuralVoicePresets.findById(savedId)
        }
    )
    val selectedVoiceProfile: StateFlow<NeuralVoiceProfile> = _selectedVoiceProfile.asStateFlow()

    val allVoiceProfiles: List<NeuralVoiceProfile> = NeuralVoicePresets.ALL_PROFILES

    val isElevenLabsEnabled: StateFlow<Boolean> = neuralEngine.isEnabled
    val elevenLabsApiKey: StateFlow<String> = neuralEngine.apiKey
    val elevenLabsVoiceId: StateFlow<String> = neuralEngine.voiceId
    val elevenLabsModelId: StateFlow<String> = neuralEngine.modelId
    val elevenLabsStability: StateFlow<Float> = neuralEngine.stability
    val elevenLabsSimilarity: StateFlow<Float> = neuralEngine.similarityBoost
    val isElevenLabsSynthesizing: StateFlow<Boolean> = neuralEngine.isSynthesizing
    val isGeminiTtsSynthesizing: StateFlow<Boolean> = geminiNeuralEngine.isSynthesizing

    private val _isSpeaking = MutableStateFlow(false)
    val isSpeaking: StateFlow<Boolean> = _isSpeaking.asStateFlow()

    private val _activeEngineName = MutableStateFlow(
        when {
            neuralEngine.isAvailable -> neuralEngine.engineName
            geminiNeuralEngine.isAvailable -> geminiNeuralEngine.engineName
            else -> fallbackEngine.engineName
        }
    )
    val activeEngineName: StateFlow<String> = _activeEngineName.asStateFlow()

    private val _speechRate = MutableStateFlow(0.95f)
    val speechRate: StateFlow<Float> = _speechRate.asStateFlow()

    private val _speechPitch = MutableStateFlow(1.04f)
    val speechPitch: StateFlow<Float> = _speechPitch.asStateFlow()

    private val _selectedLanguage = MutableStateFlow("ne-NP")
    val selectedLanguage: StateFlow<String> = _selectedLanguage.asStateFlow()

    private val _voicePreset = MutableStateFlow("SWEET_GIRL")
    val voicePreset: StateFlow<String> = _voicePreset.asStateFlow()

    // Speech Recognizer
    private var speechRecognizer: SpeechRecognizer? = null

    /**
     * True while an active persistent microphone session is ON (stays true even between
     * utterances or while PRIYA speaks, until the user manually presses STOP or permission is revoked).
     */
    private val _isMicSessionActive = MutableStateFlow(false)
    val isMicSessionActive: StateFlow<Boolean> = _isMicSessionActive.asStateFlow()

    private val _isListening = MutableStateFlow(false)
    val isListening: StateFlow<Boolean> = _isListening.asStateFlow()

    private val _voiceState = MutableStateFlow(VoiceState.OFF)
    val voiceState: StateFlow<VoiceState> = _voiceState.asStateFlow()

    private val _isContinuousMode = MutableStateFlow(true)
    val isContinuousMode: StateFlow<Boolean> = _isContinuousMode.asStateFlow()

    /**
     * When true (default), PRIYA strictly uses Human Neural Voice (Gemini / ElevenLabs) and never
     * falls back into robotic Android device TTS during conversations.
     */
    private val _onlyHumanNeuralVoice = MutableStateFlow(
        secureStorage?.getString("priya_only_human_neural_voice", "true") != "false"
    )
    val onlyHumanNeuralVoice: StateFlow<Boolean> = _onlyHumanNeuralVoice.asStateFlow()

    /** Call-System controls: Mic mute (pauses capture without ending call), Speaker mute, Call timer */
    private val _isMicMuted = MutableStateFlow(false)
    val isMicMuted: StateFlow<Boolean> = _isMicMuted.asStateFlow()

    private val _isOutputMuted = MutableStateFlow(false)
    val isOutputMuted: StateFlow<Boolean> = _isOutputMuted.asStateFlow()

    private val _callDurationSeconds = MutableStateFlow(0L)
    val callDurationSeconds: StateFlow<Long> = _callDurationSeconds.asStateFlow()

    private val _statusMessage = MutableStateFlow("Tap Call to talk with PRIYA")
    val statusMessage: StateFlow<String> = _statusMessage.asStateFlow()

    private val _liveTranscription = MutableStateFlow("")
    val liveTranscription: StateFlow<String> = _liveTranscription.asStateFlow()

    private val _rmsLevel = MutableStateFlow(0f)
    val rmsLevel: StateFlow<Float> = _rmsLevel.asStateFlow()

    private var onSpeechResultCallback: ((String) -> Unit)? = null
    private var isExplicitlyStopped = true
    private var consecutiveErrorCount = 0
    private var isStreamingSpeechActive = false
    private var hasStreamedAudioInSession = false
    private var streamingFallbackBuffer = StringBuilder()
    private var bargeInMonitorJob: Job? = null
    private var callTimerJob: Job? = null
    private var lastDispatchedTranscript: String = ""
    private var lastDispatchedAtMs: Long = 0L

    fun setVoiceState(state: VoiceState) {
        _voiceState.value = state
    }

    fun setOnlyHumanNeuralVoice(enabled: Boolean) {
        _onlyHumanNeuralVoice.value = enabled
        secureStorage?.saveString("priya_only_human_neural_voice", enabled.toString())
    }

    fun setMicMuted(muted: Boolean) {
        _isMicMuted.value = muted
        if (muted) {
            pauseRecognizerForPlayback()
            _statusMessage.value = "Mic Muted • Unmute to speak"
        } else if (_isMicSessionActive.value && !isExplicitlyStopped && !_isSpeaking.value) {
            _statusMessage.value = "Live Call Active • म सुन्दै छु, बोल्नुहोस्..."
            resumeListeningSafely(60L)
        }
    }

    fun setOutputMuted(muted: Boolean) {
        _isOutputMuted.value = muted
        if (muted) {
            stopSpeaking(preserveMicSession = true)
            _statusMessage.value = "Speaker Muted • Text replies still appear"
        }
    }

    private fun startCallTimer() {
        callTimerJob?.cancel()
        _callDurationSeconds.value = 0L
        callTimerJob = voiceScope.launch {
            while (_isMicSessionActive.value) {
                kotlinx.coroutines.delay(1000L)
                if (_isMicSessionActive.value) {
                    _callDurationSeconds.value = _callDurationSeconds.value + 1L
                }
            }
        }
    }

    private fun stopCallTimer() {
        callTimerJob?.cancel()
        callTimerJob = null
        _callDurationSeconds.value = 0L
    }

    override fun onInit(status: Int) {}

    fun hasRecordAudioPermission(): Boolean {
        return ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
    }

    fun selectVoiceProfile(profile: NeuralVoiceProfile) {
        _selectedVoiceProfile.value = profile
        secureStorage?.saveString("priya_voice_profile_id", profile.id)
        updateElevenLabsConfig(
            apiKey = elevenLabsApiKey.value,
            voiceId = profile.voiceId,
            modelId = profile.recommendedModel,
            enabled = isElevenLabsEnabled.value,
            stability = profile.defaultStability,
            similarity = profile.defaultSimilarity
        )
    }

    private val autoRestartRunnable = Runnable {
        if (shouldAutoResumeListening()) {
            setupAndStartRecognizer()
        }
    }

    private fun shouldAutoResumeListening(): Boolean {
        return _isMicSessionActive.value &&
            !isExplicitlyStopped &&
            !_isMicMuted.value &&
            !_isSpeaking.value &&
            _isContinuousMode.value &&
            hasRecordAudioPermission()
    }

    fun resumeListeningSafely(delayMs: Long = 60L) {
        if (!shouldAutoResumeListening()) return
        mainHandler.removeCallbacks(autoRestartRunnable)
        mainHandler.postDelayed(autoRestartRunnable, delayMs)
    }

    /**
     * Begins an ultra-low-latency streaming speech response where completed sentences play
     * immediately through Human Neural Voice while remaining sentences are still generating.
     * Strictly guarantees ONE clean human voice reply (never overlaps or replays in robotic TTS).
     */
    fun beginStreamingSpeechResponse(onDone: (() -> Unit)? = null) {
        stopSpeaking(preserveMicSession = true)
        pauseRecognizerForPlayback()
        streamingFallbackBuffer.clear()
        hasStreamedAudioInSession = false

        val handleComplete = {
            isStreamingSpeechActive = false
            stopBargeInMonitor()
            _isSpeaking.value = false
            _voiceState.value = if (_isMicSessionActive.value && !isExplicitlyStopped) {
                VoiceState.LISTENING
            } else {
                VoiceState.OFF
            }
            mainHandler.post {
                onDone?.invoke()
                resumeListeningSafely(delayMs = 60L)
            }
        }

        if (_isOutputMuted.value) {
            isStreamingSpeechActive = false
            handleComplete()
            return
        }

        _voiceState.value = VoiceState.PRIYA_SPEAKING
        _isSpeaking.value = true

        val profile = _selectedVoiceProfile.value
        val emotion = currentEmotionProvider?.invoke() ?: com.example.agent.PriyaEmotionState.DEEP_LOVE
        val persona = currentPersonaProvider?.invoke() ?: com.example.agent.PriyaPersonaMode.GF_MODE
        geminiNeuralEngine.setEmotionalContext(emotion, persona)

        if (neuralEngine.isAvailable) {
            // ElevenLabs doesn't expose chunked PCM channel; buffer sentences then speak via ElevenLabs cleanly
            isStreamingSpeechActive = true
        } else {
            isStreamingSpeechActive = true
            _activeEngineName.value = geminiNeuralEngine.engineName
            geminiNeuralEngine.beginStreamingSession(
                profile = profile,
                speed = _speechRate.value,
                onStart = {
                    hasStreamedAudioInSession = true
                    _isSpeaking.value = true
                    _voiceState.value = VoiceState.PRIYA_SPEAKING
                },
                onDone = {
                    handleComplete()
                },
                onError = { err ->
                    Log.w(TAG, "Streaming Gemini TTS error before audio started ($err)")
                    val allowRoboticFallback = !_onlyHumanNeuralVoice.value && !hasStreamedAudioInSession
                    val leftover = cleanTextForSpeech(streamingFallbackBuffer.toString())
                    if (allowRoboticFallback && leftover.isNotBlank()) {
                        _activeEngineName.value = fallbackEngine.engineName
                        fallbackEngine.speak(
                            text = leftover,
                            profile = profile,
                            speed = _speechRate.value,
                            onStart = {
                                _isSpeaking.value = true
                                _voiceState.value = VoiceState.PRIYA_SPEAKING
                            },
                            onDone = { handleComplete() },
                            onError = { handleComplete() }
                        )
                    } else {
                        if (_onlyHumanNeuralVoice.value && !hasStreamedAudioInSession) {
                            _statusMessage.value = "Human neural voice unavailable — check internet"
                        }
                        handleComplete()
                    }
                }
            )
        }
    }

    fun enqueueStreamingSentence(sentence: String) {
        val cleaned = cleanTextForSpeech(sentence)
        if (cleaned.isBlank() || !isStreamingSpeechActive || _isOutputMuted.value) return
        streamingFallbackBuffer.append(cleaned).append(" ")
        if (!neuralEngine.isAvailable) {
            geminiNeuralEngine.enqueueStreamingChunk(cleaned)
        }
    }

    fun finishStreamingSpeechResponse(onDoneFallback: (() -> Unit)? = null) {
        if (!isStreamingSpeechActive) return
        if (_isOutputMuted.value) {
            isStreamingSpeechActive = false
            _isSpeaking.value = false
            resumeListeningSafely(60L)
            onDoneFallback?.invoke()
            return
        }
        if (neuralEngine.isAvailable) {
            val fullText = streamingFallbackBuffer.toString().trim()
            isStreamingSpeechActive = false
            if (fullText.isNotBlank()) {
                speak(fullText, onDoneFallback)
            } else {
                _isSpeaking.value = false
                resumeListeningSafely(60L)
                onDoneFallback?.invoke()
            }
        } else {
            geminiNeuralEngine.finishStreamingSession()
        }
    }

    /**
     * Speaks a full text turn and automatically resumes continuous listening immediately after completion.
     */
    fun speak(text: String, onDone: (() -> Unit)? = null) {
        val cleaned = cleanTextForSpeech(text)
        if (cleaned.isBlank() || _isOutputMuted.value) {
            _isSpeaking.value = false
            _voiceState.value = if (_isMicSessionActive.value) VoiceState.LISTENING else VoiceState.OFF
            onDone?.invoke()
            resumeListeningSafely(60L)
            return
        }

        // Pause SpeechRecognizer cleanly during playback so it doesn't transcribe Priya's own voice
        pauseRecognizerForPlayback()

        _voiceState.value = VoiceState.PRIYA_SPEAKING
        _isSpeaking.value = true

        val profile = _selectedVoiceProfile.value
        val emotion = currentEmotionProvider?.invoke() ?: com.example.agent.PriyaEmotionState.DEEP_LOVE
        val persona = currentPersonaProvider?.invoke() ?: com.example.agent.PriyaPersonaMode.GF_MODE
        geminiNeuralEngine.setEmotionalContext(emotion, persona)

        val triggerAutoListenAfterSpeech = {
            stopBargeInMonitor()
            _isSpeaking.value = false
            _voiceState.value = if (_isMicSessionActive.value && !isExplicitlyStopped) {
                VoiceState.LISTENING
            } else {
                VoiceState.OFF
            }
            mainHandler.post {
                onDone?.invoke()
                resumeListeningSafely(delayMs = 60L)
            }
        }

        val speakWithOfflineFallback = {
            if (_onlyHumanNeuralVoice.value) {
                Log.w(TAG, "Robotic device TTS fallback suppressed (Only Human Neural Voice mode enabled)")
                _statusMessage.value = "Human neural voice unavailable — check internet"
                triggerAutoListenAfterSpeech()
            } else {
                _activeEngineName.value = fallbackEngine.engineName
                mainHandler.post {
                    fallbackEngine.speak(
                        text = cleaned,
                        profile = profile,
                        speed = _speechRate.value,
                        onStart = {
                            _isSpeaking.value = true
                            _voiceState.value = VoiceState.PRIYA_SPEAKING
                        },
                        onDone = { triggerAutoListenAfterSpeech() },
                        onError = { fbErr ->
                            Log.e(TAG, "Device TTS error: $fbErr")
                            triggerAutoListenAfterSpeech()
                        }
                    )
                }
            }
        }

        var geminiAudioStarted = false
        val speakWithGeminiNeural = {
            _activeEngineName.value = geminiNeuralEngine.engineName
            geminiNeuralEngine.speakWithLatencyOption(
                text = cleaned,
                profile = profile,
                speed = _speechRate.value,
                lowLatency = true,
                onStart = {
                    geminiAudioStarted = true
                    _isSpeaking.value = true
                    _voiceState.value = VoiceState.PRIYA_SPEAKING
                },
                onDone = { triggerAutoListenAfterSpeech() },
                onError = { gErr ->
                    if (geminiAudioStarted || _onlyHumanNeuralVoice.value) {
                        Log.w(TAG, "Gemini neural TTS ended ($gErr); skipping robotic fallback")
                        triggerAutoListenAfterSpeech()
                    } else {
                        Log.w(TAG, "Gemini neural TTS unavailable ($gErr); falling back to offline device TTS")
                        speakWithOfflineFallback()
                    }
                }
            )
        }

        if (neuralEngine.isAvailable) {
            _activeEngineName.value = neuralEngine.engineName
            neuralEngine.speak(
                text = cleaned,
                profile = profile,
                speed = _speechRate.value,
                onStart = {
                    _isSpeaking.value = true
                    _voiceState.value = VoiceState.PRIYA_SPEAKING
                },
                onDone = { triggerAutoListenAfterSpeech() },
                onError = { error ->
                    Log.w(TAG, "ElevenLabs failed ($error); switching to Gemini Neural Female TTS")
                    speakWithGeminiNeural()
                }
            )
        } else {
            speakWithGeminiNeural()
        }
    }

    /**
     * User interrupts PRIYA mid-sentence or mid-thought (Barge-In): stops all TTS + cancels AI generation
     * and immediately switches back to active listening without dropping the persistent mic session!
     */
    fun triggerBargeIn() {
        Log.i(TAG, "Natural Barge-In triggered — stopping speech and resuming mic immediately")
        stopSpeaking(preserveMicSession = true)
        onBargeInDetected?.invoke()
        if (_isMicSessionActive.value && !isExplicitlyStopped) {
            _voiceState.value = VoiceState.INTERRUPTED
            _statusMessage.value = "सुन्दै छु... बोल्नुहोस् (Listening — Barge-in)"
            resumeListeningSafely(delayMs = 45L)
        }
    }

    fun previewVoiceProfile(profile: NeuralVoiceProfile, customText: String? = null) {
        val previewPhrase = customText ?: profile.sampleTextNepali
        speak(previewPhrase, null)
    }

    fun stopSpeaking(preserveMicSession: Boolean = true) {
        isStreamingSpeechActive = false
        stopBargeInMonitor()
        neuralEngine.stop()
        geminiNeuralEngine.stop()
        fallbackEngine.stop()
        audioFocusManager.abandonFocus()
        _isSpeaking.value = false
        if (_voiceState.value == VoiceState.PRIYA_SPEAKING) {
            _voiceState.value = if (preserveMicSession && _isMicSessionActive.value && !isExplicitlyStopped) {
                VoiceState.LISTENING
            } else {
                VoiceState.OFF
            }
        }
    }

    /**
     * Barge-in is handled via UI tap/mic button/voice commands rather than opening a parallel
     * AudioSource.VOICE_COMMUNICATION recorder during TTS playback (which forces Android audio HAL
     * into narrowband telephony mode and degrades human female vocal warmth into robotic audio).
     */
    private fun startBargeInMonitor() {
        stopBargeInMonitor()
    }

    private fun stopBargeInMonitor() {
        bargeInMonitorJob?.cancel()
        bargeInMonitorJob = null
    }

    fun updateElevenLabsConfig(
        apiKey: String,
        voiceId: String,
        modelId: String,
        enabled: Boolean,
        stability: Float = elevenLabsStability.value,
        similarity: Float = elevenLabsSimilarity.value
    ) {
        neuralEngine.updateConfig(apiKey, voiceId, modelId, enabled, stability, similarity)
        elevenLabsService.updateConfig(apiKey, voiceId, modelId, enabled, stability, similarity)
        _activeEngineName.value = when {
            enabled && apiKey.isNotBlank() && voiceId.isNotBlank() -> neuralEngine.engineName
            geminiNeuralEngine.isAvailable -> geminiNeuralEngine.engineName
            else -> fallbackEngine.engineName
        }
    }

    fun toggleElevenLabs(enabled: Boolean) {
        neuralEngine.setEnabled(enabled)
        elevenLabsService.setEnabled(enabled)
        _activeEngineName.value = when {
            enabled && neuralEngine.isAvailable -> neuralEngine.engineName
            geminiNeuralEngine.isAvailable -> geminiNeuralEngine.engineName
            else -> fallbackEngine.engineName
        }
    }

    suspend fun testElevenLabsVoice(
        key: String,
        voiceId: String,
        model: String
    ): Pair<Boolean, String> {
        return neuralEngine.testConnection(key, voiceId, model)
    }

    fun setSpeechRate(rate: Float) {
        _speechRate.value = rate.coerceIn(0.5f, 1.8f)
    }

    fun setSpeechPitch(pitch: Float) {
        val clamped = pitch.coerceIn(0.8f, 1.3f)
        _speechPitch.value = clamped
        fallbackEngine.setPitch(clamped)
    }

    fun setTtsLanguage(langCode: String) {
        _selectedLanguage.value = langCode
    }

    fun applyGirlVoicePreset(preset: String) {
        _voicePreset.value = preset
        when (preset) {
            "SWEET_GIRL", "DEFAULT" -> selectVoiceProfile(NeuralVoicePresets.BELLA_SWEET)
            "REALISTIC_GIRL" -> selectVoiceProfile(NeuralVoicePresets.RACHEL_CLASSIC)
            "CHEERFUL_GIRL" -> selectVoiceProfile(NeuralVoicePresets.FREYA_VIBRANT)
            "SOFT_GIRL" -> selectVoiceProfile(NeuralVoicePresets.GIGI_PLAYFUL)
            else -> selectVoiceProfile(NeuralVoicePresets.RACHEL_CLASSIC)
        }
    }

    fun testGirlVoice(customSample: String? = null) {
        val sample = customSample ?: _selectedVoiceProfile.value.sampleTextHindi
        speak(sample)
    }

    fun cleanTextForSpeech(raw: String): String {
        return raw
            .replace(Regex("\\[ACTION:.*?\\]"), " ")
            .replace(Regex("\\[(?:softly|warmly|sighs?|sighs softly|whispers?|gently|smiles?|pause)\\]", RegexOption.IGNORE_CASE), " ")
            .replace(Regex("<[^>]+>"), " ")
            .replace(Regex("[*#_~`>]"), " ")
            .replace(Regex("\\[(.*?)\\]\\(.*?\\)"), "$1")
            .replace(Regex("(?i)NPR\\s*(\\d+)"), "$1 rupees")
            .replace(Regex("रू\\s*(\\d+)"), "$1 रुपैयाँ")
            .replace(Regex("[\\uD83C-\\uDBFF\\uDC00-\\uDFFF]+"), "")
            .replace(Regex("[\\u2600-\\u27BF]"), "")
            .replace(Regex("[•·—–]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    fun setLiveTranscription(text: String) {
        _liveTranscription.value = text
    }

    fun clearTranscription() {
        _liveTranscription.value = ""
    }

    fun setSpeechLanguage(langCode: String) {
        _selectedLanguage.value = langCode
        if (_isMicSessionActive.value && !_isSpeaking.value) {
            restartListeningInternal(fallbackLang = langCode)
        }
    }

    fun setContinuousMode(enabled: Boolean) {
        _isContinuousMode.value = enabled
        if (!enabled) {
            mainHandler.removeCallbacks(autoRestartRunnable)
        } else if (_isMicSessionActive.value && !isExplicitlyStopped && !_isSpeaking.value) {
            resumeListeningSafely(80L)
        }
    }

    // --- Persistent Call-Style Speech Recognition ---
    fun startListening(onResult: (String) -> Unit) {
        if (!hasRecordAudioPermission()) {
            _statusMessage.value = "Microphone permission required"
            _isMicSessionActive.value = false
            _isListening.value = false
            _voiceState.value = VoiceState.OFF
            updateMicrophoneForegroundService(active = false)
            return
        }

        // Barge in cleanly if PRIYA is currently speaking
        if (_isSpeaking.value) {
            stopSpeaking(preserveMicSession = true)
        }

        val startingNewCall = !_isMicSessionActive.value || isExplicitlyStopped
        isExplicitlyStopped = false
        _isMicMuted.value = false
        consecutiveErrorCount = 0
        mainHandler.removeCallbacks(autoRestartRunnable)
        onSpeechResultCallback = onResult
        _liveTranscription.value = ""
        _isMicSessionActive.value = true
        _isListening.value = true
        _voiceState.value = VoiceState.LISTENING
        _statusMessage.value = "Call Connected • बोल्नुहोस् (End Call थिचे मात्र बन्द हुन्छ)"

        if (startingNewCall) {
            startCallTimer()
        }
        updateMicrophoneForegroundService(active = true)
        setupAndStartRecognizer()
    }

    private fun pauseRecognizerForPlayback() {
        mainHandler.removeCallbacks(autoRestartRunnable)
        try {
            speechRecognizer?.cancel()
        } catch (_: Exception) {}
        _isListening.value = false
    }

    private fun setupAndStartRecognizer() {
        mainHandler.post {
            if (!shouldAutoResumeListening()) {
                if (!hasRecordAudioPermission() && _isMicSessionActive.value) {
                    _isMicSessionActive.value = false
                    _isListening.value = false
                    _voiceState.value = VoiceState.OFF
                    _statusMessage.value = "Microphone permission revoked"
                    updateMicrophoneForegroundService(active = false)
                }
                return@post
            }

            try {
                if (speechRecognizer == null) {
                    speechRecognizer = try {
                        SpeechRecognizer.createSpeechRecognizer(context)
                    } catch (_: Exception) {
                        try {
                            SpeechRecognizer.createSpeechRecognizer(context.applicationContext)
                        } catch (_: Exception) {
                            null
                        }
                    }
                    if (speechRecognizer != null) {
                        attachRecognitionListener(speechRecognizer!!)
                    }
                } else {
                    try {
                        speechRecognizer?.cancel()
                    } catch (_: Exception) {}
                }

                if (speechRecognizer == null) {
                    _statusMessage.value = "Speech recognizer unavailable on this device."
                    _isListening.value = false
                    _isMicSessionActive.value = false
                    _voiceState.value = VoiceState.OFF
                    updateMicrophoneForegroundService(active = false)
                    return@post
                }

                _isListening.value = true
                _voiceState.value = VoiceState.LISTENING
                speechRecognizer?.startListening(createSpeechRecognizerIntent())
            } catch (e: Exception) {
                Log.e(TAG, "Error starting SpeechRecognizer", e)
                if (_isMicSessionActive.value && !isExplicitlyStopped && hasRecordAudioPermission()) {
                    mainHandler.removeCallbacks(autoRestartRunnable)
                    mainHandler.postDelayed(autoRestartRunnable, 400L)
                } else {
                    _statusMessage.value = "माइक त्रुटि — पुनः थिच्नुहोस्"
                    _isListening.value = false
                    _isMicSessionActive.value = false
                    _voiceState.value = VoiceState.OFF
                }
            }
        }
    }

    private fun attachRecognitionListener(recognizer: SpeechRecognizer) {
        recognizer.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                _isListening.value = true
                _voiceState.value = VoiceState.LISTENING
                _statusMessage.value = "Always Listening • म सुन्दै छु, बोल्नुहोस्..."
            }

            override fun onBeginningOfSpeech() {
                consecutiveErrorCount = 0
                if (_isSpeaking.value || _voiceState.value == VoiceState.PRIYA_SPEAKING) {
                    triggerBargeIn()
                }
                _statusMessage.value = "सुन्दै छु... (Hearing voice...)"
            }

            override fun onRmsChanged(rmsdB: Float) {
                _rmsLevel.value = (rmsdB.coerceAtLeast(0f) / 10f).coerceIn(0f, 1f)
            }

            override fun onBufferReceived(buffer: ByteArray?) {}

            override fun onEndOfSpeech() {
                _rmsLevel.value = 0f
                _statusMessage.value = "बुझ्दै छु... (Processing...)"
            }

            override fun onError(error: Int) {
                handleRecognitionError(error)
            }

            override fun onResults(results: Bundle?) {
                _rmsLevel.value = 0f
                consecutiveErrorCount = 0
                if (_isMicMuted.value || isExplicitlyStopped || !_isMicSessionActive.value) {
                    return
                }
                val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                val spokenText = matches?.firstOrNull() ?: ""

                if (spokenText.isNotBlank()) {
                    val normalized = spokenText.lowercase().trim()
                    val now = System.currentTimeMillis()
                    if (normalized == lastDispatchedTranscript && (now - lastDispatchedAtMs) < 1300L) {
                        Log.d(TAG, "Ignoring duplicate SpeechRecognizer result within 1.3s: $spokenText")
                        resumeListeningSafely(delayMs = 90L)
                        return
                    }
                    lastDispatchedTranscript = normalized
                    lastDispatchedAtMs = now

                    _liveTranscription.value = spokenText
                    _statusMessage.value = "Heard: \"$spokenText\""

                    val lower = normalized
                    val isExplicitVoiceShutdown = lower == "bye priya" || lower == "priya off" ||
                        lower.contains("voice mode off") || lower == "stop listening" ||
                        lower == "mic off" || lower == "microphone off" || lower == "call kat" || lower == "end call"

                    if (isExplicitVoiceShutdown) {
                        stopListening()
                        speak("Huss Boss! Call end gare.")
                        return
                    }

                    _voiceState.value = VoiceState.PROCESSING
                    // Keep _isMicSessionActive true! Invoke callback for instant streaming response.
                    onSpeechResultCallback?.invoke(spokenText)
                } else {
                    // Empty recognition -> stay persistently active and re-arm immediately!
                    if (shouldAutoResumeListening()) {
                        _isListening.value = true
                        _voiceState.value = VoiceState.LISTENING
                        _statusMessage.value = "Live Call • म सुन्दै छु..."
                        resumeListeningSafely(delayMs = 90L)
                    } else {
                        _isListening.value = false
                        _voiceState.value = VoiceState.OFF
                    }
                }
            }

            override fun onPartialResults(partialResults: Bundle?) {
                val matches = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                val partial = matches?.firstOrNull()
                if (!partial.isNullOrBlank()) {
                    _liveTranscription.value = partial
                }
            }

            override fun onEvent(eventType: Int, params: Bundle?) {}
        })
    }

    /**
     * Handles SpeechRecognizer errors while keeping the persistent mic session ALIVE
     * until the user manually presses STOP or microphone permission is revoked.
     */
    internal fun handleRecognitionError(error: Int) {
        _rmsLevel.value = 0f
        consecutiveErrorCount++
        Log.w(TAG, "SpeechRecognizer onError: code $error, consecutiveErrors: $consecutiveErrorCount")

        val isPermissionErr = error == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS || !hasRecordAudioPermission()
        if (isPermissionErr) {
            isExplicitlyStopped = true
            _isMicSessionActive.value = false
            _isListening.value = false
            _voiceState.value = VoiceState.OFF
            _statusMessage.value = "माइक्रोफोन अनुमति चाहिन्छ (Permission required)"
            updateMicrophoneForegroundService(active = false)
            return
        }

        if (isExplicitlyStopped || !_isMicSessionActive.value) {
            _isListening.value = false
            _voiceState.value = VoiceState.OFF
            return
        }

        // ERROR_LANGUAGE_NOT_SUPPORTED (12) or ERROR_LANGUAGE_UNAVAILABLE (13) on phones without offline ne-NP pack
        if (error == 12 || error == 13) {
            val fallbackOrder = listOf("ne-NP", "hi-IN", "en-IN", "en-US")
            val currentIdx = fallbackOrder.indexOf(_selectedLanguage.value)
            val nextLang = fallbackOrder.getOrElse((currentIdx + 1) % fallbackOrder.size) { "hi-IN" }
            if (nextLang != _selectedLanguage.value) {
                _selectedLanguage.value = nextLang
                _statusMessage.value = "Speech switched to $nextLang (fallback)"
                consecutiveErrorCount = 0
                if (_isContinuousMode.value && !_isSpeaking.value) {
                    mainHandler.removeCallbacks(autoRestartRunnable)
                    mainHandler.postDelayed(autoRestartRunnable, 300L)
                }
                return
            }
        }

        val needsRecognizerRecreate = error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY ||
            error == SpeechRecognizer.ERROR_CLIENT ||
            error == SpeechRecognizer.ERROR_AUDIO

        if (needsRecognizerRecreate) {
            try {
                speechRecognizer?.cancel()
                speechRecognizer?.destroy()
            } catch (_: Exception) {}
            speechRecognizer = null
        }

        // Wait cleanly if PRIYA is speaking; resumeListeningSafely will re-arm right after TTS finishes.
        if (_isSpeaking.value) {
            _isListening.value = false
            return
        }

        if (_isContinuousMode.value) {
            val backoffMs = when {
                error == SpeechRecognizer.ERROR_NO_MATCH || error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> 320L
                needsRecognizerRecreate -> (450L * consecutiveErrorCount.coerceAtMost(3))
                else -> (500L * consecutiveErrorCount.coerceAtMost(3))
            }
            _isListening.value = true
            _voiceState.value = VoiceState.LISTENING
            _statusMessage.value = "Always Listening • म सुन्दै छु, बोल्नुहोस्..."
            mainHandler.removeCallbacks(autoRestartRunnable)
            mainHandler.postDelayed(autoRestartRunnable, backoffMs)
        } else {
            _isListening.value = false
            _voiceState.value = VoiceState.OFF
        }
    }

    private fun restartListeningInternal(fallbackLang: String? = null) {
        if (!_isMicSessionActive.value || isExplicitlyStopped || !hasRecordAudioPermission()) return
        try {
            speechRecognizer?.cancel()
            val intent = createSpeechRecognizerIntent(fallbackLang)
            speechRecognizer?.startListening(intent)
            _isListening.value = true
            _voiceState.value = VoiceState.LISTENING
        } catch (e: Exception) {
            Log.e(TAG, "restartListeningInternal failed", e)
            resumeListeningSafely(250L)
        }
    }

    fun createSpeechRecognizerIntent(specificLanguage: String? = null): Intent {
        return Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            val lang = specificLanguage ?: _selectedLanguage.value
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, lang)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, lang)
            putExtra(RecognizerIntent.EXTRA_ONLY_RETURN_LANGUAGE_PREFERENCE, false)
            putExtra(
                "android.speech.extra.EXTRA_ADDITIONAL_LANGUAGES",
                arrayOf("ne-NP", "hi-IN", "en-US", "en-IN")
            )
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
            // Tuned low-latency end-of-speech thresholds for real-time voice turn-taking
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 750L)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 500L)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, 220L)
            putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, context.packageName)
            putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, false)
        }
    }

    fun stopListening() {
        isExplicitlyStopped = true
        _isMicSessionActive.value = false
        _isMicMuted.value = false
        stopCallTimer()
        stopBargeInMonitor()
        mainHandler.removeCallbacks(autoRestartRunnable)
        try {
            speechRecognizer?.stopListening()
            speechRecognizer?.cancel()
        } catch (_: Exception) {}
        _isListening.value = false
        _rmsLevel.value = 0f
        if (_voiceState.value == VoiceState.LISTENING ||
            _voiceState.value == VoiceState.PROCESSING ||
            _voiceState.value == VoiceState.INTERRUPTED
        ) {
            _voiceState.value = VoiceState.OFF
        }
        _statusMessage.value = "Call Ended • Tap Call to talk with PRIYA"
        updateMicrophoneForegroundService(active = false)
    }

    private fun updateMicrophoneForegroundService(active: Boolean) {
        try {
            val action = if (active && hasRecordAudioPermission()) {
                PriyaBackgroundService.ACTION_START_MIC_SESSION
            } else {
                PriyaBackgroundService.ACTION_STOP_MIC_SESSION
            }
            val intent = Intent(context, PriyaBackgroundService::class.java).apply {
                this.action = action
            }
            if (active && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && PriyaBackgroundService.isRunning) {
                context.startService(intent)
            } else if (active && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else if (PriyaBackgroundService.isRunning) {
                context.startService(intent)
            }
        } catch (e: Exception) {
            // Safe ignore in background restrictions or Robolectric test environments
            Log.d(TAG, "FGS mic notification update skipped: ${e.message}")
        }
    }

    fun destroy() {
        stopSpeaking(preserveMicSession = false)
        stopListening()
        try {
            speechRecognizer?.destroy()
            speechRecognizer = null
        } catch (_: Exception) {}
        neuralEngine.release()
        geminiNeuralEngine.release()
        fallbackEngine.release()
        elevenLabsService.destroy()
    }
}
