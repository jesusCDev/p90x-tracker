package com.allvens.p90xtracker.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.LocalSize
import androidx.glance.action.clickable
import androidx.glance.action.actionStartActivity
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.allvens.p90xtracker.MainActivity
import com.allvens.p90xtracker.data.model.DayStatus
import com.allvens.p90xtracker.data.model.WorkoutCategory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import androidx.compose.ui.graphics.Color

// Colors as Compose Color for Glance ColorProvider(Color) overload
private val Charcoal = Color(0xFF171717)
private val Graphite = Color(0xFF262626)
private val CompletedGreen = Color(0xFF22C55E)
private val SkippedYellow = Color(0xFFFACC15)
private val RestBlue = Color(0xFF3B82F6)
private val PendingGray = Color(0xFF525252)
private val CrimsonColor = Color(0xFFDC2626)
private val WhiteColor = Color(0xFFFFFFFF)
private val LightGray = Color(0xFFA3A3A3)
private val MediumGray = Color(0xFF737373)

// Category colors
private val ResistanceColor = Color(0xFFDC2626)
private val CardioColor = Color(0xFFF97316)
private val YogaColor = Color(0xFF8B5CF6)
private val CoreColor = Color(0xFFEC4899)
private val PlyoColor = Color(0xFFFACC15)
private val MartialArtsColor = Color(0xFF14B8A6)
private val StretchColor = Color(0xFF06B6D4)
private val RecoveryColor = Color(0xFF6366F1)

class WorkoutWidget : GlanceAppWidget() {

    companion object {
        private val COMPACT = DpSize(250.dp, 48.dp)
        private val FULL = DpSize(250.dp, 100.dp)
    }

    override val sizeMode = SizeMode.Responsive(setOf(COMPACT, FULL))

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val state = try {
            withContext(Dispatchers.IO) { loadWidgetState(context) }
        } catch (_: Exception) {
            null
        }
        provideContent {
            GlanceTheme {
                val size = LocalSize.current
                if (state != null) {
                    if (size.height >= 100.dp) {
                        WidgetContent(state)
                    } else {
                        CompactWidgetContent(state)
                    }
                } else {
                    NoPlanContent()
                }
            }
        }
    }
}

@Composable
private fun WidgetContent(state: WidgetState) {
    Box(
        modifier = GlanceModifier
            .fillMaxSize()
            .cornerRadius(16.dp)
            .background(ColorProvider(Charcoal))
            .clickable(actionStartActivity<MainActivity>())
            .padding(12.dp)
    ) {
        Column(modifier = GlanceModifier.fillMaxSize()) {
            // Row 1: Category pill + AB | Week + progress
            Row(
                modifier = GlanceModifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Left: category pill (or DONE pill) + AB tag
                Row(
                    modifier = GlanceModifier.defaultWeight(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (state.todayCompleted) {
                        Box(
                            modifier = GlanceModifier
                                .cornerRadius(4.dp)
                                .background(ColorProvider(CompletedGreen))
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = "\u2713 DONE",
                                style = TextStyle(
                                    color = ColorProvider(WhiteColor),
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            )
                        }
                    } else {
                        state.workoutCategory?.let { category ->
                            Box(
                                modifier = GlanceModifier
                                    .cornerRadius(4.dp)
                                    .background(ColorProvider(categoryColor(category)))
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = category.name,
                                    style = TextStyle(
                                        color = ColorProvider(WhiteColor),
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                )
                            }
                        }
                        if (state.hasAbRipper) {
                            Text(
                                text = "  +AB",
                                style = TextStyle(
                                    color = ColorProvider(CrimsonColor),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            )
                        }
                    }
                }

                // Right: week + progress
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = "W${state.currentWeek}",
                        style = TextStyle(
                            color = ColorProvider(WhiteColor),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        )
                    )
                    Text(
                        text = "${state.completedCount}/${state.totalDays}",
                        style = TextStyle(
                            color = ColorProvider(LightGray),
                            fontSize = 11.sp
                        )
                    )
                }
            }

            Spacer(modifier = GlanceModifier.height(6.dp))

            // Row 2: Workout name
            Text(
                text = state.workoutName,
                style = TextStyle(
                    color = ColorProvider(WhiteColor),
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold
                ),
                maxLines = 1
            )

            Spacer(modifier = GlanceModifier.defaultWeight())

            // Row 3: Last 9 days — evenly spaced
            Row(
                modifier = GlanceModifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                state.recentDays.forEach { day ->
                    Box(
                        modifier = GlanceModifier.defaultWeight(),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = GlanceModifier
                                .size(if (day.isToday) 14.dp else 10.dp)
                                .cornerRadius(7.dp)
                                .background(ColorProvider(
                                    if (day.isToday && !state.todayCompleted) CrimsonColor
                                    else dotColor(day.status)
                                ))
                        ) {}
                    }
                }
            }
        }
    }
}

@Composable
private fun CompactWidgetContent(state: WidgetState) {
    val accentColor = if (state.todayCompleted) CompletedGreen
        else state.workoutCategory?.let { categoryColor(it) } ?: MediumGray

    Box(
        modifier = GlanceModifier
            .fillMaxSize()
            .cornerRadius(16.dp)
            .background(ColorProvider(Charcoal))
            .clickable(actionStartActivity<MainActivity>())
            .padding(horizontal = 14.dp, vertical = 8.dp)
    ) {
        Row(
            modifier = GlanceModifier.fillMaxSize(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Category accent bar — thin vertical stripe
            Box(
                modifier = GlanceModifier
                    .width(4.dp)
                    .height(30.dp)
                    .cornerRadius(2.dp)
                    .background(ColorProvider(accentColor))
            ) {}

            // Workout info
            Column(
                modifier = GlanceModifier
                    .defaultWeight()
                    .padding(start = 10.dp, end = 8.dp)
            ) {
                Text(
                    text = state.workoutName,
                    style = TextStyle(
                        color = ColorProvider(WhiteColor),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    maxLines = 1
                )
                Text(
                    text = if (state.todayCompleted) "\u2713 Complete"
                        else buildString {
                            state.workoutCategory?.let { append(it.name) }
                            if (state.hasAbRipper) append(" +AB")
                        }.ifEmpty { "Rest Day" },
                    style = TextStyle(
                        color = ColorProvider(
                            if (state.todayCompleted) CompletedGreen else LightGray
                        ),
                        fontSize = 11.sp
                    ),
                    maxLines = 1
                )
            }

            // Week badge
            Box(
                modifier = GlanceModifier
                    .cornerRadius(8.dp)
                    .background(ColorProvider(Graphite))
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "W${state.currentWeek}",
                    style = TextStyle(
                        color = ColorProvider(WhiteColor),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                )
            }
        }
    }
}

@Composable
private fun NoPlanContent() {
    Box(
        modifier = GlanceModifier
            .fillMaxSize()
            .cornerRadius(16.dp)
            .background(ColorProvider(Charcoal))
            .clickable(actionStartActivity<MainActivity>())
            .padding(16.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = "Tap to start a plan",
            style = TextStyle(
                color = ColorProvider(LightGray),
                fontSize = 14.sp
            )
        )
    }
}

private fun dotColor(status: DayStatus): Color = when (status) {
    DayStatus.COMPLETED -> CompletedGreen
    DayStatus.SKIPPED -> SkippedYellow
    DayStatus.REST_DAY -> RestBlue
    DayStatus.PENDING -> PendingGray
}

private fun categoryColor(category: WorkoutCategory): Color = when (category) {
    WorkoutCategory.RESISTANCE -> ResistanceColor
    WorkoutCategory.CARDIO -> CardioColor
    WorkoutCategory.YOGA -> YogaColor
    WorkoutCategory.CORE -> CoreColor
    WorkoutCategory.PLYOMETRICS -> PlyoColor
    WorkoutCategory.MARTIAL_ARTS -> MartialArtsColor
    WorkoutCategory.STRETCH -> StretchColor
    WorkoutCategory.RECOVERY -> RecoveryColor
}

object WidgetUpdater {
    suspend fun requestUpdate(context: Context) {
        // NonCancellable prevents this from being cancelled during Compose recomposition.
        // applicationContext survives Activity lifecycle changes.
        withContext(NonCancellable + Dispatchers.IO) {
            try {
                val appContext = context.applicationContext
                val manager = GlanceAppWidgetManager(appContext)
                val widget = WorkoutWidget()
                manager.getGlanceIds(WorkoutWidget::class.java).forEach { id ->
                    widget.update(appContext, id)
                }
            } catch (_: Exception) {}
        }
    }
}
