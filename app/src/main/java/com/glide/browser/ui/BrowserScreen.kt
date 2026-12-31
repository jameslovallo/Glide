package com.glide.browser.ui

import android.app.Activity
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import com.glide.browser.browser.BrowserController
import com.glide.browser.browser.BrowserTab
import com.glide.browser.data.ReaderArticle

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun BrowserScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val controller = remember { BrowserController(context, scope) }
    DisposableEffect(controller) {
        onDispose { controller.dispose() }
    }

    val tabs = controller.tabs
    val activeTab = controller.activeTab
    val keyboard = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current

    var sheet by remember { mutableStateOf<SheetContent?>(null) }
    var retainedSheet by remember { mutableStateOf<SheetContent?>(null) }

    fun openSheet(content: SheetContent) {
        retainedSheet = content
        sheet = content
    }

    fun closeSheet() {
        sheet = null
        keyboard?.hide()
        focusManager.clearFocus()
    }

    val tabClicked: (Long) -> Unit = { tabId ->
        if (sheet != null) closeSheet()
        controller.selectTab(tabId)
    }

    val tabLongClicked: (Long) -> Unit = { tabId ->
        controller.selectTab(tabId)
        val tab = controller.activeTab
        keyboard?.hide()
        focusManager.clearFocus()
        openSheet(
            SheetContent.TabActions(
                tabId = tab.id,
                canGoBack = tab.canGoBack,
                canGoForward = tab.canGoForward,
                hasPage = tab.hasPage,
                isFavorite = tab.isFavorite,
                canClose = tab.hasPage || controller.tabs.size > 1,
            ),
        )
    }

    val plusClicked: () -> Unit = {
        if (sheet is SheetContent.NewTab) {
            closeSheet()
        } else {
            controller.showControls()
            if (!controller.activeTab.isBlank) {
                controller.addBlankTab()
            }
            openSheet(SheetContent.NewTab)
        }
    }

    BackHandler(
        enabled = sheet != null || activeTab.readerArticle != null || activeTab.canGoBack,
    ) {
        when {
            sheet != null -> closeSheet()
            activeTab.readerArticle != null -> controller.closeReader(activeTab.id)
            else -> controller.goBack(activeTab.id)
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Status bar: uses the page's fixed navigation color, with no divider.
    // ---------------------------------------------------------------------------------------------

    val colorScheme = MaterialTheme.colorScheme
    val readerArticle = activeTab.readerArticle
    val statusTarget = if (readerArticle != null) {
        colorScheme.surface
    } else {
        activeTab.chromeColor ?: colorScheme.surface
    }
    val statusColor by animateColorAsState(
        targetValue = statusTarget,
        animationSpec = tween(durationMillis = 320),
        label = "statusBarColor",
    )
    val navigationTarget = if (readerArticle != null) {
        colorScheme.surface
    } else {
        activeTab.pageColor ?: colorScheme.surface
    }
    val darkStatusIcons = statusColor.luminance() > 0.4f
    val darkNavigationIcons = navigationTarget.luminance() > 0.4f
    val view = LocalView.current
    SideEffect {
        val window = (view.context as? Activity)?.window ?: return@SideEffect
        WindowCompat.getInsetsController(window, view).apply {
            isAppearanceLightStatusBars = darkStatusIcons
            isAppearanceLightNavigationBars = darkNavigationIcons
        }
    }

    val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(statusColor),
    ) {
        // Page layer below the status bar.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = statusBarTop),
        ) {
            val pageBackgroundTarget = if (readerArticle != null) {
                colorScheme.surface
            } else {
                activeTab.pageColor ?: colorScheme.surface
            }
            val pageBackground by animateColorAsState(
                targetValue = pageBackgroundTarget,
                animationSpec = tween(durationMillis = 260),
                label = "pageBackground",
            )

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(pageBackground),
            ) {
                if (activeTab.isBlank) {
                    StartPage(modifier = Modifier.fillMaxSize())
                } else {
                    BrowserViewport(tab = activeTab, modifier = Modifier.fillMaxSize())
                }

                // Material 3 Expressive wavy loading bar.
                AnimatedVisibility(
                    visible = activeTab.isLoading &&
                        !activeTab.isRefreshing &&
                        readerArticle == null &&
                        !activeTab.isBlank,
                    modifier = Modifier.align(Alignment.TopCenter),
                    enter = fadeIn(animationSpec = MaterialTheme.motionScheme.defaultEffectsSpec()),
                    exit = fadeOut(animationSpec = MaterialTheme.motionScheme.defaultEffectsSpec()),
                ) {
                    LinearWavyProgressIndicator(
                        progress = { activeTab.progress.coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth(),
                        trackColor = Color.Transparent,
                    )
                }

                PullRefreshIndicator(
                    progress = activeTab.pullProgress,
                    refreshing = activeTab.isRefreshing,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 8.dp),
                )

                // Reading mode covers the WebView without destroying its state.
                var retainedArticle by remember { mutableStateOf<ReaderArticle?>(null) }
                LaunchedEffect(readerArticle) {
                    if (readerArticle != null) retainedArticle = readerArticle
                }
                AnimatedVisibility(
                    visible = readerArticle != null,
                    modifier = Modifier.fillMaxSize(),
                    enter = fadeIn(
                        animationSpec = MaterialTheme.motionScheme.defaultEffectsSpec(),
                    ) + slideInVertically(
                        animationSpec = MaterialTheme.motionScheme.defaultSpatialSpec(),
                        initialOffsetY = { height -> height / 16 },
                    ),
                    exit = fadeOut(
                        animationSpec = MaterialTheme.motionScheme.defaultEffectsSpec(),
                    ) + slideOutVertically(
                        animationSpec = MaterialTheme.motionScheme.defaultSpatialSpec(),
                        targetOffsetY = { height -> height / 16 },
                    ),
                ) {
                    val article = retainedArticle
                    if (article != null) {
                        ReaderMode(
                            article = article,
                            onClose = { controller.closeReader(activeTab.id) },
                            onScrolled = { index, offset, previousIndex, previousOffset ->
                                controller.onReaderScrolled(index, offset, previousIndex, previousOffset)
                            },
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }
            }
        }

        // Scrim sits above the page but below the sheet and floating capsule controls.
        val scrimProgress by animateFloatAsState(
            targetValue = if (sheet != null) 1f else 0f,
            animationSpec = tween(durationMillis = 260),
            label = "scrim",
        )
        if (scrimProgress > 0.001f) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(colorScheme.scrim.copy(alpha = 0.32f * scrimProgress))
                    .then(
                        if (sheet != null) {
                            Modifier.pointerInput(Unit) {
                                detectTapGestures { closeSheet() }
                            }
                        } else {
                            Modifier
                        },
                    ),
            )
        }

        // Bottom overlay: sheet first (behind), floating controls second (in front).
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .imePadding(),
        ) {
            AnimatedVisibility(
                visible = sheet != null,
                modifier = Modifier.align(Alignment.BottomCenter),
                enter = slideInVertically(
                    animationSpec = MaterialTheme.motionScheme.defaultSpatialSpec(),
                    initialOffsetY = { fullHeight -> fullHeight },
                ) + fadeIn(animationSpec = MaterialTheme.motionScheme.defaultEffectsSpec()),
                exit = slideOutVertically(
                    animationSpec = MaterialTheme.motionScheme.defaultSpatialSpec(),
                    targetOffsetY = { fullHeight -> fullHeight },
                ) + fadeOut(animationSpec = MaterialTheme.motionScheme.defaultEffectsSpec()),
            ) {
                when (val current = retainedSheet) {
                    is SheetContent.TabActions -> BottomSheetSurface(
                        content = current,
                        onSubmitUrl = { input ->
                            if (controller.submitUrl(input)) closeSheet()
                        },
                        onBack = {
                            closeSheet()
                            controller.goBack(current.tabId)
                        },
                        onForward = {
                            closeSheet()
                            controller.goForward(current.tabId)
                        },
                        onToggleFavorite = {
                            closeSheet()
                            controller.toggleFavorite(current.tabId)
                        },
                        onShare = {
                            closeSheet()
                            controller.sharePage(current.tabId)
                        },
                        onReadingMode = {
                            closeSheet()
                            controller.openReadingMode(current.tabId)
                        },
                        onCloseTab = {
                            closeSheet()
                            controller.closeTab(current.tabId)
                        },
                    )

                    SheetContent.NewTab -> BottomSheetSurface(
                        content = SheetContent.NewTab,
                        onSubmitUrl = { input ->
                            if (controller.submitUrl(input)) closeSheet()
                        },
                        onBack = {},
                        onForward = {},
                        onToggleFavorite = {},
                        onShare = {},
                        onReadingMode = {},
                        onCloseTab = {},
                    )

                    null -> Unit
                }
            }

            AnimatedVisibility(
                visible = !controller.controlsHidden || sheet != null,
                modifier = Modifier.align(Alignment.BottomCenter),
                enter = slideInVertically(
                    animationSpec = MaterialTheme.motionScheme.defaultSpatialSpec(),
                    initialOffsetY = { height -> height / 3 },
                ) + fadeIn(animationSpec = MaterialTheme.motionScheme.defaultEffectsSpec()),
                exit = slideOutVertically(
                    animationSpec = MaterialTheme.motionScheme.defaultSpatialSpec(),
                    targetOffsetY = { height -> height / 3 },
                ) + fadeOut(animationSpec = MaterialTheme.motionScheme.defaultEffectsSpec()),
            ) {
                BottomControls(
                    tabs = tabs,
                    activeTabId = controller.activeTabId,
                    isNewTabSheetOpen = sheet is SheetContent.NewTab,
                    onTabClick = tabClicked,
                    onTabLongClick = tabLongClicked,
                    onPlusClick = plusClicked,
                )
            }
        }
    }
}

@Composable
private fun BrowserViewport(
    tab: BrowserTab,
    modifier: Modifier = Modifier,
) {
    AndroidView(
        factory = { ctx -> FrameLayout(ctx) },
        modifier = modifier,
        update = { frame ->
            val webView = tab.webView
            if (webView == null) {
                frame.removeAllViews()
                return@AndroidView
            }
            if (webView.parent !== frame) {
                (webView.parent as? ViewGroup)?.removeView(webView)
                frame.removeAllViews()
                frame.addView(
                    webView,
                    FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT,
                    ),
                )
            }
        },
    )
}
