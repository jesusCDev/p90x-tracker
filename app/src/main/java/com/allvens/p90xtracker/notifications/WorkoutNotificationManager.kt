package com.allvens.p90xtracker.notifications

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.app.NotificationCompat
import com.allvens.p90xtracker.MainActivity
import com.allvens.p90xtracker.R
import java.util.Calendar

class WorkoutNotificationManager(private val context: Context) {

    private val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager

    /** True when the OS will honour an exact alarm. False means reminders may drift. */
    fun canScheduleExactAlarms(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarmManager.canScheduleExactAlarms()

    /** Settings screen for granting "Alarms & reminders". */
    fun exactAlarmSettingsIntent(): Intent? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            Intent(
                Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                Uri.fromParts("package", context.packageName, null)
            )
        } else null

    fun scheduleNotification(hour: Int, minute: Int) {
        val pendingIntent = alarmPendingIntent()

        val calendar = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)

            // If the time has already passed today, schedule for tomorrow. `!after` rather than
            // `before`: the receiver reschedules from inside its own alarm, so an exact-equal
            // timestamp would otherwise re-arm for the instant that just fired.
            if (!after(Calendar.getInstance())) {
                add(Calendar.DAY_OF_YEAR, 1)
            }
        }

        if (canScheduleExactAlarms()) {
            alarmManager.setExactAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP,
                calendar.timeInMillis,
                pendingIntent
            )
        } else {
            // No exact-alarm permission: this can drift by several minutes. The receiver no
            // longer gates on the wall clock, so a late delivery still posts the reminder.
            alarmManager.setAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP,
                calendar.timeInMillis,
                pendingIntent
            )
        }

        // The receiver runs without a coroutine scope, so it reads the schedule from
        // SharedPreferences rather than DataStore.
        prefs().edit()
            .putInt(NotificationReceiver.KEY_HOUR, hour)
            .putInt(NotificationReceiver.KEY_MINUTE, minute)
            // The receiver attributes the reminder to this date, not to when it was delivered.
            .putLong(NotificationReceiver.KEY_NEXT_TRIGGER, calendar.timeInMillis)
            .apply()

        setReceiverEnabled(true)
    }

    fun cancelNotification() {
        alarmManager.cancel(alarmPendingIntent())
        setReceiverEnabled(false)
    }

    private fun alarmPendingIntent(): PendingIntent = PendingIntent.getBroadcast(
        context,
        0,
        Intent(context, NotificationReceiver::class.java),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )

    /**
     * The boot receiver ships disabled so BOOT_COMPLETED is not delivered to users who never
     * turned reminders on.
     */
    private fun setReceiverEnabled(enabled: Boolean) {
        context.packageManager.setComponentEnabledSetting(
            ComponentName(context, BootReceiver::class.java),
            if (enabled) PackageManager.COMPONENT_ENABLED_STATE_ENABLED
            else PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
            PackageManager.DONT_KILL_APP
        )
    }

    /** Posts a notification immediately - no AlarmManager. Used by the test button in Settings. */
    fun sendTestNotification() = postWorkoutNotification(context)

    private fun prefs() =
        context.getSharedPreferences(NotificationReceiver.PREFS, Context.MODE_PRIVATE)

    companion object {
        fun postWorkoutNotification(context: Context) {
            val notificationManager =
                context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

            notificationManager.createNotificationChannel(
                NotificationChannel(
                    NotificationReceiver.CHANNEL_ID,
                    "Workout Reminders",
                    NotificationManager.IMPORTANCE_DEFAULT
                ).apply { description = "Daily P90X workout reminders" }
            )

            val launchIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val pendingIntent = PendingIntent.getActivity(
                context, 0, launchIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val notification = NotificationCompat.Builder(context, NotificationReceiver.CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_launcher_foreground)
                .setContentTitle("Time to Work Out!")
                .setContentText("Your P90X workout is waiting. Let's crush it!")
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .setContentIntent(pendingIntent)
                .setAutoCancel(true)
                .build()

            notificationManager.notify(NotificationReceiver.NOTIFICATION_ID, notification)
        }
    }
}
