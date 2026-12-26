package app.kairo.di

import android.content.Context
import app.kairo.core.backup.KairoBackupManager
import app.kairo.core.database.KairoDatabase
import app.kairo.core.notifications.KairoAlarmScheduler
import app.kairo.core.notifications.KairoNotificationHelper
import app.kairo.core.scheduling.SystemTimeProvider
import app.kairo.core.scheduling.TimeProvider
import app.kairo.core.widgets.KairoWidgetUpdater
import app.kairo.data.AppPreferences
import app.kairo.data.HabitRepository
import app.kairo.data.KairoSyncListener
import app.kairo.data.SettingsRepository
import app.kairo.data.kairoSettingsDataStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.withContext

class KairoAppContainer(private val context: Context) {

    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val timeProvider: TimeProvider = SystemTimeProvider()

    val database: KairoDatabase by lazy { KairoDatabase.build(context) }

    val settingsRepository: SettingsRepository by lazy {
        SettingsRepository(context.kairoSettingsDataStore)
    }

    val preferencesState: StateFlow<AppPreferences?> by lazy {
        settingsRepository.preferences.stateIn(
            scope = ioScope,
            started = SharingStarted.Eagerly,
            initialValue = null
        )
    }

    val habitRepository: HabitRepository by lazy {
        HabitRepository(
            database = database,
            dao = database.kairoDao(),
            timeProvider = timeProvider
        ).apply {
            setSyncListener(syncListener)
        }
    }

    val backupManager: KairoBackupManager by lazy {
        KairoBackupManager(
            database = database,
            dao = database.kairoDao(),
            habitRepository = habitRepository,
            settingsRepository = settingsRepository,
            timeProvider = timeProvider
        )
    }

    private val syncListener = object : KairoSyncListener {
        override suspend fun onHabitMutated(habitId: String, completedJustNow: Boolean) {
            withContext(Dispatchers.IO) {
                if (completedJustNow) {
                    KairoNotificationHelper.dismissHabitNotification(context, habitId)
                    KairoAlarmScheduler.cancelSnoozesForHabit(context, habitId)
                }
                KairoWidgetUpdater.updateAllWidgets(context)
                val bundles = habitRepository.getAllBundles()
                KairoAlarmScheduler.rescheduleAll(context, bundles, timeProvider)
            }
        }

        override suspend fun onAllWidgetsAndAlarmsRefreshNeeded() {
            withContext(Dispatchers.IO) {
                KairoWidgetUpdater.updateAllWidgets(context)
                val bundles = habitRepository.getAllBundles()
                KairoAlarmScheduler.rescheduleAll(context, bundles, timeProvider)
            }
        }
    }

    suspend fun reconcileAndRefreshAll() {
        withContext(Dispatchers.IO) {
            val changedHabits = habitRepository.reconcileExpiredOccurrences()
            for (habitId in changedHabits) {
                val eval = habitRepository.getEvaluatedHabit(habitId)
                if (eval != null && eval.activeStatus != app.kairo.core.model.OccurrenceStatus.AVAILABLE) {
                    KairoNotificationHelper.dismissHabitNotification(context, habitId)
                }
            }
            habitRepository.refreshClockTick()
            KairoWidgetUpdater.updateAllWidgets(context)
            val bundles = habitRepository.getAllBundles()
            KairoAlarmScheduler.rescheduleAll(context, bundles, timeProvider)
        }
    }
}
