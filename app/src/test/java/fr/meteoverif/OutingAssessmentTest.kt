package fr.meteoverif

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class OutingAssessmentTest {
    private val start = Instant.parse("2026-12-26T22:00:00Z")

    private fun hour(
        at: Instant = start,
        comfort: ComfortLevel? = ComfortLevel.FAVORABLE,
        official: DepartmentVigilance? = DepartmentVigilance.GREEN,
        rainCount: Int = 5,
        dryCount: Int = 5,
        windCount: Int = 5,
        maxWind: Double? = 20.0,
        temperatureCount: Int = 5,
        thermalCount: Int = 5,
        thermalComfort: ComfortLevel? = ComfortLevel.FAVORABLE,
        dangerousPhenomenon: Boolean = false,
        signals: List<OutingModelSignal>? = null,
        isDaylight: Boolean = true,
        comfortEvidence: List<String> = emptyList()
    ): OutingHourInput {
        // Infoclimat/GFS is excluded from the hourly family vote because its rain
        // accumulation covers three hours; the hourly advice has four usable families.
        val families = listOf(
            WeatherModelFamily.METEO_FRANCE, WeatherModelFamily.ECMWF,
            WeatherModelFamily.DWD, WeatherModelFamily.UKMO
        )
        val effectiveSignals = signals ?: families.mapIndexed { index, family ->
            val rainAvailable = index < rainCount.coerceIn(0, families.size)
            val dry = index < dryCount.coerceIn(0, rainCount.coerceIn(0, families.size))
            OutingModelSignal(
                family = family,
                rainExpected = if (rainAvailable) !dry else null,
                windKmh = maxWind.takeIf { index < windCount.coerceIn(0, families.size) },
                temperatureAvailable = index < temperatureCount.coerceIn(0, families.size),
                thermalAvailable = index < thermalCount.coerceIn(0, families.size)
            )
        }
        return OutingHourInput(
            validAt = at,
            comfort = comfort,
            officialVigilance = official,
            thermalComfort = thermalComfort,
            dangerousPhenomenon = dangerousPhenomenon,
            modelSignals = effectiveSignals,
            isDaylight = isDaylight,
            comfortEvidence = comfortEvidence
        )
    }

    private fun rainSignals(
        wetByFamily: Map<WeatherModelFamily, Pair<Double, Double>>
    ): List<OutingModelSignal> {
        val families = listOf(
            WeatherModelFamily.METEO_FRANCE, WeatherModelFamily.ECMWF,
            WeatherModelFamily.DWD, WeatherModelFamily.UKMO
        )
        return families.map { family ->
            val rain = wetByFamily[family]
            OutingModelSignal(
                family = family,
                rainExpected = rain != null && rain.first >= 0.3,
                windKmh = 20.0,
                temperatureAvailable = true,
                thermalAvailable = true,
                rainIntensityMmPerHour = rain?.first ?: 0.0,
                rainAmountMm = rain?.second ?: 0.0
            )
        }
    }

    @Test fun mapsProvidersToIndependentMeteorologicalFamilies() {
        assertEquals(WeatherModelFamily.METEO_FRANCE, OutingAssessment.familyForProvider("Météo-France"))
        assertEquals(WeatherModelFamily.METEO_FRANCE, OutingAssessment.familyForProvider("ARPEGE"))
        assertEquals(WeatherModelFamily.ECMWF, OutingAssessment.familyForProvider("MET Norway"))
        assertEquals(WeatherModelFamily.DWD, OutingAssessment.familyForProvider("DWD / ICON EU"))
        assertEquals(WeatherModelFamily.UKMO, OutingAssessment.familyForProvider("UKMO Global"))
        assertEquals(WeatherModelFamily.NOAA, OutingAssessment.familyForProvider("Infoclimat"))
        assertEquals(null, OutingAssessment.familyForProvider("Source inconnue"))
    }

    @Test fun favourableRequiresDryCalmMildConditionsUnderGreenVigilance() {
        assertEquals(OutingAdvice.FAVORABLE, OutingAssessment.evaluate(hour(comfort = ComfortLevel.FAVORABLE)))
    }

    @Test fun outingExplanationIsShortAndDetailsExplainTheEvidenceSeparately() {
        val signals = listOf(
            OutingModelSignal(WeatherModelFamily.METEO_FRANCE, true, 35.0, true, true, 0.8, 0.8),
            OutingModelSignal(WeatherModelFamily.ECMWF, false, 20.0, true, true, 0.0, 0.0)
        )
        val assessment = hour(maxWind = 35.0, signals = signals)
        val short = OutingAssessment.explanation(listOf(assessment), OutingAdvice.WITH_PRECAUTIONS)
        val details = OutingAssessment.details(listOf(assessment), OutingAdvice.WITH_PRECAUTIONS)
        assertTrue(short.split(Regex("\\s+")).size <= 20)
        assertFalse(details.contains("Vigilance officielle"))
        assertTrue(details.contains("Pluie prévue"))
        assertTrue(details.contains("Vent maximal prévu toutes sources : 35 km/h"))
    }

    @Test fun shortOutingExplanationDoesNotRepeatOfficialVigilance() {
        val assessment = hour(official = DepartmentVigilance.YELLOW)
        val explanation = OutingAssessment.explanation(
            listOf(assessment), OutingAdvice.WITH_PRECAUTIONS
        )
        assertFalse(explanation.contains("vigilance", ignoreCase = true))
    }
    @Test fun confirmedDangerousPhenomenonIsNotHiddenWhenVigilanceIsUnavailable() {
        assertEquals(
            OutingAdvice.AVOID,
            OutingAssessment.evaluate(
                hour(official = null, dangerousPhenomenon = true)
            )
        )
    }

    @Test fun veryStrongGustIsNotHiddenWhenVigilanceIsUnavailable() {
        val gustOnly = listOf(
            OutingModelSignal(
                WeatherModelFamily.METEO_FRANCE,
                rainExpected = null,
                windKmh = null,
                temperatureAvailable = false,
                thermalAvailable = false,
                gustKmh = 100.0
            )
        )
        assertEquals(
            OutingAdvice.AVOID,
            OutingAssessment.evaluate(hour(official = null, signals = gustOnly))
        )
    }

    @Test fun missingVigilanceStillMakesOrdinaryOutingAdviceUnevaluable() {
        val assessment = hour(official = null)
        assertEquals(OutingAdvice.NOT_EVALUABLE, OutingAssessment.evaluate(assessment))
        val short = OutingAssessment.explanation(listOf(assessment), OutingAdvice.NOT_EVALUABLE)
        val details = OutingAssessment.details(listOf(assessment), OutingAdvice.NOT_EVALUABLE)
        assertTrue(short.contains("bulletin officiel"))
        assertFalse(short.contains("vigilance", ignoreCase = true))
        assertTrue(details.contains("Vigilance officielle : non vérifiable sur toute la période."))
        assertTrue(details.contains("ou la vigilance officielle sont insuffisantes"))
    }

    @Test fun yellowOfficialVigilanceMeansPrecautions() {
        assertEquals(
            OutingAdvice.WITH_PRECAUTIONS,
            OutingAssessment.evaluate(hour(official = DepartmentVigilance.YELLOW))
        )
    }

    @Test fun yellowVigilanceDoesNotDowngradeAConfirmedDangerousPhenomenon() {
        assertEquals(
            OutingAdvice.AVOID,
            OutingAssessment.evaluate(
                hour(official = DepartmentVigilance.YELLOW, dangerousPhenomenon = true)
            )
        )
    }

    @Test fun veryStrongGustAloneIsNotDiscardedForMissingOtherWeatherFields() {
        val gustOnly = listOf(
            OutingModelSignal(
                WeatherModelFamily.METEO_FRANCE,
                rainExpected = null,
                windKmh = null,
                temperatureAvailable = false,
                thermalAvailable = false,
                gustKmh = 100.0
            )
        )
        assertEquals(
            OutingAdvice.AVOID,
            OutingAssessment.evaluate(hour(signals = gustOnly))
        )
    }

    @Test fun avoidExplanationNamesTheDangerousPhenomenonBeforeYellowVigilance() {
        val assessment = hour(
            official = DepartmentVigilance.YELLOW,
            dangerousPhenomenon = true
        )
        val explanation = OutingAssessment.explanation(
            listOf(assessment), OutingAdvice.AVOID
        )
        assertTrue(explanation.contains("phénomène météo dangereux"))
        assertFalse(explanation.contains("vigilance jaune"))
    }

    @Test fun yellowVigilanceDoesNotDowngradeVeryStrongGusts() {
        val signals = listOf(
            OutingModelSignal(WeatherModelFamily.METEO_FRANCE, false, 10.0, true, true, gustKmh = 100.0),
            OutingModelSignal(WeatherModelFamily.ECMWF, false, 12.0, true, true, gustKmh = 20.0)
        )
        assertEquals(
            OutingAdvice.AVOID,
            OutingAssessment.evaluate(hour(official = DepartmentVigilance.YELLOW, signals = signals))
        )
    }

    @Test fun yellowVigilanceDoesNotDowngradeSevereRainConfirmedByTwoFamilies() {
        val signals = listOf(
            OutingModelSignal(WeatherModelFamily.METEO_FRANCE, true, 10.0, true, true, 2.5, 2.5),
            OutingModelSignal(WeatherModelFamily.ECMWF, true, 12.0, true, true, 2.5, 2.5)
        )
        assertEquals(
            OutingAdvice.AVOID,
            OutingAssessment.evaluate(hour(official = DepartmentVigilance.YELLOW, signals = signals))
        )
    }

    @Test fun yellowOfficialVigilanceMeansPrecautionsEvenWithMissingForecastCoverage() {
        assertEquals(
            OutingAdvice.WITH_PRECAUTIONS,
            OutingAssessment.evaluate(
                hour(
                    comfort = null,
                    official = DepartmentVigilance.YELLOW,
                    rainCount = 0,
                    dryCount = 0,
                    windCount = 0,
                    maxWind = null,
                    temperatureCount = 0,
                    thermalCount = 0,
                    thermalComfort = null
                )
            )
        )
    }

    @Test fun outingWindComfortChangesAtTwentyNineKmh() {
        assertEquals(OutingAdvice.FAVORABLE, OutingAssessment.evaluate(hour(maxWind = 28.0)))
        assertEquals(OutingAdvice.WITH_PRECAUTIONS, OutingAssessment.evaluate(hour(maxWind = 29.0)))
    }


    @Test fun veryStrongGustsRemainAnAvoidSignalWithoutChangingOfficialRisk() {
        val signals = listOf(
            OutingModelSignal(WeatherModelFamily.METEO_FRANCE, false, 10.0, true, true, gustKmh = 100.0),
            OutingModelSignal(WeatherModelFamily.ECMWF, false, 12.0, true, true, gustKmh = 20.0)
        )
        assertEquals(
            OutingAdvice.AVOID,
            OutingAssessment.evaluate(hour(signals = signals))
        )
    }

    @Test fun oneWetFamilyTriggersPrecautionsButNotAvoid() {
        assertEquals(OutingAdvice.WITH_PRECAUTIONS, OutingAssessment.evaluate(hour(dryCount = 3)))
    }

    @Test fun strongHeatOrColdUsesPrecautionsOrAvoid() {
        assertEquals(
            OutingAdvice.WITH_PRECAUTIONS,
            OutingAssessment.evaluate(hour(thermalComfort = ComfortLevel.UNFAVORABLE))
        )
        assertEquals(
            OutingAdvice.AVOID,
            OutingAssessment.evaluate(hour(thermalComfort = ComfortLevel.DISCOURAGED))
        )
    }

    @Test fun severePhenomenonCannotBeCompensatedByComfort() {
        assertEquals(
            OutingAdvice.AVOID,
            OutingAssessment.evaluate(hour(comfort = ComfortLevel.VERY_FAVORABLE, dangerousPhenomenon = true))
        )
        assertEquals(
            OutingAdvice.AVOID,
            OutingAssessment.evaluate(hour(dangerousPhenomenon = true))
        )
    }

    @Test fun missingVigilanceOrOnlyOneFamilyNeverProducesReassuringAdvice() {
        assertEquals(OutingAdvice.NOT_EVALUABLE, OutingAssessment.evaluate(hour(official = null)))
        assertEquals(OutingAdvice.FAVORABLE, OutingAssessment.evaluate(hour(rainCount = 2, dryCount = 2)))
        assertEquals(OutingAdvice.FAVORABLE, OutingAssessment.evaluate(hour(temperatureCount = 2)))
        assertEquals(OutingAdvice.FAVORABLE, OutingAssessment.evaluate(hour(thermalCount = 2)))
        assertEquals(OutingAdvice.NOT_EVALUABLE, OutingAssessment.evaluate(hour(rainCount = 1, dryCount = 1)))
    }

    @Test fun windowsAcceptOneOrMoreConsecutiveDaylightHours() {
        val daytimeStart = Instant.parse("2026-12-26T10:00:00Z")
        val first = hour(at = daytimeStart)
        val second = hour(at = daytimeStart.plusSeconds(3600L))
        val single = OutingAssessment.windows(listOf(first))
        val daytimeWindow = OutingAssessment.windows(listOf(first, second))
        assertEquals(1, single.size)
        assertEquals(daytimeStart, single.single().start)
        assertEquals(daytimeStart.plusSeconds(3600L), single.single().endExclusive)
        assertEquals(1, daytimeWindow.size)
        assertEquals(daytimeStart, daytimeWindow.single().start)
        assertEquals(daytimeStart.plusSeconds(7200L), daytimeWindow.single().endExclusive)
    }

    @Test fun isolatedYellowVigilanceHourIsDisplayedAsOneHourWithPrecautions() {
        val window = OutingAssessment.windows(
            listOf(hour(official = DepartmentVigilance.YELLOW))
        ).single()
        assertEquals(OutingAdvice.WITH_PRECAUTIONS, window.advice)
        assertFalse(window.isIsolatedHazard)
        assertEquals(3600L, window.endExclusive.epochSecond - window.start.epochSecond)
    }

    @Test fun adjacentFavourableAndPossibleHoursAreGroupedAndLabelledByWorstHour() {
        val favourable = hour(at = start)
        val possible = hour(at = start.plusSeconds(3600L), official = DepartmentVigilance.YELLOW)
        val window = OutingAssessment.windows(listOf(favourable, possible)).single()
        assertEquals(OutingAdvice.WITH_PRECAUTIONS, window.advice)
        assertEquals(2, window.hours.size)
    }

    @Test fun isolatedOrangeVigilanceHourIsPreservedAsHourToAvoid() {
        val hazard = hour(official = DepartmentVigilance.ORANGE)
        val windows = OutingAssessment.windows(listOf(hazard))
        assertEquals(1, windows.size)
        assertTrue(windows.single().isIsolatedHazard)
        assertEquals(OutingAdvice.AVOID, windows.single().advice)
    }

    @Test fun isolatedHazardSplitsOtherwiseFavourableRangesAndRemainsVisible() {
        val first = hour(at = start)
        val hazard = hour(
            at = start.plusSeconds(2 * 3600L),
            official = DepartmentVigilance.ORANGE
        )
        val last = hour(at = start.plusSeconds(3 * 3600L))
        val windows = OutingAssessment.windows(
            listOf(first, hour(at = start.plusSeconds(3600L)), hazard, last, hour(at = start.plusSeconds(4 * 3600L)))
        )
        assertEquals(3, windows.size)
        assertFalse(windows[0].isIsolatedHazard)
        assertTrue(windows[1].isIsolatedHazard)
        assertFalse(windows[2].isIsolatedHazard)
        assertEquals(OutingAdvice.AVOID, windows[1].advice)
    }

    @Test fun nightHoursAreEvaluatedAndSplitFromDaytimeWithTheirOwnPeriod() {
        val firstDayHour = hour(at = start)
        val nightHour = hour(at = start.plusSeconds(3600L), isDaylight = false)
        val nextDayHour = hour(at = start.plusSeconds(2 * 3600L))
        val windows = OutingAssessment.windows(listOf(firstDayHour, nightHour, nextDayHour))
        assertEquals(3, windows.size)
        assertEquals(firstDayHour.validAt, windows[0].start)
        assertEquals(nightHour.validAt, windows[1].start)
        assertEquals(OutingAdvice.FAVORABLE, windows[1].advice)
        assertEquals(listOf(nightHour), windows[1].hours)
        assertEquals(nextDayHour.validAt, windows[2].start)
    }

    @Test fun consecutiveNightAvoidHoursAreGroupedIntoOneContinuousPeriod() {
        val firstNightHour = hour(at = start, official = DepartmentVigilance.ORANGE, isDaylight = false)
        val secondNightHour = hour(
            at = start.plusSeconds(3600L),
            official = DepartmentVigilance.ORANGE,
            isDaylight = false
        )
        val window = OutingAssessment.windows(listOf(firstNightHour, secondNightHour)).single()
        assertEquals(OutingAdvice.AVOID, window.advice)
        assertEquals(firstNightHour.validAt, window.start)
        assertEquals(secondNightHour.validAt.plusSeconds(3600L), window.endExclusive)
        assertEquals(2, window.hours.size)
        assertEquals(false, window.hours.first().isDaylight)
    }

    @Test fun isolatedFavourableHourIsPresentedAsAValidOneHourOutingWindow() {
        val window = OutingAssessment.windows(listOf(hour())).single()
        assertEquals(OutingAdvice.FAVORABLE, window.advice)
        assertFalse(window.isIsolatedHazard)
        assertEquals(3600L, window.endExclusive.epochSecond - window.start.epochSecond)
    }

    @Test fun independentFamiliesPreventMeteoFranceDoubleVote() {
        val signals = listOf(
            OutingModelSignal(WeatherModelFamily.METEO_FRANCE, true, 10.0, true, true),
            OutingModelSignal(WeatherModelFamily.METEO_FRANCE, true, 12.0, true, true),
            OutingModelSignal(WeatherModelFamily.ECMWF, false, 15.0, true, true),
            OutingModelSignal(WeatherModelFamily.DWD, false, 14.0, true, true),
            OutingModelSignal(WeatherModelFamily.UKMO, false, 16.0, true, true)
        )
        val assessment = hour(rainCount = 5, dryCount = 4, signals = signals)
        // Both Météo-France products count as one wet family, not two separate votes.
        // The three other independent families are dry; one wet family still warrants precautions.
        assertEquals(OutingAdvice.WITH_PRECAUTIONS, OutingAssessment.evaluate(assessment))
    }

    @Test fun aWetSignalInTwoIndependentFamiliesCannotBeHiddenByProviderCounts() {
        val signals = listOf(
            OutingModelSignal(WeatherModelFamily.METEO_FRANCE, false, 10.0, true, true),
            OutingModelSignal(WeatherModelFamily.METEO_FRANCE, true, 12.0, true, true),
            OutingModelSignal(WeatherModelFamily.ECMWF, true, 15.0, true, true),
            OutingModelSignal(WeatherModelFamily.DWD, false, 14.0, true, true),
            OutingModelSignal(WeatherModelFamily.UKMO, false, 16.0, true, true)
        )
        assertEquals(
            OutingAdvice.WITH_PRECAUTIONS,
            OutingAssessment.evaluate(hour(signals = signals))
        )
    }

    @Test fun twentyEightCelsiusAndFiftyPercentHumidityIsNotAutomaticallyUnfavourable() {
        val model = ComfortRiskAssessment.assessModel(
            ForecastAssessmentInput(
                provider = "MET Norway",
                validAt = start,
                temperatureC = 28.0,
                humidityPercent = 50.0,
                windKmh = 10.0,
                windDefinition = WindMeanDefinition.TEN_MINUTE_MEAN_AT_10M,
                gustKmh = 10.0,
                gustDefinition = GustDefinition.THREE_SECOND_MAX_AT_10M,
                precipitationMm = 0.0,
                precipitationIntervalSeconds = 3600L,
                precipitationProbabilityPercent = 0,
                weatherDescription = "Ciel dégagé",
                precipitationStartAt = start,
                precipitationEndAt = start.plusSeconds(3600L)
            )
        )
        val signals = listOf(
            OutingModelSignal(WeatherModelFamily.METEO_FRANCE, false, 10.0, true, true),
            OutingModelSignal(WeatherModelFamily.ECMWF, false, 10.0, true, true),
            OutingModelSignal(WeatherModelFamily.DWD, false, 10.0, true, true)
        )
        val hour = hour(
            comfort = model.comfort,
                        thermalComfort = model.temperature.comfort,
                        signals = signals
        )
        assertEquals(ComfortLevel.FAVORABLE, model.temperature.comfort)
        assertEquals(OutingAdvice.FAVORABLE, OutingAssessment.evaluate(hour))
    }

    @Test fun knownRainIntensityBelowPointThreeDoesNotDowngradeTheOuting() {
        val signals = listOf(
            OutingModelSignal(WeatherModelFamily.METEO_FRANCE, true, 10.0, true, true, 0.2, 0.2),
            OutingModelSignal(WeatherModelFamily.ECMWF, false, 12.0, true, true, 0.0, 0.0)
        )
        assertEquals(OutingAdvice.FAVORABLE, OutingAssessment.evaluate(hour(signals = signals)))
    }

    @Test fun rainIntensityAtPointThreeTriggersPrecautions() {
        val signals = listOf(
            OutingModelSignal(WeatherModelFamily.METEO_FRANCE, true, 10.0, true, true, 0.3, 0.3),
            OutingModelSignal(WeatherModelFamily.ECMWF, false, 12.0, true, true, 0.0, 0.0)
        )
        assertEquals(OutingAdvice.WITH_PRECAUTIONS, OutingAssessment.evaluate(hour(signals = signals)))
    }

    @Test fun missingRainIntensityKeepsTheConservativeRainExpectedFallback() {
        val signals = listOf(
            OutingModelSignal(WeatherModelFamily.METEO_FRANCE, true, 10.0, true, true),
            OutingModelSignal(WeatherModelFamily.ECMWF, false, 12.0, true, true)
        )
        assertEquals(OutingAdvice.WITH_PRECAUTIONS, OutingAssessment.evaluate(hour(signals = signals)))
    }

    @Test fun twoAvailableHourlyFamiliesAreEnoughForAnAdvice() {
        val twoFamilies = listOf(
            OutingModelSignal(WeatherModelFamily.METEO_FRANCE, false, 15.0, true, true),
            OutingModelSignal(WeatherModelFamily.ECMWF, false, 14.0, true, true)
        )
        assertEquals(
            OutingAdvice.FAVORABLE,
            OutingAssessment.evaluate(hour(signals = twoFamilies))
        )
    }

    @Test fun twoFamiliesWithRainDataAreEnoughWhenOtherCoverageIsPresent() {
        val signals = listOf(
            OutingModelSignal(WeatherModelFamily.METEO_FRANCE, false, 10.0, true, true),
            OutingModelSignal(WeatherModelFamily.ECMWF, false, 15.0, true, true),
            OutingModelSignal(WeatherModelFamily.DWD, null, 14.0, true, true),
            OutingModelSignal(WeatherModelFamily.UKMO, null, 16.0, true, true)
        )
        assertEquals(
            OutingAdvice.FAVORABLE,
            OutingAssessment.evaluate(hour(signals = signals))
        )
    }

    @Test fun oneSevereRainFamilyIsPrecautionButTwoSevereFamiliesMeanAvoid() {
        val oneSevere = listOf(
            OutingModelSignal(WeatherModelFamily.METEO_FRANCE, true, 10.0, true, true, 2.5, 2.5),
            OutingModelSignal(WeatherModelFamily.ECMWF, false, 10.0, true, true, 0.0, 0.0)
        )
        val twoSevere = oneSevere.map { it.copy(
            rainExpected = true,
            rainIntensityMmPerHour = 2.5,
            rainAmountMm = 2.5
        ) }
        assertEquals(
            OutingAdvice.WITH_PRECAUTIONS,
            OutingAssessment.evaluate(hour(signals = oneSevere))
        )
        assertEquals(
            OutingAdvice.AVOID,
            OutingAssessment.evaluate(hour(signals = twoSevere))
        )
    }

    @Test fun cumulativeRainAboveOneMillimetreMakesTheWholeWindowPrecautionary() {
        fun rainyHour(at: Instant) = hour(
            at = at,
            signals = listOf(
                OutingModelSignal(WeatherModelFamily.METEO_FRANCE, false, 10.0, true, true, 0.2, 0.6),
                OutingModelSignal(WeatherModelFamily.ECMWF, false, 10.0, true, true, 0.2, 0.6)
            )
        )
        val window = OutingAssessment.windows(
            listOf(rainyHour(start), rainyHour(start.plusSeconds(3600L)))
        ).single()
        assertEquals(OutingAdvice.WITH_PRECAUTIONS, window.advice)
    }


    @Test fun duplicateProductsInOneFamilyDoNotDoubleCountRainCumulative() {
        fun hourWithDuplicateProducts(at: Instant) = hour(
            at = at,
            signals = listOf(
                OutingModelSignal(WeatherModelFamily.METEO_FRANCE, false, 10.0, true, true, 0.2, 0.3),
                OutingModelSignal(WeatherModelFamily.METEO_FRANCE, false, 11.0, true, true, 0.2, 0.3),
                OutingModelSignal(WeatherModelFamily.ECMWF, false, 10.0, true, true, 0.2, 0.3),
                OutingModelSignal(WeatherModelFamily.ECMWF, false, 11.0, true, true, 0.2, 0.3)
            )
        )
        val window = OutingAssessment.windows(
            listOf(hourWithDuplicateProducts(start), hourWithDuplicateProducts(start.plusSeconds(3600L)))
        ).single()
        assertEquals(OutingAdvice.FAVORABLE, window.advice)
    }

    @Test fun oneSevereThermalSignalCannotBeAveragedAway() {
        assertEquals(
            OutingAdvice.AVOID,
            OutingAssessment.evaluate(
                hour(
                    thermalCount = 1,
                    thermalComfort = ComfortLevel.DISCOURAGED,
                    
                )
            )
        )
    }

    @Test fun twoCompatibleThermalFamiliesAreSufficientForAnAdvice() {
        assertEquals(
            OutingAdvice.FAVORABLE,
            OutingAssessment.evaluate(hour(thermalCount = 2))
        )
    }

    @Test fun greenOfficialVigilanceIsTheOnlyRiskExplanation() {
        val wind = PhenomenonAssessment(null, RiskLevel.MODERATE, false)
        val neutral = PhenomenonAssessment(ComfortLevel.FAVORABLE, RiskLevel.VERY_LOW, false)
        val model = ModelComfortRisk(
            "AROME", start, ComfortLevel.FAVORABLE, RiskLevel.MODERATE,
            wind, neutral, neutral, PhenomenonAssessment(null, null, false), false
        )
        val assessment = HourComfortRisk(
            start, ComfortLevel.FAVORABLE, RiskLevel.MODERATE,
            DepartmentVigilance.GREEN, false, listOf(model)
        )
        val text = ComfortRiskNarratives.risk(listOf(assessment), RiskLevel.VERY_LOW)
        assertTrue(text.contains("Vigilance officielle Météo-France : verte"))
        assertFalse(text.contains("vent"))
    }

    @Test fun yellowOfficialVigilanceIsExplainedWithItsOfficialLabel() {
        val neutral = PhenomenonAssessment(ComfortLevel.FAVORABLE, RiskLevel.VERY_LOW, false)
        val model = ModelComfortRisk(
            "AROME", start, ComfortLevel.FAVORABLE, RiskLevel.VERY_LOW,
            neutral, neutral, neutral, PhenomenonAssessment(null, null, false), false
        )
        val assessment = HourComfortRisk(
            start, ComfortLevel.FAVORABLE, RiskLevel.MODERATE,
            DepartmentVigilance.YELLOW, false, listOf(model)
        )
        val text = ComfortRiskNarratives.risk(listOf(assessment), RiskLevel.MODERATE)
        assertTrue(text.contains("Vigilance officielle Météo-France : jaune"))
        assertFalse(text.contains("risque"))
    }

    @Test fun comfortExplanationNamesTheThermalDriverAndItsEvidence() {
        val neutral = PhenomenonAssessment(ComfortLevel.FAVORABLE, RiskLevel.VERY_LOW, false)
        val heat = PhenomenonAssessment(
            ComfortLevel.UNFAVORABLE, RiskLevel.MODERATE, false,
            listOf("Température réelle : 32.0 °C ; humidité : 70 % ; Humidex calculé : 39.0.")
        )
        val model = ModelComfortRisk(
            "AROME", start, ComfortLevel.UNFAVORABLE, RiskLevel.MODERATE,
            neutral, heat, neutral, PhenomenonAssessment(null, null, false), false
        )
        val assessment = HourComfortRisk(
            start, ComfortLevel.UNFAVORABLE, RiskLevel.MODERATE,
            DepartmentVigilance.GREEN, false, listOf(model)
        )
        val text = ComfortRiskNarratives.comfort(listOf(assessment), ComfortLevel.UNFAVORABLE)
        assertTrue(text.contains("chaleur et l'humidité"))
        assertTrue(text.contains("Humidex calculé : 39.0"))
    }

    @Test fun twentyTwoKmhWindAloneDoesNotTriggerPrecautions() {
        val assessment = hour(maxWind = 22.0)
        assertEquals(OutingAdvice.FAVORABLE, OutingAssessment.evaluate(assessment))
        assertTrue(OutingAssessment.explanation(listOf(assessment), OutingAdvice.FAVORABLE)
            .contains("conditions globalement favorables"))
    }

    @Test fun yellowVigilanceDoesNotBlameA22KmhWindForPrecautions() {
        val signals = listOf(
            OutingModelSignal(WeatherModelFamily.METEO_FRANCE, false, 22.0, true, true),
            OutingModelSignal(WeatherModelFamily.ECMWF, false, 21.0, true, true)
        )
        val assessment = hour(
            maxWind = 22.0,
            official = DepartmentVigilance.YELLOW,
            signals = signals
        )
        assertEquals(OutingAdvice.WITH_PRECAUTIONS, OutingAssessment.evaluate(assessment))
        val details = OutingAssessment.details(
            listOf(assessment), OutingAdvice.WITH_PRECAUTIONS
        )
        assertTrue(details.contains("Vigilance officielle Météo-France : jaune"))
        assertFalse(details.contains("Vent prévu"))
        assertFalse(details.contains("22 km/h"))
    }

    @Test fun yellowVigilanceDoesNotMisattributeCumulativeRainAsTheDowngradeCause() {
        val signals = listOf(
            OutingModelSignal(WeatherModelFamily.METEO_FRANCE, false, 22.0, true, true, 0.0, 0.6),
            OutingModelSignal(WeatherModelFamily.ECMWF, false, 21.0, true, true, 0.0, 0.0),
            OutingModelSignal(WeatherModelFamily.DWD, false, 20.0, true, true, 0.0, 0.0),
            OutingModelSignal(WeatherModelFamily.UKMO, false, 19.0, true, true, 0.0, 0.0)
        )
        val first = hour(at = start, maxWind = 22.0, official = DepartmentVigilance.YELLOW, signals = signals)
        val second = hour(
            at = start.plusSeconds(3600L),
            maxWind = 22.0,
            official = DepartmentVigilance.YELLOW,
            signals = signals
        )
        val window = OutingAssessment.windows(listOf(first, second)).single()
        assertEquals(OutingAdvice.WITH_PRECAUTIONS, window.advice)
        val explanation = OutingAssessment.explanation(window.hours, window.advice)
        val details = OutingAssessment.details(window.hours, window.advice)
        assertFalse(explanation.contains("vigilance", ignoreCase = true))
        assertFalse(explanation.contains("cumul de pluie"))
        assertTrue(details.contains("Vigilance officielle Météo-France : jaune"))
        assertFalse(details.contains("Cumul de pluie prévu"))
        assertFalse(details.contains("Pluie prévue"))
        assertFalse(details.contains("22 km/h"))
    }

    @Test fun cumulativeRainOverOneMillimeterIsNamedAsTheReasonForPrecautions() {
        val signals = listOf(
            OutingModelSignal(WeatherModelFamily.METEO_FRANCE, false, 22.0, true, true, 0.0, 0.6),
            OutingModelSignal(WeatherModelFamily.ECMWF, false, 21.0, true, true, 0.0, 0.0),
            OutingModelSignal(WeatherModelFamily.DWD, false, 20.0, true, true, 0.0, 0.0),
            OutingModelSignal(WeatherModelFamily.UKMO, false, 19.0, true, true, 0.0, 0.0)
        )
        val first = hour(at = start, maxWind = 22.0, signals = signals)
        val second = hour(at = start.plusSeconds(3600L), maxWind = 22.0, signals = signals)
        val window = OutingAssessment.windows(listOf(first, second)).single()
        assertEquals(OutingAdvice.WITH_PRECAUTIONS, window.advice)
        val explanation = OutingAssessment.explanation(window.hours, window.advice)
        val details = OutingAssessment.details(window.hours, window.advice)
        assertTrue(explanation.contains("cumul de pluie > 1 mm"))
        assertTrue(details.contains("Cumul de pluie prévu sur la période"))
        assertTrue(details.contains("Météo-France : 1,2 mm"))
        assertFalse(details.contains("Vent moyen prévu"))
        assertFalse(details.contains("22 km/h"))
    }

    @Test fun whyListsHeatAndHumidityEvidenceWhenThermalComfortTriggersPrecautions() {
        val thermalNote = "Température réelle : 32.0 °C ; humidité : 70 % ; Humidex calculé : 39.0."
        val signals = listOf(
            OutingModelSignal(WeatherModelFamily.METEO_FRANCE, false, 10.0, true, true),
            OutingModelSignal(WeatherModelFamily.ECMWF, false, 10.0, true, true)
        )
        val assessment = hour(
            comfort = ComfortLevel.UNFAVORABLE,
            thermalComfort = ComfortLevel.UNFAVORABLE,
            signals = signals,
            comfortEvidence = listOf("Thermique — Météo-France : $thermalNote", "Thermique — ECMWF : $thermalNote")
        )
        val details = OutingAssessment.details(
            listOf(assessment), OutingAdvice.WITH_PRECAUTIONS
        )
        assertTrue(details.contains("Confort thermique :"))
        assertTrue(details.contains("Température réelle : 32.0 °C"))
        assertTrue(details.contains("humidité : 70 %"))
        assertTrue(details.contains("Humidex calculé : 39.0"))
        assertFalse(details.contains("Vent moyen prévu"))
    }

    @Test fun whyListsHourlyRainQuantityOnlyWhenRainContributesToDowngrade() {
        val rainy = listOf(
            OutingModelSignal(
                WeatherModelFamily.METEO_FRANCE, true, 20.0, true, true,
                rainIntensityMmPerHour = 0.8, rainAmountMm = 0.8
            ),
            OutingModelSignal(
                WeatherModelFamily.ECMWF, false, 18.0, true, true,
                rainIntensityMmPerHour = 0.0, rainAmountMm = 0.0
            )
        )
        val assessment = hour(signals = rainy)
        val details = OutingAssessment.details(
            listOf(assessment), OutingAdvice.WITH_PRECAUTIONS
        )
        assertTrue(details.contains("Pluie prévue : jusqu'à 0,8 mm/h"))
        assertFalse(details.contains("Vent moyen prévu"))
    }

    @Test fun whyDoesNotShowUnknownPrecipitationTypeOrGenericOtherIndicators() {
        val persistentRainNote =
            "Pluie mesurable continue sur au moins deux intervalles : la durée dégrade le confort d'un niveau."
        val signals = listOf(
            OutingModelSignal(
                WeatherModelFamily.METEO_FRANCE, true, 20.0, true, true,
                rainIntensityMmPerHour = 0.8, rainAmountMm = 0.8
            ),
            OutingModelSignal(
                WeatherModelFamily.ECMWF, false, 18.0, true, true,
                rainIntensityMmPerHour = 0.0, rainAmountMm = 0.0
            )
        )
        val assessment = hour(
            comfort = ComfortLevel.UNFAVORABLE,
            thermalComfort = ComfortLevel.FAVORABLE,
            signals = signals,
            comfortEvidence = listOf(
                "Pluie — Météo-France : Intensité moyenne sur 1,0 h : 0,8 mm/h. $persistentRainNote"
            )
        )
        val details = OutingAssessment.details(
            listOf(assessment), OutingAdvice.WITH_PRECAUTIONS
        )
        assertTrue(details.contains("Pluie : Météo-France"))
        assertFalse(details.contains("Pluie prévue :"))
        assertTrue("Preuve de persistance absente : $details", details.contains(persistentRainNote))
        assertFalse(details.contains("Type de précipitation non identifié"))
        assertFalse(details.contains("Autres indicateurs"))
    }

    @Test fun whyConsolidatesRainEvidenceFromSameProviderAcrossHours() {
        val signals = listOf(
            OutingModelSignal(WeatherModelFamily.METEO_FRANCE, true, 10.0, true, true, 0.4, 0.4),
            OutingModelSignal(WeatherModelFamily.ECMWF, true, 12.0, true, true, 0.5, 0.5)
        )
        val assessment = hour(
            comfort = ComfortLevel.UNFAVORABLE,
            thermalComfort = ComfortLevel.FAVORABLE,
            signals = signals,
            comfortEvidence = listOf(
                "Pluie — Météo-France : Intensité moyenne sur 1.0 h : 0.4 mm/h.",
                "Pluie — Météo-France : Intensité moyenne sur 1.0 h : 0.5 mm/h.",
                "Pluie — ECMWF : Intensité moyenne sur 1.0 h : 0.5 mm/h."
            )
        )
        val details = OutingAssessment.details(
            listOf(assessment), OutingAdvice.WITH_PRECAUTIONS
        )
        assertTrue(details.contains("Pluie : Météo-France"))
        assertTrue(details.contains("ECMWF — Intensité moyenne sur 1 h : 0,5 mm/h."))
        assertTrue(details.contains("de 0,4 à 0,5 mm/h selon les heures"))
        assertFalse(details.contains("Pluie prévue :"))
        assertEquals(1, Regex("Pluie").findAll(details).count())
    }

    @Test fun whyConsolidatesThermalAndPhenomenonEvidenceIntoOneLineEach() {
        val assessment = hour(
            comfort = ComfortLevel.UNFAVORABLE,
            thermalComfort = ComfortLevel.UNFAVORABLE,
            signals = listOf(
                OutingModelSignal(WeatherModelFamily.METEO_FRANCE, false, 10.0, true, true),
                OutingModelSignal(WeatherModelFamily.ECMWF, false, 12.0, true, true)
            ),
            comfortEvidence = listOf(
                "Thermique — Météo-France : Humidex calculé : 36.0.",
                "Thermique — Météo-France : Humidex calculé : 38.0.",
                "Thermique — ECMWF : Humidex calculé : 37.0.",
                "Phénomène — Météo-France : Orage signalé.",
                "Phénomène — Météo-France : Grêle signalée."
            )
        )
        val details = OutingAssessment.details(listOf(assessment), OutingAdvice.WITH_PRECAUTIONS)
        assertEquals(1, Regex("Confort thermique :").findAll(details).count())
        assertEquals(1, Regex("Phénomènes météo :").findAll(details).count())
        assertTrue(details.contains("Humidex calculé : 36.0."))
        assertTrue(details.contains("Humidex calculé : 38.0."))
        assertTrue(details.contains("Orage signalé. Grêle signalée."))
    }

    @Test fun whyIncludesComfortEvidenceFromInfoclimatWithoutAddingAnHourlyFamilyVote() {
        val hourlyFamilies = listOf(
            OutingModelSignal(WeatherModelFamily.METEO_FRANCE, false, 10.0, true, true),
            OutingModelSignal(WeatherModelFamily.ECMWF, false, 12.0, true, true)
        )
        val assessment = hour(
            comfort = ComfortLevel.UNFAVORABLE,
            thermalComfort = ComfortLevel.FAVORABLE,
            signals = hourlyFamilies,
            comfortEvidence = listOf(
                "Pluie — Infoclimat : Intensité moyenne sur 3,0 h : 0,2 mm/h."
            )
        )
        val details = OutingAssessment.details(
            listOf(assessment), OutingAdvice.WITH_PRECAUTIONS
        )
        assertTrue(details.contains("Pluie : Infoclimat"))
        assertTrue(details.contains("0,2 mm/h"))
        assertFalse(details.contains("Type de précipitation non identifié"))
    }

    @Test fun whyDoesNotListComfortEvidenceWhenItDidNotAffectTheAdvice() {
        val assessment = hour(
            comfort = ComfortLevel.FAVORABLE,
            comfortEvidence = listOf("Pluie — Infoclimat : Intensité moyenne sur 3,0 h : 0,2 mm/h.")
        )
        val details = OutingAssessment.details(listOf(assessment), OutingAdvice.FAVORABLE)
        assertFalse(details.contains("Pluie — Infoclimat"))
        assertTrue(details.contains("Aucun indicateur météo"))
    }

    @Test fun anInconsistentRiskBelowOfficialVigilanceCannotProduceAnOutingAdvice() {
        assertEquals(
            OutingAdvice.AVOID,
            OutingAssessment.evaluate(hour(official = DepartmentVigilance.RED))
        )
    }

    @Test fun subThresholdDrizzleBelowOneMillimetreDoesNotDowngradeAWindow() {
        val hours = (0 until 4).map { index ->
            hour(
                at = start.plusSeconds(index * 3600L),
                signals = rainSignals(mapOf(WeatherModelFamily.METEO_FRANCE to (0.2 to 0.2)))
            )
        }
        val window = OutingAssessment.windows(hours).single()
        assertEquals(OutingAdvice.FAVORABLE, window.advice)
        assertTrue(OutingAssessment.explanation(hours, window.advice).contains("Bonne sortie"))
        assertTrue(OutingAssessment.details(hours, window.advice).contains("Aucun indicateur"))
    }

    @Test fun moderateRainOverFourHoursTriggersPrecautions() {
        val hours = (0 until 4).map { index ->
            hour(
                at = start.plusSeconds(index * 3600L),
                signals = rainSignals(mapOf(WeatherModelFamily.METEO_FRANCE to (0.4 to 0.4)))
            )
        }
        val window = OutingAssessment.windows(hours).single()
        assertEquals(OutingAdvice.WITH_PRECAUTIONS, window.advice)
        assertTrue(OutingAssessment.explanation(hours, window.advice).contains("pluie probable"))
        assertTrue(OutingAssessment.details(hours, window.advice).contains("Pluie prévue"))
    }

    @Test fun severeRainFromTwoFamiliesPreservesAnIsolatedAvoidHour() {
        val assessment = hour(
            signals = rainSignals(
                mapOf(
                    WeatherModelFamily.METEO_FRANCE to (2.5 to 2.5),
                    WeatherModelFamily.ECMWF to (2.5 to 2.5)
                )
            )
        )
        val window = OutingAssessment.windows(listOf(assessment)).single()
        assertEquals(OutingAdvice.AVOID, window.advice)
        assertTrue(window.isIsolatedHazard)
        assertEquals(3600L, window.endExclusive.epochSecond - window.start.epochSecond)
    }

    @Test fun severeRainFromOnlyOneFamilyTriggersPrecautionsNotAvoid() {
        val assessment = hour(
            signals = rainSignals(
                mapOf(WeatherModelFamily.METEO_FRANCE to (2.5 to 2.5))
            )
        )
        assertEquals(OutingAdvice.WITH_PRECAUTIONS, OutingAssessment.evaluate(assessment))
    }

    @Test fun threeHourRainAccumulationCannotConfirmAnHourlySevereRainSignal() {
        val hourlySignals = rainSignals(
            mapOf(WeatherModelFamily.METEO_FRANCE to (2.5 to 2.5))
        )
        val threeHourSource = OutingModelSignal(
            family = WeatherModelFamily.NOAA,
            rainExpected = null,
            windKmh = 20.0,
            temperatureAvailable = true,
            thermalAvailable = true,
            rainIntensityMmPerHour = null,
            rainAmountMm = null
        )
        val assessment = hour(signals = hourlySignals + threeHourSource)
        assertEquals(OutingAdvice.WITH_PRECAUTIONS, OutingAssessment.evaluate(assessment))
    }


    @Test fun cumulativeSubThresholdRainIsExplicitlyExplainedWhenItDowngradesAWindow() {
        val hours = (0 until 4).map { index ->
            hour(
                at = start.plusSeconds(index * 3600L),
                signals = rainSignals(mapOf(WeatherModelFamily.METEO_FRANCE to (0.29 to 0.29)))
            )
        }
        val window = OutingAssessment.windows(hours).single()
        assertEquals(OutingAdvice.WITH_PRECAUTIONS, window.advice)
        assertTrue(OutingAssessment.explanation(hours, window.advice).contains("cumul de pluie > 1 mm"))
        assertTrue(OutingAssessment.details(hours, window.advice).contains("Cumul de pluie prévu"))
    }

    @Test fun favourableAdviceDoesNotListUntriggeredAdverseFactors() {
        val assessment = hour()
        assertEquals(
            "Bonne sortie : conditions globalement favorables.",
            OutingAssessment.explanation(listOf(assessment), OutingAdvice.FAVORABLE)
        )
        assertTrue(
            OutingAssessment.details(listOf(assessment), OutingAdvice.FAVORABLE)
                .contains("Aucun indicateur météo n'a déclassé cet avis.")
        )
    }


    @Test fun maximumWindFromOneSourceIsNotMaskedByLowerOtherModels() {
        val signals = rainSignals(emptyMap()).mapIndexed { index, signal ->
            signal.copy(windKmh = if (index == 0) 29.0 else 20.0)
        }
        val assessment = hour(signals = signals)
        assertEquals(OutingAdvice.WITH_PRECAUTIONS, OutingAssessment.evaluate(assessment))
        assertTrue(
            OutingAssessment.details(listOf(assessment), OutingAdvice.WITH_PRECAUTIONS)
                .contains("Vent maximal prévu toutes sources : 29 km/h")
        )
    }

    @Test fun vigilanceIsEvaluatedForEachDateAcrossMidnight() {
        val firstDay = Instant.parse("2026-12-26T22:00:00Z")
        val secondDay = Instant.parse("2026-12-27T00:00:00Z")
        val hours = listOf(
            hour(at = firstDay, official = DepartmentVigilance.GREEN),
            hour(at = firstDay.plusSeconds(3600L), official = DepartmentVigilance.GREEN),
            hour(at = secondDay, official = DepartmentVigilance.ORANGE),
            hour(at = secondDay.plusSeconds(3600L), official = DepartmentVigilance.ORANGE)
        )
        val windows = OutingAssessment.windows(hours)
        assertEquals(2, windows.size)
        assertEquals(OutingAdvice.FAVORABLE, windows[0].advice)
        assertEquals(OutingAdvice.AVOID, windows[1].advice)
        assertEquals(secondDay, windows[1].start)
    }


    @Test fun daylightChangesOnlyTheLabelGroupingNotTheWeatherAdvice() {
        val daytime = hour(official = DepartmentVigilance.GREEN, isDaylight = true)
        val nighttime = hour(official = DepartmentVigilance.GREEN, isDaylight = false)
        assertEquals(OutingAssessment.evaluate(daytime), OutingAssessment.evaluate(nighttime))
        assertEquals(OutingAdvice.FAVORABLE, OutingAssessment.evaluate(nighttime))
    }

    @Test fun consecutiveAvoidHoursRemainGroupedWithinTheSameNightPeriod() {
        val first = hour(at = start, official = DepartmentVigilance.ORANGE, isDaylight = false)
        val second = hour(
            at = start.plusSeconds(3600L),
            official = DepartmentVigilance.ORANGE,
            isDaylight = false
        )
        val window = OutingAssessment.windows(listOf(first, second)).single()
        assertEquals(OutingAdvice.AVOID, window.advice)
        assertEquals(2, window.hours.size)
        assertEquals(7200L, window.endExclusive.epochSecond - window.start.epochSecond)
        assertFalse(window.isIsolatedHazard)
    }

    @Test fun missingDaylightCoordinatesDoNotChangeTheWeatherAdvice() {
        val knownNight = hour(official = DepartmentVigilance.GREEN, isDaylight = false)
        val unknownLight = knownNight.copy(isDaylight = null)
        assertEquals(OutingAssessment.evaluate(knownNight), OutingAssessment.evaluate(unknownLight))
        assertEquals(OutingAdvice.FAVORABLE, OutingAssessment.evaluate(unknownLight))
    }


    @Test fun allTwentyFourForecastHoursRemainRepresentedAcrossDayAndNight() {
        val hours = (0 until 24).map { index ->
            hour(
                at = start.plusSeconds(index * 3600L),
                official = DepartmentVigilance.GREEN,
                isDaylight = index in 7..17
            )
        }
        val windows = OutingAssessment.windows(hours)
        assertEquals(24, windows.sumOf { it.hours.size })
        assertTrue(windows.all { it.advice == OutingAdvice.FAVORABLE })
        assertEquals(24L * 3600L, windows.sumOf {
            it.endExclusive.epochSecond - it.start.epochSecond
        })
    }

}
