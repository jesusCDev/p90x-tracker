package com.allvens.p90xtracker.ui.screens.home

import androidx.compose.animation.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import android.content.Intent
import android.media.MediaMetadataRetriever
import android.net.Uri
import androidx.core.content.FileProvider
import com.allvens.p90xtracker.data.SettingsManager
import com.allvens.p90xtracker.data.model.*
import com.allvens.p90xtracker.data.model.WorkoutData
import com.allvens.p90xtracker.data.repository.WorkoutRepository
import com.allvens.p90xtracker.ui.theme.*
import com.allvens.p90xtracker.widget.WidgetUpdater
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    repository: WorkoutRepository,
    settingsManager: SettingsManager,
    onNavigateToWorkout: (Int) -> Unit,
    onNavigateToSettings: () -> Unit,
    onChangePlan: () -> Unit,
    onNavigateToCalendar: () -> Unit
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val videoFolderPath by settingsManager.videoFolderPath.collectAsState(initial = "")
    val scope = rememberCoroutineScope()
    val userPlan by repository.getActivePlan().collectAsState(initial = null)
    val allProgress by userPlan?.let { plan ->
        repository.getAllProgress(plan.planType).collectAsState(initial = emptyList())
    } ?: remember { mutableStateOf(emptyList()) }
    
    // Backup warning state
    val hasCreatedBackup by settingsManager.hasCreatedBackup.collectAsState(initial = false)
    val dismissBackupWarning by settingsManager.dismissBackupWarning.collectAsState(initial = false)
    val showBackupWarning = !hasCreatedBackup && !dismissBackupWarning

    // Auto-refresh time every minute
    var currentTimeMillis by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(60_000) // Refresh every minute
            currentTimeMillis = System.currentTimeMillis()
        }
    }

    val plan = userPlan ?: return

    // Calculate today's actual day number based on plan start date
    val todayCalendarDay = (ChronoUnit.DAYS.between(plan.startDate, LocalDate.now()) + 1).toInt()
        .coerceIn(1, plan.planType.totalDays)
    val currentDayNumber = todayCalendarDay
    
    var showChangePlanDialog by remember { mutableStateOf(false) }
    var selectedDay by remember { mutableStateOf(currentDayNumber) }
    var swapConfirmDay by remember { mutableStateOf<Int?>(null) }
    var selectedTab by remember { mutableStateOf(0) } // 0 = Today, 1 = Coming Up
    
    // Update selectedDay when currentDay changes
    LaunchedEffect(currentDayNumber) {
        selectedDay = currentDayNumber
    }
    val schedule = remember(plan.planType) { repository.getSchedule(plan.planType) }
    val currentWeek = ((currentDayNumber - 1) / 7) + 1
    
    // Get actual workout for today (accounting for swaps)
    val todayProgress = allProgress.find { it.dayNumber == currentDayNumber }
    val todayWorkout = remember(currentDayNumber, todayProgress?.originalWorkoutId, schedule) {
        // If there's progress with a potentially swapped workout ID, use that
        todayProgress?.let { progress ->
            val workout = WorkoutData.allWorkouts[progress.originalWorkoutId]
            workout?.let { w ->
                // Find the base scheduled workout to get week/phase info
                val baseScheduled = schedule.getOrNull(currentDayNumber - 1)
                baseScheduled?.copy(workout = w)
            }
        } ?: schedule.getOrNull(currentDayNumber - 1)
    }

    // Count completed days for stats
    val completedDays = allProgress.count { it.status == DayStatus.COMPLETED }
    val totalDays = plan.planType.totalDays
    
    // Check if ANY status has been set (not just completed)
    val hasAnyStatusSet = allProgress.any { it.status != DayStatus.PENDING }
    
    // Screen height for calendar sizing
    val configuration = LocalConfiguration.current
    val screenHeight = configuration.screenHeightDp.dp

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = plan.planType.displayName,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Week $currentWeek • Day $currentDayNumber • $completedDays/$totalDays done",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                        )
                    }
                },
                actions = {
                    IconButton(onClick = onNavigateToSettings) {
                        Icon(Icons.Default.Settings, "Settings")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        },
        bottomBar = {
            NavigationBar(
                containerColor = MaterialTheme.colorScheme.surface,
                contentColor = MaterialTheme.colorScheme.onSurface
            ) {
                NavigationBarItem(
                    icon = { Icon(Icons.Default.Today, contentDescription = null) },
                    label = { Text("Today") },
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 }
                )
                NavigationBarItem(
                    icon = { Icon(Icons.Default.DateRange, contentDescription = null) },
                    label = { Text("Coming Up") },
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 }
                )
                NavigationBarItem(
                    icon = { Icon(Icons.Default.Route, contentDescription = null) },
                    label = { Text("Journey") },
                    selected = selectedTab == 2,
                    onClick = { onNavigateToCalendar() }
                )
            }
        }
    ) { padding ->
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(padding)
            .verticalScroll(rememberScrollState())
    ) {
        // Backup warning banner
        if (showBackupWarning) {
            BackupWarningBanner(
                onDismiss = {
                    scope.launch {
                        settingsManager.setDismissBackupWarning(true)
                    }
                },
                onNavigateToSettings = onNavigateToSettings
            )
        }
        
        // Month Calendar View
        MonthCalendarView(
            planStartDate = plan.startDate,
            currentDay = currentDayNumber,
            selectedDay = selectedDay,
            allProgress = allProgress,
            schedule = schedule,
            hasAnyStatusSet = hasAnyStatusSet,
            onDateClick = { clickedDate ->
                // If no status set yet, allow updating start date
                if (!hasAnyStatusSet) {
                    scope.launch {
                        repository.updateStartDate(clickedDate, plan.planType)
                    }
                    selectedDay = 1
                } else {
                    // Status set - just select the clicked day
                    val clickedDayNumber = ChronoUnit.DAYS.between(plan.startDate, clickedDate).toInt() + 1
                    if (clickedDayNumber in 1..90) {
                        selectedDay = clickedDayNumber
                    }
                }
                
                selectedTab = 0 // Switch to Today tab
            }
        )

        Spacer(modifier = Modifier.height(12.dp))

        // Tab content
        Column(
            modifier = Modifier.fillMaxWidth()
        ) {
                if (selectedTab == 0) {
                    // Get workout and progress for selected day
                    val selectedProgress = allProgress.find { it.dayNumber == selectedDay }
                    
                    // Check if this day is SKIP/REST (no workout)
                    val isRestOrSkip = selectedProgress?.status == DayStatus.SKIPPED || 
                                      selectedProgress?.status == DayStatus.REST_DAY
                    
                    if (isRestOrSkip) {
                        // Show read-only info card for SKIP/REST days
                        val selectedDate = plan.startDate.plusDays((selectedDay - 1).toLong())
                        
                        // Check if this is a manually set skip (not auto-skip between completed workouts)
                        val isManualSkip = if (selectedProgress?.status == DayStatus.SKIPPED) {
                            val prevCompleted = allProgress
                                .filter { it.status == DayStatus.COMPLETED && it.dayNumber < selectedDay }
                                .maxByOrNull { it.dayNumber }
                            val nextCompleted = allProgress
                                .filter { it.status == DayStatus.COMPLETED && it.dayNumber > selectedDay }
                                .minByOrNull { it.dayNumber }
                            
                            // If there's no completed workout before or after, it's manual
                            prevCompleted == null || nextCompleted == null
                        } else false
                        
                        RestSkipDayCard(
                            dayNumber = selectedDay,
                            calendarDate = selectedDate,
                            status = selectedProgress?.status ?: DayStatus.SKIPPED,
                            onReset = if (isManualSkip) {
                                {
                                    scope.launch {
                                        repository.resetDayStatus(selectedDay, plan.planType)
                                        WidgetUpdater.requestUpdate(context)
                                    }
                                }
                            } else null
                        )
                    } else {
                        // Determine which workout to show:
                        // - If day has a workout sequence assigned, show that workout
                        // - Otherwise, show the next workout in the program sequence
                        val selectedWorkout = remember(selectedDay, selectedProgress, allProgress, schedule) {
                            val workoutSeq = selectedProgress?.workoutSequenceNumber
                            if (workoutSeq != null) {
                                // This day has a workout assigned - show it
                                schedule.getOrNull(workoutSeq - 1)
                            } else {
                                // No workout assigned - find next workout in sequence
                                val maxSeq = allProgress.mapNotNull { it.workoutSequenceNumber }.maxOrNull() ?: 0
                                val nextWorkoutNum = maxSeq + 1
                                if (nextWorkoutNum <= 90) {
                                    schedule.getOrNull(nextWorkoutNum - 1)
                                } else null
                            }
                        }
                        
                        // Today's Workout Card - main focus
                        selectedWorkout?.let { scheduled ->
                    // Find video files for primary and secondary workouts
                val primaryVideoFile = remember(videoFolderPath, scheduled.workout.name) {
                    if (videoFolderPath.isBlank()) null
                    else findVideoFile(videoFolderPath, scheduled.workout.name)
                }
                val secondaryVideoFile = remember(videoFolderPath, scheduled.secondaryWorkout?.name) {
                    scheduled.secondaryWorkout?.let { secondary ->
                        if (videoFolderPath.isBlank()) null
                        else findVideoFile(videoFolderPath, secondary.name)
                    }
                }
                
                // Get actual video durations from files
                val primaryDuration = remember(primaryVideoFile) {
                    primaryVideoFile?.let { getVideoDurationMinutes(it) }
                }
                val secondaryDuration = remember(secondaryVideoFile) {
                    secondaryVideoFile?.let { getVideoDurationMinutes(it) }
                }
                
                // Helper to play video
                fun playVideo(file: File?) {
                    file?.let { f ->
                        try {
                            val uri = FileProvider.getUriForFile(
                                context,
                                "${context.packageName}.fileprovider",
                                f
                            )
                            val intent = Intent(Intent.ACTION_VIEW).apply {
                                setDataAndType(uri, "video/*")
                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            }
                            context.startActivity(intent)
                        } catch (e: Exception) {
                            val intent = Intent(Intent.ACTION_VIEW).apply {
                                setDataAndType(Uri.parse("file://${f.absolutePath}"), "video/*")
                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            }
                            context.startActivity(intent)
                        }
                    }
                }
                
                // Calculate calendar date for selected day
                val selectedDate = plan.startDate.plusDays((selectedDay - 1).toLong())
                
                // Get workout sequence number to display
                val workoutSeqNumber = selectedProgress?.workoutSequenceNumber 
                    ?: (allProgress.mapNotNull { it.workoutSequenceNumber }.maxOrNull() ?: 0) + 1
                
                // Check if this day is editable (only latest completed or any pending/future)
                val latestCompletedDay = allProgress
                    .filter { it.status == DayStatus.COMPLETED }
                    .maxByOrNull { it.dayNumber }
                val canEdit = selectedProgress?.status != DayStatus.COMPLETED || 
                             selectedDay == latestCompletedDay?.dayNumber
                
                TodayWorkoutCard(
                    dayNumber = selectedDay,
                    workoutSequenceNumber = workoutSeqNumber,
                    calendarDate = selectedDate,
                    scheduledWorkout = scheduled,
                    dayProgress = selectedProgress,
                    canEditStatus = canEdit,
                    primaryVideoFile = primaryVideoFile,
                    primaryDuration = primaryDuration,
                    secondaryVideoFile = secondaryVideoFile,
                    secondaryDuration = secondaryDuration,
                    currentTimeMillis = currentTimeMillis,
                    isCurrentDay = selectedDay == currentDayNumber,
                    onPlayPrimary = {
                        scope.launch {
                            // Mark as complete when video starts (if editable)
                            if (canEdit && selectedProgress?.status != DayStatus.COMPLETED) {
                                repository.markDayComplete(selectedDay, plan.planType)
                                
                                // Auto-fill gaps between completed workouts as SKIP
                                kotlinx.coroutines.delay(100)
                                val completedDays = allProgress
                                    .filter { it.status == DayStatus.COMPLETED || it.dayNumber == selectedDay }
                                    .sortedBy { it.dayNumber }
                                
                                for (i in 0 until completedDays.size - 1) {
                                    val startDay = completedDays[i].dayNumber
                                    val endDay = completedDays[i + 1].dayNumber
                                    
                                    for (day in (startDay + 1) until endDay) {
                                        val progress = allProgress.find { it.dayNumber == day }
                                        if (progress?.status == DayStatus.PENDING) {
                                            repository.markDaySkipped(day, plan.planType)
                                        }
                                    }
                                }
                                
                                // Auto-advance to next day if viewing current day
                                if (selectedDay == currentDayNumber) {
                                    repository.updateCurrentDay(selectedDay + 1)
                                }
                                WidgetUpdater.requestUpdate(context)
                            }
                        }
                        playVideo(primaryVideoFile)
                    },
                    onPlaySecondary = {
                        scope.launch {
                            // Mark as complete when video starts (if editable)
                            if (canEdit && selectedProgress?.status != DayStatus.COMPLETED) {
                                repository.markDayComplete(selectedDay, plan.planType)
                                
                                // Auto-fill gaps between completed workouts as SKIP
                                kotlinx.coroutines.delay(100)
                                val completedDays = allProgress
                                    .filter { it.status == DayStatus.COMPLETED || it.dayNumber == selectedDay }
                                    .sortedBy { it.dayNumber }
                                
                                for (i in 0 until completedDays.size - 1) {
                                    val startDay = completedDays[i].dayNumber
                                    val endDay = completedDays[i + 1].dayNumber
                                    
                                    for (day in (startDay + 1) until endDay) {
                                        val progress = allProgress.find { it.dayNumber == day }
                                        if (progress?.status == DayStatus.PENDING) {
                                            repository.markDaySkipped(day, plan.planType)
                                        }
                                    }
                                }
                                
                                // Auto-advance to next day if viewing current day
                                if (selectedDay == currentDayNumber) {
                                    repository.updateCurrentDay(selectedDay + 1)
                                }
                                WidgetUpdater.requestUpdate(context)
                            }
                        }
                        playVideo(secondaryVideoFile)
                    },
                    onUpdateStatus = { status ->
                        scope.launch {
                            // Mark the selected day with the chosen status
                            when (status) {
                                DayStatus.COMPLETED -> {
                                    repository.markDayComplete(selectedDay, plan.planType)

                                    // Wait for update
                                    kotlinx.coroutines.delay(100)

                                    // Auto-fill gaps between completed workouts as SKIP
                                    val completedDays = allProgress
                                        .filter { it.status == DayStatus.COMPLETED || it.dayNumber == selectedDay }
                                        .sortedBy { it.dayNumber }

                                    // For each gap between completed workouts, mark as SKIP
                                    for (i in 0 until completedDays.size - 1) {
                                        val startDay = completedDays[i].dayNumber
                                        val endDay = completedDays[i + 1].dayNumber

                                        for (day in (startDay + 1) until endDay) {
                                            val progress = allProgress.find { it.dayNumber == day }
                                            if (progress?.status == DayStatus.PENDING) {
                                                repository.markDaySkipped(day, plan.planType)
                                            }
                                        }
                                    }

                                    // Auto-advance to next day
                                    repository.updateCurrentDay(selectedDay + 1)
                                }
                                DayStatus.SKIPPED -> repository.markDaySkipped(selectedDay, plan.planType)
                                DayStatus.REST_DAY -> {
                                    val weekStart = ((selectedDay - 1) / 7) * 7 + 1
                                    repository.markDayAsRest(selectedDay, plan.planType, weekStart)
                                }
                                DayStatus.PENDING -> {
                                    repository.resetDayStatus(selectedDay, plan.planType)

                                    // Wait for update
                                    kotlinx.coroutines.delay(100)

                                    // Un-skip days BEFORE this reset day back to the previous completed workout
                                    val prevCompletedDay = allProgress
                                        .filter { it.status == DayStatus.COMPLETED && it.dayNumber < selectedDay }
                                        .maxByOrNull { it.dayNumber }

                                    if (prevCompletedDay != null) {
                                        // Reset all SKIP days between prevCompleted and selectedDay
                                        for (day in (prevCompletedDay.dayNumber + 1) until selectedDay) {
                                            val progress = allProgress.find { it.dayNumber == day }
                                            if (progress?.status == DayStatus.SKIPPED) {
                                                repository.resetDayStatus(day, plan.planType)
                                            }
                                        }
                                    }
                                }
                            }
                            WidgetUpdater.requestUpdate(context)
                        }
                    }
                )
                        }
                    }
                } else {
                    // Coming Up tab - centered
                    UpcomingWorkouts(
                        currentDay = currentDayNumber,
                        schedule = schedule,
                        allProgress = allProgress,
                        onSwapRequest = { futureDay -> swapConfirmDay = futureDay }
                    )
                }
            }
        }
    }
    
    // Swap confirmation dialog
    swapConfirmDay?.let { futureDay ->
        // Get actual workout names accounting for any previous swaps
        val todayProgressSwap = allProgress.find { it.dayNumber == currentDayNumber }
        val futureProgressSwap = allProgress.find { it.dayNumber == futureDay }
        val todayName = todayProgressSwap?.let { WorkoutData.allWorkouts[it.originalWorkoutId]?.name }
            ?: schedule.getOrNull(currentDayNumber - 1)?.workout?.name ?: "Today"
        val futureName = futureProgressSwap?.let { WorkoutData.allWorkouts[it.originalWorkoutId]?.name }
            ?: schedule.getOrNull(futureDay - 1)?.workout?.name ?: "Day $futureDay"
        
        AlertDialog(
            onDismissRequest = { swapConfirmDay = null },
            title = { Text("Swap Workouts?") },
            text = {
                Column {
                    Text("Swap these workouts:")
                    Spacer(modifier = Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Day $currentDayNumber", style = MaterialTheme.typography.labelSmall, color = Crimson)
                            Text(todayName, fontWeight = FontWeight.Bold)
                        }
                        Icon(
                            Icons.Default.SwapHoriz,
                            contentDescription = null,
                            tint = SteelBlue,
                            modifier = Modifier.padding(horizontal = 8.dp)
                        )
                        Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.End) {
                            Text("Day $futureDay", style = MaterialTheme.typography.labelSmall, color = SteelBlue)
                            Text(futureName, fontWeight = FontWeight.Bold, textAlign = TextAlign.End)
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        scope.launch {
                            repository.swapWorkouts(currentDayNumber, futureDay, plan.planType)
                            WidgetUpdater.requestUpdate(context)
                        }
                        swapConfirmDay = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = SteelBlue)
                ) {
                    Text("SWAP")
                }
            },
            dismissButton = {
                TextButton(onClick = { swapConfirmDay = null }) {
                    Text("CANCEL")
                }
            }
        )
    }

    // Change Plan Dialog
    if (showChangePlanDialog) {
        AlertDialog(
            onDismissRequest = { showChangePlanDialog = false },
            title = { Text("Change Program?") },
            text = { Text("This will reset your current progress. Are you sure?") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showChangePlanDialog = false
                        onChangePlan()
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = Crimson)
                ) {
                    Text("CHANGE")
                }
            },
            dismissButton = {
                TextButton(onClick = { showChangePlanDialog = false }) {
                    Text("CANCEL")
                }
            }
        )
    }
}

@Composable
private fun MonthCalendarView(
    planStartDate: LocalDate,
    currentDay: Int,
    selectedDay: Int,
    allProgress: List<DayProgress>,
    schedule: List<ScheduledWorkout>,
    hasAnyStatusSet: Boolean,
    onDateClick: (LocalDate) -> Unit
) {
    var currentMonth by remember { mutableStateOf(YearMonth.now()) }
    
    Column(
        modifier = Modifier.padding(horizontal = 8.dp)
    ) {
        // Month navigation header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = { currentMonth = currentMonth.minusMonths(1) }) {
                Icon(Icons.Default.ChevronLeft, "Previous month", tint = SteelBlue)
            }
            
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = currentMonth.format(DateTimeFormatter.ofPattern("MMMM yyyy")),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }
            
            IconButton(onClick = { currentMonth = currentMonth.plusMonths(1) }) {
                Icon(Icons.Default.ChevronRight, "Next month", tint = SteelBlue)
            }
        }
        
        // Day of week headers
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            listOf("S", "M", "T", "W", "T", "F", "S").forEach { day ->
                Text(
                    text = day,
                    modifier = Modifier.weight(1f),
                    textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                )
            }
        }
        
        Spacer(modifier = Modifier.height(4.dp))
        
        // Calendar grid
        val firstDayOfMonth = currentMonth.atDay(1)
        val lastDayOfMonth = currentMonth.atEndOfMonth()
        val firstDayOfWeek = firstDayOfMonth.dayOfWeek.value % 7
        
        var currentDate = firstDayOfMonth.minusDays(firstDayOfWeek.toLong())
        val weeks = mutableListOf<List<LocalDate>>()
        
        while (currentDate <= lastDayOfMonth || currentDate.dayOfWeek.value % 7 != 0) {
            val week = mutableListOf<LocalDate>()
            repeat(7) {
                week.add(currentDate)
                currentDate = currentDate.plusDays(1)
            }
            weeks.add(week)
        }
        
        weeks.forEach { week ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 1.dp),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                week.forEach { date ->
                    MonthDateCell(
                        date = date,
                        isCurrentMonth = date.month == currentMonth.month,
                        planStartDate = planStartDate,
                        currentDay = currentDay,
                        selectedDay = selectedDay,
                        allProgress = allProgress,
                        hasAnyStatusSet = hasAnyStatusSet,
                        onClick = onDateClick
                    )
                }
            }
        }
    }
}

@Composable
private fun RowScope.MonthDateCell(
    date: LocalDate,
    isCurrentMonth: Boolean,
    planStartDate: LocalDate,
    currentDay: Int,
    selectedDay: Int,
    allProgress: List<DayProgress>,
    hasAnyStatusSet: Boolean,
    onClick: (LocalDate) -> Unit
) {
    val daysSinceStart = ChronoUnit.DAYS.between(planStartDate, date).toInt() + 1
    val dayNumber = if (daysSinceStart in 1..90) daysSinceStart else null
    val progress = dayNumber?.let { allProgress.find { it.dayNumber == dayNumber } }
    val status = progress?.status
    val isToday = date == LocalDate.now()
    
    // Determine if this date is clickable:
    // - If no status set yet, allow any past/present date (user picks start)
    // - If status set, allow dates within program that have a status OR are future dates
    val isClickable = if (!hasAnyStatusSet) {
        // No status set yet - allow any date up to today
        date <= LocalDate.now() && isCurrentMonth
    } else {
        // Has status - allow clicking any day in program (to view/edit status)
        isCurrentMonth && dayNumber != null
    }
    
    val backgroundColor = when {
        !isCurrentMonth -> Color.Transparent
        status == DayStatus.COMPLETED -> CompletedGreen.copy(alpha = 0.3f)
        status == DayStatus.SKIPPED -> SkippedYellow.copy(alpha = 0.3f)
        status == DayStatus.REST_DAY -> RestBlue.copy(alpha = 0.3f)
        isToday -> Crimson.copy(alpha = 0.15f)
        else -> MaterialTheme.colorScheme.surface.copy(alpha = 0.5f)
    }
    
    // Border: red for selected day, none for others
    val isSelected = dayNumber == selectedDay
    val borderColor = if (isSelected) Crimson else Color.Transparent
    val borderWidth = if (isSelected) 2.dp else 0.dp
    
    Box(
        modifier = Modifier
            .weight(1f)
            .aspectRatio(1f)
            .padding(1.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(backgroundColor)
            .border(borderWidth, borderColor, RoundedCornerShape(6.dp))
            .clickable(enabled = isClickable) { 
                onClick(date)
            },
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = date.dayOfMonth.toString(),
                style = MaterialTheme.typography.bodySmall,
                fontSize = 11.sp,
                fontWeight = if (isToday) FontWeight.Bold else FontWeight.Normal,
                color = if (isCurrentMonth) {
                    MaterialTheme.colorScheme.onSurface
                } else {
                    MaterialTheme.colorScheme.onSurface.copy(alpha = 0.3f)
                }
            )
            
            if (dayNumber != null && isCurrentMonth) {
                Text(
                    text = "D$dayNumber",
                    style = MaterialTheme.typography.labelSmall,
                    fontSize = 7.sp,
                    color = when {
                        status == DayStatus.COMPLETED -> CompletedGreen
                        dayNumber == currentDay -> Crimson
                        else -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f)
                    },
                    fontWeight = if (dayNumber == currentDay) FontWeight.Bold else FontWeight.Normal
                )
            }
        }
    }
}

@Composable
private fun CompactCalendarGrid(
    totalDays: Int,
    currentDay: Int,
    selectedDay: Int,
    progress: List<DayProgress>,
    maxHeight: androidx.compose.ui.unit.Dp,
    onDayClick: (Int) -> Unit
) {
    val totalWeeks = (totalDays + 6) / 7 // 13 weeks for 90 days
    val currentWeek = (currentDay - 1) / 7
    val lazyListState = rememberLazyListState()
    
    // Phase colors - subtle background tints
    val phase1Color = ResistanceColor.copy(alpha = 0.08f)
    val phase2Color = CardioColor.copy(alpha = 0.08f)
    val phase3Color = PlyoColor.copy(alpha = 0.08f)
    val recoveryColor = RecoveryColor.copy(alpha = 0.12f)
    
    // Auto-scroll to center current week in view
    LaunchedEffect(currentWeek, lazyListState) {
        // Wait for layout info to be available
        kotlinx.coroutines.delay(100)
        val layoutInfo = lazyListState.layoutInfo
        val viewportHeight = layoutInfo.viewportSize.height
        
        // Estimate item height (row + spacing)
        val estimatedItemHeight = viewportHeight / 5 // roughly 5 weeks visible
        val centerOffset = (viewportHeight / 2) - (estimatedItemHeight / 2)
        
        // Scroll to current week with negative offset to center it
        lazyListState.animateScrollToItem(
            index = currentWeek.coerceIn(0, totalWeeks - 1),
            scrollOffset = -centerOffset.coerceAtLeast(0)
        )
    }

    Column(
        modifier = Modifier
            .padding(horizontal = 8.dp)
            .heightIn(max = maxHeight)
    ) {
        // Header with legend
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "YOUR JOURNEY",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f),
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.sp
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                LegendChip(color = CompletedGreen, label = "Done")
                LegendChip(color = SkippedYellow, label = "Skip")
                LegendChip(color = RestBlue, label = "Rest")
            }
        }

        // Scrollable calendar grid with week labels using LazyColumn
        LazyColumn(
            state = lazyListState,
            modifier = Modifier.weight(1f)
        ) {
            items(totalWeeks) { week ->
                val weekNum = week + 1
                val isRecoveryWeek = weekNum == 4 || weekNum == 8 || weekNum == 13
                val phase = when {
                    weekNum <= 3 -> 1
                    weekNum == 4 -> 0
                    weekNum <= 7 -> 2
                    weekNum == 8 -> 0
                    weekNum <= 12 -> 3
                    else -> 0
                }
                val phaseBgColor = when {
                    isRecoveryWeek -> recoveryColor
                    phase == 1 -> phase1Color
                    phase == 2 -> phase2Color
                    phase == 3 -> phase3Color
                    else -> Color.Transparent
                }
                val isCurrentWeekRow = week == currentWeek
                
                Column {
                    // Phase header at start of each phase
                    if (weekNum == 1 || weekNum == 4 || weekNum == 5 || weekNum == 8 || weekNum == 9 || weekNum == 13) {
                        val phaseLabel = when (weekNum) {
                            1 -> "PHASE 1 • Foundation"
                            4 -> "RECOVERY WEEK"
                            5 -> "PHASE 2 • Strength"
                            8 -> "RECOVERY WEEK"
                            9 -> "PHASE 3 • Performance"
                            13 -> "FINAL RECOVERY"
                            else -> ""
                        }
                        val phaseColor = when (weekNum) {
                            1 -> ResistanceColor
                            4, 8, 13 -> RecoveryColor
                            5 -> CardioColor
                            9 -> PlyoColor
                            else -> MaterialTheme.colorScheme.onBackground
                        }
                        
                        if (week > 0) Spacer(modifier = Modifier.height(8.dp))
                        
                        Text(
                            text = phaseLabel,
                            style = MaterialTheme.typography.labelSmall,
                            fontSize = 10.sp,
                            color = phaseColor,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.5.sp,
                            modifier = Modifier.padding(start = 4.dp, bottom = 4.dp)
                        )
                    }
                    
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .then(
                                if (isCurrentWeekRow) {
                                    Modifier
                                        .background(
                                            Crimson.copy(alpha = 0.1f),
                                            RoundedCornerShape(8.dp)
                                        )
                                        .border(1.dp, Crimson.copy(alpha = 0.3f), RoundedCornerShape(8.dp))
                                } else {
                                    Modifier.background(phaseBgColor, RoundedCornerShape(6.dp))
                                }
                            )
                            .padding(vertical = 3.dp, horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // Week number label
                        Text(
                            text = "W$weekNum",
                            style = MaterialTheme.typography.labelSmall,
                            fontSize = 9.sp,
                            fontWeight = if (isCurrentWeekRow) FontWeight.Bold else FontWeight.Normal,
                            color = if (isCurrentWeekRow) Crimson 
                                   else MaterialTheme.colorScheme.onBackground.copy(alpha = 0.4f),
                            modifier = Modifier.width(24.dp)
                        )
                        
                        // Days in this week
                        Row(
                            modifier = Modifier.weight(1f),
                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            for (dayOfWeek in 0 until 7) {
                                val dayNumber = week * 7 + dayOfWeek + 1
                                if (dayNumber <= totalDays) {
                                    val dayProgress = progress.find { it.dayNumber == dayNumber }
                                    ProgressDayCell(
                                        dayNumber = dayNumber,
                                        status = dayProgress?.status ?: DayStatus.PENDING,
                                        isCurrentDay = dayNumber == currentDay,
                                        isSelectedDay = dayNumber == selectedDay,
                                        isFuture = dayNumber > currentDay,
                                        modifier = Modifier.weight(1f),
                                        onClick = { onDayClick(dayNumber) }
                                    )
                                } else {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }
                    
                    Spacer(modifier = Modifier.height(2.dp))
                }
            }
        }
    }
}

@Composable
private fun LegendChip(color: Color, label: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Box(
            modifier = Modifier
                .size(10.dp)
                .background(color, CircleShape)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontSize = 9.sp,
            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f)
        )
    }
}

@Composable
private fun ProgressDayCell(
    dayNumber: Int,
    status: DayStatus,
    isCurrentDay: Boolean,
    isSelectedDay: Boolean,
    isFuture: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val backgroundColor = when {
        isCurrentDay -> Crimson
        status == DayStatus.COMPLETED -> CompletedGreen
        status == DayStatus.SKIPPED -> SkippedYellow
        status == DayStatus.REST_DAY -> RestBlue
        isFuture -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
        else -> MaterialTheme.colorScheme.surfaceVariant
    }

    val textColor = when {
        isCurrentDay -> PureWhite
        status == DayStatus.COMPLETED -> PureWhite
        status == DayStatus.SKIPPED -> Obsidian
        status == DayStatus.REST_DAY -> PureWhite
        isFuture -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.35f)
        else -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f)
    }
    
    // Add ring effect for current day or selection indicator
    val borderMod = when {
        isSelectedDay && isCurrentDay -> Modifier.border(2.dp, PureWhite, CircleShape)
        isSelectedDay -> Modifier.border(2.dp, SteelBlue, CircleShape)
        isCurrentDay -> Modifier.border(2.dp, PureWhite.copy(alpha = 0.5f), CircleShape)
        else -> Modifier
    }

    Box(
        modifier = modifier
            .aspectRatio(1f)
            .clip(CircleShape)
            .then(borderMod)
            .background(backgroundColor)
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = dayNumber.toString(),
            style = MaterialTheme.typography.labelMedium,
            fontSize = 11.sp,
            color = textColor,
            fontWeight = if (isCurrentDay) FontWeight.ExtraBold else FontWeight.Medium
        )
    }
}

@Composable
private fun TodayWorkoutCard(
    dayNumber: Int,
    workoutSequenceNumber: Int,
    calendarDate: LocalDate,
    scheduledWorkout: ScheduledWorkout,
    dayProgress: DayProgress?,
    canEditStatus: Boolean,
    primaryVideoFile: File?,
    primaryDuration: Int?,
    secondaryVideoFile: File?,
    secondaryDuration: Int?,
    currentTimeMillis: Long,
    isCurrentDay: Boolean,
    onPlayPrimary: () -> Unit,
    onPlaySecondary: () -> Unit,
    onUpdateStatus: (DayStatus) -> Unit
) {
    val primaryWorkout = scheduledWorkout.workout
    val secondaryWorkout = scheduledWorkout.secondaryWorkout
    val categoryColor = getCategoryColor(primaryWorkout.category)
    val currentStatus = dayProgress?.status ?: DayStatus.PENDING
    val primaryVideoAvailable = primaryVideoFile != null && primaryVideoFile.exists() && primaryVideoFile.canRead()
    val secondaryVideoAvailable = secondaryVideoFile != null && secondaryVideoFile.exists() && secondaryVideoFile.canRead()
    
    // Calculate end times based on current time
    val timeFormat = remember { SimpleDateFormat("h:mm a", Locale.getDefault()) }
    val currentTime = remember { SimpleDateFormat("h:mm a", Locale.getDefault()) }
    
    val primaryDisplayDuration = primaryDuration ?: primaryWorkout.duration
    val secondaryDisplayDuration = secondaryDuration ?: secondaryWorkout?.duration ?: 0
    
    // Primary end time: current time + primary duration
    val primaryEndTime = remember(currentTimeMillis, primaryDisplayDuration) {
        if (primaryDisplayDuration > 0) {
            val calendar = Calendar.getInstance()
            calendar.timeInMillis = currentTimeMillis
            calendar.add(Calendar.MINUTE, primaryDisplayDuration)
            timeFormat.format(calendar.time)
        } else null
    }
    
    // Secondary end time: current time + primary + secondary duration (cumulative)
    val secondaryEndTime = remember(currentTimeMillis, primaryDisplayDuration, secondaryDisplayDuration) {
        if (secondaryWorkout != null && secondaryDisplayDuration > 0) {
            val calendar = Calendar.getInstance()
            calendar.timeInMillis = currentTimeMillis
            calendar.add(Calendar.MINUTE, primaryDisplayDuration + secondaryDisplayDuration)
            timeFormat.format(calendar.time)
        } else null
    }
    
    // Total duration
    val totalDuration = primaryDisplayDuration + secondaryDisplayDuration
    val finalEndTime = secondaryEndTime ?: primaryEndTime

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface
        ),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            // Header with calendar date
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "WORKOUT $workoutSequenceNumber",
                            style = MaterialTheme.typography.labelMedium,
                            color = Crimson,
                            letterSpacing = 2.sp
                        )
                        if (secondaryWorkout != null) {
                            Spacer(modifier = Modifier.width(8.dp))
                            Surface(
                                color = CardioColor.copy(alpha = 0.2f),
                                shape = RoundedCornerShape(4.dp)
                            ) {
                                Text(
                                    text = "DOUBLES",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontSize = 9.sp,
                                    color = CardioColor,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                    // Calendar date
                    Text(
                        text = calendarDate.format(DateTimeFormatter.ofPattern("MMM d, yyyy")),
                        style = MaterialTheme.typography.labelSmall,
                        fontSize = 10.sp,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
                    )
                }
                Column(
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    // Done by time - prominent position
                    finalEndTime?.let { endTime ->
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = "Done by",
                                style = MaterialTheme.typography.labelSmall,
                                fontSize = 9.sp,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f),
                                letterSpacing = 0.5.sp
                            )
                            Text(
                                text = endTime,
                                style = MaterialTheme.typography.titleMedium,
                                color = CompletedGreen,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                    if (scheduledWorkout.isRecoveryWeek) {
                        Surface(
                            color = RecoveryColor.copy(alpha = 0.2f),
                            shape = RoundedCornerShape(4.dp)
                        ) {
                            Text(
                                text = "RECOVERY",
                                style = MaterialTheme.typography.labelSmall,
                                color = RecoveryColor,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
            
            // Total time summary if there's a secondary workout
            if (secondaryWorkout != null && finalEndTime != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            CompletedGreen.copy(alpha = 0.1f),
                            RoundedCornerShape(8.dp)
                        )
                        .padding(8.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Default.Schedule,
                        null,
                        tint = CompletedGreen,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Total: ${totalDuration}m • All done by $finalEndTime",
                        style = MaterialTheme.typography.labelSmall,
                        color = CompletedGreen,
                        fontWeight = FontWeight.Bold
                    )
                }
                Spacer(modifier = Modifier.height(12.dp))
            }

            // PRIMARY WORKOUT
            Text(
                text = primaryWorkout.name,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            Spacer(modifier = Modifier.height(4.dp))

            // Duration and category row
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Surface(
                    color = categoryColor.copy(alpha = 0.2f),
                    shape = RoundedCornerShape(4.dp)
                ) {
                    Text(
                        text = primaryWorkout.category.name.take(8),
                        style = MaterialTheme.typography.labelSmall,
                        color = categoryColor,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Icon(
                    Icons.Default.Timer,
                    null,
                    tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f),
                    modifier = Modifier.size(14.dp)
                )
                Text(
                    text = " ${primaryDisplayDuration}m",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
                )
                if (primaryWorkout.hasAbRipper) {
                    Text(
                        text = " +Abs",
                        style = MaterialTheme.typography.labelSmall,
                        color = CoreColor,
                        fontWeight = FontWeight.Medium
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            
            // Primary play button
            Button(
                onClick = onPlayPrimary,
                modifier = Modifier.fillMaxWidth(),
                enabled = primaryVideoAvailable,
                colors = ButtonDefaults.buttonColors(
                    containerColor = SteelBlue,
                    disabledContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                    disabledContentColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f)
                ),
                contentPadding = PaddingValues(vertical = 10.dp)
            ) {
                Icon(
                    Icons.Default.PlayArrow,
                    contentDescription = null,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = if (primaryVideoAvailable) "PLAY WORKOUT" else "NO VIDEO LINKED",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold
                )
            }
            
            // SECONDARY WORKOUT (if exists)
            secondaryWorkout?.let { secondary ->
                Spacer(modifier = Modifier.height(16.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
                Spacer(modifier = Modifier.height(12.dp))
                
                val secondaryCategoryColor = getCategoryColor(secondary.category)
                
                Text(
                    text = secondary.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                
                Spacer(modifier = Modifier.height(4.dp))
                
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Surface(
                        color = secondaryCategoryColor.copy(alpha = 0.2f),
                        shape = RoundedCornerShape(4.dp)
                    ) {
                        Text(
                            text = secondary.category.name.take(8),
                            style = MaterialTheme.typography.labelSmall,
                            color = secondaryCategoryColor,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Icon(
                        Icons.Default.Timer,
                        null,
                        tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f),
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = " ${secondaryDisplayDuration}m",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
                    )
                }
                
                Spacer(modifier = Modifier.height(10.dp))
                
                // Secondary play button
                Button(
                    onClick = onPlaySecondary,
                    modifier = Modifier.fillMaxWidth(),
                    enabled = secondaryVideoAvailable,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = CardioColor,
                        disabledContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                        disabledContentColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f)
                    ),
                    contentPadding = PaddingValues(vertical = 10.dp)
                ) {
                    Icon(
                        Icons.Default.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (secondaryVideoAvailable) "PLAY WORKOUT 2" else "NO VIDEO LINKED",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
            
            Spacer(modifier = Modifier.height(16.dp))

            // Status selection row - Done, Skip, Rest, Reset
            if (!canEditStatus) {
                // Show read-only message for past completed workouts
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            MaterialTheme.colorScheme.surfaceVariant,
                            RoundedCornerShape(8.dp)
                        )
                        .padding(16.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Default.Lock,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                        tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "This workout is locked. Reset the latest completed workout first.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                        textAlign = TextAlign.Center
                    )
                }
            } else {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(56.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        StatusChip(
                            text = "DONE",
                            icon = Icons.Default.Check,
                            color = CompletedGreen,
                            isSelected = currentStatus == DayStatus.COMPLETED,
                            modifier = Modifier.weight(1f),
                            onClick = { onUpdateStatus(DayStatus.COMPLETED) }
                        )
                        StatusChip(
                            text = "SKIP",
                            icon = Icons.Default.Close,
                            color = SkippedYellow,
                            isSelected = currentStatus == DayStatus.SKIPPED,
                            modifier = Modifier.weight(1f),
                            onClick = { onUpdateStatus(DayStatus.SKIPPED) }
                        )
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(56.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        StatusChip(
                            text = "REST",
                            icon = Icons.Default.Hotel,
                            color = RestBlue,
                            isSelected = currentStatus == DayStatus.REST_DAY,
                            modifier = Modifier.weight(1f),
                            onClick = { onUpdateStatus(DayStatus.REST_DAY) }
                        )
                        StatusChip(
                            text = "RESET",
                            icon = Icons.Default.Refresh,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            isSelected = currentStatus == DayStatus.PENDING,
                            modifier = Modifier.weight(1f),
                            onClick = { onUpdateStatus(DayStatus.PENDING) }
                        )
                    }
                }
            }

            // Show completion indicator if status is set (day was marked)
            if (currentStatus != DayStatus.PENDING) {
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            when (currentStatus) {
                                DayStatus.COMPLETED -> CompletedGreen.copy(alpha = 0.15f)
                                DayStatus.SKIPPED -> SkippedYellow.copy(alpha = 0.15f)
                                DayStatus.REST_DAY -> RestBlue.copy(alpha = 0.15f)
                                else -> Color.Transparent
                            },
                            RoundedCornerShape(8.dp)
                        )
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        when (currentStatus) {
                            DayStatus.COMPLETED -> Icons.Default.CheckCircle
                            DayStatus.SKIPPED -> Icons.Default.SkipNext
                            DayStatus.REST_DAY -> Icons.Default.Hotel
                            else -> Icons.Default.Check
                        },
                        null,
                        tint = when (currentStatus) {
                            DayStatus.COMPLETED -> CompletedGreen
                            DayStatus.SKIPPED -> SkippedYellow
                            DayStatus.REST_DAY -> RestBlue
                            else -> Color.Gray
                        },
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = when (currentStatus) {
                            DayStatus.COMPLETED -> "Completed! Moving to next day..."
                            DayStatus.SKIPPED -> "Skipped. Moving to next day..."
                            DayStatus.REST_DAY -> "Rest day set. Moving on..."
                            else -> ""
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = when (currentStatus) {
                            DayStatus.COMPLETED -> CompletedGreen
                            DayStatus.SKIPPED -> SkippedYellow
                            DayStatus.REST_DAY -> RestBlue
                            else -> Color.Gray
                        },
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }
    }
}

@Composable
private fun RestSkipDayCard(
    dayNumber: Int,
    calendarDate: LocalDate,
    status: DayStatus,
    onReset: (() -> Unit)? = null
) {
    val statusText = if (status == DayStatus.REST_DAY) "Rest Day" else "Skipped Day"
    val statusColor = if (status == DayStatus.REST_DAY) RestBlue else SkippedYellow
    val statusIcon = if (status == DayStatus.REST_DAY) Icons.Default.Hotel else Icons.Default.Close
    
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface
        ),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Status icon
            Box(
                modifier = Modifier
                    .size(80.dp)
                    .background(statusColor.copy(alpha = 0.2f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    statusIcon,
                    contentDescription = null,
                    tint = statusColor,
                    modifier = Modifier.size(40.dp)
                )
            }
            
            // Status text
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = statusText,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = statusColor
                )
                Text(
                    text = "DAY $dayNumber",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                    letterSpacing = 2.sp
                )
                Text(
                    text = calendarDate.format(DateTimeFormatter.ofPattern("MMM d, yyyy")),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
                )
            }
            
            // Info text
            Text(
                text = if (status == DayStatus.REST_DAY) {
                    "Recovery is important for your progress. Take this day to rest and prepare for your next workout."
                } else {
                    "This day was skipped in your workout schedule. No workout is assigned to this date."
                },
                style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
            )
            
            // Reset button for SKIP days
            onReset?.let { resetAction ->
                Spacer(modifier = Modifier.height(16.dp))
                OutlinedButton(
                    onClick = resetAction,
                    modifier = Modifier.fillMaxWidth(0.6f),
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = SkippedYellow
                    )
                ) {
                    Icon(
                        Icons.Default.Refresh,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Clear Skip Status")
                }
            }
        }
    }
}

@Composable
private fun StatusChip(
    text: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    color: Color,
    isSelected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        modifier = modifier,
        color = if (isSelected) color else color.copy(alpha = 0.15f),
        shape = RoundedCornerShape(12.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxHeight()
                .padding(vertical = 12.dp, horizontal = 12.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                icon,
                null,
                tint = if (isSelected) PureWhite else color,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = text,
                style = MaterialTheme.typography.labelMedium,
                fontSize = 12.sp,
                color = if (isSelected) PureWhite else color,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
private fun UpcomingWorkouts(
    currentDay: Int,
    schedule: List<ScheduledWorkout>,
    allProgress: List<DayProgress>,
    onSwapRequest: (Int) -> Unit
) {
    // Get next workout sequences (not calendar days)
    val maxCompletedSeq = allProgress.mapNotNull { it.workoutSequenceNumber }.maxOrNull() ?: 0
    val nextWorkoutSeq = maxCompletedSeq + 1
    
    // Show next 5 workouts in the program sequence
    val upcomingWorkouts = (nextWorkoutSeq until (nextWorkoutSeq + 5).coerceAtMost(91))
        .mapNotNull { seqNum ->
            schedule.getOrNull(seqNum - 1)?.let { scheduled ->
                seqNum to scheduled
            }
        }

    if (upcomingWorkouts.isEmpty()) return

    Column(modifier = Modifier.padding(horizontal = 16.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "NEXT WORKOUTS",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f),
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.sp
            )
        }
        Spacer(modifier = Modifier.height(8.dp))

        upcomingWorkouts.forEach { (seqNum, scheduled) ->
            UpcomingWorkoutItem(
                workoutSequenceNumber = seqNum,
                scheduledWorkout = scheduled
            )
            Spacer(modifier = Modifier.height(6.dp))
        }
    }
}

@Composable
private fun UpcomingWorkoutItem(
    workoutSequenceNumber: Int,
    scheduledWorkout: ScheduledWorkout
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .padding(12.dp)
    ) {
        Row(
            verticalAlignment = Alignment.Top
        ) {
            // Workout sequence number indicator
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .background(
                        getCategoryColor(scheduledWorkout.workout.category).copy(alpha = 0.2f),
                        CircleShape
                    ),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "#$workoutSequenceNumber",
                        style = MaterialTheme.typography.labelSmall,
                        fontSize = 10.sp,
                        color = getCategoryColor(scheduledWorkout.workout.category),
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                // Doubles badge if secondary workout exists
                if (scheduledWorkout.secondaryWorkout != null) {
                    Surface(
                        color = CardioColor.copy(alpha = 0.2f),
                        shape = RoundedCornerShape(4.dp),
                        modifier = Modifier.padding(bottom = 4.dp)
                    ) {
                        Text(
                            text = "DOUBLES",
                            style = MaterialTheme.typography.labelSmall,
                            fontSize = 8.sp,
                            color = CardioColor,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
                
                // Primary workout
                Text(
                    text = scheduledWorkout.workout.name,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${scheduledWorkout.workout.duration} min",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
                )
                
                // Secondary workout if exists
                scheduledWorkout.secondaryWorkout?.let { secondary ->
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "+ ${secondary.name}",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Medium,
                        color = CardioColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${secondary.duration} min",
                        style = MaterialTheme.typography.labelSmall,
                        fontSize = 10.sp,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
                    )
                }
            }
        }
    }
}

@Composable
private fun ViewingDayBanner(
    viewingDay: Int,
    currentDay: Int,
    onSetAsCurrent: () -> Unit,
    onReturnToToday: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(SteelBlue.copy(alpha = 0.15f))
            .padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.weight(1f)
        ) {
            Icon(
                Icons.Default.Visibility,
                contentDescription = null,
                tint = SteelBlue,
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = "Viewing Day $viewingDay",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = SteelBlue
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            TextButton(
                onClick = onSetAsCurrent,
                colors = ButtonDefaults.textButtonColors(contentColor = SteelBlue)
            ) {
                Text("Set as Today", style = MaterialTheme.typography.labelSmall)
            }
            IconButton(
                onClick = onReturnToToday,
                modifier = Modifier.size(32.dp)
            ) {
                Icon(
                    Icons.Default.Today,
                    contentDescription = "Return to today",
                    tint = Crimson,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@Composable
private fun BackupWarningBanner(
    onDismiss: () -> Unit,
    onNavigateToSettings: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(Crimson)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                Icons.Default.Warning,
                contentDescription = null,
                tint = PureWhite,
                modifier = Modifier.size(24.dp)
            )
            Column {
                Text(
                    text = "No Backup Configured",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = PureWhite
                )
                Text(
                    text = "Tap to setup automatic backups",
                    style = MaterialTheme.typography.labelSmall,
                    fontSize = 10.sp,
                    color = PureWhite.copy(alpha = 0.9f)
                )
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            IconButton(
                onClick = onNavigateToSettings,
                modifier = Modifier.size(32.dp)
            ) {
                Icon(
                    Icons.Default.Settings,
                    contentDescription = "Go to settings",
                    tint = PureWhite,
                    modifier = Modifier.size(20.dp)
                )
            }
            IconButton(
                onClick = onDismiss,
                modifier = Modifier.size(32.dp)
            ) {
                Icon(
                    Icons.Default.Close,
                    contentDescription = "Dismiss",
                    tint = PureWhite,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

private fun getCategoryColor(category: WorkoutCategory): Color {
    return when (category) {
        WorkoutCategory.RESISTANCE -> ResistanceColor
        WorkoutCategory.CARDIO -> CardioColor
        WorkoutCategory.YOGA -> YogaColor
        WorkoutCategory.CORE -> CoreColor
        WorkoutCategory.PLYOMETRICS -> PlyoColor
        WorkoutCategory.MARTIAL_ARTS -> MartialArtsColor
        WorkoutCategory.STRETCH -> StretchColor
        WorkoutCategory.RECOVERY -> RecoveryColor
    }
}

/**
 * Find video file by workout name.
 * Searches in subfolders: p90x/, P90X3/, and root folder.
 * Supports .mp4, .mkv, .avi, .m4v extensions.
 */
private fun findVideoFile(basePath: String, workoutName: String): File? {
    val extensions = listOf(".mp4", ".mkv", ".avi", ".m4v")
    val subfolders = listOf("p90x", "P90X3", "p90x3", "P90X", "") // empty string = root
    
    for (subfolder in subfolders) {
        val folder = if (subfolder.isEmpty()) File(basePath) else File(basePath, subfolder)
        if (!folder.exists()) continue
        
        for (ext in extensions) {
            val videoFile = File(folder, "$workoutName$ext")
            if (videoFile.exists() && videoFile.canRead()) return videoFile
        }
    }
    return null
}

/**
 * Get video duration in minutes using MediaMetadataRetriever.
 */
private fun getVideoDurationMinutes(file: File): Int? {
    return try {
        val retriever = MediaMetadataRetriever()
        retriever.setDataSource(file.absolutePath)
        val durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()
        retriever.release()
        durationMs?.let { (it / 60000).toInt() } // Convert ms to minutes
    } catch (e: Exception) {
        null
    }
}
