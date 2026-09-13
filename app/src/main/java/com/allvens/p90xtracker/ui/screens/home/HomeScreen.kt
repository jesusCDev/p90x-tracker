package com.allvens.p90xtracker.ui.screens.home

import androidx.compose.animation.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import android.content.Intent
import android.net.Uri
import android.content.ActivityNotFoundException
import android.content.Context
import android.widget.Toast
import com.allvens.p90xtracker.data.SettingsManager
import com.allvens.p90xtracker.data.VideoLibrary
import com.allvens.p90xtracker.data.model.*
import com.allvens.p90xtracker.data.model.WorkoutData
import com.allvens.p90xtracker.data.repository.WorkoutRepository
import com.allvens.p90xtracker.ui.theme.*
import com.allvens.p90xtracker.widget.WidgetUpdater
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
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
    val videoFolderUri by settingsManager.videoFolderUri.collectAsState(initial = null)
    // Re-list the folder whenever the screen comes back to the foreground: the user may have
    // added or removed files, or the grant may have been revoked, while a player or a file
    // manager was in front. The first ON_RESUME is the one delivered on registration; skip it
    // so startup doesn't index twice.
    val lifecycleOwner = LocalLifecycleOwner.current
    var resumeTick by remember { mutableIntStateOf(0) }
    DisposableEffect(lifecycleOwner) {
        var registered = false
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                if (registered) resumeTick++ else registered = true
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    // One listing of the picked folder per folder change or resume; per-day lookups hit the map.
    val videoIndex by produceState<VideoLibrary.Index?>(null, videoFolderUri, resumeTick) {
        value = null
        value = videoFolderUri?.let { uri ->
            withContext(Dispatchers.IO) { VideoLibrary.index(context, uri) }
        }
    }
    val scope = rememberCoroutineScope()
    val userPlan by repository.getActivePlan().collectAsState(initial = null)
    // Must not be inside a `userPlan?.let { }` - swapping collectAsState for a bare remember at
    // the same slot corrupts the composition when userPlan flips null -> non-null.
    val collectedProgress by remember(userPlan?.planType) {
        userPlan?.planType?.let(repository::getAllProgress) ?: flowOf(emptyList())
    }.collectAsState(initial = emptyList())
    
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

    // collectAsState holds the previous flow's last value until the new one emits, so rows
    // belonging to a just-replaced plan can survive a frame.
    val allProgress = collectedProgress.filter { it.planType == plan.planType }

    val currentDayNumber = plan.dayNumberOn()
    
    var showChangePlanDialog by remember { mutableStateOf(false) }
    var selectedDay by remember { mutableStateOf(currentDayNumber) }
    var selectedTab by remember { mutableStateOf(0) } // 0 = Today, 1 = Coming Up
    
    // Update selectedDay when currentDay changes
    LaunchedEffect(currentDayNumber) {
        selectedDay = currentDayNumber
    }
    val schedule = remember(plan.planType) { repository.getSchedule(plan.planType) }
    val currentWeek = weekNumberFor(currentDayNumber)

    // Count completed days for stats
    val completedDays = allProgress.count { it.status == DayStatus.COMPLETED }
    val totalDays = plan.planType.totalDays
    
    // Check if ANY status has been set (not just completed)
    val hasAnyStatusSet = allProgress.any { it.status != DayStatus.PENDING }
    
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
            totalDays = plan.planType.totalDays,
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
                    if (clickedDayNumber in 1..plan.planType.totalDays) {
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
                        val isManualSkip = if (selectedProgress.status == DayStatus.SKIPPED) {
                            val prevCompleted = allProgress
                                .firstOrNull { it.status == DayStatus.COMPLETED && it.dayNumber < selectedDay }
                            val nextCompleted = allProgress
                                .firstOrNull { it.status == DayStatus.COMPLETED && it.dayNumber > selectedDay }

                            // If there's no completed workout before or after, it's manual
                            prevCompleted == null || nextCompleted == null
                        } else false
                        
                        RestSkipDayCard(
                            dayNumber = selectedDay,
                            calendarDate = selectedDate,
                            status = selectedProgress.status,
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
                            scheduledWorkoutFor(selectedProgress, allProgress, schedule)
                        }
                        
                        // Today's Workout Card - main focus
                        selectedWorkout?.let { scheduled ->
                    // Find video files for primary and secondary workouts
                // Directory scans and MediaMetadataRetriever are disk I/O - never during composition.
                // produceState keeps the PREVIOUS value when its keys change - it only restarts
                // the producer. Clear it first, or the play button briefly points at the last
                // day's video file while the new lookup is still running.
                val primaryVideo by produceState<VideoInfo?>(null, videoIndex, scheduled.workout.name) {
                    value = null
                    value = withContext(Dispatchers.IO) {
                        resolveVideo(context, videoIndex, scheduled.workout.name)
                    }
                }
                val secondaryVideo by produceState<VideoInfo?>(null, videoIndex, scheduled.secondaryWorkout?.name) {
                    value = null
                    value = withContext(Dispatchers.IO) {
                        scheduled.secondaryWorkout?.let { resolveVideo(context, videoIndex, it.name) }
                    }
                }
                val primaryVideoUri = primaryVideo?.uri
                val secondaryVideoUri = secondaryVideo?.uri
                val primaryDuration = primaryVideo?.durationMinutes
                val secondaryDuration = secondaryVideo?.durationMinutes

                fun playVideo(uri: Uri?) {
                    uri ?: return
                    val intent = Intent(Intent.ACTION_VIEW).apply {
                        setDataAndType(uri, "video/*")
                        // Passes on the read our persisted tree grant gives us, so the player
                        // can open a document that MediaStore doesn't index.
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    val message = try {
                        context.startActivity(intent)
                        null
                    } catch (e: ActivityNotFoundException) {
                        "No video player found"
                    } catch (e: SecurityException) {
                        // Our grant on the folder is gone; the index is stale until next resume.
                        "Can't read this video. Choose the folder again in Settings."
                    }
                    message?.let { Toast.makeText(context, it, Toast.LENGTH_LONG).show() }
                }
                
                // Calculate calendar date for selected day
                val selectedDate = plan.startDate.plusDays((selectedDay - 1).toLong())
                
                // Get workout sequence number to display
                val workoutSeqNumber = workoutSlotFor(selectedProgress, allProgress)
                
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
                    primaryVideoUri = primaryVideoUri,
                    primaryDuration = primaryDuration,
                    secondaryVideoUri = secondaryVideoUri,
                    secondaryDuration = secondaryDuration,
                    currentTimeMillis = currentTimeMillis,
                    isCurrentDay = selectedDay == currentDayNumber,
                    onPlayPrimary = {
                        scope.launch {
                            // markDayComplete now fills the SKIP gap itself, in one transaction.
                            if (canEdit && selectedProgress?.status != DayStatus.COMPLETED) {
                                repository.markDayComplete(selectedDay, plan.planType)
                                if (selectedDay == currentDayNumber) {
                                    repository.updateCurrentDay(selectedDay + 1)
                                }
                                WidgetUpdater.requestUpdate(context)
                            }
                        }
                        playVideo(primaryVideoUri)
                    },
                    onPlaySecondary = {
                        scope.launch {
                            // markDayComplete now fills the SKIP gap itself, in one transaction.
                            if (canEdit && selectedProgress?.status != DayStatus.COMPLETED) {
                                repository.markDayComplete(selectedDay, plan.planType)
                                if (selectedDay == currentDayNumber) {
                                    repository.updateCurrentDay(selectedDay + 1)
                                }
                                WidgetUpdater.requestUpdate(context)
                            }
                        }
                        playVideo(secondaryVideoUri)
                    },
                    onUpdateStatus = { status ->
                        scope.launch {
                            // Mark the selected day with the chosen status
                            when (status) {
                                DayStatus.COMPLETED -> {
                                    repository.markDayComplete(selectedDay, plan.planType)
                                    repository.updateCurrentDay(selectedDay + 1)
                                }
                                DayStatus.SKIPPED -> repository.markDaySkipped(selectedDay, plan.planType)
                                DayStatus.REST_DAY -> {
                                    val weekStart = ((selectedDay - 1) / 7) * 7 + 1
                                    repository.markDayAsRest(selectedDay, plan.planType, weekStart)
                                }
                                // resetDayStatus also un-skips the run back to the previous workout.
                                DayStatus.PENDING -> repository.resetDayStatus(selectedDay, plan.planType)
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
                        schedule = schedule,
                        allProgress = allProgress
                    )
                }
            }
        }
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
    totalDays: Int,
    currentDay: Int,
    selectedDay: Int,
    allProgress: List<DayProgress>,
    schedule: List<ScheduledWorkout>,
    hasAnyStatusSet: Boolean,
    onDateClick: (LocalDate) -> Unit
) {
    var currentMonth by remember { mutableStateOf(YearMonth.now()) }
    // Swipe left/right to change month. Vertical drags still scroll the page: the horizontal
    // detector only claims the gesture once movement passes touch slop on the x axis.
    val swipeThreshold = with(LocalDensity.current) { 56.dp.toPx() }

    Column(
        modifier = Modifier
            .padding(horizontal = 8.dp)
            .pointerInput(Unit) {
                var dragged = 0f
                detectHorizontalDragGestures(
                    onDragStart = { dragged = 0f },
                    onDragCancel = { dragged = 0f },
                    onDragEnd = {
                        when {
                            dragged <= -swipeThreshold -> currentMonth = currentMonth.plusMonths(1)
                            dragged >= swipeThreshold -> currentMonth = currentMonth.minusMonths(1)
                        }
                    }
                ) { _, dragAmount -> dragged += dragAmount }
            }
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
                        totalDays = totalDays,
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
    totalDays: Int,
    currentDay: Int,
    selectedDay: Int,
    allProgress: List<DayProgress>,
    hasAnyStatusSet: Boolean,
    onClick: (LocalDate) -> Unit
) {
    val daysSinceStart = ChronoUnit.DAYS.between(planStartDate, date).toInt() + 1
    val dayNumber = if (daysSinceStart in 1..totalDays) daysSinceStart else null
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
private fun TodayWorkoutCard(
    dayNumber: Int,
    workoutSequenceNumber: Int,
    calendarDate: LocalDate,
    scheduledWorkout: ScheduledWorkout,
    dayProgress: DayProgress?,
    canEditStatus: Boolean,
    primaryVideoUri: Uri?,
    primaryDuration: Int?,
    secondaryVideoUri: Uri?,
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
    val primaryVideoAvailable = primaryVideoUri != null
    val secondaryVideoAvailable = secondaryVideoUri != null
    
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
                                DayStatus.PENDING -> Color.Transparent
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
                            DayStatus.PENDING -> Icons.Default.Check
                        },
                        null,
                        tint = when (currentStatus) {
                            DayStatus.COMPLETED -> CompletedGreen
                            DayStatus.SKIPPED -> SkippedYellow
                            DayStatus.REST_DAY -> RestBlue
                            DayStatus.PENDING -> Color.Gray
                        },
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = when (currentStatus) {
                            DayStatus.COMPLETED -> "Completed! Moving to next day..."
                            DayStatus.SKIPPED -> "Skipped. Moving to next day..."
                            DayStatus.REST_DAY -> "Rest day set. Moving on..."
                            DayStatus.PENDING -> ""
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = when (currentStatus) {
                            DayStatus.COMPLETED -> CompletedGreen
                            DayStatus.SKIPPED -> SkippedYellow
                            DayStatus.REST_DAY -> RestBlue
                            DayStatus.PENDING -> Color.Gray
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
    schedule: List<ScheduledWorkout>,
    allProgress: List<DayProgress>
) {
    // Get next workout sequences (not calendar days)
    val maxCompletedSeq = allProgress.mapNotNull { it.workoutSequenceNumber }.maxOrNull() ?: 0
    val nextWorkoutSeq = maxCompletedSeq + 1
    
    // Show next 5 workouts in the program sequence
    val upcomingWorkouts = (nextWorkoutSeq until (nextWorkoutSeq + 5).coerceAtMost(schedule.size + 1))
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

data class VideoInfo(val uri: Uri, val durationMinutes: Int?)

/** Blocking - callers must be on Dispatchers.IO. */
private fun resolveVideo(context: Context, index: VideoLibrary.Index?, workoutName: String): VideoInfo? {
    val uri = index?.find(workoutName) ?: return null
    return VideoInfo(uri, VideoLibrary.durationMinutes(context, uri))
}
