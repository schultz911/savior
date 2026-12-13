package com.example

import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.performSemanticsAction
import com.example.data.ExpenseEntity
import com.example.ui.components.LedgerFlatEntry
import com.example.ui.components.TransactionCardActions
import com.example.ui.components.ledgerEntries
import com.example.ui.theme.MyApplicationTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class LedgerEntriesTest {
    @get:Rule val compose = createComposeRule()

    @Test fun changingCategoryOnTheSameRowUpdatesRegistrationEligibility() {
        val expense = mutableStateOf(ExpenseEntity(id = 5, amount = 50.0, accountInfo = "Card XX1234"))
        compose.setContent {
            MyApplicationTheme {
                LazyColumn {
                    ledgerEntries(
                        listOf(LedgerFlatEntry.RowItem(1, expense.value, true, true)),
                        "₹", emptyList(), null, null, null, {}, {},
                        TransactionCardActions(onAddInstrument = {})
                    )
                }
            }
        }
        compose.onNodeWithTag("expense_card_5").performSemanticsAction(SemanticsActions.OnClick)
        compose.onNodeWithTag("detail_register_instrument", useUnmergedTree = true).assertExists()
        compose.runOnIdle { expense.value = expense.value.copy(category = "Self") }
        compose.onNodeWithTag("detail_register_instrument", useUnmergedTree = true).assertDoesNotExist()
        compose.runOnIdle { expense.value = expense.value.copy(category = "Shopping") }
        compose.onNodeWithTag("detail_register_instrument", useUnmergedTree = true).assertExists()
    }
}
