package com.allvens.p90xtracker.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "settings")

class SettingsManager(private val context: Context) {
    
    companion object {
        private val VIDEO_FOLDER_PATH = stringPreferencesKey("video_folder_path")
        private val IS_DARK_MODE = booleanPreferencesKey("is_dark_mode")
        private val BACKUP_FOLDER_URI = stringPreferencesKey("backup_folder_uri")
        private val HAS_CREATED_BACKUP = booleanPreferencesKey("has_created_backup")
        private val DISMISS_BACKUP_WARNING = booleanPreferencesKey("dismiss_backup_warning")
    }
    
    val videoFolderPath: Flow<String> = context.dataStore.data.map { prefs ->
        prefs[VIDEO_FOLDER_PATH] ?: ""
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
    
    suspend fun setVideoFolderPath(path: String) {
        context.dataStore.edit { prefs ->
            prefs[VIDEO_FOLDER_PATH] = path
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
}
