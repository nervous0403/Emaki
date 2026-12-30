package com.emaki.domain.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NetworkInputRulesTest {
    @Test
    fun dohEndpointValidationCoversAllRejectReasons() {
        assertEquals(
            DohEndpointCheck.Invalid(DohEndpointProblem.BLANK),
            NetworkInputRules.validateDohEndpoint("   "),
        )
        assertEquals(
            DohEndpointCheck.Invalid(DohEndpointProblem.MALFORMED),
            NetworkInputRules.validateDohEndpoint("not a url"),
        )
        assertEquals(
            DohEndpointCheck.Invalid(DohEndpointProblem.MALFORMED),
            NetworkInputRules.validateDohEndpoint("https:///dns-query"),
        )
        assertEquals(
            DohEndpointCheck.Invalid(DohEndpointProblem.HTTPS_REQUIRED),
            NetworkInputRules.validateDohEndpoint("http://dns.example/dns-query"),
        )
        assertEquals(
            DohEndpointCheck.Invalid(DohEndpointProblem.CREDENTIALS_NOT_ALLOWED),
            NetworkInputRules.validateDohEndpoint("https://user:pass@dns.example/dns-query"),
        )
        assertEquals(
            DohEndpointCheck.Invalid(DohEndpointProblem.FRAGMENT_NOT_ALLOWED),
            NetworkInputRules.validateDohEndpoint("https://dns.example/dns-query#frag"),
        )
        assertEquals(
            DohEndpointCheck.Valid("https://cloudflare-dns.com/dns-query"),
            NetworkInputRules.validateDohEndpoint("  https://cloudflare-dns.com/dns-query  "),
        )
    }

    @Test
    fun manualProxyValidationChecksHostAndPortRange() {
        assertTrue(NetworkInputRules.validateManualProxy("127.0.0.1", "7890").valid)
        val validated = NetworkInputRules.validateManualProxy(" 10.0.0.5 ", " 8080 ")
        assertTrue(validated.valid)
        assertEquals("10.0.0.5", validated.host)
        assertEquals(8080, validated.port)

        val blankHost = NetworkInputRules.validateManualProxy("  ", "8080")
        assertFalse(blankHost.valid)
        assertTrue(blankHost.errors.hostBlank)

        val blankPort = NetworkInputRules.validateManualProxy("127.0.0.1", "")
        assertFalse(blankPort.valid)
        assertTrue(blankPort.errors.portBlank)

        val badPort = NetworkInputRules.validateManualProxy("127.0.0.1", "70000")
        assertFalse(badPort.valid)
        assertTrue(badPort.errors.portInvalid)
        assertFalse(NetworkInputRules.validateManualProxy("127.0.0.1", "abc").valid)
    }

    @Test
    fun hostsOverrideParseAcceptsCommentsBlankLinesAndMultipleAddresses() {
        val text = """
            # local override
            e-hentai.org = 203.0.113.10, 203.0.113.11
            ExHentai.org=203.0.113.20
        """.trimIndent()

        val parsed = NetworkInputRules.parseHostsOverrides(text)

        assertTrue(parsed.invalidLines.isEmpty())
        assertEquals(
            listOf(
                HostsOverrideEntry("e-hentai.org", listOf("203.0.113.10", "203.0.113.11")),
                HostsOverrideEntry("exhentai.org", listOf("203.0.113.20")),
            ),
            parsed.entries,
        )
        assertEquals(
            "e-hentai.org=203.0.113.10,203.0.113.11\nexhentai.org=203.0.113.20",
            NetworkInputRules.formatHostsOverrides(parsed.entries),
        )
        assertEquals(parsed.entries, NetworkInputRules.parseHostsOverrides(NetworkInputRules.formatHostsOverrides(parsed.entries)).entries)
    }

    @Test
    fun hostsOverrideParseReportsInvalidLineNumbers() {
        val text = "e-hentai.org=203.0.113.10\nmissing_separator\n=203.0.113.11\nexhentai.org=\nbad host=203.0.113.12"

        val parsed = NetworkInputRules.parseHostsOverrides(text)

        assertEquals(listOf(HostsOverrideEntry("e-hentai.org", listOf("203.0.113.10"))), parsed.entries)
        assertEquals(listOf(2, 3, 4, 5), parsed.invalidLines)
        assertTrue(NetworkInputRules.parseHostsOverrides("  \n# only comment\n").entries.isEmpty())
    }
}
