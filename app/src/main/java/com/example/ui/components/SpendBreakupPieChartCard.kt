package com.example.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
import com.example.ui.theme.SavioSpendRoseBg
import com.example.ui.theme.savioOutlinedTextFieldColors
import kotlinx.coroutines.launch
import java.text.NumberFormat
import java.util.Locale
import kotlin.math.atan2
import kotlin.math.hypot


data class CategorySpendSlice(
    val category: String,
    val amount: Double,
    val percentage: Float,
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
    onCategoryClick: ((String) -> Unit)? = null,
    onSetCategoryLimit: ((category: String, limit: Double) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    // Exclude blacklisted merchants, self transfers, and credit card bills from spend breakup
    val validExpenses = remember(expenses, blacklistedMerchants) {
        expenses.filterNot { exp ->
            val norm = exp.merchantOrRecipient.trim()
            val isBlacklisted = norm.isNotBlank() && blacklistedMerchants.any {
                norm.contains(it, ignoreCase = true) || it.contains(norm, ignoreCase = true)
            }
            val isSelf = exp.type == com.example.data.ExpenseType.SELF || exp.category.equals("Self", ignoreCase = true)
            val isCreditCard = exp.type == com.example.data.ExpenseType.CREDIT_CARD || exp.category.equals("Credit Card Bill", ignoreCase = true)
            exp.isExcluded || isBlacklisted || isSelf || isCreditCard
        }
    }

    if (validExpenses.isEmpty()) return

    val computedTotal = remember(validExpenses) {
        com.example.engine.SpendLedger.summarizeNetSpend(validExpenses)
    }
    val totalSpent = monthlyTotal ?: computedTotal
    if (totalSpent <= 0.0) return

    val merchantCategoryMap = remember(validExpenses) {
        validExpenses
            .filter {
                !it.isRefundOrReversal &&
                    it.category.isNotBlank() &&
                    !it.category.equals("Refund", ignoreCase = true) &&
                    !it.category.equals("Reimbursement", ignoreCase = true)
            }
            .associate { it.merchantOrRecipient.trim().lowercase() to it.category }
    }

    // Group expenses by category using net spend amounts (debits minus refunds and reversals)
    val grouped = remember(validExpenses, merchantCategoryMap) {
        validExpenses.groupBy { exp ->
            if (exp.isRefundOrReversal &&
                (exp.category.isBlank() || exp.category.equals("Refund", ignoreCase = true) || exp.category.equals("Reimbursement", ignoreCase = true))
            ) {
                merchantCategoryMap[exp.merchantOrRecipient.trim().lowercase()] ?: exp.category.ifBlank { "Uncategorized" }
            } else {
                exp.category.ifBlank { "Uncategorized" }
            }
        }
            .mapValues { (_, list) -> Pair(list.sumOf { it.effectiveSpendAmount }, list.size) }
            .filterValues { it.first > 0.0 }
            .toList()
            .sortedByDescending { it.second.first }
    }

    val categoriesTotal = remember(grouped) { grouped.sumOf { it.second.first } }
    val sliceBaseTotal = (if (categoriesTotal > 0.0) categoriesTotal else totalSpent).coerceAtLeast(1.0)

    val chartPalette = SavioChartPalette
    val uncategorizedSliceColor = SavioSlateSubtle
    val slices = remember(grouped, sliceBaseTotal, categoryLimits, uncategorizedSliceColor, chartPalette) {
        grouped.mapIndexed { index, (cat, pair) ->
            val (amt, count) = pair
            val color = if (cat.equals("Uncategorized", ignoreCase = true)) {
                uncategorizedSliceColor
            } else {
                chartPalette[index % chartPalette.size]
            }
            val pct = ((amt / sliceBaseTotal) * 100f).toFloat()
            val limit = categoryLimits[cat] ?: 0.0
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
            val sweep = (slice.percentage / 100f) * 360f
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
    LaunchedEffect(selectedCategory) {
        if (selectedCategory == null) {
            localSelectedCategory = null
        } else if (slices.any { it.category.equals(selectedCategory, ignoreCase = true) }) {
            localSelectedCategory = slices.first { it.category.equals(selectedCategory, ignoreCase = true) }.category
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
    LaunchedEffect(validExpenses, isReducedMotion) {
        if (isReducedMotion) {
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

    LaunchedEffect(activeBounds?.slice?.category, activeBounds?.drawStartAngle, activeBounds?.drawSweepAngle, hasExplicitSelection) {
        val target = activeBounds ?: return@LaunchedEffect
        val currentMod = ((selectorStartAngle.value % 360f) + 360f) % 360f
        val targetMod = ((target.drawStartAngle % 360f) + 360f) % 360f
        var delta = targetMod - currentMod
        if (delta > 180f) delta -= 360f
        if (delta < -180f) delta += 360f
        val destinationStart = selectorStartAngle.value + delta

        if (isReducedMotion) {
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

    val numberFormatter = remember {
        NumberFormat.getNumberInstance(Locale.US).apply {
            minimumFractionDigits = 2
            maximumFractionDigits = 2
        }
    }
    val shortFormatter = remember {
        NumberFormat.getNumberInstance(Locale.US).apply {
            minimumFractionDigits = 0
            maximumFractionDigits = 0
        }
    }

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
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp,
                            color = SavioSlateDark
                        )
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "${slices.size} ${if (slices.size == 1) "category" else "categories"} · tap ring or row to filter",
                        style = MaterialTheme.typography.labelSmall.copy(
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
                            Text(
                                text = "Filtered: ${sel.category} ($currency${shortFormatter.format(sel.amount)} · ${sel.txCount} tx)",
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    fontFeatureSettings = "tnum"
                                ),
                                color = com.example.ui.theme.SavioAccentText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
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
                        "${it.category} ${it.percentage.toInt()}%"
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
                    AnimatedContent(
                        targetState = activeSlice,
                        transitionSpec = {
                            (fadeIn(tween(220)) + slideInVertically(tween(240)) { it / 4 }) togetherWith
                                (fadeOut(tween(160)) + slideOutVertically(tween(180)) { -it / 4 })
                        },
                        label = "donut_center_readout"
                    ) { slice ->
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.width(104.dp)
                        ) {
                            Text(
                                text = slice.category,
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
                                text = "${slice.percentage.toInt()}%",
                                style = MaterialTheme.typography.titleLarge.copy(
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 24.sp,
                                    letterSpacing = (-0.5).sp,
                                    fontFeatureSettings = "tnum"
                                ),
                                color = SavioSlateDark
                            )
                            Text(
                                text = "$currency${numberFormatter.format(slice.amount)}",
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
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Segmented-Ribbon Category Details Rows (with proportional/limit bar & inline limit editor)
            Column(modifier = Modifier.fillMaxWidth()) {
                slices.forEachIndexed { index, slice ->
                    val isSelected = localSelectedCategory == slice.category
                    val limit = slice.limit
                    val hasLimit = limit > 0.0
                    val limitRatio = if (hasLimit) (slice.amount / limit).toFloat() else 0f
                    val isNearLimit = hasLimit && limitRatio >= 0.8f && limitRatio < 1.0f
                    val isOverLimit = hasLimit && limitRatio >= 1.0f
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
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                if (isUncategorized) {
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(SavioSpendRoseBg)
                                            .padding(horizontal = 6.dp, vertical = 2.dp)
                                    ) {
                                        Text(
                                            text = "Tap to tag",
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Bold
                                            ),
                                            color = SavioSpendRose,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.width(8.dp))

                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = "$currency${numberFormatter.format(slice.amount)}",
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        fontSize = 13.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        fontFeatureSettings = "tnum"
                                    ),
                                    color = SavioSlateDark
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "${slice.percentage.toInt()}%",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        fontFeatureSettings = "tnum"
                                    ),
                                    color = SavioSlateMuted,
                                    textAlign = TextAlign.End,
                                    modifier = Modifier.width(32.dp)
                                )
                            }
                        }

                        // Indented progress bar + budget limit status / inline "Set limit" action
                        Spacer(modifier = Modifier.height(6.dp))
                        val barProgress = if (hasLimit) {
                            limitRatio.coerceIn(0f, 1f)
                        } else {
                            (slice.percentage / 100f).coerceIn(0.03f, 1f)
                        }
                        val barColor = when {
                            isOverLimit -> SavioSpendRose
                            isNearLimit -> SavioGoldNotes
                            hasLimit -> SavioSavingsGreen
                            else -> slice.color.copy(alpha = 0.65f)
                        }
                        val limitLabel = when {
                            isOverLimit -> "Over limit · $currency${shortFormatter.format(limit)}"
                            isNearLimit -> "${(limitRatio * 100).toInt()}% of $currency${shortFormatter.format(limit)}"
                            hasLimit -> "Limit $currency${shortFormatter.format(limit)}"
                            onSetCategoryLimit != null -> "Set limit"
                            else -> "${slice.txCount} tx"
                        }
                        val limitLabelColor = when {
                            isOverLimit -> SavioSpendRose
                            isNearLimit -> SavioGoldNotes
                            hasLimit -> SavioSavingsGreen
                            else -> SavioSlateMuted
                        }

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

                            Text(
                                text = limitLabel,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 10.5.sp,
                                    fontFeatureSettings = "tnum",
                                    fontWeight = if (hasLimit) FontWeight.Bold else FontWeight.SemiBold
                                ),
                                color = limitLabelColor,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .then(
                                        if (onSetCategoryLimit != null) {
                                            Modifier.clickable { editingLimitSlice = slice }
                                        } else {
                                            Modifier
                                        }
                                    )
                                    .padding(horizontal = 3.dp, vertical = 1.dp)
                                    .testTag("category_limit_${slice.category}")
                            )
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
        var limitInput by remember(target.category) {
            mutableStateOf(if (target.limit > 0.0) target.limit.toLong().toString() else "")
        }

        AlertDialog(
            onDismissRequest = { editingLimitSlice = null },
            containerColor = GlassCardBg,
            shape = RoundedCornerShape(20.dp),
            title = {
                Text(
                    text = "${target.category} Monthly Limit",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = SavioSlateDark
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Spent this month: $currency${numberFormatter.format(target.amount)}. Leave blank or 0 to remove the cap.",
                        style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                        color = SavioSlateMuted
                    )
                    OutlinedTextField(
                        value = limitInput,
                        onValueChange = { raw ->
                            limitInput = raw.filter { it.isDigit() || it == '.' }
                        },
                        label = { Text("Limit ($currency)") },
                        placeholder = { Text("e.g. 5000") },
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
                        val parsed = limitInput.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
                        onSetCategoryLimit?.invoke(target.category, parsed)
                        editingLimitSlice = null
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = SavioForestBg,
                        contentColor = SavioForestInk
                    )
                ) {
                    Text("Save Limit", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (target.limit > 0.0) {
                        TextButton(
                            onClick = {
                                onSetCategoryLimit?.invoke(target.category, 0.0)
                                editingLimitSlice = null
                            }
                        ) {
                            Text("Remove", color = SavioSpendRose, fontWeight = FontWeight.SemiBold)
                        }
                    }
                    TextButton(onClick = { editingLimitSlice = null }) {
                        Text("Cancel", color = SavioSlateMuted)
                    }
                }
            }
        )
    }
}
