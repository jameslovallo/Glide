package com.glide.browser.browser

import android.annotation.SuppressLint
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.GeolocationPermissions
import android.webkit.JavascriptInterface
import android.webkit.PermissionRequest
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.glide.browser.data.IconLink
import com.glide.browser.data.ReaderParser
import com.glide.browser.data.SiteIconRepository
import com.glide.browser.data.UrlUtils
import com.glide.browser.web.BrowserScripts
import com.glide.browser.web.GlideWebView
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONObject

@Stable
class BrowserController(
    private val context: Context,
    private val scope: CoroutineScope,
) {
    val tabs = mutableStateListOf<BrowserTab>()

    var activeTabId by mutableStateOf(0L)
        private set

    /** True when the capsule and plus button are faded out after a downward scroll. */
    var controlsHidden by mutableStateOf(false)
        private set

    val activeTab: BrowserTab
        get() = tabs.firstOrNull { it.id == activeTabId } ?: tabs.first()

    private var nextTabId = 1L
    private var disposed = false
    private val mainHandler = Handler(Looper.getMainLooper())
    private val iconJobs = mutableMapOf<Long, Job>()

    init {
        val first = BrowserTab(nextTabId++, "")
        tabs.add(first)
        activeTabId = first.id
    }

    // ---------------------------------------------------------------------------------------------
    // Tab management
    // ---------------------------------------------------------------------------------------------

    fun selectTab(id: Long) {
        if (tabs.none { it.id == id }) return
        activeTabId = id
        controlsHidden = false
        activeTab.apply {
            scrollDownAccum = 0f
            scrollUpAccum = 0f
        }
    }

    fun addBlankTab(): BrowserTab {
        val tab = BrowserTab(nextTabId++, "")
        tabs.add(tab)
        activeTabId = tab.id
        controlsHidden = false
        return tab
    }

    fun addTabWithUrl(url: String): BrowserTab {
        val tab = BrowserTab(nextTabId++, "")
        tabs.add(tab)
        activeTabId = tab.id
        controlsHidden = false
        loadUrl(tab, url)
        return tab
    }

    /**
     * Loads URL bar input into the current tab when it is still a blank start page,
     * otherwise into a new tab. Returns false when the input is empty or invalid.
     */
    fun submitUrl(input: String): Boolean {
        val url = UrlUtils.normalize(input) ?: return false
        val tab = activeTab
        if (tab.isBlank) {
            loadUrl(tab, url)
        } else {
            addTabWithUrl(url)
        }
        controlsHidden = false
        return true
    }

    fun loadUrl(tab: BrowserTab, url: String) {
        if (!isTabAlive(tab)) return
        resetPageChrome(tab)
        tab.url = url
        tab.title = UrlUtils.hostOf(url).ifBlank { "New tab" }
        tab.isLoading = true
        tab.progress = 0.05f
        tab.isRefreshing = false
        tab.readerArticle = null
        tab.webView?.let { updateHistory(it, tab) }
        ensureWebView(tab).loadUrl(url)
        if (tab.id == activeTabId) controlsHidden = false
    }

    fun closeTab(tabId: Long) {
        val index = tabs.indexOfFirst { it.id == tabId }
        if (index < 0) return
        val tab = tabs[index]
        val wasActive = tab.id == activeTabId
        val neighborId = when {
            tabs.size == 1 -> null
            index < tabs.lastIndex -> tabs[index + 1].id
            else -> tabs[index - 1].id
        }

        tabs.removeAt(index)
        destroyTab(tab)

        if (tabs.isEmpty()) {
            addBlankTab()
        } else if (wasActive) {
            activeTabId = neighborId ?: tabs.first().id
            controlsHidden = false
            activeTab.apply {
                scrollDownAccum = 0f
                scrollUpAccum = 0f
            }
        }
    }

    fun goBack(tabId: Long) {
        val tab = tabById(tabId) ?: return
        val webView = tab.webView ?: return
        if (webView.canGoBack()) webView.goBack()
    }

    fun goForward(tabId: Long) {
        val tab = tabById(tabId) ?: return
        val webView = tab.webView ?: return
        if (webView.canGoForward()) webView.goForward()
    }

    fun toggleFavorite(tabId: Long) {
        val tab = tabById(tabId) ?: return
        if (!tab.hasPage) return
        tab.isFavorite = !tab.isFavorite
    }

    fun sharePage(tabId: Long) {
        val tab = tabById(tabId) ?: return
        val url = tab.url.takeIf { UrlUtils.isWebUrl(it) } ?: return
        val title = tab.displayTitle.takeIf { it.isNotBlank() && it != UrlUtils.hostOf(url) }
        val text = if (title != null) "$title\n$url" else url
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, title ?: url)
            putExtra(Intent.EXTRA_TEXT, text)
        }
        val chooser = Intent.createChooser(send, "Share page")
        try {
            if (context !is Activity) chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(chooser)
        } catch (_: ActivityNotFoundException) {
        }
    }

    fun openReadingMode(tabId: Long) {
        val tab = tabById(tabId) ?: return
        val webView = tab.webView ?: return
        if (!UrlUtils.isWebUrl(tab.url)) return
        webView.evaluateJavascript(BrowserScripts.READER_JS) { raw ->
            if (!isTabAlive(tab)) return@evaluateJavascript
            tab.readerArticle = ReaderParser.parse(
                raw = raw,
                fallbackTitle = tab.title.ifBlank { tab.displayTitle },
                fallbackSite = UrlUtils.hostOf(tab.url),
            )
            controlsHidden = false
        }
    }

    fun closeReader(tabId: Long) {
        val tab = tabById(tabId) ?: return
        tab.readerArticle = null
        controlsHidden = false
    }

    fun refresh(tab: BrowserTab) {
        if (!isTabAlive(tab)) return
        val webView = tab.webView ?: return
        tab.pullProgress = 0f
        tab.isRefreshing = true
        tab.refreshToken += 1
        val token = tab.refreshToken
        if (tab.id == activeTabId) controlsHidden = false
        webView.reload()
        scope.launch {
            delay(20_000)
            if (isTabAlive(tab) && tab.refreshToken == token && tab.isRefreshing) {
                tab.isRefreshing = false
            }
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Control visibility
    // ---------------------------------------------------------------------------------------------

    fun showControls() {
        controlsHidden = false
    }

    fun updateControlsHidden(hidden: Boolean) {
        if (controlsHidden != hidden) controlsHidden = hidden
    }

    /**
     * Applies the same show/hide rule used by page scroll events to reading mode scrolling.
     */
    fun onReaderScrolled(firstVisibleIndex: Int, offset: Int, previousIndex: Int, previousOffset: Int) {
        if (firstVisibleIndex == 0 && offset <= 0) {
            showControls()
            return
        }
        val movingForward = firstVisibleIndex > previousIndex ||
            (firstVisibleIndex == previousIndex && offset > previousOffset + 10)
        val movingBack = firstVisibleIndex < previousIndex ||
            (firstVisibleIndex == previousIndex && offset < previousOffset - 6)
        when {
            movingForward -> updateControlsHidden(true)
            movingBack -> showControls()
        }
    }

    // ---------------------------------------------------------------------------------------------
    // WebView setup
    // ---------------------------------------------------------------------------------------------

    @SuppressLint("SetJavaScriptEnabled", "AddJavascriptInterface")
    private fun ensureWebView(tab: BrowserTab): GlideWebView {
        tab.webView?.let { return it }

        val webView = GlideWebView(context)
        webView.layoutParams = ViewGroup.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT,
        )
        webView.setPullThresholdDp(72f)
        webView.onPull = { fraction ->
            if (isTabAlive(tab) && tab.id == activeTabId) {
                tab.pullProgress = fraction
                if (fraction > 0f) controlsHidden = false
            }
        }
        webView.onRefresh = { if (isTabAlive(tab)) refresh(tab) }
        webView.isRefreshingProvider = { tab.isRefreshing }
        webView.overScrollMode = View.OVER_SCROLL_NEVER
        webView.isVerticalScrollBarEnabled = false
        webView.scrollBarStyle = View.SCROLLBARS_INSIDE_OVERLAY
        webView.setBackgroundColor(android.graphics.Color.TRANSPARENT)

        webView.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            loadsImagesAutomatically = true
            useWideViewPort = true
            loadWithOverviewMode = true
            setSupportZoom(true)
            builtInZoomControls = true
            displayZoomControls = false
            javaScriptCanOpenWindowsAutomatically = false
            setSupportMultipleWindows(false)
            mediaPlaybackRequiresUserGesture = true
            mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
            allowFileAccess = false
            allowContentAccess = false
            safeBrowsingEnabled = true
            cacheMode = WebSettings.LOAD_DEFAULT
        }

        CookieManager.getInstance().apply {
            setAcceptCookie(true)
            setAcceptThirdPartyCookies(webView, true)
        }

        webView.webViewClient = createWebViewClient(tab)
        webView.webChromeClient = createWebChromeClient(tab)
        webView.addJavascriptInterface(GlideJsBridge(tab.id), "GlideNative")
        tab.webView = webView
        return webView
    }

    private fun createWebViewClient(tab: BrowserTab) = object : WebViewClient() {
        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
            return handleUri(request.url)
        }

        override fun onPageStarted(view: WebView, url: String?, favicon: Bitmap?) {
            if (!isTabAlive(tab)) return
            resetPageChrome(tab)
            if (UrlUtils.isWebUrl(url.orEmpty())) tab.url = url.orEmpty()
            tab.isLoading = true
            tab.progress = 0.05f
            tab.readerArticle = null
            updateHistory(view, tab)
            if (tab.id == activeTabId) controlsHidden = false
        }

        override fun onPageFinished(view: WebView, url: String?) {
            if (!isTabAlive(tab)) return
            if (UrlUtils.isWebUrl(url.orEmpty())) tab.url = url.orEmpty()
            tab.isLoading = false
            tab.progress = 1f
            if (tab.isRefreshing) {
                tab.isRefreshing = false
                tab.refreshToken += 1
            }
            updateHistory(view, tab)
            view.evaluateJavascript(BrowserScripts.ATTACH_JS, null)
        }

        override fun doUpdateVisitedHistory(view: WebView, url: String?, isReload: Boolean) {
            if (!isTabAlive(tab)) return
            if (UrlUtils.isWebUrl(url.orEmpty())) tab.url = url.orEmpty()
            updateHistory(view, tab)
            if (!tab.isLoading) {
                view.evaluateJavascript(BrowserScripts.ATTACH_JS, null)
            }
        }

        override fun onReceivedError(
            view: WebView,
            request: WebResourceRequest,
            error: WebResourceError,
        ) {
            if (!request.isForMainFrame || !isTabAlive(tab)) return
            tab.isLoading = false
            tab.progress = 1f
            tab.pullProgress = 0f
            if (tab.isRefreshing) {
                tab.isRefreshing = false
                tab.refreshToken += 1
            }
            updateHistory(view, tab)
        }
    }

    private fun createWebChromeClient(tab: BrowserTab) = object : WebChromeClient() {
        override fun onProgressChanged(view: WebView, newProgress: Int) {
            if (isTabAlive(tab) && tab.isLoading) {
                tab.progress = (newProgress / 100f).coerceIn(0.05f, 1f)
            }
        }

        override fun onReceivedIcon(view: WebView, icon: Bitmap?) {
            if (icon == null || !isTabAlive(tab)) return
            val image = icon.asImageBitmap()
            tab.webViewIcon = image
            if (tab.iconLoadFinished && tab.icon == null) {
                tab.icon = image
            }
        }

        override fun onReceivedTitle(view: WebView, title: String?) {
            if (!isTabAlive(tab)) return
            val candidate = title.orEmpty().replace(whitespace, " ").trim()
            if (
                candidate.isNotEmpty() &&
                !candidate.startsWith("http://") &&
                !candidate.startsWith("https://") &&
                candidate != tab.url
            ) {
                tab.title = candidate.take(200)
            }
        }

        override fun onPermissionRequest(request: PermissionRequest) {
            request.deny()
        }

        override fun onGeolocationPermissionsShowPrompt(
            origin: String?,
            callback: GeolocationPermissions.Callback,
        ) {
            callback.invoke(origin, false, false)
        }
    }

    private fun updateHistory(view: WebView, tab: BrowserTab) {
        tab.canGoBack = view.canGoBack()
        tab.canGoForward = view.canGoForward()
    }

    private fun handleUri(uri: Uri): Boolean {
        val scheme = uri.scheme?.lowercase() ?: return true
        when (scheme) {
            "http", "https", "about", "blob" -> return false
            "javascript", "file", "content", "data" -> return true
        }
        try {
            val intent = if (scheme == "intent") {
                Intent.parseUri(uri.toString(), Intent.URI_INTENT_SCHEME).apply {
                    addCategory(Intent.CATEGORY_BROWSABLE)
                }
            } else {
                Intent(Intent.ACTION_VIEW, uri)
            }
            if (context !is Activity) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        } catch (_: Exception) {
        }
        return true
    }

    // ---------------------------------------------------------------------------------------------
    // JavaScript bridge
    // ---------------------------------------------------------------------------------------------

    private inner class GlideJsBridge(private val tabId: Long) {
        @JavascriptInterface
        fun postMessage(message: String) {
            mainHandler.post {
                if (disposed) return@post
                val tab = tabById(tabId) ?: return@post
                handleJsMessage(tab, message)
            }
        }
    }

    private fun handleJsMessage(tab: BrowserTab, message: String) {
        val json = try {
            JSONObject(message)
        } catch (_: Exception) {
            return
        }
        when (json.optString("type")) {
            "scroll" -> {
                if (!tab.isLoading) {
                    handleScroll(
                        tab = tab,
                        y = json.optDouble("y", 0.0).toFloat(),
                        atTop = json.optBoolean("atTop", false),
                    )
                }
            }

            "state" -> handlePageState(tab, json)

            "openTab" -> {
                val url = json.optString("url")
                if (UrlUtils.isWebUrl(url)) {
                    addTabWithUrl(url)
                    controlsHidden = false
                }
            }
        }
    }

    private fun handleScroll(tab: BrowserTab, y: Float, atTop: Boolean) {
        tab.atTop = atTop
        tab.webView?.pageAtTop = atTop

        if (tab.id != activeTabId) {
            tab.lastScrollY = y
            return
        }
        if (tab.readerArticle != null) return

        if (atTop || y <= 1f) {
            tab.scrollDownAccum = 0f
            tab.scrollUpAccum = 0f
            controlsHidden = false
        } else {
            val delta = y - tab.lastScrollY
            if (delta > 0f) {
                tab.scrollDownAccum += delta
                tab.scrollUpAccum = 0f
            } else if (delta < 0f) {
                tab.scrollUpAccum -= delta
                tab.scrollDownAccum = 0f
            }
            if (tab.scrollDownAccum > 16f) {
                controlsHidden = true
                tab.scrollDownAccum = 0f
            } else if (tab.scrollUpAccum > 8f) {
                controlsHidden = false
                tab.scrollUpAccum = 0f
            }
        }
        tab.lastScrollY = y
    }

    private fun handlePageState(tab: BrowserTab, json: JSONObject) {
        val pageUrl = json.optString("url")
        // A late message from the previous document must not overwrite the page being loaded.
        if (tab.isLoading && pageUrl.isNotEmpty() && pageUrl != tab.url) return

        if (UrlUtils.isWebUrl(pageUrl)) tab.url = pageUrl
        val title = json.optString("title").replace(whitespace, " ").trim()
        if (title.isNotEmpty() && title != tab.url) tab.title = title.take(200)

        tab.chromeColor = parseHexColor(json.optString("chromeColor"))
        tab.pageColor = parseHexColor(json.optString("pageColor"))

        val manifest = json.optString("manifest").takeIf {
            UrlUtils.isWebUrl(it) || it.startsWith("data:", ignoreCase = true)
        }
        val iconsJson = json.optJSONArray("icons")
        val icons = ArrayList<IconLink>()
        if (iconsJson != null) {
            for (index in 0 until minOf(iconsJson.length(), 8)) {
                val item = iconsJson.optJSONObject(index) ?: continue
                val href = item.optString("href")
                if (href.isBlank()) continue
                icons.add(
                    IconLink(
                        href = href,
                        sizes = item.optString("sizes"),
                        type = item.optString("type"),
                        rel = item.optString("rel"),
                    ),
                )
            }
        }

        val signature = buildString {
            append(manifest.orEmpty())
            append('|')
            icons.forEach { icon ->
                append(icon.href)
                append('|')
                append(icon.sizes)
                append(';')
            }
        }
        if (signature != tab.iconSignature) {
            startIconLoad(tab, signature, manifest, icons)
        }
    }

    private fun startIconLoad(
        tab: BrowserTab,
        signature: String,
        manifest: String?,
        icons: List<IconLink>,
    ) {
        tab.iconSignature = signature
        tab.iconRequestId += 1
        val requestId = tab.iconRequestId
        tab.icon = null
        tab.iconLoadFinished = false
        iconJobs.remove(tab.id)?.cancel()
        val pageUrl = tab.url
        iconJobs[tab.id] = scope.launch {
            val result = SiteIconRepository.load(manifest, icons, pageUrl)
            if (!isTabAlive(tab) || tab.iconRequestId != requestId) return@launch
            tab.icon = result ?: tab.webViewIcon
            tab.iconLoadFinished = true
            iconJobs.remove(tab.id)
        }
    }

    private fun parseHexColor(raw: String): Color? {
        val value = raw.trim()
        if (!value.startsWith("#")) return null
        return try {
            Color(android.graphics.Color.parseColor(value))
        } catch (_: IllegalArgumentException) {
            null
        }
    }

    private fun resetPageChrome(tab: BrowserTab) {
        tab.chromeColor = null
        tab.pageColor = null
        tab.atTop = true
        tab.webView?.pageAtTop = true
        tab.lastScrollY = 0f
        tab.scrollDownAccum = 0f
        tab.scrollUpAccum = 0f
        tab.pullProgress = 0f
        tab.icon = null
        tab.webViewIcon = null
        tab.iconSignature = null
        tab.iconLoadFinished = false
        tab.iconRequestId += 1
        iconJobs.remove(tab.id)?.cancel()
    }

    // ---------------------------------------------------------------------------------------------
    // Lifecycle
    // ---------------------------------------------------------------------------------------------

    fun dispose() {
        if (disposed) return
        disposed = true
        iconJobs.values.forEach { it.cancel() }
        iconJobs.clear()
        tabs.toList().forEach { destroyTab(it) }
        tabs.clear()
    }

    private fun destroyTab(tab: BrowserTab) {
        iconJobs.remove(tab.id)?.cancel()
        tab.iconRequestId += 1
        val webView = tab.webView ?: return
        tab.webView = null
        (webView.parent as? ViewGroup)?.removeView(webView)
        webView.removeJavascriptInterface("GlideNative")
        webView.stopLoading()
        webView.destroy()
    }

    private fun tabById(id: Long): BrowserTab? = tabs.firstOrNull { it.id == id }

    private fun isTabAlive(tab: BrowserTab): Boolean =
        !disposed && tabs.any { it.id == tab.id }

    private companion object {
        val whitespace = Regex("\\s+")
    }
}
