@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.habitat.companion.v3.core.design.components

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.habitat.companion.v3.core.design.theme.HabitatMotion

/**
 * Isolates experimental Material 3 Expressive components strictly inside core/design/
 * so @OptIn(ExperimentalMaterial3ExpressiveApi::class) never leaks into feature screens.
 */
@Composable
fun HabitatBossProgressBar(
    progress: Float,
    color: Color,
    trackColor: Color = MaterialTheme.colorScheme.surfaceContainerHighest,
    modifier: Modifier = Modifier
) {
    val reducedMotion = HabitatMotion.isReducedMotion()
    LinearWavyProgressIndicator(
        progress = { progress.coerceIn(0f, 1f) },
        modifier = modifier
            .fillMaxWidth()
            .height(10.dp),
        color = color,
        trackColor = trackColor,
        amplitude = { p -> if (reducedMotion || p <= 0f) 0f else 1f }
    )
}

@Composable
fun HabitatExpressiveLoader(modifier: Modifier = Modifier) {
    LoadingIndicator(modifier = modifier)
}
