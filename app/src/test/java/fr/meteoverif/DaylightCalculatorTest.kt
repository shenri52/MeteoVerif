package fr.meteoverif

import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DaylightCalculatorTest {
    private val paris = ZoneId.of("Europe/Paris")

    @Test
    fun summerDaylightPeriodIsWithinExpectedLocalHours() {
        val period = DaylightCalculator.period(LocalDate.of(2026, 6, 21), 48.8566, 2.3522)
        assertNotNull(period)
        val sunrise = period!!.sunrise.atZone(paris)
        val sunset = period.sunset.atZone(paris)
        assertTrue(sunrise.hour in 5..7)
        assertTrue(sunset.hour in 20..22)
    }

    @Test
    fun winterDaylightPeriodIsWithinExpectedLocalHours() {
        val period = DaylightCalculator.period(LocalDate.of(2026, 12, 21), 48.8566, 2.3522)
        assertNotNull(period)
        val sunrise = period!!.sunrise.atZone(paris)
        val sunset = period.sunset.atZone(paris)
        assertTrue(sunrise.hour in 7..9)
        assertTrue(sunset.hour in 16..17)
    }

    @Test
    fun usesTheLocalCalendarDateForEasternTimezones() {
        val tokyo = ZoneId.of("Asia/Tokyo")
        val period = DaylightCalculator.period(
            LocalDate.of(2026, 6, 21), 35.6762, 139.6503, tokyo
        )
        assertNotNull(period)
        assertTrue(period!!.sunrise.atZone(tokyo).hour in 4..6)
        assertTrue(period.sunset.atZone(tokyo).hour in 18..20)
    }

    @Test
    fun identifiesDayAndNightUsingTheSelectedTimezone() {
        val date = LocalDate.of(2026, 6, 21)
        val noon = date.atTime(12, 0).atZone(paris).toInstant()
        val midnight = date.atStartOfDay(paris).toInstant()
        assertTrue(DaylightCalculator.isDaylight(noon, 48.8566, 2.3522, paris) == true)
        assertFalse(DaylightCalculator.isDaylight(midnight, 48.8566, 2.3522, paris) == true)
    }

    @Test
    fun excludesHourlySlotsThatCrossSunriseOrSunset() {
        val date = LocalDate.of(2026, 6, 21)
        val beforeSunrise = date.atTime(5, 0).atZone(paris).toInstant()
        val daytime = date.atTime(12, 0).atZone(paris).toInstant()
        val afterSunset = date.atTime(22, 0).atZone(paris).toInstant()
        assertFalse(DaylightCalculator.coversDaylightInterval(beforeSunrise, 3600L, 48.8566, 2.3522, paris) == true)
        assertTrue(DaylightCalculator.coversDaylightInterval(daytime, 3600L, 48.8566, 2.3522, paris) == true)
        assertFalse(DaylightCalculator.coversDaylightInterval(afterSunset, 3600L, 48.8566, 2.3522, paris) == true)
    }

    @Test
    fun summerEveningRemainsDaylightUntilTheCalculatedSunset() {
        val date = LocalDate.of(2026, 6, 21)
        val beforeSunset = date.atTime(21, 0).atZone(paris).toInstant()
        val afterSunset = date.atTime(22, 30).atZone(paris).toInstant()
        assertTrue(DaylightCalculator.isDaylight(beforeSunset, 48.8566, 2.3522, paris) == true)
        assertFalse(DaylightCalculator.isDaylight(afterSunset, 48.8566, 2.3522, paris) == true)
    }

    @Test
    fun winterAfternoonSwitchesToNightAtTheCalculatedSunset() {
        val date = LocalDate.of(2026, 12, 21)
        val beforeSunset = date.atTime(16, 0).atZone(paris).toInstant()
        val afterSunset = date.atTime(17, 0).atZone(paris).toInstant()
        assertTrue(DaylightCalculator.isDaylight(beforeSunset, 48.8566, 2.3522, paris) == true)
        assertFalse(DaylightCalculator.isDaylight(afterSunset, 48.8566, 2.3522, paris) == true)
    }

    @Test
    fun invalidCoordinatesDoNotPretendThatItIsDaylight() {
        val instant = LocalDate.of(2026, 6, 21).atStartOfDay(paris).toInstant()
        assertTrue(DaylightCalculator.isDaylight(instant, 999.0, 2.0, paris) == null)
    }
}
