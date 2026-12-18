package com.example.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.example.PriyaApplication

class DailyNotificationReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action
        if (action == DailyNotificationManager.ACTION_FIRE_DAILY_NOTIFICATION) {
            val slotId = intent.getIntExtra(DailyNotificationManager.EXTRA_SLOT_ID, -1)
            Log.d(TAG, "Received daily notification alarm for slot ID: $slotId")

            val app = context.applicationContext as? PriyaApplication
            val manager = app?.dailyNotificationManager
                ?: DailyNotificationManager(context, com.example.data.security.SecureStorageManager(context))

            val slot = NotificationSlot.fromId(slotId)
            if (slot != null && manager.isDailyNotificationsEnabled()) {
                // Show notification for this slot
                manager.showNotificationForSlot(slot)

                // Reschedule for next day
                manager.scheduleNotificationForSlot(slot)
            } else {
                Log.d(TAG, "Slot not found or notifications disabled. Slot: $slot")
            }
        }
    }

    companion object {
        private const val TAG = "DailyNotifReceiver"
    }
}
