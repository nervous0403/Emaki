package com.emaki.feature.account

import android.app.Application
import android.content.Context
import android.webkit.WebView
import android.webkit.WebSettings
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [36])
class WebLoginSecurityTest {
    @Test
    fun decodesJavascriptStringResult() {
        val html = "<div id=\"userlinks\"><a href=\"x\">tester</a></div>"
        val json = "\"<div id=\\\"userlinks\\\"><a href=\\\"x\\\">tester</a></div>\""
        assertEquals(html, decodeJavascriptString(json))
        org.junit.Assert.assertNull(decodeJavascriptString(null))
        org.junit.Assert.assertNull(decodeJavascriptString("null"))
        org.junit.Assert.assertNull(decodeJavascriptString(""))
        assertEquals("plain", decodeJavascriptString("plain"))
    }

    @Test
    fun combineCookieHeadersDeduplicatesByNameAndKeepsLastValue() {
        val combined = combineCookieHeaders(
            listOf(
                "ipb_member_id=1; ipb_member_id=42; broken",
                " ipb_pass_hash=abc ; igneous=ig; =x",
                null,
                "   ",
            ),
        )
        assertEquals("ipb_member_id=42; ipb_pass_hash=abc; igneous=ig", combined)
        assertEquals("", combineCookieHeaders(listOf(null, "", "no-equals")))
    }

    @Test
    fun loginWebViewDisablesFileAndContentAccessAndAllowsSiteJavaScript() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val webView = WebView(context)
        configureLoginWebView(
            webView = webView,
            backgroundColor = 0,
            onPageStarted = {},
            onPageFinished = { _, _ -> },
            onPageError = {},
            onOpenExternal = {},
        )
        val settings: WebSettings = webView.settings
        assertFalse(settings.allowFileAccess)
        assertFalse(settings.allowContentAccess)
        @Suppress("DEPRECATION")
        assertFalse(settings.allowFileAccessFromFileURLs)
        @Suppress("DEPRECATION")
        assertFalse(settings.allowUniversalAccessFromFileURLs)
        assertFalse(settings.javaScriptCanOpenWindowsAutomatically)
        assertFalse(settings.supportMultipleWindows())
        assertTrue(settings.mediaPlaybackRequiresUserGesture)
        assertTrue(settings.javaScriptEnabled)
        assertTrue(settings.domStorageEnabled)
        assertEquals(WebSettings.MIXED_CONTENT_NEVER_ALLOW, settings.mixedContentMode)
    }
}
