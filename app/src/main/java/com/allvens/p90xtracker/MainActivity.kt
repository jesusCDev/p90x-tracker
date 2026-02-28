package com.allvens.p90xtracker

import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.navigation.compose.rememberNavController
import com.allvens.p90xtracker.data.BackupManager
import com.allvens.p90xtracker.data.SettingsManager
import com.allvens.p90xtracker.data.database.AppDatabase
import com.allvens.p90xtracker.data.repository.WorkoutRepository
import com.allvens.p90xtracker.navigation.AppNavigation
import com.allvens.p90xtracker.ui.theme.P90XTrackerTheme
import com.allvens.p90xtracker.widget.WidgetUpdater
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val database = AppDatabase.getDatabase(applicationContext)
        val settingsManager = SettingsManager(applicationContext)
        val backupManager = BackupManager(applicationContext, database, settingsManager)
        val repository = WorkoutRepository(
            userPlanDao = database.userPlanDao(),
            dayProgressDao = database.dayProgressDao(),
            backupManager = backupManager
        )

        setContent {
            // Collect dark mode preference
            val darkModePref by settingsManager.isDarkMode.collectAsState(initial = null)
            val systemDarkTheme = isSystemInDarkTheme()
            val isDarkTheme = darkModePref ?: systemDarkTheme
            
            P90XTrackerTheme(darkTheme = isDarkTheme) {
                val navController = rememberNavController()
                val scope = rememberCoroutineScope()

                var hasActivePlan by remember { mutableStateOf<Boolean?>(null) }
                var showRestorePrompt by remember { mutableStateOf(false) }
                var availableBackups by remember { mutableStateOf<List<BackupManager.BackupFile>>(emptyList()) }

                // Refresh widget + check if user has an active plan
                LaunchedEffect(Unit) {
                    scope.launch {
                        WidgetUpdater.requestUpdate(applicationContext)
                        val plan = repository.getActivePlanOnce()
                        hasActivePlan = plan != null
                        
                        // If no active plan, check for backups
                        if (plan == null) {
                            val backupFolderUri = settingsManager.backupFolderUri.first()
                            if (backupFolderUri != null) {
                                try {
                                    val backups = backupManager.listBackups(Uri.parse(backupFolderUri))
                                    if (backups.isNotEmpty()) {
                                        availableBackups = backups
                                        showRestorePrompt = true
                                    }
                                } catch (e: Exception) {
                                    e.printStackTrace()
                                }
                            }
                        }
                    }
                }

                Surface(modifier = Modifier.fillMaxSize()) {
                    // Show loading or navigation based on plan state
                    hasActivePlan?.let { hasPlan ->
                        AppNavigation(
                            navController = navController,
                            repository = repository,
                            settingsManager = settingsManager,
                            hasActivePlan = hasPlan
                        )
                    } ?: Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator()
                    }
                    
                    // Restore backup prompt dialog
                    if (showRestorePrompt) {
                        AlertDialog(
                            onDismissRequest = { showRestorePrompt = false },
                            title = { Text("Restore Backup?") },
                            text = {
                                Text(
                                    "Found ${availableBackups.size} backup${if (availableBackups.size > 1) "s" else ""}. " +
                                    "Would you like to restore your previous workout data?"
                                )
                            },
                            confirmButton = {
                                Button(
                                    onClick = {
                                        scope.launch {
                                            val latestBackup = availableBackups.firstOrNull()
                                            if (latestBackup != null) {
                                                val success = backupManager.importBackup(latestBackup.uri)
                                                if (success) {
                                                    // Reload the plan
                                                    val plan = repository.getActivePlanOnce()
                                                    hasActivePlan = plan != null
                                                }
                                            }
                                            showRestorePrompt = false
                                        }
                                    }
                                ) {
                                    Text("RESTORE")
                                }
                            },
                            dismissButton = {
                                TextButton(onClick = { showRestorePrompt = false }) {
                                    Text("NOT NOW")
                                }
                            }
                        )
                    }
                }
            }
        }
    }
}
