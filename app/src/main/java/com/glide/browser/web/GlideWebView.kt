package com.glide.browser.web

import android.content.Context
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.ViewConfiguration
import android.webkit.WebView

/**
 * WebView with an overscroll pull gesture at the top of the page.
 * The gesture is observed while touches still reach the page, so normal
 * scrolling and taps are unchanged. Releasing past the threshold calls [onRefresh].
 */
class GlideWebView(context: Context) : WebView(context) {
    var onPull: ((Float) -> Unit)? = null
    var onRefresh: (() -> Unit)? = null
    var isRefreshingProvider: (() -> Boolean)? = null

    /** Set by page scripts. True while window.scrollY is at the top. */
    var pageAtTop: Boolean = true

    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop.toFloat()
    private var pullThresholdPx = 72f * resources.displayMetrics.density
    private var trackingPull = false
    private var startY = 0f
    private var lastFraction = 0f
    private var crossedThreshold = false

    fun setPullThresholdDp(dp: Float) {
        pullThresholdPx = dp * resources.displayMetrics.density
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        val refreshing = isRefreshingProvider?.invoke() == true

        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                trackingPull = !refreshing && pageAtTop && scrollY <= 0
                startY = event.y
                lastFraction = 0f
                crossedThreshold = false
            }

            MotionEvent.ACTION_POINTER_DOWN -> cancelPull()

            MotionEvent.ACTION_MOVE -> {
                if (trackingPull && !refreshing) {
                    val dy = event.y - startY
                    if (dy > touchSlop && pageAtTop && scrollY <= 0) {
                        val fraction = ((dy - touchSlop) / pullThresholdPx).coerceIn(0f, 1f)
                        if (fraction > 0f) {
                            lastFraction = fraction
                            onPull?.invoke(fraction)
                            if (!crossedThreshold && fraction >= 1f) {
                                crossedThreshold = true
                                performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                            }
                        }
                    } else if (dy < 0f) {
                        trackingPull = false
                        if (lastFraction > 0f) {
                            lastFraction = 0f
                            onPull?.invoke(0f)
                        }
                    }
                }
            }

            MotionEvent.ACTION_UP -> {
                if (trackingPull) {
                    trackingPull = false
                    val shouldRefresh = lastFraction >= 0.9f &&
                        !refreshing &&
                        pageAtTop &&
                        scrollY <= 0
                    lastFraction = 0f
                    if (shouldRefresh) {
                        onRefresh?.invoke()
                    } else {
                        onPull?.invoke(0f)
                    }
                }
            }

            MotionEvent.ACTION_CANCEL -> cancelPull()
        }

        return super.onTouchEvent(event)
    }

    override fun onScrollChanged(l: Int, t: Int, oldl: Int, oldt: Int) {
        super.onScrollChanged(l, t, oldl, oldt)
        if (t <= 0) pageAtTop = true
    }

    private fun cancelPull() {
        if (trackingPull || lastFraction > 0f) {
            trackingPull = false
            if (lastFraction > 0f) {
                lastFraction = 0f
                onPull?.invoke(0f)
            }
        }
    }
}
