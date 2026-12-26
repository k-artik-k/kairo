package app.kairo

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Intent
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import app.kairo.core.designsystem.KairoButtonStyles
import app.kairo.core.designsystem.KairoIcons
import app.kairo.core.designsystem.KairoSpacing
import app.kairo.core.designsystem.KairoTheme
import app.kairo.core.model.AppThemeMode
import app.kairo.core.model.CompletionSource
import app.kairo.core.model.OccurrenceStatus
import app.kairo.core.model.WidgetThemePreset
import app.kairo.core.scheduling.ScheduleEvaluator
import app.kairo.core.widgets.KairoWidgetReceiver
import app.kairo.core.widgets.PendingPinWidgetDraft
import app.kairo.core.widgets.PinWidgetSuccessReceiver
import app.kairo.core.widgets.WidgetPreviewCard
import app.kairo.core.widgets.WidgetPreviewSize
import app.kairo.core.widgets.WidgetStateMapper
import app.kairo.data.AppPreferences
import app.kairo.data.HabitDraft
import app.kairo.data.ReminderDraft
import app.kairo.data.TimeWindowDraft
import app.kairo.data.ToggleResult
import app.kairo.di.KairoAppContainer
import app.kairo.feature.common.KairoFilterPill
import app.kairo.feature.habitdetails.HabitDetailsScreen
import app.kairo.feature.habits.HabitEditorScreen
import app.kairo.feature.habits.HabitFilterStatus
import app.kairo.feature.habits.HabitsScreen
import app.kairo.feature.history.HistoryScreen
import app.kairo.feature.history.HistoryTab
import app.kairo.feature.insights.InsightsRange
import app.kairo.feature.insights.InsightsScreen
import app.kairo.feature.settings.SettingsScreen
import app.kairo.feature.today.TodayScreen
import app.kairo.feature.widgetstudio.WidgetStudioScreen
import app.kairo.navigation.KairoRoute
import app.kairo.navigation.TopLevelTab
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.ZoneId
import java.time.ZonedDateTime

@Composable
fun KairoApp(
    container: KairoAppContainer,
    deepLinkEvent: Pair<String, Long>?
) {
    val context = LocalContext.current
    val prefSnapshot by container.preferencesState.collectAsState()
    val prefs = prefSnapshot ?: AppPreferences()
    val evaluatedHabits by container.habitRepository.observeAllEvaluatedHabits().collectAsState(initial = emptyList())
    val bundles by container.habitRepository.observeAllBundles().collectAsState(initial = emptyList())
    val widgetConfigs by container.habitRepository.observeWidgetConfigs().collectAsState(initial = emptyList())
    val streakBreaks by container.habitRepository.observeAllStreakBreaksWithHabit().collectAsState(initial = emptyList())
    val auditEvents by container.habitRepository.observeAuditEvents(200).collectAsState(initial = emptyList())

    val bundlesById = remember(bundles) { bundles.associateBy { it.habit.id } }
    var today by remember { mutableStateOf(container.timeProvider.localDate()) }
    var nowMillis by remember { mutableStateOf(container.timeProvider.instant().toEpochMilli()) }

    // Boundary ticker keeps midnight rollovers and window openings/closings live while open.
    LaunchedEffect(bundles) {
        while (true) {
            val now = container.timeProvider.instant()
            val zone = container.timeProvider.zoneId()
            today = now.atZone(zone).toLocalDate()
            nowMillis = now.toEpochMilli()
            container.habitRepository.refreshClockTick()

            val nextBoundary = buildList {
                add(ZonedDateTime.of(today.plusDays(1), LocalTime.MIDNIGHT, zone).toInstant())
                bundles.forEach { b ->
                    ScheduleEvaluator.nextBoundaryAfter(b.habit, b.schedules, b.timeWindows, now, zone)?.let(::add)
                }
            }.filter { it.isAfter(now) }.minOrNull() ?: now.plusSeconds(300)

            val waitMs = (nextBoundary.toEpochMilli() - now.toEpochMilli() + 250L).coerceIn(5_000L, 15 * 60_000L)
            delay(waitMs)
        }
    }

    val darkTheme = when (prefs.themeMode) {
        AppThemeMode.DARK -> true
        AppThemeMode.LIGHT -> false
        AppThemeMode.SYSTEM -> isSystemInDarkTheme()
    }

    var activeTab by remember { mutableStateOf(TopLevelTab.TODAY) }
    val detailStack = remember { mutableStateListOf<KairoRoute>() }
    val currentRoute: KairoRoute = detailStack.lastOrNull() ?: when (activeTab) {
        TopLevelTab.TODAY -> KairoRoute.Today
        TopLevelTab.HABITS -> KairoRoute.Habits
        TopLevelTab.INSIGHTS -> KairoRoute.Insights
        TopLevelTab.HISTORY -> KairoRoute.History
    }

    // Hoisted top-level tab filter state so switching tabs preserves context
    var habitsSearch by remember { mutableStateOf("") }
    var habitsStatusFilter by remember { mutableStateOf(HabitFilterStatus.ACTIVE) }
    var habitsCategoryFilter by remember { mutableStateOf("All") }

    var insightsRange by remember { mutableStateOf(InsightsRange.DAYS_30) }
    var insightsHabitId by remember { mutableStateOf<String?>(null) }

    var historyTab by remember { mutableStateOf(HistoryTab.CALENDAR) }
    var historyMonth by remember { mutableStateOf(YearMonth.from(today)) }
    var historySelectedDate by remember { mutableStateOf(today) }
    var historyHabitId by remember { mutableStateOf<String?>(null) }

    var pinBridgeHabitId by remember { mutableStateOf<String?>(null) }

    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    LaunchedEffect(deepLinkEvent) {
        val targetId = deepLinkEvent?.first
        if (!targetId.isNullOrBlank()) {
            activeTab = TopLevelTab.TODAY
            detailStack.clear()
            detailStack.add(KairoRoute.HabitDetails(targetId))
        }
    }

    fun showMessage(msg: String) {
        scope.launch {
            snackbarHostState.currentSnackbarData?.dismiss()
            snackbarHostState.showSnackbar(msg)
        }
    }

    fun navigateTo(route: KairoRoute) {
        if (detailStack.lastOrNull() != route) {
            detailStack.add(route)
        }
    }

    fun switchTopLevel(tab: TopLevelTab) {
        detailStack.clear()
        activeTab = tab
    }

    fun popBack() {
        when {
            detailStack.isNotEmpty() -> detailStack.removeAt(detailStack.lastIndex)
            activeTab != TopLevelTab.TODAY -> activeTab = TopLevelTab.TODAY
        }
    }

    BackHandler(enabled = detailStack.isNotEmpty() || activeTab != TopLevelTab.TODAY) {
        popBack()
    }

    fun buildTemplateDraft(key: String): HabitDraft {
        val zoneId = ZoneId.systemDefault().id
        return when (key) {
            "gym" -> HabitDraft(
                name = "Gym",
                iconName = "dumbbell",
                colorHex = 0xFFC7E86A,
                category = "Fitness",
                cue = "Right after waking up",
                startDate = today,
                timezoneId = zoneId,
                frequencyType = app.kairo.core.model.FrequencyType.DAILY,
                timeWindows = listOf(TimeWindowDraft(startTime = LocalTime.of(4, 0), endTime = LocalTime.of(7, 0), strictMode = true)),
                reminders = listOf(ReminderDraft(reminderTime = LocalTime.of(5, 30), snoozeDurationMinutes = prefs.defaultSnoozeMinutes))
            )
            "reading" -> HabitDraft(
                name = "Reading",
                iconName = "book",
                colorHex = 0xFF7CC6FE,
                category = "Focus",
                cue = "Before sleep",
                startDate = today,
                timezoneId = zoneId,
                frequencyType = app.kairo.core.model.FrequencyType.DAILY,
                timeWindows = listOf(TimeWindowDraft(startTime = LocalTime.of(20, 0), endTime = LocalTime.of(23, 0), strictMode = true))
            )
            else -> HabitDraft(
                name = "Meditation",
                iconName = "lotus",
                colorHex = 0xFF8CD775,
                category = "Mind",
                cue = "After morning tea",
                startDate = today,
                timezoneId = zoneId,
                frequencyType = app.kairo.core.model.FrequencyType.WEEKLY_TARGET,
                weeklyTarget = 3,
                weekStartDay = prefs.defaultWeekStartDay
            )
        }
    }

    KairoTheme(darkTheme = darkTheme, userReducedMotion = prefs.reducedMotionOverride) {
        val colors = KairoTheme.colors
        val showBottomBar = detailStack.isEmpty()

        Scaffold(
            modifier = Modifier
                .fillMaxSize()
                .background(colors.background)
                .statusBarsPadding(),
            containerColor = colors.background,
            contentWindowInsets = WindowInsets(0),
            snackbarHost = { SnackbarHost(snackbarHostState) },
            bottomBar = {
                if (showBottomBar) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(colors.background)
                            .navigationBarsPadding()
                    ) {
                        HorizontalDivider(thickness = 0.5.dp, color = colors.borderMuted.copy(alpha = 0.7f))
                        NavigationBar(
                            containerColor = colors.background,
                            tonalElevation = 0.dp
                        ) {
                            TopLevelTab.entries.forEach { tab ->
                                val selected = activeTab == tab
                                val icon = when (tab) {
                                    TopLevelTab.TODAY -> KairoIcons.Today
                                    TopLevelTab.HABITS -> KairoIcons.Habits
                                    TopLevelTab.INSIGHTS -> KairoIcons.Insights
                                    TopLevelTab.HISTORY -> KairoIcons.History
                                }
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { switchTopLevel(tab) },
                                    icon = { Icon(icon, contentDescription = tab.label) },
                                    label = { Text(tab.label, style = KairoTheme.typography.metadata) },
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = colors.accentPrimary,
                                        selectedTextColor = colors.textPrimary,
                                        indicatorColor = androidx.compose.ui.graphics.Color.Transparent,
                                        unselectedIconColor = colors.textMuted,
                                        unselectedTextColor = colors.textMuted
                                    )
                                )
                            }
                        }
                    }
                }
            }
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .then(if (!showBottomBar) Modifier.navigationBarsPadding() else Modifier)
            ) {
                when (currentRoute) {
                    is KairoRoute.Today -> {
                        TodayScreen(
                            today = today,
                            nowMillis = nowMillis,
                            preferences = prefs,
                            evaluatedHabits = evaluatedHabits,
                            bundlesById = bundlesById,
                            installedWidgets = widgetConfigs,
                            onToggleHabit = { habitId ->
                                scope.launch {
                                    when (val res = container.habitRepository.toggleCompletion(habitId, CompletionSource.APPLICATION)) {
                                        is ToggleResult.Blocked -> showMessage(res.reason)
                                        is ToggleResult.Undone -> showMessage("Completion undone")
                                        else -> Unit
                                    }
                                }
                            },
                            onUndoHabit = { habitId ->
                                scope.launch {
                                    when (val res = container.habitRepository.undoCompletion(habitId)) {
                                        is ToggleResult.Blocked -> showMessage(res.reason)
                                        is ToggleResult.Undone -> showMessage("Undone")
                                        else -> Unit
                                    }
                                }
                            },
                            onUpdateReflection = { habitId, date, note, mood ->
                                scope.launch {
                                    container.habitRepository.updateLatestCompletionReflection(habitId, date, note, mood)
                                    showMessage("Check-in saved")
                                }
                            },
                            onOpenHabitDetails = { id -> navigateTo(KairoRoute.HabitDetails(id)) },
                            onCreateHabit = { preset -> navigateTo(KairoRoute.HabitEditor(null, preset)) },
                            onQuickCreateTemplate = { key ->
                                scope.launch {
                                    val newId = container.habitRepository.saveHabit(buildTemplateDraft(key))
                                    if (widgetConfigs.isEmpty() && !prefs.onboardingPinDismissed) {
                                        pinBridgeHabitId = newId
                                    } else {
                                        showMessage("Habit created")
                                    }
                                }
                            },
                            onOpenWidgetStudio = { habitId -> navigateTo(KairoRoute.WidgetStudio(habitId)) },
                            onOpenSettings = { navigateTo(KairoRoute.Settings) },
                            onDismissPinBanner = {
                                scope.launch { container.settingsRepository.setOnboardingPinDismissed(true) }
                            },
                            onDismissRescueHabit = { habitId ->
                                scope.launch {
                                    val prefix = "$today|"
                                    val existing = if (prefs.dismissedRescueToken.startsWith(prefix)) {
                                        prefs.dismissedRescueToken.removePrefix(prefix).split(",").filter { it.isNotBlank() }.toSet()
                                    } else emptySet()
                                    val updated = (existing + habitId).joinToString(",")
                                    container.settingsRepository.setDismissedRescueToken("$prefix$updated")
                                }
                            },
                            onPreviewRestore = { id, date -> container.habitRepository.previewRestoration(id, date) },
                            onConfirmRestore = { id, date ->
                                scope.launch {
                                    container.habitRepository.restoreMissedOccurrence(id, date)
                                    showMessage("Occurrence restored and streak recalculated")
                                }
                            },
                            onExcuseDate = { id, date ->
                                scope.launch {
                                    container.habitRepository.excuseOccurrence(id, date)
                                    showMessage("Occurrence excused")
                                }
                            },
                            onFeedbackMessage = ::showMessage
                        )
                    }

                    is KairoRoute.Habits -> {
                        HabitsScreen(
                            today = today,
                            evaluatedHabits = evaluatedHabits,
                            bundlesById = bundlesById,
                            searchQuery = habitsSearch,
                            onSearchChange = { habitsSearch = it },
                            statusFilter = habitsStatusFilter,
                            onStatusFilterChange = { habitsStatusFilter = it },
                            categoryFilter = habitsCategoryFilter,
                            onCategoryFilterChange = { habitsCategoryFilter = it },
                            onCreateHabit = { navigateTo(KairoRoute.HabitEditor(null, null)) },
                            onEditHabit = { id -> navigateTo(KairoRoute.HabitEditor(id, null)) },
                            onOpenHabitDetails = { id -> navigateTo(KairoRoute.HabitDetails(id)) },
                            onDuplicateHabit = { id ->
                                scope.launch {
                                    container.habitRepository.duplicateHabit(id)
                                    showMessage("Habit duplicated")
                                }
                            },
                            onMoveOrder = { id, up ->
                                scope.launch { container.habitRepository.moveHabitOrder(id, up) }
                            },
                            onPauseHabit = { id, start, end, reason ->
                                scope.launch {
                                    container.habitRepository.pauseHabit(id, start, end, reason)
                                    showMessage("Habit paused")
                                }
                            },
                            onResumeHabit = { id ->
                                scope.launch {
                                    container.habitRepository.resumeHabit(id)
                                    showMessage("Habit resumed")
                                }
                            },
                            onArchiveHabit = { id ->
                                scope.launch {
                                    container.habitRepository.archiveHabit(id)
                                    showMessage("Habit archived")
                                }
                            },
                            onRestoreArchived = { id ->
                                scope.launch {
                                    container.habitRepository.restoreFromArchive(id)
                                    showMessage("Habit restored")
                                }
                            },
                            onDeletePermanently = { id ->
                                scope.launch {
                                    container.habitRepository.deleteHabitPermanently(id)
                                    showMessage("Habit deleted")
                                }
                            },
                            onOpenWidgetStudio = { id -> navigateTo(KairoRoute.WidgetStudio(id)) }
                        )
                    }

                    is KairoRoute.Insights -> {
                        InsightsScreen(
                            today = today,
                            evaluatedHabits = evaluatedHabits,
                            bundlesById = bundlesById,
                            selectedRange = insightsRange,
                            onRangeChange = { insightsRange = it },
                            selectedHabitId = insightsHabitId,
                            onHabitFilterChange = { insightsHabitId = it },
                            onOpenHabitDetails = { id -> navigateTo(KairoRoute.HabitDetails(id)) },
                            onNavigateToToday = { switchTopLevel(TopLevelTab.TODAY) }
                        )
                    }

                    is KairoRoute.History -> {
                        HistoryScreen(
                            today = today,
                            weekStartDay = prefs.defaultWeekStartDay,
                            evaluatedHabits = evaluatedHabits,
                            bundlesById = bundlesById,
                            allBreaks = streakBreaks,
                            auditEvents = auditEvents,
                            activeTab = historyTab,
                            onTabChange = { historyTab = it },
                            displayedMonth = historyMonth,
                            onMonthChange = { historyMonth = it },
                            selectedDate = historySelectedDate,
                            onSelectDate = { historySelectedDate = it },
                            filterHabitId = historyHabitId,
                            onFilterHabitChange = { historyHabitId = it },
                            onPreviewRestore = { id, date -> container.habitRepository.previewRestoration(id, date) },
                            onConfirmRestore = { id, date ->
                                scope.launch {
                                    container.habitRepository.restoreMissedOccurrence(id, date)
                                    showMessage("Occurrence restored")
                                }
                            },
                            onManualCompleteDate = { id, date ->
                                scope.launch {
                                    container.habitRepository.completeHabit(
                                        habitId = id,
                                        source = CompletionSource.MANUAL_CORRECTION,
                                        targetDate = date,
                                        allowHistoricalCorrection = true
                                    )
                                    showMessage("Completion recorded")
                                }
                            },
                            onUndoDate = { id, date ->
                                scope.launch {
                                    container.habitRepository.undoCompletion(id, date)
                                    showMessage("Entry undone")
                                }
                            },
                            onExcuseDate = { id, date ->
                                scope.launch {
                                    container.habitRepository.excuseOccurrence(id, date)
                                    showMessage("Occurrence excused")
                                }
                            },
                            onUpdateReflection = { id, date, note, mood ->
                                scope.launch {
                                    container.habitRepository.updateLatestCompletionReflection(id, date, note, mood)
                                    showMessage("Check-in updated")
                                }
                            },
                            onFeedbackMessage = ::showMessage
                        )
                    }

                    is KairoRoute.HabitDetails -> {
                        val eval = evaluatedHabits.firstOrNull { it.habit.id == currentRoute.habitId }
                        val bundle = bundlesById[currentRoute.habitId]
                        if (eval == null || bundle == null) {
                            LaunchedEffect(Unit) { popBack() }
                        } else {
                            HabitDetailsScreen(
                                state = eval,
                                bundle = bundle,
                                boundWidgets = widgetConfigs.filter { it.habitId == eval.habit.id },
                                today = today,
                                weekStartDay = prefs.defaultWeekStartDay,
                                onBack = ::popBack,
                                onEdit = { navigateTo(KairoRoute.HabitEditor(eval.habit.id, null)) },
                                onToggleToday = {
                                    scope.launch {
                                        when (val res = container.habitRepository.toggleCompletion(eval.habit.id, CompletionSource.APPLICATION)) {
                                            is ToggleResult.Blocked -> showMessage(res.reason)
                                            is ToggleResult.Undone -> showMessage("Completion undone")
                                            else -> Unit
                                        }
                                    }
                                },
                                onExcuseDate = { date ->
                                    scope.launch {
                                        container.habitRepository.excuseOccurrence(eval.habit.id, date)
                                        showMessage("Occurrence excused")
                                    }
                                },
                                onManualCompleteDate = { date ->
                                    scope.launch {
                                        container.habitRepository.completeHabit(
                                            habitId = eval.habit.id,
                                            source = CompletionSource.MANUAL_CORRECTION,
                                            targetDate = date,
                                            allowHistoricalCorrection = true
                                        )
                                        showMessage("Completion recorded")
                                    }
                                },
                                onUndoDate = { date ->
                                    scope.launch {
                                        container.habitRepository.undoCompletion(eval.habit.id, date)
                                        showMessage("Entry undone")
                                    }
                                },
                                onUpdateReflection = { date, note, mood ->
                                    scope.launch {
                                        container.habitRepository.updateLatestCompletionReflection(eval.habit.id, date, note, mood)
                                        showMessage("Check-in saved")
                                    }
                                },
                                onPreviewRestore = { date -> container.habitRepository.previewRestoration(eval.habit.id, date) },
                                onConfirmRestore = { date ->
                                    scope.launch {
                                        container.habitRepository.restoreMissedOccurrence(eval.habit.id, date)
                                        showMessage("Occurrence restored")
                                    }
                                },
                                onPause = { s, e, r ->
                                    scope.launch { container.habitRepository.pauseHabit(eval.habit.id, s, e, r) }
                                },
                                onResume = {
                                    scope.launch { container.habitRepository.resumeHabit(eval.habit.id) }
                                },
                                onArchive = {
                                    scope.launch {
                                        container.habitRepository.archiveHabit(eval.habit.id)
                                        popBack()
                                    }
                                },
                                onRestoreArchived = {
                                    scope.launch { container.habitRepository.restoreFromArchive(eval.habit.id) }
                                },
                                onDelete = {
                                    scope.launch {
                                        container.habitRepository.deleteHabitPermanently(eval.habit.id)
                                        popBack()
                                    }
                                },
                                onOpenWidgetStudio = { navigateTo(KairoRoute.WidgetStudio(eval.habit.id)) },
                                onFeedbackMessage = ::showMessage
                            )
                        }
                    }

                    is KairoRoute.HabitEditor -> {
                        val existing = currentRoute.habitId?.let { bundlesById[it] }
                        HabitEditorScreen(
                            existingBundle = existing,
                            presetKey = currentRoute.presetKey,
                            defaultWeekStartDay = prefs.defaultWeekStartDay,
                            defaultSnoozeMinutes = prefs.defaultSnoozeMinutes,
                            today = today,
                            onBack = ::popBack,
                            onSave = { draft ->
                                scope.launch {
                                    val savedId = container.habitRepository.saveHabit(draft)
                                    popBack()
                                    if (draft.existingId == null && widgetConfigs.isEmpty() && !prefs.onboardingPinDismissed) {
                                        pinBridgeHabitId = savedId
                                    } else {
                                        showMessage(if (draft.existingId == null) "Habit created" else "Habit updated")
                                    }
                                }
                            }
                        )
                    }

                    is KairoRoute.WidgetStudio -> {
                        WidgetStudioScreen(
                            initialHabitId = currentRoute.habitId,
                            evaluatedHabits = evaluatedHabits,
                            installedWidgets = widgetConfigs,
                            onBack = ::popBack,
                            onCreateHabit = { navigateTo(KairoRoute.HabitEditor(null, null)) },
                            onSavePendingPinDraft = { json ->
                                container.settingsRepository.savePendingPinWidgetPreset(json)
                            },
                            onUpdateExistingWidget = { cfg ->
                                scope.launch { container.habitRepository.saveWidgetConfig(cfg) }
                            },
                            onFeedbackMessage = ::showMessage
                        )
                    }

                    is KairoRoute.Settings -> {
                        SettingsScreen(
                            preferences = prefs,
                            backupManager = container.backupManager,
                            onBack = ::popBack,
                            onThemeChange = { mode -> scope.launch { container.settingsRepository.setThemeMode(mode) } },
                            onWeekStartChange = { day -> scope.launch { container.settingsRepository.setDefaultWeekStartDay(day) } },
                            onSnoozeChange = { mins -> scope.launch { container.settingsRepository.setDefaultSnoozeMinutes(mins) } },
                            onReducedMotionChange = { red -> scope.launch { container.settingsRepository.setReducedMotionOverride(red) } },
                            onAfterBackupRestored = { container.reconcileAndRefreshAll() },
                            onFeedbackMessage = ::showMessage
                        )
                    }
                }
            }
        }

        // Post-Creation Widget-First Onboarding Bridge
        val bridgeId = pinBridgeHabitId
        val bridgeHabit = bridgeId?.let { id -> evaluatedHabits.firstOrNull { it.habit.id == id } }
        if (bridgeHabit != null) {
            var bridgePreset by remember(bridgeId) { mutableStateOf(WidgetThemePreset.LIME) }
            val bridgeConfig = remember(bridgeId, bridgePreset) {
                WidgetStateMapper.defaultConfig(0, bridgeHabit.habit.id).copy(
                    preset = bridgePreset,
                    backgroundColor = bridgePreset.backgroundColor,
                    accentColor = bridgePreset.accentColor,
                    textColor = bridgePreset.textColor
                )
            }
            val appWidgetManager = remember { AppWidgetManager.getInstance(context) }
            val pinSupported = remember { appWidgetManager.isRequestPinAppWidgetSupported }

            AlertDialog(
                onDismissRequest = { pinBridgeHabitId = null },
                containerColor = colors.surfacePrimary,
                title = {
                    Column {
                        Text("STEP 2 OF 2", style = KairoTheme.typography.metadata, color = colors.accentPrimary)
                        Spacer(Modifier.height(2.dp))
                        Text("Pin ${bridgeHabit.habit.name} widget", style = KairoTheme.typography.pageTitle, color = colors.textPrimary)
                    }
                },
                text = {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(KairoSpacing.md)
                    ) {
                        WidgetPreviewCard(
                            config = bridgeConfig,
                            habitName = bridgeHabit.habit.name,
                            habitIconName = bridgeHabit.habit.iconName,
                            currentStreak = bridgeHabit.metrics.currentStreak,
                            status = OccurrenceStatus.AVAILABLE,
                            previewSize = WidgetPreviewSize.MEDIUM,
                            isWeeklyTarget = bridgeHabit.metrics.isWeeklyTargetHabit,
                            habitCue = bridgeHabit.habit.cue
                        )
                        @OptIn(ExperimentalLayoutApi::class)
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            listOf(
                                WidgetThemePreset.LIME,
                                WidgetThemePreset.TANGERINE,
                                WidgetThemePreset.FOREST,
                                WidgetThemePreset.MONOCHROME,
                                WidgetThemePreset.CORAL
                            ).forEach { preset ->
                                KairoFilterPill(
                                    label = preset.displayName,
                                    selected = bridgePreset == preset,
                                    onClick = { bridgePreset = preset }
                                )
                            }
                        }
                    }
                },
                confirmButton = {
                    Button(
                        onClick = {
                            if (pinSupported) {
                                scope.launch {
                                    val draftJson = Json.encodeToString(
                                        PendingPinWidgetDraft(
                                            habitId = bridgeHabit.habit.id,
                                            preset = bridgeConfig.preset.name,
                                            backgroundColor = bridgeConfig.backgroundColor,
                                            accentColor = bridgeConfig.accentColor,
                                            textColor = bridgeConfig.textColor,
                                            shape = bridgeConfig.shape.name,
                                            cornerRadiusDp = bridgeConfig.cornerRadiusDp,
                                            showIcon = bridgeConfig.showIcon,
                                            showStreak = bridgeConfig.showStreak,
                                            showStatusLabel = bridgeConfig.showStatusLabel,
                                            compactMode = bridgeConfig.compactMode,
                                            completedAppearance = bridgeConfig.completedAppearance.name
                                        )
                                    )
                                    container.settingsRepository.savePendingPinWidgetPreset(draftJson)
                                    val provider = ComponentName(context, KairoWidgetReceiver::class.java)
                                    val successIntent = Intent(context, PinWidgetSuccessReceiver::class.java).apply {
                                        setPackage(context.packageName)
                                    }
                                    val piFlags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
                                    } else {
                                        PendingIntent.FLAG_UPDATE_CURRENT
                                    }
                                    val pi = PendingIntent.getBroadcast(
                                        context,
                                        System.currentTimeMillis().toInt(),
                                        successIntent,
                                        piFlags
                                    )
                                    if (!appWidgetManager.requestPinAppWidget(provider, null, pi)) {
                                        showMessage("Add Kairo from your launcher widget picker")
                                    }
                                }
                                pinBridgeHabitId = null
                            } else {
                                pinBridgeHabitId = null
                                navigateTo(KairoRoute.WidgetStudio(bridgeHabit.habit.id))
                            }
                        },
                        colors = KairoButtonStyles.primary()
                    ) {
                        Text(if (pinSupported) "Pin to Home" else "Open Widgets")
                    }
                },
                dismissButton = {
                    TextButton(onClick = { pinBridgeHabitId = null }) {
                        Text("Later", color = colors.textSecondary)
                    }
                }
            )
        }
    }
}
