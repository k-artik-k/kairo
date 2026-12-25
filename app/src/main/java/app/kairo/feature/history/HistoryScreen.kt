package app.kairo.feature.history

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import app.kairo.core.model.AuditEvent
import app.kairo.core.model.Habit
import app.kairo.core.model.HabitBundle
import app.kairo.core.model.OccurrenceStatus
import app.kairo.core.model.RestorationPreview
import app.kairo.core.model.StreakBreak
import app.kairo.core.scheduling.EvaluatedHabitState
import app.kairo.feature.common.EmptyStateView
import app.kairo.feature.common.HabitIconBadge
import app.kairo.feature.common.KairoFilterPill
import app.kairo.feature.common.KairoFormatters
import app.kairo.feature.common.KairoTopBar
import app.kairo.feature.common.StatusPill
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private enum class HistoryTab(val label: String) {
    CALENDAR("Calendar"),
    STREAK_BREAKS("Streak Breaks"),
    AUDIT_LOG("Audit Log")
}

@Composable
fun HistoryScreen(
    today: LocalDate,
    weekStartDay: DayOfWeek,
    evaluatedHabits: List<EvaluatedHabitState>,
    bundlesById: Map<String, HabitBundle>,
    allBreaks: List<Pair<Habit, StreakBreak>>,
    auditEvents: List<AuditEvent>,
    onPreviewRestore: suspend (String, LocalDate) -> RestorationPreview?,
    onConfirmRestore: (String, LocalDate) -> Unit,
    onManualCompleteDate: (String, LocalDate) -> Unit,
    onUndoDate: (String, LocalDate) -> Unit,
    onExcuseDate: (String, LocalDate) -> Unit,
    onFeedbackMessage: (String) -> Unit
) {
    val colors = KairoTheme.colors
    val scope = rememberCoroutineScope()
    var activeTab by remember { mutableStateOf(HistoryTab.CALENDAR) }
    var displayedMonth by remember { mutableStateOf(YearMonth.from(today)) }
    var selectedDate by remember { mutableStateOf(today) }
    var filterHabitId by remember { mutableStateOf<String?>(null) }
    var restoreDialog by remember { mutableStateOf<Pair<Habit, RestorationPreview>?>(null) }

    val scopedHabits = remember(evaluatedHabits, filterHabitId) {
        if (filterHabitId == null) evaluatedHabits
        else evaluatedHabits.filter { it.habit.id == filterHabitId }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
    ) {
        KairoTopBar(title = "History")

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = KairoSpacing.screenHorizontal, vertical = KairoSpacing.sm),
            horizontalArrangement = Arrangement.spacedBy(KairoSpacing.xs)
        ) {
            HistoryTab.entries.forEach { tab ->
                KairoFilterPill(
                    label = tab.label,
                    selected = activeTab == tab,
                    onClick = { activeTab = tab }
                )
            }
        }
        HorizontalDivider(thickness = 0.5.dp, color = colors.borderMuted.copy(alpha = 0.5f))

        when (activeTab) {
            HistoryTab.CALENDAR -> {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        horizontal = KairoSpacing.screenHorizontal,
                        vertical = KairoSpacing.md
                    ),
                    verticalArrangement = Arrangement.spacedBy(KairoSpacing.md)
                ) {
                    if (evaluatedHabits.isNotEmpty()) {
                        item {
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(KairoSpacing.xs)
                            ) {
                                KairoFilterPill("All", filterHabitId == null, { filterHabitId = null })
                                evaluatedHabits.forEach { eval ->
                                    KairoFilterPill(
                                        label = eval.habit.name,
                                        selected = filterHabitId == eval.habit.id,
                                        onClick = { filterHabitId = eval.habit.id }
                                    )
                                }
                            }
                        }
                    }

                    item {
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

                            AggregateCalendarGrid(
                                month = displayedMonth,
                                weekStartDay = weekStartDay,
                                today = today,
                                selectedDate = selectedDate,
                                scopedHabits = scopedHabits,
                                onSelectDate = { selectedDate = it }
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                                horizontalArrangement = Arrangement.SpaceEvenly
                            ) {
                                CalendarLegendDot("Done", colors.statusCompleted)
                                CalendarLegendDot("Restored", colors.statusRestored)
                                CalendarLegendDot("Missed", colors.statusMissed)
                                CalendarLegendDot("Paused", colors.statusPaused)
                            }
                        }
                    }

                    item {
                        HorizontalDivider(thickness = 0.5.dp, color = colors.borderMuted.copy(alpha = 0.6f))
                        Spacer(Modifier.height(KairoSpacing.sm))
                        Text(
                            text = KairoFormatters.formatShortDate(selectedDate).uppercase(),
                            style = KairoTheme.typography.metadata,
                            color = colors.accentPrimary
                        )
                    }

                    val entriesForDay = scopedHabits.mapNotNull { eval ->
                        val occ = eval.occurrencesByDate[selectedDate] ?: return@mapNotNull null
                        eval to occ
                    }

                    if (entriesForDay.isEmpty()) {
                        item {
                            Text(
                                "No occurrences",
                                style = KairoTheme.typography.secondary,
                                color = colors.textSecondary
                            )
                        }
                    } else {
                        items(entriesForDay, key = { it.first.habit.id }) { (eval, occ) ->
                            val dayCompletions = bundlesById[eval.habit.id]?.completions
                                .orEmpty()
                                .filter { it.localDate == selectedDate }
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    HabitIconBadge(eval.habit.iconName, Color(eval.habit.colorHex), size = 34.dp, iconSize = 17.dp)
                                    Spacer(Modifier.width(KairoSpacing.sm))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(eval.habit.name, style = KairoTheme.typography.bodyStrong, color = colors.textPrimary)
                                        if (dayCompletions.isNotEmpty()) {
                                            Text(
                                                dayCompletions.joinToString { it.completionSource.name.lowercase().replace('_', ' ') },
                                                style = KairoTheme.typography.metadata,
                                                color = colors.textSecondary
                                            )
                                        }
                                    }
                                    StatusPill(occ.status)
                                }

                                if (!selectedDate.isAfter(today)) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        if (occ.status == OccurrenceStatus.MISSED) {
                                            Button(
                                                onClick = {
                                                    scope.launch {
                                                        val prev = onPreviewRestore(eval.habit.id, selectedDate)
                                                        if (prev != null && prev.canRestore) {
                                                            restoreDialog = eval.habit to prev
                                                        } else {
                                                            onFeedbackMessage(prev?.reasonIfBlocked ?: "Cannot restore")
                                                        }
                                                    }
                                                },
                                                colors = KairoButtonStyles.primary()
                                            ) { Text("Restore") }
                                        } else if (occ.status == OccurrenceStatus.COMPLETED || occ.status == OccurrenceStatus.RESTORED) {
                                            OutlinedButton(
                                                onClick = { onUndoDate(eval.habit.id, selectedDate) },
                                                border = KairoButtonStyles.subtleBorder()
                                            ) { Text("Undo") }
                                        } else if (occ.status != OccurrenceStatus.PAUSED) {
                                            Button(
                                                onClick = { onManualCompleteDate(eval.habit.id, selectedDate) },
                                                colors = KairoButtonStyles.primary()
                                            ) { Text("Record") }
                                        }

                                        if (occ.status != OccurrenceStatus.EXCUSED && occ.status != OccurrenceStatus.PAUSED) {
                                            OutlinedButton(
                                                onClick = { onExcuseDate(eval.habit.id, selectedDate) },
                                                border = KairoButtonStyles.subtleBorder()
                                            ) { Text("Excuse") }
                                        }
                                    }
                                }
                                HorizontalDivider(thickness = 0.5.dp, color = colors.borderMuted.copy(alpha = 0.45f))
                            }
                        }
                    }
                }
            }

            HistoryTab.STREAK_BREAKS -> {
                val filteredBreaks = remember(allBreaks, filterHabitId) {
                    if (filterHabitId == null) allBreaks
                    else allBreaks.filter { it.first.id == filterHabitId }
                }
                if (filteredBreaks.isEmpty()) {
                    EmptyStateView(title = "No streak breaks", body = "")
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(
                            horizontal = KairoSpacing.screenHorizontal,
                            vertical = KairoSpacing.md
                        ),
                        verticalArrangement = Arrangement.spacedBy(KairoSpacing.sm)
                    ) {
                        items(filteredBreaks, key = { it.second.id }) { (habit, brk) ->
                            Column {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(vertical = KairoSpacing.xs),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    HabitIconBadge(habit.iconName, Color(habit.colorHex), size = 34.dp, iconSize = 17.dp)
                                    Spacer(Modifier.width(KairoSpacing.sm))
                                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text(
                                            "${habit.name} | ${KairoFormatters.formatShortDate(brk.periodDate)}",
                                            style = KairoTheme.typography.bodyStrong,
                                            color = colors.textPrimary
                                        )
                                        Text(brk.reason, style = KairoTheme.typography.secondary, color = colors.textSecondary)
                                        val restNote = if (brk.restored && brk.restoredAt != null) {
                                            " | Restored ${KairoFormatters.formatShortDate(Instant.ofEpochMilli(brk.restoredAt).atZone(ZoneId.systemDefault()).toLocalDate())}"
                                        } else ""
                                        Text(
                                            "${brk.actualCount} / ${brk.targetCount}$restNote",
                                            style = KairoTheme.typography.metadata,
                                            color = if (brk.restored) colors.statusRestored else colors.statusMissed
                                        )
                                    }
                                    if (!brk.restored) {
                                        OutlinedButton(
                                            onClick = {
                                                scope.launch {
                                                    val prev = onPreviewRestore(habit.id, brk.periodDate)
                                                    if (prev != null && prev.canRestore) {
                                                        restoreDialog = habit to prev
                                                    } else {
                                                        onFeedbackMessage(prev?.reasonIfBlocked ?: "Select date in Calendar")
                                                    }
                                                }
                                            },
                                            border = KairoButtonStyles.subtleBorder()
                                        ) { Text("Restore", color = colors.accentPrimary) }
                                    }
                                }
                                HorizontalDivider(thickness = 0.5.dp, color = colors.borderMuted.copy(alpha = 0.45f))
                            }
                        }
                    }
                }
            }

            HistoryTab.AUDIT_LOG -> {
                if (auditEvents.isEmpty()) {
                    EmptyStateView(title = "No events", body = "")
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(
                            horizontal = KairoSpacing.screenHorizontal,
                            vertical = KairoSpacing.md
                        )
                    ) {
                        items(auditEvents, key = { it.id }) { event ->
                            Column {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(vertical = KairoSpacing.xs),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            "${event.habitNameSnapshot} | ${event.eventType.name.lowercase().replace('_', ' ')}",
                                            style = KairoTheme.typography.bodyStrong,
                                            color = colors.textPrimary
                                        )
                                        Text(event.details, style = KairoTheme.typography.secondary, color = colors.textSecondary)
                                    }
                                    Text(
                                        KairoFormatters.formatShortDate(event.localDate),
                                        style = KairoTheme.typography.metadata,
                                        color = colors.textMuted
                                    )
                                }
                                HorizontalDivider(thickness = 0.5.dp, color = colors.borderMuted.copy(alpha = 0.4f))
                            }
                        }
                    }
                }
            }
        }
    }

    val pendingRestore = restoreDialog
    if (pendingRestore != null) {
        val (habit, preview) = pendingRestore
        AlertDialog(
            onDismissRequest = { restoreDialog = null },
            containerColor = colors.surfacePrimary,
            title = { Text("Restore ${habit.name}", color = colors.textPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(KairoFormatters.formatShortDate(preview.targetDate), color = colors.textSecondary)
                    Text(
                        "Streak: ${preview.previousStreak} -> ${preview.projectedStreak} (Best ${preview.projectedLongestStreak})",
                        style = KairoTheme.typography.bodyStrong,
                        color = colors.accentPrimary
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onConfirmRestore(habit.id, preview.targetDate)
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
}

@Composable
private fun AggregateCalendarGrid(
    month: YearMonth,
    weekStartDay: DayOfWeek,
    today: LocalDate,
    selectedDate: LocalDate,
    scopedHabits: List<EvaluatedHabitState>,
    onSelectDate: (LocalDate) -> Unit
) {
    val colors = KairoTheme.colors
    val firstDay = month.atDay(1)
    val daysOffset = ((firstDay.dayOfWeek.value - weekStartDay.value) + 7) % 7
    val totalDays = month.lengthOfMonth()
    val rows = (daysOffset + totalDays + 6) / 7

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
                    val dayNum = r * 7 + c - daysOffset + 1
                    if (dayNum !in 1..totalDays) {
                        Spacer(modifier = Modifier.weight(1f).aspectRatio(1f))
                    } else {
                        val date = month.atDay(dayNum)
                        val dayOccs = scopedHabits.mapNotNull { it.occurrencesByDate[date] }
                        val hasMissed = dayOccs.any { it.status == OccurrenceStatus.MISSED }
                        val hasRestored = dayOccs.any { it.status == OccurrenceStatus.RESTORED }
                        val hasCompleted = dayOccs.any { it.status == OccurrenceStatus.COMPLETED }
                        val allPaused = dayOccs.isNotEmpty() && dayOccs.all { it.status == OccurrenceStatus.PAUSED }
                        val dotColor = when {
                            hasMissed -> colors.statusMissed
                            hasRestored -> colors.statusRestored
                            hasCompleted -> colors.statusCompleted
                            allPaused -> colors.statusPaused
                            else -> Color.Transparent
                        }
                        val isSelected = date == selectedDate

                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .aspectRatio(1f)
                                .clip(RoundedCornerShape(8.dp))
                                .background(
                                    if (isSelected) colors.accentPrimary.copy(alpha = 0.2f)
                                    else colors.surfaceSecondary.copy(alpha = 0.35f)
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
                                    color = if (date.isAfter(today)) colors.textMuted else colors.textPrimary
                                )
                                if (dotColor != Color.Transparent) {
                                    Spacer(Modifier.height(2.dp))
                                    Box(modifier = Modifier.size(4.dp).clip(CircleShape).background(dotColor))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CalendarLegendDot(label: String, color: Color) {
    val colors = KairoTheme.colors
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(modifier = Modifier.size(6.dp).clip(CircleShape).background(color))
        Text(label, style = KairoTheme.typography.metadata, color = colors.textSecondary)
    }
}
