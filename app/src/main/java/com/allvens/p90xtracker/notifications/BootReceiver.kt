package com.allvens.p90xtracker.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * Re-arms the daily alarm after a reboot.
 *
 * Split out from [NotificationReceiver] so only this component has to be exported. Receiving
 * BOOT_COMPLETED requires `exported="true"`, and an exported alarm receiver would let any app
 * broadcast to it - posting the reminder early, burning that day's dedupe marker, and
 * suppressing the real one.
 *
 * Ships disabled; [WorkoutNotificationManager] enables it when reminders are turned on.
 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return

        val prefs = context.getSharedPreferences(NotificationReceiver.PREFS, Context.MODE_PRIVATE)
        WorkoutNotificationManager(context).scheduleNotification(
            prefs.getInt(NotificationReceiver.KEY_HOUR, 8),
            prefs.getInt(NotificationReceiver.KEY_MINUTE, 0)
        )
    }
}
