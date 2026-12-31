package com.glide.browser.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.unit.dp

/**
 * Indicator shown while pulling at the top of a page. It morphs into the
 * Material 3 Expressive wavy loading indicator while the page reloads.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun PullRefreshIndicator(
    progress: Float,
    refreshing: Boolean,
    modifier: Modifier = Modifier,
) {
    AnimatedVisibility(
        visible = progress > 0.001f || refreshing,
        modifier = modifier,
        enter = fadeIn(animationSpec = tween(160)) + scaleIn(
            initialScale = 0.6f,
            animationSpec = tween(200),
        ),
        exit = fadeOut(animationSpec = tween(180)) + scaleOut(
            targetScale = 0.6f,
            animationSpec = tween(180),
        ),
    ) {
        val animatedProgress by animateFloatAsState(
            targetValue = if (refreshing) 1f else progress.coerceIn(0f, 1f),
            animationSpec = tween(durationMillis = 90),
            label = "pullProgress",
        )
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            contentColor = MaterialTheme.colorScheme.primary,
            tonalElevation = 3.dp,
            shadowElevation = 3.dp,
            modifier = Modifier.size(48.dp),
        ) {
            Box(
                modifier = Modifier.fillMaxSize().padding(11.dp),
                contentAlignment = Alignment.Center,
            ) {
                if (refreshing) {
                    LoadingIndicator(
                        modifier = Modifier.fillMaxSize(),
                        color = MaterialTheme.colorScheme.primary,
                    )
                } else {
                    CircularProgressIndicator(
                        progress = { animatedProgress },
                        modifier = Modifier.fillMaxSize(),
                        color = MaterialTheme.colorScheme.primary,
                        trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                        strokeWidth = 3.dp,
                        strokeCap = StrokeCap.Round,
                    )
                }
            }
        }
    }
}
