package fr.meteoverif

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateSecurityTest {
    @Test fun versionComparisonHandlesPatchAndMultiDigitParts() {
        assertTrue(UpdateSecurity.isNewerVersion("0.14.8", "0.14.9"))
        assertTrue(UpdateSecurity.isNewerVersion("0.14.9", "0.14.10"))
        assertTrue(UpdateSecurity.isNewerVersion("v0.14.8", "v0.15.0"))
    }

    @Test fun versionComparisonRejectsOlderEqualAndInvalidValues() {
        assertFalse(UpdateSecurity.isNewerVersion("0.14.9", "0.14.8"))
        assertFalse(UpdateSecurity.isNewerVersion("0.14.8", "v0.14.8"))
        assertFalse(UpdateSecurity.isNewerVersion(null, "v0.14.9"))
        assertFalse(UpdateSecurity.isNewerVersion("unknown", "latest"))
    }

    @Test fun releaseAssetUrlAcceptsOnlyTheCurrentRepositoryAndRejectsOtherLocations() {
        assertFalse(UpdateSecurity.isAllowedReleaseAssetUrl(
            "https://github.com/shenri52/MeteoComparateur/releases/download/v0.17.5/MeteoVerif.apk"
        ))
        assertTrue(UpdateSecurity.isAllowedReleaseAssetUrl(
            "https://github.com/shenri52/MeteoVerif/releases/download/v0.18.0/MeteoVerif.apk"
        ))
        assertFalse(UpdateSecurity.isAllowedReleaseAssetUrl(
            "http://github.com/shenri52/MeteoVerif/releases/download/v0.18.0/app.apk"
        ))
        assertFalse(UpdateSecurity.isAllowedReleaseAssetUrl(
            "https://github.com/shenri52/MeteoVerif-malicious/releases/download/v0.18.0/app.apk"
        ))
        assertFalse(UpdateSecurity.isAllowedReleaseAssetUrl(
            "https://example.com/shenri52/MeteoVerif/releases/download/v0.18.0/app.apk"
        ))
        assertFalse(UpdateSecurity.isAllowedReleaseAssetUrl(null))
    }

    @Test fun versionCodeMustBeStrictlyNewerThanInstalled() {
        assertTrue(UpdateSecurity.isNewerVersionCode(66L, 67L))
        assertFalse(UpdateSecurity.isNewerVersionCode(67L, 67L))
        assertFalse(UpdateSecurity.isNewerVersionCode(68L, 67L))
        assertFalse(UpdateSecurity.isNewerVersionCode(-1L, 67L))
    }

    @Test fun sha256FormatIsStrict() {
        assertTrue(UpdateSecurity.isValidSha256("a".repeat(64)))
        assertTrue(UpdateSecurity.isValidSha256("A".repeat(64)))
        assertFalse(UpdateSecurity.isValidSha256("a".repeat(63)))
        assertFalse(UpdateSecurity.isValidSha256("g".repeat(64)))
        assertFalse(UpdateSecurity.isValidSha256(null))
    }

    @Test fun fileHashMatchesItselfAndRejectsDifferentHash() {
        val file = File.createTempFile("update-security", ".apk")
        try {
            file.writeText("MeteoVerif test APK")
            val actual = UpdateSecurity.sha256File(file)
            assertNotNull(actual)
            assertTrue(UpdateSecurity.matchesSha256(actual, actual))
            assertTrue(UpdateSecurity.matchesSha256(actual?.uppercase(), actual))
            assertFalse(UpdateSecurity.matchesSha256(actual, "0".repeat(64)))
        } finally {
            file.delete()
        }
    }

    @Test fun missingOrMalformedExpectedHashNeverMatches() {
        val valid = "a".repeat(64)
        assertFalse(UpdateSecurity.matchesSha256(valid, null))
        assertFalse(UpdateSecurity.matchesSha256(valid, "not-a-hash"))
    }
}
