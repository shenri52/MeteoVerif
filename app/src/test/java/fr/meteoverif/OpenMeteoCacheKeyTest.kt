package fr.meteoverif

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class OpenMeteoCacheKeyTest {
    @Test fun timezoneCacheSegmentsAreStableAndCollisionFreeForKnownHashCollision() {
        assertEquals(
            OpenMeteoClient.timezoneCacheSegment("Europe/Paris"),
            OpenMeteoClient.timezoneCacheSegment("Europe/Paris")
        )
        // Java String.hashCode() collides for these values; the encoded keys must not.
        assertNotEquals(
            OpenMeteoClient.timezoneCacheSegment("Aa"),
            OpenMeteoClient.timezoneCacheSegment("BB")
        )
    }

    @Test fun cachedPrecipitationProbabilityUsesTheSharedPercentageBounds() {
        assertEquals(0, WeatherValueValidation.percentageInt(0))
        assertEquals(100, WeatherValueValidation.percentageInt(100))
        org.junit.Assert.assertNull(WeatherValueValidation.percentageInt(-1))
        org.junit.Assert.assertNull(WeatherValueValidation.percentageInt(101))
    }
}
