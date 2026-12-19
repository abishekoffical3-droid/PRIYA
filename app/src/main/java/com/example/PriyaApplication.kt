package com.example

import android.app.Application
import com.example.actions.ActionManager
import com.example.ai.AIProviderManager
import com.example.background.BackgroundAssistantManager
import com.example.data.local.PriyaDatabase
import com.example.data.repository.PriyaRepository
import com.example.data.security.AuthenticationManager
import com.example.data.security.GoogleSignInHelper
import com.example.data.security.SecureStorageManager
import com.example.diagnostics.DiagnosticsManager
import com.example.voice.VoiceManager

class PriyaApplication : Application() {

    lateinit var database: PriyaDatabase
        private set
    lateinit var repository: PriyaRepository
        private set
    lateinit var secureStorage: SecureStorageManager
        private set
    lateinit var authManager: AuthenticationManager
        private set
    lateinit var googleSignInHelper: GoogleSignInHelper
        private set
    lateinit var aiProviderManager: AIProviderManager
        private set
    lateinit var voiceManager: VoiceManager
        private set
    lateinit var actionManager: ActionManager
        private set
    lateinit var backgroundManager: BackgroundAssistantManager
        private set
    lateinit var diagnosticsManager: DiagnosticsManager
        private set
    lateinit var dailyNotificationManager: com.example.notifications.DailyNotificationManager
        private set
    lateinit var jarvisProtocolManager: com.example.jarvis.JarvisProtocolManager
        private set
    lateinit var jarvisMessagingManager: com.example.jarvis.JarvisMessagingManager
        private set
    lateinit var jarvisEmergencyManager: com.example.jarvis.JarvisEmergencyManager
        private set
    lateinit var jarvisBatteryAnnouncer: com.example.jarvis.JarvisBatteryAnnouncer
        private set
    lateinit var jarvisAlarmTimerManager: com.example.jarvis.JarvisAlarmTimerManager
        private set
    lateinit var jarvisHandsFreeSensorEngine: com.example.jarvis.JarvisHandsFreeSensorEngine
        private set
    lateinit var jarvisCallAnnouncerManager: com.example.jarvis.JarvisCallAnnouncerManager
        private set
    lateinit var jarvisSentryManager: com.example.jarvis.JarvisSentryManager
        private set
    lateinit var jarvisClapFinderManager: com.example.jarvis.JarvisClapFinderManager
        private set
    lateinit var jarvisVisionManager: com.example.jarvis.JarvisVisionManager
        private set
    lateinit var jarvisAntiTheftManager: com.example.jarvis.JarvisAntiTheftManager
        private set
    lateinit var nepaliCompanionManager: com.example.nepali.NepaliCompanionManager
        private set
    lateinit var mobileAuthorizationManager: com.example.authorization.MobileAuthorizationManager
        private set
    lateinit var personalVoiceRecognitionManager: com.example.security.PersonalVoiceRecognitionManager
        private set
    lateinit var developerVipManager: com.example.developer.DeveloperVipManager
        private set
    lateinit var developerCodingAssistant: com.example.developer.DeveloperCodingAssistant
        private set

    override fun onCreate() {
        super.onCreate()
        instance = this

        try {
            if (com.google.firebase.FirebaseApp.getApps(this).isEmpty()) {
                com.google.firebase.FirebaseApp.initializeApp(this)
            }
        } catch (_: Exception) {}

        try {
            com.example.config.DeveloperIdentityConfig.ensurePersisted(this)
        } catch (_: Exception) {}
        database = PriyaDatabase.getDatabase(this)
        repository = PriyaRepository(database.priyaDao(), this)
        secureStorage = SecureStorageManager(this)
        authManager = AuthenticationManager(this, secureStorage)
        googleSignInHelper = GoogleSignInHelper(this, secureStorage)
        aiProviderManager = AIProviderManager(secureStorage, this)
        voiceManager = VoiceManager(this, secureStorage)
        actionManager = ActionManager(this)
        backgroundManager = BackgroundAssistantManager(this, secureStorage)
        diagnosticsManager = DiagnosticsManager(this)
        dailyNotificationManager = com.example.notifications.DailyNotificationManager(this, secureStorage)
        try {
            dailyNotificationManager.scheduleAllDailyNotifications()
        } catch (_: Exception) {}
        jarvisProtocolManager = com.example.jarvis.JarvisProtocolManager(this, actionManager, secureStorage)
        jarvisMessagingManager = com.example.jarvis.JarvisMessagingManager(this, actionManager.contactCallManager)
        jarvisEmergencyManager = com.example.jarvis.JarvisEmergencyManager(this, com.example.jarvis.JarvisAudioEffects, jarvisProtocolManager)
        jarvisBatteryAnnouncer = com.example.jarvis.JarvisBatteryAnnouncer(this, voiceManager, com.example.jarvis.JarvisAudioEffects)
        try {
            jarvisBatteryAnnouncer.startListening()
        } catch (_: Exception) {}
        jarvisAlarmTimerManager = com.example.jarvis.JarvisAlarmTimerManager(this, com.example.jarvis.JarvisAudioEffects)
        jarvisHandsFreeSensorEngine = com.example.jarvis.JarvisHandsFreeSensorEngine(this)
        jarvisCallAnnouncerManager = com.example.jarvis.JarvisCallAnnouncerManager(this)
        jarvisSentryManager = com.example.jarvis.JarvisSentryManager(this)
        jarvisClapFinderManager = com.example.jarvis.JarvisClapFinderManager(this)
        jarvisVisionManager = com.example.jarvis.JarvisVisionManager(this, aiProviderManager)
        jarvisAntiTheftManager = com.example.jarvis.JarvisAntiTheftManager(this, voiceManager, jarvisSentryManager)
        nepaliCompanionManager = com.example.nepali.NepaliCompanionManager(this, voiceManager)
        mobileAuthorizationManager = com.example.authorization.MobileAuthorizationManager(this, secureStorage)
        personalVoiceRecognitionManager = com.example.security.PersonalVoiceRecognitionManager(this, secureStorage)
        developerVipManager = com.example.developer.DeveloperVipManager(this, secureStorage, personalVoiceRecognitionManager)
        developerCodingAssistant = com.example.developer.DeveloperCodingAssistant(aiProviderManager, secureStorage, developerVipManager)
    }

    companion object {
        lateinit var instance: PriyaApplication
            private set
    }
}
