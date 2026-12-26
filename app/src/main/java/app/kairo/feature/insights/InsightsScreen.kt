package app.kairo.feature.insights

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import app.kairo.core.designsystem.KairoButtonStyles
import app.kairo.core.designsystem.KairoIcons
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
import java.io.File
import java.io.FileOutputStream
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

enum class InsightsRange(val label: String, val days: Long?) {
    DAYS_7("7D", 7),
    DAYS_30("30D", 30),
    DAYS_90("90D", 90),
    ALL("All", null)
}

private data class WeekdayMetric(
    val day: DayOfWeek,
    val rate: Float?,
    val done: Int,
    val missed: Int
)

private data class TrendDayMetric(
    val date: LocalDate,
    val rate: Float?,
    val done: Int,
    val missed: Int
)

@Composable
fun InsightsScreen(
    today: LocalDate,
    evaluatedHabits: List<EvaluatedHabitState>,
    bundlesById: Map<String, HabitBundle>,
    selectedRange: InsightsRange = InsightsRange.DAYS_30,
    onRangeChange: ((InsightsRange) -> Unit)? = null,
    selectedHabitId: String? = null,
    onHabitFilterChange: ((String?) -> Unit)? = null,
    onOpenHabitDetails: (String) -> Unit,
    onNavigateToToday: () -> Unit = {}
) {
    val colors = KairoTheme.colors
    val context = LocalContext.current
    var rangeState by remember(selectedRange) { mutableStateOf(selectedRange) }
    var habitFilterState by remember(selectedHabitId) { mutableStateOf(selectedHabitId) }
    var inspectedTrendIdx by remember { mutableStateOf<Int?>(null) }
    var inspectedWeekday by remember { mutableStateOf<DayOfWeek?>(null) }

    val activeRange = if (onRangeChange != null) selectedRange else rangeState
    val activeHabitId = if (onHabitFilterChange != null) selectedHabitId else habitFilterState

    val scopedHabits = remember(evaluatedHabits, activeHabitId) {
        if (activeHabitId == null) evaluatedHabits
        else evaluatedHabits.filter { it.habit.id == activeHabitId }
    }

    val rangeStart = remember(today, activeRange) {
        activeRange.days?.let { today.minusDays(it - 1) }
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

    val bestCurrentHabit = scopedHabits.maxByOrNull { it.metrics.currentStreak }
    val bestLongestHabit = scopedHabits.maxByOrNull { it.metrics.longestStreak }
    val avg14dStability = if (scopedHabits.isEmpty()) 0f else {
        scopedHabits.map { it.metrics.consistency14d }.average().toFloat()
    }

    val trendPoints = remember(scopedOccurrences, today, activeRange) {
        val spanDays = (activeRange.days ?: 30L).coerceAtMost(30L).toInt()
        val start = today.minusDays((spanDays - 1).toLong())
        val occByDate = scopedOccurrences.groupBy { it.localDate }
        (0 until spanDays).map { offset ->
            val d = start.plusDays(offset.toLong())
            val dayOccs = occByDate[d].orEmpty()
            val done = dayOccs.count { it.status == OccurrenceStatus.COMPLETED || it.status == OccurrenceStatus.RESTORED }
            val miss = dayOccs.count { it.status == OccurrenceStatus.MISSED }
            val denom = done + miss
            TrendDayMetric(d, if (denom == 0) null else done.toFloat() / denom.toFloat(), done, miss)
        }
    }

    val weekdayStats = remember(scopedOccurrences) {
        DayOfWeek.entries.map { dow ->
            val dayOccs = scopedOccurrences.filter { it.localDate.dayOfWeek == dow }
            val done = dayOccs.count { it.status == OccurrenceStatus.COMPLETED || it.status == OccurrenceStatus.RESTORED }
            val miss = dayOccs.count { it.status == OccurrenceStatus.MISSED }
            val denom = done + miss
            WeekdayMetric(dow, if (denom == 0) null else done.toFloat() / denom.toFloat(), done, miss)
        }
    }
    val bestWeekday = weekdayStats
        .filter { (it.rate ?: 0f) > 0f }
        .maxWithOrNull(compareBy<WeekdayMetric> { it.rate ?: 0f }.thenBy { it.done })
        ?.day

    val widgetCompletions = scopedCompletions.count { it.completionSource == CompletionSource.WIDGET }
    val appCompletions = scopedCompletions.count { it.completionSource == CompletionSource.APPLICATION }
    val notifCompletions = scopedCompletions.count { it.completionSource == CompletionSource.NOTIFICATION }
    val manualCompletions = scopedCompletions.count { it.completionSource == CompletionSource.MANUAL_CORRECTION }

    // Real behavioral takeaways computed directly from Room completions
    val peakHourSummary = remember(scopedCompletions) {
        val timed = scopedCompletions.filter { !it.restored }
        if (timed.isEmpty()) null
        else {
            val zone = ZoneId.systemDefault()
            val topHour = timed
                .map { Instant.ofEpochMilli(it.completedAt).atZone(zone).hour }
                .groupingBy { it }
                .eachCount()
                .maxByOrNull { it.value }
                ?.key
            topHour?.let { hr ->
                val startT = LocalTime.of(hr, 0)
                val endT = LocalTime.of((hr + 1) % 24, 0)
                "${KairoFormatters.formatTime(startT)} - ${KairoFormatters.formatTime(endT)}"
            }
        }
    }
    val widgetSharePct = remember(scopedCompletions) {
        if (scopedCompletions.isEmpty()) null
        else (widgetCompletions * 100) / scopedCompletions.size
    }
    val moodBreakdown = remember(scopedCompletions) {
        scopedCompletions
            .map { it.moodTag.trim() }
            .filter { it.isNotBlank() }
            .groupingBy { it }
            .eachCount()
            .entries
            .sortedByDescending { it.value }
            .take(3)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
    ) {
        KairoTopBar(
            title = "Insights",
            actions = {
                if (completedCount > 0) {
                    OutlinedButton(
                        onClick = {
                            shareMilestoneSummaryCard(
                                context = context,
                                rangeLabel = activeRange.label,
                                completed = completedCount,
                                ratePct = (overallRate * 100).toInt(),
                                bestStreakText = KairoFormatters.formatBestActive(bestLongestHabit),
                                widgetSharePct = widgetSharePct ?: 0,
                                topHabitName = scopedHabits.maxByOrNull { it.metrics.totalCompletions }?.habit?.name ?: "Kairo"
                            )
                        },
                        border = KairoButtonStyles.subtleBorder(),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier.height(38.dp)
                    ) {
                        Text("Share", style = KairoTheme.typography.metadata, color = colors.accentPrimary)
                    }
                }
            }
        )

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
                        selected = activeRange == range,
                        onClick = {
                            rangeState = range
                            inspectedTrendIdx = null
                            onRangeChange?.invoke(range)
                        }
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
                        selected = activeHabitId == null,
                        onClick = {
                            habitFilterState = null
                            onHabitFilterChange?.invoke(null)
                        }
                    )
                    evaluatedHabits.forEach { eval ->
                        KairoFilterPill(
                            label = eval.habit.name,
                            selected = activeHabitId == eval.habit.id,
                            onClick = {
                                habitFilterState = eval.habit.id
                                onHabitFilterChange?.invoke(eval.habit.id)
                            }
                        )
                    }
                }
            }
        }

        HorizontalDivider(thickness = 0.5.dp, color = colors.borderMuted.copy(alpha = 0.5f))

        if (scopedHabits.isEmpty() || (rateDenominator == 0 && scopedCompletions.isEmpty())) {
            EmptyStateView(
                title = "No trends yet",
                body = "Complete your first habit to unlock timing patterns and consistency trends.",
                icon = KairoIcons.Insights,
                actionLabel = "Go to Today",
                onAction = onNavigateToToday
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
                            InsightKpi("14d Stability", "${(avg14dStability * 100).toInt()}%", colors.textPrimary, Modifier.weight(1f))
                            InsightKpi("Longest", KairoFormatters.formatBestActive(bestLongestHabit), colors.textPrimary, Modifier.weight(1f))
                        }
                        Row(modifier = Modifier.fillMaxWidth()) {
                            InsightKpi("Done", "$completedCount", colors.statusCompleted, Modifier.weight(1f))
                            InsightKpi("Missed", "$missedCount", colors.statusMissed, Modifier.weight(1f))
                            InsightKpi("Best Current", KairoFormatters.formatBestActive(bestCurrentHabit), colors.statusRestored, Modifier.weight(1f))
                        }
                    }
                }

                // Synthesized local behavioral takeaways
                if (peakHourSummary != null || widgetSharePct != null || moodBreakdown.isNotEmpty()) {
                    item {
                        HorizontalDivider(thickness = 0.5.dp, color = colors.borderMuted.copy(alpha = 0.6f))
                        Spacer(Modifier.height(KairoSpacing.md))
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("PATTERNS", style = KairoTheme.typography.metadata, color = colors.textMuted)
                            if (peakHourSummary != null) {
                                PatternLine("Peak rhythm", peakHourSummary, colors.accentPrimary)
                            }
                            if (widgetSharePct != null) {
                                PatternLine("Home widget usage", "$widgetSharePct% done from widget", colors.statusCompleted)
                            }
                            if (bestWeekday != null) {
                                PatternLine("Strongest weekday", KairoFormatters.dayShortLabel(bestWeekday), colors.textPrimary)
                            }
                            if (moodBreakdown.isNotEmpty()) {
                                PatternLine(
                                    "Top feelings",
                                    moodBreakdown.joinToString(", ") { "${it.key} (${it.value})" },
                                    colors.accentSecondary
                                )
                            }
                        }
                    }
                }

                item {
                    HorizontalDivider(thickness = 0.5.dp, color = colors.borderMuted.copy(alpha = 0.6f))
                    Spacer(Modifier.height(KairoSpacing.md))
                    Column(verticalArrangement = Arrangement.spacedBy(KairoSpacing.sm)) {
                        val inspectedTrend = inspectedTrendIdx?.let { trendPoints.getOrNull(it) }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("TREND (${trendPoints.size}D)", style = KairoTheme.typography.metadata, color = colors.textMuted)
                            if (inspectedTrend != null) {
                                val pctTxt = inspectedTrend.rate?.let { "${(it * 100).toInt()}%" } ?: "-"
                                Text(
                                    text = "${KairoFormatters.formatShortDate(inspectedTrend.date)}: ${inspectedTrend.done} done ($pctTxt)",
                                    style = KairoTheme.typography.numericBadge,
                                    color = colors.accentPrimary
                                )
                            }
                        }
                        val accent = colors.accentPrimary
                        val highlight = colors.accentSecondary
                        val emptyTrack = colors.surfaceSecondary
                        Canvas(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(96.dp)
                                .pointerInput(trendPoints) {
                                    detectTapGestures { offset ->
                                        val count = trendPoints.size.coerceAtLeast(1)
                                        val idx = ((offset.x / size.width) * count).toInt().coerceIn(0, count - 1)
                                        inspectedTrendIdx = if (inspectedTrendIdx == idx) null else idx
                                    }
                                }
                        ) {
                            val count = trendPoints.size.coerceAtLeast(1)
                            val gap = 4.dp.toPx()
                            val barWidth = ((size.width - gap * (count - 1)) / count).coerceAtLeast(2f)
                            trendPoints.forEachIndexed { idx, point ->
                                val x = idx * (barWidth + gap)
                                val isSel = inspectedTrendIdx == idx
                                drawRoundRect(
                                    color = emptyTrack,
                                    topLeft = Offset(x, 0f),
                                    size = Size(barWidth, size.height),
                                    cornerRadius = CornerRadius(3.dp.toPx())
                                )
                                val valRate = point.rate
                                if (valRate != null && valRate > 0f) {
                                    val h = (size.height * valRate).coerceAtLeast(5.dp.toPx())
                                    drawRoundRect(
                                        color = if (isSel) highlight else accent,
                                        topLeft = Offset(x, size.height - h),
                                        size = Size(barWidth, h),
                                        cornerRadius = CornerRadius(3.dp.toPx())
                                    )
                                }
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = KairoFormatters.formatShortDate(trendPoints.first().date),
                                style = KairoTheme.typography.metadata,
                                color = colors.textMuted
                            )
                            Text(
                                text = KairoFormatters.formatShortDate(trendPoints.last().date),
                                style = KairoTheme.typography.metadata,
                                color = colors.textMuted
                            )
                        }
                    }
                }

                item {
                    HorizontalDivider(thickness = 0.5.dp, color = colors.borderMuted.copy(alpha = 0.6f))
                    Spacer(Modifier.height(KairoSpacing.md))
                    Column(verticalArrangement = Arrangement.spacedBy(KairoSpacing.sm)) {
                        val activeDayStat = inspectedWeekday?.let { d -> weekdayStats.firstOrNull { it.day == d } }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("WEEKDAYS", style = KairoTheme.typography.metadata, color = colors.textMuted)
                            val rightText = when {
                                activeDayStat != null && activeDayStat.rate != null ->
                                    "${KairoFormatters.dayShortLabel(activeDayStat.day)}: ${activeDayStat.done}/${activeDayStat.done + activeDayStat.missed}"
                                activeDayStat != null -> "${KairoFormatters.dayShortLabel(activeDayStat.day)}: No data"
                                bestWeekday != null -> "Best: ${KairoFormatters.dayShortLabel(bestWeekday)}"
                                else -> ""
                            }
                            if (rightText.isNotEmpty()) {
                                Text(rightText, style = KairoTheme.typography.numericBadge, color = colors.accentPrimary)
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth().height(106.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.Bottom
                        ) {
                            weekdayStats.forEach { stat ->
                                val pct = stat.rate
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clickable {
                                            inspectedWeekday = if (inspectedWeekday == stat.day) null else stat.day
                                        },
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Bottom
                                ) {
                                    Text(
                                        text = if (pct == null) "-" else "${(pct * 100).toInt()}%",
                                        style = KairoTheme.typography.metadata,
                                        color = if (pct == null) colors.textMuted else colors.textSecondary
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
                                        if (pct != null && pct > 0f) {
                                            val barColor = when {
                                                inspectedWeekday == stat.day -> colors.accentSecondary
                                                stat.day == bestWeekday -> colors.accentPrimary
                                                else -> colors.statusCompleted
                                            }
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height((60f * pct).dp.coerceAtLeast(5.dp))
                                                    .clip(RoundedCornerShape(4.dp))
                                                    .background(barColor)
                                            )
                                        }
                                    }
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        text = KairoFormatters.dayShortLabel(stat.day).take(2),
                                        style = KairoTheme.typography.metadata,
                                        color = if (inspectedWeekday == stat.day) colors.accentPrimary else colors.textPrimary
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
                                    "${eval.metrics.totalCompletions} done | ${eval.metrics.totalMissed} missed | Best ${KairoFormatters.formatStreakUnit(eval.metrics.longestStreak, eval.metrics.isWeeklyTargetHabit)}",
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

private fun shareMilestoneSummaryCard(
    context: Context,
    rangeLabel: String,
    completed: Int,
    ratePct: Int,
    bestStreakText: String,
    widgetSharePct: Int,
    topHabitName: String
) {
    runCatching {
        val width = 900
        val height = 520
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = android.graphics.Canvas(bitmap)
        canvas.drawColor(0xFF101311.toInt())

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFC7E86A.toInt()
            textSize = 28f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val heroPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFF3F1E8.toInt()
            textSize = 64f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFA5ADA1.toInt()
            textSize = 30f
            typeface = Typeface.SANS_SERIF
        }
        val accentPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFC7E86A.toInt()
            strokeWidth = 6f
        }

        canvas.drawText("KAIRO | $rangeLabel SNAPSHOT", 64f, 92f, titlePaint)
        canvas.drawText("$ratePct% Completion", 64f, 196f, heroPaint)
        canvas.drawText("$completed completions | Best streak $bestStreakText", 64f, 268f, bodyPaint)
        canvas.drawText("Top habit: $topHabitName | $widgetSharePct% from widget", 64f, 326f, bodyPaint)
        canvas.drawLine(64f, 390f, width - 64f, 390f, accentPaint)
        canvas.drawText("Offline local habit tracking", 64f, 444f, bodyPaint)

        val dir = File(context.cacheDir, "shares").apply { mkdirs() }
        val file = File(dir, "kairo_snapshot.png")
        FileOutputStream(file).use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(
                Intent.EXTRA_TEXT,
                "Kairo ($rangeLabel): $ratePct% completion, $completed done, best streak $bestStreakText ($topHabitName)"
            )
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(Intent.createChooser(shareIntent, "Share summary").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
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
private fun PatternLine(label: String, value: String, tone: Color) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = KairoTheme.typography.secondary, color = KairoTheme.colors.textSecondary)
        Spacer(Modifier.width(12.dp))
        Text(value, style = KairoTheme.typography.bodyStrong, color = tone)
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
