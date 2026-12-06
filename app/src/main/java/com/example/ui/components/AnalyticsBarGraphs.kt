package com.example.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Insights
import com.example.data.ExpenseType
import com.example.ui.theme.GlassBackgroundMesh
import com.example.ui.theme.GlassCardBorderSubtle
import com.example.ui.theme.SavioChartPalette
import com.example.ui.theme.SavioForestBg
import com.example.ui.theme.SavioTransferIndigo
import com.example.ui.theme.SavioTransferIndigoBg
import androidx.compose.material3.Card
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.ExpenseEntity
import com.example.ui.models.MonthAnalytics
import com.example.ui.theme.GlassBackground
import com.example.ui.theme.GlassCardBg
import com.example.ui.theme.GlassCardBorder
import com.example.ui.theme.SavioEmerald
import com.example.ui.theme.SavioSavingsGreen
import com.example.ui.theme.SavioSavingsGreenBg
import com.example.ui.theme.SavioSlateBody
import com.example.ui.theme.SavioSlateDark
import com.example.ui.theme.SavioSlateMuted
import com.example.ui.theme.SavioSpendRose
import com.example.ui.theme.SavioSpendRoseBg
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.TextButton
import androidx.compose.material.icons.filled.DeleteOutline
import java.text.NumberFormat
import java.util.Locale


/**
 * 12-Month Diverging Cash-Flow Ledger Chart:
 * Plots monthly outcome (Salary - Spend) around a crisp ₹0 break-even baseline:
 * surplus savings rise upward in Banknote Forest / Verdigris Sage, while overspent
 * months drop below the axis in crimson.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun TwelveMonthStackedBarGraph(
    months: List<MonthAnalytics>,
    selectedMonthKey: String,
    onSelectMonth: (String) -> Unit,
    currency: String,
    onBarSelect: (String) -> Unit = {},
    onDeleteMonth: ((String) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    var monthPendingDeletion by remember { mutableStateOf<MonthAnalytics?>(null) }

    val numberFormat = remember {
        NumberFormat.getNumberInstance(Locale.US).apply {
            maximumFractionDigits = 0
        }
    }

    fun formatCompactAxis(value: Double, prefix: String): String {
        val absVal = kotlin.math.abs(value)
        return when {
            absVal >= 100000.0 -> "${prefix}${currency}${String.format(Locale.US, "%.1fL", absVal / 100000.0)}"
            absVal >= 1000.0 -> "${prefix}${currency}${kotlin.math.round(absVal / 1000.0).toInt()}k"
            absVal > 0.0 -> "${prefix}${currency}${absVal.toInt()}"
            else -> "${currency}0"
        }
    }

    Column(modifier = modifier.fillMaxWidth()) {
        if (months.isEmpty()) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = GlassBackground,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 12.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        imageVector = Icons.Default.Insights,
                        contentDescription = null,
                        tint = SavioSlateMuted,
                        modifier = Modifier.size(32.dp)
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "No spend data for this year",
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                        color = SavioSlateMuted
                    )
                }
            }
        } else {
            val diffs = remember(months) { months.map { it.salary - it.totalSpent } }
            val hasPos = remember(diffs) { diffs.any { it > 0.0 } }
            val hasNeg = remember(diffs) { diffs.any { it < 0.0 } }
            val maxPos = remember(diffs) {
                (diffs.filter { it > 0.0 }.maxOrNull() ?: 0.0).coerceAtLeast(if (hasPos) 1000.0 else 0.0)
            }
            val maxNeg = remember(diffs) {
                (diffs.filter { it < 0.0 }.maxOfOrNull { kotlin.math.abs(it) } ?: 0.0).coerceAtLeast(if (hasNeg) 1000.0 else 0.0)
            }

            // Adaptive ₹0 break-even position so surplus-only, mixed, and deficit-only years all scale cleanly
            val zeroRatio = remember(hasPos, hasNeg, maxPos, maxNeg) {
                when {
                    hasPos && hasNeg -> (maxPos / (maxPos + maxNeg)).toFloat().coerceIn(0.26f, 0.78f)
                    hasPos -> 0.88f
                    else -> 0.14f
                }
            }

            val plotHeightDp = 156.dp
            val zeroOffsetDp = plotHeightDp * zeroRatio
            val posZoneDp = zeroOffsetDp
            val negZoneDp = plotHeightDp - zeroOffsetDp
            val useCompactColumns = months.size > 6

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top
            ) {
                // Left Y-Axis ticks aligned with the diverging plot
                Box(
                    modifier = Modifier
                        .width(42.dp)
                        .height(plotHeightDp)
                        .padding(end = 6.dp)
                ) {
                    if (hasPos) {
                        Text(
                            text = formatCompactAxis(maxPos, "+"),
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                fontFeatureSettings = "tnum"
                            ),
                            color = SavioSavingsGreen,
                            maxLines = 1,
                            modifier = Modifier.align(Alignment.TopEnd)
                        )
                    }

                    Text(
                        text = "${currency}0",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            fontFeatureSettings = "tnum"
                        ),
                        color = SavioSlateDark,
                        maxLines = 1,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .offset(y = (zeroOffsetDp - 7.dp).coerceIn(0.dp, plotHeightDp - 14.dp))
                    )

                    if (hasNeg) {
                        Text(
                            text = formatCompactAxis(maxNeg, "-"),
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                fontFeatureSettings = "tnum"
                            ),
                            color = SavioSpendRose,
                            maxLines = 1,
                            modifier = Modifier.align(Alignment.BottomEnd)
                        )
                    }
                }

                // Diverging plot + Month labels
                Column(modifier = Modifier.weight(1f)) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(plotHeightDp)
                    ) {
                        // Subtle top & bottom boundary guides
                        HorizontalDivider(
                            thickness = 1.dp,
                            color = GlassCardBorderSubtle,
                            modifier = Modifier.align(Alignment.TopCenter)
                        )
                        HorizontalDivider(
                            thickness = 1.dp,
                            color = GlassCardBorderSubtle,
                            modifier = Modifier.align(Alignment.BottomCenter)
                        )

                        // Crisp ₹0 break-even baseline
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .offset(y = zeroOffsetDp)
                                .height(1.5.dp)
                                .background(SavioSlateDark.copy(alpha = 0.30f))
                        )

                        // Diverging Bars Row
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 2.dp),
                            horizontalArrangement = if (useCompactColumns) {
                                Arrangement.spacedBy(4.dp)
                            } else {
                                Arrangement.spacedBy(14.dp, Alignment.CenterHorizontally)
                            }
                        ) {
                            months.forEachIndexed { index, monthData ->
                                val diff = diffs[index]
                                val isPositive = diff >= 0.0
                                val isSelected = monthData.monthKey == selectedMonthKey
                                val rawFraction = if (isPositive && maxPos > 0.0) {
                                    (diff / maxPos).toFloat().coerceIn(0.05f, 1f)
                                } else if (!isPositive && maxNeg > 0.0) {
                                    (kotlin.math.abs(diff) / maxNeg).toFloat().coerceIn(0.08f, 1f)
                                } else {
                                    0.05f
                                }
                                val isReducedMotion = com.example.ui.theme.rememberIsReducedMotion()
                                val animatedFractionState = animateFloatAsState(
                                    targetValue = rawFraction,
                                    animationSpec = if (isReducedMotion) {
                                        androidx.compose.animation.core.snap()
                                    } else {
                                        tween(durationMillis = 380, easing = FastOutSlowInEasing)
                                    },
                                    label = "div_bar_${monthData.monthKey}"
                                )

                                val barColor = if (isPositive) {
                                    if (isSelected) SavioForestBg else SavioChartPalette[1]
                                } else {
                                    if (isSelected) SavioSpendRose else SavioSpendRose.copy(alpha = 0.68f)
                                }
                                val barShape = if (isPositive) {
                                    RoundedCornerShape(topStart = 5.dp, topEnd = 5.dp, bottomStart = 1.dp, bottomEnd = 1.dp)
                                } else {
                                    RoundedCornerShape(topStart = 1.dp, topEnd = 1.dp, bottomStart = 5.dp, bottomEnd = 5.dp)
                                }
                                val maxBarHeightDp = if (isPositive) {
                                    (posZoneDp - 4.dp).coerceAtLeast(8.dp)
                                } else {
                                    (negZoneDp - 4.dp).coerceAtLeast(8.dp)
                                }
                                val fixedBarTopOffset = if (isPositive) {
                                    (zeroOffsetDp - maxBarHeightDp).coerceAtLeast(0.dp)
                                } else {
                                    zeroOffsetDp + 1.5.dp
                                }

                                Box(
                                    modifier = Modifier
                                        .then(
                                            if (useCompactColumns) Modifier.weight(1f)
                                            else Modifier.width(48.dp)
                                        )
                                        .fillMaxHeight()
                                        .combinedClickable(
                                            onClick = {
                                                onSelectMonth(monthData.monthKey)
                                                onBarSelect(monthData.monthKey)
                                            },
                                            onLongClick = {
                                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                monthPendingDeletion = monthData
                                            }
                                        )
                                        .testTag("bar_${monthData.monthKey}"),
                                    contentAlignment = Alignment.TopCenter
                                ) {
                                    // GPU draw-phase vertical scaling from the zero baseline avoids 12x per-frame relayouts
                                    Box(
                                        modifier = Modifier
                                            .offset(y = fixedBarTopOffset)
                                            .width(if (useCompactColumns) 18.dp else 26.dp)
                                            .height(maxBarHeightDp)
                                            .graphicsLayer {
                                                scaleY = animatedFractionState.value.coerceIn(0.05f, 1f)
                                                transformOrigin = TransformOrigin(0.5f, if (isPositive) 1f else 0f)
                                            }
                                            .clip(barShape)
                                            .background(barColor)
                                            .then(
                                                if (isSelected) {
                                                    Modifier.border(1.5.dp, SavioSlateDark, barShape)
                                                } else {
                                                    Modifier
                                                }
                                            )
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))

                    // Month Labels aligned directly under each bar
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 2.dp),
                        horizontalArrangement = if (useCompactColumns) {
                            Arrangement.spacedBy(4.dp)
                        } else {
                            Arrangement.spacedBy(14.dp, Alignment.CenterHorizontally)
                        }
                    ) {
                        months.forEach { monthData ->
                            val isSelected = monthData.monthKey == selectedMonthKey
                            val label = if (months.size > 8) monthData.shortLabel.take(1) else monthData.shortLabel
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.Medium,
                                    fontSize = if (months.size > 8) 10.sp else 11.sp
                                ),
                                color = if (isSelected) com.example.ui.theme.SavioAccentText else SavioSlateMuted,
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                                modifier = Modifier
                                    .then(
                                        if (useCompactColumns) Modifier.weight(1f)
                                        else Modifier.width(36.dp)
                                    )
                                    .clickable {
                                        onSelectMonth(monthData.monthKey)
                                        onBarSelect(monthData.monthKey)
                                    }
                            )
                        }
                    }
                }
            }

            // Compact YTD Cash-Flow Footer (no duplicate monthly summary card)
            val surplusCount = remember(diffs) { diffs.count { it >= 0.0 } }
            val ytdNet = remember(diffs) { diffs.sum() }
            Spacer(modifier = Modifier.height(12.dp))
            HorizontalDivider(thickness = 1.dp, color = GlassCardBorderSubtle)
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "$surplusCount/${months.size} surplus months",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 11.5.sp,
                        fontFeatureSettings = "tnum"
                    ),
                    color = SavioSlateMuted
                )
                Text(
                    text = if (ytdNet >= 0.0) {
                        "YTD net +${currency}${numberFormat.format(ytdNet)}"
                    } else {
                        "YTD net -${currency}${numberFormat.format(-ytdNet)}"
                    },
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.5.sp,
                        fontFeatureSettings = "tnum"
                    ),
                    color = if (ytdNet >= 0.0) SavioSavingsGreen else SavioSpendRose
                )
            }
        }

        if (monthPendingDeletion != null) {
            val targetMonth = monthPendingDeletion!!
            AlertDialog(
                onDismissRequest = { monthPendingDeletion = null },
                icon = {
                    Icon(
                        imageVector = Icons.Default.DeleteOutline,
                        contentDescription = null,
                        tint = SavioSpendRose,
                        modifier = Modifier.size(28.dp)
                    )
                },
                title = {
                    Text(
                        text = "Delete Data for ${targetMonth.monthLabel}?",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = SavioSlateDark
                    )
                },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "Permanently deletes all recorded expenses for ${targetMonth.monthLabel}.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = SavioSlateBody
                        )
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = SavioSpendRoseBg,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Text(
                                    text = "Total Spend: $currency${numberFormat.format(targetMonth.totalSpent)}",
                                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                                    color = SavioSpendRose
                                )
                                Text(
                                    text = "This action cannot be undone.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = SavioSpendRose
                                )
                            }
                        }
                    }
                },
                confirmButton = {
                    Button(
                        onClick = {
                            val keyToDelete = targetMonth.monthKey
                            monthPendingDeletion = null
                            onDeleteMonth?.invoke(keyToDelete)
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = SavioSpendRose)
                    ) {
                        Text("Delete Month", color = Color.White, fontWeight = FontWeight.Bold)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { monthPendingDeletion = null }) {
                        Text("Cancel", color = SavioSlateDark)
                    }
                },
                containerColor = GlassCardBg,
                shape = RoundedCornerShape(20.dp)
            )
        }
    }
}

data class CategorySpendBarItem(
    val category: String,
    val amount: Double,
    val count: Int
)

@Composable
fun CategoryWiseBarGraph(
    monthKey: String,
    expenses: List<ExpenseEntity>,
    currency: String,
    modifier: Modifier = Modifier,
    prevMonthExpenses: List<ExpenseEntity> = emptyList(),
    prevMonthShortLabel: String = "",
    sortBySpike: Boolean = false,
    isBlacklistedMerchant: ((String) -> Boolean)? = null
) {
    val numberFormatter = remember {
        NumberFormat.getNumberInstance(Locale.US).apply {
            maximumFractionDigits = 0
            minimumFractionDigits = 0
        }
    }

    val prevCategoryTotals = remember(prevMonthExpenses, isBlacklistedMerchant) {
        val nonExcluded = prevMonthExpenses.filter {
            !it.isExcluded &&
            (isBlacklistedMerchant == null || !isBlacklistedMerchant(it.merchantOrRecipient)) &&
            it.type != ExpenseType.SELF &&
            !it.category.equals("Self", ignoreCase = true) &&
            it.type != ExpenseType.CREDIT_CARD &&
            !it.category.equals("Credit Card Bill", ignoreCase = true)
        }
        nonExcluded.groupBy { it.category.ifBlank { "General Spend" } }
            .mapValues { (_, list) -> list.sumOf { it.effectiveSpendAmount }.coerceAtLeast(0.0) }
    }

    val baseCategories = remember(expenses, isBlacklistedMerchant) {
        val nonExcluded = expenses.filter {
            !it.isExcluded &&
            (isBlacklistedMerchant == null || !isBlacklistedMerchant(it.merchantOrRecipient)) &&
            it.type != ExpenseType.SELF &&
            !it.category.equals("Self", ignoreCase = true) &&
            it.type != ExpenseType.CREDIT_CARD &&
            !it.category.equals("Credit Card Bill", ignoreCase = true)
        }
        nonExcluded.groupBy { it.category.ifBlank { "General Spend" } }
            .map { (cat, list) ->
                CategorySpendBarItem(
                    category = cat,
                    amount = list.sumOf { it.effectiveSpendAmount }.coerceAtLeast(0.0),
                    count = list.size
                )
            }
            .filter { it.amount > 0.0 }
            .sortedByDescending { it.amount }
    }

    // Assign stable palette colors by spend rank so sorting by Spike preserves each category's color
    val chartPalette = SavioChartPalette
    val colorByCategory = remember(baseCategories, chartPalette) {
        baseCategories.mapIndexed { index, item ->
            item.category to chartPalette[index % chartPalette.size]
        }.toMap()
    }

    val categoryList = remember(baseCategories, prevCategoryTotals, sortBySpike) {
        if (sortBySpike) {
            baseCategories.sortedByDescending { it.amount - (prevCategoryTotals[it.category] ?: 0.0) }
        } else {
            baseCategories
        }
    }

    val totalMonthSpend = remember(baseCategories) {
        baseCategories.sumOf { it.amount }
    }

    val maxCategoryAmount = remember(baseCategories) {
        baseCategories.maxOfOrNull { it.amount } ?: 1.0
    }

    val currentMonthShort = remember(monthKey) {
        val parts = monthKey.split("-")
        val monthIdx = (parts.getOrNull(1)?.toIntOrNull() ?: 1).coerceIn(1, 12) - 1
        val names = arrayOf("JAN", "FEB", "MAR", "APR", "MAY", "JUN", "JUL", "AUG", "SEP", "OCT", "NOV", "DEC")
        names[monthIdx]
    }
    val hasPrevMonth = prevMonthExpenses.isNotEmpty()

    Column(modifier = modifier.fillMaxWidth()) {
        if (categoryList.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 24.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "No category spends recorded for ${ExpenseEntity.formatMonthDisplay(monthKey)}.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = SavioSlateMuted,
                    textAlign = TextAlign.Center
                )
            }
        } else {
            // Compact 3-Column Financial Statement Header (Category | Month | vs Prev or Share)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 2.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "CATEGORY",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.6.sp
                    ),
                    color = SavioSlateMuted,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = currentMonthShort,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.6.sp
                    ),
                    color = SavioSlateMuted,
                    textAlign = TextAlign.End,
                    modifier = Modifier.width(78.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (hasPrevMonth && prevMonthShortLabel.isNotBlank()) {
                        "VS ${prevMonthShortLabel.uppercase(Locale.US)}"
                    } else if (hasPrevMonth) {
                        "DELTA"
                    } else {
                        "SHARE"
                    },
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.6.sp
                    ),
                    color = SavioSlateMuted,
                    textAlign = TextAlign.End,
                    modifier = Modifier.width(78.dp)
                )
            }

            HorizontalDivider(thickness = 1.dp, color = GlassCardBorder)

            categoryList.forEachIndexed { index, item ->
                val fraction = if (maxCategoryAmount > 0.0) {
                    (item.amount / maxCategoryAmount).toFloat().coerceIn(0.05f, 1.0f)
                } else 0.05f
                val pct = if (totalMonthSpend > 0.0) {
                    ((item.amount / totalMonthSpend) * 100).toInt()
                } else 0
                val swatchColor = colorByCategory[item.category] ?: SavioEmerald

                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 2.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // Col 1: Swatch + Category + Txn count
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.Top
                        ) {
                            Box(
                                modifier = Modifier
                                    .padding(top = 4.dp)
                                    .size(8.dp)
                                    .clip(RoundedCornerShape(3.dp))
                                    .background(swatchColor)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = item.category,
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = SavioSlateDark,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${item.count} ${if (item.count == 1) "txn" else "txns"}",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = 10.5.sp,
                                        fontFeatureSettings = "tnum"
                                    ),
                                    color = SavioSlateMuted
                                )
                            }
                        }

                        // Col 2: Current Month Amount + %
                        Column(
                            modifier = Modifier.width(78.dp),
                            horizontalAlignment = Alignment.End
                        ) {
                            Text(
                                text = "$currency${numberFormatter.format(item.amount)}",
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    fontFeatureSettings = "tnum"
                                ),
                                color = SavioSlateDark,
                                maxLines = 1
                            )
                            Text(
                                text = "$pct%",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    fontFeatureSettings = "tnum"
                                ),
                                color = SavioSlateMuted
                            )
                        }

                        Spacer(modifier = Modifier.width(8.dp))

                        // Col 3: MoM Delta Pill (or Share pill if no prev month)
                        Box(
                            modifier = Modifier.width(78.dp),
                            contentAlignment = Alignment.CenterEnd
                        ) {
                            if (hasPrevMonth) {
                                val prevCatSpend = prevCategoryTotals[item.category] ?: 0.0
                                val (pillText, pillBg, pillFg) = when {
                                    prevCatSpend <= 0.0 -> Triple("New", SavioTransferIndigoBg, SavioTransferIndigo)
                                    kotlin.math.abs(item.amount - prevCatSpend) < 1.0 -> Triple("Same", GlassBackgroundMesh, SavioSlateMuted)
                                    item.amount < prevCatSpend -> Triple(
                                        "▼ -$currency${numberFormatter.format(prevCatSpend - item.amount)}",
                                        SavioSavingsGreenBg,
                                        SavioSavingsGreen
                                    )
                                    else -> Triple(
                                        "▲ +$currency${numberFormatter.format(item.amount - prevCatSpend)}",
                                        SavioSpendRoseBg,
                                        SavioSpendRose
                                    )
                                }
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = pillBg
                                ) {
                                    Text(
                                        text = pillText,
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            fontFeatureSettings = "tnum"
                                        ),
                                        color = pillFg,
                                        maxLines = 1,
                                        softWrap = false,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                                    )
                                }
                            } else {
                                Text(
                                    text = "$pct% share",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        fontFeatureSettings = "tnum"
                                    ),
                                    color = swatchColor,
                                    maxLines = 1
                                )
                            }
                        }
                    }

                    // Subtle 2dp inline proportion strip anchored along the row hairline
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(2.dp)
                    ) {
                        if (index < categoryList.lastIndex) {
                            HorizontalDivider(
                                thickness = 1.dp,
                                color = GlassCardBorderSubtle,
                                modifier = Modifier.align(Alignment.BottomCenter)
                            )
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(fraction)
                                .height(2.dp)
                                .clip(CircleShape)
                                .background(swatchColor.copy(alpha = 0.55f))
                        )
                    }
                }
            }
        }
    }
}

