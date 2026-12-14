@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.example.ui.components

import androidx.compose.foundation.layout.FlowRow

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.ExpenseEntity
import com.example.ui.theme.GlassCardBg
import com.example.ui.theme.GlassCardBorder
import com.example.ui.theme.GlassCardBorderSubtle
import com.example.ui.theme.GlassSurfaceTranslucent
import com.example.ui.theme.SavioAccentText
import com.example.ui.theme.SavioBlacklistMuted
import com.example.ui.theme.SavioEmeraldBorder
import com.example.ui.theme.SavioEmeraldContainer
import com.example.ui.theme.SavioSheetShape
import com.example.ui.theme.SavioSlateBody
import com.example.ui.theme.SavioSlateDark
import com.example.ui.theme.SavioSlateMuted
import com.example.ui.theme.SavioSpendRose
import com.example.ui.theme.SavioSpendRoseBg
import com.example.ui.theme.SavioSpendRoseBorder
import com.example.ui.theme.SavioTransferIndigo
import com.example.ui.theme.SavioTransferIndigoBg
import com.example.ui.theme.SavioTransferIndigoBorder
import com.example.util.Formatters
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import kotlin.math.roundToInt

data class MonthSpendPoint(
    val monthKey: String,
    val label: String,
    val total: Double
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MerchantDetailSheet(
    merchantName: String,
    currency: String,
    isBlacklisted: Boolean,
    expenses: List<ExpenseEntity>,
    onDismiss: () -> Unit,
    onToggleBlacklist: (String) -> Unit,
    onToggleRecurring: ((merchant: String, isRecurring: Boolean) -> Unit)? = null,
    modifier: Modifier = Modifier,
    actuals: List<ExpenseEntity> = expenses.filter { it.timestamp <= System.currentTimeMillis() },
    dayMillis: Long = System.currentTimeMillis()
) {

    val numberFormatter = sharedTransactionNumberFormatter

    val actualIds = remember(actuals) { actuals.mapTo(hashSetOf()) { it.id } }
    val displayExpenses = remember(actuals, currency) {
        actuals.filter { it.hasDisplayAmount(currency) }
    }
    val pendingCount = actuals.size - displayExpenses.size
    val totalLifetimeSpend = remember(displayExpenses) {
        com.example.engine.SpendLedger.summarizeNetSpend(displayExpenses)
    }
    val orderCount = remember(actuals) {
        actuals.count { it.isCountableSpend }
    }
    val convertedOrderCount = remember(displayExpenses) { displayExpenses.count { it.isCountableSpend } }
    val awaitingAllSpends = orderCount > 0 && convertedOrderCount == 0
    val averageTicketSize = if (convertedOrderCount > 0) totalLifetimeSpend / convertedOrderCount else 0.0
    val isAnyRecurring = remember(expenses) { expenses.any { it.isRecurring } }
    val primaryCategory = remember(actuals) {
        val counts = sortedMapOf<String, Int>(String.CASE_INSENSITIVE_ORDER)
        actuals.filter { it.isCountableSpend }
            .groupingBy { ExpenseEntity.categoryDisplayName(it.category) }.eachCountTo(counts)
        counts.maxByOrNull { it.value }?.key?.ifBlank { "Uncategorized" }
    }

    // Generate 6-month historical sparkline data
    val sparklinePoints = remember(displayExpenses, dayMillis) {
        val list = mutableListOf<MonthSpendPoint>()
        val cal = Calendar.getInstance().apply { timeInMillis = dayMillis }
        val sdfKey = SimpleDateFormat("yyyy-MM", Locale.US)
        val sdfLabel = SimpleDateFormat("MMM", Locale.getDefault())

        for (i in 5 downTo 0) {
            val c = Calendar.getInstance().apply {
                time = cal.time
                add(Calendar.MONTH, -i)
            }
            val key = sdfKey.format(c.time)
            val lbl = sdfLabel.format(c.time)
            val monthTotal = com.example.engine.SpendLedger
                .summarizeNetSpend(displayExpenses.filter { it.monthKey == key })
            list.add(MonthSpendPoint(key, lbl, monthTotal))
        }
        list
    }
    val peakMonthSpend = remember(sparklinePoints) { sparklinePoints.maxOfOrNull { it.total } ?: 0.0 }

    SavioModalBottomSheet(
        onDismissRequest = onDismiss,
        shape = SavioSheetShape,
        containerColor = GlassCardBg,
        tonalElevation = 0.dp,
        modifier = modifier.testTag("merchant_detail_sheet")
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding(),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 22.dp)
        ) {
            item {
                // Action-Sheet Stack Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = merchantName,
                            modifier = Modifier.semantics { heading() },
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 19.sp,
                                letterSpacing = (-0.3).sp,
                                textDecoration = if (isBlacklisted) TextDecoration.LineThrough else TextDecoration.None
                            ),
                            color = if (isBlacklisted) SavioBlacklistMuted else SavioSlateDark,
                        )

                        Spacer(modifier = Modifier.height(5.dp))

                        FlowRow(
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            if (primaryCategory != null) Surface(
                                shape = RoundedCornerShape(7.dp),
                                color = SavioEmeraldContainer,
                                border = BorderStroke(1.dp, SavioEmeraldBorder)
                            ) {
                                Text(
                                    text = primaryCategory,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = com.example.ui.theme.SavioAccentText
                                )
                            }

                            if (isAnyRecurring) {
                                Surface(
                                    shape = RoundedCornerShape(7.dp),
                                    color = SavioTransferIndigoBg,
                                    border = BorderStroke(1.dp, SavioTransferIndigoBorder)
                                ) {
                                    Text(
                                        text = "Recurring",
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold
                                        ),
                                        color = SavioTransferIndigo
                                    )
                                }
                            }

                            if (isBlacklisted) {
                                Surface(
                                    shape = RoundedCornerShape(7.dp),
                                    color = SavioSpendRoseBg,
                                    border = BorderStroke(1.dp, SavioSpendRoseBorder)
                                ) {
                                    Text(
                                        text = "Blacklisted",
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold
                                        ),
                                        color = SavioSpendRose
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.width(8.dp))

                    SavioSheetCloseButton(onDismiss)
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Hairline 3-Column KPI Strip (zero nested cards)
                Column(modifier = Modifier.fillMaxWidth()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(1.dp)
                            .background(GlassCardBorderSubtle)
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        MerchantKpiCell(
                            label = "Lifetime net spend",
                            value = totalLifetimeSpend.takeUnless { awaitingAllSpends },
                            currency = currency,
                            valueColor = SavioSlateDark,
                            modifier = Modifier.weight(1.1f)
                        )
                        Box(
                            modifier = Modifier
                                .width(1.dp)
                                .height(30.dp)
                                .background(GlassCardBorderSubtle)
                        )
                        MerchantKpiCell(
                            label = "Orders",
                            value = orderCount,
                            valueColor = SavioAccentText,
                            modifier = Modifier
                                .weight(0.65f)
                                .padding(start = 12.dp)
                        )
                        Box(
                            modifier = Modifier
                                .width(1.dp)
                                .height(30.dp)
                                .background(GlassCardBorderSubtle)
                        )
                        MerchantKpiCell(
                            label = "Average per order",
                            value = averageTicketSize.takeIf { convertedOrderCount > 0 },
                            currency = currency,
                            valueColor = SavioSlateDark,
                            modifier = Modifier
                                .weight(1f)
                                .padding(start = 12.dp)
                        )
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(1.dp)
                            .background(GlassCardBorderSubtle)
                    )
                }

                val excess = remember(displayExpenses, currency) {
                    com.example.engine.SpendLedger.grossSpend(displayExpenses, currency).excessRefunds
                }
                if (excess > 0) {
                    Text("Refunds exceeded spending by ${Formatters.formatCurrency(excess, currency)}.",
                        style = MaterialTheme.typography.bodySmall, color = SavioSlateMuted)
                }
                if (convertedOrderCount in 1 until orderCount) {
                    Text(
                        pluralStringResource(R.plurals.average_converted_orders, convertedOrderCount, convertedOrderCount),
                        style = MaterialTheme.typography.labelSmall, color = SavioSlateMuted
                    )
                }
                if (pendingCount > 0) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = pluralStringResource(R.plurals.pending_conversion_transactions, pendingCount, pendingCount),
                        style = MaterialTheme.typography.labelSmall,
                        color = SavioSlateMuted
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Subtle Warm-Stone Monthly spend · last 6 months Sparkline Well
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = GlassSurfaceTranslucent,
                    border = BorderStroke(1.dp, GlassCardBorderSubtle),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Monthly spend · last 6 months",
                                modifier = Modifier.semantics { heading() },
                                style = MaterialTheme.typography.labelSmall.copy(
                                    textDirection = TextDirection.Ltr,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = SavioSlateDark
                            )
                            if (!awaitingAllSpends) Text(
                                text = "Peak $currency${numberFormatter.format(peakMonthSpend)}",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    fontFeatureSettings = "tnum"
                                ),
                                color = SavioSlateMuted
                            )
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        if (awaitingAllSpends) {
                            Text(
                                "Spending history will appear after conversion.",
                                style = MaterialTheme.typography.bodySmall,
                                color = SavioSlateMuted
                            )
                        } else {
                            MerchantSparkline(points = sparklinePoints, currency = currency, lineColor = SavioAccentText)
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                val showRecurring = isAnyRecurring || expenses.any { it.canStartRecurring(currency) }
                if (showRecurring) {
                    Text(
                        "Recurring changes apply to this merchant’s payments across all months and accounts.",
                        style = MaterialTheme.typography.bodySmall,
                        color = SavioSlateMuted
                    )
                    Spacer(Modifier.height(8.dp))
                }
                val actionButtonPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(IntrinsicSize.Min),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (showRecurring) OutlinedButton(
                        onClick = {
                            onToggleRecurring?.invoke(merchantName, !isAnyRecurring)
                        },
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = actionButtonPadding,
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = if (isAnyRecurring) SavioTransferIndigoBg else GlassCardBg,
                            contentColor = if (isAnyRecurring) SavioTransferIndigo else SavioSlateBody
                        ),
                        border = BorderStroke(
                            1.dp,
                            if (isAnyRecurring) SavioTransferIndigoBorder else GlassCardBorder
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .heightIn(min = 48.dp)
                            .testTag("merchant_recurring_button")
                    ) {
                        Text(
                            text = if (isAnyRecurring) "Remove recurring" else "Mark recurring",
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            textAlign = TextAlign.Center
                        )
                    }

                    OutlinedButton(
                        onClick = { onToggleBlacklist(merchantName) },
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = actionButtonPadding,
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = if (isBlacklisted) SavioEmeraldContainer else SavioSpendRoseBg,
                            contentColor = if (isBlacklisted) SavioAccentText else SavioSpendRose
                        ),
                        border = BorderStroke(
                            1.dp,
                            if (isBlacklisted) SavioEmeraldBorder else SavioSpendRoseBorder
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .heightIn(min = 48.dp)
                            .testTag("merchant_blacklist_button")
                    ) {
                        Text(
                            text = if (isBlacklisted) "Unblacklist" else "Blacklist",
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            textAlign = TextAlign.Center,
                            maxLines = 1
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Hairline-Divided Transaction History Ledger
                Text(
                    text = "TRANSACTIONS (${expenses.size})",
                    modifier = Modifier.semantics { heading() },
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.6.sp
                    ),
                    color = SavioSlateMuted
                )

                Spacer(modifier = Modifier.height(6.dp))
            }

            itemsIndexed(expenses, key = { _, item -> item.id }) { index, item ->
                if (index > 0) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(1.dp)
                            .background(GlassCardBorderSubtle)
                    )
                }
                MerchantHistoryRow(item, item.id !in actualIds, currency)
            }

        }
    }
}

@Composable
private fun MerchantKpiCell(
    label: String,
    value: Number?,
    valueColor: Color,
    modifier: Modifier = Modifier,
    currency: String? = null
) {
    Column(modifier = modifier) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold
            ),
            color = SavioSlateMuted
        )
        Spacer(modifier = Modifier.height(2.dp))
        val valueStyle = MaterialTheme.typography.titleSmall.copy(
            fontWeight = FontWeight.ExtraBold,
            fontSize = 14.5.sp,
            fontFeatureSettings = "tnum"
        )
        if (value == null) {
            Text("—", style = valueStyle, color = valueColor)
        } else if (currency != null) {
            AdaptiveAmount(label, value.toDouble(), currency, valueStyle, valueColor, GlassSurfaceTranslucent)
        } else {
            Text(value.toString(), style = valueStyle, color = valueColor, maxLines = 1)
        }
    }
}

private fun monthPlotX(index: Int, count: Int, width: Float, inset: Float): Float =
    inset + index.toFloat() / (count - 1).coerceAtLeast(1) * (width - 2 * inset)

private val MerchantPlotInset = 16.dp

@Composable
private fun MerchantSparkline(
    points: List<MonthSpendPoint>,
    currency: String,
    lineColor: Color
) {
    val dotFillColor = GlassCardBg
    val sparklineDescription = remember(points, currency) {
        if (points.isEmpty()) {
            "No monthly spend trend data"
        } else {
            val peak = points.maxBy { it.total }
            val latest = points.last()
            val latestAmount = Formatters.formatCurrency(latest.total, currency)
            val peakAmount = Formatters.formatCurrency(peak.total, currency)
            "Spend trend across ${points.size} months, latest ${latest.label} $latestAmount, peak ${peak.label} $peakAmount"
        }
    }
    Canvas(
        modifier = Modifier.fillMaxWidth().height(64.dp)
            .semantics { contentDescription = sparklineDescription }
    ) {
        if (points.isEmpty()) return@Canvas

        val maxVal = points.maxOfOrNull { it.total }?.coerceAtLeast(1.0) ?: 1.0
        val width = size.width
        val height = size.height
        val inset = MerchantPlotInset.toPx()

        val coordinates = points.mapIndexed { index, pt ->
            val x = monthPlotX(index, points.size, width, inset)
            val normalizedY = (pt.total / maxVal).toFloat()
            val y = height - (normalizedY * (height - 16f)) - 8f
            Offset(x, y)
        }

        val linePath = Path()
        val fillPath = Path()

        coordinates.forEachIndexed { i, pt ->
            if (i == 0) {
                linePath.moveTo(pt.x, pt.y)
                fillPath.moveTo(pt.x, height)
                fillPath.lineTo(pt.x, pt.y)
            } else {
                val prev = coordinates[i - 1]
                val midX = (prev.x + pt.x) / 2f
                linePath.cubicTo(midX, prev.y, midX, pt.y, pt.x, pt.y)
                fillPath.cubicTo(midX, prev.y, midX, pt.y, pt.x, pt.y)
            }
        }
        fillPath.lineTo(coordinates.last().x, height)
        fillPath.close()

        drawPath(
            path = fillPath,
            brush = Brush.verticalGradient(
                colors = listOf(
                    lineColor.copy(alpha = 0.22f),
                    lineColor.copy(alpha = 0.0f)
                )
            )
        )

        drawPath(
            path = linePath,
            color = lineColor,
            style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round)
        )

        coordinates.forEach { pt ->
            drawCircle(
                color = dotFillColor,
                radius = 4.dp.toPx(),
                center = pt
            )
            drawCircle(
                color = lineColor,
                radius = 2.5.dp.toPx(),
                center = pt
            )
        }
    }
    Spacer(modifier = Modifier.height(6.dp))

    Layout(
        modifier = Modifier.fillMaxWidth(),
        content = {
            points.forEach { point ->
                Text(
                    text = point.label,
                    style = MaterialTheme.typography.labelSmall.copy(
                        textDirection = TextDirection.Ltr,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium
                    ),
                    color = SavioSlateMuted
                )
            }
        }
    ) { measurables, constraints ->
        val labels = measurables.map { it.measure(constraints.copy(minWidth = 0)) }
        val width = constraints.maxWidth
        val inset = MerchantPlotInset.toPx()
        layout(width, labels.maxOfOrNull { it.height } ?: 0) {
            labels.forEachIndexed { index, label ->
                val center = monthPlotX(index, labels.size, width.toFloat(), inset)
                val left = (center - label.width / 2f).roundToInt().coerceIn(0, width - label.width)
                label.place(left, 0)
            }
        }
    }
}

@Composable
private fun MerchantHistoryRow(item: ExpenseEntity, future: Boolean, currency: String) {
    val dateStr = com.example.util.Formatters.formatDate(item.timestamp, "yMMMdjm")

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            FlowRow(
                verticalArrangement = Arrangement.spacedBy(4.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = item.accountInfo.ifBlank { item.category },
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    color = SavioSlateDark
                )
                if (item.isRecurring) {
                    Text(
                        text = "Recurring",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = SavioTransferIndigo
                    )
                }
            }
            val explanation = when {
                item.refundPurchaseId != null -> "Refund included in the original purchase"
                item.isCreditCardBill -> "Card bill · Excluded from spend"
                item.isSelfTransfer -> "Self transfer · Excluded from spend"
                item.isExcluded -> "Excluded from spend"
                item.isRefundOrReversal -> "Refund"
                else -> null
            }
            if (explanation != null) Text(explanation, style = MaterialTheme.typography.labelSmall, color = SavioSlateMuted)
            if (item.refundedAmount > 0 && item.hasDisplayAmount(currency)) {
                val refund = Formatters.formatCurrency(item.refundedAmount, currency)
                val net = Formatters.formatCurrency(item.netAmount, currency)
                Text("$refund refunded · Net $net", style = MaterialTheme.typography.labelSmall, color = SavioSlateMuted)
            }
            if (future) {
                Text("Future dated", style = MaterialTheme.typography.labelSmall, color = SavioTransferIndigo)
            }
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = dateStr,
                style = MaterialTheme.typography.labelSmall.copy(
                    textDirection = TextDirection.Ltr,
                    fontSize = 11.5.sp
                ),
                color = SavioSlateMuted
            )
        }

        Spacer(modifier = Modifier.width(8.dp))

        Text(
            modifier = Modifier.weight(1f, fill = false),
            text = formatTransactionAmount(item, currency),
            style = MaterialTheme.typography.bodyMedium.copy(
                textDirection = TextDirection.Ltr,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.ExtraBold,
                fontFeatureSettings = "tnum"
            ),
            color = if (item.isRefundOrReversal) SavioAccentText else SavioSlateDark,
            textAlign = TextAlign.End
        )
    }
}
