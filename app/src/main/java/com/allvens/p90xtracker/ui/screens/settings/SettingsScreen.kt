package com.allvens.p90xtracker.ui.screens.settings

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.DocumentsContract
import android.text.format.DateFormat
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.InsertDriveFile
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.allvens.p90xtracker.data.BackupManager
import com.allvens.p90xtracker.data.SettingsManager
import com.allvens.p90xtracker.data.database.AppDatabase
import com.allvens.p90xtracker.data.model.DayStatus
import com.allvens.p90xtracker.data.model.PlanSchedules
import com.allvens.p90xtracker.data.model.PlanType
import com.allvens.p90xtracker.data.model.WorkoutData
import com.allvens.p90xtracker.data.repository.WorkoutRepository
import com.allvens.p90xtracker.notifications.WorkoutNotificationManager
import com.allvens.p90xtracker.ui.theme.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Date

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    settingsManager: SettingsManager,
    repository: WorkoutRepository,
    onBack: () -> Unit,
    onChangePlan: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val videoPath by settingsManager.videoFolderPath.collectAsState(initial = "")
    var editingPath by remember { mutableStateOf(false) }
    var tempPath by remember(videoPath) { mutableStateOf(videoPath) }
    
    // Theme settings
    val darkModePref by settingsManager.isDarkMode.collectAsState(initial = null)
    val systemDarkTheme = isSystemInDarkTheme()
    val isCurrentlyDark = darkModePref ?: systemDarkTheme
    
    val userPlan by repository.getActivePlan().collectAsState(initial = null)
    // Not inside a `userPlan?.let { }` - alternating collectAsState / remember at the same slot
    // corrupts the composition when userPlan flips null -> non-null.
    val collectedProgress by remember(userPlan?.planType) {
        userPlan?.planType?.let(repository::getAllProgress) ?: flowOf(emptyList())
    }.collectAsState(initial = emptyList())
    // collectAsState holds the previous flow's last value until the new one emits.
    val allProgress = collectedProgress.filter { it.planType == userPlan?.planType }
    
    var showResetDialog by remember { mutableStateOf(false) }
    var showVideoScanResult by remember { mutableStateOf<VideoScanResult?>(null) }
    
    // Backup/Restore state
    val database = remember { AppDatabase.getDatabase(context) }
    val backupManager = remember { BackupManager(context, database, settingsManager) }
    val backupFolderUri by settingsManager.backupFolderUri.collectAsState(initial = null)
    var showRestoreDialog by remember { mutableStateOf(false) }
    var showBackupResultDialog by remember { mutableStateOf<BackupResult?>(null) }
    var isCreatingBackup by remember { mutableStateOf(false) }
    
    // Notification state
    val notificationManager = remember { WorkoutNotificationManager(context) }
    val notificationsEnabled by settingsManager.notificationsEnabled.collectAsState(initial = false)
    val notificationHour by settingsManager.notificationHour.collectAsState(initial = 8)
    val notificationMinute by settingsManager.notificationMinute.collectAsState(initial = 0)
    val notificationDays by settingsManager.notificationDays.collectAsState(initial = List(7) { true })
    var showTimePicker by remember { mutableStateOf(false) }
    var testButtonText by remember { mutableStateOf("TEST") }
    var testButtonEnabled by remember { mutableStateOf(true) }

    // Android 12+ does not grant SCHEDULE_EXACT_ALARM by default. Without it reminders drift,
    // so say so instead of letting them arrive at an unpredictable time.
    val lifecycleOwner = LocalLifecycleOwner.current
    var canScheduleExact by remember { mutableStateOf(notificationManager.canScheduleExactAlarms()) }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                canScheduleExact = notificationManager.canScheduleExactAlarms()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Notification permission handling (Android 13+)
    var hasNotificationPermission by remember {
        mutableStateOf(
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                ContextCompat.checkSelfPermission(
                    context, Manifest.permission.POST_NOTIFICATIONS
                ) == PackageManager.PERMISSION_GRANTED
            } else true
        )
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        hasNotificationPermission = isGranted
        if (isGranted) {
            scope.launch {
                settingsManager.setNotificationsEnabled(true)
                notificationManager.scheduleNotification(notificationHour, notificationMinute)
            }
        } else {
            // Permission denied — revert toggle
            scope.launch { settingsManager.setNotificationsEnabled(false) }
        }
    }

    // Permission handling
    val requiredPermission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        Manifest.permission.READ_MEDIA_VIDEO
    } else {
        Manifest.permission.READ_EXTERNAL_STORAGE
    }
    
    var hasPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, requiredPermission) == PackageManager.PERMISSION_GRANTED
        )
    }
    
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        hasPermission = isGranted
    }
    
    // Backup folder picker - for initial setup or changing folder
    val backupFolderPickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        uri?.let {
            // Take persistent permission
            val takeFlags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            context.contentResolver.takePersistableUriPermission(it, takeFlags)
            
            scope.launch {
                settingsManager.setBackupFolderUri(it.toString())
                showBackupResultDialog = BackupResult(true, "Backup folder set successfully!")
            }
        }
    }
    
    // Restore folder picker - for selecting folder to scan for backups
    val restoreFolderPickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        uri?.let {
            // Take persistent permission
            val takeFlags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            context.contentResolver.takePersistableUriPermission(it, takeFlags)
            
            scope.launch {
                settingsManager.setBackupFolderUri(it.toString())
                // Show restore dialog with backups from this folder
                showRestoreDialog = true
            }
        }
    }
    
    // Restore file picker
    val restoreFilePickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        uri?.let {
            scope.launch {
                val success = backupManager.importBackup(it)
                showBackupResultDialog = if (success) {
                    BackupResult(true, "Backup restored successfully! Restart the app.")
                } else {
                    BackupResult(false, "Failed to restore backup")
                }
            }
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text("Settings", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        }
        ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp)
                .verticalScroll(rememberScrollState())
        ) {
            // Permission warning if not granted
            if (!hasPermission) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(
                        containerColor = Crimson.copy(alpha = 0.15f)
                    ),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Default.Warning,
                            contentDescription = null,
                            tint = Crimson,
                            modifier = Modifier.size(24.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Storage Permission Required",
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.Bold,
                                color = Crimson
                            )
                            Text(
                                text = "Grant permission to play workout videos",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                            )
                        }
                        Button(
                            onClick = { permissionLauncher.launch(requiredPermission) },
                            colors = ButtonDefaults.buttonColors(containerColor = Crimson)
                        ) {
                            Text("GRANT")
                        }
                    }
                }
                Spacer(modifier = Modifier.height(16.dp))
            }
            
            // Appearance Section
            Text(
                text = "APPEARANCE",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f),
                letterSpacing = 1.sp
            )
            
            Spacer(modifier = Modifier.height(8.dp))
            
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surface
                ),
                shape = RoundedCornerShape(12.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            if (isCurrentlyDark) Icons.Default.DarkMode else Icons.Default.LightMode,
                            contentDescription = null,
                            tint = if (isCurrentlyDark) SteelBlue else Crimson,
                            modifier = Modifier.size(24.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Dark Mode",
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = if (darkModePref == null) "Using system setting" 
                                       else if (isCurrentlyDark) "On" else "Off",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                            )
                        }
                        Switch(
                            checked = isCurrentlyDark,
                            onCheckedChange = { isDark ->
                                scope.launch {
                                    settingsManager.setDarkMode(isDark)
                                }
                            },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = SteelBlue,
                                checkedTrackColor = SteelBlue.copy(alpha = 0.5f)
                            )
                        )
                    }
                }
            }
            
            Spacer(modifier = Modifier.height(24.dp))

            // Notifications Section
            Text(
                text = "NOTIFICATIONS",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f),
                letterSpacing = 1.sp
            )

            Spacer(modifier = Modifier.height(8.dp))

            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surface
                ),
                shape = RoundedCornerShape(12.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    // Enable/disable toggle
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Default.Notifications,
                            contentDescription = null,
                            tint = SteelBlue,
                            modifier = Modifier.size(24.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Workout Reminders",
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = if (notificationsEnabled) "Daily at ${
                                    String.format("%d:%02d %s",
                                        if (notificationHour % 12 == 0) 12 else notificationHour % 12,
                                        notificationMinute,
                                        if (notificationHour < 12) "AM" else "PM"
                                    )
                                }" else "Off",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                            )
                        }
                        Switch(
                            checked = notificationsEnabled,
                            onCheckedChange = { enabled ->
                                if (enabled) {
                                    // Gate on POST_NOTIFICATIONS permission for Android 13+
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasNotificationPermission) {
                                        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                    } else {
                                        scope.launch {
                                            settingsManager.setNotificationsEnabled(true)
                                            notificationManager.scheduleNotification(notificationHour, notificationMinute)
                                        }
                                    }
                                } else {
                                    scope.launch {
                                        settingsManager.setNotificationsEnabled(false)
                                        notificationManager.cancelNotification()
                                    }
                                }
                            },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = SteelBlue,
                                checkedTrackColor = SteelBlue.copy(alpha = 0.5f)
                            )
                        )
                    }

                    if (notificationsEnabled && !canScheduleExact) {
                        Spacer(modifier = Modifier.height(12.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(Crimson.copy(alpha = 0.12f), RoundedCornerShape(8.dp))
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Default.Warning,
                                contentDescription = null,
                                tint = Crimson,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Reminders may arrive late. Allow \"Alarms & reminders\" for on-time delivery.",
                                style = MaterialTheme.typography.bodySmall,
                                color = Crimson,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(
                                onClick = {
                                    notificationManager.exactAlarmSettingsIntent()?.let {
                                        context.startActivity(it)
                                    }
                                },
                                colors = ButtonDefaults.textButtonColors(contentColor = Crimson)
                            ) {
                                Text("ALLOW")
                            }
                        }
                    }

                    // Time picker and test button (only when enabled)
                    if (notificationsEnabled) {
                        Spacer(modifier = Modifier.height(16.dp))
                        HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
                        Spacer(modifier = Modifier.height(16.dp))

                        // Notification time
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Default.Schedule,
                                contentDescription = null,
                                tint = SteelBlue,
                                modifier = Modifier.size(24.dp)
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Reminder Time",
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = FontWeight.Medium
                                )
                                Text(
                                    text = String.format("%d:%02d %s",
                                        if (notificationHour % 12 == 0) 12 else notificationHour % 12,
                                        notificationMinute,
                                        if (notificationHour < 12) "AM" else "PM"
                                    ),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                                )
                            }
                            Button(
                                onClick = { showTimePicker = true },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = SteelBlue
                                )
                            ) {
                                Text("CHANGE")
                            }
                        }

                        Spacer(modifier = Modifier.height(16.dp))
                        HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
                        Spacer(modifier = Modifier.height(16.dp))

                        // Day-of-week selection
                        val dayLabels = listOf("Su", "M", "Tu", "W", "Th", "F", "Sa")
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceEvenly
                        ) {
                            dayLabels.forEachIndexed { index, label ->
                                val enabled = notificationDays.getOrElse(index) { true }
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .background(
                                            color = if (enabled) SteelBlue else MaterialTheme.colorScheme.surfaceVariant,
                                            shape = CircleShape
                                        )
                                        .clickable {
                                            val updated = notificationDays.toMutableList()
                                            updated[index] = !updated[index]
                                            scope.launch {
                                                settingsManager.setNotificationDays(updated)
                                            }
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = if (enabled) androidx.compose.ui.graphics.Color.White
                                        else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f)
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(16.dp))
                        HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
                        Spacer(modifier = Modifier.height(16.dp))

                        // Test notification button
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Default.NotificationsActive,
                                contentDescription = null,
                                tint = SteelBlue,
                                modifier = Modifier.size(24.dp)
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Test Notification",
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = FontWeight.Medium
                                )
                                Text(
                                    text = "Send a test notification now",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                                )
                            }
                            Button(
                                onClick = {
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasNotificationPermission) {
                                        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                        return@Button
                                    }
                                    notificationManager.sendTestNotification()
                                    testButtonEnabled = false
                                    testButtonText = "SENT!"
                                    scope.launch {
                                        delay(3000)
                                        testButtonText = "TEST"
                                        testButtonEnabled = true
                                    }
                                },
                                enabled = testButtonEnabled,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = SteelBlue
                                )
                            ) {
                                Text(testButtonText)
                            }
                        }
                    }
                }
            }

            // Time picker dialog
            if (showTimePicker) {
                val timePickerState = rememberTimePickerState(
                    initialHour = notificationHour,
                    initialMinute = notificationMinute,
                    is24Hour = false
                )
                AlertDialog(
                    onDismissRequest = { showTimePicker = false },
                    title = { Text("Set Reminder Time") },
                    text = {
                        Box(
                            modifier = Modifier.fillMaxWidth(),
                            contentAlignment = Alignment.Center
                        ) {
                            TimePicker(state = timePickerState)
                        }
                    },
                    confirmButton = {
                        Button(
                            onClick = {
                                scope.launch {
                                    settingsManager.setNotificationTime(
                                        timePickerState.hour,
                                        timePickerState.minute
                                    )
                                    notificationManager.scheduleNotification(
                                        timePickerState.hour,
                                        timePickerState.minute
                                    )
                                }
                                showTimePicker = false
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = SteelBlue)
                        ) {
                            Text("OK")
                        }
                    },
                    dismissButton = {
                        TextButton(onClick = { showTimePicker = false }) {
                            Text("CANCEL")
                        }
                    }
                )
            }

            Spacer(modifier = Modifier.height(24.dp))

            // Video Section
            Text(
                text = "VIDEO PLAYBACK",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f),
                letterSpacing = 1.sp
            )
            
            Spacer(modifier = Modifier.height(8.dp))
            
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surface
                ),
                shape = RoundedCornerShape(12.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Default.Folder,
                            contentDescription = null,
                            tint = SteelBlue,
                            modifier = Modifier.size(24.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Video Folder",
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = "Path to your P90X video files",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                            )
                        }
                    }
                    
                    Spacer(modifier = Modifier.height(12.dp))
                    
                    if (editingPath) {
                        OutlinedTextField(
                            value = tempPath,
                            onValueChange = { tempPath = it },
                            modifier = Modifier.fillMaxWidth(),
                            placeholder = { Text("/storage/emulated/0/P90X") },
                            singleLine = true,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = SteelBlue,
                                cursorColor = SteelBlue
                            )
                        )
                        
                        Spacer(modifier = Modifier.height(8.dp))
                        
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End
                        ) {
                            TextButton(onClick = { 
                                editingPath = false
                                tempPath = videoPath
                            }) {
                                Text("Cancel")
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Button(
                                onClick = {
                                    val pathToSave = tempPath
                                    editingPath = false
                                    scope.launch {
                                        settingsManager.setVideoFolderPath(pathToSave)
                                        showVideoScanResult = withContext(Dispatchers.IO) {
                                            scanVideoFolder(pathToSave, userPlan?.planType)
                                        }
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = SteelBlue
                                )
                            ) {
                                Text("Save")
                            }
                        }
                    } else {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(
                                    MaterialTheme.colorScheme.surfaceVariant,
                                    RoundedCornerShape(8.dp)
                                )
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (videoPath.isBlank()) "Not set" else videoPath,
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (videoPath.isBlank()) 
                                    MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f)
                                else MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(onClick = { editingPath = true }) {
                                Icon(
                                    Icons.Default.Edit,
                                    contentDescription = "Edit",
                                    tint = SteelBlue
                                )
                            }
                        }
                    }
                    
                    Spacer(modifier = Modifier.height(12.dp))
                    
                    // Help text
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                SteelBlue.copy(alpha = 0.1f),
                                RoundedCornerShape(8.dp)
                            )
                            .padding(12.dp)
                    ) {
                        Icon(
                            Icons.Default.Info,
                            contentDescription = null,
                            tint = SteelBlue,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Place your workout videos in a folder with filenames matching the workout names (e.g., 'Chest & Back.mp4')",
                            style = MaterialTheme.typography.bodySmall,
                            color = SteelBlue
                        )
                    }
                    
                    // Video status section (always visible when path is set)
                    if (videoPath.isNotBlank()) {
                        Spacer(modifier = Modifier.height(16.dp))
                        HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
                        Spacer(modifier = Modifier.height(12.dp))
                        
                        // Directory scan is disk I/O - keep it off the composition thread.
                        val currentScanResult by produceState(
                            VideoScanResult(true, emptyList(), emptyList()),
                            videoPath,
                            userPlan?.planType
                        ) {
                            value = withContext(Dispatchers.IO) {
                                scanVideoFolder(videoPath, userPlan?.planType)
                            }
                        }
                        
                        var showLinkedVideos by remember { mutableStateOf(false) }
                        var showMissingVideos by remember { mutableStateOf(true) } // Default open for missing
                        
                        // Summary row
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Video Status",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium
                            )
                            Row {
                                Surface(
                                    color = CompletedGreen.copy(alpha = 0.2f),
                                    shape = RoundedCornerShape(4.dp)
                                ) {
                                    Text(
                                        text = "${currentScanResult.foundVideos.size} linked",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = CompletedGreen,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(4.dp))
                                Surface(
                                    color = if (currentScanResult.missingVideos.isEmpty()) 
                                        CompletedGreen.copy(alpha = 0.2f) else Crimson.copy(alpha = 0.2f),
                                    shape = RoundedCornerShape(4.dp)
                                ) {
                                    Text(
                                        text = "${currentScanResult.missingVideos.size} missing",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (currentScanResult.missingVideos.isEmpty()) 
                                            CompletedGreen else Crimson,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }
                        
                        Spacer(modifier = Modifier.height(8.dp))
                        
                        // Linked videos expandable
                        if (currentScanResult.foundVideos.isNotEmpty()) {
                            Surface(
                                onClick = { showLinkedVideos = !showLinkedVideos },
                                color = CompletedGreen.copy(alpha = 0.1f),
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Column {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(10.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(
                                                Icons.Default.CheckCircle,
                                                null,
                                                tint = CompletedGreen,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(
                                                text = "Linked Videos (${currentScanResult.foundVideos.size})",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = CompletedGreen,
                                                fontWeight = FontWeight.Medium
                                            )
                                        }
                                        Icon(
                                            if (showLinkedVideos) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                            null,
                                            tint = CompletedGreen
                                        )
                                    }
                                    
                                    if (showLinkedVideos) {
                                        Column(
                                            modifier = Modifier.padding(
                                                start = 10.dp, end = 10.dp, bottom = 10.dp
                                            )
                                        ) {
                                            currentScanResult.foundVideos.forEach { name ->
                                                Text(
                                                    text = "• $name",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        
                        // Missing videos expandable
                        if (currentScanResult.missingVideos.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(6.dp))
                            Surface(
                                onClick = { showMissingVideos = !showMissingVideos },
                                color = Crimson.copy(alpha = 0.1f),
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Column {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(10.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(
                                                Icons.Default.Error,
                                                null,
                                                tint = Crimson,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(
                                                text = "Missing Videos (${currentScanResult.missingVideos.size})",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = Crimson,
                                                fontWeight = FontWeight.Medium
                                            )
                                        }
                                        Icon(
                                            if (showMissingVideos) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                            null,
                                            tint = Crimson
                                        )
                                    }
                                    
                                    if (showMissingVideos) {
                                        Column(
                                            modifier = Modifier.padding(
                                                start = 10.dp, end = 10.dp, bottom = 10.dp
                                            )
                                        ) {
                                            Text(
                                                text = "Expected filenames:",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = Crimson.copy(alpha = 0.8f),
                                                fontWeight = FontWeight.Medium
                                            )
                                            Spacer(modifier = Modifier.height(4.dp))
                                            currentScanResult.missingVideos.forEach { name ->
                                                Text(
                                                    text = "• $name.mp4",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
            
            Spacer(modifier = Modifier.height(24.dp))
            
            // Backup & Restore Section
            Text(
                text = "BACKUP & RESTORE",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f),
                letterSpacing = 1.sp
            )
            
            Spacer(modifier = Modifier.height(8.dp))
            
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surface
                ),
                shape = RoundedCornerShape(12.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    // Create Backup
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Default.CloudUpload,
                            contentDescription = null,
                            tint = SteelBlue,
                            modifier = Modifier.size(24.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Create Backup",
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = "Save to Documents/P90XTracker",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                            )
                        }
                        Button(
                            onClick = {
                                scope.launch {
                                    isCreatingBackup = true
                                    val result = backupManager.createBackupAutomatically()
                                    isCreatingBackup = false
                                    
                                    if (result != null) {
                                        showBackupResultDialog = BackupResult(
                                            true, 
                                            "Backup created in Documents/P90XTracker!"
                                        )
                                    } else {
                                        showBackupResultDialog = BackupResult(
                                            false, 
                                            "Failed to create backup. Check storage permissions."
                                        )
                                    }
                                }
                            },
                            enabled = !isCreatingBackup,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = SteelBlue
                            )
                        ) {
                            if (isCreatingBackup) {
                                Text("...")
                            } else {
                                Text("BACKUP")
                            }
                        }
                    }
                    
                    Spacer(modifier = Modifier.height(16.dp))
                    HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
                    Spacer(modifier = Modifier.height(16.dp))
                    
                    // Restore Backup
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Default.CloudDownload,
                            contentDescription = null,
                            tint = SteelBlue,
                            modifier = Modifier.size(24.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Restore Backup",
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = "Import from backup file",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                            )
                        }
        Button(
                            onClick = { showRestoreDialog = true },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = SteelBlue
                            )
                        ) {
                            Text("RESTORE")
                        }
                    }
                    
                    // Show backup folder info
                    Spacer(modifier = Modifier.height(12.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                SteelBlue.copy(alpha = 0.1f),
                                RoundedCornerShape(8.dp)
                            )
                            .padding(12.dp)
                    ) {
                        Icon(
                            Icons.Default.Info,
                            contentDescription = null,
                            tint = SteelBlue,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Backups are automatically saved to Documents/P90XTracker and survive app uninstall.",
                            style = MaterialTheme.typography.bodySmall,
                            color = SteelBlue
                        )
                    }
                }
            }
            
            Spacer(modifier = Modifier.height(24.dp))
            
            // Progress Section
            Text(
                text = "PROGRESS",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f),
                letterSpacing = 1.sp
            )
            
            Spacer(modifier = Modifier.height(8.dp))
            
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surface
                ),
                shape = RoundedCornerShape(12.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    // Find last incomplete day
                    val lastIncompleteDay = allProgress
                        .filter { it.status == DayStatus.PENDING }
                        .minByOrNull { it.dayNumber }?.dayNumber ?: 1
                    val currentDay = userPlan?.currentDay ?: 1
                    
                    // Jump to last incomplete
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Default.Restore,
                            contentDescription = null,
                            tint = SteelBlue,
                            modifier = Modifier.size(24.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Jump to First Incomplete",
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = "Day $lastIncompleteDay (currently on Day $currentDay)",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                            )
                        }
                        Button(
                            onClick = {
                                scope.launch {
                                    repository.updateCurrentDay(lastIncompleteDay)
                                }
                            },
                            enabled = lastIncompleteDay != currentDay,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = SteelBlue
                            )
                        ) {
                            Text("GO")
                        }
                    }
                    
                    Spacer(modifier = Modifier.height(16.dp))
                    HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
                    Spacer(modifier = Modifier.height(16.dp))
                    
                    // Reset progress
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Default.DeleteForever,
                            contentDescription = null,
                            tint = Crimson,
                            modifier = Modifier.size(24.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Reset All Progress",
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = "Clear all workout data and start over",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                            )
                        }
                        OutlinedButton(
                            onClick = { showResetDialog = true },
                            colors = ButtonDefaults.outlinedButtonColors(
                                contentColor = Crimson
                            )
                        ) {
                            Text("RESET")
                        }
                    }
                }
            }
            
            Spacer(modifier = Modifier.height(24.dp))
            
            // About Section
            Text(
                text = "ABOUT",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f),
                letterSpacing = 1.sp
            )
            
            Spacer(modifier = Modifier.height(8.dp))
            
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surface
                ),
                shape = RoundedCornerShape(12.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "P90X Tracker",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Track your P90X journey",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "Version 1.0.0",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f)
                    )
                }
            }
        }
    }
    
    // Reset confirmation dialog
    if (showResetDialog) {
        AlertDialog(
            onDismissRequest = { showResetDialog = false },
            icon = {
                Icon(
                    Icons.Default.Warning,
                    contentDescription = null,
                    tint = Crimson,
                    modifier = Modifier.size(32.dp)
                )
            },
            title = { Text("Reset All Progress?") },
            text = { 
                Text("This will delete all your workout progress and return you to the plan selection screen. This cannot be undone.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        showResetDialog = false
                        onChangePlan()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Crimson)
                ) {
                    Text("RESET EVERYTHING")
                }
            },
            dismissButton = {
                TextButton(onClick = { showResetDialog = false }) {
                    Text("CANCEL")
                }
            }
        )
    }
    
    // Video scan result dialog
    showVideoScanResult?.let { result ->
        AlertDialog(
            onDismissRequest = { showVideoScanResult = null },
            icon = {
                Icon(
                    if (result.folderExists) {
                        if (result.foundVideos.isNotEmpty()) Icons.Default.CheckCircle else Icons.Default.Warning
                    } else Icons.Default.Error,
                    contentDescription = null,
                    tint = when {
                        !result.folderExists -> Crimson
                        result.missingVideos.isEmpty() -> CompletedGreen
                        result.foundVideos.isNotEmpty() -> SkippedYellow
                        else -> Crimson
                    },
                    modifier = Modifier.size(32.dp)
                )
            },
            title = {
                Text(
                    when {
                        !result.folderExists -> "Folder Not Found"
                        result.missingVideos.isEmpty() -> "All Videos Found!"
                        result.foundVideos.isNotEmpty() -> "Some Videos Found"
                        else -> "No Videos Found"
                    }
                )
            },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState())
                ) {
                    if (!result.folderExists) {
                        Text("The folder path doesn't exist or can't be accessed.")
                    } else {
                        Text(
                            "Found ${result.foundVideos.size} of ${result.foundVideos.size + result.missingVideos.size} videos",
                            fontWeight = FontWeight.Bold
                        )
                        
                        if (result.foundVideos.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(12.dp))
                            Text("Found:", color = CompletedGreen, fontWeight = FontWeight.Medium)
                            result.foundVideos.take(5).forEach { name ->
                                Text(
                                    "  • $name",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                                )
                            }
                            if (result.foundVideos.size > 5) {
                                Text(
                                    "  ... and ${result.foundVideos.size - 5} more",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
                                )
                            }
                        }
                        
                        if (result.missingVideos.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(12.dp))
                            Text("Missing:", color = Crimson, fontWeight = FontWeight.Medium)
                            result.missingVideos.take(5).forEach { name ->
                                Text(
                                    "  • $name",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                                )
                            }
                            if (result.missingVideos.size > 5) {
                                Text(
                                    "  ... and ${result.missingVideos.size - 5} more",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showVideoScanResult = null }) {
                    Text("OK")
                }
            }
        )
    }
    
    // Restore backup dialog
    if (showRestoreDialog) {
        val backupFiles by produceState(emptyList<BackupManager.BackupFile>(), backupFolderUri) {
            value = backupFolderUri?.let { backupManager.listBackups(Uri.parse(it)) } ?: emptyList()
        }
        
        AlertDialog(
            onDismissRequest = { showRestoreDialog = false },
            icon = {
                Icon(
                    Icons.Default.CloudDownload,
                    contentDescription = null,
                    tint = SteelBlue,
                    modifier = Modifier.size(32.dp)
                )
            },
            title = { Text("Restore Backup") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState())
                ) {
                    if (backupFiles.isEmpty()) {
                        Text(
                            "Select where to restore from:",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        
                        // Select Backup Folder button
                        Surface(
                            onClick = {
                                showRestoreDialog = false
                                restoreFolderPickerLauncher.launch(null)
                            },
                            modifier = Modifier.fillMaxWidth(),
                            color = SteelBlue.copy(alpha = 0.1f),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(16.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    Icons.Default.Folder,
                                    contentDescription = null,
                                    tint = SteelBlue,
                                    modifier = Modifier.size(24.dp)
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Column {
                                    Text(
                                        text = "Select Backup Folder",
                                        style = MaterialTheme.typography.bodyLarge,
                                        fontWeight = FontWeight.Medium,
                                        color = SteelBlue
                                    )
                                    Text(
                                        text = "Browse for folder with backups",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                                    )
                                }
                            }
                        }
                        
                        Spacer(modifier = Modifier.height(12.dp))
                        
                        // Select Backup File button
                        Surface(
                            onClick = {
                                showRestoreDialog = false
                                restoreFilePickerLauncher.launch(arrayOf("application/json", "*/*"))
                            },
                            modifier = Modifier.fillMaxWidth(),
                            color = SteelBlue.copy(alpha = 0.1f),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(16.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    Icons.AutoMirrored.Filled.InsertDriveFile,
                                    contentDescription = null,
                                    tint = SteelBlue,
                                    modifier = Modifier.size(24.dp)
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Column {
                                    Text(
                                        text = "Select Backup File",
                                        style = MaterialTheme.typography.bodyLarge,
                                        fontWeight = FontWeight.Medium,
                                        color = SteelBlue
                                    )
                                    Text(
                                        text = "Browse for a specific backup file",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                                    )
                                }
                            }
                        }
                    } else {
                        Text(
                            "Found ${backupFiles.size} backup${if (backupFiles.size != 1) "s" else ""}:",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        
                        backupFiles.forEach { backup ->
                            val date = DateFormat.format("EEE, MMM dd yyyy", Date(backup.lastModified)).toString()
                            val time = DateFormat.format("hh:mm a", Date(backup.lastModified)).toString()
                            
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp),
                                onClick = {
                                    scope.launch {
                                        showRestoreDialog = false
                                        val success = backupManager.importBackup(backup.uri)
                                        showBackupResultDialog = if (success) {
                                            BackupResult(true, "Backup restored successfully! Restart the app.")
                                        } else {
                                            BackupResult(false, "Failed to restore backup")
                                        }
                                    }
                                },
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = date,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Medium
                                        )
                                        Text(
                                            text = time,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                                        )
                                    }
                                    Icon(
                                        Icons.Default.ChevronRight,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f)
                                    )
                                }
                            }
                        }
                        
                        Spacer(modifier = Modifier.height(16.dp))
                        HorizontalDivider()
                        Spacer(modifier = Modifier.height(12.dp))
                        
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            TextButton(
                                onClick = {
                                    showRestoreDialog = false
                                    restoreFolderPickerLauncher.launch(null)
                                }
                            ) {
                                Text("CHANGE FOLDER")
                            }
                            TextButton(
                                onClick = {
                                    showRestoreDialog = false
                                    restoreFilePickerLauncher.launch(arrayOf("application/json", "*/*"))
                                }
                            ) {
                                Text("SELECT FILE")
                            }
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { showRestoreDialog = false }) {
                    Text("CANCEL")
                }
            }
        )
    }
    
    // Backup result dialog
    showBackupResultDialog?.let { result ->
        AlertDialog(
            onDismissRequest = { showBackupResultDialog = null },
            icon = {
                Icon(
                    if (result.success) Icons.Default.CheckCircle else Icons.Default.Error,
                    contentDescription = null,
                    tint = if (result.success) CompletedGreen else Crimson,
                    modifier = Modifier.size(32.dp)
                )
            },
            title = { Text(if (result.success) "Success" else "Error") },
            text = { Text(result.message) },
            confirmButton = {
                TextButton(onClick = { showBackupResultDialog = null }) {
                    Text("OK")
                }
            }
        )
    }
}

// Data classes
data class BackupResult(
    val success: Boolean,
    val message: String
)

data class VideoScanResult(
    val folderExists: Boolean,
    val foundVideos: List<String>,
    val missingVideos: List<String>
)

// Scan video folder for expected workout videos
/** Blocking - callers must be on Dispatchers.IO. */
private fun scanVideoFolder(basePath: String, planType: PlanType?): VideoScanResult {
    val folder = File(basePath)
    if (!folder.exists() || !folder.isDirectory) {
        return VideoScanResult(folderExists = false, emptyList(), emptyList())
    }
    
    // Get unique workout names based on plan type
    val workoutNames = getWorkoutNamesForPlan(planType)
    
    val extensions = listOf(".mp4", ".mkv", ".avi", ".m4v")
    val subfolders = listOf("p90x", "P90X3", "p90x3", "P90X", "")
    
    val foundVideos = mutableListOf<String>()
    val missingVideos = mutableListOf<String>()
    
    for (workoutName in workoutNames) {
        var found = false
        for (subfolder in subfolders) {
            val searchFolder = if (subfolder.isEmpty()) folder else File(folder, subfolder)
            if (!searchFolder.exists()) continue
            
            for (ext in extensions) {
                val videoFile = File(searchFolder, "$workoutName$ext")
                if (videoFile.exists() && videoFile.canRead()) {
                    found = true
                    break
                }
            }
            if (found) break
        }
        
        if (found) {
            foundVideos.add(workoutName)
        } else {
            missingVideos.add(workoutName)
        }
    }
    
    return VideoScanResult(
        folderExists = true,
        foundVideos = foundVideos,
        missingVideos = missingVideos
    )
}

/**
 * Workout names the selected plan actually schedules. Derived from the schedule rather than a
 * hand-maintained list, which had already drifted from WorkoutData.
 */
private fun getWorkoutNamesForPlan(planType: PlanType?): List<String> {
    val workouts = if (planType == null) {
        WorkoutData.allWorkouts.values.toList()
    } else {
        PlanSchedules.getSchedule(planType)
            .flatMap { listOfNotNull(it.workout, it.secondaryWorkout) }
    }
    return workouts
        .filter { it.id != WorkoutData.restDay.id }
        .map { it.name }
        .distinct()
        .sorted()
}
