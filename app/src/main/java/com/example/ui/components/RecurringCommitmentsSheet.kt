package com.example.ui.components

import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import com.example.ui.theme.GlassCardBorderSubtle
import com.example.ui.theme.SavioAccentText
import com.example.ui.theme.SavioCardShape
import com.example.ui.theme.SavioEmerald
import com.example.ui.theme.SavioOnAccent
import com.example.ui.theme.SavioPillShape
import com.example.ui.theme.SavioSheetShape
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.text.style.TextDirection
import com.example.R
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.ExpenseEntity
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
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecurringCommitmentsSheet(
    bills: List<PredictedRecurringBill>,
    currency: String,
    onDismiss: () -> Unit,
    pendingCount: Int = 0,
    currentMonthExpenses: List<com.example.data.ExpenseEntity> = emptyList(),
    onRemoveRecurringBill: ((PredictedRecurringBill) -> Unit)? = null,
    onReconcileBill: ((bill: PredictedRecurringBill, expense: com.example.data.ExpenseEntity, saveAliasRule: Boolean, reviewed: com.example.data.ReviewedRule?) -> Unit)? = null,
    modifier: Modifier = Modifier,
    selectedMonthKey: String = ExpenseEntity.formatMonthKey(System.currentTimeMillis()),
    dayMillis: Long = System.currentTimeMillis()
) {
    val review = rememberRuleReview()
    var reconcilingBill by remember { androidx.compose.runtime.mutableStateOf<PredictedRecurringBill?>(null) }
    var billToStop by remember { androidx.compose.runtime.mutableStateOf<PredictedRecurringBill?>(null) }
    val now = Calendar.getInstance().apply { timeInMillis = dayMillis }
    val currentMonthKey = ExpenseEntity.formatMonthKey(now.timeInMillis)
    val isCurrentMonth = selectedMonthKey == currentMonthKey
    val monthName = ExpenseEntity.formatMonthDisplay(selectedMonthKey)
    val isEarlierMonth = selectedMonthKey < currentMonthKey
    val stopTrackingLabel = if (isEarlierMonth) "Remove tracking" else "Stop tracking"
    billToStop?.let { bill ->
        SavioDeleteConfirmation(
            title = if (isEarlierMonth) "Remove tracking through $monthName?" else "Stop tracking this bill?",
            message = if (isEarlierMonth) {
                "Remove tracking for ${bill.displayName} through $monthName? Its transactions stay in your Ledger. " +
                    "To stop ongoing tracking, open ${ExpenseEntity.formatMonthDisplay(currentMonthKey)} in Ledger."
            } else {
                "Stop tracking ${bill.displayName}? Its transactions will stay in your Ledger."
            },
            confirmLabel = if (isEarlierMonth) "Remove tracking" else "Stop tracking bill",
            icon = Icons.Default.NotificationsOff,
            onDismiss = { billToStop = null },
            onConfirm = {
                billToStop = null
                onRemoveRecurringBill?.invoke(bill)
            }
        )
    }
    val numberFormatter = sharedTransactionNumberFormatter

    val selectedMonth = remember(selectedMonthKey, now.timeZone) {
        Calendar.getInstance().apply {
            time = requireNotNull(SimpleDateFormat("yyyy-MM", Locale.US).parse(selectedMonthKey))
        }
    }

    val upcomingBills = remember(bills) { bills.filter { !it.isPaidThisMonth } }
    val paidBills = remember(bills) { bills.filter { it.isPaidThisMonth } }

    val upcomingTotal = remember(upcomingBills) { upcomingBills.sumOf { it.expectedAmount } }
    val paidTotal = remember(paidBills) { paidBills.sumOf { it.expectedAmount } }

    SavioModalBottomSheet(
        onDismissRequest = onDismiss,
        shape = com.example.ui.theme.SavioSheetShape,
        containerColor = GlassCardBg,
        tonalElevation = 0.dp,
        modifier = modifier.testTag("recurring_commitments_sheet")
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
                                modifier = Modifier.semantics { heading() },
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = SavioSlateDark
                            )
                            Text(
                                text = monthName,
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
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = "Total tracked",
                                style = MaterialTheme.typography.labelSmall,
                                color = SavioSlateMuted
                            )
                            AdaptiveAmount(
                                label = "Total tracked · $monthName",
                                amount = paidTotal + upcomingTotal,
                                currency = currency,
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Black),
                                ink = SavioSlateDark,
                                chipBackground = GlassCardBg
                            )
                            Text(
                                text = "${bills.size} tracked",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp, textDirection = TextDirection.Ltr),
                                color = SavioSlateMuted
                            )
                            if (pendingCount > 0) {
                                Text(androidx.compose.ui.res.pluralStringResource(R.plurals.bills_pending_conversion, pendingCount, pendingCount), style = MaterialTheme.typography.labelSmall, color = SavioSlateMuted)
                            }
                        }

                        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = "Settled",
                                style = MaterialTheme.typography.labelSmall,
                                color = SavioSlateMuted
                            )
                            AdaptiveAmount(
                                label = "Settled · $monthName",
                                amount = paidTotal,
                                currency = currency,
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Black),
                                ink = SavioSavingsGreen,
                                chipBackground = GlassCardBg
                            )
                            Text(
                                text = pluralStringResource(R.plurals.recurring_bills_paid, paidBills.size, paidBills.size),
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp, textDirection = TextDirection.Ltr),
                                color = SavioSlateMuted
                            )
                        }

                        Column(Modifier.weight(1f), horizontalAlignment = Alignment.End) {
                            Text(
                                text = "Unpaid",
                                style = MaterialTheme.typography.labelSmall,
                                color = SavioSlateMuted
                            )
                            AdaptiveAmount(
                                label = "Unpaid · $monthName",
                                amount = upcomingTotal,
                                currency = currency,
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Black),
                                ink = if (upcomingTotal > 0) com.example.ui.theme.SavioGoldNotes else SavioSlateDark,
                                chipBackground = GlassCardBg
                            )
                            Text(
                                text = pluralStringResource(R.plurals.recurring_bills_pending, upcomingBills.size, upcomingBills.size),
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp, textDirection = TextDirection.Ltr),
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
                        text = "Unpaid (${upcomingBills.size})",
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
                                imageVector = if (paidBills.isNotEmpty() && pendingCount == 0) {
                                    Icons.Default.CheckCircle
                                } else Icons.Default.EventRepeat,
                                contentDescription = null,
                                tint = com.example.ui.theme.SavioAccentText,
                                modifier = Modifier.size(24.dp)
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(
                                text = when {
                                    pendingCount > 0 -> "Some commitments in $monthName are waiting for currency conversion."
                                    paidBills.isEmpty() -> "No recurring commitments tracked in $monthName. Open Transaction Details and turn on Recurring to track a bill."
                                    else -> "All tracked bills are paid for $monthName."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = SavioSlateBody
                            )
                        }
                    }
                }
            } else {
                item(key = "unpaid_bills_group") {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = GlassCardBg,
                        border = BorderStroke(1.dp, GlassCardBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            upcomingBills.forEachIndexed { index, bill ->
                                val dueCal = (selectedMonth.clone() as Calendar).apply {
                                    val maxDay = getActualMaximum(Calendar.DAY_OF_MONTH)
                                    set(Calendar.DAY_OF_MONTH, bill.typicalDayOfMonth.coerceIn(1, maxDay))
                                }
                                val dueDateStr = com.example.util.Formatters.formatDate(dueCal.timeInMillis, "MMMd")
                                val diff = dueCal.get(Calendar.DAY_OF_MONTH) - now.get(Calendar.DAY_OF_MONTH)
                                val dueBadgeText = when {
                                    isEarlierMonth || (isCurrentMonth && diff < 0) -> "Unconfirmed · $dueDateStr"
                                    !isCurrentMonth -> "Due $dueDateStr"
                                    diff == 0 -> "Due today"
                                    diff == 1 -> "Due tomorrow"
                                    else -> "Due $dueDateStr"
                                }
                                val dueBadgeColor = when {
                                    !isCurrentMonth || diff <= 0 -> SavioSpendRose
                                    diff in 1..3 -> com.example.ui.theme.SavioGoldNotes
                                    else -> SavioTransferIndigo
                                }
                                val dueBadgeBg = when {
                                    !isCurrentMonth || diff <= 0 -> SavioSpendRoseBg
                                    diff in 1..3 -> com.example.ui.theme.SavioGoldNotesBg
                                    else -> SavioTransferIndigoBg
                                }

                                RecurringBillRow(
                                    bill = bill,
                                    currency = currency,
                                    statusText = dueBadgeText,
                                    badgeColor = dueBadgeColor,
                                    badgeBg = dueBadgeBg,
                                    isPaid = false,
                                    stopTrackingLabel = stopTrackingLabel,
                                    onRemoveRecurringBill = onRemoveRecurringBill?.let { { billToStop = it } },
                                    onReconcileClick = if (onReconcileBill != null) { { reconcilingBill = bill } } else null
                                )
                                if (index < upcomingBills.lastIndex) {
                                    HorizontalDivider(
                                        color = GlassCardBorderSubtle,
                                        thickness = 1.dp,
                                        modifier = Modifier.padding(horizontal = 14.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Section 2: Paid Bills
            if (paidBills.isNotEmpty()) {
                item {
                    Text(
                        text = "Settled (${paidBills.size})",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = SavioSlateDark,
                        modifier = Modifier.padding(top = 12.dp, bottom = 4.dp)
                    )
                }

                item(key = "settled_bills_group") {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = GlassCardBg,
                        border = BorderStroke(1.dp, GlassCardBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            paidBills.forEachIndexed { index, bill ->
                                val paidDateStr = if (bill.lastPaidTimestamp > 0) "Paid ${com.example.util.Formatters.formatDate(bill.lastPaidTimestamp, "MMMd")}" else "Paid"

                                RecurringBillRow(
                                    bill = bill,
                                    currency = currency,
                                    statusText = paidDateStr,
                                    badgeColor = SavioSavingsGreen,
                                    badgeBg = SavioSavingsGreenBg,
                                    isPaid = true,
                                    stopTrackingLabel = stopTrackingLabel,
                                    onRemoveRecurringBill = onRemoveRecurringBill?.let { { billToStop = it } }
                                )
                                if (index < paidBills.lastIndex) {
                                    HorizontalDivider(
                                        color = GlassCardBorderSubtle,
                                        thickness = 1.dp,
                                        modifier = Modifier.padding(horizontal = 14.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Reconcile upcoming recurring bill with an unmatched transaction from this month
    reconcilingBill?.let { targetBill ->
        val pendingPayments = currentMonthExpenses.any {
            !it.isRecurring && it.isCountableSpend && !it.hasDisplayAmount(currency)
        }
        val candidates = remember(currentMonthExpenses, currency, targetBill) {
            currentMonthExpenses.filter { it.canReconcile(currency) }
                .sortedBy { kotlin.math.abs(it.netAmount - targetBill.expectedAmount) }
        }
        var saveAliasRule by remember(targetBill.id) { androidx.compose.runtime.mutableStateOf(true) }
        val paymentsByLabel = candidates.groupBy { tx ->
            listOf(
                tx.merchantOrRecipient, com.example.util.Formatters.formatDate(tx.timestamp, "MMMd"), tx.category,
                tx.accountInfo.ifBlank { "Instrument unknown" }, numberFormatter.format(tx.netAmount)
            )
        }
        val ambiguousPaymentIds = paymentsByLabel.values.filter { it.size > 1 }
            .flatten().mapTo(mutableSetOf()) { it.id }

        var preview by remember(targetBill.id) { androidx.compose.runtime.mutableStateOf<ExpenseEntity?>(null) }
        preview?.let { tx ->
            val rename = !tx.merchantOrRecipient.equals(targetBill.merchant, ignoreCase = true)
            val pattern = tx.originalMerchant.ifBlank { tx.merchantOrRecipient }.trim().takeIf {
                rename && ExpenseEntity.canAutoTag(it) && !it.equals(targetBill.merchant, true)
            }
            val category = targetBill.category.ifBlank { tx.category }
            AlertDialog(
                onDismissRequest = { preview = null },
                title = { Text("Link payment to ${targetBill.displayName}?") },
                text = {
                    val scroll = rememberScrollState()
                    Column {
                        Column(Modifier.weight(1f, fill = false).verticalScroll(scroll)) {
                            Text(buildString {
                                appendLine("${tx.merchantOrRecipient} · $currency${numberFormatter.format(tx.netAmount)}")
                                appendLine("${com.example.util.Formatters.formatDate(tx.timestamp, "MMMd")} · ${com.example.util.Formatters.formatDate(tx.timestamp, "jm")} · #${tx.id}")
                                if (tx.accountInfo.isNotBlank()) appendLine(tx.accountInfo)
                                if (numberFormatter.format(targetBill.expectedAmount) != numberFormatter.format(tx.netAmount)) {
                                    appendLine("Estimated bill $currency${numberFormatter.format(targetBill.expectedAmount)}")
                                    append("\nThis payment will be marked recurring. It settles the bill in full and removes the entire estimate from Unpaid.")
                                } else {
                                    append("\nThis payment will settle the bill and be marked recurring.")
                                }
                                if (rename) append(" Its name will change to ${targetBill.merchant}.")
                                if (pattern == null) append("\n\nOnly this payment will be linked. No future rule will be saved.")
                            })
                            if (pattern != null) {
                                Row(
                                    Modifier.fillMaxWidth().toggleable(
                                        value = saveAliasRule, role = Role.Checkbox,
                                        onValueChange = { saveAliasRule = it }
                                    ).padding(vertical = 12.dp),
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
                                    Text("Use ${targetBill.merchant} and $category for future matches to “$pattern”")
                                }
                            }
                        }
                        if (scroll.canScrollForward) {
                            Text("Scroll for more", modifier = Modifier.padding(top = 8.dp), style = MaterialTheme.typography.labelSmall, color = SavioSlateMuted)
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = {
                        preview = null
                        val rule = pattern?.takeIf { saveAliasRule }
                        review.merchant(rule, category, targetBill.merchant) { reviewed ->
                            onReconcileBill?.invoke(targetBill, tx, rule != null, reviewed)
                            reconcilingBill = null
                        }
                    }) { Text("Confirm link") }
                },
                dismissButton = { TextButton(onClick = { preview = null }) { Text("Cancel") } },
                shape = SavioCardShape,
                containerColor = GlassCardBg
            )
        }

        SavioModalBottomSheet(
            onDismissRequest = { reconcilingBill = null },
            shape = SavioSheetShape,
            containerColor = GlassCardBg,
            tonalElevation = 0.dp,
            modifier = Modifier.testTag("reconcile_bill_sheet")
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
                                modifier = Modifier.semantics { heading() },
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = SavioSlateDark
                            )
                            Text(
                                if (candidates.isEmpty()) "No eligible payments in $monthName."
                                else "Choose a payment from $monthName.",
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
                                targetBill.displayName,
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
                if (pendingPayments) {
                    item {
                        Text("Pending payments will appear after currency conversion. Reopen Reconcile then.",
                            style = MaterialTheme.typography.bodySmall, color = SavioSlateMuted)
                    }
                }
                if (candidates.isEmpty()) {
                    item {
                        Text(
                            "Add or sync the payment for $monthName in Ledger, then reopen Reconcile.",
                            style = MaterialTheme.typography.bodySmall,
                            color = SavioSlateMuted,
                            modifier = Modifier.padding(vertical = 12.dp)
                        )
                    }
                } else {
                    items(candidates, key = { it.id }) { tx ->
                        Surface(
                            onClick = { preview = tx },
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
                                        color = SavioSlateDark
                                    )
                                    Text(
                                        "${com.example.util.Formatters.formatDate(tx.timestamp, "MMMd")} · ${tx.category}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = SavioSlateMuted
                                    )
                                    val instrument = tx.accountInfo.ifBlank { "Instrument unknown" }
                                    Text(
                                        text = if (tx.id in ambiguousPaymentIds) {
                                            "$instrument · ${com.example.util.Formatters.formatDate(tx.timestamp, "jm")} · #${tx.id}"
                                        } else instrument,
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
private fun RecurringBillRow(
    bill: PredictedRecurringBill,
    currency: String,
    statusText: String,
    badgeColor: Color,
    badgeBg: Color,
    isPaid: Boolean,
    stopTrackingLabel: String,
    onRemoveRecurringBill: ((PredictedRecurringBill) -> Unit)? = null,
    onReconcileClick: (() -> Unit)? = null
) {
    val hasActions = (!isPaid && onReconcileClick != null) || onRemoveRecurringBill != null
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(11.dp),
            color = if (isPaid) SavioSavingsGreenBg else badgeBg,
            modifier = Modifier
                .padding(top = 2.dp)
                .size(36.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = if (isPaid) Icons.Default.Check else CategoryIcons.forCategory(bill.category),
                    contentDescription = null,
                    tint = if (isPaid) SavioSavingsGreen else badgeColor,
                    modifier = Modifier.size(18.dp)
                )
            }
        }

        Column(modifier = Modifier.weight(1f)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = bill.displayName,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = SavioSlateDark,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(8.dp))
                AdaptiveAmount(
                    label = "${bill.displayName} amount",
                    amount = bill.expectedAmount,
                    currency = currency,
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontWeight = FontWeight.ExtraBold,
                        fontFeatureSettings = "tnum"
                    ),
                    ink = if (isPaid) SavioSavingsGreen else SavioSlateDark,
                    chipBackground = GlassCardBg
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = statusText,
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = badgeColor,
                    maxLines = 1,
                    softWrap = false
                )
                if (bill.category.isNotBlank()) {
                    Text(
                        text = " · ${bill.category}",
                        style = MaterialTheme.typography.labelSmall,
                        color = SavioSlateMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                }
            }

            if (hasActions) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (!isPaid && onReconcileClick != null) {
                        Surface(
                            shape = SavioPillShape,
                            color = SavioEmeraldContainer,
                            border = BorderStroke(1.dp, SavioEmeraldBorder),
                            modifier = Modifier
                                .clip(SavioPillShape)
                                .clickable(role = Role.Button, onClick = onReconcileClick)
                        ) {
                            Text(
                                text = "Reconcile",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = SavioAccentText,
                                modifier = Modifier.padding(horizontal = 11.dp, vertical = 5.dp)
                            )
                        }
                    } else if (isPaid) {
                        Text(
                            text = "Tracked monthly",
                            style = MaterialTheme.typography.labelSmall,
                            color = SavioSlateMuted
                        )
                    } else {
                        Spacer(modifier = Modifier.width(1.dp))
                    }

                    if (onRemoveRecurringBill != null) {
                        Box(
                            modifier = Modifier
                                .clip(SavioPillShape)
                                .clickable(role = Role.Button, onClick = { onRemoveRecurringBill(bill) })
                                .padding(horizontal = 6.dp, vertical = 5.dp)
                        ) {
                            Text(
                                text = stopTrackingLabel,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = SavioSlateMuted
                            )
                        }
                    }
                }
            }
        }
    }
}
