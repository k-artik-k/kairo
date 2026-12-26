package app.kairo.feature.habits

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.kairo.core.designsystem.KairoButtonStyles
import app.kairo.core.designsystem.KairoIcons
import app.kairo.core.designsystem.KairoSpacing
import app.kairo.core.designsystem.KairoTheme
import app.kairo.core.model.HabitBundle
import app.kairo.core.model.HabitStatus
import app.kairo.core.scheduling.EvaluatedHabitState
import app.kairo.feature.common.EmptyStateView
import app.kairo.feature.common.HabitIconBadge
import app.kairo.feature.common.KairoDatePickerDialog
import app.kairo.feature.common.KairoFilterPill
import app.kairo.feature.common.KairoFormatters
import app.kairo.feature.common.KairoTopBar
import java.time.LocalDate

enum class HabitFilterStatus(val label: String) {
    ACTIVE("Active"),
    PAUSED("Paused"),
    ARCHIVED("Archived"),
    ALL("All")
}

@Composable
fun HabitsScreen(
    today: LocalDate,
    evaluatedHabits: List<EvaluatedHabitState>,
    bundlesById: Map<String, HabitBundle>,
    searchQuery: String = "",
    onSearchChange: (String) -> Unit = {},
    statusFilter: HabitFilterStatus = HabitFilterStatus.ACTIVE,
    onStatusFilterChange: (HabitFilterStatus) -> Unit = {},
    categoryFilter: String = "All",
    onCategoryFilterChange: (String) -> Unit = {},
    onCreateHabit: () -> Unit,
    onEditHabit: (String) -> Unit,
    onOpenHabitDetails: (String) -> Unit,
    onDuplicateHabit: (String) -> Unit,
    onMoveOrder: (String, Boolean) -> Unit,
    onPauseHabit: (String, LocalDate, LocalDate?, String) -> Unit,
    onResumeHabit: (String) -> Unit,
    onArchiveHabit: (String) -> Unit,
    onRestoreArchived: (String) -> Unit,
    onDeletePermanently: (String) -> Unit,
    onOpenWidgetStudio: (String) -> Unit
) {
    val colors = KairoTheme.colors
    var reordering by remember { mutableStateOf(false) }

    val categories = remember(evaluatedHabits) {
        listOf("All") + evaluatedHabits.map { it.habit.category }.distinct().sorted()
    }

    val filtered = remember(evaluatedHabits, searchQuery, statusFilter, categoryFilter) {
        evaluatedHabits.filter { eval ->
            val h = eval.habit
            val matchesStatus = when (statusFilter) {
                HabitFilterStatus.ACTIVE -> h.status == HabitStatus.ACTIVE
                HabitFilterStatus.PAUSED -> h.status == HabitStatus.PAUSED
                HabitFilterStatus.ARCHIVED -> h.status == HabitStatus.ARCHIVED
                HabitFilterStatus.ALL -> true
            }
            val matchesCategory = categoryFilter == "All" || h.category.equals(categoryFilter, ignoreCase = true)
            val matchesSearch = searchQuery.isBlank() ||
                h.name.contains(searchQuery, ignoreCase = true) ||
                h.description.contains(searchQuery, ignoreCase = true) ||
                h.category.contains(searchQuery, ignoreCase = true)
            matchesStatus && matchesCategory && matchesSearch
        }
    }

    var deleteTarget by remember { mutableStateOf<EvaluatedHabitState?>(null) }
    var pauseTarget by remember { mutableStateOf<EvaluatedHabitState?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
    ) {
        KairoTopBar(
            title = "Habits",
            subtitle = "${evaluatedHabits.count { it.habit.status == HabitStatus.ACTIVE }} active",
            actions = {
                Button(
                    onClick = onCreateHabit,
                    colors = KairoButtonStyles.primary(),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                    modifier = Modifier.height(KairoSpacing.minTouchTarget)
                ) {
                    Icon(KairoIcons.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("New")
                }
            }
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = KairoSpacing.screenHorizontal, vertical = KairoSpacing.sm),
            verticalArrangement = Arrangement.spacedBy(KairoSpacing.xs)
        ) {
            if (evaluatedHabits.size >= 3 || searchQuery.isNotBlank()) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = onSearchChange,
                    placeholder = { Text("Search") },
                    leadingIcon = { Icon(KairoIcons.Search, contentDescription = null) },
                    trailingIcon = if (searchQuery.isNotBlank()) {
                        {
                            IconButton(onClick = { onSearchChange("") }) {
                                Icon(KairoIcons.Close, contentDescription = "Clear search")
                            }
                        }
                    } else null,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(KairoSpacing.xs)
            ) {
                HabitFilterStatus.entries.forEach { st ->
                    KairoFilterPill(
                        label = st.label,
                        selected = statusFilter == st,
                        onClick = { onStatusFilterChange(st) }
                    )
                }
                if (statusFilter == HabitFilterStatus.ACTIVE && searchQuery.isBlank() && categoryFilter == "All" && filtered.size > 1) {
                    KairoFilterPill(
                        label = if (reordering) "Done reordering" else "Reorder",
                        selected = reordering,
                        onClick = { reordering = !reordering }
                    )
                }
            }

            if (categories.size > 2) {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(KairoSpacing.xs)
                ) {
                    categories.forEach { cat ->
                        KairoFilterPill(
                            label = cat,
                            selected = categoryFilter == cat,
                            onClick = { onCategoryFilterChange(cat) }
                        )
                    }
                }
            }
        }

        HorizontalDivider(thickness = 0.5.dp, color = colors.borderMuted.copy(alpha = 0.5f))

        if (filtered.isEmpty()) {
            EmptyStateView(
                title = if (evaluatedHabits.isEmpty()) "No habits" else "No matching habits",
                body = "",
                actionLabel = when {
                    evaluatedHabits.isEmpty() -> "Create Habit"
                    searchQuery.isNotBlank() || categoryFilter != "All" -> "Clear filters"
                    else -> null
                },
                onAction = when {
                    evaluatedHabits.isEmpty() -> onCreateHabit
                    searchQuery.isNotBlank() || categoryFilter != "All" -> {
                        {
                            onSearchChange("")
                            onCategoryFilterChange("All")
                            onStatusFilterChange(HabitFilterStatus.ACTIVE)
                        }
                    }
                    else -> null
                }
            )
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = KairoSpacing.xxl)
            ) {
                itemsIndexed(filtered, key = { _, item -> item.habit.id }) { idx, state ->
                    val bundle = bundlesById[state.habit.id]
                    val latestSchedule = bundle?.schedules?.maxByOrNull { it.scheduleVersion }
                    val canReorder = reordering && statusFilter == HabitFilterStatus.ACTIVE && searchQuery.isBlank() && categoryFilter == "All"

                    HabitLibraryRow(
                        state = state,
                        scheduleSummary = KairoFormatters.formatScheduleSummary(latestSchedule),
                        windowSummary = KairoFormatters.formatWindowsSummary(bundle?.timeWindows.orEmpty()),
                        canMoveUp = canReorder && idx > 0,
                        canMoveDown = canReorder && idx < filtered.lastIndex,
                        onOpenDetails = { onOpenHabitDetails(state.habit.id) },
                        onEdit = { onEditHabit(state.habit.id) },
                        onDuplicate = { onDuplicateHabit(state.habit.id) },
                        onMoveUp = { onMoveOrder(state.habit.id, true) },
                        onMoveDown = { onMoveOrder(state.habit.id, false) },
                        onPauseClick = { pauseTarget = state },
                        onResumeClick = { onResumeHabit(state.habit.id) },
                        onArchiveClick = { onArchiveHabit(state.habit.id) },
                        onRestoreArchivedClick = { onRestoreArchived(state.habit.id) },
                        onAddWidgetClick = { onOpenWidgetStudio(state.habit.id) },
                        onDeleteClick = { deleteTarget = state }
                    )
                }
            }
        }
    }

    val pendingDelete = deleteTarget
    if (pendingDelete != null) {
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            containerColor = colors.surfacePrimary,
            title = {
                Text("Delete ${pendingDelete.habit.name}?", style = KairoTheme.typography.sectionTitle, color = colors.textPrimary)
            },
            text = {
                Text(
                    "Deletes all completions, streak breaks, and reminders.",
                    style = KairoTheme.typography.body,
                    color = colors.textSecondary
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onDeletePermanently(pendingDelete.habit.id)
                        deleteTarget = null
                    },
                    colors = KairoButtonStyles.destructive()
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (pendingDelete.habit.status != HabitStatus.ARCHIVED) {
                        TextButton(
                            onClick = {
                                onArchiveHabit(pendingDelete.habit.id)
                                deleteTarget = null
                            }
                        ) {
                            Text("Archive", color = colors.accentPrimary)
                        }
                    }
                    TextButton(onClick = { deleteTarget = null }) {
                        Text("Cancel", color = colors.textSecondary)
                    }
                }
            }
        )
    }

    val pendingPause = pauseTarget
    if (pendingPause != null) {
        PauseHabitDialog(
            habitName = pendingPause.habit.name,
            today = today,
            onDismiss = { pauseTarget = null },
            onConfirm = { start, end, reason ->
                onPauseHabit(pendingPause.habit.id, start, end, reason)
                pauseTarget = null
            }
        )
    }
}

@Composable
private fun HabitLibraryRow(
    state: EvaluatedHabitState,
    scheduleSummary: String,
    windowSummary: String,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onOpenDetails: () -> Unit,
    onEdit: () -> Unit,
    onDuplicate: () -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onPauseClick: () -> Unit,
    onResumeClick: () -> Unit,
    onArchiveClick: () -> Unit,
    onRestoreArchivedClick: () -> Unit,
    onAddWidgetClick: () -> Unit,
    onDeleteClick: () -> Unit
) {
    val colors = KairoTheme.colors
    var menuOpen by remember { mutableStateOf(false) }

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
                accentColor = Color(state.habit.colorHex)
            )
            Spacer(Modifier.width(KairoSpacing.sm))
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = state.habit.name,
                        style = KairoTheme.typography.cardTitle,
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (state.habit.status != HabitStatus.ACTIVE) {
                        Text(
                            text = KairoFormatters.formatHabitStatus(state.habit.status),
                            style = KairoTheme.typography.metadata,
                            color = colors.accentSecondary
                        )
                    }
                }
                Text(
                    text = "$scheduleSummary \u00B7 $windowSummary",
                    style = KairoTheme.typography.secondary,
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${KairoFormatters.formatHabitMomentum(state.metrics)} \u00B7 Best ${KairoFormatters.formatStreakUnit(state.metrics.longestStreak, state.metrics.isWeeklyTargetHabit)} \u00B7 ${state.habit.category}",
                    style = KairoTheme.typography.numericBadge,
                    color = colors.accentPrimary
                )
            }

            if (canMoveUp) {
                IconButton(onClick = onMoveUp, modifier = Modifier.size(40.dp)) {
                    Icon(KairoIcons.ArrowUp, contentDescription = "Move up", tint = colors.textSecondary)
                }
            }
            if (canMoveDown) {
                IconButton(onClick = onMoveDown, modifier = Modifier.size(40.dp)) {
                    Icon(KairoIcons.ArrowDown, contentDescription = "Move down", tint = colors.textSecondary)
                }
            }

            Box {
                IconButton(
                    onClick = { menuOpen = true },
                    modifier = Modifier.size(KairoSpacing.minTouchTarget)
                ) {
                    Icon(KairoIcons.More, contentDescription = "Actions", tint = colors.textPrimary)
                }
                DropdownMenu(
                    expanded = menuOpen,
                    onDismissRequest = { menuOpen = false },
                    containerColor = colors.surfaceElevated
                ) {
                    DropdownMenuItem(
                        text = { Text("Edit", color = colors.textPrimary) },
                        onClick = { menuOpen = false; onEdit() }
                    )
                    DropdownMenuItem(
                        text = { Text("Duplicate", color = colors.textPrimary) },
                        onClick = { menuOpen = false; onDuplicate() }
                    )
                    DropdownMenuItem(
                        text = { Text("Add Widget", color = colors.textPrimary) },
                        onClick = { menuOpen = false; onAddWidgetClick() }
                    )
                    if (state.habit.status == HabitStatus.ACTIVE) {
                        DropdownMenuItem(
                            text = { Text("Pause", color = colors.textPrimary) },
                            onClick = { menuOpen = false; onPauseClick() }
                        )
                    } else if (state.habit.status == HabitStatus.PAUSED) {
                        DropdownMenuItem(
                            text = { Text("Resume", color = colors.accentPrimary) },
                            onClick = { menuOpen = false; onResumeClick() }
                        )
                    }
                    if (state.habit.status != HabitStatus.ARCHIVED) {
                        DropdownMenuItem(
                            text = { Text("Archive", color = colors.textPrimary) },
                            onClick = { menuOpen = false; onArchiveClick() }
                        )
                    } else {
                        DropdownMenuItem(
                            text = { Text("Restore", color = colors.accentPrimary) },
                            onClick = { menuOpen = false; onRestoreArchivedClick() }
                        )
                    }
                    DropdownMenuItem(
                        text = { Text("Delete", color = colors.statusMissed) },
                        onClick = { menuOpen = false; onDeleteClick() }
                    )
                }
            }
        }
        HorizontalDivider(
            thickness = 0.5.dp,
            color = colors.borderMuted.copy(alpha = 0.45f),
            modifier = Modifier.padding(horizontal = KairoSpacing.screenHorizontal)
        )
    }
}

@Composable
fun PauseHabitDialog(
    habitName: String,
    today: LocalDate,
    onDismiss: () -> Unit,
    onConfirm: (LocalDate, LocalDate?, String) -> Unit
) {
    val colors = KairoTheme.colors
    var useDateRange by remember { mutableStateOf(false) }
    var startDate by remember { mutableStateOf(today) }
    var endDate by remember { mutableStateOf(today.plusDays(6)) }
    var reason by remember { mutableStateOf("") }
    var pickingStart by remember { mutableStateOf(false) }
    var pickingEnd by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.surfacePrimary,
        title = {
            Text("Pause $habitName", style = KairoTheme.typography.sectionTitle, color = colors.textPrimary)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(KairoSpacing.sm)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Date range", style = KairoTheme.typography.body, color = colors.textPrimary)
                    Switch(checked = useDateRange, onCheckedChange = { useDateRange = it })
                }
                if (useDateRange) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { pickingStart = true },
                            border = KairoButtonStyles.subtleBorder(),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(KairoFormatters.formatShortDate(startDate), style = KairoTheme.typography.metadata)
                        }
                        OutlinedButton(
                            onClick = { pickingEnd = true },
                            border = KairoButtonStyles.subtleBorder(),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(KairoFormatters.formatShortDate(endDate), style = KairoTheme.typography.metadata)
                        }
                    }
                }
                OutlinedTextField(
                    value = reason,
                    onValueChange = { reason = it },
                    label = { Text("Reason") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val effectiveEnd = if (useDateRange) maxOf(startDate, endDate) else null
                    onConfirm(startDate, effectiveEnd, reason)
                },
                colors = KairoButtonStyles.primary()
            ) {
                Text("Pause")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = colors.textSecondary)
            }
        }
    )

    if (pickingStart) {
        KairoDatePickerDialog(
            initialDate = startDate,
            onDismiss = { pickingStart = false },
            onConfirm = { picked ->
                startDate = picked
                if (endDate.isBefore(picked)) endDate = picked
                pickingStart = false
            }
        )
    }
    if (pickingEnd) {
        KairoDatePickerDialog(
            initialDate = endDate,
            onDismiss = { pickingEnd = false },
            onConfirm = { picked ->
                endDate = maxOf(startDate, picked)
                pickingEnd = false
            }
        )
    }
}
