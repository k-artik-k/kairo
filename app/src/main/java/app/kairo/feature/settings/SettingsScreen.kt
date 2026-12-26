package app.kairo.feature.settings

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import app.kairo.BuildConfig
import app.kairo.core.backup.BackupInspectResult
import app.kairo.core.backup.BackupPreviewSummary
import app.kairo.core.backup.BackupRestoreMode
import app.kairo.core.backup.KairoBackupManager
import app.kairo.core.backup.KairoBackupPayload
import app.kairo.core.designsystem.KairoButtonStyles
import app.kairo.core.designsystem.KairoCornerRadius
import app.kairo.core.designsystem.KairoSpacing
import app.kairo.core.designsystem.KairoTheme
import app.kairo.core.model.AppThemeMode
import app.kairo.core.notifications.KairoAlarmScheduler
import app.kairo.core.notifications.KairoNotificationHelper
import app.kairo.data.AppPreferences
import app.kairo.feature.common.KairoFilterPill
import app.kairo.feature.common.KairoFormatters
import app.kairo.feature.common.KairoTopBar
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.DayOfWeek
import java.time.Instant
import java.time.ZoneId

@Composable
fun SettingsScreen(
    preferences: AppPreferences,
    backupManager: KairoBackupManager,
    onBack: () -> Unit,
    onThemeChange: (AppThemeMode) -> Unit,
    onWeekStartChange: (DayOfWeek) -> Unit,
    onSnoozeChange: (Int) -> Unit,
    onReducedMotionChange: (Boolean) -> Unit,
    onAfterBackupRestored: suspend () -> Unit,
    onFeedbackMessage: (String) -> Unit
) {
    val colors = KairoTheme.colors
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()

    var hasNotifPerm by remember { mutableStateOf(KairoNotificationHelper.hasNotificationPermission(context)) }
    var exactAllowed by remember { mutableStateOf(KairoAlarmScheduler.canScheduleExactAlarms(context)) }
    var fullScreenAllowed by remember { mutableStateOf(KairoNotificationHelper.canUseFullScreenCalls(context)) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasNotifPerm = KairoNotificationHelper.hasNotificationPermission(context)
                exactAllowed = KairoAlarmScheduler.canScheduleExactAlarms(context)
                fullScreenAllowed = KairoNotificationHelper.canUseFullScreenCalls(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        hasNotifPerm = granted
    }

    var showExportDialog by remember { mutableStateOf(false) }
    var exportPassword by remember { mutableStateOf("") }
    var confirmExportPassword by remember { mutableStateOf("") }
    var pendingExportPassword by remember { mutableStateOf<String?>(null) }

    var pendingImportBytes by remember { mutableStateOf<ByteArray?>(null) }
    var showPasswordPrompt by remember { mutableStateOf(false) }
    var importPassword by remember { mutableStateOf("") }
    var importError by remember { mutableStateOf<String?>(null) }
    var previewState by remember { mutableStateOf<Pair<BackupPreviewSummary, KairoBackupPayload>?>(null) }
    var confirmingReplace by remember { mutableStateOf<Pair<BackupPreviewSummary, KairoBackupPayload>?>(null) }

    val exportJsonLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            runCatching {
                val bytes = withContext(Dispatchers.IO) {
                    backupManager.exportBackupBytes(preferences, pendingExportPassword)
                }
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri)?.use { it.write(bytes) }
                }
            }.onSuccess {
                onFeedbackMessage("Backup exported")
            }.onFailure {
                onFeedbackMessage("Export failed")
            }
            pendingExportPassword = null
        }
    }

    val exportCsvLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            runCatching {
                val csv = withContext(Dispatchers.IO) { backupManager.exportStatisticsCsv() }
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri)?.use { it.write(csv.toByteArray()) }
                }
            }.onSuccess {
                onFeedbackMessage("CSV exported")
            }.onFailure {
                onFeedbackMessage("CSV export failed")
            }
        }
    }

    val importBackupLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val bytes = withContext(Dispatchers.IO) {
                context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            }
            if (bytes == null) {
                onFeedbackMessage("Cannot read file")
                return@launch
            }
            when (val inspected = backupManager.inspectBackup(bytes)) {
                is BackupInspectResult.NeedsPassword -> {
                    pendingImportBytes = bytes
                    importPassword = ""
                    importError = null
                    showPasswordPrompt = true
                }
                is BackupInspectResult.Ready -> {
                    previewState = inspected.preview to inspected.payload
                }
                is BackupInspectResult.Invalid -> {
                    onFeedbackMessage(inspected.reason)
                }
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
    ) {
        KairoTopBar(
            title = "Settings",
            onBack = onBack
        )

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = KairoSpacing.screenHorizontal, vertical = KairoSpacing.md),
            verticalArrangement = Arrangement.spacedBy(KairoSpacing.lg)
        ) {
            SectionHeader("APPEARANCE")
            Column(verticalArrangement = Arrangement.spacedBy(KairoSpacing.sm)) {
                Text("Theme", style = KairoTheme.typography.bodyStrong, color = colors.textPrimary)
                @OptIn(ExperimentalLayoutApi::class)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(KairoSpacing.xs),
                    verticalArrangement = Arrangement.spacedBy(KairoSpacing.xs)
                ) {
                    AppThemeMode.entries.forEach { mode ->
                        KairoFilterPill(
                            label = mode.label,
                            selected = preferences.themeMode == mode,
                            onClick = { onThemeChange(mode) }
                        )
                    }
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(KairoSpacing.minTouchTarget)
                        .toggleable(
                            value = preferences.reducedMotionOverride,
                            role = Role.Switch,
                            onValueChange = onReducedMotionChange
                        ),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Reduce motion", style = KairoTheme.typography.body, color = colors.textPrimary)
                    Switch(checked = preferences.reducedMotionOverride, onCheckedChange = null)
                }
            }

            HorizontalDivider(thickness = 0.5.dp, color = colors.borderMuted.copy(alpha = 0.6f))

            SectionHeader("SCHEDULE & ALERTS")
            Column(verticalArrangement = Arrangement.spacedBy(KairoSpacing.sm)) {
                Text("Week starts", style = KairoTheme.typography.bodyStrong, color = colors.textPrimary)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    DayOfWeek.entries.forEach { day ->
                        val selected = preferences.defaultWeekStartDay == day
                        Surface(
                            onClick = { onWeekStartChange(day) },
                            modifier = Modifier.weight(1f).height(38.dp),
                            shape = RoundedCornerShape(KairoCornerRadius.pill),
                            color = if (selected) colors.textPrimary else androidx.compose.ui.graphics.Color.Transparent,
                            border = BorderStroke(
                                width = 1.dp,
                                color = if (selected) colors.textPrimary else colors.borderMuted
                            )
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = KairoFormatters.dayShortLabel(day).take(2),
                                    style = KairoTheme.typography.metadata,
                                    color = if (selected) colors.background else colors.textSecondary,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }

                Text("Snooze", style = KairoTheme.typography.bodyStrong, color = colors.textPrimary)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(10, 15, 30, 60).forEach { mins ->
                        KairoFilterPill(
                            label = "${mins}m",
                            selected = preferences.defaultSnoozeMinutes == mins,
                            onClick = { onSnoozeChange(mins) }
                        )
                    }
                }

                PermissionRow(
                    label = "Notifications",
                    status = if (hasNotifPerm) "Allowed" else "Off",
                    isOk = hasNotifPerm,
                    showAction = !hasNotifPerm && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU,
                    onAction = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        }
                    }
                )

                PermissionRow(
                    label = "Exact alarms",
                    status = if (exactAllowed) "Allowed" else "Fallback",
                    isOk = exactAllowed,
                    showAction = !exactAllowed && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S,
                    onAction = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                            runCatching { context.startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM)) }
                        }
                    }
                )

                PermissionRow(
                    label = "Habit call screen",
                    status = if (fullScreenAllowed) "Allowed" else "Banner only",
                    isOk = fullScreenAllowed,
                    showAction = !fullScreenAllowed && Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE,
                    onAction = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                            runCatching {
                                context.startActivity(
                                    Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT).apply {
                                        data = Uri.parse("package:${context.packageName}")
                                    }
                                )
                            }
                        }
                    }
                )

                OutlinedButton(
                    onClick = {
                        KairoNotificationHelper.launchTestCall(
                            context = context,
                            habitName = "Morning Gym",
                            habitIcon = "dumbbell",
                            habitColor = 0xFFC7E86AL,
                            cue = "Sample offline habit call alert",
                            snoozeMinutes = preferences.defaultSnoozeMinutes,
                            soundOn = true,
                            vibrationOn = true
                        )
                    },
                    border = KairoButtonStyles.subtleBorder(),
                    modifier = Modifier.fillMaxWidth().height(42.dp)
                ) {
                    Text("Test Habit Call", style = KairoTheme.typography.metadata, color = colors.accentPrimary)
                }
            }

            HorizontalDivider(thickness = 0.5.dp, color = colors.borderMuted.copy(alpha = 0.6f))

            SectionHeader("DATA")
            Column(verticalArrangement = Arrangement.spacedBy(KairoSpacing.xs)) {
                Button(
                    onClick = {
                        exportPassword = ""
                        confirmExportPassword = ""
                        showExportDialog = true
                    },
                    colors = KairoButtonStyles.primary(),
                    modifier = Modifier.fillMaxWidth().height(KairoSpacing.minTouchTarget)
                ) { Text("Export Backup") }

                Row(horizontalArrangement = Arrangement.spacedBy(KairoSpacing.xs)) {
                    OutlinedButton(
                        onClick = { importBackupLauncher.launch(arrayOf("application/json", "*/*")) },
                        border = KairoButtonStyles.subtleBorder(),
                        modifier = Modifier.weight(1f).height(KairoSpacing.minTouchTarget)
                    ) { Text("Import Backup") }

                    OutlinedButton(
                        onClick = { exportCsvLauncher.launch("kairo_${System.currentTimeMillis()}.csv") },
                        border = KairoButtonStyles.subtleBorder(),
                        modifier = Modifier.weight(1f).height(KairoSpacing.minTouchTarget)
                    ) { Text("Export CSV") }
                }
            }

            HorizontalDivider(thickness = 0.5.dp, color = colors.borderMuted.copy(alpha = 0.6f))

            SectionHeader("ABOUT")
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Kairo ${BuildConfig.VERSION_NAME}", style = KairoTheme.typography.secondary, color = colors.textSecondary)
                Text("Offline", style = KairoTheme.typography.metadata, color = colors.accentPrimary)
            }

            Spacer(Modifier.height(KairoSpacing.xxl))
        }
    }

    if (showExportDialog) {
        val passwordsMismatch = exportPassword.isNotEmpty() && exportPassword != confirmExportPassword
        AlertDialog(
            onDismissRequest = { showExportDialog = false },
            containerColor = colors.surfacePrimary,
            title = { Text("Export Backup", color = colors.textPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = exportPassword,
                        onValueChange = { exportPassword = it },
                        label = { Text("Optional password") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (exportPassword.isNotEmpty()) {
                        OutlinedTextField(
                            value = confirmExportPassword,
                            onValueChange = { confirmExportPassword = it },
                            label = { Text("Confirm password") },
                            isError = passwordsMismatch,
                            supportingText = if (passwordsMismatch) {
                                { Text("Passwords do not match", color = colors.statusMissed) }
                            } else null,
                            visualTransformation = PasswordVisualTransformation(),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Text(
                            text = "AES-GCM encrypted locally. Lost passwords cannot be recovered.",
                            style = KairoTheme.typography.metadata,
                            color = colors.accentSecondary
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        pendingExportPassword = exportPassword.takeIf { it.isNotBlank() }
                        showExportDialog = false
                        val ext = if (pendingExportPassword != null) "kairo-encrypted.json" else "kairo-backup.json"
                        exportJsonLauncher.launch(ext)
                    },
                    enabled = !passwordsMismatch,
                    colors = KairoButtonStyles.primary()
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showExportDialog = false }) { Text("Cancel", color = colors.textSecondary) }
            }
        )
    }

    if (showPasswordPrompt && pendingImportBytes != null) {
        AlertDialog(
            onDismissRequest = { showPasswordPrompt = false; pendingImportBytes = null },
            containerColor = colors.surfacePrimary,
            title = { Text("Password", color = colors.textPrimary) },
            text = {
                OutlinedTextField(
                    value = importPassword,
                    onValueChange = { importPassword = it; importError = null },
                    label = { Text("Password") },
                    visualTransformation = PasswordVisualTransformation(),
                    isError = importError != null,
                    supportingText = importError?.let { msg -> { Text(msg, color = colors.statusMissed) } },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val bytes = pendingImportBytes ?: return@Button
                        when (val res = backupManager.unlockEncryptedBackup(bytes, importPassword)) {
                            is BackupInspectResult.Ready -> {
                                showPasswordPrompt = false
                                pendingImportBytes = null
                                previewState = res.preview to res.payload
                            }
                            is BackupInspectResult.Invalid -> importError = res.reason
                            is BackupInspectResult.NeedsPassword -> importError = "Required"
                        }
                    },
                    colors = KairoButtonStyles.primary()
                ) { Text("Unlock") }
            },
            dismissButton = {
                TextButton(onClick = { showPasswordPrompt = false; pendingImportBytes = null }) {
                    Text("Cancel", color = colors.textSecondary)
                }
            }
        )
    }

    val readyPreview = previewState
    if (readyPreview != null) {
        val (summary, payload) = readyPreview
        val exportedDate = Instant.ofEpochMilli(summary.exportedAtMillis)
            .atZone(ZoneId.systemDefault())
            .toLocalDate()

        AlertDialog(
            onDismissRequest = { previewState = null },
            containerColor = colors.surfacePrimary,
            title = { Text("Import Backup", color = colors.textPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Exported ${KairoFormatters.formatShortDate(exportedDate)}", color = colors.textSecondary)
                    Text("${summary.habitCount} habits, ${summary.completionCount} completions", color = colors.textPrimary)
                    Text(
                        "${summary.missedCount} missed \u00B7 ${summary.restoredCount} restored \u00B7 ${summary.streakBreakCount} breaks",
                        style = KairoTheme.typography.secondary,
                        color = colors.textSecondary
                    )
                    if (summary.earliestDate != null && summary.latestDate != null) {
                        Text("${summary.earliestDate} to ${summary.latestDate}", style = KairoTheme.typography.metadata, color = colors.accentPrimary)
                    }
                }
            },
            confirmButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = {
                            scope.launch {
                                backupManager.restoreBackup(payload, BackupRestoreMode.MERGE)
                                onAfterBackupRestored()
                                previewState = null
                                onFeedbackMessage("Merged ${summary.habitCount} habits")
                            }
                        },
                        border = KairoButtonStyles.subtleBorder()
                    ) { Text("Merge") }

                    Button(
                        onClick = {
                            confirmingReplace = readyPreview
                            previewState = null
                        },
                        colors = KairoButtonStyles.destructive()
                    ) { Text("Replace") }
                }
            },
            dismissButton = {
                TextButton(onClick = { previewState = null }) { Text("Cancel", color = colors.textSecondary) }
            }
        )
    }

    val replaceTarget = confirmingReplace
    if (replaceTarget != null) {
        val (summary, payload) = replaceTarget
        AlertDialog(
            onDismissRequest = { confirmingReplace = null },
            containerColor = colors.surfacePrimary,
            title = { Text("Confirm Replace?", color = colors.textPrimary) },
            text = {
                Text(
                    "Clears all current local habits and replaces them with ${summary.habitCount} backed-up habits.",
                    color = colors.textSecondary
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        scope.launch {
                            backupManager.restoreBackup(payload, BackupRestoreMode.REPLACE)
                            onAfterBackupRestored()
                            confirmingReplace = null
                            onFeedbackMessage("Restored backup")
                        }
                    },
                    colors = KairoButtonStyles.destructive()
                ) { Text("Replace All") }
            },
            dismissButton = {
                TextButton(onClick = { confirmingReplace = null }) { Text("Cancel", color = colors.textSecondary) }
            }
        )
    }
}

@Composable
private fun SectionHeader(title: String) {
    Text(
        text = title,
        style = KairoTheme.typography.metadata,
        color = KairoTheme.colors.textMuted
    )
}

@Composable
private fun PermissionRow(
    label: String,
    status: String,
    isOk: Boolean,
    showAction: Boolean,
    onAction: () -> Unit
) {
    val colors = KairoTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(KairoSpacing.minTouchTarget),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = KairoTheme.typography.body, color = colors.textPrimary)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = status,
                style = KairoTheme.typography.metadata,
                color = if (isOk) colors.statusCompleted else colors.accentSecondary
            )
            if (showAction) {
                TextButton(onClick = onAction) {
                    Text("Allow", color = colors.accentPrimary)
                }
            }
        }
    }
}
