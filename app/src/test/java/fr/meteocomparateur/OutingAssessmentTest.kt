package fr.meteocomparateur

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class OutingAssessmentTest {
    private val start = Instant.parse("2026-12-26T22:00:00Z")

    private fun hour(
        at: Instant = start,
        comfort: ComfortLevel? = ComfortLevel.FAVORABLE,
        risk: RiskLevel? = RiskLevel.VERY_LOW,
        official: DepartmentVigilance? = DepartmentVigilance.GREEN,
        rainCount: Int = 5,
        dryCount: Int = 5,
        windCount: Int = 5,
        maxWind: Double? = 20.0,
        temperatureCount: Int = 5,
        thermalCount: Int = 5,
        thermalComfort: ComfortLevel? = ComfortLevel.FAVORABLE,
        thermalRisk: RiskLevel? = RiskLevel.VERY_LOW,
        phenomenonRisk: RiskLevel? = null
    ) = OutingHourInput(
        at, comfort, risk, official, rainCount, dryCount, windCount, maxWind,
        temperatureCount, thermalCount, thermalComfort, thermalRisk, phenomenonRisk
    )

    @Test fun favourableRequiresDryCalmMildConditionsAndVeryLowRisk() {
        assertEquals(OutingAdvice.FAVORABLE, OutingAssessment.evaluate(hour(comfort = ComfortLevel.FAVORABLE)))
    }

    @Test fun moderateRiskOrYellowVigilanceMeansPrecautions() {
        assertEquals(
            OutingAdvice.POSSIBLE_WITH_PRECAUTIONS,
            OutingAssessment.evaluate(hour(risk = RiskLevel.MODERATE, official = DepartmentVigilance.YELLOW))
        )
    }

    @Test fun windAboveThirtyOrRainConsensusFailureMeansUnfavourable() {
        assertEquals(OutingAdvice.UNFAVORABLE, OutingAssessment.evaluate(hour(maxWind = 31.0)))
        assertEquals(OutingAdvice.UNFAVORABLE, OutingAssessment.evaluate(hour(dryCount = 3)))
    }

    @Test fun strongHeatOrColdIsNotClassifiedAsFavourable() {
        assertEquals(
            OutingAdvice.UNFAVORABLE,
            OutingAssessment.evaluate(hour(thermalComfort = ComfortLevel.UNFAVORABLE, thermalRisk = RiskLevel.MODERATE))
        )
        assertEquals(
            OutingAdvice.DISCOURAGED,
            OutingAssessment.evaluate(hour(thermalComfort = ComfortLevel.DISCOURAGED, thermalRisk = RiskLevel.HIGH))
        )
    }

    @Test fun highRiskOrSeverePhenomenonCannotBeCompensatedByComfort() {
        assertEquals(
            OutingAdvice.DISCOURAGED,
            OutingAssessment.evaluate(hour(comfort = ComfortLevel.VERY_FAVORABLE, risk = RiskLevel.VERY_HIGH))
        )
        assertEquals(
            OutingAdvice.DISCOURAGED,
            OutingAssessment.evaluate(hour(phenomenonRisk = RiskLevel.VERY_HIGH))
        )
    }

    @Test fun missingOfficialVigilanceOrCoverageNeverProducesReassuringAdvice() {
        assertEquals(OutingAdvice.NOT_EVALUABLE, OutingAssessment.evaluate(hour(official = null)))
        assertEquals(OutingAdvice.NOT_EVALUABLE, OutingAssessment.evaluate(hour(rainCount = 2)))
        assertEquals(OutingAdvice.NOT_EVALUABLE, OutingAssessment.evaluate(hour(temperatureCount = 2)))
        assertEquals(OutingAdvice.NOT_EVALUABLE, OutingAssessment.evaluate(hour(thermalCount = 2)))
    }

    @Test fun windowsCanCrossMidnightAndRequireTwoConsecutiveHours() {
        val first = hour(at = start)
        val second = hour(at = start.plusSeconds(3600))
        val single = OutingAssessment.windows(listOf(first))
        val crossing = OutingAssessment.windows(listOf(first, second))
        assertTrue(single.isEmpty())
        assertEquals(1, crossing.size)
        assertEquals(start, crossing.single().start)
        assertEquals(start.plusSeconds(7200), crossing.single().endExclusive)
    }

    @Test fun greenOfficialVigilanceDoesNotHideHigherModelRiskInExplanation() {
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
        val text = ComfortRiskNarratives.risk(listOf(assessment), RiskLevel.MODERATE)
        assertTrue(text.contains("vigilance officielle est verte"))
        assertTrue(text.contains("vent"))
    }

    @Test fun minorityRainSignalKeepsThePeriodPossibleWithPrecautions() {
        assertEquals(
            OutingAdvice.POSSIBLE_WITH_PRECAUTIONS,
            OutingAssessment.evaluate(hour(dryCount = 4))
        )
    }

    @Test fun oneSevereThermalSignalCannotBeAveragedAway() {
        assertEquals(
            OutingAdvice.DISCOURAGED,
            OutingAssessment.evaluate(
                hour(
                    thermalCount = 1,
                    thermalComfort = ComfortLevel.DISCOURAGED,
                    thermalRisk = RiskLevel.VERY_HIGH
                )
            )
        )
    }

    @Test fun insufficientCompatibleThermalCoverageNeverProducesAReassuringAdvice() {
        assertEquals(
            OutingAdvice.NOT_EVALUABLE,
            OutingAssessment.evaluate(hour(thermalCount = 2))
        )
    }

    @Test fun yellowOfficialVigilanceIsExplainedAsTheMinimumRiskLevel() {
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
        assertTrue(text.contains("vigilance officielle jaune"))
        assertTrue(text.contains("plancher") || text.contains("minimum"))
    }

    @Test fun comfortExplanationNamesTheThermalDriverWhenItDeterminesTheLevel() {
        val neutral = PhenomenonAssessment(ComfortLevel.FAVORABLE, RiskLevel.VERY_LOW, false)
        val heat = PhenomenonAssessment(
            ComfortLevel.UNFAVORABLE, RiskLevel.HIGH, false, listOf("Humidex calculé : 42.0.")
        )
        val model = ModelComfortRisk(
            "AROME", start, ComfortLevel.UNFAVORABLE, RiskLevel.HIGH,
            neutral, heat, neutral, PhenomenonAssessment(null, null, false), false
        )
        val assessment = HourComfortRisk(
            start, ComfortLevel.UNFAVORABLE, RiskLevel.HIGH,
            DepartmentVigilance.GREEN, false, listOf(model)
        )
        val text = ComfortRiskNarratives.comfort(listOf(assessment), ComfortLevel.UNFAVORABLE)
        assertTrue(text.contains("chaleur et l'humidité"))
    }

    @Test fun anInconsistentRiskBelowOfficialVigilanceCannotProduceAnOutingAdvice() {
        assertEquals(
            OutingAdvice.NOT_EVALUABLE,
            OutingAssessment.evaluate(hour(risk = RiskLevel.VERY_LOW, official = DepartmentVigilance.RED))
        )
    }
}
