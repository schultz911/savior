package com.example.ui.components

import com.example.engine.SpendLedger.ConversionCoverage
import androidx.compose.ui.semantics.heading
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.models.DailyBurnDownData
import com.example.ui.theme.GlassCardBg
import com.example.ui.theme.GlassCardBorder
import com.example.ui.theme.GlassCardBorderSubtle
import com.example.ui.theme.SavioEmeraldBorder
import com.example.ui.theme.SavioEmeraldContainer
import com.example.ui.theme.SavioSlateDark
import com.example.ui.theme.SavioSlateMuted
import com.example.ui.theme.SavioSlateSubtle
import com.example.ui.theme.SavioSpendRose
import com.example.ui.theme.SavioSpendRoseBg
import com.example.ui.theme.SavioSpendRoseBorder
import java.text.NumberFormat
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DailyBurnDownChart(
    burnDownData: DailyBurnDownData,
    currency: String,
    modifier: Modifier = Modifier,
    revealMonth: String = "",
    conversionCoverage: ConversionCoverage = ConversionCoverage.COMPLETE
) {
    val numberFormatter = remember {
        NumberFormat.getNumberInstance(Locale.getDefault()).apply {
            minimumFractionDigits = 0
            maximumFractionDigits = 2
        }
    }

    val status = burnDownData.pacingStatus
    val isOverPaced = status != com.example.ui.PacingStatus.ON_TRACK
    val accentColor = if (isOverPaced) SavioSpendRose else com.example.ui.theme.SavioAccentText
    val statusBg = if (isOverPaced) SavioSpendRoseBg else SavioEmeraldContainer
    val statusBorder = if (isOverPaced) SavioSpendRoseBorder else SavioEmeraldBorder
    val statusTextColor = if (isOverPaced) SavioSpendRose else com.example.ui.theme.SavioAccentText

    val budget = burnDownData.monthlyBudget
    val currentSpend = burnDownData.currentCumulativeSpend
    val projectedEnd = burnDownData.projectedMonthEndSpend
    val daysInMonth = burnDownData.daysInMonth.coerceAtLeast(28)
    val currentDay = burnDownData.currentDay.coerceIn(1, daysInMonth)
    val hasProjection = currentDay < daysInMonth
    val points = burnDownData.points

    val maxVal = remember(budget, projectedEnd, points) {
        val peakCumulative = points.maxOfOrNull { it.cumulativeSpend } ?: 0.0
        val rawMax = maxOf(
            budget,
            projectedEnd,
            peakCumulative * 1.15
        )
        velocityAxisCeiling(rawMax)
    }

    val isReducedMotion = com.example.ui.theme.rememberIsReducedMotion()
    val progressAnim = remember(revealMonth) { Animatable(if (isReducedMotion) 1f else 0f) }
    var revealStarted by remember(revealMonth) { mutableStateOf(false) }
    LaunchedEffect(revealMonth, points, isReducedMotion) {
        val reveal = !revealStarted && !isReducedMotion && points.size > 1
        revealStarted = true
        if (!reveal) {
            progressAnim.snapTo(1f)
        } else {
            progressAnim.snapTo(0f)
            progressAnim.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 720, easing = FastOutSlowInEasing)
            )
        }
    }

    val dashProjection = remember { PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f) }
    val dashBudget = remember { PathEffect.dashPathEffect(floatArrayOf(16f, 4f), 0f) }
    val dashPace = remember { PathEffect.dashPathEffect(floatArrayOf(2f, 4f), 0f) }
    val dashCursor = remember { PathEffect.dashPathEffect(floatArrayOf(5f, 5f), 0f) }

    Card(
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = GlassCardBg),
        modifier = modifier
            .fillMaxWidth()
            .border(1.dp, GlassCardBorder, RoundedCornerShape(24.dp))
            .testTag("daily_burndown_card")
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            // Header: Clean title + pacing subtitle + status pill (no redundant icon)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "Spend Velocity",
                            modifier = Modifier
                                .weight(1f, fill = false)
                                .semantics { heading() },
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.Bold,
                                fontSize = 16.sp
                            ),
                            color = SavioSlateDark
                        )
                        if (conversionCoverage != ConversionCoverage.UNAVAILABLE) {
                            var showLegend by remember { mutableStateOf(false) }
                            val guideInk = SavioSlateMuted
                            Box {
                                IconButton(
                                    onClick = { showLegend = true },
                                    modifier = Modifier
                                        .size(32.dp)
                                        .testTag("spend_velocity_legend_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Info,
                                        contentDescription = "About Spend Velocity",
                                        modifier = Modifier.size(18.dp),
                                        tint = SavioSlateMuted
                                    )
                                }
                                DropdownMenu(
                                    expanded = showLegend,
                                    onDismissRequest = { showLegend = false },
                                    shape = RoundedCornerShape(12.dp),
                                    containerColor = GlassCardBg,
                                    border = BorderStroke(1.dp, GlassCardBorder),
                                    shadowElevation = 4.dp
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .widthIn(min = 168.dp, max = 240.dp)
                                            .padding(horizontal = 14.dp, vertical = 6.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        VelocityLegendItem("Actual", accentColor)
                                        if (hasProjection && projectedEnd > 0.0) {
                                            VelocityLegendItem("Projected", accentColor, dashProjection)
                                        }
                                        if (budget > 0.0) {
                                            VelocityLegendItem("Budget ceiling", guideInk, dashBudget)
                                            VelocityLegendItem("Ideal pace", guideInk, dashPace)
                                        }
                                    }
                                }
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(2.dp))
                    val detailStyle = MaterialTheme.typography.bodySmall.copy(
                        fontSize = 12.sp, fontFeatureSettings = "tnum"
                    )
                    val dayLabel = "Day $currentDay of $daysInMonth"
                    if (budget > 0.0) {
                        FlowRow {
                            Text("$dayLabel · ", style = detailStyle, color = SavioSlateMuted)
                            AdaptiveAmount(
                                label = "Monthly budget", amount = budget, currency = currency,
                                style = detailStyle, ink = SavioSlateMuted, chipBackground = SavioEmeraldContainer,
                                displaySuffix = " budget", exactSuffix = ""
                            )
                        }
                    } else {
                        Text("$dayLabel pacing", style = detailStyle, color = SavioSlateMuted)
                    }
                }

                Spacer(modifier = Modifier.width(8.dp))

                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = statusBg,
                    border = BorderStroke(1.dp, statusBorder)
                ) {
                    Text(
                        text = when {
                            conversionCoverage == ConversionCoverage.UNAVAILABLE -> "Pace unavailable"
                            budget <= 0.0 -> "No monthly budget"
                            burnDownData.reservePending -> "Pace unavailable"
                            conversionCoverage == ConversionCoverage.PARTIAL -> "Provisional · ${status.label}"
                            isOverPaced -> "▲ ${status.label}"
                            else -> "▼ ${status.label}"
                        },
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp
                        ),
                        color = statusTextColor,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            if (conversionCoverage == ConversionCoverage.UNAVAILABLE) {
                Text("Spending pace will appear after conversion.",
                    style = MaterialTheme.typography.bodySmall, color = SavioSlateMuted)
                return@Column
            }
            if (conversionCoverage == ConversionCoverage.PARTIAL) {
                Text("Based on converted spend only. Figures are provisional.",
                    style = MaterialTheme.typography.labelSmall, color = SavioSlateMuted)
            }

            // Trajectory Curve Plot with Y-Axis Ticks + X-Axis Day Markers
            val plotHeightDp = 136.dp
            val topTick = formatChartAxisAmount(maxVal, currency)
            val zeroTick = "${currency}0"
            val budgetTick = formatChartAxisAmount(budget, currency)
            val showBudgetTick = budget > 0.0 && budget < maxVal * 0.88 && budget > maxVal * 0.14
            val axisStyle = MaterialTheme.typography.labelSmall.copy(
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                fontFeatureSettings = "tnum",
                textDirection = TextDirection.Ltr
            )
            val axisWidth = chartAxisWidth(
                listOfNotNull(topTick, zeroTick, budgetTick.takeIf { showBudgetTick }),
                axisStyle
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top
            ) {
                // Y-Axis Ticks
                Box(
                    modifier = Modifier
                        .width(axisWidth)
                        .height(plotHeightDp)
                        .padding(end = 6.dp)
                ) {
                    Text(
                        text = topTick,
                        style = axisStyle,
                        color = SavioSlateSubtle,
                        maxLines = 1,
                        modifier = Modifier.align(Alignment.TopEnd)
                    )

                    if (showBudgetTick) {
                        val budgetFractionFromTop = (1.0 - (budget / maxVal)).toFloat().coerceIn(0.12f, 0.82f)
                        Text(
                            text = budgetTick,
                            style = axisStyle,
                            color = SavioSlateMuted,
                            maxLines = 1,
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .offset(y = plotHeightDp * budgetFractionFromTop - 7.dp)
                        )
                    }

                    Text(
                        text = zeroTick,
                        style = axisStyle,
                        color = SavioSlateSubtle,
                        maxLines = 1,
                        modifier = Modifier.align(Alignment.BottomEnd)
                    )
                }

                // Canvas + X-axis labels
                Column(modifier = Modifier.weight(1f)) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(plotHeightDp)
                    ) {
                        val chartSummary = if (budget > 0.0) {
                            val pace = if (burnDownData.reservePending) "Pace unavailable" else status.label
                            "Daily spend trajectory chart, day $currentDay of $daysInMonth, $pace against $currency${numberFormatter.format(com.example.util.Formatters.currencyValue(budget))} budget"
                        } else {
                            "Daily spend trajectory chart, day $currentDay of $daysInMonth, no monthly budget"
                        }
                        val chartBorderSubtle = GlassCardBorderSubtle
                        val chartBorder = GlassCardBorder
                        val budgetGuideInk = SavioSlateMuted
                        val chartCardBg = GlassCardBg
                        Canvas(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 4.dp, vertical = 6.dp)
                                .semantics { contentDescription = chartSummary }
                        ) {
                            val w = size.width
                            val h = size.height
                            val maxF = maxVal.toFloat()
                            val anim = progressAnim.value

                            fun xOf(day: Int): Float =
                                ((day - 1).toFloat() / (daysInMonth - 1).toFloat()).coerceIn(0f, 1f) * w

                            fun yOf(amount: Double): Float =
                                h * (1f - (amount.toFloat() / maxF).coerceIn(0f, 1f))

                            // Baseline & subtle top guide
                            drawLine(
                                color = chartBorderSubtle,
                                start = Offset(0f, 0f),
                                end = Offset(w, 0f),
                                strokeWidth = 1.dp.toPx()
                            )
                            drawLine(
                                color = chartBorder,
                                start = Offset(0f, h),
                                end = Offset(w, h),
                                strokeWidth = 1.dp.toPx()
                            )

                            // Budget ceiling & diagonal ideal-pace guide (only when budget > 0)
                            if (budget > 0.0) {
                                val budgetY = yOf(budget)
                                drawLine(
                                    color = budgetGuideInk,
                                    start = Offset(0f, budgetY),
                                    end = Offset(w, budgetY),
                                    strokeWidth = 1.8.dp.toPx(),
                                    pathEffect = dashBudget
                                )
                                drawLine(
                                    color = budgetGuideInk,
                                    start = Offset(xOf(1), yOf(budget / daysInMonth.coerceAtLeast(1))),
                                    end = Offset(xOf(daysInMonth), budgetY),
                                    strokeWidth = 1.8.dp.toPx(),
                                    pathEffect = dashPace
                                )
                            }

                            // Actual Cumulative Curve + Dotted Projection to Day 31
                            if (points.isNotEmpty()) {
                                val curvePath = Path()
                                val fillPath = Path()

                                val firstX = xOf(points.first().dayOfMonth)
                                val firstY = yOf(points.first().cumulativeSpend)

                                curvePath.moveTo(firstX, firstY)
                                fillPath.moveTo(firstX, h)
                                fillPath.lineTo(firstX, firstY)

                                for (i in 0 until points.size - 1) {
                                    val p0 = points[i]
                                    val p1 = points[i + 1]
                                    val x0 = xOf(p0.dayOfMonth)
                                    val y0 = yOf(p0.cumulativeSpend)
                                    val x1 = xOf(p1.dayOfMonth)
                                    val y1 = yOf(p1.cumulativeSpend)
                                    val cx = (x0 + x1) / 2f
                                    curvePath.cubicTo(cx, y0, cx, y1, x1, y1)
                                    fillPath.cubicTo(cx, y0, cx, y1, x1, y1)
                                }

                                val lastPt = points.last()
                                val lastX = xOf(lastPt.dayOfMonth)
                                val lastY = yOf(lastPt.cumulativeSpend)

                                fillPath.lineTo(lastX, h)
                                fillPath.close()

                                // Dotted extrapolated projection from Today -> Day 31
                                if (anim >= 1f && hasProjection && lastPt.dayOfMonth < daysInMonth && projectedEnd > 0.0) {
                                    val projX = xOf(daysInMonth)
                                    val projY = yOf(projectedEnd)
                                    drawLine(
                                        color = accentColor.copy(alpha = 0.72f),
                                        start = Offset(lastX, lastY),
                                        end = Offset(projX, projY),
                                        strokeWidth = 2.dp.toPx(),
                                        cap = StrokeCap.Round,
                                        pathEffect = dashProjection
                                    )
                                    drawCircle(
                                        color = chartCardBg,
                                        radius = 4.dp.toPx(),
                                        center = Offset(projX, projY)
                                    )
                                    drawCircle(
                                        color = accentColor,
                                        radius = 3.5.dp.toPx(),
                                        center = Offset(projX, projY),
                                        style = Stroke(width = 1.8.dp.toPx())
                                    )
                                }

                                clipRect(right = firstX + (lastX - firstX) * anim + if (anim >= 1f) 4.dp.toPx() else 0f) {
                                    // Soft gradient fill beneath actual curve
                                    drawPath(
                                        path = fillPath,
                                        brush = Brush.verticalGradient(
                                            colors = listOf(
                                                accentColor.copy(alpha = 0.22f),
                                                accentColor.copy(alpha = 0.01f)
                                            ),
                                            startY = 0f,
                                            endY = h
                                        )
                                    )

                                    // Actual spend curve stroke
                                    drawPath(
                                        path = curvePath,
                                        color = accentColor,
                                        style = Stroke(width = 2.6.dp.toPx(), cap = StrokeCap.Round)
                                    )
                                }

                                if (anim >= 1f) {
                                    // Subtle vertical cursor from active day to baseline
                                    drawLine(
                                        color = accentColor.copy(alpha = 0.32f),
                                        start = Offset(lastX, lastY),
                                        end = Offset(lastX, h),
                                        strokeWidth = 1.dp.toPx(),
                                        pathEffect = dashCursor
                                    )

                                    // Ringed active day marker
                                    drawCircle(
                                        color = chartCardBg,
                                        radius = 5.5.dp.toPx(),
                                        center = Offset(lastX, lastY)
                                    )
                                    drawCircle(
                                        color = accentColor,
                                        radius = 4.5.dp.toPx(),
                                        center = Offset(lastX, lastY),
                                        style = Stroke(width = 2.4.dp.toPx())
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(4.dp))

                    // X-Axis Day Markers
                    SpendDayAxis(daysInMonth, currentDay, accentColor)
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
            HorizontalDivider(thickness = 1.dp, color = GlassCardBorderSubtle)
            Spacer(modifier = Modifier.height(12.dp))

            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val spacing = 4.dp
                val metricCount = if (hasProjection) 3 else 2
                val columnWidth = (maxWidth - spacing * (metricCount - 1)) / metricCount
                Row(horizontalArrangement = Arrangement.spacedBy(spacing)) {
                    VelocityMetric("Spent", currentSpend, currency, SavioSlateDark, columnWidth, Alignment.Start)
                    VelocityMetric(
                        "Average per day", burnDownData.currentBurnRatePerDay, currency, accentColor,
                        columnWidth, if (hasProjection) Alignment.CenterHorizontally else Alignment.End
                    )
                    if (hasProjection) VelocityMetric(
                        "Projected", projectedEnd, currency,
                        if (budget > 0.0 && com.example.util.Formatters.currencyDifference(projectedEnd, budget) > 0.0) SavioSpendRose else SavioSlateDark,
                        columnWidth, Alignment.End
                    )
                }
            }
        }
    }
}


@Composable
private fun VelocityLegendItem(
    label: String,
    ink: androidx.compose.ui.graphics.Color,
    dash: PathEffect? = null
) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Canvas(Modifier.width(20.dp).height(4.dp)) {
            drawLine(
                color = ink,
                start = Offset(0f, center.y),
                end = Offset(size.width, center.y),
                strokeWidth = 1.8.dp.toPx(),
                pathEffect = dash
            )
        }
        Text(label, style = MaterialTheme.typography.labelSmall, color = SavioSlateMuted)
    }
}

@Composable
private fun VelocityMetric(
    label: String,
    value: Double,
    currency: String,
    ink: androidx.compose.ui.graphics.Color,
    width: androidx.compose.ui.unit.Dp,
    alignment: Alignment.Horizontal
) {
    val style = MaterialTheme.typography.titleSmall.copy(
        fontSize = 14.sp,
        fontWeight = FontWeight.ExtraBold,
        fontFeatureSettings = "tnum",
        textDirection = TextDirection.Ltr
    )
    Column(Modifier.width(width), horizontalAlignment = alignment) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = SavioSlateMuted)
        Spacer(Modifier.height(2.dp))
        AdaptiveAmount(
            label = label,
            amount = value,
            currency = currency,
            style = style,
            ink = ink,
            chipBackground = com.example.ui.theme.GlassBackgroundMesh
        )
    }
}

@Composable
private fun SpendDayAxis(daysInMonth: Int, currentDay: Int, accent: androidx.compose.ui.graphics.Color) {
    val days = if (currentDay in 3..(daysInMonth - 2)) listOf(1, currentDay, daysInMonth)
    else listOf(1, daysInMonth)

    Layout(
        modifier = Modifier.fillMaxWidth(),
        content = {
            days.forEach { day ->
                val active = day == currentDay && days.size == 3
                Text(
                    text = "Day $day",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 10.sp,
                        fontWeight = if (active) FontWeight.ExtraBold else FontWeight.Medium,
                        fontFeatureSettings = "tnum",
                        textDirection = TextDirection.Ltr
                    ),
                    color = if (active) accent else SavioSlateSubtle
                )
            }
        }
    ) { measurables, constraints ->
        val labels = measurables.map { it.measure(constraints.copy(minWidth = 0)) }
        val width = constraints.maxWidth
        val inset = 4.dp.toPx()
        val positions = labels.mapIndexed { i, label ->
            val fraction = (days[i] - 1).toFloat() / (daysInMonth - 1)
            val center = inset + fraction * (width - 2 * inset)
            (center - label.width / 2f).roundToInt().coerceIn(0, width - label.width)
        }
        val moveMiddle = labels.size == 3 &&
            (positions[0] + labels[0].width > positions[1] ||
                positions[1] + labels[1].width > positions[2])
        val lineHeight = labels.maxOf { it.height }
        layout(width, if (moveMiddle) 2 * lineHeight else lineHeight) {
            labels.forEachIndexed { i, label ->
                label.place(positions[i], if (moveMiddle && i == 1) lineHeight else 0)
            }
        }
    }
}

internal fun velocityAxisCeiling(peak: Double): Double {
    if (peak <= 0.0) return 1000.0
    val step = when {
        peak >= 20000.0 -> 10000.0
        peak >= 5000.0 -> 2000.0
        peak >= 1000.0 -> 500.0
        else -> (Math.pow(10.0, kotlin.math.floor(kotlin.math.log10(peak))) / 2).coerceAtLeast(0.01)
    }
    return ceil(peak / step) * step
}
