package com.emaki.core.network

import com.emaki.core.common.time.Clock
import okhttp3.Cookie
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey

internal class JvmAesGcmCipher : CookieCipher {
    private val key: SecretKey = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()

    override fun encrypt(plaintext: ByteArray): ByteArray = AesGcmCodec.encrypt(key, plaintext)

    override fun decrypt(ciphertext: ByteArray): ByteArray = AesGcmCodec.decrypt(key, ciphertext)
}

internal class FakeClock(var nowMillis: Long = 1_700_000_000_000L) : Clock {
    override fun nowEpochMillis(): Long = nowMillis

    fun advanceBy(millis: Long) {
        nowMillis += millis
    }
}

internal fun mockFriendlyPolicy(): SiteCookiePolicy = SiteCookiePolicy.Default.copy(
    allowedDomains = SiteCookiePolicy.DEFAULT_ALLOWED_DOMAINS + setOf("127.0.0.1", "localhost"),
)

internal fun testCookie(
    name: String,
    value: String,
    domain: String = "e-hentai.org",
    path: String = "/",
    expiresAt: Long? = null,
    secure: Boolean = false,
    httpOnly: Boolean = false,
    hostOnly: Boolean = false,
): Cookie {
    val builder = Cookie.Builder()
        .name(name)
        .value(value)
        .path(path)
    if (hostOnly) builder.hostOnlyDomain(domain) else builder.domain(domain)
    if (expiresAt != null) builder.expiresAt(expiresAt)
    if (secure) builder.secure()
    if (httpOnly) builder.httpOnly()
    return builder.build()
}
