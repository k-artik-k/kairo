package app.kairo.feature.habits

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import app.kairo.core.designsystem.HabitIcons
import app.kairo.core.designsystem.HabitSwatchPalette
import app.kairo.core.designsystem.KairoButtonStyles
import app.kairo.core.designsystem.KairoCornerRadius
import app.kairo.core.designsystem.KairoIcons
import app.kairo.core.designsystem.KairoSpacing
import app.kairo.core.designsystem.KairoTheme
import app.kairo.core.model.FrequencyType
import app.kairo.core.model.HabitBundle
import app.kairo.core.model.TimezoneMode
import app.kairo.core.notifications.KairoAlarmScheduler
import app.kairo.core.notifications.KairoNotificationHelper
import app.kairo.data.HabitDraft
import app.kairo.data.ReminderDraft
import app.kairo.data.TimeWindowDraft
import app.kairo.feature.common.KairoDatePickerDialog
import app.kairo.feature.common.KairoFilterPill
import app.kairo.feature.common.KairoFormatters
import app.kairo.feature.common.KairoTimePickerDialog
import app.kairo.feature.common.KairoTopBar
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

private enum class EditorStep(val title: String) {
    IDENTITY("Identity"),
    SCHEDULE("Schedule"),
    WINDOWS("Windows"),
    REMINDERS("Reminders")
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HabitEditorScreen(
    existingBundle: HabitBundle?,
    presetKey: String?,
    defaultWeekStartDay: DayOfWeek,
    defaultSnoozeMinutes: Int,
    today: LocalDate,
    onBack: () -> Unit,
    onSave: (HabitDraft) -> Unit
) {
    val colors = KairoTheme.colors
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val isEditing = existingBundle != null

    val initialSchedule = existingBundle?.schedules?.maxByOrNull { it.scheduleVersion }
    val steps = EditorStep.entries
    var stepIndex by remember { mutableIntStateOf(0) }
    val activeStep = steps[stepIndex]

    var name by remember {
        mutableStateOf(
            existingBundle?.habit?.name ?: when (presetKey) {
                "gym" -> "Gym"
                "reading" -> "Reading"
                "meditation" -> "Meditation"
                else -> ""
            }
        )
    }
    var description by remember { mutableStateOf(existingBundle?.habit?.description.orEmpty()) }
    var cue by remember {
        mutableStateOf(
            existingBundle?.habit?.cue ?: when (presetKey) {
                "gym" -> "Right after waking up"
                "reading" -> "Before sleep"
                "meditation" -> "After morning tea"
                else -> ""
            }
        )
    }
    var iconName by remember {
        mutableStateOf(
            existingBundle?.habit?.iconName ?: when (presetKey) {
                "gym" -> "dumbbell"
                "reading" -> "book"
                "meditation" -> "lotus"
                else -> "dumbbell"
            }
        )
    }
    var colorHex by remember {
        mutableLongStateOf(existingBundle?.habit?.colorHex ?: HabitSwatchPalette.first())
    }
    var category by remember {
        mutableStateOf(
            existingBundle?.habit?.category ?: when (presetKey) {
                "gym" -> "Fitness"
                "reading" -> "Focus"
                "meditation" -> "Mind"
                else -> "Health"
            }
        )
    }
    var notes by remember { mutableStateOf(existingBundle?.habit?.notes.orEmpty()) }

    var frequencyType by remember {
        mutableStateOf(
            initialSchedule?.frequencyType ?: when (presetKey) {
                "meditation" -> FrequencyType.WEEKLY_TARGET
                else -> FrequencyType.DAILY
            }
        )
    }
    var selectedWeekdays by remember {
        mutableStateOf(initialSchedule?.selectedWeekdays ?: DayOfWeek.entries.toSet())
    }
    var secondWeekdays by remember {
        mutableStateOf(initialSchedule?.secondWeekdays ?: setOf(DayOfWeek.TUESDAY, DayOfWeek.THURSDAY))
    }
    var cycleWeeks by remember { mutableIntStateOf(initialSchedule?.cycleWeeks ?: 1) }
    var weeklyTarget by remember { mutableIntStateOf(initialSchedule?.weeklyTarget ?: 3) }
    var intervalDays by remember { mutableIntStateOf(initialSchedule?.intervalDays ?: 2) }
    var dailyTargetCount by remember { mutableIntStateOf(initialSchedule?.dailyTargetCount ?: 1) }
    var weekStartDay by remember { mutableStateOf(initialSchedule?.weekStartDay ?: defaultWeekStartDay) }
    var startDate by remember { mutableStateOf(existingBundle?.habit?.startDate ?: today) }
    var hasEndDate by remember { mutableStateOf(existingBundle?.habit?.endDate != null) }
    var endDate by remember { mutableStateOf(existingBundle?.habit?.endDate ?: today.plusMonths(3)) }
    var timezoneMode by remember { mutableStateOf(existingBundle?.habit?.timezoneMode ?: TimezoneMode.FOLLOW_SYSTEM) }

    var timeWindows by remember {
        mutableStateOf(
            existingBundle?.timeWindows?.map {
                TimeWindowDraft(it.id, it.startTime, it.endTime, it.strictMode, it.enabled)
            } ?: when (presetKey) {
                "gym" -> listOf(TimeWindowDraft(startTime = LocalTime.of(4, 0), endTime = LocalTime.of(7, 0), strictMode = true))
                "reading" -> listOf(TimeWindowDraft(startTime = LocalTime.of(20, 0), endTime = LocalTime.of(23, 0), strictMode = true))
                else -> emptyList()
            }
        )
    }
    var closeReminderMinutes by remember {
        mutableIntStateOf(existingBundle?.habit?.closeReminderMinutes ?: 0)
    }

    var reminders by remember {
        mutableStateOf(
            existingBundle?.reminders?.map {
                ReminderDraft(
                    id = it.id,
                    reminderTime = it.reminderTime,
                    reminderDays = it.reminderDays,
                    enabled = it.enabled,
                    customTitle = it.customTitle,
                    customMessage = it.customMessage,
                    soundEnabled = it.soundEnabled,
                    vibrationEnabled = it.vibrationEnabled,
                    ongoingUntilCompleted = it.ongoingUntilCompleted,
                    snoozeDurationMinutes = it.snoozeDurationMinutes,
                    callEnabled = it.callEnabled
                )
            } ?: when (presetKey) {
                "gym" -> listOf(ReminderDraft(reminderTime = LocalTime.of(5, 30), snoozeDurationMinutes = defaultSnoozeMinutes))
                else -> emptyList()
            }
        )
    }

    var nameError by remember { mutableStateOf<String?>(null) }
    var pickingStartDate by remember { mutableStateOf(false) }
    var pickingEndDate by remember { mutableStateOf(false) }
    var editingWindowTime by remember { mutableStateOf<Pair<String, Boolean>?>(null) }
    var editingReminderTime by remember { mutableStateOf<String?>(null) }

    var hasNotificationPerm by remember { mutableStateOf(KairoNotificationHelper.hasNotificationPermission(context)) }
    var exactAlarmsAllowed by remember { mutableStateOf(KairoAlarmScheduler.canScheduleExactAlarms(context)) }
    var fullScreenCallsAllowed by remember { mutableStateOf(KairoNotificationHelper.canUseFullScreenCalls(context)) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasNotificationPerm = KairoNotificationHelper.hasNotificationPermission(context)
                exactAlarmsAllowed = KairoAlarmScheduler.canScheduleExactAlarms(context)
                fullScreenCallsAllowed = KairoNotificationHelper.canUseFullScreenCalls(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasNotificationPerm = granted
    }

    fun suggestedReminderTime(): LocalTime {
        val win = timeWindows.firstOrNull { it.enabled } ?: return LocalTime.of(8, 0)
        val startMins = win.startTime.hour * 60 + win.startTime.minute
        var endMins = win.endTime.hour * 60 + win.endTime.minute
        if (endMins <= startMins) endMins += 24 * 60
        val mid = ((startMins + endMins) / 2) % (24 * 60)
        return LocalTime.of(mid / 60, mid % 60)
    }

    fun submitHabit() {
        if (name.isBlank()) {
            nameError = "Required"
            stepIndex = 0
            return
        }
        focusManager.clearFocus()
        onSave(
            HabitDraft(
                existingId = existingBundle?.habit?.id,
                name = name.trim(),
                description = description.trim(),
                iconName = iconName,
                colorHex = colorHex,
                category = category,
                notes = notes.trim(),
                startDate = startDate,
                endDate = if (hasEndDate) maxOf(startDate, endDate) else null,
                timezoneMode = timezoneMode,
                timezoneId = existingBundle?.habit?.timezoneId ?: ZoneId.systemDefault().id,
                frequencyType = frequencyType,
                selectedWeekdays = selectedWeekdays,
                secondWeekdays = secondWeekdays,
                cycleWeeks = cycleWeeks,
                weeklyTarget = weeklyTarget,
                intervalDays = intervalDays,
                dailyTargetCount = if (frequencyType == FrequencyType.CUSTOM) dailyTargetCount else 1,
                weekStartDay = weekStartDay,
                timeWindows = timeWindows,
                reminders = reminders,
                cue = cue.trim(),
                closeReminderMinutes = if (timeWindows.any { it.enabled }) closeReminderMinutes else 0
            )
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .imePadding()
            .navigationBarsPadding()
    ) {
        KairoTopBar(
            title = if (isEditing) "Edit Habit" else "New Habit",
            subtitle = "${stepIndex + 1} / ${steps.size}  ${activeStep.title}",
            onBack = onBack
        )

        // Step indicator: once Name is entered, any step tab is directly reachable while Create stays safely on final step.
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = KairoSpacing.screenHorizontal, vertical = KairoSpacing.sm),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            steps.forEachIndexed { idx, step ->
                val active = idx == stepIndex
                val done = idx < stepIndex
                val canSelect = isEditing || idx <= stepIndex || name.isNotBlank()
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .alpha(if (canSelect) 1f else 0.45f)
                        .clickable {
                            focusManager.clearFocus()
                            if (canSelect) {
                                stepIndex = idx
                            } else {
                                nameError = "Enter a name first"
                            }
                        }
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(3.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(
                                when {
                                    active -> colors.accentPrimary
                                    done -> colors.accentPrimary.copy(alpha = 0.45f)
                                    else -> colors.borderMuted
                                }
                            )
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = step.title,
                        style = KairoTheme.typography.metadata,
                        color = if (active) colors.textPrimary else colors.textMuted,
                        maxLines = 1
                    )
                }
            }
        }
        HorizontalDivider(thickness = 0.5.dp, color = colors.borderMuted.copy(alpha = 0.6f))

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = KairoSpacing.screenHorizontal, vertical = KairoSpacing.md),
            verticalArrangement = Arrangement.spacedBy(KairoSpacing.md)
        ) {
            when (activeStep) {
                EditorStep.IDENTITY -> {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it; nameError = null },
                        label = { Text("Name") },
                        isError = nameError != null,
                        supportingText = nameError?.let { msg -> { Text(msg, color = colors.statusMissed) } },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                        keyboardActions = KeyboardActions(onNext = { focusManager.moveFocus(FocusDirection.Down) }),
                        modifier = Modifier.fillMaxWidth()
                    )

                    OutlinedTextField(
                        value = cue,
                        onValueChange = { cue = it },
                        label = { Text("Cue (After...)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                        keyboardActions = KeyboardActions(onNext = { focusManager.moveFocus(FocusDirection.Down) }),
                        modifier = Modifier.fillMaxWidth()
                    )

                    OutlinedTextField(
                        value = description,
                        onValueChange = { description = it },
                        label = { Text("Description") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                        keyboardActions = KeyboardActions(onNext = { focusManager.moveFocus(FocusDirection.Down) }),
                        modifier = Modifier.fillMaxWidth()
                    )

                    Text("Category", style = KairoTheme.typography.sectionTitle, color = colors.textPrimary)
                    val presetCats = listOf("Health", "Fitness", "Focus", "Mind", "Craft", "General")
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(KairoSpacing.xs),
                        verticalArrangement = Arrangement.spacedBy(KairoSpacing.xs)
                    ) {
                        presetCats.forEach { cat ->
                            KairoFilterPill(
                                label = cat,
                                selected = category == cat,
                                onClick = { category = cat }
                            )
                        }
                    }

                    Text("Color", style = KairoTheme.typography.sectionTitle, color = colors.textPrimary)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        HabitSwatchPalette.forEach { hex ->
                            val selected = hex == colorHex
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(CircleShape)
                                    .background(Color(hex))
                                    .border(
                                        width = if (selected) 2.5.dp else 1.dp,
                                        color = if (selected) colors.textPrimary else colors.borderMuted,
                                        shape = CircleShape
                                    )
                                    .clickable { colorHex = hex }
                            )
                        }
                    }

                    Text("Icon", style = KairoTheme.typography.sectionTitle, color = colors.textPrimary)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        HabitIcons.all.forEach { spec ->
                            val selected = iconName == spec.id
                            val tint = if (selected) Color(colorHex) else colors.textSecondary
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(RoundedCornerShape(KairoCornerRadius.sm))
                                    .background(if (selected) Color(colorHex).copy(alpha = 0.14f) else colors.surfacePrimary)
                                    .border(
                                        1.dp,
                                        if (selected) Color(colorHex) else colors.borderMuted,
                                        RoundedCornerShape(KairoCornerRadius.sm)
                                    )
                                    .clickable { iconName = spec.id },
                                contentAlignment = Alignment.Center
                            ) {
                                Image(
                                    painter = painterResource(spec.drawableRes),
                                    contentDescription = spec.label,
                                    colorFilter = ColorFilter.tint(tint),
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                    }

                    OutlinedTextField(
                        value = notes,
                        onValueChange = { notes = it },
                        label = { Text("Notes") },
                        minLines = 2,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                EditorStep.SCHEDULE -> {
                    Text("Frequency", style = KairoTheme.typography.sectionTitle, color = colors.textPrimary)
                    val freqItems = listOf(
                        FrequencyType.DAILY to "Daily",
                        FrequencyType.SELECTED_WEEKDAYS to "Weekdays",
                        FrequencyType.WEEKLY_TARGET to "Weekly target",
                        FrequencyType.EVERY_X_DAYS to "Every X days",
                        FrequencyType.CUSTOM to "Custom"
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(KairoSpacing.xs),
                        verticalArrangement = Arrangement.spacedBy(KairoSpacing.xs)
                    ) {
                        freqItems.forEach { (type, label) ->
                            KairoFilterPill(
                                label = label,
                                selected = frequencyType == type,
                                onClick = { frequencyType = type }
                            )
                        }
                    }

                    when (frequencyType) {
                        FrequencyType.DAILY -> Unit

                        FrequencyType.SELECTED_WEEKDAYS -> {
                            Text("Days", style = KairoTheme.typography.bodyStrong, color = colors.textPrimary)
                            WeekdaySelectorRow(
                                selected = selectedWeekdays,
                                onToggle = { day ->
                                    selectedWeekdays = if (day in selectedWeekdays && selectedWeekdays.size > 1) {
                                        selectedWeekdays - day
                                    } else {
                                        selectedWeekdays + day
                                    }
                                }
                            )
                        }

                        FrequencyType.WEEKLY_TARGET -> {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Per week", style = KairoTheme.typography.bodyStrong, color = colors.textPrimary)
                                StepperControl(weeklyTarget, 1, 7, "x") { weeklyTarget = it }
                            }
                            Text("Week starts", style = KairoTheme.typography.bodyStrong, color = colors.textPrimary)
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                listOf(DayOfWeek.MONDAY, DayOfWeek.SUNDAY, DayOfWeek.SATURDAY).forEach { dow ->
                                    KairoFilterPill(
                                        label = KairoFormatters.dayShortLabel(dow),
                                        selected = weekStartDay == dow,
                                        onClick = { weekStartDay = dow }
                                    )
                                }
                            }
                        }

                        FrequencyType.EVERY_X_DAYS -> {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Interval", style = KairoTheme.typography.bodyStrong, color = colors.textPrimary)
                                StepperControl(intervalDays, 2, 30, "d") { intervalDays = it }
                            }
                        }

                        FrequencyType.CUSTOM -> {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                KairoFilterPill("1-week", cycleWeeks == 1, { cycleWeeks = 1 })
                                KairoFilterPill("2-week", cycleWeeks == 2, { cycleWeeks = 2 })
                            }
                            Text("Week 1", style = KairoTheme.typography.bodyStrong, color = colors.textPrimary)
                            WeekdaySelectorRow(
                                selected = selectedWeekdays,
                                onToggle = { d ->
                                    selectedWeekdays = if (d in selectedWeekdays && selectedWeekdays.size > 1) selectedWeekdays - d else selectedWeekdays + d
                                }
                            )
                            if (cycleWeeks == 2) {
                                Text("Week 2", style = KairoTheme.typography.bodyStrong, color = colors.textPrimary)
                                WeekdaySelectorRow(
                                    selected = secondWeekdays,
                                    onToggle = { d ->
                                        secondWeekdays = if (d in secondWeekdays && secondWeekdays.size > 1) secondWeekdays - d else secondWeekdays + d
                                    }
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Daily target", style = KairoTheme.typography.body, color = colors.textPrimary)
                                StepperControl(dailyTargetCount, 1, 5, "x") { dailyTargetCount = it }
                            }
                        }
                    }

                    HorizontalDivider(thickness = 0.5.dp, color = colors.borderMuted.copy(alpha = 0.6f))

                    Row(horizontalArrangement = Arrangement.spacedBy(KairoSpacing.xs)) {
                        OutlinedButton(
                            onClick = { pickingStartDate = true },
                            border = KairoButtonStyles.subtleBorder(),
                            modifier = Modifier.weight(1f).height(KairoSpacing.minTouchTarget)
                        ) {
                            Text("Start: ${KairoFormatters.formatShortDate(startDate)}", style = KairoTheme.typography.secondary)
                        }
                        if (hasEndDate) {
                            OutlinedButton(
                                onClick = { pickingEndDate = true },
                                border = KairoButtonStyles.subtleBorder(),
                                modifier = Modifier.weight(1f).height(KairoSpacing.minTouchTarget)
                            ) {
                                Text("End: ${KairoFormatters.formatShortDate(endDate)}", style = KairoTheme.typography.secondary)
                            }
                        }
                    }
                    EditorSwitchRow("End date", hasEndDate) { hasEndDate = it }
                    EditorSwitchRow("Follow local timezone", timezoneMode == TimezoneMode.FOLLOW_SYSTEM) {
                        timezoneMode = if (it) TimezoneMode.FOLLOW_SYSTEM else TimezoneMode.FIXED
                    }
                }

                EditorStep.WINDOWS -> {
                    Text(
                        text = if (timeWindows.isEmpty()) "Anytime" else "${timeWindows.size} window(s)",
                        style = KairoTheme.typography.sectionTitle,
                        color = colors.textPrimary
                    )

                    timeWindows.forEachIndexed { index, win ->
                        val isOvernight = !win.endTime.isAfter(win.startTime)
                        Column(verticalArrangement = Arrangement.spacedBy(KairoSpacing.sm)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = if (isOvernight) "Window ${index + 1} (+1d)" else "Window ${index + 1}",
                                    style = KairoTheme.typography.bodyStrong,
                                    color = if (isOvernight) colors.accentSecondary else colors.textPrimary
                                )
                                IconButton(
                                    onClick = { timeWindows = timeWindows.filterNot { it.id == win.id } },
                                    modifier = Modifier.size(40.dp)
                                ) {
                                    Icon(KairoIcons.Trash, contentDescription = "Delete window", tint = colors.statusMissed)
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(
                                    onClick = { editingWindowTime = win.id to true },
                                    border = KairoButtonStyles.subtleBorder(),
                                    modifier = Modifier.weight(1f).height(KairoSpacing.minTouchTarget)
                                ) {
                                    Text("From ${KairoFormatters.formatTime(win.startTime)}")
                                }
                                OutlinedButton(
                                    onClick = { editingWindowTime = win.id to false },
                                    border = KairoButtonStyles.subtleBorder(),
                                    modifier = Modifier.weight(1f).height(KairoSpacing.minTouchTarget)
                                ) {
                                    Text("To ${KairoFormatters.formatTime(win.endTime)}")
                                }
                            }
                            EditorSwitchRow("Strict window", win.strictMode) { strict ->
                                timeWindows = timeWindows.map {
                                    if (it.id == win.id) it.copy(strictMode = strict) else it
                                }
                            }
                            HorizontalDivider(thickness = 0.5.dp, color = colors.borderMuted.copy(alpha = 0.5f))
                        }
                    }

                    if (timeWindows.any { it.enabled }) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Pre-close nudge", style = KairoTheme.typography.bodyStrong, color = colors.textPrimary)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf(0 to "Off", 15 to "15m before", 30 to "30m before").forEach { (mins, lbl) ->
                                    KairoFilterPill(
                                        label = lbl,
                                        selected = closeReminderMinutes == mins,
                                        onClick = { closeReminderMinutes = mins }
                                    )
                                }
                            }
                        }
                    }

                    OutlinedButton(
                        onClick = {
                            timeWindows = timeWindows + TimeWindowDraft(
                                startTime = LocalTime.of(6, 0),
                                endTime = LocalTime.of(8, 0),
                                strictMode = true
                            )
                        },
                        border = KairoButtonStyles.subtleBorder(),
                        modifier = Modifier.fillMaxWidth().height(KairoSpacing.minTouchTarget)
                    ) {
                        Icon(KairoIcons.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Add Window")
                    }
                }

                EditorStep.REMINDERS -> {
                    if (reminders.isNotEmpty() || closeReminderMinutes > 0) {
                        if (!hasNotificationPerm && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Notification permission", style = KairoTheme.typography.body, color = colors.accentSecondary)
                                TextButton(onClick = { permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) }) {
                                    Text("Allow", color = colors.accentPrimary)
                                }
                            }
                        }
                        if (!exactAlarmsAllowed && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Exact alarms", style = KairoTheme.typography.body, color = colors.textSecondary)
                                TextButton(onClick = { runCatching { context.startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM)) } }) {
                                    Text("Allow", color = colors.accentPrimary)
                                }
                            }
                        }
                        if (reminders.any { it.callEnabled } && !fullScreenCallsAllowed && Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Full-screen call permission", style = KairoTheme.typography.body, color = colors.accentSecondary)
                                TextButton(
                                    onClick = {
                                        runCatching {
                                            context.startActivity(
                                                Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT).apply {
                                                    data = Uri.parse("package:${context.packageName}")
                                                }
                                            )
                                        }
                                    }
                                ) {
                                    Text("Allow", color = colors.accentPrimary)
                                }
                            }
                        }
                    }

                    reminders.forEachIndexed { idx, rem ->
                        Column(verticalArrangement = Arrangement.spacedBy(KairoSpacing.sm)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Reminder ${idx + 1}", style = KairoTheme.typography.bodyStrong, color = colors.textPrimary)
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Switch(
                                        checked = rem.enabled,
                                        onCheckedChange = { enabled ->
                                            reminders = reminders.map { if (it.id == rem.id) it.copy(enabled = enabled) else it }
                                        }
                                    )
                                    IconButton(onClick = { reminders = reminders.filterNot { it.id == rem.id } }) {
                                        Icon(KairoIcons.Trash, contentDescription = "Delete reminder", tint = colors.statusMissed)
                                    }
                                }
                            }

                            OutlinedButton(
                                onClick = { editingReminderTime = rem.id },
                                border = KairoButtonStyles.subtleBorder(),
                                modifier = Modifier.fillMaxWidth().height(KairoSpacing.minTouchTarget)
                            ) {
                                Text(KairoFormatters.formatTime(rem.reminderTime))
                            }

                            Text("Repeat days (blank = scheduled days)", style = KairoTheme.typography.secondary, color = colors.textSecondary)
                            WeekdaySelectorRow(
                                selected = rem.reminderDays,
                                onToggle = { day ->
                                    reminders = reminders.map {
                                        if (it.id == rem.id) {
                                            val next = if (day in it.reminderDays) it.reminderDays - day else it.reminderDays + day
                                            it.copy(reminderDays = next)
                                        } else it
                                    }
                                }
                            )

                            OutlinedTextField(
                                value = rem.customTitle,
                                onValueChange = { v -> reminders = reminders.map { if (it.id == rem.id) it.copy(customTitle = v) else it } },
                                label = { Text("Notification title (optional)") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                                keyboardActions = KeyboardActions(onNext = { focusManager.moveFocus(FocusDirection.Down) }),
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = rem.customMessage,
                                onValueChange = { v -> reminders = reminders.map { if (it.id == rem.id) it.copy(customMessage = v) else it } },
                                label = { Text("Message") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                                keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
                                modifier = Modifier.fillMaxWidth()
                            )

                            EditorSwitchRow("Make a call", rem.callEnabled, strong = true) { v ->
                                reminders = reminders.map { if (it.id == rem.id) it.copy(callEnabled = v) else it }
                            }
                            if (rem.callEnabled) {
                                OutlinedButton(
                                    onClick = {
                                        KairoNotificationHelper.launchTestCall(
                                            context = context,
                                            habitName = name.ifBlank { "Sample Habit" },
                                            habitIcon = iconName,
                                            habitColor = colorHex,
                                            cue = cue.ifBlank { rem.customMessage },
                                            snoozeMinutes = rem.snoozeDurationMinutes,
                                            soundOn = rem.soundEnabled,
                                            vibrationOn = rem.vibrationEnabled
                                        )
                                    },
                                    border = KairoButtonStyles.subtleBorder(),
                                    modifier = Modifier.fillMaxWidth().height(42.dp)
                                ) {
                                    Text("Test Call Screen", style = KairoTheme.typography.metadata, color = colors.accentPrimary)
                                }
                            }

                            EditorSwitchRow("Sound", rem.soundEnabled) { v ->
                                reminders = reminders.map { if (it.id == rem.id) it.copy(soundEnabled = v) else it }
                            }
                            EditorSwitchRow("Vibration", rem.vibrationEnabled) { v ->
                                reminders = reminders.map { if (it.id == rem.id) it.copy(vibrationEnabled = v) else it }
                            }
                            if (!rem.callEnabled) {
                                EditorSwitchRow("Ongoing until done", rem.ongoingUntilCompleted) { v ->
                                    reminders = reminders.map { if (it.id == rem.id) it.copy(ongoingUntilCompleted = v) else it }
                                }
                            }

                            Text("Snooze duration", style = KairoTheme.typography.secondary, color = colors.textSecondary)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf(10, 15, 30, 60).forEach { mins ->
                                    KairoFilterPill(
                                        label = "${mins}m",
                                        selected = rem.snoozeDurationMinutes == mins,
                                        onClick = {
                                            reminders = reminders.map { if (it.id == rem.id) it.copy(snoozeDurationMinutes = mins) else it }
                                        }
                                    )
                                }
                            }
                            HorizontalDivider(thickness = 0.5.dp, color = colors.borderMuted.copy(alpha = 0.5f))
                        }
                    }

                    OutlinedButton(
                        onClick = {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasNotificationPerm) {
                                permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            }
                            reminders = reminders + ReminderDraft(
                                reminderTime = suggestedReminderTime(),
                                snoozeDurationMinutes = defaultSnoozeMinutes
                            )
                        },
                        border = KairoButtonStyles.subtleBorder(),
                        modifier = Modifier.fillMaxWidth().height(KairoSpacing.minTouchTarget)
                    ) {
                        Icon(KairoIcons.Bell, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Add Reminder")
                    }
                }
            }

            Spacer(Modifier.height(KairoSpacing.md))
        }

        HorizontalDivider(thickness = 0.5.dp, color = colors.borderMuted.copy(alpha = 0.7f))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(colors.surfacePrimary)
                .padding(horizontal = KairoSpacing.screenHorizontal, vertical = KairoSpacing.sm),
            horizontalArrangement = Arrangement.spacedBy(KairoSpacing.sm)
        ) {
            OutlinedButton(
                onClick = {
                    focusManager.clearFocus()
                    if (stepIndex > 0) stepIndex -= 1 else onBack()
                },
                border = KairoButtonStyles.subtleBorder(),
                modifier = Modifier.weight(1f).height(KairoSpacing.minTouchTarget)
            ) {
                Text(if (stepIndex > 0) "Back" else "Cancel", color = colors.textPrimary)
            }

            if (isEditing) {
                if (stepIndex < steps.lastIndex) {
                    OutlinedButton(
                        onClick = { focusManager.clearFocus(); stepIndex += 1 },
                        border = KairoButtonStyles.subtleBorder(),
                        modifier = Modifier.weight(1f).height(KairoSpacing.minTouchTarget)
                    ) {
                        Text("Next", color = colors.textPrimary)
                    }
                }
                Button(
                    onClick = { submitHabit() },
                    colors = KairoButtonStyles.primary(),
                    modifier = Modifier.weight(1.3f).height(KairoSpacing.minTouchTarget)
                ) {
                    Text("Save")
                }
            } else {
                if (stepIndex < steps.lastIndex) {
                    Button(
                        onClick = {
                            if (activeStep == EditorStep.IDENTITY && name.isBlank()) {
                                nameError = "Required"
                                return@Button
                            }
                            focusManager.clearFocus()
                            stepIndex += 1
                        },
                        colors = KairoButtonStyles.primary(),
                        modifier = Modifier.weight(1.5f).height(KairoSpacing.minTouchTarget)
                    ) {
                        Text("Next")
                    }
                } else {
                    Button(
                        onClick = { submitHabit() },
                        colors = KairoButtonStyles.primary(),
                        modifier = Modifier.weight(1.5f).height(KairoSpacing.minTouchTarget)
                    ) {
                        Text("Create Habit")
                    }
                }
            }
        }
    }

    if (pickingStartDate) {
        KairoDatePickerDialog(
            initialDate = startDate,
            onDismiss = { pickingStartDate = false },
            onConfirm = { picked -> startDate = picked; pickingStartDate = false }
        )
    }
    if (pickingEndDate) {
        KairoDatePickerDialog(
            initialDate = endDate,
            onDismiss = { pickingEndDate = false },
            onConfirm = { picked -> endDate = maxOf(startDate, picked); pickingEndDate = false }
        )
    }
    val winEdit = editingWindowTime
    if (winEdit != null) {
        val (winId, isStart) = winEdit
        val currentWin = timeWindows.firstOrNull { it.id == winId }
        if (currentWin != null) {
            KairoTimePickerDialog(
                initialTime = if (isStart) currentWin.startTime else currentWin.endTime,
                title = if (isStart) "Start" else "End",
                onDismiss = { editingWindowTime = null },
                onConfirm = { picked ->
                    timeWindows = timeWindows.map {
                        if (it.id == winId) {
                            if (isStart) it.copy(startTime = picked) else it.copy(endTime = picked)
                        } else it
                    }
                    editingWindowTime = null
                }
            )
        }
    }
    val remEditId = editingReminderTime
    if (remEditId != null) {
        val rem = reminders.firstOrNull { it.id == remEditId }
        if (rem != null) {
            KairoTimePickerDialog(
                initialTime = rem.reminderTime,
                title = "Time",
                onDismiss = { editingReminderTime = null },
                onConfirm = { picked ->
                    reminders = reminders.map { if (it.id == remEditId) it.copy(reminderTime = picked) else it }
                    editingReminderTime = null
                }
            )
        }
    }
}

@Composable
private fun EditorSwitchRow(
    label: String,
    checked: Boolean,
    strong: Boolean = false,
    onCheckedChange: (Boolean) -> Unit
) {
    val colors = KairoTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(KairoSpacing.minTouchTarget)
            .toggleable(value = checked, role = Role.Switch, onValueChange = onCheckedChange),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = if (strong) KairoTheme.typography.bodyStrong else KairoTheme.typography.body,
            color = colors.textPrimary
        )
        Switch(checked = checked, onCheckedChange = null)
    }
}

@Composable
private fun WeekdaySelectorRow(
    selected: Set<DayOfWeek>,
    onToggle: (DayOfWeek) -> Unit
) {
    val colors = KairoTheme.colors
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        DayOfWeek.entries.forEach { day ->
            val isSel = day in selected
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(40.dp)
                    .clip(CircleShape)
                    .background(if (isSel) colors.accentPrimary else colors.surfacePrimary)
                    .border(1.dp, if (isSel) colors.accentPrimary else colors.borderMuted, CircleShape)
                    .clickable { onToggle(day) },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = KairoFormatters.dayShortLabel(day).take(2),
                    style = KairoTheme.typography.metadata,
                    color = if (isSel) colors.onAccentPrimary else colors.textSecondary
                )
            }
        }
    }
}

@Composable
private fun StepperControl(
    value: Int,
    min: Int,
    max: Int,
    suffix: String,
    onChange: (Int) -> Unit
) {
    val colors = KairoTheme.colors
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        OutlinedButton(
            onClick = { if (value > min) onChange(value - 1) },
            border = KairoButtonStyles.subtleBorder(),
            modifier = Modifier.size(40.dp),
            contentPadding = PaddingValues(0.dp)
        ) {
            Text("-", style = KairoTheme.typography.sectionTitle, color = colors.textPrimary)
        }
        Text(
            text = "$value$suffix",
            style = KairoTheme.typography.numericMedium,
            color = colors.accentPrimary
        )
        OutlinedButton(
            onClick = { if (value < max) onChange(value + 1) },
            border = KairoButtonStyles.subtleBorder(),
            modifier = Modifier.size(40.dp),
            contentPadding = PaddingValues(0.dp)
        ) {
            Text("+", style = KairoTheme.typography.sectionTitle, color = colors.textPrimary)
        }
    }
}
