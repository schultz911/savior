package com.example

import com.example.ai.AiCoreCategorizer
import com.example.ai.OpenRouterCategorizer
import com.example.data.ExpenseEntity
import com.example.data.ExpenseType
import com.example.engine.SpendLedger
import com.example.ui.PacingStatus
import com.example.util.InstrumentResolver
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ArchitectureDeepeningTest {

    // 1. SpendLedger: unified net spend, blacklist, pacing threshold, trailing median
    @Test
    fun `SpendLedger summarizes net spend with refund deduction and blacklist exclusion`() {
        val expenses = listOf(
            ExpenseEntity(id = 1, amount = 1000.0, merchantOrRecipient = "Swiggy", category = "Food & Dining"),
            ExpenseEntity(id = 2, amount = 300.0, merchantOrRecipient = "Swiggy", category = "Refund", isReversal = true),
            ExpenseEntity(id = 3, amount = 500.0, merchantOrRecipient = "Ignored Store", category = "Shopping"),
            ExpenseEntity(id = 4, amount = 2000.0, merchantOrRecipient = "Self Transfer", type = ExpenseType.SELF, category = "Self")
        )
        val total = SpendLedger.summarizeNetSpend(expenses, setOf("ignored store"))
        assertEquals(700.0, total, 0.01)
    }

    @Test
    fun `SpendLedger classifies pacing status with unified 1_25 threshold`() {
        assertEquals(
            PacingStatus.ON_TRACK,
            SpendLedger.classifyBudgetPacing(totalSpend = 12000.0, monthlyBudget = 30000.0, safeDailySpend = 900.0, currentDay = 10, daysInMonth = 30)
        )
        assertEquals(
            PacingStatus.CAUTION,
            SpendLedger.classifyBudgetPacing(totalSpend = 13000.0, monthlyBudget = 30000.0, safeDailySpend = 850.0, currentDay = 10, daysInMonth = 30)
        )
        assertEquals(
            PacingStatus.OVER_PACED,
            SpendLedger.classifyBudgetPacing(totalSpend = 31000.0, monthlyBudget = 30000.0, safeDailySpend = 0.0, currentDay = 10, daysInMonth = 30)
        )
    }

    @Test
    fun `SpendLedger trailingMedian handles even, odd, and empty lists`() {
        assertEquals(500.0, SpendLedger.trailingMedian(emptyList()), 0.01)
        assertEquals(300.0, SpendLedger.trailingMedian(listOf(100.0, 300.0, 900.0)), 0.01)
        assertEquals(250.0, SpendLedger.trailingMedian(listOf(100.0, 200.0, 300.0, 900.0)), 0.01)
    }

    // 2. Taxonomy alignment: OpenRouter & AICore agree on Lenskart
    @Test
    fun `OpenRouter and AICore agree on canonical category for Lenskart`() {
        val openRouterCat = OpenRouterCategorizer.normalizeCategory("General", "Lenskart", "Paid Rs.1500 at Lenskart")
        val aiCoreCat = AiCoreCategorizer.detectCategory("Lenskart", "Paid Rs.1500 at Lenskart")
        assertEquals(openRouterCat, aiCoreCat)
    }

    // 5. InstrumentResolver: draftRuleFromExpense & aligned matchesInstrument
    @Test
    fun `InstrumentResolver draftRuleFromExpense extracts bank, product, suffix, and markers`() {
        val exp = ExpenseEntity(
            id = 50L,
            amount = 1200.0,
            merchantOrRecipient = "Amazon",
            accountInfo = "Card XX4821",
            sender = "HDFCBK",
            rawBody = "Spent Rs.1200 on HDFC Millennia Card XX4821 at Amazon"
        )
        val draft = InstrumentResolver.draftRuleFromExpense(exp)
        assertEquals("HDFC", draft.bankName)
        assertEquals("Millennia", draft.cardOrAccountName)
        assertEquals("4821", draft.last4)
        assertTrue(draft.getMarkerList().contains("4821"))
        assertFalse(draft.getMarkerList().contains("HDFCBK"))
    }

    @Test
    fun `InstrumentResolver matchesInstrument does not treat regular card spend as Credit Card Bills`() {
        val cardSpend = ExpenseEntity(
            id = 51L,
            amount = 500.0,
            type = ExpenseType.MERCHANT,
            merchantOrRecipient = "Swiggy",
            accountInfo = "HDFC Card ••4821",
            category = "Food & Dining"
        )
        assertFalse(
            InstrumentResolver.matchesInstrument(
                expense = cardSpend,
                selectedAccount = "Credit Card Bills",
                crossLinkMap = emptyMap(),
                rules = emptyList()
            )
        )
    }
}
