package app.kairo.feature.today

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import app.kairo.core.model.WidgetConfig
import app.kairo.core.scheduling.EvaluatedHabitState
import app.kairo.data.AppPreferences
import app.kairo.feature.common.CompletionReflectionDialog
import app.kairo.feature.common.EmptyStateView
import app.kairo.feature.common.HabitCheckControl
import app.kairo.feature.common.HabitIconBadge
import app.kairo.feature.common.KairoFormatters
import kotlinx.coroutines.launch
import java.time.LocalDate

private data class StarterTemplateSpec(
    val key: String,
    val title: String,
    val scheduleDesc: String,
    val windowDesc: String,
    val cueDesc: String,
    val iconName: String,
    val colorHex: Long
)

private val STARTER_TEMPLATES = listOf(
    StarterTemplateSpec("gym", "Gym", "Daily", "4:00 AM - 7:00 AM", "5:30 AM reminder", "dumbbell", 0xFFC7E86A),
    StarterTemplateSpec("reading", "Reading", "Daily", "8:00 PM - 11:00 PM", "Before sleep", "book", 0xFF7CC6FE),
    StarterTemplateSpec("meditation", "Meditation", "3x / week", "Anytime", "After morning tea", "lotus", 0xFF8CD775)
)

@Composable
fun TodayScreen(
    today: LocalDate,
    nowMillis: Long = System.currentTimeMillis(),
    preferences: AppPreferences = AppPreferences(),
    evaluatedHabits: List<EvaluatedHabitState>,
    bundlesById: Map<String, HabitBundle>,
    installedWidgets: List<WidgetConfig> = emptyList(),
    onToggleHabit: (String) -> Unit,
    onUndoHabit: (String) -> Unit = {},
    onUpdateReflection: (String, LocalDate, String, String) -> Unit = { _, _, _, _ -> },
    onOpenHabitDetails: (String) -> Unit,
    onCreateHabit: (presetKey: String?) -> Unit,
    onQuickCreateTemplate: (String) -> Unit = onCreateHabit,
    onOpenWidgetStudio: (habitId: String?) -> Unit,
    onOpenSettings: () -> Unit,
    onDismissPinBanner: () -> Unit = {},
    onDismissRescueHabit: (String) -> Unit = {},
    onPreviewRestore: suspend (String, LocalDate) -> RestorationPreview?,
    onConfirmRestore: (String, LocalDate) -> Unit,
    onExcuseDate: (String, LocalDate) -> Unit = { _, _ -> },
    onFeedbackMessage: (String) -> Unit
) {
    val colors = KairoTheme.colors
    val scope = rememberCoroutineScope()
    val activeHabits = remember(evaluatedHabits) {
        evaluatedHabits.filter { it.habit.status != HabitStatus.ARCHIVED }
    }
    val completed = remember(activeHabits) {
        activeHabits.filter { it.activeStatus == OccurrenceStatus.COMPLETED || it.activeStatus == OccurrenceStatus.RESTORED }
    }
    val openNow = remember(activeHabits) {
        activeHabits.filter { it.activeStatus == OccurrenceStatus.AVAILABLE && it.isScheduledOnActiveDate }
    }
    val missed = remember(activeHabits) {
        activeHabits.filter { it.activeStatus == OccurrenceStatus.MISSED }
    }
    val upcoming = remember(activeHabits) {
        activeHabits.filter {
            it.activeStatus == OccurrenceStatus.UPCOMING || (!it.isScheduledOnActiveDate && it.activeStatus != OccurrenceStatus.PAUSED)
        }
    }
    val pausedOrExcused = remember(activeHabits) {
        activeHabits.filter { it.activeStatus == OccurrenceStatus.PAUSED || it.activeStatus == OccurrenceStatus.EXCUSED }
    }

    // Weekly-target habits already satisfied for the week don't inflate remaining today denominators.
    val scheduledToday = remember(activeHabits) {
        activeHabits.filter { state ->
            state.isScheduledOnActiveDate &&
                state.activeStatus != OccurrenceStatus.PAUSED &&
                state.activeStatus != OccurrenceStatus.EXCUSED &&
                (state.weeklyProgress == null ||
                    state.weeklyProgress.completedCount < state.weeklyProgress.targetCount ||
                    state.activeStatus == OccurrenceStatus.COMPLETED ||
                    state.activeStatus == OccurrenceStatus.RESTORED)
        }
    }

    val doneCount = completed.size
    val targetCount = scheduledToday.size.coerceAtLeast(doneCount)
    val progress = if (targetCount == 0) 0f else doneCount.toFloat() / targetCount.toFloat()
    val allDayComplete = targetCount > 0 && doneCount >= targetCount

    val bestActiveHabit = remember(activeHabits) {
        activeHabits.maxWithOrNull(
            compareBy<EvaluatedHabitState> { it.metrics.currentStreak }
                .thenBy { it.metrics.currentWeekCompleted }
        )
    }

    val yesterday = today.minusDays(1)
    val dismissedTodayIds = remember(preferences.dismissedRescueToken, today) {
        val prefix = "$today|"
        if (preferences.dismissedRescueToken.startsWith(prefix)) {
            preferences.dismissedRescueToken.removePrefix(prefix).split(",").filter { it.isNotBlank() }.toSet()
        } else emptySet()
    }
    val missedYesterday = remember(activeHabits, yesterday, dismissedTodayIds) {
        activeHabits.filter { state ->
            state.habit.id !in dismissedTodayIds &&
                state.occurrencesByDate[yesterday]?.status == OccurrenceStatus.MISSED &&
                state.activeStatus != OccurrenceStatus.PAUSED
        }
    }

    var restoreTarget by remember { mutableStateOf<Triple<EvaluatedHabitState, LocalDate, RestorationPreview>?>(null) }
    var reflectionTarget by remember { mutableStateOf<Pair<EvaluatedHabitState, LocalDate>?>(null) }
    var selectedStarter by remember { mutableStateOf<StarterTemplateSpec?>(null) }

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
                onClick = { onOpenWidgetStudio(null) },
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
            if (activeHabits.isNotEmpty()) {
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
        }

        if (activeHabits.isEmpty()) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = KairoSpacing.screenHorizontal, vertical = KairoSpacing.md)
            ) {
                item {
                    EmptyStateView(
                        title = "Start your first ritual",
                        body = "Create a custom habit or tap a starter below, then pin it to your home screen.",
                        actionLabel = "Create Habit",
                        onAction = { onCreateHabit(null) }
                    )
                }
                item {
                    Spacer(Modifier.height(KairoSpacing.sm))
                    Text(
                        text = "QUICK START",
                        style = KairoTheme.typography.metadata,
                        color = colors.textMuted,
                        modifier = Modifier.padding(bottom = KairoSpacing.xs)
                    )
                }
                items(STARTER_TEMPLATES, key = { it.key }) { tpl ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { selectedStarter = tpl }
                    ) {
                        Row(
                            modifier = Modifier.padding(vertical = KairoSpacing.md),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            HabitIconBadge(tpl.iconName, Color(tpl.colorHex), size = 38.dp, iconSize = 19.dp)
                            Spacer(Modifier.width(KairoSpacing.sm))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(tpl.title, style = KairoTheme.typography.cardTitle, color = colors.textPrimary)
                                Text(
                                    "${tpl.scheduleDesc} \u00B7 ${tpl.windowDesc}",
                                    style = KairoTheme.typography.secondary,
                                    color = colors.textSecondary
                                )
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
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "$doneCount / $targetCount",
                                    style = KairoTheme.typography.numericHero,
                                    color = if (allDayComplete) colors.statusCompleted else colors.textPrimary
                                )
                                if (allDayComplete) {
                                    Text(
                                        text = "Day complete",
                                        style = KairoTheme.typography.metadata,
                                        color = colors.statusCompleted
                                    )
                                }
                            }
                            Text(
                                text = "Best ${KairoFormatters.formatBestActive(bestActiveHabit)}",
                                style = KairoTheme.typography.numericBadge,
                                color = colors.accentPrimary
                            )
                        }
                        Spacer(Modifier.height(KairoSpacing.xs))
                        LinearProgressIndicator(
                            progress = { progress },
                            color = if (allDayComplete) colors.statusCompleted else colors.accentPrimary,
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

                // Step 2 widget-first nudge until user pins at least one widget
                if (installedWidgets.isEmpty() && !preferences.onboardingPinDismissed) {
                    item {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onOpenWidgetStudio(activeHabits.first().habit.id) }
                                .padding(horizontal = KairoSpacing.screenHorizontal, vertical = KairoSpacing.sm),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(KairoIcons.Widget, contentDescription = null, tint = colors.accentPrimary, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(10.dp))
                            Text(
                                text = "Pin a home-screen widget to check off without opening Kairo",
                                style = KairoTheme.typography.secondary,
                                color = colors.textPrimary,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(onClick = onDismissPinBanner) {
                                Text("Hide", style = KairoTheme.typography.metadata, color = colors.textMuted)
                            }
                        }
                        HorizontalDivider(thickness = 0.5.dp, color = colors.borderMuted.copy(alpha = 0.5f))
                    }
                }

                // Yesterday's open loops streak rescue strip
                if (missedYesterday.isNotEmpty()) {
                    item { SectionLabel("MISSED YESTERDAY", missedYesterday.size, colors.accentSecondary) }
                    items(missedYesterday, key = { "rescue_${it.habit.id}" }) { state ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = KairoSpacing.screenHorizontal, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            HabitIconBadge(state.habit.iconName, Color(state.habit.colorHex), size = 32.dp, iconSize = 16.dp)
                            Spacer(Modifier.width(10.dp))
                            Text(
                                text = state.habit.name,
                                style = KairoTheme.typography.bodyStrong,
                                color = colors.textPrimary,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedButton(
                                onClick = {
                                    scope.launch {
                                        val prev = onPreviewRestore(state.habit.id, yesterday)
                                        if (prev != null && prev.canRestore) {
                                            restoreTarget = Triple(state, yesterday, prev)
                                        } else {
                                            onFeedbackMessage(prev?.reasonIfBlocked ?: "Cannot restore")
                                        }
                                    }
                                },
                                border = KairoButtonStyles.subtleBorder(),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                modifier = Modifier.height(36.dp)
                            ) {
                                Text("Restore", style = KairoTheme.typography.metadata, color = colors.accentPrimary)
                            }
                            Spacer(Modifier.width(6.dp))
                            TextButton(
                                onClick = { onExcuseDate(state.habit.id, yesterday) },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                modifier = Modifier.height(36.dp)
                            ) {
                                Text("Excuse", style = KairoTheme.typography.metadata, color = colors.textSecondary)
                            }
                            TextButton(
                                onClick = { onDismissRescueHabit(state.habit.id) },
                                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp),
                                modifier = Modifier.height(36.dp)
                            ) {
                                Text("Dismiss", style = KairoTheme.typography.metadata, color = colors.textMuted)
                            }
                        }
                        HorizontalDivider(thickness = 0.5.dp, color = colors.borderMuted.copy(alpha = 0.45f))
                    }
                }

                if (openNow.isNotEmpty()) {
                    item { SectionLabel("OPEN", openNow.size) }
                    items(openNow, key = { "open_${it.habit.id}" }) { state ->
                        TodayHabitRow(
                            state = state,
                            nowMillis = nowMillis,
                            bundle = bundlesById[state.habit.id],
                            onToggle = { onToggleHabit(state.habit.id) },
                            onUndoStep = { onUndoHabit(state.habit.id) },
                            onOpenReflection = { reflectionTarget = state to state.activeDate },
                            onOpenDetails = { onOpenHabitDetails(state.habit.id) },
                            onRestoreClick = null
                        )
                    }
                }

                if (missed.isNotEmpty()) {
                    item { SectionLabel("MISSED", missed.size, colors.statusMissed) }
                    items(missed, key = { "missed_${it.habit.id}" }) { state ->
                        TodayHabitRow(
                            state = state,
                            nowMillis = nowMillis,
                            bundle = bundlesById[state.habit.id],
                            onToggle = { onFeedbackMessage(state.actionBlockReason ?: "Window closed") },
                            onUndoStep = {},
                            onOpenReflection = null,
                            onOpenDetails = { onOpenHabitDetails(state.habit.id) },
                            onRestoreClick = {
                                scope.launch {
                                    val preview = onPreviewRestore(state.habit.id, state.activeDate)
                                    if (preview != null && preview.canRestore) {
                                        restoreTarget = Triple(state, state.activeDate, preview)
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
                            nowMillis = nowMillis,
                            bundle = bundlesById[state.habit.id],
                            onToggle = { onFeedbackMessage(state.actionBlockReason ?: "Scheduled later") },
                            onUndoStep = {},
                            onOpenReflection = null,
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
                            nowMillis = nowMillis,
                            bundle = bundlesById[state.habit.id],
                            onToggle = { onToggleHabit(state.habit.id) },
                            onUndoStep = {},
                            onOpenReflection = { reflectionTarget = state to state.activeDate },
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
                            nowMillis = nowMillis,
                            bundle = bundlesById[state.habit.id],
                            onToggle = { onFeedbackMessage("Paused") },
                            onUndoStep = {},
                            onOpenReflection = null,
                            onOpenDetails = { onOpenHabitDetails(state.habit.id) },
                            onRestoreClick = null
                        )
                    }
                }
            }
        }
    }

    val starter = selectedStarter
    if (starter != null) {
        AlertDialog(
            onDismissRequest = { selectedStarter = null },
            containerColor = colors.surfacePrimary,
            title = {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    HabitIconBadge(starter.iconName, Color(starter.colorHex), size = 34.dp, iconSize = 17.dp)
                    Text(starter.title, style = KairoTheme.typography.sectionTitle, color = colors.textPrimary)
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("${starter.scheduleDesc} \u00B7 ${starter.windowDesc}", color = colors.textPrimary)
                    Text(starter.cueDesc, style = KairoTheme.typography.secondary, color = colors.textSecondary)
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        selectedStarter = null
                        onQuickCreateTemplate(starter.key)
                    },
                    colors = KairoButtonStyles.primary()
                ) {
                    Text("Create")
                }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    TextButton(
                        onClick = {
                            val k = starter.key
                            selectedStarter = null
                            onCreateHabit(k)
                        }
                    ) {
                        Text("Customize", color = colors.accentPrimary)
                    }
                    TextButton(onClick = { selectedStarter = null }) {
                        Text("Cancel", color = colors.textSecondary)
                    }
                }
            }
        )
    }

    val pendingRestore = restoreTarget
    if (pendingRestore != null) {
        val (state, targetDate, preview) = pendingRestore
        val unitLabel = if (state.metrics.isWeeklyTargetHabit) "w" else "d"
        AlertDialog(
            onDismissRequest = { restoreTarget = null },
            containerColor = colors.surfacePrimary,
            title = {
                Text("Restore ${state.habit.name}", style = KairoTheme.typography.sectionTitle, color = colors.textPrimary)
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        KairoFormatters.formatShortDate(targetDate),
                        style = KairoTheme.typography.body,
                        color = colors.textSecondary
                    )
                    Text(
                        "Streak: ${preview.previousStreak}$unitLabel -> ${preview.projectedStreak}$unitLabel",
                        style = KairoTheme.typography.bodyStrong,
                        color = colors.accentPrimary
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onConfirmRestore(state.habit.id, targetDate)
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

    val reflPair = reflectionTarget
    if (reflPair != null) {
        val (state, date) = reflPair
        val latest = bundlesById[state.habit.id]?.completions
            ?.filter { it.localDate == date }
            ?.maxByOrNull { it.completedAt }
        CompletionReflectionDialog(
            habitName = state.habit.name,
            initialNote = latest?.note.orEmpty(),
            initialMood = latest?.moodTag.orEmpty(),
            onDismiss = { reflectionTarget = null },
            onSave = { note, mood ->
                onUpdateReflection(state.habit.id, date, note, mood)
                reflectionTarget = null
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
    nowMillis: Long,
    bundle: HabitBundle?,
    onToggle: () -> Unit,
    onUndoStep: () -> Unit,
    onOpenReflection: (() -> Unit)?,
    onOpenDetails: () -> Unit,
    onRestoreClick: (() -> Unit)?
) {
    val colors = KairoTheme.colors
    val habitColor = Color(state.habit.colorHex)
    val windowSummary = KairoFormatters.formatWindowsSummary(bundle?.timeWindows.orEmpty())
    val closesNote = KairoFormatters.formatMinutesLeft(state.activeWindowClosesAtMillis, nowMillis)
    val weeklyNote = state.weeklyProgress?.let { "${it.completedCount}/${it.targetCount} wk" }
    val streakNote = if (state.metrics.currentStreak > 0) KairoFormatters.formatHabitMomentum(state.metrics) else null
    val cueLine = state.habit.cue.ifBlank { state.habit.description }
    val latestMood = bundle?.completions
        ?.filter { it.localDate == state.activeDate && (it.moodTag.isNotBlank() || it.note.isNotBlank()) }
        ?.maxByOrNull { it.completedAt }
    val isDone = state.activeStatus == OccurrenceStatus.COMPLETED || state.activeStatus == OccurrenceStatus.RESTORED

    val subtitleParts = buildList {
        if (closesNote != null) add(closesNote) else add(windowSummary)
        if (weeklyNote != null) add(weeklyNote)
        if (cueLine.isNotBlank()) add(cueLine)
    }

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
                    text = subtitleParts.joinToString(" \u00B7 "),
                    style = KairoTheme.typography.secondary,
                    color = if (closesNote != null) colors.accentSecondary else colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (isDone && onOpenReflection != null) {
                    val tagText = latestMood?.let {
                        listOf(it.moodTag, it.note).filter { s -> s.isNotBlank() }.joinToString(": ")
                    }.orEmpty()
                    Text(
                        text = if (tagText.isNotBlank()) tagText else "+ Note",
                        style = KairoTheme.typography.metadata,
                        color = if (tagText.isNotBlank()) colors.accentPrimary else colors.textMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.clickable(onClick = onOpenReflection)
                    )
                }
            }
            Spacer(Modifier.width(KairoSpacing.xs))

            if (streakNote != null) {
                Text(
                    text = streakNote,
                    style = KairoTheme.typography.numericBadge,
                    color = if (isDone) colors.statusCompleted else colors.textMuted,
                    modifier = Modifier.padding(end = 4.dp)
                )
            }

            if (state.canUndoNow && state.canCompleteNow && state.activeActualCount > 0) {
                IconButton(
                    onClick = onUndoStep,
                    modifier = Modifier.size(40.dp)
                ) {
                    Icon(KairoIcons.Undo, contentDescription = "Undo step", tint = colors.textSecondary, modifier = Modifier.size(18.dp))
                }
            }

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
                    expectedCount = state.activeExpectedCount,
                    actualCount = state.activeActualCount,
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
