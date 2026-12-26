package app.kairo.core.backup

import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import app.kairo.core.database.KairoDatabase
import app.kairo.core.model.AppThemeMode
import app.kairo.core.model.FrequencyType
import app.kairo.core.model.OccurrenceStatus
import app.kairo.core.model.WidgetConfig
import app.kairo.core.model.WidgetMode
import app.kairo.core.scheduling.FixedTimeProvider
import app.kairo.data.AppPreferences
import app.kairo.data.HabitDraft
import app.kairo.data.HabitRepository
import app.kairo.data.ReminderDraft
import app.kairo.data.SettingsRepository
import app.kairo.data.TimeWindowDraft
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.nio.charset.StandardCharsets
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset
import java.time.ZonedDateTime

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class BackupAndRestoreTest {

    private lateinit var db: KairoDatabase
    private lateinit var prefsFile: File
    private lateinit var settingsRepo: SettingsRepository
    private lateinit var habitRepo: HabitRepository
    private lateinit var backupManager: KairoBackupManager
    private lateinit var timeProvider: FixedTimeProvider
    private val utc = ZoneOffset.UTC

    @Before
    fun setup() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, KairoDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        prefsFile = File(context.cacheDir, "test_prefs_${System.nanoTime()}.preferences_pb")
        val dataStore = PreferenceDataStoreFactory.create(
            scope = CoroutineScope(SupervisorJob()),
            produceFile = { prefsFile }
        )
        settingsRepo = SettingsRepository(dataStore)
        timeProvider = FixedTimeProvider(
            ZonedDateTime.of(2026, 12, 22, 5, 30, 0, 0, utc).toInstant(),
            utc
        )
        habitRepo = HabitRepository(db, db.kairoDao(), timeProvider)
        backupManager = KairoBackupManager(db, db.kairoDao(), habitRepo, settingsRepo, timeProvider)
    }

    @After
    fun tearDown() {
        db.close()
        prefsFile.delete()
    }

    @Test
    fun `encrypted backup export inspect unlock and replace restore preserves full history`() = runTest {
        val id = habitRepo.saveHabit(
            HabitDraft(
                name = "Gym",
                cue = "After waking",
                closeReminderMinutes = 15,
                startDate = LocalDate.of(2026, 12, 20),
                timezoneId = "UTC",
                frequencyType = FrequencyType.DAILY,
                timeWindows = listOf(TimeWindowDraft(startTime = LocalTime.of(4, 0), endTime = LocalTime.of(7, 0))),
                reminders = listOf(ReminderDraft(reminderTime = LocalTime.of(5, 30), callEnabled = true))
            )
        )
        habitRepo.toggleCompletionFromWidget(id)
        habitRepo.updateLatestCompletionReflection(id, LocalDate.of(2026, 12, 22), "Strong lift", "Energized")
        habitRepo.restoreMissedOccurrence(id, LocalDate.of(2026, 12, 20))
        habitRepo.saveWidgetConfig(
            WidgetConfig(
                id = "w_smart_bkp",
                androidWidgetId = 909,
                habitId = null,
                widgetMode = WidgetMode.SMART_FOCUS
            )
        )

        val bytes = backupManager.exportBackupBytes(
            preferences = AppPreferences(themeMode = AppThemeMode.LIGHT, defaultWeekStartDay = DayOfWeek.SUNDAY),
            password = "kairo-secret-passphrase"
        )

        val inspectLocked = backupManager.inspectBackup(bytes)
        assertTrue(inspectLocked is BackupInspectResult.NeedsPassword)

        val wrongPw = backupManager.unlockEncryptedBackup(bytes, "wrong-password")
        assertTrue(wrongPw is BackupInspectResult.Invalid)

        val unlocked = backupManager.unlockEncryptedBackup(bytes, "kairo-secret-passphrase")
        assertTrue(unlocked is BackupInspectResult.Ready)
        val ready = unlocked as BackupInspectResult.Ready
        assertEquals(1, ready.preview.habitCount)
        assertEquals(2, ready.preview.completionCount)
        assertEquals(1, ready.preview.restoredCount)

        // Wipe and restore via REPLACE
        habitRepo.deleteHabitPermanently(id)
        assertEquals(0, habitRepo.getAllBundles().size)

        backupManager.restoreBackup(ready.payload, BackupRestoreMode.REPLACE)
        val restored = habitRepo.getEvaluatedHabit(id)!!
        assertEquals("Gym", restored.habit.name)
        assertEquals("After waking", restored.habit.cue)
        assertEquals(15, restored.habit.closeReminderMinutes)
        assertEquals(OccurrenceStatus.COMPLETED, restored.activeStatus)
        assertEquals(1, restored.metrics.totalRestored)
        assertEquals(2, restored.metrics.totalCompletions)
        val bundle = habitRepo.getAllBundles().first()
        val reflected = bundle.completions.first { it.localDate == LocalDate.of(2026, 12, 22) }
        assertEquals("Strong lift", reflected.note)
        assertEquals("Energized", reflected.moodTag)
        assertTrue(bundle.completions.any { it.localDate == LocalDate.of(2026, 12, 20) && it.restored })
        assertEquals(WidgetMode.SMART_FOCUS, habitRepo.getWidgetConfig(909)?.widgetMode)
    }

    @Test
    fun `merge restore deduplicates existing completions and rejects corrupt files gracefully`() = runTest {
        val h1 = habitRepo.saveHabit(
            HabitDraft(name = "Read", startDate = LocalDate.of(2026, 12, 22), timezoneId = "UTC")
        )
        habitRepo.toggleCompletionFromWidget(h1)

        val backupBytes = backupManager.exportBackupBytes(AppPreferences(), password = null)
        val ready = backupManager.inspectBackup(backupBytes) as BackupInspectResult.Ready

        // Merge same backup onto existing DB -> must not duplicate habit or completion!
        backupManager.restoreBackup(ready.payload, BackupRestoreMode.MERGE)
        val bundles = habitRepo.getAllBundles()
        assertEquals(1, bundles.size)
        assertEquals(1, bundles.first().completions.size)

        // Corrupt payload returns Invalid gracefully
        val corrupt = backupManager.inspectBackup("not-valid-json".toByteArray(StandardCharsets.UTF_8))
        assertTrue(corrupt is BackupInspectResult.Invalid)
    }

    @Test
    fun `csv export contains real habit and occurrence rows`() = runTest {
        val h1 = habitRepo.saveHabit(
            HabitDraft(name = "Morning, Gym", startDate = LocalDate.of(2026, 12, 22), timezoneId = "UTC")
        )
        habitRepo.toggleCompletionFromWidget(h1)

        val csv = backupManager.exportStatisticsCsv()
        assertTrue(csv.contains("\"Morning, Gym\""))
        assertTrue(csv.contains("2026-12-22,COMPLETED,1,1"))
        assertTrue(csv.contains("WIDGET"))
    }
}
