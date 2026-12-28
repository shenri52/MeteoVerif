package fr.meteoverif

import java.time.Instant
import java.util.Locale

internal enum class OutingAdvice(val rank: Int, val label: String) {
    FAVORABLE(1, "Favorable"),
    POSSIBLE_WITH_PRECAUTIONS(2, "Possible avec précautions"),
    UNFAVORABLE(3, "Peu favorable"),
    DISCOURAGED(4, "Déconseillée"),
    NOT_EVALUABLE(0, "Avis non évaluable")
}

/** Independent numerical model families, not individual provider endpoints. */
internal enum class WeatherModelFamily {
    METEO_FRANCE,
    ECMWF,
    DWD,
    UKMO,
    NOAA
}

internal data class OutingModelSignal(
    val family: WeatherModelFamily,
    val rainExpected: Boolean?,
    val windKmh: Double?,
    val temperatureAvailable: Boolean,
    val thermalAvailable: Boolean
)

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
    val phenomenonRisk: RiskLevel?,
    val modelSignals: List<OutingModelSignal> = emptyList()
)

internal data class OutingWindow(
    val start: Instant,
    val endExclusive: Instant,
    val advice: OutingAdvice,
    val hours: List<OutingHourInput>,
    val isIsolatedHazard: Boolean = false,
    val isDaylight: Boolean = true
)

internal object OutingAssessment {
    private const val HOUR_SECONDS = 3600L
    private const val DRY_FAMILY_RATIO_REQUIRED = 0.75
    private const val OUTING_WIND_COMFORT_LIMIT_KMH = 28.0

    fun familyForProvider(provider: String): WeatherModelFamily? = when {
        provider.startsWith("Météo-France", ignoreCase = true) ||
            provider.equals("AROME", ignoreCase = true) ||
            provider.equals("ARPEGE", ignoreCase = true) -> WeatherModelFamily.METEO_FRANCE
        provider.equals("MET Norway", ignoreCase = true) -> WeatherModelFamily.ECMWF
        provider.contains("DWD", ignoreCase = true) ||
            provider.contains("ICON", ignoreCase = true) -> WeatherModelFamily.DWD
        provider.contains("UKMO", ignoreCase = true) -> WeatherModelFamily.UKMO
        provider.equals("Infoclimat", ignoreCase = true) ||
            provider.equals("GFS", ignoreCase = true) -> WeatherModelFamily.NOAA
        else -> null
    }

    private data class RainFamilyVotes(val available: Int, val dry: Int) {
        val dryRatio: Double
            get() = if (available == 0) 0.0 else dry.toDouble() / available
    }

    private fun rainFamilyVotes(hour: OutingHourInput): RainFamilyVotes {
        if (hour.modelSignals.isEmpty()) {
            return RainFamilyVotes(hour.rainModelCount, hour.dryModelCount)
        }
        val families = hour.modelSignals
            .filter { it.rainExpected != null }
            .groupBy { it.family }
        val dry = families.values.count { familySignals ->
            // A family votes "dry" only if none of its available models predicts rain.
            familySignals.all { it.rainExpected == false }
        }
        return RainFamilyVotes(families.size, dry)
    }

    private fun familyCount(
        hour: OutingHourInput,
        predicate: (OutingModelSignal) -> Boolean,
        legacyCount: Int
    ): Int = if (hour.modelSignals.isEmpty()) legacyCount
    else hour.modelSignals.filter(predicate).map { it.family }.distinct().size

    private fun maxWind(hour: OutingHourInput): Double? {
        val familyMaximum = hour.modelSignals.mapNotNull { signal ->
            signal.windKmh?.takeIf { it.isFinite() && it >= 0.0 }
        }.maxOrNull()
        return familyMaximum ?: hour.maxWindKmh
    }

    fun evaluate(hour: OutingHourInput): OutingAdvice {
        if (hour.officialVigilance == null || hour.comfort == null || hour.risk == null) {
            return OutingAdvice.NOT_EVALUABLE
        }

        val rainVotes = rainFamilyVotes(hour)
        val windFamilies = familyCount(
            hour, { it.windKmh?.let { value -> value.isFinite() && value >= 0.0 } == true },
            hour.windModelCount
        )
        val temperatureFamilies = familyCount(hour, { it.temperatureAvailable }, hour.temperatureModelCount)
        val thermalFamilies = familyCount(hour, { it.thermalAvailable }, hour.thermalModelCount)
        val windMaximum = maxWind(hour)

        if (rainVotes.available < 3 || rainVotes.dry !in 0..rainVotes.available ||
            windFamilies < 3 || temperatureFamilies < 3 ||
            windMaximum == null || !windMaximum.isFinite() || windMaximum < 0.0
        ) return OutingAdvice.NOT_EVALUABLE

        val officialRiskFloor = when (hour.officialVigilance) {
            DepartmentVigilance.GREEN -> 1
            DepartmentVigilance.YELLOW -> 2
            DepartmentVigilance.ORANGE -> 3
            DepartmentVigilance.RED -> 4
        }
        if (hour.risk.rank < officialRiskFloor) return OutingAdvice.NOT_EVALUABLE

        val thermalComfortRank = hour.thermalComfort?.rank ?: return OutingAdvice.NOT_EVALUABLE
        val thermalRiskRank = hour.thermalRisk?.rank ?: return OutingAdvice.NOT_EVALUABLE
        val phenomenonRiskRank = hour.phenomenonRisk?.rank ?: 0
        val dryRatio = rainVotes.dryRatio

        // A single severe thermal signal is retained conservatively; reassuring advice
        // requires at least three independent model families with compatible thermal data.
        if (thermalFamilies < 3 && thermalComfortRank < 3 && thermalRiskRank < 3) {
            return OutingAdvice.NOT_EVALUABLE
        }

        if (hour.comfort.rank >= 4 || hour.risk.rank >= 4 ||
            thermalComfortRank >= 4 || thermalRiskRank >= 4 || phenomenonRiskRank >= 4
        ) return OutingAdvice.DISCOURAGED

        if (hour.comfort.rank >= 3 || hour.risk.rank >= 3 ||
            thermalComfortRank >= 3 || thermalRiskRank >= 3 || phenomenonRiskRank >= 3 ||
            windMaximum > OUTING_WIND_COMFORT_LIMIT_KMH || dryRatio < DRY_FAMILY_RATIO_REQUIRED
        ) return OutingAdvice.UNFAVORABLE

        if (hour.risk.rank >= 2 || dryRatio < 1.0) {
            return OutingAdvice.POSSIBLE_WITH_PRECAUTIONS
        }

        return OutingAdvice.FAVORABLE
    }

    /**
     * Group consecutive evaluable hours even when their individual advice differs.
     * The whole period receives its least favourable hourly advice. A one-hour
     * unfavourable or discouraged signal is retained as an isolated hazard alert.
     */
    fun windows(hours: List<OutingHourInput>): List<OutingWindow> {
        val sorted = hours.filter { it.isDaylight }.sortedBy { it.validAt }
        val result = mutableListOf<OutingWindow>()
        var group = mutableListOf<OutingHourInput>()

        fun flushGroup() {
            if (group.isEmpty()) return
            val hourlyAdvice = group.map(::evaluate)
            val worst = hourlyAdvice.maxByOrNull { it.rank } ?: OutingAdvice.NOT_EVALUABLE
            val isolatedHazard = group.size == 1 &&
                worst.rank >= OutingAdvice.UNFAVORABLE.rank
            if (group.size >= 2 || isolatedHazard) {
                result += OutingWindow(
                    start = group.first().validAt,
                    endExclusive = group.last().validAt.plusSeconds(HOUR_SECONDS),
                    advice = worst,
                    hours = group.toList(),
                    isIsolatedHazard = isolatedHazard
                )
            }
            group = mutableListOf()
        }

        fun adviceClass(advice: OutingAdvice): Int = when {
            advice.rank in OutingAdvice.FAVORABLE.rank..OutingAdvice.POSSIBLE_WITH_PRECAUTIONS.rank -> 1
            advice.rank >= OutingAdvice.UNFAVORABLE.rank -> 2
            else -> 0
        }

        sorted.forEach { hour ->
            val advice = evaluate(hour)
            if (advice == OutingAdvice.NOT_EVALUABLE) {
                flushGroup()
                return@forEach
            }
            val previous = group.lastOrNull()
            val previousClass = previous?.let { adviceClass(evaluate(it)) }
            val currentClass = adviceClass(advice)
            if (previous != null &&
                (previous.validAt.plusSeconds(HOUR_SECONDS) != hour.validAt || previousClass != currentClass)
            ) {
                flushGroup()
            }
            group += hour
        }
        flushGroup()
        return result
    }

    fun explanation(hours: List<OutingHourInput>, advice: OutingAdvice): String {
        if (advice == OutingAdvice.NOT_EVALUABLE) {
            return "Avis non évaluable : vigilance officielle ou données météo essentielles indisponibles."
        }
        if (hours.isEmpty()) return "Aucune donnée horaire exploitable pour expliquer cet avis."

        val rainVotes = hours.map(::rainFamilyVotes)
        val minimumDryRatio = rainVotes.minOfOrNull { it.dryRatio } ?: 0.0
        val minimumFamilyCount = rainVotes.minOfOrNull { it.available } ?: 0
        val maxWind = hours.mapNotNull(::maxWind).maxOrNull()
        val thermalWorst = hours.mapNotNull { it.thermalComfort }.maxByOrNull { it.rank }
        val riskWorst = hours.mapNotNull { it.risk }.maxByOrNull { it.rank }
        val reasons = mutableListOf<String>()

        if (minimumDryRatio < DRY_FAMILY_RATIO_REQUIRED) {
            reasons += "moins de 75 % des familles de modèles disponibles écartent la pluie"
        } else if (minimumDryRatio < 1.0) {
            reasons += "au moins une famille de modèles prévoit de la pluie"
        }
        if ((maxWind ?: 0.0) > OUTING_WIND_COMFORT_LIMIT_KMH) {
            reasons += "le vent maximal prévu atteint %.0f km/h (repère de confort dépassé dès 29 km/h)".format(
                Locale.FRANCE, maxWind
            )
        }
        if ((thermalWorst?.rank ?: 0) >= 3) {
            reasons += "l'évaluation thermique atteint « ${thermalWorst?.label} »"
        }
        if ((riskWorst?.rank ?: 0) >= 3) reasons += "le risque météo atteint « ${riskWorst?.label} »"
        else if ((riskWorst?.rank ?: 0) == 2) reasons += "le risque estimé reste modéré"
        if (hours.any { it.officialVigilance == DepartmentVigilance.YELLOW }) {
            reasons += "la vigilance officielle est jaune"
        }
        if (hours.any { it.officialVigilance == DepartmentVigilance.ORANGE || it.officialVigilance == DepartmentVigilance.RED }) {
            reasons += "la vigilance officielle impose une prudence renforcée"
        }

        val familyContext = if (minimumFamilyCount > 0) {
            " Comparaison de pluie effectuée par familles indépendantes (au moins $minimumFamilyCount familles disponibles sur la période)."
        } else ""
        val base = when {
            reasons.isNotEmpty() -> "Avis établi notamment parce que ${reasons.distinct().joinToString(" ; ")}."
            advice == OutingAdvice.FAVORABLE ->
                "Aucun signal défavorable majeur n'est détecté parmi les familles de modèles disponibles."
            else ->
                "Les conditions restent envisageables, mais le confort ou le niveau de risque justifie des précautions."
        }
        val grouping = if (hours.size == 1) {
            " Alerte horaire isolée : elle ne constitue pas un créneau de sortie."
        } else {
            " La plage est classée selon son heure la moins favorable."
        }
        return base + familyContext + grouping
    }
}
