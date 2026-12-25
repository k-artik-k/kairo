package app.kairo.core.notifications

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import app.kairo.KairoApplication

class BoundaryReconciliationWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? KairoApplication ?: return Result.success()
        app.container.reconcileAndRefreshAll()
        return Result.success()
    }
}
