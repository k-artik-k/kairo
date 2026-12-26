package app.kairo.feature.widgetstudio

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Intent
import android.os.Build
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
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import app.kairo.core.designsystem.KairoButtonStyles
import app.kairo.core.designsystem.KairoCornerRadius
import app.kairo.core.designsystem.KairoIcons
import app.kairo.core.designsystem.KairoSpacing
import app.kairo.core.designsystem.KairoTheme
import app.kairo.core.model.HabitStatus
import app.kairo.core.model.OccurrenceStatus
import app.kairo.core.model.WidgetConfig
import app.kairo.core.model.WidgetMode
import app.kairo.core.model.WidgetThemePreset
import app.kairo.core.scheduling.EvaluatedHabitState
import app.kairo.core.widgets.KairoWidgetReceiver
import app.kairo.core.widgets.PendingPinWidgetDraft
import app.kairo.core.widgets.PinWidgetSuccessReceiver
import app.kairo.core.widgets.WidgetCustomizationControls
import app.kairo.core.widgets.WidgetPreviewCard
import app.kairo.core.widgets.WidgetPreviewSize
import app.kairo.core.widgets.WidgetStateMapper
import app.kairo.feature.common.EmptyStateView
import app.kairo.feature.common.KairoFilterPill
import app.kairo.feature.common.KairoTopBar
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json

private enum class PreviewBackdrop(val label: String, val bgColor: Long) {
    OBSIDIAN("Dark", 0xFF151A16),
    CREAM("Light", 0xFFECE8DC),
    SLATE("Slate", 0xFF202630),
    MOSS("Moss", 0xFF17261C)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WidgetStudioScreen(
    initialHabitId: String?,
    evaluatedHabits: List<EvaluatedHabitState>,
    installedWidgets: List<WidgetConfig>,
    onBack: () -> Unit,
    onCreateHabit: () -> Unit,
    onSavePendingPinDraft: suspend (String) -> Unit,
    onUpdateExistingWidget: (WidgetConfig) -> Unit,
    onFeedbackMessage: (String) -> Unit
) {
    val colors = KairoTheme.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val availableHabits = remember(evaluatedHabits) {
        evaluatedHabits.filter { it.habit.status != HabitStatus.ARCHIVED }
    }
    var selectedHabitId by remember(initialHabitId, availableHabits) {
        mutableStateOf(
            initialHabitId?.takeIf { id -> availableHabits.any { it.habit.id == id } }
                ?: availableHabits.firstOrNull()?.habit?.id
        )
    }
    var draftConfig by remember {
        mutableStateOf(WidgetStateMapper.defaultConfig(0, selectedHabitId))
    }
    var previewSize by remember { mutableStateOf(WidgetPreviewSize.MEDIUM) }
    var previewStatus by remember { mutableStateOf(OccurrenceStatus.AVAILABLE) }
    var backdrop by remember {
        mutableStateOf(if (colors.isDark) PreviewBackdrop.OBSIDIAN else PreviewBackdrop.CREAM)
    }
    var showAdvancedStyle by remember { mutableStateOf(false) }

    val isSmartFocus = draftConfig.widgetMode == WidgetMode.SMART_FOCUS
    val selectedHabit = if (isSmartFocus) {
        WidgetStateMapper.selectSmartFocusHabit(availableHabits) ?: availableHabits.firstOrNull()
    } else {
        availableHabits.firstOrNull { it.habit.id == selectedHabitId }
    }
    val appWidgetManager = remember { AppWidgetManager.getInstance(context) }
    val pinSupported = remember { appWidgetManager.isRequestPinAppWidgetSupported }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
    ) {
        KairoTopBar(
            title = "Widgets",
            onBack = onBack
        )

        if (availableHabits.isEmpty()) {
            EmptyStateView(
                title = "No habits yet",
                body = "Create a habit first, then customize and pin its widget to your home screen.",
                icon = KairoIcons.Widget,
                actionLabel = "Create Habit",
                onAction = onCreateHabit
            )
        } else {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = KairoSpacing.screenHorizontal, vertical = KairoSpacing.md),
                verticalArrangement = Arrangement.spacedBy(KairoSpacing.md)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(KairoCornerRadius.md))
                        .background(Color(backdrop.bgColor))
                        .padding(KairoSpacing.md),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(KairoSpacing.sm)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            PreviewBackdrop.entries.forEach { b ->
                                Box(
                                    modifier = Modifier
                                        .size(18.dp)
                                        .clip(CircleShape)
                                        .background(Color(b.bgColor))
                                        .border(
                                            width = if (backdrop == b) 2.dp else 1.dp,
                                            color = if (backdrop == b) colors.accentPrimary else Color.Gray.copy(alpha = 0.5f),
                                            shape = CircleShape
                                        )
                                        .clickable { backdrop = b }
                                )
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            listOf(
                                OccurrenceStatus.AVAILABLE to "Ready",
                                OccurrenceStatus.COMPLETED to "Done",
                                OccurrenceStatus.MISSED to "Missed"
                            ).forEach { (st, lbl) ->
                                KairoFilterPill(
                                    label = lbl,
                                    selected = previewStatus == st,
                                    onClick = { previewStatus = st }
                                )
                            }
                        }
                    }

                    Box(
                        modifier = Modifier.fillMaxWidth().padding(vertical = KairoSpacing.xs),
                        contentAlignment = Alignment.Center
                    ) {
                        WidgetPreviewCard(
                            config = draftConfig,
                            habitName = selectedHabit?.habit?.name ?: "Habit",
                            habitIconName = selectedHabit?.habit?.iconName ?: "dumbbell",
                            currentStreak = selectedHabit?.metrics?.currentStreak ?: 0,
                            status = previewStatus,
                            previewSize = previewSize,
                            isWeeklyTarget = selectedHabit?.metrics?.isWeeklyTargetHabit ?: false,
                            habitCue = selectedHabit?.habit?.cue.orEmpty(),
                            onPreviewToggleTap = {
                                previewStatus = if (previewStatus == OccurrenceStatus.COMPLETED) {
                                    OccurrenceStatus.AVAILABLE
                                } else {
                                    OccurrenceStatus.COMPLETED
                                }
                            }
                        )
                    }

                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        WidgetPreviewSize.entries.forEach { sz ->
                            KairoFilterPill(
                                label = sz.label,
                                selected = previewSize == sz,
                                onClick = { previewSize = sz }
                            )
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(KairoSpacing.xs)) {
                    Text("Source", style = KairoTheme.typography.sectionTitle, color = colors.textPrimary)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(KairoSpacing.xs)
                    ) {
                        KairoFilterPill(
                            label = "Auto Focus",
                            selected = isSmartFocus,
                            onClick = {
                                draftConfig = draftConfig.copy(widgetMode = WidgetMode.SMART_FOCUS, habitId = null)
                            }
                        )
                        availableHabits.forEach { state ->
                            KairoFilterPill(
                                label = state.habit.name,
                                selected = !isSmartFocus && selectedHabitId == state.habit.id,
                                onClick = {
                                    selectedHabitId = state.habit.id
                                    draftConfig = draftConfig.copy(widgetMode = WidgetMode.SINGLE_HABIT, habitId = state.habit.id)
                                }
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
                        Text("Preset", style = KairoTheme.typography.sectionTitle, color = colors.textPrimary)
                        TextButton(
                            onClick = {
                                draftConfig = WidgetStateMapper.defaultConfig(
                                    0,
                                    if (isSmartFocus) null else selectedHabitId
                                ).copy(widgetMode = draftConfig.widgetMode)
                            }
                        ) {
                            Text("Reset", style = KairoTheme.typography.metadata, color = colors.textSecondary)
                        }
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        WidgetThemePreset.entries.forEach { preset ->
                            val selected = draftConfig.preset == preset
                            Surface(
                                onClick = {
                                    draftConfig = if (preset == WidgetThemePreset.CUSTOM) {
                                        draftConfig.copy(preset = preset)
                                    } else {
                                        draftConfig.copy(
                                            preset = preset,
                                            backgroundColor = preset.backgroundColor,
                                            accentColor = preset.accentColor,
                                            textColor = preset.textColor
                                        )
                                    }
                                },
                                shape = RoundedCornerShape(KairoCornerRadius.pill),
                                color = if (selected) colors.textPrimary else Color.Transparent,
                                border = BorderStroke(1.dp, if (selected) colors.textPrimary else colors.borderMuted)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(10.dp)
                                            .clip(CircleShape)
                                            .background(Color(preset.accentColor))
                                    )
                                    Text(
                                        text = preset.displayName,
                                        style = KairoTheme.typography.metadata,
                                        color = if (selected) colors.background else colors.textSecondary
                                    )
                                }
                            }
                        }
                    }
                }

                // Primary CTA right above the fold
                if (pinSupported) {
                    Button(
                        onClick = {
                            val targetId = if (isSmartFocus) {
                                null
                            } else {
                                selectedHabit?.habit?.id ?: return@Button
                            }
                            scope.launch {
                                val draftJson = Json.encodeToString(
                                    PendingPinWidgetDraft(
                                        habitId = targetId,
                                        preset = draftConfig.preset.name,
                                        backgroundColor = draftConfig.backgroundColor,
                                        accentColor = draftConfig.accentColor,
                                        textColor = draftConfig.textColor,
                                        shape = draftConfig.shape.name,
                                        cornerRadiusDp = draftConfig.cornerRadiusDp,
                                        showIcon = draftConfig.showIcon,
                                        showStreak = draftConfig.showStreak,
                                        showStatusLabel = draftConfig.showStatusLabel,
                                        compactMode = draftConfig.compactMode,
                                        completedAppearance = draftConfig.completedAppearance.name,
                                        widgetMode = draftConfig.widgetMode.name
                                    )
                                )
                                onSavePendingPinDraft(draftJson)
                                val provider = ComponentName(context, KairoWidgetReceiver::class.java)
                                val successIntent = Intent(context, PinWidgetSuccessReceiver::class.java).apply {
                                    setPackage(context.packageName)
                                }
                                val piFlags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
                                } else {
                                    PendingIntent.FLAG_UPDATE_CURRENT
                                }
                                val pendingIntent = PendingIntent.getBroadcast(
                                    context,
                                    System.currentTimeMillis().toInt(),
                                    successIntent,
                                    piFlags
                                )
                                val requested = appWidgetManager.requestPinAppWidget(provider, null, pendingIntent)
                                if (!requested) {
                                    onFeedbackMessage("Add Kairo from your launcher widget picker")
                                }
                            }
                        },
                        colors = KairoButtonStyles.primary(),
                        modifier = Modifier.fillMaxWidth().height(KairoSpacing.minTouchTarget)
                    ) {
                        Text(if (isSmartFocus) "Pin Auto Focus Widget" else "Pin to Home Screen")
                    }
                } else {
                    Text(
                        text = "Add Kairo from your launcher's Widgets menu.",
                        style = KairoTheme.typography.secondary,
                        color = colors.textSecondary
                    )
                }

                HorizontalDivider(thickness = 0.5.dp, color = colors.borderMuted.copy(alpha = 0.6f))

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(KairoSpacing.minTouchTarget)
                        .clickable { showAdvancedStyle = !showAdvancedStyle },
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Customize colors, shape & labels", style = KairoTheme.typography.bodyStrong, color = colors.textPrimary)
                    Text(
                        text = if (showAdvancedStyle) "Hide" else "Show",
                        style = KairoTheme.typography.metadata,
                        color = colors.accentPrimary
                    )
                }

                if (showAdvancedStyle) {
                    WidgetCustomizationControls(
                        config = draftConfig,
                        onChange = { draftConfig = it }
                    )
                }

                if (installedWidgets.isNotEmpty()) {
                    HorizontalDivider(thickness = 0.5.dp, color = colors.borderMuted.copy(alpha = 0.6f))
                    Text("PINNED (${installedWidgets.size})", style = KairoTheme.typography.metadata, color = colors.textMuted)
                    installedWidgets.forEach { w ->
                        val boundHabit = availableHabits.firstOrNull { it.habit.id == w.habitId }
                        val title = if (w.widgetMode == WidgetMode.SMART_FOCUS) "Auto Focus" else boundHabit?.habit?.name ?: "Unbound"
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = title,
                                    style = KairoTheme.typography.bodyStrong,
                                    color = colors.textPrimary
                                )
                                Text(
                                    text = "#${w.androidWidgetId} \u00B7 ${w.preset.displayName}",
                                    style = KairoTheme.typography.secondary,
                                    color = colors.textSecondary
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            OutlinedButton(
                                onClick = {
                                    val targetId = if (isSmartFocus) null else (selectedHabit?.habit?.id ?: w.habitId)
                                    onUpdateExistingWidget(
                                        draftConfig.copy(
                                            id = w.id,
                                            androidWidgetId = w.androidWidgetId,
                                            habitId = targetId
                                        )
                                    )
                                    onFeedbackMessage("Updated #${w.androidWidgetId}")
                                },
                                border = KairoButtonStyles.subtleBorder(),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                            ) {
                                Text("Apply", style = KairoTheme.typography.metadata, color = colors.accentPrimary)
                            }
                        }
                    }
                }

                Spacer(Modifier.height(KairoSpacing.xxl))
            }
        }
    }
}
