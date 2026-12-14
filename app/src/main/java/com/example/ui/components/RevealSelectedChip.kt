package com.example.ui.components

import androidx.compose.foundation.ScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

// BringIntoViewRequester would also move the vertical list whenever a chip row re-enters it.
@Composable
internal fun Modifier.revealSelectedChip(
    selected: Boolean,
    scroll: ScrollState,
    trailingClearance: Dp = 0.dp
): Modifier {
    if (!selected) return this
    var chip by remember { mutableStateOf<LayoutCoordinates?>(null) }
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val clearance = with(LocalDensity.current) { trailingClearance.roundToPx() }
    val viewport = scroll.viewportSize
    LaunchedEffect(chip, viewport, rtl, clearance) {
        val item = chip?.takeIf { it.isAttached && viewport > 0 } ?: return@LaunchedEffect
        val rowWidth = item.parentLayoutCoordinates?.size?.width ?: return@LaunchedEffect
        val left = item.positionInParent().x.roundToInt()
        val start = if (rtl) rowWidth - left - item.size.width else left
        val end = start + item.size.width + clearance
        when {
            start < scroll.value -> scroll.animateScrollTo(start)
            end > scroll.value + viewport -> scroll.animateScrollTo(end - viewport)
        }
    }
    return onGloballyPositioned { chip = it }
}
