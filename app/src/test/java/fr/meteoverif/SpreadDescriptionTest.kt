package fr.meteoverif

import org.junit.Assert.assertEquals
import org.junit.Test

class SpreadDescriptionTest {
    @Test
    fun temperatureUsesSharedSpreadWording() {
        assertEquals(
            "Écart température max : 3,2 °C à 14 h (AROME / GFS).",
            formatSpreadDescription("température", 3.2, " °C", 1, "14 h", "AROME", "GFS")
        )
    }

    @Test
    fun rainUsesExactlyTheSameWordingAndModelPresentation() {
        assertEquals(
            "Écart pluie max : 2,4 mm à 12 h (InfoClimat / AROME).",
            formatSpreadDescription("pluie", 2.4, " mm", 1, "12 h", "InfoClimat", "AROME")
        )
    }

    @Test
    fun windUsesSharedSpreadWording() {
        assertEquals(
            "Écart vent max : 18 km/h à 16 h (AROME / ICON).",
            formatSpreadDescription("vent", 18.0, " km/h", 0, "16 h", "AROME", "ICON")
        )
    }
}
