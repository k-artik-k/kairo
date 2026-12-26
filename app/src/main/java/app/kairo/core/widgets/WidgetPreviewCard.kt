package app.kairo.core.widgets

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.kairo.R
import app.kairo.core.designsystem.HabitIcons
import app.kairo.core.designsystem.KairoSansFamily
import app.kairo.core.model.CompletedAppearance
import app.kairo.core.model.OccurrenceStatus
import app.kairo.core.model.WidgetConfig

enum class WidgetPreviewSize(val label: String, val widthDp: Int, val heightDp: Int) {
    COMPACT("Compact 2x1", 210, 70),
    SMALL("Small 2x2", 148, 148),
    MEDIUM("Medium 4x2", 290, 134),
    LARGE("Large 4x3", 290, 210)
}

@Composable
fun WidgetPreviewCard(
    config: WidgetConfig,
    habitName: String,
    habitIconName: String,
    currentStreak: Int,
    status: OccurrenceStatus,
    previewSize: WidgetPreviewSize,
    modifier: Modifier = Modifier,
    isWeeklyTarget: Boolean = false,
    habitCue: String = "",
    onPreviewToggleTap: (() -> Unit)? = null
) {
    val isDone = status == OccurrenceStatus.COMPLETED || status == OccurrenceStatus.RESTORED
    val baseBg = Color(config.backgroundColor)
    val accent = Color(config.accentColor)
    val baseText = Color(config.textColor)

    val containerBg = when {
        isDone && config.completedAppearance == CompletedAppearance.FILLED_ACCENT -> accent
        else -> baseBg
    }
    val primaryText = when {
        isDone && config.completedAppearance == CompletedAppearance.FILLED_ACCENT ->
            WidgetStateMapper.contrastContentOn(accent)
        else -> baseText
    }
    val chipBg = WidgetStateMapper.surfaceChipColor(containerBg)
    val statusLabel = when (status) {
        OccurrenceStatus.COMPLETED -> "Done"
        OccurrenceStatus.RESTORED -> "Restored"
        OccurrenceStatus.AVAILABLE -> "Ready"
        OccurrenceStatus.UPCOMING -> "Later"
        OccurrenceStatus.MISSED -> "Missed"
        OccurrenceStatus.PAUSED -> "Paused"
        OccurrenceStatus.EXCUSED -> "Excused"
    }
    val statusIcon = when (status) {
        OccurrenceStatus.COMPLETED -> R.drawable.ic_status_check
        OccurrenceStatus.RESTORED -> R.drawable.ic_status_restored
        OccurrenceStatus.AVAILABLE -> R.drawable.ic_status_open_ring
        OccurrenceStatus.UPCOMING -> R.drawable.ic_status_upcoming
        OccurrenceStatus.MISSED -> R.drawable.ic_status_missed
        OccurrenceStatus.PAUSED, OccurrenceStatus.EXCUSED -> R.drawable.ic_status_paused
    }
    val statusTone = when {
        isDone && config.completedAppearance == CompletedAppearance.FILLED_ACCENT -> primaryText
        isDone -> accent
        status == OccurrenceStatus.MISSED -> Color(0xFFEB7B6F)
        status == OccurrenceStatus.AVAILABLE -> accent
        else -> primaryText.copy(alpha = 0.72f)
    }
    val borderStroke = if (isDone && config.completedAppearance == CompletedAppearance.HIGHLIGHT_RING) {
        BorderStroke(2.dp, accent)
    } else {
        BorderStroke(1.dp, Color.White.copy(alpha = 0.1f))
    }

    val shape = RoundedCornerShape(config.cornerRadiusDp.dp)
    val padding = if (config.compactMode) 10.dp else 14.dp

    Surface(
        modifier = modifier
            .width(previewSize.widthDp.dp)
            .height(previewSize.heightDp.dp),
        shape = shape,
        color = containerBg,
        border = borderStroke,
        shadowElevation = 4.dp
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(if (onPreviewToggleTap != null) Modifier.clickable(onClick = onPreviewToggleTap) else Modifier)
                .padding(padding)
        ) {
            when (previewSize) {
                WidgetPreviewSize.COMPACT -> {
                    Row(
                        modifier = Modifier.fillMaxSize(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (config.showIcon) {
                            PreviewIconBadge(habitIconName, if (isDone && config.completedAppearance == CompletedAppearance.FILLED_ACCENT) primaryText else accent, chipBg, 28)
                            Spacer(Modifier.width(6.dp))
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = habitName,
                                fontFamily = KairoSansFamily,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 13.sp,
                                color = primaryText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (config.showStreak || config.showStatusLabel) {
                                val meta = buildList {
                                    if (config.showStreak) add(if (isWeeklyTarget) "${currentStreak}w" else "${currentStreak}d")
                                    if (config.showStatusLabel) add(statusLabel)
                                }.joinToString(" \u00B7 ")
                                Text(
                                    text = meta,
                                    fontFamily = KairoSansFamily,
                                    fontSize = 10.sp,
                                    color = primaryText.copy(alpha = 0.72f),
                                    maxLines = 1
                                )
                            }
                        }
                        Spacer(Modifier.width(6.dp))
                        PreviewActionPill(isDone, config.completedAppearance, accent, primaryText, Color(config.backgroundColor), statusIcon, statusTone, 40)
                    }
                }
                WidgetPreviewSize.SMALL -> {
                    Column(modifier = Modifier.fillMaxSize()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (config.showIcon) {
                                PreviewIconBadge(habitIconName, if (isDone && config.completedAppearance == CompletedAppearance.FILLED_ACCENT) primaryText else accent, chipBg, 32)
                            } else {
                                Spacer(Modifier.size(1.dp))
                            }
                            if (config.showStreak) {
                                PreviewStreakPill(currentStreak, primaryText, chipBg, verbose = false, isWeekly = isWeeklyTarget)
                            }
                        }
                        Spacer(Modifier.weight(1f))
                        Text(
                            text = habitName,
                            fontFamily = KairoSansFamily,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 14.sp,
                            color = primaryText,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (config.showStatusLabel) {
                            Text(
                                text = statusLabel,
                                fontFamily = KairoSansFamily,
                                fontSize = 11.sp,
                                color = statusTone,
                                maxLines = 1
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        PreviewActionBar(isDone, config.completedAppearance, accent, primaryText, chipBg, statusLabel, statusIcon, statusTone, 38)
                    }
                }
                WidgetPreviewSize.MEDIUM -> {
                    Row(
                        modifier = Modifier.fillMaxSize(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight(),
                            verticalArrangement = Arrangement.Center
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (config.showIcon) {
                                    PreviewIconBadge(habitIconName, if (isDone && config.completedAppearance == CompletedAppearance.FILLED_ACCENT) primaryText else accent, chipBg, 38)
                                    Spacer(Modifier.width(10.dp))
                                }
                                Column {
                                    Text(
                                        text = habitName,
                                        fontFamily = KairoSansFamily,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 16.sp,
                                        color = primaryText,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (config.showStatusLabel) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Image(
                                                painter = painterResource(statusIcon),
                                                contentDescription = null,
                                                colorFilter = ColorFilter.tint(statusTone),
                                                modifier = Modifier.size(12.dp)
                                            )
                                            Spacer(Modifier.width(4.dp))
                                            Text(
                                                text = statusLabel,
                                                fontFamily = KairoSansFamily,
                                                fontSize = 12.sp,
                                                color = statusTone
                                            )
                                        }
                                    }
                                }
                            }
                            if (config.showStreak) {
                                Spacer(Modifier.height(10.dp))
                                PreviewStreakPill(currentStreak, primaryText, chipBg, verbose = true, isWeekly = isWeeklyTarget)
                            }
                        }
                        Spacer(Modifier.width(12.dp))
                        PreviewActionPill(isDone, config.completedAppearance, accent, primaryText, Color(config.backgroundColor), statusIcon, statusTone, 64)
                    }
                }
                WidgetPreviewSize.LARGE -> {
                    Column(modifier = Modifier.fillMaxSize()) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (config.showIcon) {
                                PreviewIconBadge(habitIconName, if (isDone && config.completedAppearance == CompletedAppearance.FILLED_ACCENT) primaryText else accent, chipBg, 42)
                                Spacer(Modifier.width(12.dp))
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = habitName,
                                    fontFamily = KairoSansFamily,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 18.sp,
                                    color = primaryText,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (config.showStatusLabel) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Image(
                                            painter = painterResource(statusIcon),
                                            contentDescription = null,
                                            colorFilter = ColorFilter.tint(statusTone),
                                            modifier = Modifier.size(13.dp)
                                        )
                                        Spacer(Modifier.width(5.dp))
                                        Text(
                                            text = statusLabel,
                                            fontFamily = KairoSansFamily,
                                            fontSize = 12.sp,
                                            color = statusTone
                                        )
                                    }
                                }
                            }
                        }
                        if (habitCue.isNotBlank()) {
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = habitCue,
                                fontFamily = KairoSansFamily,
                                fontSize = 12.sp,
                                color = primaryText.copy(alpha = 0.72f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(Modifier.weight(1f))
                        if (config.showStreak) {
                            Row(verticalAlignment = Alignment.Bottom) {
                                Text(
                                    text = "$currentStreak",
                                    fontFamily = KairoSansFamily,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 32.sp,
                                    color = primaryText,
                                    style = androidx.compose.ui.text.TextStyle(fontFeatureSettings = "tnum")
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = if (isWeeklyTarget) "wk streak" else "day streak",
                                    fontFamily = KairoSansFamily,
                                    fontSize = 13.sp,
                                    color = primaryText.copy(alpha = 0.72f),
                                    modifier = Modifier.padding(bottom = 5.dp)
                                )
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        PreviewActionBar(isDone, config.completedAppearance, accent, primaryText, chipBg, statusLabel, statusIcon, statusTone, 46)
                    }
                }
            }
        }
    }
}

@Composable
private fun PreviewIconBadge(iconName: String, tint: Color, bg: Color, sizeDp: Int) {
    Box(
        modifier = Modifier
            .size(sizeDp.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(bg),
        contentAlignment = Alignment.Center
    ) {
        Image(
            painter = painterResource(HabitIcons.drawableFor(iconName)),
            contentDescription = null,
            colorFilter = ColorFilter.tint(tint),
            modifier = Modifier.size((sizeDp * 0.56f).dp)
        )
    }
}

@Composable
private fun PreviewStreakPill(
    streak: Int,
    textColor: Color,
    bg: Color,
    verbose: Boolean,
    isWeekly: Boolean = false
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(bg)
            .padding(horizontal = 9.dp, vertical = 4.dp)
    ) {
        val text = when {
            verbose && isWeekly -> if (streak == 1) "1 wk streak" else "$streak wk streak"
            verbose -> "$streak day streak"
            isWeekly -> "${streak}w"
            else -> "${streak}d"
        }
        Text(
            text = text,
            fontFamily = KairoSansFamily,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            color = textColor,
            style = androidx.compose.ui.text.TextStyle(fontFeatureSettings = "tnum")
        )
    }
}

@Composable
private fun PreviewActionPill(
    isDone: Boolean,
    appearance: CompletedAppearance,
    accent: Color,
    primaryText: Color,
    baseBg: Color,
    statusIcon: Int,
    statusTone: Color,
    sizeDp: Int
) {
    val filledDone = isDone && appearance == CompletedAppearance.FILLED_ACCENT
    val bg = when {
        filledDone -> WidgetStateMapper.contrastContentOn(accent).copy(alpha = 0.16f)
        isDone -> accent
        else -> WidgetStateMapper.surfaceChipColor(baseBg)
    }
    val tint = when {
        filledDone -> primaryText
        isDone -> WidgetStateMapper.contrastContentOn(accent)
        else -> statusTone
    }
    Box(
        modifier = Modifier
            .size(sizeDp.dp)
            .clip(RoundedCornerShape((sizeDp * 0.3f).dp))
            .background(bg)
            .then(
                if (isDone && appearance == CompletedAppearance.CHECK_BADGE) {
                    Modifier.border(2.dp, primaryText.copy(alpha = 0.2f), RoundedCornerShape((sizeDp * 0.3f).dp))
                } else Modifier
            ),
        contentAlignment = Alignment.Center
    ) {
        Image(
            painter = painterResource(if (isDone) R.drawable.ic_status_check else statusIcon),
            contentDescription = null,
            colorFilter = ColorFilter.tint(tint),
            modifier = Modifier.size((sizeDp * 0.44f).dp)
        )
    }
}

@Composable
private fun PreviewActionBar(
    isDone: Boolean,
    appearance: CompletedAppearance,
    accent: Color,
    primaryText: Color,
    chipBg: Color,
    statusLabel: String,
    statusIcon: Int,
    statusTone: Color,
    heightDp: Int
) {
    val filledDone = isDone && appearance == CompletedAppearance.FILLED_ACCENT
    val bg = if (filledDone) primaryText.copy(alpha = 0.14f) else accent
    val content = if (filledDone) primaryText else WidgetStateMapper.contrastContentOn(accent)
    val label = if (isDone) "Done, tap to undo" else "Complete"
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(heightDp.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(if (bg == chipBg) chipBg else bg)
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        Image(
            painter = painterResource(if (isDone) R.drawable.ic_status_check else statusIcon),
            contentDescription = null,
            colorFilter = ColorFilter.tint(if (isDone || bg == accent) content else statusTone),
            modifier = Modifier.size(15.dp)
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = label.ifBlank { statusLabel },
            fontFamily = KairoSansFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = 12.sp,
            color = content,
            maxLines = 1
        )
    }
}
