package com.emaki.core.network

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BuiltInHostsTest {
    @Test
    fun coversSiteForumsUploadsAndImageCdnHosts() {
        val hosts = BuiltInHosts.entries.map { it.host }.toSet()
        assertTrue(
            hosts.containsAll(
                setOf(
                    "e-hentai.org",
                    "forums.e-hentai.org",
                    "upld.e-hentai.org",
                    "repo.e-hentai.org",
                    "ehgt.org",
                    "exhentai.org",
                    "upld.exhentai.org",
                    "s.exhentai.org",
                ),
            ),
        )
        BuiltInHosts.entries.forEach { entry ->
            assertTrue("${entry.host} needs addresses", entry.addresses.isNotEmpty())
            entry.addresses.forEach { address ->
                assertTrue("${entry.host} has invalid IP: $address", HostsOverridePolicy.isValidIpLiteral(address))
            }
        }
    }

    @Test
    fun lookupNormalizesHostnames() {
        val entry = BuiltInHosts.lookup("e-hentai.org")
        assertNotNull(entry)
        assertEquals(BuiltInHosts.entries.first { it.host == "e-hentai.org" }.addresses.size, entry!!.size)
        assertEquals(entry, BuiltInHosts.lookup("E-Hentai.ORG."))
        assertEquals(null, BuiltInHosts.lookup("evil.example"))
    }

    @Test
    fun sniBypassMatchesOnlySniFilteredSiteDomains() {
        assertTrue(BuiltInHosts.shouldBypassSni("e-hentai.org"))
        assertTrue(BuiltInHosts.shouldBypassSni("forums.e-hentai.org"))
        assertTrue(BuiltInHosts.shouldBypassSni("upld.e-hentai.org"))
        assertTrue(BuiltInHosts.shouldBypassSni("exhentai.org"))
        assertTrue(BuiltInHosts.shouldBypassSni("s.exhentai.org"))
        assertTrue(BuiltInHosts.shouldBypassSni("EXHENTAI.ORG."))
        assertFalse(BuiltInHosts.shouldBypassSni("ehgt.org"))
        assertFalse(BuiltInHosts.shouldBypassSni("hath.network"))
        assertFalse(BuiltInHosts.shouldBypassSni("evil-e-hentai.org"))
    }
}
