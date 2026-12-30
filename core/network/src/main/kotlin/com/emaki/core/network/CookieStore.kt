package com.emaki.core.network

import com.emaki.core.common.time.Clock
import com.emaki.core.common.time.SystemClock
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl
import java.io.File
import java.io.IOException
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.Locale

/**
 * OkHttp [CookieJar] with domain/path/expiry matching and AES-GCM encrypted
 * persistence. Session cookies stay in memory only; persistent cookies are
 * written atomically to [file]. Persistence failures never fall back to
 * plaintext: explicit mutations throw [CookieStorageException] and restore the
 * previous in-memory state, while [saveFromResponse] keeps the in-memory cookie
 * and exposes the failure via [lastStorageError].
 */
class CookieStore(
    private val file: File,
    private val cipher: CookieCipher,
    private val clock: Clock = SystemClock,
    val policy: SiteCookiePolicy = SiteCookiePolicy.Default,
) : CookieJar {
    private val lock = Any()
    private val cookies = LinkedHashMap<CookieKey, Cookie>()

    @Volatile
    var lastStorageError: CookieStorageException? = null
        private set

    init {
        loadFromDisk()
    }

    override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
        if (cookies.isEmpty()) return
        synchronized(lock) {
            var changed = false
            for (cookie in cookies) {
                if (!policy.isAllowedHost(cookie.domain)) continue
                if (applyCookieLocked(cookie)) changed = true
            }
            if (changed) {
                try {
                    persistLocked()
                    lastStorageError = null
                } catch (e: CookieStorageException) {
                    lastStorageError = e
                }
            }
        }
    }

    override fun loadForRequest(url: HttpUrl): List<Cookie> {
        if (!policy.isAllowedHost(url.host)) return emptyList()
        val now = clock.nowEpochMillis()
        synchronized(lock) {
            return matchingLocked(url, now)
        }
    }

    /** Saves [cookie] unless its domain is outside the site whitelist (returns false). */
    fun save(cookie: Cookie): Boolean {
        if (!policy.isAllowedHost(cookie.domain)) return false
        synchronized(lock) {
            val backup = LinkedHashMap(cookies)
            applyCookieLocked(cookie)
            try {
                persistLocked()
                lastStorageError = null
            } catch (e: CookieStorageException) {
                restoreLocked(backup)
                throw e
            }
            return true
        }
    }

    /** Saves all whitelisted cookies and returns the accepted count. */
    fun saveAll(cookies: Iterable<Cookie>): Int {
        val accepted = cookies.filter { policy.isAllowedHost(it.domain) }
        if (accepted.isEmpty()) return 0
        synchronized(lock) {
            val backup = LinkedHashMap(this.cookies)
            accepted.forEach { applyCookieLocked(it) }
            try {
                persistLocked()
                lastStorageError = null
            } catch (e: CookieStorageException) {
                restoreLocked(backup)
                throw e
            }
            return accepted.size
        }
    }

    /** Replaces the whole store with the whitelisted subset of [cookies]. */
    fun replaceAll(cookies: Iterable<Cookie>) {
        val accepted = cookies.filter { policy.isAllowedHost(it.domain) }
        synchronized(lock) {
            val backup = LinkedHashMap(this.cookies)
            this.cookies.clear()
            accepted.forEach { applyCookieLocked(it) }
            try {
                persistLocked()
                lastStorageError = null
            } catch (e: CookieStorageException) {
                restoreLocked(backup)
                throw e
            }
        }
    }

    /** Non-expired cookies matching [url] (domain, path, secure), longest path first. */
    fun cookies(url: HttpUrl): List<Cookie> = loadForRequest(url)

    fun cookie(url: HttpUrl, name: String): Cookie? = loadForRequest(url).firstOrNull { it.name == name }

    fun cookieValue(url: HttpUrl, name: String): String? = cookie(url, name)?.value

    /** Snapshot of all non-expired cookies currently held in memory. */
    fun all(): List<Cookie> {
        val now = clock.nowEpochMillis()
        synchronized(lock) {
            return cookies.values
                .filter { it.expiresAt > now }
                .sortedWith(compareBy<Cookie>({ it.domain }, { it.name }, { it.path }))
        }
    }

    fun hasIdentityCookies(url: HttpUrl): Boolean {
        val matching = loadForRequest(url)
        return matching.any { it.name == SiteCookieNames.IPB_MEMBER_ID } &&
            matching.any { it.name == SiteCookieNames.IPB_PASS_HASH }
    }

    /**
     * Replaces identity cookies (`ipb_member_id`, `ipb_pass_hash`, optional
     * `igneous`) for every configured identity domain as long-lived cookies.
     */
    fun saveIdentityCookies(memberId: String, passHash: String, igneous: String?): List<Cookie> {
        val now = clock.nowEpochMillis()
        val newCookies = buildList {
            for (domain in policy.identityDomains) {
                add(identityCookie(SiteCookieNames.IPB_MEMBER_ID, memberId, domain))
                add(identityCookie(SiteCookieNames.IPB_PASS_HASH, passHash, domain))
                if (!igneous.isNullOrBlank()) {
                    add(identityCookie(SiteCookieNames.IGNEOUS, igneous, domain))
                }
            }
        }
        synchronized(lock) {
            val backup = LinkedHashMap(cookies)
            val identityKeys = cookies.keys.filter { key ->
                key.name in IDENTITY_NAMES &&
                    policy.identityDomains.any { SiteCookiePolicy.matchesDomain(key.domain, it) }
            }
            identityKeys.forEach { cookies.remove(it) }
            newCookies.forEach { applyCookieLocked(it, now) }
            try {
                persistLocked()
                lastStorageError = null
            } catch (e: CookieStorageException) {
                restoreLocked(backup)
                throw e
            }
        }
        return newCookies
    }

    fun remove(name: String, domain: String, path: String = "/"): Boolean {
        val normalizedDomain = domain.lowercase(Locale.ROOT).removePrefix(".")
        synchronized(lock) {
            val key = CookieKey(name, normalizedDomain, path)
            if (!cookies.containsKey(key)) return false
            val backup = LinkedHashMap(cookies)
            cookies.remove(key)
            try {
                persistLocked()
                lastStorageError = null
            } catch (e: CookieStorageException) {
                restoreLocked(backup)
                throw e
            }
            return true
        }
    }

    fun clear() {
        synchronized(lock) {
            cookies.clear()
            deleteFileLocked()
            lastStorageError = null
        }
    }

    fun signOut() = clear()

    private fun applyCookieLocked(cookie: Cookie, nowMillis: Long = clock.nowEpochMillis()): Boolean {
        val key = CookieKey(cookie.name, cookie.domain.lowercase(Locale.ROOT), cookie.path)
        if (cookie.expiresAt <= nowMillis) {
            // An expired Set-Cookie deletes the stored cookie.
            return cookies.remove(key) != null
        }
        val existing = cookies[key]
        if (existing == cookie) return false
        cookies[key] = cookie
        return true
    }

    private fun matchingLocked(url: HttpUrl, nowMillis: Long): List<Cookie> =
        cookies.values
            .filter { it.expiresAt > nowMillis && it.matches(url) }
            .sortedWith(compareByDescending<Cookie> { it.path.length }.thenBy { it.name })

    private fun restoreLocked(backup: Map<CookieKey, Cookie>) {
        cookies.clear()
        cookies.putAll(backup)
    }

    private fun persistLocked() {
        val now = clock.nowEpochMillis()
        val persistent = cookies.values.filter { it.persistent && it.expiresAt > now }
        if (persistent.isEmpty()) {
            deleteFileLocked()
            return
        }
        val json = JSON.encodeToString(
            ListSerializer(CookieRecord.serializer()),
            persistent.map { CookieRecord.fromCookie(it) },
        )
        val encrypted = try {
            cipher.encrypt(json.toByteArray(Charsets.UTF_8))
        } catch (e: CookieStorageException) {
            throw e
        } catch (e: Exception) {
            throw CookieStorageException("Failed to encrypt cookie store", e)
        }
        writeFileAtomically(encrypted)
    }

    private fun writeFileAtomically(bytes: ByteArray) {
        try {
            file.parentFile?.mkdirs()
            val temp = File(file.parentFile, "${file.name}.tmp")
            temp.writeBytes(bytes)
            try {
                Files.move(
                    temp.toPath(),
                    file.toPath(),
                    StandardCopyOption.REPLACE_EXISTING,
                    StandardCopyOption.ATOMIC_MOVE,
                )
            } catch (e: AtomicMoveNotSupportedException) {
                Files.move(temp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING)
            }
        } catch (e: IOException) {
            throw CookieStorageException("Failed to write encrypted cookie store", e)
        }
    }

    private fun deleteFileLocked() {
        try {
            if (file.exists() && !file.delete()) {
                throw CookieStorageException("Failed to delete cookie store")
            }
            val temp = File(file.parentFile, "${file.name}.tmp")
            if (temp.exists()) temp.delete()
        } catch (e: SecurityException) {
            throw CookieStorageException("Failed to delete cookie store", e)
        }
    }

    private fun loadFromDisk() {
        if (!file.exists() || file.length() == 0L) return
        val encrypted = try {
            file.readBytes()
        } catch (e: IOException) {
            throw CookieStorageException("Failed to read cookie store", e)
        }
        val payload = try {
            cipher.decrypt(encrypted)
        } catch (e: CookieStorageException) {
            throw e
        } catch (e: Exception) {
            throw CookieStorageException("Failed to decrypt cookie store", e)
        }
        val records = try {
            JSON.decodeFromString(ListSerializer(CookieRecord.serializer()), payload.toString(Charsets.UTF_8))
        } catch (e: Exception) {
            throw CookieStorageException("Failed to decode cookie store", e)
        }
        val now = clock.nowEpochMillis()
        for (record in records) {
            val cookie = try {
                record.toCookie()
            } catch (e: IllegalArgumentException) {
                continue
            }
            if (cookie.expiresAt > now && policy.isAllowedHost(cookie.domain)) {
                cookies[CookieKey(cookie.name, cookie.domain.lowercase(Locale.ROOT), cookie.path)] = cookie
            }
        }
    }

    private data class CookieKey(val name: String, val domain: String, val path: String)

    @Serializable
    private data class CookieRecord(
        val name: String,
        val value: String,
        val domain: String,
        val path: String,
        val expiresAt: Long,
        val secure: Boolean,
        val httpOnly: Boolean,
        val hostOnly: Boolean,
        val persistent: Boolean,
        val sameSite: String? = null,
    ) {
        fun toCookie(): Cookie {
            val builder = Cookie.Builder()
                .name(name)
                .value(value)
                .path(path)
                .apply { if (hostOnly) hostOnlyDomain(domain) else domain(domain) }
                .apply { if (secure) secure() }
                .apply { if (httpOnly) httpOnly() }
                .apply { if (persistent) expiresAt(expiresAt) }
                .apply { if (sameSite != null) sameSite(sameSite) }
            return builder.build()
        }

        companion object {
            fun fromCookie(cookie: Cookie): CookieRecord = CookieRecord(
                name = cookie.name,
                value = cookie.value,
                domain = cookie.domain,
                path = cookie.path,
                expiresAt = cookie.expiresAt,
                secure = cookie.secure,
                httpOnly = cookie.httpOnly,
                hostOnly = cookie.hostOnly,
                persistent = cookie.persistent,
                sameSite = cookie.sameSite,
            )
        }
    }

    private companion object {
        val JSON = Json { ignoreUnknownKeys = true }

        val IDENTITY_NAMES = setOf(
            SiteCookieNames.IPB_MEMBER_ID,
            SiteCookieNames.IPB_PASS_HASH,
            SiteCookieNames.IGNEOUS,
        )

        fun identityCookie(name: String, value: String, domain: String): Cookie =
            Cookie.Builder()
                .name(name)
                .value(value)
                .domain(domain)
                .path("/")
                .expiresAt(Long.MAX_VALUE)
                .build()
    }
}
