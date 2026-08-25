package com.allvens.p90xtracker.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * Fires the daily workout reminder. Not exported - only reachable through the app's own
 * AlarmManager PendingIntent. BOOT_COMPLETED is handled by [BootReceiver].
 */
class NotificationReceiver : BroadcastReceiver() {

    companion object {
        const val CHANNEL_ID = "p90x_workout_reminder"
        const val NOTIFICATION_ID = 1001

        const val PREFS = "notification_prefs"
        const val KEY_HOUR = "notification_hour"
        const val KEY_MINUTE = "notification_minute"
        const val KEY_DAYS = "notification_days"
        const val KEY_NEXT_TRIGGER = "next_trigger_epoch_millis"
        private const val KEY_LAST_NOTIFIED = "last_notified_date"

        const val ALL_DAYS = "1,1,1,1,1,1,1"
        const val NO_DAYS = "-1"
    }

    override fun onReceive(context: Context, intent: Intent) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val savedHour = prefs.getInt(KEY_HOUR, 8)
        val savedMinute = prefs.getInt(KEY_MINUTE, 0)

        // Attribute the reminder to the day it was SCHEDULED for, not the day it was delivered.
        // Without the exact-alarm permission a 23:xx alarm can land after midnight, which would
        // otherwise check the wrong day-of-week and stamp the wrong date as notified.
        val scheduledFor = prefs.getLong(KEY_NEXT_TRIGGER, 0L)
            .takeIf { it > 0L }
            ?.let { Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault()).toLocalDate() }
            ?: LocalDate.now()

        // This used to require the wall clock to be within 5 minutes of the scheduled time.
        // Without the exact-alarm permission (the default on Android 12+) the alarm drifts past
        // that window and the reminder was silently dropped. Trust the alarm, and guard against
        // a duplicate post for the same scheduled day instead.
        if (prefs.getString(KEY_LAST_NOTIFIED, null) != scheduledFor.toString() &&
            isDayEnabled(prefs, scheduledFor)
        ) {
            prefs.edit().putString(KEY_LAST_NOTIFIED, scheduledFor.toString()).apply()
            WorkoutNotificationManager.postWorkoutNotification(context)
        }

        // Reschedule for the next occurrence
        WorkoutNotificationManager(context).scheduleNotification(savedHour, savedMinute)
    }

    private fun isDayEnabled(prefs: SharedPreferences, date: LocalDate): Boolean {
        val daysCsv = prefs.getString(KEY_DAYS, ALL_DAYS) ?: ALL_DAYS
        if (daysCsv == NO_DAYS) return false

        val days = daysCsv.split(",").map { it.trim() == "1" }
        // Index 0 = Sunday .. 6 = Saturday, matching SettingsManager's CSV order.
        val dayIndex = date.dayOfWeek.value % 7
        // Default false: a truncated or malformed CSV must not silently enable extra days.
        return days.getOrElse(dayIndex) { false }
    }
}
