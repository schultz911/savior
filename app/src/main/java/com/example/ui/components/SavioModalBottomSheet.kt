package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetState
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import com.example.ui.theme.GlassCardBorder
import com.example.ui.theme.GlassSurfaceTranslucent
import com.example.ui.theme.SavioSlateBody

internal val LocalSavioLightStatusBars = staticCompositionLocalOf<Boolean?> { null }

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
    val statusBars = WindowInsets.statusBars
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
        modifier = Modifier
            .layout { measurable, constraints ->
                // Keep the dialog surface below the status bar without changing short sheets.
                val inset = statusBars.getTop(this)
                val maxHeight = if (constraints.hasBoundedHeight) {
                    (constraints.maxHeight - inset).coerceAtLeast(constraints.minHeight)
                } else constraints.maxHeight
                val sheet = measurable.measure(constraints.copy(maxHeight = maxHeight))
                val top = if (sheet.height == maxHeight) {
                    inset.coerceAtMost(constraints.maxHeight - sheet.height)
                } else 0
                layout(sheet.width, sheet.height + top) { sheet.placeRelative(0, top) }
            }
            .then(modifier)
            .onSizeChanged { sheetHeight.intValue = it.height },
        sheetState = sheetState,
        shape = shape,
        containerColor = containerColor,
        tonalElevation = tonalElevation,
    ) {
        val lightStatusBars = LocalSavioLightStatusBars.current
        val view = LocalView.current
        SideEffect {
            val window = (view.parent as? DialogWindowProvider)?.window
            if (window != null && lightStatusBars != null) {
                WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = lightStatusBars
            }
        }
        content()
    }
}

@Composable
internal fun SavioSheetCloseButton(onDismiss: () -> Unit) {
    Surface(
        shape = CircleShape,
        color = GlassSurfaceTranslucent,
        border = BorderStroke(1.dp, GlassCardBorder),
        modifier = Modifier.size(48.dp)
    ) {
        IconButton(onClick = onDismiss) {
            Icon(
                imageVector = Icons.Default.Close,
                contentDescription = "Close",
                tint = SavioSlateBody,
                modifier = Modifier.size(16.dp)
            )
        }
    }
}
