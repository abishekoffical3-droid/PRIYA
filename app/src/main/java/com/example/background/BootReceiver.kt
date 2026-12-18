package com.example.background

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.PowerManager
import com.example.PriyaApplication

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action
        if (action == Intent.ACTION_BOOT_COMPLETED ||
            action == Intent.ACTION_MY_PACKAGE_REPLACED ||
            action == "android.intent.action.QUICKBOOT_POWERON"
        ) {
            try {
                val app = context.applicationContext as? PriyaApplication
                val isBgEnabled = app?.secureStorage?.getBoolean("priya_bg_service_enabled", true) ?: true
                val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
                val canStartFgsOnBoot = Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
                    (pm?.isIgnoringBatteryOptimizations(context.packageName) == true)

                if (isBgEnabled && canStartFgsOnBoot) {
                    val serviceIntent = Intent(context, PriyaBackgroundService::class.java).apply {
                        this.action = PriyaBackgroundService.ACTION_START
                    }
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        context.startForegroundService(serviceIntent)
                    } else {
                        context.startService(serviceIntent)
                    }
                }

                // Reschedule PRIYA AI's 5 daily companion notifications
                val notifManager = app?.dailyNotificationManager
                    ?: com.example.notifications.DailyNotificationManager(
                        context,
                        com.example.data.security.SecureStorageManager(context)
                    )
                notifManager.scheduleAllDailyNotifications()
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }
}
