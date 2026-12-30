package com.emaki.core.network

import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class UConfigStoreTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    private val clock = FakeClock()
    private val cipher = JvmAesGcmCipher()

    private fun cookieFile() = File(tempFolder.root, "cookies.bin")

    private fun newCookieStore() = CookieStore(cookieFile(), cipher, clock, SiteCookiePolicy.Default)

    private val eUrl = "https://e-hentai.org/".toHttpUrl()
    private val exUrl = "https://exhentai.org/".toHttpUrl()

    @Test
    fun parseAndSerializeRoundTripPreservesOrderUnknownKeysAndUnderscores() {
        val raw = "uh_1-xr_2-rx_0-ry_0-tl_r-dm_l-cats_1024-xl_-hp_10.0.0.1%3A8080-hk_abc_123-unknown_keep"
        val config = UConfig.parse(raw)

        assertEquals("1", config[UConfigKey.LOAD_FROM_HAH])
        assertEquals("2", config[UConfigKey.IMAGE_SIZE])
        assertEquals("l", config[UConfigKey.LAYOUT_MODE])
        assertEquals("", config[UConfigKey.EXCLUDED_LANGUAGES])
        assertEquals("10.0.0.1%3A8080", config[UConfigKey.HAH_CLIENT_IP_PORT])
        assertEquals("abc_123", config[UConfigKey.HAH_CLIENT_PASSKEY])
        assertEquals("keep", config.get("unknown"))
        assertEquals(raw, config.serialize())
        assertEquals(config, UConfig.parse(config.serialize()))
        assertEquals(
            listOf("uh", "xr", "rx", "ry", "tl", "dm", "cats", "xl", "hp", "hk", "unknown"),
            config.values.keys.toList(),
        )
    }

    @Test
    fun malformedSegmentsAreSkippedAndBlankIsEmpty() {
        assertEquals(UConfig.EMPTY, UConfig.parse(null))
        assertEquals(UConfig.EMPTY, UConfig.parse(""))
        assertEquals(UConfig.EMPTY, UConfig.parse("   "))
        val config = UConfig.parse("-bad-no-sep-_only-xr_2--")
        assertEquals(mapOf("xr" to "2"), config.values)
        assertEquals("xr_2", config.serialize())
    }

    @Test
    fun withUpdatesInPlaceAndAppendsNewCodes() {
        val config = UConfig.parse("uh_1-xr_2-dm_l")
        val updated = config
            .with(UConfigKey.IMAGE_SIZE, "1280")
            .with(UConfigKey.POPULAR, "n")
            .with("custom", "v")
        assertEquals("uh_1-xr_1280-dm_l-prn_n-custom_v", updated.serialize())
        assertEquals("2", config[UConfigKey.IMAGE_SIZE])
        assertEquals("n", updated[UConfigKey.POPULAR])
        assertNull(UConfigKey.fromCode("custom"))
        assertNull(UConfigKey.fromCode("nope"))
    }

    @Test
    fun readsEmptyWhenNoCookiePresent() {
        val store = UConfigStore(newCookieStore())
        assertEquals(UConfig.EMPTY, store.read(Site.EHENTAI))
        assertEquals(UConfig.EMPTY, store.read(Site.EXHENTAI))
    }

    @Test
    fun writeIsReadableForBothSitesAndPersistsAcrossInstances() {
        val cookieStore = newCookieStore()
        val uconfigStore = UConfigStore(cookieStore)
        val config = UConfig.EMPTY
            .with(UConfigKey.IMAGE_SIZE, "1280")
            .with(UConfigKey.EXCLUDED_LANGUAGES, "japanese")
            .with(UConfigKey.LOAD_FROM_HAH, "1")

        uconfigStore.write(config)

        assertEquals(config, uconfigStore.read(Site.EHENTAI))
        assertEquals(config, uconfigStore.read(Site.EXHENTAI))

        val eCookie = cookieStore.cookie(eUrl, SiteCookieNames.UCONFIG)
        val exCookie = cookieStore.cookie(exUrl, SiteCookieNames.UCONFIG)
        assertNotNull(eCookie)
        assertNotNull(exCookie)
        assertEquals("xr_1280-xl_japanese-uh_1", eCookie!!.value)
        assertTrue(eCookie.persistent && eCookie.secure && eCookie.hostOnly)
        assertEquals("e-hentai.org", eCookie.domain)
        assertEquals("exhentai.org", exCookie!!.domain)

        val reloaded = UConfigStore(newCookieStore())
        assertEquals(config, reloaded.read(Site.EXHENTAI))
    }

    @Test
    fun updateReadsTransformsAndWritesBackToBothSites() {
        val cookieStore = newCookieStore()
        val uconfigStore = UConfigStore(cookieStore)
        uconfigStore.write(UConfig.EMPTY.with(UConfigKey.RESULT_COUNT, "50"))

        val updated = uconfigStore.update(Site.EHENTAI) {
            it.with(UConfigKey.RESULT_COUNT, "100").with(UConfigKey.POPULAR, "n")
        }

        assertEquals("100", updated[UConfigKey.RESULT_COUNT])
        assertEquals("n", updated[UConfigKey.POPULAR])
        assertEquals(updated, uconfigStore.read(Site.EXHENTAI))
        assertEquals("100", newCookieStore().let { UConfigStore(it).read(Site.EXHENTAI)[UConfigKey.RESULT_COUNT] })
    }

    @Test
    fun writingEmptyConfigRemovesUconfigCookies() {
        val cookieStore = newCookieStore()
        val uconfigStore = UConfigStore(cookieStore)
        val config = UConfig.EMPTY.with(UConfigKey.IMAGE_SIZE, "980")
        uconfigStore.write(config)
        assertNotNull(cookieStore.cookie(eUrl, SiteCookieNames.UCONFIG))
        assertNotNull(cookieStore.cookie(exUrl, SiteCookieNames.UCONFIG))

        uconfigStore.write(UConfig.EMPTY)

        assertNull(cookieStore.cookie(eUrl, SiteCookieNames.UCONFIG))
        assertNull(cookieStore.cookie(exUrl, SiteCookieNames.UCONFIG))
        assertEquals(UConfig.EMPTY, uconfigStore.read(Site.EHENTAI))
    }
}
