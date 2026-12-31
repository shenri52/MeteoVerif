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
            temperature = 10.0,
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

    private fun temperatureSlot(at: Instant): ForecastCardData = ForecastCardData(
        time = at.toString(),
        temperature = 10.0,
        humidityPercent = null,
        windKmh = null,
        precipitationMm = null,
        precipitationProbability = null,
        feelsLike = null,
        description = null,
        slotKey = at.toString()
    )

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

    @Test fun displayedTotalUsesTheSameVisibleThreeHourAmountsAsTheHourlyMatrix() {
        val blocks = listOf(temperatureSlot(start)) + (0 until 8).map { block(it) }
        // Matrix values are rounded to one decimal before display (1.25 mm -> 1.3 mm).
        assertEquals(
            1.3,
            PrecipitationAggregation.displayedWindowTotal(blocks, start, 2L)!!,
            0.000001
        )
    }

    @Test fun displayedTotalIncludesTheCurrentHourAndExcludesTheHorizonEnd() {
        val blocks = listOf(temperatureSlot(start), block(0, 0.4), block(1, 0.7), block(2, 1.2))
        assertEquals(
            1.1,
            PrecipitationAggregation.displayedWindowTotal(blocks, start, 6L)!!,
            0.000001
        )
    }

    @Test fun displayedTotalSupportsTheFullFortyEightHourHorizon() {
        val blocks = listOf(temperatureSlot(start)) + (0 until 16).map { block(it) }
        assertEquals(
            20.8,
            PrecipitationAggregation.displayedWindowTotal(blocks, start, 48L)!!,
            0.000001
        )
    }

    @Test fun displayedTotalIgnoresRainAmountsHiddenByMissingTemperatureCells() {
        val hidden = block(0).copy(temperature = null)
        assertNull(PrecipitationAggregation.displayedWindowTotal(listOf(hidden), start, 6L))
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
