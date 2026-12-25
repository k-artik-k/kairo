package app.kairo.feature.insights

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import app.kairo.core.designsystem.KairoSpacing
import app.kairo.core.designsystem.KairoTheme
import app.kairo.core.model.CompletionSource
import app.kairo.core.model.HabitBundle
import app.kairo.core.model.OccurrenceStatus
import app.kairo.core.scheduling.EvaluatedHabitState
import app.kairo.feature.common.EmptyStateView
import app.kairo.feature.common.HabitIconBadge
import app.kairo.feature.common.KairoFilterPill
import app.kairo.feature.common.KairoFormatters
import app.kairo.feature.common.KairoTopBar
import java.time.DayOfWeek
import java.time.LocalDate

enum class InsightsRange(val label: String, val days: Long?) {
    DAYS_7("7D", 7),
    DAYS_30("30D", 30),
    DAYS_90("90D", 90),
    ALL("All", null)
}

@Composable
fun InsightsScreen(
    today: LocalDate,
    evaluatedHabits: List<EvaluatedHabitState>,
    bundlesById: Map<String, HabitBundle>,
    onOpenHabitDetails: (String) -> Unit
) {
    val colors = KairoTheme.colors
    var selectedRange by remember { mutableStateOf(InsightsRange.DAYS_30) }
    var selectedHabitId by remember { mutableStateOf<String?>(null) }

    val scopedHabits = remember(evaluatedHabits, selectedHabitId) {
        if (selectedHabitId == null) evaluatedHabits
        else evaluatedHabits.filter { it.habit.id == selectedHabitId }
    }

    val rangeStart = remember(today, selectedRange) {
        selectedRange.days?.let { today.minusDays(it - 1) }
    }

    val scopedOccurrences = remember(scopedHabits, rangeStart) {
        scopedHabits.flatMap { eval ->
            eval.occurrencesByDate.values.filter { occ ->
                rangeStart == null || !occ.localDate.isBefore(rangeStart)
            }
        }
    }

    val scopedCompletions = remember(scopedHabits, bundlesById, rangeStart) {
        scopedHabits.flatMap { eval ->
            bundlesById[eval.habit.id]?.completions.orEmpty().filter { c ->
                rangeStart == null || !c.localDate.isBefore(rangeStart)
            }
        }
    }

    val completedCount = scopedOccurrences.count {
        it.status == OccurrenceStatus.COMPLETED || it.status == OccurrenceStatus.RESTORED
    }
    val missedCount = scopedOccurrences.count { it.status == OccurrenceStatus.MISSED }
    val restoredCount = scopedOccurrences.count { it.status == OccurrenceStatus.RESTORED }
    val excusedCount = scopedOccurrences.count { it.status == OccurrenceStatus.EXCUSED }
    val rateDenominator = completedCount + missedCount
    val overallRate = if (rateDenominator == 0) 0f else completedCount.toFloat() / rateDenominator.toFloat()

    val bestCurrentStreak = scopedHabits.maxOfOrNull { it.metrics.currentStreak } ?: 0
    val bestLongestStreak = scopedHabits.maxOfOrNull { it.metrics.longestStreak } ?: 0
    val successfulPeriods = scopedHabits.sumOf { it.metrics.successfulPeriods }

    val trendPoints = remember(scopedOccurrences, today, selectedRange) {
        val spanDays = (selectedRange.days ?: 30L).coerceAtMost(30L).toInt()
        val start = today.minusDays((spanDays - 1).toLong())
        val occByDate = scopedOccurrences.groupBy { it.localDate }
        (0 until spanDays).map { offset ->
            val d = start.plusDays(offset.toLong())
            val dayOccs = occByDate[d].orEmpty()
            val done = dayOccs.count { it.status == OccurrenceStatus.COMPLETED || it.status == OccurrenceStatus.RESTORED }
            val miss = dayOccs.count { it.status == OccurrenceStatus.MISSED }
            val denom = done + miss
            d to if (denom == 0) null else done.toFloat() / denom.toFloat()
        }
    }

    val weekdayStats = remember(scopedOccurrences) {
        DayOfWeek.entries.map { dow ->
            val dayOccs = scopedOccurrences.filter { it.localDate.dayOfWeek == dow }
            val done = dayOccs.count { it.status == OccurrenceStatus.COMPLETED || it.status == OccurrenceStatus.RESTORED }
            val miss = dayOccs.count { it.status == OccurrenceStatus.MISSED }
            val denom = done + miss
            dow to if (denom == 0) 0f else done.toFloat() / denom.toFloat()
        }
    }
    val bestWeekday = weekdayStats.maxByOrNull { it.second }?.takeIf { it.second > 0f }?.first

    val widgetCompletions = scopedCompletions.count { it.completionSource == CompletionSource.WIDGET }
    val appCompletions = scopedCompletions.count { it.completionSource == CompletionSource.APPLICATION }
    val notifCompletions = scopedCompletions.count { it.completionSource == CompletionSource.NOTIFICATION }
    val manualCompletions = scopedCompletions.count { it.completionSource == CompletionSource.MANUAL_CORRECTION }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
    ) {
        KairoTopBar(title = "Insights")

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = KairoSpacing.screenHorizontal, vertical = KairoSpacing.sm),
            verticalArrangement = Arrangement.spacedBy(KairoSpacing.xs)
        ) {
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(KairoSpacing.xs)
            ) {
                InsightsRange.entries.forEach { range ->
                    KairoFilterPill(
                        label = range.label,
                        selected = selectedRange == range,
                        onClick = { selectedRange = range }
                    )
                }
            }

            if (evaluatedHabits.isNotEmpty()) {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(KairoSpacing.xs)
                ) {
                    KairoFilterPill(
                        label = "All",
                        selected = selectedHabitId == null,
                        onClick = { selectedHabitId = null }
                    )
                    evaluatedHabits.forEach { eval ->
                        KairoFilterPill(
                            label = eval.habit.name,
                            selected = selectedHabitId == eval.habit.id,
                            onClick = { selectedHabitId = eval.habit.id }
                        )
                    }
                }
            }
        }

        HorizontalDivider(thickness = 0.5.dp, color = colors.borderMuted.copy(alpha = 0.5f))

        if (scopedHabits.isEmpty() || (rateDenominator == 0 && scopedCompletions.isEmpty())) {
            EmptyStateView(
                title = "No data yet",
                body = ""
            )
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    horizontal = KairoSpacing.screenHorizontal,
                    vertical = KairoSpacing.md
                ),
                verticalArrangement = Arrangement.spacedBy(KairoSpacing.lg)
            ) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(KairoSpacing.sm)) {
                        Row(modifier = Modifier.fillMaxWidth()) {
                            InsightKpi("Completion", "${(overallRate * 100).toInt()}%", colors.accentPrimary, Modifier.weight(1f))
                            InsightKpi("Current", "${bestCurrentStreak}d", colors.textPrimary, Modifier.weight(1f))
                            InsightKpi("Longest", "${bestLongestStreak}d", colors.textPrimary, Modifier.weight(1f))
                        }
                        Row(modifier = Modifier.fillMaxWidth()) {
                            InsightKpi("Done", "$completedCount", colors.statusCompleted, Modifier.weight(1f))
                            InsightKpi("Missed", "$missedCount", colors.statusMissed, Modifier.weight(1f))
                            InsightKpi("Periods", "$successfulPeriods", colors.statusRestored, Modifier.weight(1f))
                        }
                    }
                }

                item {
                    HorizontalDivider(thickness = 0.5.dp, color = colors.borderMuted.copy(alpha = 0.6f))
                    Spacer(Modifier.height(KairoSpacing.md))
                    Column(verticalArrangement = Arrangement.spacedBy(KairoSpacing.sm)) {
                        Text("TREND (${trendPoints.size}D)", style = KairoTheme.typography.metadata, color = colors.textMuted)
                        val accent = colors.accentPrimary
                        val emptyTrack = colors.surfaceSecondary
                        Canvas(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(96.dp)
                        ) {
                            val count = trendPoints.size.coerceAtLeast(1)
                            val gap = 4.dp.toPx()
                            val barWidth = ((size.width - gap * (count - 1)) / count).coerceAtLeast(2f)
                            trendPoints.forEachIndexed { idx, (_, value) ->
                                val x = idx * (barWidth + gap)
                                drawRoundRect(
                                    color = emptyTrack,
                                    topLeft = Offset(x, 0f),
                                    size = Size(barWidth, size.height),
                                    cornerRadius = CornerRadius(3.dp.toPx())
                                )
                                if (value != null && value > 0f) {
                                    val h = (size.height * value).coerceAtLeast(5.dp.toPx())
                                    drawRoundRect(
                                        color = accent,
                                        topLeft = Offset(x, size.height - h),
                                        size = Size(barWidth, h),
                                        cornerRadius = CornerRadius(3.dp.toPx())
                                    )
                                }
                            }
                        }
                    }
                }

                item {
                    HorizontalDivider(thickness = 0.5.dp, color = colors.borderMuted.copy(alpha = 0.6f))
                    Spacer(Modifier.height(KairoSpacing.md))
                    Column(verticalArrangement = Arrangement.spacedBy(KairoSpacing.sm)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("WEEKDAYS", style = KairoTheme.typography.metadata, color = colors.textMuted)
                            if (bestWeekday != null) {
                                Text(
                                    "Best: ${KairoFormatters.dayShortLabel(bestWeekday)}",
                                    style = KairoTheme.typography.numericBadge,
                                    color = colors.accentPrimary
                                )
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth().height(106.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.Bottom
                        ) {
                            weekdayStats.forEach { (dow, pct) ->
                                Column(
                                    modifier = Modifier.weight(1f),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Bottom
                                ) {
                                    Text(
                                        text = "${(pct * 100).toInt()}%",
                                        style = KairoTheme.typography.metadata,
                                        color = colors.textSecondary
                                    )
                                    Spacer(Modifier.height(4.dp))
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(60.dp)
                                            .clip(RoundedCornerShape(4.dp))
                                            .background(colors.surfaceSecondary),
                                        contentAlignment = Alignment.BottomCenter
                                    ) {
                                        if (pct > 0f) {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height((60f * pct).dp.coerceAtLeast(5.dp))
                                                    .clip(RoundedCornerShape(4.dp))
                                                    .background(if (dow == bestWeekday) colors.accentPrimary else colors.statusCompleted)
                                            )
                                        }
                                    }
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        text = KairoFormatters.dayShortLabel(dow).take(2),
                                        style = KairoTheme.typography.metadata,
                                        color = colors.textPrimary
                                    )
                                }
                            }
                        }
                    }
                }

                item {
                    HorizontalDivider(thickness = 0.5.dp, color = colors.borderMuted.copy(alpha = 0.6f))
                    Spacer(Modifier.height(KairoSpacing.md))
                    Column(verticalArrangement = Arrangement.spacedBy(KairoSpacing.sm)) {
                        Text("SOURCES", style = KairoTheme.typography.metadata, color = colors.textMuted)
                        val totalEvents = widgetCompletions + appCompletions + notifCompletions + manualCompletions + missedCount
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(colors.surfaceSecondary)
                        ) {
                            if (widgetCompletions > 0) Box(Modifier.weight(widgetCompletions.toFloat()).height(8.dp).background(colors.accentPrimary))
                            if (appCompletions > 0) Box(Modifier.weight(appCompletions.toFloat()).height(8.dp).background(colors.statusCompleted))
                            if (notifCompletions > 0) Box(Modifier.weight(notifCompletions.toFloat()).height(8.dp).background(colors.accentSecondary))
                            if (manualCompletions > 0) Box(Modifier.weight(manualCompletions.toFloat()).height(8.dp).background(colors.statusRestored))
                            if (missedCount > 0) Box(Modifier.weight(missedCount.toFloat()).height(8.dp).background(colors.statusMissed))
                            if (totalEvents == 0) Spacer(Modifier.weight(1f))
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            SourceLegendRow("Widget completions", widgetCompletions, colors.accentPrimary)
                            SourceLegendRow("App completions", appCompletions, colors.statusCompleted)
                            SourceLegendRow("Notification actions", notifCompletions, colors.accentSecondary)
                            SourceLegendRow("Restored / manual ($restoredCount restored, $excusedCount excused)", manualCompletions, colors.statusRestored)
                            SourceLegendRow("Missed", missedCount, colors.statusMissed)
                        }
                    }
                }

                item {
                    HorizontalDivider(thickness = 0.5.dp, color = colors.borderMuted.copy(alpha = 0.6f))
                    Spacer(Modifier.height(KairoSpacing.sm))
                    Text("HABITS", style = KairoTheme.typography.metadata, color = colors.textMuted)
                }
                items(scopedHabits.sortedByDescending { it.metrics.completionPercentage }, key = { it.habit.id }) { eval ->
                    Column(modifier = Modifier.fillMaxWidth().clickable { onOpenHabitDetails(eval.habit.id) }) {
                        Row(
                            modifier = Modifier.padding(vertical = KairoSpacing.sm),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            HabitIconBadge(eval.habit.iconName, Color(eval.habit.colorHex), size = 34.dp, iconSize = 17.dp)
                            Spacer(Modifier.width(KairoSpacing.sm))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(eval.habit.name, style = KairoTheme.typography.bodyStrong, color = colors.textPrimary)
                                Text(
                                    "${eval.metrics.totalCompletions} done | ${eval.metrics.totalMissed} missed | Best ${eval.metrics.longestStreak}d",
                                    style = KairoTheme.typography.secondary,
                                    color = colors.textSecondary
                                )
                            }
                            Text(
                                "${(eval.metrics.completionPercentage * 100).toInt()}%",
                                style = KairoTheme.typography.numericMedium,
                                color = colors.accentPrimary
                            )
                        }
                        HorizontalDivider(thickness = 0.5.dp, color = colors.borderMuted.copy(alpha = 0.45f))
                    }
                }
            }
        }
    }
}

@Composable
private fun InsightKpi(
    label: String,
    value: String,
    tone: Color,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.padding(vertical = 4.dp)) {
        Text(value, style = KairoTheme.typography.numericMedium, color = tone)
        Text(label, style = KairoTheme.typography.metadata, color = KairoTheme.colors.textSecondary)
    }
}

@Composable
private fun SourceLegendRow(label: String, count: Int, color: Color) {
    val colors = KairoTheme.colors
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(color))
        Spacer(Modifier.width(8.dp))
        Text(label, style = KairoTheme.typography.secondary, color = colors.textSecondary, modifier = Modifier.weight(1f))
        Text("$count", style = KairoTheme.typography.numericBadge, color = colors.textPrimary)
    }
}
