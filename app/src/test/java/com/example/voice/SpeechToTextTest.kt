package com.example.voice

import android.Manifest
import android.app.Application
import android.content.Context
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.test.core.app.ApplicationProvider
import com.example.data.security.SecureStorageManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SpeechToTextTest {

    private lateinit var context: Context
    private lateinit var secureStorage: SecureStorageManager
    private lateinit var voiceManager: VoiceManager

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        secureStorage = SecureStorageManager(context)
        voiceManager = VoiceManager(context, secureStorage)
    }

    @Test
    fun `test speech recognition intent includes multi-language and low-latency silence thresholds`() {
        val intent = voiceManager.createSpeechRecognizerIntent()

        assertNotNull(intent)
        assertEquals(RecognizerIntent.ACTION_RECOGNIZE_SPEECH, intent.action)
        assertEquals(RecognizerIntent.LANGUAGE_MODEL_FREE_FORM, intent.getStringExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL))

        val lang = intent.getStringExtra(RecognizerIntent.EXTRA_LANGUAGE)
        assertEquals("ne-NP", lang)

        val additionalLangs = intent.getStringArrayExtra("android.speech.extra.EXTRA_ADDITIONAL_LANGUAGES")
        assertNotNull(additionalLangs)
        assertTrue(additionalLangs!!.contains("ne-NP"))
        assertTrue(additionalLangs.contains("hi-IN"))
        assertTrue(additionalLangs.contains("en-US"))

        assertEquals(750L, intent.getLongExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, -1L))
        assertEquals(500L, intent.getLongExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, -1L))
        assertEquals(220L, intent.getLongExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, -1L))
    }

    @Test
    fun `test speech language switching updates intent language`() {
        voiceManager.setSpeechLanguage("hi-IN")
        val hindiIntent = voiceManager.createSpeechRecognizerIntent()
        assertEquals("hi-IN", hindiIntent.getStringExtra(RecognizerIntent.EXTRA_LANGUAGE))

        voiceManager.setSpeechLanguage("en-US")
        val englishIntent = voiceManager.createSpeechRecognizerIntent()
        assertEquals("en-US", englishIntent.getStringExtra(RecognizerIntent.EXTRA_LANGUAGE))
    }

    @Test
    fun `test live transcription and clearTranscription state flow`() {
        assertEquals("", voiceManager.liveTranscription.value)

        val query = "आजको मौसम कस्तो छ?"
        voiceManager.setLiveTranscription(query)
        assertEquals(query, voiceManager.liveTranscription.value)

        voiceManager.clearTranscription()
        assertEquals("", voiceManager.liveTranscription.value)
    }

    @Test
    fun `test continuous voice mode toggling`() {
        assertTrue(voiceManager.isContinuousMode.value)

        voiceManager.setContinuousMode(false)
        assertFalse(voiceManager.isContinuousMode.value)

        voiceManager.setContinuousMode(true)
        assertTrue(voiceManager.isContinuousMode.value)
    }

    @Test
    fun `test persistent mic session survives repeated timeouts and stops only on manual stop or permission loss`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        Shadows.shadowOf(app).grantPermissions(Manifest.permission.RECORD_AUDIO)

        voiceManager.startListening { }
        assertTrue(voiceManager.isMicSessionActive.value)
        assertEquals(VoiceState.LISTENING, voiceManager.voiceState.value)

        // Simulate 15 consecutive silence/no-match/busy errors — mic session MUST stay persistently active
        repeat(15) { idx ->
            val err = when (idx % 3) {
                0 -> SpeechRecognizer.ERROR_NO_MATCH
                1 -> SpeechRecognizer.ERROR_SPEECH_TIMEOUT
                else -> SpeechRecognizer.ERROR_RECOGNIZER_BUSY
            }
            voiceManager.handleRecognitionError(err)
            assertTrue("Mic session dropped prematurely at error #$idx", voiceManager.isMicSessionActive.value)
        }

        // Manual STOP cleanly disables persistent mic session
        voiceManager.stopListening()
        assertFalse(voiceManager.isMicSessionActive.value)
        assertFalse(voiceManager.isListening.value)
        assertEquals(VoiceState.OFF, voiceManager.voiceState.value)

        // Re-start and verify permission error shuts down session safely
        voiceManager.startListening { }
        assertTrue(voiceManager.isMicSessionActive.value)
        voiceManager.handleRecognitionError(SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS)
        assertFalse(voiceManager.isMicSessionActive.value)
        assertEquals(VoiceState.OFF, voiceManager.voiceState.value)
    }
}

