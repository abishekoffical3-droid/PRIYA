package com.example.agent

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.ai.AIProviderManager
import com.example.data.security.SecureStorageManager
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AgentBrainAndExecutorTest {

    private lateinit var context: Context
    private lateinit var secureStorage: SecureStorageManager
    private lateinit var aiProviderManager: AIProviderManager
    private lateinit var actionExecutor: ActionExecutor
    private lateinit var agentBrain: PriyaAgentBrain

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        secureStorage = SecureStorageManager(context)
        aiProviderManager = AIProviderManager(secureStorage)
        actionExecutor = ActionExecutor(context = context)
        agentBrain = PriyaAgentBrain(
            context = context,
            actionExecutor = actionExecutor,
            aiProviderManager = aiProviderManager
        )
    }

    @Test
    fun `test agent tool registry contains expected tools and correct risk classifications`() {
        val tools = AgentToolRegistry.getAllTools()
        assertTrue(tools.isNotEmpty())

        val readScreenTool = AgentToolRegistry.getTool(ToolName.READ_SCREEN)
        assertNotNull(readScreenTool)
        assertEquals(ActionRiskLevel.LOW_RISK_REVERSIBLE, readScreenTool!!.riskLevel)

        val composeMessageTool = AgentToolRegistry.getTool(ToolName.COMPOSE_MESSAGE)
        assertNotNull(composeMessageTool)
        assertEquals(ActionRiskLevel.HIGH_RISK_CONSEQUENTIAL, composeMessageTool!!.riskLevel)

        val callTool = AgentToolRegistry.getTool(ToolName.CALL_CONTACT)
        assertNotNull(callTool)
        assertEquals(ActionRiskLevel.HIGH_RISK_CONSEQUENTIAL, callTool!!.riskLevel)

        val pcTool = AgentToolRegistry.getTool(ToolName.WINDOWS_PC_ACTION)
        assertNotNull(pcTool)
        assertEquals(ActionRiskLevel.HIGH_RISK_CONSEQUENTIAL, pcTool!!.riskLevel)
    }

    @Test
    fun `test argument validation detects missing required parameters`() {
        val invocation = ToolInvocation(
            tool = ToolName.COMPOSE_MESSAGE,
            arguments = mapOf("message" to "Hello boss") // missing platform and recipient
        )
        val validation = AgentToolRegistry.validateInvocation(invocation)
        assertTrue(validation.isFailure)
        assertTrue(validation.exceptionOrNull()?.message?.contains("Missing required parameter") == true)
    }

    @Test
    fun `test offline rule planner detects screen reading commands`() = runBlocking {
        val planHindi = agentBrain.planTask("read screen")
        assertNotNull(planHindi)
        assertEquals(ToolName.READ_SCREEN, planHindi!!.first().tool)

        val planNepali = agentBrain.planTask("स्क्रीन पढ")
        assertNotNull(planNepali)
        assertEquals(ToolName.READ_SCREEN, planNepali!!.first().tool)

        val planEnglish = agentBrain.planTask("what is on my screen")
        assertNotNull(planEnglish)
        assertEquals(ToolName.READ_SCREEN, planEnglish!!.first().tool)
    }

    @Test
    fun `test offline rule planner detects app launch commands`() = runBlocking {
        val planYoutube = agentBrain.planTask("open youtube")
        assertNotNull(planYoutube)
        assertEquals(ToolName.LAUNCH_APP, planYoutube!!.first().tool)
        assertEquals("youtube", planYoutube.first().arguments["appName"])

        val planWhatsApp = agentBrain.planTask("open whatsapp")
        assertNotNull(planWhatsApp)
        assertEquals(ToolName.LAUNCH_APP, planWhatsApp!!.first().tool)
        assertEquals("whatsapp", planWhatsApp.first().arguments["appName"])

        val planNepaliSuffix = agentBrain.planTask("youtube kholna")
        assertEquals(ToolName.LAUNCH_APP, planNepaliSuffix.first().tool)
        assertEquals("youtube", planNepaliSuffix.first().arguments["appName"])

        val planDevanagari = agentBrain.planTask("युट्युब खोल")
        assertEquals(ToolName.LAUNCH_APP, planDevanagari.first().tool)
        assertEquals("युट्युब", planDevanagari.first().arguments["appName"])

        val planOpenGar = agentBrain.planTask("whatsapp open gar")
        assertEquals(ToolName.LAUNCH_APP, planOpenGar.first().tool)
        assertEquals("whatsapp", planOpenGar.first().arguments["appName"])
    }

    @Test
    fun `test high risk action is intercepted and requires confirmation`() = runBlocking {
        val highRiskInvocation = ToolInvocation(
            tool = ToolName.COMPOSE_MESSAGE,
            arguments = mapOf(
                "recipient" to "9800000000",
                "message" to "नमस्ते बॉस",
                "platform" to "whatsapp"
            ),
            userConfirmed = false
        )

        // Without userConfirmed=true, ActionExecutor MUST return ConfirmationRequired
        val result = actionExecutor.execute(highRiskInvocation)
        assertTrue(result is ActionResult.ConfirmationRequired)

        val confirmationResult = result as ActionResult.ConfirmationRequired
        assertTrue(confirmationResult.promptNepali.contains("Boss"))
        assertEquals(highRiskInvocation.tool, confirmationResult.tool)

        // Timeline should record the confirmation request
        val timeline = actionExecutor.actionTimeline.first()
        assertTrue(timeline.any { it.status == TimelineStatus.AWAITING_CONFIRMATION })
    }

    @Test
    fun `test emergency stop cancels active steps and marks timeline stopped`() = runBlocking {
        actionExecutor.cancelActiveExecution()
        val timeline = actionExecutor.actionTimeline.first()
        assertTrue(timeline.any { it.status == TimelineStatus.CANCELLED })
    }

    @Test
    fun `test cleanAppQuery preserves app names without substring corruption`() {
        val actionManager = actionExecutor.actionManager
        assertEquals("instagram", actionManager.cleanAppQuery("instagram khol"))
        assertEquals("snapchat", actionManager.cleanAppQuery("snapchat kholdeu"))
        assertEquals("tiktok", actionManager.cleanAppQuery("tiktok chalau"))
        assertEquals("youtube", actionManager.cleanAppQuery("open youtube please"))
        assertEquals("youtube music", actionManager.cleanAppQuery("open the youtube music app"))
        assertEquals("whatsapp", actionManager.cleanAppQuery("khol whatsapp"))
        assertEquals("camera", actionManager.cleanAppQuery("camera khol deu"))
    }

    @Test
    fun `test openAppOrService prefers exact installed apps over web fallback and resolves multi-word aliases`() {
        val shadowPm = org.robolectric.Shadows.shadowOf(context.packageManager)

        fun registerLauncherApp(pkg: String, label: String) {
            val intent = android.content.Intent(android.content.Intent.ACTION_MAIN).apply {
                addCategory(android.content.Intent.CATEGORY_LAUNCHER)
                setPackage(pkg)
            }
            val resolveInfo = android.content.pm.ResolveInfo().apply {
                activityInfo = android.content.pm.ActivityInfo().apply {
                    packageName = pkg
                    name = "$pkg.MainActivity"
                    nonLocalizedLabel = label
                }
                nonLocalizedLabel = label
            }
            shadowPm.addResolveInfoForIntent(
                android.content.Intent(android.content.Intent.ACTION_MAIN).addCategory(android.content.Intent.CATEGORY_LAUNCHER),
                resolveInfo
            )
            val pkgInfo = android.content.pm.PackageInfo().apply {
                packageName = pkg
                applicationInfo = android.content.pm.ApplicationInfo().apply {
                    packageName = pkg
                    nonLocalizedLabel = label
                }
            }
            shadowPm.installPackage(pkgInfo)
            shadowPm.addResolveInfoForIntent(intent, resolveInfo)
        }

        registerLauncherApp("com.google.android.apps.youtube.music", "YouTube Music")
        registerLauncherApp("com.google.android.youtube", "YouTube")
        registerLauncherApp("com.whatsapp.w4b", "WhatsApp Business")
        registerLauncherApp("com.custom.myapp", "Mero Khata")

        val actionManager = actionExecutor.actionManager
        val ytMusicResult = actionManager.openAppOrService("youtube music open gara")
        assertTrue("Expected YouTube Music to launch, got: $ytMusicResult", ytMusicResult.first && ytMusicResult.second.contains("YouTube Music"))

        val waBizResult = actionManager.openAppOrService("open whatsapp business")
        assertTrue("Expected WhatsApp Business to launch, got: $waBizResult", waBizResult.first && waBizResult.second.contains("WhatsApp Business"))

        val customAppResult = actionManager.openAppOrService("mero khata kholde")
        assertTrue("Expected Mero Khata to launch, got: $customAppResult", customAppResult.first && customAppResult.second.contains("Mero Khata"))

        val cameraResult = actionManager.openAppOrService("open camera")
        assertTrue("Expected Camera handling message, got: $cameraResult", cameraResult.second.contains("Camera", ignoreCase = true))
    }

    @Test
    fun `test new agent tools risk classifications and validation`() {
        val alarmTool = AgentToolRegistry.getTool(ToolName.ALARM_TIMER)
        assertNotNull(alarmTool)
        assertEquals(ActionRiskLevel.LOW_RISK_REVERSIBLE, alarmTool!!.riskLevel)

        val searchTool = AgentToolRegistry.getTool(ToolName.WEB_SEARCH)
        assertNotNull(searchTool)
        assertEquals(ActionRiskLevel.LOW_RISK_REVERSIBLE, searchTool!!.riskLevel)

        val replyTool = AgentToolRegistry.getTool(ToolName.SEND_NOTIFICATION_REPLY)
        assertNotNull(replyTool)
        assertEquals(ActionRiskLevel.HIGH_RISK_CONSEQUENTIAL, replyTool!!.riskLevel)

        val invalidAlarm = ToolInvocation(
            tool = ToolName.ALARM_TIMER,
            arguments = mapOf("seconds" to "10") // missing action
        )
        assertTrue(AgentToolRegistry.validateInvocation(invalidAlarm).isFailure)
    }

    @Test
    fun `test notification reply requires confirmation and queued follow-up steps resume cleanly`() = runBlocking {
        val replyInvocation = ToolInvocation(
            tool = ToolName.SEND_NOTIFICATION_REPLY,
            arguments = mapOf("message" to "Ma aaudai chhu"),
            userConfirmed = false
        )
        val followUp = ToolInvocation(
            tool = ToolName.WEB_SEARCH,
            arguments = mapOf("query" to "weather kathmandu")
        )
        actionExecutor.setQueuedFollowUpSteps(listOf(followUp))

        val result = actionExecutor.execute(replyInvocation)
        assertTrue(result is ActionResult.ConfirmationRequired)
        assertNotNull(actionExecutor.pendingConfirmation.first())

        val consumed = actionExecutor.consumeQueuedFollowUpSteps()
        assertEquals(1, consumed.size)
        assertEquals(ToolName.WEB_SEARCH, consumed.first().tool)
        assertTrue(actionExecutor.consumeQueuedFollowUpSteps().isEmpty())
    }

    @Test
    fun `test companion persona detects deep caring and loving mutu emotion states`() {
        val persona = PriyaCompanionPersonaEngine(
            context = context,
            actionManager = actionExecutor.actionManager,
            musicManager = actionExecutor.actionManager.musicManager
        )
        persona.processInput("malai sardi lagyo ra thakai lagyo", "Boss")
        assertEquals(PriyaEmotionState.CARING_WORRIED, persona.currentEmotion.value)

        persona.processInput("timi mero mutu hau priya", "Boss")
        assertEquals(PriyaEmotionState.TENDER_DEVOTION, persona.currentEmotion.value)
    }

    @Test
    fun `test instant screen read variants and casual conversation fast-path routing`() {
        assertEquals(ToolName.READ_SCREEN, agentBrain.planTask("screen read gara").first().tool)
        assertEquals(ToolName.READ_SCREEN, agentBrain.planTask("screen ma k xa").first().tool)
        assertEquals(ToolName.READ_SCREEN, agentBrain.planTask("aba k garne").first().tool)
        assertEquals(ToolName.READ_SCREEN, agentBrain.planTask("what should i do next").first().tool)

        assertFalse(agentBrain.isLikelyToolCommand("malai sardi lagyo ra thakai lagyo"))
        assertFalse(agentBrain.isLikelyToolCommand("kasto chha timi mutu"))
        assertTrue(agentBrain.isLikelyToolCommand("screen read gara"))
        assertTrue(agentBrain.isLikelyToolCommand("open youtube"))
        assertTrue(agentBrain.isLikelyToolCommand("set alarm for 7 am"))
    }

    @Test
    fun `test streaming sentence boundary splitter preserves decimals and flushes full clauses`() {
        val sample = "Version 3.5 is fast! Tap Login now."
        val firstSplit = aiProviderManager.findSpeechBoundaryIndex(sample, forceAll = false)
        assertTrue(firstSplit > 0)
        assertEquals("Version 3.5 is fast!", sample.substring(0, firstSplit))
        assertEquals(sample.length, aiProviderManager.findSpeechBoundaryIndex(sample, forceAll = true))
    }

    @Test
    fun `test multi-screen context tracker and deterministic screen intelligence detect errors and explicit uncertainty`() {
        com.example.accessibility.ScreenContextTracker.clear()
        com.example.accessibility.ScreenContextTracker.recordUserGoal("Complete Wi-Fi login")
        com.example.accessibility.ScreenContextTracker.recordAction("TAP_ELEMENT(target=Settings)")

        val previousSnapshot = com.example.accessibility.ScreenSnapshot(
            packageName = "com.android.settings",
            windowCount = 1,
            nodes = emptyList(),
            visibleTexts = listOf("Network & internet", "Wi-Fi"),
            interactiveButtons = emptyList(),
            editableFields = emptyList(),
            summary = "Settings screen",
            appDisplayName = "Settings",
            buttonLabels = listOf("Wi-Fi"),
            confidenceScore = 0.95f
        )
        com.example.accessibility.ScreenContextTracker.recordObservation(previousSnapshot)

        val currentSnapshot = com.example.accessibility.ScreenSnapshot(
            packageName = "com.example.wallet",
            windowCount = 1,
            nodes = emptyList(),
            visibleTexts = listOf("Payment Failed", "Invalid OTP entered"),
            interactiveButtons = emptyList(),
            editableFields = emptyList(),
            summary = "Payment screen",
            appDisplayName = "Wallet",
            buttonLabels = listOf("Retry"),
            detectedErrors = listOf("Invalid OTP entered"),
            editableFieldStates = listOf(
                com.example.accessibility.EditableFieldState("OTP Code", "", isFocused = true, isEmpty = true)
            ),
            unlabeledClickableCount = 3,
            confidenceScore = 0.62f,
            uncertaintyNotes = listOf("3 unlabeled clickable controls may hide visual icons.")
        )
        com.example.accessibility.ScreenContextTracker.recordObservation(currentSnapshot)

        val insight = aiProviderManager.buildDeterministicScreenInsight(currentSnapshot)
        assertEquals("Wallet", insight.appDisplayName)
        assertTrue(insight.errorOrConfusion?.contains("Invalid OTP entered") == true)
        assertTrue(insight.recommendedNextStep.contains("Invalid OTP entered"))
        assertTrue(insight.userIntentAndStep.contains("Settings"))
        assertTrue(insight.uncertaintyNote?.contains("unlabeled") == true)

        val unreadableSnapshot = com.example.accessibility.ScreenSnapshot(
            packageName = "com.secure.bank",
            windowCount = 1,
            nodes = emptyList(),
            visibleTexts = emptyList(),
            interactiveButtons = emptyList(),
            editableFields = emptyList(),
            summary = "Unavailable",
            failureReason = "EMPTY_SCREEN_CONTENT",
            appDisplayName = "Secure Bank",
            confidenceScore = 0.1f,
            uncertaintyNotes = listOf("Screen content may be protected.")
        )
        val uncertainInsight = aiProviderManager.buildDeterministicScreenInsight(unreadableSnapshot)
        assertNotNull(uncertainInsight.uncertaintyNote)
        assertTrue(uncertainInsight.spokenGuidance.contains("andaj garera", ignoreCase = true))
        com.example.accessibility.ScreenContextTracker.clear()
    }

    @Test
    fun `test universal in-app command parser handles Romanized Nepali and chained commands`() {
        val openYt = agentBrain.planTask("priya youtube open gara")
        assertEquals(1, openYt.size)
        assertEquals(ToolName.LAUNCH_APP, openYt.first().tool)
        assertEquals("youtube", openYt.first().arguments["appName"])

        val ytSearchPlay = agentBrain.planTask("priya youtube open gara ani kesariya song search garera yo gana play gara")
        assertEquals(1, ytSearchPlay.size)
        assertEquals(ToolName.IN_APP_SEARCH_AND_ACTION, ytSearchPlay.first().tool)
        assertEquals("youtube", ytSearchPlay.first().arguments["appName"])
        assertEquals("kesariya", ytSearchPlay.first().arguments["query"]?.toString()?.lowercase())
        assertEquals(true, ytSearchPlay.first().arguments["autoSelect"])

        val instaSearch = agentBrain.planTask("instagram kholera abdevstudio search gara")
        assertEquals(1, instaSearch.size)
        assertEquals(ToolName.IN_APP_SEARCH_AND_ACTION, instaSearch.first().tool)
        assertEquals("instagram", instaSearch.first().arguments["appName"])
        assertEquals("abdevstudio", instaSearch.first().arguments["query"]?.toString()?.lowercase())

        val directSongPlay = agentBrain.planTask("kesariya song search garera play gara")
        assertEquals(1, directSongPlay.size)
        assertEquals(ToolName.IN_APP_SEARCH_AND_ACTION, directSongPlay.first().tool)
        assertEquals("youtube", directSongPlay.first().arguments["appName"])
        assertEquals("kesariya", directSongPlay.first().arguments["query"]?.toString()?.lowercase())
    }

    @Test
    fun `test in-app tap scroll swipe and autonomous tool registration`() {
        val tapFirst = agentBrain.planTask("first video ma click gara")
        assertEquals(ToolName.TAP_ELEMENT, tapFirst.first().tool)
        assertEquals("first video", tapFirst.first().arguments["target"])

        val tapSettings = agentBrain.planTask("settings button tap gara")
        assertEquals(ToolName.TAP_ELEMENT, tapSettings.first().tool)
        assertEquals("settings", tapSettings.first().arguments["target"])

        val scrollDown = agentBrain.planTask("tala scroll gara")
        assertEquals(ToolName.SCROLL_SCREEN, scrollDown.first().tool)
        assertEquals("down", scrollDown.first().arguments["direction"])

        val swipeLeft = agentBrain.planTask("swipe left")
        assertEquals(ToolName.SCROLL_SCREEN, swipeLeft.first().tool)
        assertEquals("left", swipeLeft.first().arguments["direction"])

        val inAppTool = AgentToolRegistry.getTool(ToolName.IN_APP_SEARCH_AND_ACTION)
        assertNotNull(inAppTool)
        assertEquals(ActionRiskLevel.MEDIUM_RISK, inAppTool!!.riskLevel)

        val autoTool = AgentToolRegistry.getTool(ToolName.AUTONOMOUS_UI_TASK)
        assertNotNull(autoTool)
        assertEquals(ActionRiskLevel.MEDIUM_RISK, autoTool!!.riskLevel)

        val decision = com.example.ai.LiveUiStepDecision(
            action = "tap",
            targetOrText = "Search",
            reason = "Open search box"
        )
        assertEquals("tap", decision.action)
        assertEquals("Search", decision.targetOrText)
    }

    @Test
    fun `test persona engine never hijacks in-app search or spotify playback away from agent brain`() {
        val persona = PriyaCompanionPersonaEngine(
            context = context,
            actionManager = actionExecutor.actionManager,
            musicManager = actionExecutor.actionManager.musicManager
        )

        // Must return null so PriyaAgentBrain handles in-app targeting cleanly
        assertEquals(null, persona.processInput("Instagram ma abdevstudio search gara", "Boss"))
        assertEquals(null, persona.processInput("YouTube kholera Kesariya bajau", "Boss"))
        assertEquals(null, persona.processInput("Spotify ma Arijit Singh bajau", "Boss"))
        assertEquals(null, persona.processInput("Maps ma Pokhara search gara", "Boss"))

        val spotifyPlan = agentBrain.planTask("Spotify ma Arijit Singh bajau")
        assertEquals(1, spotifyPlan.size)
        assertEquals(ToolName.IN_APP_SEARCH_AND_ACTION, spotifyPlan.first().tool)
        assertEquals("spotify", spotifyPlan.first().arguments["appName"])
        assertEquals("Arijit Singh", spotifyPlan.first().arguments["query"])
    }

    @Test
    fun `test AIProviderManager local companion responds warmly with emotion and developer identity`() {
        val capReply = aiProviderManager.generateLocalOfflineResponse(
            prompt = "timi kk garna sakxau?",
            memories = emptyList()
        )
        assertFalse(capReply.contains("⚠️"))
        assertTrue(capReply.contains("YouTube"))

        val careReply = aiProviderManager.generateLocalOfflineResponse(
            prompt = "malai thakai lagyo sardi pani chha",
            memories = emptyList()
        )
        assertFalse(careReply.contains("offline mode"))
        assertTrue(careReply.contains("मुटु") || careReply.contains("आराम"))

        val devReply = aiProviderManager.generateLocalOfflineResponse(
            prompt = "who created you?",
            memories = emptyList()
        )
        assertTrue(devReply.contains("KARAN", ignoreCase = true))
        assertTrue(devReply.contains("AB DEV STUDIO", ignoreCase = true))
    }
}

