package com.emaki.data.repository

import com.emaki.core.common.result.AppError
import com.emaki.core.common.result.AppResult
import com.emaki.core.parser.ParseResult
import com.emaki.core.testing.FakeNetworkDiagnosticsRepository
import com.emaki.data.FakeClock
import com.emaki.data.remote.toAppError
import com.emaki.data.successOrThrow
import com.emaki.domain.diagnostics.ParseFailureRecorder
import com.emaki.domain.diagnostics.ParseFailureSummary
import com.emaki.domain.network.DnsDiagnostics
import com.emaki.domain.network.HostsDiagnostics
import com.emaki.domain.network.HostsRejectReason
import com.emaki.domain.network.HostsRejectSummary
import com.emaki.domain.network.ImageSourceDiagnostics
import com.emaki.domain.network.ImageSourceHealthSummary
import com.emaki.domain.network.NetworkDiagnostics
import com.emaki.domain.network.NetworkDiagnosticsRepository
import com.emaki.domain.network.NetworkFailureSummary
import com.emaki.domain.network.ProxyDiagnostics
import com.emaki.domain.settings.ImageSourceChoice
import com.emaki.domain.settings.ProxyMode
import com.emaki.domain.settings.SiteChoice
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class DiagnosticsPackageRepositoryImplTest {
    private val clock = FakeClock()

    @Before
    fun setUp() = ParseFailureRecorder.clear()

    @After
    fun tearDown() = ParseFailureRecorder.clear()

    private fun richDiagnostics(): NetworkDiagnostics = NetworkDiagnostics(
        site = SiteChoice.EXHENTAI,
        siteHost = "exhentai.org",
        imageSource = ImageSourceDiagnostics(
            primary = ImageSourceChoice.HATH,
            active = ImageSourceChoice.EHGT,
            health = listOf(
                ImageSourceHealthSummary(ImageSourceChoice.HATH, consecutiveFailures = 2, coolingDown = true),
                ImageSourceHealthSummary(ImageSourceChoice.EHGT, consecutiveFailures = 0, coolingDown = false),
            ),
        ),
        dns = DnsDiagnostics(
            dohEnabled = true,
            endpoint = "https://dns.example/dns-query",
            endpointValid = true,
            dohHealthy = false,
            fallbackActive = true,
            lastFailureHost = "exhentai.org",
            lastFailureKind = "UnknownHostException",
            consecutiveFailures = 2,
        ),
        hosts = HostsDiagnostics(
            enabled = true,
            configuredCount = 2,
            acceptedCount = 1,
            rejected = listOf(HostsRejectSummary("evil.example", HostsRejectReason.HOST_NOT_ALLOWED)),
        ),
        proxy = ProxyDiagnostics(mode = ProxyMode.MANUAL, host = "127.0.0.1", port = 7890),
        rateLimitMaxConcurrent = 4,
        rateLimitCoolingHosts = listOf("hath.example"),
        recentFailures = listOf(
            NetworkFailureSummary(
                timestampMillis = 1_000L,
                client = "site",
                method = "GET",
                host = "exhentai.org",
                statusCode = 503,
                errorType = null,
                durationMillis = 250L,
                attempt = 2,
                maxAttempts = 3,
            ),
        ),
        verboseLogging = true,
    )

    private fun repository(
        diagnostics: NetworkDiagnosticsRepository,
        parseFailures: List<ParseFailureSummary>? = listOf(
            ParseFailureSummary(555L, "gallery", listOf("items", "titles")),
        ),
    ): DiagnosticsPackageRepositoryImpl = DiagnosticsPackageRepositoryImpl(
        diagnosticsRepository = diagnostics,
        clock = clock,
        appVersionName = "1.0.0-rc.3",
        appVersionCode = 1_000_003L,
        buildType = "release",
        sdkInt = 35,
        parseFailures = { parseFailures ?: ParseFailureRecorder.snapshot() },
    )

    private fun allKeys(element: JsonElement): Set<String> = when (element) {
        is JsonObject -> element.keys + element.values.flatMap(::allKeys)
        is JsonArray -> element.flatMap(::allKeys).toSet()
        else -> emptySet()
    }

    private fun JsonObject.string(key: String): String = getValue(key).jsonPrimitive.content
    private fun JsonObject.long(key: String): Long = getValue(key).jsonPrimitive.content.toLong()
    private fun JsonObject.int(key: String): Int = getValue(key).jsonPrimitive.content.toInt()

    @Test
    fun exportEncodesVersionNetworkSnapshotAndParseFailuresWithoutSensitiveKeys() = runBlocking {
        val payload = repository(FakeNetworkDiagnosticsRepository(richDiagnostics()))
            .export()
            .successOrThrow()
        val root = Json.parseToJsonElement(payload).jsonObject

        assertEquals("emaki.diagnostics", root.string("format"))
        assertEquals(1, root.int("version"))
        assertEquals(clock.nowMillis, root.long("generatedAt"))

        val app = root.getValue("app").jsonObject
        assertEquals("1.0.0-rc.3", app.string("versionName"))
        assertEquals(1_000_003L, app.long("versionCode"))
        assertEquals("release", app.string("buildType"))
        assertEquals(35, root.getValue("device").jsonObject.int("sdkInt"))

        val network = root.getValue("network").jsonObject
        assertEquals("EXHENTAI", network.string("site"))
        assertEquals("exhentai.org", network.string("siteHost"))
        assertEquals("HATH", network.getValue("imageSource").jsonObject.string("primary"))
        assertEquals("EHGT", network.getValue("imageSource").jsonObject.string("active"))
        assertEquals(
            2,
            network.getValue("imageSource").jsonObject.getValue("health").jsonArray.size,
        )
        val dns = network.getValue("dns").jsonObject
        assertTrue(dns.getValue("dohEnabled").jsonPrimitive.content.toBoolean())
        assertEquals("https://dns.example/dns-query", dns.string("endpoint"))
        assertEquals("UnknownHostException", dns.string("lastFailureKind"))
        val hosts = network.getValue("hosts").jsonObject
        assertEquals(1, hosts.getValue("rejected").jsonArray.size)
        val proxy = network.getValue("proxy").jsonObject
        assertEquals("MANUAL", proxy.string("mode"))
        assertEquals("127.0.0.1", proxy.string("host"))
        assertEquals(7890, proxy.int("port"))
        assertEquals(4, network.int("rateLimitMaxConcurrent"))
        val failure = network.getValue("recentFailures").jsonArray.single().jsonObject
        assertEquals("site", failure.string("client"))
        assertEquals("exhentai.org", failure.string("host"))
        assertEquals(503, failure.int("statusCode"))
        assertEquals(2, failure.int("attempt"))

        val parseFailure = root.getValue("parseFailures").jsonArray.single().jsonObject
        assertEquals(555L, parseFailure.long("timestampMillis"))
        assertEquals("gallery", parseFailure.string("pageType"))
        assertEquals(
            listOf("items", "titles"),
            parseFailure.getValue("missingFields").jsonArray.map { it.jsonPrimitive.content },
        )
        val redacted = root.getValue("redacted").jsonArray.map { it.jsonPrimitive.content }
        assertTrue(redacted.containsAll(listOf("cookies", "uconfig", "url_tokens", "request_headers", "page_content")))

        val forbiddenKeys = setOf(
            "cookie", "cookies", "ipb_member_id", "ipb_pass_hash", "igneous", "uconfig",
            "authorization", "url", "headers", "html", "body", "token",
        )
        val keys = allKeys(root)
        assertTrue("forbidden keys: ${keys intersect forbiddenKeys}", (keys intersect forbiddenKeys).isEmpty())
        assertFalse(payload.contains("ipb_"))
        assertFalse(payload.contains("pass_hash"))
    }

    @Test
    fun exportFailsWithStorageErrorWhenDiagnosticsFlowFails() = runBlocking {
        val failing = object : NetworkDiagnosticsRepository {
            override val diagnostics: Flow<NetworkDiagnostics> = flow { error("snapshot unavailable") }
            override suspend fun refresh() = Unit
        }
        val result = repository(failing).export()
        val error = (result as AppResult.Failure).error
        assertTrue(error is AppError.Storage)
    }

    @Test
    fun parserFailuresRecordMissingFieldsForTheDiagnosticsPackage() = runBlocking {
        val error = ParseResult.Failure(pageType = "gallery_detail", missingFields = listOf("title"))
            .toAppError()
        assertTrue(error is AppError.Parse)
        val entry = ParseFailureRecorder.snapshot().single()
        assertEquals("gallery_detail", entry.pageType)
        assertEquals(listOf("title"), entry.missingFields)

        val payload = repository(FakeNetworkDiagnosticsRepository(), parseFailures = null)
            .export().successOrThrow()
        assertEquals(
            "gallery_detail",
            Json.parseToJsonElement(payload)
                .jsonObject.getValue("parseFailures").jsonArray.single().jsonObject.string("pageType"),
        )
    }
}
