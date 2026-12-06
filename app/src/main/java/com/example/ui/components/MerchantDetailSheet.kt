package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.ExpenseEntity
import com.example.ui.theme.GlassCardBg
import com.example.ui.theme.GlassCardBorder
import com.example.ui.theme.GlassCardBorderSubtle
import com.example.ui.theme.GlassSurfaceTranslucent
import com.example.ui.theme.SavioBlacklistMuted
import com.example.ui.theme.SavioEmerald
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
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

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
    modifier: Modifier = Modifier
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    val numberFormatter = remember {
        NumberFormat.getNumberInstance(Locale.US).apply {
            minimumFractionDigits = 2
            maximumFractionDigits = 2
        }
    }

    val totalLifetimeSpend = remember(expenses) {
        com.example.engine.SpendLedger.summarizeNetSpend(expenses)
    }
    val orderCount = remember(expenses) {
        expenses.count { !it.isExcluded && !it.isRefundOrReversal }
    }
    val averageTicketSize = remember(totalLifetimeSpend, orderCount) {
        if (orderCount > 0) totalLifetimeSpend / orderCount else 0.0
    }
    val isAnyRecurring = remember(expenses) { expenses.any { it.isRecurring } }
    val primaryCategory = remember(expenses) {
        expenses.groupingBy { it.category }.eachCount().maxByOrNull { it.value }?.key ?: "General Spend"
    }

    // Generate 6-month historical sparkline data
    val sparklinePoints = remember(expenses) {
        val list = mutableListOf<MonthSpendPoint>()
        val cal = Calendar.getInstance()
        val sdfKey = SimpleDateFormat("yyyy-MM", Locale.US)
        val sdfLabel = SimpleDateFormat("MMM", Locale.US)

        for (i in 5 downTo 0) {
            val c = Calendar.getInstance().apply {
                time = cal.time
                add(Calendar.MONTH, -i)
            }
            val key = sdfKey.format(c.time)
            val lbl = sdfLabel.format(c.time)
            val monthTotal = com.example.engine.SpendLedger
                .summarizeNetSpend(expenses.filter { it.monthKey == key })
            list.add(MonthSpendPoint(key, lbl, monthTotal))
        }
        list
    }
    val peakMonthSpend = remember(sparklinePoints) { sparklinePoints.maxOfOrNull { it.total } ?: 0.0 }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = SavioSheetShape,
        containerColor = GlassCardBg,
        tonalElevation = 0.dp,
        modifier = modifier.testTag("merchant_detail_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 22.dp)
        ) {
            // Action-Sheet Stack Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = merchantName,
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 19.sp,
                            letterSpacing = (-0.3).sp,
                            textDecoration = if (isBlacklisted) TextDecoration.LineThrough else TextDecoration.None
                        ),
                        color = if (isBlacklisted) SavioBlacklistMuted else SavioSlateDark,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )

                    Spacer(modifier = Modifier.height(5.dp))

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Surface(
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

                Surface(
                    shape = CircleShape,
                    color = GlassSurfaceTranslucent,
                    border = BorderStroke(1.dp, GlassCardBorder),
                    modifier = Modifier.size(48.dp)
                ) {
                    IconButton(onClick = onDismiss) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Close",
                            tint = SavioSlateBody,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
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
                        label = "Lifetime",
                        value = "$currency${numberFormatter.format(totalLifetimeSpend)}",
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
                        value = "$orderCount",
                        valueColor = SavioEmerald,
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
                        label = "Avg Ticket",
                        value = "$currency${numberFormatter.format(averageTicketSize)}",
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

            Spacer(modifier = Modifier.height(14.dp))

            // Subtle Warm-Stone 6-Month Velocity Sparkline Well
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
                            text = "6-Month Velocity",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            color = SavioSlateDark
                        )
                        Text(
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

                    MerchantSparkline(
                        points = sparklinePoints,
                        lineColor = SavioEmerald,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(64.dp)
                    )

                    Spacer(modifier = Modifier.height(6.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        for (pt in sparklinePoints) {
                            Text(
                                text = pt.label,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Medium
                                ),
                                color = SavioSlateMuted
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // 2-Up Vendor Rule Actions
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        onToggleRecurring?.invoke(merchantName, !isAnyRecurring)
                    },
                    shape = RoundedCornerShape(12.dp),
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
                        .height(44.dp)
                        .testTag("merchant_recurring_button")
                ) {
                    Text(
                        text = if (isAnyRecurring) "Recurring" else "Mark Recurring",
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        maxLines = 1
                    )
                }

                OutlinedButton(
                    onClick = { onToggleBlacklist(merchantName) },
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = if (isBlacklisted) SavioEmeraldContainer else SavioSpendRoseBg,
                        contentColor = if (isBlacklisted) SavioEmerald else SavioSpendRose
                    ),
                    border = BorderStroke(
                        1.dp,
                        if (isBlacklisted) SavioEmeraldBorder else SavioSpendRoseBorder
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp)
                        .testTag("merchant_blacklist_button")
                ) {
                    Text(
                        text = if (isBlacklisted) "Unblacklist" else "Blacklist",
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        maxLines = 1
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Hairline-Divided Transaction History Ledger
            Text(
                text = "TRANSACTIONS (${expenses.size})",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.6.sp
                ),
                color = SavioSlateMuted
            )

            Spacer(modifier = Modifier.height(6.dp))

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 210.dp),
                contentPadding = PaddingValues(bottom = 6.dp)
            ) {
                itemsIndexed(expenses, key = { _, item -> item.id }) { index, item ->
                    if (index > 0) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(1.dp)
                                .background(GlassCardBorderSubtle)
                        )
                    }
                    MerchantHistoryRow(
                        item = item,
                        currency = currency,
                        numberFormatter = numberFormatter
                    )
                }
            }
        }
    }
}

@Composable
private fun MerchantKpiCell(
    label: String,
    value: String,
    valueColor: Color,
    modifier: Modifier = Modifier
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
        Text(
            text = value,
            style = MaterialTheme.typography.titleSmall.copy(
                fontWeight = FontWeight.ExtraBold,
                fontSize = 14.5.sp,
                fontFeatureSettings = "tnum"
            ),
            color = valueColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun MerchantSparkline(
    points: List<MonthSpendPoint>,
    lineColor: Color,
    modifier: Modifier = Modifier
) {
    val dotFillColor = GlassCardBg
    val sparklineDescription = remember(points) {
        if (points.isEmpty()) {
            "No monthly spend trend data"
        } else {
            val peak = points.maxByOrNull { it.total }
            val latest = points.last()
            "Spend trend across ${points.size} months, latest ${latest.label} ${String.format(Locale.US, "%.0f", latest.total)}, peak ${peak?.label ?: ""} ${String.format(Locale.US, "%.0f", peak?.total ?: 0.0)}"
        }
    }
    Canvas(modifier = modifier.semantics { contentDescription = sparklineDescription }) {
        if (points.isEmpty()) return@Canvas

        val maxVal = points.maxOfOrNull { it.total }?.coerceAtLeast(1.0) ?: 1.0
        val width = size.width
        val height = size.height
        val padX = 6.dp.toPx()
        val usableW = (width - padX * 2f).coerceAtLeast(1f)
        val stepX = if (points.size > 1) usableW / (points.size - 1) else usableW

        val coordinates = points.mapIndexed { index, pt ->
            val x = padX + index * stepX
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
}

@Composable
private fun MerchantHistoryRow(
    item: ExpenseEntity,
    currency: String,
    numberFormatter: NumberFormat
) {
    val dateStr = remember(item.timestamp) {
        SimpleDateFormat("dd MMM yyyy · hh:mm a", Locale.US).format(Date(item.timestamp))
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = item.accountInfo.ifBlank { item.category },
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    color = SavioSlateDark,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (item.isRecurring) {
                    Text(
                        text = "· Recurring",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = SavioTransferIndigo
                    )
                }
            }
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = dateStr,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.5.sp),
                color = SavioSlateMuted
            )
        }

        Spacer(modifier = Modifier.width(8.dp))

        val amountPrefix = if (item.isRefundOrReversal) "+" else "-"
        Text(
            text = "$amountPrefix$currency${numberFormatter.format(item.amount)}",
            style = MaterialTheme.typography.bodyMedium.copy(
                fontSize = 13.5.sp,
                fontWeight = FontWeight.ExtraBold,
                fontFeatureSettings = "tnum"
            ),
            color = if (item.isRefundOrReversal) SavioEmerald else SavioSlateDark
        )
    }
}
