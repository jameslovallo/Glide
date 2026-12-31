package com.glide.browser.ui

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.glide.browser.R

sealed interface SheetContent {
    data class TabActions(
        val tabId: Long,
        val canGoBack: Boolean,
        val canGoForward: Boolean,
        val hasPage: Boolean,
        val isFavorite: Boolean,
        val canClose: Boolean,
    ) : SheetContent

    data object NewTab : SheetContent
}

/**
 * Custom bottom sheet that is drawn in the same hierarchy as the page and
 * below the floating capsule controls, so it slides out from behind them.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)
@Composable
fun BottomSheetSurface(
    content: SheetContent,
    onSubmitUrl: (String) -> Unit,
    onBack: () -> Unit,
    onForward: () -> Unit,
    onToggleFavorite: () -> Unit,
    onShare: () -> Unit,
    onReadingMode: () -> Unit,
    onCloseTab: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            // Keeps taps on blank sheet space from falling through to the scrim.
            .pointerInput(Unit) { detectTapGestures { } },
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        contentColor = MaterialTheme.colorScheme.onSurface,
        tonalElevation = 1.dp,
        shadowElevation = 1.dp,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState()),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp, bottom = 2.dp),
                contentAlignment = Alignment.Center,
            ) {
                BottomSheetDefaults.DragHandle()
            }

            when (content) {
                is SheetContent.TabActions -> TabActionsContent(
                    content = content,
                    onBack = onBack,
                    onForward = onForward,
                    onToggleFavorite = onToggleFavorite,
                    onShare = onShare,
                    onReadingMode = onReadingMode,
                    onCloseTab = onCloseTab,
                )

                SheetContent.NewTab -> NewTabContent(onSubmitUrl = onSubmitUrl)
            }

            // Keeps the sheet's controls clear of the floating capsule and plus button.
            Spacer(Modifier.height(BrowserDimens.SheetCapsuleGap + BrowserDimens.ControlsReserve))
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)
@Composable
private fun TabActionsContent(
    content: SheetContent.TabActions,
    onBack: () -> Unit,
    onForward: () -> Unit,
    onToggleFavorite: () -> Unit,
    onShare: () -> Unit,
    onReadingMode: () -> Unit,
    onCloseTab: () -> Unit,
) {
    val readingModeIcon = ImageVector.vectorResource(R.drawable.ic_reading_mode)
    val starOutlineIcon = ImageVector.vectorResource(R.drawable.ic_star_outline)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .padding(top = 4.dp, bottom = 8.dp),
    ) {
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            SheetActionButton(
                icon = Icons.AutoMirrored.Filled.ArrowBack,
                label = "Back",
                enabled = content.canGoBack,
                onClick = onBack,
            )
            SheetActionButton(
                icon = Icons.AutoMirrored.Filled.ArrowForward,
                label = "Forward",
                enabled = content.canGoForward,
                onClick = onForward,
            )
            SheetActionButton(
                icon = if (content.isFavorite) Icons.Filled.Star else starOutlineIcon,
                label = if (content.isFavorite) "Remove favorite" else "Add to favorites",
                enabled = content.hasPage,
                onClick = onToggleFavorite,
            )
            SheetActionButton(
                icon = Icons.Outlined.Share,
                label = "Share",
                enabled = content.hasPage,
                onClick = onShare,
            )
            SheetActionButton(
                icon = readingModeIcon,
                label = "Reading mode",
                enabled = content.hasPage,
                onClick = onReadingMode,
            )
            SheetActionButton(
                icon = Icons.Outlined.Close,
                label = "Close tab",
                enabled = content.canClose,
                onClick = onCloseTab,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun SheetActionButton(
    icon: ImageVector,
    label: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val height = ButtonDefaults.MinHeight
    FilledTonalButton(
        onClick = onClick,
        shapes = ButtonDefaults.shapesFor(height),
        enabled = enabled,
        contentPadding = ButtonDefaults.contentPaddingFor(height, hasStartIcon = true),
        modifier = Modifier.heightIn(min = height),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            modifier = Modifier.size(ButtonDefaults.iconSizeFor(height)),
        )
        Spacer(Modifier.width(ButtonDefaults.iconSpacingFor(height)))
        Text(
            text = label,
            style = ButtonDefaults.textStyleFor(height),
            maxLines = 1,
        )
    }
}

@Composable
private fun NewTabContent(
    onSubmitUrl: (String) -> Unit,
) {
    var query by rememberSaveable { mutableStateOf("") }
    val focusRequester = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    val submit: () -> Unit = { onSubmitUrl(query) }

    LaunchedEffect(Unit) {
        withFrameNanos { }
        focusRequester.requestFocus()
        keyboard?.show()
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .padding(top = 4.dp, bottom = 8.dp),
    ) {
        OutlinedTextField(
            value = query,
            onValueChange = { value -> query = value.replace('\n', ' ') },
            modifier = Modifier
                .fillMaxWidth()
                .focusRequester(focusRequester),
            singleLine = true,
            shape = CircleShape,
            placeholder = { Text("Search or type URL") },
            leadingIcon = {
                Icon(
                    imageVector = Icons.Outlined.Search,
                    contentDescription = null,
                )
            },
            trailingIcon = {
                IconButton(
                    onClick = submit,
                    enabled = query.isNotBlank(),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                        contentDescription = "Go",
                    )
                }
            },
            keyboardOptions = KeyboardOptions(
                autoCorrectEnabled = false,
                keyboardType = KeyboardType.Uri,
                imeAction = ImeAction.Go,
            ),
            keyboardActions = KeyboardActions(onGo = { submit() }),
        )
    }
}
