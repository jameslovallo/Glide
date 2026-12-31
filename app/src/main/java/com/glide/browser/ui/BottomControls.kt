package com.glide.browser.ui

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.glide.browser.R
import com.glide.browser.browser.BrowserTab
import kotlin.math.roundToInt

object BrowserDimens {
    val CapsuleHeight: Dp = 56.dp
    val CapsuleElevation: Dp = 3.dp
    val ControlGap: Dp = 8.dp
    val MinTabWidth: Dp = 76.dp
    val ControlsBottomPadding: Dp = 12.dp
    val ControlsTopPadding: Dp = 8.dp
    val SheetCapsuleGap: Dp = 20.dp

    /** Height taken by the floating capsule row above the navigation bar inset. */
    val ControlsReserve: Dp = CapsuleHeight + ControlsBottomPadding
}

/**
 * Fixed bottom overlay: the tab capsule plus the plus button to its right.
 */
@Composable
fun BottomControls(
    tabs: List<BrowserTab>,
    activeTabId: Long,
    isNewTabSheetOpen: Boolean,
    onTabClick: (Long) -> Unit,
    onTabLongClick: (Long) -> Unit,
    onPlusClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(
                start = 12.dp,
                end = 12.dp,
                top = BrowserDimens.ControlsTopPadding,
                bottom = BrowserDimens.ControlsBottomPadding,
            ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(BrowserDimens.ControlGap),
    ) {
        TabCapsule(
            tabs = tabs,
            activeTabId = activeTabId,
            onTabClick = onTabClick,
            onTabLongClick = onTabLongClick,
            modifier = Modifier
                .weight(1f)
                .height(BrowserDimens.CapsuleHeight),
        )
        PlusButton(
            isClose = isNewTabSheetOpen,
            onClick = onPlusClick,
        )
    }
}

@Composable
private fun TabCapsule(
    tabs: List<BrowserTab>,
    activeTabId: Long,
    onTabClick: (Long) -> Unit,
    onTabLongClick: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainer,
        contentColor = MaterialTheme.colorScheme.onSurface,
        tonalElevation = BrowserDimens.CapsuleElevation,
        shadowElevation = BrowserDimens.CapsuleElevation,
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize().padding(4.dp)) {
            val count = tabs.size.coerceAtLeast(1)
            val fits = maxWidth / count.toFloat() >= BrowserDimens.MinTabWidth
            val scrollAnimation = MaterialTheme.motionScheme.defaultSpatialSpec<Float>()

            if (fits) {
                Row(modifier = Modifier.fillMaxSize()) {
                    tabs.forEach { tab ->
                        CapsuleTabItem(
                            tab = tab,
                            selected = tab.id == activeTabId,
                            onClick = { onTabClick(tab.id) },
                            onLongClick = { onTabLongClick(tab.id) },
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight(),
                        )
                    }
                }
            } else {
                val scrollState = rememberScrollState()
                val density = LocalDensity.current
                val activeIndex = tabs.indexOfFirst { it.id == activeTabId }.coerceAtLeast(0)

                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .horizontalScroll(scrollState),
                ) {
                    tabs.forEach { tab ->
                        CapsuleTabItem(
                            tab = tab,
                            selected = tab.id == activeTabId,
                            onClick = { onTabClick(tab.id) },
                            onLongClick = { onTabLongClick(tab.id) },
                            modifier = Modifier
                                .width(BrowserDimens.MinTabWidth)
                                .fillMaxHeight(),
                        )
                    }
                }

                LaunchedEffect(activeTabId, tabs.size, maxWidth) {
                    // Let the row measure before scrolling the active tab into view.
                    withFrameNanos { }
                    withFrameNanos { }
                    val itemPx = with(density) { BrowserDimens.MinTabWidth.toPx() }
                    val viewportPx = with(density) { maxWidth.toPx() }
                    val desired = activeIndex * itemPx - (viewportPx - itemPx) / 2f
                    val target = desired.roundToInt().coerceIn(0, scrollState.maxValue)
                    scrollState.animateScrollTo(
                        value = target,
                        animationSpec = scrollAnimation,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun CapsuleTabItem(
    tab: BrowserTab,
    selected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme
    val containerColor by androidx.compose.animation.animateColorAsState(
        targetValue = if (selected) colorScheme.secondaryContainer else Color.Transparent,
        animationSpec = tween(durationMillis = 220),
        label = "tabContainer",
    )
    val contentColor by androidx.compose.animation.animateColorAsState(
        targetValue = if (selected) colorScheme.onSecondaryContainer else colorScheme.onSurfaceVariant,
        animationSpec = tween(durationMillis = 220),
        label = "tabContent",
    )

    Box(
        modifier = modifier
            .padding(1.dp)
            .clip(CircleShape)
            .background(containerColor, CircleShape)
            .combinedClickable(
                onClickLabel = "Switch tab",
                role = Role.Tab,
                onLongClickLabel = "Tab actions",
                onLongClick = onLongClick,
                onClick = onClick,
            )
            .semantics { this.selected = selected }
            .padding(horizontal = 8.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Crossfade(
                targetState = tab.icon,
                animationSpec = MaterialTheme.motionScheme.defaultEffectsSpec(),
                label = "siteIcon",
            ) { icon ->
                TabIcon(icon = icon, tint = contentColor)
            }
            Spacer(Modifier.width(6.dp))
            Text(
                text = tab.displayTitle,
                color = contentColor,
                style = MaterialTheme.typography.labelLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun TabIcon(icon: ImageBitmap?, tint: Color) {
    if (icon != null) {
        Image(
            bitmap = icon,
            contentDescription = null,
            modifier = Modifier
                .size(20.dp)
                .clip(CircleShape),
            contentScale = ContentScale.Crop,
        )
    } else {
        Icon(
            painter = painterResource(R.drawable.ic_public),
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(20.dp),
        )
    }
}

@Composable
private fun PlusButton(
    isClose: Boolean,
    onClick: () -> Unit,
) {
    val rotation by animateFloatAsState(
        targetValue = if (isClose) 45f else 0f,
        animationSpec = MaterialTheme.motionScheme.defaultSpatialSpec(),
        label = "plusRotation",
    )
    FloatingActionButton(
        onClick = onClick,
        modifier = Modifier.size(56.dp),
    ) {
        Icon(
            imageVector = Icons.Filled.Add,
            contentDescription = if (isClose) "Close" else "New tab",
            modifier = Modifier
                .size(24.dp)
                .rotate(rotation),
        )
    }
}
