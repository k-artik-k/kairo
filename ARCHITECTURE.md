# Kairo Architecture Guide

This document describes Kairo's internal software architecture, scheduling and streak algorithms, persistence design, Glance widget pipeline, notification/call scheduling, and local backup encryption.

---

## 1. Technology Stack

| Layer | Technology |
| :--- | :--- |
| Language | Kotlin 2.2.10 (single application language) |
| Build & Tooling | Gradle 9.6.0, AGP 9.4.1, KSP 2.3.6, `compileSdk = 37`, `targetSdk = 37`, `minSdk = 26` |
| App UI | Jetpack Compose (BOM `2026.09.00`), Material 3 primitives wrapped in custom `KairoTheme` |
| Home Screen Widgets | Jetpack Glance `1.2.0` (`GlanceAppWidget`, `SizeMode.Responsive`, `PreferencesGlanceStateDefinition`) |
| Persistence | Room `2.8.5` (SQLite in `WAL` mode, exported schemas, explicit migrations) |
| Preferences | Jetpack DataStore (`preferencesDataStore`) |
| Background & Alarms | `AlarmManager` (exact when permitted, inexact fallback), `WorkManager` `2.12.0` |
| Async & Serialization | Kotlin Coroutines / Flow, `kotlinx-serialization-json` `1.9.0` |
| Cryptography | Standard JDK/Android JCA (`PBKDF2WithHmacSHA256`, `AES/GCM/NoPadding`) |
| Testing | JUnit 4, Robolectric `4.18.1`, Glance AppWidget unit testing, Compose UI tests, Room migration tests |

Dependency injection is intentionally manual via `app.kairo.di.KairoAppContainer`, initialized once in `KairoApplication`. This eliminates annotation-heavy DI frameworks while preserving full constructor injectability for deterministic tests (`TimeProvider`).

---

## 2. Clean Modular Layering

1. **Domain & Scheduling (`core/model`, `core/scheduling`)**: Pure Kotlin models (`Habit`, `HabitSchedule`, `TimeWindow`, `HabitOccurrence`, `HabitCompletion`, `StreakBreak`, `HabitReminder`, `WidgetConfig`), injectable `TimeProvider`, `ScheduleEvaluator`, and `StreakEngine`. Completely decoupled from Android Views, Compose, and Room.
2. **Persistence & Repository (`core/database`, `data`)**: Room entities, `@Upsert` DAOs, type converters, `KairoDatabase`, `HabitRepository` (single source of truth enforcing transactional consistency and `Mutex`-guarded toggles), and `SettingsRepository`.
3. **Platform Services (`core/widgets`, `core/notifications`, `core/backup`)**: Glance widget provider and actions, alarm/notification/full-screen call orchestration, and JSON/AES-GCM/CSV backup engine.
4. **Presentation (`core/designsystem`, `feature/*`, `navigation`)**: Custom design tokens (`KairoColors`, `KairoTypography`, `KairoSpacing`, `KairoMotion`) and Compose feature screens reading reactive `Flow` streams from the repository.

---

## 3. Scheduling and Streak Engine

### Time Abstraction

All time-dependent logic accepts an injected `TimeProvider` (`instant()`, `zoneId()`, `localDate()`). Unit tests substitute fixed or mutable clocks so timezone shifts, DST transitions, leap years, midnight rollovers, and partial weeks can be tested deterministically.

### `ScheduleEvaluator`

- **Versioned schedules**: Each habit retains a list of `HabitSchedule` records (`effectiveFrom`, `effectiveUntil`, `scheduleVersion`). Queries resolve the active version for any historical `LocalDate` via `scheduleForDate(...)`, preventing edits today from corrupting historical expectations.
- **Frequency rules**:
  - `DAILY`: scheduled every day within `[startDate, endDate]`.
  - `SELECTED_WEEKDAYS`: scheduled when `date.dayOfWeek in selectedWeekdays`.
  - `EVERY_X_DAYS`: scheduled when `ChronoUnit.DAYS.between(anchor, date) >= 0` and `(days % intervalDays == 0)`.
  - `CUSTOM`: supports 1-week (`selectedWeekdays`) or 2-week alternating (`selectedWeekdays` / `secondWeekdays`) weekday patterns aligned to `weekStartDay`.
  - `WEEKLY_TARGET`: period-based schedule across each calendar week bounded by `weekStartDay`.
- **Time windows**:
  - Each `TimeWindow` defines `startTime`, `endTime`, `strictMode`, and `enabled`.
  - Overnight windows are detected via `!endTime.isAfter(startTime)` (spanning `[date + startTime, date.plusDays(1) + endTime)`).
  - Multiple windows on the same occurrence act as alternative permitted intervals unless `strictMode` is disabled (`Reminder-only`), in which case the whole habit day remains open for completion.
- **Reactive boundary prediction**: `nextBoundaryAfter(...)` computes the earliest future window open, window close, or midnight transition across active habits so `KairoAlarmScheduler` schedules only the next relevant boundary alarm instead of polling every minute, while `MainActivity` refreshes UI clock ticks across active window transitions.

### `StreakEngine`

- Derives current streak, longest streak, completion count, missed count, restored count, 14-day consistency (`consistency14d`), active window close time (`activeWindowClosesAtMillis`), active expected/actual progress (`activeExpectedCount`, `activeActualCount`), and completion percentage from scheduled periods, stored/computed occurrences, completions, pause periods, and explicit excuses.
- **Non-destructive weekly targets**: For `WEEKLY_TARGET`, completions accumulate across the week. Individual uncompleted days while the week is open or already satisfied remain `UPCOMING` rather than `MISSED`. A `StreakBreak` is recorded only when the entire weekly window expires below `weeklyTarget`.
- **Historical Restoration (`previewRestoration` / restore flow)**: Evaluates missed/failed periods, calculates the streak delta if restored, creates a restoration completion (`CompletionSource.MANUAL_CORRECTION`), flips the occurrence status to `RESTORED` while retaining `wasOriginallyMissed = true`, marks matching `StreakBreak` records `restored = true`, and writes an `AuditEvent`.

---

## 4. Database Schema and Transactions

`KairoDatabase` runs SQLite in Write-Ahead Logging (`WAL`) mode with `PRAGMA foreign_keys=ON;` enabled on open and exported Room JSON schemas stored under `app/schemas/app.kairo.core.database.KairoDatabase/`.

### Tables (Database Version 3)

1. `habits`: Core metadata (`id`, `name`, `description`, `iconName`, `colorHex`, `category`, `notes`, `cue`, `closeReminderMinutes`, `createdAt`, `startDate`, `endDate`, `status`, `sortOrder`, `timezoneMode`, `timezoneId`, timestamps).
2. `schedules`: Versioned schedule rows linked by `habitId` (`ON DELETE CASCADE`).
3. `time_windows`: Daily/overnight windows (`startTime`, `endTime`, `strictMode`, `enabled`).
4. `pause_periods`: Open-ended or bounded pause ranges (`startDate`, `endDate`, `reason`).
5. `occurrences`: Indexed `(habitId, localDate)` occurrence records (`UPCOMING`, `AVAILABLE`, `COMPLETED`, `MISSED`, `RESTORED`, `EXCUSED`, `PAUSED`).
6. `completions`: Completion events recording `completedAt`, `localDate`, `completionSource` (`WIDGET`, `APPLICATION`, `NOTIFICATION`, `MANUAL_CORRECTION`), `note`, `moodTag`, and `restored`/`restoredAt` metadata.
7. `streak_breaks`: Recorded failures (`periodKey`, `periodDate`, `breakTimestamp`, `reason`, `targetCount`, `actualCount`, `restored`, `restoredAt`).
8. `reminders`: Per-habit reminder rules (`reminderTime`, `reminderDaysMask`, `enabled`, `customTitle`, `customMessage`, `soundEnabled`, `vibrationEnabled`, `ongoingEnabled`, `callEnabled`).
9. `widget_configs`: Independent styling, `widgetMode` (`SINGLE_HABIT`, `SMART_FOCUS`), and optional habit association (`habitId` nullable with `ON DELETE SET NULL`) keyed by `androidWidgetId`.
10. `audit_events`: Append-only timeline of creations, edits, toggles, misses, restores, schedule changes, pauses, archives, deletes, and backup imports/exports.

### Critical Safeguards

- **`@Upsert` everywhere**: `KairoDao` avoids `OnConflictStrategy.REPLACE`, because SQLite implements `REPLACE` on conflict as `DELETE` + `INSERT`, which fires `ON DELETE CASCADE` and would silently wipe child schedules, windows, completions, and widget bindings on habit updates.
- **Forward migrations**: `MIGRATION_1_2` adds `reminders.callEnabled`; `MIGRATION_2_3` adds `habits.cue`, `habits.closeReminderMinutes`, `completions.note`, `completions.moodTag`, and `widget_configs.widgetMode` without dropping user data.
- **Atomic operations**: `HabitRepository` serializes completion toggles with a Kotlin `Mutex` wrapped around `database.withTransaction { ... }` to prevent duplicate completions or race conditions from rapid widget double-taps or concurrent notification actions.

---

## 5. Reactive Jetpack Glance Widget Architecture

`KairoGlanceWidget` fixes a subtle Jetpack Glance lifecycle pitfall:

1. **Inside-composition Flow observation & Auto Focus mode**: In `provideGlance`, an initial snapshot is fetched on `Dispatchers.IO`, and `HabitRepository.observeWidgetRenderState(appWidgetId)` is collected inside `provideContent { ... }` via `collectAsState(initial = initialState)`. Because active Glance sessions keep composition alive across state updates, collecting inside `provideContent` guarantees instant UI updates after widget taps, undos, in-app toggles, edits, or restorations. `WidgetMode.SMART_FOCUS` dynamically resolves the next prioritized open habit without mutating `widget_configs.habitId` (`null` foreign key), rotating across active widgets when `KairoWidgetUpdater.updateAllWidgets` runs on mutations.
2. **Direct action binding**: `ToggleHabitCompletionAction` receives `PARAM_HABIT_ID` and `PARAM_WIDGET_ID`, calls `repo.toggleCompletionFromWidget(habitId)`, stamps `KairoWidgetKeys.STATE_VERSION` into `PreferencesGlanceStateDefinition` (or sets a transient 4-second `FEEDBACK_MSG` when blocked by a strict time window), and triggers global widget updates.
3. **Consistent iconography & units**: Uncompleted completable states display an open ring (`ic_status_open_ring.xml`) instead of a checkmark; completed states switch to a filled checkmark (`ic_status_check.xml`). Compact 2x1 widgets route taps on the entire tile directly to `ToggleHabitCompletionAction`, while `WidgetRenderState` formats `Xw` for weekly targets vs `Xd` for daily/interval schedules.
4. **Configuration and Pinning**: `WidgetConfigActivity` stores per-widget configuration for `appWidgetId`. In-app pinning via `WidgetStudioScreen` writes a serialized preset (including `widgetMode`) into `SettingsRepository` (`PendingPinWidgetDraft`) and passes a `PendingIntent` to `PinWidgetSuccessReceiver` (with a fallback read inside `WidgetConfigActivity` if the launcher opens the configuration activity directly).

---

## 6. Local Notifications, Alarms, and Call Alerts

- **Scheduling (`KairoAlarmScheduler`)**:
  - Schedules next reminder trigger instants and `nextCloseNudgeTriggerInstant` pre-close alarms (`EXTRA_IS_CLOSE_NUDGE`) up to 21 days ahead per enabled reminder/habit, tracking active request keys in `SharedPreferences` so stale alarms are canceled cleanly when habits change.
  - Schedules a single earliest boundary alarm (`BoundaryAlarmReceiver`) for midnight or the next window open/close transition.
  - Enqueues a 12-hour `PeriodicWorkRequest` (`BoundaryReconciliationWorker`) as a resilient WorkManager backstop.
  - Checks `AlarmManager.canScheduleExactAlarms()` on Android 12+ and degrades gracefully to `AlarmManagerCompat.setAndAllowWhileIdle` without crashing when exact alarm access is unavailable.
- **System lifecycle resilience (`BootAndTimeReceiver`)**: Listens for `BOOT_COMPLETED`, `MY_PACKAGE_REPLACED`, `TIME_SET`, and `TIMEZONE_CHANGED` to reconcile missed windows, reschedule alarms, refresh notifications, and update widgets.
- **Action validation & Habit Call Alerts (`HabitCallActivity` & `KairoNotificationHelper`)**:
  - `KairoNotificationHelper` hides premature `Complete` actions before strict windows open; `NotificationActionReceiver` calls `showBlockedCompletionNotice` if a strict window rejects a late notification tap instead of failing silently.
  - Reminders with `callEnabled = true` dispatch on `CHANNEL_CALL` (`IMPORTANCE_HIGH`, `RingtoneManager.TYPE_RINGTONE` audio attributes) using `NotificationCompat.CallStyle.forIncomingCall(...)` with a `PendingIntent` full-screen intent targeting `HabitCallActivity`.
  - `HabitCallActivity` enables lockscreen presentation (`setShowWhenLocked(true)`, `setTurnScreenOn(true)`), loops the device's default offline ringtone and vibration pattern, runs a 45-second timeout, observes the habit's live `Flow` (self-closing immediately if completed from a widget or notification banner), displays the habit cue and closing countdown, supports `launchTestCall` (`EXTRA_IS_PREVIEW`) for instant previews, and routes **Complete**, quick **5m** snooze, or configured **Decline/Snooze** cleanly before dismissing notifications and canceling pending snoozes.

---

## 7. Design System

Defined centrally under `core/designsystem`:

- **Palette (`KairoTokens.kt`)**: Editorial Dark default (`#101311` background, `#181D19` / `#222923` surfaces, `#F3F1E8` / `#A5ADA1` text, `#C7E86A` primary accent, `#F19A75` secondary accent) and complementary Light palette (`#F6F3EB` background, `#FFFFFF` / `#EEECE3` surfaces, `#252A23` / `#74796F` text, `#567A34` accent). `KairoSwatchUtils.adaptForSurface` dynamically adapts bright pastel habit swatches onto Light surfaces for readable contrast.
- **Icons & Typography (`KairoIcons.kt`, `KairoTypography.kt`)**: Custom geometric vector iconography (`KairoIcons.Settings` hex/cog, `KairoIcons.Snooze` alarm bell, etc.) paired with locally bundled `Inter-Regular.otf` and `Inter-SemiBold.otf` (`app/src/main/res/font/`) and OpenType tabular figures (`fontFeatureSettings = "tnum"`) on numeric counters, streak labels, and statistics.
- **Layout & Motion**: Hairline dividers (`0.5.dp`) and generous whitespace replace dense nested bordered cards; `KairoMotion` shortens durations to `0 ms` when system animator scaling or the user's `Reduce motion` override is active.

---

## 8. Backup Security, Local Sharing, and Manifest Privacy

- **JSON Envelope (`KairoBackupEnvelope`)**: Captures preferences, all habits (including `cue` and `closeReminderMinutes`), versioned schedules, time windows, pause periods, occurrences, completions (including `note` and `moodTag`), streak breaks, reminders (`callEnabled`), widget configurations (`widgetMode` and custom styling with backward-compatible DTO defaults), and audit events.
- **Optional Encryption (`KairoBackupManager`)**:
  - Key derivation: `PBKDF2WithHmacSHA256`, 120,000 iterations, 256-bit AES key, random 16-byte `SecureRandom` salt.
  - Cipher: `AES/GCM/NoPadding`, random 12-byte IV, 128-bit authentication tag. Tampered ciphertexts or wrong passwords throw `AEADBadTagException` and abort without touching database state.
- **Offline Sharing & Privacy**: `InsightsScreen` renders offline PNG insight summary cards saved into cache and shared via `androidx.core.content.FileProvider` (`res/xml/file_paths.xml`). `AndroidManifest.xml` declares only `POST_NOTIFICATIONS`, `RECEIVE_BOOT_COMPLETED`, `SCHEDULE_EXACT_ALARM`, `USE_FULL_SCREEN_INTENT`, and `VIBRATE`. `INTERNET` is never declared or merged from any transitive library.
