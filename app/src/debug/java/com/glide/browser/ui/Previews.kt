package com.glide.browser.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.glide.browser.browser.BrowserTab
import com.glide.browser.data.ReaderArticle
import com.glide.browser.data.ReaderBlock
import com.glide.browser.data.ReaderBlockType
import com.glide.browser.ui.theme.GlideTheme

private fun previewTab(id: Long, title: String, url: String = ""): BrowserTab =
    BrowserTab(id, url).apply {
        this.title = title
        canGoBack = id > 1L
    }

@Composable
private fun PreviewPage(title: String) {
    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        Column(Modifier.padding(24.dp)) {
            Spacer(Modifier.height(28.dp))
            Text(title, style = MaterialTheme.typography.headlineMedium)
            Spacer(Modifier.height(12.dp))
            Text(
                "A page is open behind the browser controls.",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun PreviewChrome(
    tabs: List<BrowserTab>,
    activeTabId: Long,
    isNewTabSheetOpen: Boolean = false,
    sheet: SheetContent? = null,
    pageTitle: String = "Glide",
    reader: ReaderArticle? = null,
) {
    GlideTheme {
        val scheme = MaterialTheme.colorScheme
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(scheme.surface),
        ) {
            if (reader != null) {
                ReaderMode(
                    article = reader,
                    onClose = {},
                    onScrolled = { _, _, _, _ -> },
                    modifier = Modifier.fillMaxSize(),
                )
            } else if (tabs.firstOrNull { it.id == activeTabId }?.isBlank == true) {
                StartPage(modifier = Modifier.fillMaxSize())
            } else {
                PreviewPage(title = pageTitle)
            }

            if (sheet != null) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(scheme.scrim.copy(alpha = 0.32f)),
                )
            }

            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth(),
            ) {
                if (sheet != null) {
                    BottomSheetSurface(
                        content = sheet,
                        onSubmitUrl = { },
                        onBack = {},
                        onForward = {},
                        onToggleFavorite = {},
                        onShare = {},
                        onReadingMode = {},
                        onCloseTab = {},
                        modifier = Modifier.align(Alignment.BottomCenter),
                    )
                }
                BottomControls(
                    tabs = tabs,
                    activeTabId = activeTabId,
                    isNewTabSheetOpen = isNewTabSheetOpen,
                    onTabClick = {},
                    onTabLongClick = {},
                    onPlusClick = {},
                    modifier = Modifier.align(Alignment.BottomCenter),
                )
            }
        }
    }
}

@Preview(name = "Start page", widthDp = 390, heightDp = 844, showBackground = true)
@Composable
private fun StartPagePreview() {
    PreviewChrome(
        tabs = listOf(previewTab(1L, "New tab")),
        activeTabId = 1L,
    )
}

@Preview(name = "Three tabs", widthDp = 390, heightDp = 844, showBackground = true)
@Composable
private fun ThreeTabsPreview() {
    PreviewChrome(
        tabs = listOf(
            previewTab(1L, "Glide", "https://glide.example/"),
            previewTab(2L, "Material Design 3 – Wikipedia", "https://wikipedia.org/"),
            previewTab(3L, "Jetpack Compose | Android Developers", "https://developer.android.com/"),
        ),
        activeTabId = 2L,
        pageTitle = "Material Design 3",
    )
}

@Preview(name = "Many tabs scroll", widthDp = 360, heightDp = 780, showBackground = true)
@Composable
private fun ManyTabsPreview() {
    PreviewChrome(
        tabs = listOf(
            previewTab(1L, "Glide", "https://glide.example/"),
            previewTab(2L, "Wikipedia", "https://wikipedia.org/"),
            previewTab(3L, "Hacker News", "https://news.ycombinator.com/"),
            previewTab(4L, "The Verge", "https://theverge.com/"),
            previewTab(5L, "Android Developers", "https://developer.android.com/"),
            previewTab(6L, "Kotlin", "https://kotlinlang.org/"),
        ),
        activeTabId = 6L,
        pageTitle = "Kotlin",
    )
}

@Preview(name = "Tab actions sheet", widthDp = 390, heightDp = 844, showBackground = true)
@Composable
private fun TabActionsSheetPreview() {
    PreviewChrome(
        tabs = listOf(
            previewTab(1L, "Glide", "https://glide.example/"),
            previewTab(2L, "Material Design 3 – Wikipedia", "https://wikipedia.org/"),
        ),
        activeTabId = 2L,
        sheet = SheetContent.TabActions(
            tabId = 2L,
            canGoBack = true,
            canGoForward = true,
            hasPage = true,
            isFavorite = false,
            canClose = true,
        ),
        pageTitle = "Material Design 3",
    )
}

@Preview(name = "New tab sheet", widthDp = 390, heightDp = 844, showBackground = true)
@Composable
private fun NewTabSheetPreview() {
    PreviewChrome(
        tabs = listOf(
            previewTab(1L, "Glide", "https://glide.example/"),
            previewTab(2L, "New tab"),
        ),
        activeTabId = 2L,
        isNewTabSheetOpen = true,
        sheet = SheetContent.NewTab,
        pageTitle = "Glide",
    )
}

@Preview(name = "Reading mode", widthDp = 390, heightDp = 844, showBackground = true)
@Composable
private fun ReadingModePreview() {
    PreviewChrome(
        tabs = listOf(previewTab(1L, "The Quiet Web", "https://example.org/story")),
        activeTabId = 1L,
        reader = ReaderArticle(
            title = "The Quiet Web",
            byline = "By Alex Rivera",
            siteName = "example.org",
            blocks = listOf(
                ReaderBlock(ReaderBlockType.Heading, "A calmer way to read"),
                ReaderBlock(
                    ReaderBlockType.Paragraph,
                    "Reading mode keeps the words and drops the clutter. The page becomes a single column of text with comfortable spacing and a clear hierarchy.",
                ),
                ReaderBlock(
                    ReaderBlockType.Quote,
                    "Good tools get out of the way when the content matters most.",
                ),
                ReaderBlock(ReaderBlockType.Subheading, "Details that help"),
                ReaderBlock(
                    ReaderBlockType.ListItem,
                    "Large body text with generous line height.",
                ),
                ReaderBlock(
                    ReaderBlockType.ListItem,
                    "The floating capsule stays close to the thumb.",
                ),
                ReaderBlock(
                    ReaderBlockType.Paragraph,
                    "When you are finished, close reading mode to return to the full page.",
                ),
            ),
        ),
    )
}
