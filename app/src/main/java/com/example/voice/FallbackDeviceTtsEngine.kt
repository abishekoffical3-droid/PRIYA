package com.example.voice

import android.content.Context
import android.media.AudioAttributes
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

/**
 * Humanized on-device TextToSpeech fallback engine.
 * Selects the highest-quality natural Google/OEM female neural Voice object per script
 * WITHOUT calling `tts.language = ...` afterwards (which resets custom Voice selection on Android),
 * uses natural ~1.02f pitch without vocoder distortion, and outputs on USAGE_MEDIA.
 */
class FallbackDeviceTtsEngine(
    private val context: Context,
    private val audioFocusManager: PriyaAudioFocusManager
) : NeuralVoiceEngine, TextToSpeech.OnInitListener {

    private val tag = "DeviceTtsFallback"
    private val mainHandler = Handler(Looper.getMainLooper())

    override val engineName: String = "Device Voice (Humanized Fallback)"

    private var tts: TextToSpeech? = null
    @Volatile
    private var isInitialized = false
    @Volatile
    private var isInitializing = false
    private var isDevanagariSupported = false

    private var bestSouthAsianFemaleVoice: Voice? = null
    private var bestEnglishFemaleVoice: Voice? = null
    private var preferredPitch: Float = 1.05f
    private var triedGoogleEngine = false

    private val _isSynthesizing = MutableStateFlow(false)
    override val isSynthesizing: StateFlow<Boolean> = _isSynthesizing.asStateFlow()

    private val _isPlaying = MutableStateFlow(false)
    override val isPlaying: StateFlow<Boolean> = _isPlaying.asStateFlow()

    override val isAvailable: Boolean
        get() = isInitialized && tts != null

    private var activeDoneCallback: (() -> Unit)? = null
    private var pendingSpeechBlock: (() -> Unit)? = null

    init {
        initTts()
    }

    fun setPitch(pitch: Float) {
        preferredPitch = pitch.coerceIn(0.94f, 1.15f)
    }

    private fun isPackageInstalled(pkg: String): Boolean {
        return try {
            context.packageManager.getPackageInfo(pkg, 0)
            true
        } catch (_: Exception) {
            false
        }
    }

    private fun initTts(forceDefaultEngine: Boolean = false) {
        if (isInitializing && !forceDefaultEngine) return
        isInitializing = true
        try {
            val useGoogle = !forceDefaultEngine && !triedGoogleEngine && isPackageInstalled("com.google.android.tts")
            tts = if (useGoogle) {
                triedGoogleEngine = true
                TextToSpeech(context, this, "com.google.android.tts")
            } else {
                TextToSpeech(context, this)
            }
        } catch (e: Exception) {
            isInitializing = false
            if (!forceDefaultEngine) {
                try {
                    isInitializing = true
                    tts = TextToSpeech(context, this)
                    return
                } catch (_: Exception) {
                    isInitializing = false
                }
            }
            Log.e(tag, "Failed to initialize device TextToSpeech", e)
        }
    }

    override fun onInit(status: Int) {
        isInitializing = false
        if (status == TextToSpeech.SUCCESS) {
            isInitialized = true
            try {
                tts?.setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
            } catch (_: Exception) {}

            checkDevanagariSupport()
            applyBestHumanFemaleVoice()

            tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) {
                    _isPlaying.value = true
                }

                override fun onDone(utteranceId: String?) {
                    _isPlaying.value = false
                    audioFocusManager.abandonFocus()
                    mainHandler.post {
                        val cb = activeDoneCallback
                        activeDoneCallback = null
                        cb?.invoke()
                    }
                }

                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) {
                    _isPlaying.value = false
                    audioFocusManager.abandonFocus()
                    mainHandler.post {
                        val cb = activeDoneCallback
                        activeDoneCallback = null
                        cb?.invoke()
                    }
                }

                override fun onError(utteranceId: String?, errorCode: Int) {
                    _isPlaying.value = false
                    audioFocusManager.abandonFocus()
                    mainHandler.post {
                        val cb = activeDoneCallback
                        activeDoneCallback = null
                        cb?.invoke()
                    }
                }
            })

            pendingSpeechBlock?.let {
                pendingSpeechBlock = null
                it.invoke()
            }
        } else {
            Log.e(tag, "TextToSpeech init failed with status: $status")
            if (triedGoogleEngine) {
                triedGoogleEngine = false
                initTts(forceDefaultEngine = true)
            }
        }
    }

    private fun checkDevanagariSupport() {
        try {
            val neRes = tts?.isLanguageAvailable(Locale.forLanguageTag("ne-NP")) ?: TextToSpeech.LANG_NOT_SUPPORTED
            val hiRes = tts?.isLanguageAvailable(Locale.forLanguageTag("hi-IN")) ?: TextToSpeech.LANG_NOT_SUPPORTED
            isDevanagariSupported = (neRes >= TextToSpeech.LANG_AVAILABLE || hiRes >= TextToSpeech.LANG_AVAILABLE)
        } catch (e: Exception) {
            isDevanagariSupported = false
        }
    }

    private fun scoreFemaleVoice(voice: Voice, preferredLangTags: List<String>): Int {
        val name = voice.name.lowercase(Locale.ROOT)
        val localeTag = voice.locale?.toLanguageTag()?.lowercase(Locale.ROOT).orEmpty()
        val features = voice.features?.map { it.lowercase(Locale.ROOT) }.orEmpty()

        // Hard reject explicit male identifiers
        val isExplicitMale = features.any { it.contains("gender=male") } ||
            name.contains("-male") || name.contains("_male") ||
            name.contains("-hid-") || name.contains("-hif-") ||
            name.contains("-iom-") || name.contains("-hom-") ||
            name.contains("-enc-") || name.contains("-end-") ||
            name.contains("-tpd-") || name.contains("-gbd-")
        if (isExplicitMale) return -100

        var score = 0
        // Locale priority
        preferredLangTags.forEachIndexed { idx, tag ->
            if (localeTag.startsWith(tag.lowercase(Locale.ROOT))) {
                score += (50 - idx * 10)
            }
        }
        if (score == 0) return -50

        val curatedFemaleCodes = listOf(
            "hi-in-x-hia", "hi-in-x-hic", "hi-in-x-hie",
            "ne-np-x-", "en-in-x-ena", "en-in-x-ene", "en-in-x-cfl",
            "en-us-x-sfg", "en-us-x-tpf", "en-us-x-iol", "en-us-x-iob",
            "en-gb-x-gba", "en-gb-x-gbc", "veena", "lekha", "heera",
            "kalpana", "swara", "neerja", "sapna", "samantha", "karen"
        )
        if (curatedFemaleCodes.any { name.contains(it) }) {
            score += 45
        }
        if (features.any { it.contains("gender=female") || it.contains("female") } ||
            name.contains("female") || name.contains("girl") || name.contains("woman")
        ) {
            score += 35
        }
        if (voice.quality >= Voice.QUALITY_VERY_HIGH) {
            score += 20
        } else if (voice.quality >= Voice.QUALITY_HIGH) {
            score += 12
        }
        if (!voice.isNetworkConnectionRequired) {
            score += 5 // Prefer zero-latency local neural voices when equal quality
        } else {
            score += 10 // Google WaveNet network voices sound remarkably human
        }
        return score
    }

    /**
     * Selects natural high-quality female voices for both South Asian (Devanagari/Nepali/Hindi)
     * and Latin/Romanized English without downward robotic pitch distortion.
     */
    fun applyBestHumanFemaleVoice() {
        try {
            val allVoices = tts?.voices ?: return
            if (allVoices.isEmpty()) return

            bestSouthAsianFemaleVoice = allVoices
                .map { it to scoreFemaleVoice(it, listOf("ne-NP", "hi-IN", "en-IN")) }
                .filter { it.second > 0 }
                .maxByOrNull { it.second }
                ?.first

            bestEnglishFemaleVoice = allVoices
                .map { it to scoreFemaleVoice(it, listOf("en-IN", "en-US", "en-GB", "hi-IN")) }
                .filter { it.second > 0 }
                .maxByOrNull { it.second }
                ?.first

            val initial = bestSouthAsianFemaleVoice ?: bestEnglishFemaleVoice
            if (initial != null) {
                tts?.voice = initial
                Log.d(tag, "Selected high-quality female TTS voice: ${initial.name}")
            }

            tts?.setPitch(preferredPitch)
            tts?.setSpeechRate(0.92f)
        } catch (e: Exception) {
            Log.w(tag, "Error selecting female voice: ${e.message}")
        }
    }

    override fun speak(
        text: String,
        profile: NeuralVoiceProfile,
        speed: Float,
        onStart: (() -> Unit)?,
        onDone: (() -> Unit)?,
        onError: ((String) -> Unit)?
    ) {
        if (!isInitialized || tts == null) {
            pendingSpeechBlock = { speak(text, profile, speed, onStart, onDone, onError) }
            initTts()
            return
        }

        stop()
        activeDoneCallback = onDone

        audioFocusManager.requestFocus()

        val sanitizedInput = sanitizeForDeviceSpeech(text)
        if (sanitizedInput.isBlank()) {
            _isPlaying.value = false
            activeDoneCallback = null
            audioFocusManager.abandonFocus()
            onDone?.invoke()
            return
        }

        val utteranceId = "device_tts_${System.currentTimeMillis()}"
        val hasDevanagari = containsDevanagari(sanitizedInput)

        // IMPORTANT: Always assign `tts.voice` rather than `tts.language = ...`, because `setLanguage`
        // resets `tts.voice` back to the OEM default voice on Android!
        val textToSpeak = if (hasDevanagari) {
            if (isDevanagariSupported) {
                val chosenVoice = bestSouthAsianFemaleVoice
                if (chosenVoice != null) {
                    try {
                        tts?.voice = chosenVoice
                    } catch (_: Exception) {}
                } else {
                    try {
                        val hiRes = tts?.isLanguageAvailable(Locale.forLanguageTag("hi-IN")) ?: TextToSpeech.LANG_NOT_SUPPORTED
                        tts?.language = if (hiRes >= TextToSpeech.LANG_AVAILABLE) {
                            Locale.forLanguageTag("hi-IN")
                        } else {
                            Locale.forLanguageTag("ne-NP")
                        }
                    } catch (_: Exception) {}
                }
                sanitizedInput
            } else {
                bestEnglishFemaleVoice?.let { runCatching { tts?.voice = it } }
                devanagariToPhoneticRoman(sanitizedInput)
            }
        } else {
            val chosenVoice = bestEnglishFemaleVoice ?: bestSouthAsianFemaleVoice
            if (chosenVoice != null) {
                try {
                    tts?.voice = chosenVoice
                } catch (_: Exception) {}
            } else {
                try {
                    tts?.language = Locale.forLanguageTag("en-IN")
                } catch (_: Exception) {}
            }
            sanitizedInput
        }

        try {
            tts?.setSpeechRate((speed * 0.92f).coerceIn(0.75f, 1.25f))
            tts?.setPitch(preferredPitch)
        } catch (_: Exception) {}

        _isPlaying.value = true
        onStart?.invoke()

        val result = try {
            tts?.speak(textToSpeak, TextToSpeech.QUEUE_FLUSH, null, utteranceId)
        } catch (e: Exception) {
            Log.e(tag, "TTS speak exception: ${e.message}", e)
            TextToSpeech.ERROR
        }

        if (result != TextToSpeech.SUCCESS) {
            _isPlaying.value = false
            audioFocusManager.abandonFocus()
            activeDoneCallback = null
            onError?.invoke("Device TTS failed to produce speech")
            onDone?.invoke()
        }
    }

    private fun containsDevanagari(text: String): Boolean {
        for (ch in text) {
            if (ch in '\u0900'..'\u097F') return true
        }
        return false
    }

    private fun sanitizeForDeviceSpeech(raw: String): String {
        return raw
            .replace(Regex("[\\uD83C-\\uDBFF\\uDC00-\\uDFFF]+"), " ")
            .replace(Regex("[\\u2600-\\u27BF]"), " ")
            .replace(Regex("[*#_~`<>|]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    internal fun devanagariToPhoneticRoman(input: String): String {
        if (!containsDevanagari(input)) return input
        val independentVowels = mapOf(
            'अ' to "a", 'आ' to "aa", 'इ' to "i", 'ई' to "ee",
            'उ' to "u", 'ऊ' to "oo", 'ऋ' to "ri",
            'ए' to "e", 'ऐ' to "ai", 'ओ' to "o", 'औ' to "au"
        )
        val consonants = mapOf(
            'क' to "k", 'ख' to "kh", 'ग' to "g", 'घ' to "gh", 'ङ' to "ng",
            'च' to "ch", 'छ' to "chh", 'ज' to "j", 'झ' to "jh", 'ञ' to "ny",
            'ट' to "t", 'ठ' to "th", 'ड' to "d", 'ढ' to "dh", 'ण' to "n",
            'त' to "t", 'थ' to "th", 'द' to "d", 'ध' to "dh", 'न' to "n",
            'प' to "p", 'फ' to "ph", 'ब' to "b", 'भ' to "bh", 'म' to "m",
            'य' to "y", 'र' to "r", 'ल' to "l", 'व' to "w",
            'श' to "sh", 'ष' to "sh", 'स' to "s", 'ह' to "h",
            '\u095C' to "r", '\u095D' to "rh"
        )
        val matras = mapOf(
            'ा' to "aa", 'ि' to "i", 'ी' to "ee",
            'ु' to "u", 'ू' to "oo", 'ृ' to "ri",
            'े' to "e", 'ै' to "ai", 'ो' to "o", 'ौ' to "au"
        )
        val digits = mapOf(
            '०' to '0', '१' to '1', '२' to '2', '३' to '3', '४' to '4',
            '५' to '5', '६' to '6', '७' to '7', '८' to '8', '९' to '9'
        )

        val sb = StringBuilder()
        var i = 0
        val len = input.length

        while (i < len) {
            val ch = input[i]
            val next = if (i + 1 < len) input[i + 1] else null

            when {
                ch == 'क' && next == '्' && i + 2 < len && input[i + 2] == 'ष' -> {
                    sb.append("ksh")
                    val afterConj = if (i + 3 < len) input[i + 3] else null
                    if (afterConj != '्' && afterConj !in matras.keys) {
                        sb.append("a")
                    }
                    i += 3
                    continue
                }
                ch == 'त' && next == '्' && i + 2 < len && input[i + 2] == 'र' -> {
                    sb.append("tr")
                    val afterConj = if (i + 3 < len) input[i + 3] else null
                    if (afterConj != '्' && afterConj !in matras.keys) {
                        sb.append("a")
                    }
                    i += 3
                    continue
                }
                ch == 'ज' && next == '्' && i + 2 < len && input[i + 2] == 'ञ' -> {
                    sb.append("gy")
                    val afterConj = if (i + 3 < len) input[i + 3] else null
                    if (afterConj != '्' && afterConj !in matras.keys) {
                        sb.append("a")
                    }
                    i += 3
                    continue
                }
                ch in independentVowels -> sb.append(independentVowels[ch])
                ch in consonants -> {
                    sb.append(consonants[ch])
                    val effectiveNext = if (next == '़') {
                        i++ // consume nukta modifier cleanly
                        if (i + 1 < len) input[i + 1] else null
                    } else {
                        next
                    }
                    when {
                        effectiveNext == '्' -> {
                            i += 2
                            continue
                        }
                        effectiveNext != null && effectiveNext in matras -> {
                            // Matra on next iteration supplies the vowel sound
                        }
                        else -> sb.append("a")
                    }
                }
                ch in matras -> sb.append(matras[ch])
                ch == 'ं' || ch == 'ँ' -> sb.append("n")
                ch == 'ः' -> sb.append("ha")
                ch == '्' || ch == '़' -> { /* handled */ }
                ch == '।' -> sb.append(". ")
                ch in digits -> sb.append(digits[ch])
                else -> sb.append(ch)
            }
            i++
        }
        return sb.toString().replace(Regex("\\s+"), " ").trim()
    }

    override fun stop() {
        try {
            tts?.stop()
        } catch (_: Exception) {}
        _isPlaying.value = false
        activeDoneCallback = null
        audioFocusManager.abandonFocus()
    }

    override fun release() {
        stop()
        try {
            tts?.shutdown()
            tts = null
            isInitialized = false
        } catch (_: Exception) {}
    }
}
