package fr.meteoverif

import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class InfoclimatValueValidationTest {
    @Test fun finiteRejectsNanAndInfinity() {
        assertTrue(InfoclimatValueValidation.finite(12.5) == 12.5)
        assertNull(InfoclimatValueValidation.finite(Double.NaN))
        assertNull(InfoclimatValueValidation.finite(Double.POSITIVE_INFINITY))
    }

    @Test fun nonNegativeRejectsNegativeAndNonFiniteValues() {
        assertTrue(InfoclimatValueValidation.nonNegative(0.0) == 0.0)
        assertTrue(InfoclimatValueValidation.nonNegative(2.4) == 2.4)
        assertNull(InfoclimatValueValidation.nonNegative(-0.1))
        assertNull(InfoclimatValueValidation.nonNegative(Double.NaN))
    }

    @Test fun percentageAcceptsOnlyTheInclusiveZeroToHundredRange() {
        assertTrue(InfoclimatValueValidation.percentage(0.0) == 0.0)
        assertTrue(InfoclimatValueValidation.percentage(100.0) == 100.0)
        assertNull(InfoclimatValueValidation.percentage(-1.0))
        assertNull(InfoclimatValueValidation.percentage(100.1))
        assertNull(InfoclimatValueValidation.percentage(Double.NaN))
    }
}
