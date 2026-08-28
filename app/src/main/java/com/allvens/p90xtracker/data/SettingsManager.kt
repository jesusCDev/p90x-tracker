package com.allvens.p90xtracker.data

import android.content.Context
import android.net.Uri
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.allvens.p90xtracker.notifications.NotificationReceiver
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "settings")

class SettingsManager(private val context: Context) {
    
    companion object {
        private val VIDEO_FOLDER_URI = stringPreferencesKey("video_folder_uri")
        // Typed filesystem path from before the folder picker. Never usable again.
        private val LEGACY_VIDEO_FOLDER_PATH = stringPreferencesKey("video_folder_path")
        private val IS_DARK_MODE = booleanPreferencesKey("is_dark_mode")
        private val BACKUP_FOLDER_URI = stringPreferencesKey("backup_folder_uri")
        private val HAS_CREATED_BACKUP = booleanPreferencesKey("has_created_backup")
        private val DISMISS_BACKUP_WARNING = booleanPreferencesKey("dismiss_backup_warning")
        private val NOTIFICATIONS_ENABLED = booleanPreferencesKey("notifications_enabled")
        private val NOTIFICATION_HOUR = intPreferencesKey("notification_hour")
        private val NOTIFICATION_MINUTE = intPreferencesKey("notification_minute")
        private val NOTIFICATION_DAYS = stringPreferencesKey("notification_days")
    }
    
    /** Tree URI from the system folder picker, or null when no usable folder is set. */
    val videoFolderUri: Flow<Uri?> = context.dataStore.data.map { prefs ->
        prefs[VIDEO_FOLDER_URI]?.takeIf { it.startsWith("content://") }?.let(Uri::parse)
    }
    
    // null = system default, true = dark, false = light
    val isDarkMode: Flow<Boolean?> = context.dataStore.data.map { prefs ->
        if (prefs.contains(IS_DARK_MODE)) prefs[IS_DARK_MODE] else null
    }
    
    val backupFolderUri: Flow<String?> = context.dataStore.data.map { prefs ->
        prefs[BACKUP_FOLDER_URI]
    }
    
    val hasCreatedBackup: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[HAS_CREATED_BACKUP] ?: false
    }
    
    val dismissBackupWarning: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[DISMISS_BACKUP_WARNING] ?: false
    }

    val notificationsEnabled: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[NOTIFICATIONS_ENABLED] ?: false
    }

    val notificationHour: Flow<Int> = context.dataStore.data.map { prefs ->
        prefs[NOTIFICATION_HOUR] ?: 8
    }

    val notificationMinute: Flow<Int> = context.dataStore.data.map { prefs ->
        prefs[NOTIFICATION_MINUTE] ?: 0
    }

    // CSV format: "1,1,1,1,1,1,1" = all days enabled (index 0=Sunday, 6=Saturday), "-1" = disabled
    val notificationDays: Flow<List<Boolean>> = context.dataStore.data.map { prefs ->
        val csv = prefs[NOTIFICATION_DAYS] ?: NotificationReceiver.ALL_DAYS
        if (csv == NotificationReceiver.NO_DAYS) List(7) { false }
        else List(7) { i -> csv.split(",").getOrNull(i)?.trim() == "1" }
    }
    
    suspend fun setVideoFolderUri(uri: Uri?) {
        context.dataStore.edit { prefs ->
            if (uri == null) prefs.remove(VIDEO_FOLDER_URI) else prefs[VIDEO_FOLDER_URI] = uri.toString()
            prefs.remove(LEGACY_VIDEO_FOLDER_PATH)
        }
    }
    
    suspend fun setDarkMode(isDark: Boolean?) {
        context.dataStore.edit { prefs ->
            if (isDark == null) {
                prefs.remove(IS_DARK_MODE)
            } else {
                prefs[IS_DARK_MODE] = isDark
            }
        }
    }
    
    suspend fun setBackupFolderUri(uri: String?) {
        context.dataStore.edit { prefs ->
            if (uri == null) {
                prefs.remove(BACKUP_FOLDER_URI)
            } else {
                prefs[BACKUP_FOLDER_URI] = uri
            }
        }
    }
    
    suspend fun setHasCreatedBackup(hasBackup: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[HAS_CREATED_BACKUP] = hasBackup
        }
    }
    
    suspend fun setDismissBackupWarning(dismiss: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[DISMISS_BACKUP_WARNING] = dismiss
        }
    }

    suspend fun setNotificationsEnabled(enabled: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[NOTIFICATIONS_ENABLED] = enabled
        }
    }

    suspend fun setNotificationTime(hour: Int, minute: Int) {
        context.dataStore.edit { prefs ->
            prefs[NOTIFICATION_HOUR] = hour
            prefs[NOTIFICATION_MINUTE] = minute
        }
    }

    suspend fun setNotificationDays(days: List<Boolean>) {
        val csv = if (days.none { it }) NotificationReceiver.NO_DAYS
        else days.joinToString(",") { if (it) "1" else "0" }

        context.dataStore.edit { prefs ->
            prefs[NOTIFICATION_DAYS] = csv
        }

        // Mirror to SharedPreferences so the BroadcastReceiver can read synchronously
        context.getSharedPreferences(NotificationReceiver.PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(NotificationReceiver.KEY_DAYS, csv)
            .apply()
    }
}
