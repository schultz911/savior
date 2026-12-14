package com.example.ui.components

import android.os.Build
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.layer.CompositingStrategy as LayerCompositingStrategy
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.data.ExpenseEntity
import com.example.ui.theme.SavioForestInk
import com.example.ui.theme.SavioForestMuted
import com.example.ui.theme.SavioForestSurface
import com.example.ui.theme.SavioPistachio
import kotlinx.coroutines.launch

private val LeadingDissolveWidth = 38.dp
private val TrailingDissolveWidth = 84.dp
private val EdgeBlurRadius = 5.5.dp
private val TrailingActionClearance = 48.dp

@Composable
fun MonthSelector(
    selectedMonthKey: String,
    availableMonthKeys: List<String>,
    onSelectMonth: (String) -> Unit,
    onForestSurface: Boolean = false,
    modifier: Modifier = Modifier
) {
    val scrollState = rememberScrollState()
    val scope = rememberCoroutineScope()
    val selectedChip = remember { BringIntoViewRequester() }
    val rawLayer = rememberGraphicsLayer()
    val sharpLayer = rememberGraphicsLayer()
    val blurredSourceLayer = rememberGraphicsLayer()
    val blurredMaskedLayer = rememberGraphicsLayer()

    LaunchedEffect(selectedMonthKey, availableMonthKeys, scrollState.viewportSize) {
        if (scrollState.viewportSize > 0 && selectedMonthKey in availableMonthKeys) {
            selectedChip.bringIntoView()
        }
    }

    val hasOverflow = scrollState.viewportSize > 0 && (scrollState.canScrollForward || scrollState.canScrollBackward)
    val leadingFade by animateFloatAsState(
        targetValue = if (scrollState.viewportSize > 0 && scrollState.canScrollBackward) 1f else 0f,
        animationSpec = tween(durationMillis = 180),
        label = "month_leading_dissolve"
    )
    val trailingFade by animateFloatAsState(
        targetValue = if (scrollState.viewportSize > 0 && scrollState.canScrollForward) 1f else 0f,
        animationSpec = tween(durationMillis = 180),
        label = "month_trailing_dissolve"
    )

    Box(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .drawWithContent {
                    val hasEdgeFade = leadingFade > 0.001f || trailingFade > 0.001f
                    if (!hasEdgeFade || size.width <= 0f || size.height <= 0f) {
                        drawContent()
                        return@drawWithContent
                    }

                    val leftFrac = ((LeadingDissolveWidth.toPx() * leadingFade) / size.width).coerceIn(0f, 0.25f)
                    val rightFrac = ((TrailingDissolveWidth.toPx() * trailingFade) / size.width).coerceIn(0f, 0.45f)
                    val isRtl = layoutDirection == LayoutDirection.Rtl
                    val startX = if (isRtl) size.width else 0f
                    val endX = if (isRtl) 0f else size.width

                    rawLayer.record {
                        this@drawWithContent.drawContent()
                    }

                    // Pass 1: Crisp interior smoothly dissolving before reaching the edge/chevron.
                    val sharpStops = buildList {
                        if (leftFrac > 0.001f) {
                            add(0f to Color.Transparent)
                            add((leftFrac * 0.25f) to Color.Transparent)
                            add((leftFrac * 0.55f) to Color.Black.copy(alpha = 0.26f))
                            add((leftFrac * 0.82f) to Color.Black.copy(alpha = 0.72f))
                            add(leftFrac to Color.Black)
                        } else {
                            add(0f to Color.Black)
                        }
                        if (rightFrac > 0.001f) {
                            add((1f - rightFrac) to Color.Black)
                            add((1f - rightFrac * 0.78f) to Color.Black.copy(alpha = 0.62f))
                            add((1f - rightFrac * 0.54f) to Color.Black.copy(alpha = 0.18f))
                            add((1f - rightFrac * 0.34f) to Color.Transparent)
                            add(1f to Color.Transparent)
                        } else {
                            add(1f to Color.Black)
                        }
                    }.toTypedArray()

                    sharpLayer.compositingStrategy = LayerCompositingStrategy.Offscreen
                    sharpLayer.record {
                        drawLayer(rawLayer)
                        drawRect(
                            brush = Brush.horizontalGradient(
                                colorStops = sharpStops,
                                startX = startX,
                                endX = endX
                            ),
                            blendMode = BlendMode.DstIn
                        )
                    }
                    drawLayer(sharpLayer)

                    // Pass 2 (API 31+): Energy-conserving optical blur feathering through the dissolve ramp.
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        val blurPx = EdgeBlurRadius.toPx()
                        blurredSourceLayer.renderEffect = BlurEffect(blurPx, blurPx, TileMode.Decal)
                        blurredSourceLayer.record {
                            drawLayer(rawLayer)
                        }

                        val blurBellStops = buildList {
                            if (leftFrac > 0.001f) {
                                add(0f to Color.Transparent)
                                add((leftFrac * 0.16f) to Color.Black.copy(alpha = 0.14f))
                                add((leftFrac * 0.44f) to Color.Black.copy(alpha = 0.28f))
                                add((leftFrac * 0.76f) to Color.Black.copy(alpha = 0.12f))
                                add(leftFrac to Color.Transparent)
                            } else {
                                add(0f to Color.Transparent)
                            }
                            if (rightFrac > 0.001f) {
                                add((1f - rightFrac) to Color.Transparent)
                                add((1f - rightFrac * 0.78f) to Color.Black.copy(alpha = 0.22f))
                                add((1f - rightFrac * 0.54f) to Color.Black.copy(alpha = 0.32f))
                                add((1f - rightFrac * 0.30f) to Color.Black.copy(alpha = 0.12f))
                                add((1f - rightFrac * 0.14f) to Color.Transparent)
                                add(1f to Color.Transparent)
                            } else {
                                add(1f to Color.Transparent)
                            }
                        }.toTypedArray()

                        blurredMaskedLayer.compositingStrategy = LayerCompositingStrategy.Offscreen
                        blurredMaskedLayer.record {
                            drawLayer(blurredSourceLayer)
                            drawRect(
                                brush = Brush.horizontalGradient(
                                    colorStops = blurBellStops,
                                    startX = startX,
                                    endX = endX
                                ),
                                blendMode = BlendMode.DstIn
                            )
                        }
                        drawLayer(blurredMaskedLayer)
                    }
                }
                .horizontalScroll(scrollState)
                .padding(
                    start = 2.dp,
                    top = 2.dp,
                    bottom = 2.dp,
                    end = if (hasOverflow) TrailingActionClearance else 2.dp
                ),
            horizontalArrangement = Arrangement.spacedBy(SelectorGap),
            verticalAlignment = Alignment.CenterVertically
        ) {
            for (monthKey in availableMonthKeys) {
                val isSelected = monthKey == selectedMonthKey
                val label = ExpenseEntity.formatMonthDisplay(monthKey)

                FilterChip(
                    selected = isSelected,
                    onClick = { onSelectMonth(monthKey) },
                    label = {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                        )
                    },
                    shape = RoundedCornerShape(20.dp),
                    colors = if (onForestSurface) {
                        FilterChipDefaults.filterChipColors(
                            containerColor = Color.Transparent,
                            labelColor = SavioForestMuted,
                            selectedContainerColor = SavioForestSurface,
                            selectedLabelColor = SavioForestInk
                        )
                    } else {
                        FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    },
                    border = if (onForestSurface) {
                        BorderStroke(
                            width = 1.dp,
                            color = if (isSelected) SavioPistachio.copy(alpha = 0.45f) else Color.White.copy(alpha = 0.14f)
                        )
                    } else {
                        FilterChipDefaults.filterChipBorder(enabled = true, selected = isSelected)
                    },
                    modifier = Modifier
                        .testTag("month_chip_$monthKey")
                        .then(if (isSelected) Modifier.bringIntoViewRequester(selectedChip) else Modifier)
                )
            }
        }

        if (hasOverflow) {
            val showOlder = scrollState.canScrollForward
            IconButton(
                onClick = {
                    scope.launch {
                        val page = scrollState.viewportSize * 0.8f
                        scrollState.animateScrollBy(if (showOlder) page else -page)
                    }
                },
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .testTag("ledger_month_page")
            ) {
                Icon(
                    imageVector = if (showOlder) {
                        Icons.AutoMirrored.Rounded.KeyboardArrowRight
                    } else {
                        Icons.AutoMirrored.Rounded.KeyboardArrowLeft
                    },
                    contentDescription = if (showOlder) "Show older months" else "Show newer months",
                    tint = if (onForestSurface) SavioForestInk else MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}
