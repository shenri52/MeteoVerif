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



internal data class PrecipitationIntervalComparison(
    val intervalStart: Instant,
    val minimumSource: String,
    val maximumSource: String,
    val spread: Double
)

internal object PrecipitationAggregation {
    fun compareMaxIntervalSpread(
        sources: List<Pair<String, List<ForecastCardData>>>,
        start: Instant,
        end: Instant
    ): PrecipitationIntervalComparison? {
        if (!start.isBefore(end)) return null

        data class IntervalValue(
            val intervalStart: Instant,
            val intervalEnd: Instant,
            val source: String,
            val amountMm: Double
        )

        val values = sources.flatMap { (source, forecasts) ->
            forecasts.mapNotNull { forecast ->
                val intervalStart = forecast.precipitationStartInstant ?: return@mapNotNull null
                val intervalEnd = forecast.precipitationEndInstant ?: return@mapNotNull null
                val amount = forecast.precipitationMmValidated ?: return@mapNotNull null
                if (intervalStart.isBefore(start) || intervalEnd.isAfter(end) ||
                    !intervalStart.isBefore(intervalEnd) || !amount.isFinite() || amount < 0.0
                ) return@mapNotNull null
                IntervalValue(intervalStart, intervalEnd, source, amount)
            }
        }

        return values.groupBy { it.intervalStart to it.intervalEnd }
            .values.mapNotNull { matchingInterval ->
                if (matchingInterval.map { it.source }.distinct().size < 2) return@mapNotNull null
                val minimum = matchingInterval.minWithOrNull(
                    compareBy<IntervalValue> { it.amountMm }.thenBy { it.source }
                ) ?: return@mapNotNull null
                val maximum = matchingInterval.maxWithOrNull(
                    compareBy<IntervalValue> { it.amountMm }.thenBy { it.source }
                ) ?: return@mapNotNull null
                PrecipitationIntervalComparison(
                    intervalStart = minimum.intervalStart,
                    minimumSource = minimum.source,
                    maximumSource = maximum.source,
                    spread = maximum.amountMm - minimum.amountMm
                )
            }.maxByOrNull { it.spread }
    }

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
