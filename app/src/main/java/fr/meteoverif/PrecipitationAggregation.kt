package fr.meteoverif

import java.time.Instant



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

    /** Sum exactly the precipitation amounts placed in the hourly matrix for this horizon. */
    fun displayedWindowTotal(
        forecasts: List<ForecastCardData>,
        start: Instant,
        hours: Long
    ): Double? {
        if (hours <= 0L) return null
        // The matrix only paints a rain amount when the same hour also has a
        // usable temperature cell. Reproduce both maps and their last-value-wins behavior.
        val visibleTemperatureHours = forecasts.mapNotNull { forecast ->
            val instant = forecast.slotInstant ?: return@mapNotNull null
            val temperature = forecast.temperature?.takeIf { it.isFinite() } ?: return@mapNotNull null
            val hour = (instant.epochSecond - start.epochSecond) / 3600L
            if (hour >= 0L && hour < hours) hour to temperature else null
        }.toMap().keys
        val visibleAmounts = forecasts.mapNotNull { forecast ->
            val displayInstant = forecast.precipitationDisplayInstant() ?: return@mapNotNull null
            val amount = forecast.precipitationMmForDisplay ?: return@mapNotNull null
            val hour = (displayInstant.epochSecond - start.epochSecond) / 3600L
            if (hour >= 0L && hour < hours) hour to amount else null
        }.toMap().filterKeys { it in visibleTemperatureHours }.values
        return visibleAmounts.takeIf { it.isNotEmpty() }?.sum()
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
