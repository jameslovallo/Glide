package com.glide.browser.browser

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import com.glide.browser.data.ReaderArticle
import com.glide.browser.data.UrlUtils
import com.glide.browser.web.GlideWebView

@Stable
class BrowserTab(val id: Long, initialUrl: String = "") {
    var url by mutableStateOf(initialUrl)
    var title by mutableStateOf(if (initialUrl.isBlank()) "New tab" else UrlUtils.hostOf(initialUrl))
    var progress by mutableFloatStateOf(0f)
    var isLoading by mutableStateOf(false)
    var canGoBack by mutableStateOf(false)
    var canGoForward by mutableStateOf(false)
    var isFavorite by mutableStateOf(false)
    var icon by mutableStateOf<ImageBitmap?>(null)
    var chromeColor by mutableStateOf<Color?>(null)
    var pageColor by mutableStateOf<Color?>(null)
    var pullProgress by mutableFloatStateOf(0f)
    var isRefreshing by mutableStateOf(false)
    var readerArticle by mutableStateOf<ReaderArticle?>(null)

    // Internal plumbing, only changed on the main thread.
    internal var webView: GlideWebView? = null
    internal var webViewIcon: ImageBitmap? = null
    internal var iconSignature: String? = null
    internal var iconRequestId: Int = 0
    internal var iconLoadFinished: Boolean = false
    internal var atTop: Boolean = true
    internal var lastScrollY: Float = 0f
    internal var scrollDownAccum: Float = 0f
    internal var scrollUpAccum: Float = 0f
    internal var refreshToken: Int = 0

    val isBlank: Boolean get() = url.isBlank()
    val hasPage: Boolean get() = url.isNotBlank()

    val displayTitle: String
        get() {
            val cleaned = title.replace(whitespace, " ").trim()
            return cleaned
                .ifBlank { if (url.isNotBlank()) UrlUtils.hostOf(url) else "New tab" }
                .take(160)
        }

    private companion object {
        val whitespace = Regex("\\s+")
    }
}
