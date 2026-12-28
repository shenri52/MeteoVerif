package fr.meteoverif

/**
 * The hourly summary shows a blue drop whenever rain is forecast or a positive
 * precipitation amount is displayed. Missing-temperature cells stay empty.
 */
internal fun shouldShowRainDrop(
    hasTemperature: Boolean,
    rainExpected: Boolean,
    amountText: String?
): Boolean = hasTemperature && (rainExpected || amountText != null)
