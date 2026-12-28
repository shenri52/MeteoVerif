package fr.meteoverif

import java.time.Instant
import kotlin.math.roundToInt

/**
 * Forecast data prepared once when provider data enters the comparison layer.
 *
 * This model deliberately contains no Android or UI dependency so its normalization
 * rules can be tested independently from rendering.
 */
internal data class ForecastCardData(
    val time: String,
    val temperature: Double?,
    val humidityPercent: Int?,
    val windKmh: Double?,
    val precipitationMm: Double?,
    val precipitationProbability: Int?,
    val feelsLike: Double?,
    val description: String?,
    val slotKey: String = time,
    val gustKmh: Double? = null,
    val precipitationEndAt: String? = null,
    val precipitationStartAt: String? = null,
    val precipitationDisplayAtStart: Boolean = false
) {
    // Normalize once; views and best-slot selection reuse these prepared values.
    val precipitationMmValidated: Double? = WeatherValueValidation.nonNegative(precipitationMm)
    val precipitationMmForDisplay: Double? =
        precipitationMmValidated?.let { (it * 10.0).roundToInt() / 10.0 }
    val slotInstant: Instant? = runCatching { Instant.parse(slotKey) }.getOrNull()
    val precipitationStartInstant: Instant? =
        if (precipitationStartAt == null || precipitationStartAt == slotKey) slotInstant
        else runCatching { Instant.parse(precipitationStartAt) }.getOrNull()
    val precipitationEndInstant: Instant? =
        if (precipitationEndAt == null || precipitationEndAt == slotKey) slotInstant
        else runCatching { Instant.parse(precipitationEndAt) }.getOrNull()
    val precipitationIntervalSeconds: Long? =
        if (precipitationStartInstant != null && precipitationEndInstant != null)
            precipitationEndInstant.epochSecond - precipitationStartInstant.epochSecond else null
    val precipitationProbabilityForDisplay: Int? = WeatherValueValidation.percentageInt(precipitationProbability)

    // Compare the real interval intensity; display rounding never changes the decision.
    val rainIntensityMmPerHour: Double? =
        precipitationMmValidated?.let { amount ->
            precipitationIntervalSeconds?.takeIf { it > 0L }?.let { seconds ->
                amount / (seconds.toDouble() / 3600.0)
            }
        }
    // A measured interval intensity always takes precedence: a probability
    // value must never turn a known sub-threshold drizzle into expected rain.
    // Probability is only a fallback when no usable interval intensity exists.
    val rainExpected: Boolean =
        rainIntensityMmPerHour?.let { it >= 0.3 }
            ?: (precipitationProbabilityForDisplay?.let { it >= 40 } ?: false)

    fun precipitationDisplayInstant(): Instant? =
        if (precipitationDisplayAtStart) precipitationStartInstant else precipitationEndInstant
}
