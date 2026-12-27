package fr.meteoverif

import java.time.Instant

/**
 * Computes a cumulative precipitation total only when validated intervals cover
 * the complete requested window exactly once, without gaps or overlaps.
 */
internal data class PrecipitationWindowComparison(
    val minimumSource: String,
    val minimumMm: Double,
    val maximumSource: String,
    val maximumMm: Double
) {
    val spread: Double get() = maximumMm - minimumMm
}

internal object PrecipitationAggregation {
    fun compareCompleteWindowTotals(totals: List<Pair<String, Double>>): PrecipitationWindowComparison? {
        val valid = totals.filter { it.second.isFinite() && it.second >= 0.0 }
        if (valid.size < 2) return null
        val minimum = valid.minWithOrNull(compareBy<Pair<String, Double>> { it.second }.thenBy { it.first }) ?: return null
        val maximum = valid.maxWithOrNull(compareBy<Pair<String, Double>> { it.second }.thenBy { it.first }) ?: return null
        return PrecipitationWindowComparison(minimum.first, minimum.second, maximum.first, maximum.second)
    }

    fun completeWindowTotal(
        forecasts: List<ForecastCardData>,
        start: Instant,
        end: Instant
    ): Double? {
        if (!start.isBefore(end)) return null

        val intervals = forecasts.mapNotNull { forecast ->
            val intervalStart = forecast.precipitationStartInstant ?: return@mapNotNull null
            val intervalEnd = forecast.precipitationEndInstant ?: return@mapNotNull null
            val amount = forecast.precipitationMmValidated ?: return@mapNotNull null
            if (intervalStart.isBefore(start) || intervalEnd.isAfter(end)) null
            else if (!intervalStart.isBefore(intervalEnd)) null
            else Triple(intervalStart, intervalEnd, amount)
        }.sortedBy { it.first }

        val contiguous = intervals.isNotEmpty() &&
            intervals.zipWithNext().all { (current, next) -> current.second == next.first }
        val complete = contiguous &&
            intervals.first().first == start &&
            intervals.last().second == end

        return if (complete) intervals.sumOf { it.third } else null
    }
}
