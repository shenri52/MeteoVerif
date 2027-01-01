package fr.meteoverif

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.acos
import kotlin.math.floor
import kotlin.math.sin
import kotlin.math.cos
import kotlin.math.tan
import kotlin.math.asin

/**
 * Approximate sunrise and sunset using the NOAA solar-position equations.
 * This is used only to label forecast periods as day or night;
 * it never changes the weather assessment or whether an outing is advised.
 */
internal object DaylightCalculator {
    data class DaylightPeriod(val sunrise: Instant, val sunset: Instant)

    fun period(
        date: LocalDate,
        latitude: Double,
        longitude: Double,
        zone: ZoneId = ZoneId.of("Europe/Paris")
    ): DaylightPeriod? {
        if (!latitude.isFinite() || latitude !in -90.0..90.0) return null
        if (!longitude.isFinite() || longitude !in -180.0..180.0) return null
        val sunrise = solarEventUtc(date, latitude, longitude, zone, sunrise = true) ?: return null
        val sunset = solarEventUtc(date, latitude, longitude, zone, sunrise = false) ?: return null
        if (!sunrise.isBefore(sunset)) return null
        return DaylightPeriod(sunrise, sunset)
    }

    fun isDaylight(
        instant: Instant,
        latitude: Double,
        longitude: Double,
        zone: ZoneId
    ): Boolean? {
        val date = instant.atZone(zone).toLocalDate()
        val period = period(date, latitude, longitude, zone) ?: return null
        return !instant.isBefore(period.sunrise) && instant.isBefore(period.sunset)
    }

    fun coversDaylightInterval(
        start: Instant,
        durationSeconds: Long,
        latitude: Double,
        longitude: Double,
        zone: ZoneId
    ): Boolean? {
        if (durationSeconds <= 0L) return null
        val lastSecond = start.plusSeconds(durationSeconds - 1L)
        val startIsDaylight = isDaylight(start, latitude, longitude, zone) ?: return null
        val endIsDaylight = isDaylight(lastSecond, latitude, longitude, zone) ?: return null
        return startIsDaylight && endIsDaylight
    }

    private fun solarEventUtc(
        date: LocalDate,
        latitude: Double,
        longitude: Double,
        zone: ZoneId,
        sunrise: Boolean
    ): Instant? {
        val dayOfYear = date.dayOfYear.toDouble()
        val longitudeHour = longitude / 15.0
        val approximateTime = dayOfYear + ((if (sunrise) 6.0 else 18.0) - longitudeHour) / 24.0
        val meanAnomaly = 0.9856 * approximateTime - 3.289
        val trueLongitude = normalizeDegrees(
            meanAnomaly + 1.916 * sin(Math.toRadians(meanAnomaly)) +
                0.020 * sin(Math.toRadians(2.0 * meanAnomaly)) + 282.634
        )
        var rightAscension = normalizeDegrees(
            Math.toDegrees(kotlin.math.atan(0.91764 * tan(Math.toRadians(trueLongitude))))
        )
        val longitudeQuadrant = floor(trueLongitude / 90.0) * 90.0
        val rightAscensionQuadrant = floor(rightAscension / 90.0) * 90.0
        rightAscension = (rightAscension + longitudeQuadrant - rightAscensionQuadrant) / 15.0

        val sinDeclination = 0.39782 * sin(Math.toRadians(trueLongitude))
        val cosDeclination = cos(asin(sinDeclination))
        val denominator = cosDeclination * cos(Math.toRadians(latitude))
        if (denominator == 0.0) return null
        val cosHourAngle = (
            cos(Math.toRadians(90.833)) - sinDeclination * sin(Math.toRadians(latitude))
        ) / denominator
        if (cosHourAngle !in -1.0..1.0) return null

        val hourAngleDegrees = Math.toDegrees(acos(cosHourAngle))
        val hourAngle = (if (sunrise) 360.0 - hourAngleDegrees else hourAngleDegrees) / 15.0
        val localMeanTime = hourAngle + rightAscension - 0.06571 * approximateTime - 6.622
        val utcHour = ((localMeanTime - longitudeHour) % 24.0 + 24.0) % 24.0
        val seconds = (utcHour * 3600.0).toLong()
        val utcZone = ZoneId.of("UTC")
        val localMidnightUtc = date.atStartOfDay(zone).toInstant()
        val utcDateAtLocalMidnight = localMidnightUtc.atZone(utcZone).toLocalDate()
        val utcHourAtLocalMidnight = localMidnightUtc.atZone(utcZone).toLocalTime().toSecondOfDay() / 3600.0
        val eventUtcDate = if (utcHour < utcHourAtLocalMidnight) {
            utcDateAtLocalMidnight.plusDays(1)
        } else {
            utcDateAtLocalMidnight
        }
        return eventUtcDate.atStartOfDay(utcZone).toInstant().plusSeconds(seconds)
    }

    private fun normalizeDegrees(value: Double): Double = ((value % 360.0) + 360.0) % 360.0
}
