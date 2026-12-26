package fr.meteoverif

/** Shared guards for numeric values received from weather providers or their caches. */
internal object WeatherValueValidation {
    fun finite(value: Double?): Double? = value?.takeIf { it.isFinite() }

    fun nonNegative(value: Double?): Double? = finite(value)?.takeIf { it >= 0.0 }

    fun percentage(value: Double?): Double? = finite(value)?.takeIf { it in 0.0..100.0 }

    fun percentageInt(value: Int?): Int? = value?.takeIf { it in 0..100 }
}
