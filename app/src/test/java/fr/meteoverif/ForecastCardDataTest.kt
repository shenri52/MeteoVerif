package fr.meteoverif

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class ForecastCardDataTest {
    private val start = "2026-12-25T16:00:00Z"
    private val end = "2026-12-25T17:00:00Z"

    private fun forecast(
        amount: Double? = null,
        probability: Int? = null,
        displayAtStart: Boolean = false
    ) = ForecastCardData(
        time = "17:00",
        temperature = 8.0,
        humidityPercent = 80,
        windKmh = 12.0,
        precipitationMm = amount,
        precipitationProbability = probability,
        feelsLike = null,
        description = null,
        slotKey = end,
        precipitationEndAt = end,
        precipitationStartAt = start,
        precipitationDisplayAtStart = displayAtStart
    )

    @Test fun slotInstantIsParsedOnceAndInvalidSlotRemainsUnavailable() {
        assertEquals(Instant.parse(end), forecast().slotInstant)
        assertNull(forecast().copy(slotKey = "invalid-slot").slotInstant)
    }

    @Test fun precipitationIsValidatedOnceAndRoundedOnlyForDisplay() {
        val value = forecast(amount = 0.06)
        assertEquals(0.06, value.precipitationMmValidated!!, 0.000001)
        assertEquals(0.1, value.precipitationMmForDisplay!!, 0.000001)
        assertFalse(value.rainExpected)
    }

    @Test fun rainThresholdUsesUnroundedAmount() {
        assertFalse(forecast(amount = 0.099).rainExpected)
        assertFalse(forecast(amount = 0.1).rainExpected)
        assertFalse(forecast(amount = 0.299).rainExpected)
        assertTrue(forecast(amount = 0.3).rainExpected)
        assertFalse(forecast(amount = 0.299).rainIntensityMmPerHour!! >= 0.3)
        assertTrue(forecast(amount = 0.3).rainIntensityMmPerHour!! >= 0.3)
        assertTrue(forecast(amount = 1.25).rainExpected)
    }

    @Test fun highProbabilityCannotOverrideKnownSubThresholdRainIntensity() {
        assertFalse(forecast(amount = 0.2, probability = 95).rainExpected)
    }

    @Test fun probabilityIsFallbackOnlyWhenIntervalIntensityIsUnavailable() {
        assertTrue(forecast(amount = null, probability = 40).rainExpected)
        assertFalse(forecast(amount = null, probability = 39).rainExpected)
    }

    @Test fun invalidPrecipitationAmountsAreRejected() {
        assertNull(forecast(amount = -0.1).precipitationMmValidated)
        assertNull(forecast(amount = Double.NaN).precipitationMmValidated)
        assertNull(forecast(amount = Double.POSITIVE_INFINITY).precipitationMmForDisplay)
        assertFalse(forecast(amount = Double.NaN).rainExpected)
    }

    @Test fun probabilityIsValidatedAndUsesTheSharedThreshold() {
        assertFalse(forecast(probability = 39).rainExpected)
        assertTrue(forecast(probability = 40).rainExpected)
        assertTrue(forecast(probability = 100).rainExpected)
        assertNull(forecast(probability = 101).precipitationProbabilityForDisplay)
        assertFalse(forecast(probability = -1).rainExpected)
    }

    @Test fun invalidExplicitIntervalDoesNotFallBackToSlotInstant() {
        val invalid = forecast(amount = 0.4).copy(
            precipitationStartAt = "invalid-start",
            precipitationEndAt = "invalid-end"
        )
        assertNull(invalid.precipitationStartInstant)
        assertNull(invalid.precipitationEndInstant)
        assertNull(invalid.precipitationIntervalSeconds)
    }

    @Test fun intervalAndDisplayInstantFollowProviderConvention() {
        val hourly = forecast(amount = 0.4)
        assertEquals(3600L, hourly.precipitationIntervalSeconds)
        assertEquals(Instant.parse(end), hourly.precipitationDisplayInstant())

        val accumulated = forecast(amount = 0.4, displayAtStart = true)
        assertEquals(Instant.parse(start), accumulated.precipitationDisplayInstant())
    }

    @Test fun invalidIntervalIsNotReportedAsAValidDuration() {
        val invalid = ForecastCardData(
            time = "invalid",
            temperature = null,
            humidityPercent = null,
            windKmh = null,
            precipitationMm = 0.2,
            precipitationProbability = null,
            feelsLike = null,
            description = null,
            slotKey = "not-a-date"
        )
        assertNull(invalid.slotInstant)
        assertNull(invalid.precipitationStartInstant)
        assertNull(invalid.precipitationEndInstant)
        assertNull(invalid.precipitationIntervalSeconds)
        assertNull(invalid.precipitationDisplayInstant())
    }
    @Test fun assessmentMappingPreservesProviderWindDefinitionsAndRawRain() {
        listOf("Météo-France", "ARPEGE", "DWD / ICON EU", "UKMO Global").forEach { provider ->
            val openMeteo = forecast(amount = 0.099).toComfortRiskInput(provider)!!
            assertEquals("$provider must remain instantaneous", WindMeanDefinition.INSTANTANEOUS_AT_10M, openMeteo.windDefinition)
        }
        val metNorway = forecast(amount = 0.099).toComfortRiskInput("MET Norway")!!
        assertEquals(WindMeanDefinition.TEN_MINUTE_MEAN_AT_10M, metNorway.windDefinition)
        assertEquals(GustDefinition.THREE_SECOND_MAX_AT_10M, metNorway.gustDefinition)
        assertEquals(0.099, metNorway.precipitationMm!!, 0.000001)
        assertEquals(3600L, metNorway.precipitationIntervalSeconds)

        val openMeteo = forecast(amount = 0.099).copy(description = "Orage avec pluie")
            .toComfortRiskInput("Météo-France")!!
        assertEquals(WindMeanDefinition.INSTANTANEOUS_AT_10M, openMeteo.windDefinition)
        assertEquals(GustDefinition.PREVIOUS_HOUR_MAX_UNKNOWN_DURATION, openMeteo.gustDefinition)
        assertEquals("Orage avec pluie", openMeteo.weatherDescription)

        val infoclimat = forecast(amount = 0.099).toComfortRiskInput("Infoclimat")!!
        assertEquals(WindMeanDefinition.UNKNOWN, infoclimat.windDefinition)
        assertEquals(GustDefinition.UNKNOWN, infoclimat.gustDefinition)
        val infoclimatRain = forecast(amount = 0.099).copy(description = "Cumul de pluie sur 3 h")
            .toComfortRiskInput("Infoclimat")!!
        assertEquals("Pluie", infoclimatRain.weatherDescription)
    }

    @Test fun assessmentMappingRejectsAnInvalidForecastTimestamp() {
        val invalid = ForecastCardData(
            time = "invalid",
            temperature = 8.0,
            humidityPercent = 80,
            windKmh = 12.0,
            precipitationMm = 0.2,
            precipitationProbability = null,
            feelsLike = null,
            description = null,
            slotKey = "not-a-date"
        )
        assertNull(invalid.toComfortRiskInput("MET Norway"))
    }

}
