@file:OptIn(ExperimentalMaterial3Api::class)

package com.habitat.companion.v3.core.design.components

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.habitat.companion.v3.core.design.theme.LocalHabitatColors
import com.habitat.companion.v3.core.design.theme.LocalHabitatStyleTokens

/**
 * Isolates ModalBottomSheet experimental opt-in strictly inside core/design/
 * and applies HabitatStyleTokens corner radius automatically.
 */
@Composable
fun HabitatBottomSheet(
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    val colors = LocalHabitatColors.current
    val tokens = LocalHabitatStyleTokens.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        sheetState = sheetState,
        containerColor = colors.elevated,
        shape = RoundedCornerShape(
            topStart = tokens.cardCornerRadiusDp + 6.dp,
            topEnd = tokens.cardCornerRadiusDp + 6.dp
        ),
        modifier = modifier,
        content = content
    )
}
