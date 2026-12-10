package com.example.ui.components

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetState
import androidx.compose.material3.SheetValue
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SavioModalBottomSheet(
    onDismissRequest: () -> Unit,
    shape: Shape,
    containerColor: Color,
    tonalElevation: Dp = 0.dp,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    val screenHeight = with(LocalDensity.current) { LocalConfiguration.current.screenHeightDp.dp.toPx() }
    val dismissDistance = rememberUpdatedState(screenHeight / 3f)
    val sheetHeight = remember { mutableIntStateOf(0) }
    val positionalThreshold = remember {
        {
            // A short sheet must still be dismissible within its available travel.
            minOf(dismissDistance.value, sheetHeight.intValue * 0.9f).coerceAtLeast(1f)
        }
    }
    val velocityThreshold = { Float.POSITIVE_INFINITY }
    val sheetState = rememberSaveable(
        saver = SheetState.Saver(true, positionalThreshold, velocityThreshold, { true }, false)
    ) {
        SheetState(
            skipPartiallyExpanded = true,
            positionalThreshold = positionalThreshold,
            velocityThreshold = velocityThreshold,
            initialValue = SheetValue.Hidden
        )
    }
    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        modifier = modifier.onSizeChanged { sheetHeight.intValue = it.height },
        sheetState = sheetState,
        shape = shape,
        containerColor = containerColor,
        tonalElevation = tonalElevation,
        content = content
    )
}
