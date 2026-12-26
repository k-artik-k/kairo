package app.kairo.core.database

import androidx.room.TypeConverter
import app.kairo.core.model.AuditEventType
import app.kairo.core.model.CompletedAppearance
import app.kairo.core.model.CompletionSource
import app.kairo.core.model.FrequencyType
import app.kairo.core.model.HabitStatus
import app.kairo.core.model.OccurrenceStatus
import app.kairo.core.model.TimezoneMode
import app.kairo.core.model.WidgetMode
import app.kairo.core.model.WidgetShape
import app.kairo.core.model.WidgetThemePreset
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime

class KairoTypeConverters {
    @TypeConverter
    fun fromLocalDate(value: LocalDate?): String? = value?.toString()

    @TypeConverter
    fun toLocalDate(value: String?): LocalDate? = value?.let(LocalDate::parse)

    @TypeConverter
    fun fromLocalTime(value: LocalTime?): String? = value?.toString()

    @TypeConverter
    fun toLocalTime(value: String?): LocalTime? = value?.let(LocalTime::parse)

    @TypeConverter
    fun fromDayOfWeek(value: DayOfWeek?): Int? = value?.value

    @TypeConverter
    fun toDayOfWeek(value: Int?): DayOfWeek? = value?.let(DayOfWeek::of)

    @TypeConverter
    fun fromHabitStatus(value: HabitStatus): String = value.name

    @TypeConverter
    fun toHabitStatus(value: String): HabitStatus = HabitStatus.valueOf(value)

    @TypeConverter
    fun fromTimezoneMode(value: TimezoneMode): String = value.name

    @TypeConverter
    fun toTimezoneMode(value: String): TimezoneMode = TimezoneMode.valueOf(value)

    @TypeConverter
    fun fromFrequencyType(value: FrequencyType): String = value.name

    @TypeConverter
    fun toFrequencyType(value: String): FrequencyType = FrequencyType.valueOf(value)

    @TypeConverter
    fun fromOccurrenceStatus(value: OccurrenceStatus): String = value.name

    @TypeConverter
    fun toOccurrenceStatus(value: String): OccurrenceStatus = OccurrenceStatus.valueOf(value)

    @TypeConverter
    fun fromCompletionSource(value: CompletionSource): String = value.name

    @TypeConverter
    fun toCompletionSource(value: String): CompletionSource = CompletionSource.valueOf(value)

    @TypeConverter
    fun fromAuditEventType(value: AuditEventType): String = value.name

    @TypeConverter
    fun toAuditEventType(value: String): AuditEventType = AuditEventType.valueOf(value)

    @TypeConverter
    fun fromWidgetThemePreset(value: WidgetThemePreset): String = value.name

    @TypeConverter
    fun toWidgetThemePreset(value: String): WidgetThemePreset = WidgetThemePreset.valueOf(value)

    @TypeConverter
    fun fromWidgetShape(value: WidgetShape): String = value.name

    @TypeConverter
    fun toWidgetShape(value: String): WidgetShape = WidgetShape.valueOf(value)

    @TypeConverter
    fun fromCompletedAppearance(value: CompletedAppearance): String = value.name

    @TypeConverter
    fun toCompletedAppearance(value: String): CompletedAppearance = CompletedAppearance.valueOf(value)

    @TypeConverter
    fun fromWidgetMode(value: WidgetMode): String = value.name

    @TypeConverter
    fun toWidgetMode(value: String): WidgetMode =
        runCatching { WidgetMode.valueOf(value) }.getOrDefault(WidgetMode.SINGLE_HABIT)
}
