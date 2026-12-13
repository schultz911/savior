package com.example.ui.components

import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.text.style.TextDirection
import com.example.util.InputValidation
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.ExpenseEntity
import com.example.ui.theme.GlassBackgroundMesh
import com.example.ui.theme.GlassCardBg
import com.example.ui.theme.GlassCardBorder
import com.example.ui.theme.GlassCardBorderSubtle
import com.example.ui.theme.SavioCardShape
import com.example.ui.theme.SavioChartPalette
import com.example.ui.theme.SavioEmeraldBorder
import com.example.ui.theme.SavioEmeraldContainer
import com.example.ui.theme.SavioForestBg
import com.example.ui.theme.SavioForestInk
import com.example.ui.theme.SavioGoldNotes
import com.example.ui.theme.SavioInputShape
import com.example.ui.theme.SavioSavingsGreen
import com.example.ui.theme.SavioSlateDark
import com.example.ui.theme.SavioSlateMuted
import com.example.ui.theme.SavioSlateSubtle
import com.example.ui.theme.SavioSpendRose
import com.example.ui.theme.savioOutlinedTextFieldColors
import kotlinx.coroutines.launch
import kotlin.math.atan2
import kotlin.math.hypot


data class CategorySpendSlice(
    val category: String,
    val amount: Double,
    val percentage: Double,
    val color: Color,
    val limit: Double = 0.0,
    val txCount: Int = 0
)

private data class SliceArcBounds(
    val slice: CategorySpendSlice,
    val startAngle: Float,
    val sweepAngle: Float,
    val drawStartAngle: Float,
    val drawSweepAngle: Float
)

@Composable
fun SpendBreakupPieChartCard(
    expenses: List<ExpenseEntity>,
    currency: String,
    categoryLimits: Map<String, Double> = emptyMap(),
    blacklistedMerchants: Set<String> = emptySet(),
    monthlyTotal: Double? = null,
    selectedCategory: String? = null,
    matchingCount: Int? = null,
    includedCount: Int? = null,
    filterMonth: String? = null,
    onCategoryClick: ((String) -> Unit)? = null,
    onSetCategoryLimit: ((category: String, limit: Double) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val normalizedBlacklist = remember(blacklistedMerchants) {
        com.example.engine.SpendLedger.normalizeBlacklist(blacklistedMerchants)
    }
    val converted = remember(expenses, currency) { expenses.filter { it.hasDisplayAmount(currency) } }
    val pending = remember(expenses, currency, normalizedBlacklist) {
        com.example.engine.SpendLedger.pendingByCategory(expenses, currency, normalizedBlacklist)
    }
    val computedTotal = remember(converted, normalizedBlacklist) {
        com.example.engine.SpendLedger.summarizeNetSpend(converted, normalizedBlacklist)
    }
    val totalSpent = monthlyTotal ?: computedTotal

    val gross = remember(expenses, normalizedBlacklist, currency) {
        com.example.engine.SpendLedger.grossSpend(expenses, currency, normalizedBlacklist)
    }
    val breakdown = remember(converted, normalizedBlacklist) {
        com.example.engine.SpendLedger.categoryBreakdown(converted, normalizedBlacklist)
    }
    val grouped = remember(breakdown) {
        breakdown.filterValues { it.first > 0.0 }.toList().sortedByDescending { it.second.first }
    }
    if (grouped.isEmpty()) {
        RefundBreakdown(gross, currency, showShares = false)
        return
    }

    val categoriesTotal = remember(grouped) { grouped.sumOf { it.second.first } }
    val sliceBaseTotal = if (categoriesTotal > 0.0) categoriesTotal else totalSpent
    if (sliceBaseTotal <= 0.0) return

    val chartPalette = SavioChartPalette
    val uncategorizedSliceColor = SavioSlateSubtle
    val slices = remember(grouped, sliceBaseTotal, categoryLimits, uncategorizedSliceColor, chartPalette) {
        val limits = com.example.data.effectiveCategoryLimits(categoryLimits)
        grouped.mapIndexed { index, (cat, pair) ->
            val (amt, count) = pair
            val color = if (cat.equals("Uncategorized", ignoreCase = true)) {
                uncategorizedSliceColor
            } else {
                chartPalette[index % chartPalette.size]
            }
            val pct = amt / sliceBaseTotal * 100.0
            val limit = limits[cat] ?: 0.0
            CategorySpendSlice(
                category = cat,
                amount = amt,
                percentage = pct,
                color = color,
                limit = limit,
                txCount = count
            )
        }
    }

    val gapDegrees = if (slices.size > 1) 2.5f else 0f
    val arcBounds = remember(slices, gapDegrees) {
        var cursor = -90f
        slices.map { slice ->
            val sweep = (slice.percentage / 100.0).toFloat() * 360f
            val drawStart = cursor + (gapDegrees / 2f)
            val drawSweep = (sweep - gapDegrees).coerceAtLeast(1.2f)
            val bounds = SliceArcBounds(
                slice = slice,
                startAngle = cursor,
                sweepAngle = sweep,
                drawStartAngle = drawStart,
                drawSweepAngle = drawSweep
            )
            cursor += sweep
            bounds
        }
    }

    var localSelectedCategory by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(selectedCategory, slices) {
        if (selectedCategory == null) {
            localSelectedCategory = null
        } else {
            localSelectedCategory = slices.firstOrNull {
                it.category.equals(selectedCategory, ignoreCase = true)
            }?.category
        }
    }

    var editingLimitSlice by remember { mutableStateOf<CategorySpendSlice?>(null) }

    val selectedBounds = remember(arcBounds, localSelectedCategory) {
        arcBounds.firstOrNull { it.slice.category == localSelectedCategory }
    }
    val activeBounds = selectedBounds ?: arcBounds.firstOrNull()
    val hasExplicitSelection = selectedBounds != null

    val isReducedMotion = com.example.ui.theme.rememberIsReducedMotion()
    // Initial circular draw-in animation
    val chartSweepProgress = remember { Animatable(if (isReducedMotion) 1f else 0f) }
    var revealStarted by remember { mutableStateOf(false) }
    LaunchedEffect(grouped, isReducedMotion) {
        val reveal = !revealStarted && !isReducedMotion
        revealStarted = true
        if (!reveal) {
            chartSweepProgress.snapTo(1f)
        } else {
            chartSweepProgress.snapTo(0f)
            chartSweepProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 760, easing = FastOutSlowInEasing)
            )
        }
    }

    // Smooth circular selector arc that glides along the shortest angular path around the ring
    val selectorStartAngle = remember { Animatable(activeBounds?.drawStartAngle ?: -90f) }
    val selectorSweepAngle = remember { Animatable(activeBounds?.drawSweepAngle ?: 0f) }
    val selectorElevationAlpha = remember { Animatable(if (hasExplicitSelection) 1f else 0f) }

    var previousGroups by remember { mutableStateOf(grouped) }
    LaunchedEffect(grouped, activeBounds?.slice?.category, hasExplicitSelection, isReducedMotion) {
        val changedData = previousGroups != grouped
        previousGroups = grouped
        val target = activeBounds ?: return@LaunchedEffect
        val currentMod = ((selectorStartAngle.value % 360f) + 360f) % 360f
        val targetMod = ((target.drawStartAngle % 360f) + 360f) % 360f
        var delta = targetMod - currentMod
        if (delta > 180f) delta -= 360f
        if (delta < -180f) delta += 360f
        val destinationStart = selectorStartAngle.value + delta

        if (isReducedMotion || changedData) {
            selectorStartAngle.snapTo(destinationStart)
            selectorSweepAngle.snapTo(target.drawSweepAngle)
            selectorElevationAlpha.snapTo(if (hasExplicitSelection) 1f else 0f)
            return@LaunchedEffect
        }

        launch {
            selectorStartAngle.animateTo(
                targetValue = destinationStart,
                animationSpec = spring(
                    dampingRatio = androidx.compose.animation.core.Spring.DampingRatioNoBouncy,
                    stiffness = 260f
                )
            )
        }
        launch {
            selectorSweepAngle.animateTo(
                targetValue = target.drawSweepAngle,
                animationSpec = spring(
                    dampingRatio = androidx.compose.animation.core.Spring.DampingRatioNoBouncy,
                    stiffness = 260f
                )
            )
        }
        launch {
            selectorElevationAlpha.animateTo(
                targetValue = if (hasExplicitSelection) 1f else 0f,
                animationSpec = tween(durationMillis = 260, easing = FastOutSlowInEasing)
            )
        }
    }

    val selectorColor by animateColorAsState(
        targetValue = activeBounds?.slice?.color ?: SavioSlateDark,
        animationSpec = tween(durationMillis = 320, easing = FastOutSlowInEasing),
        label = "selector_color"
    )

    val inactiveSliceAlpha by animateFloatAsState(
        targetValue = if (hasExplicitSelection) 0.34f else 1f,
        animationSpec = tween(durationMillis = 280, easing = FastOutSlowInEasing),
        label = "inactive_slice_alpha"
    )

    val numberFormatter = sharedTransactionNumberFormatter
    fun selectCategory(category: String?) {
        val next = if (category != null && localSelectedCategory == category) null else category
        localSelectedCategory = next
        onCategoryClick?.invoke(next ?: "")
    }

    Card(
        modifier = modifier
            .fillMaxWidth()
            .testTag("spend_breakup_pie_card"),
        shape = SavioCardShape,
        colors = CardDefaults.cardColors(containerColor = GlassCardBg),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        border = BorderStroke(1.dp, GlassCardBorder)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp)
        ) {
            // Segmented-Ribbon Header: Clean title + subtle subtitle + tabular total
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Spend Breakup",
                        modifier = Modifier.semantics { heading() },
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp,
                            color = SavioSlateDark
                        )
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = androidx.compose.ui.res.pluralStringResource(com.example.R.plurals.category_filter_hint, slices.size, slices.size),
                        style = MaterialTheme.typography.labelSmall.copy(textDirection = TextDirection.Ltr,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Medium
                        ),
                        color = SavioSlateMuted
                    )
                }

                Spacer(modifier = Modifier.width(8.dp))

                Text(
                    text = "$currency${numberFormatter.format(totalSpent)}",
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 16.sp,
                        letterSpacing = (-0.3).sp,
                        fontFeatureSettings = "tnum",
                        color = SavioSlateDark
                    )
                )
            }

            ConversionNote(pending.values.sum())
            RefundBreakdown(gross, currency)

            // Active Category Filter Banner with explicit Clear button (Segmented Ribbon style)
            AnimatedVisibility(
                visible = selectedBounds != null,
                enter = fadeIn(tween(200)) + expandVertically(tween(220)),
                exit = fadeOut(tween(160)) + shrinkVertically(tween(180))
            ) {
                selectedBounds?.slice?.let { sel ->
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 12.dp)
                            .testTag("spend_breakup_filter_banner"),
                        shape = RoundedCornerShape(12.dp),
                        color = SavioEmeraldContainer,
                        border = BorderStroke(1.dp, SavioEmeraldBorder)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f)) {
                                val ink = com.example.ui.theme.SavioAccentText
                                val filterStyle = MaterialTheme.typography.labelMedium.copy(
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    fontFeatureSettings = "tnum"
                                )
                                Text("Filtered: ${sel.category}", style = filterStyle, color = ink)
                                if (filterMonth != null) Text(filterMonth, style = filterStyle, color = ink)
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Box(Modifier.weight(1f, fill = false)) {
                                        AdaptiveAmount(
                                            label = "${sel.category} total",
                                            amount = sel.amount,
                                            currency = currency,
                                            style = filterStyle,
                                            ink = ink,
                                            chipBackground = SavioEmeraldContainer
                                        )
                                    }
                                }
                                if (matchingCount != null && includedCount != null) {
                                    val counts = filterCountLabel(matchingCount, includedCount)
                                    Text(counts, style = filterStyle, color = ink)
                                }
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Surface(
                                shape = CircleShape,
                                color = SavioForestBg,
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .clickable { selectCategory(null) }
                                    .testTag("spend_breakup_clear_filter")
                            ) {
                                Text(
                                    text = "Clear",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = SavioForestInk,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Centered Precision Banknote Donut with Smooth Circular Gliding Selector
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(202.dp),
                contentAlignment = Alignment.Center
            ) {
                val pieSummary = remember(slices, totalSpent, currency) {
                    val top = slices.take(3).joinToString(", ") {
                        "${it.category} ${com.example.util.Formatters.percentLabel(it.percentage)}"
                    }
                    "Spend breakup chart, total $currency${numberFormatter.format(totalSpent)}. Top categories: $top"
                }
                val baseRingColor = GlassBackgroundMesh
                Canvas(
                    modifier = Modifier
                        .size(194.dp)
                        .testTag("pie_chart_canvas")
                        .semantics { contentDescription = pieSummary }
                        .pointerInput(arcBounds) {
                            detectTapGestures { tapOffset ->
                                val cx = size.width / 2f
                                val cy = size.height / 2f
                                val dx = tapOffset.x - cx
                                val dy = tapOffset.y - cy
                                val dist = hypot(dx, dy)
                                val outerR = size.width / 2f
                                val innerR = outerR * 0.44f
                                if (dist in innerR..outerR) {
                                    val rawDeg = Math.toDegrees(atan2(dy.toDouble(), dx.toDouble())).toFloat()
                                    val normalizedFromTop = (rawDeg + 90f + 360f) % 360f
                                    val hit = arcBounds.firstOrNull { bounds ->
                                        val startFromTop = (bounds.startAngle + 90f + 360f) % 360f
                                        normalizedFromTop >= startFromTop && normalizedFromTop < startFromTop + bounds.sweepAngle
                                    }
                                    if (hit != null) {
                                        selectCategory(hit.slice.category)
                                    }
                                } else if (localSelectedCategory != null) {
                                    selectCategory(null)
                                }
                            }
                        }
                ) {
                    val baseStroke = 25.dp.toPx()
                    val selectedBandStroke = 30.dp.toPx()
                    val outerRailStroke = 3.5.dp.toPx()
                    val outerRailGap = 5.dp.toPx()

                    val ringInset = outerRailStroke + outerRailGap + (selectedBandStroke / 2f)
                    val arcSize = Size(size.width - ringInset * 2f, size.height - ringInset * 2f)
                    val topLeft = Offset(ringInset, ringInset)

                    // Subtle warm-stone base ring
                    drawArc(
                        color = baseRingColor,
                        startAngle = 0f,
                        sweepAngle = 360f,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = baseStroke, cap = StrokeCap.Butt)
                    )

                    val progress = chartSweepProgress.value

                    // Base category segments (dim smoothly when another slice is selected)
                    for (bounds in arcBounds) {
                        val animatedSweep = bounds.sweepAngle * progress
                        if (animatedSweep <= 0.1f) continue
                        val effectiveSweep = (animatedSweep - gapDegrees).coerceAtLeast(0.8f)
                        val isTarget = localSelectedCategory == bounds.slice.category
                        val alpha = if (hasExplicitSelection && !isTarget) inactiveSliceAlpha else 1f

                        drawArc(
                            color = bounds.slice.color.copy(alpha = alpha),
                            startAngle = bounds.startAngle + (gapDegrees / 2f),
                            sweepAngle = effectiveSweep,
                            useCenter = false,
                            topLeft = topLeft,
                            size = arcSize,
                            style = Stroke(width = baseStroke, cap = StrokeCap.Butt)
                        )
                    }

                    // Gliding circular selector: travels smoothly along the ring & settles flush on selected segment
                    val glideAlpha = selectorElevationAlpha.value
                    val glideSweep = (selectorSweepAngle.value * progress).coerceAtLeast(1.2f)
                    if (glideAlpha > 0.01f && progress > 0.15f) {
                        drawArc(
                            color = selectorColor.copy(alpha = 0.96f * glideAlpha),
                            startAngle = selectorStartAngle.value,
                            sweepAngle = glideSweep,
                            useCenter = false,
                            topLeft = topLeft,
                            size = arcSize,
                            style = Stroke(width = selectedBandStroke, cap = StrokeCap.Butt)
                        )

                        val railInset = outerRailStroke / 2f + 1.dp.toPx()
                        val railSize = Size(size.width - railInset * 2f, size.height - railInset * 2f)
                        val railTopLeft = Offset(railInset, railInset)
                        drawArc(
                            color = selectorColor.copy(alpha = 0.85f * glideAlpha),
                            startAngle = selectorStartAngle.value,
                            sweepAngle = glideSweep,
                            useCenter = false,
                            topLeft = railTopLeft,
                            size = railSize,
                            style = Stroke(width = outerRailStroke, cap = StrokeCap.Round)
                        )
                    }
                }

                // Animated Center Readout synced with the gliding selector
                val activeSlice = activeBounds?.slice
                if (activeSlice != null) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.width(104.dp)
                    ) {
                        Text(
                            text = activeSlice.category,
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 11.sp
                            ),
                            color = SavioSlateMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = com.example.util.Formatters.percentLabel(activeSlice.percentage),
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 24.sp,
                                letterSpacing = (-0.5).sp,
                                fontFeatureSettings = "tnum"
                            ),
                            color = SavioSlateDark
                        )
                        Text(
                            text = "$currency${numberFormatter.format(activeSlice.amount)}",
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 11.5.sp,
                                fontFeatureSettings = "tnum"
                            ),
                            color = SavioSlateDark,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Segmented-Ribbon Category Details Rows (with proportional/limit bar & inline limit editor)
            Column(modifier = Modifier.fillMaxWidth()) {
                slices.forEachIndexed { index, slice ->
                    val isSelected = localSelectedCategory == slice.category
                    val limit = slice.limit
                    val hasLimit = limit > 0.0
                    val limitRatio = if (hasLimit) (slice.amount / limit).toFloat() else 0f
                    val difference = currencyPrecisionChange(slice.amount, limit)
                    val isNearLimit = hasLimit && difference < 0 && com.example.util.Formatters.percentUsed(slice.amount, limit) >= 80
                    val isOverLimit = hasLimit && difference > 0
                    val isUncategorized = slice.category.equals("Uncategorized", ignoreCase = true)

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (isSelected) SavioEmeraldContainer else Color.Transparent)
                            .clickable { selectCategory(slice.category) }
                            .padding(horizontal = 8.dp, vertical = 9.dp)
                            .testTag("category_slice_${slice.category}")
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                // Crisp 9dp rounded-square swatch
                                Box(
                                    modifier = Modifier
                                        .size(9.dp)
                                        .clip(RoundedCornerShape(3.dp))
                                        .background(slice.color)
                                )
                                Spacer(modifier = Modifier.width(9.dp))
                                Text(
                                    text = slice.category,
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        fontSize = 13.5.sp,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold
                                    ),
                                    color = SavioSlateDark,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                if (isUncategorized) {
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(com.example.ui.theme.SavioEmeraldContainer)
                                            .padding(horizontal = 6.dp, vertical = 2.dp)
                                    ) {
                                        Text(
                                            text = "Tap to filter",
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Bold
                                            ),
                                            color = com.example.ui.theme.SavioAccentText,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.width(8.dp))

                            Row(verticalAlignment = Alignment.CenterVertically) {
                                BoxWithConstraints {
                                    val reserved = if (isUncategorized) 230.dp else 152.dp
                                    Box(Modifier.widthIn(max = (maxWidth - reserved).coerceAtLeast(78.dp))) {
                                        AdaptiveAmount(
                                            label = slice.category,
                                            amount = slice.amount,
                                            currency = currency,
                                            style = MaterialTheme.typography.bodyMedium.copy(
                                                fontSize = 13.5.sp, fontWeight = FontWeight.Bold,
                                                fontFeatureSettings = "tnum"
                                            ),
                                            ink = SavioSlateDark,
                                            chipBackground = SavioEmeraldContainer
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = com.example.util.Formatters.percentLabel(slice.percentage),
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        fontFeatureSettings = "tnum"
                                    ),
                                    color = SavioSlateMuted,
                                    textAlign = TextAlign.End,
                                    modifier = Modifier.widthIn(min = 32.dp)
                                )
                            }
                        }

                        // Indented progress bar + budget limit status / inline "Set limit" action
                        Spacer(modifier = Modifier.height(6.dp))
                        val barProgress = if (hasLimit) {
                            limitRatio.coerceIn(0f, 1f)
                        } else {
                            (slice.percentage / 100.0).toFloat().coerceIn(0f, 1f)
                        }
                        val barColor = when {
                            isOverLimit -> SavioSpendRose
                            isNearLimit -> SavioGoldNotes
                            hasLimit -> SavioSavingsGreen
                            else -> slice.color.copy(alpha = 0.65f)
                        }
                        val limitPrefix = when {
                            isOverLimit -> "Over limit · "
                            difference == 0.0 -> "Limit reached · "
                            isNearLimit -> "${com.example.util.Formatters.nearLimitLabel(slice.amount, limit)} of "
                            else -> "Limit "
                        }
                        val limitLabelColor = when {
                            isOverLimit -> SavioSpendRose
                            isNearLimit -> SavioGoldNotes
                            hasLimit -> SavioSavingsGreen
                            else -> SavioSlateMuted
                        }

                        BoxWithConstraints(Modifier.fillMaxWidth()) {
                            val limitWidth = maxWidth * 0.68f
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 18.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                LinearProgressIndicator(
                                    progress = { barProgress },
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(4.dp)
                                        .clip(CircleShape),
                                    color = barColor,
                                    trackColor = GlassBackgroundMesh,
                                    gapSize = 0.dp,
                                    drawStopIndicator = {}
                                )

                                Spacer(modifier = Modifier.width(8.dp))

                                val editLimit = if (onSetCategoryLimit != null) {
                                    Modifier.clickable { editingLimitSlice = slice }.minimumInteractiveComponentSize()
                                } else Modifier
                                val limitModifier = Modifier.clip(RoundedCornerShape(6.dp))
                                    .then(editLimit)
                                    .padding(horizontal = 3.dp, vertical = 1.dp)
                                    .testTag("category_limit_${slice.category}")
                                val limitStyle = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 10.5.sp,
                                    fontFeatureSettings = "tnum",
                                    fontWeight = if (hasLimit) FontWeight.Bold else FontWeight.SemiBold
                                )
                                if (hasLimit) {
                                    Row(modifier = Modifier.widthIn(max = limitWidth).then(limitModifier),
                                        verticalAlignment = Alignment.CenterVertically) {
                                        if (onSetCategoryLimit != null) {
                                            androidx.compose.material3.Icon(Icons.Default.Edit, "Edit limit", Modifier.size(14.dp), tint = limitLabelColor)
                                            Spacer(Modifier.width(4.dp))
                                        }
                                        AdaptiveAmount(
                                            label = "${slice.category} limit",
                                            amount = limit,
                                            currency = currency,
                                            style = limitStyle,
                                            ink = limitLabelColor,
                                            chipBackground = GlassCardBg,
                                            displayPrefix = limitPrefix,
                                            onEditExactAmount = if (onSetCategoryLimit != null) {
                                                { editingLimitSlice = slice }
                                            } else null
                                        )
                                    }
                                } else {
                                    Text(
                                        text = if (onSetCategoryLimit != null) "Set limit" else "${slice.txCount} tx",
                                        style = limitStyle,
                                        color = limitLabelColor,
                                        modifier = limitModifier
                                    )
                                }
                            }
                        }
                    }

                    val nextIsSelected = index < slices.lastIndex && localSelectedCategory == slices[index + 1].category
                    if (index < slices.lastIndex && !isSelected && !nextIsSelected) {
                        HorizontalDivider(
                            color = GlassCardBorderSubtle,
                            thickness = 1.dp,
                            modifier = Modifier.padding(horizontal = 8.dp)
                        )
                    }
                }
            }
        }
    }

    // Inline Category Limit Dialog
    editingLimitSlice?.let { target ->
        CategoryLimitDialog(
            target, currency, filterMonth, pending[target.category] ?: 0, onSetCategoryLimit,
            onDismiss = { editingLimitSlice = null }
        )
    }
}

@Composable
private fun CategoryLimitDialog(
    target: CategorySpendSlice,
    currency: String,
    filterMonth: String?,
    pendingCount: Int,
    onSetCategoryLimit: ((String, Double) -> Unit)?,
    onDismiss: () -> Unit
) {
    val numberFormatter = sharedTransactionNumberFormatter
    var limitInput by remember(target.category, target.limit) {
        mutableStateOf(if (target.limit > 0.0) InputValidation.formatEnteredAmount(target.limit) else "")
    }
    val initialInput = remember(target.category, target.limit) { limitInput }
    ProtectNotificationDraft(limitInput != initialInput) { onDismiss() }
    var failedAttempts by remember(target.category) { androidx.compose.runtime.mutableIntStateOf(0) }
    val showLimitError = failedAttempts > 0

    AlertDialog(
        onDismissRequest = onDismiss,
        properties = androidx.compose.ui.window.DialogProperties(decorFitsSystemWindows = false),
        modifier = Modifier.imePadding(),
        containerColor = GlassCardBg,
        shape = RoundedCornerShape(20.dp),
        text = {
            val scroll = rememberScrollState()
            LaunchedEffect(failedAttempts, scroll.maxValue) {
                if (showLimitError) scroll.scrollTo(scroll.maxValue)
            }
            ScrollableConfirmationBody(scroll = scroll) {
                Text(
                    text = "${target.category} monthly limit",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = SavioSlateDark
                )
                Text(
                    text = "${filterMonth ?: "Selected month"} spend · $currency${numberFormatter.format(target.amount)}. The limit applies each month. ${if (target.limit > 0) "Leave blank or enter 0 to remove the limit." else "Enter a positive limit."} Example: ${InputValidation.formatEnteredAmount(12.34)}.",
                    style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                    color = SavioSlateMuted
                )
                ConversionNote(pendingCount)
                OutlinedTextField(
                    value = limitInput,
                    onValueChange = { raw ->
                        limitInput = raw
                        failedAttempts = 0
                    },
                    label = { Text("Limit ($currency)") },
                    placeholder = { Text(InputValidation.formatEnteredAmount(12.34)) },
                    isError = showLimitError,
                    supportingText = if (showLimitError) {
                        { Text(if (target.limit <= 0 && (limitInput.isBlank() || InputValidation.parseEnteredAmount(limitInput) == 0.0)) "Enter a limit above zero." else "Enter ${if (target.limit > 0) "a limit from 0 to" else "a positive limit up to"} ${com.example.util.InputValidation.maximumLabel(currency)} with up to two decimal places, such as ${InputValidation.formatEnteredAmount(12.34)}.") }
                    } else null,
                    singleLine = true,
                    shape = SavioInputShape,
                    colors = savioOutlinedTextFieldColors(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("category_limit_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val parsed = if (limitInput.isBlank()) 0.0 else InputValidation.parseEnteredAmount(limitInput)
                    if (parsed == null || (target.limit <= 0 && parsed == 0.0)) {
                        failedAttempts++
                        return@Button
                    }
                    onSetCategoryLimit?.invoke(target.category, parsed)
                    onDismiss()
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = SavioForestBg,
                    contentColor = SavioForestInk
                )
            ) {
                Text("Save limit", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (target.limit > 0.0) {
                    TextButton(
                        onClick = {
                            onSetCategoryLimit?.invoke(target.category, 0.0)
                            onDismiss()
                        }
                    ) {
                        Text("Remove", color = SavioSpendRose, fontWeight = FontWeight.SemiBold)
                    }
                }
                TextButton(onClick = onDismiss) {
                    Text("Cancel", color = SavioSlateMuted)
                }
            }
        }
    )
}

@Composable
internal fun filterCountLabel(matching: Int, included: Int?): String =
    if (included == null || matching == included)
        androidx.compose.ui.res.pluralStringResource(com.example.R.plurals.filter_matches, matching, matching)
    else androidx.compose.ui.res.pluralStringResource(com.example.R.plurals.filter_included, matching, matching, included)
