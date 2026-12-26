package fr.meteoverif

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WeatherValueValidationTest {
    @Test fun finiteRejectsNanAndInfiniteValues() {
        assertEquals(12.5, WeatherValueValidation.finite(12.5)!!, 0.000001)
        assertNull(WeatherValueValidation.finite(Double.NaN))
        assertNull(WeatherValueValidation.finite(Double.POSITIVE_INFINITY))
    }

    @Test fun nonNegativeRejectsNegativeAndNonFiniteValues() {
        assertEquals(0.0, WeatherValueValidation.nonNegative(0.0)!!, 0.000001)
        assertEquals(3.2, WeatherValueValidation.nonNegative(3.2)!!, 0.000001)
        assertNull(WeatherValueValidation.nonNegative(-0.1))
        assertNull(WeatherValueValidation.nonNegative(Double.NEGATIVE_INFINITY))
    }

    @Test fun percentageAcceptsOnlyTheInclusiveZeroToHundredRange() {
        assertEquals(0.0, WeatherValueValidation.percentage(0.0)!!, 0.000001)
        assertEquals(100.0, WeatherValueValidation.percentage(100.0)!!, 0.000001)
        assertNull(WeatherValueValidation.percentage(-0.1))
        assertNull(WeatherValueValidation.percentage(100.1))
    }

    @Test fun integerPercentageAcceptsOnlyZeroThroughOneHundred() {
        assertEquals(0, WeatherValueValidation.percentageInt(0))
        assertEquals(100, WeatherValueValidation.percentageInt(100))
        assertNull(WeatherValueValidation.percentageInt(-1))
        assertNull(WeatherValueValidation.percentageInt(101))
    }
}
