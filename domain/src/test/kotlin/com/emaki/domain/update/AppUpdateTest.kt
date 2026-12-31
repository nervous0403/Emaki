package com.emaki.domain.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AppUpdateTest {
    @Test
    fun normalizeAcceptsTagPrefixAndReleaseCandidates() {
        assertEquals("1.2.3", AppVersionRules.normalize("1.2.3"))
        assertEquals("1.2.3", AppVersionRules.normalize("v1.2.3"))
        assertEquals("1.2.3-rc.2", AppVersionRules.normalize("V1.2.3-rc.2"))
        assertNull(AppVersionRules.normalize("nightly"))
        assertNull(AppVersionRules.normalize("1.2"))
        assertNull(AppVersionRules.normalize("1.2.3-rc.9"))
    }

    @Test
    fun newerVersionDetectionFollowsSemverAndRcOrdering() {
        assertTrue(AppVersionRules.isNewer("1.0.0", "1.0.1"))
        assertTrue(AppVersionRules.isNewer("1.0.9", "1.1.0"))
        assertTrue(AppVersionRules.isNewer("1.9.9", "2.0.0"))
        assertTrue(AppVersionRules.isNewer("1.0.0-rc.1", "1.0.0-rc.2"))
        assertTrue(AppVersionRules.isNewer("1.0.0-rc.8", "1.0.0"))
        assertTrue(AppVersionRules.isNewer("1.0.0", "v1.0.1"))

        assertFalse(AppVersionRules.isNewer("1.0.0", "1.0.0"))
        assertFalse(AppVersionRules.isNewer("1.0.1", "1.0.0"))
        assertFalse(AppVersionRules.isNewer("1.0.0", "1.0.0-rc.8"))
        assertFalse(AppVersionRules.isNewer("1.0.0", "nightly"))
        assertFalse(AppVersionRules.isNewer("0.1.0", "0.1.0"))
    }

    @Test
    fun projectLinksPointAtPublicGitHubRepository() {
        assertEquals("https://github.com/nervous0403/Emaki", EmakiProject.REPO_URL)
        assertEquals(
            "https://api.github.com/repos/nervous0403/Emaki/releases/latest",
            EmakiProject.LATEST_RELEASE_API_URL,
        )
    }
}
