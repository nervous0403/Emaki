package com.emaki.core.network

import com.emaki.core.common.time.Clock
import com.emaki.core.common.time.SystemClock
import java.util.Locale

data class ImageSourceConfig(
    /** Preferred primary source; `null` keeps the site profile's default source. */
    val primary: ImageSource? = null,
    val candidates: List<ImageSource>? = null,
    val failureThreshold: Int = 2,
    val cooldownMillis: Long = 60_000,
) {
    init {
        require(failureThreshold >= 1) { "failureThreshold must be >= 1" }
        require(cooldownMillis >= 0) { "cooldownMillis must be >= 0" }
    }
}

data class ImageSourceHealth(
    val source: ImageSource,
    val consecutiveFailures: Int,
    val unavailableUntilMillis: Long?,
)

data class ImageSourceSnapshot(
    val primary: ImageSource,
    val candidates: List<ImageSource>,
    val active: ImageSource,
    val health: List<ImageSourceHealth>,
)

/** Tracks image source failures, switches to candidates and cools down failing sources. */
class ImageSourcePolicy(
    primary: ImageSource,
    candidates: List<ImageSource> = ImageSource.entries.filter { it != primary },
    private val failureThreshold: Int = 2,
    private val cooldownMillis: Long = 60_000,
    private val clock: Clock = SystemClock,
    private val logSink: (String) -> Unit = {},
) {
    val primary: ImageSource = primary
    private val order: List<ImageSource> = (listOf(primary) + candidates).distinct()
    private val lock = Any()

    private class SourceHealth(
        var consecutiveFailures: Int = 0,
        var unavailableUntilMillis: Long = 0L,
    )

    private val health: Map<ImageSource, SourceHealth> = order.associateWith { SourceHealth() }

    init {
        require(failureThreshold >= 1) { "failureThreshold must be >= 1" }
        require(cooldownMillis >= 0) { "cooldownMillis must be >= 0" }
    }

    fun activeSource(nowMillis: Long = clock.nowEpochMillis()): ImageSource = synchronized(lock) {
        activeLocked(nowMillis)
    }

    /** Records one failure for [source] and returns the next active source. */
    fun onFailure(source: ImageSource): ImageSource = synchronized(lock) {
        val now = clock.nowEpochMillis()
        val state = health[source]
        if (state == null) {
            return activeLocked(now)
        }
        state.consecutiveFailures++
        if (state.consecutiveFailures >= failureThreshold) {
            state.unavailableUntilMillis = now + cooldownMillis
            logSink(
                "[image-source] cooldown source=${source.id} failures=${state.consecutiveFailures} " +
                    "cooldownMs=$cooldownMillis",
            )
        } else {
            logSink("[image-source] failure source=${source.id} failures=${state.consecutiveFailures}/$failureThreshold")
        }
        val next = activeLocked(now)
        if (next != source) {
            logSink("[image-source] switch from=${source.id} to=${next.id} reason=cooldown")
        }
        next
    }

    fun onSuccess(source: ImageSource) {
        synchronized(lock) {
            val state = health[source] ?: return
            val hadFailures = state.consecutiveFailures > 0 || state.unavailableUntilMillis > 0L
            state.consecutiveFailures = 0
            state.unavailableUntilMillis = 0L
            if (hadFailures) logSink("[image-source] recovered source=${source.id}")
        }
    }

    fun isCoolingDown(source: ImageSource, nowMillis: Long = clock.nowEpochMillis()): Boolean =
        synchronized(lock) { isCoolingDownLocked(source, nowMillis) }

    private fun isCoolingDownLocked(source: ImageSource, nowMillis: Long): Boolean =
        (health[source]?.unavailableUntilMillis ?: 0L) > nowMillis

    private fun activeLocked(nowMillis: Long): ImageSource {
        order.firstOrNull { !isCoolingDownLocked(it, nowMillis) }?.let { return it }
        // All sources cooling down: pick the one recovering first so requests never deadlock.
        return order.minByOrNull { health.getValue(it).unavailableUntilMillis } ?: primary
    }

    fun snapshot(nowMillis: Long = clock.nowEpochMillis()): ImageSourceSnapshot = synchronized(lock) {
        ImageSourceSnapshot(
            primary = primary,
            candidates = order.filter { it != primary },
            active = activeLocked(nowMillis),
            health = order.map { source ->
                val state = health.getValue(source)
                ImageSourceHealth(
                    source = source,
                    consecutiveFailures = state.consecutiveFailures,
                    unavailableUntilMillis = state.unavailableUntilMillis.takeIf { it > nowMillis },
                )
            },
        )
    }

    /** Builds an image GET request that always carries a Referer header (Cookie comes from the CookieJar). */
    fun buildRequest(
        url: String,
        referer: String,
        extraHeaders: Map<String, String> = emptyMap(),
    ): HttpRequest {
        require(referer.isNotBlank()) { "referer must not be blank" }
        val headers = LinkedHashMap<String, String>()
        for ((name, value) in extraHeaders) {
            if (!name.equals(REFERER_HEADER, ignoreCase = true)) headers[name] = value
        }
        headers[REFERER_HEADER] = referer
        return HttpRequest(url = url, method = HttpMethod.GET, headers = headers)
    }

    companion object {
        const val REFERER_HEADER = "Referer"

        fun sourceForHost(host: String): ImageSource? {
            val normalized = host.lowercase(Locale.ROOT)
            return when {
                SiteCookiePolicy.matchesDomain(normalized, "ehgt.org") -> ImageSource.EHGT
                SiteCookiePolicy.matchesDomain(normalized, "hath.network") -> ImageSource.HATH
                else -> null
            }
        }
    }
}
