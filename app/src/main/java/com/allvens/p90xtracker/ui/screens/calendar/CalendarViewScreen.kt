package com.allvens.p90xtracker.ui.screens.calendar

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.allvens.p90xtracker.data.model.*
import com.allvens.p90xtracker.data.repository.WorkoutRepository
import com.allvens.p90xtracker.ui.theme.*
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CalendarViewScreen(
    repository: WorkoutRepository,
    onNavigateToSettings: () -> Unit,
    onNavigateToHome: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val userPlan by repository.getActivePlan().collectAsState(initial = null)
    val allProgress by userPlan?.let { plan ->
        repository.getAllProgress(plan.planType).collectAsState(initial = emptyList())
    } ?: remember { mutableStateOf(emptyList()) }
    
    val plan = userPlan ?: return
    
    val schedule = remember(plan.planType) { repository.getSchedule(plan.planType) }
    val currentDayNumber = plan.currentDay
    val totalDays = plan.planType.totalDays
    val currentWeek = ((currentDayNumber - 1) / 7) + 1
    val completedDays = allProgress.count { it.status == DayStatus.COMPLETED }
    
    var selectedDayForSwap by remember { mutableStateOf<Int?>(null) }
    
    var selectedTab by remember { mutableStateOf(0) } // 0 = Journey, 1 = Coming Up
    var selectedWorkoutSeq by remember { mutableStateOf<Int?>(null) }
    
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = "90-Day Journey",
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
                    label = { Text("Home") },
                    selected = false,
                    onClick = onNavigateToHome
                )
                NavigationBarItem(
                    icon = { Icon(Icons.Default.Route, contentDescription = null) },
                    label = { Text("Journey") },
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 }
                )
                NavigationBarItem(
                    icon = { Icon(Icons.Default.DateRange, contentDescription = null) },
                    label = { Text("Coming Up") },
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 }
                )
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            if (selectedTab == 0) {
                // Journey Calendar (90-day compact grid with phases)
                JourneyCalendarGrid(
                    totalDays = totalDays,
                    currentDay = currentDayNumber,
                    progress = allProgress,
                    schedule = schedule,
                    onWorkoutClick = { seqNum -> selectedWorkoutSeq = seqNum }
                )
            } else {
                // Coming Up workouts section - show next workouts by sequence
                UpcomingWorkoutsSection(
                    currentDay = currentDayNumber,
                    schedule = schedule,
                    allProgress = allProgress,
                    planType = plan.planType,
                    repository = repository,
                    onSwapRequest = { futureDay -> selectedDayForSwap = futureDay }
                )
            }
        }
        
        // Workout details dialog for Journey view
        selectedWorkoutSeq?.let { seqNum ->
            val workoutProgress = allProgress.find { it.workoutSequenceNumber == seqNum }
            val scheduled = schedule.getOrNull(seqNum - 1)
            
            if (scheduled != null) {
                AlertDialog(
                    onDismissRequest = { selectedWorkoutSeq = null },
                    title = { 
                        Column {
                            Text("Workout #$seqNum")
                            workoutProgress?.let { progress ->
                                val calendarDate = plan.startDate.plusDays((progress.dayNumber - 1).toLong())
                                Text(
                                    text = "Completed ${calendarDate.format(DateTimeFormatter.ofPattern("MMM d, yyyy"))}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = CompletedGreen
                                )
                            }
                        }
                    },
                    text = {
                        Column {
                            Text(
                                text = scheduled.workout.name,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = getCategoryColor(scheduled.workout.category)
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "${scheduled.workout.duration} min • ${scheduled.workout.category.name}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                            )
                            
                            if (scheduled.secondaryWorkout != null) {
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = "+ ${scheduled.secondaryWorkout.name}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = CardioColor
                                )
                                Text(
                                    text = "${scheduled.secondaryWorkout.duration} min",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                                )
                            }
                        }
                    },
                    confirmButton = {
                        TextButton(onClick = { selectedWorkoutSeq = null }) {
                            Text("CLOSE")
                        }
                    }
                )
            }
        }
        
        // Swap confirmation dialog
        selectedDayForSwap?.let { futureDay ->
            val todayProgressSwap = allProgress.find { it.dayNumber == currentDayNumber }
            val futureProgressSwap = allProgress.find { it.dayNumber == futureDay }
            val todayName = todayProgressSwap?.let { WorkoutData.allWorkouts[it.originalWorkoutId]?.name }
                ?: schedule.getOrNull(currentDayNumber - 1)?.workout?.name ?: "Today"
            val futureName = futureProgressSwap?.let { WorkoutData.allWorkouts[it.originalWorkoutId]?.name }
                ?: schedule.getOrNull(futureDay - 1)?.workout?.name ?: "Day $futureDay"
            
            AlertDialog(
                onDismissRequest = { selectedDayForSwap = null },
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
                            }
                            selectedDayForSwap = null
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = SteelBlue)
                    ) {
                        Text("SWAP")
                    }
                },
                dismissButton = {
                    TextButton(onClick = { selectedDayForSwap = null }) {
                        Text("CANCEL")
                    }
                }
            )
        }
    }
}

@Composable
private fun MonthNavigationBar(
    currentMonth: YearMonth,
    onPreviousMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onToday: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(onClick = onPreviousMonth) {
            Icon(Icons.Default.ChevronLeft, "Previous month", tint = SteelBlue)
        }
        
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = currentMonth.format(DateTimeFormatter.ofPattern("MMMM yyyy")),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
            TextButton(onClick = onToday) {
                Text("Today", style = MaterialTheme.typography.labelSmall)
            }
        }
        
        IconButton(onClick = onNextMonth) {
            Icon(Icons.Default.ChevronRight, "Next month", tint = SteelBlue)
        }
    }
}

@Composable
private fun MonthCalendarGrid(
    currentMonth: YearMonth,
    planStartDate: LocalDate,
    currentDay: Int,
    allProgress: List<DayProgress>,
    schedule: List<ScheduledWorkout>,
    selectedDate: LocalDate?,
    onDateClick: (LocalDate) -> Unit
) {
    val firstDayOfMonth = currentMonth.atDay(1)
    val lastDayOfMonth = currentMonth.atEndOfMonth()
    val firstDayOfWeek = firstDayOfMonth.dayOfWeek.value % 7 // 0 = Sunday
    
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp)
    ) {
        // Day of week headers
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            listOf("Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat").forEach { day ->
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
        
        Spacer(modifier = Modifier.height(8.dp))
        
        // Calendar grid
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
                    .padding(vertical = 2.dp),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                week.forEach { date ->
                    CalendarDateCell(
                        date = date,
                        isCurrentMonth = date.month == currentMonth.month,
                        planStartDate = planStartDate,
                        currentDay = currentDay,
                        allProgress = allProgress,
                        schedule = schedule,
                        isSelected = date == selectedDate,
                        isToday = date == LocalDate.now(),
                        onClick = { onDateClick(date) }
                    )
                }
            }
        }
    }
}

@Composable
private fun RowScope.CalendarDateCell(
    date: LocalDate,
    isCurrentMonth: Boolean,
    planStartDate: LocalDate,
    currentDay: Int,
    allProgress: List<DayProgress>,
    schedule: List<ScheduledWorkout>,
    isSelected: Boolean,
    isToday: Boolean,
    onClick: () -> Unit
) {
    // Calculate day number in plan
    val daysSinceStart = ChronoUnit.DAYS.between(planStartDate, date).toInt() + 1
    val dayNumber = if (daysSinceStart in 1..90) daysSinceStart else null
    
    // Get progress for this day
    val progress = dayNumber?.let { allProgress.find { it.dayNumber == dayNumber } }
    val status = progress?.status
    
    // Determine colors
    val backgroundColor = when {
        !isCurrentMonth -> Color.Transparent
        status == DayStatus.COMPLETED -> CompletedGreen.copy(alpha = 0.3f)
        status == DayStatus.SKIPPED -> SkippedYellow.copy(alpha = 0.3f)
        status == DayStatus.REST_DAY -> RestBlue.copy(alpha = 0.3f)
        dayNumber == currentDay -> Crimson.copy(alpha = 0.1f)
        else -> MaterialTheme.colorScheme.surface
    }
    
    val borderColor = when {
        isSelected -> SteelBlue
        isToday -> Crimson
        dayNumber == currentDay -> Crimson.copy(alpha = 0.5f)
        else -> Color.Transparent
    }
    
    val borderWidth = if (isSelected) 2.dp else if (isToday || dayNumber == currentDay) 1.dp else 0.dp
    
    Box(
        modifier = Modifier
            .weight(1f)
            .aspectRatio(1f)
            .padding(2.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(backgroundColor)
            .border(borderWidth, borderColor, RoundedCornerShape(8.dp))
            .clickable(enabled = isCurrentMonth) { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = date.dayOfMonth.toString(),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = if (isToday) FontWeight.Bold else FontWeight.Normal,
                color = if (isCurrentMonth) {
                    MaterialTheme.colorScheme.onSurface
                } else {
                    MaterialTheme.colorScheme.onSurface.copy(alpha = 0.3f)
                }
            )
            
            // Show day number badge if it's a workout day
            if (dayNumber != null && isCurrentMonth) {
                Text(
                    text = "D$dayNumber",
                    style = MaterialTheme.typography.labelSmall,
                    fontSize = 8.sp,
                    color = when {
                        status == DayStatus.COMPLETED -> CompletedGreen
                        dayNumber == currentDay -> Crimson
                        else -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
                    },
                    fontWeight = if (dayNumber == currentDay) FontWeight.Bold else FontWeight.Normal
                )
            }
        }
    }
}

@Composable
private fun SelectedDateDetails(
    date: LocalDate,
    planStartDate: LocalDate,
    currentDay: Int,
    planType: PlanType,
    allProgress: List<DayProgress>,
    schedule: List<ScheduledWorkout>,
    onMarkAsRest: (Int) -> Unit,
    onMarkAsComplete: (Int) -> Unit,
    onMarkAsSkipped: (Int) -> Unit,
    onReset: (Int) -> Unit,
    onClose: () -> Unit
) {
    val daysSinceStart = ChronoUnit.DAYS.between(planStartDate, date).toInt() + 1
    val dayNumber = if (daysSinceStart in 1..90) daysSinceStart else null
    
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = date.format(DateTimeFormatter.ofPattern("EEEE, MMM d")),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    if (dayNumber != null) {
                        Text(
                            text = "Day $dayNumber of 90",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                        )
                    }
                }
                IconButton(onClick = onClose) {
                    Icon(Icons.Default.Close, "Close")
                }
            }
            
            Spacer(modifier = Modifier.height(12.dp))
            
            if (dayNumber != null) {
                val scheduled = schedule.getOrNull(dayNumber - 1)
                val progress = allProgress.find { it.dayNumber == dayNumber }
                
                if (scheduled != null) {
                    // Workout info
                    Text(
                        text = scheduled.workout.name,
                        style = MaterialTheme.typography.titleMedium,
                        color = getCategoryColor(scheduled.workout.category)
                    )
                    Text(
                        text = "${scheduled.workout.duration} min • ${scheduled.workout.category.name}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                    )
                    
                    if (scheduled.secondaryWorkout != null) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "+ ${scheduled.secondaryWorkout.name}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = CardioColor
                        )
                    }
                    
                    Spacer(modifier = Modifier.height(16.dp))
                    
                    // Status buttons
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        StatusButton(
                            text = "Complete",
                            icon = Icons.Default.Check,
                            color = CompletedGreen,
                            isSelected = progress?.status == DayStatus.COMPLETED,
                            modifier = Modifier.weight(1f),
                            onClick = { onMarkAsComplete(dayNumber) }
                        )
                        StatusButton(
                            text = "Rest",
                            icon = Icons.Default.Hotel,
                            color = RestBlue,
                            isSelected = progress?.status == DayStatus.REST_DAY,
                            modifier = Modifier.weight(1f),
                            onClick = { onMarkAsRest(dayNumber) }
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        StatusButton(
                            text = "Skip",
                            icon = Icons.Default.SkipNext,
                            color = SkippedYellow,
                            isSelected = progress?.status == DayStatus.SKIPPED,
                            modifier = Modifier.weight(1f),
                            onClick = { onMarkAsSkipped(dayNumber) }
                        )
                        StatusButton(
                            text = "Reset",
                            icon = Icons.Default.Refresh,
                            color = PendingGray,
                            isSelected = progress?.status == DayStatus.PENDING,
                            modifier = Modifier.weight(1f),
                            onClick = { onReset(dayNumber) }
                        )
                    }
                    
                    // Show completion date if completed
                    progress?.completedDate?.let { completedDate ->
                        if (progress.status == DayStatus.COMPLETED) {
                            Spacer(modifier = Modifier.height(12.dp))
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(
                                        CompletedGreen.copy(alpha = 0.15f),
                                        RoundedCornerShape(8.dp)
                                    )
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    Icons.Default.CheckCircle,
                                    null,
                                    tint = CompletedGreen,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Completed on ${completedDate.format(DateTimeFormatter.ofPattern("MMM d, yyyy"))}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = CompletedGreen,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    }
                }
            } else {
                Text(
                    text = if (date < planStartDate) {
                        "Before plan start date"
                    } else {
                        "After plan end date"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                )
            }
        }
    }
}

@Composable
private fun StatusButton(
    text: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    color: Color,
    isSelected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Button(
        onClick = onClick,
        modifier = modifier.height(48.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = if (isSelected) color else color.copy(alpha = 0.2f),
            contentColor = if (isSelected) PureWhite else color
        )
    ) {
        Icon(
            icon,
            null,
            modifier = Modifier.size(18.dp)
        )
        Spacer(modifier = Modifier.width(4.dp))
        Text(text, style = MaterialTheme.typography.labelMedium)
    }
}

@Composable
private fun JourneyCalendarGrid(
    totalDays: Int,
    currentDay: Int,
    progress: List<DayProgress>,
    schedule: List<ScheduledWorkout>,
    onWorkoutClick: (Int) -> Unit
) {
    // Build workout sequence list - only workouts with sequence numbers
    val workoutSequences = progress
        .filter { it.workoutSequenceNumber != null }
        .sortedBy { it.workoutSequenceNumber }
    
    val totalWeeks = (totalDays + 6) / 7
    
    // Find current workout sequence week (if current day has a sequence)
    val currentDaySequence = progress.find { it.dayNumber == currentDay }?.workoutSequenceNumber
    val currentSequenceWeek = currentDaySequence?.let { (it - 1) / 7 } ?: 0
    
    val lazyListState = rememberLazyListState()
    
    // Phase colors
    val phase1Color = ResistanceColor.copy(alpha = 0.08f)
    val phase2Color = CardioColor.copy(alpha = 0.08f)
    val phase3Color = PlyoColor.copy(alpha = 0.08f)
    val recoveryColor = RecoveryColor.copy(alpha = 0.12f)
    
    // Auto-scroll to current sequence week
    LaunchedEffect(currentSequenceWeek, lazyListState) {
        kotlinx.coroutines.delay(100)
        val layoutInfo = lazyListState.layoutInfo
        val viewportHeight = layoutInfo.viewportSize.height
        val estimatedItemHeight = viewportHeight.div(5)
        val centerOffset = viewportHeight.div(2) - estimatedItemHeight.div(2)
        
        lazyListState.animateScrollToItem(
            index = currentSequenceWeek.coerceIn(0, totalWeeks - 1),
            scrollOffset = -centerOffset.coerceAtLeast(0)
        )
    }
    
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
    ) {
        // Header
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
                LegendItem(color = CompletedGreen, label = "Done")
            }
        }
        
        // Scrollable journey grid with phases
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
                val isCurrentWeekRow = week == currentSequenceWeek
                
                Column {
                    // Phase headers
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
                        // Week number
                        Text(
                            text = "W$weekNum",
                            style = MaterialTheme.typography.labelSmall,
                            fontSize = 9.sp,
                            fontWeight = if (isCurrentWeekRow) FontWeight.Bold else FontWeight.Normal,
                            color = if (isCurrentWeekRow) Crimson 
                                   else MaterialTheme.colorScheme.onBackground.copy(alpha = 0.4f),
                            modifier = Modifier.width(24.dp)
                        )
                        
                        // Days in week (by workout sequence, not calendar day)
                        Row(
                            modifier = Modifier.weight(1f),
                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            for (dayOfWeek in 0 until 7) {
                                val workoutSeqNum = week * 7 + dayOfWeek + 1
                                if (workoutSeqNum <= totalDays) {
                                    // Find the progress entry with this workout sequence number
                                    val workoutProgress = progress.find { it.workoutSequenceNumber == workoutSeqNum }
                                    JourneyDayCell(
                                        dayNumber = workoutProgress?.dayNumber ?: 0,
                                        workoutSequenceNumber = workoutSeqNum,
                                        status = workoutProgress?.status ?: DayStatus.PENDING,
                                        isCurrentDay = workoutProgress?.dayNumber == currentDay,
                                        modifier = Modifier.weight(1f),
                                        onClick = { 
                                            // Only allow clicking on completed workouts
                                            if (workoutProgress?.status == DayStatus.COMPLETED) {
                                                onWorkoutClick(workoutSeqNum)
                                            }
                                        }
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
private fun JourneyDayCell(
    dayNumber: Int,
    workoutSequenceNumber: Int,
    status: DayStatus,
    isCurrentDay: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit = {}
) {
    // Show cell for this workout sequence number
    // If no workout has been assigned this sequence yet (dayNumber == 0), show as pending
    val hasWorkout = dayNumber > 0
    
    val backgroundColor = when {
        isCurrentDay && hasWorkout -> Crimson
        status == DayStatus.COMPLETED && hasWorkout -> CompletedGreen
        !hasWorkout -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f)
        else -> MaterialTheme.colorScheme.surfaceVariant
    }
    
    val textColor = when {
        isCurrentDay && hasWorkout -> PureWhite
        status == DayStatus.COMPLETED && hasWorkout -> PureWhite
        !hasWorkout -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.2f)
        else -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
    }
    
    Box(
        modifier = modifier
            .aspectRatio(1f)
            .clip(CircleShape)
            .background(backgroundColor)
            .clickable(enabled = hasWorkout && status == DayStatus.COMPLETED) { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = workoutSequenceNumber.toString(),
            style = MaterialTheme.typography.labelSmall,
            fontSize = 10.sp,
            color = textColor,
            fontWeight = if (isCurrentDay && hasWorkout) FontWeight.Bold else FontWeight.Normal
        )
    }
}

@Composable
private fun LegendItem(color: Color, label: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Box(
            modifier = Modifier
                .size(12.dp)
                .background(color, CircleShape)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontSize = 10.sp,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
        )
    }
}

@Composable
private fun UpcomingWorkoutsSection(
    currentDay: Int,
    schedule: List<ScheduledWorkout>,
    allProgress: List<DayProgress>,
    planType: PlanType,
    repository: WorkoutRepository,
    onSwapRequest: (Int) -> Unit
) {
    val scope = rememberCoroutineScope()
    
    // Get next workout sequences (not calendar days)
    val maxCompletedSeq = allProgress.mapNotNull { it.workoutSequenceNumber }.maxOrNull() ?: 0
    val nextWorkoutSeq = maxCompletedSeq + 1
    
    // Show next 7 workouts in the program sequence
    val upcomingWorkouts = (nextWorkoutSeq until (nextWorkoutSeq + 7).coerceAtMost(91))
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
            Column {
                Text(
                    text = "NEXT WORKOUTS",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f),
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp
                )
                Text(
                    text = "Your upcoming program schedule",
                    style = MaterialTheme.typography.labelSmall,
                    fontSize = 9.sp,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
                )
            }
        }
        Spacer(modifier = Modifier.height(12.dp))
        
        upcomingWorkouts.forEach { (seqNum, scheduled) ->
            UpcomingWorkoutSequenceCard(
                workoutSequenceNumber = seqNum,
                scheduledWorkout = scheduled,
                onMarkComplete = {
                    scope.launch {
                        // Mark the next pending day as complete with this sequence
                        val nextPendingDay = allProgress
                            .filter { it.status == DayStatus.PENDING }
                            .minByOrNull { it.dayNumber }
                        nextPendingDay?.let { dayProg ->
                            repository.markDayComplete(dayProg.dayNumber, planType)
                        }
                    }
                }
            )
            Spacer(modifier = Modifier.height(8.dp))
        }
    }
}

@Composable
private fun UpcomingWorkoutSequenceCard(
    workoutSequenceNumber: Int,
    scheduledWorkout: ScheduledWorkout,
    onMarkComplete: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                // Workout number badge
                Box(
                    modifier = Modifier
                        .size(48.dp)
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
                            fontSize = 9.sp,
                            color = getCategoryColor(scheduledWorkout.workout.category),
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
                
                Spacer(modifier = Modifier.width(12.dp))
                
                // Workout details
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = scheduledWorkout.workout.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Surface(
                            color = getCategoryColor(scheduledWorkout.workout.category).copy(alpha = 0.2f),
                            shape = RoundedCornerShape(4.dp)
                        ) {
                            Text(
                                text = scheduledWorkout.workout.category.name,
                                style = MaterialTheme.typography.labelSmall,
                                fontSize = 9.sp,
                                color = getCategoryColor(scheduledWorkout.workout.category),
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "${scheduledWorkout.workout.duration} min",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                        )
                    }
                    
                    // Secondary workout if exists
                    scheduledWorkout.secondaryWorkout?.let { secondary ->
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "+ ${secondary.name}",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Medium,
                                color = CardioColor
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "${secondary.duration} min",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
                            )
                        }
                    }
                }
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
