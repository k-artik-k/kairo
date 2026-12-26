package app.kairo.core.widgets

import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.glance.ColorFilter
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.Action
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.appWidgetBackground
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.glance.background
import androidx.glance.currentState
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxHeight
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.semantics.contentDescription
import androidx.glance.semantics.semantics
import androidx.glance.state.GlanceStateDefinition
import androidx.glance.state.PreferencesGlanceStateDefinition
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import app.kairo.KairoApplication
import app.kairo.MainActivity
import app.kairo.R
import app.kairo.core.designsystem.HabitIcons
import app.kairo.core.model.CompletedAppearance
import app.kairo.core.model.OccurrenceStatus
import app.kairo.core.model.WidgetMode
import app.kairo.core.notifications.KairoNotificationHelper
import app.kairo.data.ToggleResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json

object KairoWidgetKeys {
    val STATE_VERSION = longPreferencesKey("state_version")
    val FEEDBACK_MSG = stringPreferencesKey("feedback_msg")
    val FEEDBACK_AT = longPreferencesKey("feedback_at")
    val PARAM_HABIT_ID = ActionParameters.Key<String>("param_habit_id")
    val PARAM_WIDGET_ID = ActionParameters.Key<Int>("param_widget_id")

    val COMPACT_SIZE = DpSize(110.dp, 56.dp)
    val SMALL_SIZE = DpSize(110.dp, 110.dp)
    val MEDIUM_SIZE = DpSize(220.dp, 110.dp)
    val LARGE_SIZE = DpSize(250.dp, 185.dp)
}

class KairoGlanceWidget : GlanceAppWidget() {

    override val stateDefinition: GlanceStateDefinition<*> = PreferencesGlanceStateDefinition

    override val sizeMode: SizeMode = SizeMode.Responsive(
        setOf(
            KairoWidgetKeys.COMPACT_SIZE,
            KairoWidgetKeys.SMALL_SIZE,
            KairoWidgetKeys.MEDIUM_SIZE,
            KairoWidgetKeys.LARGE_SIZE
        )
    )

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val app = context.applicationContext as? KairoApplication
        val appWidgetId = runCatching {
            GlanceAppWidgetManager(context).getAppWidgetId(id)
        }.getOrDefault(AppWidgetManager.INVALID_APPWIDGET_ID)

        val initialState = withContext(Dispatchers.IO) {
            if (app == null || appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) {
                WidgetStateMapper.map(appWidgetId, null, null)
            } else {
                val repo = app.container.habitRepository
                var config = repo.getWidgetConfig(appWidgetId)
                if (config == null) {
                    val raw = app.container.settingsRepository.consumePendingPinWidgetPreset()
                    val draft = raw?.let {
                        runCatching { Json.decodeFromString<PendingPinWidgetDraft>(it) }.getOrNull()
                    }
                    if (draft != null && System.currentTimeMillis() - draft.createdAtMillis <= 120_000L) {
                        config = draft.toWidgetConfig(appWidgetId)
                        repo.saveWidgetConfig(config)
                    }
                }
                if (config?.widgetMode == WidgetMode.SMART_FOCUS) {
                    val spotlight = WidgetStateMapper.selectSmartFocusHabit(repo.getAllEvaluatedHabits())
                    WidgetStateMapper.map(appWidgetId, config, spotlight)
                } else {
                    val evaluated = config?.habitId?.let { repo.getEvaluatedHabit(it) }
                    WidgetStateMapper.map(appWidgetId, config, evaluated)
                }
            }
        }
        val stateFlow = if (app != null && appWidgetId != AppWidgetManager.INVALID_APPWIDGET_ID) {
            app.container.habitRepository.observeWidgetRenderState(appWidgetId)
        } else {
            null
        }

        provideContent {
            // Observe live Room Flow inside provideContent so completions, undos, restores,
            // and edits recompose immediately even within an active Glance session.
            val liveState by if (stateFlow != null) {
                stateFlow.collectAsState(initial = initialState)
            } else {
                remember { mutableStateOf(initialState) }
            }

            val prefs = currentState<Preferences>()
            val feedbackAt = prefs[KairoWidgetKeys.FEEDBACK_AT] ?: 0L
            val feedback = prefs[KairoWidgetKeys.FEEDBACK_MSG]?.takeIf {
                System.currentTimeMillis() - feedbackAt <= 4000L
            }
            val effectiveState = liveState.copy(transientFeedback = feedback)
            val size = LocalSize.current
            val ctx = LocalContext.current

            val primaryAction = if (effectiveState.isHabitMissing || effectiveState.habitId == null) {
                actionStartActivity(
                    Intent(ctx, WidgetConfigActivity::class.java).apply {
                        putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK
                    }
                )
            } else {
                actionRunCallback<ToggleHabitCompletionAction>(
                    actionParametersOf(
                        KairoWidgetKeys.PARAM_HABIT_ID to effectiveState.habitId,
                        KairoWidgetKeys.PARAM_WIDGET_ID to appWidgetId
                    )
                )
            }

            val openAppAction = if (effectiveState.habitId != null && !effectiveState.isHabitMissing) {
                actionStartActivity(
                    Intent(ctx, MainActivity::class.java).apply {
                        putExtra(KairoNotificationHelper.EXTRA_HABIT_ID, effectiveState.habitId)
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
                    }
                )
            } else {
                primaryAction
            }

            KairoGlanceWidgetContent(
                state = effectiveState,
                size = size,
                onPrimaryAction = primaryAction,
                onOpenHabitAction = openAppAction
            )
        }
    }
}

class ToggleHabitCompletionAction : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters
    ) {
        val app = context.applicationContext as? KairoApplication ?: return
        val repo = app.container.habitRepository
        val appWidgetId = parameters[KairoWidgetKeys.PARAM_WIDGET_ID]
            ?: runCatching { GlanceAppWidgetManager(context).getAppWidgetId(glanceId) }
                .getOrDefault(AppWidgetManager.INVALID_APPWIDGET_ID)

        val cfg = repo.getWidgetConfig(appWidgetId)
        val habitId = if (cfg?.widgetMode == WidgetMode.SMART_FOCUS) {
            WidgetStateMapper.selectSmartFocusHabit(repo.getAllEvaluatedHabits())?.habit?.id
        } else {
            parameters[KairoWidgetKeys.PARAM_HABIT_ID] ?: cfg?.habitId
        } ?: return

        when (val result = repo.toggleCompletionFromWidget(habitId)) {
            is ToggleResult.Completed,
            is ToggleResult.Undone -> {
                runCatching {
                    updateAppWidgetState(context, PreferencesGlanceStateDefinition, glanceId) { prefs ->
                        prefs.toMutablePreferences().apply {
                            this[KairoWidgetKeys.STATE_VERSION] = System.nanoTime()
                            remove(KairoWidgetKeys.FEEDBACK_MSG)
                            remove(KairoWidgetKeys.FEEDBACK_AT)
                        }
                    }
                    KairoGlanceWidget().update(context, glanceId)
                }
            }
            is ToggleResult.Blocked -> {
                runCatching {
                    updateAppWidgetState(context, PreferencesGlanceStateDefinition, glanceId) { prefs ->
                        prefs.toMutablePreferences().apply {
                            this[KairoWidgetKeys.STATE_VERSION] = System.nanoTime()
                            this[KairoWidgetKeys.FEEDBACK_MSG] = result.reason
                            this[KairoWidgetKeys.FEEDBACK_AT] = System.currentTimeMillis()
                        }
                    }
                    KairoGlanceWidget().update(context, glanceId)
                }
            }
            ToggleResult.NotFound -> {
                runCatching { KairoGlanceWidget().update(context, glanceId) }
            }
        }
    }
}

@Composable
fun KairoGlanceWidgetContent(
    state: WidgetRenderState,
    size: DpSize,
    onPrimaryAction: Action,
    onOpenHabitAction: Action
) {
    val config = state.config
    val baseBg = Color(config.backgroundColor)
    val accent = Color(config.accentColor)
    val baseText = Color(config.textColor)

    val isDone = state.isDone
    val isMissed = state.status == OccurrenceStatus.MISSED && !state.isHabitMissing
    val isPaused = (state.status == OccurrenceStatus.PAUSED || state.status == OccurrenceStatus.EXCUSED) && !state.isHabitMissing

    val containerBg = when {
        isDone && config.completedAppearance == CompletedAppearance.FILLED_ACCENT -> accent
        else -> baseBg
    }
    val primaryText = when {
        isDone && config.completedAppearance == CompletedAppearance.FILLED_ACCENT ->
            WidgetStateMapper.contrastContentOn(accent)
        else -> baseText
    }
    val secondaryText = primaryText.copy(alpha = 0.72f)
    val chipBg = WidgetStateMapper.surfaceChipColor(containerBg)
    val statusTone = when {
        state.isHabitMissing -> accent
        isDone && config.completedAppearance == CompletedAppearance.FILLED_ACCENT -> primaryText
        isDone -> accent
        isMissed -> Color(0xFFEB7B6F)
        isPaused -> secondaryText
        state.status == OccurrenceStatus.AVAILABLE -> accent
        else -> secondaryText
    }

    val radiusModifier = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        GlanceModifier.cornerRadius(config.cornerRadiusDp.dp)
    } else {
        GlanceModifier
    }

    val outerPadding: Dp = if (config.compactMode || size.height < 95.dp) 10.dp else 14.dp
    val rootModifier = GlanceModifier
        .fillMaxSize()
        .then(radiusModifier)
        .background(ColorProvider(containerBg))
        .appWidgetBackground()
        .padding(outerPadding)

    Box(modifier = rootModifier) {
        when {
            size.height < 95.dp -> {
                CompactHorizontalWidgetLayout(
                    state = state,
                    accent = accent,
                    primaryText = primaryText,
                    secondaryText = secondaryText,
                    chipBg = chipBg,
                    statusTone = statusTone,
                    onPrimaryAction = onPrimaryAction
                )
            }
            size.width < 190.dp -> {
                SmallSquareWidgetLayout(
                    state = state,
                    accent = accent,
                    primaryText = primaryText,
                    chipBg = chipBg,
                    statusTone = statusTone,
                    onPrimaryAction = onPrimaryAction,
                    onOpenHabitAction = onOpenHabitAction
                )
            }
            size.height < 165.dp -> {
                MediumHorizontalWidgetLayout(
                    state = state,
                    accent = accent,
                    primaryText = primaryText,
                    chipBg = chipBg,
                    statusTone = statusTone,
                    onPrimaryAction = onPrimaryAction,
                    onOpenHabitAction = onOpenHabitAction
                )
            }
            else -> {
                LargeEditorialWidgetLayout(
                    state = state,
                    accent = accent,
                    primaryText = primaryText,
                    secondaryText = secondaryText,
                    chipBg = chipBg,
                    statusTone = statusTone,
                    onPrimaryAction = onPrimaryAction,
                    onOpenHabitAction = onOpenHabitAction
                )
            }
        }
    }
}

@Composable
private fun CompactHorizontalWidgetLayout(
    state: WidgetRenderState,
    accent: Color,
    primaryText: Color,
    secondaryText: Color,
    chipBg: Color,
    statusTone: Color,
    onPrimaryAction: Action
) {
    // Entire compact tile executes completion/undo so taps never accidentally open the app.
    val actionDesc = if (state.isDone) "Completed, tap to undo ${state.habitName}" else "Complete ${state.habitName}"
    Row(
        modifier = GlanceModifier
            .fillMaxSize()
            .clickable(onPrimaryAction)
            .semantics { contentDescription = actionDesc },
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (state.config.showIcon) {
            HabitBadgeIcon(
                iconName = state.habitIconName,
                tint = if (state.isDone && state.config.completedAppearance == CompletedAppearance.FILLED_ACCENT) {
                    primaryText
                } else accent,
                bg = chipBg,
                size = 28.dp,
                iconSize = 15.dp
            )
            Spacer(GlanceModifier.width(6.dp))
        }
        Column(modifier = GlanceModifier.defaultWeight()) {
            Text(
                text = state.habitName,
                style = TextStyle(
                    color = ColorProvider(primaryText),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold
                ),
                maxLines = 1
            )
            if (state.config.showStreak || state.config.showStatusLabel) {
                val subtitle = buildList {
                    if (state.config.showStreak && !state.isHabitMissing) add(state.streakCompactText)
                    if (state.config.showStatusLabel) add(state.statusLabel)
                }.joinToString(" \u00B7 ")
                Text(
                    text = subtitle,
                    style = TextStyle(
                        color = ColorProvider(secondaryText),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Medium
                    ),
                    maxLines = 1
                )
            }
        }
        Spacer(GlanceModifier.width(6.dp))
        ActionPillButton(
            state = state,
            accent = accent,
            primaryText = primaryText,
            statusTone = statusTone,
            compact = true,
            interactive = false,
            onPrimaryAction = onPrimaryAction
        )
    }
}

@Composable
private fun SmallSquareWidgetLayout(
    state: WidgetRenderState,
    accent: Color,
    primaryText: Color,
    chipBg: Color,
    statusTone: Color,
    onPrimaryAction: Action,
    onOpenHabitAction: Action
) {
    Column(
        modifier = GlanceModifier.fillMaxSize().clickable(onPrimaryAction),
        verticalAlignment = Alignment.Top
    ) {
        Row(
            modifier = GlanceModifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (state.config.showIcon) {
                Box(modifier = GlanceModifier.clickable(onOpenHabitAction)) {
                    HabitBadgeIcon(
                        iconName = state.habitIconName,
                        tint = if (state.isDone && state.config.completedAppearance == CompletedAppearance.FILLED_ACCENT) {
                            primaryText
                        } else accent,
                        bg = chipBg,
                        size = 32.dp,
                        iconSize = 18.dp
                    )
                }
            }
            Spacer(GlanceModifier.defaultWeight())
            if (state.config.showStreak && !state.isHabitMissing) {
                StreakBadge(
                    text = state.streakCompactText,
                    textColor = primaryText,
                    bg = chipBg
                )
            }
        }
        Spacer(GlanceModifier.defaultWeight())
        Column(modifier = GlanceModifier.fillMaxWidth()) {
            Text(
                text = state.habitName,
                style = TextStyle(
                    color = ColorProvider(primaryText),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold
                ),
                maxLines = 1
            )
            if (state.config.showStatusLabel) {
                Text(
                    text = state.statusLabel,
                    style = TextStyle(
                        color = ColorProvider(statusTone),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium
                    ),
                    maxLines = 1
                )
            }
        }
        Spacer(GlanceModifier.height(8.dp))
        ActionBarButton(
            state = state,
            accent = accent,
            primaryText = primaryText,
            chipBg = chipBg,
            statusTone = statusTone,
            height = 44.dp,
            onPrimaryAction = onPrimaryAction
        )
    }
}

@Composable
private fun MediumHorizontalWidgetLayout(
    state: WidgetRenderState,
    accent: Color,
    primaryText: Color,
    chipBg: Color,
    statusTone: Color,
    onPrimaryAction: Action,
    onOpenHabitAction: Action
) {
    Row(
        modifier = GlanceModifier.fillMaxSize().clickable(onPrimaryAction),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            modifier = GlanceModifier
                .defaultWeight()
                .fillMaxHeight(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (state.config.showIcon) {
                    Box(modifier = GlanceModifier.clickable(onOpenHabitAction)) {
                        HabitBadgeIcon(
                            iconName = state.habitIconName,
                            tint = if (state.isDone && state.config.completedAppearance == CompletedAppearance.FILLED_ACCENT) {
                                primaryText
                            } else accent,
                            bg = chipBg,
                            size = 36.dp,
                            iconSize = 20.dp
                        )
                    }
                    Spacer(GlanceModifier.width(10.dp))
                }
                Column {
                    Text(
                        text = state.habitName,
                        style = TextStyle(
                            color = ColorProvider(primaryText),
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        maxLines = 1
                    )
                    if (state.config.showStatusLabel) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Image(
                                provider = ImageProvider(state.statusIconRes),
                                contentDescription = state.statusLabel,
                                colorFilter = ColorFilter.tint(ColorProvider(statusTone)),
                                modifier = GlanceModifier.size(12.dp)
                            )
                            Spacer(GlanceModifier.width(4.dp))
                            Text(
                                text = state.statusLabel,
                                style = TextStyle(
                                    color = ColorProvider(statusTone),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium
                                ),
                                maxLines = 1
                            )
                        }
                    }
                }
            }
            if (state.config.showStreak && !state.isHabitMissing) {
                Spacer(GlanceModifier.height(10.dp))
                StreakBadge(
                    text = state.streakVerboseText,
                    textColor = primaryText,
                    bg = chipBg
                )
            }
        }
        Spacer(GlanceModifier.width(12.dp))
        ActionPillButton(
            state = state,
            accent = accent,
            primaryText = primaryText,
            statusTone = statusTone,
            compact = false,
            onPrimaryAction = onPrimaryAction
        )
    }
}

@Composable
private fun LargeEditorialWidgetLayout(
    state: WidgetRenderState,
    accent: Color,
    primaryText: Color,
    secondaryText: Color,
    chipBg: Color,
    statusTone: Color,
    onPrimaryAction: Action,
    onOpenHabitAction: Action
) {
    Column(modifier = GlanceModifier.fillMaxSize().clickable(onPrimaryAction)) {
        Row(
            modifier = GlanceModifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (state.config.showIcon) {
                Box(modifier = GlanceModifier.clickable(onOpenHabitAction)) {
                    HabitBadgeIcon(
                        iconName = state.habitIconName,
                        tint = if (state.isDone && state.config.completedAppearance == CompletedAppearance.FILLED_ACCENT) {
                            primaryText
                        } else accent,
                        bg = chipBg,
                        size = 42.dp,
                        iconSize = 22.dp
                    )
                }
                Spacer(GlanceModifier.width(12.dp))
            }
            Column(modifier = GlanceModifier.defaultWeight()) {
                Text(
                    text = state.habitName,
                    style = TextStyle(
                        color = ColorProvider(primaryText),
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    maxLines = 2
                )
                if (state.config.showStatusLabel) {
                    Spacer(GlanceModifier.height(2.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Image(
                            provider = ImageProvider(state.statusIconRes),
                            contentDescription = state.statusLabel,
                            colorFilter = ColorFilter.tint(ColorProvider(statusTone)),
                            modifier = GlanceModifier.size(13.dp)
                        )
                        Spacer(GlanceModifier.width(5.dp))
                        Text(
                            text = state.statusLabel,
                            style = TextStyle(
                                color = ColorProvider(statusTone),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium
                            ),
                            maxLines = 1
                        )
                    }
                }
            }
        }

        if (state.habitCue.isNotBlank() && !state.isHabitMissing) {
            Spacer(GlanceModifier.height(6.dp))
            Text(
                text = state.habitCue,
                style = TextStyle(
                    color = ColorProvider(secondaryText),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Normal
                ),
                maxLines = 1
            )
        }

        Spacer(GlanceModifier.defaultWeight())

        if (state.config.showStreak && !state.isHabitMissing) {
            Row(
                modifier = GlanceModifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${state.currentStreak}",
                    style = TextStyle(
                        color = ColorProvider(primaryText),
                        fontSize = 32.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    maxLines = 1
                )
                Spacer(GlanceModifier.width(8.dp))
                Text(
                    text = if (state.isWeeklyTarget) "wk streak" else "day streak",
                    style = TextStyle(
                        color = ColorProvider(secondaryText),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium
                    ),
                    maxLines = 1
                )
                if (state.isSmartFocus) {
                    Spacer(GlanceModifier.defaultWeight())
                    StreakBadge(
                        text = "Focus",
                        textColor = accent,
                        bg = chipBg
                    )
                }
            }
        }

        Spacer(GlanceModifier.height(10.dp))

        ActionBarButton(
            state = state,
            accent = accent,
            primaryText = primaryText,
            chipBg = chipBg,
            statusTone = statusTone,
            height = 50.dp,
            onPrimaryAction = onPrimaryAction
        )
    }
}

@Composable
private fun HabitBadgeIcon(
    iconName: String,
    tint: Color,
    bg: Color,
    size: Dp,
    iconSize: Dp
) {
    val radiusMod = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        GlanceModifier.cornerRadius(12.dp)
    } else GlanceModifier

    Box(
        modifier = GlanceModifier
            .size(size)
            .then(radiusMod)
            .background(ColorProvider(bg)),
        contentAlignment = Alignment.Center
    ) {
        Image(
            provider = ImageProvider(HabitIcons.drawableFor(iconName)),
            contentDescription = iconName,
            colorFilter = ColorFilter.tint(ColorProvider(tint)),
            modifier = GlanceModifier.size(iconSize)
        )
    }
}

@Composable
private fun StreakBadge(
    text: String,
    textColor: Color,
    bg: Color
) {
    val radiusMod = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        GlanceModifier.cornerRadius(999.dp)
    } else GlanceModifier

    Box(
        modifier = GlanceModifier
            .then(radiusMod)
            .background(ColorProvider(bg))
            .padding(horizontal = 8.dp, vertical = 4.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            style = TextStyle(
                color = ColorProvider(textColor),
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold
            ),
            maxLines = 1
        )
    }
}

@Composable
private fun ActionPillButton(
    state: WidgetRenderState,
    accent: Color,
    primaryText: Color,
    statusTone: Color,
    compact: Boolean,
    interactive: Boolean = true,
    onPrimaryAction: Action
) {
    val isFilledDone = state.isDone && state.config.completedAppearance == CompletedAppearance.FILLED_ACCENT
    val btnBg = when {
        isFilledDone -> WidgetStateMapper.contrastContentOn(accent).copy(alpha = 0.16f)
        state.isDone -> accent
        state.canCompleteNow -> WidgetStateMapper.surfaceChipColor(Color(state.config.backgroundColor))
        else -> WidgetStateMapper.surfaceChipColor(Color(state.config.backgroundColor))
    }
    val btnContent = when {
        isFilledDone -> primaryText
        state.isDone -> WidgetStateMapper.contrastContentOn(accent)
        state.canCompleteNow -> accent
        else -> statusTone
    }
    val iconRes = when {
        state.isDone -> R.drawable.ic_status_check
        state.canCompleteNow -> R.drawable.ic_status_open_ring
        else -> state.statusIconRes
    }
    val radiusMod = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        GlanceModifier.cornerRadius(if (compact) 14.dp else 18.dp)
    } else GlanceModifier

    val actionDesc = if (state.isDone) "Completed, tap to undo" else "Complete ${state.habitName}"
    val interactionMod = if (interactive) {
        GlanceModifier
            .clickable(onPrimaryAction)
            .semantics { contentDescription = actionDesc }
    } else {
        GlanceModifier
    }
    Box(
        modifier = GlanceModifier
            .size(if (compact) 40.dp else 64.dp)
            .then(radiusMod)
            .background(ColorProvider(btnBg))
            .then(interactionMod),
        contentAlignment = Alignment.Center
    ) {
        Image(
            provider = ImageProvider(iconRes),
            contentDescription = null,
            colorFilter = ColorFilter.tint(ColorProvider(btnContent)),
            modifier = GlanceModifier.size(if (compact) 20.dp else 26.dp)
        )
    }
}

@Composable
private fun ActionBarButton(
    state: WidgetRenderState,
    accent: Color,
    primaryText: Color,
    chipBg: Color,
    statusTone: Color,
    height: Dp,
    onPrimaryAction: Action
) {
    val isFilledDone = state.isDone && state.config.completedAppearance == CompletedAppearance.FILLED_ACCENT
    val btnBg = when {
        isFilledDone -> primaryText.copy(alpha = 0.14f)
        state.isDone -> accent
        state.canCompleteNow -> accent
        else -> chipBg
    }
    val btnContent = when {
        isFilledDone -> primaryText
        state.isDone || state.canCompleteNow -> WidgetStateMapper.contrastContentOn(accent)
        else -> statusTone
    }
    val iconRes = when {
        state.isDone -> R.drawable.ic_status_check
        state.canCompleteNow -> R.drawable.ic_status_open_ring
        else -> state.statusIconRes
    }
    val label = when {
        state.isHabitMissing -> "Set up widget"
        state.isDone -> "Done, tap to undo"
        state.canCompleteNow -> "Complete"
        else -> state.statusLabel
    }
    val radiusMod = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        GlanceModifier.cornerRadius(14.dp)
    } else GlanceModifier

    Row(
        modifier = GlanceModifier
            .fillMaxWidth()
            .height(height)
            .then(radiusMod)
            .background(ColorProvider(btnBg))
            .clickable(onPrimaryAction)
            .semantics { contentDescription = label }
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Image(
            provider = ImageProvider(iconRes),
            contentDescription = null,
            colorFilter = ColorFilter.tint(ColorProvider(btnContent)),
            modifier = GlanceModifier.size(16.dp)
        )
        Spacer(GlanceModifier.width(6.dp))
        Text(
            text = label,
            style = TextStyle(
                color = ColorProvider(btnContent),
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold
            ),
            maxLines = 1
        )
    }
}
