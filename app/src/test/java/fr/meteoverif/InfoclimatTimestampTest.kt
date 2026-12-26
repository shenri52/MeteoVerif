package fr.meteoverif

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant

class InfoclimatTimestampTest {
    @Test fun parsesTimezoneLessDateKeysAsUtcInWinter() {
        assertEquals(Instant.parse("2026-12-24T10:00:00Z"), InfoclimatTimestamp.parse("2026-12-24 10:00:00"))
    }

    @Test fun parsesTimezoneLessDateKeysAsUtcInSummer() {
        assertEquals(Instant.parse("2026-07-24T10:00:00Z"), InfoclimatTimestamp.parse("2026-07-24 10:00:00"))
    }

    @Test fun acceptsIsoUtcAndRejectsInvalidDates() {
        assertEquals(Instant.parse("2026-12-24T10:00:00Z"), InfoclimatTimestamp.parse("2026-12-24T10:00:00Z"))
        assertNull(InfoclimatTimestamp.parse("not-a-date"))
    }
}
