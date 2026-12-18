package com.example.config

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.agent.ActionExecutor
import com.example.agent.PriyaAgentBrain
import com.example.ai.AIProviderManager
import com.example.data.security.SecureStorageManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class DeveloperIdentityConfigTest {

    private lateinit var context: Context
    private lateinit var secureStorage: SecureStorageManager
    private lateinit var aiProviderManager: AIProviderManager
    private lateinit var agentBrain: PriyaAgentBrain

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        secureStorage = SecureStorageManager(context)
        secureStorage.clearAll()
        DeveloperIdentityConfig.ensurePersisted(context)
        aiProviderManager = AIProviderManager(secureStorage, context)
        agentBrain = PriyaAgentBrain(
            context = context,
            actionExecutor = ActionExecutor(context),
            aiProviderManager = aiProviderManager
        )
    }

    @Test
    fun `test official developer profile persists independently of user storage clears`() {
        secureStorage.saveString("auth_user_email", "rebatibhusal3@gmail.com")
        secureStorage.clearAll()

        val profile = DeveloperIdentityConfig.getProfile(context)
        assertEquals("KARAN", profile.name)
        assertEquals("CEO & Founder", profile.position)
        assertEquals("AB DEV STUDIO", profile.company)
        assertEquals("abishekoffical3@gmail.com", profile.email)
        assertEquals("@aviyanbhusal15", profile.tiktok)
        assertEquals("+9779700197191", profile.whatsapp)
    }

    @Test
    fun `test ordinary users are never confused with official developer KARAN`() {
        assertFalse(DeveloperIdentityConfig.isVerifiedDeveloperEmail("rebatibhusal3@gmail.com"))
        assertFalse(DeveloperIdentityConfig.isVerifiedDeveloperEmail("random.user@gmail.com"))
        assertFalse(DeveloperIdentityConfig.isVerifiedDeveloperEmail(""))
        assertTrue(DeveloperIdentityConfig.isVerifiedDeveloperEmail("abishekoffical3@gmail.com"))
        assertTrue(DeveloperIdentityConfig.isVerifiedDeveloperEmail("  AbishekOffical3@GMAIL.com "))

        secureStorage.saveString("auth_user_email", "rebatibhusal3@gmail.com")
        secureStorage.saveString("auth_calling_name", "Rebati")

        val prompt = aiProviderManager.buildSystemPrompt(
            memories = emptyList(),
            currentUserPrompt = "Who created you?"
        )
        assertTrue(prompt.contains("KARAN"))
        assertTrue(prompt.contains("CEO & Founder"))
        assertTrue(prompt.contains("AB DEV STUDIO"))
        assertTrue(prompt.contains("ORDINARY USER, NOT your creator/developer"))
        assertTrue(prompt.contains("STRICT CONTACT PRIVACY FOR THIS TURN"))

        val reply = aiProviderManager.generateLocalOfflineResponse("Am I your developer?", emptyList())
        assertTrue(reply.contains("KARAN"))
        assertTrue(reply.contains("AB DEV STUDIO"))
        assertFalse(reply.contains("abishekoffical3@gmail.com"))
        assertFalse(reply.contains("@aviyanbhusal15"))
        assertFalse(reply.contains("+9779700197191"))
    }

    @Test
    fun `test creator questions protect private contact info unless explicitly requested`() {
        secureStorage.saveString("auth_user_email", "rebatibhusal3@gmail.com")
        secureStorage.saveString("auth_calling_name", "Rebati")

        val generalAnswer = aiProviderManager.generateLocalOfflineResponse("Who created you?", emptyList())
        assertTrue(generalAnswer.contains("KARAN"))
        assertTrue(generalAnswer.contains("CEO & Founder"))
        assertTrue(generalAnswer.contains("AB DEV STUDIO"))
        assertFalse(generalAnswer.contains("abishekoffical3@gmail.com"))
        assertFalse(generalAnswer.contains("@aviyanbhusal15"))
        assertFalse(generalAnswer.contains("+9779700197191"))

        val nepaliAnswer = aiProviderManager.generateLocalOfflineResponse("timilai kasle banako ho?", emptyList())
        assertTrue(nepaliAnswer.contains("KARAN"))
        assertTrue(nepaliAnswer.contains("AB DEV STUDIO"))
        assertFalse(nepaliAnswer.contains("abishekoffical3@gmail.com"))
        assertFalse(nepaliAnswer.contains("@aviyanbhusal15"))
        assertFalse(nepaliAnswer.contains("+9779700197191"))
    }

    @Test
    fun `test selective contact sharing reveals only the requested channel`() {
        val emailAnswer = aiProviderManager.generateLocalOfflineResponse("What is Karan's email address?", emptyList())
        assertTrue(emailAnswer.contains("abishekoffical3@gmail.com"))
        assertFalse(emailAnswer.contains("@aviyanbhusal15"))
        assertFalse(emailAnswer.contains("+9779700197191"))

        val tiktokAnswer = aiProviderManager.generateLocalOfflineResponse("Give me developer TikTok ID", emptyList())
        assertTrue(tiktokAnswer.contains("@aviyanbhusal15"))
        assertFalse(tiktokAnswer.contains("abishekoffical3@gmail.com"))
        assertFalse(tiktokAnswer.contains("+9779700197191"))

        val whatsappAnswer = aiProviderManager.generateLocalOfflineResponse("karan ko whatsapp number k ho?", emptyList())
        assertTrue(whatsappAnswer.contains("+9779700197191"))
        assertFalse(whatsappAnswer.contains("abishekoffical3@gmail.com"))
        assertFalse(whatsappAnswer.contains("@aviyanbhusal15"))

        val allContactsAnswer = aiProviderManager.generateLocalOfflineResponse("How can I contact your developer?", emptyList())
        assertTrue(allContactsAnswer.contains("abishekoffical3@gmail.com"))
        assertTrue(allContactsAnswer.contains("@aviyanbhusal15"))
        assertTrue(allContactsAnswer.contains("+9779700197191"))
    }

    @Test
    fun `test developer contact inquiries bypass messaging tools while open commands still work`() {
        assertFalse(agentBrain.isLikelyToolCommand("What is KARAN's WhatsApp number?"))
        assertFalse(agentBrain.isLikelyToolCommand("developer ko email k ho?"))
        assertFalse(agentBrain.isLikelyToolCommand("Does your founder have TikTok?"))

        assertFalse(DeveloperIdentityConfig.isDeveloperInquiry("open tiktok"))
        assertFalse(DeveloperIdentityConfig.isDeveloperInquiry("open developer options"))
        assertTrue(agentBrain.isLikelyToolCommand("open tiktok"))
        assertTrue(agentBrain.isLikelyToolCommand("open developer options"))
    }
}
