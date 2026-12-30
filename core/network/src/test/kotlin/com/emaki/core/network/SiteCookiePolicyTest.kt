package com.emaki.core.network

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class SiteCookiePolicyTest {
    @Test
    fun matchesDomainHandlesSubdomainsAndIpAddresses() {
        assertTrue(SiteCookiePolicy.matchesDomain("e-hentai.org", "e-hentai.org"))
        assertTrue(SiteCookiePolicy.matchesDomain("forums.e-hentai.org", "e-hentai.org"))
        assertTrue(SiteCookiePolicy.matchesDomain("E-HENTAI.ORG", "e-hentai.org"))
        assertTrue(SiteCookiePolicy.matchesDomain("exhentai.org", ".exhentai.org"))
        assertFalse(SiteCookiePolicy.matchesDomain("exhentai.org", "e-hentai.org"))
        assertFalse(SiteCookiePolicy.matchesDomain("not-e-hentai.org", "e-hentai.org"))
        assertFalse(SiteCookiePolicy.matchesDomain("e-hentai.org.evil.com", "e-hentai.org"))
        assertFalse(SiteCookiePolicy.matchesDomain("127.0.0.1", "0.0.1"))
        assertTrue(SiteCookiePolicy.matchesDomain("127.0.0.1", "127.0.0.1"))
        assertFalse(SiteCookiePolicy.matchesDomain("", "e-hentai.org"))
        assertFalse(SiteCookiePolicy.matchesDomain("e-hentai.org", ""))
    }

    @Test
    fun allowedHostsFollowWhitelist() {
        val policy = SiteCookiePolicy.Default
        assertTrue(policy.isAllowedHost("e-hentai.org"))
        assertTrue(policy.isAllowedHost("exhentai.org"))
        assertTrue(policy.isAllowedHost("forums.e-hentai.org"))
        assertTrue(policy.isAllowedHost("g.e-hentai.org"))
        assertFalse(policy.isAllowedHost("evil.com"))
        assertFalse(policy.isAllowedHost("not-e-hentai.org"))
        assertFalse(policy.isAllowedHost("ehgt.org"))
    }

    @Test
    fun policyDefaultsCoverEExAndForums() {
        assertEquals(setOf("e-hentai.org", "exhentai.org", "forums.e-hentai.org"), SiteCookiePolicy.DEFAULT_ALLOWED_DOMAINS)
        assertEquals(listOf("e-hentai.org", "exhentai.org", "forums.e-hentai.org"), SiteCookiePolicy.DEFAULT_IDENTITY_DOMAINS)
        assertEquals(listOf("e-hentai.org", "exhentai.org"), SiteCookiePolicy.DEFAULT_IMPORT_DOMAINS)
        assertThrows(IllegalArgumentException::class.java) {
            SiteCookiePolicy(allowedDomains = emptySet())
        }
        assertThrows(IllegalArgumentException::class.java) {
            SiteCookiePolicy(identityDomains = emptyList())
        }
        assertThrows(IllegalArgumentException::class.java) {
            SiteCookiePolicy(importDomains = emptyList())
        }
    }

    @Test
    fun siteAndImageSourceLookups() {
        assertEquals(Site.EHENTAI, Site.fromId("ehentai"))
        assertEquals(Site.EXHENTAI, Site.fromId("EXHENTAI"))
        assertNull(Site.fromId("unknown"))
        assertNull(Site.fromId(null))
        assertEquals(ImageSource.EHGT, ImageSource.fromId("ehgt"))
        assertEquals(ImageSource.HATH, ImageSource.fromId("hath"))
        assertNull(ImageSource.fromId("other"))
        assertEquals(2, Site.entries.size)
        assertEquals(2, ImageSource.entries.size)
    }

    @Test
    fun siteProfilesDescribeEndpointsCookieScopeAndImageSource() {
        val e = SiteProfile.of(Site.EHENTAI)
        assertEquals("https://e-hentai.org/", e.baseUrl)
        assertEquals("e-hentai.org", e.host)
        assertEquals("ehentai", e.id)
        assertEquals("site_ehentai", e.displayNameKey)
        assertEquals("https://e-hentai.org/uconfig.php", e.uconfigUrl)
        assertEquals(ImageSource.EHGT, e.defaultImageSource)
        assertEquals(listOf("e-hentai.org", "forums.e-hentai.org"), e.cookieDomains)

        val ex = SiteProfile.of(Site.EXHENTAI)
        assertEquals("https://exhentai.org/", ex.baseUrl)
        assertEquals("exhentai.org", ex.host)
        assertEquals("exhentai", ex.id)
        assertEquals("site_exhentai", ex.displayNameKey)
        assertEquals("https://exhentai.org/uconfig.php", ex.uconfigUrl)
        assertEquals(listOf("exhentai.org"), ex.cookieDomains)
        assertEquals(SiteProfile.EHENTAI, SiteProfile.of(Site.EHENTAI))
        assertEquals(SiteProfile.EXHENTAI, SiteProfile.of(Site.EXHENTAI))
    }
}
