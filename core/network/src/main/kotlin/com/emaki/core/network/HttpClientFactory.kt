package com.emaki.core.network

import com.emaki.core.common.time.Clock
import com.emaki.core.common.time.SystemClock
import kotlinx.coroutines.delay
import okhttp3.ConnectionPool
import okhttp3.CookieJar
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.net.Proxy
import java.security.KeyStore
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLSocketFactory
import javax.net.ssl.TrustManager
import javax.net.ssl.TrustManagerFactory
import javax.net.ssl.X509TrustManager
import kotlin.random.Random

/**
 * Builds the three OkHttp-backed client roles (site pages, images, DoH) from [NetworkConfig].
 * Each role gets its own timeouts, connection pool, redirect policy and default headers.
 * Site and image clients share [cookieJar], the per-host [rateLimiter] and [dns] policy;
 * the DoH client never carries site cookies and resolves through the system DNS.
 */
class HttpClientFactory(
    private val config: NetworkConfig = NetworkConfig(),
    private val clock: Clock = SystemClock,
    private val logSink: NetworkLogSink = NetworkLogSink.NoOp,
    private val random: Random = Random.Default,
    private val delayBeforeRetry: suspend (Long) -> Unit = { millis -> delay(millis) },
    private val cookieJar: CookieJar = CookieJar.NO_COOKIES,
) {
    val diagnostics: RequestDiagnostics = RequestDiagnostics(config.diagnosticCapacity)

    val rateLimiter: HostRateLimiter = HostRateLimiter(
        config = config.rateLimit,
        clock = clock,
        logSink = { line -> logSink.log(line) },
    )

    val dns: PolicyDns = PolicyDns.create(
        policy = config.dnsPolicy,
        dohClient = if (config.dnsPolicy.mode == DnsMode.DOH) createDohClient() else null,
        clock = clock,
        logSink = { line -> logSink.log(line) },
    )

    fun createSiteClient(): HttpClient = createClient(SITE_CLIENT, config.site, cookieJar)

    fun createImageClient(): HttpClient = createClient(IMAGE_CLIENT, config.image, cookieJar)

    /** Image client that follows 3xx responses (used for the site's `fullimg` original redirect). */
    fun createImageRedirectClient(): HttpClient = createClient(
        IMAGE_REDIRECT_CLIENT,
        config.image.copy(followRedirects = true, followSslRedirects = true),
        cookieJar,
    )

    /**
     * Site client for streamed archive file downloads: inherits cookies, DNS/proxy/rate-limit and
     * redirects, but allows long transfers (no 30s whole-call timeout) and longer read timeouts.
     */
    fun createSiteDownloadClient(): HttpClient = createClient(
        SITE_DOWNLOAD_CLIENT,
        config.site.copy(
            timeouts = HttpTimeouts(
                connectMillis = maxOf(config.site.timeouts.connectMillis, SITE_DOWNLOAD_CONNECT_MILLIS),
                readMillis = maxOf(config.site.timeouts.readMillis, SITE_DOWNLOAD_READ_MILLIS),
                writeMillis = maxOf(config.site.timeouts.writeMillis, SITE_DOWNLOAD_WRITE_MILLIS),
                callMillis = maxOf(config.site.timeouts.callMillis, SITE_DOWNLOAD_CALL_MILLIS),
            ),
            followRedirects = true,
            followSslRedirects = true,
        ),
        cookieJar,
    )

    /** Raw client for `okhttp-dnsoverhttps` (E1-03); not intended for page or image requests. */
    fun createDohClient(): OkHttpClient = buildOkHttpClient(config.doh, CookieJar.NO_COOKIES, usePolicyDns = false)

    fun createSiteNetworkPolicy(
        profile: SiteProfile = SiteProfile.of(Site.EHENTAI),
        imageConfig: ImageSourceConfig = ImageSourceConfig(),
    ): SiteNetworkPolicy {
        val primary = imageConfig.primary ?: profile.defaultImageSource
        val candidates = imageConfig.candidates ?: ImageSource.entries.filter { it != primary }
        val imageSources = ImageSourcePolicy(
            primary = primary,
            candidates = candidates,
            failureThreshold = imageConfig.failureThreshold,
            cooldownMillis = imageConfig.cooldownMillis,
            clock = clock,
            logSink = { line -> logSink.log(line) },
        )
        return SiteNetworkPolicy(
            profile = profile,
            imageSources = imageSources,
            dns = dns,
            rateLimiter = rateLimiter,
            requestDiagnostics = diagnostics,
            verboseLogging = config.verboseLogging,
        )
    }

    private val sniBypassTls: SniBypassTls by lazy { createSniBypassTls() }

    private fun createClient(name: String, profile: HttpClientProfile, cookieJar: CookieJar): HttpClient = HttpClient(
        okHttpClient = buildOkHttpClient(profile, cookieJar, usePolicyDns = true),
        clientName = name,
        retryPolicy = config.retry,
        rateLimiter = rateLimiter,
        diagnostics = diagnostics,
        clock = clock,
        random = random,
        delayBeforeRetry = delayBeforeRetry,
    )

    private fun buildOkHttpClient(
        profile: HttpClientProfile,
        cookieJar: CookieJar,
        usePolicyDns: Boolean,
    ): OkHttpClient {
        val builder = OkHttpClient.Builder()
            .connectTimeout(profile.timeouts.connectMillis, TimeUnit.MILLISECONDS)
            .readTimeout(profile.timeouts.readMillis, TimeUnit.MILLISECONDS)
            .writeTimeout(profile.timeouts.writeMillis, TimeUnit.MILLISECONDS)
            .callTimeout(profile.timeouts.callMillis, TimeUnit.MILLISECONDS)
            .connectionPool(
                ConnectionPool(profile.maxIdleConnections, profile.keepAliveMinutes, TimeUnit.MINUTES),
            )
            .followRedirects(profile.followRedirects)
            .followSslRedirects(profile.followSslRedirects)
            .retryOnConnectionFailure(profile.retryOnConnectionFailure)
            .cookieJar(cookieJar)
            .eventListener(config.eventListener)
            .addInterceptor(DefaultHeadersInterceptor(profile.defaultHeaders))
            .addNetworkInterceptor(RedactingNetworkLogInterceptor(config.verboseLogging, logSink))
        when (val proxy = config.proxy) {
            ProxyConfig.System -> Unit
            ProxyConfig.Direct -> builder.proxy(Proxy.NO_PROXY)
            is ProxyConfig.Manual -> builder.proxy(proxy.toProxy())
        }
        if (usePolicyDns) {
            builder.dns(dns)
            if (config.dnsPolicy.builtInHostsEnabled && config.proxy !is ProxyConfig.Manual) {
                builder.sslSocketFactory(sniBypassTls.socketFactory, sniBypassTls.trustManager)
            }
        }
        return builder.build()
    }

    private fun createSniBypassTls(): SniBypassTls {
        val trustManagerFactory = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm())
        trustManagerFactory.init(null as KeyStore?)
        val trustManager = trustManagerFactory.trustManagers.filterIsInstance<X509TrustManager>().firstOrNull()
            ?: error("No X509TrustManager available")
        val sslContext = SSLContext.getInstance("TLS")
        sslContext.init(null, arrayOf<TrustManager>(trustManager), null)
        return SniBypassTls(
            socketFactory = SniBypassSocketFactory(sslContext.socketFactory) { host ->
                BuiltInHosts.shouldBypassSni(host)
            },
            trustManager = trustManager,
        )
    }

    private class SniBypassTls(
        val socketFactory: SSLSocketFactory,
        val trustManager: X509TrustManager,
    )

    private companion object {
        const val SITE_CLIENT = "site"
        const val IMAGE_CLIENT = "image"
        const val IMAGE_REDIRECT_CLIENT = "image_redirect"
        const val SITE_DOWNLOAD_CLIENT = "site_download"
        const val SITE_DOWNLOAD_CONNECT_MILLIS = 10_000L
        const val SITE_DOWNLOAD_READ_MILLIS = 60_000L
        const val SITE_DOWNLOAD_WRITE_MILLIS = 60_000L
        const val SITE_DOWNLOAD_CALL_MILLIS = 60L * 60L * 1000L
    }
}

private class DefaultHeadersInterceptor(
    private val headers: Map<String, String>,
) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        if (headers.isEmpty()) return chain.proceed(request)
        val builder: Request.Builder = request.newBuilder()
        for ((name, value) in headers) {
            if (request.header(name) == null) builder.header(name, value)
        }
        return chain.proceed(builder.build())
    }
}
