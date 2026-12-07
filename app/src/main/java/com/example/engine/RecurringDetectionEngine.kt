package com.example.engine

import com.example.data.ExpenseEntity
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
    val historyIds: List<Long> = emptyList()
)

object RecurringDetectionEngine {

    fun detectRecurringBills(
        allExpenses: List<ExpenseEntity>,
        currentMonthKey: String = ExpenseEntity.formatMonthKey(System.currentTimeMillis()),
        ignoredMerchants: Set<String> = emptySet()
    ): List<PredictedRecurringBill> {
        if (allExpenses.isEmpty()) return emptyList()

        val validExpenses = allExpenses.filter {
            it.isCountableSpend &&
            !it.category.contains("Credit Card", ignoreCase = true) &&
            !it.merchantOrRecipient.contains("Credit Card", ignoreCase = true)
        }
        if (validExpenses.isEmpty()) return emptyList()

        val cal = Calendar.getInstance()
        val normalizedIgnored = ignoredMerchants.map { it.trim().lowercase(Locale.US) }.filter { it.isNotBlank() }

        // Strictly only track manually tagged transactions as recurring
        val recurringCandidates = validExpenses.filter { exp ->
            exp.isRecurring && normalizedIgnored.none {
                val norm = exp.merchantOrRecipient.trim().lowercase(Locale.US)
                norm.contains(it) || it.contains(norm)
            }
        }
        if (recurringCandidates.isEmpty()) return emptyList()

        val result = mutableListOf<PredictedRecurringBill>()

        // 1. Current month bills: show each individual transaction marked as a bill
        val currentMonthBills = recurringCandidates.filter { it.monthKey == currentMonthKey }
            .sortedByDescending { it.timestamp }

        for (exp in currentMonthBills) {
            cal.timeInMillis = exp.timestamp
            val day = cal.get(Calendar.DAY_OF_MONTH)
            result.add(
                PredictedRecurringBill(
                    id = "settled_${exp.id}",
                    merchant = exp.merchantOrRecipient.trim(),
                    expectedAmount = exp.netAmount,
                    currency = exp.currency,
                    category = exp.category,
                    typicalDayOfMonth = day,
                    isPaidThisMonth = true,
                    lastPaidTimestamp = exp.timestamp,
                    isManuallyMarked = true,
                    expenseId = exp.id
                )
            )
        }

        // 2. Past recurring transactions: show unpaid recurring bills individually in upcoming
        val histories = recurringCandidates.filter { it.monthKey <= currentMonthKey }
            .groupBy { it.merchantOrRecipient.trim().lowercase(Locale.US) }
        val historyIds = mutableMapOf<Long, List<Long>>()
        for (history in histories.values) {
            val active = mutableListOf<ExpenseEntity>()
            for ((month, payments) in history.groupBy { it.monthKey }.toSortedMap()) {
                val unmatched = active.toMutableList()
                val observed = payments.sortedBy { it.timestamp }
                for (payment in observed) {
                    val match = unmatched.asSequence()
                        .filter { it.accountInfo.isBlank() || payment.accountInfo.isBlank() || it.accountInfo == payment.accountInfo }
                        .minWithOrNull(compareBy<ExpenseEntity> {
                            kotlin.math.abs((it.sourceAmount ?: it.amount) - (payment.sourceAmount ?: payment.amount))
                        }.thenBy {
                            cal.timeInMillis = it.timestamp
                            val dueDay = cal.get(Calendar.DAY_OF_MONTH)
                            cal.timeInMillis = payment.timestamp
                            kotlin.math.abs(dueDay - cal.get(Calendar.DAY_OF_MONTH))
                        })
                    if (match != null) unmatched.remove(match)
                    historyIds[payment.id] = match?.let { historyIds[it.id].orEmpty() }.orEmpty() + payment.id
                }
                active.clear()
                active.addAll(unmatched)
                if (month != currentMonthKey) active.addAll(observed)
            }
            for (bill in active) {
                cal.timeInMillis = bill.timestamp
                result.add(
                    PredictedRecurringBill(
                        id = "upcoming_${bill.id}",
                        merchant = bill.merchantOrRecipient.trim(),
                        expectedAmount = bill.netAmount,
                        currency = bill.currency,
                        category = bill.category,
                        typicalDayOfMonth = cal.get(Calendar.DAY_OF_MONTH),
                        isPaidThisMonth = false,
                        lastPaidTimestamp = bill.timestamp,
                        isManuallyMarked = true,
                        expenseId = bill.id
                    )
                )
            }
        }

        return result.map { it.copy(historyIds = historyIds[it.expenseId].orEmpty()) }.sortedWith(
            compareBy<PredictedRecurringBill> { it.isPaidThisMonth }
                .thenBy { it.typicalDayOfMonth }
        )
    }
}
