package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.example.data.ExpenseEntity
import com.example.util.Formatters
import com.example.ui.theme.GlassCardBg
import com.example.ui.theme.GlassCardBorder
import com.example.ui.theme.SavioCardShape
import com.example.ui.theme.SavioInputShape
import com.example.ui.theme.SavioSlateBody
import com.example.ui.theme.SavioSlateDark
import com.example.ui.theme.SavioSpendRose

internal val LocalDeletionLedger = androidx.compose.runtime.staticCompositionLocalOf<androidx.compose.runtime.State<List<ExpenseEntity>>> {
    androidx.compose.runtime.mutableStateOf(emptyList())
}

internal fun linkedRefundNotice(rows: List<ExpenseEntity>, deletingIds: Set<Long>): String? {
    val removed = rows.filter { it.id in deletingIds }.mapTo(mutableSetOf()) { it.portableId }
    val detached = rows.filter { it.id !in deletingIds && it.refundPurchaseId in removed }
    val notice = if (detached.isEmpty()) null else {
        val months = Formatters.formatList(detached.map { it.monthKey }.distinct().sorted().map { ExpenseEntity.formatMonthDisplay(it) })
        "Linked refunds in $months will count separately and may reduce spending there."
    }
    return listOfNotNull(notice, removedRefundNotice(rows, deletingIds)).joinToString("\n").ifEmpty { null }
}

private fun removedRefundNotice(rows: List<ExpenseEntity>, deletingIds: Set<Long>): String? {
    val refunds = rows.filter { it.id in deletingIds && it.isRefundOrReversal && it.refundPurchaseId != null }
    if (refunds.isEmpty()) return null
    val purchases = rows.filter { it.id !in deletingIds }.associateBy { it.portableId }
    val linked = refunds.mapNotNull { refund ->
        purchases[refund.refundPurchaseId]?.let { purchase -> refund to purchase.monthKey }
    }
    if (linked.isEmpty()) return null
    val months = Formatters.formatList(linked.map { it.second }.distinct().sorted().map { ExpenseEntity.formatMonthDisplay(it) })
    val now = System.currentTimeMillis()
    if (deletingIds.size == 1) {
        val refund = linked.single().first
        val purchase = purchases.getValue(checkNotNull(refund.refundPurchaseId))
        val source = refund.sourceAmount ?: refund.amount
        val amount = if (purchase.isConversionPending) {
            (purchase.sourceCurrency ?: purchase.currency) + " " + Formatters.formatNumber(source)
        } else {
            val adjustment = purchase.sourceAmount?.takeIf { it > 0 }?.let { source * purchase.amount / it } ?: source
            Formatters.formatCurrency(adjustment, purchase.currency)
        }
        if (refund.timestamp > now) {
            val date = Formatters.formatDate(refund.timestamp, "yMMMd")
            return "The $amount refund scheduled for $date will no longer reduce the $months purchase."
        }
        return "This also removes the $amount refund from the $months purchase."
    }
    if (linked.any { it.first.timestamp > now }) {
        return "This removes linked refunds on purchases in $months. Future refunds will no longer apply."
    }
    return "This also reverses linked refund adjustments on purchases in $months."
}

@Composable
internal fun SavioDeleteConfirmation(
    title: String,
    message: String,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
    confirmLabel: String = "Delete",
    dismissLabel: String = "Cancel",
    icon: ImageVector = Icons.Default.DeleteOutline,
    deletingIds: Set<Long> = emptySet(),
    removalRows: List<ExpenseEntity> = emptyList(),
    details: (@Composable () -> Unit)? = null
) {
    val colors = MaterialTheme.colorScheme
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.widthIn(max = 420.dp)
            .border(1.dp, GlassCardBorder, SavioCardShape),
        shape = SavioCardShape,
        containerColor = GlassCardBg,
        tonalElevation = 0.dp,
        icon = { Icon(icon, contentDescription = null, tint = SavioSpendRose) },
        title = { Text(title, style = MaterialTheme.typography.titleLarge, color = SavioSlateDark) },
        text = {
            val removalState = androidx.compose.foundation.lazy.rememberLazyListState()
            ScrollableConfirmationBody(moreRows = removalState.canScrollForward) {
                Text(message, style = MaterialTheme.typography.bodyMedium, color = SavioSlateBody)
                if (deletingIds.isNotEmpty()) {
                    val rows = LocalDeletionLedger.current.value
                    androidx.compose.runtime.remember(rows, deletingIds) {
                        linkedRefundNotice(rows, deletingIds)
                    }?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = SavioSlateBody) }
                }
                details?.invoke()
                if (removalRows.isNotEmpty()) SavioRemovalPreview(removalRows, removalState)
            }
        },
        dismissButton = {
            OutlinedButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = 48.dp),
                shape = SavioInputShape,
                border = BorderStroke(1.dp, GlassCardBorder),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = SavioSlateBody)
            ) { Text(dismissLabel) }
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                modifier = Modifier.heightIn(min = 48.dp),
                shape = SavioInputShape,
                colors = ButtonDefaults.buttonColors(containerColor = colors.error, contentColor = colors.onError)
            ) { Text(confirmLabel) }
        }
    )
}

@Composable
internal fun ScrollableConfirmationBody(
    moreRows: Boolean = false,
    scroll: androidx.compose.foundation.ScrollState = rememberScrollState(),
    content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit
) {
    Column {
        Column(
            modifier = Modifier.weight(1f, fill = false).verticalScroll(scroll),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            content = content
        )
        if (moreRows || scroll.canScrollForward) {
            Text("Scroll for more", style = MaterialTheme.typography.labelSmall, color = SavioSlateBody)
        }
    }
}

@Composable
private fun SavioRemovalPreview(rows: List<ExpenseEntity>, state: androidx.compose.foundation.lazy.LazyListState) {
    LazyColumn(
        state = state,
        modifier = Modifier.heightIn(max = 200.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        items(rows) { row ->
            val amount = if (row.isConversionPending) formatTransactionAmount(row, row.currency)
                else Formatters.formatCurrency(row.amount, row.currency)
            val date = Formatters.formatDate(row.timestamp, "yMMMd")
            Text(
                "${row.merchantOrRecipient} · $amount · $date",
                style = MaterialTheme.typography.bodySmall,
                color = SavioSlateBody
            )
        }
    }
}

internal fun incomingRefundNotice(adjustments: List<com.example.util.DatabaseBackupHelper.RefundAdjustment>): String? {
    if (adjustments.isEmpty()) return null
    fun money(value: Double, currency: String) = Formatters.formatCurrency(value,
        if (currency.length == 3 && currency.all { it.isLetter() }) "$currency " else currency)
    adjustments.singleOrNull()?.let { item ->
        val date = Formatters.formatDate(item.timestamp, "yMMMd")
        item.scheduledAt?.let { whenDue ->
            val due = Formatters.formatDate(whenDue, "yMMMd")
            return "Linked refund of ${money(item.amount, item.currency)} scheduled for $due. " +
                "The $date purchase stays at ${money(item.before, item.currency)} for now."
        }
        val after = Formatters.currencyDifference(item.before, item.amount).coerceAtLeast(0.0)
        return "Linked refund of ${money(item.amount, item.currency)} on the $date purchase. " +
            "Net amount changes from ${money(item.before, item.currency)} to ${money(after, item.currency)}."
    }
    return adjustments.groupBy {
        Triple(Formatters.formatDate(it.timestamp, "yMMM"), it.currency, it.scheduledAt?.let { due -> Formatters.formatDate(due, "yMMMd") })
    }.entries.joinToString("\n") { (key, group) ->
        val amount = money(group.sumOf { it.amount }, key.second)
        val effect = key.third?.let { "$amount scheduled for $it" } ?: "Purchase totals reduced by $amount"
        "Linked refunds · ${key.first} · $effect"
    }
}
