package app.kairo

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.kairo.core.designsystem.KairoIcons
import app.kairo.core.designsystem.KairoTheme
import app.kairo.core.model.AppThemeMode
import app.kairo.core.model.CompletionSource
import app.kairo.data.ToggleResult
import app.kairo.di.KairoAppContainer
import app.kairo.feature.habitdetails.HabitDetailsScreen
import app.kairo.feature.habits.HabitEditorScreen
import app.kairo.feature.habits.HabitsScreen
import app.kairo.feature.history.HistoryScreen
import app.kairo.feature.insights.InsightsScreen
import app.kairo.feature.settings.SettingsScreen
import app.kairo.feature.today.TodayScreen
import app.kairo.feature.widgetstudio.WidgetStudioScreen
import app.kairo.navigation.KairoRoute
import app.kairo.navigation.TopLevelTab
import kotlinx.coroutines.launch

@Composable
fun KairoApp(
    container: KairoAppContainer,
    initialDeepLinkHabitId: String?
) {
    val prefs by container.settingsRepository.preferences.collectAsState(
        initial = container.currentPreferencesSnapshot()
    )
    val evaluatedHabits by container.habitRepository.observeAllEvaluatedHabits().collectAsState(initial = emptyList())
    val bundles by container.habitRepository.observeAllBundles().collectAsState(initial = emptyList())
    val widgetConfigs by container.habitRepository.observeWidgetConfigs().collectAsState(initial = emptyList())
    val streakBreaks by container.habitRepository.observeAllStreakBreaksWithHabit().collectAsState(initial = emptyList())
    val auditEvents by container.habitRepository.observeAuditEvents(200).collectAsState(initial = emptyList())

    val bundlesById = remember(bundles) { bundles.associateBy { it.habit.id } }
    val today = container.timeProvider.localDate()

    val darkTheme = when (prefs.themeMode) {
        AppThemeMode.DARK -> true
        AppThemeMode.LIGHT -> false
        AppThemeMode.SYSTEM -> isSystemInDarkTheme()
    }

    val backStack = remember { mutableStateListOf<KairoRoute>(KairoRoute.Today) }
    val currentRoute = backStack.lastOrNull() ?: KairoRoute.Today
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    LaunchedEffect(initialDeepLinkHabitId) {
        if (!initialDeepLinkHabitId.isNullOrBlank()) {
            backStack.clear()
            backStack.add(KairoRoute.Today)
            backStack.add(KairoRoute.HabitDetails(initialDeepLinkHabitId))
        }
    }

    fun showMessage(msg: String) {
        scope.launch {
            snackbarHostState.currentSnackbarData?.dismiss()
            snackbarHostState.showSnackbar(msg)
        }
    }

    fun navigateTo(route: KairoRoute) {
        if (backStack.lastOrNull() != route) {
            backStack.add(route)
        }
    }

    fun switchTopLevel(tab: TopLevelTab) {
        val target = when (tab) {
            TopLevelTab.TODAY -> KairoRoute.Today
            TopLevelTab.HABITS -> KairoRoute.Habits
            TopLevelTab.INSIGHTS -> KairoRoute.Insights
            TopLevelTab.HISTORY -> KairoRoute.History
        }
        backStack.clear()
        backStack.add(target)
    }

    fun popBack() {
        if (backStack.size > 1) {
            backStack.removeAt(backStack.lastIndex)
        }
    }

    BackHandler(enabled = backStack.size > 1) {
        popBack()
    }

    KairoTheme(darkTheme = darkTheme, userReducedMotion = prefs.reducedMotionOverride) {
        val colors = KairoTheme.colors
        val showBottomBar = currentRoute is KairoRoute.Today ||
            currentRoute is KairoRoute.Habits ||
            currentRoute is KairoRoute.Insights ||
            currentRoute is KairoRoute.History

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
                                val selected = when (tab) {
                                    TopLevelTab.TODAY -> currentRoute is KairoRoute.Today
                                    TopLevelTab.HABITS -> currentRoute is KairoRoute.Habits
                                    TopLevelTab.INSIGHTS -> currentRoute is KairoRoute.Insights
                                    TopLevelTab.HISTORY -> currentRoute is KairoRoute.History
                                }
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
            ) {
                when (currentRoute) {
                    is KairoRoute.Today -> {
                        TodayScreen(
                            today = today,
                            evaluatedHabits = evaluatedHabits,
                            bundlesById = bundlesById,
                            onToggleHabit = { habitId ->
                                scope.launch {
                                    when (val res = container.habitRepository.toggleCompletion(habitId, CompletionSource.APPLICATION)) {
                                        is ToggleResult.Blocked -> showMessage(res.reason)
                                        is ToggleResult.Undone -> showMessage("Completion undone")
                                        else -> Unit
                                    }
                                }
                            },
                            onOpenHabitDetails = { id -> navigateTo(KairoRoute.HabitDetails(id)) },
                            onCreateHabit = { preset -> navigateTo(KairoRoute.HabitEditor(null, preset)) },
                            onOpenWidgetStudio = { navigateTo(KairoRoute.WidgetStudio(null)) },
                            onOpenSettings = { navigateTo(KairoRoute.Settings) },
                            onPreviewRestore = { id, date -> container.habitRepository.previewRestoration(id, date) },
                            onConfirmRestore = { id, date ->
                                scope.launch {
                                    container.habitRepository.restoreMissedOccurrence(id, date)
                                    showMessage("Occurrence restored and streak recalculated")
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
                                    showMessage("Habit archived (history preserved)")
                                }
                            },
                            onRestoreArchived = { id ->
                                scope.launch {
                                    container.habitRepository.restoreFromArchive(id)
                                    showMessage("Habit restored to active")
                                }
                            },
                            onDeletePermanently = { id ->
                                scope.launch {
                                    container.habitRepository.deleteHabitPermanently(id)
                                    showMessage("Habit permanently deleted")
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
                            onOpenHabitDetails = { id -> navigateTo(KairoRoute.HabitDetails(id)) }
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
                                    showMessage("Historical completion recorded")
                                }
                            },
                            onUndoDate = { id, date ->
                                scope.launch {
                                    container.habitRepository.undoCompletion(id, date)
                                    showMessage("Historical entry undone")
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
                                    container.habitRepository.saveHabit(draft)
                                    showMessage(if (draft.existingId == null) "Habit created" else "Habit updated")
                                    popBack()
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
    }
}
