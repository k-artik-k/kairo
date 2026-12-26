package app.kairo.core.widgets

import android.appwidget.AppWidgetManager
import android.content.Context
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.glance.state.PreferencesGlanceStateDefinition
import app.kairo.KairoApplication
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object KairoWidgetUpdater {

    suspend fun updateSingleWidget(context: Context, androidWidgetId: Int) {
        withContext(Dispatchers.IO) {
            val manager = GlanceAppWidgetManager(context)
            val glanceId = runCatching { manager.getGlanceIdBy(androidWidgetId) }.getOrNull() ?: return@withContext
            updateAppWidgetState(context, PreferencesGlanceStateDefinition, glanceId) { prefs ->
                prefs.toMutablePreferences().apply {
                    this[KairoWidgetKeys.STATE_VERSION] = System.nanoTime()
                    val fbAt = this[KairoWidgetKeys.FEEDBACK_AT] ?: 0L
                    if (fbAt > 0L && System.currentTimeMillis() - fbAt > 4000L) {
                        remove(KairoWidgetKeys.FEEDBACK_MSG)
                        remove(KairoWidgetKeys.FEEDBACK_AT)
                    }
                }
            }
            KairoGlanceWidget().update(context, glanceId)
        }
    }

    suspend fun updateWidgetsForHabit(context: Context, habitId: String) {
        val app = context.applicationContext as? KairoApplication ?: return
        withContext(Dispatchers.IO) {
            val configs = app.container.habitRepository.getWidgetConfigsForHabit(habitId)
            val manager = GlanceAppWidgetManager(context)
            val widget = KairoGlanceWidget()
            for (cfg in configs) {
                val glanceId = runCatching { manager.getGlanceIdBy(cfg.androidWidgetId) }.getOrNull() ?: continue
                updateAppWidgetState(context, PreferencesGlanceStateDefinition, glanceId) { prefs ->
                    prefs.toMutablePreferences().apply {
                        this[KairoWidgetKeys.STATE_VERSION] = System.nanoTime()
                        val fbAt = this[KairoWidgetKeys.FEEDBACK_AT] ?: 0L
                        if (fbAt > 0L && System.currentTimeMillis() - fbAt > 4000L) {
                            remove(KairoWidgetKeys.FEEDBACK_MSG)
                            remove(KairoWidgetKeys.FEEDBACK_AT)
                        }
                    }
                }
                widget.update(context, glanceId)
            }
        }
    }

    suspend fun updateAllWidgets(context: Context) {
        withContext(Dispatchers.IO) {
            val manager = GlanceAppWidgetManager(context)
            val ids = manager.getGlanceIds(KairoGlanceWidget::class.java)
            val widget = KairoGlanceWidget()
            for (glanceId in ids) {
                updateAppWidgetState(context, PreferencesGlanceStateDefinition, glanceId) { prefs ->
                    prefs.toMutablePreferences().apply {
                        this[KairoWidgetKeys.STATE_VERSION] = System.nanoTime()
                        val fbAt = this[KairoWidgetKeys.FEEDBACK_AT] ?: 0L
                        if (fbAt > 0L && System.currentTimeMillis() - fbAt > 4000L) {
                            remove(KairoWidgetKeys.FEEDBACK_MSG)
                            remove(KairoWidgetKeys.FEEDBACK_AT)
                        }
                    }
                }
                widget.update(context, glanceId)
            }
        }
    }

    fun getBoundAndroidWidgetIds(context: Context): IntArray {
        val appWidgetManager = AppWidgetManager.getInstance(context)
        val component = android.content.ComponentName(context, KairoWidgetReceiver::class.java)
        return appWidgetManager.getAppWidgetIds(component)
    }
}
