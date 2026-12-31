package com.glide.browser.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.glide.browser.data.ReaderArticle
import com.glide.browser.data.ReaderBlock
import com.glide.browser.data.ReaderBlockType

@Composable
fun ReaderMode(
    article: ReaderArticle,
    onClose: () -> Unit,
    onScrolled: (Int, Int, Int, Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme
    val typography = MaterialTheme.typography
    val listState = rememberLazyListState()
    val currentOnScrolled by rememberUpdatedState(onScrolled)

    LaunchedEffect(article) {
        listState.scrollToItem(0)
    }

    LaunchedEffect(listState) {
        var previousIndex = 0
        var previousOffset = 0
        snapshotFlow { listState.firstVisibleItemIndex to listState.firstVisibleItemScrollOffset }
            .collect { (index, offset) ->
                currentOnScrolled(index, offset, previousIndex, previousOffset)
                previousIndex = index
                previousOffset = offset
            }
    }

    Surface(
        modifier = modifier.fillMaxSize(),
        color = colorScheme.surface,
        contentColor = colorScheme.onSurface,
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 24.dp, end = 24.dp, top = 12.dp, bottom = 168.dp),
        ) {
            item(key = "reader_header") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Reading mode",
                        style = typography.labelLarge,
                        color = colorScheme.primary,
                        modifier = Modifier.weight(1f),
                    )
                    FilledTonalButton(onClick = onClose) {
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("Close")
                    }
                }
                Spacer(Modifier.height(20.dp))
                Text(
                    text = article.title,
                    style = typography.headlineMedium,
                    color = colorScheme.onSurface,
                )
                val meta = listOfNotNull(article.byline, article.siteName)
                    .filter { it.isNotBlank() }
                    .distinct()
                    .joinToString(" · ")
                if (meta.isNotEmpty()) {
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = meta,
                        style = typography.labelLarge,
                        color = colorScheme.onSurfaceVariant,
                    )
                }
                HorizontalDivider(modifier = Modifier.padding(top = 20.dp, bottom = 16.dp))
            }

            if (article.blocks.isEmpty()) {
                item(key = "reader_empty") {
                    Text(
                        text = "No readable article was found on this page.",
                        style = typography.bodyLarge,
                        color = colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                article.blocks.forEachIndexed { index, block ->
                    item(key = "block_$index") {
                        ReaderBlockView(block)
                    }
                }
            }
        }
    }
}

@Composable
private fun ReaderBlockView(block: ReaderBlock) {
    val colorScheme = MaterialTheme.colorScheme
    val typography = MaterialTheme.typography
    when (block.type) {
        ReaderBlockType.Heading -> Text(
            text = block.text,
            style = typography.titleLarge,
            color = colorScheme.onSurface,
            modifier = Modifier.padding(top = 16.dp, bottom = 6.dp),
        )

        ReaderBlockType.Subheading -> Text(
            text = block.text,
            style = typography.titleMedium,
            color = colorScheme.onSurface,
            modifier = Modifier.padding(top = 12.dp, bottom = 4.dp),
        )

        ReaderBlockType.Paragraph -> Text(
            text = block.text,
            style = typography.bodyLarge.copy(lineHeight = 28.sp),
            color = colorScheme.onSurface,
            modifier = Modifier.padding(bottom = 14.dp),
        )

        ReaderBlockType.Quote -> Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min)
                .padding(vertical = 6.dp, horizontal = 0.dp),
        ) {
            Box(
                modifier = Modifier
                    .width(3.dp)
                    .fillMaxHeight()
                    .background(colorScheme.primary, MaterialTheme.shapes.extraSmall),
            )
            Spacer(Modifier.width(14.dp))
            Text(
                text = block.text,
                style = typography.bodyLarge.copy(
                    fontStyle = FontStyle.Italic,
                    lineHeight = 27.sp,
                ),
                color = colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .weight(1f)
                    .padding(bottom = 8.dp),
            )
        }

        ReaderBlockType.ListItem -> Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 10.dp),
        ) {
            Text(
                text = "•",
                style = typography.bodyLarge,
                color = colorScheme.primary,
                modifier = Modifier.padding(end = 12.dp),
            )
            Text(
                text = block.text,
                style = typography.bodyLarge.copy(lineHeight = 27.sp),
                color = colorScheme.onSurface,
                modifier = Modifier.weight(1f),
            )
        }
    }
}
