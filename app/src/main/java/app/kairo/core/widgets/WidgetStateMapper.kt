package app.kairo.core.widgets

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import app.kairo.R
import app.kairo.core.model.CompletedAppearance
import app.kairo.core.model.OccurrenceStatus
import app.kairo.core.model.WidgetConfig
import app.kairo.core.model.WidgetShape
import app.kairo.core.model.WidgetThemePreset
import app.kairo.core.scheduling.EvaluatedHabitState

data class WidgetRenderState(
    val androidWidgetId: Int,
    val config: WidgetConfig,
    val habitId: String?,
    val habitName: String,
    val habitIconName: String,
    val currentStreak: Int,
    val status: OccurrenceStatus,
    val canCompleteNow: Boolean,
    val canUndoNow: Boolean,
    val isConfigured: Boolean,
    val isHabitMissing: Boolean,
    val transientFeedback: String? = null
) {
    val isDone: Boolean
        get() = status == OccurrenceStatus.COMPLETED || status == OccurrenceStatus.RESTORED

    val statusLabel: String
        get() = when {
            isHabitMissing -> "Select habit"
            transientFeedback != null -> transientFeedback
            status == OccurrenceStatus.COMPLETED -> "Done"
            status == OccurrenceStatus.RESTORED -> "Restored"
            status == OccurrenceStatus.AVAILABLE -> "Ready"
            status == OccurrenceStatus.UPCOMING -> "Later"
            status == OccurrenceStatus.MISSED -> "Missed"
            status == OccurrenceStatus.PAUSED -> "Paused"
            status == OccurrenceStatus.EXCUSED -> "Excused"
            else -> "Ready"
        }

    val statusIconRes: Int
        get() = when {
            isHabitMissing -> R.drawable.ic_status_open_ring
            status == OccurrenceStatus.COMPLETED -> R.drawable.ic_status_check
            status == OccurrenceStatus.RESTORED -> R.drawable.ic_status_restored
            status == OccurrenceStatus.AVAILABLE -> R.drawable.ic_status_open_ring
            status == OccurrenceStatus.UPCOMING -> R.drawable.ic_status_upcoming
            status == OccurrenceStatus.MISSED -> R.drawable.ic_status_missed
            status == OccurrenceStatus.PAUSED -> R.drawable.ic_status_paused
            status == OccurrenceStatus.EXCUSED -> R.drawable.ic_status_paused
            else -> R.drawable.ic_status_open_ring
        }
}

object WidgetStateMapper {

    fun defaultConfig(androidWidgetId: Int, habitId: String? = null): WidgetConfig = WidgetConfig(
        id = "wcfg_$androidWidgetId",
        androidWidgetId = androidWidgetId,
        habitId = habitId,
        preset = WidgetThemePreset.LIME,
        backgroundColor = WidgetThemePreset.LIME.backgroundColor,
        accentColor = WidgetThemePreset.LIME.accentColor,
        textColor = WidgetThemePreset.LIME.textColor,
        shape = WidgetShape.ROUNDED_CARD,
        cornerRadiusDp = WidgetShape.ROUNDED_CARD.defaultRadiusDp,
        showIcon = true,
        showStreak = true,
        showStatusLabel = true,
        compactMode = false,
        completedAppearance = CompletedAppearance.FILLED_ACCENT
    )

    fun map(
        androidWidgetId: Int,
        config: WidgetConfig?,
        evaluated: EvaluatedHabitState?,
        transientFeedback: String? = null
    ): WidgetRenderState {
        val effectiveConfig = config ?: defaultConfig(androidWidgetId)
        if (config == null || config.habitId == null || evaluated == null) {
            return WidgetRenderState(
                androidWidgetId = androidWidgetId,
                config = effectiveConfig,
                habitId = config?.habitId,
                habitName = if (config?.habitId != null) "Habit removed" else "Tap to setup",
                habitIconName = "compass",
                currentStreak = 0,
                status = OccurrenceStatus.UPCOMING,
                canCompleteNow = false,
                canUndoNow = false,
                isConfigured = config != null && config.habitId != null,
                isHabitMissing = true,
                transientFeedback = transientFeedback
            )
        }
        return WidgetRenderState(
            androidWidgetId = androidWidgetId,
            config = effectiveConfig,
            habitId = evaluated.habit.id,
            habitName = evaluated.habit.name,
            habitIconName = evaluated.habit.iconName,
            currentStreak = evaluated.metrics.currentStreak,
            status = evaluated.activeStatus,
            canCompleteNow = evaluated.canCompleteNow,
            canUndoNow = evaluated.canUndoNow,
            isConfigured = true,
            isHabitMissing = false,
            transientFeedback = transientFeedback
        )
    }

    fun contrastContentOn(background: Color): Color {
        return if (background.luminance() > 0.45f) Color(0xFF121611) else Color(0xFFF6F4EC)
    }

    fun subtleMutedText(textColor: Color): Color {
        return textColor.copy(alpha = 0.72f)
    }

    fun surfaceChipColor(bgColor: Color): Color {
        return if (bgColor.luminance() < 0.25f) {
            Color(
                red = (bgColor.red + 0.08f).coerceAtMost(1f),
                green = (bgColor.green + 0.08f).coerceAtMost(1f),
                blue = (bgColor.blue + 0.08f).coerceAtMost(1f),
                alpha = 1f
            )
        } else {
            Color(
                red = (bgColor.red - 0.07f).coerceAtLeast(0f),
                green = (bgColor.green - 0.07f).coerceAtLeast(0f),
                blue = (bgColor.blue - 0.07f).coerceAtLeast(0f),
                alpha = 1f
            )
        }
    }
}
