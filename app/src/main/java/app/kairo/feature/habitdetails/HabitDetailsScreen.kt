package app.kairo.feature.habitdetails

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import app.kairo.core.designsystem.KairoButtonStyles
import app.kairo.core.designsystem.KairoIcons
import app.kairo.core.designsystem.KairoSpacing
import app.kairo.core.designsystem.KairoTheme
import app.kairo.core.model.HabitBundle
import app.kairo.core.model.HabitOccurrence
import app.kairo.core.model.HabitStatus
import app.kairo.core.model.OccurrenceStatus
import app.kairo.core.model.RestorationPreview
import app.kairo.core.model.WidgetConfig
import app.kairo.core.scheduling.EvaluatedHabitState
import app.kairo.feature.common.CompletionReflectionDialog
import app.kairo.feature.common.HabitIconBadge
import app.kairo.feature.common.KairoFormatters
import app.kairo.feature.common.KairoTopBar
import app.kairo.feature.common.StatusPill
import app.kairo.feature.habits.PauseHabitDialog
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter

@Composable
fun HabitDetailsScreen(
    state: EvaluatedHabitState,
    bundle: HabitBundle,
    boundWidgets: List<WidgetConfig>,
    today: LocalDate,
    weekStartDay: DayOfWeek,
    onBack: () -> Unit,
    onEdit: () -> Unit,
    onToggleToday: () -> Unit,
    onExcuseDate: (LocalDate) -> Unit,
    onManualCompleteDate: (LocalDate) -> Unit,
    onUndoDate: (LocalDate) -> Unit,
    onUpdateReflection: (LocalDate, String, String) -> Unit = { _, _, _ -> },
    onPreviewRestore: suspend (LocalDate) -> RestorationPreview?,
    onConfirmRestore: (LocalDate) -> Unit,
    onPause: (LocalDate, LocalDate?, String) -> Unit,
    onResume: () -> Unit,
    onArchive: () -> Unit,
    onRestoreArchived: () -> Unit,
    onDelete: () -> Unit,
    onOpenWidgetStudio: () -> Unit,
    onFeedbackMessage: (String) -> Unit
) {
    val colors = KairoTheme.colors
    val scope = rememberCoroutineScope()
    val habitColor = Color(state.habit.colorHex)
    var displayedMonth by remember { mutableStateOf(YearMonth.from(today)) }
    var selectedDate by remember { mutableStateOf<LocalDate?>(null) }
    var restoreDialog by remember { mutableStateOf<RestorationPreview?>(null) }
    var reflectionDate by remember { mutableStateOf<LocalDate?>(null) }
    var showPauseDialog by remember { mutableStateOf(false) }
    var showDeleteDialog by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
    ) {
        KairoTopBar(
            title = state.habit.name,
            subtitle = state.habit.category,
            onBack = onBack,
            actions = {
                IconButton(onClick = onOpenWidgetStudio, modifier = Modifier.size(KairoSpacing.minTouchTarget)) {
                    Icon(KairoIcons.Widget, contentDescription = "Widget", tint = colors.textPrimary)
                }
                IconButton(onClick = onEdit, modifier = Modifier.size(KairoSpacing.minTouchTarget)) {
                    Icon(KairoIcons.Edit, contentDescription = "Edit", tint = colors.textPrimary)
                }
            }
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                horizontal = KairoSpacing.screenHorizontal,
                vertical = KairoSpacing.md
            ),
            verticalArrangement = Arrangement.spacedBy(KairoSpacing.lg)
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(KairoSpacing.md)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        HabitIconBadge(
                            iconName = state.habit.iconName,
                            accentColor = habitColor,
                            size = 46.dp,
                            iconSize = 23.dp
                        )
                        Spacer(Modifier.width(KairoSpacing.sm))
                        Column(modifier = Modifier.weight(1f)) {
                            StatusPill(status = state.activeStatus)
                            val anchorLine = state.habit.cue.ifBlank { state.habit.description }
                            if (anchorLine.isNotBlank()) {
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = anchorLine,
                                    style = KairoTheme.typography.secondary,
                                    color = colors.textSecondary
                                )
                            }
                        }
                    }

                    if (state.weeklyProgress != null) {
                        val wp = state.weeklyProgress
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("This week", style = KairoTheme.typography.secondary, color = colors.textSecondary)
                                Text("${wp.completedCount} / ${wp.targetCount}", style = KairoTheme.typography.numericBadge, color = colors.accentPrimary)
                            }
                            LinearProgressIndicator(
                                progress = {
                                    if (wp.targetCount == 0) 0f
                                    else (wp.completedCount.toFloat() / wp.targetCount.toFloat()).coerceIn(0f, 1f)
                                },
                                color = habitColor,
                                trackColor = colors.surfaceSecondary,
                                modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp))
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(KairoSpacing.xs)) {
                        val isDone = state.activeStatus == OccurrenceStatus.COMPLETED || state.activeStatus == OccurrenceStatus.RESTORED
                        Button(
                            onClick = {
                                if (state.canCompleteNow || state.canUndoNow) {
                                    onToggleToday()
                                } else if (state.activeStatus == OccurrenceStatus.MISSED) {
                                    scope.launch {
                                        val prev = onPreviewRestore(state.activeDate)
                                        if (prev != null && prev.canRestore) restoreDialog = prev
                                        else onFeedbackMessage(prev?.reasonIfBlocked ?: "Cannot restore")
                                    }
                                } else {
                                    onFeedbackMessage(state.actionBlockReason ?: "Unavailable")
                                }
                            },
                            colors = KairoButtonStyles.primary(),
                            modifier = Modifier.weight(1f).height(KairoSpacing.minTouchTarget)
                        ) {
                            Text(
                                when {
                                    state.canUndoNow && !state.canCompleteNow -> "Done (Tap to Undo)"
                                    state.canCompleteNow && state.activeActualCount > 0 && state.activeExpectedCount > 1 ->
                                        "Complete (${state.activeActualCount}/${state.activeExpectedCount})"
                                    state.canCompleteNow -> "Complete"
                                    state.activeStatus == OccurrenceStatus.MISSED -> "Restore"
                                    else -> state.actionBlockReason ?: "Unavailable"
                                }
                            )
                        }
                        if (state.isScheduledOnActiveDate &&
                            state.activeStatus != OccurrenceStatus.EXCUSED &&
                            state.activeStatus != OccurrenceStatus.PAUSED
                        ) {
                            OutlinedButton(
                                onClick = { onExcuseDate(state.activeDate) },
                                border = KairoButtonStyles.subtleBorder(),
                                modifier = Modifier.height(KairoSpacing.minTouchTarget)
                            ) {
                                Text("Excuse", color = colors.textPrimary)
                            }
                        }
                    }
                }
            }

            item {
                HorizontalDivider(thickness = 0.5.dp, color = colors.borderMuted.copy(alpha = 0.6f))
                Spacer(Modifier.height(KairoSpacing.md))
                Row(modifier = Modifier.fillMaxWidth()) {
                    StatCell("Current", KairoFormatters.formatHabitMomentum(state.metrics), colors.accentPrimary, Modifier.weight(1f))
                    StatCell("Longest", KairoFormatters.formatStreakUnit(state.metrics.longestStreak, state.metrics.isWeeklyTargetHabit), colors.textPrimary, Modifier.weight(1f))
                    StatCell("14d Stability", "${(state.metrics.consistency14d * 100).toInt()}%", colors.textPrimary, Modifier.weight(1f))
                }
                Spacer(Modifier.height(KairoSpacing.sm))
                Row(modifier = Modifier.fillMaxWidth()) {
                    StatCell("Done", "${state.metrics.totalCompletions}", colors.statusCompleted, Modifier.weight(1f))
                    StatCell("Missed", "${state.metrics.totalMissed}", colors.statusMissed, Modifier.weight(1f))
                    StatCell("Rate", "${(state.metrics.completionPercentage * 100).toInt()}%", colors.statusRestored, Modifier.weight(1f))
                }
            }

            item {
                HorizontalDivider(thickness = 0.5.dp, color = colors.borderMuted.copy(alpha = 0.6f))
                Spacer(Modifier.height(KairoSpacing.sm))
                Column(verticalArrangement = Arrangement.spacedBy(KairoSpacing.sm)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = { displayedMonth = displayedMonth.minusMonths(1) }) {
                            Icon(KairoIcons.ChevronLeft, contentDescription = "Previous month", tint = colors.textPrimary)
                        }
                        Text(
                            text = displayedMonth.format(DateTimeFormatter.ofPattern("MMMM yyyy")),
                            style = KairoTheme.typography.sectionTitle,
                            color = colors.textPrimary
                        )
                        IconButton(onClick = { displayedMonth = displayedMonth.plusMonths(1) }) {
                            Icon(KairoIcons.ChevronRight, contentDescription = "Next month", tint = colors.textPrimary)
                        }
                    }

                    HabitMonthGrid(
                        month = displayedMonth,
                        weekStartDay = weekStartDay,
                        today = today,
                        startDate = state.habit.startDate,
                        occurrencesByDate = state.occurrencesByDate,
                        selectedDate = selectedDate,
                        onSelectDate = { date -> selectedDate = date }
                    )

                    val picked = selectedDate
                    if (picked != null) {
                        val occ = state.occurrencesByDate[picked]
                        val dayCompletions = bundle.completions.filter { it.localDate == picked }
                        HorizontalDivider(thickness = 0.5.dp, color = colors.borderMuted.copy(alpha = 0.5f))
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(KairoFormatters.formatShortDate(picked), style = KairoTheme.typography.bodyStrong, color = colors.textPrimary)
                                if (picked.isBefore(state.habit.startDate)) {
                                    Text("Before start", style = KairoTheme.typography.metadata, color = colors.textMuted)
                                } else if (occ != null) {
                                    StatusPill(occ.status)
                                }
                            }
                            val reflText = dayCompletions.lastOrNull()?.let { c ->
                                listOf(c.moodTag, c.note).filter { it.isNotBlank() }.joinToString(": ")
                            }.orEmpty()
                            if (reflText.isNotBlank()) {
                                Text(reflText, style = KairoTheme.typography.secondary, color = colors.accentPrimary)
                            }
                            if (!picked.isAfter(today) && !picked.isBefore(state.habit.startDate)) {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    if (occ?.status == OccurrenceStatus.MISSED) {
                                        Button(
                                            onClick = {
                                                scope.launch {
                                                    val prev = onPreviewRestore(picked)
                                                    if (prev != null && prev.canRestore) restoreDialog = prev
                                                    else onFeedbackMessage(prev?.reasonIfBlocked ?: "Cannot restore")
                                                }
                                            },
                                            colors = KairoButtonStyles.primary()
                                        ) { Text("Restore") }
                                    } else if (occ?.status == OccurrenceStatus.COMPLETED || occ?.status == OccurrenceStatus.RESTORED) {
                                        OutlinedButton(
                                            onClick = { onUndoDate(picked) },
                                            border = KairoButtonStyles.subtleBorder()
                                        ) { Text("Undo") }
                                        OutlinedButton(
                                            onClick = { reflectionDate = picked },
                                            border = KairoButtonStyles.subtleBorder()
                                        ) { Text("Note") }
                                    } else if (occ != null && occ.status != OccurrenceStatus.PAUSED) {
                                        Button(
                                            onClick = { onManualCompleteDate(picked) },
                                            colors = KairoButtonStyles.primary()
                                        ) { Text("Complete") }
                                    }
                                    if (occ != null && occ.status != OccurrenceStatus.EXCUSED && occ.status != OccurrenceStatus.PAUSED) {
                                        OutlinedButton(
                                            onClick = { onExcuseDate(picked) },
                                            border = KairoButtonStyles.subtleBorder()
                                        ) { Text("Excuse") }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            item {
                HorizontalDivider(thickness = 0.5.dp, color = colors.borderMuted.copy(alpha = 0.6f))
                Spacer(Modifier.height(KairoSpacing.sm))
                val latestSchedule = bundle.schedules.maxByOrNull { it.scheduleVersion }
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("DETAILS", style = KairoTheme.typography.metadata, color = colors.textMuted)
                    DetailRow("Schedule", KairoFormatters.formatScheduleSummary(latestSchedule))
                    DetailRow("Versions", "${bundle.schedules.size}")
                    DetailRow("Windows", KairoFormatters.formatWindowsSummary(bundle.timeWindows))
                    DetailRow(
                        "Reminders",
                        if (bundle.reminders.none { it.enabled }) "Off"
                        else bundle.reminders.filter { it.enabled }.joinToString(", ") {
                            val kind = if (it.callEnabled) "Call" else "Notif"
                            "${KairoFormatters.formatTime(it.reminderTime)} ($kind)"
                        }
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(onClick = onOpenWidgetStudio),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Widgets", style = KairoTheme.typography.secondary, color = colors.textSecondary)
                        Text(
                            text = if (boundWidgets.isEmpty()) "Pin widget ->" else "${boundWidgets.size} pinned",
                            style = KairoTheme.typography.bodyStrong,
                            color = colors.accentPrimary
                        )
                    }
                    if (state.habit.notes.isNotBlank()) {
                        DetailRow("Notes", state.habit.notes)
                    }
                }
            }

            item {
                HorizontalDivider(thickness = 0.5.dp, color = colors.borderMuted.copy(alpha = 0.6f))
                Spacer(Modifier.height(KairoSpacing.xs))
                Text("STREAK BREAKS", style = KairoTheme.typography.metadata, color = colors.textMuted)
            }
            if (state.streakBreaks.isEmpty()) {
                item {
                    Text("None", style = KairoTheme.typography.secondary, color = colors.textSecondary)
                }
            } else {
                items(state.streakBreaks.size) { idx ->
                    val brk = state.streakBreaks[idx]
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(KairoFormatters.formatShortDate(brk.periodDate), style = KairoTheme.typography.bodyStrong, color = colors.textPrimary)
                            Text(brk.reason, style = KairoTheme.typography.secondary, color = colors.textSecondary)
                            Text(
                                "${brk.actualCount} / ${brk.targetCount}" + if (brk.restored) " (Restored)" else "",
                                style = KairoTheme.typography.metadata,
                                color = if (brk.restored) colors.statusRestored else colors.statusMissed
                            )
                        }
                        if (!brk.restored) {
                            OutlinedButton(
                                onClick = {
                                    scope.launch {
                                        val prev = onPreviewRestore(brk.periodDate)
                                        if (prev != null && prev.canRestore) restoreDialog = prev
                                        else onFeedbackMessage(prev?.reasonIfBlocked ?: "Select date in calendar")
                                    }
                                },
                                border = KairoButtonStyles.subtleBorder()
                            ) {
                                Text("Restore", color = colors.accentPrimary)
                            }
                        }
                    }
                }
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(KairoSpacing.xs)
                ) {
                    if (state.habit.status == HabitStatus.ACTIVE) {
                        OutlinedButton(
                            onClick = { showPauseDialog = true },
                            border = KairoButtonStyles.subtleBorder(),
                            modifier = Modifier.weight(1f).height(KairoSpacing.minTouchTarget)
                        ) { Text("Pause") }
                    } else if (state.habit.status == HabitStatus.PAUSED) {
                        Button(
                            onClick = onResume,
                            colors = KairoButtonStyles.primary(),
                            modifier = Modifier.weight(1f).height(KairoSpacing.minTouchTarget)
                        ) { Text("Resume") }
                    }

                    if (state.habit.status != HabitStatus.ARCHIVED) {
                        OutlinedButton(
                            onClick = onArchive,
                            border = KairoButtonStyles.subtleBorder(),
                            modifier = Modifier.weight(1f).height(KairoSpacing.minTouchTarget)
                        ) { Text("Archive") }
                    } else {
                        Button(
                            onClick = onRestoreArchived,
                            colors = KairoButtonStyles.primary(),
                            modifier = Modifier.weight(1f).height(KairoSpacing.minTouchTarget)
                        ) { Text("Unarchive") }
                    }

                    OutlinedButton(
                        onClick = { showDeleteDialog = true },
                        border = BorderStroke(1.dp, colors.statusMissed.copy(alpha = 0.6f)),
                        modifier = Modifier.weight(1f).height(KairoSpacing.minTouchTarget)
                    ) { Text("Delete", color = colors.statusMissed) }
                }
                Spacer(Modifier.height(KairoSpacing.xxl))
            }
        }
    }

    val preview = restoreDialog
    if (preview != null) {
        AlertDialog(
            onDismissRequest = { restoreDialog = null },
            containerColor = colors.surfacePrimary,
            title = { Text("Restore ${KairoFormatters.formatShortDate(preview.targetDate)}", style = KairoTheme.typography.sectionTitle, color = colors.textPrimary) },
            text = {
                Text(
                    "Streak: ${preview.previousStreak} -> ${preview.projectedStreak} (Best ${preview.projectedLongestStreak})",
                    style = KairoTheme.typography.bodyStrong,
                    color = colors.accentPrimary
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onConfirmRestore(preview.targetDate)
                        restoreDialog = null
                    },
                    colors = KairoButtonStyles.primary()
                ) { Text("Restore") }
            },
            dismissButton = {
                TextButton(onClick = { restoreDialog = null }) { Text("Cancel", color = colors.textSecondary) }
            }
        )
    }

    if (showPauseDialog) {
        PauseHabitDialog(
            habitName = state.habit.name,
            today = today,
            onDismiss = { showPauseDialog = false },
            onConfirm = { s, e, r -> onPause(s, e, r); showPauseDialog = false }
        )
    }

    if (showDeleteDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteDialog = false },
            containerColor = colors.surfacePrimary,
            title = { Text("Delete ${state.habit.name}?", color = colors.textPrimary) },
            text = { Text("Deletes all completions, streak breaks, and reminders.", color = colors.textSecondary) },
            confirmButton = {
                Button(
                    onClick = { showDeleteDialog = false; onDelete() },
                    colors = KairoButtonStyles.destructive()
                ) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteDialog = false }) { Text("Cancel", color = colors.textSecondary) }
            }
        )
    }

    val reflDay = reflectionDate
    if (reflDay != null) {
        val latest = bundle.completions
            .filter { it.localDate == reflDay }
            .maxByOrNull { it.completedAt }
        CompletionReflectionDialog(
            habitName = state.habit.name,
            initialNote = latest?.note.orEmpty(),
            initialMood = latest?.moodTag.orEmpty(),
            onDismiss = { reflectionDate = null },
            onSave = { note, mood ->
                onUpdateReflection(reflDay, note, mood)
                reflectionDate = null
            }
        )
    }
}

@Composable
private fun StatCell(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.padding(vertical = 4.dp)) {
        Text(text = value, style = KairoTheme.typography.numericMedium, color = accent)
        Text(text = label, style = KairoTheme.typography.metadata, color = KairoTheme.colors.textSecondary)
    }
}

@Composable
private fun DetailRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = KairoTheme.typography.secondary, color = KairoTheme.colors.textSecondary)
        Spacer(Modifier.width(12.dp))
        Text(value, style = KairoTheme.typography.bodyStrong, color = KairoTheme.colors.textPrimary)
    }
}

@Composable
fun HabitMonthGrid(
    month: YearMonth,
    weekStartDay: DayOfWeek,
    today: LocalDate,
    startDate: LocalDate,
    occurrencesByDate: Map<LocalDate, HabitOccurrence>,
    selectedDate: LocalDate?,
    onSelectDate: (LocalDate) -> Unit
) {
    val colors = KairoTheme.colors
    val firstDay = month.atDay(1)
    val daysOffset = ((firstDay.dayOfWeek.value - weekStartDay.value) + 7) % 7
    val totalDays = month.lengthOfMonth()
    val cells = daysOffset + totalDays
    val rows = (cells + 6) / 7

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(modifier = Modifier.fillMaxWidth()) {
            for (i in 0..6) {
                val dow = DayOfWeek.of(((weekStartDay.value - 1 + i) % 7) + 1)
                Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    Text(
                        text = KairoFormatters.dayShortLabel(dow).take(2),
                        style = KairoTheme.typography.metadata,
                        color = colors.textMuted
                    )
                }
            }
        }
        for (r in 0 until rows) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                for (c in 0..6) {
                    val cellIdx = r * 7 + c
                    val dayNum = cellIdx - daysOffset + 1
                    if (dayNum !in 1..totalDays) {
                        Spacer(modifier = Modifier.weight(1f).aspectRatio(1f))
                    } else {
                        val date = month.atDay(dayNum)
                        val occ = occurrencesByDate[date]
                        val isPreStart = date.isBefore(startDate)
                        val isSelected = date == selectedDate
                        val tone = when (occ?.status) {
                            OccurrenceStatus.COMPLETED -> colors.statusCompleted
                            OccurrenceStatus.RESTORED -> colors.statusRestored
                            OccurrenceStatus.MISSED -> colors.statusMissed
                            OccurrenceStatus.AVAILABLE -> colors.statusAvailable
                            OccurrenceStatus.EXCUSED -> colors.statusExcused
                            OccurrenceStatus.PAUSED -> colors.statusPaused
                            OccurrenceStatus.UPCOMING, null -> Color.Transparent
                        }
                        val fillAlpha = when (occ?.status) {
                            OccurrenceStatus.COMPLETED, OccurrenceStatus.RESTORED -> 0.22f
                            OccurrenceStatus.MISSED, OccurrenceStatus.AVAILABLE -> 0.14f
                            else -> 0f
                        }

                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .aspectRatio(1f)
                                .clip(RoundedCornerShape(8.dp))
                                .background(
                                    when {
                                        fillAlpha > 0f -> tone.copy(alpha = fillAlpha)
                                        isPreStart -> colors.surfaceSecondary.copy(alpha = 0.14f)
                                        else -> colors.surfaceSecondary.copy(alpha = 0.35f)
                                    }
                                )
                                .border(
                                    width = if (isSelected) 1.5.dp else if (date == today) 1.dp else 0.dp,
                                    color = if (isSelected) colors.accentPrimary else if (date == today) colors.textSecondary else Color.Transparent,
                                    shape = RoundedCornerShape(8.dp)
                                )
                                .clickable { onSelectDate(date) },
                            contentAlignment = Alignment.Center
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    text = "$dayNum",
                                    style = KairoTheme.typography.numericBadge,
                                    color = when {
                                        isPreStart -> colors.textMuted.copy(alpha = 0.45f)
                                        date.isAfter(today) -> colors.textMuted
                                        else -> colors.textPrimary
                                    }
                                )
                                if (tone != Color.Transparent) {
                                    Spacer(Modifier.height(2.dp))
                                    Box(modifier = Modifier.size(4.dp).clip(CircleShape).background(tone))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
