package app.kairo.core.widgets

import android.content.BroadcastReceiver
import android.content.Context
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import app.kairo.KairoApplication
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class KairoWidgetReceiver : GlanceAppWidgetReceiver() {

    override val glanceAppWidget: GlanceAppWidget = KairoGlanceWidget()

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        // GlanceAppWidgetReceiver may invoke goAsync() inside super, so capture null-safely.
        val pendingResult: BroadcastReceiver.PendingResult? = runCatching { goAsync() }.getOrNull()
        super.onDeleted(context, appWidgetIds)
        val app = context.applicationContext as? KairoApplication
        if (app == null) {
            pendingResult?.finish()
            return
        }
        CoroutineScope(Dispatchers.IO).launch {
            try {
                // Deleting a widget removes ONLY widget appearance config; habit & history stay untouched.
                app.container.habitRepository.deleteWidgetConfigs(appWidgetIds)
            } finally {
                pendingResult?.finish()
            }
        }
    }

    override fun onEnabled(context: Context) {
        val pendingResult: BroadcastReceiver.PendingResult? = runCatching { goAsync() }.getOrNull()
        super.onEnabled(context)
        val app = context.applicationContext as? KairoApplication
        if (app == null) {
            pendingResult?.finish()
            return
        }
        CoroutineScope(Dispatchers.IO).launch {
            try {
                app.container.reconcileAndRefreshAll()
            } finally {
                pendingResult?.finish()
            }
        }
    }
}
