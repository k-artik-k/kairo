# Kairo

Kairo is a 100% offline, widget-first native Android habit tracker built in Kotlin with Jetpack Compose, Jetpack Glance, Room, Preferences DataStore, AlarmManager, WorkManager, and Storage Access Framework.

Its primary interaction surface is the Android home screen widget. Completing or undoing a habit, updating streaks, persisting to SQLite, and synchronizing every widget instance happen directly from the home screen without launching the main application.

## Core Capabilities

- **Widget-first home screen experience (Jetpack Glance)**:
  - Add independent home-screen widgets per habit, including multiple widgets for the same habit with different visual presets.
  - Responsive layouts for Compact horizontal, Small square, Medium horizontal, and Large sizes.
  - Direct single-tap completion and tap-again undo directly on every widget size, including compact widgets.
  - Clear visual states (`Ready`, `Done`, `Upcoming`, `Missed`, `Paused`, `Excused`) using both open-ring / filled-checkmark icons and text labels.
  - Per-widget styling with 7 presets (`Lime`, `Tangerine`, `Forest`, `Monochrome`, `Coral`, `Citrus`, `Custom`), custom colors, 4 corner shapes (`Pill`, `Soft Card`, `Squircle`, `Editorial`), completed appearance modes, and toggleable icon/streak/status visibility.
  - In-app Widget Studio with live preview across all four sizes and system widget pinning where supported by the launcher.

- **Guided 4-step habit creation and flexible scheduling**:
  - Dedicated 4-step creation flow (`Identity` -> `Schedule` -> `Windows` -> `Reminders`) prevents accidental early saves; editing an existing habit allows direct tab jumping.
  - Five schedule types: `Daily`, `Selected Weekdays`, `Weekly Target`, `Every X Days`, and `Custom` (single-week or alternating 2-week patterns).
  - Weekly target habits evaluate periods across configurable week boundaries (Monday default) and break streaks only when the period finishes short of the target.
  - Schedule edits create versioned schedules (`effectiveFrom`, `effectiveUntil`, `scheduleVersion`) so past history is never rewritten silently.

- **Time windows and timezone correctness**:
  - Anytime completion or single/multiple time windows per day, including overnight spans (for example `22:00` to `02:00`).
  - Choice between `Strict` mode (completion permitted only inside active windows) and `Reminder-only` mode.
  - Timezone modes (`Follow System` or `Fixed`) backed by `java.time` and local dates.

- **Derived streak engine and historical recovery**:
  - Computes current streak, longest streak, completion count, missed count, restored count, and completion rate from actual schedules and occurrences rather than bare integer counters.
  - Records every streak break with expected count, actual count, timestamp, and reason.
  - **Restore Completion** previews the exact streak effect before confirmation, converts a missed occurrence to `RESTORED`, preserves `wasOriginallyMissed`, and updates all metrics and widgets transactionally.
  - Supports open-ended or date-range pauses, individual excused occurrences, and manual historical corrections.

- **Offline notifications and Habit Call alerts**:
  - Multiple configurable reminders per habit with custom days, title, message, sound, vibration, snooze duration, and optional ongoing notification banner.
  - Direct `Mark Complete`, `Snooze`, and `Open` notification actions executed without opening the main UI.
  - Optional **"Make a call"** toggle per reminder that triggers a full-screen incoming call screen (`HabitCallActivity`) with offline ringtone playback, vibration, lockscreen presentation, `Complete` (answer) and `Snooze` (decline) actions, 45-second timeout, and automatic dismissal if completed via a widget.
  - Exact-alarm permission inspection with automatic inexact fallback plus boot, update, time-change, and timezone-change rescheduling.

- **Management, analytics, and encrypted local backup**:
  - Four primary app destinations (`Today`, `Habits`, `Insights`, `History`) plus `Habit Details`, `Widget Studio`, and `Settings`.
  - Complete dark (default), light, and system themes using locally bundled Inter font files (`Inter-Regular.otf`, `Inter-SemiBold.otf`) with tabular figures (`tnum`).
  - Export and restore local backups via Storage Access Framework in plain JSON or password-protected `PBKDF2WithHmacSHA256` + `AES/GCM/NoPadding` encrypted JSON (`Merge` or `Replace` modes with pre-import summary preview), plus CSV analytics export.

## Privacy and Offline Guarantee

- Zero `INTERNET` permission in the merged Android manifest.
- `android:allowBackup="false"` and restrictive backup/data extraction XML rules block automatic cloud backup.
- No network clients, analytics SDKs, crash reporters, ads, cloud databases, login flows, or remote fonts/images.
- All scheduling, call ringtones, backups, and analytics operate identically in Airplane Mode.

## Project Structure

```text
app/src/main/java/app/kairo/
|-- KairoApp.kt                  # Navigation host and top-level scaffold
|-- KairoApplication.kt          # Application initialization, channels, Boot/reconcile setup
|-- MainActivity.kt              # Single-activity entry point and notification deep-link routing
|-- di/KairoAppContainer.kt      # Manual dependency container
|-- navigation/KairoNavRoutes.kt # Type-safe navigation destinations
|-- core/
|   |-- backup/                  # KairoBackupManager (JSON, AES-GCM encryption, CSV export)
|   |-- database/                # Room database (v2), entities, mappers, @Upsert DAOs, migrations
|   |-- designsystem/            # Palette tokens, Inter typography, spacing, custom icons
|   |-- model/                   # Domain models, enums, WeekdayMask
|   |-- notifications/           # Alarm scheduler, WorkManager worker, receivers, HabitCallActivity
|   |-- scheduling/              # TimeProvider, ScheduleEvaluator, StreakEngine
|   +-- widgets/                 # KairoGlanceWidget, ToggleHabitCompletionAction, WidgetConfigActivity
|-- data/
|   |-- HabitRepository.kt       # Transactional repository, Mutex guards, live widget/UI Flows
|   +-- SettingsRepository.kt    # DataStore-backed preferences
+-- feature/
    |-- common/                  # Shared components (HabitCheckControl, pickers, formatters)
    |-- today/                   # Today dashboard
    |-- habits/                  # Habit library and 4-step HabitEditorScreen
    |-- habitdetails/            # Per-habit stats, calendar, break history, controls
    |-- insights/                # Database-derived charts and habit comparisons
    |-- history/                 # Monthly calendar, historical restore/correction/break view
    |-- settings/                # Theme, permissions, backups, CSV export
    +-- widgetstudio/            # In-app widget previewer and launcher pinning flow
```

## Requirements and Build Commands

- Android Studio / JDK 17+ (tested with Android Studio JBR / JDK 25)
- Gradle wrapper (`./gradlew` on macOS/Linux, `.\gradlew.bat` on Windows PowerShell)
- Android `compileSdk = 37`, `targetSdk = 37`, `minSdk = 26`

Run unit tests (scheduling, streaks, Room transactions & migrations, Glance widget actions, notifications, Compose UI):

```powershell
.\gradlew.bat :app:testDebugUnitTest --no-daemon
```

Run Android Lint:

```powershell
.\gradlew.bat :app:lintDebug --no-daemon
```

Build debug APK, release APK (R8 minified + resource shrunk), and release App Bundle:

```powershell
.\gradlew.bat :app:assembleDebug :app:assembleRelease :app:bundleRelease --no-daemon
```

## Documentation

- [User Manual](./USERMANUAL.md): End-to-end guide for widgets, habit creation, time windows, Habit Call alerts, streak recovery, backups, and Android permissions.
- [Architecture Guide](./ARCHITECTURE.md): Internal architecture, Room schema and migrations, scheduling math, reactive Glance pipeline, notification/alarm design, and cryptography specification.
