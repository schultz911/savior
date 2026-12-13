package com.example

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.data.ExpenseEntity
import com.example.ui.components.CalendarAnalyticsTab
import com.example.ui.components.CategoryPills
import com.example.ui.components.SavioModalBottomSheet
import com.example.ui.components.ScanInboxButton
import com.example.ui.theme.GlassCardBg
import com.example.ui.theme.MyApplicationTheme
import com.example.ui.theme.SavioSheetShape
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class LedgerInteractionsTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun partialUndoDropsMissingCredit() = kotlinx.coroutines.runBlocking {
        val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        val db = androidx.room.Room.inMemoryDatabaseBuilder(context, com.example.data.AppDatabase::class.java).build()
        try {
            val dao = db.expenseDao()
            val repo = com.example.data.ExpenseRepository(context, dao, com.example.data.ExpensePreferences(context))
            val purchase = ExpenseEntity(amount = 800.0, refundedAmount = 175.0)
            val credit = ExpenseEntity(amount = 150.0, isReversal = true, isExcluded = true,
                refundPurchaseId = purchase.portableId)
            val ids = dao.insertExpenses(listOf(purchase, credit))
            val removed = repo.deleteExpenses(ids)
            dao.insertExpense(ExpenseEntity(id = ids.last(), amount = 99.0))
            assertEquals(1, repo.insertExpenses(removed))
            assertEquals(25.0, dao.getExpenseById(ids.first())!!.refundedAmount, 0.0)
        } finally { db.close() }
    }

    @Test
    fun blockedBatchIdentifiesRefundAndUndoCountsOnlyInsertedRows() = kotlinx.coroutines.runBlocking {
        val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        val db = androidx.room.Room.inMemoryDatabaseBuilder(context, com.example.data.AppDatabase::class.java).build()
        try {
            val dao = db.expenseDao()
            val repository = com.example.data.ExpenseRepository(context, dao, com.example.data.ExpensePreferences(context))
            val purchase = ExpenseEntity(amount = 800.0, merchantOrRecipient = "Metro")
            val refund = ExpenseEntity(amount = 150.0, merchantOrRecipient = "Metro", category = "Refund", isExcluded = true)
            val ids = dao.insertExpenses(listOf(purchase, refund))
            val failure = runCatching { repository.deleteExpenses(ids) }.exceptionOrNull()
            assertEquals(ids.last(), (failure as com.example.data.ExpenseRepository.RefundPurchaseRequired).refund.id)
            assertEquals(2, repository.getExpensesByIds(ids).size)
            val removed = repository.deleteExpenses(listOf(ids.first()))
            assertEquals(1, repository.insertExpenses(removed + refund.copy(id = ids.last())))
            assertEquals(0, repository.insertExpenses(removed))
        } finally {
            db.close()
        }
    }

    @Test
    fun alertDatesUseLocalDayBoundaries() {
        val midnight = java.util.Calendar.getInstance().apply {
            clear()
            set(2026, java.util.Calendar.DECEMBER, 13)
        }.timeInMillis
        assertEquals("", com.example.service.SpendAlertManager.datePrefix(midnight, midnight + 1000))
        assertEquals(com.example.util.Formatters.formatDate(midnight - 1, "yMMMd") + " · ",
            com.example.service.SpendAlertManager.datePrefix(midnight - 1, midnight))
    }

    @Test
    fun monthDeletionRequiresAnUnchangedPreview() = kotlinx.coroutines.runBlocking {
        val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        val db = androidx.room.Room.inMemoryDatabaseBuilder(context, com.example.data.AppDatabase::class.java).build()
        try {
            val dao = db.expenseDao()
            val repository = com.example.data.ExpenseRepository(context, dao, com.example.data.ExpensePreferences(context))
            val first = ExpenseEntity(amount = 100.50, merchantOrRecipient = "Preview")
            val id = dao.insertExpense(first)
            val preview = repository.previewMonthRemoval(first.monthKey)
            dao.insertExpense(ExpenseEntity(amount = 500.0, merchantOrRecipient = "Later",
                timestamp = first.timestamp + 60000, monthKey = first.monthKey))
            val failure = runCatching { repository.deleteExpenses(listOf(id), expectedMonth = preview) }.exceptionOrNull()
            org.junit.Assert.assertTrue(failure is com.example.data.ExpenseRepository.MonthChanged)
            val updated = repository.previewMonthRemoval(first.monthKey)
            assertEquals(2, updated.rows.size)
            assertEquals(1, updated.future)
            assertEquals(2, repository.deleteExpenses(updated.rows.map { it.id }, expectedMonth = updated).size)
            assertEquals(0, repository.previewMonthRemoval(first.monthKey).rows.size)
        } finally {
            db.close()
        }
    }

    @Test
    fun pendingAmountLeavesFutureStatusAndMerchantVisible() {
        val charge = ExpenseEntity(amount = 0.0, sourceAmount = 24598.99, sourceCurrency = "USD",
            merchantOrRecipient = "Northstar Market East 9847", timestamp = System.currentTimeMillis() + 86400000)
        composeRule.setContent {
            MyApplicationTheme {
                com.example.ui.components.TransactionItemCard(charge, modifier = Modifier.width(350.dp))
            }
        }
        composeRule.onNodeWithText("Future dated", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithText(charge.merchantOrRecipient, useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithText("Conversion pending", substring = true, useUnmergedTree = true).assertIsDisplayed()
    }

    @Test
    fun rescanIsRequestedBeforeFingerLifts() {
        val rescan = mutableStateOf(0)
        var scans = 0
        composeRule.setContent {
            MyApplicationTheme {
                ScanInboxButton(false, { scans++ }, { rescan.value++ })
            }
        }

        val button = composeRule.onNodeWithTag("sync_inbox_button")
        button.performTouchInput { down(center) }
        try {
            composeRule.waitUntil(8_000) { rescan.value == 1 }
        } finally {
            button.performTouchInput { up() }
        }
        composeRule.runOnIdle {
            assertEquals(1, rescan.value)
            assertEquals(0, scans)
        }
    }

    @Test
    fun sheetIgnoresShortFlickButDismissesAfterLongDrag() {
        val visible = mutableStateOf(true)
        composeRule.setContent {
            MyApplicationTheme {
                if (visible.value) {
                    SavioModalBottomSheet(
                        onDismissRequest = { visible.value = false },
                        shape = SavioSheetShape,
                        containerColor = GlassCardBg,
                        tonalElevation = 0.dp
                    ) {
                        Box(Modifier.fillMaxWidth().fillMaxHeight(0.8f).testTag("swipe_sheet"))
                    }
                }
            }
        }

        val sheet = composeRule.onNodeWithTag("swipe_sheet")
        sheet.assertIsDisplayed()
        sheet.performTouchInput {
            swipe(Offset(centerX, height * 0.05f), Offset(centerX, height * 0.23f), durationMillis = 70)
        }
        sheet.assertIsDisplayed()
        sheet.performTouchInput {
            swipe(Offset(centerX, height * 0.05f), Offset(centerX, height * 0.41f), durationMillis = 600)
        }
        sheet.assertDoesNotExist()
    }

    @Test
    fun sharedCategoryPillsSelectExistingAndStandardCategories() {
        val selected = mutableStateOf("Family")
        composeRule.setContent {
            MyApplicationTheme {
                Box(Modifier.width(190.dp)) {
                    CategoryPills(listOf("Family", "Groceries", "Entertainment"), selected.value) {
                        selected.value = it
                    }
                }
            }
        }
        val first = composeRule.onNodeWithTag("choose_cat_Family").assertIsSelected().fetchSemanticsNode().boundsInRoot
        val next = composeRule.onNodeWithTag("choose_cat_Groceries").fetchSemanticsNode().boundsInRoot
        val wrapped = composeRule.onNodeWithTag("choose_cat_Entertainment").fetchSemanticsNode().boundsInRoot
        val gap = with(composeRule.density) { 8.dp.toPx() }
        assertEquals(gap, next.left - first.right, 1f)
        assertEquals(gap, wrapped.top - first.bottom, 1f)
        composeRule.onNodeWithTag("choose_cat_Groceries").performClick().assertIsSelected()
    }

    @Test
    fun analyticsHidesBlacklistedRowsAndRestoresThemAfterUnblacklisting() {
        val isBlacklisted = mutableStateOf(false)
        val expenses = listOf(
            ExpenseEntity(id = 1L, amount = 40.0, merchantOrRecipient = "Hidden", monthKey = "2026-12"),
            ExpenseEntity(id = 2L, amount = 30.0, merchantOrRecipient = "Visible", monthKey = "2026-12")
        )
        var displayed = emptySet<Long>()
        composeRule.setContent {
            val hide = isBlacklisted.value
            MyApplicationTheme {
                CalendarAnalyticsTab(
                    currency = "₹",
                    monthlySalary = 0.0,
                    selectedMonthKey = "2026-12",
                    currentMonthExpenses = expenses,
                    onSelectMonth = {},
                    isBlacklistedMerchant = { hide && it == "Hidden" },
                    onDisplayedExpensesChanged = { displayed = it }
                )
            }
        }
        val list = composeRule.onNodeWithTag("analytics_tab")
        list.performScrollToNode(hasTestTag("expense_card_1"))
        composeRule.onNodeWithTag("expense_card_1").assertIsDisplayed()

        composeRule.runOnIdle { isBlacklisted.value = true }
        list.performScrollToNode(hasTestTag("expense_card_2"))
        composeRule.onNodeWithTag("expense_card_1").assertDoesNotExist()
        composeRule.runOnIdle { assertEquals(setOf(2L), displayed) }

        composeRule.runOnIdle { isBlacklisted.value = false }
        list.performScrollToNode(hasTestTag("expense_card_1"))
        composeRule.onNodeWithTag("expense_card_1").assertIsDisplayed()
    }
}
