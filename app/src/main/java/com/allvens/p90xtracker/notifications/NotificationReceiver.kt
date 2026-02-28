package com.allvens.p90xtracker.notifications

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import com.allvens.p90xtracker.MainActivity
import com.allvens.p90xtracker.R
import java.util.Calendar

class NotificationReceiver : BroadcastReceiver() {

    companion object {
        const val CHANNEL_ID = "p90x_workout_reminder"
        const val NOTIFICATION_ID = 1001
        const val ACTION_TEST = "com.allvens.p90xtracker.TEST_NOTIFICATION"
    }

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == ACTION_TEST) {
            showNotification(context)
            return
        }

        // Handle device reboot — reschedule the alarm
        if (intent.action == Intent.ACTION_BOOT_COMPLETED) {
            val prefs = context.getSharedPreferences("notification_prefs", Context.MODE_PRIVATE)
            val savedHour = prefs.getInt("notification_hour", 8)
            val savedMinute = prefs.getInt("notification_minute", 0)
            WorkoutNotificationManager(context).scheduleNotification(savedHour, savedMinute)
            return
        }

        // Scheduled alarm — verify the current hour matches the saved hour (24-hour)
        val prefs = context.getSharedPreferences("notification_prefs", Context.MODE_PRIVATE)
        val savedHour = prefs.getInt("notification_hour", 8)
        val savedMinute = prefs.getInt("notification_minute", 0)

        val now = Calendar.getInstance()
        val currentHour = now.get(Calendar.HOUR_OF_DAY)
        val currentMinute = now.get(Calendar.MINUTE)

        // Allow a 5-minute window for inexact alarms
        if (currentHour == savedHour && kotlin.math.abs(currentMinute - savedMinute) <= 5) {
            // Check if today's day-of-week is enabled
            if (isDayEnabled(context)) {
                showNotification(context)
            }
        }

        // Reschedule for tomorrow
        WorkoutNotificationManager(context).scheduleNotification(savedHour, savedMinute)
    }

    private fun isDayEnabled(context: Context): Boolean {
        val prefs = context.getSharedPreferences("notification_prefs", Context.MODE_PRIVATE)
        val daysCsv = prefs.getString("notification_days", "1,1,1,1,1,1,1") ?: "1,1,1,1,1,1,1"
        if (daysCsv == "-1") return false

        val days = daysCsv.split(",").map { it.trim() == "1" }
        // Calendar.DAY_OF_WEEK: Sunday=1 ... Saturday=7, map to index 0..6
        val dayIndex = Calendar.getInstance().get(Calendar.DAY_OF_WEEK) - 1
        return dayIndex in days.indices && days[dayIndex]
    }

    private fun showNotification(context: Context) {
        val notificationManager =
            context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        // Create channel (required API 26+)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Workout Reminders",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Daily P90X workout reminders"
            }
            notificationManager.createNotificationChannel(channel)
        }

        val launchIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            context, 0, launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("Time to Work Out!")
            .setContentText("Your P90X workout is waiting. Let's crush it!")
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .build()

        notificationManager.notify(NOTIFICATION_ID, notification)
    }
}
