package com.emaki.core.network

import okhttp3.Cookie
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class CookieStoreTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    private val clock = FakeClock()
    private val cipher = JvmAesGcmCipher()

    private fun cookieFile() = File(tempFolder.root, "cookies.bin")

    private fun newStore(
        policy: SiteCookiePolicy = SiteCookiePolicy.Default,
        storeCipher: CookieCipher = cipher,
    ) = CookieStore(cookieFile(), storeCipher, clock, policy)

    private fun future(offsetMillis: Long = 60_000) = clock.nowMillis + offsetMillis

    @Test
    fun saveAndLoadMatchDomainPathAndSecureFlags() {
        val store = newStore()
        assertTrue(store.save(testCookie("ipb_member_id", "1", expiresAt = future())))
        assertTrue(store.save(testCookie("path_cookie", "p", path = "/g", expiresAt = future())))
        assertTrue(
            store.save(
                testCookie("host_cookie", "h", domain = "forums.e-hentai.org", hostOnly = true, expiresAt = future()),
            ),
        )
        assertTrue(store.save(testCookie("secure_cookie", "s", secure = true, expiresAt = future())))

        val eCookies = store.loadForRequest("https://e-hentai.org/g/1".toHttpUrl())
        val eNames = eCookies.map { it.name }
        assertTrue(eNames.containsAll(listOf("ipb_member_id", "path_cookie", "secure_cookie")))
        assertFalse("host-only cookie must not leak to other hosts", eNames.contains("host_cookie"))
        assertTrue("longer path must be listed first", eNames.indexOf("path_cookie") < eNames.indexOf("ipb_member_id"))

        val httpCookies = store.loadForRequest("http://e-hentai.org/g/1".toHttpUrl()).map { it.name }
        assertFalse("secure cookie must not be sent over http", httpCookies.contains("secure_cookie"))

        val forumsCookies = store.loadForRequest("https://forums.e-hentai.org/".toHttpUrl()).map { it.name }
        assertTrue("domain cookie must reach subdomains", forumsCookies.contains("ipb_member_id"))
        assertTrue(forumsCookies.contains("host_cookie"))

        assertTrue(store.loadForRequest("https://exhentai.org/".toHttpUrl()).isEmpty())
        assertTrue(store.loadForRequest("https://not-e-hentai.org/".toHttpUrl()).isEmpty())
    }

    @Test
    fun expiredCookiesAreHiddenAndExpiredSetCookieDeletes() {
        val store = newStore()
        val url = "https://e-hentai.org/".toHttpUrl()
        store.save(testCookie("expiring", "v", expiresAt = future(10_000)))
        assertEquals(listOf("expiring"), store.loadForRequest(url).map { it.name })

        clock.advanceBy(10_001)
        assertTrue(store.loadForRequest(url).isEmpty())
        assertTrue(store.all().isEmpty())
        assertTrue(newStore().loadForRequest(url).isEmpty())

        store.save(testCookie("revoked", "v", expiresAt = future()))
        store.saveFromResponse(url, listOf(testCookie("revoked", "gone", expiresAt = clock.nowMillis - 1)))
        assertTrue(store.loadForRequest(url).none { it.name == "revoked" })
    }

    @Test
    fun sessionCookiesStayInMemoryOnly() {
        val store = newStore()
        assertTrue(store.save(testCookie("session_only", "v")))
        assertTrue(store.save(testCookie("persistent", "p", expiresAt = future())))
        assertEquals(setOf("session_only", "persistent"), store.all().map { it.name }.toSet())
        assertEquals(setOf("session_only", "persistent"), store.loadForRequest("https://e-hentai.org/".toHttpUrl()).map { it.name }.toSet())

        val reloaded = newStore()
        assertEquals(listOf("persistent"), reloaded.loadForRequest("https://e-hentai.org/".toHttpUrl()).map { it.name })
    }

    @Test
    fun encryptedFileDoesNotContainPlaintextKeywords() {
        val store = newStore()
        store.save(testCookie("ipb_member_id", "super-secret-member", expiresAt = future()))
        store.save(testCookie("ipb_pass_hash", "super-secret-hash", expiresAt = future()))

        val file = cookieFile()
        assertTrue(file.exists() && file.length() > 0)
        val bytes = file.readBytes()
        val raw = bytes.toString(Charsets.ISO_8859_1)
        assertFalse(raw.contains("ipb_member_id"))
        assertFalse(raw.contains("super-secret"))
        assertFalse(raw.contains("e-hentai.org"))
        assertEquals(1, bytes[0].toInt())
    }

    @Test
    fun persistentCookieAttributesRoundTripAcrossInstances() {
        val expiresAt = clock.nowMillis + 3_600_000
        val cookie = Cookie.Builder()
            .name("ipb_member_id")
            .value("42")
            .domain("exhentai.org")
            .path("/g")
            .expiresAt(expiresAt)
            .secure()
            .httpOnly()
            .build()

        val store = newStore()
        assertTrue(store.save(cookie))
        val loaded = newStore().loadForRequest("https://exhentai.org/g/1".toHttpUrl()).single()
        assertEquals(cookie, loaded)
    }

    @Test
    fun rejectsNonWhitelistedDomains() {
        val store = newStore()
        assertFalse(store.save(testCookie("evil", "1", domain = "evil.com", expiresAt = future())))
        assertTrue(store.all().isEmpty())
        assertFalse(cookieFile().exists())
        assertTrue(store.loadForRequest("https://evil.com/".toHttpUrl()).isEmpty())

        val eUrl = "https://e-hentai.org/".toHttpUrl()
        store.saveFromResponse(eUrl, listOf(testCookie("evil", "1", domain = "evil.com", expiresAt = future())))
        assertTrue(store.all().isEmpty())
        assertFalse(cookieFile().exists())
    }

    @Test
    fun replaceAllSwapsWhitelistedSubsetAndPersists() {
        val store = newStore()
        store.save(testCookie("old_a", "a", expiresAt = future()))
        store.save(testCookie("old_b", "b", expiresAt = future()))
        store.replaceAll(
            listOf(
                testCookie("new", "n", expiresAt = future()),
                testCookie("bad", "x", domain = "evil.com", expiresAt = future()),
            ),
        )
        assertEquals(listOf("new"), store.all().map { it.name })
        assertEquals(listOf("new"), newStore().all().map { it.name })
    }

    @Test
    fun clearAndSignOutDeleteFileAndMemory() {
        val store = newStore()
        store.save(testCookie("ipb_member_id", "1", expiresAt = future()))
        assertTrue(cookieFile().exists())
        store.signOut()
        assertTrue(store.all().isEmpty())
        assertFalse(cookieFile().exists())
        assertTrue(newStore().all().isEmpty())
    }

    @Test
    fun identityCookieLifecycle() {
        val store = newStore()
        val eUrl = "https://e-hentai.org/".toHttpUrl()
        val exUrl = "https://exhentai.org/".toHttpUrl()
        assertFalse(store.hasIdentityCookies(eUrl))

        val saved = store.saveIdentityCookies("42", "hash-value", "igneous-value")
        assertEquals(9, saved.size)
        assertTrue(saved.all { it.persistent })
        assertTrue(store.hasIdentityCookies(eUrl))
        assertTrue(store.hasIdentityCookies(exUrl))
        assertTrue(store.hasIdentityCookies("https://forums.e-hentai.org/".toHttpUrl()))
        assertEquals("igneous-value", store.cookieValue(exUrl, SiteCookieNames.IGNEOUS))

        val replaced = store.saveIdentityCookies("43", "hash-two", null)
        assertEquals(6, replaced.size)
        val exCookies = store.loadForRequest(exUrl)
        assertEquals("43", exCookies.first { it.name == SiteCookieNames.IPB_MEMBER_ID }.value)
        assertTrue(exCookies.none { it.name == SiteCookieNames.IGNEOUS })

        val reloaded = newStore()
        assertTrue(reloaded.hasIdentityCookies(eUrl))
        assertEquals("43", reloaded.cookieValue(eUrl, SiteCookieNames.IPB_MEMBER_ID))
    }

    @Test
    fun removeDropsCookieAndPersists() {
        val store = newStore()
        val url = "https://e-hentai.org/".toHttpUrl()
        store.save(testCookie("a", "1", expiresAt = future()))
        store.save(testCookie("b", "2", expiresAt = future()))
        assertTrue(store.remove("a", "e-hentai.org"))
        assertFalse(store.remove("missing", "e-hentai.org"))
        assertEquals(listOf("b"), store.loadForRequest(url).map { it.name })
        assertEquals(listOf("b"), newStore().loadForRequest(url).map { it.name })
    }

    @Test
    fun persistenceFailureThrowsAndNeverWritesPlaintext() {
        val failingCipher = object : CookieCipher {
            override fun encrypt(plaintext: ByteArray): ByteArray =
                throw CookieStorageException("keystore unavailable")

            override fun decrypt(ciphertext: ByteArray): ByteArray =
                throw CookieStorageException("keystore unavailable")
        }
        val store = newStore(storeCipher = failingCipher)
        val error = assertThrows(CookieStorageException::class.java) {
            store.save(testCookie("ipb_member_id", "secret", expiresAt = future()))
        }
        assertTrue(error.message!!.contains("keystore unavailable"))
        assertTrue("failed save must restore memory state", store.all().isEmpty())
        assertFalse(cookieFile().exists())

        // CookieJar path keeps the in-memory cookie and surfaces the failure instead of writing plaintext.
        store.saveFromResponse(
            "https://e-hentai.org/".toHttpUrl(),
            listOf(testCookie("jar_cookie", "v", expiresAt = future())),
        )
        assertEquals(listOf("jar_cookie"), store.all().map { it.name })
        assertNotNull(store.lastStorageError)
        assertFalse(cookieFile().exists())
    }

    @Test
    fun corruptedEncryptedFileFailsWithStorageException() {
        val store = newStore()
        store.save(testCookie("ipb_member_id", "secret", expiresAt = future()))
        val file = cookieFile()
        val tampered = file.readBytes()
        tampered[tampered.size - 1] = (tampered[tampered.size - 1].toInt() xor 0xFF).toByte()
        file.writeBytes(tampered)
        assertThrows(CookieStorageException::class.java) { newStore() }

        file.writeBytes("plaintext-cookie-file".toByteArray())
        assertThrows(CookieStorageException::class.java) { newStore() }
    }

    @Test
    fun lastStorageErrorClearsAfterSuccessfulPersist() {
        var fail = true
        val flakyCipher = object : CookieCipher {
            private val delegate = JvmAesGcmCipher()
            override fun encrypt(plaintext: ByteArray): ByteArray =
                if (fail) throw CookieStorageException("temporary failure") else delegate.encrypt(plaintext)

            override fun decrypt(ciphertext: ByteArray): ByteArray = delegate.decrypt(ciphertext)
        }
        val store = newStore(storeCipher = flakyCipher)
        val url = "https://e-hentai.org/".toHttpUrl()
        store.saveFromResponse(url, listOf(testCookie("a", "1", expiresAt = future())))
        assertNotNull(store.lastStorageError)
        fail = false
        store.saveFromResponse(url, listOf(testCookie("b", "2", expiresAt = future())))
        assertNull(store.lastStorageError)
        assertTrue(cookieFile().exists())
        assertEquals(listOf("a", "b"), newStore(storeCipher = flakyCipher).all().map { it.name }.sorted())
    }
}
