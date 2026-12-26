package fr.meteoverif

/** Backward-compatible Infoclimat adapter to the shared provider validation rules. */
internal object InfoclimatValueValidation {
    fun finite(value: Double?): Double? = WeatherValueValidation.finite(value)

    fun nonNegative(value: Double?): Double? = WeatherValueValidation.nonNegative(value)

    fun percentage(value: Double?): Double? = WeatherValueValidation.percentage(value)
}
