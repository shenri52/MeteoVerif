package fr.meteoverif

import java.time.Instant
import java.util.Locale

internal enum class OutingAdvice(val rank: Int, val label: String) {
    FAVORABLE(1, "Bonne sortie"),
    WITH_PRECAUTIONS(2, "Avec précautions"),
    AVOID(3, "À éviter"),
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
    val thermalAvailable: Boolean,
    val rainIntensityMmPerHour: Double? = null,
    val rainAmountMm: Double? = null,
    val gustKmh: Double? = null
)

internal data class OutingHourInput(
    val validAt: Instant,
    val comfort: ComfortLevel?,
    val officialVigilance: DepartmentVigilance?,
    val rainModelCount: Int,
    val dryModelCount: Int,
    val windModelCount: Int,
    val maxWindKmh: Double?,
    val temperatureModelCount: Int,
    val thermalModelCount: Int,
    val thermalComfort: ComfortLevel?,
    val dangerousPhenomenon: Boolean = false,
    val modelSignals: List<OutingModelSignal> = emptyList(),
    val isDaylight: Boolean = true,
    // Evidence from every model that actually worsened the shared comfort assessment.
    // Kept separate from modelSignals so excluded sources (e.g. 3-hour rain totals)
    // can explain comfort without gaining an hourly family vote.
    val comfortEvidence: List<String> = emptyList()
)

internal data class OutingWindow(
    val start: Instant,
    val endExclusive: Instant,
    val advice: OutingAdvice,
    val hours: List<OutingHourInput>,
    val isIsolatedHazard: Boolean = false
)

internal object OutingAssessment {
    private const val HOUR_SECONDS = 3600L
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
        val vigilance = hour.officialVigilance
        if (vigilance == DepartmentVigilance.ORANGE || vigilance == DepartmentVigilance.RED) {
            return OutingAdvice.AVOID
        }

        // Preserve the strongest valid danger signals even when the official level
        // is yellow or unavailable: missing vigilance must not hide a clear danger.
        val severeRainFamilies = hour.modelSignals.filter { signal ->
            signal.rainIntensityMmPerHour?.let { it.isFinite() && it >= 2.5 } == true
        }.map { it.family }.distinct().size
        val veryStrongGust = hour.modelSignals.any { signal ->
            signal.gustKmh?.let { it.isFinite() && it >= 100.0 } == true
        }
        if (severeRainFamilies >= 2 || hour.thermalComfort?.rank == 4 ||
            hour.dangerousPhenomenon || veryStrongGust
        ) return OutingAdvice.AVOID

        // Without verified official vigilance, ordinary outing advice cannot be evaluated.
        // This does not cancel the explicit dangerous signals checked above.
        if (vigilance == null) return OutingAdvice.NOT_EVALUABLE

        // A known yellow official warning is already enough to advise caution,
        // even when forecast-family coverage is incomplete.
        if (vigilance == DepartmentVigilance.YELLOW) return OutingAdvice.WITH_PRECAUTIONS
        if (hour.comfort == null) return OutingAdvice.NOT_EVALUABLE

        val rainVotes = rainFamilyVotes(hour)
        val windFamilies = familyCount(
            hour, { it.windKmh?.let { value -> value.isFinite() && value >= 0.0 } == true },
            hour.windModelCount
        )
        val temperatureFamilies = familyCount(hour, { it.temperatureAvailable }, hour.temperatureModelCount)
        val thermalFamilies = familyCount(hour, { it.thermalAvailable }, hour.thermalModelCount)
        val windMaximum = maxWind(hour)

        if (rainVotes.available < 2 || rainVotes.dry !in 0..rainVotes.available ||
            windFamilies < 2 || temperatureFamilies < 2 ||
            windMaximum == null || !windMaximum.isFinite() || windMaximum < 0.0
        ) return OutingAdvice.NOT_EVALUABLE

        val thermalComfortRank = hour.thermalComfort?.rank ?: return OutingAdvice.NOT_EVALUABLE

        val wetFamilies = if (hour.modelSignals.isEmpty()) {
            if (rainVotes.dry < rainVotes.available) 1 else 0
        } else {
            hour.modelSignals.filter { signal ->
                signal.rainExpected == true ||
                    signal.rainIntensityMmPerHour?.let { it.isFinite() && it >= 0.3 } == true
            }.map { it.family }.distinct().size
        }
        // One isolated model may trigger precautions, but not a red outing advice.
        // Strong rain becomes "À éviter" only when at least two independent families agree.
        if (thermalFamilies < 2) return OutingAdvice.NOT_EVALUABLE

        if (wetFamilies >= 1 ||
            (hour.comfort?.rank ?: 0) >= ComfortLevel.UNFAVORABLE.rank ||
            thermalComfortRank >= 3 ||
            windMaximum > OUTING_WIND_COMFORT_LIMIT_KMH
        ) return OutingAdvice.WITH_PRECAUTIONS

        return OutingAdvice.FAVORABLE
    }

    /**
     * Group consecutive evaluable daylight hours even when their individual advice differs.
     * Night hours are excluded and split periods. A one-hour unfavourable or discouraged
     * daytime signal is retained as an isolated hazard alert.
     */
    fun windows(hours: List<OutingHourInput>): List<OutingWindow> {
        val sorted = hours.filter { it.isDaylight }.sortedBy { it.validAt }
        val result = mutableListOf<OutingWindow>()
        var group = mutableListOf<OutingHourInput>()

        fun flushGroup() {
            if (group.isEmpty()) return
            val hourlyAdvice = group.map(::evaluate)
            val hourlyWorst = hourlyAdvice.maxByOrNull { it.rank } ?: OutingAdvice.NOT_EVALUABLE
            // If several products belong to one family, keep only the largest
            // amount for each hour so duplicate products cannot inflate the family total.
            val cumulativeRainByFamily = mutableMapOf<WeatherModelFamily, Double>()
            group.forEach { hour ->
                hour.modelSignals.groupBy { it.family }.forEach { (family, signals) ->
                    val hourlyAmount = signals.mapNotNull {
                        it.rainAmountMm?.takeIf { amount -> amount.isFinite() && amount >= 0.0 }
                    }.maxOrNull()
                    if (hourlyAmount != null) {
                        cumulativeRainByFamily[family] =
                            (cumulativeRainByFamily[family] ?: 0.0) + hourlyAmount
                    }
                }
            }
            val cumulativeRainFamilies = cumulativeRainByFamily.values.count { it > 1.0 }
            val worst = if (cumulativeRainFamilies > 0 && hourlyWorst == OutingAdvice.FAVORABLE) {
                OutingAdvice.WITH_PRECAUTIONS
            } else {
                hourlyWorst
            }
            val isolatedHazard = group.size == 1 &&
                worst.rank >= OutingAdvice.AVOID.rank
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
            advice.rank in OutingAdvice.FAVORABLE.rank..OutingAdvice.WITH_PRECAUTIONS.rank -> 1
            advice.rank >= OutingAdvice.AVOID.rank -> 2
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

    private fun consolidateRainEvidence(evidence: List<String>): List<String> {
        val intensityPattern = Regex(
            "Intensité moyenne sur ([0-9]+(?:\\.[0-9]+)?) h : ([0-9]+(?:\\.[0-9]+)?) mm/h\\."
        )
        return evidence.groupBy { it.substringBefore(" : ") }.map { (providerLabel, entries) ->
            val provider = providerLabel.removePrefix("Pluie — ")
            val intensitiesByDuration = mutableMapOf<Double, MutableSet<Double>>()
            val otherNotes = mutableListOf<String>()
            entries.forEach { entry ->
                val content = entry.substringAfter(" : ", "")
                val matches = intensityPattern.findAll(content).toList()
                matches.forEach { match ->
                    val duration = match.groupValues[1].toDouble()
                    val intensity = match.groupValues[2].toDouble()
                    intensitiesByDuration.getOrPut(duration) { linkedSetOf() }.add(intensity)
                }
                val remainder = intensityPattern.replace(content, "")
                    .trim().trim('.', ' ')
                if (remainder.isNotBlank()) otherNotes += remainder
            }
            val details = mutableListOf<String>()
            intensitiesByDuration.toSortedMap().forEach { (duration, values) ->
                val sorted = values.sorted()
                val durationLabel = if (duration == 1.0) "1 h" else
                    "%.1f h".format(Locale.FRANCE, duration)
                val intensityLabel = if (sorted.size == 1) {
                    "%.1f mm/h".format(Locale.FRANCE, sorted.single())
                } else {
                    "de %.1f à %.1f mm/h selon les heures".format(
                        Locale.FRANCE, sorted.first(), sorted.last()
                    )
                }
                details += "Intensité moyenne sur $durationLabel : $intensityLabel."
            }
            details += otherNotes.distinct()
            "Pluie — $provider : ${details.joinToString(" ")}"
        }
    }

    /** Lists only the measured indicators that actually contributed to the advice downgrade. */
    fun details(hours: List<OutingHourInput>, advice: OutingAdvice): String {
        if (hours.isEmpty()) return "Aucune donnée exploitable pour cette période."

        // Separate the official warning from weather factors. This prevents a yellow
        // warning (or orange/red warning) from making unrelated forecast signals look
        // like the cause, while still showing weather factors that would independently
        // have downgraded the outing advice.
        val vigilance = hours.map { it.officialVigilance }.distinct()
        val lines = mutableListOf<String>()
        val contributingVigilance = vigilance.filterNotNull().filter {
            it == DepartmentVigilance.YELLOW ||
                it == DepartmentVigilance.ORANGE ||
                it == DepartmentVigilance.RED
        }
        if (contributingVigilance.isNotEmpty()) {
            val label = contributingVigilance.maxByOrNull { it.ordinal }!!.label.lowercase(Locale.FRENCH)
            lines += "Vigilance officielle Météo-France : $label."
        } else if (vigilance.any { it == null }) {
            lines += "Vigilance officielle : non vérifiable sur toute la période."
        }

        val weatherOnlyHours = hours.map { it.copy(officialVigilance = DepartmentVigilance.GREEN) }
        val weatherOnlyWorst = weatherOnlyHours.map(::evaluate)
            .maxByOrNull { it.rank } ?: OutingAdvice.NOT_EVALUABLE
        val cumulativeRainByFamily = mutableMapOf<WeatherModelFamily, Double>()
        weatherOnlyHours.forEach { hour ->
            hour.modelSignals.groupBy { it.family }.forEach { (family, signals) ->
                val hourlyAmount = signals.mapNotNull {
                    it.rainAmountMm?.takeIf { amount -> amount.isFinite() && amount >= 0.0 }
                }.maxOrNull()
                if (hourlyAmount != null) {
                    cumulativeRainByFamily[family] =
                        (cumulativeRainByFamily[family] ?: 0.0) + hourlyAmount
                }
            }
        }
        val originalHourlyWorst = hours.map(::evaluate)
            .maxByOrNull { it.rank } ?: OutingAdvice.NOT_EVALUABLE
        val cumulativeRainTriggered = advice == OutingAdvice.WITH_PRECAUTIONS &&
            originalHourlyWorst == OutingAdvice.FAVORABLE &&
            cumulativeRainByFamily.values.any { it > 1.0 }
        val weatherFactorsContributed =
            weatherOnlyWorst.rank >= OutingAdvice.WITH_PRECAUTIONS.rank || cumulativeRainTriggered

        if (weatherFactorsContributed) {
            val rainSignals = weatherOnlyHours.flatMap { it.modelSignals }.filter { signal ->
                signal.rainExpected == true ||
                    signal.rainIntensityMmPerHour?.let { it.isFinite() && it >= 0.3 } == true
            }
            val wetFamilies = rainSignals.map { it.family }.distinct().size
            val peakRain = rainSignals.mapNotNull { it.rainIntensityMmPerHour }
                .filter { it.isFinite() && it >= 0.3 }.maxOrNull()
            if (wetFamilies > 0) {
                lines += if (peakRain != null) {
                    "Pluie prévue : jusqu'à %.1f mm/h, signalée par %d famille(s) météo.".format(
                        Locale.FRANCE, peakRain, wetFamilies
                    )
                } else {
                    "Pluie prévue par $wetFamilies famille(s) météo ; quantité horaire non disponible."
                }
            }

            if (cumulativeRainTriggered) {
                val totals = cumulativeRainByFamily.filterValues { it > 1.0 }
                    .entries.sortedByDescending { it.value }
                    .joinToString(", ") { (family, amount) ->
                        val name = when (family) {
                            WeatherModelFamily.METEO_FRANCE -> "Météo-France"
                            WeatherModelFamily.ECMWF -> "ECMWF"
                            WeatherModelFamily.DWD -> "DWD"
                            WeatherModelFamily.UKMO -> "UKMO"
                            WeatherModelFamily.NOAA -> "Infoclimat/GFS"
                        }
                        "$name : %.1f mm".format(Locale.FRANCE, amount)
                    }
                lines += "Cumul de pluie prévu sur la période : $totals."
            }

            val peakWind = weatherOnlyHours.mapNotNull(::maxWind).maxOrNull()
            if (peakWind != null && peakWind > OUTING_WIND_COMFORT_LIMIT_KMH) {
                lines += "Vent prévu : %.0f km/h (seuil de %.0f km/h dépassé).".format(
                    Locale.FRANCE, peakWind, OUTING_WIND_COMFORT_LIMIT_KMH
                )
            }

            val peakGust = weatherOnlyHours.flatMap { it.modelSignals }
                .mapNotNull { it.gustKmh?.takeIf { gust -> gust.isFinite() && gust >= 100.0 } }
                .maxOrNull()
            if (peakGust != null) {
                lines += "Rafales très fortes prévues : %.0f km/h.".format(Locale.FRANCE, peakGust)
            }

            val comfortEvidence = weatherOnlyHours.flatMap { it.comfortEvidence }.distinct()
            val thermalWorst = weatherOnlyHours.mapNotNull { it.thermalComfort }
                .maxByOrNull { it.rank }
            val thermalEvidence = comfortEvidence.filter { it.startsWith("Thermique —") }
            if (thermalEvidence.isNotEmpty()) {
                lines += "Chaleur, humidité ou froid ressenti : ${thermalEvidence.joinToString(" ")}"
            } else if (thermalWorst != null &&
                thermalWorst.rank >= ComfortLevel.UNFAVORABLE.rank
            ) {
                lines += "Confort thermique : ${thermalWorst.label.lowercase(Locale.FRENCH)}."
            }

            // Keep every contributing provider, but consolidate repeated hourly rain
            // notes from the same provider into one readable line for the whole window.
            val rainEvidence = comfortEvidence.filter { it.startsWith("Pluie —") }
            lines += comfortEvidence.filterNot {
                it.startsWith("Thermique —") || it.startsWith("Pluie —")
            }
            lines += consolidateRainEvidence(rainEvidence)

            if (weatherOnlyHours.any { it.dangerousPhenomenon } &&
                comfortEvidence.none { it.startsWith("Phénomène —") }
            ) {
                lines += "Phénomène météo potentiellement dangereux signalé."
            }
        }

        if (advice == OutingAdvice.NOT_EVALUABLE) {
            lines += "Les données météo essentielles ou la vigilance officielle sont insuffisantes."
        }
        val indicators = lines.distinct()
        if (indicators.isEmpty()) return "Aucun indicateur météo n'a déclassé cet avis."
        return "Indicateurs ayant déclassé l'avis :\n" +
            indicators.joinToString("\n") { "• $it" }
    }

    fun explanation(hours: List<OutingHourInput>, advice: OutingAdvice): String {
        if (advice == OutingAdvice.NOT_EVALUABLE) {
            return "Avis indisponible : vigilance officielle ou prévisions essentielles manquantes."
        }
        if (hours.isEmpty()) return "Aucune prévision exploitable pour cette période."

        val wetFamilies = hours.flatMap { hour ->
            hour.modelSignals.filter { signal ->
                signal.rainExpected == true ||
                    signal.rainIntensityMmPerHour?.let { it.isFinite() && it >= 0.3 } == true
            }.map { it.family }
        }.distinct().size
        val maxWind = hours.mapNotNull(::maxWind).maxOrNull()
        val thermalWorst = hours.mapNotNull { it.thermalComfort }.maxByOrNull { it.rank }
        val vigilance = hours.mapNotNull { it.officialVigilance }.maxByOrNull { it.ordinal }
        val reasons = mutableListOf<String>()
        val dangerousGust = hours.any { hour ->
            hour.modelSignals.any { it.gustKmh?.let { gust -> gust.isFinite() && gust >= 100.0 } == true }
        }
        val dangerousPhenomenon = hours.any { it.dangerousPhenomenon }
        val severeRain = hours.any { hour ->
            hour.modelSignals.filter {
                it.rainIntensityMmPerHour?.let { rate -> rate.isFinite() && rate >= 2.5 } == true
            }.map { it.family }.distinct().size >= 2
        }

        if (advice == OutingAdvice.AVOID) {
            if (dangerousPhenomenon) reasons += "phénomène météo dangereux"
            if (dangerousGust) reasons += "rafales très fortes"
            if ((thermalWorst?.rank ?: 0) >= 4) reasons += "chaleur ou froid extrême"
            if (severeRain) reasons += "forte pluie confirmée"
            if (vigilance == DepartmentVigilance.ORANGE || vigilance == DepartmentVigilance.RED) {
                reasons += "vigilance ${vigilance.label.lowercase(Locale.FRENCH)}"
            }
        } else {
            if (vigilance == DepartmentVigilance.YELLOW) reasons += "vigilance jaune"
            if (wetFamilies > 0) reasons += "pluie probable"
            if (dangerousGust) reasons += "rafales très fortes"
            if ((maxWind ?: 0.0) > OUTING_WIND_COMFORT_LIMIT_KMH) {
                reasons += "vent jusqu'à %.0f km/h".format(Locale.FRANCE, maxWind ?: 0.0)
            }
            if ((thermalWorst?.rank ?: 0) >= 3) reasons += "chaleur ou froid gênant"
            if (dangerousPhenomenon) reasons += "phénomène météo dangereux"
        }

        if (advice == OutingAdvice.WITH_PRECAUTIONS) {
            val cumulativeRainByFamily = mutableMapOf<WeatherModelFamily, Double>()
            hours.forEach { hour ->
                hour.modelSignals.groupBy { it.family }.forEach { (family, signals) ->
                    val hourlyAmount = signals.mapNotNull {
                        it.rainAmountMm?.takeIf { amount -> amount.isFinite() && amount >= 0.0 }
                    }.maxOrNull()
                    if (hourlyAmount != null) {
                        cumulativeRainByFamily[family] =
                            (cumulativeRainByFamily[family] ?: 0.0) + hourlyAmount
                    }
                }
            }
            val hourlyWorst = hours.map(::evaluate)
                .maxByOrNull { it.rank } ?: OutingAdvice.NOT_EVALUABLE
            if (hourlyWorst == OutingAdvice.FAVORABLE &&
                cumulativeRainByFamily.values.any { it > 1.0 }
            ) {
                reasons += "cumul de pluie > 1 mm sur le créneau"
            }
            if (hours.any { (it.comfort?.rank ?: 0) >= ComfortLevel.UNFAVORABLE.rank } &&
                reasons.isEmpty()
            ) {
                reasons += "confort global peu favorable selon les modèles"
            }
        }

        val reason = reasons.distinct().take(2).joinToString(" et ")
        return when (advice) {
            OutingAdvice.FAVORABLE -> "Bonne sortie : conditions globalement favorables."
            OutingAdvice.WITH_PRECAUTIONS ->
                if (reason.isBlank()) "Sortie possible avec précautions." else "Avec précautions : $reason."
            OutingAdvice.AVOID ->
                if (reason.isBlank()) "Mieux vaut éviter de sortir." else "À éviter : $reason."
            OutingAdvice.NOT_EVALUABLE ->
                "Avis indisponible : vigilance officielle ou prévisions essentielles manquantes."
        }
    }
}
