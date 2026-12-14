package com.example

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.ui.components.filterChipScroll
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class FilterChipScrollTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun fadeIsConfinedToEightDpOnScrollableSidesOnly() {
        val direction = mutableStateOf(LayoutDirection.Ltr)
        val overflow = mutableStateOf(true)
        compose.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides direction.value) {
                Box(Modifier.testTag("edges").width(120.dp).background(Color.Black)) {
                    Box(Modifier.width(120.dp).filterChipScroll(rememberScrollState())) {
                        Box(Modifier.width(if (overflow.value) 200.dp else 120.dp)
                            .height(32.dp).background(Color.White))
                    }
                }
            }
        }
        val row = compose.onNodeWithTag("edges")
        fun checkEdges(left: Boolean, right: Boolean) {
            val pixels = row.captureToImage().toPixelMap()
            val y = pixels.height / 2
            val inset = with(compose.density) { 8.dp.roundToPx() }
            assertTrue((pixels[0, y].red < 0.15f) == left)
            assertTrue((pixels[pixels.width - 1, y].red < 0.15f) == right)
            assertTrue((inset until pixels.width - inset).all { pixels[it, y].red > 0.98f })
        }
        checkEdges(left = false, right = true)
        row.performTouchInput { swipeLeft() }
        checkEdges(left = true, right = false)
        compose.runOnIdle { direction.value = LayoutDirection.Rtl }
        checkEdges(left = false, right = true)
        compose.runOnIdle { overflow.value = false }
        checkEdges(left = false, right = false)
    }
}
