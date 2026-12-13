package com.example

import com.example.data.ExpenseEntity
import com.example.data.ExpenseType
import com.example.engine.RecurringDetectionEngine
import org.junit.Assert.assertEquals
import org.junit.Test

class RecurringInputReadinessTest {
    @Test fun priorPendingCommitmentBlocksAdviceUntilConvertedOrSettled() {
        val prior = ExpenseEntity(id = 1, amount = 0.0, sourceAmount = 10.0, sourceCurrency = "USD",
            merchantOrRecipient = "Metro", timestamp = 1, monthKey = "2026-11", isRecurring = true)
        fun summary(vararg rows: ExpenseEntity) = RecurringDetectionEngine.currentBills(
            rows.toList(), "2026-12", emptySet(), "₹", emptySet(), 3)
        val pending = summary(prior)
        assertEquals(true, pending.reservePending)
        assertEquals(1, pending.pendingCount)
        assertEquals(0, pending.bills.size)
        val converted = summary(prior.copy(amount = 850.0))
        assertEquals(false, converted.reservePending)
        assertEquals(202.50, com.example.engine.LedgerAnalyticsCalculator.safeDailyAllowance(
            5000.0, 100.0, converted.bills, 20).daily, 0.0)
        val paid = prior.copy(id = 2, portableId = "new", amount = 850.0, timestamp = 2, monthKey = "2026-12")
        assertEquals(0, summary(prior, paid).pendingCount)
        val linked = paid.copy(amount = 0.0, reconciledBillId = prior.portableId, accountInfo = "Other bank")
        for (history in listOf(prior, prior.copy(amount = 850.0))) {
            val waiting = summary(history, linked)
            assertEquals(1, waiting.pendingCount)
            assertEquals(0, waiting.bills.size)
            assertEquals(false, waiting.reservePending)
        }
        assertEquals(0, summary(prior.copy(isExcluded = true)).pendingCount)
        assertEquals(0, summary(prior.copy(sourceRefundedAmount = 10.0)).pendingCount)
    }

    @Test fun equalNumbersInDifferentCurrenciesDoNotSettleTheWrongBill() {
        val usd = ExpenseEntity(id = 1, amount = 850.0, sourceAmount = 10.0, sourceCurrency = "USD",
            merchantOrRecipient = "Metro", timestamp = 1, monthKey = "2026-11", isRecurring = true)
        val rupees = usd.copy(id = 2, portableId = "inr", timestamp = 2, sourceCurrency = "INR", amount = 10.0)
        val paid = rupees.copy(id = 3, portableId = "paid", monthKey = "2026-12", sourceCurrency = "₹")
        val bills = RecurringDetectionEngine.currentBills(listOf(usd, rupees, paid), "2026-12",
            emptySet(), "₹", emptySet(), 3).bills
        assertEquals(850.0, bills.single { !it.isPaidThisMonth }.expectedAmount, 0.0)
        assertEquals(listOf(2L, 3L), bills.single { it.isPaidThisMonth }.historyIds)
    }

    @Test fun recurringOnlyInputPreservesSixMonthAndOldManualBillResults() {
        val now = 1792886400000L
        val history = (0 until 10000).map { i ->
            val timestamp = now - i * 3600000L
            ExpenseEntity(id = i.toLong() + 1, amount = (i % 1000 + 1).toDouble(),
                merchantOrRecipient = "Merchant " + (i % 29), timestamp = timestamp,
                monthKey = ExpenseEntity.formatMonthKey(timestamp), isRecurring = i % 20 == 0,
                isExcluded = i % 17 == 0, isReversal = i % 31 == 0,
                type = if (i % 37 == 0) ExpenseType.CREDIT_CARD else ExpenseType.MERCHANT)
        }
        val manual = history.filter { it.isRecurring }
        val priorInput = (history.filter { it.timestamp >= now - 180L * 86400000 } + manual).distinctBy { it.id }
        for (month in listOf("2026-10", "2026-09", "2026-01")) {
            for (ignored in listOf(emptySet(), setOf("Merchant 1"))) {
                assertEquals(RecurringDetectionEngine.detectRecurringBills(priorInput, month, ignored),
                    RecurringDetectionEngine.detectRecurringBills(manual, month, ignored))
            }
        }
    }
}
