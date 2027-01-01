package fr.meteoverif

import java.time.Instant

/**
 * A cached forecast is useful only while at least one of its forecast instants
 * still belongs to the application's visible forecast window.
 */
internal object ForecastCachePolicy {
    fun hasRelevantHours(
        instants: Iterable<Instant>,
        startInclusive: Instant,
        endInclusive: Instant
    ): Boolean {
        if (endInclusive.isBefore(startInclusive)) return false
        return instants.any { !it.isBefore(startInclusive) && !it.isAfter(endInclusive) }
    }
}
