package fr.meteoverif

import java.util.Locale

/**
 * Builds the shared wording used to describe the largest model spread.
 * Keep metric, value, hour and model names in the same order for every variable.
 */
internal fun formatSpreadDescription(
    metric: String,
    amount: Double,
    unit: String,
    decimals: Int,
    hour: String,
    firstSource: String,
    secondSource: String
): String {
    val formattedAmount = String.format(Locale.FRANCE, "%.${decimals}f", amount)
    return "Écart ${metric} max : $formattedAmount$unit à $hour ($firstSource / $secondSource)."
}
