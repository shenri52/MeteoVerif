package fr.meteoverif

import java.time.Instant
import kotlin.math.exp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ComfortRiskAssessmentTest {
    private val t0 = Instant.parse("2026-12-26T10:00:00Z")

    private fun input(
        provider: String = "MET Norway",
        validAt: Instant = t0,
        temperatureC: Double? = 15.0,
        humidityPercent: Double? = 60.0,
        windKmh: Double? = 10.0,
        windDefinition: WindMeanDefinition = WindMeanDefinition.TEN_MINUTE_MEAN_AT_10M,
        gustKmh: Double? = 50.0,
        gustDefinition: GustDefinition = GustDefinition.THREE_SECOND_MAX_AT_10M,
        precipitationMm: Double? = 0.0,
        precipitationIntervalSeconds: Long? = 3600L,
        precipitationProbabilityPercent: Int? = 0,
        weatherDescription: String? = "Pluie",
        precipitationStartAt: Instant? = validAt,
        precipitationEndAt: Instant? = validAt.plusSeconds(3600L)
    ) = ForecastAssessmentInput(
        provider = provider,
        validAt = validAt,
        temperatureC = temperatureC,
        humidityPercent = humidityPercent,
        windKmh = windKmh,
        windDefinition = windDefinition,
        gustKmh = gustKmh,
        gustDefinition = gustDefinition,
        precipitationMm = precipitationMm,
        precipitationIntervalSeconds = precipitationIntervalSeconds,
        precipitationProbabilityPercent = precipitationProbabilityPercent,
        weatherDescription = weatherDescription,
        precipitationStartAt = precipitationStartAt,
        precipitationEndAt = precipitationEndAt
    )

    @Test
    fun calculatesHumidexFromTemperatureAndRelativeHumidity() {
        val value = ComfortRiskAssessment.humidexC(30.0, 70.0)
        assertEquals(40.9, value!!, 0.2)
    }

    @Test
    fun rejectsHumidexOutsideItsHeatDomainOrWithoutHumidity() {
        assertNull(ComfortRiskAssessment.humidexC(14.9, 70.0))
        assertNull(ComfortRiskAssessment.humidexC(15.0, 70.0))
        assertTrue(ComfortRiskAssessment.humidexC(15.1, 70.0) != null)
        assertNull(ComfortRiskAssessment.humidexC(30.0, 0.0))
        assertNull(ComfortRiskAssessment.humidexC(30.0, 101.0))
    }

    @Test
    fun calculatesStandardAndLowWindChillOnlyWithCompatibleMeanWind() {
        val standard = ComfortRiskAssessment.windChillC(
            -10.0, 10.0, WindMeanDefinition.TEN_MINUTE_MEAN_AT_10M
        )
        val lowWind = ComfortRiskAssessment.windChillC(
            -10.0, 2.0, WindMeanDefinition.TEN_MINUTE_MEAN_AT_10M
        )
        val calm = ComfortRiskAssessment.windChillC(
            -10.0, 0.0, WindMeanDefinition.TEN_MINUTE_MEAN_AT_10M
        )
        assertEquals(-15.3, standard!!, 0.2)
        assertEquals(-11.174, lowWind!!, 0.001)
        assertEquals(-10.0, calm!!, 0.001)
        assertNull(ComfortRiskAssessment.windChillC(
            -10.0, 10.0, WindMeanDefinition.INSTANTANEOUS_AT_10M
        ))
        assertNull(ComfortRiskAssessment.windChillC(
            1.0, 10.0, WindMeanDefinition.TEN_MINUTE_MEAN_AT_10M
        ))
    }

    @Test
    fun doesNotApplyBeaufortMeanWindThresholdsToInstantaneousOpenMeteoWind() {
        val assessment = ComfortRiskAssessment.assessModel(
            input(windKmh = 62.0, windDefinition = WindMeanDefinition.INSTANTANEOUS_AT_10M)
        )
        assertNull(assessment.wind.comfort)
        assertNull(assessment.wind.risk)
        assertTrue(assessment.wind.incomplete)
    }

    @Test
    fun openMeteoHundredKmhGustRemainsAHighDangerSignalWithoutAssumingThreeSeconds() {
        val assessment = ComfortRiskAssessment.assessModel(
            input(
                windKmh = 20.0,
                windDefinition = WindMeanDefinition.INSTANTANEOUS_AT_10M,
                gustKmh = 100.0,
                gustDefinition = GustDefinition.PREVIOUS_HOUR_MAX_UNKNOWN_DURATION
            )
        )
        assertEquals(RiskLevel.VERY_HIGH, assessment.wind.risk)
        assertNull(assessment.wind.comfort)
    }

    @Test
    fun explainsWhichWindDefinitionsAreCompatibleWithMeanWindThresholds() {
        val incompatible = ComfortRiskAssessment.assessModel(
            input(
                provider = "AROME",
                windKmh = 40.0,
                windDefinition = WindMeanDefinition.INSTANTANEOUS_AT_10M
            )
        )
        assertTrue(incompatible.wind.notes.any { it.contains("Vent instantané de AROME") })
        assertNull(incompatible.wind.comfort)

        val compatible = ComfortRiskAssessment.assessModel(
            input(provider = "MET Norway", windKmh = 20.0)
        )
        assertTrue(compatible.wind.notes.any { it.contains("moyenne sur 10 minutes") })
    }

    @Test
    fun gustEvidenceKeepsItsProviderSpecificTimeDefinition() {
        val openMeteo = ComfortRiskAssessment.assessModel(
            input(
                provider = "AROME",
                windDefinition = WindMeanDefinition.INSTANTANEOUS_AT_10M,
                gustKmh = 95.0,
                gustDefinition = GustDefinition.PREVIOUS_HOUR_MAX_UNKNOWN_DURATION
            )
        )
        assertTrue(openMeteo.wind.notes.any { it.contains("heure précédente") && it.contains("95.0 km/h") })
        assertTrue(openMeteo.wind.notes.any { it.contains("durée de pointe non précisée") })
    }

    @Test
    fun classifiesHeatUsingHumidexAndNotAnAverageAcrossProviders() {
        val assessment = ComfortRiskAssessment.assessModel(
            input(temperatureC = 30.0, humidityPercent = 70.0)
        )
        assertEquals(ComfortLevel.DISCOURAGED, assessment.temperature.comfort)
        assertEquals(RiskLevel.HIGH, assessment.temperature.risk)
    }

    @Test
    fun recordsCurrentHumidexOutcomeForTwentyEightCelsiusAndFiftyPercentHumidity() {
        val humidex = ComfortRiskAssessment.humidexC(28.0, 50.0)
        assertEquals(32.9, humidex!!, 0.2)
        val assessment = ComfortRiskAssessment.assessModel(
            input(
                temperatureC = 28.0,
                humidityPercent = 50.0,
                precipitationMm = 0.0,
                precipitationProbabilityPercent = 0,
                weatherDescription = "Ciel dégagé"
            )
        )
        // The approved 35/40 Humidex comfort thresholds keep this case favourable.
        assertEquals(ComfortLevel.FAVORABLE, assessment.temperature.comfort)
        assertEquals(RiskLevel.MODERATE, assessment.temperature.risk)
    }

    @Test
    fun humidexComfortThresholdsUseThirtyFiveAndForty() {
        val belowOrange = ComfortRiskAssessment.assessModel(
            input(temperatureC = 28.0, humidityPercent = 50.0)
        )
        val orange = ComfortRiskAssessment.assessModel(
            input(temperatureC = 30.0, humidityPercent = humidityForHumidex(30.0, 35.0))
        )
        val red = ComfortRiskAssessment.assessModel(
            input(temperatureC = 30.0, humidityPercent = humidityForHumidex(30.0, 40.0))
        )
        assertEquals(ComfortLevel.FAVORABLE, belowOrange.temperature.comfort)
        assertEquals(ComfortLevel.UNFAVORABLE, orange.temperature.comfort)
        assertEquals(ComfortLevel.DISCOURAGED, red.temperature.comfort)
    }

    @Test
    fun humidexStartsInTheMeteoFranceIndicatedRangeAndSeparatesComfortFromRisk() {
        val humidityForLowHumidex = humidityForHumidex(18.0, 19.0)
        val veryFavourable = ComfortRiskAssessment.assessModel(
            input(temperatureC = 18.0, humidityPercent = humidityForLowHumidex)
        )
        assertEquals(ComfortLevel.VERY_FAVORABLE, veryFavourable.temperature.comfort)
        assertEquals(RiskLevel.VERY_LOW, veryFavourable.temperature.risk)

        val humidityForModerateHumidex = humidityForHumidex(20.0, 25.0)
        val favourable = ComfortRiskAssessment.assessModel(
            input(temperatureC = 20.0, humidityPercent = humidityForModerateHumidex)
        )
        assertEquals(ComfortLevel.FAVORABLE, favourable.temperature.comfort)
        assertEquals(RiskLevel.VERY_LOW, favourable.temperature.risk)
    }

    @Test
    fun usesActualThreeHourRainIntervalWithoutSplittingItIntoHours() {
        val assessment = ComfortRiskAssessment.assessModel(
            input(
                precipitationMm = 30.0,
                precipitationIntervalSeconds = 3L * 3600L,
                precipitationStartAt = t0.minusSeconds(3L * 3600L),
                precipitationEndAt = t0
            )
        )
        assertEquals(RiskLevel.HIGH, assessment.rain.risk)
        assertTrue(assessment.rain.notes.any { it.contains("10.0 mm/h") })
        assertTrue(assessment.rain.notes.any { it.contains("sans ventilation horaire") })
    }

    @Test
    fun fiftyMillimetresPerHourIsTheVeryHighRainIntensityBand() {
        val assessment = ComfortRiskAssessment.assessModel(
            input(precipitationMm = 50.0, precipitationIntervalSeconds = 3600L)
        )
        assertEquals(RiskLevel.VERY_HIGH, assessment.rain.risk)
    }

    @Test
    fun persistentRainRequiresTwoSeparateContiguousIntervals() {
        val first = input(
            provider = "AROME",
            validAt = t0,
            precipitationMm = 0.6,
            precipitationStartAt = t0,
            precipitationEndAt = t0.plusSeconds(3600L)
        )
        val second = input(
            provider = "AROME",
            validAt = t0.plusSeconds(3600L),
            precipitationMm = 0.2,
            precipitationStartAt = t0.plusSeconds(3600L),
            precipitationEndAt = t0.plusSeconds(7200L)
        )
        val marked = ComfortRiskAssessment.markPersistentRain(listOf(first, second))
        assertFalse(marked.any { it.rainPersistent })

        val singleThreeHourTotal = input(
            provider = "Infoclimat",
            precipitationMm = 1.2,
            precipitationIntervalSeconds = 3L * 3600L,
            precipitationStartAt = t0.minusSeconds(3L * 3600L),
            precipitationEndAt = t0
        )
        assertFalse(ComfortRiskAssessment.markPersistentRain(listOf(singleThreeHourTotal)).single().rainPersistent)
    }

    @Test
    fun keepsWorstComfortButRiskAlwaysMatchesOfficialVigilance() {
        val mild = input(provider = "AROME", temperatureC = 15.0)
        val severeHeat = input(provider = "UKMO", temperatureC = 40.0, humidityPercent = 50.0)
        val result = ComfortRiskAssessment.assessHour(
            t0, listOf(mild, severeHeat), DepartmentVigilance.GREEN
        )
        assertEquals(ComfortLevel.DISCOURAGED, result.comfort)
        assertEquals(RiskLevel.VERY_LOW, result.risk)
    }

    @Test
    fun officialYellowVigilanceRaisesTheRiskFloor() {
        val result = ComfortRiskAssessment.assessHour(
            t0, listOf(input()), DepartmentVigilance.YELLOW
        )
        assertEquals(RiskLevel.MODERATE, result.risk)
    }

    @Test
    fun missingOfficialVigilanceNeverProducesANumericRisk() {
        val severe = input(temperatureC = 40.0, humidityPercent = 50.0)
        val result = ComfortRiskAssessment.assessHour(t0, listOf(severe), null)
        assertNull(result.risk)
        assertTrue(result.incomplete)
    }

    @Test
    fun missingModelDataDoesNotChangeTheOfficialGreenRiskLevel() {
        val missing = input(
            temperatureC = null,
            humidityPercent = null,
            windKmh = null,
            gustKmh = null,
            precipitationMm = null,
            precipitationProbabilityPercent = null,
            precipitationIntervalSeconds = null,
            precipitationStartAt = null,
            precipitationEndAt = null
        )
        val result = ComfortRiskAssessment.assessHour(
            t0, listOf(missing), DepartmentVigilance.GREEN
        )
        assertNull(result.comfort)
        assertEquals(RiskLevel.VERY_LOW, result.risk)
        assertTrue(result.incomplete)
    }

    @Test
    fun greenVigilanceDoesNotHideMissingCompatibleWindCoverage() {
        val instantaneousOnly = input(
            provider = "DWD / ICON EU",
            windDefinition = WindMeanDefinition.INSTANTANEOUS_AT_10M,
            gustDefinition = GustDefinition.PREVIOUS_HOUR_MAX_UNKNOWN_DURATION
        )
        val green = ComfortRiskAssessment.assessHour(
            t0, listOf(instantaneousOnly), DepartmentVigilance.GREEN
        )
        assertEquals(RiskLevel.VERY_LOW, green.risk)
        assertTrue(green.incomplete)

        val yellow = ComfortRiskAssessment.assessHour(
            t0, listOf(instantaneousOnly), DepartmentVigilance.YELLOW
        )
        assertEquals(RiskLevel.MODERATE, yellow.risk)
    }

    @Test
    fun summarizesOnlyTwoOrMoreConsecutiveHoursAndKeepsTheWorstOfficialVigilance() {
        val first = ComfortRiskAssessment.assessHour(t0, listOf(input()), DepartmentVigilance.GREEN)
        val second = ComfortRiskAssessment.assessHour(
            t0.plusSeconds(3600L),
            listOf(input(validAt = t0.plusSeconds(3600L), temperatureC = 40.0, humidityPercent = 50.0)),
            DepartmentVigilance.GREEN
        )
        assertNull(ComfortRiskAssessment.summarizeWindow(listOf(first)))
        val window = ComfortRiskAssessment.summarizeWindow(listOf(first, second))
        assertEquals(RiskLevel.VERY_LOW, window?.risk)
        assertEquals(2L * 3600L, window!!.endExclusive.epochSecond - window.start.epochSecond)
    }

    @Test
    fun windowRiskIsUnknownIfAnyHourLacksOfficialVigilance() {
        val first = ComfortRiskAssessment.assessHour(t0, listOf(input()), DepartmentVigilance.GREEN)
        val second = ComfortRiskAssessment.assessHour(
            t0.plusSeconds(3600L),
            listOf(input(validAt = t0.plusSeconds(3600L)),),
            null
        )
        val window = ComfortRiskAssessment.summarizeWindow(listOf(first, second))
        assertNull(window?.risk)
        assertTrue(window?.incomplete == true)
    }
    @Test
    fun rainIntervalsAreAssignedToEveryHourTheyActuallyCover() {
        val openMeteoPreviousHour = input(
            provider = "AROME",
            validAt = t0.plusSeconds(3600L),
            windDefinition = WindMeanDefinition.INSTANTANEOUS_AT_10M,
            gustDefinition = GustDefinition.PREVIOUS_HOUR_MAX_UNKNOWN_DURATION,
            precipitationMm = 10.0,
            precipitationIntervalSeconds = 3600L,
            precipitationProbabilityPercent = 80,
            precipitationStartAt = t0,
            precipitationEndAt = t0.plusSeconds(3600L)
        )
        val result = ComfortRiskAssessment.assessHour(
            t0, listOf(openMeteoPreviousHour), DepartmentVigilance.GREEN
        )
        assertEquals(RiskLevel.HIGH, result.models.single().rain.risk)
        assertEquals(RiskLevel.VERY_LOW, result.risk)
    }

    @Test
    fun oneThreeHourInfoclimatTotalCoversItsPeriodWithoutHourlySplitting() {
        val infoclimat = input(
            provider = "Infoclimat",
            validAt = t0.plusSeconds(3L * 3600L),
            windDefinition = WindMeanDefinition.UNKNOWN,
            gustKmh = null,
            gustDefinition = GustDefinition.UNKNOWN,
            precipitationMm = 30.0,
            precipitationIntervalSeconds = 3L * 3600L,
            precipitationProbabilityPercent = null,
            precipitationStartAt = t0,
            precipitationEndAt = t0.plusSeconds(3L * 3600L)
        )
        val middleHour = ComfortRiskAssessment.assessHour(
            t0.plusSeconds(3600L), listOf(infoclimat), DepartmentVigilance.GREEN
        )
        assertEquals(RiskLevel.HIGH, middleHour.models.single().rain.risk)
        assertTrue(middleHour.models.single().rain.notes.any { it.contains("10.0 mm/h") })
    }

    @Test
    fun unknownGustDefinitionDoesNotDiscardAOneHundredKmhSignal() {
        val assessment = ComfortRiskAssessment.assessModel(
            input(
                windDefinition = WindMeanDefinition.INSTANTANEOUS_AT_10M,
                gustKmh = 100.0,
                gustDefinition = GustDefinition.UNKNOWN
            )
        )
        assertEquals(RiskLevel.VERY_HIGH, assessment.wind.risk)
        assertTrue(assessment.wind.incomplete)
    }

    @Test
    fun twoHoursAtZeroPointOneMmPerHourStillLowerComfortByOneLevel() {
        val first = input(
            validAt = t0,
            precipitationMm = 0.1,
            precipitationStartAt = t0,
            precipitationEndAt = t0.plusSeconds(3600L)
        )
        val second = input(
            validAt = t0.plusSeconds(3600L),
            precipitationMm = 0.1,
            precipitationStartAt = t0.plusSeconds(3600L),
            precipitationEndAt = t0.plusSeconds(7200L)
        )
        val marked = ComfortRiskAssessment.markPersistentRain(listOf(first, second))
        assertFalse(marked.any { it.rainPersistent })
        val firstHour = ComfortRiskAssessment.assessHour(
            t0, marked, DepartmentVigilance.GREEN
        )
        assertEquals(ComfortLevel.VERY_FAVORABLE, firstHour.models.single().rain.comfort)
    }

    @Test
    fun persistentRainRequiresCumulativeAboveOneMillimetre() {
        val first = input(
            provider = "AROME",
            validAt = t0,
            precipitationMm = 0.2,
            precipitationStartAt = t0,
            precipitationEndAt = t0.plusSeconds(3600L)
        )
        val second = input(
            provider = "AROME",
            validAt = t0.plusSeconds(3600L),
            precipitationMm = 0.2,
            precipitationStartAt = t0.plusSeconds(3600L),
            precipitationEndAt = t0.plusSeconds(7200L)
        )
        val marked = ComfortRiskAssessment.markPersistentRain(listOf(first, second))
        val firstHour = ComfortRiskAssessment.assessHour(t0, marked, DepartmentVigilance.GREEN)
        assertTrue(marked.all { it.rainPersistent })
        assertEquals(RiskLevel.MODERATE, firstHour.models.single().rain.risk)
        assertEquals(ComfortLevel.UNFAVORABLE, firstHour.models.single().rain.comfort)
        assertEquals(RiskLevel.VERY_LOW, firstHour.risk)
    }

    @Test
    fun appliesDifferentOfficialFloorsToHoursAcrossMidnight() {
        val today = ComfortRiskAssessment.assessHour(
            t0, listOf(input()), DepartmentVigilance.GREEN
        )
        val tomorrowInstant = t0.plusSeconds(3600L)
        val tomorrow = ComfortRiskAssessment.assessHour(
            tomorrowInstant,
            listOf(input(validAt = tomorrowInstant)),
            DepartmentVigilance.ORANGE
        )
        assertEquals(RiskLevel.VERY_LOW, today.risk)
        assertEquals(RiskLevel.HIGH, tomorrow.risk)
    }

    @Test
    fun appliesExactWindMeanComfortAndRiskBoundaries() {
        val cases = listOf(
            Triple(19.0, ComfortLevel.VERY_FAVORABLE, RiskLevel.VERY_LOW),
            Triple(20.0, ComfortLevel.FAVORABLE, RiskLevel.VERY_LOW),
            Triple(28.0, ComfortLevel.FAVORABLE, RiskLevel.VERY_LOW),
            Triple(29.0, ComfortLevel.UNFAVORABLE, RiskLevel.VERY_LOW),
            Triple(38.0, ComfortLevel.UNFAVORABLE, RiskLevel.VERY_LOW),
            Triple(39.0, ComfortLevel.DISCOURAGED, RiskLevel.VERY_LOW),
            Triple(49.9, ComfortLevel.DISCOURAGED, RiskLevel.VERY_LOW),
            Triple(50.0, ComfortLevel.DISCOURAGED, RiskLevel.MODERATE),
            Triple(61.0, ComfortLevel.DISCOURAGED, RiskLevel.MODERATE),
            Triple(62.0, ComfortLevel.DISCOURAGED, RiskLevel.HIGH),
            Triple(88.0, ComfortLevel.DISCOURAGED, RiskLevel.HIGH),
            Triple(89.0, ComfortLevel.DISCOURAGED, RiskLevel.VERY_HIGH)
        )
        cases.forEach { (wind, expectedComfort, expectedRisk) ->
            val assessment = ComfortRiskAssessment.assessModel(input(windKmh = wind))
            assertEquals("wind=$wind comfort", expectedComfort, assessment.wind.comfort)
            assertEquals("wind=$wind risk", expectedRisk, assessment.wind.risk)
        }
    }

    @Test
    fun appliesExactRainRiskBoundaries() {
        val cases = listOf(
            2.5 to RiskLevel.VERY_LOW,
            2.51 to RiskLevel.MODERATE,
            7.6 to RiskLevel.HIGH,
            49.99 to RiskLevel.HIGH,
            50.0 to RiskLevel.VERY_HIGH
        )
        cases.forEach { (rate, expected) ->
            val assessment = ComfortRiskAssessment.assessModel(
                input(precipitationMm = rate, precipitationIntervalSeconds = 3600L)
            )
            assertEquals("rain rate=$rate", expected, assessment.rain.risk)
        }
    }

    @Test
    fun appliesExactColdWindChillComfortAndRiskBoundaries() {
        val cases = listOf(
            Triple(-9.0, ComfortLevel.FAVORABLE, RiskLevel.VERY_LOW),
            Triple(-10.0, ComfortLevel.UNFAVORABLE, RiskLevel.MODERATE),
            Triple(-27.0, ComfortLevel.UNFAVORABLE, RiskLevel.MODERATE),
            Triple(-28.0, ComfortLevel.DISCOURAGED, RiskLevel.HIGH),
            Triple(-39.0, ComfortLevel.DISCOURAGED, RiskLevel.HIGH),
            Triple(-40.0, ComfortLevel.DISCOURAGED, RiskLevel.VERY_HIGH)
        )
        cases.forEach { (temperature, expectedComfort, expectedRisk) ->
            val assessment = ComfortRiskAssessment.assessModel(
                input(
                    temperatureC = temperature,
                    windKmh = 0.0,
                    windDefinition = WindMeanDefinition.TEN_MINUTE_MEAN_AT_10M
                )
            )
            assertEquals("temperature=$temperature comfort", expectedComfort, assessment.temperature.comfort)
            assertEquals("temperature=$temperature risk", expectedRisk, assessment.temperature.risk)
        }
    }

    private fun humidityForHumidex(temperatureC: Double, targetHumidex: Double): Double {
        val vapourPressure = 10.0 + (targetHumidex - temperatureC) / 0.5555
        val saturation = 6.112 * exp(17.62 * temperatureC / (243.12 + temperatureC))
        return vapourPressure / saturation * 100.0
    }

    @Test
    fun appliesExactHumidexComfortAndRiskBoundaries() {
        val lowHumidex = ComfortRiskAssessment.assessModel(
            input(temperatureC = 18.0, humidityPercent = humidityForHumidex(18.0, 19.9))
        )
        assertEquals(ComfortLevel.VERY_FAVORABLE, lowHumidex.temperature.comfort)
        val cases = listOf(
            Triple(29.9, ComfortLevel.FAVORABLE, RiskLevel.VERY_LOW),
            Triple(30.1, ComfortLevel.UNFAVORABLE, RiskLevel.MODERATE),
            Triple(39.9, ComfortLevel.UNFAVORABLE, RiskLevel.MODERATE),
            Triple(40.1, ComfortLevel.DISCOURAGED, RiskLevel.HIGH),
            Triple(45.9, ComfortLevel.DISCOURAGED, RiskLevel.HIGH),
            Triple(46.1, ComfortLevel.DISCOURAGED, RiskLevel.VERY_HIGH)
        )
        cases.forEach { (targetHumidex, expectedComfort, expectedRisk) ->
            val humidity = humidityForHumidex(30.0, targetHumidex)
            val assessment = ComfortRiskAssessment.assessModel(
                input(temperatureC = 30.0, humidityPercent = humidity)
            )
            assertEquals("Humidex=$targetHumidex comfort", expectedComfort, assessment.temperature.comfort)
            assertEquals("Humidex=$targetHumidex risk", expectedRisk, assessment.temperature.risk)
        }
    }

    @Test
    fun officialVigilanceLevelsAreAnAbsoluteRiskFloor() {
        val cases = listOf(
            DepartmentVigilance.GREEN to RiskLevel.VERY_LOW,
            DepartmentVigilance.YELLOW to RiskLevel.MODERATE,
            DepartmentVigilance.ORANGE to RiskLevel.HIGH,
            DepartmentVigilance.RED to RiskLevel.VERY_HIGH
        )
        cases.forEach { (official, expected) ->
            val result = ComfortRiskAssessment.assessHour(t0, listOf(input()), official)
            assertEquals("official=$official", expected, result.risk)
        }
    }

    @Test
    fun nonZeroRainProbabilityWithZeroAmountRemainsUnevaluated() {
        val assessment = ComfortRiskAssessment.assessModel(
            input(precipitationMm = 0.0, precipitationProbabilityPercent = 60)
        )
        assertNull(assessment.rain.comfort)
        assertNull(assessment.rain.risk)
        assertTrue(assessment.rain.incomplete)
    }

    @Test
    fun positiveRainAmountIsNotCancelledByZeroProbability() {
        val assessment = ComfortRiskAssessment.assessModel(
            input(precipitationMm = 5.0, precipitationProbabilityPercent = 0)
        )
        assertEquals(RiskLevel.MODERATE, assessment.rain.risk)
        assertTrue(assessment.rain.incomplete)
    }

    @Test
    fun thunderstormSignalRaisesRiskWithoutBeingAveragedAway() {
        val assessment = ComfortRiskAssessment.assessModel(
            input(weatherDescription = "Orage avec pluie")
        )
        assertEquals(RiskLevel.HIGH, assessment.phenomena.risk)
        assertEquals(RiskLevel.HIGH, assessment.risk)
        assertEquals(ComfortLevel.DISCOURAGED, assessment.comfort)
        assertTrue(assessment.phenomena.incomplete)
    }

    @Test
    fun hailSignalRaisesRiskAndRemainsExplicit() {
        val assessment = ComfortRiskAssessment.assessModel(
            input(weatherDescription = "Averses de grêle")
        )
        assertEquals(RiskLevel.HIGH, assessment.phenomena.risk)
        assertTrue(assessment.phenomena.notes.any { it.contains("Grêle") })
    }

    @Test
    fun freezingRainIsTreatedAsASeparateVeryHighRiskPhenomenon() {
        val assessment = ComfortRiskAssessment.assessModel(
            input(weatherDescription = "Pluie verglaçante", precipitationMm = 1.0)
        )
        assertEquals(RiskLevel.VERY_HIGH, assessment.phenomena.risk)
        assertEquals(RiskLevel.VERY_HIGH, assessment.risk)
        assertEquals(ComfortLevel.DISCOURAGED, assessment.phenomena.comfort)
    }

    @Test
    fun snowAndMixedPrecipitationAreNotMisclassifiedAsRain() {
        val snow = ComfortRiskAssessment.assessModel(
            input(weatherDescription = "Neige forte", precipitationMm = 12.0)
        )
        assertNull(snow.rain.risk)
        assertEquals(RiskLevel.MODERATE, snow.phenomena.risk)
        assertEquals(RiskLevel.MODERATE, snow.risk)
        assertTrue(snow.rain.incomplete)

        val mixed = ComfortRiskAssessment.assessModel(
            input(weatherDescription = "Pluie et neige", precipitationMm = 8.0)
        )
        assertNull(mixed.rain.risk)
        assertEquals(RiskLevel.MODERATE, mixed.phenomena.risk)

        val snowShowers = ComfortRiskAssessment.assessModel(
            input(weatherDescription = "Averses de neige", precipitationMm = 8.0)
        )
        assertNull(snowShowers.rain.risk)
        assertEquals(RiskLevel.MODERATE, snowShowers.phenomena.risk)

        val freezingSnow = ComfortRiskAssessment.assessModel(
            input(weatherDescription = "Neige et verglas", precipitationMm = 8.0)
        )
        assertNull(freezingSnow.rain.risk)
        assertEquals(RiskLevel.VERY_HIGH, freezingSnow.risk)
    }

    @Test
    fun ordinaryWeatherDescriptionsDoNotCreateAnArtificialHazard() {
        val assessment = ComfortRiskAssessment.assessModel(
            input(weatherDescription = "Ciel couvert")
        )
        assertNull(assessment.phenomena.risk)
    }

    @Test
    fun unknownPrecipitationTypeKeepsTheRainSignalButMarksItIncomplete() {
        val assessment = ComfortRiskAssessment.assessModel(
            input(
                precipitationMm = 0.2,
                weatherDescription = "Ciel couvert"
            )
        )
        assertEquals(RiskLevel.MODERATE, assessment.rain.risk)
        assertEquals(ComfortLevel.UNFAVORABLE, assessment.rain.comfort)
        assertTrue(assessment.rain.incomplete)
    }

    @Test
    fun keepsThunderstormAndHailSignalsWhenBothAreForecast() {
        val assessment = ComfortRiskAssessment.assessModel(
            input(weatherDescription = "Orage avec grêle")
        )
        assertEquals(RiskLevel.HIGH, assessment.phenomena.risk)
        assertTrue(assessment.phenomena.notes.any { it.contains("Orage") })
        assertTrue(assessment.phenomena.notes.any { it.contains("Grêle") })
    }

    @Test
    fun hourlyAssessmentMarksUncertainHazardDescriptionAsPartial() {
        val hour = ComfortRiskAssessment.assessHour(
            t0,
            listOf(input(weatherDescription = "Orage")),
            DepartmentVigilance.GREEN
        )
        assertEquals(RiskLevel.VERY_LOW, hour.risk)
        assertTrue(hour.incomplete)
    }

}
