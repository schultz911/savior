package com.example.engine

import com.example.data.ExpenseEntity
import com.example.data.ExchangeRates
import java.util.Calendar
import java.util.Locale

data class PredictedRecurringBill(
    val id: String = "",
    val merchant: String,
    val expectedAmount: Double,
    val currency: String,
    val category: String,
    val typicalDayOfMonth: Int,
    val isPaidThisMonth: Boolean,
    val lastPaidTimestamp: Long,
    val isManuallyMarked: Boolean = true,
    val expenseId: Long = 0L,
    val historyIds: List<Long> = emptyList(),
    val accountEnding: String? = null,
    val showRecordId: Boolean = false
) {
    val displayName: String get() = buildString {
        append(merchant)
        accountEnding?.let { append(" · ••$it") }
        if (showRecordId) append(" · #$expenseId")
    }
}

object RecurringDetectionEngine {

    data class BillSummary(
        val bills: List<PredictedRecurringBill> = emptyList(),
        val pendingCount: Int = 0,
        val reservePending: Boolean = false
    )

    fun currentBills(
        rows: List<ExpenseEntity>, month: String, ignored: Set<String>,
        currency: String, normalizedBlacklist: Set<String>, now: Long
    ): BillSummary {
        val excluded = normalizedBlacklist + SpendLedger.normalizeBlacklist(ignored)
        val pending = mutableSetOf<Long>()
        val history = rows.filter { row ->
            if (!row.isRecurring || !row.supportsRecurring || row.timestamp > now || row.monthKey > month ||
                SpendLedger.isBlacklisted(row.merchantOrRecipient, excluded)) return@filter false
            if (row.hasDisplayAmount(currency)) return@filter true
            if ((row.sourceAmount ?: row.amount) <= (row.sourceRefundedAmount ?: row.refundedAmount)) return@filter false
            // A payment may already be linked before the display currency changes.
            // Match it before hiding amounts that have no usable exchange rate.
            pending += row.id
            true
        }
        val active = detectRecurringBills(history, month)
        val (unresolved, converted) = active.partition { it.expenseId in pending }
        return BillSummary(converted, unresolved.size, unresolved.any { !it.isPaidThisMonth })
    }

    fun detectRecurringBills(
        allExpenses: List<ExpenseEntity>,
        currentMonthKey: String = ExpenseEntity.formatMonthKey(System.currentTimeMillis()),
        ignoredMerchants: Set<String> = emptySet()
    ): List<PredictedRecurringBill> {
        if (allExpenses.isEmpty()) return emptyList()

        val validExpenses = allExpenses.filter { it.supportsRecurring }
        if (validExpenses.isEmpty()) return emptyList()

        val cal = Calendar.getInstance()
        val normalizedIgnored = SpendLedger.normalizeBlacklist(ignoredMerchants)
        val recurringCandidates = validExpenses.filter { exp ->
            exp.isRecurring && (exp.hasPositiveNetSpend || exp.isConversionPending) &&
                !SpendLedger.isBlacklisted(exp.merchantOrRecipient, normalizedIgnored)
        }
        if (recurringCandidates.isEmpty()) return emptyList()

        val result = mutableListOf<PredictedRecurringBill>()

        // 1. Current month bills: show each individual transaction marked as a bill
        val currentMonthBills = recurringCandidates.filter { it.monthKey == currentMonthKey }
            .sortedByDescending { it.timestamp }

        for (exp in currentMonthBills) {
            result.add(
                PredictedRecurringBill(
                    id = "settled_${exp.id}",
                    merchant = exp.merchantOrRecipient.trim(),
                    accountEnding = com.example.util.InstrumentResolver.extractSuffix(exp.accountInfo)?.takeLast(4),
                    expectedAmount = exp.netAmount,
                    currency = exp.currency,
                    category = exp.category,
                    typicalDayOfMonth = cal.recordedDay(exp.timestamp, exp.monthKey),
                    isPaidThisMonth = true,
                    lastPaidTimestamp = exp.timestamp,
                    isManuallyMarked = true,
                    expenseId = exp.id
                )
            )
        }

        // 2. Past recurring transactions: show unpaid recurring bills individually in upcoming
        val histories = recurringCandidates.filter { it.monthKey <= currentMonthKey }
        val refundedAnchors = validExpenses.filter { it.isRecurring && it.isFullyRefunded }.associateBy { it.portableId }
        val idsByPortableId = histories.associate { it.portableId to it.id }
        val historyIds = mutableMapOf<Long, List<Long>>()
        val active = mutableListOf<ExpenseEntity>()
        fun merchantKey(expense: ExpenseEntity) = expense.merchantOrRecipient.trim().lowercase(Locale.US)

        for ((month, payments) in histories.groupBy { it.monthKey }.toSortedMap()) {
            val unmatched = active.toMutableList()
            val observed = payments.sortedBy { it.timestamp }
            // Reserve explicit matches before inferring links for other payments in this month.
            for (payment in observed.sortedBy { it.reconciledBillId == null }) {
                var explicitBillId = payment.reconciledBillId
                var before = month
                while (explicitBillId != null) {
                    val anchor = refundedAnchors[explicitBillId] ?: break
                    if (anchor.monthKey >= before || merchantKey(anchor) != merchantKey(payment)) break
                    val prior = anchor.reconciledBillId ?: break
                    before = anchor.monthKey
                    explicitBillId = prior
                }
                val target = idsByPortableId[explicitBillId]
                val match = if (target != null) {
                    unmatched.firstOrNull { target in historyIds[it.id].orEmpty() }
                } else {
                    val merchant = merchantKey(payment)
                    val account = refundedAnchors[explicitBillId]?.takeIf {
                        it.monthKey < month && merchantKey(it) == merchant
                    }?.accountInfo ?: payment.accountInfo
                    val compatible = unmatched.asSequence()
                        .filter { merchantKey(it) == merchant }
                        .filter { it.accountInfo.isBlank() || account.isBlank() || it.accountInfo == account }
                    // A lost explicit link must not guess between different bills.
                    if (explicitBillId != null) compatible.singleOrNull()
                    else {
                        val unit = ExchangeRates.code(payment.sourceCurrency ?: payment.currency)
                        fun sameUnit(row: ExpenseEntity) = ExchangeRates.code(row.sourceCurrency ?: row.currency) == unit
                        compatible.minWithOrNull(compareBy<ExpenseEntity> { !sameUnit(it) }.thenBy {
                            // Compare original amounts only when they have the same currency.
                            if (sameUnit(it)) kotlin.math.abs((it.sourceAmount ?: it.amount) - (payment.sourceAmount ?: payment.amount))
                            else kotlin.math.abs(it.amount - payment.amount)
                        }.thenBy {
                            val dueDay = cal.recordedDay(it.timestamp, it.monthKey)
                            kotlin.math.abs(dueDay - cal.recordedDay(payment.timestamp, payment.monthKey))
                        })
                    }
                }
                if (match != null) unmatched.remove(match)
                historyIds[payment.id] = match?.let { historyIds[it.id].orEmpty() }.orEmpty() + payment.id
            }
            active.clear()
            active.addAll(unmatched)
            if (month != currentMonthKey) active.addAll(observed)
        }
        for (bill in active) {
            result.add(
                PredictedRecurringBill(
                    id = "upcoming_${bill.id}",
                    merchant = bill.merchantOrRecipient.trim(),
                    accountEnding = com.example.util.InstrumentResolver.extractSuffix(bill.accountInfo)?.takeLast(4),
                    expectedAmount = bill.netAmount,
                    currency = bill.currency,
                    category = bill.category,
                    typicalDayOfMonth = cal.recordedDay(bill.timestamp, bill.monthKey),
                    isPaidThisMonth = false,
                    lastPaidTimestamp = bill.timestamp,
                    isManuallyMarked = true,
                    expenseId = bill.id
                )
            )
        }

        val nameCounts = result.groupingBy { it.displayName.lowercase(Locale.ROOT) }.eachCount()
        return result.map { bill ->
            bill.copy(
                historyIds = historyIds[bill.expenseId].orEmpty(),
                showRecordId = nameCounts.getValue(bill.displayName.lowercase(Locale.ROOT)) > 1
            )
        }.sortedWith(
            compareBy<PredictedRecurringBill> { it.isPaidThisMonth }
                .thenBy { it.typicalDayOfMonth }
        )
    }
}
