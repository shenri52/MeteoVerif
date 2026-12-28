package fr.meteoverif

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant

class ProviderCacheDecodingTest {
    @Test fun infoclimatCacheRejectsNegativeAndNonFiniteRain() {
        val json = JSONObject().put("hours", JSONArray()
            .put(JSONObject().put("time", Instant.parse("2026-12-28T10:00:00Z").toString()).put("rain", -0.5))
            .put(JSONObject().put("time", Instant.parse("2026-12-28T11:00:00Z").toString()).put("rain", 1.2))
        )
        val decoded = InfoclimatClient.decodeCached(json)
        assertNull(decoded[0].precipitationMm)
        assertEquals(1.2, decoded[1].precipitationMm!!, 0.000001)
    }

    @Test fun openMeteoCacheRejectsProbabilityOutsideZeroToOneHundred() {
        fun hour(probability: Int, time: String) = JSONObject()
            .put("time", time)
            .put("temperature", 10.0)
            .put("probability", probability)
            .put("validAt", Instant.parse("2026-12-28T10:00:00Z").toString())
        val json = JSONObject().put("hourly", JSONArray()
            .put(hour(120, "10:00"))
            .put(hour(75, "11:00"))
        )
        val decoded = OpenMeteoClient.decode(json, "Europe/Paris").hourly
        assertNull(decoded[0].precipitationProbability)
        assertEquals(75, decoded[1].precipitationProbability)
    }
}
