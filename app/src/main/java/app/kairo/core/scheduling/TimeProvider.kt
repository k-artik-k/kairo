package app.kairo.core.scheduling

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset

interface TimeProvider {
    fun instant(): Instant
    fun zoneId(): ZoneId
    fun localDate(): LocalDate = instant().atZone(zoneId()).toLocalDate()
}

class SystemTimeProvider : TimeProvider {
    override fun instant(): Instant = Instant.now()
    override fun zoneId(): ZoneId = ZoneId.systemDefault()
}

class FixedTimeProvider(
    var currentInstant: Instant,
    var currentZone: ZoneId = ZoneOffset.UTC
) : TimeProvider {
    override fun instant(): Instant = currentInstant
    override fun zoneId(): ZoneId = currentZone
}
