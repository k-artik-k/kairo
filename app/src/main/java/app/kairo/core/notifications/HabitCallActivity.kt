package app.kairo.core.notifications

import android.app.KeyguardManager
import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.os.Build
import android.os.Bundle
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import app.kairo.KairoApplication
import app.kairo.core.designsystem.HabitIcons
import app.kairo.core.designsystem.KairoIcons
import app.kairo.core.designsystem.KairoSpacing
import app.kairo.core.designsystem.KairoTheme
import app.kairo.core.model.CompletionSource
import app.kairo.core.model.OccurrenceStatus
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalDate

class HabitCallActivity : ComponentActivity() {

    private var mediaPlayer: MediaPlayer? = null
    private var vibrator: Vibrator? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
            )
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        enableEdgeToEdge()

        val habitId = intent.getStringExtra(KairoNotificationHelper.EXTRA_HABIT_ID).orEmpty()
        val isPreview = intent.getBooleanExtra(EXTRA_IS_PREVIEW, false)
        val habitName = intent.getStringExtra(EXTRA_HABIT_NAME) ?: "Habit"
        val habitIcon = intent.getStringExtra(EXTRA_HABIT_ICON) ?: "dumbbell"
        val habitColor = intent.getLongExtra(EXTRA_HABIT_COLOR, 0xFFC7E86AL)
        val habitCue = intent.getStringExtra(EXTRA_HABIT_CUE).orEmpty()
        val streak = intent.getIntExtra(EXTRA_STREAK, 0)
        val isWeeklyTarget = intent.getBooleanExtra(EXTRA_IS_WEEKLY_TARGET, false)
        val closesAtMillis = intent.getLongExtra(EXTRA_CLOSES_AT_MILLIS, -1L).takeIf { it > 0L }
        val canCompleteNow = intent.getBooleanExtra(EXTRA_CAN_COMPLETE_NOW, true)
        val reminderId = intent.getStringExtra(KairoNotificationHelper.EXTRA_REMINDER_ID) ?: "call"
        val snoozeMinutes = intent.getIntExtra(KairoNotificationHelper.EXTRA_SNOOZE_MINUTES, 15)
        val occDateStr = intent.getStringExtra(KairoNotificationHelper.EXTRA_OCCURRENCE_DATE)
        val soundOn = intent.getBooleanExtra(EXTRA_SOUND_ON, true)
        val vibOn = intent.getBooleanExtra(EXTRA_VIBRATION_ON, true)

        if (habitId.isBlank()) {
            finish()
            return
        }

        startRinging(soundOn, vibOn)

        val app = applicationContext as KairoApplication
        setContent {
            val prefs by app.container.preferencesState.collectAsState()
            val liveHabit by if (isPreview) {
                androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(null) }
            } else {
                app.container.habitRepository
                    .observeEvaluatedHabit(habitId)
                    .collectAsState(initial = null)
            }
            val isCompletedElsewhere = !isPreview && (
                liveHabit?.activeStatus == OccurrenceStatus.COMPLETED ||
                    liveHabit?.activeStatus == OccurrenceStatus.RESTORED
                )

            LaunchedEffect(isCompletedElsewhere) {
                if (isCompletedElsewhere) {
                    stopRinging()
                    finish()
                }
            }

            val minsRemaining = closesAtMillis?.let {
                ((it - System.currentTimeMillis()) / 60_000L).coerceAtLeast(0L)
            }

            KairoTheme(darkTheme = true, userReducedMotion = prefs?.reducedMotionOverride ?: false) {
                LaunchedEffect(Unit) {
                    delay(45_000L)
                    stopRinging()
                    finish()
                }

                IncomingHabitCallScreen(
                    habitName = habitName,
                    habitIcon = habitIcon,
                    habitCue = habitCue,
                    accent = Color(habitColor),
                    streak = streak,
                    isWeeklyTarget = isWeeklyTarget,
                    minsRemaining = minsRemaining,
                    snoozeMinutes = snoozeMinutes,
                    canCompleteNow = canCompleteNow,
                    isPreview = isPreview,
                    onAnswerComplete = {
                        stopRinging()
                        if (isPreview) {
                            finish()
                            return@IncomingHabitCallScreen
                        }
                        val km = getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && km?.isKeyguardLocked == true) {
                            runCatching { km.requestDismissKeyguard(this@HabitCallActivity, null) }
                        }
                        lifecycleScope.launch {
                            val occDate = occDateStr?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
                            when (val res = app.container.habitRepository.completeHabit(
                                habitId = habitId,
                                source = CompletionSource.NOTIFICATION,
                                targetDate = occDate
                            )) {
                                is app.kairo.data.ToggleResult.Blocked -> {
                                    app.container.habitRepository.getEvaluatedHabit(habitId)?.habit?.let { h ->
                                        KairoNotificationHelper.showBlockedCompletionNotice(this@HabitCallActivity, h, res.reason)
                                    }
                                }
                                else -> {
                                    KairoNotificationHelper.dismissHabitNotification(this@HabitCallActivity, habitId)
                                    KairoAlarmScheduler.cancelSnoozesForHabit(this@HabitCallActivity, habitId)
                                }
                            }
                            finish()
                        }
                    },
                    onDeclineSnooze = { mins ->
                        stopRinging()
                        if (isPreview) {
                            finish()
                            return@IncomingHabitCallScreen
                        }
                        KairoNotificationHelper.dismissHabitNotification(this@HabitCallActivity, habitId)
                        KairoAlarmScheduler.scheduleSnooze(
                            context = this@HabitCallActivity,
                            habitId = habitId,
                            reminderId = reminderId,
                            snoozeMinutes = mins,
                            now = app.container.timeProvider.instant()
                        )
                        finish()
                    }
                )
            }
        }
    }

    private fun startRinging(soundOn: Boolean, vibOn: Boolean) {
        if (soundOn) {
            runCatching {
                val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
                    ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                    ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
                if (uri != null) {
                    mediaPlayer = MediaPlayer().apply {
                        setAudioAttributes(
                            AudioAttributes.Builder()
                                .setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE)
                                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                                .build()
                        )
                        setDataSource(this@HabitCallActivity, uri)
                        isLooping = true
                        prepare()
                        start()
                    }
                }
            }
        }
        if (vibOn) {
            runCatching {
                val vib = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    (getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager).defaultVibrator
                } else {
                    @Suppress("DEPRECATION")
                    getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
                }
                vibrator = vib
                val pattern = longArrayOf(0, 500, 700, 500, 700)
                vib.vibrate(VibrationEffect.createWaveform(pattern, 0))
            }
        }
    }

    private fun stopRinging() {
        runCatching {
            mediaPlayer?.stop()
            mediaPlayer?.release()
        }
        mediaPlayer = null
        runCatching { vibrator?.cancel() }
        vibrator = null
    }

    override fun onDestroy() {
        stopRinging()
        super.onDestroy()
    }

    companion object {
        const val EXTRA_HABIT_NAME = "extra_habit_name"
        const val EXTRA_HABIT_ICON = "extra_habit_icon"
        const val EXTRA_HABIT_COLOR = "extra_habit_color"
        const val EXTRA_STREAK = "extra_streak"
        const val EXTRA_SOUND_ON = "extra_sound_on"
        const val EXTRA_VIBRATION_ON = "extra_vibration_on"
        const val EXTRA_HABIT_CUE = "extra_habit_cue"
        const val EXTRA_CLOSES_AT_MILLIS = "extra_closes_at_millis"
        const val EXTRA_IS_WEEKLY_TARGET = "extra_is_weekly_target"
        const val EXTRA_CAN_COMPLETE_NOW = "extra_can_complete_now"
        const val EXTRA_IS_PREVIEW = "extra_is_preview"
    }
}

@Composable
private fun IncomingHabitCallScreen(
    habitName: String,
    habitIcon: String,
    habitCue: String,
    accent: Color,
    streak: Int,
    isWeeklyTarget: Boolean,
    minsRemaining: Long?,
    snoozeMinutes: Int,
    canCompleteNow: Boolean,
    isPreview: Boolean,
    onAnswerComplete: () -> Unit,
    onDeclineSnooze: (Int) -> Unit
) {
    val colors = KairoTheme.colors
    val reducedMotion = KairoTheme.reducedMotion
    val pulse by if (reducedMotion) {
        androidx.compose.runtime.remember { androidx.compose.runtime.mutableFloatStateOf(1f) }
    } else {
        rememberInfiniteTransition(label = "callPulse").animateFloat(
            initialValue = 0.85f,
            targetValue = 1.25f,
            animationSpec = infiniteRepeatable(
                animation = tween(1200),
                repeatMode = RepeatMode.Reverse
            ),
            label = "ringScale"
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = KairoSpacing.xl, vertical = KairoSpacing.xxl),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Spacer(Modifier.height(KairoSpacing.xl))
            Text(
                text = if (isPreview) "HABIT CALL PREVIEW" else "HABIT CALL",
                style = KairoTheme.typography.metadata,
                color = accent
            )
            Text(
                text = habitName,
                style = KairoTheme.typography.display,
                color = colors.textPrimary
            )
            if (habitCue.isNotBlank()) {
                Text(
                    text = habitCue,
                    style = KairoTheme.typography.secondary,
                    color = colors.textSecondary
                )
            }
            val metaParts = buildList {
                if (streak > 0) add(if (isWeeklyTarget) "${streak}w streak" else "${streak}d streak")
                if (minsRemaining != null && minsRemaining <= 120L) add("Closes in ${minsRemaining}m")
            }
            if (metaParts.isNotEmpty()) {
                Text(
                    text = metaParts.joinToString(" \u00B7 "),
                    style = KairoTheme.typography.numericBadge,
                    color = if (minsRemaining != null && minsRemaining <= 30L) colors.accentSecondary else colors.textSecondary
                )
            }
        }

        Box(
            modifier = Modifier.size(160.dp),
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                drawCircle(
                    color = accent.copy(alpha = 0.22f),
                    radius = (size.minDimension / 2f) * (pulse / 1.25f),
                    style = Stroke(width = 2.dp.toPx())
                )
                drawCircle(
                    color = accent.copy(alpha = 0.14f),
                    radius = (size.minDimension / 2.7f)
                )
            }
            Image(
                painter = painterResource(HabitIcons.drawableFor(habitIcon)),
                contentDescription = habitName,
                colorFilter = ColorFilter.tint(accent),
                modifier = Modifier.size(52.dp)
            )
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(KairoSpacing.md)
        ) {
            if (!isPreview && snoozeMinutes > 5) {
                Text(
                    text = "Quick snooze 5m",
                    style = KairoTheme.typography.metadata,
                    color = colors.textSecondary,
                    modifier = Modifier
                        .clip(CircleShape)
                        .clickable { onDeclineSnooze(5) }
                        .padding(horizontal = 14.dp, vertical = 8.dp)
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = KairoSpacing.lg),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(
                        modifier = Modifier
                            .size(72.dp)
                            .clip(CircleShape)
                            .background(colors.statusMissed)
                            .clickable { onDeclineSnooze(snoozeMinutes) }
                            .semantics { contentDescription = "Snooze $snoozeMinutes minutes" },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = KairoIcons.Snooze,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                    Text(
                        text = if (isPreview) "Dismiss" else "Snooze ${snoozeMinutes}m",
                        style = KairoTheme.typography.secondary,
                        color = colors.textSecondary
                    )
                }

                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(
                        modifier = Modifier
                            .size(72.dp)
                            .clip(CircleShape)
                            .background(if (canCompleteNow) colors.accentPrimary else colors.surfaceElevated)
                            .clickable(onClick = onAnswerComplete)
                            .semantics { contentDescription = if (canCompleteNow) "Answer and complete $habitName" else "Dismiss" },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (canCompleteNow) KairoIcons.Check else KairoIcons.Back,
                            contentDescription = null,
                            tint = if (canCompleteNow) colors.onAccentPrimary else colors.textPrimary,
                            modifier = Modifier.size(30.dp)
                        )
                    }
                    Text(
                        text = if (canCompleteNow) "Complete" else "Close",
                        style = KairoTheme.typography.secondary,
                        color = colors.textPrimary
                    )
                }
            }
        }
    }
}
