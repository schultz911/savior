package com.example.ui.components

import com.example.engine.SpendLedger
import com.example.engine.SpendLedger.ConversionCoverage
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import com.example.ui.theme.SavioCardShape
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.ui.res.pluralStringResource
import com.example.R
import androidx.compose.ui.text.style.TextDirection
import com.example.util.Formatters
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
import com.example.ui.theme.GlassBackgroundMesh
import com.example.ui.theme.GlassCardBorderSubtle
import com.example.ui.theme.SavioChartPalette
import com.example.ui.theme.SavioTransferIndigo
import com.example.ui.theme.SavioTransferIndigoBg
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
import androidx.compose.material3.TextButton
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
    modifier: Modifier = Modifier,
    spendOnly: Boolean = false,
    conversionByMonth: Map<String, ConversionCoverage> = emptyMap(),
    currentYearSelected: Boolean = true,
    hasUpcomingEntries: Boolean = false,
    canScanInbox: Boolean = false
) {
    val haptic = LocalHapticFeedback.current
    fun formatCompactAxis(value: Double, prefix: String): String {
        return prefix + formatChartAxisAmount(value, currency)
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
                        text = when {
                            hasUpcomingEntries -> "Future transactions will appear in the chart when due."
                            !currentYearSelected -> "No transactions this year. Choose a year with transactions."
                            canScanInbox -> "No transactions yet. Add a transaction or tap Scan Inbox in Ledger."
                            else -> "No transactions yet. Add a transaction in Ledger to see it here."
                        },
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                        color = SavioSlateMuted
                    )
                }
            }
        } else {
            val diffs = remember(months, spendOnly, conversionByMonth) {
                months.map {
                    if (conversionByMonth[it.monthKey] == ConversionCoverage.UNAVAILABLE) 0.0
                    else if (spendOnly) it.totalSpent else currencyPrecisionChange(it.salary, it.totalSpent)
                }
            }
            val hasPos = remember(diffs) { diffs.any { it > 0.0 } }
            val hasNeg = remember(diffs) { diffs.any { it < 0.0 } }
            val maxPos = remember(diffs) {
                (diffs.filter { it > 0.0 }.maxOrNull() ?: 0.0).let { if (it > 0) velocityAxisCeiling(it) else 0.0 }
            }
            val maxNeg = remember(diffs) {
                (diffs.filter { it < 0.0 }.maxOfOrNull { kotlin.math.abs(it) } ?: 0.0).let { if (it > 0) velocityAxisCeiling(it) else 0.0 }
            }

            // Adaptive ₹0 break-even position so surplus-only, mixed, and deficit-only years all scale cleanly
            val zeroRatio = remember(hasPos, hasNeg, maxPos, maxNeg) {
                when {
                    hasPos && hasNeg -> (maxPos / (maxPos + maxNeg)).toFloat()
                    hasPos -> 1f
                    hasNeg -> 0f
                    else -> 0.5f
                }
            }

            val plotHeightDp = 156.dp
            val zeroOffsetDp = plotHeightDp * zeroRatio
            val posZoneDp = zeroOffsetDp
            val negZoneDp = plotHeightDp - zeroOffsetDp
            val showPositiveTick = hasPos && posZoneDp >= 22.dp
            val showNegativeTick = hasNeg && negZoneDp >= 22.dp
            val barWidth = if (months.size > 6) 18.dp else 26.dp

            val axisStyle = MaterialTheme.typography.labelSmall.copy(
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                fontFeatureSettings = "tnum",
                textDirection = TextDirection.Ltr
            )
            val axisWidth = chartAxisWidth(
                listOfNotNull(
                    formatCompactAxis(maxPos, "+").takeIf { showPositiveTick },
                    "${currency}0",
                    formatCompactAxis(maxNeg, "−").takeIf { showNegativeTick }
                ),
                axisStyle
            )

            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val gap = 4.dp
                val minimumColumn = 48.dp
                val totalGaps = gap * (months.size - 1)
                val needsScroll = maxWidth - axisWidth < minimumColumn * months.size + totalGaps
                Column {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.Top
                    ) {
                        // Left Y-Axis ticks aligned with the diverging plot
                        Box(
                            modifier = Modifier
                                .width(axisWidth)
                                .height(plotHeightDp)
                                .padding(end = 6.dp)
                        ) {
                            if (showPositiveTick) {
                                Text(
                                    text = formatCompactAxis(maxPos, "+"),
                                    style = axisStyle,
                                    color = SavioSavingsGreen,
                                    maxLines = 1,
                                    modifier = Modifier.align(Alignment.TopEnd)
                                )
                            }

                            Text(
                                text = "${currency}0",
                                style = axisStyle,
                                color = SavioSlateDark,
                                maxLines = 1,
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .offset(y = (zeroOffsetDp - 7.dp).coerceIn(0.dp, plotHeightDp - 14.dp))
                            )

                            if (showNegativeTick) {
                                Text(
                                    text = formatCompactAxis(maxNeg, "−"),
                                    style = axisStyle,
                                    color = SavioSpendRose,
                                    maxLines = 1,
                                    modifier = Modifier.align(Alignment.BottomEnd)
                                )
                            }
                        }

                        // Diverging plot + Month labels
                        BoxWithConstraints(
                            modifier = Modifier
                                .weight(1f)
                                .height(plotHeightDp + 24.dp)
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
                                modifier = Modifier.align(Alignment.TopCenter).offset(y = plotHeightDp - 1.dp)
                            )

                            // Crisp ₹0 break-even baseline
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .offset(y = zeroOffsetDp.coerceAtMost(plotHeightDp - 1.5.dp))
                                    .height(1.5.dp)
                                    .background(SavioSlateMuted)
                            )

                            val columnWidth = if (needsScroll) 54.dp else {
                                ((maxWidth - totalGaps) / months.size).coerceIn(minimumColumn, 64.dp)
                            }
                            val scrollState = rememberScrollState()
                            val columnStepPx = with(LocalDensity.current) { (columnWidth + gap).roundToPx() }
                            val viewportPx = constraints.maxWidth
                            val selectedIndex = months.indexOfFirst { it.monthKey == selectedMonthKey }
                            LaunchedEffect(needsScroll, selectedIndex, columnStepPx, viewportPx) {
                                if (needsScroll && selectedIndex >= 0) {
                                    val start = selectedIndex * columnStepPx
                                    val end = start + columnStepPx
                                    when {
                                        start < scrollState.value -> scrollState.scrollTo(start)
                                        end > scrollState.value + viewportPx -> scrollState.scrollTo(end - viewportPx)
                                    }
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxSize().then(
                                    if (needsScroll) Modifier.horizontalScroll(scrollState) else Modifier
                                ),
                                horizontalArrangement = Arrangement.spacedBy(gap, Alignment.CenterHorizontally)
                            ) {
                                months.forEachIndexed { index, monthData ->
                                    val coverage = conversionByMonth[monthData.monthKey] ?: ConversionCoverage.COMPLETE
                                    val diff = diffs[index]
                                    val isPositive = diff >= 0.0
                                    val isSelected = monthData.monthKey == selectedMonthKey
                                    val axisMaximum = if (isPositive) maxPos else maxNeg
                                    val rawFraction = if (axisMaximum > 0.0) {
                                        (kotlin.math.abs(diff) / axisMaximum).toFloat()
                                    } else 0f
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
                                        if (isSelected) com.example.ui.theme.SavioAccentText else SavioChartPalette[1]
                                    } else {
                                        if (isSelected) SavioSpendRose else SavioSpendRose.copy(alpha = 0.68f)
                                    }
                                    val barShape = if (isPositive) {
                                        RoundedCornerShape(topStart = 5.dp, topEnd = 5.dp, bottomStart = 1.dp, bottomEnd = 1.dp)
                                    } else {
                                        RoundedCornerShape(topStart = 1.dp, topEnd = 1.dp, bottomStart = 5.dp, bottomEnd = 5.dp)
                                    }
                                    val maxBarHeightDp = if (isPositive) posZoneDp else negZoneDp
                                    val fixedBarTopOffset = if (isPositive) 0.dp else zeroOffsetDp

                                    val fullMonthName = ExpenseEntity.formatMonthDisplay(monthData.monthKey)
                                    val outcome = when {
                                        spendOnly -> "spent"
                                        isPositive -> "saved"
                                        else -> "overspent"
                                    }
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        modifier = Modifier
                                            .width(columnWidth)
                                            .fillMaxHeight()
                                            .semantics {
                                                contentDescription = when (coverage) {
                                                    ConversionCoverage.UNAVAILABLE -> "$fullMonthName, figures unavailable"
                                                    ConversionCoverage.PARTIAL -> "$fullMonthName, provisional $outcome ${Formatters.formatCurrency(kotlin.math.abs(diff), currency)}"
                                                    ConversionCoverage.COMPLETE -> "$fullMonthName, $outcome ${Formatters.formatCurrency(kotlin.math.abs(diff), currency)}"
                                                }
                                                selected = isSelected
                                            }
                                            .combinedClickable(
                                                role = Role.Button,
                                                onLongClickLabel = if (onDeleteMonth != null) "Delete $fullMonthName" else null,
                                                onClick = {
                                                    onSelectMonth(monthData.monthKey)
                                                    onBarSelect(monthData.monthKey)
                                                },
                                                onLongClick = onDeleteMonth?.let {
                                                    {
                                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                        it(monthData.monthKey)
                                                    }
                                                }
                                            )
                                            .testTag("bar_${monthData.monthKey}")
                                    ) {
                                        Box(
                                            modifier = Modifier.height(plotHeightDp),
                                            contentAlignment = Alignment.TopCenter
                                        ) {
                                            // The full column is tappable even when its bar is smaller than a pixel.
                                            Box(
                                                modifier = Modifier
                                                    .offset(y = fixedBarTopOffset)
                                                    .width(barWidth)
                                                    .height(maxBarHeightDp)
                                                    .graphicsLayer {
                                                        scaleY = animatedFractionState.value.coerceIn(0f, 1f)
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
                                        Spacer(modifier = Modifier.height(6.dp))
                                        Text(
                                            text = (if (months.size > 8) monthData.shortLabel.take(1) else monthData.shortLabel) +
                                                (if (coverage != ConversionCoverage.COMPLETE) "*" else ""),
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.Medium,
                                                fontSize = if (months.size > 8) 10.sp else 11.sp
                                            ),
                                            color = if (isSelected) com.example.ui.theme.SavioAccentText else SavioSlateMuted,
                                            maxLines = 1,
                                            modifier = Modifier.clearAndSetSemantics {}
                                        )
                                    }
                                }
                            }
                        }
                    }
                    if (needsScroll) {
                        Text(
                            "Swipe to see more months",
                            style = MaterialTheme.typography.labelSmall,
                            color = SavioSlateMuted
                        )
                    }
                    if (onDeleteMonth != null) {
                        Text(
                            "Hold a month to delete",
                            style = MaterialTheme.typography.labelSmall,
                            color = SavioSlateMuted
                        )
                    }
                }
            }

            // Compact YTD Cash-Flow Footer (no duplicate monthly summary card)
            val availableMonths = months.indices.filter {
                conversionByMonth[months[it].monthKey] != ConversionCoverage.UNAVAILABLE
            }
            val completeMonths = availableMonths.filter {
                conversionByMonth[months[it].monthKey] != ConversionCoverage.PARTIAL
            }
            val surplusCount = completeMonths.count { currencyPrecisionChange(diffs[it], 0.0) > 0.0 }
            val hasIncompleteMonths = completeMonths.size != months.size
            if (hasIncompleteMonths) {
                Text("* Awaiting conversion · figures are provisional or unavailable",
                    style = MaterialTheme.typography.labelSmall, color = SavioSlateMuted)
            }
            val ytdNet = remember(diffs) { currencyPrecisionChange(diffs.sum(), 0.0) }
            Spacer(modifier = Modifier.height(12.dp))
            HorizontalDivider(thickness = 1.dp, color = GlassCardBorderSubtle)
            Spacer(modifier = Modifier.height(10.dp))
            androidx.compose.foundation.layout.FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalArrangement = Arrangement.spacedBy(4.dp),
                itemVerticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (spendOnly) {
                        pluralStringResource(R.plurals.analytics_months_with_transactions, months.size, months.size)
                    } else if (completeMonths.isEmpty()) {
                        "Surplus count unavailable"
                    } else {
                        pluralStringResource(
                            R.plurals.surplus_months, completeMonths.size, surplusCount, completeMonths.size
                        )
                    },
                    style = MaterialTheme.typography.labelSmall.copy(
                        textDirection = TextDirection.Ltr,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 11.5.sp,
                        fontFeatureSettings = "tnum"
                    ),
                    color = SavioSlateMuted
                )
                Box(Modifier.padding(start = 8.dp)) {
                    val label = if (!currentYearSelected) "Year total" else if (spendOnly) "YTD spend" else "YTD net"
                    if (availableMonths.isEmpty()) {
                        Text("$label unavailable", style = MaterialTheme.typography.labelSmall, color = SavioSlateMuted)
                    } else AdaptiveAmount(
                        label = if (hasIncompleteMonths) "Provisional $label" else label,
                        amount = ytdNet,
                        currency = currency,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.5.sp,
                            fontFeatureSettings = "tnum"
                        ),
                        ink = if (spendOnly) SavioSlateDark else if (ytdNet >= 0.0) SavioSavingsGreen else SavioSpendRose,
                        chipBackground = GlassCardBg,
                        showPositiveSign = !spendOnly,
                        displayPrefix = if (hasIncompleteMonths) "Provisional $label " else "$label "
                    )
                }
            }
        }


    }
}

data class CategorySpendBarItem(
    val category: String,
    val amount: Double,
    val count: Int
)

internal data class CategoryActivity(val amount: Double, val count: Int, val pending: Int) {
    val unavailable get() = pending > 0 && pending == count
}

internal fun categoryActivity(rows: List<ExpenseEntity>, currency: String): Map<String, CategoryActivity> {
    val converted = rows.filter { it.hasDisplayAmount(currency) }
    return SpendLedger.attributedCategories(rows, emptySet(), converted)
        .mapValuesTo(sortedMapOf(String.CASE_INSENSITIVE_ORDER)) { (_, entries) ->
            val available = entries.filter { it.hasDisplayAmount(currency) }
            CategoryActivity(available.sumOf { it.effectiveSpendAmount }, entries.size, entries.size - available.size)
        }
}

private fun categoryAmount(amount: Double, currency: String, precision: Int? = null): String {
    val magnitude = kotlin.math.abs(amount)
    val text = if (precision == null) Formatters.formatCurrency(magnitude, currency)
        else Formatters.formatCompactCurrency(magnitude, currency, precision)
    return if (amount < 0) "−$text" else text
}

@Composable
fun CategoryWiseBarGraph(
    monthKey: String,
    expenses: List<ExpenseEntity>,
    currency: String,
    modifier: Modifier = Modifier,
    prevMonthExpenses: List<ExpenseEntity> = emptyList(),
    prevMonthShortLabel: String = "",
    sortBySpike: Boolean = false,
    isBlacklistedMerchant: ((String) -> Boolean)? = null,
    currentCoverage: ConversionCoverage = ConversionCoverage.COMPLETE,
    previousCoverage: ConversionCoverage = ConversionCoverage.COMPLETE
) {
    val comparisonUnavailable = currentCoverage == ConversionCoverage.UNAVAILABLE || previousCoverage == ConversionCoverage.UNAVAILABLE
    val comparisonProvisional = currentCoverage == ConversionCoverage.PARTIAL || previousCoverage == ConversionCoverage.PARTIAL
    if (comparisonUnavailable || comparisonProvisional) {
        Text(
            when {
                prevMonthExpenses.isEmpty() && comparisonUnavailable -> "Category amounts unavailable until conversion"
                prevMonthExpenses.isEmpty() -> "Shares use converted amounts only"
                comparisonUnavailable -> "Comparison unavailable until conversion"
                else -> "Provisional category comparison"
            },
            style = MaterialTheme.typography.labelSmall, color = SavioSlateMuted
        )
    }
    var exactValue by remember(monthKey, currency, prevMonthShortLabel) {
        mutableStateOf<Pair<String, String>?>(null)
    }
    exactValue?.let { (category, detail) ->
        ExactAmountDialog(category, detail, onDismiss = { exactValue = null })
    }
    val textMeasurer = rememberTextMeasurer()
    val changeStyle = MaterialTheme.typography.labelSmall.copy(
        fontSize = 10.sp,
        fontWeight = FontWeight.Bold,
        fontFeatureSettings = "tnum",
        textDirection = TextDirection.Ltr
    )
    val amountStyle = MaterialTheme.typography.bodyMedium.copy(
        fontSize = 13.5.sp,
        fontWeight = FontWeight.ExtraBold,
        fontFeatureSettings = "tnum",
        textDirection = TextDirection.Ltr
    )

    val currentRows = remember(expenses, isBlacklistedMerchant) {
        expenses.filterNot { isBlacklistedMerchant?.invoke(it.merchantOrRecipient) == true }
    }
    val gross = remember(currentRows, currency) { SpendLedger.grossSpend(currentRows, currency) }
    val currentCategories = remember(currentRows, currency) { categoryActivity(currentRows, currency) }
    val previousCategories = remember(prevMonthExpenses, currency, isBlacklistedMerchant) {
        categoryActivity(prevMonthExpenses.filterNot { isBlacklistedMerchant?.invoke(it.merchantOrRecipient) == true }, currency)
    }
    val baseCategories = remember(currentCategories, previousCategories) {
        (currentCategories.keys + previousCategories.keys).distinctBy { it.lowercase(Locale.ROOT) }.map { category ->
            val activity = currentCategories[category]
            CategorySpendBarItem(category, activity?.amount ?: 0.0, activity?.count ?: 0)
        }.sortedByDescending { it.amount }
    }

    // Assign stable palette colors by spend rank so sorting by Spike preserves each category's color
    val chartPalette = SavioChartPalette
    val colorByCategory = remember(baseCategories, chartPalette) {
        baseCategories.mapIndexed { index, item ->
            item.category to chartPalette[index % chartPalette.size]
        }.toMap()
    }

    val categoryList = remember(baseCategories, previousCategories, sortBySpike) {
        if (sortBySpike) {
            baseCategories.sortedByDescending {
                if (currentCategories[it.category]?.unavailable == true || previousCategories[it.category]?.unavailable == true)
                    Double.NEGATIVE_INFINITY else it.amount - (previousCategories[it.category]?.amount ?: 0.0)
            }
        } else {
            baseCategories
        }
    }

    val totalMonthSpend = remember(baseCategories) {
        baseCategories.sumOf { it.amount.coerceAtLeast(0.0) }
    }

    val maxCategoryAmount = remember(baseCategories) {
        baseCategories.maxOfOrNull { it.amount } ?: 1.0
    }

    val currentMonthShort = remember(monthKey) {
        val parts = monthKey.split("-")
        ExpenseEntity.shortMonthName((parts.getOrNull(1)?.toIntOrNull() ?: 1).coerceIn(1, 12))
            .uppercase(Locale.getDefault())
    }
    val hasPrevMonth = prevMonthExpenses.isNotEmpty()
    // Keep the table aligned and reserve more room only if a whole compact change needs it.
    val minimumChangeWidth = categoryList.maxOfOrNull { item ->
        val previous = previousCategories[item.category]?.amount ?: 0.0
        val delta = currencyPrecisionChange(item.amount, previous)
        if (item.category !in previousCategories || delta == 0.0) {
            0
        } else {
            val sign = if (delta < 0) "-" else "+"
            val compact = Formatters.formatCompactCurrency(kotlin.math.abs(delta), currency, precision = 0)
            textMeasurer.measure(sign + compact, changeStyle, maxLines = 1).size.width
        }
    } ?: 0
    val changeColumnWidth = with(LocalDensity.current) {
        (minimumChangeWidth.toDp() + 20.dp).coerceAtLeast(78.dp)
    }
    val minimumTotalWidth = categoryList.maxOfOrNull { item ->
        val shortest = categoryAmount(item.amount, currency, 0)
        textMeasurer.measure(shortest, changeStyle, maxLines = 1).size.width
    } ?: 0
    val totalColumnWidth = with(LocalDensity.current) {
        (minimumTotalWidth.toDp() + 21.dp).coerceAtLeast(78.dp)
    }
    val amountColumnWidth = with(LocalDensity.current) { totalColumnWidth.roundToPx() }
    val amountChipTextWidth = with(LocalDensity.current) { (totalColumnWidth - 20.dp).roundToPx() }
    val changeTextWidth = with(LocalDensity.current) { (changeColumnWidth - 20.dp).roundToPx() }
    val plainChangeTextWidth = with(LocalDensity.current) { (changeColumnWidth - 12.dp).roundToPx() }

    Column(modifier = modifier.fillMaxWidth()) {
        RefundBreakdown(gross, currency, showShares = totalMonthSpend > 0)
        if (categoryList.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 24.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (currentCoverage == ConversionCoverage.UNAVAILABLE)
                        "Category spending will appear after conversion."
                    else "No category spends recorded for ${ExpenseEntity.formatMonthDisplay(monthKey)}.",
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
                    modifier = Modifier.width(totalColumnWidth)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (hasPrevMonth && prevMonthShortLabel.isNotBlank()) {
                        "VS ${prevMonthShortLabel.uppercase(Locale.getDefault())}"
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
                    modifier = Modifier.width(changeColumnWidth)
                )
            }

            HorizontalDivider(thickness = 1.dp, color = GlassCardBorder)

            categoryList.forEachIndexed { index, item ->
                val pending = currentCategories[item.category]?.pending ?: 0
                val prior = previousCategories[item.category]
                val unavailable = currentCategories[item.category]?.unavailable == true
                val pendingNote = when {
                    prior?.unavailable == true -> " · $prevMonthShortLabel conversion pending"
                    hasPrevMonth && !unavailable && (pending > 0 || (prior?.pending ?: 0) > 0) -> " · Provisional"
                    else -> ""
                }
                val fraction = if (maxCategoryAmount > 0.0) {
                    (item.amount / maxCategoryAmount).toFloat().coerceIn(0f, 1f)
                } else 0f
                val pct = if (totalMonthSpend > 0.0) {
                    com.example.util.Formatters.percentLabel(item.amount.coerceAtLeast(0.0) / totalMonthSpend * 100)
                } else "0%"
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
                                    color = SavioSlateDark
                                )
                                Text(
                                    text = (if (pending > 0) androidx.compose.ui.res.pluralStringResource(
                                        com.example.R.plurals.txn_pending, item.count, item.count, pending
                                    ) else androidx.compose.ui.res.pluralStringResource(com.example.R.plurals.txn_count, item.count, item.count)) + pendingNote,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        textDirection = TextDirection.Ltr,
                                        fontSize = 10.5.sp,
                                        fontFeatureSettings = "tnum"
                                    ),
                                    color = SavioSlateMuted
                                )
                            }
                        }

                        // Col 2: Current Month Amount + %
                        Column(
                            modifier = Modifier.width(totalColumnWidth),
                            horizontalAlignment = Alignment.End
                        ) {
                            val fullTotal = categoryAmount(item.amount, currency)
                            if (unavailable) {
                                Text("—", style = amountStyle, color = SavioSlateMuted)
                            } else if (textMeasurer.measure(fullTotal, amountStyle, maxLines = 1).size.width > amountColumnWidth) {
                                ExactAmountChip(
                                    amount = (2 downTo 0).map { precision ->
                                        categoryAmount(item.amount, currency, precision)
                                    }.firstOrNull {
                                        textMeasurer.measure(it, changeStyle, maxLines = 1).size.width <= amountChipTextWidth
                                    } ?: categoryAmount(item.amount, currency, 0),
                                    label = "Show exact total for ${item.category}",
                                    singleLine = true,
                                    style = changeStyle,
                                    foreground = SavioSlateDark,
                                    background = GlassBackgroundMesh,
                                    onClick = {
                                        exactValue = item.category to
                                            "Total: ${categoryAmount(item.amount, currency)}"
                                    }
                                )
                            } else {
                                Text(fullTotal, style = amountStyle, maxLines = 1, softWrap = false, color = SavioSlateDark)
                            }
                            if (hasPrevMonth) Text(
                                text = if (unavailable) "—" else pct,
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
                            modifier = Modifier.width(changeColumnWidth),
                            contentAlignment = Alignment.CenterEnd
                        ) {
                            if (unavailable || prior?.unavailable == true) {
                                Text("—", style = changeStyle, color = SavioSlateMuted)
                            } else if (hasPrevMonth) {
                                val prevCatSpend = previousCategories[item.category]?.amount ?: 0.0
                                val delta = currencyPrecisionChange(item.amount, prevCatSpend)
                                val amount = kotlin.math.abs(delta)
                                val sign = if (delta < 0) "-" else "+"
                                val fullChange = "${if (delta < 0.0) "▼" else "▲"} $sign${Formatters.formatCurrency(amount, currency)}"
                                val compact = item.category in previousCategories && amount != 0.0 &&
                                    textMeasurer.measure(fullChange, changeStyle, maxLines = 1).size.width > plainChangeTextWidth
                                val change = if (compact) {
                                    val candidates = (2 downTo 0).map { precision ->
                                        sign + Formatters.formatCompactCurrency(amount, currency, precision)
                                    }
                                    candidates.firstOrNull {
                                        textMeasurer.measure(it, changeStyle, maxLines = 1).size.width <= changeTextWidth
                                    } ?: candidates.last()
                                } else fullChange
                                val (pillText, pillBg, pillFg) = when {
                                    item.category !in previousCategories -> Triple("New", SavioTransferIndigoBg, SavioTransferIndigo)
                                    amount == 0.0 -> Triple("Same", GlassBackgroundMesh, SavioSlateMuted)
                                    delta < 0.0 -> Triple(
                                        change,
                                        SavioSavingsGreenBg,
                                        SavioSavingsGreen
                                    )
                                    else -> Triple(
                                        change,
                                        SavioSpendRoseBg,
                                        SavioSpendRose
                                    )
                                }
                                if (compact) {
                                    ExactAmountChip(
                                        amount = pillText,
                                        label = "Show exact change for ${item.category}",
                                        foreground = pillFg,
                                        background = pillBg,
                                        singleLine = true,
                                        style = changeStyle,
                                        onClick = {
                                            exactValue = item.category to
                                                "Change from $prevMonthShortLabel: $sign${Formatters.formatCurrency(amount, currency)}"
                                        }
                                    )
                                } else {
                                    Surface(shape = RoundedCornerShape(6.dp), color = pillBg) {
                                        Text(
                                            text = pillText,
                                            style = changeStyle,
                                            color = pillFg,
                                            maxLines = 1,
                                            softWrap = false,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                                        )
                                    }
                                }
                            } else {
                                Text(
                                    text = "$pct share",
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



@Composable
internal fun ExactAmountChip(
    amount: String,
    label: String,
    foreground: Color,
    background: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    singleLine: Boolean = false,
    style: TextStyle = MaterialTheme.typography.labelSmall.copy(
        fontSize = 10.sp,
        fontWeight = FontWeight.Bold,
        fontFeatureSettings = "tnum",
        textDirection = TextDirection.Ltr
    )
) {
    val shape = RoundedCornerShape(6.dp)
    Surface(
        shape = shape,
        color = background,
        modifier = modifier.clip(shape).clickable(role = Role.Button, onClickLabel = label, onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = amount,
                maxLines = if (singleLine) 1 else Int.MAX_VALUE,
                softWrap = !singleLine,
                overflow = if (singleLine) TextOverflow.Ellipsis else TextOverflow.Clip,
                modifier = Modifier.weight(1f, fill = false),
                style = style,
                color = foreground
            )
            Icon(
                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                modifier = Modifier.size(12.dp),
                tint = foreground
            )
        }
    }
}


@Composable
internal fun AdaptiveAmount(
    label: String,
    amount: Double,
    currency: String,
    style: TextStyle,
    ink: Color,
    chipBackground: Color,
    decimals: Int = 2,
    showPositiveSign: Boolean = false,
    displayPrefix: String = "",
    chipModifier: Modifier = Modifier,
    displaySuffix: String = "",
    exactSuffix: String = displaySuffix,
    onEditExactAmount: (() -> Unit)? = null
) {
    var showExact by remember { mutableStateOf(false) }
    val sign = when {
        amount < 0 -> "−"
        showPositiveSign -> "+"
        else -> ""
    }
    val magnitude = kotlin.math.abs(amount)
    val display = displayPrefix + sign + Formatters.formatCurrency(magnitude, currency, decimals) + displaySuffix
    val amountStyle = style.copy(textDirection = TextDirection.Ltr)
    BoxWithConstraints {
        val measurer = rememberTextMeasurer()
        if (measurer.measure(display, amountStyle, maxLines = 1).size.width <= constraints.maxWidth) {
            Text(display, style = amountStyle, color = ink, maxLines = 1, softWrap = false)
        } else {
            val compactStyle = MaterialTheme.typography.labelLarge.copy(
                fontWeight = FontWeight.Bold, textDirection = TextDirection.Ltr
            )
            val chipContentWidth = constraints.maxWidth - with(LocalDensity.current) { 20.dp.roundToPx() }
            val compactValues = (2 downTo 0).map { precision ->
                displayPrefix + sign + Formatters.formatCompactCurrency(magnitude, currency, precision) + displaySuffix
            }
            val compactValue = compactValues.firstOrNull {
                measurer.measure(it, compactStyle, maxLines = 1).size.width <= chipContentWidth
            } ?: compactValues.last()
            ExactAmountChip(
                amount = compactValue,
                label = "Show exact ${label.lowercase(Locale.ROOT)}",
                foreground = ink,
                background = chipBackground,
                onClick = { showExact = true },
                modifier = chipModifier,
                singleLine = true,
                style = compactStyle
            )
        }
    }
    if (showExact) {
        ExactAmountDialog(
            title = label,
            detail = sign + Formatters.formatCurrency(magnitude, currency) + exactSuffix,
            onEdit = onEditExactAmount,
            onDismiss = { showExact = false }
        )
    }
}

@Composable
internal fun ConversionNote(count: Int, wallet: Boolean = false) {
    if (count == 0) return
    val pending = androidx.compose.ui.res.pluralStringResource(com.example.R.plurals.pending_conversion_transactions, count, count)
    Text("Converted amounts only · $pending." + if (wallet) " Instruments with only pending transactions appear after conversion." else "",
        style = MaterialTheme.typography.bodySmall, color = SavioSlateMuted)
}

@Composable
internal fun RefundBreakdown(gross: SpendLedger.GrossSpend, currency: String, showShares: Boolean = true) {
    val (outgoing, refunds) = gross
    if (refunds <= 0.0) return
    val excess = Formatters.currencyDifference(refunds, outgoing)
    val net = if (excess < 0.0) -excess else 0.0
    Text(
        "Outgoing ${Formatters.formatCurrency(outgoing, currency)} · Refunds −${Formatters.formatCurrency(refunds, currency)} · Net spend ${Formatters.formatCurrency(net, currency)}" +
            (if (excess > 0.0) "\nRefunds exceeded spending by ${Formatters.formatCurrency(excess, currency)}." else "") +
            if (showShares && outgoing > 0) "\nShares use positive net balances." else "",
        style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
        color = SavioSlateMuted,
        modifier = Modifier.padding(vertical = 8.dp)
    )
}

internal fun currencyPrecisionChange(current: Double, previous: Double): Double =
    Formatters.currencyDifference(current, previous)

internal fun formatChartAxisAmount(value: Double, currency: String): String {
    val amount = kotlin.math.abs(value)
    return if (amount >= 1000) Formatters.formatCompactCurrency(amount, currency)
    else Formatters.formatCurrency(amount, currency, if (amount % 1.0 == 0.0) 0 else 2)
}

@Composable
internal fun chartAxisWidth(labels: List<String>, style: TextStyle): androidx.compose.ui.unit.Dp {
    val measurer = rememberTextMeasurer()
    val maxWidthPx = labels.maxOf { measurer.measure(it, style, maxLines = 1).size.width }
    return with(LocalDensity.current) { maxWidthPx.toDp() } + 8.dp
}

@Composable
internal fun ExactAmountDialog(
    title: String,
    detail: String,
    onEdit: (() -> Unit)? = null,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.widthIn(max = 420.dp).border(1.dp, GlassCardBorder, SavioCardShape),
        shape = SavioCardShape,
        containerColor = GlassCardBg,
        tonalElevation = 0.dp,
        title = { Text(title, style = MaterialTheme.typography.titleLarge, color = SavioSlateDark) },
        text = { Text(detail, style = MaterialTheme.typography.bodyMedium, color = SavioSlateBody) },
        dismissButton = {
            if (onEdit != null) {
                TextButton(onClick = {
                    onDismiss()
                    onEdit()
                }) { Text("Edit limit", color = com.example.ui.theme.SavioAccentText) }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) {
                Text("Done", color = SavioSlateDark)
            }
        }
    )
}
