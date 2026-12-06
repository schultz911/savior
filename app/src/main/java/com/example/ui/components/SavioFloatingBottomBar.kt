package com.example.ui.components

import android.provider.Settings
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Insights
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.SavioScreenTab
import com.example.ui.theme.GlassBackground
import com.example.ui.theme.GlassCardBg
import com.example.ui.theme.GlassCardBorder
import com.example.ui.theme.SavioEmerald
import com.example.ui.theme.SavioEmeraldContainer
import com.example.ui.theme.SavioOnAccent
import com.example.ui.theme.SavioSlateMuted

@Composable
fun SavioFloatingBottomBar(
    currentTab: SavioScreenTab,
    onSelectTab: (SavioScreenTab) -> Unit,
    onAddTransaction: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val isReducedMotion = remember(context) {
        try {
            Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f
            ) == 0f
        } catch (_: Exception) {
            false
        }
    }

    // Track last active primary tab so indicator fades cleanly in place when visiting Settings
    var lastPrimaryIndex by remember { mutableIntStateOf(if (currentTab == SavioScreenTab.ANALYTICS) 1 else 0) }
    val isPrimaryTabActive = currentTab == SavioScreenTab.DASHBOARD || currentTab == SavioScreenTab.ANALYTICS
    if (currentTab == SavioScreenTab.DASHBOARD) {
        lastPrimaryIndex = 0
    } else if (currentTab == SavioScreenTab.ANALYTICS) {
        lastPrimaryIndex = 1
    }

    val slideProgress by animateFloatAsState(
        targetValue = lastPrimaryIndex.toFloat(),
        animationSpec = if (isReducedMotion) {
            snap()
        } else {
            spring(
                dampingRatio = Spring.DampingRatioNoBouncy,
                stiffness = 420f
            )
        },
        label = "bottom_nav_indicator_slide"
    )
    val indicatorAlpha by animateFloatAsState(
        targetValue = if (isPrimaryTabActive) 1f else 0f,
        animationSpec = if (isReducedMotion) snap() else tween(durationMillis = 160),
        label = "bottom_nav_indicator_alpha"
    )

    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(
                Brush.verticalGradient(
                    0f to Color.Transparent,
                    0.45f to GlassBackground.copy(alpha = 0.94f),
                    1f to GlassBackground
                )
            )
            .testTag("savio_floating_bottom_bar")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 18.dp)
                .padding(top = 6.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Detached Floating Alabaster Navigation Pill with GPU-sliding indicator
            Surface(
                modifier = Modifier
                    .weight(1f)
                    .height(56.dp)
                    .testTag("floating_nav_pill"),
                shape = CircleShape,
                color = GlassCardBg,
                border = BorderStroke(1.dp, GlassCardBorder),
                shadowElevation = 6.dp,
                tonalElevation = 0.dp
            ) {
                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(5.dp)
                ) {
                    val slotGap = 4.dp
                    val slotWidth = (maxWidth - slotGap) / 2f
                    val travelPx = with(density) { (slotWidth + slotGap).toPx() }

                    // Shared sliding active capsule (draw-phase transform only)
                    Box(
                        modifier = Modifier
                            .width(slotWidth)
                            .fillMaxHeight()
                            .graphicsLayer {
                                translationX = slideProgress * travelPx
                                alpha = indicatorAlpha
                            }
                            .clip(CircleShape)
                            .background(SavioEmeraldContainer)
                            .testTag("floating_nav_sliding_indicator")
                    )

                    Row(
                        modifier = Modifier.fillMaxSize(),
                        horizontalArrangement = Arrangement.spacedBy(slotGap),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        FloatingNavTabItem(
                            icon = Icons.Default.Dashboard,
                            label = "Ledger",
                            contentDescription = "Dashboard",
                            isSelected = currentTab == SavioScreenTab.DASHBOARD,
                            isReducedMotion = isReducedMotion,
                            onClick = { onSelectTab(SavioScreenTab.DASHBOARD) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("tab_dashboard")
                        )

                        FloatingNavTabItem(
                            icon = Icons.Default.Insights,
                            label = "Analytics",
                            contentDescription = "Analytics",
                            isSelected = currentTab == SavioScreenTab.ANALYTICS,
                            isReducedMotion = isReducedMotion,
                            onClick = { onSelectTab(SavioScreenTab.ANALYTICS) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("tab_analytics")
                        )
                    }
                }
            }

            // Detached Deep Banknote Forest Satellite Add FAB
            Surface(
                shape = CircleShape,
                color = SavioEmerald,
                shadowElevation = 8.dp,
                tonalElevation = 0.dp,
                modifier = Modifier
                    .size(56.dp)
                    .clip(CircleShape)
                    .clickable(
                        role = Role.Button,
                        onClick = onAddTransaction
                    )
                    .testTag("open_manual_add_fab")
            ) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = "Add Cash Expense",
                        tint = SavioOnAccent,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun FloatingNavTabItem(
    icon: ImageVector,
    label: String,
    contentDescription: String,
    isSelected: Boolean,
    isReducedMotion: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val contentColor by animateColorAsState(
        targetValue = if (isSelected) SavioEmerald else SavioSlateMuted,
        animationSpec = if (isReducedMotion) snap() else tween(durationMillis = 180),
        label = "bottom_nav_tab_color"
    )
    val interactionSource = remember { MutableInteractionSource() }

    Row(
        modifier = modifier
            .fillMaxHeight()
            .clip(CircleShape)
            .semantics { selected = isSelected }
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Tab,
                onClick = onClick
            )
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = contentColor,
            modifier = Modifier.size(18.dp)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge.copy(
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold
            ),
            color = contentColor,
            maxLines = 1
        )
    }
}
