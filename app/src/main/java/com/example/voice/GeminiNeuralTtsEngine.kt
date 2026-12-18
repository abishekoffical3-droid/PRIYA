package com.example.voice

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.media.MediaPlayer
import android.os.Handler
import android.os.Looper
import android.util.Log
import com.example.agent.PriyaEmotionState
import com.example.agent.PriyaPersonaMode
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.InlineDataPart
import com.google.firebase.ai.type.PublicPreviewAPI
import com.google.firebase.ai.type.ResponseModality
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.SpeechConfig
import com.google.firebase.ai.type.Voice
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.MessageDigest
import java.util.concurrent.atomic.AtomicInteger

/**
 * Zero-API-key Human Neural Voice Engine powered by Firebase AI Logic.
 *
 * Cascades reliably across supported Gemini TTS models (`gemini-3.8-flash-tts`,
 * `gemini-3.1-flash-tts-preview`, `gemini-3.8-flash-lite-tts`), caches the verified working
 * model, shapes speech naturally with gentle punctuation (never literal `<...>` tags), and plays
 * audio using `USAGE_MEDIA` full-bandwidth DAC routing so voice quality remains warm, sweet,
 * clear, and 100% non-robotic on real Android speakers.
 */
class GeminiNeuralTtsEngine(
    private val context: Context,
    private val audioFocusManager: PriyaAudioFocusManager
) : NeuralVoiceEngine {

    companion object {
        private const val TAG = "GeminiNeuralTtsEngine"
        const val PRIMARY_TTS_MODEL = "gemini-3.1-flash-tts-preview"
        const val SECONDARY_TTS_MODEL = "gemini-3.8-flash-tts"
        const val FALLBACK_TTS_MODEL = "gemini-3.8-flash-lite-tts"

        internal val TTS_MODEL_PRIORITY = listOf(
            PRIMARY_TTS_MODEL,
            SECONDARY_TTS_MODEL,
            FALLBACK_TTS_MODEL
        )

        private const val DEFAULT_SAMPLE_RATE_HZ = 24_000
        private const val PRIMARY_TIMEOUT_MS = 18_000L
        private const val SECONDARY_TIMEOUT_MS = 18_000L

        private val RATE_MIME_REGEX = Regex("rate=(\\d{4,6})", RegexOption.IGNORE_CASE)
    }

    override val engineName: String = "Priya Human Neural Voice (Gemini TTS)"
    override val isAvailable: Boolean = true

    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private val mainHandler = Handler(Looper.getMainLooper())

    private val _isSynthesizing = MutableStateFlow(false)
    override val isSynthesizing: StateFlow<Boolean> = _isSynthesizing.asStateFlow()

    private val _isPlaying = MutableStateFlow(false)
    override val isPlaying: StateFlow<Boolean> = _isPlaying.asStateFlow()

    private var activeJob: Job? = null
    private var mediaPlayer: MediaPlayer? = null
    private var activeAudioTrack: AudioTrack? = null
    private var streamQueueChannel: Channel<String>? = null
    private val sessionIdGenerator = AtomicInteger(0)

    @Volatile
    private var verifiedWorkingModel: String? = null

    private var activeEmotion: PriyaEmotionState = PriyaEmotionState.DEEP_LOVE
    private var activePersona: PriyaPersonaMode = PriyaPersonaMode.GF_MODE

    fun setEmotionalContext(emotion: PriyaEmotionState, persona: PriyaPersonaMode) {
        activeEmotion = emotion
        activePersona = persona
    }

    @OptIn(PublicPreviewAPI::class)
    private fun createTtsModel(modelName: String, voiceName: String): GenerativeModel {
        val config = generationConfig {
            responseModalities = listOf(ResponseModality.AUDIO)
            speechConfig = SpeechConfig(voice = Voice(voiceName))
        }
        return Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = config
        )
    }

    /**
     * Shapes text cleanly for natural human female prosody using soft punctuation.
     * Avoids injecting raw `<short pause>` / `<sigh>` tags that preview models can speak literally.
     */
    internal fun shapeNaturalTextForSpeech(text: String): String {
        val strippedTags = text
            .replace(Regex("<[^>]+>"), " ")
            .replace(Regex("\\[(?:softly|warmly|sighs?|sighs softly|whispers?|gently|smiles?|pause|ACTION:[^\\]]*)\\]", RegexOption.IGNORE_CASE), " ")
            .replace(Regex("[*#_~`>]"), " ")
            .replace("...", ", ... ")
            .replace(Regex("\\s+"), " ")
            .trim()
        return strippedTags
    }

    /**
     * Builds the model-appropriate input prompt:
     * - `gemini-3.1-flash-tts-preview` natively interprets `# AUDIO PROFILE / ### DIRECTOR'S NOTES / #### TRANSCRIPT`
     *   for hyper-realistic mild-cold human female prosody.
     * - `gemini-3.8-flash-tts` and `gemini-3.8-flash-lite-tts` speak plain text directly, so passing markdown
     *   headers/brackets causes them to read stage notes aloud.
     */
    internal fun buildPromptForModel(
        modelName: String,
        shapedText: String,
        profile: NeuralVoiceProfile,
        emotion: PriyaEmotionState = activeEmotion,
        persona: PriyaPersonaMode = activePersona
    ): String {
        return if (modelName == PRIMARY_TTS_MODEL) {
            buildDirectedSpeechPrompt(shapedText, profile, emotion, persona)
        } else {
            shapedText
        }
    }

    /**
     * Wraps the spoken line inside Gemini 3.1 Flash TTS Director's Notes & Transcript framing so
     * Priya speaks like a 100% real human young woman with a soft mild-cold husky warmth without
     * ever reading stage notes aloud.
     */
    internal fun buildDirectedSpeechPrompt(
        cleanedText: String,
        profile: NeuralVoiceProfile,
        emotion: PriyaEmotionState = activeEmotion,
        persona: PriyaPersonaMode = activePersona
    ): String {
        val emotionDirection = when (emotion) {
            PriyaEmotionState.CARING_WORRIED ->
                "Deeply worried, extra gentle and protective, slow warm comforting cadence"
            PriyaEmotionState.TENDER_DEVOTION, PriyaEmotionState.DEEP_LOVE ->
                "Intimately affectionate, sweet heartfelt softness, tender caring warmth"
            PriyaEmotionState.CUTE_NAKHARA ->
                "Cute, lightly teasing smile in her voice, playful yet soft and delicate"
            PriyaEmotionState.POUTING_RISAYEKI ->
                "Adorable soft pout, slightly dramatic yet deeply affectionate and gentle"
            PriyaEmotionState.MELTING_SHY ->
                "Softly blushing shyness, gentle quiet warmth, delicate feminine hesitation"
            PriyaEmotionState.JEALOUS_POSSESSIVE ->
                "Sweetly possessive playful tone, warm affectionate closeness"
            PriyaEmotionState.EXCITED_BOUNCING ->
                "Warmly happy and cheerful, genuine human smile yet softly breathy"
            PriyaEmotionState.DRAMA_QUEEN ->
                "Playfully expressive yet affectionate and soft human delivery"
        }
        val inlineCue = when (emotion) {
            PriyaEmotionState.CARING_WORRIED, PriyaEmotionState.MELTING_SHY -> "[softly]"
            PriyaEmotionState.CUTE_NAKHARA, PriyaEmotionState.EXCITED_BOUNCING -> "[warmly]"
            PriyaEmotionState.POUTING_RISAYEKI, PriyaEmotionState.DRAMA_QUEEN -> "[sighs softly]"
            else -> "[softly]"
        }
        val personaNote = if (persona == PriyaPersonaMode.GF_MODE) {
            "Close personal companion speaking tenderly to someone she loves"
        } else {
            "Warm, attentive personal assistant speaking like a close friend"
        }

        return buildString {
            appendLine("# AUDIO PROFILE: Priya")
            appendLine("## THE SCENE: Cozy close-mic voice conversation")
            appendLine(
                "Priya is a real 22-year-old Nepali/South Asian young woman speaking close to the microphone in a quiet room. " +
                    "She has a gentle mild cold (sardi) giving her voice an extra soft, slightly husky, warmly nasal, soothing natural human tone."
            )
            appendLine()
            appendLine("### DIRECTOR'S NOTES")
            appendLine("- Character Voice: ${profile.geminiStylePrompt}")
            appendLine("- Cold-Touch Human Realism: Subtle mild-cold softness — delicately husky throat warmth, gentle nasal resonance, soft unhurried breaths, velvet-soft consonants. Never robotic, never metallic, never newsreader-flat.")
            appendLine("- Emotional Delivery: $emotionDirection ($personaNote)")
            appendLine("- Pronunciation & Pacing: Natural Nepali, Romanized Nepali, Hindi, and English flow with natural comma pauses.")
            appendLine()
            appendLine("#### TRANSCRIPT")
            append("$inlineCue $cleanedText")
        }
    }

    private fun orderedModelsForAttempt(preferLowLatency: Boolean): List<String> {
        val verified = verifiedWorkingModel
        val baseOrder = if (preferLowLatency) {
            listOf(PRIMARY_TTS_MODEL, FALLBACK_TTS_MODEL, SECONDARY_TTS_MODEL)
        } else {
            TTS_MODEL_PRIORITY
        }
        if (verified != null && verified in baseOrder) {
            return listOf(verified) + baseOrder.filter { it != verified }
        }
        return baseOrder
    }

    private fun isFatalAuthOrCancel(e: Throwable): Boolean {
        if (e is CancellationException && e !is TimeoutCancellationException) return true
        if (e is ServerException) {
            val msg = e.message.orEmpty().lowercase()
            if ("app check" in msg || Regex("\\b403\\b").containsMatchIn(msg)) {
                return true
            }
        }
        return false
    }

    /**
     * Begins a streamed sentence-by-sentence voice session over a continuous high-fidelity AudioTrack.
     */
    fun beginStreamingSession(
        profile: NeuralVoiceProfile,
        speed: Float = 1.0f,
        onStart: (() -> Unit)? = null,
        onDone: (() -> Unit)? = null,
        onError: ((String) -> Unit)? = null
    ) {
        stop()
        val sessionId = sessionIdGenerator.incrementAndGet()
        val voiceName = profile.geminiVoiceName.ifBlank { "Vindemiatrix" }
        val channel = Channel<String>(Channel.UNLIMITED)
        streamQueueChannel = channel

        activeJob = scope.launch {
            var track: AudioTrack? = null
            var trackSampleRate = DEFAULT_SAMPLE_RATE_HZ
            var startedNotified = false

            try {
                for (rawSentence in channel) {
                    if (sessionId != sessionIdGenerator.get()) {
                        throw CancellationException("TTS stream session superseded")
                    }
                    val trimmed = rawSentence.trim()
                    if (trimmed.isBlank()) continue

                    val shapedText = shapeNaturalTextForSpeech(trimmed)
                    if (shapedText.isBlank()) continue

                    val cacheDir = File(context.cacheDir, "priya_gemini_tts_cache").apply { mkdirs() }
                    val cacheKey = generateCacheKey(shapedText, profile.id, voiceName, activeEmotion.id)
                    val cachedWav = File(cacheDir, "$cacheKey.wav")

                    if (!startedNotified) {
                        _isSynthesizing.value = true
                    }

                    if (cachedWav.exists() && cachedWav.length() > 44L) {
                        val allBytes = cachedWav.readBytes()
                        val wavRate = extractWavSampleRate(allBytes) ?: DEFAULT_SAMPLE_RATE_HZ
                        val rawPcm = stripWavHeaderIfPresent(allBytes)
                        if (rawPcm.isNotEmpty()) {
                            if (track == null || trackSampleRate != wavRate) {
                                releaseTrackQuietly(track)
                                audioFocusManager.requestFocus()
                                trackSampleRate = wavRate
                                track = createStreamingAudioTrack(trackSampleRate)
                                track.play()
                            }
                            if (!startedNotified) {
                                startedNotified = true
                                _isSynthesizing.value = false
                                _isPlaying.value = true
                                mainHandler.post { onStart?.invoke() }
                            }
                            writePcmInChunks(track, rawPcm, sessionId)
                            continue
                        }
                    }

                    val (pcmBytes, resolvedRate) = streamSentenceWithCascade(
                        shapedText = shapedText,
                        profile = profile,
                        voiceName = voiceName,
                        sessionId = sessionId,
                        ensureTrack = { rate ->
                            if (track == null || trackSampleRate != rate) {
                                releaseTrackQuietly(track)
                                audioFocusManager.requestFocus()
                                trackSampleRate = rate
                                track = createStreamingAudioTrack(rate)
                                track!!.play()
                            }
                            track!!
                        },
                        onFirstAudioChunk = {
                            if (!startedNotified) {
                                startedNotified = true
                                _isSynthesizing.value = false
                                _isPlaying.value = true
                                mainHandler.post { onStart?.invoke() }
                            }
                        }
                    )

                    if (pcmBytes.isNotEmpty()) {
                        writeWavFile(cachedWav, pcmBytes, resolvedRate)
                    }
                }

                try {
                    track?.stop()
                } catch (_: Exception) {}

                _isSynthesizing.value = false
                _isPlaying.value = false
                audioFocusManager.abandonFocus()

                if (sessionId == sessionIdGenerator.get()) {
                    mainHandler.post {
                        if (startedNotified) {
                            onDone?.invoke()
                        } else {
                            onError?.invoke("No audio stream produced")
                        }
                    }
                }
            } catch (e: CancellationException) {
                _isSynthesizing.value = false
                _isPlaying.value = false
                throw e
            } catch (e: Exception) {
                _isSynthesizing.value = false
                _isPlaying.value = false
                audioFocusManager.abandonFocus()
                Log.w(TAG, "Streaming TTS session error: ${e.message}", e)
                if (sessionId == sessionIdGenerator.get()) {
                    mainHandler.post {
                        // CRITICAL: Never invoke onError once human audio has already played,
                        // otherwise fallback TTS replays the entire buffer in robotic voice!
                        if (startedNotified) {
                            onDone?.invoke()
                        } else {
                            onError?.invoke(e.localizedMessage ?: "Streaming TTS failed")
                        }
                    }
                }
            } finally {
                releaseTrackQuietly(track)
                if (activeAudioTrack === track) {
                    activeAudioTrack = null
                }
                if (streamQueueChannel === channel) {
                    streamQueueChannel = null
                }
            }
        }
    }

    fun enqueueStreamingChunk(sentence: String) {
        if (sentence.isBlank()) return
        streamQueueChannel?.trySend(sentence)
    }

    fun finishStreamingSession() {
        streamQueueChannel?.close()
    }

    override fun speak(
        text: String,
        profile: NeuralVoiceProfile,
        speed: Float,
        onStart: (() -> Unit)?,
        onDone: (() -> Unit)?,
        onError: ((String) -> Unit)?
    ) {
        speakWithLatencyOption(
            text = text,
            profile = profile,
            speed = speed,
            lowLatency = false,
            onStart = onStart,
            onDone = onDone,
            onError = onError
        )
    }

    fun speakWithLatencyOption(
        text: String,
        profile: NeuralVoiceProfile,
        speed: Float,
        lowLatency: Boolean,
        onStart: (() -> Unit)? = null,
        onDone: (() -> Unit)? = null,
        onError: ((String) -> Unit)? = null
    ) {
        val trimmed = text.trim()
        if (trimmed.isBlank()) {
            onDone?.invoke()
            return
        }

        stop()
        val sessionId = sessionIdGenerator.incrementAndGet()
        val voiceName = profile.geminiVoiceName.ifBlank { "Vindemiatrix" }
        val shapedText = shapeNaturalTextForSpeech(trimmed)
        if (shapedText.isBlank()) {
            onDone?.invoke()
            return
        }

        activeJob = scope.launch {
            try {
                _isSynthesizing.value = true

                val cacheDir = File(context.cacheDir, "priya_gemini_tts_cache").apply { mkdirs() }
                val cacheKey = generateCacheKey(shapedText, profile.id, voiceName, activeEmotion.id)
                val cachedWav = File(cacheDir, "$cacheKey.wav")

                if (cachedWav.exists() && cachedWav.length() > 128L) {
                    _isSynthesizing.value = false
                    withContext(Dispatchers.Main) {
                        if (sessionId == sessionIdGenerator.get()) {
                            playWavFile(cachedWav, speed, onStart, onDone, onError)
                        }
                    }
                    return@launch
                }

                val (pcmBuffer, resolvedRate) = streamAndPlayPcmWithCascade(
                    shapedText = shapedText,
                    profile = profile,
                    voiceName = voiceName,
                    lowLatency = lowLatency,
                    sessionId = sessionId,
                    onStart = onStart
                )

                _isSynthesizing.value = false
                if (sessionId != sessionIdGenerator.get()) {
                    return@launch
                }

                if (pcmBuffer.isEmpty()) {
                    withContext(Dispatchers.Main) {
                        onError?.invoke("Empty audio stream from Gemini TTS")
                    }
                    return@launch
                }

                writeWavFile(cachedWav, pcmBuffer, resolvedRate)

                _isPlaying.value = false
                audioFocusManager.abandonFocus()
                withContext(Dispatchers.Main) {
                    if (sessionId == sessionIdGenerator.get()) {
                        onDone?.invoke()
                    }
                }
            } catch (e: CancellationException) {
                _isSynthesizing.value = false
                _isPlaying.value = false
                throw e
            } catch (e: Exception) {
                _isSynthesizing.value = false
                _isPlaying.value = false
                audioFocusManager.abandonFocus()
                Log.w(TAG, "Gemini neural TTS failed: ${e.message}", e)
                withContext(Dispatchers.Main) {
                    if (sessionId == sessionIdGenerator.get()) {
                        onError?.invoke(e.localizedMessage ?: "Gemini TTS synthesis failed")
                    }
                }
            }
        }
    }

    private suspend fun streamSentenceWithCascade(
        shapedText: String,
        profile: NeuralVoiceProfile,
        voiceName: String,
        sessionId: Int,
        ensureTrack: (Int) -> AudioTrack,
        onFirstAudioChunk: () -> Unit
    ): Pair<ByteArray, Int> {
        val candidates = orderedModelsForAttempt(preferLowLatency = true)
        var lastError: Throwable? = null

        for ((idx, modelName) in candidates.withIndex()) {
            currentCoroutineContext().ensureActive()
            val timeoutMs = if (idx == 0) PRIMARY_TIMEOUT_MS else SECONDARY_TIMEOUT_MS
            val model = createTtsModel(modelName, voiceName)
            val speechPrompt = content { text(buildPromptForModel(modelName, shapedText, profile)) }
            var producedAnyAudio = false
            val lastActivityMs = java.util.concurrent.atomic.AtomicLong(System.currentTimeMillis())
            val isWritingAudio = java.util.concurrent.atomic.AtomicBoolean(false)
            val timedOut = java.util.concurrent.atomic.AtomicBoolean(false)
            var attemptJob: Job? = null
            val watchdogJob = scope.launch {
                while (true) {
                    kotlinx.coroutines.delay(500L)
                    if (sessionId != sessionIdGenerator.get()) break
                    if (!isWritingAudio.get() && System.currentTimeMillis() - lastActivityMs.get() > timeoutMs) {
                        timedOut.set(true)
                        attemptJob?.cancel()
                        break
                    }
                }
            }
            try {
                val result = coroutineScope {
                    val deferred = async {
                        executePcmIntoTrack(
                            model = model,
                            prompt = speechPrompt,
                            sessionId = sessionId,
                            ensureTrack = ensureTrack,
                            onChunkActivity = { writing ->
                                lastActivityMs.set(System.currentTimeMillis())
                                isWritingAudio.set(writing)
                            },
                            onFirstAudioChunk = {
                                producedAnyAudio = true
                                onFirstAudioChunk()
                            }
                        )
                    }
                    attemptJob = deferred
                    deferred.await()
                }
                if (result.first.isNotEmpty()) {
                    verifiedWorkingModel = modelName
                    return result
                }
            } catch (e: CancellationException) {
                if (timedOut.get() && sessionId == sessionIdGenerator.get()) {
                    currentCoroutineContext().ensureActive()
                    lastError = java.util.concurrent.TimeoutException("Gemini TTS stream inactivity timeout")
                    Log.w(TAG, "Streaming TTS model $modelName timed out after ${timeoutMs}ms; trying next")
                    if (producedAnyAudio) return Pair(ByteArray(0), DEFAULT_SAMPLE_RATE_HZ)
                } else {
                    throw e
                }
            } catch (e: Exception) {
                if (isFatalAuthOrCancel(e)) throw e
                if (producedAnyAudio) return Pair(ByteArray(0), DEFAULT_SAMPLE_RATE_HZ)
                lastError = e
                Log.w(TAG, "Streaming TTS model $modelName failed (${e.message}); trying next")
            } finally {
                watchdogJob.cancel()
            }
        }
        throw lastError ?: IllegalStateException("All Gemini TTS models unavailable")
    }

    private suspend fun executePcmIntoTrack(
        model: GenerativeModel,
        prompt: com.google.firebase.ai.type.Content,
        sessionId: Int,
        ensureTrack: (Int) -> AudioTrack,
        onChunkActivity: (Boolean) -> Unit = {},
        onFirstAudioChunk: () -> Unit
    ): Pair<ByteArray, Int> {
        val pcmAccumulator = ByteArrayOutputStream()
        var chunkNotified = false
        var detectedSampleRate = DEFAULT_SAMPLE_RATE_HZ
        var leftoverByte: Byte? = null

        model.generateContentStream(prompt).collect { chunk ->
            if (sessionId != sessionIdGenerator.get()) {
                throw CancellationException("TTS session superseded")
            }
            onChunkActivity(false)
            val parts = chunk.candidates.firstOrNull()?.content?.parts.orEmpty()
            for (part in parts) {
                if (part is InlineDataPart) {
                    val audioBytes = part.inlineData
                    if (audioBytes.isEmpty()) continue

                    val chunkRate = extractSampleRate(part.mimeType, audioBytes) ?: detectedSampleRate
                    detectedSampleRate = chunkRate

                    val track = ensureTrack(detectedSampleRate)
                    if (!chunkNotified) {
                        chunkNotified = true
                        onFirstAudioChunk()
                    }
                    val rawPcm = stripWavHeaderIfPresent(audioBytes)
                    val (alignedPcm, nextLeftover) = alignEvenPcmBytes(rawPcm, leftoverByte)
                    leftoverByte = nextLeftover
                    if (alignedPcm.isNotEmpty()) {
                        pcmAccumulator.write(alignedPcm)
                        onChunkActivity(true)
                        try {
                            writePcmInChunks(track, alignedPcm, sessionId)
                        } finally {
                            onChunkActivity(false)
                        }
                    }
                }
            }
        }
        return Pair(pcmAccumulator.toByteArray(), detectedSampleRate)
    }

    private fun alignEvenPcmBytes(raw: ByteArray, prevLeftover: Byte?): Pair<ByteArray, Byte?> {
        if (raw.isEmpty()) return Pair(ByteArray(0), prevLeftover)
        val combined = if (prevLeftover != null) {
            ByteArray(raw.size + 1).also {
                it[0] = prevLeftover
                System.arraycopy(raw, 0, it, 1, raw.size)
            }
        } else {
            raw
        }
        return if ((combined.size and 1) != 0) {
            Pair(combined.copyOfRange(0, combined.size - 1), combined[combined.size - 1])
        } else {
            Pair(combined, null)
        }
    }

    private fun writePcmInChunks(track: AudioTrack, pcm: ByteArray, sessionId: Int) {
        var offset = 0
        val step = 2048
        while (offset < pcm.size) {
            if (sessionId != sessionIdGenerator.get()) {
                throw CancellationException("TTS playback cancelled for barge-in")
            }
            val count = minOf(step, pcm.size - offset)
            track.write(pcm, offset, count)
            offset += count
        }
    }

    private suspend fun streamAndPlayPcmWithCascade(
        shapedText: String,
        profile: NeuralVoiceProfile,
        voiceName: String,
        lowLatency: Boolean,
        sessionId: Int,
        onStart: (() -> Unit)?
    ): Pair<ByteArray, Int> {
        val candidates = orderedModelsForAttempt(preferLowLatency = lowLatency)
        var lastError: Throwable? = null

        for ((idx, modelName) in candidates.withIndex()) {
            currentCoroutineContext().ensureActive()
            val timeoutMs = if (idx == 0) PRIMARY_TIMEOUT_MS else SECONDARY_TIMEOUT_MS
            val model = createTtsModel(modelName, voiceName)
            val speechPrompt = content { text(buildPromptForModel(modelName, shapedText, profile)) }
            var producedAnyAudio = false
            val lastActivityMs = java.util.concurrent.atomic.AtomicLong(System.currentTimeMillis())
            val isWritingAudio = java.util.concurrent.atomic.AtomicBoolean(false)
            val timedOut = java.util.concurrent.atomic.AtomicBoolean(false)
            var attemptJob: Job? = null
            val watchdogJob = scope.launch {
                while (true) {
                    kotlinx.coroutines.delay(500L)
                    if (sessionId != sessionIdGenerator.get()) break
                    if (!isWritingAudio.get() && System.currentTimeMillis() - lastActivityMs.get() > timeoutMs) {
                        timedOut.set(true)
                        attemptJob?.cancel()
                        break
                    }
                }
            }
            try {
                val res = coroutineScope {
                    val deferred = async {
                        executePcmStream(
                            model = model,
                            prompt = speechPrompt,
                            sessionId = sessionId,
                            onChunkActivity = { writing ->
                                lastActivityMs.set(System.currentTimeMillis())
                                isWritingAudio.set(writing)
                            },
                            onStart = {
                                producedAnyAudio = true
                                onStart?.invoke()
                            }
                        )
                    }
                    attemptJob = deferred
                    deferred.await()
                }
                if (res.first.isNotEmpty()) {
                    verifiedWorkingModel = modelName
                    return res
                }
            } catch (e: CancellationException) {
                if (timedOut.get() && sessionId == sessionIdGenerator.get()) {
                    currentCoroutineContext().ensureActive()
                    lastError = java.util.concurrent.TimeoutException("Gemini TTS stream inactivity timeout")
                    Log.w(TAG, "$modelName TTS timed out; trying next model")
                    if (producedAnyAudio) return Pair(ByteArray(0), DEFAULT_SAMPLE_RATE_HZ)
                } else {
                    throw e
                }
            } catch (e: Exception) {
                if (isFatalAuthOrCancel(e)) throw e
                if (producedAnyAudio) return Pair(ByteArray(0), DEFAULT_SAMPLE_RATE_HZ)
                lastError = e
                Log.w(TAG, "$modelName TTS failed (${e.message}); trying next model")
            } finally {
                watchdogJob.cancel()
            }
        }
        throw lastError ?: IllegalStateException("All Gemini TTS models unavailable")
    }

    private suspend fun executePcmStream(
        model: GenerativeModel,
        prompt: com.google.firebase.ai.type.Content,
        sessionId: Int,
        onChunkActivity: (Boolean) -> Unit = {},
        onStart: (() -> Unit)?
    ): Pair<ByteArray, Int> {
        val pcmAccumulator = ByteArrayOutputStream()
        var track: AudioTrack? = null
        var currentRate = DEFAULT_SAMPLE_RATE_HZ
        var startedNotified = false
        var leftoverByte: Byte? = null

        try {
            model.generateContentStream(prompt).collect { chunk ->
                if (sessionId != sessionIdGenerator.get()) {
                    throw CancellationException("TTS session superseded")
                }
                onChunkActivity(false)

                val parts = chunk.candidates.firstOrNull()?.content?.parts.orEmpty()
                for (part in parts) {
                    if (part is InlineDataPart) {
                        val audioBytes = part.inlineData
                        if (audioBytes.isEmpty()) continue

                        val detectedRate = extractSampleRate(part.mimeType, audioBytes) ?: currentRate
                        if (track == null || currentRate != detectedRate) {
                            releaseTrackQuietly(track)
                            audioFocusManager.requestFocus()
                            currentRate = detectedRate
                            track = createStreamingAudioTrack(currentRate)
                            track?.play()
                        }
                        if (!startedNotified) {
                            startedNotified = true
                            _isSynthesizing.value = false
                            _isPlaying.value = true
                            mainHandler.post { onStart?.invoke() }
                        }

                        val rawPcm = stripWavHeaderIfPresent(audioBytes)
                        val (alignedPcm, nextLeftover) = alignEvenPcmBytes(rawPcm, leftoverByte)
                        leftoverByte = nextLeftover
                        if (alignedPcm.isNotEmpty()) {
                            pcmAccumulator.write(alignedPcm)
                            track?.let {
                                onChunkActivity(true)
                                try {
                                    writePcmInChunks(it, alignedPcm, sessionId)
                                } finally {
                                    onChunkActivity(false)
                                }
                            }
                        }
                    }
                }
            }

            try {
                track?.stop()
            } catch (_: Exception) {}
        } finally {
            releaseTrackQuietly(track)
            if (activeAudioTrack === track) {
                activeAudioTrack = null
            }
        }

        return Pair(pcmAccumulator.toByteArray(), currentRate)
    }

    private fun releaseTrackQuietly(track: AudioTrack?) {
        if (track == null) return
        try {
            if (track.playState == AudioTrack.PLAYSTATE_PLAYING) {
                track.pause()
                track.flush()
            }
        } catch (_: Exception) {}
        try {
            track.release()
        } catch (_: Exception) {}
    }

    private fun createStreamingAudioTrack(sampleRateHz: Int = DEFAULT_SAMPLE_RATE_HZ): AudioTrack {
        val safeRate = sampleRateHz.coerceIn(8_000, 48_000)
        val minBuf = AudioTrack.getMinBufferSize(
            safeRate,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(4096)

        val track = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .build()
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(safeRate)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build()
            )
            .setBufferSizeInBytes(minBuf * 2)
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()

        activeAudioTrack = track
        return track
    }

    internal fun extractSampleRate(mimeType: String?, bytes: ByteArray): Int? {
        if (!mimeType.isNullOrBlank()) {
            val match = RATE_MIME_REGEX.find(mimeType)
            val parsed = match?.groupValues?.getOrNull(1)?.toIntOrNull()
            if (parsed != null && parsed in 8_000..48_000) {
                return parsed
            }
        }
        return extractWavSampleRate(bytes)
    }

    internal fun extractWavSampleRate(bytes: ByteArray): Int? {
        if (bytes.size >= 28 &&
            bytes[0] == 'R'.code.toByte() &&
            bytes[1] == 'I'.code.toByte() &&
            bytes[2] == 'F'.code.toByte() &&
            bytes[3] == 'F'.code.toByte()
        ) {
            val sr = ByteBuffer.wrap(bytes, 24, 4).order(ByteOrder.LITTLE_ENDIAN).int
            if (sr in 8_000..48_000) return sr
        }
        return null
    }

    internal fun stripWavHeaderIfPresent(bytes: ByteArray): ByteArray {
        if (bytes.size > 44 &&
            bytes[0] == 'R'.code.toByte() &&
            bytes[1] == 'I'.code.toByte() &&
            bytes[2] == 'F'.code.toByte() &&
            bytes[3] == 'F'.code.toByte()
        ) {
            // Find actual "data" chunk in case WAV has extra fmt/LIST/fact metadata chunks
            var pos = 12
            while (pos + 8 <= bytes.size) {
                val id0 = bytes[pos]
                val id1 = bytes[pos + 1]
                val id2 = bytes[pos + 2]
                val id3 = bytes[pos + 3]
                val chunkSize = ByteBuffer.wrap(bytes, pos + 4, 4).order(ByteOrder.LITTLE_ENDIAN).int
                if (id0 == 'd'.code.toByte() &&
                    id1 == 'a'.code.toByte() &&
                    id2 == 't'.code.toByte() &&
                    id3 == 'a'.code.toByte()
                ) {
                    val dataStart = pos + 8
                    if (dataStart <= bytes.size) {
                        return bytes.copyOfRange(dataStart, bytes.size)
                    }
                    break
                }
                if (chunkSize < 0) break
                pos += 8 + chunkSize + (chunkSize and 1)
            }
            return bytes.copyOfRange(44, bytes.size)
        }
        return bytes
    }

    private fun playWavFile(
        file: File,
        speed: Float,
        onStart: (() -> Unit)?,
        onDone: (() -> Unit)?,
        onError: ((String) -> Unit)?
    ) {
        try {
            stopPlayersOnly()
            audioFocusManager.requestFocus()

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
                        if (speed in 0.75f..1.35f && kotlin.math.abs(speed - 1.0f) > 0.03f) {
                            mp.playbackParams = mp.playbackParams.setSpeed(speed)
                        }
                    } catch (_: Exception) {}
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
                    mp.release()
                    mediaPlayer = null
                    onError?.invoke("Cached WAV playback error ($what, $extra)")
                    true
                }
                prepareAsync()
            }
        } catch (e: Exception) {
            _isPlaying.value = false
            audioFocusManager.abandonFocus()
            onError?.invoke(e.localizedMessage ?: "Failed to play cached speech")
        }
    }

    private fun writeWavFile(outFile: File, pcmData: ByteArray, sampleRateHz: Int = DEFAULT_SAMPLE_RATE_HZ) {
        val safeRate = sampleRateHz.coerceIn(8_000, 48_000)
        try {
            val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
                put("RIFF".toByteArray())
                putInt(36 + pcmData.size)
                put("WAVE".toByteArray())
                put("fmt ".toByteArray())
                putInt(16)
                putShort(1)
                putShort(1)
                putInt(safeRate)
                putInt(safeRate * 2)
                putShort(2)
                putShort(16)
                put("data".toByteArray())
                putInt(pcmData.size)
            }.array()

            FileOutputStream(outFile).use { fos ->
                fos.write(header)
                fos.write(pcmData)
                fos.flush()
            }
        } catch (e: Exception) {
            Log.w(TAG, "Could not write TTS cache file: ${e.message}")
        }
    }

    private fun generateCacheKey(
        text: String,
        profileId: String,
        voiceName: String,
        emotionId: String
    ): String {
        val raw = "v5|${text.trim()}|$profileId|$voiceName|$emotionId"
        return try {
            val digest = MessageDigest.getInstance("MD5").digest(raw.toByteArray(Charsets.UTF_8))
            digest.joinToString("") { "%02x".format(it) }
        } catch (_: Exception) {
            "gtts_${raw.hashCode()}"
        }
    }

    override fun stop() {
        sessionIdGenerator.incrementAndGet()
        streamQueueChannel?.cancel()
        streamQueueChannel = null
        activeJob?.cancel()
        activeJob = null
        _isSynthesizing.value = false
        stopPlayersOnly()
        audioFocusManager.abandonFocus()
    }

    private fun stopPlayersOnly() {
        try {
            mediaPlayer?.let {
                if (it.isPlaying) it.stop()
                it.release()
            }
        } catch (_: Exception) {}
        mediaPlayer = null

        releaseTrackQuietly(activeAudioTrack)
        activeAudioTrack = null
        _isPlaying.value = false
    }

    override fun release() {
        stop()
    }
}
