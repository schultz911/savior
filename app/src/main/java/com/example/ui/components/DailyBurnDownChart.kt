package com.example.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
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
import kotlin.math.round

@Composable
fun DailyBurnDownChart(
    burnDownData: DailyBurnDownData,
    currency: String,
    modifier: Modifier = Modifier
) {
    val numberFormatter = remember {
        NumberFormat.getNumberInstance(Locale.US).apply {
            minimumFractionDigits = 0
            maximumFractionDigits = 0
        }
    }

    fun formatCompact(value: Double): String {
        val absVal = kotlin.math.abs(value)
        return when {
            absVal >= 100000.0 -> "${currency}${String.format(Locale.US, "%.1fL", absVal / 100000.0)}"
            absVal >= 1000.0 -> "${currency}${round(absVal / 1000.0).toInt()}k"
            absVal > 0.0 -> "${currency}${absVal.toInt()}"
            else -> "${currency}0"
        }
    }

    val isOverPaced = burnDownData.isOverPaced
    val accentColor = if (isOverPaced) SavioSpendRose else com.example.ui.theme.SavioAccentText
    val statusBg = if (isOverPaced) SavioSpendRoseBg else SavioEmeraldContainer
    val statusBorder = if (isOverPaced) SavioSpendRoseBorder else SavioEmeraldBorder
    val statusTextColor = if (isOverPaced) SavioSpendRose else com.example.ui.theme.SavioAccentText

    val budget = burnDownData.monthlyBudget
    val currentSpend = burnDownData.currentCumulativeSpend
    val projectedEnd = burnDownData.projectedMonthEndSpend
    val daysInMonth = burnDownData.daysInMonth.coerceAtLeast(28)
    val currentDay = burnDownData.currentDay.coerceIn(1, daysInMonth)
    val points = burnDownData.points

    val maxVal = remember(budget, projectedEnd, points) {
        val peakCumulative = points.maxOfOrNull { it.cumulativeSpend } ?: 0.0
        val rawMax = maxOf(
            budget,
            projectedEnd,
            peakCumulative * 1.15,
            1000.0
        )
        val step = if (rawMax >= 20000.0) 10000.0 else if (rawMax >= 5000.0) 2000.0 else 500.0
        ceil(rawMax / step) * step
    }

    val isReducedMotion = com.example.ui.theme.rememberIsReducedMotion()
    val progressAnim = remember { Animatable(if (isReducedMotion) 1f else 0f) }
    LaunchedEffect(burnDownData, isReducedMotion) {
        if (isReducedMotion) {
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
    val dashBudget = remember { PathEffect.dashPathEffect(floatArrayOf(7f, 7f), 0f) }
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
                    Text(
                        text = "Spend Velocity",
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp
                        ),
                        color = SavioSlateDark
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = if (budget > 0.0) {
                            "Day $currentDay of $daysInMonth · $currency${numberFormatter.format(budget)} budget"
                        } else {
                            "Day $currentDay of $daysInMonth pacing"
                        },
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontSize = 12.sp,
                            fontFeatureSettings = "tnum"
                        ),
                        color = SavioSlateMuted
                    )
                }

                Spacer(modifier = Modifier.width(8.dp))

                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = statusBg,
                    border = BorderStroke(1.dp, statusBorder)
                ) {
                    Text(
                        text = when {
                            budget <= 0.0 -> "No monthly budget"
                            isOverPaced -> "▲ Over-Paced"
                            else -> "▼ On Track"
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

            // Trajectory Curve Plot with Y-Axis Ticks + X-Axis Day Markers
            val plotHeightDp = 136.dp
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top
            ) {
                // Y-Axis Ticks
                Box(
                    modifier = Modifier
                        .width(42.dp)
                        .height(plotHeightDp)
                        .padding(end = 6.dp)
                ) {
                    Text(
                        text = formatCompact(maxVal),
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            fontFeatureSettings = "tnum"
                        ),
                        color = SavioSlateSubtle,
                        maxLines = 1,
                        modifier = Modifier.align(Alignment.TopEnd)
                    )

                    if (budget > 0.0 && budget < maxVal * 0.88 && budget > maxVal * 0.14) {
                        val budgetFractionFromTop = (1.0 - (budget / maxVal)).toFloat().coerceIn(0.12f, 0.82f)
                        Text(
                            text = formatCompact(budget),
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                fontFeatureSettings = "tnum"
                            ),
                            color = SavioSlateMuted,
                            maxLines = 1,
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .offset(y = plotHeightDp * budgetFractionFromTop - 7.dp)
                        )
                    }

                    Text(
                        text = "${currency}0",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            fontFeatureSettings = "tnum"
                        ),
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
                            val pace = if (isOverPaced) "over-paced" else "on track"
                            "Daily spend trajectory chart, day $currentDay of $daysInMonth, $pace against $currency${numberFormatter.format(budget)} budget"
                        } else {
                            "Daily spend trajectory chart, day $currentDay of $daysInMonth, no monthly budget"
                        }
                        val chartBorderSubtle = GlassCardBorderSubtle
                        val chartBorder = GlassCardBorder
                        val chartSubtleInk = SavioSlateSubtle
                        val chartCardBg = GlassCardBg
                        Canvas(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 4.dp, vertical = 6.dp)
                                .semantics { contentDescription = chartSummary }
                        ) {
                            val w = size.width
                            val h = size.height
                            val maxF = maxVal.toFloat().coerceAtLeast(1f)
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
                                    color = chartBorder,
                                    start = Offset(0f, budgetY),
                                    end = Offset(w, budgetY),
                                    strokeWidth = 1.2.dp.toPx(),
                                    pathEffect = dashBudget
                                )
                                drawLine(
                                    color = chartSubtleInk.copy(alpha = 0.65f),
                                    start = Offset(xOf(1), yOf(budget / daysInMonth.coerceAtLeast(1))),
                                    end = Offset(xOf(daysInMonth), budgetY),
                                    strokeWidth = 1.3.dp.toPx(),
                                    pathEffect = dashBudget
                                )
                            }

                            // Actual Cumulative Curve + Dotted Projection to Day 31
                            if (points.isNotEmpty()) {
                                val curvePath = Path()
                                val fillPath = Path()

                                val firstX = xOf(points.first().dayOfMonth)
                                val firstY = yOf(points.first().cumulativeSpend * anim)

                                curvePath.moveTo(firstX, firstY)
                                fillPath.moveTo(firstX, h)
                                fillPath.lineTo(firstX, firstY)

                                for (i in 0 until points.size - 1) {
                                    val p0 = points[i]
                                    val p1 = points[i + 1]
                                    val x0 = xOf(p0.dayOfMonth)
                                    val y0 = yOf(p0.cumulativeSpend * anim)
                                    val x1 = xOf(p1.dayOfMonth)
                                    val y1 = yOf(p1.cumulativeSpend * anim)
                                    val cx = (x0 + x1) / 2f
                                    curvePath.cubicTo(cx, y0, cx, y1, x1, y1)
                                    fillPath.cubicTo(cx, y0, cx, y1, x1, y1)
                                }

                                val lastPt = points.last()
                                val lastX = xOf(lastPt.dayOfMonth)
                                val lastY = yOf(lastPt.cumulativeSpend * anim)

                                fillPath.lineTo(lastX, h)
                                fillPath.close()

                                // Dotted extrapolated projection from Today -> Day 31
                                if (lastPt.dayOfMonth < daysInMonth && projectedEnd > 0.0) {
                                    val projX = xOf(daysInMonth)
                                    val projY = yOf(projectedEnd * anim)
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

                    Spacer(modifier = Modifier.height(4.dp))

                    // X-Axis Day Markers
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 2.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Day 1",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Medium,
                                fontFeatureSettings = "tnum"
                            ),
                            color = SavioSlateSubtle
                        )
                        if (currentDay in 3..(daysInMonth - 2)) {
                            Text(
                                text = "Day $currentDay",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    fontFeatureSettings = "tnum"
                                ),
                                color = accentColor
                            )
                        }
                        Text(
                            text = "Day $daysInMonth",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Medium,
                                fontFeatureSettings = "tnum"
                            ),
                            color = SavioSlateSubtle
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Minimal Chart Legend
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .width(12.dp)
                            .height(2.5.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(accentColor)
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = "Actual",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = SavioSlateMuted
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "┄┄",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = accentColor
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "Projected",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = SavioSlateMuted
                    )
                }

                if (budget > 0.0) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "┄┄",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = SavioSlateSubtle
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "Ideal pace",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold
                            ),
                            color = SavioSlateMuted
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
            HorizontalDivider(thickness = 1.dp, color = GlassCardBorderSubtle)
            Spacer(modifier = Modifier.height(12.dp))

            // Hairline-Separated 3-Column Metrics Footer
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Spent",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                        color = SavioSlateMuted
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "$currency${numberFormatter.format(currentSpend)}",
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontSize = 14.sp,
                            fontWeight = FontWeight.ExtraBold,
                            fontFeatureSettings = "tnum"
                        ),
                        color = SavioSlateDark
                    )
                }

                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "Burn rate",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                        color = SavioSlateMuted
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "$currency${numberFormatter.format(burnDownData.currentBurnRatePerDay)}/d",
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontSize = 14.sp,
                            fontWeight = FontWeight.ExtraBold,
                            fontFeatureSettings = "tnum"
                        ),
                        color = accentColor,
                        textAlign = TextAlign.Center
                    )
                }

                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.End
                ) {
                    Text(
                        text = "Projected",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                        color = SavioSlateMuted
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "$currency${numberFormatter.format(projectedEnd)}",
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontSize = 14.sp,
                            fontWeight = FontWeight.ExtraBold,
                            fontFeatureSettings = "tnum"
                        ),
                        color = if (budget > 0.0 && projectedEnd > budget) SavioSpendRose else SavioSlateDark,
                        textAlign = TextAlign.End
                    )
                }
            }
        }
    }
}
