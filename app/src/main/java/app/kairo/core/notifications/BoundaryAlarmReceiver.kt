package app.kairo.core.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import app.kairo.KairoApplication
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class BoundaryAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext as? KairoApplication ?: return
        val pendingResult = goAsync()

        CoroutineScope(Dispatchers.IO).launch {
            try {
                app.container.reconcileAndRefreshAll()
            } finally {
                pendingResult.finish()
            }
        }
    }
}
