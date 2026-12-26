package fr.meteocomparateur

import org.junit.Assert.assertEquals
import org.junit.Test

class SafeTimeZoneTest {
    @Test fun validTimeZoneIsPreserved() {
        assertEquals("Europe/Brussels", SafeTimeZone.from("Europe/Brussels").id)
    }

    @Test fun invalidOrMissingTimeZoneFallsBackToParis() {
        assertEquals("Europe/Paris", SafeTimeZone.from("not/a-time-zone").id)
        assertEquals("Europe/Paris", SafeTimeZone.from(null).id)
        assertEquals("Europe/Paris", SafeTimeZone.from("").id)
    }
}
