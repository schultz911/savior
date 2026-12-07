package com.example

import com.example.data.ExpenseEntity
import com.example.data.ExchangeRates
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.assertFalse
import org.junit.Test

class ExchangeRateTest {
    @Test fun aMissingRateIsPendingAndLaterConversionUsesOriginalMoney() {
        val source = ExpenseEntity(amount = 20.0, refundedAmount = 5.0, currency = "$")
        val pending = ExchangeRates.project(source, "₹", null)
        assertTrue(pending.isConversionPending)
        assertEquals(0.0, pending.amount, 0.0)
        val rupees = ExchangeRates.project(pending, "₹", 85.0)
        assertEquals(1700.0, rupees.amount, 0.0)
        assertEquals(425.0, rupees.refundedAmount, 0.0)
        val euros = ExchangeRates.project(rupees, "€", 0.9)
        assertEquals(18.0, euros.amount, 0.0)
        assertEquals(4.5, euros.refundedAmount, 0.0)
    }

    @Test fun subtotalUsesOnlyResolvedAmountsInTheSelectedCurrency() {
        val rupees = ExpenseEntity(amount = 1000.0, currency = "₹")
        val dollars = ExpenseEntity(amount = 12.0, currency = "$")
        val pending = ExchangeRates.project(rupees, "$", null)
        val rows = listOf(rupees, pending, dollars)
        assertFalse(rupees.hasDisplayAmount("$"))
        assertFalse(pending.hasDisplayAmount("$"))
        assertEquals(listOf(dollars), rows.filter { it.hasDisplayAmount("$") })
    }

    @Test fun currencyLabelsResolveToPublicRateCodes() {
        assertEquals("CAD", ExchangeRates.code("CA$"))
        assertEquals("INR", ExchangeRates.code("₹"))
    }
}
