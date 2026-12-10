package com.example

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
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
            swipe(Offset(centerX, height * 0.05f), Offset(centerX, height * 0.27f), durationMillis = 70)
        }
        sheet.assertIsDisplayed()
        sheet.performTouchInput {
            swipe(Offset(centerX, height * 0.05f), Offset(centerX, height * 0.57f), durationMillis = 600)
        }
        sheet.assertDoesNotExist()
    }

    @Test
    fun sharedCategoryPillsSelectExistingAndStandardCategories() {
        val selected = mutableStateOf("Family")
        composeRule.setContent {
            MyApplicationTheme {
                CategoryPills(listOf("Family", "Groceries"), selected.value) { selected.value = it }
            }
        }
        composeRule.onNodeWithTag("choose_cat_Family").assertIsSelected()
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
                    savingsGoal = 0.0,
                    selectedMonthKey = "2026-12",
                    last12Months = emptyList(),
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
