package fr.meteoverif

import java.time.Instant
import kotlin.math.exp
import kotlin.math.max

internal enum class ComfortLevel(val rank: Int, val label: String) {
    VERY_FAVORABLE(1, "Très favorable"),
    FAVORABLE(2, "Favorable"),
    UNFAVORABLE(3, "Peu favorable"),
    DISCOURAGED(4, "Déconseillé")
}

internal enum class RiskLevel(val rank: Int, val label: String) {
    VERY_LOW(1, "Très faible"),
    MODERATE(2, "Modéré"),
    HIGH(3, "Élevé"),
    VERY_HIGH(4, "Très élevé")
}

internal enum class WindMeanDefinition {
    TEN_MINUTE_MEAN_AT_10M,
    INSTANTANEOUS_AT_10M,
    UNKNOWN
}

internal enum class GustDefinition {
    THREE_SECOND_MAX_AT_10M,
    PREVIOUS_HOUR_MAX_UNKNOWN_DURATION,
    UNKNOWN
}

internal data class ForecastAssessmentInput(
    val provider: String,
    val validAt: Instant,
    val temperatureC: Double?,
    val humidityPercent: Double?,
    val windKmh: Double?,
    val windDefinition: WindMeanDefinition,
    val gustKmh: Double?,
    val gustDefinition: GustDefinition,
    val precipitationMm: Double?,
    val precipitationIntervalSeconds: Long?,
    val precipitationProbabilityPercent: Int? = null,
    val apparentTemperatureC: Double? = null,
    val weatherDescription: String? = null,
    val precipitationStartAt: Instant? = null,
    val precipitationEndAt: Instant? = null,
    val rainPersistent: Boolean = false
)

internal data class PhenomenonAssessment(
    val comfort: ComfortLevel?,
    val risk: RiskLevel?,
    val incomplete: Boolean,
    val notes: List<String> = emptyList()
)

internal data class ModelComfortRisk(
    val provider: String,
    val validAt: Instant,
    val comfort: ComfortLevel?,
    val risk: RiskLevel?,
    val wind: PhenomenonAssessment,
    val temperature: PhenomenonAssessment,
    val rain: PhenomenonAssessment,
    val phenomena: PhenomenonAssessment,
    val incomplete: Boolean
)

internal data class HourComfortRisk(
    val validAt: Instant,
    val comfort: ComfortLevel?,
    val risk: RiskLevel?,
    val officialVigilance: DepartmentVigilance?,
    val incomplete: Boolean,
    val models: List<ModelComfortRisk>
)

internal data class ComfortRiskWindow(
    val start: Instant,
    val endExclusive: Instant,
    val comfort: ComfortLevel?,
    val risk: RiskLevel?,
    val incomplete: Boolean
)

/**
 * Pure Kotlin engine for the independent comfort and risk assessments.
 * The outing-advice layer reuses these results without averaging them or lowering
 * the official vigilance floor. Missing or incompatible inputs stay unevaluated.
 */
internal object ComfortRiskAssessment {
    private const val HOUR_SECONDS = 3600L
    private const val MIN_RAIN_MM = 0.1
    private const val WIND_GUST_DANGER_KMH = 100.0

    fun humidexC(temperatureC: Double, humidityPercent: Double): Double? {
        if (!temperatureC.isFinite() || temperatureC <= 15.0) return null
        if (!humidityPercent.isFinite() || humidityPercent !in 1.0..100.0) return null
        val denominator = 243.12 + temperatureC
        if (denominator == 0.0) return null
        val saturationVapourPressure = 6.112 * exp(17.62 * temperatureC / denominator)
        val vapourPressure = saturationVapourPressure * humidityPercent / 100.0
        val value = temperatureC + 0.5555 * (vapourPressure - 10.0)
        return value.takeIf { it.isFinite() }
    }

    fun windChillC(
        temperatureC: Double,
        windKmh: Double,
        definition: WindMeanDefinition
    ): Double? {
        if (definition != WindMeanDefinition.TEN_MINUTE_MEAN_AT_10M) return null
        if (!temperatureC.isFinite() || temperatureC > 0.0) return null
        if (!windKmh.isFinite() || windKmh < 0.0) return null

        val result = when {
            windKmh == 0.0 -> temperatureC
            windKmh < 5.0 ->
                temperatureC + ((-1.59 + 0.1345 * temperatureC) / 5.0) * windKmh
            else -> {
                val windPower = windKmh.powPointOneSix()
                13.12 + 0.6215 * temperatureC -
                    11.37 * windPower +
                    0.3965 * temperatureC * windPower
            }
        }
        return result.takeIf { it.isFinite() }
    }

    fun assessModel(input: ForecastAssessmentInput): ModelComfortRisk {
        val wind = assessWind(input)
        val temperature = assessTemperature(input)
        val rain = assessRain(input)
        val phenomena = assessPhenomena(input)
        val comfort = listOfNotNull(wind.comfort, temperature.comfort, rain.comfort, phenomena.comfort)
            .maxByOrNull { it.rank }
        val risk = listOfNotNull(wind.risk, temperature.risk, rain.risk, phenomena.risk)
            .maxByOrNull { it.rank }
        return ModelComfortRisk(
            provider = input.provider,
            validAt = input.validAt,
            comfort = comfort,
            risk = risk,
            wind = wind,
            temperature = temperature,
            rain = rain,
            phenomena = phenomena,
            incomplete = wind.incomplete || temperature.incomplete || rain.incomplete || phenomena.incomplete
        )
    }

    private fun combineModel(
        provider: String,
        validAt: Instant,
        wind: PhenomenonAssessment,
        temperature: PhenomenonAssessment,
        rain: PhenomenonAssessment,
        phenomena: PhenomenonAssessment
    ): ModelComfortRisk {
        val comfort = listOfNotNull(wind.comfort, temperature.comfort, rain.comfort, phenomena.comfort)
            .maxByOrNull { it.rank }
        val risk = listOfNotNull(wind.risk, temperature.risk, rain.risk, phenomena.risk)
            .maxByOrNull { it.rank }
        return ModelComfortRisk(
            provider = provider,
            validAt = validAt,
            comfort = comfort,
            risk = risk,
            wind = wind,
            temperature = temperature,
            rain = rain,
            phenomena = phenomena,
            incomplete = wind.incomplete || temperature.incomplete || rain.incomplete || phenomena.incomplete
        )
    }

    fun assessHour(
        validAt: Instant,
        inputs: List<ForecastAssessmentInput>,
        officialVigilance: DepartmentVigilance?
    ): HourComfortRisk {
        val slotEnd = validAt.plusSeconds(HOUR_SECONDS)
        val providers = inputs.map { it.provider }.distinct()
        val models = providers.map { provider ->
            val point = inputs.firstOrNull { it.provider == provider && it.validAt == validAt }
            val wind = point?.let(::assessWind)
                ?: PhenomenonAssessment(null, null, true, listOf("Prévision de vent horaire indisponible."))
            val temperature = point?.let(::assessTemperature)
                ?: PhenomenonAssessment(null, null, true, listOf("Prévision de température horaire indisponible."))
            val phenomena = point?.let(::assessPhenomena)
                ?: PhenomenonAssessment(null, null, false)
            val rainScores = inputs.filter { input ->
                input.provider == provider &&
                    input.precipitationStartAt != null &&
                    input.precipitationEndAt != null &&
                    input.precipitationStartAt.isBefore(slotEnd) &&
                    input.precipitationEndAt.isAfter(validAt)
            }.map(::assessRain)
            val rain = if (rainScores.isEmpty()) {
                PhenomenonAssessment(null, null, true, listOf("Aucun intervalle de pluie ne couvre cette heure."))
            } else {
                PhenomenonAssessment(
                    comfort = rainScores.mapNotNull { it.comfort }.maxByOrNull { it.rank },
                    risk = rainScores.mapNotNull { it.risk }.maxByOrNull { it.rank },
                    incomplete = rainScores.any { it.incomplete },
                    notes = rainScores.flatMap { it.notes }
                )
            }
            combineModel(provider, validAt, wind, temperature, rain, phenomena)
        }
        val comfort = models.mapNotNull { it.comfort }.maxByOrNull { it.rank }
        // Aggregate every valid phenomenon signal directly so a hazard detected
        // by a precipitation interval remains visible even if another input is absent.
        val modelRisk = models.flatMap { model ->
            listOfNotNull(model.wind.risk, model.temperature.risk, model.rain.risk, model.phenomena.risk)
        }.maxByOrNull { it.rank }
        val officialRisk = officialVigilance?.toRiskLevel()
        val hasWindCoverage = models.any { it.wind.comfort != null || it.wind.risk != null }
        val hasTemperatureCoverage = models.any { it.temperature.comfort != null || it.temperature.risk != null }
        val hasRainCoverage = models.any { it.rain.comfort != null || it.rain.risk != null }

        // A green official bulletin is not evidence that an entirely unevaluated
        // essential phenomenon is safe. Keep any detected moderate-or-higher hazard,
        // even when another phenomenon is missing; never replace that signal by null.
        // Yellow/orange/red remain an absolute floor on their own.
        val hasEssentialModelCoverage = hasWindCoverage && hasTemperatureCoverage && hasRainCoverage
        val finalRisk = when {
            officialVigilance == null -> null
            officialVigilance == DepartmentVigilance.GREEN &&
                (modelRisk == null || (!hasEssentialModelCoverage && modelRisk.rank < RiskLevel.MODERATE.rank)) -> null
            modelRisk == null -> officialRisk
            officialRisk == null -> null
            else -> maxRisk(modelRisk, officialRisk)
        }

        return HourComfortRisk(
            validAt = validAt,
            comfort = comfort,
            risk = finalRisk,
            officialVigilance = officialVigilance,
            incomplete = models.isEmpty() || !hasWindCoverage || !hasTemperatureCoverage ||
                !hasRainCoverage || finalRisk == null || models.any { it.phenomena.incomplete },
            models = models
        )
    }

    /**
     * Marks rain as persistent only when at least two separate, contiguous forecast
     * intervals each contain measurable precipitation. A single 3-hour total is not
     * enough to claim continuous rain.
     */
    fun markPersistentRain(inputs: List<ForecastAssessmentInput>): List<ForecastAssessmentInput> {
        val persistentKeys = mutableSetOf<Pair<String, Instant>>()

        inputs.groupBy { it.provider }.forEach { (provider, providerInputs) ->
            val candidates = providerInputs.filter { input ->
                val amount = input.precipitationMm
                val start = input.precipitationStartAt
                val end = input.precipitationEndAt
                amount != null && amount.isFinite() && amount >= MIN_RAIN_MM &&
                    start != null && end != null && end.isAfter(start)
            }.sortedBy { it.precipitationStartAt }

            var run = mutableListOf<ForecastAssessmentInput>()
            fun flushRun() {
                if (run.size >= 2) {
                    val first = run.first().precipitationStartAt
                    val last = run.last().precipitationEndAt
                    if (first != null && last != null &&
                        last.epochSecond - first.epochSecond >= 2L * HOUR_SECONDS
                    ) {
                        run.forEach { persistentKeys += provider to it.validAt }
                    }
                }
                run = mutableListOf()
            }

            candidates.forEach { current ->
                val previousEnd = run.lastOrNull()?.precipitationEndAt
                if (run.isNotEmpty() && previousEnd != current.precipitationStartAt) flushRun()
                run += current
            }
            flushRun()
        }

        return inputs.map { input ->
            if ((input.provider to input.validAt) in persistentKeys) input.copy(rainPersistent = true)
            else input
        }
    }

    fun summarizeWindow(hours: List<HourComfortRisk>): ComfortRiskWindow? {
        if (hours.size < 2) return null
        val sorted = hours.sortedBy { it.validAt }
        if (sorted.zipWithNext().any { (a, b) -> a.validAt.plusSeconds(HOUR_SECONDS) != b.validAt }) {
            return null
        }
        val comfort = sorted.mapNotNull { it.comfort }.maxByOrNull { it.rank }
        val risk = if (sorted.any { it.risk == null }) null
        else sorted.mapNotNull { it.risk }.maxByOrNull { it.rank }
        return ComfortRiskWindow(
            start = sorted.first().validAt,
            endExclusive = sorted.last().validAt.plusSeconds(HOUR_SECONDS),
            comfort = comfort,
            risk = risk,
            incomplete = sorted.any { it.incomplete } || risk == null || comfort == null
        )
    }

    private fun assessWind(input: ForecastAssessmentInput): PhenomenonAssessment {
        val notes = mutableListOf<String>()
        val wind = input.windKmh?.takeIf { it.isFinite() && it >= 0.0 }
        val meanCompatible = input.windDefinition == WindMeanDefinition.TEN_MINUTE_MEAN_AT_10M
        val comfort: ComfortLevel?
        val meanRisk: RiskLevel?

        if (wind != null && meanCompatible) {
            comfort = when {
                wind <= 19.0 -> ComfortLevel.VERY_FAVORABLE
                wind <= 28.0 -> ComfortLevel.FAVORABLE
                wind <= 38.0 -> ComfortLevel.UNFAVORABLE
                else -> ComfortLevel.DISCOURAGED
            }
            meanRisk = when {
                wind < 50.0 -> RiskLevel.VERY_LOW
                wind <= 61.0 -> RiskLevel.MODERATE
                wind <= 88.0 -> RiskLevel.HIGH
                else -> RiskLevel.VERY_HIGH
            }
            notes += "Vent moyen compatible (moyenne sur 10 minutes) : %.1f km/h.".format(
                java.util.Locale.ROOT, wind
            )
        } else {
            comfort = null
            meanRisk = null
            notes += if (wind == null) "Vent moyen absent ou invalide."
            else "Vent instantané de ${input.provider} : valeur conservée comme signal, mais non comparée aux seuils de vent moyen sur 10 minutes."
        }

        val gust = input.gustKmh?.takeIf { it.isFinite() && it >= 0.0 }
        val gustRisk = if (
            gust != null &&
            gust >= WIND_GUST_DANGER_KMH
        ) {
            RiskLevel.VERY_HIGH
        } else {
            null
        }

        if (gust == null) {
            notes += "Rafales indisponibles."
        } else {
            notes += when (input.gustDefinition) {
                GustDefinition.THREE_SECOND_MAX_AT_10M ->
                    "Rafale maximale sur 3 secondes : %.1f km/h.".format(java.util.Locale.ROOT, gust)
                GustDefinition.PREVIOUS_HOUR_MAX_UNKNOWN_DURATION ->
                    "Rafale maximale sur l'heure précédente : %.1f km/h ; durée de pointe non précisée.".format(
                        java.util.Locale.ROOT, gust
                    )
                GustDefinition.UNKNOWN ->
                    "Rafale signalée : %.1f km/h ; définition inconnue.".format(java.util.Locale.ROOT, gust)
            }
            if (gust < WIND_GUST_DANGER_KMH) notes += " Seuils intermédiaires de rafales non définis."
        }

        return PhenomenonAssessment(
            comfort = comfort,
            risk = listOfNotNull(meanRisk, gustRisk).maxByOrNull { it.rank },
            incomplete = comfort == null || gustRisk == null || input.gustDefinition == GustDefinition.UNKNOWN,
            notes = notes
        )
    }

    private fun assessTemperature(input: ForecastAssessmentInput): PhenomenonAssessment {
        val temperature = input.temperatureC?.takeIf { it.isFinite() }
            ?: return PhenomenonAssessment(null, null, true, listOf("Température absente ou invalide."))

        if (temperature > 0.0 && temperature <= 15.0) {
            val notes = mutableListOf(
                "Température réelle : %.1f °C. L'Humidex n'est pas appliqué à 15 °C ou moins ; le Windchill de référence de l'application n'est calculé qu'à 0 °C ou moins avec un vent moyen compatible.".format(
                    java.util.Locale.ROOT, temperature
                )
            )
            input.apparentTemperatureC?.takeIf { it.isFinite() }?.let {
                notes += "Température ressentie fournie par le modèle : %.1f °C ; indicateur conservé séparément.".format(
                    java.util.Locale.ROOT, it
                )
            }
            return PhenomenonAssessment(
                comfort = ComfortLevel.FAVORABLE,
                risk = RiskLevel.VERY_LOW,
                incomplete = false,
                notes = notes
            )
        }

        if (temperature > 15.0) {
            val humidity = input.humidityPercent?.takeIf { it.isFinite() && it in 1.0..100.0 }
                ?: return PhenomenonAssessment(null, null, true, listOf(
                    "Humidité absente ou invalide : l'indice de chaleur ne peut pas être évalué au-dessus de 15 °C."
                ))
            val humidex = humidexC(temperature, humidity)
                ?: return PhenomenonAssessment(null, null, true, listOf("Humidex non calculable avec les données disponibles."))
            val comfort = when {
                humidex < 20.0 -> ComfortLevel.VERY_FAVORABLE
                humidex < 30.0 -> ComfortLevel.FAVORABLE
                humidex < 40.0 -> ComfortLevel.UNFAVORABLE
                else -> ComfortLevel.DISCOURAGED
            }
            val risk = when {
                humidex < 30.0 -> RiskLevel.VERY_LOW
                humidex < 40.0 -> RiskLevel.MODERATE
                humidex < 46.0 -> RiskLevel.HIGH
                else -> RiskLevel.VERY_HIGH
            }
            val notes = mutableListOf(
                "Température réelle : %.1f °C ; humidité : %.0f %% ; Humidex calculé : %.1f.".format(
                    java.util.Locale.ROOT, temperature, humidity, humidex
                )
            )
            input.apparentTemperatureC?.takeIf { it.isFinite() }?.let {
                notes += "Température ressentie fournie par le modèle : %.1f °C ; indicateur distinct, non additionné à l'Humidex.".format(
                    java.util.Locale.ROOT, it
                )
            }
            return PhenomenonAssessment(
                comfort = comfort,
                risk = risk,
                incomplete = false,
                notes = notes
            )
        }

        val wind = input.windKmh?.takeIf { it.isFinite() && it >= 0.0 }
            ?: return PhenomenonAssessment(null, null, true, listOf("Vent moyen absent pour l'évaluation du froid."))
        val windChill = windChillC(temperature, wind, input.windDefinition)
            ?: return PhenomenonAssessment(null, null, true, listOf("Windchill non calculable avec la définition de vent disponible."))

        val comfort = when {
            windChill > 0.0 -> ComfortLevel.VERY_FAVORABLE
            windChill > -10.0 -> ComfortLevel.FAVORABLE
            windChill > -28.0 -> ComfortLevel.UNFAVORABLE
            else -> ComfortLevel.DISCOURAGED
        }
        val risk = when {
            windChill > -10.0 -> RiskLevel.VERY_LOW
            windChill > -28.0 -> RiskLevel.MODERATE
            windChill > -40.0 -> RiskLevel.HIGH
            else -> RiskLevel.VERY_HIGH
        }
        return PhenomenonAssessment(
            comfort = comfort,
            risk = risk,
            incomplete = false,
            notes = buildList {
                add("Température réelle : %.1f °C ; refroidissement éolien calculé : %.1f.".format(
                    java.util.Locale.ROOT, temperature, windChill
                ))
                input.apparentTemperatureC?.takeIf { it.isFinite() }?.let {
                    add("Température ressentie fournie par le modèle : %.1f °C ; indicateur distinct, non additionné au Windchill.".format(
                        java.util.Locale.ROOT, it
                    ))
                }
            }
        )
    }

    private fun assessRain(input: ForecastAssessmentInput): PhenomenonAssessment {
        val precipitationKind = precipitationKind(input.weatherDescription)
        val amount = input.precipitationMm?.takeIf { it.isFinite() && it >= 0.0 }
            ?: return PhenomenonAssessment(null, null, true, listOf("Cumul de pluie absent ou invalide."))
        if (precipitationKind == PrecipitationKind.SNOW || precipitationKind == PrecipitationKind.MIXED) {
            return PhenomenonAssessment(
                null, null, true,
                listOf("Précipitations solides ou mélangées : le cumul total n'est pas assimilé à un cumul de pluie.")
            )
        }
        val intervalSeconds = input.precipitationIntervalSeconds
            ?.takeIf { it > 0L }
            ?: return PhenomenonAssessment(null, null, true, listOf("Durée réelle du cumul de pluie inconnue."))

        val probability = input.precipitationProbabilityPercent
        if (probability != null && probability !in 0..100) {
            return PhenomenonAssessment(null, null, true, listOf("Probabilité de pluie invalide."))
        }
        if (amount == 0.0 && probability != null && probability > 0) {
            return PhenomenonAssessment(
                null, null, true,
                listOf("Cumul nul mais probabilité non nulle : intensité non évaluable.")
            )
        }

        val rateMmPerHour = amount / (intervalSeconds.toDouble() / HOUR_SECONDS.toDouble())
        if (!rateMmPerHour.isFinite()) {
            return PhenomenonAssessment(null, null, true, listOf("Intensité moyenne de pluie invalide."))
        }

        val intensityComfort = when {
            amount == 0.0 -> ComfortLevel.VERY_FAVORABLE
            rateMmPerHour < MIN_RAIN_MM -> ComfortLevel.VERY_FAVORABLE
            rateMmPerHour <= 2.5 -> ComfortLevel.FAVORABLE
            rateMmPerHour < 7.6 -> ComfortLevel.UNFAVORABLE
            else -> ComfortLevel.DISCOURAGED
        }
        // Persistence adds one comfort step at most; it does not turn a trace drizzle
        // automatically into the most severe comfort category.
        val baseComfort = if (input.rainPersistent) {
            ComfortLevel.entries.first { it.rank == (intensityComfort.rank + 1).coerceAtMost(ComfortLevel.DISCOURAGED.rank) }
        } else intensityComfort
        val comfort = if (precipitationKind == PrecipitationKind.UNKNOWN && amount > 0.0) {
            maxComfort(baseComfort, ComfortLevel.UNFAVORABLE)
        } else {
            baseComfort
        }
        val intensityRisk = when {
            rateMmPerHour <= 2.5 -> RiskLevel.VERY_LOW
            rateMmPerHour < 7.6 -> RiskLevel.MODERATE
            rateMmPerHour < 50.0 -> RiskLevel.HIGH
            else -> RiskLevel.VERY_HIGH
        }
        val persistentRisk = if (input.rainPersistent) maxRisk(intensityRisk, RiskLevel.MODERATE) else intensityRisk
        val risk = if (precipitationKind == PrecipitationKind.UNKNOWN && amount > 0.0) {
            maxRisk(persistentRisk, RiskLevel.MODERATE)
        } else {
            persistentRisk
        }
        val notes = mutableListOf("Intensité moyenne sur %.1f h : %.1f mm/h.".format(
            java.util.Locale.ROOT,
            intervalSeconds.toDouble() / HOUR_SECONDS.toDouble(),
            rateMmPerHour
        ))
        if (precipitationKind == PrecipitationKind.UNKNOWN && amount > 0.0) {
            notes += "Type de précipitation non identifié : niveau prudent et évaluation incomplète."
        }
        if (input.rainPersistent) {
            notes += "Pluie mesurable continue sur au moins deux intervalles : la durée dégrade le confort d'un niveau, sans remplacer l'évaluation de l'intensité."
        }
        if (probability == null) notes += "Probabilité de pluie non fournie."
        if (probability == 0 && amount > 0.0) notes += "Cumul positif malgré une probabilité nulle : signal conservé par prudence."
        if (intervalSeconds > HOUR_SECONDS) notes += "Cumul conservé sur sa période réelle, sans ventilation horaire."
        return PhenomenonAssessment(
            comfort = comfort,
            risk = risk,
            incomplete = probability == null || probability == 0 && amount > 0.0 ||
                intervalSeconds > HOUR_SECONDS || precipitationKind == PrecipitationKind.UNKNOWN && amount > 0.0,
            notes = notes
        )
    }

    private enum class PrecipitationKind {
        RAIN, SNOW, MIXED, FREEZING_RAIN, HAIL, THUNDERSTORM, UNKNOWN
    }

    private fun precipitationKind(description: String?): PrecipitationKind {
        val text = description?.lowercase(java.util.Locale.FRENCH)?.trim().orEmpty()
        if (text.isBlank()) return PrecipitationKind.UNKNOWN
        val hasSnow = "neige" in text || "snow" in text
        val hasLiquidPrecipitation = "pluie" in text || "rain" in text ||
            "bruine" in text || "drizzle" in text
        val hasFreezing = "verglaçante" in text || "verglas" in text ||
            "freezing rain" in text || "freezing drizzle" in text
        return when {
            hasSnow && (hasLiquidPrecipitation || hasFreezing) -> PrecipitationKind.MIXED
            hasFreezing -> PrecipitationKind.FREEZING_RAIN
            "grêle" in text || "grele" in text || "grésil" in text ||
                "hail" in text -> PrecipitationKind.HAIL
            "orage" in text || "thunder" in text -> PrecipitationKind.THUNDERSTORM
            hasSnow -> PrecipitationKind.SNOW
            hasLiquidPrecipitation || "averse" in text || "shower" in text ->
                PrecipitationKind.RAIN
            else -> PrecipitationKind.UNKNOWN
        }
    }

    private fun assessPhenomena(input: ForecastAssessmentInput): PhenomenonAssessment {
        val text = input.weatherDescription?.lowercase(java.util.Locale.FRENCH)?.trim().orEmpty()
        if (text.isBlank()) return PhenomenonAssessment(null, null, false)

        val signals = mutableListOf<PhenomenonAssessment>()
        val hasSnow = "neige" in text || "snow" in text
        val hasRain = "pluie" in text || "rain" in text || "bruine" in text || "drizzle" in text
        val hasFreezing = "verglaçante" in text || "verglas" in text ||
            "freezing rain" in text || "freezing drizzle" in text
        val hasHail = "grêle" in text || "grele" in text || "grésil" in text || "hail" in text
        val hasThunderstorm = "orage" in text || "thunder" in text

        if (hasFreezing) signals += PhenomenonAssessment(
            ComfortLevel.DISCOURAGED, RiskLevel.VERY_HIGH, true,
            listOf("Pluie ou bruine verglaçante signalée : risque de verglas, température de chaussée non connue.")
        )
        if (hasHail) signals += PhenomenonAssessment(
            ComfortLevel.DISCOURAGED, RiskLevel.HIGH, true,
            listOf("Grêle ou grésil signalé : taille et intensité non quantifiées.")
        )
        if (hasThunderstorm) signals += PhenomenonAssessment(
            ComfortLevel.DISCOURAGED, RiskLevel.HIGH, true,
            listOf("Orage signalé : phénomène localisé, intensité et trajectoire incertaines.")
        )
        if (hasSnow && hasRain) signals += PhenomenonAssessment(
            ComfortLevel.UNFAVORABLE, RiskLevel.MODERATE, true,
            listOf("Pluie et neige signalées : cumul non ventilé par type de précipitation.")
        )
        else if (hasSnow) signals += PhenomenonAssessment(
            ComfortLevel.UNFAVORABLE, RiskLevel.MODERATE, true,
            listOf("Neige signalée : quantité de neige et tenue au sol non disponibles.")
        )

        if (signals.isEmpty()) return PhenomenonAssessment(null, null, false)
        return PhenomenonAssessment(
            comfort = signals.mapNotNull { it.comfort }.maxByOrNull { it.rank },
            risk = signals.mapNotNull { it.risk }.maxByOrNull { it.rank },
            incomplete = signals.any { it.incomplete },
            notes = signals.flatMap { it.notes }
        )
    }

    private fun DepartmentVigilance.toRiskLevel(): RiskLevel = when (this) {
        DepartmentVigilance.GREEN -> RiskLevel.VERY_LOW
        DepartmentVigilance.YELLOW -> RiskLevel.MODERATE
        DepartmentVigilance.ORANGE -> RiskLevel.HIGH
        DepartmentVigilance.RED -> RiskLevel.VERY_HIGH
    }

    private fun maxRisk(a: RiskLevel, b: RiskLevel): RiskLevel =
        if (a.rank >= b.rank) a else b

    private fun maxComfort(a: ComfortLevel, b: ComfortLevel): ComfortLevel =
        if (a.rank >= b.rank) a else b

    private fun Double.powPointOneSix(): Double = Math.pow(this, 0.16)
}

internal fun ForecastCardData.toComfortRiskInput(provider: String): ForecastAssessmentInput? {
    val validAt = runCatching { Instant.parse(slotKey) }.getOrNull() ?: return null
    val windDefinition = when (provider) {
        "MET Norway" -> WindMeanDefinition.TEN_MINUTE_MEAN_AT_10M
        "Météo-France", "ARPEGE", "DWD / ICON EU", "UKMO Global" ->
            WindMeanDefinition.INSTANTANEOUS_AT_10M
        else -> WindMeanDefinition.UNKNOWN
    }
    val gustDefinition = when (provider) {
        "MET Norway" -> GustDefinition.THREE_SECOND_MAX_AT_10M
        "Météo-France", "ARPEGE", "DWD / ICON EU", "UKMO Global" ->
            GustDefinition.PREVIOUS_HOUR_MAX_UNKNOWN_DURATION
        else -> GustDefinition.UNKNOWN
    }
    return ForecastAssessmentInput(
        provider = provider,
        validAt = validAt,
        temperatureC = temperature,
        humidityPercent = humidityPercent?.toDouble(),
        windKmh = windKmh,
        windDefinition = windDefinition,
        gustKmh = gustKmh,
        gustDefinition = gustDefinition,
        precipitationMm = precipitationMmValidated,
        precipitationIntervalSeconds = precipitationIntervalSeconds,
        precipitationProbabilityPercent = precipitationProbabilityForDisplay,
        apparentTemperatureC = feelsLike,
        weatherDescription = if (provider == "Infoclimat") "Pluie" else description,
        precipitationStartAt = precipitationStartInstant,
        precipitationEndAt = precipitationEndInstant
    )
}

