package com.example.voice

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.nio.ByteBuffer
import java.nio.ByteOrder

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class NeuralVoiceTest {

    @Test
    fun `test all curated female neural voice presets are defined and valid`() {
        val profiles = NeuralVoicePresets.ALL_PROFILES
        assertEquals(6, profiles.size)

        for (profile in profiles) {
            assertTrue("Profile ID should not be blank", profile.id.isNotBlank())
            assertTrue("Voice name should not be blank", profile.name.isNotBlank())
            assertTrue("Voice ID should not be blank", profile.voiceId.isNotBlank())
            assertTrue("Gemini voice name should not be blank", profile.geminiVoiceName.isNotBlank())
            assertTrue("Gemini style prompt should not be blank", profile.geminiStylePrompt.isNotBlank())
            assertTrue("Avatar emoji should not be blank", profile.avatarEmoji.isNotBlank())
            assertTrue("Hindi sample text should not be blank", profile.sampleTextHindi.isNotBlank())
            assertTrue("Nepali sample text should not be blank", profile.sampleTextNepali.isNotBlank())
            assertTrue("English sample text should not be blank", profile.sampleTextEnglish.isNotBlank())
            assertTrue("Stability must be between 0 and 1", profile.defaultStability in 0f..1f)
            assertTrue("Similarity must be between 0 and 1", profile.defaultSimilarity in 0f..1f)
        }
    }

    @Test
    fun `test findById returns correct voice profile and falls back to Rachel`() {
        val bella = NeuralVoicePresets.findById("priya_bella_sweet")
        assertEquals(NeuralVoicePresets.BELLA_SWEET.voiceId, bella.voiceId)
        assertEquals("Vindemiatrix", bella.geminiVoiceName)

        val freya = NeuralVoicePresets.findById("jsCqWAovK2LkecY7zXl4")
        assertEquals("Priya Vibrant (Aoede)", freya.name)

        val unknown = NeuralVoicePresets.findById("non_existent_id")
        assertEquals(NeuralVoicePresets.RACHEL_CLASSIC.id, unknown.id)
    }

    @Test
    fun `test VoiceManager cleanTextForSpeech strips tags action markers and emojis and uses soft pitch default`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val voiceManager = VoiceManager(context)
        try {
            assertEquals(1.04f, voiceManager.speechPitch.value, 0.001f)
            assertEquals(0.95f, voiceManager.speechRate.value, 0.001f)

            val raw = "Hello Boss! <short pause> <sigh> [ACTION:OPEN:YouTube] *Check this out* #important 😀 NPR 500"
            val cleaned = voiceManager.cleanTextForSpeech(raw)

            assertTrue(cleaned.contains("Hello Boss!"))
            assertTrue(cleaned.contains("Check this out"))
            assertTrue(cleaned.contains("important"))
            assertTrue(cleaned.contains("500 rupees"))
            assertFalse(cleaned.contains("<short pause>"))
            assertFalse(cleaned.contains("<sigh>"))
            assertFalse(cleaned.contains("[ACTION"))
            assertFalse(cleaned.contains("*"))
            assertFalse(cleaned.contains("😀"))
        } finally {
            voiceManager.destroy()
        }
    }

    @Test
    fun `test GeminiNeuralTtsEngine builds directed mild-cold human girl speech prompt and parses PCM metadata`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val focusManager = PriyaAudioFocusManager(context) {}
        val engine = GeminiNeuralTtsEngine(context, focusManager)
        try {
            assertEquals("gemini-3.1-flash-tts-preview", GeminiNeuralTtsEngine.PRIMARY_TTS_MODEL)

            val shaped = engine.shapeNaturalTextForSpeech("Karan... <short pause> timi thik xau ni? <sigh>")
            assertFalse(shaped.contains("<short pause>"))
            assertFalse(shaped.contains("<sigh>"))
            assertTrue(shaped.contains("Karan, ... timi thik xau ni?"))

            val directedPrompt = engine.buildDirectedSpeechPrompt(
                cleanedText = shaped,
                profile = NeuralVoicePresets.BELLA_SWEET,
                emotion = com.example.agent.PriyaEmotionState.CARING_WORRIED,
                persona = com.example.agent.PriyaPersonaMode.GF_MODE
            )
            assertTrue(directedPrompt.contains("# AUDIO PROFILE: Priya"))
            assertTrue(directedPrompt.contains("### DIRECTOR'S NOTES"))
            assertTrue(directedPrompt.contains("mild cold"))
            assertTrue(directedPrompt.contains("#### TRANSCRIPT"))
            assertTrue(directedPrompt.contains("[softly] $shaped"))

            assertEquals(24_000, engine.extractSampleRate("audio/L16;codec=pcm;rate=24000", byteArrayOf(1, 2)))
            assertEquals(16_000, engine.extractSampleRate("audio/pcm;rate=16000", byteArrayOf(1, 2)))

            // Construct a RIFF WAV with a LIST metadata chunk before the data chunk
            val pcmSample = byteArrayOf(0x11, 0x22, 0x33, 0x44)
            val wavWithMetadata = ByteBuffer.allocate(56 + pcmSample.size).order(ByteOrder.LITTLE_ENDIAN).apply {
                put("RIFF".toByteArray())
                putInt(48 + pcmSample.size)
                put("WAVE".toByteArray())
                put("fmt ".toByteArray())
                putInt(16)
                putShort(1)
                putShort(1)
                putInt(22_050)
                putInt(44_100)
                putShort(2)
                putShort(16)
                put("LIST".toByteArray())
                putInt(4)
                putInt(0)
                put("data".toByteArray())
                putInt(pcmSample.size)
                put(pcmSample)
            }.array()

            assertEquals(22_050, engine.extractSampleRate("audio/wav", wavWithMetadata))
            assertArrayEquals(pcmSample, engine.stripWavHeaderIfPresent(wavWithMetadata))
        } finally {
            engine.release()
        }
    }

    @Test
    fun `test voice settings stability bounds`() {
        val stability = 1.25f.coerceIn(0f, 1f)
        assertEquals(1.0f, stability, 0.001f)

        val negativeStability = (-0.1f).coerceIn(0f, 1f)
        assertEquals(0.0f, negativeStability, 0.001f)
    }

    @Test
    fun `test GeminiNeuralTtsEngine uses directed notes only for 3_1 model and clean text for 3_8 models`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val focusManager = PriyaAudioFocusManager(context) {}
        val engine = GeminiNeuralTtsEngine(context, focusManager)
        try {
            val shaped = engine.shapeNaturalTextForSpeech("मेरो मुटु [softly] <sigh> के छ खबर?")
            assertFalse(shaped.contains("[softly]"))
            assertFalse(shaped.contains("<sigh>"))

            val p31 = engine.buildPromptForModel(
                modelName = GeminiNeuralTtsEngine.PRIMARY_TTS_MODEL,
                shapedText = shaped,
                profile = NeuralVoicePresets.BELLA_SWEET
            )
            assertTrue(p31.contains("# AUDIO PROFILE: Priya"))
            assertTrue(p31.contains("#### TRANSCRIPT"))

            val p38 = engine.buildPromptForModel(
                modelName = GeminiNeuralTtsEngine.SECONDARY_TTS_MODEL,
                shapedText = shaped,
                profile = NeuralVoicePresets.BELLA_SWEET
            )
            assertEquals(shaped, p38)
            assertFalse(p38.contains("# AUDIO PROFILE"))
            assertFalse(p38.contains("DIRECTOR'S NOTES"))
        } finally {
            engine.release()
        }
    }

    @Test
    fun `test FallbackDeviceTtsEngine accurately transliterates Devanagari halants and matras`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val focusManager = PriyaAudioFocusManager(context) {}
        val fallback = FallbackDeviceTtsEngine(context, focusManager)
        try {
            assertEquals("priyaa", fallback.devanagariToPhoneticRoman("प्रिया"))
            assertEquals("namaste", fallback.devanagariToPhoneticRoman("नमस्ते"))
        } finally {
            fallback.release()
        }
    }

    @Test
    fun `test VoiceManager rotates speech language automatically on language unsupported error`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val app = org.robolectric.Shadows.shadowOf(context as android.app.Application)
        app.grantPermissions(android.Manifest.permission.RECORD_AUDIO)

        val voiceManager = VoiceManager(context)
        try {
            voiceManager.startListening {}
            assertEquals("ne-NP", voiceManager.selectedLanguage.value)

            voiceManager.handleRecognitionError(12)
            assertEquals("hi-IN", voiceManager.selectedLanguage.value)

            voiceManager.handleRecognitionError(13)
            assertEquals("en-IN", voiceManager.selectedLanguage.value)

            voiceManager.stopListening()
        } finally {
            voiceManager.destroy()
        }
    }
}


