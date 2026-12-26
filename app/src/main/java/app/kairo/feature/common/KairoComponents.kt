package app.kairo.feature.common

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.kairo.R
import app.kairo.core.designsystem.HabitIcons
import app.kairo.core.designsystem.KairoButtonStyles
import app.kairo.core.designsystem.KairoCornerRadius
import app.kairo.core.designsystem.KairoIcons
import app.kairo.core.designsystem.KairoMotion
import app.kairo.core.designsystem.KairoSpacing
import app.kairo.core.designsystem.KairoSwatchUtils
import app.kairo.core.designsystem.KairoTheme
import app.kairo.core.model.AuditEventType
import app.kairo.core.model.CompletionSource
import app.kairo.core.model.FrequencyType
import app.kairo.core.model.HabitMetrics
import app.kairo.core.model.HabitSchedule
import app.kairo.core.model.HabitStatus
import app.kairo.core.model.OccurrenceStatus
import app.kairo.core.model.TimeWindow
import app.kairo.core.scheduling.EvaluatedHabitState
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

@Composable
fun KairoTopBar(
    title: String,
    subtitle: String? = null,
    onBack: (() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {}
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = KairoSpacing.screenHorizontal, vertical = KairoSpacing.sm),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (onBack != null) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.size(KairoSpacing.minTouchTarget)
                ) {
                    Icon(
                        imageVector = KairoIcons.Back,
                        contentDescription = "Back",
                        tint = KairoTheme.colors.textPrimary
                    )
                }
                Spacer(Modifier.width(4.dp))
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = KairoTheme.typography.pageTitle,
                    color = KairoTheme.colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        style = KairoTheme.typography.secondary,
                        color = KairoTheme.colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                content = actions
            )
        }
        HorizontalDivider(thickness = 0.5.dp, color = KairoTheme.colors.borderMuted.copy(alpha = 0.7f))
    }
}

@Composable
fun KairoFilterPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = KairoTheme.colors
    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(KairoCornerRadius.pill),
        color = if (selected) colors.textPrimary else Color.Transparent,
        border = BorderStroke(
            width = 1.dp,
            color = if (selected) colors.textPrimary else colors.borderMuted
        )
    ) {
        Text(
            text = label,
            style = KairoTheme.typography.metadata,
            color = if (selected) colors.background else colors.textSecondary,
            modifier = Modifier.padding(horizontal = 13.dp, vertical = 7.dp)
        )
    }
}

@Composable
fun HabitIconBadge(
    iconName: String,
    accentColor: Color,
    size: Dp = 36.dp,
    iconSize: Dp = 18.dp
) {
    val isDark = KairoTheme.colors.isDark
    val effectiveTint = KairoSwatchUtils.adaptForSurface(accentColor, isDark)
    val bgAlpha = if (isDark) 0.14f else 0.13f
    Box(
        modifier = Modifier
            .size(size)
            .clip(RoundedCornerShape(KairoCornerRadius.xs))
            .background(effectiveTint.copy(alpha = bgAlpha)),
        contentAlignment = Alignment.Center
    ) {
        Image(
            painter = painterResource(HabitIcons.drawableFor(iconName)),
            contentDescription = null,
            colorFilter = ColorFilter.tint(effectiveTint),
            modifier = Modifier.size(iconSize)
        )
    }
}

/**
 * Minimal, unmistakable completion control:
 * - Completed / Restored: solid filled circle with crisp contrast-aware checkmark
 * - Multi-daily partial progress: live segmented arc + actual/expected fraction
 * - Available (not completed): clean hollow ring
 * - Upcoming / Inactive: quiet muted ring
 * - Paused / Excused: subtle horizontal bar
 */
@Composable
fun HabitCheckControl(
    status: OccurrenceStatus,
    canComplete: Boolean,
    habitName: String,
    accentColor: Color,
    expectedCount: Int = 1,
    actualCount: Int = 0,
    onClick: () -> Unit
) {
    val colors = KairoTheme.colors
    val reducedMotion = KairoTheme.reducedMotion
    val haptics = LocalHapticFeedback.current
    val isDone = status == OccurrenceStatus.COMPLETED || status == OccurrenceStatus.RESTORED
    val effectiveAccent = KairoSwatchUtils.adaptForSurface(accentColor, colors.isDark)

    val fillTarget = when {
        status == OccurrenceStatus.RESTORED -> colors.statusRestored
        isDone -> colors.statusCompleted
        else -> Color.Transparent
    }
    val fillColor by animateColorAsState(
        targetValue = fillTarget,
        animationSpec = tween(durationMillis = if (reducedMotion) 0 else KairoMotion.fastMs),
        label = "habitCheckFill"
    )
    val checkScale by animateFloatAsState(
        targetValue = if (isDone) 1.06f else 1f,
        animationSpec = if (reducedMotion) tween(0) else spring(dampingRatio = Spring.DampingRatioMediumBouncy),
        label = "habitCheckScale"
    )
    val ringColor = when {
        isDone -> fillColor
        canComplete -> effectiveAccent
        status == OccurrenceStatus.MISSED -> colors.statusMissed.copy(alpha = 0.7f)
        else -> colors.borderStrong
    }
    val desc = if (isDone) "Undo $habitName" else "Complete $habitName"
    val showPartialArc = !isDone && expectedCount > 1 && actualCount > 0

    Box(
        modifier = Modifier
            .size(KairoSpacing.minTouchTarget)
            .clip(CircleShape)
            .clickable {
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                onClick()
            }
            .semantics { contentDescription = desc },
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(28.dp)
                .scale(checkScale)
                .clip(CircleShape)
                .background(fillColor)
                .then(
                    if (!showPartialArc) {
                        Modifier.border(
                            width = if (isDone) 0.dp else if (canComplete) 2.dp else 1.5.dp,
                            color = ringColor,
                            shape = CircleShape
                        )
                    } else Modifier
                ),
            contentAlignment = Alignment.Center
        ) {
            if (showPartialArc) {
                val track = colors.borderStrong
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val strokePx = 2.5.dp.toPx()
                    val inset = strokePx / 2f
                    val arcSize = Size(size.width - strokePx, size.height - strokePx)
                    drawArc(
                        color = track,
                        startAngle = -90f,
                        sweepAngle = 360f,
                        useCenter = false,
                        topLeft = Offset(inset, inset),
                        size = arcSize,
                        style = Stroke(width = strokePx)
                    )
                    drawArc(
                        color = effectiveAccent,
                        startAngle = -90f,
                        sweepAngle = 360f * (actualCount.toFloat() / expectedCount.toFloat()).coerceIn(0f, 1f),
                        useCenter = false,
                        topLeft = Offset(inset, inset),
                        size = arcSize,
                        style = Stroke(width = strokePx, cap = StrokeCap.Round)
                    )
                }
                Text(
                    text = "$actualCount/$expectedCount",
                    style = KairoTheme.typography.metadata.copy(fontSize = 9.sp),
                    color = effectiveAccent
                )
            } else {
                when {
                    isDone -> {
                        Icon(
                            imageVector = KairoIcons.Check,
                            contentDescription = null,
                            tint = colors.onAccentPrimary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    status == OccurrenceStatus.PAUSED || status == OccurrenceStatus.EXCUSED -> {
                        Box(
                            modifier = Modifier
                                .width(10.dp)
                                .height(2.dp)
                                .background(colors.textMuted)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun StatusPill(
    status: OccurrenceStatus,
    modifier: Modifier = Modifier
) {
    val colors = KairoTheme.colors
    val (label, tone, iconRes) = when (status) {
        OccurrenceStatus.AVAILABLE -> Triple("Open", colors.statusAvailable, R.drawable.ic_status_open_ring)
        OccurrenceStatus.COMPLETED -> Triple("Done", colors.statusCompleted, R.drawable.ic_status_check)
        OccurrenceStatus.RESTORED -> Triple("Restored", colors.statusRestored, R.drawable.ic_status_restored)
        OccurrenceStatus.UPCOMING -> Triple("Later", colors.statusUpcoming, R.drawable.ic_status_upcoming)
        OccurrenceStatus.MISSED -> Triple("Missed", colors.statusMissed, R.drawable.ic_status_missed)
        OccurrenceStatus.EXCUSED -> Triple("Excused", colors.statusExcused, R.drawable.ic_status_paused)
        OccurrenceStatus.PAUSED -> Triple("Paused", colors.statusPaused, R.drawable.ic_status_paused)
    }

    Row(
        modifier = modifier
            .clip(RoundedCornerShape(KairoCornerRadius.pill))
            .background(tone.copy(alpha = 0.12f))
            .padding(horizontal = 8.dp, vertical = 3.dp)
            .semantics { contentDescription = label },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Image(
            painter = painterResource(iconRes),
            contentDescription = null,
            colorFilter = ColorFilter.tint(tone),
            modifier = Modifier.size(11.dp)
        )
        Text(
            text = label,
            style = KairoTheme.typography.metadata,
            color = tone
        )
    }
}

@Composable
fun EditorialRingGauge(
    progress: Float,
    accentColor: Color,
    trackColor: Color,
    size: Dp = 76.dp,
    strokeWidth: Dp = 7.dp,
    centerContent: @Composable () -> Unit
) {
    Box(
        modifier = Modifier.size(size),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.size(size)) {
            val strokePx = strokeWidth.toPx()
            val inset = strokePx / 2f
            val arcSize = Size(this.size.width - strokePx, this.size.height - strokePx)
            drawArc(
                color = trackColor,
                startAngle = -90f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = Stroke(width = strokePx, cap = StrokeCap.Round)
            )
            val clamped = progress.coerceIn(0f, 1f)
            if (clamped > 0f) {
                drawArc(
                    color = accentColor,
                    startAngle = -90f,
                    sweepAngle = 360f * clamped,
                    useCenter = false,
                    topLeft = Offset(inset, inset),
                    size = arcSize,
                    style = Stroke(width = strokePx, cap = StrokeCap.Round)
                )
            }
        }
        centerContent()
    }
}

@Composable
fun EmptyStateView(
    title: String,
    body: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null
) {
    val colors = KairoTheme.colors
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = KairoSpacing.xl, horizontal = KairoSpacing.lg),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(KairoSpacing.xs)
    ) {
        if (icon != null) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(colors.surfaceSecondary),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = colors.accentPrimary,
                    modifier = Modifier.size(22.dp)
                )
            }
        } else {
            Canvas(modifier = Modifier.size(44.dp)) {
                drawArc(
                    color = colors.borderStrong,
                    startAngle = 20f,
                    sweepAngle = 260f,
                    useCenter = false,
                    style = Stroke(width = 3.5.dp.toPx(), cap = StrokeCap.Round)
                )
                drawArc(
                    color = colors.accentPrimary,
                    startAngle = -68f,
                    sweepAngle = 72f,
                    useCenter = false,
                    style = Stroke(width = 4.5.dp.toPx(), cap = StrokeCap.Round)
                )
            }
        }
        Spacer(Modifier.height(2.dp))
        Text(
            text = title,
            style = KairoTheme.typography.sectionTitle,
            color = colors.textPrimary,
            textAlign = TextAlign.Center
        )
        if (body.isNotBlank()) {
            Text(
                text = body,
                style = KairoTheme.typography.secondary,
                color = colors.textSecondary,
                textAlign = TextAlign.Center
            )
        }
        if (actionLabel != null && onAction != null) {
            Spacer(Modifier.height(KairoSpacing.xs))
            Button(
                onClick = onAction,
                colors = KairoButtonStyles.primary(),
                modifier = Modifier.height(KairoSpacing.minTouchTarget)
            ) {
                Text(actionLabel)
            }
        }
    }
}

val KAIRO_MOOD_TAGS: List<String> = listOf("Focused", "Energized", "Steady", "Tough", "Rushed")

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CompletionReflectionDialog(
    habitName: String,
    initialNote: String,
    initialMood: String,
    onDismiss: () -> Unit,
    onSave: (note: String, moodTag: String) -> Unit
) {
    val colors = KairoTheme.colors
    var note by remember { mutableStateOf(initialNote) }
    var mood by remember { mutableStateOf(initialMood) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.surfacePrimary,
        title = {
            Text("Check-in: $habitName", style = KairoTheme.typography.sectionTitle, color = colors.textPrimary)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(KairoSpacing.sm)) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    KAIRO_MOOD_TAGS.forEach { tag ->
                        KairoFilterPill(
                            label = tag,
                            selected = mood == tag,
                            onClick = { mood = if (mood == tag) "" else tag }
                        )
                    }
                }
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("Note") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(note, mood) },
                colors = KairoButtonStyles.primary()
            ) { Text("Save") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel", color = colors.textSecondary) }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun KairoTimePickerDialog(
    initialTime: LocalTime,
    title: String,
    onDismiss: () -> Unit,
    onConfirm: (LocalTime) -> Unit
) {
    val state = rememberTimePickerState(
        initialHour = initialTime.hour,
        initialMinute = initialTime.minute,
        is24Hour = false
    )
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = KairoTheme.colors.surfacePrimary,
        title = {
            Text(title, style = KairoTheme.typography.sectionTitle, color = KairoTheme.colors.textPrimary)
        },
        text = {
            TimePicker(state = state)
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(LocalTime.of(state.hour, state.minute)) }) {
                Text("Apply", color = KairoTheme.colors.accentPrimary)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = KairoTheme.colors.textSecondary)
            }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun KairoDatePickerDialog(
    initialDate: LocalDate,
    onDismiss: () -> Unit,
    onConfirm: (LocalDate) -> Unit
) {
    val initialMillis = initialDate.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
    val state = rememberDatePickerState(initialSelectedDateMillis = initialMillis)
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                onClick = {
                    val millis = state.selectedDateMillis ?: initialMillis
                    val date = Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate()
                    onConfirm(date)
                }
            ) {
                Text("Select", color = KairoTheme.colors.accentPrimary)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = KairoTheme.colors.textSecondary)
            }
        }
    ) {
        DatePicker(state = state)
    }
}

object KairoFormatters {
    private val timeFormatter = DateTimeFormatter.ofPattern("h:mm a")
    private val shortDateFormatter = DateTimeFormatter.ofPattern("MMM d, yyyy")
    private val headerDateFormatter = DateTimeFormatter.ofPattern("EEEE, MMM d")

    fun formatTime(time: LocalTime): String = time.format(timeFormatter)

    fun formatWindow(window: TimeWindow): String {
        val base = "${formatTime(window.startTime)} - ${formatTime(window.endTime)}"
        return if (window.isOvernight) "$base (+1d)" else base
    }

    fun formatWindowsSummary(windows: List<TimeWindow>): String {
        val enabled = windows.filter { it.enabled }
        if (enabled.isEmpty()) return "Anytime"
        val strictLabel = if (enabled.any { it.strictMode }) "Strict" else "Flexible"
        val first = formatWindow(enabled.first())
        return if (enabled.size == 1) "$first, $strictLabel" else "$first (+${enabled.size - 1}), $strictLabel"
    }

    fun formatScheduleSummary(schedule: HabitSchedule?): String {
        if (schedule == null) return "Daily"
        return when (schedule.frequencyType) {
            FrequencyType.DAILY -> "Daily"
            FrequencyType.SELECTED_WEEKDAYS -> {
                if (schedule.selectedWeekdays.size == 7) "Daily"
                else schedule.selectedWeekdays
                    .sortedBy { it.value }
                    .joinToString(", ") { it.getDisplayName(TextStyle.SHORT, Locale.getDefault()) }
            }
            FrequencyType.WEEKLY_TARGET -> "${schedule.weeklyTarget}x / week"
            FrequencyType.EVERY_X_DAYS -> "Every ${schedule.intervalDays} days"
            FrequencyType.CUSTOM -> {
                val base = if (schedule.cycleWeeks >= 2) "2-wk cycle" else "Custom"
                if (schedule.dailyTargetCount > 1) "$base (${schedule.dailyTargetCount}x/day)" else base
            }
        }
    }

    fun formatHeaderDate(date: LocalDate): String = date.format(headerDateFormatter)

    fun formatShortDate(date: LocalDate): String = date.format(shortDateFormatter)

    fun dayShortLabel(day: DayOfWeek): String =
        day.getDisplayName(TextStyle.SHORT, Locale.getDefault())

    fun formatStreakUnit(value: Int, isWeeklyTarget: Boolean): String =
        if (isWeeklyTarget) "${value}w" else "${value}d"

    fun formatHabitMomentum(metrics: HabitMetrics): String {
        return when {
            metrics.isWeeklyTargetHabit && metrics.currentStreak == 0 && metrics.currentWeekCompleted > 0 ->
                "${metrics.currentWeekCompleted}/${metrics.currentWeekTarget} wk"
            metrics.isWeeklyTargetHabit -> "${metrics.currentStreak}w"
            else -> "${metrics.currentStreak}d"
        }
    }

    fun formatBestActive(evaluated: EvaluatedHabitState?): String {
        if (evaluated == null) return "0d"
        return formatHabitMomentum(evaluated.metrics)
    }

    fun formatMinutesLeft(closesAtMillis: Long?, nowMillis: Long): String? {
        val target = closesAtMillis ?: return null
        val mins = ((target - nowMillis) / 60_000L).coerceAtLeast(0L)
        if (mins > 180L) return null
        return if (mins < 60L) "Closes ${mins}m" else "Closes ${mins / 60}h ${mins % 60}m"
    }

    fun formatCompletionSource(source: CompletionSource, restored: Boolean = false): String = when (source) {
        CompletionSource.WIDGET -> "Widget"
        CompletionSource.APPLICATION -> "In app"
        CompletionSource.NOTIFICATION -> "Notification"
        CompletionSource.MANUAL_CORRECTION -> if (restored) "Restored" else "Manual"
    }

    fun formatHabitStatus(status: HabitStatus): String = when (status) {
        HabitStatus.ACTIVE -> "Active"
        HabitStatus.PAUSED -> "Paused"
        HabitStatus.ARCHIVED -> "Archived"
    }

    fun formatAuditEventType(type: AuditEventType): String = when (type) {
        AuditEventType.HABIT_CREATED -> "Created"
        AuditEventType.HABIT_EDITED -> "Edited"
        AuditEventType.HABIT_PAUSED -> "Paused"
        AuditEventType.HABIT_RESUMED -> "Resumed"
        AuditEventType.COMPLETION_ADDED -> "Completed"
        AuditEventType.COMPLETION_UNDONE -> "Undone"
        AuditEventType.OCCURRENCE_MISSED -> "Missed"
        AuditEventType.OCCURRENCE_RESTORED -> "Restored"
        AuditEventType.OCCURRENCE_EXCUSED -> "Excused"
        AuditEventType.SCHEDULE_CHANGED -> "Schedule updated"
        AuditEventType.MANUAL_CORRECTION -> "Manual entry"
        AuditEventType.HABIT_ARCHIVED -> "Archived"
        AuditEventType.HABIT_RESTORED_FROM_ARCHIVE -> "Unarchived"
        AuditEventType.HABIT_DELETED -> "Deleted"
        AuditEventType.BACKUP_EXPORTED -> "Backup exported"
        AuditEventType.BACKUP_IMPORTED -> "Backup imported"
    }
}
