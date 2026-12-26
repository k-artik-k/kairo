package app.kairo.core.widgets

import android.appwidget.AppWidgetManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import app.kairo.KairoApplication
import app.kairo.core.model.CompletedAppearance
import app.kairo.core.model.WidgetConfig
import app.kairo.core.model.WidgetMode
import app.kairo.core.model.WidgetShape
import app.kairo.core.model.WidgetThemePreset
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
data class PendingPinWidgetDraft(
    val habitId: String? = null,
    val preset: String,
    val backgroundColor: Long,
    val accentColor: Long,
    val textColor: Long,
    val shape: String,
    val cornerRadiusDp: Int,
    val showIcon: Boolean,
    val showStreak: Boolean,
    val showStatusLabel: Boolean,
    val compactMode: Boolean,
    val completedAppearance: String,
    val widgetMode: String = WidgetMode.SINGLE_HABIT.name
)

class PinWidgetSuccessReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val appWidgetId = intent.getIntExtra(
            AppWidgetManager.EXTRA_APPWIDGET_ID,
            AppWidgetManager.INVALID_APPWIDGET_ID
        )
        if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) return
        val app = context.applicationContext as? KairoApplication ?: return
        val pendingResult = goAsync()

        CoroutineScope(Dispatchers.IO).launch {
            try {
                val raw = app.container.settingsRepository.consumePendingPinWidgetPreset()
                val draft = raw?.let {
                    runCatching { Json.decodeFromString<PendingPinWidgetDraft>(it) }.getOrNull()
                }
                if (draft != null) {
                    val config = WidgetConfig(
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
                    app.container.habitRepository.saveWidgetConfig(config)
                    KairoWidgetUpdater.updateSingleWidget(context, appWidgetId)
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}
