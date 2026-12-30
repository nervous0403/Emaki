package com.emaki.core.network

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HostsOverrideTest {
    @Test
    fun disabledPolicyRejectsAllOverrides() {
        val result = HostsOverridePolicy(enabled = false).validate(
            listOf(HostsOverride("e-hentai.org", listOf("1.2.3.4"))),
        )
        assertTrue(result.accepted.isEmpty())
        assertEquals(listOf(HostsOverrideRejectReason.DISABLED), result.rejected.map { it.reason })
    }

    @Test
    fun acceptsOnlyWhitelistedHostsWithLiteralAddresses() {
        val overrides = listOf(
            HostsOverride("e-hentai.org", listOf("104.20.18.168", "104.20.19.168")),
            HostsOverride("  GT2.EHGT.ORG ", listOf("185.132.132.79")),
            HostsOverride("node1.hath.network", listOf("2001:db8::1")),
            HostsOverride("sub.exhentai.org", listOf("178.175.128.251")),
            HostsOverride("evil.com", listOf("1.2.3.4")),
            HostsOverride("not-e-hentai.org", listOf("1.2.3.4")),
        )
        val result = HostsOverridePolicy(enabled = true).validate(overrides)

        assertEquals(
            setOf("e-hentai.org", "gt2.ehgt.org", "node1.hath.network", "sub.exhentai.org"),
            result.accepted.keys,
        )
        assertEquals(
            listOf("104.20.18.168", "104.20.19.168"),
            result.accepted.getValue("e-hentai.org").map { it.hostAddress },
        )
        assertEquals(listOf("evil.com", "not-e-hentai.org"), result.rejected.map { it.override.host })
        assertTrue(result.rejected.all { it.reason == HostsOverrideRejectReason.HOST_NOT_ALLOWED })
    }

    @Test
    fun rejectsMalformedHostsAndAddresses() {
        val result = HostsOverridePolicy(enabled = true).validate(
            listOf(
                HostsOverride("   ", listOf("1.2.3.4")),
                HostsOverride("e-hentai.org", emptyList()),
                HostsOverride("e-hentai.org", listOf("999.1.1.1")),
                HostsOverride("e-hentai.org", listOf("01.2.3.4")),
                HostsOverride("e-hentai.org", listOf("not-an-ip")),
                HostsOverride("e-hentai.org", listOf("1.2.3")),
                HostsOverride("e-hentai.org", listOf("1.2.3.4", "::gg")),
                HostsOverride("e-hentai.org", listOf("1.2.3.4")),
            ),
        )
        assertEquals(
            listOf(
                HostsOverrideRejectReason.EMPTY_HOST,
                HostsOverrideRejectReason.EMPTY_ADDRESSES,
                HostsOverrideRejectReason.INVALID_ADDRESS,
                HostsOverrideRejectReason.INVALID_ADDRESS,
                HostsOverrideRejectReason.INVALID_ADDRESS,
                HostsOverrideRejectReason.INVALID_ADDRESS,
                HostsOverrideRejectReason.INVALID_ADDRESS,
            ),
            result.rejected.map { it.reason },
        )
        assertEquals(1, result.accepted.size)
        assertEquals(listOf("1.2.3.4"), result.accepted.getValue("e-hentai.org").map { it.hostAddress })
    }

    @Test
    fun validatesIpLiteralsWithoutAcceptingHostnames() {
        assertTrue(HostsOverridePolicy.isValidIpLiteral("127.0.0.1"))
        assertTrue(HostsOverridePolicy.isValidIpLiteral("255.255.255.255"))
        assertTrue(HostsOverridePolicy.isValidIpLiteral("::1"))
        assertTrue(HostsOverridePolicy.isValidIpLiteral("2001:db8::1"))
        assertFalse(HostsOverridePolicy.isValidIpLiteral(""))
        assertFalse(HostsOverridePolicy.isValidIpLiteral("256.0.0.1"))
        assertFalse(HostsOverridePolicy.isValidIpLiteral("1.2.3"))
        assertFalse(HostsOverridePolicy.isValidIpLiteral("1.2.3.4.5"))
        assertFalse(HostsOverridePolicy.isValidIpLiteral("example.com"))
        assertFalse(HostsOverridePolicy.isValidIpLiteral("2001:db8::zz"))
        assertFalse(HostsOverridePolicy.isValidIpLiteral("2001:db8::1%eth0"))
    }
}
