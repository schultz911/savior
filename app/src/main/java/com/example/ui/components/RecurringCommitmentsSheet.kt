package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.ui.semantics.Role
import com.example.ui.theme.GlassSurfaceTranslucent
import com.example.ui.theme.SavioAccentText
import com.example.ui.theme.SavioCardShape
import com.example.ui.theme.SavioEmerald
import com.example.ui.theme.SavioOnAccent
import com.example.ui.theme.SavioSheetShape
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.EventRepeat
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.engine.PredictedRecurringBill
import com.example.ui.theme.GlassCardBg
import com.example.ui.theme.GlassCardBorder
import com.example.ui.theme.SavioEmeraldBorder
import com.example.ui.theme.SavioEmeraldContainer
import com.example.ui.theme.SavioSavingsGreen
import com.example.ui.theme.SavioSavingsGreenBg
import com.example.ui.theme.SavioSlateBody
import com.example.ui.theme.SavioSlateDark
import com.example.ui.theme.SavioSlateMuted
import com.example.ui.theme.SavioSpendRose
import com.example.ui.theme.SavioSpendRoseBg
import com.example.ui.theme.SavioTransferIndigo
import com.example.ui.theme.SavioTransferIndigoBg
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecurringCommitmentsSheet(
    bills: List<PredictedRecurringBill>,
    currency: String,
    onDismiss: () -> Unit,
    pendingCount: Int = 0,
    currentMonthExpenses: List<com.example.data.ExpenseEntity> = emptyList(),
    onToggleRecurring: ((merchant: String, isRecurring: Boolean) -> Unit)? = null,
    onRemoveRecurringBill: ((PredictedRecurringBill) -> Unit)? = null,
    onReconcileBill: ((bill: PredictedRecurringBill, expense: com.example.data.ExpenseEntity, saveAliasRule: Boolean) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    var reconcilingBill by remember { androidx.compose.runtime.mutableStateOf<PredictedRecurringBill?>(null) }
    val numberFormatter = remember {
        NumberFormat.getNumberInstance(Locale.US).apply {
            minimumFractionDigits = 2
            maximumFractionDigits = 2
        }
    }

    val cal = remember { Calendar.getInstance() }
    val currentDay = cal.get(Calendar.DAY_OF_MONTH)

    val upcomingBills = remember(bills) { bills.filter { !it.isPaidThisMonth } }
    val paidBills = remember(bills) { bills.filter { it.isPaidThisMonth } }

    val upcomingTotal = remember(upcomingBills) { upcomingBills.sumOf { it.expectedAmount } }
    val paidTotal = remember(paidBills) { paidBills.sumOf { it.expectedAmount } }

    SavioModalBottomSheet(
        onDismissRequest = onDismiss,
        shape = com.example.ui.theme.SavioSheetShape,
        containerColor = GlassCardBg,
        tonalElevation = 0.dp,
        modifier = modifier
            .navigationBarsPadding()
            .testTag("recurring_commitments_sheet")
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Header
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = SavioEmeraldContainer,
                            border = androidx.compose.foundation.BorderStroke(1.dp, SavioEmeraldBorder),
                            modifier = Modifier.size(42.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.EventRepeat,
                                    contentDescription = null,
                                    tint = com.example.ui.theme.SavioAccentText,
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(
                                text = "Subscription & Bill Radar",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = SavioSlateDark
                            )
                            Text(
                                text = "Intelligent tracking of recurring commitments",
                                style = MaterialTheme.typography.bodySmall,
                                color = SavioSlateMuted
                            )
                        }
                    }

                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(GlassCardBg)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Close",
                            tint = SavioSlateMuted,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            // Summary Metrics Card
            item {
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = GlassCardBg),
                    border = androidx.compose.foundation.BorderStroke(1.dp, GlassCardBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text(
                                text = "Reserved Amount",
                                style = MaterialTheme.typography.labelSmall,
                                color = SavioSlateMuted
                            )
                            val displayReserved = upcomingTotal
                            Text(
                                text = "$currency${numberFormatter.format(displayReserved)}",
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontWeight = FontWeight.Black,
                                    fontFeatureSettings = "tnum",
                                    color = if (displayReserved > 0) com.example.ui.theme.SavioGoldNotes else SavioSlateDark
                                )
                            )
                            Text(
                                text = "${upcomingBills.size} unpaid",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                                color = SavioSlateMuted
                            )
                            if (pendingCount > 0) {
                                Text("$pendingCount pending conversion", style = MaterialTheme.typography.labelSmall, color = SavioSlateMuted)
                            }
                        }

                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = "Settled This Month",
                                style = MaterialTheme.typography.labelSmall,
                                color = SavioSlateMuted
                            )
                            Text(
                                text = "$currency${numberFormatter.format(paidTotal)}",
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontWeight = FontWeight.Black,
                                    color = SavioSavingsGreen
                                )
                            )
                            Text(
                                text = "${paidBills.size} bill(s) paid",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                                color = SavioSlateMuted
                            )
                        }

                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = "Upcoming Due",
                                style = MaterialTheme.typography.labelSmall,
                                color = SavioSlateMuted
                            )
                            Text(
                                text = "$currency${numberFormatter.format(upcomingTotal)}",
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontWeight = FontWeight.Black,
                                    fontFeatureSettings = "tnum",
                                    color = if (upcomingTotal > 0) com.example.ui.theme.SavioGoldNotes else SavioSlateDark
                                )
                            )
                            Text(
                                text = "${upcomingBills.size} bill(s) pending",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                                color = SavioSlateMuted
                            )
                        }
                    }
                }
            }

            // Section 1: Upcoming Bills (Due)
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp, bottom = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Upcoming & Due This Month (${upcomingBills.size})",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = SavioSlateDark
                    )
                }
            }

            if (upcomingBills.isEmpty()) {
                item {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = GlassCardBg,
                        border = androidx.compose.foundation.BorderStroke(1.dp, GlassCardBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.CheckCircle,
                                contentDescription = null,
                                tint = com.example.ui.theme.SavioAccentText,
                                modifier = Modifier.size(24.dp)
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(
                                text = "All detected recurring commitments are paid for this month.",
                                style = MaterialTheme.typography.bodySmall,
                                color = SavioSlateBody
                            )
                        }
                    }
                }
            } else {
                items(upcomingBills, key = { it.id.ifEmpty { "${it.merchant}_${it.expenseId}_${it.expectedAmount}" } }) { bill ->
                    val dateFormat = remember { SimpleDateFormat("dd MMM", Locale.US) }
                    val dueDateStr = remember(bill.typicalDayOfMonth) {
                        val dueCal = Calendar.getInstance().apply {
                            val maxDay = getActualMaximum(Calendar.DAY_OF_MONTH)
                            set(Calendar.DAY_OF_MONTH, bill.typicalDayOfMonth.coerceIn(1, maxDay))
                        }
                        dateFormat.format(dueCal.time)
                    }

                    val diff = bill.typicalDayOfMonth - currentDay
                    val dueBadgeText = when {
                        diff == 0 -> "Due Today ($dueDateStr)"
                        diff == 1 -> "Due Tomorrow ($dueDateStr)"
                        diff in 2..5 -> "Due in $diff days ($dueDateStr)"
                        diff > 5 -> "Expected $dueDateStr"
                        else -> "Due $dueDateStr (Awaiting confirmation)"
                    }
                    val dueBadgeColor = when {
                        diff <= 0 -> SavioSpendRose
                        diff in 1..3 -> com.example.ui.theme.SavioGoldNotes
                        else -> SavioTransferIndigo
                    }
                    val dueBadgeBg = when {
                        diff <= 0 -> SavioSpendRoseBg
                        diff in 1..3 -> com.example.ui.theme.SavioGoldNotesBg
                        else -> SavioTransferIndigoBg
                    }

                    RecurringBillItemCard(
                        bill = bill,
                        currency = currency,
                        numberFormatter = numberFormatter,
                        statusText = dueBadgeText,
                        badgeColor = dueBadgeColor,
                        badgeBg = dueBadgeBg,
                        isPaid = false,
                        onToggleRecurring = onToggleRecurring,
                        onRemoveRecurringBill = onRemoveRecurringBill,
                        onReconcileClick = if (onReconcileBill != null) { { reconcilingBill = bill } } else null
                    )
                }
            }

            // Section 2: Paid Bills
            if (paidBills.isNotEmpty()) {
                item {
                    Text(
                        text = "Settled This Month (${paidBills.size})",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = SavioSlateDark,
                        modifier = Modifier.padding(top = 12.dp, bottom = 4.dp)
                    )
                }

                items(paidBills, key = { it.id.ifEmpty { "${it.merchant}_${it.expenseId}_${it.expectedAmount}" } }) { bill ->
                    val sdf = remember { SimpleDateFormat("dd MMM", Locale.US) }
                    val paidDateStr = if (bill.lastPaidTimestamp > 0) "Paid on ${sdf.format(Date(bill.lastPaidTimestamp))}" else "Paid this month"

                    RecurringBillItemCard(
                        bill = bill,
                        currency = currency,
                        numberFormatter = numberFormatter,
                        statusText = paidDateStr,
                        badgeColor = SavioSavingsGreen,
                        badgeBg = SavioSavingsGreenBg,
                        isPaid = true,
                        onToggleRecurring = onToggleRecurring,
                        onRemoveRecurringBill = onRemoveRecurringBill
                    )
                }
            }
        }
    }

    // Reconcile upcoming recurring bill with an unmatched transaction from this month
    reconcilingBill?.let { targetBill ->
        val candidates = remember(currentMonthExpenses, targetBill) {
            currentMonthExpenses
                .filter {
                    !it.isRecurring &&
                    !it.isExcluded &&
                    !it.isRefundOrReversal &&
                    it.type != com.example.data.ExpenseType.SELF &&
                    it.type != com.example.data.ExpenseType.CREDIT_CARD
                }
                .sortedBy { kotlin.math.abs(it.netAmount - targetBill.expectedAmount) }
        }
        var saveAliasRule by remember(targetBill.id) { androidx.compose.runtime.mutableStateOf(true) }
        val txDateFmt = remember { SimpleDateFormat("dd MMM", Locale.US) }

        SavioModalBottomSheet(
            onDismissRequest = { reconcilingBill = null },
            shape = SavioSheetShape,
            containerColor = GlassCardBg,
            tonalElevation = 0.dp,
            modifier = Modifier.navigationBarsPadding().testTag("reconcile_bill_sheet")
        ) {
            LazyColumn(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier.size(42.dp).clip(CircleShape).background(SavioEmeraldContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.EventRepeat, contentDescription = null, tint = SavioAccentText)
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                "Reconcile bill",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = SavioSlateDark
                            )
                            Text(
                                "Choose a transaction from this month.",
                                style = MaterialTheme.typography.bodySmall,
                                color = SavioSlateMuted
                            )
                        }
                        IconButton(onClick = { reconcilingBill = null }) {
                            Icon(Icons.Default.Close, contentDescription = "Close", tint = SavioSlateMuted)
                        }
                    }
                }
                item {
                    Surface(
                        shape = SavioCardShape,
                        color = SavioEmeraldContainer,
                        border = BorderStroke(1.dp, SavioEmeraldBorder)
                    ) {
                        Row(
                            Modifier.fillMaxWidth().padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                targetBill.merchant,
                                modifier = Modifier.weight(1f),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = SavioSlateDark
                            )
                            Spacer(Modifier.width(12.dp))
                            Text(
                                "$currency${numberFormatter.format(targetBill.expectedAmount)}",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = SavioAccentText
                            )
                        }
                    }
                }
                if (candidates.isEmpty()) {
                    item {
                        Text(
                            "No unmatched transactions found for this month.",
                            style = MaterialTheme.typography.bodySmall,
                            color = SavioSlateMuted,
                            modifier = Modifier.padding(vertical = 12.dp)
                        )
                    }
                } else {
                    item {
                        Surface(
                            shape = SavioCardShape,
                            color = GlassSurfaceTranslucent,
                            border = BorderStroke(1.dp, GlassCardBorder),
                            modifier = Modifier.fillMaxWidth().clip(SavioCardShape).toggleable(
                                value = saveAliasRule,
                                role = Role.Checkbox,
                                onValueChange = { saveAliasRule = it }
                            )
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(
                                    checked = saveAliasRule,
                                    onCheckedChange = null,
                                    colors = CheckboxDefaults.colors(
                                        checkedColor = SavioEmerald,
                                        checkmarkColor = SavioOnAccent,
                                        uncheckedColor = SavioSlateMuted
                                    )
                                )
                                Spacer(Modifier.width(10.dp))
                                Text(
                                    "Save alias rule for future months",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = SavioSlateDark
                                )
                            }
                        }
                    }
                    items(candidates, key = { it.id }) { tx ->
                        Surface(
                            onClick = {
                                onReconcileBill?.invoke(targetBill, tx, saveAliasRule)
                                reconcilingBill = null
                            },
                            shape = SavioCardShape,
                            color = GlassCardBg,
                            border = BorderStroke(1.dp, GlassCardBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                Modifier.fillMaxWidth().padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        tx.merchantOrRecipient,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = SavioSlateDark,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        "${txDateFmt.format(Date(tx.timestamp))} • ${tx.category}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = SavioSlateMuted
                                    )
                                }
                                Spacer(Modifier.width(12.dp))
                                Text(
                                    "$currency${numberFormatter.format(tx.netAmount)}",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = SavioSlateDark
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RecurringBillItemCard(
    bill: PredictedRecurringBill,
    currency: String,
    numberFormatter: NumberFormat,
    statusText: String,
    badgeColor: Color,
    badgeBg: Color,
    isPaid: Boolean,
    onToggleRecurring: ((merchant: String, isRecurring: Boolean) -> Unit)?,
    onRemoveRecurringBill: ((PredictedRecurringBill) -> Unit)? = null,
    onReconcileClick: (() -> Unit)? = null
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = GlassCardBg,
        border = androidx.compose.foundation.BorderStroke(1.dp, GlassCardBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (isPaid) SavioSavingsGreenBg else badgeBg,
                    modifier = Modifier.size(40.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (isPaid) Icons.Default.Check else CategoryIcons.forCategory(bill.category),
                            contentDescription = bill.category,
                            tint = if (isPaid) SavioSavingsGreen else badgeColor,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = bill.merchant,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = SavioSlateDark,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    Spacer(modifier = Modifier.height(2.dp))

                    Text(
                        text = bill.category,
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                        color = SavioSlateMuted
                    )

                    if (!isPaid && onReconcileClick != null) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = SavioEmeraldContainer,
                            border = androidx.compose.foundation.BorderStroke(1.dp, SavioEmeraldBorder),
                            modifier = Modifier.clickable { onReconcileClick() }
                        ) {
                            Text(
                                text = "Reconcile",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = com.example.ui.theme.SavioAccentText,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.width(8.dp))

            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = "$currency${numberFormatter.format(bill.expectedAmount)}",
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.Black,
                            color = if (isPaid) SavioSavingsGreen else SavioSlateDark
                        )
                    )

                    Spacer(modifier = Modifier.height(4.dp))

                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = badgeBg
                    ) {
                        Text(
                            text = statusText,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            color = badgeColor,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }

                if (onRemoveRecurringBill != null) {
                    Spacer(modifier = Modifier.width(6.dp))
                    IconButton(
                        onClick = { onRemoveRecurringBill(bill) },
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Stop recurring bill",
                            tint = SavioSlateMuted,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }
    }
}
