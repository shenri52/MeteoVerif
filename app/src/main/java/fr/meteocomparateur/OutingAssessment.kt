package fr.meteocomparateur

import java.time.Instant

internal enum class OutingAdvice(val rank: Int, val label: String) {
    FAVORABLE(1, "Favorable"),
    POSSIBLE_WITH_PRECAUTIONS(2, "Possible avec précautions"),
    UNFAVORABLE(3, "Peu favorable"),
    DISCOURAGED(4, "Déconseillée"),
    NOT_EVALUABLE(0, "Avis non évaluable")
}

internal data class OutingHourInput(
    val validAt: Instant,
    val comfort: ComfortLevel?,
    val risk: RiskLevel?,
    val officialVigilance: DepartmentVigilance?,
    val rainModelCount: Int,
    val dryModelCount: Int,
    val windModelCount: Int,
    val maxWindKmh: Double?,
    val temperatureModelCount: Int,
    val thermalModelCount: Int,
    val thermalComfort: ComfortLevel?,
    val thermalRisk: RiskLevel?,
    val phenomenonRisk: RiskLevel?
)

internal data class OutingWindow(
    val start: Instant,
    val endExclusive: Instant,
    val advice: OutingAdvice,
    val hours: List<OutingHourInput>
)

internal object OutingAssessment {
    private const val HOUR_SECONDS = 3600L

    fun evaluate(hour: OutingHourInput): OutingAdvice {
        if (hour.officialVigilance == null || hour.comfort == null || hour.risk == null ||
            hour.rainModelCount < 3 || hour.windModelCount < 3 ||
            hour.maxWindKmh == null || !hour.maxWindKmh.isFinite() || hour.maxWindKmh < 0.0 ||
            hour.temperatureModelCount < 3 ||
            hour.dryModelCount !in 0..hour.rainModelCount
        ) return OutingAdvice.NOT_EVALUABLE

        val official = hour.officialVigilance ?: return OutingAdvice.NOT_EVALUABLE
        val officialRiskFloor = when (official) {
            DepartmentVigilance.GREEN -> 1
            DepartmentVigilance.YELLOW -> 2
            DepartmentVigilance.ORANGE -> 3
            DepartmentVigilance.RED -> 4
        }
        if (hour.risk.rank < officialRiskFloor) return OutingAdvice.NOT_EVALUABLE

        val thermalComfortRank = hour.thermalComfort?.rank ?: return OutingAdvice.NOT_EVALUABLE
        val thermalRiskRank = hour.thermalRisk?.rank ?: return OutingAdvice.NOT_EVALUABLE
        val phenomenonRiskRank = hour.phenomenonRisk?.rank ?: 0
        val dryRatio = hour.dryModelCount.toDouble() / hour.rainModelCount.toDouble()
        // A single severe thermal signal is retained conservatively; reassuring advice
        // requires at least three compatible thermal assessments.
        if (hour.thermalModelCount < 3 && thermalComfortRank < 3 && thermalRiskRank < 3) {
            return OutingAdvice.NOT_EVALUABLE
        }

        if (hour.comfort.rank >= 4 || hour.risk.rank >= 4 ||
            thermalComfortRank >= 4 || thermalRiskRank >= 4 || phenomenonRiskRank >= 4
        ) return OutingAdvice.DISCOURAGED

        if (hour.comfort.rank >= 3 || hour.risk.rank >= 3 ||
            thermalComfortRank >= 3 || thermalRiskRank >= 3 || phenomenonRiskRank >= 3 ||
            hour.maxWindKmh > 30.0 || dryRatio < 0.75
        ) return OutingAdvice.UNFAVORABLE

        if (hour.risk.rank >= 2 || dryRatio < 1.0
        ) return OutingAdvice.POSSIBLE_WITH_PRECAUTIONS

        return OutingAdvice.FAVORABLE
    }

    /** Consecutive windows can cross midnight; no date-based split is applied. */
    fun windows(hours: List<OutingHourInput>): List<OutingWindow> {
        val sorted = hours.sortedBy { it.validAt }
        val groups = mutableListOf<MutableList<OutingHourInput>>()
        sorted.forEach { hour ->
            val advice = evaluate(hour)
            if (advice == OutingAdvice.NOT_EVALUABLE) return@forEach
            val previous = groups.lastOrNull()?.lastOrNull()
            if (previous != null && previous.validAt.plusSeconds(HOUR_SECONDS) == hour.validAt &&
                evaluate(previous) == advice
            ) {
                groups.last().add(hour)
            } else {
                groups.add(mutableListOf(hour))
            }
        }
        return groups.filter { it.size >= 2 }.map { group ->
            OutingWindow(
                start = group.first().validAt,
                endExclusive = group.last().validAt.plusSeconds(HOUR_SECONDS),
                advice = evaluate(group.first()),
                hours = group.toList()
            )
        }
    }

    fun explanation(hours: List<OutingHourInput>, advice: OutingAdvice): String {
        if (advice == OutingAdvice.NOT_EVALUABLE) {
            return "Avis non évaluable : vigilance officielle ou données météo essentielles indisponibles."
        }
        val maxWind = hours.mapNotNull { it.maxWindKmh }.maxOrNull()
        val minimumDryRatio = hours.minOfOrNull {
            if (it.rainModelCount > 0) it.dryModelCount.toDouble() / it.rainModelCount else 0.0
        } ?: 0.0
        val thermalWorst = hours.mapNotNull { it.thermalComfort }.maxByOrNull { it.rank }
        val riskWorst = hours.mapNotNull { it.risk }.maxByOrNull { it.rank }
        val reasons = mutableListOf<String>()
        if (minimumDryRatio < 0.75) reasons += "une majorité suffisante de modèles ne confirme pas l'absence de pluie"
        else if (minimumDryRatio < 1.0) reasons += "un ou plusieurs modèles prévoient de la pluie"
        if ((maxWind ?: 0.0) > 30.0) reasons += "le vent dépasse 30 km/h"
        if ((thermalWorst?.rank ?: 0) >= 3) reasons += "la chaleur ou le froid rend la sortie peu confortable"
        if ((riskWorst?.rank ?: 0) >= 3) reasons += "le niveau de risque météo est élevé"
        else if ((riskWorst?.rank ?: 0) == 2) reasons += "le risque estimé reste modéré"
        if (hours.any { it.officialVigilance == DepartmentVigilance.YELLOW }) reasons += "la vigilance officielle est jaune"
        if (hours.any { it.officialVigilance == DepartmentVigilance.ORANGE || it.officialVigilance == DepartmentVigilance.RED }) {
            reasons += "la vigilance officielle impose une prudence renforcée"
        }
        return when {
            reasons.isNotEmpty() -> "Avis établi notamment parce que ${reasons.distinct().joinToString(" ; ")}."
            advice == OutingAdvice.FAVORABLE ->
                "Pas de signal défavorable majeur : aucun modèle horaire disponible ne signale de pluie, le vent reste limité et aucun extrême thermique n'est détecté."
            else ->
                "Les conditions restent envisageables, mais le confort ou le niveau de risque justifie des précautions."
        }
    }
}
