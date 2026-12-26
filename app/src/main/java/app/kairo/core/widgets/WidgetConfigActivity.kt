package app.kairo.core.widgets

import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import app.kairo.KairoApplication
import app.kairo.core.designsystem.HabitSwatchPalette
import app.kairo.core.designsystem.KairoButtonStyles
import app.kairo.core.designsystem.KairoCornerRadius
import app.kairo.core.designsystem.KairoSpacing
import app.kairo.core.designsystem.KairoTheme
import app.kairo.core.model.AppThemeMode
import app.kairo.core.model.CompletedAppearance
import app.kairo.core.model.HabitStatus
import app.kairo.core.model.OccurrenceStatus
import app.kairo.core.model.WidgetConfig
import app.kairo.core.model.WidgetMode
import app.kairo.core.model.WidgetShape
import app.kairo.core.model.WidgetThemePreset
import app.kairo.data.AppPreferences
import app.kairo.data.HabitDraft
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import java.time.ZoneId

class WidgetConfigActivity : ComponentActivity() {

    private var appWidgetId: Int = AppWidgetManager.INVALID_APPWIDGET_ID

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setResult(RESULT_CANCELED)

        appWidgetId = intent?.extras?.getInt(
            AppWidgetManager.EXTRA_APPWIDGET_ID,
            AppWidgetManager.INVALID_APPWIDGET_ID
        ) ?: AppWidgetManager.INVALID_APPWIDGET_ID

        if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) {
            finish()
            return
        }

        enableEdgeToEdge()
        val app = applicationContext as KairoApplication
        val repo = app.container.habitRepository
        val settingsRepo = app.container.settingsRepository

        setContent {
            val prefSnapshot by app.container.preferencesState.collectAsState()
            val prefs = prefSnapshot ?: AppPreferences()
            val darkTheme = when (prefs.themeMode) {
                AppThemeMode.DARK -> true
                AppThemeMode.LIGHT -> false
                AppThemeMode.SYSTEM -> androidx.compose.foundation.isSystemInDarkTheme()
            }

            KairoTheme(darkTheme = darkTheme, userReducedMotion = prefs.reducedMotionOverride) {
                val habits by repo.observeAllEvaluatedHabits().collectAsState(initial = emptyList())
                val activeHabits = remember(habits) {
                    habits.filter { it.habit.status != HabitStatus.ARCHIVED }
                }

                var loadedExisting by remember { mutableStateOf(false) }
                var config by remember { mutableStateOf(WidgetStateMapper.defaultConfig(appWidgetId)) }
                var previewSize by remember { mutableStateOf(WidgetPreviewSize.MEDIUM) }
                var previewDone by remember { mutableStateOf(false) }
                var showQuickCreate by remember { mutableStateOf(false) }
                var showMoreCustom by remember { mutableStateOf(false) }
                var quickName by remember { mutableStateOf("") }
                val scope = rememberCoroutineScope()

                LaunchedEffect(appWidgetId, activeHabits.size) {
                    if (!loadedExisting) {
                        val existing = repo.getWidgetConfig(appWidgetId)
                        if (existing != null) {
                            config = existing
                        } else {
                            val pendingRaw = settingsRepo.consumePendingPinWidgetPreset()
                            val draft = pendingRaw?.let {
                                runCatching { Json.decodeFromString<PendingPinWidgetDraft>(it) }.getOrNull()
                            }
                            config = if (draft != null) {
                                WidgetConfig(
                                    id = "wcfg_$appWidgetId",
                                    androidWidgetId = appWidgetId,
                                    habitId = draft.habitId,
                                    preset = runCatching { WidgetThemePreset.valueOf(draft.preset) }.getOrDefault(WidgetThemePreset.LIME),
                                    backgroundColor = draft.backgroundColor,
                                    accentColor = draft.accentColor,
                                    textColor = draft.textColor,
                                    shape = runCatching { WidgetShape.valueOf(draft.shape) }.getOrDefault(WidgetShape.ROUNDED_CARD),
                                    cornerRadiusDp = draft.cornerRadiusDp,
                                    showIcon = draft.showIcon,
                                    showStreak = draft.showStreak,
                                    showStatusLabel = draft.showStatusLabel,
                                    compactMode = draft.compactMode,
                                    completedAppearance = runCatching {
                                        CompletedAppearance.valueOf(draft.completedAppearance)
                                    }.getOrDefault(CompletedAppearance.FILLED_ACCENT),
                                    widgetMode = runCatching {
                                        WidgetMode.valueOf(draft.widgetMode)
                                    }.getOrDefault(WidgetMode.SINGLE_HABIT)
                                )
                            } else {
                                config.copy(habitId = activeHabits.firstOrNull()?.habit?.id)
                            }
                        }
                        loadedExisting = true
                    } else if (config.widgetMode == WidgetMode.SINGLE_HABIT && config.habitId == null && activeHabits.isNotEmpty()) {
                        config = config.copy(habitId = activeHabits.first().habit.id)
                    }
                }

                val selectedHabitState = if (config.widgetMode == WidgetMode.SMART_FOCUS) {
                    WidgetStateMapper.selectSmartFocusHabit(activeHabits) ?: activeHabits.firstOrNull()
                } else {
                    activeHabits.firstOrNull { it.habit.id == config.habitId } ?: activeHabits.firstOrNull()
                }

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(KairoTheme.colors.background)
                        .statusBarsPadding()
                        .imePadding()
                        .navigationBarsPadding()
                ) {
                    Text(
                        text = "Widget",
                        style = KairoTheme.typography.pageTitle,
                        color = KairoTheme.colors.textPrimary,
                        modifier = Modifier.padding(horizontal = KairoSpacing.screenHorizontal, vertical = KairoSpacing.md)
                    )
                    HorizontalDivider(color = KairoTheme.colors.borderMuted.copy(alpha = 0.6f))

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = KairoSpacing.screenHorizontal, vertical = KairoSpacing.md),
                        verticalArrangement = Arrangement.spacedBy(KairoSpacing.lg)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(KairoCornerRadius.md))
                                .background(KairoTheme.colors.surfaceSecondary)
                                .padding(KairoSpacing.md),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(KairoSpacing.sm)
                        ) {
                            WidgetPreviewCard(
                                config = config,
                                habitName = if (config.widgetMode == WidgetMode.SMART_FOCUS && selectedHabitState == null) {
                                    "Auto Focus"
                                } else {
                                    selectedHabitState?.habit?.name ?: "Habit"
                                },
                                habitIconName = selectedHabitState?.habit?.iconName ?: "dumbbell",
                                currentStreak = selectedHabitState?.metrics?.currentStreak ?: 0,
                                status = if (previewDone) OccurrenceStatus.COMPLETED else OccurrenceStatus.AVAILABLE,
                                previewSize = previewSize,
                                isWeeklyTarget = selectedHabitState?.metrics?.isWeeklyTargetHabit ?: false,
                                habitCue = selectedHabitState?.habit?.cue.orEmpty(),
                                onPreviewToggleTap = { previewDone = !previewDone }
                            )
                            @OptIn(ExperimentalLayoutApi::class)
                            FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(KairoSpacing.xs, Alignment.CenterHorizontally),
                                verticalArrangement = Arrangement.spacedBy(KairoSpacing.xs)
                            ) {
                                WidgetPreviewSize.entries.forEach { sz ->
                                    SelectableTag(
                                        label = sz.label,
                                        selected = previewSize == sz,
                                        onClick = { previewSize = sz }
                                    )
                                }
                            }
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(KairoSpacing.xs)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Habit", style = KairoTheme.typography.sectionTitle, color = KairoTheme.colors.textPrimary)
                                OutlinedButton(
                                    onClick = { showQuickCreate = !showQuickCreate },
                                    border = KairoButtonStyles.subtleBorder()
                                ) {
                                    Text(if (showQuickCreate) "Close" else "New")
                                }
                            }

                            if (showQuickCreate || activeHabits.isEmpty()) {
                                Column(verticalArrangement = Arrangement.spacedBy(KairoSpacing.xs)) {
                                    OutlinedTextField(
                                        value = quickName,
                                        onValueChange = { quickName = it },
                                        label = { Text("Name") },
                                        singleLine = true,
                                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                                        keyboardActions = KeyboardActions(onDone = {
                                            if (quickName.isNotBlank()) {
                                                scope.launch {
                                                    val newId = repo.saveHabit(
                                                        HabitDraft(
                                                            name = quickName.trim(),
                                                            startDate = app.container.timeProvider.localDate(),
                                                            timezoneId = ZoneId.systemDefault().id
                                                        )
                                                    )
                                                    config = config.copy(widgetMode = WidgetMode.SINGLE_HABIT, habitId = newId)
                                                    quickName = ""
                                                    showQuickCreate = false
                                                }
                                            }
                                        }),
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    Button(
                                        onClick = {
                                            if (quickName.isNotBlank()) {
                                                scope.launch {
                                                    val newId = repo.saveHabit(
                                                        HabitDraft(
                                                            name = quickName.trim(),
                                                            startDate = app.container.timeProvider.localDate(),
                                                            timezoneId = ZoneId.systemDefault().id
                                                        )
                                                    )
                                                    config = config.copy(widgetMode = WidgetMode.SINGLE_HABIT, habitId = newId)
                                                    quickName = ""
                                                    showQuickCreate = false
                                                }
                                            }
                                        },
                                        colors = KairoButtonStyles.primary(),
                                        enabled = quickName.isNotBlank()
                                    ) {
                                        Text("Create")
                                    }
                                }
                            }

                            if (activeHabits.isNotEmpty()) {
                                Row(
                                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(KairoSpacing.xs)
                                ) {
                                    SelectableTag(
                                        label = "Auto Focus",
                                        selected = config.widgetMode == WidgetMode.SMART_FOCUS,
                                        onClick = { config = config.copy(widgetMode = WidgetMode.SMART_FOCUS, habitId = null) }
                                    )
                                    activeHabits.forEach { state ->
                                        SelectableTag(
                                            label = state.habit.name,
                                            selected = config.widgetMode == WidgetMode.SINGLE_HABIT && selectedHabitState?.habit?.id == state.habit.id,
                                            onClick = { config = config.copy(widgetMode = WidgetMode.SINGLE_HABIT, habitId = state.habit.id) }
                                        )
                                    }
                                }
                            }
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(KairoSpacing.xs)) {
                            Text("Preset", style = KairoTheme.typography.sectionTitle, color = KairoTheme.colors.textPrimary)
                            @OptIn(ExperimentalLayoutApi::class)
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(KairoSpacing.xs),
                                verticalArrangement = Arrangement.spacedBy(KairoSpacing.xs)
                            ) {
                                WidgetThemePreset.entries.forEach { preset ->
                                    SelectableTag(
                                        label = preset.displayName,
                                        selected = config.preset == preset,
                                        onClick = {
                                            config = if (preset == WidgetThemePreset.CUSTOM) {
                                                config.copy(preset = preset)
                                            } else {
                                                config.copy(
                                                    preset = preset,
                                                    backgroundColor = preset.backgroundColor,
                                                    accentColor = preset.accentColor,
                                                    textColor = preset.textColor
                                                )
                                            }
                                        }
                                    )
                                }
                            }
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(KairoSpacing.minTouchTarget)
                                .clickable { showMoreCustom = !showMoreCustom },
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Customize appearance", style = KairoTheme.typography.bodyStrong, color = KairoTheme.colors.textPrimary)
                            Text(if (showMoreCustom) "Hide" else "Show", style = KairoTheme.typography.metadata, color = KairoTheme.colors.accentPrimary)
                        }
                        if (showMoreCustom) {
                            WidgetCustomizationControls(
                                config = config,
                                onChange = { config = it }
                            )
                        }
                    }

                    HorizontalDivider(color = KairoTheme.colors.borderMuted.copy(alpha = 0.6f))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(KairoTheme.colors.surfacePrimary)
                            .padding(horizontal = KairoSpacing.screenHorizontal, vertical = KairoSpacing.sm),
                        horizontalArrangement = Arrangement.spacedBy(KairoSpacing.sm)
                    ) {
                        OutlinedButton(
                            onClick = { finish() },
                            border = KairoButtonStyles.subtleBorder(),
                            modifier = Modifier.weight(1f).height(KairoSpacing.minTouchTarget)
                        ) {
                            Text("Cancel", color = KairoTheme.colors.textPrimary)
                        }
                        Button(
                            onClick = {
                                scope.launch {
                                    val resolvedHabitId = if (config.widgetMode == WidgetMode.SMART_FOCUS) {
                                        null
                                    } else {
                                        selectedHabitState?.habit?.id ?: quickName.trim().takeIf { it.isNotBlank() }?.let { trimmed ->
                                            repo.saveHabit(
                                                HabitDraft(
                                                    name = trimmed,
                                                    startDate = app.container.timeProvider.localDate(),
                                                    timezoneId = ZoneId.systemDefault().id
                                                )
                                            )
                                        }
                                    }
                                    if (config.widgetMode == WidgetMode.SINGLE_HABIT && resolvedHabitId == null) {
                                        return@launch
                                    }
                                    val finalConfig = config.copy(
                                        id = "wcfg_$appWidgetId",
                                        androidWidgetId = appWidgetId,
                                        habitId = resolvedHabitId
                                    )
                                    repo.saveWidgetConfig(finalConfig)
                                    KairoWidgetUpdater.updateSingleWidget(this@WidgetConfigActivity, appWidgetId)
                                    val resultValue = Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
                                    setResult(RESULT_OK, resultValue)
                                    finish()
                                }
                            },
                            enabled = config.widgetMode == WidgetMode.SMART_FOCUS || selectedHabitState != null || quickName.isNotBlank(),
                            colors = KairoButtonStyles.primary(),
                            modifier = Modifier.weight(1.5f).height(KairoSpacing.minTouchTarget)
                        ) {
                            Text("Save")
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun WidgetCustomizationControls(
    config: WidgetConfig,
    onChange: (WidgetConfig) -> Unit
) {
    val bgPalette = listOf(0xFF181D19, 0xFF101311, 0xFF12231A, 0xFF1E1916, 0xFF211618, 0xFF1A1B26, 0xFFF6F3EB, 0xFFFFFFFF)
    val textPalette = listOf(0xFFF3F1E8, 0xFFFFFFFF, 0xFFC7E86A, 0xFF252A23, 0xFF101311)

    Column(verticalArrangement = Arrangement.spacedBy(KairoSpacing.md)) {
        Text("Background", style = KairoTheme.typography.bodyStrong, color = KairoTheme.colors.textPrimary)
        ColorSwatchRow(
            colors = bgPalette,
            selected = config.backgroundColor,
            onSelect = { onChange(config.copy(preset = WidgetThemePreset.CUSTOM, backgroundColor = it)) }
        )

        Text("Accent", style = KairoTheme.typography.bodyStrong, color = KairoTheme.colors.textPrimary)
        ColorSwatchRow(
            colors = HabitSwatchPalette,
            selected = config.accentColor,
            onSelect = { onChange(config.copy(preset = WidgetThemePreset.CUSTOM, accentColor = it)) }
        )

        Text("Text", style = KairoTheme.typography.bodyStrong, color = KairoTheme.colors.textPrimary)
        ColorSwatchRow(
            colors = textPalette,
            selected = config.textColor,
            onSelect = { onChange(config.copy(preset = WidgetThemePreset.CUSTOM, textColor = it)) }
        )

        Text("Shape (${config.cornerRadiusDp}dp)", style = KairoTheme.typography.bodyStrong, color = KairoTheme.colors.textPrimary)
        @OptIn(ExperimentalLayoutApi::class)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(KairoSpacing.xs),
            verticalArrangement = Arrangement.spacedBy(KairoSpacing.xs)
        ) {
            WidgetShape.entries.forEach { shape ->
                SelectableTag(
                    label = shape.displayName,
                    selected = config.shape == shape,
                    onClick = { onChange(config.copy(shape = shape, cornerRadiusDp = shape.defaultRadiusDp)) }
                )
            }
        }
        Slider(
            value = config.cornerRadiusDp.toFloat(),
            onValueChange = { onChange(config.copy(cornerRadiusDp = it.toInt())) },
            valueRange = 4f..32f,
            colors = SliderDefaults.colors(
                thumbColor = KairoTheme.colors.accentPrimary,
                activeTrackColor = KairoTheme.colors.accentPrimary
            )
        )

        Text("Completed style", style = KairoTheme.typography.bodyStrong, color = KairoTheme.colors.textPrimary)
        @OptIn(ExperimentalLayoutApi::class)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(KairoSpacing.xs),
            verticalArrangement = Arrangement.spacedBy(KairoSpacing.xs)
        ) {
            CompletedAppearance.entries.forEach { app ->
                SelectableTag(
                    label = app.displayName,
                    selected = config.completedAppearance == app,
                    onClick = { onChange(config.copy(completedAppearance = app)) }
                )
            }
        }

        ToggleRow("Icon", config.showIcon) { onChange(config.copy(showIcon = it)) }
        ToggleRow("Streak", config.showStreak) { onChange(config.copy(showStreak = it)) }
        ToggleRow("Status", config.showStatusLabel) { onChange(config.copy(showStatusLabel = it)) }
        ToggleRow("Compact", config.compactMode) { onChange(config.copy(compactMode = it)) }
    }
}

@Composable
private fun SelectableTag(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val colors = KairoTheme.colors
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(KairoCornerRadius.pill),
        color = if (selected) colors.accentPrimary else colors.surfacePrimary,
        border = BorderStroke(1.dp, if (selected) colors.accentPrimary else colors.borderMuted)
    ) {
        Text(
            text = label,
            style = KairoTheme.typography.metadata,
            color = if (selected) colors.onAccentPrimary else colors.textPrimary,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp)
        )
    }
}

@Composable
private fun ColorSwatchRow(
    colors: List<Long>,
    selected: Long,
    onSelect: (Long) -> Unit
) {
    @OptIn(ExperimentalLayoutApi::class)
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        colors.forEach { hex ->
            val isSelected = hex == selected
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(Color(hex))
                    .border(
                        width = if (isSelected) 3.dp else 1.dp,
                        color = if (isSelected) KairoTheme.colors.accentPrimary else KairoTheme.colors.borderStrong,
                        shape = CircleShape
                    )
                    .clickable { onSelect(hex) }
            )
        }
    }
}

@Composable
private fun ToggleRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(KairoSpacing.minTouchTarget)
            .toggleable(value = checked, role = Role.Switch, onValueChange = onCheckedChange),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text = label, style = KairoTheme.typography.body, color = KairoTheme.colors.textPrimary)
        Switch(checked = checked, onCheckedChange = null)
    }
}
