package app.kairo.feature.today

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.kairo.core.designsystem.KairoButtonStyles
import app.kairo.core.designsystem.KairoIcons
import app.kairo.core.designsystem.KairoSpacing
import app.kairo.core.designsystem.KairoTheme
import app.kairo.core.model.HabitBundle
import app.kairo.core.model.HabitStatus
import app.kairo.core.model.OccurrenceStatus
import app.kairo.core.model.RestorationPreview
import app.kairo.core.scheduling.EvaluatedHabitState
import app.kairo.feature.common.EmptyStateView
import app.kairo.feature.common.HabitCheckControl
import app.kairo.feature.common.HabitIconBadge
import app.kairo.feature.common.KairoFormatters
import kotlinx.coroutines.launch
import java.time.LocalDate

@Composable
fun TodayScreen(
    today: LocalDate,
    evaluatedHabits: List<EvaluatedHabitState>,
    bundlesById: Map<String, HabitBundle>,
    onToggleHabit: (String) -> Unit,
    onOpenHabitDetails: (String) -> Unit,
    onCreateHabit: (presetKey: String?) -> Unit,
    onOpenWidgetStudio: () -> Unit,
    onOpenSettings: () -> Unit,
    onPreviewRestore: suspend (String, LocalDate) -> RestorationPreview?,
    onConfirmRestore: (String, LocalDate) -> Unit,
    onFeedbackMessage: (String) -> Unit
) {
    val colors = KairoTheme.colors
    val activeHabits = remember(evaluatedHabits) {
        evaluatedHabits.filter { it.habit.status != HabitStatus.ARCHIVED }
    }
    val scheduledToday = remember(activeHabits) {
        activeHabits.filter { it.isScheduledOnActiveDate && it.activeStatus != OccurrenceStatus.PAUSED }
    }

    val openNow = remember(activeHabits) {
        activeHabits.filter { it.activeStatus == OccurrenceStatus.AVAILABLE && it.isScheduledOnActiveDate }
    }
    val upcoming = remember(activeHabits) {
        activeHabits.filter {
            it.activeStatus == OccurrenceStatus.UPCOMING || (!it.isScheduledOnActiveDate && it.activeStatus != OccurrenceStatus.PAUSED)
        }
    }
    val completed = remember(activeHabits) {
        activeHabits.filter { it.activeStatus == OccurrenceStatus.COMPLETED || it.activeStatus == OccurrenceStatus.RESTORED }
    }
    val missed = remember(activeHabits) {
        activeHabits.filter { it.activeStatus == OccurrenceStatus.MISSED }
    }
    val pausedOrExcused = remember(activeHabits) {
        activeHabits.filter { it.activeStatus == OccurrenceStatus.PAUSED || it.activeStatus == OccurrenceStatus.EXCUSED }
    }

    val doneCount = completed.size
    val targetCount = scheduledToday.size.coerceAtLeast(doneCount)
    val progress = if (targetCount == 0) 0f else doneCount.toFloat() / targetCount.toFloat()
    val bestActiveStreak = activeHabits.maxOfOrNull { it.metrics.currentStreak } ?: 0

    var restoreTarget by remember { mutableStateOf<Pair<EvaluatedHabitState, RestorationPreview>?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = KairoSpacing.screenHorizontal, vertical = KairoSpacing.md),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = KairoFormatters.formatHeaderDate(today).uppercase(),
                    style = KairoTheme.typography.metadata,
                    color = colors.textSecondary
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "Today",
                    style = KairoTheme.typography.display,
                    color = colors.textPrimary
                )
            }
            IconButton(
                onClick = onOpenWidgetStudio,
                modifier = Modifier.size(KairoSpacing.minTouchTarget)
            ) {
                Icon(
                    imageVector = KairoIcons.Widget,
                    contentDescription = "Widgets",
                    tint = colors.textPrimary
                )
            }
            IconButton(
                onClick = onOpenSettings,
                modifier = Modifier.size(KairoSpacing.minTouchTarget)
            ) {
                Icon(
                    imageVector = KairoIcons.Settings,
                    contentDescription = "Settings",
                    tint = colors.textPrimary
                )
            }
            Spacer(Modifier.width(4.dp))
            Button(
                onClick = { onCreateHabit(null) },
                colors = KairoButtonStyles.primary(),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                modifier = Modifier.height(KairoSpacing.minTouchTarget)
            ) {
                Icon(KairoIcons.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text("New")
            }
        }

        if (activeHabits.isEmpty()) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = KairoSpacing.screenHorizontal, vertical = KairoSpacing.md)
            ) {
                item {
                    EmptyStateView(
                        title = "No habits yet",
                        body = "",
                        actionLabel = "Create Habit",
                        onAction = { onCreateHabit(null) }
                    )
                }
                item {
                    Spacer(Modifier.height(KairoSpacing.sm))
                    Text(
                        text = "TEMPLATES",
                        style = KairoTheme.typography.metadata,
                        color = colors.textMuted,
                        modifier = Modifier.padding(bottom = KairoSpacing.xs)
                    )
                }
                items(
                    listOf(
                        Triple("gym", "Gym", "Daily, 4:00 AM - 7:00 AM"),
                        Triple("reading", "Reading", "Daily, 8:00 PM - 11:00 PM"),
                        Triple("meditation", "Meditation", "3x / week")
                    )
                ) { (key, title, subtitle) ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onCreateHabit(key) }
                    ) {
                        Row(
                            modifier = Modifier.padding(vertical = KairoSpacing.md),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(title, style = KairoTheme.typography.cardTitle, color = colors.textPrimary)
                                Text(subtitle, style = KairoTheme.typography.secondary, color = colors.textSecondary)
                            }
                            Icon(KairoIcons.ChevronRight, contentDescription = null, tint = colors.textMuted)
                        }
                        HorizontalDivider(thickness = 0.5.dp, color = colors.borderMuted.copy(alpha = 0.6f))
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = KairoSpacing.xxl)
            ) {
                // Minimal flat daily progress strip
                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = KairoSpacing.screenHorizontal, vertical = KairoSpacing.xs)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Bottom
                        ) {
                            Text(
                                text = "$doneCount / $targetCount",
                                style = KairoTheme.typography.numericHero,
                                color = colors.textPrimary
                            )
                            Text(
                                text = "Best active ${bestActiveStreak}d",
                                style = KairoTheme.typography.numericBadge,
                                color = colors.accentPrimary
                            )
                        }
                        Spacer(Modifier.height(KairoSpacing.xs))
                        LinearProgressIndicator(
                            progress = { progress },
                            color = colors.accentPrimary,
                            trackColor = colors.surfaceSecondary,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(4.dp)
                                .clip(RoundedCornerShape(2.dp))
                        )
                        Spacer(Modifier.height(KairoSpacing.md))
                        HorizontalDivider(thickness = 0.5.dp, color = colors.borderMuted.copy(alpha = 0.7f))
                    }
                }

                if (openNow.isNotEmpty()) {
                    item { SectionLabel("OPEN", openNow.size) }
                    items(openNow, key = { "open_${it.habit.id}" }) { state ->
                        TodayHabitRow(
                            state = state,
                            bundle = bundlesById[state.habit.id],
                            onToggle = { onToggleHabit(state.habit.id) },
                            onOpenDetails = { onOpenHabitDetails(state.habit.id) },
                            onRestoreClick = null
                        )
                    }
                }

                if (missed.isNotEmpty()) {
                    item { SectionLabel("MISSED", missed.size, colors.statusMissed) }
                    items(missed, key = { "missed_${it.habit.id}" }) { state ->
                        val scope = rememberCoroutineScope()
                        TodayHabitRow(
                            state = state,
                            bundle = bundlesById[state.habit.id],
                            onToggle = { onFeedbackMessage(state.actionBlockReason ?: "Window closed") },
                            onOpenDetails = { onOpenHabitDetails(state.habit.id) },
                            onRestoreClick = {
                                scope.launch {
                                    val preview = onPreviewRestore(state.habit.id, state.activeDate)
                                    if (preview != null && preview.canRestore) {
                                        restoreTarget = state to preview
                                    } else {
                                        onFeedbackMessage(preview?.reasonIfBlocked ?: "Cannot restore")
                                    }
                                }
                            }
                        )
                    }
                }

                if (upcoming.isNotEmpty()) {
                    item { SectionLabel("LATER", upcoming.size) }
                    items(upcoming, key = { "upcoming_${it.habit.id}" }) { state ->
                        TodayHabitRow(
                            state = state,
                            bundle = bundlesById[state.habit.id],
                            onToggle = { onFeedbackMessage(state.actionBlockReason ?: "Scheduled later") },
                            onOpenDetails = { onOpenHabitDetails(state.habit.id) },
                            onRestoreClick = null
                        )
                    }
                }

                if (completed.isNotEmpty()) {
                    item { SectionLabel("DONE", completed.size, colors.statusCompleted) }
                    items(completed, key = { "done_${it.habit.id}" }) { state ->
                        TodayHabitRow(
                            state = state,
                            bundle = bundlesById[state.habit.id],
                            onToggle = { onToggleHabit(state.habit.id) },
                            onOpenDetails = { onOpenHabitDetails(state.habit.id) },
                            onRestoreClick = null
                        )
                    }
                }

                if (pausedOrExcused.isNotEmpty()) {
                    item { SectionLabel("PAUSED", pausedOrExcused.size) }
                    items(pausedOrExcused, key = { "paused_${it.habit.id}" }) { state ->
                        TodayHabitRow(
                            state = state,
                            bundle = bundlesById[state.habit.id],
                            onToggle = { onFeedbackMessage("Paused") },
                            onOpenDetails = { onOpenHabitDetails(state.habit.id) },
                            onRestoreClick = null
                        )
                    }
                }
            }
        }
    }

    val pendingRestore = restoreTarget
    if (pendingRestore != null) {
        val (state, preview) = pendingRestore
        AlertDialog(
            onDismissRequest = { restoreTarget = null },
            containerColor = colors.surfacePrimary,
            title = {
                Text("Restore ${state.habit.name}", style = KairoTheme.typography.sectionTitle, color = colors.textPrimary)
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        KairoFormatters.formatShortDate(preview.targetDate),
                        style = KairoTheme.typography.body,
                        color = colors.textSecondary
                    )
                    Text(
                        "Streak: ${preview.previousStreak} -> ${preview.projectedStreak}",
                        style = KairoTheme.typography.bodyStrong,
                        color = colors.accentPrimary
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onConfirmRestore(state.habit.id, preview.targetDate)
                        restoreTarget = null
                    },
                    colors = KairoButtonStyles.primary()
                ) {
                    Text("Restore")
                }
            },
            dismissButton = {
                TextButton(onClick = { restoreTarget = null }) {
                    Text("Cancel", color = colors.textSecondary)
                }
            }
        )
    }
}

@Composable
private fun SectionLabel(title: String, count: Int, tint: Color? = null) {
    val colors = KairoTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(
                start = KairoSpacing.screenHorizontal,
                end = KairoSpacing.screenHorizontal,
                top = KairoSpacing.lg,
                bottom = KairoSpacing.xxs
            ),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            style = KairoTheme.typography.metadata,
            color = tint ?: colors.textMuted
        )
        Text(
            text = "$count",
            style = KairoTheme.typography.numericBadge,
            color = tint ?: colors.textMuted
        )
    }
}

@Composable
private fun TodayHabitRow(
    state: EvaluatedHabitState,
    bundle: HabitBundle?,
    onToggle: () -> Unit,
    onOpenDetails: () -> Unit,
    onRestoreClick: (() -> Unit)?
) {
    val colors = KairoTheme.colors
    val habitColor = Color(state.habit.colorHex)
    val windowSummary = KairoFormatters.formatWindowsSummary(bundle?.timeWindows.orEmpty())
    val weeklyNote = state.weeklyProgress?.let { " | ${it.completedCount}/${it.targetCount} wk" }.orEmpty()
    val streakNote = if (state.metrics.currentStreak > 0) " | ${state.metrics.currentStreak}d" else ""

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpenDetails)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = KairoSpacing.screenHorizontal, vertical = KairoSpacing.sm),
            verticalAlignment = Alignment.CenterVertically
        ) {
            HabitIconBadge(
                iconName = state.habit.iconName,
                accentColor = habitColor,
                size = 38.dp,
                iconSize = 19.dp
            )
            Spacer(Modifier.width(KairoSpacing.sm))
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = state.habit.name,
                    style = KairoTheme.typography.cardTitle,
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "$windowSummary$weeklyNote$streakNote",
                    style = KairoTheme.typography.secondary,
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.width(KairoSpacing.xs))

            if (onRestoreClick != null && state.activeStatus == OccurrenceStatus.MISSED) {
                OutlinedButton(
                    onClick = onRestoreClick,
                    border = KairoButtonStyles.subtleBorder(),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    modifier = Modifier.height(40.dp)
                ) {
                    Text("Restore", style = KairoTheme.typography.metadata, color = colors.accentPrimary)
                }
            } else {
                HabitCheckControl(
                    status = state.activeStatus,
                    canComplete = state.canCompleteNow,
                    habitName = state.habit.name,
                    accentColor = habitColor,
                    onClick = onToggle
                )
            }
        }
        HorizontalDivider(
            thickness = 0.5.dp,
            color = colors.borderMuted.copy(alpha = 0.45f),
            modifier = Modifier.padding(start = KairoSpacing.screenHorizontal + 50.dp, end = KairoSpacing.screenHorizontal)
        )
    }
}
