package fr.meteoverif

import java.time.Instant
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ForecastCachePolicyTest {
    private val start = Instant.parse("2027-01-01T10:00:00Z")
    private val end = start.plusSeconds(48 * 3600L)

    @Test
    fun acceptsCachedHoursInsideTheVisibleForecastWindow() {
        assertTrue(ForecastCachePolicy.hasRelevantHours(
            listOf(start, start.plusSeconds(3600L), end), start, end
        ))
    }

    @Test
    fun rejectsCachedHoursThatAreAllBeforeTheVisibleWindow() {
        assertFalse(ForecastCachePolicy.hasRelevantHours(
            listOf(start.minusSeconds(3600L), start.minusSeconds(7200L)), start, end
        ))
    }

    @Test
    fun rejectsCachedHoursThatAreAllAfterTheVisibleWindow() {
        assertFalse(ForecastCachePolicy.hasRelevantHours(
            listOf(end.plusSeconds(1L)), start, end
        ))
    }

    @Test
    fun acceptsExactWindowBoundaries() {
        assertTrue(ForecastCachePolicy.hasRelevantHours(listOf(end), start, end))
    }

    @Test
    fun rejectsAnInvalidWindow() {
        assertFalse(ForecastCachePolicy.hasRelevantHours(listOf(start), end, start))
    }

    @Test
    fun rejectsAnEmptyForecast() {
        assertFalse(ForecastCachePolicy.hasRelevantHours(emptyList(), start, end))
    }
}
