# Kairo User Manual

Welcome to **Kairo**, a completely offline Android habit tracker built around home-screen widgets.

You do not need an account, an internet connection, or cloud sync. Every habit, streak, alarm, widget preset, and backup stays on your device.

---

## 1. Quick Start

1. Open **Kairo**.
2. Tap the **+** button on **Today** or **Habits** to create your first habit.
3. Step through the 4 creation tabs (**Identity**, **Schedule**, **Windows**, **Reminders**) and tap **Create Habit**.
4. Add a **Kairo** widget to your Android home screen from your launcher's widget picker (or use **Widget Studio** inside the app to design and pin one).
5. Tap the widget directly whenever you finish your habit. Tap it again if you want to undo.

---

## 2. Permissions and System Settings

Open **Settings** from the gear icon on **Today** to manage appearance, scheduling defaults, permissions, and backups:

- **Theme**: Choose **Dark** (default), **Light**, or **Follow System**.
- **Reduce motion**: Minimizes UI transitions independently of system accessibility settings.
- **Week starts**: Sets the default first day of the week (Monday by default) used for weekly target habits and calendars.
- **Snooze**: Sets the default snooze interval (10, 15, 30, or 60 minutes) used by notification actions and Habit Call alerts.
- **Permissions**:
  - **Notifications** (`POST_NOTIFICATIONS`, Android 13+): Required for reminder notifications and call alerts. If denied, reminders cannot post banners, though widgets and in-app tracking continue to work normally.
  - **Exact alarms** (`SCHEDULE_EXACT_ALARM`, Android 12+): Allows reminders and window-expiration updates to fire on time. If disabled, Kairo automatically falls back to Android's battery-aware inexact alarms (`Fallback`), meaning reminders and boundary transitions may arrive slightly later than scheduled.
  - **Habit call screen** (`USE_FULL_SCREEN_INTENT`, Android 14+): Required by Android to pop open the full-screen incoming Habit Call screen automatically while your phone is locked or asleep. If disabled (`Banner only`), a **"Make a call"** reminder arrives as a high-priority CallStyle notification banner instead of auto-opening full screen.

---

## 3. Creating and Editing Habits

### Guided 4-Step Habit Creator

When creating a new habit, Kairo walks through four sections in order so you never save an incomplete habit by mistake:

1. **Identity**
   - **Name** (required)
   - **Description** and **Notes** (optional)
   - **Category** (preset or custom text)
   - **Icon** (custom vector icon set)
   - **Color** (curated swatch palette)

2. **Schedule**
   - **Daily**: Expected every active day.
   - **Selected Weekdays**: Choose any combination from Monday through Sunday.
   - **Weekly Target**: Complete a target number of times per week (for example 2x or 3x per week) on any days you choose. Uncompleted days inside an active or already-satisfied week never break your streak early; the streak breaks only if the week closes below target.
   - **Every X Days**: Repeating interval (for example every 2, 3, or 5 days) anchored to your start date or schedule effective date.
   - **Custom**: Single-week pattern or alternating 2-week cycle with independent weekday sets (`Week A` / `Week B`).
   - **Start date** and optional **End date**.
   - **Timezone mode**: `Follow System` adapts automatically when you travel; `Fixed` keeps the habit locked to the timezone captured when configured.

3. **Windows**
   - Leave empty for **Anytime** completion across the whole habit day.
   - Add one or more **Time Windows** (start and end time). Overnight windows (for example `22:00` to `02:00`) are supported automatically.
   - When multiple windows are added for one occurrence, they act as alternative permitted slots. Missing an earlier slot does not mark the habit missed while a later window on that occurrence remains upcoming or open.
   - **Strict window**: Enabled by default whenever you add a window. Completion is blocked outside configured windows. Turn strict mode off (`Reminder-only`) if you want window boundaries tracked without blocking early or late check-offs.

4. **Reminders**
   - Add one or more reminders at chosen local times.
   - Limit each reminder to specific weekdays or let it follow scheduled days.
   - Customize notification title and message, or toggle **Sound**, **Vibration**, and **Ongoing** (persistent notification badge while today's occurrence remains open).
   - Enable **Make a call** to present the reminder as an incoming call alert instead of a standard notification card.

Tap **Next** to advance through steps 1 to 3, and **Create Habit** on step 4. When editing an existing habit later, all four section tabs are directly selectable and **Save** applies your edits immediately without discarding historical records. Schedule edits create a new schedule version effective from today forward so past completion rates remain accurate.

---

## 4. Home Screen Widgets

The Android home-screen widget is designed to be your everyday control surface.

### Visual States and Check Control

- **Ready (Available)**: Shows an open ring next to or inside the completion control along with the habit name, icon, and current streak. Tap once to complete.
- **Done (Completed)**: Shows a filled checkmark icon (`Done` / `Done, tap to undo`) and updates the current streak immediately. Tap again to undo.
- **Upcoming**: Shown before a strict time window opens (`Upcoming`).
- **Missed / Paused / Excused**: Reflects non-completable states clearly with distinct icons and labels rather than relying on color alone.

### Sizes

Resize any Kairo widget on your launcher to switch layouts automatically:

- **Compact horizontal**: Minimal bar with habit name, streak pill (`Xd`), and a whole-widget tap-to-complete / tap-to-undo interaction.
- **Small square**: Focused square tile with icon, status/check button, title, and compact streak badge.
- **Medium horizontal**: Full row layout with icon badge, title, status label, `X day streak`, and completion button.
- **Large**: Expanded dashboard tile showing larger icon, full streak readout, status label, and wide action bar (`Complete` / `Done, tap to undo`).

Widgets intentionally omit next scheduled times and weekly progress summaries so the home screen stays fast and uncluttered; open Kairo for full schedule details.

### Independent Customization

Every placed widget stores its own configuration bound to its Android `appWidgetId`. You can place two widgets for the same habit side by side with completely different themes:

- **7 Theme Presets**: `Lime`, `Tangerine`, `Forest`, `Monochrome`, `Coral`, `Citrus`, and `Custom`.
- **Custom Colors**: Override background, accent, and text colors individually.
- **4 Shapes**: `Pill`, `Soft Card`, `Squircle`, and `Editorial`.
- **Completed Style**: `Vibrant Fill`, `Check Badge`, or `Accent Ring`.
- **Visibility Switches**: Show or hide habit icon, streak count, and status label.

Deleting a widget from your home screen removes only that widget configuration. Your habit and completion history remain intact.

### Adding Widgets

1. **From your Launcher**: Long-press your home screen -> Widgets -> **Kairo** -> drag onto the home screen. `WidgetConfigActivity` opens automatically so you can choose the habit, customize the look, preview it live, and confirm.
2. **From Widget Studio**: Open **Widget Studio** inside Kairo (from **Habits**, **Habit Details**, or **Today**), pick a habit, customize appearance across Compact / Small / Medium / Large previews, and tap **Pin to Home Screen**. If your device launcher does not support programmatic pinning, add the widget from the launcher widget picker instead.

---

## 5. Notifications and Habit Call Alerts

### Standard Reminder Notifications

Each notification includes three direct actions:

- **Complete**: Marks today's occurrence complete in Room and updates all matching widgets without opening Kairo.
- **Snooze**: Dismisses the current banner and reschedules the reminder after your configured snooze duration.
- **Open**: Opens the habit's detail screen.

If **Ongoing** is enabled on a reminder, the notification stays visible until that occurrence is completed, snoozed, or expires.

### Habit Call Alerts ("Make a call")

When **Make a call** is turned on for a reminder:

1. At reminder time, Kairo posts a high-priority incoming-call notification (`CallStyle`) and launches `HabitCallActivity` over the lock screen when full-screen intent permission is granted.
2. Your device plays its default offline ringtone and vibrates until answered, declined, completed elsewhere (for example from a home-screen widget), or timed out after 45 seconds.
3. Tap **Complete** (green answer button) to record the completion and dismiss the call, or **Snooze** (decline button) to postpone the alert.

Note: On Android 14 and newer, if the **Habit call screen** permission in **Settings -> Schedule & Alerts** shows `Banner only`, Android prevents third-party apps from popping open over other apps automatically. Grant that permission on the system settings page if you want full-screen lockscreen popups.

---

## 6. App Screens and Daily Workflow

### Today

- Displays today's date, overall daily completion ratio, active habit counts, and a `+` quick-add button.
- Habits are grouped cleanly into actionable lists (available now, upcoming, completed, missed, paused/other) with hairline dividers.
- Tap the open ring / filled checkmark button on any row to toggle completion directly, or tap the row to open **Habit Details**.

### Habits

- Browse and search all habits with filters for **Active**, **Paused**, and **Archived**.
- Adjust order, open **Widget Studio** for a habit, **Duplicate**, **Pause**, **Resume**, **Archive** (keeps all historical occurrences and streaks), **Restore** from archive, or **Delete permanently** (with confirmation warning that all linked history will be removed).

### Habit Details

- Inspect current streak, longest streak, total completions, missed count, restored count, and overall completion percentage.
- Review configured schedule rules, active time windows, reminders, widget assignments, and per-habit calendar.
- Mark today complete/undone, pause for custom dates or indefinitely, archive, edit, or delete.

### History, Streak Recovery, Pause, and Excuse

- Navigate month by month across your full habit timeline and filter by a specific habit or inspect all habits together.
- Select any day to inspect each scheduled habit's status (`Completed`, `Missed`, `Restored`, `Excused`, `Paused`, `Upcoming`, `Available`) and completion source (`Widget`, `Application`, `Notification`, `Manual correction`).
- **Restore Completion**: If you completed a habit on a missed past day (or missed weekly target) and forgot to tap your widget, select that date and choose **Restore**. Kairo calculates and previews the exact streak impact before you confirm, converts the occurrence to `RESTORED`, preserves `wasOriginallyMissed`, updates streak break records, and refreshes every widget.
- **Manual Correction / Undo Correction**: Add or revert historical completions on past dates.
- **Excuse Occurrence**: Exempt an unexpected day (for example illness or travel) so it neither increments completions nor breaks your streak.
- **Streak Break History**: View every recorded streak break with target count, actual count, date/time, reason, and whether a manual restoration resolved it.

### Insights

- View statistics calculated directly from your local Room database: overall completion rate, active/longest streaks, total completions, successful weeks, missed occurrences, weekday performance bars, multi-week trends, and per-habit comparisons.
- Filter by date range (`7D`, `30D`, `90D`, `All`). When insufficient data exists, Insights displays clean empty states rather than fabricated numbers.

---

## 7. Local Backup, Restore, and CSV Export

All backup operations use Android's Storage Access Framework so you control exactly where files are written (on-device folders, SD card, USB drive, etc.).

### Export JSON Backup

1. Go to **Settings -> Data -> Export Backup**.
2. Optionally enter a **password**.
   - With a password, the payload is encrypted locally with 256-bit `AES/GCM/NoPadding` using a `PBKDF2WithHmacSHA256` derived key (120,000 iterations, random 16-byte salt, random 12-byte IV).
   - Without a password, Kairo writes an unencrypted structured JSON envelope.
3. Choose the destination file in the Android file picker.

### Import / Restore Backup

1. Go to **Settings -> Data -> Import Backup** and pick a `.json` backup file.
2. Kairo validates the format version and habit structure first. If encrypted, enter your password to decrypt.
3. Inspect the **Backup Preview** (habit count, schedules, completions, missed, restored, breaks, reminders, and date span).
4. Choose how to restore:
   - **Merge**: Keeps existing habits and occurrences while adding missing historical records without duplicates.
   - **Replace**: Clears existing local data cleanly inside a database transaction and restores the backup contents and app preferences.

### Export CSV Statistics

Tap **Settings -> Data -> Export CSV** to save a per-habit, per-occurrence spreadsheet containing habit IDs, names, categories, occurrence dates, statuses, expected vs actual counts, completion sources, streaks, and completion rates.
