package com.ipoledger.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppUpdaterTest {
    @Test
    fun websiteDownloadResolvesToWorkspaceOrigin() {
        assertEquals("https://ledger.example.com/downloads/Ledger-0.3.3-testing.apk",
            releaseDownloadUrl("https://ledger.example.com/", "/downloads/Ledger-0.3.3-testing.apk"))
    }

    @Test
    fun legacyGithubDownloadRemainsSupported() {
        val url = "https://github.com/aaditya-arya/M_management/releases/download/android-v0.3.1-testing/Ledger-0.3.1-testing.apk"
        assertEquals(url, releaseDownloadUrl("https://ledger.example.com", url))
    }

    @Test
    fun untrustedDownloadUrlsAreRejected() {
        for (path in listOf("//untrusted.example/app.apk", "/downloads/../../private.apk", "https://untrusted.example/app.apk")) {
            org.junit.Assert.assertThrows(IllegalArgumentException::class.java) {
                releaseDownloadUrl("https://ledger.example.com", path)
            }
        }
    }

    @Test
    fun versionComparisonHandlesMultiDigitAndSuffixes() {
        assertTrue(isNewerVersion("0.2.1", "0.3.0"))
        assertTrue(isNewerVersion("0.2.1", "0.10.0"))
        assertTrue(isNewerVersion("0.3.0", "1.0.0"))
        assertTrue(isNewerVersion("v0.3.0", "0.3.1-testing"))
        assertFalse(isNewerVersion("0.3.0", "0.3.0"))
        assertFalse(isNewerVersion("0.3.0", "0.2.9"))
        assertFalse(isNewerVersion("1.0.0", "0.99.99"))
        assertFalse(isNewerVersion("0.3.0", "invalid"))
    }

    @Test
    fun websiteUpdateUrlTargetsDownloadDialog() {
        assertEquals(
            "https://ledger.example.com/?download=android",
            websiteUpdateUrl("https://ledger.example.com/", "https://github.com/fallback.apk")
        )
        assertEquals(
            "https://ledger.example.com/?download=android",
            websiteUpdateUrl("https://ledger.example.com", "https://github.com/fallback.apk")
        )
        assertEquals(
            "https://github.com/fallback.apk",
            websiteUpdateUrl("", "https://github.com/fallback.apk")
        )
        assertEquals(
            "https://github.com/fallback.apk",
            websiteUpdateUrl("not-a-url", "https://github.com/fallback.apk")
        )
    }
}
