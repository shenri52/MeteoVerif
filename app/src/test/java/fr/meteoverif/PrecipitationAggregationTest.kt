package fr.meteoverif

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant

class PrecipitationAggregationTest {
    private val start = Instant.parse("2026-12-26T00:00:00Z")
    private val end = start.plusSeconds(24 * 3600L)

    private fun block(index: Int, amount: Double = 1.25): ForecastCardData {
        val from = start.plusSeconds(index * 3 * 3600L)
        val to = from.plusSeconds(3 * 3600L)
        return ForecastCardData(
            time = to.toString(),
            temperature = null,
            humidityPercent = null,
            windKmh = null,
            precipitationMm = amount,
            precipitationProbability = null,
            feelsLike = null,
            description = "Cumul de pluie sur 3 h",
            slotKey = to.toString(),
            precipitationStartAt = from.toString(),
            precipitationEndAt = to.toString(),
            precipitationDisplayAtStart = true
        )
    }

    @Test fun comparesCompleteTotalsWithSourceAttribution() {
        val comparison = PrecipitationAggregation.compareCompleteWindowTotals(
            listOf("Météo-France" to 0.0, "Infoclimat" to 0.2, "ICON" to 0.1)
        )!!
        assertEquals("Météo-France", comparison.minimumSource)
        assertEquals(0.0, comparison.minimumMm, 0.000001)
        assertEquals("Infoclimat", comparison.maximumSource)
        assertEquals(0.2, comparison.maximumMm, 0.000001)
        assertEquals(0.2, comparison.spread, 0.000001)
    }

    @Test fun rainSpreadIsUnavailableWithFewerThanTwoValidCompleteTotals() {
        assertNull(PrecipitationAggregation.compareCompleteWindowTotals(listOf("Météo-France" to 0.2)))
        assertNull(PrecipitationAggregation.compareCompleteWindowTotals(listOf("Météo-France" to Double.NaN, "ICON" to 0.2)))
    }

    @Test fun comparesMaximumRainSpreadForTheSameValidatedIntervalAndReportsItsStart() {
        val comparison = PrecipitationAggregation.compareMaxIntervalSpread(
            listOf(
                "Météo-France" to listOf(block(0, 0.2)),
                "Infoclimat" to listOf(block(0, 0.6)),
                "ICON EU" to listOf(block(0, 1.1))
            ),
            start,
            end
        )!!

        assertEquals(start, comparison.intervalStart)
        assertEquals("Météo-France", comparison.minimumSource)
        assertEquals("ICON EU", comparison.maximumSource)
        assertEquals(0.9, comparison.spread, 0.000001)
    }

    @Test fun doesNotCompareRainAmountsFromDifferentIntervals() {
        val comparison = PrecipitationAggregation.compareMaxIntervalSpread(
            listOf(
                "Météo-France" to listOf(block(0, 0.2)),
                "ICON EU" to listOf(block(1, 1.1))
            ),
            start,
            end
        )
        assertNull(comparison)
    }

    @Test fun sumsEightContiguousThreeHourBlocksOnceForTwentyFourHours() {
        val blocks = (0 until 8).map { block(it) }
        assertEquals(10.0, PrecipitationAggregation.completeWindowTotal(blocks, start, end)!!, 0.000001)
    }

    @Test fun incompleteWindowWithMissingThreeHourBlockHasNoTotal() {
        val blocks = (0 until 8).filter { it != 3 }.map { block(it) }
        assertNull(PrecipitationAggregation.completeWindowTotal(blocks, start, end))
    }

    @Test fun overlappingOrDuplicatedThreeHourBlocksAreRejected() {
        val blocks = (0 until 8).map { block(it) } + block(2)
        assertNull(PrecipitationAggregation.completeWindowTotal(blocks, start, end))
    }
}
