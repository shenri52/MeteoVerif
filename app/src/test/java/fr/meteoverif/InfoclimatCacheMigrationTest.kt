package fr.meteoverif

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class InfoclimatCacheMigrationTest {
    @Test fun legacyLocalTimeKeysAreIdentifiedWithoutMatchingUtcKeys() {
        assertTrue(InfoclimatClient.isLegacyCacheKey("gfs_48_5_3_at"))
        assertTrue(InfoclimatClient.isLegacyCacheKey("gfs_48_5_3"))
        assertFalse(InfoclimatClient.isLegacyCacheKey("gfs_utc_48_5_3"))
        assertFalse(InfoclimatClient.isLegacyCacheKey("other_cache_key"))
    }
}
