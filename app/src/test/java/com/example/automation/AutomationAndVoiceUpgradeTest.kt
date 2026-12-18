package com.example.automation

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.agent.ActionExecutor
import com.example.agent.ActionRiskLevel
import com.example.agent.AgentToolRegistry
import com.example.agent.PriyaAgentBrain
import com.example.agent.PriyaCompanionPersonaEngine
import com.example.agent.PriyaEmotionState
import com.example.agent.ToolName
import com.example.ai.AIProviderManager
import com.example.browser.BrowserAutomationEngine
import com.example.data.security.SecureStorageManager
import com.example.voice.VoiceManager
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AutomationAndVoiceUpgradeTest {

    private class FakePythonBridge : PriyaPythonHostBridge {
        val openedApps = mutableListOf<String>()
        val spokenLines = mutableListOf<String>()
        val repliesSent = mutableListOf<Triple<String, String, String>>()

        override suspend fun openApp(name: String): String {
            openedApps.add(name)
            return "Opened $name"
        }

        override suspend fun tap(target: String): Boolean = true
        override suspend fun typeText(text: String, submit: Boolean): Boolean = true
        override suspend fun scroll(direction: String): Boolean = true
        override suspend fun back(): Boolean = true
        override suspend fun home(): Boolean = true
        override suspend fun recents(): Boolean = true
        override suspend fun readScreen(): String = "WhatsApp chat with Ram"
        override suspend fun readNotifications(): String = "Ram (WhatsApp): K chha khabar?"
        override suspend fun searchWeb(query: String): String = "Summary for $query"
        override suspend fun fetchUrl(url: String): String = "Fetched $url"
        override suspend fun openUrl(url: String): Boolean = true
        override suspend fun replyMessage(message: String, app: String, sender: String): String {
            repliesSent.add(Triple(app, sender, message))
            return "Replied to $sender on $app: $message"
        }

        override suspend fun sendMessage(platform: String, recipient: String, message: String): String {
            repliesSent.add(Triple(platform, recipient, message))
            return "Sent to $recipient on $platform"
        }

        override fun getBatteryPercent(): Int = 84
        override suspend fun setTorch(on: Boolean): Boolean = true
        override fun onSpeak(text: String) {
            spokenLines.add(text)
        }
    }

    @Test
    fun `test PythonAutomationEngine executes functions loops fstrings and phone APIs cleanly`() = runBlocking {
        val bridge = FakePythonBridge()
        val engine = PythonAutomationEngine(bridge = bridge, allowConsequentialActions = false)

        val script = """
            def greet_score(a, b):
                return a + b

            total = greet_score(10, 15)
            apps = ["YouTube", "Maps"]
            for app in apps:
                open_app(app)
            bat = battery()
            if bat > 50:
                status = "healthy"
            else:
                status = "low"
            print(f"Total={total}, Battery={bat}%, Status={status}")
            speak(f"Boss, battery is {bat} percent")
        """.trimIndent()

        val result = engine.execute(script)
        assertTrue("Expected success, got error: ${result.error}", result.success)
        assertFalse(result.requiresConfirmation)
        assertEquals(listOf("YouTube", "Maps"), bridge.openedApps)
        assertEquals(listOf("Boss, battery is 84 percent"), bridge.spokenLines)
        assertTrue(result.outputLines.any { it.contains("Total=25, Battery=84%, Status=healthy") })
    }

    @Test
    fun `test PythonAutomationEngine gates consequential messaging behind explicit confirmation`() = runBlocking {
        val bridge = FakePythonBridge()
        val script = """
            notif = read_notifications()
            reply_message("Thik chha, aaudai chhu", "WhatsApp", "Ram")
        """.trimIndent()

        val blockedEngine = PythonAutomationEngine(bridge = bridge, allowConsequentialActions = false)
        val blockedResult = blockedEngine.execute(script)
        assertFalse(blockedResult.success)
        assertTrue(blockedResult.requiresConfirmation)
        assertTrue(bridge.repliesSent.isEmpty())

        val allowedEngine = PythonAutomationEngine(bridge = bridge, allowConsequentialActions = true)
        val allowedResult = allowedEngine.execute(script)
        assertTrue("Expected allowed run to succeed: ${allowedResult.error}", allowedResult.success)
        assertFalse(allowedResult.requiresConfirmation)
        assertEquals(1, bridge.repliesSent.size)
        assertEquals("Ram", bridge.repliesSent.first().second)
    }

    @Test
    fun `test BrowserAutomationEngine normalizes URLs and extracts clean readable HTML text`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val browser = BrowserAutomationEngine(context)

        assertEquals("https://example.com", browser.normalizeUrl("example.com"))
        assertEquals("https://openai.com", browser.normalizeUrl("https://openai.com"))
        assertTrue(browser.normalizeUrl("kathmandu weather today").startsWith("https://www.google.com/search?q="))

        val html = """
            <html>
              <head>
                <title>Kathmandu News &amp; Weather</title>
                <style>body { color: red; }</style>
                <script>console.log('ignore me');</script>
              </head>
              <body>
                <h1>Breaking Update</h1>
                <p>Sunny skies in Kathmandu &nbsp; today with mild breeze.</p>
              </body>
            </html>
        """.trimIndent()

        assertEquals("Kathmandu News & Weather", browser.extractHtmlTitle(html))
        val text = browser.stripHtmlToReadableText(html)
        assertTrue(text.contains("Breaking Update"))
        assertTrue(text.contains("Sunny skies in Kathmandu"))
        assertFalse(text.contains("console.log"))
        assertFalse(text.contains("color: red"))
    }

    @Test
    fun `test VoiceManager enforces Only Human Neural Voice by default and manages call mute states`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val storage = SecureStorageManager(context)
        val voiceManager = VoiceManager(context, storage)
        try {
            assertTrue(voiceManager.onlyHumanNeuralVoice.value)
            assertFalse(voiceManager.isMicMuted.value)
            assertFalse(voiceManager.isOutputMuted.value)

            voiceManager.setOnlyHumanNeuralVoice(false)
            assertFalse(voiceManager.onlyHumanNeuralVoice.value)

            voiceManager.setOnlyHumanNeuralVoice(true)
            assertTrue(voiceManager.onlyHumanNeuralVoice.value)

            voiceManager.setMicMuted(true)
            assertTrue(voiceManager.isMicMuted.value)
            voiceManager.setMicMuted(false)
            assertFalse(voiceManager.isMicMuted.value)

            voiceManager.setOutputMuted(true)
            assertTrue(voiceManager.isOutputMuted.value)
        } finally {
            voiceManager.destroy()
        }
    }

    @Test
    fun `test PriyaCompanionPersonaEngine defaults to calm loving mode without nakhara pouting`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val executor = ActionExecutor(context)
        val persona = PriyaCompanionPersonaEngine(
            context = context,
            actionManager = executor.actionManager,
            musicManager = executor.actionManager.musicManager
        )

        assertEquals(1, persona.nakharaLevel.value)
        assertFalse(persona.isPouting.value)

        persona.processInput("timi pagal hau", "Boss")
        assertEquals(PriyaEmotionState.CARING_WORRIED, persona.currentEmotion.value)
        assertFalse(persona.isPouting.value)
    }

    @Test
    fun `test new AgentTools and quick planner routing for notifications browser and Python`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val storage = SecureStorageManager(context)
        val ai = AIProviderManager(storage)
        val executor = ActionExecutor(context)
        val brain = PriyaAgentBrain(context, executor, ai)

        val readNotifTool = AgentToolRegistry.getTool(ToolName.READ_NOTIFICATIONS)
        assertNotNull(readNotifTool)
        assertEquals(ActionRiskLevel.LOW_RISK_REVERSIBLE, readNotifTool!!.riskLevel)

        val browserTool = AgentToolRegistry.getTool(ToolName.BROWSER_AUTOMATION)
        assertNotNull(browserTool)
        assertEquals(ActionRiskLevel.LOW_RISK_REVERSIBLE, browserTool!!.riskLevel)

        val pythonTool = AgentToolRegistry.getTool(ToolName.RUN_PYTHON_AUTOMATION)
        assertNotNull(pythonTool)
        assertEquals(ActionRiskLevel.MEDIUM_RISK, pythonTool!!.riskLevel)

        val notifPlan = brain.planTask("unread messages padh")
        assertEquals(1, notifPlan.size)
        assertEquals(ToolName.READ_NOTIFICATIONS, notifPlan.first().tool)

        val pythonPlan = brain.planTask("run python script")
        assertEquals(1, pythonPlan.size)
        assertEquals(ToolName.RUN_PYTHON_AUTOMATION, pythonPlan.first().tool)
    }
}
