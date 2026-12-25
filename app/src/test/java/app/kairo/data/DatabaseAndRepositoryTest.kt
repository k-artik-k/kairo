package app.kairo.data

import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import app.kairo.core.database.KairoDatabase
import app.kairo.core.model.CompletionSource
import app.kairo.core.model.FrequencyType
import app.kairo.core.model.OccurrenceStatus
import app.kairo.core.model.WidgetConfig
import app.kairo.core.model.WidgetThemePreset
import app.kairo.core.scheduling.FixedTimeProvider
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset
import java.time.ZonedDateTime

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class DatabaseAndRepositoryTest {

    private lateinit var dbFile: File
    private lateinit var db: KairoDatabase
    private lateinit var timeProvider: FixedTimeProvider
    private lateinit var repo: HabitRepository

    private val utc = ZoneOffset.UTC

    @Before
    fun setup() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        dbFile = File(context.cacheDir, "test_kairo_${System.nanoTime()}.db")
        db = Room.databaseBuilder(context, KairoDatabase::class.java, dbFile.absolutePath)
            .allowMainThreadQueries()
            .build()
        timeProvider = FixedTimeProvider(
            currentInstant = ZonedDateTime.of(2026, 12, 22, 5, 30, 0, 0, utc).toInstant(),
            currentZone = utc
        )
        repo = HabitRepository(db, db.kairoDao(), timeProvider)
    }

    @After
    fun tearDown() {
        db.close()
        dbFile.delete()
    }

    @Test
    fun `completion and undo transactions prevent duplicates and persist across db reopen`() = runTest {
        val habitId = repo.saveHabit(
            HabitDraft(
                name = "Gym",
                startDate = LocalDate.of(2026, 12, 20),
                timezoneId = "UTC",
                frequencyType = FrequencyType.DAILY,
                timeWindows = listOf(
                    TimeWindowDraft(
                        startTime = LocalTime.of(4, 0),
                        endTime = LocalTime.of(7, 0),
                        strictMode = true
                    )
                )
            )
        )

        // Complete via widget inside window
        val res1 = repo.toggleCompletionFromWidget(habitId)
        assertTrue(res1 is ToggleResult.Completed)

        // Second direct complete attempt (not toggle) must block duplicate!
        val dup = repo.completeHabit(habitId, CompletionSource.APPLICATION)
        assertTrue(dup is ToggleResult.Blocked)

        // Reopen database from disk to verify persistence after process restart
        db.close()
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val reopenedDb = Room.databaseBuilder(context, KairoDatabase::class.java, dbFile.absolutePath)
            .allowMainThreadQueries()
            .build()
        val reopenedRepo = HabitRepository(reopenedDb, reopenedDb.kairoDao(), timeProvider)
        val persisted = reopenedRepo.getEvaluatedHabit(habitId)!!
        assertEquals(OccurrenceStatus.COMPLETED, persisted.activeStatus)
        assertEquals(1, persisted.metrics.totalCompletions)

        // Widget toggle again undoes completion
        val undo = reopenedRepo.toggleCompletionFromWidget(habitId)
        assertTrue(undo is ToggleResult.Undone)
        val afterUndo = reopenedRepo.getEvaluatedHabit(habitId)!!
        assertEquals(OccurrenceStatus.AVAILABLE, afterUndo.activeStatus)
        assertEquals(0, afterUndo.metrics.totalCompletions)
        reopenedDb.close()
    }

    @Test
    fun `editing schedule preserves historical schedule version`() = runTest {
        timeProvider.currentInstant = ZonedDateTime.of(2026, 12, 14, 10, 0, 0, 0, utc).toInstant()
        val habitId = repo.saveHabit(
            HabitDraft(
                name = "Run",
                startDate = LocalDate.of(2026, 12, 7),
                timezoneId = "UTC",
                frequencyType = FrequencyType.SELECTED_WEEKDAYS,
                selectedWeekdays = setOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY, DayOfWeek.FRIDAY)
            )
        )

        // Edit schedule on Dec 14 -> should keep v1 until Dec 13 and create v2 from Dec 14
        repo.saveHabit(
            HabitDraft(
                existingId = habitId,
                name = "Run",
                startDate = LocalDate.of(2026, 12, 7),
                timezoneId = "UTC",
                frequencyType = FrequencyType.DAILY
            )
        )

        val bundle = db.kairoDao().getHabitBundle(habitId)!!
        assertEquals(2, bundle.schedules.size)
        assertEquals(LocalDate.of(2026, 12, 13), bundle.schedules.minBy { it.scheduleVersion }.effectiveUntil)
        assertEquals(LocalDate.of(2026, 12, 14), bundle.schedules.maxBy { it.scheduleVersion }.effectiveFrom)
    }

    @Test
    fun `deleting widget config preserves habit and deleting habit sets widget habitId null`() = runTest {
        val habitId = repo.saveHabit(
            HabitDraft(
                name = "Read",
                startDate = LocalDate.of(2026, 12, 22),
                timezoneId = "UTC"
            )
        )
        repo.saveWidgetConfig(
            WidgetConfig(
                id = "w1",
                androidWidgetId = 42,
                habitId = habitId,
                preset = WidgetThemePreset.TANGERINE
            )
        )

        repo.deleteWidgetConfigs(intArrayOf(42))
        assertNull(repo.getWidgetConfig(42))
        assertNotNull(repo.getEvaluatedHabit(habitId))

        repo.saveWidgetConfig(
            WidgetConfig(
                id = "w2",
                androidWidgetId = 43,
                habitId = habitId,
                preset = WidgetThemePreset.LIME
            )
        )
        repo.deleteHabitPermanently(habitId)
        assertNull(repo.getEvaluatedHabit(habitId))
        val orphanWidget = repo.getWidgetConfig(43)
        assertNotNull(orphanWidget)
        assertNull(orphanWidget?.habitId)
    }

    @Test
    fun `concurrent completion requests never insert duplicate completion records`() = runTest {
        val habitId = repo.saveHabit(
            HabitDraft(
                name = "Hydrate",
                startDate = LocalDate.of(2026, 12, 22),
                timezoneId = "UTC",
                frequencyType = FrequencyType.DAILY
            )
        )
        val results = (1..8).map {
            async { repo.completeHabit(habitId, CompletionSource.WIDGET) }
        }.awaitAll()

        val successCount = results.count { it is ToggleResult.Completed }
        assertEquals(1, successCount)
        assertEquals(1, db.kairoDao().getCompletionsForDate(habitId, LocalDate.of(2026, 12, 22)).size)
    }

    @Test
    fun `non-historical completion rejects past date outside window`() = runTest {
        val habitId = repo.saveHabit(
            HabitDraft(
                name = "Morning Water",
                startDate = LocalDate.of(2026, 12, 20),
                timezoneId = "UTC",
                frequencyType = FrequencyType.DAILY
            )
        )
        val blocked = repo.completeHabit(
            habitId = habitId,
            source = CompletionSource.NOTIFICATION,
            targetDate = LocalDate.of(2026, 12, 21),
            allowHistoricalCorrection = false
        )
        assertTrue(blocked is ToggleResult.Blocked)
    }

    @Test
    fun `migration 1 to 2 adds callEnabled to reminders without dropping existing data`() = runTest {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val migDbFile = File(context.cacheDir, "mig_test_${System.nanoTime()}.db")
        try {
            // Create a v1 database manually with an existing habit and reminder
            val factory = FrameworkSQLiteOpenHelperFactory()
            val v1Helper = factory.create(
                SupportSQLiteOpenHelper.Configuration.builder(context)
                    .name(migDbFile.absolutePath)
                    .callback(object : SupportSQLiteOpenHelper.Callback(1) {
                        override fun onCreate(db: SupportSQLiteDatabase) {
                            db.execSQL("CREATE TABLE IF NOT EXISTS `habits` (`id` TEXT NOT NULL, `name` TEXT NOT NULL, `description` TEXT NOT NULL, `iconName` TEXT NOT NULL, `colorHex` INTEGER NOT NULL, `category` TEXT NOT NULL, `notes` TEXT NOT NULL, `createdAt` TEXT NOT NULL, `startDate` TEXT NOT NULL, `endDate` TEXT, `status` TEXT NOT NULL, `sortOrder` INTEGER NOT NULL, `timezoneMode` TEXT NOT NULL, `timezoneId` TEXT NOT NULL, `createdTimestamp` INTEGER NOT NULL, `updatedTimestamp` INTEGER NOT NULL, PRIMARY KEY(`id`))")
                            db.execSQL("CREATE TABLE IF NOT EXISTS `schedules` (`id` TEXT NOT NULL, `habitId` TEXT NOT NULL, `frequencyType` TEXT NOT NULL, `selectedWeekdaysMask` INTEGER NOT NULL, `secondWeekdaysMask` INTEGER NOT NULL, `cycleWeeks` INTEGER NOT NULL, `weeklyTarget` INTEGER NOT NULL, `intervalDays` INTEGER NOT NULL, `dailyTargetCount` INTEGER NOT NULL, `weekStartDay` INTEGER NOT NULL, `effectiveFrom` TEXT NOT NULL, `effectiveUntil` TEXT, `scheduleVersion` INTEGER NOT NULL, PRIMARY KEY(`id`), FOREIGN KEY(`habitId`) REFERENCES `habits`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE)")
                            db.execSQL("CREATE TABLE IF NOT EXISTS `time_windows` (`id` TEXT NOT NULL, `habitId` TEXT NOT NULL, `startTime` TEXT NOT NULL, `endTime` TEXT NOT NULL, `strictMode` INTEGER NOT NULL, `enabled` INTEGER NOT NULL, `sortOrder` INTEGER NOT NULL, PRIMARY KEY(`id`), FOREIGN KEY(`habitId`) REFERENCES `habits`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE)")
                            db.execSQL("CREATE TABLE IF NOT EXISTS `pause_periods` (`id` TEXT NOT NULL, `habitId` TEXT NOT NULL, `startDate` TEXT NOT NULL, `endDate` TEXT, `reason` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, PRIMARY KEY(`id`), FOREIGN KEY(`habitId`) REFERENCES `habits`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE)")
                            db.execSQL("CREATE TABLE IF NOT EXISTS `occurrences` (`id` TEXT NOT NULL, `habitId` TEXT NOT NULL, `scheduleVersion` INTEGER NOT NULL, `localDate` TEXT NOT NULL, `occurrenceStart` INTEGER NOT NULL, `occurrenceEnd` INTEGER NOT NULL, `expectedCompletionCount` INTEGER NOT NULL, `actualCompletionCount` INTEGER NOT NULL, `status` TEXT NOT NULL, `timezoneId` TEXT NOT NULL, `wasOriginallyMissed` INTEGER NOT NULL, `note` TEXT NOT NULL, PRIMARY KEY(`id`), FOREIGN KEY(`habitId`) REFERENCES `habits`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE)")
                            db.execSQL("CREATE TABLE IF NOT EXISTS `completions` (`id` TEXT NOT NULL, `habitId` TEXT NOT NULL, `occurrenceId` TEXT NOT NULL, `completedAt` INTEGER NOT NULL, `localDate` TEXT NOT NULL, `completionSource` TEXT NOT NULL, `restored` INTEGER NOT NULL, `restoredAt` INTEGER, PRIMARY KEY(`id`), FOREIGN KEY(`habitId`) REFERENCES `habits`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE, FOREIGN KEY(`occurrenceId`) REFERENCES `occurrences`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE)")
                            db.execSQL("CREATE TABLE IF NOT EXISTS `streak_breaks` (`id` TEXT NOT NULL, `habitId` TEXT NOT NULL, `occurrenceId` TEXT, `periodKey` TEXT NOT NULL, `periodDate` TEXT NOT NULL, `breakTimestamp` INTEGER NOT NULL, `reason` TEXT NOT NULL, `targetCount` INTEGER NOT NULL, `actualCount` INTEGER NOT NULL, `restored` INTEGER NOT NULL, `restoredAt` INTEGER, PRIMARY KEY(`id`), FOREIGN KEY(`habitId`) REFERENCES `habits`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE)")
                            db.execSQL("CREATE TABLE IF NOT EXISTS `reminders` (`id` TEXT NOT NULL, `habitId` TEXT NOT NULL, `reminderTime` TEXT NOT NULL, `reminderDaysMask` INTEGER NOT NULL, `enabled` INTEGER NOT NULL, `customTitle` TEXT NOT NULL, `customMessage` TEXT NOT NULL, `soundEnabled` INTEGER NOT NULL, `vibrationEnabled` INTEGER NOT NULL, `ongoingUntilCompleted` INTEGER NOT NULL, `snoozeDurationMinutes` INTEGER NOT NULL, PRIMARY KEY(`id`), FOREIGN KEY(`habitId`) REFERENCES `habits`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE)")
                            db.execSQL("CREATE TABLE IF NOT EXISTS `widget_configs` (`id` TEXT NOT NULL, `androidWidgetId` INTEGER NOT NULL, `habitId` TEXT, `preset` TEXT NOT NULL, `backgroundColor` INTEGER NOT NULL, `accentColor` INTEGER NOT NULL, `textColor` INTEGER NOT NULL, `shape` TEXT NOT NULL, `cornerRadiusDp` INTEGER NOT NULL, `showIcon` INTEGER NOT NULL, `showStreak` INTEGER NOT NULL, `showStatusLabel` INTEGER NOT NULL, `compactMode` INTEGER NOT NULL, `completedAppearance` TEXT NOT NULL, `customSettingsJson` TEXT NOT NULL, PRIMARY KEY(`id`), FOREIGN KEY(`habitId`) REFERENCES `habits`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL)")
                            db.execSQL("CREATE TABLE IF NOT EXISTS `audit_events` (`id` TEXT NOT NULL, `habitId` TEXT, `habitNameSnapshot` TEXT NOT NULL, `eventType` TEXT NOT NULL, `details` TEXT NOT NULL, `timestamp` INTEGER NOT NULL, `localDate` TEXT NOT NULL, PRIMARY KEY(`id`))")
                            db.execSQL("CREATE INDEX IF NOT EXISTS `index_habits_status_sortOrder` ON `habits` (`status`, `sortOrder`)")
                            db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_schedules_habitId_scheduleVersion` ON `schedules` (`habitId`, `scheduleVersion`)")
                            db.execSQL("CREATE INDEX IF NOT EXISTS `index_schedules_habitId_effectiveFrom` ON `schedules` (`habitId`, `effectiveFrom`)")
                            db.execSQL("CREATE INDEX IF NOT EXISTS `index_time_windows_habitId_sortOrder` ON `time_windows` (`habitId`, `sortOrder`)")
                            db.execSQL("CREATE INDEX IF NOT EXISTS `index_pause_periods_habitId_startDate` ON `pause_periods` (`habitId`, `startDate`)")
                            db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_occurrences_habitId_localDate` ON `occurrences` (`habitId`, `localDate`)")
                            db.execSQL("CREATE INDEX IF NOT EXISTS `index_occurrences_localDate` ON `occurrences` (`localDate`)")
                            db.execSQL("CREATE INDEX IF NOT EXISTS `index_completions_habitId_localDate` ON `completions` (`habitId`, `localDate`)")
                            db.execSQL("CREATE INDEX IF NOT EXISTS `index_completions_occurrenceId` ON `completions` (`occurrenceId`)")
                            db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_streak_breaks_habitId_periodKey` ON `streak_breaks` (`habitId`, `periodKey`)")
                            db.execSQL("CREATE INDEX IF NOT EXISTS `index_streak_breaks_periodDate` ON `streak_breaks` (`periodDate`)")
                            db.execSQL("CREATE INDEX IF NOT EXISTS `index_reminders_habitId` ON `reminders` (`habitId`)")
                            db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_widget_configs_androidWidgetId` ON `widget_configs` (`androidWidgetId`)")
                            db.execSQL("CREATE INDEX IF NOT EXISTS `index_widget_configs_habitId` ON `widget_configs` (`habitId`)")
                            db.execSQL("CREATE INDEX IF NOT EXISTS `index_audit_events_habitId_timestamp` ON `audit_events` (`habitId`, `timestamp`)")
                            db.execSQL("CREATE INDEX IF NOT EXISTS `index_audit_events_timestamp` ON `audit_events` (`timestamp`)")
                            db.execSQL("INSERT INTO habits VALUES('h1','Gym','','dumbbell',0,'Health','','2026-12-20','2026-12-20',NULL,'ACTIVE',0,'FOLLOW_SYSTEM','UTC',1,1)")
                            db.execSQL("INSERT INTO reminders VALUES('r1','h1','05:30',0,1,'','','1','1','0',15)")
                        }
                        override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                    })
                    .build()
            )
            v1Helper.writableDatabase.close()
            v1Helper.close()

            val migratedDb = Room.databaseBuilder(context, KairoDatabase::class.java, migDbFile.absolutePath)
                .addMigrations(*KairoDatabase.ALL_MIGRATIONS)
                .allowMainThreadQueries()
                .build()
            val reminders = migratedDb.kairoDao().getRemindersForHabit("h1")
            assertEquals(1, reminders.size)
            assertEquals(false, reminders.first().callEnabled)
            migratedDb.close()
        } finally {
            migDbFile.delete()
        }
    }
}
