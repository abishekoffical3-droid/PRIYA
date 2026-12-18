package com.example.developer

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.ai.AIProviderManager
import com.example.authorization.MobileAuthorizationManager
import com.example.authorization.MobilePermissionDomain
import com.example.config.DeveloperIdentityConfig
import com.example.data.security.SecureStorageManager
import com.example.security.PersonalVoiceRecognitionManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.math.PI
import kotlin.math.sin

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class DeveloperAndAuthorizationTest {

    private lateinit var context: Context
    private lateinit var secureStorage: SecureStorageManager
    private lateinit var mobileAuthManager: MobileAuthorizationManager
    private lateinit var voiceRecognitionManager: PersonalVoiceRecognitionManager
    private lateinit var vipManager: DeveloperVipManager
    private lateinit var codingAssistant: DeveloperCodingAssistant

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        secureStorage = SecureStorageManager(context)
        secureStorage.clearAll()
        mobileAuthManager = MobileAuthorizationManager(context, secureStorage)
        voiceRecognitionManager = PersonalVoiceRecognitionManager(context, secureStorage)
        vipManager = DeveloperVipManager(context, secureStorage, voiceRecognitionManager)
        val aiManager = AIProviderManager(secureStorage, context)
        codingAssistant = DeveloperCodingAssistant(aiManager, secureStorage, vipManager)
    }

    private fun synthesizeVoiceWave(fundamentalHz: Double, secondHarmonicWeight: Double, durationSec: Double = 1.0): ShortArray {
        val sampleRate = 16_000
        val count = (sampleRate * durationSec).toInt()
        return ShortArray(count) { i ->
            val t = i.toDouble() / sampleRate
            val s = 0.6 * sin(2.0 * PI * fundamentalHz * t) +
                secondHarmonicWeight * sin(2.0 * PI * (fundamentalHz * 2.0) * t) +
                0.2 * sin(2.0 * PI * (fundamentalHz * 3.1) * t)
            (s * 12_000).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
        }
    }

    @Test
    fun `mobile authorization covers all 7 domains and persists master flag`() {
        val initial = mobileAuthManager.refreshState()
        assertEquals(7, initial.totalCount)
        assertEquals(MobilePermissionDomain.entries.size, initial.entries.size)
        assertFalse(initial.masterAuthorized)

        mobileAuthManager.setMasterAuthorized(true)
        assertTrue(mobileAuthManager.state.value.masterAuthorized)
    }

    @Test
    fun `personal voice recognition enforces consent and rejects non-matching speaker`() {
        val primarySample = synthesizeVoiceWave(fundamentalHz = 130.0, secondHarmonicWeight = 0.45)
        val sameSpeakerSample = synthesizeVoiceWave(fundamentalHz = 131.0, secondHarmonicWeight = 0.44)
        val differentSpeakerSample = synthesizeVoiceWave(fundamentalHz = 265.0, secondHarmonicWeight = 0.05)

        // Blocked before consent
        val blocked = voiceRecognitionManager.enrollFromSamples("KARAN", primarySample)
        assertFalse(blocked.first)
        assertFalse(voiceRecognitionManager.hasEnrolledProfile())

        // Grant consent & enroll
        voiceRecognitionManager.grantConsent()
        val enrolled = voiceRecognitionManager.enrollFromSamples("KARAN", primarySample)
        assertTrue(enrolled.first)
        assertTrue(voiceRecognitionManager.hasEnrolledProfile())

        // Verify matching voice succeeds, but NEVER unlocks sensitive actions alone
        val matchRes = voiceRecognitionManager.verifyVoiceSample(sameSpeakerSample)
        assertTrue("Expected matching voice to pass, score=${matchRes.confidence}", matchRes.matched)
        assertFalse(matchRes.canUnlockSensitiveActionsAlone)

        // Verify different pitch/spectral speaker is rejected
        val mismatchRes = voiceRecognitionManager.verifyVoiceSample(differentSpeakerSample)
        assertFalse("Expected different speaker voice to fail", mismatchRes.matched)
        assertFalse(mismatchRes.canUnlockSensitiveActionsAlone)

        // Delete & re-enroll clean state
        voiceRecognitionManager.deleteVoiceProfile()
        assertFalse(voiceRecognitionManager.hasEnrolledProfile())
        assertFalse(voiceRecognitionManager.hasConsent())
    }

    @Test
    fun `praise the lord phrase alone never unlocks Developer VIP without verified auth`() {
        // Unauthenticated or ordinary user saying "Praise the Lord" must NOT unlock VIP
        val ordinaryRes = vipManager.handlePraiseTheLordTrigger("ordinary.user@gmail.com")
        assertFalse(ordinaryRes.unlocked)
        assertFalse(ordinaryRes.showWelcomeBanner)
        assertFalse(vipManager.state.value.isVipModeActive)

        // Official developer account verified + no voice profile -> unlocks cleanly with Nepali welcome banner
        val creatorRes = vipManager.handlePraiseTheLordTrigger(DeveloperIdentityConfig.OFFICIAL_PROFILE.email)
        assertTrue(creatorRes.unlocked)
        assertTrue(creatorRes.showWelcomeBanner)
        assertEquals(DeveloperVipManager.PRAISE_THE_LORD_WELCOME, creatorRes.spokenResponse)
        assertTrue(vipManager.state.value.isVipModeActive)
    }

    @Test
    fun `developer PIN verifies hash and locks cleanly`() {
        val badSet = vipManager.setDeveloperPasscode("12")
        assertFalse(badSet.first)

        val goodSet = vipManager.setDeveloperPasscode("2468")
        assertTrue(goodSet.first)
        vipManager.lockDeveloperVipSession()
        assertFalse(vipManager.state.value.isVipModeActive)

        val wrongPin = vipManager.verifyDeveloperPasscode("0000")
        assertFalse(wrongPin.first)
        assertFalse(vipManager.state.value.isVipModeActive)

        val rightPin = vipManager.verifyDeveloperPasscode("2468")
        assertTrue(rightPin.first)
        assertTrue(vipManager.state.value.isVipModeActive)
    }

    @Test
    fun `coding assistant creates backups, computes line diffs, parses github slugs, and detects log hints`() {
        val oldCode = "fun greet() {\n    println(\"Hi\")\n}"
        val newCode = "fun greet(name: String) {\n    println(\"Hello \$name\")\n}"

        val snap = codingAssistant.saveBackupSnapshot("Before refactor", CodingLanguage.KOTLIN, oldCode)
        assertNotNull(snap)
        assertEquals(1, codingAssistant.backups.value.size)

        val diff = codingAssistant.compareVersions(oldCode, newCode)
        assertTrue(diff.addedLines >= 2)
        assertTrue(diff.removedLines >= 2)
        assertTrue(diff.unchangedLines >= 1)

        assertEquals("karan/priya-ai", codingAssistant.extractGithubSlug("https://github.com/karan/priya-ai.git"))
        val hints = codingAssistant.buildStaticErrorHints("e: Unresolved reference: NavController\nSecurityException: Permission denial")
        assertTrue(hints.contains("Unresolved Reference"))
        assertTrue(hints.contains("SecurityException"))
    }
}
