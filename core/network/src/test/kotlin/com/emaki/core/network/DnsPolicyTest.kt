package com.emaki.core.network

import okhttp3.Dns
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.InetAddress
import java.net.UnknownHostException

class DnsPolicyTest {
    private val clock = FakeClock()

    private fun address(ip: String): InetAddress = InetAddress.getByName(ip)

    @Test
    fun systemModeUsesSystemDnsAndReportsStatus() {
        val systemCalls = mutableListOf<String>()
        val dohCalls = mutableListOf<String>()
        val dns = PolicyDns(
            policy = DnsPolicy(mode = DnsMode.SYSTEM),
            dohDns = Dns { hostname -> dohCalls += hostname; listOf(address("9.9.9.9")) },
            systemDns = Dns { hostname -> systemCalls += hostname; listOf(address("127.0.0.53")) },
            clock = clock,
        )

        assertEquals(listOf(address("127.0.0.53")), dns.lookup("e-hentai.org"))
        assertTrue(dohCalls.isEmpty())
        assertEquals(listOf("e-hentai.org"), systemCalls)

        val status = dns.status()
        assertEquals(DnsMode.SYSTEM, status.mode)
        assertNull(status.endpoint)
        assertTrue(status.endpointValid)
        assertTrue(status.dohHealthy)
        assertFalse(status.fallbackActive)
        assertNull(status.lastFailureHost)
        assertNull(status.cooldownUntilMillis)
        assertEquals(0, status.consecutiveFailures)
    }

    @Test
    fun dohModeResolvesThroughDohWithoutTouchingSystemDns() {
        val systemCalls = mutableListOf<String>()
        val dohCalls = mutableListOf<String>()
        val dns = PolicyDns(
            policy = DnsPolicy(mode = DnsMode.DOH, dohEndpoint = "https://dns.example/dns-query"),
            dohDns = Dns { hostname -> dohCalls += hostname; listOf(address("1.2.3.4")) },
            systemDns = Dns { hostname -> systemCalls += hostname; listOf(address("5.6.7.8")) },
            clock = clock,
        )

        assertEquals(listOf(address("1.2.3.4")), dns.lookup("exhentai.org"))
        assertTrue(systemCalls.isEmpty())
        assertEquals(listOf("exhentai.org"), dohCalls)

        val status = dns.status()
        assertEquals(DnsMode.DOH, status.mode)
        assertEquals("https://dns.example/dns-query", status.endpoint)
        assertTrue(status.endpointValid)
        assertTrue(status.dohHealthy)
        assertFalse(status.fallbackActive)
        assertEquals(0, status.consecutiveFailures)
    }

    @Test
    fun dohFailureFallsBackToSystemDnsSkipsDuringCooldownAndRecovers() {
        var dohFails = true
        val dohCalls = mutableListOf<String>()
        val systemCalls = mutableListOf<String>()
        val logs = mutableListOf<String>()
        val dns = PolicyDns(
            policy = DnsPolicy(
                mode = DnsMode.DOH,
                dohEndpoint = "https://dns.example/dns-query",
                dohCooldownMillis = 30_000,
            ),
            dohDns = Dns { hostname ->
                dohCalls += hostname
                if (dohFails) throw UnknownHostException("doh down") else listOf(address("1.2.3.4"))
            },
            systemDns = Dns { hostname -> systemCalls += hostname; listOf(address("5.6.7.8")) },
            clock = clock,
            logSink = { logs += it },
        )

        assertEquals(listOf(address("5.6.7.8")), dns.lookup("exhentai.org"))
        assertEquals(1, dohCalls.size)
        assertEquals(1, systemCalls.size)
        val failed = dns.status()
        assertFalse(failed.dohHealthy)
        assertTrue(failed.fallbackActive)
        assertEquals(1, failed.consecutiveFailures)
        assertEquals("exhentai.org", failed.lastFailureHost)
        assertEquals("UnknownHostException", failed.lastFailureKind)
        assertEquals(clock.nowMillis, failed.lastFailureMillis)
        assertEquals(clock.nowMillis + 30_000, failed.cooldownUntilMillis)
        assertTrue(logs.any { it.contains("doh failed") && it.contains("fallback=system") })

        // During cooldown DoH is skipped and the system DNS keeps answering without waiting.
        assertEquals(listOf(address("5.6.7.8")), dns.lookup("e-hentai.org"))
        assertEquals(1, dohCalls.size)
        assertEquals(2, systemCalls.size)

        // After cooldown DoH is retried and recovers.
        dohFails = false
        clock.advanceBy(30_000)
        assertEquals(listOf(address("1.2.3.4")), dns.lookup("exhentai.org"))
        assertEquals(2, dohCalls.size)
        val recovered = dns.status()
        assertTrue(recovered.dohHealthy)
        assertFalse(recovered.fallbackActive)
        assertEquals(0, recovered.consecutiveFailures)
        assertNull(recovered.cooldownUntilMillis)
        assertTrue(logs.any { it.contains("doh recovered") })
    }

    @Test
    fun emptyDohAnswerIsTreatedAsFailureAndFallsBack() {
        val dns = PolicyDns(
            policy = DnsPolicy(mode = DnsMode.DOH),
            dohDns = Dns { emptyList() },
            systemDns = Dns { listOf(address("5.6.7.8")) },
            clock = clock,
        )
        assertEquals(listOf(address("5.6.7.8")), dns.lookup("exhentai.org"))
        val status = dns.status()
        assertFalse(status.dohHealthy)
        assertTrue(status.fallbackActive)
        assertEquals("UnknownHostException", status.lastFailureKind)
    }

    @Test
    fun noFallbackModeFailsWithoutTouchingSystemDns() {
        val systemCalls = mutableListOf<String>()
        val dohCalls = mutableListOf<String>()
        val dns = PolicyDns(
            policy = DnsPolicy(
                mode = DnsMode.DOH,
                allowSystemFallback = false,
                dohCooldownMillis = 10_000,
            ),
            dohDns = Dns { hostname -> dohCalls += hostname; throw UnknownHostException("doh down") },
            systemDns = Dns { hostname -> systemCalls += hostname; listOf(address("5.6.7.8")) },
            clock = clock,
        )

        assertThrows(UnknownHostException::class.java) { dns.lookup("exhentai.org") }
        val status = dns.status()
        assertFalse(status.dohHealthy)
        assertFalse(status.fallbackActive)
        assertEquals(1, status.consecutiveFailures)
        assertTrue(systemCalls.isEmpty())

        assertThrows(UnknownHostException::class.java) { dns.lookup("e-hentai.org") }
        assertTrue(systemCalls.isEmpty())
        assertEquals(1, dohCalls.size)
    }

    @Test
    fun hostsOverridesResolveBeforeDohAndSystemDns() {
        val dohCalls = mutableListOf<String>()
        val systemCalls = mutableListOf<String>()
        val dns = PolicyDns(
            policy = DnsPolicy(mode = DnsMode.DOH, hostsEnabled = true),
            dohDns = Dns { hostname -> dohCalls += hostname; listOf(address("1.2.3.4")) },
            systemDns = Dns { hostname -> systemCalls += hostname; listOf(address("5.6.7.8")) },
            hosts = mapOf("e-hentai.org" to listOf(address("10.0.0.1"))),
            clock = clock,
        )

        assertEquals(listOf(address("10.0.0.1")), dns.lookup("e-hentai.org"))
        assertTrue(dohCalls.isEmpty())
        assertTrue(systemCalls.isEmpty())
        assertEquals(listOf(address("1.2.3.4")), dns.lookup("exhentai.org"))
    }

    @Test
    fun createWithInvalidEndpointFallsBackToSystemWithoutDoh() {
        val systemCalls = mutableListOf<String>()
        val dns = PolicyDns.create(
            policy = DnsPolicy(mode = DnsMode.DOH, dohEndpoint = "http://insecure.example/dns-query"),
            dohClient = null,
            clock = clock,
            systemDns = Dns { hostname -> systemCalls += hostname; listOf(address("5.6.7.8")) },
        )

        assertEquals(listOf(address("5.6.7.8")), dns.lookup("exhentai.org"))
        assertEquals(1, systemCalls.size)
        val status = dns.status()
        assertFalse(status.endpointValid)
        assertFalse(status.dohHealthy)
        assertTrue(status.fallbackActive)
        assertEquals("http://insecure.example/dns-query", status.endpoint)
    }

    @Test
    fun createAppliesHostsOverridesOnlyWhenEnabledAndWhitelisted() {
        val systemCalls = mutableListOf<String>()
        val system = Dns { hostname -> systemCalls += hostname; listOf(address("5.6.7.8")) }
        val overrides = listOf(
            HostsOverride("e-hentai.org", listOf("10.0.0.1")),
            HostsOverride("evil.com", listOf("6.6.6.6")),
        )

        val enabled = PolicyDns.create(
            policy = DnsPolicy(hostsEnabled = true, hostsOverrides = overrides),
            dohClient = null,
            clock = clock,
            systemDns = system,
        )
        assertEquals(listOf(address("10.0.0.1")), enabled.lookup("e-hentai.org"))
        assertTrue(systemCalls.isEmpty())
        assertEquals(listOf(address("5.6.7.8")), enabled.lookup("evil.com"))
        assertEquals(listOf("evil.com"), systemCalls)

        systemCalls.clear()
        val disabled = PolicyDns.create(
            policy = DnsPolicy(hostsEnabled = false, hostsOverrides = overrides),
            dohClient = null,
            clock = clock,
            systemDns = system,
        )
        assertEquals(listOf(address("5.6.7.8")), disabled.lookup("e-hentai.org"))
        assertEquals(listOf("e-hentai.org"), systemCalls)
    }

    @Test
    fun builtInHostsResolveBeforeDohAndSystemDnsWhenEnabled() {
        val systemCalls = mutableListOf<String>()
        val dns = PolicyDns.create(
            policy = DnsPolicy(mode = DnsMode.DOH, dohEndpoint = "https://dns.example/dns-query", builtInHostsEnabled = true),
            dohClient = null,
            clock = clock,
            systemDns = Dns { hostname -> systemCalls += hostname; listOf(address("5.6.7.8")) },
        )

        val expected = BuiltInHosts.lookup("e-hentai.org")
        assertTrue(expected != null && expected.isNotEmpty())
        assertEquals(expected, dns.lookup("e-hentai.org"))
        assertTrue(systemCalls.isEmpty())

        // Hosts outside the built-in table still use the normal chain.
        assertEquals(listOf(address("5.6.7.8")), dns.lookup("example.org"))
        assertEquals(listOf("example.org"), systemCalls)
    }

    @Test
    fun userHostsOverridesWinOverBuiltInHostsAndBuiltInStaysOffByDefault() {
        val overrides = listOf(HostsOverride("e-hentai.org", listOf("10.0.0.1")))
        val system = Dns { listOf(address("5.6.7.8")) }

        val enabled = PolicyDns.create(
            policy = DnsPolicy(builtInHostsEnabled = true, hostsEnabled = true, hostsOverrides = overrides),
            dohClient = null,
            clock = clock,
            systemDns = system,
        )
        assertEquals(listOf(address("10.0.0.1")), enabled.lookup("e-hentai.org"))
        assertEquals(BuiltInHosts.lookup("exhentai.org"), enabled.lookup("exhentai.org"))

        val disabled = PolicyDns.create(
            policy = DnsPolicy(),
            dohClient = null,
            clock = clock,
            systemDns = system,
        )
        assertEquals(listOf(address("5.6.7.8")), disabled.lookup("e-hentai.org"))
    }

    @Test
    fun validatesDohEndpointParameters() {
        assertEquals(
            DohEndpointValidation.Valid("https://cloudflare-dns.com/dns-query"),
            DohEndpointValidator.validate("https://cloudflare-dns.com/dns-query"),
        )
        assertEquals(
            DohEndpointValidation.Valid("https://dns.google/dns-query"),
            DohEndpointValidator.validate("  https://dns.google/dns-query  "),
        )
        assertEquals(
            DohEndpointValidation.Valid("https://cloudflare-dns.com/dns-query"),
            DohEndpointValidator.validate(DohEndpointValidator.DEFAULT_ENDPOINT),
        )
        assertEquals(DohEndpointValidation.Invalid(DohEndpointError.BLANK), DohEndpointValidator.validate(null))
        assertEquals(DohEndpointValidation.Invalid(DohEndpointError.BLANK), DohEndpointValidator.validate("   "))
        assertEquals(DohEndpointValidation.Invalid(DohEndpointError.MALFORMED), DohEndpointValidator.validate("not a url"))
        assertEquals(
            DohEndpointValidation.Invalid(DohEndpointError.HTTPS_REQUIRED),
            DohEndpointValidator.validate("http://dns.example/dns-query"),
        )
        assertEquals(
            DohEndpointValidation.Invalid(DohEndpointError.CREDENTIALS_NOT_ALLOWED),
            DohEndpointValidator.validate("https://user:pass@dns.example/dns-query"),
        )
        assertEquals(
            DohEndpointValidation.Invalid(DohEndpointError.FRAGMENT_NOT_ALLOWED),
            DohEndpointValidator.validate("https://dns.example/dns-query#frag"),
        )
    }

    @Test
    fun rejectsNegativeCooldown() {
        assertThrows(IllegalArgumentException::class.java) { DnsPolicy(dohCooldownMillis = -1) }
    }
}
