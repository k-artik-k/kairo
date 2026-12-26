package app.kairo.core.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        HabitEntity::class,
        ScheduleEntity::class,
        TimeWindowEntity::class,
        PausePeriodEntity::class,
        OccurrenceEntity::class,
        CompletionEntity::class,
        StreakBreakEntity::class,
        ReminderEntity::class,
        WidgetConfigEntity::class,
        AuditEventEntity::class
    ],
    version = 3,
    exportSchema = true
)
@TypeConverters(KairoTypeConverters::class)
abstract class KairoDatabase : RoomDatabase() {

    abstract fun kairoDao(): KairoDao

    companion object {
        const val DATABASE_NAME = "kairo_habits.db"

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE reminders ADD COLUMN callEnabled INTEGER NOT NULL DEFAULT 0"
                )
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE habits ADD COLUMN cue TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE habits ADD COLUMN closeReminderMinutes INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE completions ADD COLUMN note TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE completions ADD COLUMN moodTag TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE widget_configs ADD COLUMN widgetMode TEXT NOT NULL DEFAULT 'SINGLE_HABIT'")
            }
        }

        /**
         * Preserved forward migration registry so schema upgrades never drop user data.
         */
        val ALL_MIGRATIONS: Array<Migration> = arrayOf(
            MIGRATION_1_2,
            MIGRATION_2_3
        )

        fun build(context: Context): KairoDatabase {
            return Room.databaseBuilder(
                context.applicationContext,
                KairoDatabase::class.java,
                DATABASE_NAME
            )
                .setJournalMode(JournalMode.WRITE_AHEAD_LOGGING)
                .addMigrations(*ALL_MIGRATIONS)
                .addCallback(object : Callback() {
                    override fun onOpen(db: SupportSQLiteDatabase) {
                        super.onOpen(db)
                        db.execSQL("PRAGMA foreign_keys=ON;")
                    }
                })
                .build()
        }
    }
}
