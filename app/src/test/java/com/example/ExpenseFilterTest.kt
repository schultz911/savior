package com.example

import com.example.data.ExpenseEntity
import com.example.data.ExpenseType
import com.example.ui.ExpenseFilter
import org.junit.Assert.assertEquals
import org.junit.Test

class ExpenseFilterTest {
    @Test fun merchantRowsIncludeExclusionsAndRefundsButRespectSpecialCategories() {
        val purchase = ExpenseEntity(amount = 12.50)
        fun check(row: ExpenseEntity, expected: ExpenseFilter) {
            assertEquals(listOf(ExpenseFilter.ALL, expected), ExpenseFilter.entries.filter { it.matches(row) })
        }
        check(purchase, ExpenseFilter.SPENDS)
        check(purchase.copy(isExcluded = true), ExpenseFilter.SPENDS)
        check(purchase.copy(category = "Refund"), ExpenseFilter.SPENDS)
        check(purchase.copy(type = ExpenseType.P2P), ExpenseFilter.TRANSFERS)
        check(purchase.copy(type = ExpenseType.SELF), ExpenseFilter.SELF)
        check(purchase.copy(type = ExpenseType.CREDIT_CARD), ExpenseFilter.CREDIT_CARDS)
        check(purchase.copy(category = " self "), ExpenseFilter.SELF)
        check(purchase.copy(type = ExpenseType.P2P, category = " credit card BILL "), ExpenseFilter.CREDIT_CARDS)
    }
}
