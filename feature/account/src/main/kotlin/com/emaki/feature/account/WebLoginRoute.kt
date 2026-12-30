package com.emaki.feature.account

import android.annotation.SuppressLint
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.http.SslError
import android.os.Handler
import android.os.Looper
import android.webkit.CookieManager
import android.webkit.SslErrorHandler
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.webkit.ProxyConfig as WebKitProxyConfig
import androidx.webkit.ProxyController
import androidx.webkit.WebViewFeature
import com.emaki.core.designsystem.theme.FolioTheme
import com.emaki.domain.account.AccountLogin
import org.json.JSONTokener
import java.util.concurrent.Executor

@Composable
fun WebLoginRoute(
    viewModel: WebLoginViewModel,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    compact: Boolean = true,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val proxy by viewModel.proxy.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val backgroundColor = FolioTheme.colors.background
    var webView by remember { mutableStateOf<WebView?>(null) }

    LaunchedEffect(Unit) {
        viewModel.onEnter()
    }
    LaunchedEffect(proxy) {
        applyWebViewProxy(proxy)
    }
    DisposableEffect(Unit) {
        onDispose {
            clearWebViewProxy()
            viewModel.onExit()
        }
    }

    val handleBack: () -> Unit = {
        val current = webView
        if (current != null && current.canGoBack()) {
            current.goBack()
        } else {
            viewModel.onExit()
            onClose()
        }
    }
    BackHandler {
        handleBack()
    }

    LaunchedEffect(state.reloadToken) {
        val target = webView ?: return@LaunchedEffect
        if (state.reloadToken <= 0) return@LaunchedEffect
        loadFreshLogin(target)
    }
    LaunchedEffect(state.usernameProbeUrl, webView) {
        val url = state.usernameProbeUrl ?: return@LaunchedEffect
        webView?.loadUrl(url)
    }
    LaunchedEffect(state.completed) {
        if (state.completed) {
            clearWebViewSession(webView)
            viewModel.onExit()
            onClose()
        }
    }

    val showWebView = state.phase == WebLoginPhase.LOADING || state.phase == WebLoginPhase.READY
    WebLoginScreen(
        state = state,
        actions = WebLoginActions(
            onBack = handleBack,
            onRetry = viewModel::retry,
            onClose = {
                viewModel.onExit()
                onClose()
            },
            onOpenInBrowser = { openExternalUrl(context, AccountLogin.LOGIN_URL) },
        ),
        modifier = modifier,
        compact = compact,
        webViewContent = {
            if (showWebView) {
                AndroidView(
                    factory = { ctx ->
                        applyWebViewProxy(proxy)
                        try {
                            WebView(ctx).also { view ->
                                configureLoginWebView(
                                    webView = view,
                                    backgroundColor = backgroundColor.toArgb(),
                                    onPageStarted = viewModel::onPageStarted,
                                    onPageFinished = { cookieHeader, html ->
                                        viewModel.onPageFinished(cookieHeader, html)
                                    },
                                    onPageError = viewModel::onPageError,
                                    onOpenExternal = { url -> openExternalUrl(ctx, url) },
                                )
                                webView = view
                            }
                        } catch (t: Throwable) {
                            Handler(Looper.getMainLooper()).post {
                                viewModel.onWebViewUnavailable()
                            }
                            FrameLayout(ctx)
                        }
                    },
                    modifier = Modifier.fillMaxSize(),
                    onRelease = { view ->
                        if (view is WebView) {
                            clearWebViewSession(view)
                            view.destroy()
                        }
                        if (webView === view) webView = null
                    },
                )
            }
        },
    )
}

/**
 * Hardens the login WebView: site domains stay inside, external links go to the system browser,
 * file/content access and the JS bridge are disabled, and no JavaScript interface is ever added.
 */
@SuppressLint("SetJavaScriptEnabled")
internal fun configureLoginWebView(
    webView: WebView,
    backgroundColor: Int,
    onPageStarted: () -> Unit,
    onPageFinished: (String?, String?) -> Unit,
    onPageError: () -> Unit,
    onOpenExternal: (String) -> Unit,
) {
    val settings = webView.settings
    settings.javaScriptEnabled = true
    settings.domStorageEnabled = true
    settings.allowFileAccess = false
    settings.allowContentAccess = false
    @Suppress("DEPRECATION")
    settings.allowFileAccessFromFileURLs = false
    @Suppress("DEPRECATION")
    settings.allowUniversalAccessFromFileURLs = false
    settings.setGeolocationEnabled(false)
    settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
    settings.safeBrowsingEnabled = true
    settings.setSupportMultipleWindows(false)
    settings.javaScriptCanOpenWindowsAutomatically = false
    settings.mediaPlaybackRequiresUserGesture = true
    webView.setDownloadListener { url, _, _, _, _ ->
        if (!url.isNullOrBlank()) {
            AccountLogin.externalBrowserUrl(url)?.let(onOpenExternal)
        }
    }
    WebView.setWebContentsDebuggingEnabled(false)
    webView.setBackgroundColor(backgroundColor)
    CookieManager.getInstance().apply {
        setAcceptCookie(true)
        // Cloudflare/Turnstile on the login page relies on its challenge iframe cookies.
        setAcceptThirdPartyCookies(webView, true)
    }
    webView.webViewClient = object : WebViewClient() {
        override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
            val url = request?.url?.toString() ?: return false
            if (AccountLogin.isAllowedUrl(url)) return false
            AccountLogin.externalBrowserUrl(url)?.let(onOpenExternal)
            return true
        }

        override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
            onPageStarted()
        }

        override fun onPageFinished(view: WebView?, url: String?) {
            val cookieHeader = collectLoginCookieHeader(CookieManager.getInstance())
            if (view == null) {
                onPageFinished(cookieHeader, null)
                return
            }
            view.evaluateJavascript(OUTER_HTML_SCRIPT) { raw ->
                onPageFinished(cookieHeader, decodeJavascriptString(raw))
            }
        }

        override fun onReceivedError(
            view: WebView?,
            request: WebResourceRequest?,
            error: WebResourceError?,
        ) {
            if (request == null || request.isForMainFrame) onPageError()
        }

        override fun onReceivedSslError(view: WebView?, handler: SslErrorHandler?, error: SslError?) {
            handler?.cancel()
            onPageError()
        }
    }
}

internal fun combineCookieHeaders(headers: List<String?>): String {
    val byName = LinkedHashMap<String, String>()
    for (header in headers) {
        if (header.isNullOrBlank()) continue
        for (piece in header.split(';')) {
            val trimmed = piece.trim()
            val separator = trimmed.indexOf('=')
            if (separator <= 0) continue
            val name = trimmed.substring(0, separator).trim().lowercase()
            if (name.isNotEmpty()) {
                byName[name] = trimmed
            }
        }
    }
    return byName.values.joinToString("; ")
}

internal fun collectLoginCookieHeader(cookieManager: CookieManager): String =
    combineCookieHeaders(AccountLogin.COOKIE_URLS.map { url -> cookieManager.getCookie(url) })

internal fun decodeJavascriptString(raw: String?): String? {
    if (raw.isNullOrBlank() || raw == "null") return null
    return runCatching { JSONTokener(raw).nextValue() as? String }.getOrNull() ?: raw
}

private const val OUTER_HTML_SCRIPT = "(function(){return document.documentElement.outerHTML;})();"

private fun loadFreshLogin(webView: WebView) {
    val cookieManager = CookieManager.getInstance()
    cookieManager.setAcceptCookie(true)
    cookieManager.removeAllCookies {
        webView.post {
            cookieManager.flush()
            webView.clearHistory()
            webView.clearCache(true)
            webView.loadUrl(AccountLogin.LOGIN_URL)
        }
    }
}

internal fun clearWebViewSession(webView: WebView?) {
    val cookieManager = CookieManager.getInstance()
    cookieManager.removeAllCookies(null)
    WebStorage.getInstance().deleteAllData()
    webView?.let { view ->
        view.stopLoading()
        view.clearHistory()
        view.clearCache(true)
        view.clearFormData()
    }
}

private fun openExternalUrl(context: Context, url: String) {
    val intent = Intent(Intent.ACTION_VIEW, url.toUri()).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    try {
        context.startActivity(intent)
    } catch (_: ActivityNotFoundException) {
    } catch (_: SecurityException) {
    }
}

/**
 * Routes login WebView traffic through the app's configured manual proxy (matching
 * EhViewer_CN_SXJ behavior) so the sign-in page follows the same network path as OkHttp.
 */
internal fun applyWebViewProxy(proxy: WebLoginProxy) {
    if (!WebViewFeature.isFeatureSupported(WebViewFeature.PROXY_OVERRIDE)) return
    val executor = Executor { command -> command.run() }
    runCatching {
        val controller = ProxyController.getInstance()
        if (proxy.manual) {
            val rule = WebKitProxyConfig.Builder()
                .addProxyRule("${proxy.host!!.trim()}:${proxy.port!!}")
                .addDirect()
                .build()
            controller.setProxyOverride(rule, executor) {}
        } else {
            controller.clearProxyOverride(executor) {}
        }
    }
}

internal fun clearWebViewProxy() {
    if (!WebViewFeature.isFeatureSupported(WebViewFeature.PROXY_OVERRIDE)) return
    val executor = Executor { command -> command.run() }
    runCatching {
        ProxyController.getInstance().clearProxyOverride(executor) {}
    }
}
