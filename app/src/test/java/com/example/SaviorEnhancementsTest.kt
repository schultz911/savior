package com.example

import com.example.data.ExpenseEntity
import com.example.data.ExpenseType
import com.example.data.InstrumentRuleEntity
import com.example.engine.RecurringDetectionEngine
import com.example.engine.SpendLedger
import com.example.engine.SpendLedger.ConversionCoverage
import com.example.sms.SmsParser
import com.example.util.InstrumentResolver
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SaviorEnhancementsTest {

    @Test
    fun conversionCoverageIgnoresTransactionsOutsideNetSpend() {
        val converted = ExpenseEntity(amount = 100.0, merchantOrRecipient = "Market", currency = "₹")
        val pending = converted.copy(amount = 0.0, sourceAmount = 19.99, sourceCurrency = "USD", currency = "$")
        val self = pending.copy(type = ExpenseType.SELF)
        fun coverage(vararg rows: ExpenseEntity) = SpendLedger.conversionCoverage(rows.toList(), "₹") { it == "Ignored" }

        assertEquals(ConversionCoverage.COMPLETE, coverage(converted, self, pending.copy(isExcluded = true)))
        assertEquals(ConversionCoverage.COMPLETE, coverage(pending.copy(merchantOrRecipient = "Ignored")))
        assertEquals(ConversionCoverage.PARTIAL, coverage(converted, pending))
        assertEquals(ConversionCoverage.UNAVAILABLE, coverage(pending, self))
    }

    @Test
    fun subtotalCoverageSeparatesPendingGroupsFromConvertedSpend() {
        val paid = ExpenseEntity(amount = 125.0, merchantOrRecipient = "Market", currency = "₹")
        val pending = paid.copy(amount = 0.0, sourceAmount = 19.99, sourceCurrency = "USD", currency = "$")
        val transfer = paid.copy(type = ExpenseType.P2P)
        val groups = SpendLedger.subtotalCoverage(listOf(
            paid, pending, transfer, pending.copy(type = ExpenseType.SELF),
            pending.copy(type = ExpenseType.CREDIT_CARD), transfer.copy(isExcluded = true, type = ExpenseType.SELF),
            pending.copy(type = ExpenseType.P2P, merchantOrRecipient = "Hidden")
        ), "₹", SpendLedger.normalizeBlacklist(listOf("Hidden")))
        assertEquals(ConversionCoverage.PARTIAL, groups[SpendLedger.Subtotal.MERCHANT])
        assertEquals(ConversionCoverage.COMPLETE, groups[SpendLedger.Subtotal.TRANSFER])
        assertEquals(ConversionCoverage.UNAVAILABLE, groups[SpendLedger.Subtotal.SELF])
        assertEquals(ConversionCoverage.UNAVAILABLE, groups[SpendLedger.Subtotal.CARD])
    }

    @Test
    fun highValueAlertThresholdUsesTheHigherMinimumAndPreservesTheFallback() {
        assertEquals(1500.0, SpendLedger.highValueAlertThreshold(100.0), 0.0)
        assertEquals(2400.0, SpendLedger.highValueAlertThreshold(600.0), 0.0)
        assertEquals(2000.0, SpendLedger.highValueAlertThreshold(0.0), 0.0)
    }


    // --- 1. Unknown-Account Transfer Detection ---

    @Test
    fun transferPayeeMasksOnlyTheDestinationAndIgnoresReportInstructions() {
        val sms = "INR 250 transferred from a/c XX9021 to a/c XX1234. To report fraud call 1800123456."
        assertEquals("a/c **1234", SmsParser.transferPayee("Report", sms))
        assertEquals("a/c **1234", SmsParser.parse(sms)?.title)
        assertEquals("Asha Rao", SmsParser.transferPayee("Asha Rao", sms))
        assertEquals("Transfer Recipient", SmsParser.transferPayee("Report",
            "INR 250 debited from a/c XX9021. To report fraud call 1800123456."))
    }

    @Test
    fun `extractTransferDestinationToken preserves directional cue for destination account`() {
        val raw = "Rs.2500.00 debited from A/c XX1111 and credited to A/c XX9999 via IMPS."
        val token = SmsParser.extractTransferDestinationToken(raw, "Unknown")
        assertEquals("to A/c XX9999", token)
        // Must not match a normal debit FROM A/c XX9999
        val debitFromSameAcct = "Rs.500 spent from A/c XX9999 at Swiggy"
        assertFalse(debitFromSameAcct.contains(token!!, ignoreCase = true))
    }

    @Test
    fun `extractTransferDestinationToken extracts UPI VPA when present`() {
        val raw = "Sent Rs.500 to 9876543210@ybl via UPI from HDFC Bank."
        val token = SmsParser.extractTransferDestinationToken(raw, "Transfer Recipient")
        assertEquals("9876543210@ybl", token)
    }

    @Test
    fun `isUnknownAccountTransfer returns true for generic P2P transfer and false for named or self transfer`() {
        val unknownTransfer = ExpenseEntity(
            id = 1L,
            amount = 2500.0,
            type = ExpenseType.P2P,
            merchantOrRecipient = "Transfer Recipient",
            category = "Transfers",
            rawBody = "Rs.2500 debited from A/c XX1111 to A/c XX9999"
        )
        val namedTransfer = unknownTransfer.copy(id = 2L, merchantOrRecipient = "Rahul Sharma")
        val selfTransfer = unknownTransfer.copy(id = 3L, type = ExpenseType.SELF, category = "Self")

        assertTrue(SmsParser.isUnknownAccountTransfer(unknownTransfer))
        assertFalse(SmsParser.isUnknownAccountTransfer(namedTransfer))
        assertFalse(SmsParser.isUnknownAccountTransfer(selfTransfer))
    }

    // --- 2. Unseen Payment Instrument Detection ---

    @Test
    fun `isUnidentified returns true for unseen last-4 digits when no rule matches`() {
        val expense = ExpenseEntity(
            id = 10L,
            amount = 450.0,
            type = ExpenseType.MERCHANT,
            merchantOrRecipient = "Swiggy",
            accountInfo = "Card XX7744",
            rawBody = "Spent Rs.450 on HDFC Card XX7744 at Swiggy",
            sender = "HDFCBK"
        )
        assertTrue(InstrumentResolver.isUnidentified(expense, emptyList()))

        val rule = InstrumentRuleEntity(
            id = 1L,
            bankName = "HDFC",
            cardOrAccountName = "Millennia",
            last4 = "7744"
        )
        assertFalse(InstrumentResolver.isUnidentified(expense, listOf(rule)))
    }

    @Test
    fun `isUnidentified returns false for cash, cash manual, other cash, or self transfers`() {
        val cashExpense = ExpenseEntity(
            id = 11L,
            amount = 100.0,
            type = ExpenseType.MERCHANT,
            merchantOrRecipient = "Tea Stall",
            accountInfo = "Cash"
        )
        val manualCashExpense = cashExpense.copy(id = 12L, accountInfo = "Cash / Manual")
        val otherCashExpense = cashExpense.copy(id = 13L, accountInfo = "Other / Cash")
        val selfExpense = cashExpense.copy(id = 14L, type = ExpenseType.SELF, accountInfo = "A/c XX1111")

        assertFalse(InstrumentResolver.isUnidentified(cashExpense, emptyList()))
        assertFalse(InstrumentResolver.isUnidentified(manualCashExpense, emptyList()))
        assertFalse(InstrumentResolver.isUnidentified(otherCashExpense, emptyList()))
        assertFalse(InstrumentResolver.isUnidentified(selfExpense, emptyList()))
    }

    // --- 3. Recurring Bill Reconciliation ---

    @Test
    fun `reconciling mismatched transaction marks upcoming recurring bill as paid`() {
        val prevMonthBill = ExpenseEntity(
            id = 20L,
            amount = 649.0,
            type = ExpenseType.MERCHANT,
            merchantOrRecipient = "Netflix",
            category = "Entertainment",
            monthKey = "2026-11",
            timestamp = 1762300800000L,
            isRecurring = true
        )
        val mismatchedCurrentTx = ExpenseEntity(
            id = 21L,
            amount = 649.0,
            type = ExpenseType.MERCHANT,
            merchantOrRecipient = "BILLDESK NETFLIX",
            category = "Bills & Utilities",
            monthKey = "2026-12",
            timestamp = 1764892800000L,
            isRecurring = false
        )

        val before = RecurringDetectionEngine.detectRecurringBills(
            allExpenses = listOf(prevMonthBill, mismatchedCurrentTx),
            currentMonthKey = "2026-12"
        )
        assertEquals(1, before.size)
        assertFalse(before.first().isPaidThisMonth)

        // After reconciliation: mark recurring and align merchant name to bill
        val reconciledTx = mismatchedCurrentTx.copy(
            merchantOrRecipient = prevMonthBill.merchantOrRecipient,
            isRecurring = true
        )
        val after = RecurringDetectionEngine.detectRecurringBills(
            allExpenses = listOf(prevMonthBill, reconciledTx),
            currentMonthKey = "2026-12"
        )
        assertEquals(1, after.size)
        assertTrue(after.first().isPaidThisMonth)
        assertEquals(reconciledTx.id, after.first().expenseId)
    }

    @Test
    fun `explicit reconciliation settles only the selected bill across accounts`() {
        val first = ExpenseEntity(
            id = 1L, portableId = "bill-one", amount = 850.25, merchantOrRecipient = "Northstar",
            accountInfo = "HDFC XX1234", monthKey = "2026-11", isRecurring = true
        )
        val second = first.copy(id = 2L, portableId = "bill-two", accountInfo = "ICICI XX9876")
        val payment = second.copy(id = 3L, portableId = "payment", monthKey = "2026-12")
        val automatic = RecurringDetectionEngine.detectRecurringBills(listOf(first, second, payment), "2026-12")
        assertEquals(1L, automatic.single { !it.isPaidThisMonth }.expenseId)

        assertEquals(setOf("Northstar · ••1234", "Northstar · ••9876"), automatic.map { it.displayName }.toSet())

        val reconciled = payment.copy(reconciledBillId = first.portableId)
        val explicit = RecurringDetectionEngine.detectRecurringBills(listOf(first, second, reconciled), "2026-12")
        assertEquals(2L, explicit.single { !it.isPaidThisMonth }.expenseId)
        assertEquals(setOf("Northstar · ••9876 · #2", "Northstar · ••9876 · #3"), explicit.map { it.displayName }.toSet())
        assertEquals(listOf(1L, 3L), explicit.single { it.isPaidThisMonth }.historyIds)
    }

    @Test
    fun `same merchant bills settle by their own amount and instrument`() {
        val first = ExpenseEntity(id = 1, amount = 199.0, merchantOrRecipient = "Example",
            accountInfo = "Card 4821", monthKey = "2026-11", isRecurring = true)
        val second = first.copy(id = 2, amount = 999.0, accountInfo = "Card 1004")
        val payment = second.copy(id = 3, monthKey = "2026-12")
        val result = RecurringDetectionEngine.detectRecurringBills(listOf(first, second, payment), "2026-12")
        assertEquals(1L, result.single { !it.isPaidThisMonth }.expenseId)
    }

    @Test
    fun `extractTransferDestinationToken returns null when no account or VPA token exists`() {
        val token = SmsParser.extractTransferDestinationToken("Paid Rs.100 at Bakery", "Bakery")
        assertNull(token)
    }

    // --- 4. Centralized Spend Predicate & Currency Formatter ---

    @Test
    fun `isCountableSpend excludes self, credit card, excluded, and refund transactions`() {
        val normal = ExpenseEntity(id = 30L, amount = 500.0, type = ExpenseType.MERCHANT, category = "Food & Dining")
        val excluded = normal.copy(id = 31L, isExcluded = true)
        val self = normal.copy(id = 32L, type = ExpenseType.SELF, category = "Self")
        val cc = normal.copy(id = 33L, type = ExpenseType.CREDIT_CARD, category = "Credit Card Bill")
        val refund = normal.copy(id = 34L, isReversal = true, category = "Refund")

        assertTrue(normal.isCountableSpend)
        assertFalse(excluded.isCountableSpend)
        assertFalse(self.isCountableSpend)
        assertFalse(cc.isCountableSpend)
        assertFalse(refund.isCountableSpend)
    }

    @Test
    fun `Formatters formatCurrency formats with expected decimals`() {
        assertEquals("₹1,250.50", com.example.util.Formatters.formatCurrency(1250.5, "₹"))
        assertEquals("₹1,251", com.example.util.Formatters.formatCurrency(1250.6, "₹", decimals = 0))
    }
}
