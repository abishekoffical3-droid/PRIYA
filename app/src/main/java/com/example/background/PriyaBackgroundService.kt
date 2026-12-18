package com.example.background

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.widget.Toast
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.PriyaApplication
import com.example.accessibility.PriyaAccessibilityService

import android.Manifest
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import androidx.core.content.ContextCompat

class PriyaBackgroundService : Service() {

    companion object {
        const val CHANNEL_ID = "priya_background_channel"
        const val NOTIFICATION_ID = 2026
        const val ACTION_START = "com.example.action.START_PRIYA_BG"
        const val ACTION_STOP = "com.example.action.STOP_PRIYA_BG"
        const val ACTION_START_MIC_SESSION = "com.example.action.START_MIC_SESSION"
        const val ACTION_STOP_MIC_SESSION = "com.example.action.STOP_MIC_SESSION"
        const val ACTION_TRIGGER_VOICE = "com.example.action.TRIGGER_VOICE"
        const val ACTION_READ_SCREEN = "com.example.action.READ_SCREEN"
        const val ACTION_GO_HOME = "com.example.action.GO_HOME"
        const val EXTRA_START_VOICE = "EXTRA_START_VOICE"

        var isRunning = false
            private set
        var isMicForegroundActive = false
            private set
    }

    private val mainHandler = Handler(Looper.getMainLooper())
    private var wakeLock: PowerManager.WakeLock? = null
    private var lastScreenReading: String? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        acquireWakeLock()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action

        when (action) {
            ACTION_STOP -> {
                if (!isRunning) {
                    startStandbyForeground()
                }
                isMicForegroundActive = false
                try {
                    stopForeground(STOP_FOREGROUND_REMOVE)
                } catch (_: Exception) {}
                stopSelf()
                isRunning = false
                return START_NOT_STICKY
            }

            ACTION_START_MIC_SESSION -> {
                promoteToMicrophoneForeground()
            }

            ACTION_STOP_MIC_SESSION -> {
                demoteFromMicrophoneForeground()
            }

            ACTION_TRIGGER_VOICE -> {
                if (!isRunning) startStandbyForeground()
                triggerVoicePrompt()
            }

            ACTION_READ_SCREEN -> {
                if (!isRunning) startStandbyForeground()
                performBackgroundScreenRead()
            }

            ACTION_GO_HOME -> {
                if (!isRunning) startStandbyForeground()
                PriyaAccessibilityService.performHome()
                showToast("Priya: Returning Home")
            }

            else -> {
                // Default / ACTION_START
                startStandbyForeground()
            }
        }

        return START_STICKY
    }

    private fun startStandbyForeground() {
        try {
            val notification = buildNotification("Always Ready • Speak hands-free or read screen")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                startForeground(
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
            isRunning = true
        } catch (e: Exception) {
            e.printStackTrace()
            isRunning = false
            stopSelf()
        }
    }

    private fun promoteToMicrophoneForeground() {
        val hasMicPerm = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasMicPerm) {
            startStandbyForeground()
            return
        }
        try {
            val notification = buildNotification("Microphone Active • Continuous listening (Tap STOP to end)")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                startForeground(
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE or ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
                )
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                startForeground(
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
            isRunning = true
            isMicForegroundActive = true
        } catch (e: Exception) {
            e.printStackTrace()
            startStandbyForeground()
        }
    }

    private fun demoteFromMicrophoneForeground() {
        isMicForegroundActive = false
        startStandbyForeground()
    }

    override fun onDestroy() {
        isRunning = false
        isMicForegroundActive = false
        releaseWakeLock()
        super.onDestroy()
    }

    private fun acquireWakeLock() {
        try {
            val powerManager = getSystemService(Context.POWER_SERVICE) as? PowerManager
            wakeLock = powerManager?.newWakeLock(
                PowerManager.PARTIAL_WAKE_LOCK,
                "PriyaAI:BackgroundStandbyWakeLock"
            )?.apply {
                setReferenceCounted(false)
                acquire(10 * 60 * 1000L) // Safe 10 min cap, re-acquired on interaction
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun releaseWakeLock() {
        try {
            if (wakeLock?.isHeld == true) {
                wakeLock?.release()
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun triggerVoicePrompt() {
        try {
            val openApp = Intent(this, MainActivity::class.java).apply {
                this.action = ACTION_TRIGGER_VOICE
                putExtra(EXTRA_START_VOICE, true)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            }
            startActivity(openApp)
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun performBackgroundScreenRead() {
        mainHandler.post {
            try {
                if (!PriyaAccessibilityService.isAccessibilityEnabled.value) {
                    showToast("Please enable Priya Accessibility in Settings first")
                    val openAccessibility = Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    startActivity(openAccessibility)
                    return@post
                }

                val screenContent = PriyaAccessibilityService.readCurrentScreen()
                lastScreenReading = screenContent

                // Speak out the screen contents
                try {
                    val app = applicationContext as? PriyaApplication
                    val voice = app?.voiceManager
                    val speechText = if (screenContent.isNotBlank()) {
                        "Screen content: " + screenContent.take(240)
                    } else {
                        "No readable text found on screen."
                    }
                    voice?.speak(speechText)
                } catch (e: Exception) {
                    e.printStackTrace()
                }

                // Update notification with latest read content
                val preview = screenContent.take(60)
                updateNotification("Screen read: \"$preview...\"")
                showToast("Priya: Screen read complete")

            } catch (e: Exception) {
                e.printStackTrace()
                showToast("Priya Error: ${e.localizedMessage}")
            }
        }
    }

    private fun showToast(message: String) {
        mainHandler.post {
            Toast.makeText(applicationContext, message, Toast.LENGTH_SHORT).show()
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "PRIYA AI Background Assistant",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Priya is active in background providing hands-free voice and screen actions."
                setShowBadge(false)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            }
            val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            manager.createNotificationChannel(channel)
        }
    }

    private fun updateNotification(statusText: String) {
        try {
            val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            manager.notify(NOTIFICATION_ID, buildNotification(statusText))
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun buildNotification(statusText: String): Notification {
        // 1. Open App Tap
        val openAppIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingOpen = PendingIntent.getActivity(
            this, 0, openAppIntent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        // 2. Action: Speak Now (Mic)
        val voiceIntent = Intent(this, PriyaBackgroundService::class.java).apply {
            action = ACTION_TRIGGER_VOICE
        }
        val pendingVoice = PendingIntent.getService(
            this, 10, voiceIntent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        // 3. Action: Read Screen Now
        val readScreenIntent = Intent(this, PriyaBackgroundService::class.java).apply {
            action = ACTION_READ_SCREEN
        }
        val pendingRead = PendingIntent.getService(
            this, 20, readScreenIntent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        // 4. Action: Home
        val homeIntent = Intent(this, PriyaBackgroundService::class.java).apply {
            action = ACTION_GO_HOME
        }
        val pendingHome = PendingIntent.getService(
            this, 30, homeIntent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        // 5. Action: Stop
        val stopIntent = Intent(this, PriyaBackgroundService::class.java).apply {
            action = ACTION_STOP
        }
        val pendingStop = PendingIntent.getService(
            this, 40, stopIntent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("PRIYA AI • Background Assistant Active")
            .setContentText(statusText)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentIntent(pendingOpen)
            .addAction(android.R.drawable.ic_btn_speak_now, "🎤 Speak Hands-Free", pendingVoice)
            .addAction(android.R.drawable.ic_menu_view, "👁️ Read Screen", pendingRead)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Stop", pendingStop)
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .build()
    }
}
