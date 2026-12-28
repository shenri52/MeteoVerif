package fr.meteoverif

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RainIndicatorVisibilityTest {
    @Test fun showsDropWhenPositiveAmountIsDisplayedEvenWithoutRainVote() {
        assertTrue(shouldShowRainDrop(hasTemperature = true, rainExpected = false, amountText = "0,2 mm"))
    }

    @Test fun showsDropWhenRainIsExpectedWithoutAmount() {
        assertTrue(shouldShowRainDrop(hasTemperature = true, rainExpected = true, amountText = null))
    }

    @Test fun doesNotShowDropWhenNeitherRainNorAmountExists() {
        assertFalse(shouldShowRainDrop(hasTemperature = true, rainExpected = false, amountText = null))
    }

    @Test fun missingTemperatureCellNeverShowsDrop() {
        assertFalse(shouldShowRainDrop(hasTemperature = false, rainExpected = true, amountText = "0,2 mm"))
    }
}
