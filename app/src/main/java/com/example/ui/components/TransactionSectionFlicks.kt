package com.example.ui.components

import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.lazy.LazyLayoutScrollScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import com.example.ui.theme.rememberIsReducedMotion

@Composable
internal fun Modifier.transactionSectionFlicks(
    state: LazyListState,
    headerIndex: Int
): Modifier {
    val threshold = with(LocalDensity.current) { 4500.dp.toPx() }
    val reducedMotion = rememberIsReducedMotion()
    val connection = remember(state, headerIndex, threshold, reducedMotion) {
        TransactionSectionFlicks(state, headerIndex, threshold, reducedMotion)
    }
    return pointerInput(connection) {
        awaitEachGesture {
            // Observe without consuming taps, row swipes or the list's own drag.
            awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            connection.recordStart()
        }
    }.nestedScroll(connection)
}

private class TransactionSectionFlicks(
    private val state: LazyListState,
    private val headerIndex: Int,
    private val threshold: Float,
    private val reducedMotion: Boolean
) : NestedScrollConnection {
    private var startIndex = 0
    private var startOffset = 0

    fun recordStart() {
        startIndex = state.firstVisibleItemIndex
        startOffset = state.firstVisibleItemScrollOffset
    }

    override suspend fun onPreFling(available: Velocity): Velocity {
        // A finger may already have crossed the heading by the time it lifts.
        val target = when {
            available.y <= -threshold && startIndex < headerIndex -> headerIndex
            available.y >= threshold -> {
                val inRows = startIndex > headerIndex || (startIndex == headerIndex && startOffset > 0)
                if (inRows) headerIndex else 0
            }
            else -> return Velocity.Zero
        }
        if (reducedMotion) {
            state.scrollToItem(target)
        } else {
            // From deep in the ledger, animate only the final screen of rows.
            val visibleCount = state.layoutInfo.visibleItemsInfo.size.coerceAtLeast(1)
            if (target == headerIndex && state.firstVisibleItemIndex > target + 2 * visibleCount) {
                state.scrollToItem(target + visibleCount)
            }
            if (target == 0) state.glideToSummary() else state.animateScrollToItem(target)
            // Fractional drag distance can leave the previous item showing by one pixel.
            if (state.canScrollForward &&
                (state.firstVisibleItemIndex != target || state.firstVisibleItemScrollOffset != 0)
            ) {
                state.scrollToItem(target)
            }
        }
        return Velocity(0f, available.y)
    }
}

// The short rows near Transactions underestimate the height of the summary cards.
// Keep one easing curve and update the remaining distance as each card is measured.
private suspend fun LazyListState.glideToSummary() {
    if (!canScrollBackward) return
    scroll {
        val list = LazyLayoutScrollScope(this@glideToSummary, this)
        var previous = 0f
        animate(0f, 1f, animationSpec = tween(360, easing = LinearOutSlowInEasing)) { progress, _ ->
            if (progress > previous) {
                val fraction = (progress - previous) / (1f - previous)
                scrollBy(list.calculateDistanceTo(0) * fraction)
                previous = progress
            }
        }
    }
}
