package com.example

import com.example.data.ExpenseEntity
import com.example.ui.LedgerProjection
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Test

class LedgerProjectionTest {
    @Test fun largeLedgerKeepsFutureRefundOutOfBothActualsUntilDue() = runBlocking {
        val scope = CoroutineScope(Dispatchers.Default)
        try {
            val base = ExpenseEntity(amount = 100.0, timestamp = 1000L, monthKey = "2026-01")
            val purchases = List(20000) { base.copy(id = it + 1L, portableId = "$it") }
            val credit = base.copy(id = 20001L, portableId = "credit", refundPurchaseId = "0",
                amount = 50.0, isReversal = true, timestamp = Long.MAX_VALUE, monthKey = "2026-02")
            val rows = MutableStateFlow(listOf(purchases.first().copy(refundedAmount = 50.0)) + purchases.drop(1) + credit)
            val month = MutableStateFlow("2026-01")
            val ledger = LedgerProjection(scope, rows, month)
            withTimeout(10000) {
                assertEquals(20001, ledger.allExpenses.first { it.isNotEmpty() }.size)
                assertEquals(20000, ledger.actualExpenses.first { it.isNotEmpty() }.size)
                assertEquals(100.0, ledger.monthActuals.first { it.isNotEmpty() }.first().netAmount, 0.0)
                month.value = "2026-02"
                assertEquals(credit, ledger.currentMonthExpenses.first { it.size == 1 }.single())
                rows.value = rows.value.dropLast(1) + credit.copy(timestamp = 2000L)
                assertEquals(20001, ledger.actualExpenses.first { it.size == 20001 }.size)
                month.value = "2026-01"
                assertEquals(50.0, ledger.monthActuals.first { it.size == 20000 && it.first().netAmount == 50.0 }.first().netAmount, 0.0)
            }
        } finally { scope.cancel() }
    }
}
