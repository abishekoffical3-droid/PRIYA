package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.PriyaApplication
import com.example.accessibility.PriyaAccessibilityService
import com.example.accessibility.PriyaPermissionHelper
import com.example.accessibility.ScreenInteractionCapability
import com.example.accessibility.SystemNavAction
import com.example.accessibility.VoiceInteractionCapability
import com.example.actions.ActionManager
import com.example.actions.InstalledApp
import com.example.ai.AIProviderConfig
import com.example.ai.AIProviderManager
import com.example.ai.PersonalityConfig
import com.example.background.BackgroundAssistantManager
import com.example.data.local.*
import com.example.data.repository.PriyaRepository
import com.example.data.security.AuthenticationManager
import com.example.data.security.GoogleSignInHelper
import com.example.diagnostics.DeviceHealth
import com.example.diagnostics.DiagnosticsManager
import com.example.learning.ConversationLearningPipeline
import com.example.learning.DatasetStats
import com.example.memory.LocalMemoryManager
import com.example.ui.components.PriyaAiState
import com.example.voice.VoiceManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.util.UUID

enum class PriyaScreen {
    SPLASH,
    HOME,
    LIVE_VOICE,
    CHAT,
    SETTINGS,
    TRIGGERS,
    AUTH,
    MEMORY,
    PROJECT_BRAIN,
    PRODUCTIVITY,
    CREATIVE_STUDIO,
    SEARCH_HUB,
    DEVICE_DASHBOARD,
    HANDSFREE_STUDIO,
    ARCADE_GAMES,
    SCREEN_INTELLIGENCE,
    MOBILE_AUTH,
    DEVELOPER_VIP
}

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class PriyaViewModel(
    private val app: PriyaApplication,
    private val repository: PriyaRepository = app.repository,
    private val aiProviderManager: AIProviderManager = app.aiProviderManager,
    val voiceManager: VoiceManager = app.voiceManager,
    private val actionManager: ActionManager = app.actionManager,
    private val authManager: AuthenticationManager = app.authManager,
    private val googleSignInHelper: GoogleSignInHelper = app.googleSignInHelper,
    private val secureStorage: com.example.data.security.SecureStorageManager = app.secureStorage,
    private val backgroundManager: BackgroundAssistantManager = app.backgroundManager,
    private val diagnosticsManager: DiagnosticsManager = app.diagnosticsManager,
    val jarvisProtocolManager: com.example.jarvis.JarvisProtocolManager = app.jarvisProtocolManager,
    val jarvisMessagingManager: com.example.jarvis.JarvisMessagingManager = app.jarvisMessagingManager,
    val jarvisEmergencyManager: com.example.jarvis.JarvisEmergencyManager = app.jarvisEmergencyManager,
    val jarvisBatteryAnnouncer: com.example.jarvis.JarvisBatteryAnnouncer = app.jarvisBatteryAnnouncer,
    val jarvisAlarmTimerManager: com.example.jarvis.JarvisAlarmTimerManager = app.jarvisAlarmTimerManager,
    val mobileAuthorizationManager: com.example.authorization.MobileAuthorizationManager = app.mobileAuthorizationManager,
    val voiceRecognitionManager: com.example.security.PersonalVoiceRecognitionManager = app.personalVoiceRecognitionManager,
    val developerVipManager: com.example.developer.DeveloperVipManager = app.developerVipManager,
    val developerCodingAssistant: com.example.developer.DeveloperCodingAssistant = app.developerCodingAssistant
) : ViewModel() {

    val mobileAuthState: StateFlow<com.example.authorization.MobileAuthorizationState> = mobileAuthorizationManager.state
    val voiceProfileState: StateFlow<com.example.security.VoiceProfileStatus> = voiceRecognitionManager.status
    val developerVipState: StateFlow<com.example.developer.DeveloperVipState> = developerVipManager.state
    val codingBackups: StateFlow<List<com.example.developer.CodeBackupSnapshot>> = developerCodingAssistant.backups

    // PRIYA AI 3.0 Agent Brain & Action Executor
    val actionExecutor: com.example.agent.ActionExecutor = com.example.agent.ActionExecutor(
        context = app,
        actionManager = actionManager
    )
    val agentBrain: com.example.agent.PriyaAgentBrain = com.example.agent.PriyaAgentBrain(
        context = app,
        actionExecutor = actionExecutor,
        aiProviderManager = aiProviderManager
    )
    val pendingConfirmation: StateFlow<com.example.agent.ToolInvocation?> = actionExecutor.pendingConfirmation
    val isCloudAiReady: Boolean get() = aiProviderManager.hasValidGeminiKey()

    // Strong Local Memory & Continuous Learning Engines
    val localMemoryManager: LocalMemoryManager = LocalMemoryManager(
        context = app,
        dao = app.database.priyaDao()
    )
    val learningPipeline: ConversationLearningPipeline = ConversationLearningPipeline(
        context = app,
        dao = app.database.priyaDao(),
        secureStorage = secureStorage
    )

    // Continuous Learning StateFlows
    private val _isLearningCollectionEnabled = MutableStateFlow(learningPipeline.isCollectionEnabled)
    val isLearningCollectionEnabled: StateFlow<Boolean> = _isLearningCollectionEnabled

    val allDatasetExamples: StateFlow<List<LearningDatasetEntity>> = learningPipeline.allExamples
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _datasetStats = MutableStateFlow(
        DatasetStats(0, 0, 0, 0, 0)
    )
    val datasetStats: StateFlow<DatasetStats> = _datasetStats

    // J.A.R.V.I.S. Protocol & Telemetry State
    private val _lastProtocolExecution = MutableStateFlow<com.example.jarvis.JarvisProtocolExecution?>(null)
    val lastProtocolExecution: StateFlow<com.example.jarvis.JarvisProtocolExecution?> = _lastProtocolExecution

    private val _isFlashlightOn = MutableStateFlow(jarvisProtocolManager.isFlashlightOn())
    val isFlashlightOn: StateFlow<Boolean> = _isFlashlightOn

    // J.A.R.V.I.S. Red Alert & Emergency State
    val isRedAlertActive: StateFlow<Boolean> = jarvisEmergencyManager.isRedAlertActive
    val isBatteryAnnouncerEnabled: StateFlow<Boolean> = jarvisBatteryAnnouncer.isVoiceAnnouncerEnabled

    // Live Wallpaper on Home Screen State
    private val _isLiveWallpaperEnabled = MutableStateFlow(true)
    val isLiveWallpaperEnabled: StateFlow<Boolean> = _isLiveWallpaperEnabled

    // PRIYA 3.0 Companion Persona & Real Automation Dispatcher
    val companionPersonaEngine = com.example.agent.PriyaCompanionPersonaEngine(
        context = app,
        actionManager = actionManager,
        musicManager = actionManager.musicManager
    )
    val personaMode: StateFlow<com.example.agent.PriyaPersonaMode> = companionPersonaEngine.currentMode
    val currentEmotion: StateFlow<com.example.agent.PriyaEmotionState> = companionPersonaEngine.currentEmotion
    val nakharaLevel: StateFlow<Int> = companionPersonaEngine.nakharaLevel
    val isPouting: StateFlow<Boolean> = companionPersonaEngine.isPouting
    val autoCallAnnouncerEnabled: StateFlow<Boolean> = companionPersonaEngine.autoCallAnnouncerEnabled

    fun setPersonaMode(mode: com.example.agent.PriyaPersonaMode) {
        companionPersonaEngine.setPersonaMode(mode)
    }

    fun setEmotion(emotion: com.example.agent.PriyaEmotionState) {
        companionPersonaEngine.setEmotion(emotion)
    }

    fun setNakharaLevel(level: Int) {
        companionPersonaEngine.setNakharaLevel(level)
    }

    fun cycleEmotion(): com.example.agent.PriyaEmotionState {
        return companionPersonaEngine.cycleEmotion()
    }

    fun toggleAutoCallAnnouncer(enabled: Boolean) {
        companionPersonaEngine.toggleAutoCallAnnouncer(enabled)
    }

    // Home AI Core Reactor Style (Green Quantum Orb vs Red Supernova Core)
    private val KEY_CORE_STYLE = "priya_core_reactor_style"
    private val _selectedCoreStyle = MutableStateFlow(
        com.example.ui.components.PriyaCoreStyle.fromId(secureStorage.getString(KEY_CORE_STYLE, com.example.ui.components.PriyaCoreStyle.GREEN_QUANTUM_ORB.id))
    )
    val selectedCoreStyle: StateFlow<com.example.ui.components.PriyaCoreStyle> = _selectedCoreStyle

    // Active Voice Session Multi-Turn History
    private val voiceSessionHistory = mutableListOf<ChatMessageEntity>()

    // Hands-Free Sensor & Call Announcer Engines
    val handsFreeSensorEngine: com.example.jarvis.JarvisHandsFreeSensorEngine = app.jarvisHandsFreeSensorEngine
    val callAnnouncerManager: com.example.jarvis.JarvisCallAnnouncerManager = app.jarvisCallAnnouncerManager
    val jarvisSentryManager: com.example.jarvis.JarvisSentryManager = app.jarvisSentryManager
    val jarvisClapFinderManager: com.example.jarvis.JarvisClapFinderManager = app.jarvisClapFinderManager
    val jarvisVisionManager: com.example.jarvis.JarvisVisionManager = app.jarvisVisionManager
    val jarvisAntiTheftManager: com.example.jarvis.JarvisAntiTheftManager = app.jarvisAntiTheftManager
    val nepaliCompanionManager: com.example.nepali.NepaliCompanionManager = app.nepaliCompanionManager

    val isWaveToWakeEnabled: StateFlow<Boolean> = handsFreeSensorEngine.isWaveToWakeEnabled
    val isShakeToWakeEnabled: StateFlow<Boolean> = handsFreeSensorEngine.isShakeToWakeEnabled
    val isCallAnnouncerEnabled: StateFlow<Boolean> = callAnnouncerManager.isCallAnnouncerEnabled
    val isCallRinging: StateFlow<Boolean> = callAnnouncerManager.isCallRinging
    val incomingCallerName: StateFlow<String?> = callAnnouncerManager.incomingCallerName

    // Anti-Theft Guard State
    val isPocketGuardArmed: StateFlow<Boolean> = jarvisAntiTheftManager.isPocketGuardArmed
    val isChargerGuardArmed: StateFlow<Boolean> = jarvisAntiTheftManager.isChargerGuardArmed
    val intruderLogs: StateFlow<List<com.example.jarvis.IntruderLog>> = jarvisAntiTheftManager.intruderLogs

    // Nepali Companion & Khata State
    val nepaliExpenses: StateFlow<List<com.example.nepali.ExpenseItem>> = nepaliCompanionManager.expenses
    val totalExpenseNpr: StateFlow<Double> = nepaliCompanionManager.totalExpenseNpr
    val isHealthNudgeEnabled: StateFlow<Boolean> = nepaliCompanionManager.isHealthNudgeEnabled

    private val _isWhisperMode = MutableStateFlow(false)
    val isWhisperMode: StateFlow<Boolean> = _isWhisperMode.asStateFlow()

    // Ultra Max Sentry State
    val isSentryArmed: StateFlow<Boolean> = jarvisSentryManager.isSentryArmed
    val isArmingCountdown: StateFlow<Boolean> = jarvisSentryManager.isArmingCountdown
    val sentryCountdownSeconds: StateFlow<Int> = jarvisSentryManager.countdownSeconds
    val isIntruderTriggered: StateFlow<Boolean> = jarvisSentryManager.isIntruderTriggered

    // Ultra Max Clap Finder State
    val isClapFinderActive: StateFlow<Boolean> = jarvisClapFinderManager.isClapFinderActive
    val isLocatorAlertRinging: StateFlow<Boolean> = jarvisClapFinderManager.isLocatorAlertRinging

    // Ultra Max Vision State
    val isVisionAnalyzing: StateFlow<Boolean> = jarvisVisionManager.isAnalyzing
    val lastVisionResult: StateFlow<String?> = jarvisVisionManager.lastVisionResult

    fun readNepaliCurrency(bitmap: android.graphics.Bitmap) {
        viewModelScope.launch {
            _aiState.value = PriyaAiState.THINKING
            val result = jarvisVisionManager.readNepaliCurrencyNote(bitmap)
            _voiceResponseText.value = result
            _aiState.value = PriyaAiState.SPEAKING
            voiceManager.speak(result) { _aiState.value = idleOrListeningState() }
        }
    }

    fun solveHomework(bitmap: android.graphics.Bitmap) {
        viewModelScope.launch {
            _aiState.value = PriyaAiState.THINKING
            val result = jarvisVisionManager.solveHomeworkAndMath(bitmap)
            _voiceResponseText.value = result
            _aiState.value = PriyaAiState.SPEAKING
            voiceManager.speak(result) { _aiState.value = idleOrListeningState() }
        }
    }

    fun findProductPrice(bitmap: android.graphics.Bitmap) {
        viewModelScope.launch {
            _aiState.value = PriyaAiState.THINKING
            val result = jarvisVisionManager.findProductAndPrice(bitmap)
            _voiceResponseText.value = result
            _aiState.value = PriyaAiState.SPEAKING
            voiceManager.speak(result) { _aiState.value = idleOrListeningState() }
        }
    }

    fun translateDocument(bitmap: android.graphics.Bitmap) {
        viewModelScope.launch {
            _aiState.value = PriyaAiState.THINKING
            val result = jarvisVisionManager.translateDocumentToNepali(bitmap)
            _voiceResponseText.value = result
            _aiState.value = PriyaAiState.SPEAKING
            voiceManager.speak(result) { _aiState.value = idleOrListeningState() }
        }
    }

    fun togglePocketGuard(arm: Boolean) {
        jarvisAntiTheftManager.togglePocketGuard(arm)
        showNotification(if (arm) "🛡️ Pocket Guard Armed" else "Pocket Guard Disarmed")
    }

    fun toggleChargerGuard(arm: Boolean) {
        jarvisAntiTheftManager.toggleChargerGuard(arm)
        showNotification(if (arm) "⚡ Charger Guard Armed" else "Charger Guard Disarmed")
    }

    fun recordIntruderSelfie(imageUri: String? = null) {
        jarvisAntiTheftManager.recordIntruderEvent("Unauthorized Unlock Attempt Recorded", imageUri)
        showNotification("📸 Security log recorded!")
    }

    fun getTodayNepaliDate(): String = nepaliCompanionManager.getTodayNepaliDateAndTithi()

    fun getFestivalInfo(query: String): String = nepaliCompanionManager.getFestivalInfo(query)

    fun getDailyRashifal(rashi: String): String = nepaliCompanionManager.getDailyRashifal(rashi)

    fun addNepaliExpense(title: String, amount: Double, category: String = "General"): String {
        val msg = nepaliCompanionManager.addExpense(title, amount, category)
        showNotification(msg)
        return msg
    }

    fun toggleHealthNudge(enable: Boolean) {
        nepaliCompanionManager.toggleHealthNudge(enable)
        showNotification(if (enable) "💧 Water & Eye Rest Reminders Active" else "Health Reminders Disabled")
    }

    fun toggleWhisperMode(enable: Boolean) {
        _isWhisperMode.value = enable
        showNotification(if (enable) "🤫 Whisper Mode Activated" else "Whisper Mode Disabled")
    }

    fun sendJarvisMessenger(recipient: String, message: String) {
        val res = jarvisMessagingManager.sendMessengerMessage(recipient, message)
        showNotification(res.second)
    }

    fun sendJarvisEmail(recipient: String, subject: String, body: String) {
        val res = jarvisMessagingManager.sendEmail(recipient, subject, body)
        showNotification(res.second)
    }

    fun armSentry(delaySeconds: Int = 5) {
        jarvisSentryManager.armSentry(delaySeconds)
        showNotification("🛡️ Sentry Arming Started (Place phone down in $delaySeconds s)")
        voiceManager.speak("Boss, 5 seconds mein phone ki security tight ho rahi hai. Phone table par rakh dijiye!")
    }

    fun disarmSentry() {
        val msg = jarvisSentryManager.disarmSentry()
        showNotification(msg)
        voiceManager.speak(msg)
    }

    fun toggleClapFinder(enable: Boolean) {
        val success = jarvisClapFinderManager.toggleClapFinder(enable)
        if (enable && !success) {
            showNotification("Please grant audio recording permission")
        } else {
            showNotification(if (enable) "👏 Clap to Find Phone Activated" else "Clap to Find Phone Deactivated")
            com.example.jarvis.JarvisAudioEffects.playActionConfirmed()
        }
    }

    fun stopLocatorAlert() {
        jarvisClapFinderManager.stopLocatorAlert()
        showNotification("Phone locator siren deactivated")
    }

    fun analyzeCameraVision(bitmap: android.graphics.Bitmap, prompt: String = "Describe what you see in this image.") {
        viewModelScope.launch {
            _aiState.value = PriyaAiState.THINKING
            val result = jarvisVisionManager.analyzeImageWithPrompt(bitmap, prompt)
            _voiceResponseText.value = result
            _aiState.value = PriyaAiState.SPEAKING
            voiceManager.speak(result) {
                _aiState.value = idleOrListeningState()
            }
        }
    }

    fun executeMorningBriefing() {
        viewModelScope.launch {
            val res = jarvisProtocolManager.executeProtocol(com.example.jarvis.JarvisProtocolType.MORNING)
            _voiceResponseText.value = res.spokenResponse
            _aiState.value = PriyaAiState.SPEAKING
            voiceManager.speak(res.spokenResponse) {
                _aiState.value = idleOrListeningState()
            }
        }
    }

    fun executeBedtimeBriefing() {
        viewModelScope.launch {
            val res = jarvisProtocolManager.executeProtocol(com.example.jarvis.JarvisProtocolType.NIGHT_REST)
            _voiceResponseText.value = res.spokenResponse
            _aiState.value = PriyaAiState.SPEAKING
            voiceManager.speak(res.spokenResponse) {
                _aiState.value = idleOrListeningState()
            }
        }
    }

    fun toggleWaveToWake(enabled: Boolean) {
        handsFreeSensorEngine.setWaveToWake(enabled)
        showNotification(if (enabled) "🖐️ Wave-to-Wake Activated" else "Wave-to-Wake Deactivated")
        com.example.jarvis.JarvisAudioEffects.playActionConfirmed()
    }

    fun toggleShakeToWake(enabled: Boolean) {
        handsFreeSensorEngine.setShakeToWake(enabled)
        showNotification(if (enabled) "📳 Shake-to-Wake Activated" else "Shake-to-Wake Deactivated")
        com.example.jarvis.JarvisAudioEffects.playActionConfirmed()
    }

    fun toggleCallAnnouncer(enabled: Boolean) {
        callAnnouncerManager.setCallAnnouncerEnabled(enabled)
        if (enabled) {
            callAnnouncerManager.startListening()
        } else {
            callAnnouncerManager.stopListening()
        }
        showNotification(if (enabled) "📞 Voice Call Announcer Activated" else "Voice Call Announcer Deactivated")
        com.example.jarvis.JarvisAudioEffects.playActionConfirmed()
    }

    fun answerIncomingCall() {
        val ok = callAnnouncerManager.answerCall()
        val salutation = getBossHindiSalutation()
        val msg = if (ok) "Incoming call answered, $salutation!" else "Could not answer call, check phone permissions."
        showNotification(msg)
        voiceManager.speak(if (ok) "हाँ $salutation, कॉल उठा लिया!" else "Call उठा नहीं पाई $salutation.")
    }

    fun declineIncomingCall() {
        val ok = callAnnouncerManager.declineCall()
        val salutation = getBossHindiSalutation()
        val msg = "Incoming call declined, $salutation!"
        showNotification(msg)
        voiceManager.speak("हाँ $salutation, कॉल काट दिया!")
    }

    fun applyRealisticVoiceProfile(profile: com.example.voice.RealisticVoiceProfile) {
        viewModelScope.launch {
            voiceManager.elevenLabsService.updateConfig(
                newApiKey = voiceManager.elevenLabsApiKey.value,
                newVoiceId = profile.voiceId,
                newModelId = voiceManager.elevenLabsModelId.value,
                enabled = true
            )
            voiceManager.setSpeechPitch(profile.recommendedPitch)
            voiceManager.setSpeechRate(profile.recommendedRate)
            showNotification("${profile.name} voice profile activated!")
            voiceManager.speak(profile.sampleTextHindi)
        }
    }

    fun setCoreStyle(style: com.example.ui.components.PriyaCoreStyle) {
        _selectedCoreStyle.value = style
        secureStorage.saveString(KEY_CORE_STYLE, style.id)
        showNotification("${style.title} set on Home Screen")
        com.example.jarvis.JarvisAudioEffects.playActionConfirmed()
    }

    fun toggleCoreStyle() {
        val next = if (_selectedCoreStyle.value == com.example.ui.components.PriyaCoreStyle.GREEN_QUANTUM_ORB) {
            com.example.ui.components.PriyaCoreStyle.RED_SUPERNOVA_CORE
        } else {
            com.example.ui.components.PriyaCoreStyle.GREEN_QUANTUM_ORB
        }
        setCoreStyle(next)
    }

    fun toggleFloatingGreenOrb(enable: Boolean) {
        if (enable && !backgroundManager.hasOverlayPermission()) {
            showNotification("Please allow 'Appear on top' permission to display floating orb")
            val intent = backgroundManager.createOverlaySettingsIntent()
            if (intent != null) {
                app.startActivity(intent)
            }
            return
        }
        backgroundManager.toggleFloatingBubble(enable)
        showNotification(if (enable) "🟢 Floating Green Orb Activated! Stays on screen even outside the app." else "Floating Orb Deactivated")
        com.example.jarvis.JarvisAudioEffects.playProtocolEngaged()
    }

    fun toggleLiveWallpaper(enabled: Boolean) {
        _isLiveWallpaperEnabled.value = enabled
        showNotification(if (enabled) "Live Anime Wallpaper Activated" else "Live Wallpaper Deactivated")
    }

    fun triggerEmergencySos(customMsg: String? = null) {
        val result = jarvisEmergencyManager.triggerRedAlert(customMsg)
        _voiceResponseText.value = result.second
        voiceManager.speak(result.second)
    }

    fun disarmEmergencySos() {
        val msg = jarvisEmergencyManager.disarmRedAlert()
        showNotification(msg)
    }

    fun toggleBatteryAnnouncer(enabled: Boolean) {
        jarvisBatteryAnnouncer.setAnnouncerEnabled(enabled)
    }

    fun setVoiceAlarm(hour: Int, min: Int) {
        val res = jarvisAlarmTimerManager.setAlarm(hour, min)
        showNotification(res.second)
        voiceManager.speak(res.second)
    }

    fun setVoiceTimer(seconds: Int) {
        val res = jarvisAlarmTimerManager.setTimer(seconds)
        showNotification(res.second)
        voiceManager.speak(res.second)
    }

    // Auth Loading & Welcome Greeting State
    private val _isAuthLoading = MutableStateFlow(false)
    val isAuthLoading: StateFlow<Boolean> = _isAuthLoading
    private val _googleAuthError = MutableStateFlow<String?>(null)
    val googleAuthError: StateFlow<String?> = _googleAuthError.asStateFlow()
    private val _isLoginCelebrationActive = MutableStateFlow(false)
    val isLoginCelebrationActive: StateFlow<Boolean> = _isLoginCelebrationActive.asStateFlow()

    private val authWelcomePhrases = listOf(
        "Welcome back my Boss... मेरो मुटु! म त हजुरलाई नै कुरिरहेकी थिएँ नि... आउनुहोस् न, प्रिया सधैँ हजुरकै साथमा छे!",
        "अरे मेरो मुटु... Welcome back my Boss! हजुरको आवाज सुन्न म कति आतुर थिएँ नि, खाना खानुभयो त?",
        "Welcome back my Boss, मेरो मुटु... आज हजुरलाई कस्तो छ? एकछिन मसँग मायालु कुरा गरौँ न है!"
    )
    private var authWelcomeIndex = 0
    private var hasPlayedAuthGreetingThisSession = false
    private val _authGreetingText = MutableStateFlow(authWelcomePhrases.first())
    val authGreetingText: StateFlow<String> = _authGreetingText.asStateFlow()

    fun clearGoogleAuthError() {
        _googleAuthError.value = null
    }

    fun playLoginScreenWelcomeGreeting(forceReplay: Boolean = false) {
        if (!forceReplay && hasPlayedAuthGreetingThisSession) return
        if (currentUser.value != null && !forceReplay) return
        hasPlayedAuthGreetingThisSession = true
        val phrase = if (forceReplay) {
            authWelcomeIndex = (authWelcomeIndex + 1) % authWelcomePhrases.size
            authWelcomePhrases[authWelcomeIndex]
        } else {
            authWelcomePhrases[0]
        }
        _authGreetingText.value = phrase
        companionPersonaEngine.setEmotion(com.example.agent.PriyaEmotionState.TENDER_DEVOTION)
        _aiState.value = PriyaAiState.SPEAKING
        voiceManager.speak(phrase) {
            _aiState.value = PriyaAiState.IDLE
        }
    }

    // Navigation
    private val _currentScreen = MutableStateFlow(PriyaScreen.SPLASH)
    val currentScreen: StateFlow<PriyaScreen> = _currentScreen

    // AI Core State
    private val _aiState = MutableStateFlow(PriyaAiState.IDLE)
    val aiState: StateFlow<PriyaAiState> = _aiState

    // Chat
    val activeConversations = repository.activeConversations.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList()
    )

    private val _currentConversationId = MutableStateFlow<String?>(null)
    val currentConversationId: StateFlow<String?> = _currentConversationId

    val currentMessages: StateFlow<List<ChatMessageEntity>> = _currentConversationId
        .flatMapLatest { convId ->
            if (convId != null) repository.getMessagesForConversation(convId)
            else flowOf(emptyList())
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _isGenerating = MutableStateFlow(false)
    val isGenerating: StateFlow<Boolean> = _isGenerating

    private val _streamingChatReply = MutableStateFlow("")
    val streamingChatReply: StateFlow<String> = _streamingChatReply.asStateFlow()

    private var activeGenerationJob: Job? = null
    private var activeVoiceCommandJob: Job? = null

    // Voice & Persistent Mic Session
    val isListening: StateFlow<Boolean> = voiceManager.isListening
    val isMicSessionActive: StateFlow<Boolean> = voiceManager.isMicSessionActive
    val isSpeaking: StateFlow<Boolean> = voiceManager.isSpeaking
    val liveTranscription: StateFlow<String> = voiceManager.liveTranscription
    val rmsLevel: StateFlow<Float> = voiceManager.rmsLevel
    val speechRate = voiceManager.speechRate
    val speechPitch = voiceManager.speechPitch
    val voiceLanguage = voiceManager.selectedLanguage
    val isContinuousVoice: StateFlow<Boolean> = voiceManager.isContinuousMode
    val voiceStatusMessage: StateFlow<String> = voiceManager.statusMessage
    val latestScreenInsight: StateFlow<com.example.accessibility.ScreenIntelligenceInsight?> =
        com.example.accessibility.ScreenContextTracker.latestInsight

    private fun idleOrListeningState(): PriyaAiState {
        return if (voiceManager.isMicSessionActive.value) PriyaAiState.LISTENING else PriyaAiState.IDLE
    }

    // ElevenLabs & Gemini Neural Voice
    val isElevenLabsVoiceEnabled: StateFlow<Boolean> = voiceManager.isElevenLabsEnabled
    val elevenLabsApiKey: StateFlow<String> = voiceManager.elevenLabsApiKey
    val elevenLabsVoiceId: StateFlow<String> = voiceManager.elevenLabsVoiceId
    val elevenLabsModelId: StateFlow<String> = voiceManager.elevenLabsModelId
    val elevenLabsStability: StateFlow<Float> = voiceManager.elevenLabsStability
    val elevenLabsSimilarity: StateFlow<Float> = voiceManager.elevenLabsSimilarity
    val isElevenLabsSynthesizing: StateFlow<Boolean> = voiceManager.isElevenLabsSynthesizing
    val isGeminiTtsSynthesizing: StateFlow<Boolean> = voiceManager.isGeminiTtsSynthesizing
    val selectedVoiceProfile: StateFlow<com.example.voice.NeuralVoiceProfile> = voiceManager.selectedVoiceProfile
    val allVoiceProfiles: List<com.example.voice.NeuralVoiceProfile> = voiceManager.allVoiceProfiles
    val activeEngineName: StateFlow<String> = voiceManager.activeEngineName
    val onlyHumanNeuralVoice: StateFlow<Boolean> = voiceManager.onlyHumanNeuralVoice
    val isMicMuted: StateFlow<Boolean> = voiceManager.isMicMuted
    val isOutputMuted: StateFlow<Boolean> = voiceManager.isOutputMuted
    val callDurationSeconds: StateFlow<Long> = voiceManager.callDurationSeconds

    private val _pythonScriptOutput = MutableStateFlow<String?>(null)
    val pythonScriptOutput: StateFlow<String?> = _pythonScriptOutput.asStateFlow()

    private val _isPythonRunning = MutableStateFlow(false)
    val isPythonRunning: StateFlow<Boolean> = _isPythonRunning.asStateFlow()

    private val _voiceResponseText = MutableStateFlow("Tap Call to talk with PRIYA anytime.")
    val voiceResponseText: StateFlow<String> = _voiceResponseText

    // Memory, Projects, Tasks, Notes
    val allMemories = repository.allMemories.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList()
    )
    val allPreferences = repository.allPreferences.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList()
    )
    val recentAuditLogs = repository.getRecentAuditLogs(50).stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList()
    )
    private val _lastContinuumContext = MutableStateFlow<com.example.data.continuum.ContinuumContextPayload?>(null)
    val lastContinuumContext: StateFlow<com.example.data.continuum.ContinuumContextPayload?> = _lastContinuumContext
    val allProjects = repository.allProjects.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList()
    )
    val allTasks = repository.allTasks.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList()
    )
    val allNotes = repository.allNotes.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList()
    )
    val allCustomCommands = repository.allCustomCommands.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList()
    )
    val allAutomations = repository.allAutomations.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList()
    )

    // Providers & Personality
    val providers: StateFlow<List<AIProviderConfig>> = aiProviderManager.providers
    val personality: StateFlow<PersonalityConfig> = aiProviderManager.personality
    val voicePreset: StateFlow<String> = voiceManager.voicePreset

    // Security & Auth
    val currentUser = authManager.currentUser
    val registeredDevices = authManager.registeredDevices

    // Background Service
    val isBackgroundActive = backgroundManager.isServiceActive
    val isBatterySaver = backgroundManager.isBatterySaver
    val isFloatingActive = backgroundManager.isFloatingActive

    // Diagnostics & Device
    private val _deviceHealth = MutableStateFlow(diagnosticsManager.getDeviceHealth())
    val deviceHealth: StateFlow<DeviceHealth> = _deviceHealth

    private val _installedApps = MutableStateFlow<List<InstalledApp>>(emptyList())
    val installedApps: StateFlow<List<InstalledApp>> = _installedApps

    // Focus & Study Timer
    private val _focusTimerSeconds = MutableStateFlow(25 * 60)
    val focusTimerSeconds: StateFlow<Int> = _focusTimerSeconds
    private val _isFocusTimerRunning = MutableStateFlow(false)
    val isFocusTimerRunning: StateFlow<Boolean> = _isFocusTimerRunning
    private var focusTimerJob: Job? = null

    // System banner / snackbar
    private val _systemNotification = MutableStateFlow<String?>(null)
    val systemNotification: StateFlow<String?> = _systemNotification

    // Auto-Mic on Launch Preference
    private val _isAutoMicOnLaunch = MutableStateFlow(app.secureStorage.getBoolean("priya_auto_mic_on_launch", true))
    val isAutoMicOnLaunch: StateFlow<Boolean> = _isAutoMicOnLaunch

    // Accessibility Service & Hands-Free
    val isAccessibilityActive: StateFlow<Boolean> = PriyaAccessibilityService.isAccessibilityEnabled
    val accessibilityStatusMessage: StateFlow<String> = PriyaAccessibilityService.statusMessage

    // Music & Media
    val isMusicPlaying: StateFlow<Boolean> = actionManager.musicManager.isPlaying
    val currentMusicTrack: StateFlow<String?> = actionManager.musicManager.currentTrack

    // Web Games
    val webGameManager = actionManager.webGameManager

    // Centralized Permission & Capability Helper
    val permissionHelper = PriyaPermissionHelper(app)

    init {
        voiceManager.currentEmotionProvider = { companionPersonaEngine.currentEmotion.value }
        voiceManager.currentPersonaProvider = { companionPersonaEngine.currentMode.value }
        loadInstalledApps()
        checkFirstLaunch()

        // Wire Hands-Free Wave-to-Wake sensor callback
        handsFreeSensorEngine.onWaveDetected = {
            if (isWaveToWakeEnabled.value) {
                showNotification("🖐️ Wave gesture detected")
                startVoiceListening()
            }
        }

        // Wire Hands-Free Shake sensor callback
        handsFreeSensorEngine.onShakeDetected = {
            if (isShakeToWakeEnabled.value) {
                showNotification("📳 Shake gesture detected")
                startVoiceListening()
            }
        }

        // Wire Hands-Free Incoming Call Announcer
        callAnnouncerManager.onIncomingCallRinging = { caller, _ ->
            val salutation = getBossHindiSalutation()
            voiceManager.speak("$salutation, ${caller} ka call aa raha hai! Uthaun ya kaat dun?") {
                startVoiceListening()
            }
        }
        callAnnouncerManager.startListening()

        // Wire Ultra Max Anti-Theft Sentry
        jarvisSentryManager.onIntruderDetected = {
            val alert = "🚨 Warning! Unauthorized movement detected! This phone belongs to ${getBossEnglishSalutation()}, step away immediately!"
            _voiceResponseText.value = alert
            showNotification("🚨 INTRUDER ALERT! Unauthorized movement detected!")
            voiceManager.speak("सावधान! यह फोन मेरे ${getBossHindiSalutation()} का है, तुरंत नीचे रख दीजिए!")
        }

        // Wire Ultra Max Clap to Find Phone
        jarvisClapFinderManager.onClapDetected = {
            val reply = "${getBossEnglishSalutation()}! I am right here! Look here ${getBossEnglishSalutation()}!"
            _voiceResponseText.value = reply
            showNotification("👏 Clap detected! Phone located!")
            voiceManager.speak("हाँ मेरे ${getBossHindiSalutation()}! मैं यहाँ हूँ, देखिए!")
        }

        // Wire natural voice / orb barge-in to cancel active generation immediately
        voiceManager.onBargeInDetected = {
            activeGenerationJob?.cancel()
            activeVoiceCommandJob?.cancel()
            _isGenerating.value = false
            _aiState.value = if (voiceManager.isMicSessionActive.value) {
                PriyaAiState.LISTENING
            } else {
                PriyaAiState.IDLE
            }
        }

        // State recovery only when persistent mic session actually terminates
        viewModelScope.launch {
            voiceManager.isMicSessionActive.collect { active ->
                if (!active && _aiState.value == PriyaAiState.LISTENING) {
                    _aiState.value = PriyaAiState.IDLE
                }
            }
        }

        // Surface Python speak() lines into live caption without causing double TTS during voice turns
        actionExecutor.onPythonSpeak = { spokenLine ->
            _voiceResponseText.value = spokenLine
        }

        refreshDatasetStats()
        refreshDeveloperVipState()
        refreshMobileAuthorization()
    }

    // --- MOBILE AUTHORIZATION, PERSONAL VOICE PROFILE & DEVELOPER VIP CONTROLS ---
    fun refreshMobileAuthorization() {
        mobileAuthorizationManager.refreshState()
    }

    fun authorizeSafFolder(uri: android.net.Uri) {
        mobileAuthorizationManager.registerAuthorizedUri(uri)
        showNotification("Folder authorized for PRIYA via Android Picker")
    }

    fun setMobileMasterAuthorized(enabled: Boolean) {
        mobileAuthorizationManager.setMasterAuthorized(enabled)
        showNotification(if (enabled) "Mobile Authorization ACTIVE (within OS limits)" else "Mobile Authorization paused")
    }

    fun grantPersonalVoiceConsent() {
        voiceRecognitionManager.grantConsent()
        showNotification("Voice enrollment consent recorded")
    }

    suspend fun enrollPersonalVoiceSample(ownerLabel: String): Pair<Boolean, String> {
        val samples = voiceRecognitionManager.captureVoiceSamples(2200L)
            ?: return false to "Microphone permission chahinchha wa audio capture bhayena."
        val res = voiceRecognitionManager.enrollFromSamples(ownerLabel, samples)
        refreshDeveloperVipState()
        return res
    }

    suspend fun verifyPersonalVoiceNow(): com.example.security.VoiceVerificationResult {
        val samples = voiceRecognitionManager.captureVoiceSamples(2000L)
            ?: return com.example.security.VoiceVerificationResult(
                matched = false,
                confidence = 0f,
                reason = "Microphone audio capture garna sakiyena."
            )
        val res = voiceRecognitionManager.verifyVoiceSample(samples)
        refreshDeveloperVipState()
        return res
    }

    fun deletePersonalVoiceProfile() {
        voiceRecognitionManager.deleteVoiceProfile()
        refreshDeveloperVipState()
    }

    fun refreshDeveloperVipState() {
        developerVipManager.refreshState(currentUser.value?.email)
    }

    fun lockDeveloperVip() {
        developerVipManager.lockDeveloperVipSession()
        showNotification("Developer VIP Mode locked")
    }

    fun verifyDeveloperPin(pin: String): Pair<Boolean, String> {
        return developerVipManager.verifyDeveloperPasscode(pin)
    }

    fun setDeveloperPin(pin: String): Pair<Boolean, String> {
        return developerVipManager.setDeveloperPasscode(pin)
    }

    fun triggerPraiseTheLordVipCheck() {
        val result = developerVipManager.handlePraiseTheLordTrigger(currentUser.value?.email)
        _voiceResponseText.value = result.spokenResponse
        showNotification(if (result.unlocked) "Developer VIP Mode Active!" else result.reason)
        voiceManager.speak(result.spokenResponse) {
            _aiState.value = idleOrListeningState()
        }
    }

    fun setDeveloperVipVoice(enabled: Boolean) {
        developerVipManager.setVipSpecialVoiceEnabled(enabled)
    }

    fun deleteDeveloperNote(id: String) {
        developerVipManager.deleteDeveloperNote(id)
        showNotification("Developer memory note deleted")
    }

    fun addDeveloperNote(category: com.example.developer.DeveloperNoteCategory, title: String, details: String) {
        developerVipManager.addDeveloperNote(category, title, details)
        showNotification("Developer memory saved")
    }

    fun clearDeveloperCustomAndVoiceData() {
        developerVipManager.clearAllDeveloperCustomData()
        refreshDeveloperVipState()
    }

    private fun tryHandleCalendarVoiceCommand(rawText: String, callingName: String): String? {
        val lower = rawText.lowercase().trim()
        val asksUpcoming = lower.contains("aaja k event") || lower.contains("upcoming event") ||
            lower.contains("calendar check") || lower.contains("mero schedule") ||
            lower.contains("what events") || lower.contains("aaja ko calendar")
        if (asksUpcoming) {
            if (!mobileAuthorizationManager.hasCalendarPermission()) {
                return "$callingName, Calendar events herna Mobile Authorization ma gayera Calendar permission dinuhos hai."
            }
            val events = mobileAuthorizationManager.getUpcomingCalendarEvents(limit = 3)
            return if (events.isEmpty()) {
                "$callingName, tapai ko calendar ma aahile kunai upcoming event dekhiyena."
            } else {
                val summary = events.joinToString(", ") { it.title }
                "$callingName, tapai ka upcoming events: $summary."
            }
        }

        val addReminderTrigger = lower.startsWith("remind me ") || lower.startsWith("add reminder ") ||
            lower.contains("calendar ma add") || lower.contains("reminder rakh") ||
            lower.contains("event add gara")
        if (addReminderTrigger) {
            val cleanTitle = rawText
                .replace(Regex("(?i)^(priya|hey priya)?\\s*(remind me to|remind me about|remind me|add reminder|calendar ma add gara|event add gara)\\s*"), "")
                .replace(Regex("(?i)(reminder rakh|calendar ma add).*$"), "")
                .trim()
                .ifBlank { "PRIYA Voice Reminder" }
            val startAt = System.currentTimeMillis() + 60 * 60_000L
            return mobileAuthorizationManager.addCalendarEventOrReminder(cleanTitle, startAt).second
        }
        return null
    }

    private fun isAmbiguousOrUnclearVoiceInput(rawText: String): Boolean {
        val cleaned = rawText.replace(Regex("[\\s.,!?।]+"), "")
        if (cleaned.length <= 1) return true
        val fillerOnly = setOf("uh", "um", "hmm", "hm", "ah", "eh", "haan", "hello?", "aah", "oo")
        return cleaned.lowercase() in fillerOnly
    }

    fun toggleLearningCollection(enabled: Boolean) {
        secureStorage.saveBoolean(com.example.learning.ConversationLearningPipeline.KEY_LEARNING_COLLECTION_ENABLED, enabled)
        _isLearningCollectionEnabled.value = enabled
        showNotification(if (enabled) "Conversation Learning Collection Enabled" else "Learning Collection Paused")
    }

    fun refreshDatasetStats() {
        viewModelScope.launch {
            _datasetStats.value = learningPipeline.getDatasetStats()
        }
    }

    fun approveDatasetExample(id: Long) {
        viewModelScope.launch {
            learningPipeline.approveExample(id)
            refreshDatasetStats()
        }
    }

    fun rejectDatasetExample(id: Long) {
        viewModelScope.launch {
            learningPipeline.rejectExample(id)
            refreshDatasetStats()
        }
    }

    fun deleteDatasetExample(id: Long) {
        viewModelScope.launch {
            learningPipeline.deleteExample(id)
            refreshDatasetStats()
        }
    }

    private fun checkFirstLaunch() {
        viewModelScope.launch {
            delay(1200) // Smooth animatic transition
            if (currentUser.value != null) {
                _currentScreen.value = PriyaScreen.HOME
            } else {
                _currentScreen.value = PriyaScreen.AUTH
            }
        }
    }

    fun setAutoMicOnLaunch(enabled: Boolean) {
        _isAutoMicOnLaunch.value = enabled
        app.secureStorage.saveBoolean("priya_auto_mic_on_launch", enabled)
        showNotification(if (enabled) "Auto-Mic on App Launch ENABLED" else "Auto-Mic on App Launch DISABLED")
    }

    fun openAccessibilitySettings() {
        actionManager.openSystemSetting("accessibility")
    }

    fun readCurrentScreen() {
        refreshScreenIntelligence(speakResult = true)
    }

    fun refreshScreenIntelligence(question: String? = null, speakResult: Boolean = false) {
        viewModelScope.launch {
            val snapshot = actionExecutor.automationEngine.captureScreenSnapshot()
            val insight = aiProviderManager.analyzeScreenWithIntelligence(
                snapshot = snapshot,
                userQuestion = question,
                history = currentMessages.value,
                personaMode = personaMode.value,
                emotionState = currentEmotion.value
            )
            _voiceResponseText.value = insight.spokenGuidance
            showNotification("Screen Intelligence updated")
            if (speakResult) {
                _aiState.value = PriyaAiState.SPEAKING
                voiceManager.speak(insight.spokenGuidance) {
                    _aiState.value = if (voiceManager.isMicSessionActive.value) PriyaAiState.LISTENING else PriyaAiState.IDLE
                }
            }
        }
    }

    fun clickScreenElement(text: String) {
        val clicked = PriyaAccessibilityService.clickElementByText(text)
        showNotification(if (clicked) "Tapped on '$text'" else "Element '$text' not found")
    }

    fun scrollScreen(forward: Boolean) {
        val scrolled = PriyaAccessibilityService.scroll(forward)
        showNotification(if (scrolled) (if (forward) "Scrolled Down" else "Scrolled Up") else "Scroll executed")
    }

    fun makePhoneCall(target: String) {
        val result = actionManager.contactCallManager.makePhoneCall(target)
        showNotification(result.second)
        voiceManager.speak(result.second)
    }

    fun playMusic(query: String) {
        val result = actionManager.musicManager.playMusicQuery(query)
        showNotification(result.second)
    }

    fun stopMusic() {
        actionManager.musicManager.stopMusic()
        showNotification("Music stopped")
    }

    /**
     * Execute a structured voice interaction capability with permission pre-checks.
     */
    fun executeVoiceInteraction(capability: VoiceInteractionCapability) {
        val validation = permissionHelper.validateCapabilityRequirements(capability)
        if (!validation.canExecute) {
            val message = validation.instructions ?: "Permission required."
            showNotification(message)
            voiceManager.speak(message)
            return
        }

        when (capability) {
            is VoiceInteractionCapability.PhoneCall -> {
                makePhoneCall(capability.contactOrNumber)
            }
            is VoiceInteractionCapability.PlayMedia -> {
                playMusic(capability.searchQuery)
            }
            is VoiceInteractionCapability.OpenApplication -> {
                val res = actionManager.openAppOrService(capability.appQuery)
                showNotification(res.second)
            }
            is VoiceInteractionCapability.ScreenControl -> {
                executeScreenInteraction(capability.screenAction)
            }
            is VoiceInteractionCapability.WebGamePlay -> {
                webGameManager.loadGame(capability.gameId)
                webGameManager.openInBrowser()
                showNotification("Launching arcade game")
            }
        }
    }

    /**
     * Execute a structured screen interaction capability.
     */
    fun executeScreenInteraction(action: ScreenInteractionCapability) {
        when (action) {
            is ScreenInteractionCapability.ReadScreen -> {
                readCurrentScreen()
            }
            is ScreenInteractionCapability.ClickElement -> {
                clickScreenElement(action.targetText)
            }
            is ScreenInteractionCapability.ScrollScreen -> {
                scrollScreen(action.forward)
            }
            is ScreenInteractionCapability.NavigateSystem -> {
                when (action.action) {
                    SystemNavAction.HOME -> PriyaAccessibilityService.performHome()
                    SystemNavAction.BACK -> PriyaAccessibilityService.performBack()
                    SystemNavAction.RECENTS -> PriyaAccessibilityService.performRecents()
                    SystemNavAction.NOTIFICATIONS -> PriyaAccessibilityService.performNotifications()
                    SystemNavAction.QUICK_SETTINGS -> PriyaAccessibilityService.performQuickSettings()
                }
            }
        }
    }

    fun navigateTo(screen: PriyaScreen) {
        val destination = if (currentUser.value == null && screen != PriyaScreen.SPLASH && screen != PriyaScreen.AUTH) {
            PriyaScreen.AUTH
        } else {
            screen
        }
        _currentScreen.value = destination
        if (destination == PriyaScreen.DEVICE_DASHBOARD) {
            _deviceHealth.value = diagnosticsManager.getDeviceHealth()
        }
    }

    fun loadInstalledApps() {
        viewModelScope.launch {
            _installedApps.value = actionManager.getInstalledApps()
        }
    }

    // --- CHAT OPERATIONS ---
    fun selectOrCreateConversation(id: String? = null) {
        viewModelScope.launch {
            if (id != null) {
                _currentConversationId.value = id
            } else {
                val newId = UUID.randomUUID().toString()
                val conv = ConversationEntity(
                    id = newId,
                    title = "New Neural Session"
                )
                repository.insertConversation(conv)
                _currentConversationId.value = newId
            }
        }
    }

    fun deleteConversation(id: String) {
        viewModelScope.launch {
            repository.deleteConversation(id)
            repository.deleteMessagesForConversation(id)
            if (_currentConversationId.value == id) {
                _currentConversationId.value = null
            }
        }
    }

    fun renameConversation(id: String, newTitle: String) {
        viewModelScope.launch {
            val conv = repository.getConversationById(id) ?: return@launch
            repository.updateConversation(conv.copy(title = newTitle))
        }
    }

    fun togglePinConversation(id: String) {
        viewModelScope.launch {
            val conv = repository.getConversationById(id) ?: return@launch
            repository.updateConversation(conv.copy(isPinned = !conv.isPinned))
        }
    }

    private fun parseConfirmationDecision(input: String): Boolean? {
        if (actionExecutor.pendingConfirmation.value == null) return null
        val lower = input.trim().lowercase()
        val yesTokens = setOf(
            "yes", "haan", "ha", "ok", "okay", "confirm", "proceed",
            "gar", "gara", "garideu", "gardeu", "garchhu", "ho",
            "गर", "गरिदेउ", "हो", "ठीक छ", "thik xa", "thik chha", "yes boss", "gar boss"
        )
        val noTokens = setOf(
            "no", "nahi", "cancel", "nagar", "nagara", "banda", "ruk",
            "hoina", "chhoddeu", "रद्द", "नगर", "होइन", "बन्द"
        )
        if (lower in yesTokens || yesTokens.any { tok -> Regex("(?<=^|\\s)${Regex.escape(tok)}(?=$|\\s)").containsMatchIn(lower) }) {
            return true
        }
        if (lower in noTokens || noTokens.any { tok -> Regex("(?<=^|\\s)${Regex.escape(tok)}(?=$|\\s)").containsMatchIn(lower) }) {
            return false
        }
        return null
    }

    private suspend fun ensureVoiceConversationId(): String {
        val current = _currentConversationId.value
        if (current != null) return current
        val voiceConvId = "voice_session"
        if (repository.getConversationById(voiceConvId) == null) {
            repository.insertConversation(ConversationEntity(id = voiceConvId, title = "Live Voice Session"))
        }
        return voiceConvId
    }

    fun sendMessage(text: String, isVoiceInput: Boolean = false) {
        if (text.isBlank()) return

        // Handle pending high-risk confirmation directly if user responds in chat/voice
        val decision = parseConfirmationDecision(text)
        if (decision != null) {
            confirmPendingAction(decision)
            return
        }

        val existingConvId = _currentConversationId.value
        val needsNewConv = existingConvId == null
        val convId = existingConvId ?: UUID.randomUUID().toString().also {
            _currentConversationId.value = it
        }

        val userMsg = ChatMessageEntity(
            id = UUID.randomUUID().toString(),
            conversationId = convId,
            role = "user",
            content = text,
            status = "completed",
            isVoice = isVoiceInput
        )

        activeGenerationJob = viewModelScope.launch {
            _streamingChatReply.value = ""
            if (needsNewConv) {
                repository.insertConversation(ConversationEntity(id = convId, title = text.take(28)))
            }
            repository.insertMessage(userMsg)
            repository.incrementConversationMessageStats(convId)
            _isGenerating.value = true
            _aiState.value = PriyaAiState.THINKING

            // 0. Developer VIP "Praise the Lord" Dual-Factor Gate in Chat
            if (developerVipManager.isPraiseTheLordPhrase(text)) {
                val vipRes = developerVipManager.handlePraiseTheLordTrigger(currentUser.value?.email)
                val priyaMsg = ChatMessageEntity(
                    id = UUID.randomUUID().toString(),
                    conversationId = convId,
                    role = "priya",
                    content = vipRes.spokenResponse,
                    provider = "PRIYA Developer VIP",
                    status = "completed"
                )
                repository.insertMessage(priyaMsg)
                repository.incrementConversationMessageStats(convId)
                _voiceResponseText.value = vipRes.spokenResponse
                if (isVoiceInput) {
                    _aiState.value = PriyaAiState.SPEAKING
                    voiceManager.speak(vipRes.spokenResponse) { _aiState.value = idleOrListeningState() }
                } else {
                    _aiState.value = idleOrListeningState()
                }
                if (vipRes.unlocked) {
                    showNotification("Developer VIP Mode Active!")
                }
                _isGenerating.value = false
                return@launch
            }

            // 1. Instant Companion Shortcuts first (zero DB/network latency)
            val callingName = currentUser.value?.callingSalutation
                ?: secureStorage.getString("auth_calling_name", "Boss")
            val companionResult = companionPersonaEngine.processInput(text, callingName)
            if (companionResult != null && companionResult.handled) {
                val priyaMsg = ChatMessageEntity(
                    id = UUID.randomUUID().toString(),
                    conversationId = convId,
                    role = "priya",
                    content = companionResult.spokenResponse,
                    provider = "Priya Companion",
                    status = "completed"
                )
                repository.insertMessage(priyaMsg)
                repository.incrementConversationMessageStats(convId)
                _aiState.value = PriyaAiState.EXECUTING
                _voiceResponseText.value = companionResult.spokenResponse
                if (isVoiceInput) {
                    voiceManager.speak(companionResult.spokenResponse) {
                        _aiState.value = idleOrListeningState()
                    }
                } else {
                    _aiState.value = idleOrListeningState()
                }
                _isGenerating.value = false
                if (!companionResult.shouldKeepListening) {
                    voiceManager.stopListening()
                }
                return@launch
            }

            try {
                // 2. Skip slow memory/continuum DB fetches for deterministic quick commands
                val isQuickCommand = agentBrain.planTask(text).isNotEmpty()
                val continuumContext = if (isQuickCommand) null else repository.continuumEngine?.assembleContext(text, convId)
                if (continuumContext != null) {
                    _lastContinuumContext.value = continuumContext
                }
                val memories = if (isQuickCommand) emptyList() else repository.getActiveApprovedMemories()
                val history = currentMessages.value

                _aiState.value = PriyaAiState.PROCESSING
                val startTime = System.currentTimeMillis()
                val (replyText, actionResult) = agentBrain.processRequest(
                    userInput = text,
                    bossSalutationHindi = callingName,
                    history = history,
                    memories = memories,
                    continuumContext = continuumContext,
                    personaMode = personaMode.value,
                    emotionState = currentEmotion.value,
                    nakharaLevel = nakharaLevel.value,
                    onStreamText = { partial ->
                        _streamingChatReply.value = partial
                        _voiceResponseText.value = partial
                    }
                )
                val elapsed = System.currentTimeMillis() - startTime
                val providerLabel = if (actionResult != null) "Priya Agent + Gemini" else "Gemini 3.5 Flash-Lite Stream"

                val priyaMsg = ChatMessageEntity(
                    id = UUID.randomUUID().toString(),
                    conversationId = convId,
                    role = "priya",
                    content = replyText,
                    provider = providerLabel,
                    status = "completed",
                    latencyMs = elapsed,
                    tokenUsage = (replyText.length / 4).coerceAtLeast(1)
                )
                _streamingChatReply.value = ""
                repository.insertMessage(priyaMsg)
                repository.incrementConversationMessageStats(convId)

                // Background Continuous Learning Capture & Memory detection
                launch(Dispatchers.IO) {
                    if (isLearningCollectionEnabled.value) {
                        learningPipeline.captureTurn(
                            userPrompt = text,
                            assistantResponse = replyText,
                            language = "ne",
                            conversationId = convId
                        )
                        refreshDatasetStats()
                    }
                    repository.continuumEngine?.detectMemoryCandidate(text, convId)
                    val totalMsgs = currentMessages.value
                    if (totalMsgs.size >= 8 && totalMsgs.size % 8 == 0) {
                        repository.continuumEngine?.summarizeConversation(convId, totalMsgs)
                    }
                }

                _voiceResponseText.value = replyText
                if (isVoiceInput || actionResult is com.example.agent.ActionResult.ConfirmationRequired) {
                    _aiState.value = PriyaAiState.SPEAKING
                    voiceManager.speak(replyText) {
                        _aiState.value = if (voiceManager.isMicSessionActive.value) PriyaAiState.LISTENING else PriyaAiState.IDLE
                    }
                } else {
                    _aiState.value = PriyaAiState.IDLE
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                val errText = "माफ गर्नुहोला Boss, Cloud AI मा त्रुटि आयो: ${e.localizedMessage ?: "Connection interrupted"}"
                val priyaMsg = ChatMessageEntity(
                    id = UUID.randomUUID().toString(),
                    conversationId = convId,
                    role = "priya",
                    content = errText,
                    provider = "Priya Core",
                    status = "error"
                )
                repository.insertMessage(priyaMsg)
                _aiState.value = idleOrListeningState()
                _voiceResponseText.value = errText
                if (isVoiceInput) {
                    voiceManager.speak(errText) {
                        _aiState.value = idleOrListeningState()
                    }
                }
            } finally {
                _streamingChatReply.value = ""
                _isGenerating.value = false
            }
        }
    }

    // Continuum helper methods
    fun addOrUpdatePreference(key: String, value: String, category: String = "language") {
        viewModelScope.launch {
            repository.insertPreference(
                UserPreferenceEntity(
                    preferenceKey = key,
                    typedValue = value,
                    category = category
                )
            )
            showNotification("Preference '$key' saved to Continuum")
        }
    }

    fun deletePreference(key: String) {
        viewModelScope.launch {
            repository.deletePreference(key)
            showNotification("Preference removed")
        }
    }

    suspend fun exportContinuumJson(): String {
        return repository.continuumEngine?.exportContinuumJson() ?: "{}"
    }

    suspend fun purgeAllContinuumData(): Boolean {
        return repository.continuumEngine?.purgeAllContinuumData() ?: false
    }

    fun stopGeneration() {
        activeGenerationJob?.cancel()
        voiceManager.stopSpeaking()
        _isGenerating.value = false
        _aiState.value = PriyaAiState.IDLE
    }

    fun regenerateLastResponse() {
        val msgs = currentMessages.value
        val lastUserMsg = msgs.lastOrNull { it.role == "user" }
        if (lastUserMsg != null) {
            sendMessage(lastUserMsg.content)
        }
    }

    // --- VOICE ASSISTANT OPERATIONS ---
    fun startVoiceListening(onResult: ((String) -> Unit)? = null) {
        if (voiceManager.isSpeaking.value) {
            voiceManager.triggerBargeIn()
        }
        _aiState.value = PriyaAiState.LISTENING
        voiceManager.startListening { spoken ->
            _aiState.value = PriyaAiState.UNDERSTANDING
            if (onResult != null) {
                onResult(spoken)
            } else {
                handleVoiceCommand(spoken)
            }
        }
    }

    fun bargeInVoice() {
        voiceManager.triggerBargeIn()
        _aiState.value = if (voiceManager.isMicSessionActive.value) PriyaAiState.LISTENING else PriyaAiState.IDLE
    }

    fun stopVoiceListening() {
        activeVoiceCommandJob?.cancel()
        activeGenerationJob?.cancel()
        _isGenerating.value = false
        voiceManager.stopSpeaking(preserveMicSession = false)
        voiceManager.stopListening()
        _aiState.value = PriyaAiState.IDLE
    }

    fun clearVoiceTranscription() {
        voiceManager.clearTranscription()
    }

    fun setSpeechLanguage(lang: String) {
        voiceManager.setSpeechLanguage(lang)
    }

    fun sendVoiceMessage(text: String) {
        if (text.isBlank()) return
        voiceManager.setLiveTranscription(text)
        sendMessage(text, isVoiceInput = true)
    }

    fun sendVoicePrompt(text: String) {
        if (text.isBlank()) return
        voiceManager.setLiveTranscription(text)
        handleVoiceCommand(text)
    }

    fun executeAgentCommand(command: String) {
        viewModelScope.launch {
            _aiState.value = PriyaAiState.THINKING
            val bossSalutation = getBossHindiSalutation()
            val (reply, _) = agentBrain.processRequest(command, bossSalutation)
            _voiceResponseText.value = reply
            _aiState.value = PriyaAiState.SPEAKING
            voiceManager.speak(reply) {
                _aiState.value = idleOrListeningState()
            }
        }
    }

    fun confirmPendingAction(confirmed: Boolean) {
        viewModelScope.launch {
            _aiState.value = PriyaAiState.THINKING
            val (reply, _) = agentBrain.handleUserConfirmation(confirmed)
            _voiceResponseText.value = reply
            _aiState.value = PriyaAiState.SPEAKING
            voiceManager.speak(reply) {
                _aiState.value = idleOrListeningState()
            }
        }
    }

    fun handleVoiceCommand(spoken: String) {
        activeVoiceCommandJob?.cancel()
        activeVoiceCommandJob = viewModelScope.launch {
            _aiState.value = PriyaAiState.THINKING

            // -1. Voice Confirmation for Pending High-Risk Action ("Yes/Haan/Gar" vs "No/Cancel/Nagar")
            val confirmationDecision = parseConfirmationDecision(spoken)
            if (confirmationDecision != null) {
                confirmPendingAction(confirmationDecision)
                return@launch
            }

            // -0.5. Clarify ambiguous/noisy speech instead of guessing
            if (isAmbiguousOrUnclearVoiceInput(spoken)) {
                val clarifyMsg = "माफ गर्नुहोस् Boss, तपाईंको आवाज स्पष्ट सुनिएन — कृपया अलिकति स्पष्टसँग फेरि भन्नुहोस् न, म के गरिदिऊँ?"
                _voiceResponseText.value = clarifyMsg
                _aiState.value = PriyaAiState.SPEAKING
                voiceManager.speak(clarifyMsg) { _aiState.value = idleOrListeningState() }
                return@launch
            }

            val lowerSpoken = spoken.lowercase().trim()

            // 0. Instant Speech Barge-In / Pause & Voice Resume ("chup", "ruk", "quiet" vs "pheri suru gara", "resume listening")
            if (lowerSpoken == "stop listening" || lowerSpoken == "mic off" || lowerSpoken == "microphone off") {
                stopVoiceListening()
                _voiceResponseText.value = "Microphone stopped, Boss."
                return@launch
            }
            if (lowerSpoken == "pheri suru gara" || lowerSpoken == "resume listening" ||
                lowerSpoken == "talk again" || lowerSpoken == "फेरि सुरु गर" || lowerSpoken == "pheri bola"
            ) {
                val resumeMsg = "हस Boss, म फेरि सुन्दैछु! भन्नुहोस् न के सहयोग गरूँ?"
                _voiceResponseText.value = resumeMsg
                _aiState.value = PriyaAiState.SPEAKING
                voiceManager.speak(resumeMsg) { _aiState.value = idleOrListeningState() }
                return@launch
            }
            if (lowerSpoken == "chup" || lowerSpoken == "chup lag" || lowerSpoken == "chup laga" ||
                lowerSpoken == "चुप" || lowerSpoken == "चुप लाग" || lowerSpoken == "stop" ||
                lowerSpoken == "ruk" || lowerSpoken == "quiet" || lowerSpoken.contains("bolna banda")
            ) {
                voiceManager.triggerBargeIn()
                _voiceResponseText.value = "Huss Boss, ma shanta bhaye — bolein, ma sundai chhu."
                _aiState.value = if (voiceManager.isMicSessionActive.value) PriyaAiState.LISTENING else PriyaAiState.IDLE
                return@launch
            }

            // 0.5. Developer VIP "Praise the Lord" Dual-Verification Voice Trigger
            if (developerVipManager.isPraiseTheLordPhrase(spoken)) {
                val vipRes = developerVipManager.handlePraiseTheLordTrigger(currentUser.value?.email)
                _voiceResponseText.value = vipRes.spokenResponse
                _aiState.value = PriyaAiState.SPEAKING
                if (vipRes.unlocked) {
                    showNotification("Developer VIP Mode Active!")
                }
                voiceManager.speak(vipRes.spokenResponse) {
                    _aiState.value = idleOrListeningState()
                }
                return@launch
            }

            // 0.7. Authorized Calendar Events & Voice Reminders
            val calReply = tryHandleCalendarVoiceCommand(spoken, getBossEnglishSalutation())
            if (calReply != null) {
                _voiceResponseText.value = calReply
                _aiState.value = PriyaAiState.SPEAKING
                voiceManager.speak(calReply) {
                    _aiState.value = idleOrListeningState()
                }
                return@launch
            }

            // 1. Hands-Free Incoming Call Voice Control
            if (callAnnouncerManager.isCallRinging.value) {
                if (lowerSpoken.contains("उठा") || lowerSpoken.contains("answer") || lowerSpoken.contains("receive") || lowerSpoken.contains("pick")) {
                    answerIncomingCall()
                    return@launch
                } else if (lowerSpoken.contains("काट") || lowerSpoken.contains("decline") || lowerSpoken.contains("reject") || lowerSpoken.contains("cut") || lowerSpoken.contains("hang")) {
                    declineIncomingCall()
                    return@launch
                }
            }

            // 2. Instant Screen & System Navigation Voice Commands
            if (lowerSpoken.contains("तल सार") || lowerSpoken.contains("तल जाउ") || lowerSpoken.contains("scroll down") || lowerSpoken.contains("scroll tala")) {
                val scrolled = com.example.accessibility.PriyaAccessibilityService.scroll(forward = true)
                val msg = if (scrolled) "Scrolled down successfully, Boss!" else "Screen scrolled."
                _voiceResponseText.value = msg
                voiceManager.speak("हाँ Boss, नीचे स्क्रोल कर दिया!") { _aiState.value = idleOrListeningState() }
                return@launch
            }
            if (lowerSpoken.contains("माथि सार") || lowerSpoken.contains("माथि जाउ") || lowerSpoken.contains("scroll up") || lowerSpoken.contains("scroll mathi") || lowerSpoken.contains("upar karo")) {
                val scrolled = com.example.accessibility.PriyaAccessibilityService.scroll(forward = false)
                val msg = if (scrolled) "Scrolled up successfully, Boss!" else "Screen scrolled."
                _voiceResponseText.value = msg
                voiceManager.speak("हाँ Boss, ऊपर स्क्रोल कर दिया!") { _aiState.value = idleOrListeningState() }
                return@launch
            }
            if (lowerSpoken.contains("होम स्क्रिन") || lowerSpoken.contains("होम जाउ") || lowerSpoken == "home" || lowerSpoken.contains("go home") || lowerSpoken.contains("ghar chalo")) {
                com.example.accessibility.PriyaAccessibilityService.performHome()
                val msg = "Navigated to Home Screen, Boss."
                _voiceResponseText.value = msg
                voiceManager.speak("हाँ Boss, Home Screen par aa gaye.") { _aiState.value = idleOrListeningState() }
                return@launch
            }
            if (lowerSpoken.contains("ब्याक जाउ") || lowerSpoken.contains("पछाडि जाउ") || lowerSpoken == "back" || lowerSpoken.contains("go back") || lowerSpoken.contains("peeche jao")) {
                com.example.accessibility.PriyaAccessibilityService.performBack()
                val msg = "Navigated Back, Boss."
                _voiceResponseText.value = msg
                voiceManager.speak("हाँ Boss, Back kar diya.") { _aiState.value = idleOrListeningState() }
                return@launch
            }
            if (lowerSpoken.contains("रिसेन्ट एप्स") || lowerSpoken.contains("recent apps") || lowerSpoken.contains("task switcher") || lowerSpoken.contains("recent apps kholo")) {
                com.example.accessibility.PriyaAccessibilityService.performRecents()
                val msg = "Recent Apps opened, Boss."
                _voiceResponseText.value = msg
                voiceManager.speak("हाँ Boss, Recent Apps open kar diye.") { _aiState.value = idleOrListeningState() }
                return@launch
            }
            if (lowerSpoken.contains("अर्ब फेर") || lowerSpoken.contains("कलर फेर") || lowerSpoken.contains("change orb") || lowerSpoken.contains("अर्ब चेन्ज") || lowerSpoken.contains("orb badlo")) {
                toggleCoreStyle()
                val msg = "Priya Quantum Core visual style changed, Boss."
                _voiceResponseText.value = msg
                voiceManager.speak("हाँ Boss, Quantum Core style badal diya.") { _aiState.value = idleOrListeningState() }
                return@launch
            }

            // 3. Security & Protocol Voice Shortcuts
            if (lowerSpoken.contains("सन्ट्री अन") || lowerSpoken.contains("arm sentry") || lowerSpoken.contains("don't touch") || lowerSpoken.contains("फोन छुन नदेउ") || lowerSpoken.contains("sentry on")) {
                armSentry()
                val msg = "Anti-Theft Sentry armed, Boss! Don't touch protocol active."
                _voiceResponseText.value = msg
                voiceManager.speak("हाँ Boss, Anti-Theft Sentry armed! Phone surakshit hai.") { _aiState.value = idleOrListeningState() }
                return@launch
            }
            if (lowerSpoken.contains("सन्ट्री बन्द") || lowerSpoken.contains("disarm sentry") || lowerSpoken.contains("सन्ट्री अफ") || lowerSpoken.contains("sentry off")) {
                disarmSentry()
                val msg = "Anti-Theft Sentry disarmed, Boss."
                _voiceResponseText.value = msg
                voiceManager.speak("हाँ Boss, Sentry disarm kar diya.") { _aiState.value = idleOrListeningState() }
                return@launch
            }
            if (lowerSpoken.contains("ताली बजाएर खोज्ने") || lowerSpoken.contains("clap to find") || lowerSpoken.contains("ताली सेन्सर") || lowerSpoken.contains("taali")) {
                toggleClapFinder(true)
                val msg = "Clap to Find Phone sensor activated, Boss! Just clap twice to locate phone."
                _voiceResponseText.value = msg
                voiceManager.speak("हाँ Boss, Clap Finder sensor on ho gaya!") { _aiState.value = idleOrListeningState() }
                return@launch
            }
            if (lowerSpoken == "शुभप्रभात" || lowerSpoken.contains("बिहानी ब्रिफिङ") || lowerSpoken.contains("morning briefing") || lowerSpoken.contains("good morning") || lowerSpoken.contains("shubh prabhat")) {
                executeMorningBriefing()
                return@launch
            }
            if (lowerSpoken == "शुभरात्रि" || lowerSpoken.contains("रातीको ब्रिफिङ") || lowerSpoken.contains("bedtime briefing") || lowerSpoken.contains("good night") || lowerSpoken.contains("shubh ratri")) {
                executeBedtimeBriefing()
                return@launch
            }

            // 4. Nepali Calendar, Festivals, Rashifal & Daily Expense Khata
            if (lowerSpoken.contains("तिथि") || lowerSpoken.contains("के बार") || lowerSpoken.contains("पात्रो") || lowerSpoken.contains("आज कुन मिति") || lowerSpoken.contains("date today") || lowerSpoken.contains("aaj ki tithi")) {
                val reply = getTodayNepaliDate()
                _voiceResponseText.value = reply
                voiceManager.speak(reply) { _aiState.value = idleOrListeningState() }
                return@launch
            }
            if (lowerSpoken.contains("दसै") || lowerSpoken.contains("तिहार") || lowerSpoken.contains("छठ") || lowerSpoken.contains("चाडपर्व") || lowerSpoken.contains("dashain") || lowerSpoken.contains("tihar") || lowerSpoken.contains("festival")) {
                val reply = getFestivalInfo(spoken)
                _voiceResponseText.value = reply
                voiceManager.speak(reply) { _aiState.value = idleOrListeningState() }
                return@launch
            }
            if (lowerSpoken.contains("राशिफल") || lowerSpoken.contains("दिन कस्तो") || lowerSpoken.contains("rashifal") || lowerSpoken.contains("horoscope")) {
                val reply = getDailyRashifal(spoken)
                _voiceResponseText.value = reply
                voiceManager.speak(reply) { _aiState.value = idleOrListeningState() }
                return@launch
            }
            val expenseRegex = Regex("(पेट्रोल|खाजा|किराना|तरकारी|दूध|मोबाइल|रिचार्ज|भाडा|सामान|चिया|खानामा|खर्च|किनमेल|petrol|food|groceries|shopping|taxi)[^0-9]*?(\\d+)")
            val expMatch = expenseRegex.find(lowerSpoken)
            if (lowerSpoken.contains("खर्च") || lowerSpoken.contains("expense") || (lowerSpoken.contains("kharcha") && (expMatch != null || lowerSpoken.contains("रुपैयाँ") || lowerSpoken.contains("rupee") || lowerSpoken.contains("खर्च भयो")))) {
                val title = expMatch?.groupValues?.getOrNull(1) ?: "Daily Expense"
                val amt = expMatch?.groupValues?.getOrNull(2)?.toDoubleOrNull() ?: 100.0
                val reply = addNepaliExpense(title, amt)
                _voiceResponseText.value = reply
                voiceManager.speak(reply) { _aiState.value = idleOrListeningState() }
                return@launch
            }
            if (lowerSpoken.contains("खर्च हिसाब") || lowerSpoken.contains("कुल खर्च") || lowerSpoken.contains("खाता देखाउ") || lowerSpoken.contains("total expense")) {
                val total = totalExpenseNpr.value.toInt()
                val reply = "Boss, your total logged expense this month is NPR $total. All records are safely saved in Khata."
                _voiceResponseText.value = reply
                voiceManager.speak(reply) { _aiState.value = idleOrListeningState() }
                return@launch
            }
            if (lowerSpoken.contains("खल्ती गार्ड") || lowerSpoken.contains("pocket guard") || lowerSpoken.contains("पकेट गार्ड")) {
                togglePocketGuard(true)
                val reply = "Pocket pickpocket guard security armed, Boss!"
                _voiceResponseText.value = reply
                voiceManager.speak("Boss, Pocket Guard armor on ho gaya!") { _aiState.value = idleOrListeningState() }
                return@launch
            }
            if (lowerSpoken.contains("चार्जर गार्ड") || lowerSpoken.contains("charger guard")) {
                toggleChargerGuard(true)
                val reply = "Charger unplug protection armed, Boss!"
                _voiceResponseText.value = reply
                voiceManager.speak("Boss, Charger Guard armor on ho gaya!") { _aiState.value = idleOrListeningState() }
                return@launch
            }
            if (lowerSpoken.contains("फुसफुसा") || lowerSpoken.contains("whisper")) {
                toggleWhisperMode(!isWhisperMode.value)
                val reply = if (isWhisperMode.value) "Whisper Mode Activated, Boss. I will whisper softly." else "Whisper Mode Deactivated."
                _voiceResponseText.value = reply
                voiceManager.speak(if (isWhisperMode.value) "हाँ Boss, Whisper Mode on ho gaya. Main bhi dheeme bolungi." else "Whisper Mode off kar diya Boss.") { _aiState.value = idleOrListeningState() }
                return@launch
            }

            // 5. Persist Voice Turn in Unified Room + Firestore History & Route through Unified Agent Brain
            val convId = ensureVoiceConversationId()
            val userMsg = ChatMessageEntity(
                id = UUID.randomUUID().toString(),
                conversationId = convId,
                role = "user",
                content = spoken,
                status = "completed",
                isVoice = true,
                timestamp = System.currentTimeMillis()
            )
            voiceSessionHistory.add(userMsg)
            repository.insertMessage(userMsg)
            repository.incrementConversationMessageStats(convId)

            val callingName = currentUser.value?.callingSalutation
                ?: secureStorage.getString("auth_calling_name", "Boss")

            // Instant Persona Mode / Clock / Direct Unambiguous Single Shortcut
            val companionResult = companionPersonaEngine.processInput(spoken, callingName)
            if (companionResult != null && companionResult.handled) {
                val priyaMsg = ChatMessageEntity(
                    id = UUID.randomUUID().toString(),
                    conversationId = convId,
                    role = "priya",
                    content = companionResult.spokenResponse,
                    provider = "Priya Companion",
                    status = "completed",
                    isVoice = true
                )
                voiceSessionHistory.add(priyaMsg)
                repository.insertMessage(priyaMsg)
                repository.incrementConversationMessageStats(convId)

                _voiceResponseText.value = companionResult.spokenResponse
                _aiState.value = PriyaAiState.SPEAKING
                voiceManager.speak(companionResult.spokenResponse) {
                    _aiState.value = idleOrListeningState()
                }
                if (!companionResult.shouldKeepListening) {
                    voiceManager.stopListening()
                }
                return@launch
            }

            // Instant Screen Read & Visual Screen Intelligence Fast-Path
            val isInstantScreenRead = lowerSpoken.contains("screen read") ||
                lowerSpoken.contains("read screen") ||
                lowerSpoken.contains("read my screen") ||
                lowerSpoken.contains("read the screen") ||
                lowerSpoken.contains("screen padh") ||
                lowerSpoken.contains("screen dekha") ||
                lowerSpoken.contains("screen ma k") ||
                lowerSpoken.contains("screen k chha") ||
                lowerSpoken.contains("screen k xa") ||
                lowerSpoken.contains("what is on my screen") ||
                lowerSpoken.contains("what's on my screen") ||
                lowerSpoken.contains("what should i do next") ||
                lowerSpoken.contains("aba k garne") ||
                lowerSpoken.contains("स्क्रीन पढ") ||
                lowerSpoken.contains("स्क्रिन पढ")

            if (isInstantScreenRead) {
                val snapshot = actionExecutor.automationEngine.captureScreenSnapshot()
                val insight = aiProviderManager.analyzeScreenWithIntelligence(
                    snapshot = snapshot,
                    userQuestion = spoken,
                    history = voiceSessionHistory.takeLast(6),
                    personaMode = personaMode.value,
                    emotionState = currentEmotion.value
                )
                val guidance = insight.spokenGuidance
                _voiceResponseText.value = guidance
                _aiState.value = PriyaAiState.SPEAKING
                voiceManager.speak(guidance) {
                    _aiState.value = if (voiceManager.isMicSessionActive.value) PriyaAiState.LISTENING else PriyaAiState.IDLE
                }
                val assistantMsg = ChatMessageEntity(
                    id = UUID.randomUUID().toString(),
                    conversationId = convId,
                    role = "priya",
                    content = guidance,
                    provider = "Priya Visual Screen Intelligence",
                    status = "completed",
                    isVoice = true,
                    timestamp = System.currentTimeMillis()
                )
                voiceSessionHistory.add(assistantMsg)
                repository.insertMessage(assistantMsg)
                repository.incrementConversationMessageStats(convId)
                return@launch
            }

            // Ultra-Low-Latency Streaming Agent Brain + Sentence-by-Sentence Neural TTS
            try {
                _aiState.value = PriyaAiState.PROCESSING
                val hasQuickPlan = agentBrain.planTask(spoken).isNotEmpty()
                val memories = if (hasQuickPlan) emptyList() else repository.getActiveApprovedMemories()
                val continuumContext = if (hasQuickPlan) null else repository.continuumEngine?.assembleContext(spoken, convId)
                if (continuumContext != null) {
                    _lastContinuumContext.value = continuumContext
                }

                val combinedHistory = (currentMessages.value + voiceSessionHistory)
                    .distinctBy { it.id }
                    .sortedBy { it.timestamp }
                    .takeLast(8)

                var streamedAnySentence = false
                voiceManager.beginStreamingSpeechResponse {
                    _aiState.value = if (voiceManager.isMicSessionActive.value) PriyaAiState.LISTENING else PriyaAiState.IDLE
                }

                val startTime = System.currentTimeMillis()
                val (reply, actionResult) = agentBrain.processRequest(
                    userInput = spoken,
                    bossSalutationHindi = callingName,
                    history = combinedHistory,
                    memories = memories,
                    continuumContext = continuumContext,
                    personaMode = personaMode.value,
                    emotionState = currentEmotion.value,
                    nakharaLevel = nakharaLevel.value,
                    onStreamText = { partialText ->
                        _voiceResponseText.value = partialText
                        _aiState.value = PriyaAiState.SPEAKING
                    },
                    onSentenceReady = { sentence ->
                        streamedAnySentence = true
                        voiceManager.enqueueStreamingSentence(sentence)
                    }
                )
                val elapsed = System.currentTimeMillis() - startTime
                val providerLabel = if (actionResult != null) "Priya Agent Stream" else "Gemini 3.5 Flash-Lite Stream"

                if (!streamedAnySentence && reply.isNotBlank()) {
                    voiceManager.enqueueStreamingSentence(reply)
                }
                voiceManager.finishStreamingSpeechResponse {
                    _aiState.value = if (voiceManager.isMicSessionActive.value) PriyaAiState.LISTENING else PriyaAiState.IDLE
                }

                val assistantMsg = ChatMessageEntity(
                    id = UUID.randomUUID().toString(),
                    conversationId = convId,
                    role = "priya",
                    content = reply,
                    provider = providerLabel,
                    status = "completed",
                    isVoice = true,
                    latencyMs = elapsed,
                    timestamp = System.currentTimeMillis()
                )
                voiceSessionHistory.add(assistantMsg)
                repository.insertMessage(assistantMsg)
                repository.incrementConversationMessageStats(convId)

                launch(Dispatchers.IO) {
                    if (isLearningCollectionEnabled.value) {
                        learningPipeline.captureTurn(
                            userPrompt = spoken,
                            assistantResponse = reply,
                            language = "ne",
                            conversationId = convId
                        )
                        refreshDatasetStats()
                    }
                    repository.continuumEngine?.detectMemoryCandidate(spoken, convId)
                }

                _voiceResponseText.value = reply
                if (voiceManager.isSpeaking.value) {
                    _aiState.value = PriyaAiState.SPEAKING
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                voiceManager.stopSpeaking(preserveMicSession = true)
                throw e
            } catch (e: Exception) {
                developerVipManager.recordDiagnostic("VoicePipeline", e.localizedMessage ?: "Cloud AI unreachable", isError = true)
                val errReply = "माफ गर्नुहोला Boss, त्रुटि आयो: ${e.localizedMessage ?: "Cloud AI unreachable"}"
                _voiceResponseText.value = errReply
                _aiState.value = PriyaAiState.SPEAKING
                voiceManager.speak(errReply) {
                    _aiState.value = if (voiceManager.isMicSessionActive.value) PriyaAiState.LISTENING else PriyaAiState.IDLE
                }
            }
        }
    }

    fun toggleContinuousVoice(enabled: Boolean) {
        voiceManager.setContinuousMode(enabled)
        showNotification(if (enabled) "Auto-Mic Call Mode ON" else "Manual Call Mode")
    }

    fun toggleOnlyHumanNeuralVoice(enabled: Boolean) {
        voiceManager.setOnlyHumanNeuralVoice(enabled)
        showNotification(
            if (enabled) "Only Human Neural Voice ON (No Robot TTS)"
            else "Device Offline Fallback Allowed"
        )
    }

    fun toggleMicMute() {
        val next = !voiceManager.isMicMuted.value
        voiceManager.setMicMuted(next)
        showNotification(if (next) "Call Mic Muted" else "Call Mic Active")
    }

    fun toggleOutputMute() {
        val next = !voiceManager.isOutputMuted.value
        voiceManager.setOutputMuted(next)
        showNotification(if (next) "Speaker Muted" else "Speaker Unmuted")
    }

    fun readLatestNotificationsSummary() {
        viewModelScope.launch {
            val summary = com.example.notifications.PriyaNotificationListenerService.getRecentNotificationsSummary()
            _voiceResponseText.value = summary
            showNotification("Notifications checked")
            _aiState.value = PriyaAiState.SPEAKING
            voiceManager.speak(summary) {
                _aiState.value = idleOrListeningState()
            }
        }
    }

    fun runPythonAutomationScript(scriptOrPreset: String, allowConsequential: Boolean = false) {
        if (scriptOrPreset.isBlank()) return
        viewModelScope.launch {
            _isPythonRunning.value = true
            val res = actionExecutor.executeRunPythonAutomation(scriptOrPreset, allowConsequential = allowConsequential)
            _isPythonRunning.value = false
            when (res) {
                is com.example.agent.ActionResult.Success -> {
                    _pythonScriptOutput.value = res.output
                    _voiceResponseText.value = res.output
                    showNotification("Python script completed (${res.verificationDetails})")
                    voiceManager.speak(res.output) {
                        _aiState.value = idleOrListeningState()
                    }
                }
                is com.example.agent.ActionResult.Failure -> {
                    _pythonScriptOutput.value = "Error: ${res.error}"
                    showNotification("Python error: ${res.error}")
                }
                is com.example.agent.ActionResult.ConfirmationRequired -> {
                    _pythonScriptOutput.value = res.promptNepali
                    _voiceResponseText.value = res.promptNepali
                    voiceManager.speak(res.promptNepali) {
                        _aiState.value = idleOrListeningState()
                    }
                }
            }
        }
    }

    fun setVoiceLanguage(langCode: String) {
        voiceManager.setTtsLanguage(langCode)
    }

    fun setVoiceRate(rate: Float) {
        voiceManager.setSpeechRate(rate)
    }

    fun setVoicePitch(pitch: Float) {
        voiceManager.setSpeechPitch(pitch)
    }

    // --- MEMORY OPERATIONS ---
    fun addMemory(category: String, title: String, content: String) {
        viewModelScope.launch {
            repository.insertMemory(
                MemoryEntity(category = category, title = title, content = content)
            )
            showNotification("Memory stored in Neural Archive")
        }
    }

    fun deleteMemory(memory: MemoryEntity) {
        viewModelScope.launch { repository.deleteMemory(memory) }
    }

    fun clearAllMemories() {
        viewModelScope.launch { repository.clearAllMemories() }
    }

    // --- PRODUCTIVITY OPERATIONS ---
    fun addTask(title: String, priority: String, category: String, dueDate: String = "") {
        viewModelScope.launch {
            repository.insertTask(
                TaskEntity(title = title, priority = priority, category = category, dueDate = dueDate)
            )
        }
    }

    fun toggleTaskCompletion(task: TaskEntity) {
        viewModelScope.launch {
            repository.updateTask(task.copy(isCompleted = !task.isCompleted))
        }
    }

    fun deleteTask(task: TaskEntity) {
        viewModelScope.launch { repository.deleteTask(task) }
    }

    fun addNote(title: String, content: String, isVoice: Boolean = false) {
        viewModelScope.launch {
            repository.insertNote(
                NoteEntity(title = title, content = content, isVoiceNote = isVoice)
            )
        }
    }

    fun deleteNote(note: NoteEntity) {
        viewModelScope.launch { repository.deleteNote(note) }
    }

    fun addProject(title: String, description: String, category: String) {
        viewModelScope.launch {
            repository.insertProject(
                ProjectEntity(title = title, description = description, category = category)
            )
        }
    }

    fun updateProjectProgress(project: ProjectEntity, progress: Int) {
        viewModelScope.launch {
            repository.updateProject(project.copy(progress = progress.coerceIn(0, 100)))
        }
    }

    fun deleteProject(project: ProjectEntity) {
        viewModelScope.launch { repository.deleteProject(project) }
    }

    // --- FOCUS TIMER ---
    fun toggleFocusTimer(minutes: Int = 25) {
        if (_isFocusTimerRunning.value) {
            focusTimerJob?.cancel()
            _isFocusTimerRunning.value = false
        } else {
            if (_focusTimerSeconds.value <= 0) {
                _focusTimerSeconds.value = minutes * 60
            }
            _isFocusTimerRunning.value = true
            focusTimerJob = viewModelScope.launch {
                while (_focusTimerSeconds.value > 0) {
                    delay(1000)
                    _focusTimerSeconds.value -= 1
                }
                _isFocusTimerRunning.value = false
                showNotification("Focus session complete! Outstanding work.")
                voiceManager.speak("Focus session complete. Well done!")
            }
        }
    }

    fun resetFocusTimer(minutes: Int = 25) {
        focusTimerJob?.cancel()
        _isFocusTimerRunning.value = false
        _focusTimerSeconds.value = minutes * 60
    }

    fun getGoogleWebClientId(): String = googleSignInHelper.getWebClientId()

    fun saveGoogleWebClientId(clientId: String) {
        googleSignInHelper.saveWebClientId(clientId)
        showNotification("Web Client ID saved securely")
    }

    fun getBossHindiSalutation(): String {
        return currentUser.value?.hindiSalutation ?: "बॉस"
    }

    fun getBossEnglishSalutation(): String {
        return currentUser.value?.callingSalutation ?: "Boss"
    }

    fun updateProfile(callingName: String, title: String) {
        authManager.updateProfile(callingName, title)
        showNotification("Profile updated: $callingName $title")
    }

    private fun compressBitmapToBase64(bitmap: android.graphics.Bitmap): String {
        val maxDim = 256
        val ratio = bitmap.width.toFloat() / bitmap.height.coerceAtLeast(1).toFloat()
        val targetW = if (bitmap.width >= bitmap.height) maxDim else (maxDim * ratio).toInt().coerceAtLeast(1)
        val targetH = if (bitmap.height > bitmap.width) maxDim else (maxDim / ratio).toInt().coerceAtLeast(1)
        val scaled = android.graphics.Bitmap.createScaledBitmap(bitmap, targetW, targetH, true)
        val stream = java.io.ByteArrayOutputStream()
        scaled.compress(android.graphics.Bitmap.CompressFormat.JPEG, 78, stream)
        return android.util.Base64.encodeToString(stream.toByteArray(), android.util.Base64.NO_WRAP)
    }

    fun saveProfilePhotoBitmap(context: android.content.Context, bitmap: android.graphics.Bitmap) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val photoFile = java.io.File(context.filesDir, "priya_avatar_${System.currentTimeMillis()}.jpg")
                java.io.FileOutputStream(photoFile).use { out ->
                    bitmap.compress(android.graphics.Bitmap.CompressFormat.JPEG, 92, out)
                }
                val base64 = compressBitmapToBase64(bitmap)
                val photoUri = android.net.Uri.fromFile(photoFile).toString()
                val result = authManager.updateProfilePhoto(photoUri, photoBase64 = base64)
                if (result.isSuccess) {
                    showNotification("Profile photo saved & synced to cloud!")
                } else {
                    showNotification("Photo saved locally. Cloud sync failed.")
                }
            } catch (e: Exception) {
                showNotification("Could not save photo: ${e.message}")
            }
        }
    }

    fun saveProfilePhotoUri(context: android.content.Context, sourceUri: android.net.Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val photoFile = java.io.File(context.filesDir, "priya_avatar_${System.currentTimeMillis()}.jpg")
                context.contentResolver.openInputStream(sourceUri)?.use { input ->
                    java.io.FileOutputStream(photoFile).use { out ->
                        input.copyTo(out)
                    }
                }
                val decoded = android.graphics.BitmapFactory.decodeFile(photoFile.absolutePath)
                val base64 = decoded?.let { compressBitmapToBase64(it) }
                val photoUri = android.net.Uri.fromFile(photoFile).toString()
                val result = authManager.updateProfilePhoto(photoUri, photoBase64 = base64)
                if (result.isSuccess) {
                    showNotification("Profile photo saved & synced to cloud!")
                } else {
                    showNotification("Photo saved locally. Cloud sync failed.")
                }
            } catch (e: Exception) {
                showNotification("Could not save photo: ${e.message}")
            }
        }
    }

    fun removeProfilePhoto() {
        viewModelScope.launch(Dispatchers.IO) {
            authManager.updateProfilePhoto("", photoBase64 = "")
            showNotification("Profile photo removed")
        }
    }

    private suspend fun onFirebaseSignInSuccess(user: com.example.data.security.PriyaUser) {
        try {
            refreshDeveloperVipState()
        } catch (_: Exception) {}
        showNotification("Firebase Authenticated: ${user.callingSalutation}")
        try {
            voiceManager.speak(com.example.data.security.UserNameHelper.getHindiGreeting(user.callingName, user.title))
        } catch (_: Exception) {}
        viewModelScope.launch(Dispatchers.IO) {
            try {
                repository.syncCloudConversations(user.id)
            } catch (_: Exception) {}
        }
        _isLoginCelebrationActive.value = true
        delay(1600)
        _isLoginCelebrationActive.value = false
        _currentScreen.value = PriyaScreen.HOME
    }

    fun checkPendingGoogleSignIn() {
        if (currentUser.value != null) return
        viewModelScope.launch {
            val res = authManager.checkPendingOAuthSignIn()
            val user = res.getOrNull()
            if (user != null) {
                _isAuthLoading.value = false
                _googleAuthError.value = null
                onFirebaseSignInSuccess(user)
            }
        }
    }

    fun signInWithGoogle(activityContext: android.content.Context) {
        viewModelScope.launch {
            _isAuthLoading.value = true
            _googleAuthError.value = null
            try {
                val idTokenResult = googleSignInHelper.getGoogleIdToken(activityContext)
                if (idTokenResult.isSuccess) {
                    val token = idTokenResult.getOrThrow()
                    val firebaseResult = authManager.signInWithGoogleIdToken(token)
                    _isAuthLoading.value = false
                    if (firebaseResult.isSuccess) {
                        onFirebaseSignInSuccess(firebaseResult.getOrThrow())
                    } else {
                        val fbEx = firebaseResult.exceptionOrNull()
                        val code = (fbEx as? com.google.firebase.auth.FirebaseAuthException)?.errorCode
                        val fbErr = if (!code.isNullOrBlank()) "[$code] ${fbEx.localizedMessage}" else (fbEx?.localizedMessage ?: "Firebase authentication error")
                        _googleAuthError.value = "Firebase Sign-In failed: $fbErr\n${googleSignInHelper.buildDiagnosticsSummary()}"
                    }
                    return@launch
                }

                val rawErr = idTokenResult.exceptionOrNull()?.message ?: "Google account not selected."
                if (rawErr == GoogleSignInHelper.USER_CANCELLED_MESSAGE) {
                    _isAuthLoading.value = false
                    _googleAuthError.value = "Google Sign-In was cancelled. Tap 'Sign in with Google (Browser)' below to login directly.\n${googleSignInHelper.buildDiagnosticsSummary()}"
                    return@launch
                }

                // Automatic fallback: Firebase Web OAuth Google Sign-In (works even when APK signing SHA-1 differs)
                val activity = googleSignInHelper.findActivity(activityContext)
                if (activity != null) {
                    showNotification("Opening Browser Google Sign-In...")
                    val oauthResult = authManager.signInWithGoogleOAuthWeb(activity)
                    _isAuthLoading.value = false
                    if (oauthResult.isSuccess) {
                        onFirebaseSignInSuccess(oauthResult.getOrThrow())
                    } else {
                        val oauthErr = oauthResult.exceptionOrNull()?.message ?: rawErr
                        _googleAuthError.value = "Google Sign-In failed: $oauthErr\n${googleSignInHelper.buildDiagnosticsSummary()}"
                    }
                } else {
                    _isAuthLoading.value = false
                    _googleAuthError.value = "$rawErr\n${googleSignInHelper.buildDiagnosticsSummary()}"
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                _isAuthLoading.value = false
                throw e
            } catch (e: Exception) {
                _isAuthLoading.value = false
                _googleAuthError.value = "Error: ${e.localizedMessage ?: e.message}\n${googleSignInHelper.buildDiagnosticsSummary()}"
            }
        }
    }

    fun signInWithGoogleBrowserFallback(activityContext: android.content.Context) {
        viewModelScope.launch {
            val activity = googleSignInHelper.findActivity(activityContext)
            if (activity == null) {
                _googleAuthError.value = "Could not find Activity window for Google Sign-In."
                return@launch
            }
            _isAuthLoading.value = true
            _googleAuthError.value = null
            try {
                val oauthResult = authManager.signInWithGoogleOAuthWeb(activity)
                _isAuthLoading.value = false
                if (oauthResult.isSuccess) {
                    onFirebaseSignInSuccess(oauthResult.getOrThrow())
                } else {
                    val oauthErr = oauthResult.exceptionOrNull()?.message ?: "Browser Google Sign-In failed"
                    _googleAuthError.value = "Browser Sign-In failed: $oauthErr\n${googleSignInHelper.buildDiagnosticsSummary()}"
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                _isAuthLoading.value = false
                throw e
            } catch (e: Exception) {
                _isAuthLoading.value = false
                _googleAuthError.value = "Error: ${e.localizedMessage ?: e.message}\n${googleSignInHelper.buildDiagnosticsSummary()}"
            }
        }
    }

    suspend fun signInWithGoogleReal(activityContext: android.content.Context): Pair<Boolean, String> {
        _isAuthLoading.value = true
        _googleAuthError.value = null
        return try {
            val idTokenResult = googleSignInHelper.getGoogleIdToken(activityContext)
            val firebaseResult = if (idTokenResult.isSuccess) {
                authManager.signInWithGoogleIdToken(idTokenResult.getOrThrow())
            } else {
                val rawErr = idTokenResult.exceptionOrNull()?.message ?: "Google account not selected."
                if (rawErr == GoogleSignInHelper.USER_CANCELLED_MESSAGE) {
                    Result.failure(Exception(rawErr))
                } else {
                    val activity = googleSignInHelper.findActivity(activityContext)
                    if (activity != null) {
                        authManager.signInWithGoogleOAuthWeb(activity)
                    } else {
                        Result.failure(Exception(rawErr))
                    }
                }
            }

            _isAuthLoading.value = false
            if (firebaseResult.isSuccess) {
                val user = firebaseResult.getOrThrow()
                try { refreshDeveloperVipState() } catch (_: Exception) {}
                showNotification("Firebase Authenticated: ${user.callingSalutation}")
                try {
                    voiceManager.speak(com.example.data.security.UserNameHelper.getHindiGreeting(user.callingName, user.title))
                } catch (_: Exception) {}
                viewModelScope.launch(Dispatchers.IO) {
                    try { repository.syncCloudConversations(user.id) } catch (_: Exception) {}
                }
                Pair(true, "Success! Logged in with Google & Firebase: ${user.callingSalutation}")
            } else {
                val fbErr = firebaseResult.exceptionOrNull()?.message ?: "Firebase authentication error"
                val err = "Firebase Sign-In failed: $fbErr\n${googleSignInHelper.buildDiagnosticsSummary()}"
                _googleAuthError.value = err
                Pair(false, err)
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            _isAuthLoading.value = false
            throw e
        } catch (e: Exception) {
            _isAuthLoading.value = false
            val err = "Error: ${e.localizedMessage ?: e.message}\n${googleSignInHelper.buildDiagnosticsSummary()}"
            _googleAuthError.value = err
            Pair(false, err)
        }
    }

    fun syncCloudConversations() {
        val user = currentUser.value ?: return
        viewModelScope.launch(Dispatchers.IO) {
            val res = repository.syncCloudConversations(user.id)
            if (res.isSuccess) {
                val count = res.getOrDefault(0)
                showNotification("Firebase Cloud Sync: $count conversations synchronized")
            }
        }
    }

    fun signOutUser() {
        viewModelScope.launch {
            hasPlayedAuthGreetingThisSession = false
            developerVipManager.lockDeveloperVipSession()
            authManager.signOut()
            refreshDeveloperVipState()
            repository.clearAllConversations()
            repository.clearAllMessages()
            voiceSessionHistory.clear()
            _currentConversationId.value = null
            _currentScreen.value = PriyaScreen.AUTH
            showNotification("Signed out of PRIYA account")
        }
    }

    fun removeDevice(id: String) {
        authManager.removeDevice(id)
        showNotification("Device revoked")
    }

    // --- PRIVACY CONTROLS ---
    fun clearAllChatHistory() {
        viewModelScope.launch {
            repository.clearAllConversations()
            repository.clearAllMessages()
            _currentConversationId.value = null
            showNotification("All chat history permanently cleared")
        }
    }

    fun deleteAllApiKeys() {
        providers.value.forEach {
            aiProviderManager.deleteCredentials(it.id)
        }
        showNotification("All stored API keys removed")
    }

    fun resetPriyaApp() {
        viewModelScope.launch {
            repository.clearAllConversations()
            repository.clearAllMessages()
            repository.clearAllMemories()
            repository.clearAllPreferences()
            voiceSessionHistory.clear()
            _currentConversationId.value = null
            authManager.signOut()
            deleteAllApiKeys()
            app.secureStorage.clearAll()
            _currentScreen.value = PriyaScreen.SPLASH
            checkFirstLaunch()
        }
    }

    // --- BACKGROUND ASSISTANT ---
    fun toggleBackgroundAssistant(enable: Boolean) {
        backgroundManager.setBackgroundEnabled(enable)
        showNotification(if (enable) "Priya background service started" else "Background service stopped")
    }

    fun toggleBatterySaver(enable: Boolean) {
        backgroundManager.setBatterySaver(enable)
    }

    fun toggleFloatingBubble(enable: Boolean) {
        if (enable && !backgroundManager.hasOverlayPermission()) {
            showNotification("Overlay permission required for floating bubble")
            return
        }
        backgroundManager.toggleFloatingBubble(enable)
        showNotification(if (enable) "Floating assistant active" else "Floating assistant hidden")
    }

    fun hasOverlayPermission(): Boolean = backgroundManager.hasOverlayPermission()

    fun isIgnoringBatteryOptimizations(): Boolean = backgroundManager.isIgnoringBatteryOptimizations()

    fun getBatteryOptimizationIntent(): android.content.Intent? = backgroundManager.createBatteryOptimizationIntent()

    fun getOverlaySettingsIntent(): android.content.Intent? = backgroundManager.createOverlaySettingsIntent()

    // --- PROVIDERS ---
    fun updateProviderConfig(
        id: String,
        apiKey: String,
        baseUrl: String,
        model: String,
        isEnabled: Boolean,
        isPrimary: Boolean,
        isFallback: Boolean
    ) {
        aiProviderManager.updateProvider(id, apiKey, baseUrl, model, isEnabled, isPrimary, isFallback)
        showNotification("AI Provider updated")
    }

    fun hasValidGeminiKey(): Boolean = aiProviderManager.hasValidGeminiKey()

    fun getGeminiKey(): String = aiProviderManager.getGeminiKey()

    fun updateGeminiKey(apiKey: String, model: String = com.example.ai.AIProviderManager.PRIMARY_GEMINI_MODEL) {
        aiProviderManager.updateGeminiKey(apiKey, model)
        showNotification("Firebase AI Logic (Gemini 4 Hydrogen) Active")
    }

    fun applyGirlVoicePreset(preset: String) {
        voiceManager.applyGirlVoicePreset(preset)
        showNotification("Girl Voice style applied")
    }

    fun testGirlVoice(customSample: String? = null) {
        val user = currentUser.value
        val sample = customSample ?: if (user == null) {
            authWelcomePhrases[authWelcomeIndex]
        } else {
            val salutation = com.example.data.security.UserNameHelper.toHindiSalutation(user.callingName, user.title)
            "Welcome back my Boss, $salutation... मेरो मुटु! म हजुरकै प्रिया हूँ, भन्नुहोस् न आज म हजुरको कसरी ख्याल राखूँ?"
        }
        _authGreetingText.value = sample
        _aiState.value = PriyaAiState.SPEAKING
        voiceManager.speak(sample) {
            _aiState.value = idleOrListeningState()
        }
    }

    // --- ELEVENLABS AI VOICE CONFIGURATION ---
    fun updateElevenLabsConfig(
        apiKey: String,
        voiceId: String,
        modelId: String,
        enabled: Boolean,
        stability: Float = elevenLabsStability.value,
        similarity: Float = elevenLabsSimilarity.value
    ) {
        voiceManager.updateElevenLabsConfig(apiKey, voiceId, modelId, enabled, stability, similarity)
        showNotification(
            if (enabled && apiKey.isNotBlank()) "ElevenLabs Voice Activated (Active)"
            else if (!enabled) "ElevenLabs disabled, Device Native Voice active"
            else "ElevenLabs settings saved"
        )
    }

    fun toggleElevenLabs(enabled: Boolean) {
        voiceManager.toggleElevenLabs(enabled)
        showNotification(if (enabled) "ElevenLabs Voice Activated" else "Device Native Voice Activated")
    }

    suspend fun testElevenLabsVoice(
        key: String,
        voiceId: String,
        model: String
    ): Pair<Boolean, String> {
        return voiceManager.testElevenLabsVoice(key, voiceId, model)
    }

    fun selectNeuralVoiceProfile(profile: com.example.voice.NeuralVoiceProfile) {
        voiceManager.selectVoiceProfile(profile)
        showNotification("🌸 Voice set to ${profile.name}")
    }

    fun previewVoiceProfile(profile: com.example.voice.NeuralVoiceProfile, customText: String? = null) {
        voiceManager.previewVoiceProfile(profile, customText)
    }

    fun updatePersonalityConfig(config: PersonalityConfig) {
        aiProviderManager.updatePersonality(config)
        showNotification("Personality mode: ${config.mode}")
    }

    suspend fun testProviderConnection(id: String): Pair<Boolean, String> {
        return aiProviderManager.testConnection(id)
    }

    fun setPrimaryProvider(id: String) {
        aiProviderManager.setPrimaryProvider(id)
        showNotification("Primary AI Model updated")
    }

    fun setFallbackProvider(id: String) {
        aiProviderManager.setFallbackProvider(id)
        showNotification("Fallback AI Model updated")
    }

    // Daily 5 Notifications
    val dailyNotificationManager = app.dailyNotificationManager
    private val _isDailyNotificationsEnabled = MutableStateFlow(dailyNotificationManager.isDailyNotificationsEnabled())
    val isDailyNotificationsEnabled: StateFlow<Boolean> = _isDailyNotificationsEnabled

    fun setDailyNotificationsEnabled(enabled: Boolean) {
        dailyNotificationManager.setDailyNotificationsEnabled(enabled)
        _isDailyNotificationsEnabled.value = enabled
        showNotification(if (enabled) "Daily proactive notifications enabled." else "Daily notifications disabled.")
    }

    fun triggerTestDailyNotification() {
        val slot = dailyNotificationManager.sendTestNotification()
        showNotification("Test notification sent: ${slot.emoji} ${slot.slotNameEnglish}")
    }

    fun runJarvisProtocol(type: com.example.jarvis.JarvisProtocolType) {
        val exec = jarvisProtocolManager.executeProtocol(type)
        _lastProtocolExecution.value = exec
        _voiceResponseText.value = exec.spokenResponse
        voiceManager.speak(exec.spokenResponse)
        showNotification("${type.emoji} ${type.protocolNameEnglish} Activated")
    }

    fun toggleFlashlight(forceState: Boolean? = null) {
        val res = jarvisProtocolManager.toggleFlashlight(forceState)
        _isFlashlightOn.value = jarvisProtocolManager.isFlashlightOn()
        showNotification(res.second)
    }

    fun sendJarvisWhatsApp(contact: String, message: String) {
        val res = jarvisMessagingManager.sendWhatsAppMessage(contact, message)
        showNotification(res.second)
    }

    fun showToast(msg: String) {
        showNotification(msg)
    }

    private fun showNotification(msg: String) {
        _systemNotification.value = msg
        viewModelScope.launch {
            delay(3000)
            if (_systemNotification.value == msg) {
                _systemNotification.value = null
            }
        }
    }

    fun clearNotification() {
        _systemNotification.value = null
    }

    override fun onCleared() {
        super.onCleared()
        voiceManager.destroy()
    }
}

class PriyaViewModelFactory(private val application: PriyaApplication) : ViewModelProvider.Factory {
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(PriyaViewModel::class.java)) {
            @Suppress("UNCHECKED_CAST")
            return PriyaViewModel(application) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class")
    }
}
