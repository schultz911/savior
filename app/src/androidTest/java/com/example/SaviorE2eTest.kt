package com.example

import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.unit.dp

import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.click
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.assertContentDescriptionContains
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.data.ExpenseEntity
import com.example.sms.SmsParser
import com.example.data.ExpenseType
import com.example.data.InstrumentRuleEntity
import com.example.data.MerchantRuleEntity
import com.example.engine.PredictedRecurringBill
import com.example.ui.SavioScreenTab
import com.example.ui.components.AssignCategoryDialog
import com.example.ui.components.BiometricLockOverlay
import com.example.ui.components.CalendarAnalyticsTab
import com.example.ui.components.CategoryWiseBarGraph
import com.example.ui.components.DailyBurnDownChart
import com.example.ui.components.DuplicateSpendResolutionSheet
import com.example.ui.components.InstrumentEditorSheet
import com.example.ui.components.InstrumentLiquidityCard
import com.example.ui.components.ManualAddExpenseDialog
import com.example.ui.components.ManualSmsSheet
import com.example.ui.components.SavioDeleteConfirmation
import com.example.ui.components.MerchantDetailSheet
import com.example.ui.components.RecurringCommitmentsSheet
import com.example.ui.components.RefundSettlementDialog
import com.example.ui.components.SavioFloatingBottomBar
import com.example.ui.components.SavioSplashOverlay
import com.example.ui.components.SettingsScreen
import com.example.ui.components.SpendBreakupPieChartCard
import com.example.ui.components.TestSmsBottomSheet
import com.example.ui.components.TransactionCardActions
import com.example.ui.components.TransactionItemCard
import com.example.ui.components.TwelveMonthStackedBarGraph
import com.example.ui.components.UnknownTransferSheet
import com.example.ui.components.groupExpensesByDate
import com.example.ui.models.DailyBurnDownData
import com.example.ui.models.DaySpendPoint
import com.example.ui.models.InstrumentSpendSummary
import com.example.ui.models.InstrumentType
import com.example.ui.models.MonthAnalytics
import com.example.ui.theme.MyApplicationTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SaviorE2eTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun assertSheetAnchored(tag: String) {
        composeRule.onNodeWithTag(tag).assertIsDisplayed()
        // Material applies its slide offset inside the caller's modifier. Inspect the
        // painted dialog instead of the unshifted bounds of that modifier.
        val dialog = composeRule.onNode(isDialog()).captureToImage().toPixelMap()
        val inset = with(composeRule.density) { 10.dp.roundToPx() }
        val surface = dialog[inset, dialog.height - 10 * inset]
        val gap = (dialog.height - 1 downTo 0).takeWhile { dialog[inset, it] != surface }.count()
        assertEquals("$tag bottom gap in pixels", 0, gap)
    }

    @Test
    fun parseSmsPicker_searchesLongListAndPreservesDraftOnCancelAndSelection() {
        val options = (1..20).map { "Debit card $it" } + "Travel card 4821"
        val draft = "[Instrument] spent ₹125 at Blue Cafe."
        var parseCalls = 0
        var reviewedAccount = ""
        composeRule.setContent {
            MyApplicationTheme {
                ManualSmsSheet(
                    currency = "₹",
                    instruments = options,
                    parse = {
                        parseCalls++
                        if (it.startsWith("Rs.")) SmsParser.parse(it) else null
                    },
                    onDismiss = {},
                    onReview = { reviewedAccount = it.accountInfo }
                )
            }
        }

        val message = composeRule.onNodeWithText("SMS message")
        val review = composeRule.onNodeWithText("Review transaction")
        review.assertIsDisplayed().performSemanticsAction(SemanticsActions.OnClick)
        composeRule.onNodeWithText("Replace [Amount] and [Merchant] with the transaction details.").assertIsDisplayed()
        message.performTextReplacement("")
        review.assertIsDisplayed().performSemanticsAction(SemanticsActions.OnClick)
        val blankCorrection = "Paste a bank SMS or fill in the template."
        composeRule.onNode(hasText("SMS message") and
            SemanticsMatcher.expectValue(SemanticsProperties.Error, blankCorrection)
        ).assertExists()
        composeRule.runOnIdle { assertEquals(0, parseCalls) }
        val invalidDateDraft = "Rs.250.00 debited at Audit Market on 31/11/2026 at 21:30."
        message.performTextReplacement(invalidDateDraft)
        review.assertIsDisplayed().performSemanticsAction(SemanticsActions.OnClick)
        composeRule.onNodeWithText("Enter a valid transaction date.").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText(invalidDateDraft).assertExists()
        composeRule.runOnIdle { assertEquals(0, parseCalls) }

        message.performTextReplacement(draft)
        composeRule.onNodeWithText(blankCorrection).assertDoesNotExist()
        composeRule.onNodeWithText("Enter a valid transaction date.").assertDoesNotExist()
        composeRule.onNodeWithText("Choose instrument").performClick()
        composeRule.onNodeWithText("21 instruments · Scroll to browse").assertIsDisplayed()
        composeRule.onNodeWithText("Search instruments").performTextInput("missing")
        composeRule.onNodeWithText("No instruments match “missing”").assertIsDisplayed()
        composeRule.onNodeWithText("Clear search").performClick()
        composeRule.onNodeWithText("21 instruments · Scroll to browse").assertIsDisplayed()
        composeRule.onNodeWithText("Cancel").performClick()
        composeRule.onNodeWithText(draft).assertExists()

        val search = composeRule.onNodeWithText("Search instruments")
        composeRule.waitUntil(5_000L) { !search.isDisplayed() }
        composeRule.onNodeWithText("Choose instrument").assertIsDisplayed()
            .performSemanticsAction(SemanticsActions.OnClick)
        composeRule.waitUntil(5_000L) { search.isDisplayed() }
        search.performTextInput("4821")
        composeRule.onNodeWithText("Travel card 4821").performClick()
        composeRule.onNodeWithText("Instrument: Travel card 4821").assertExists()
        val selectedDraft = "Travel card 4821 spent ₹125 at Blue Cafe."
        composeRule.onNodeWithText(selectedDraft).assertExists()

        val correction = "No spending transaction found. Check the message and try again."
        val parseError = SemanticsMatcher.expectValue(SemanticsProperties.Error, correction)
        composeRule.onNodeWithText("Review transaction").assertIsDisplayed().performClick()
        composeRule.onNode(hasText("SMS message") and parseError).assertExists()
        composeRule.onNode(hasText(correction) and
            SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite)
        ).assertExists()
        composeRule.onNodeWithText(selectedDraft).assertExists()
        val pasted = "Rs.250.00 debited from HDFC Card XX9847 at AUDIT MARKET."
        composeRule.onNodeWithText("SMS message").performTextReplacement(pasted)
        composeRule.onNode(parseError).assertDoesNotExist()
        composeRule.onNodeWithText("Review transaction").assertIsDisplayed().performClick()
        composeRule.runOnIdle { assertEquals("Travel card 4821", reviewedAccount) }
        composeRule.onNodeWithText("Instrument: Travel card 4821").performScrollTo().performClick()
        composeRule.onNodeWithText("Use instrument from SMS").performClick()
        composeRule.onNodeWithText("Choose instrument").assertIsDisplayed()
        composeRule.onNodeWithText(pasted).assertExists()
        composeRule.onNodeWithText("Review transaction").assertIsDisplayed().performClick()
        composeRule.runOnIdle { assertTrue(reviewedAccount.endsWith("9847")) }
    }

    @Test
    fun savioDeleteConfirmation_keepsCancelAndConfirmSeparate() {
        var cancelled = 0
        var confirmed = 0
        composeRule.setContent {
            MyApplicationTheme(darkTheme = true) {
                SavioDeleteConfirmation(
                    title = "Delete 2 Transactions?",
                    message = "Remove the selected transactions from your ledger.",
                    onDismiss = { cancelled++ },
                    onConfirm = { confirmed++ }
                )
            }
        }

        composeRule.onNodeWithText("Delete 2 Transactions?").assertIsDisplayed()
        composeRule.onNodeWithText("Cancel").performClick()
        assertEquals(1, cancelled)
        assertEquals(0, confirmed)
        composeRule.onNodeWithText("Delete").performClick()
        assertEquals(1, confirmed)
    }

    @Test
    fun transactionSelectionRedrawsWithoutScrollingInBothThemes() {
        val selected = androidx.compose.runtime.mutableStateMapOf<Long, Unit>()
        val selecting = androidx.compose.runtime.mutableStateOf(false)
        val dark = androidx.compose.runtime.mutableStateOf(false)
        val expense = ExpenseEntity(id = 98765L, amount = 620.0, merchantOrRecipient = "Blinkit")
        var lazyItemCreations = 0
        fun toggle() {
            if (selected.remove(expense.id) == null) selected[expense.id] = Unit
        }
        composeRule.setContent {
            MyApplicationTheme(darkTheme = dark.value) {
                androidx.compose.foundation.lazy.LazyColumn {
                    item(key = expense.id) {
                        androidx.compose.runtime.remember { lazyItemCreations++ }
                        com.example.ui.components.SelectableLedgerRow(selecting, selected, expense.id) { mode, checked ->
                            com.example.ui.components.LedgerGroupedRow(
                                isFirstInGroup = true,
                                isLastInGroup = true,
                                isSelected = checked
                            ) {
                                TransactionItemCard(
                                    expense = expense,
                                    currency = "₹",
                                    isSelectionMode = mode,
                                    isSelected = checked,
                                    onToggleSelect = ::toggle,
                                    onEnterSelectionMode = {
                                        selecting.value = true
                                        selected[expense.id] = Unit
                                    },
                                    inGroupedSheet = true
                                )
                            }
                        }
                    }
                }
            }
        }
        val card = composeRule.onNodeWithTag("expense_card_98765")
        val checkbox = composeRule.onNode(androidx.compose.ui.test.SemanticsMatcher.keyIsDefined(
            androidx.compose.ui.semantics.SemanticsProperties.ToggleableState
        ))
        repeat(2) {
            checkbox.assertDoesNotExist()
            val footer = composeRule.onNodeWithTag("expense_footer_98765", useUnmergedTree = true)
            val normalHeight = footer.fetchSemanticsNode().size.height
            val initial = card.captureToImage().toPixelMap()
            card.performTouchInput { longClick() }
            checkbox.assertIsOn().assert(hasContentDescription("Blinkit", substring = true))
            assertEquals(normalHeight, footer.fetchSemanticsNode().size.height)
            val active = card.captureToImage().toPixelMap()
            assertTrue(initial[initial.width / 2, 5] != active[active.width / 2, 5])

            checkbox.performTouchInput { click() }
            checkbox.assertIsOff()
            val restored = card.captureToImage().toPixelMap()
            assertEquals(initial[initial.width / 2, 5], restored[restored.width / 2, 5])

            checkbox.performTouchInput { click() }
            checkbox.assertIsOn()
            composeRule.runOnIdle {
                selected.clear()
                selecting.value = false
                dark.value = true
            }
        }
        composeRule.runOnIdle { assertEquals(1, lazyItemCreations) }
    }

    @Test
    fun renamingVisibleTransactionRedrawsWithoutClosingDetailsOrScrolling() {
        val initial = ExpenseEntity(id = 98765L, amount = 620.0, merchantOrRecipient = "Blinkit")
        val expense = androidx.compose.runtime.mutableStateOf(initial)
        val dark = androidx.compose.runtime.mutableStateOf(false)
        var lazyItemCreations = 0
        composeRule.setContent {
            MyApplicationTheme(darkTheme = dark.value) {
                androidx.compose.foundation.lazy.LazyColumn {
                    item(key = initial.id) {
                        androidx.compose.runtime.remember { lazyItemCreations++ }
                        com.example.ui.components.LedgerGroupedRow(isFirstInGroup = true, isLastInGroup = true) {
                            TransactionItemCard(
                                expense = expense.value,
                                currency = "₹",
                                actions = TransactionCardActions(onEditMerchant = { id, name ->
                                    check(id == initial.id)
                                    expense.value = expense.value.copy(merchantOrRecipient = name)
                                }),
                                inGroupedSheet = true
                            )
                        }
                    }
                }
            }
        }
        val card = composeRule.onNodeWithTag("expense_card_98765")
        listOf("Local Grocer", "Corner Store").forEachIndexed { index, name ->
            composeRule.runOnIdle { dark.value = index == 1 }
            val previous = expense.value.merchantOrRecipient
            val before = card.captureToImage().toPixelMap()
            card.performClick()
            composeRule.waitUntil(timeoutMillis = 5_000L) {
                composeRule.onAllNodesWithTag("detail_rename_merchant").fetchSemanticsNodes().isNotEmpty()
            }
            val rename = composeRule.onNodeWithTag("detail_rename_merchant")
            rename.performScrollTo().performClick()
            val merchantName = composeRule.onNodeWithText("Merchant name")
            merchantName.performTextReplacement(" ")
            composeRule.onNodeWithText("Save").performClick()
            composeRule.onNodeWithText("Enter a merchant name.").assertIsDisplayed()
            composeRule.runOnIdle { assertEquals(previous, expense.value.merchantOrRecipient) }

            merchantName.performTextReplacement(name)
            composeRule.onNodeWithText("Enter a merchant name.").assertDoesNotExist()
            composeRule.onNodeWithText("Save").performClick()
            rename.assertExists()

            composeRule.onNodeWithContentDescription("Close").performScrollTo().performClick()
            composeRule.onNodeWithText(previous).assertDoesNotExist()
            composeRule.onNodeWithText(name).assertIsDisplayed()
            val after = card.captureToImage().toPixelMap()
            assertEquals(before.width, after.width)
            assertEquals(before.height, after.height)
            assertTrue((0 until before.height).any { y ->
                (0 until before.width).any { x -> before[x, y] != after[x, y] }
            })
        }
        composeRule.runOnIdle { assertEquals(1, lazyItemCreations) }
    }

    @Test
    fun transactionSwipesSettleAfterTheTransactionUpdatesWithoutScrolling() {
        val original = ExpenseEntity(id = 43210L, amount = 620.0, merchantOrRecipient = "Blinkit")
        val expense = androidx.compose.runtime.mutableStateOf(original)
        val dark = androidx.compose.runtime.mutableStateOf(false)
        var recurringUpdates = 0
        var exclusionUpdates = 0
        composeRule.setContent {
            MyApplicationTheme(darkTheme = dark.value) {
                androidx.compose.foundation.lazy.LazyColumn {
                    item(key = original.id) {
                        TransactionItemCard(
                            expense = expense.value,
                            currency = "₹",
                            actions = TransactionCardActions(
                                onToggleRecurring = { id, recurring ->
                                    check(id == original.id)
                                    recurringUpdates++
                                    expense.value = expense.value.copy(isRecurring = recurring)
                                },
                                onToggleExclude = { id, excluded ->
                                    check(id == original.id)
                                    exclusionUpdates++
                                    expense.value = expense.value.copy(isExcluded = excluded)
                                }
                            )
                        )
                    }
                }
            }
        }
        val card = composeRule.onNodeWithTag("expense_card_43210")
        repeat(2) { theme ->
            composeRule.runOnIdle { dark.value = theme == 1 }
            val initial = card.captureToImage().toPixelMap()
            card.performTouchInput { swipeRight() }
            composeRule.runOnIdle { assertTrue(expense.value.isRecurring) }
            composeRule.onNodeWithText("Unmark recurring").assertDoesNotExist()
            card.performTouchInput { swipeRight() }
            composeRule.runOnIdle { assertFalse(expense.value.isRecurring) }

            card.performTouchInput { swipeLeft() }
            composeRule.runOnIdle { assertTrue(expense.value.isExcluded) }
            composeRule.onNodeWithText("Include in Spend").assertDoesNotExist()
            card.performTouchInput { swipeLeft() }
            composeRule.runOnIdle {
                assertFalse(expense.value.isExcluded)
                assertEquals((theme + 1) * 2, recurringUpdates)
                assertEquals((theme + 1) * 2, exclusionUpdates)
            }
            val settled = card.captureToImage().toPixelMap()
            assertEquals(initial.width, settled.width)
            assertEquals(initial.height, settled.height)
            // The center and both exposed edges must be back in their original positions.
            for (x in listOf(initial.width / 8, initial.width / 2, initial.width * 7 / 8)) {
                for (y in 0 until initial.height) assertEquals(initial[x, y], settled[x, y])
            }
        }
    }

    @Test
    fun transactionFooter_reflowsLongMetadataAndShowsBillAsStatus() {
        val expense = ExpenseEntity(
            id = 43211L,
            amount = 900.00,
            merchantOrRecipient = "Sample Internet Plan",
            accountInfo = "International Household Commercial Visa A/c XX4823",
            category = "Household groceries and supplies division East Terminal",
            isRecurring = true
        )
        var recurringUpdates = 0
        composeRule.setContent {
            MyApplicationTheme {
                androidx.compose.foundation.layout.Box(Modifier.width(358.dp)) {
                    TransactionItemCard(
                        expense = expense,
                        currency = "₹",
                        actions = TransactionCardActions(onToggleRecurring = { _, _ -> recurringUpdates++ })
                    )
                }
            }
        }

        composeRule.onNodeWithText(expense.accountInfo, useUnmergedTree = true)
            .assertIsDisplayed()
            .assertWidthIsAtLeast(100.dp)
        composeRule.onNodeWithText(expense.category, useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithText("Bill", useUnmergedTree = true)
            .assert(!hasClickAction())
            .performTouchInput { click() }
        composeRule.runOnIdle { assertEquals(0, recurringUpdates) }
    }

    @Test
    fun duplicateSpendResolutionSheet_keepsSelectedAndDeletesOthers() {
        val tx1 = ExpenseEntity(
            id = 101L,
            amount = 499.0,
            merchantOrRecipient = "Swiggy",
            accountInfo = "Card XX4821",
            category = "Food & Dining",
            rawBody = "Spent Rs.499 on Card XX4821 at Swiggy"
        )
        val tx2 = tx1.copy(
            id = 102L,
            amount = 505.0,
            merchantOrRecipient = "Swiggy Instamart",
            rawBody = "Bank transaction alert. ".repeat(30) + "Reference East 638007."
        )

        var keptId = -1L
        var deletedIds = emptyList<Long>()

        composeRule.setContent {
            MyApplicationTheme {
                DuplicateSpendResolutionSheet(
                    duplicates = listOf(tx1, tx2),
                    currency = "₹",
                    onKeepSelected = { keep, del ->
                        keptId = keep
                        deletedIds = del
                    },
                    onKeepAll = {},
                    onDismiss = {}
                )
            }
        }

        composeRule.onNodeWithTag("duplicate_spend_resolution_sheet").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Swiggy Instamart", substring = true).performScrollTo().performClick()
        composeRule.onNodeWithText("Show full SMS").performScrollTo().performClick()
        composeRule.onNodeWithText("Show less").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Show less").performClick()
        val review = composeRule.onNodeWithText("Review deletion")
        review.assertIsDisplayed().performSemanticsAction(SemanticsActions.OnClick)
        composeRule.onNodeWithText("Delete possible duplicates?").assertIsDisplayed()
        composeRule.onNodeWithText("Keep Swiggy Instamart", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("This will delete 1 other transaction.", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("Cancel").performClick()
        composeRule.runOnIdle { assertTrue(deletedIds.isEmpty()) }

        review.assertIsDisplayed().performSemanticsAction(SemanticsActions.OnClick)
        composeRule.onNodeWithText("Delete duplicates").performClick()

        assertEquals(102L, keptId)
        assertEquals(listOf(101L), deletedIds)
    }

    @Test
    fun unknownTransferSheet_marksAsSelfWithExtractedDirectionalRule() {
        val transfer = ExpenseEntity(
            id = 201L,
            amount = 2500.0,
            type = ExpenseType.P2P,
            merchantOrRecipient = "Unknown",
            category = "Transfers",
            accountInfo = "A/c XX1111",
            rawBody = "Rs.2500.00 debited from A/c XX1111 and credited to A/c XX9999 via IMPS."
        )

        var resolvedSelf = false
        var resolvedName = ""
        var resolvedPattern = ""
        var resolvedSaveRule = false

        composeRule.setContent {
            MyApplicationTheme {
                UnknownTransferSheet(
                    expense = transfer,
                    currency = "₹",
                    onResolve = { isSelf, name, pattern, saveRule, _ ->
                        resolvedSelf = isSelf
                        resolvedName = name
                        resolvedPattern = pattern
                        resolvedSaveRule = saveRule
                    },
                    onDismiss = {}
                )
            }
        }

        composeRule.onNodeWithTag("unknown_transfer_sheet").assertIsDisplayed()
        composeRule.onNodeWithText("Save recipient").assertIsDisplayed().performClick()
        val recipientCorrection = "Enter a recipient name."
        composeRule.onNode(hasText("Recipient name") and
            SemanticsMatcher.expectValue(SemanticsProperties.Error, recipientCorrection)
        ).assertExists()
        composeRule.onNodeWithText(recipientCorrection).assertIsDisplayed()
        composeRule.runOnIdle { assertEquals("", resolvedName) }
        composeRule.onNodeWithText("Mark as Self").performClick()
        composeRule.onNodeWithTag("transfer_rule_token").performTextReplacement("abc")
        composeRule.onNodeWithText("Save as self transfer").assertIsDisplayed().performClick()
        composeRule.onNodeWithText("Enter at least 4 characters to save a rule").performScrollTo().assertIsDisplayed()
        assertEquals("", resolvedPattern)
        composeRule.onNodeWithTag("transfer_rule_token").performTextReplacement("to A/c XX9999")
        composeRule.onNodeWithText("Save as self transfer").assertIsDisplayed().performClick()

        composeRule.waitUntil(5_000L) { composeRule.runOnIdle { resolvedPattern.isNotEmpty() } }
        assertTrue(resolvedSelf)
        assertEquals("Self Transfer", resolvedName)
        assertEquals("to A/c XX9999", resolvedPattern)
        assertTrue(resolvedSaveRule)
    }

    @Test
    fun recurringCommitmentsSheet_reconcilesUpcomingBillWithMismatchedTx() {
        val bill = PredictedRecurringBill(
            id = "upcoming_1",
            merchant = "Netflix",
            expectedAmount = 649.0,
            currency = "₹",
            category = "Entertainment",
            typicalDayOfMonth = 31,
            isPaidThisMonth = false,
            lastPaidTimestamp = 1762300800000L,
            expenseId = 1L
        )
        val unmatchedTx = ExpenseEntity(
            id = 301L,
            amount = 150.15,
            type = ExpenseType.MERCHANT,
            merchantOrRecipient = "BILLDESK NETFLIX",
            category = "Bills & Utilities",
            isRecurring = false
        )

        var reconciledMerchant = ""
        var reconciledTxId = -1L
        var savedAlias = false

        composeRule.setContent {
            MyApplicationTheme {
                RecurringCommitmentsSheet(
                    bills = listOf(bill, bill.copy(id = "settled_2", merchant = "Broadband",
                        expectedAmount = 800.25, isPaidThisMonth = true, expenseId = 2L)),
                    currency = "₹",
                    selectedMonthKey = "2026-02",
                    dayMillis = java.util.Calendar.getInstance().apply { set(2026, java.util.Calendar.MARCH, 1) }.timeInMillis,
                    currentMonthExpenses = listOf(unmatchedTx),
                    onReconcileBill = { b, tx, saveRule, _ ->
                        reconciledMerchant = b.merchant
                        reconciledTxId = tx.id
                        savedAlias = saveRule
                    },
                    onDismiss = {}
                )
            }
        }

        composeRule.onNodeWithTag("recurring_commitments_sheet").assertIsDisplayed()
        composeRule.onNodeWithText("Total tracked").assertIsDisplayed()
        composeRule.onNodeWithText("₹1,449.25").assertIsDisplayed()
        composeRule.onNodeWithText("February 2026").assertIsDisplayed()
        val februaryEnd = java.util.Calendar.getInstance().apply { set(2026, 1, 28) }
        val dueDate = com.example.util.Formatters.formatDate(februaryEnd.timeInMillis, "MMMd")
        composeRule.onNodeWithText("Unconfirmed · $dueDate").assertExists()
        composeRule.onNodeWithText("Reconcile").performClick()
        composeRule.waitUntil(timeoutMillis = 5_000L) {
            composeRule.onAllNodesWithTag("reconcile_bill_sheet").fetchSemanticsNodes().isNotEmpty()
        }
        val candidate = composeRule.onNodeWithText("BILLDESK NETFLIX")
        candidate.performScrollTo().performClick()
        composeRule.onNodeWithText("Its name will change to Netflix", substring = true).assertExists()
        composeRule.onNodeWithText("settles the bill in full", substring = true).assertExists()
        val aliasRule = composeRule.onNodeWithText("for future matches to", substring = true)
        aliasRule.performScrollTo().assertIsOn().performClick().assertIsOff().performClick().assertIsOn()
        composeRule.onNodeWithText("Cancel").performClick()
        composeRule.runOnIdle { assertEquals(-1L, reconciledTxId) }
        candidate.performScrollTo().performClick()
        composeRule.onNodeWithText("Confirm link").performClick()

        composeRule.waitUntil(5_000L) { composeRule.runOnIdle { reconciledTxId != -1L } }
        assertEquals("Netflix", reconciledMerchant)
        assertEquals(301L, reconciledTxId)
        assertTrue(savedAlias)
    }

    @Test
    fun recurringTrackingStopsOnlyAfterConfirmation() {
        val bill = PredictedRecurringBill(
            id = "upcoming_1",
            merchant = "Audit broadband renewal",
            expectedAmount = 1252.75,
            currency = "₹",
            category = "Bills & Utilities",
            typicalDayOfMonth = 2,
            isPaidThisMonth = false,
            lastPaidTimestamp = 1762300800000L,
            expenseId = 1L
        )
        val tracked = androidx.compose.runtime.mutableStateOf(true)
        composeRule.setContent {
            MyApplicationTheme {
                RecurringCommitmentsSheet(
                    bills = if (tracked.value) listOf(bill) else emptyList(),
                    currency = "₹",
                    onRemoveRecurringBill = { tracked.value = false },
                    onReconcileBill = { _, _, _, _ -> },
                    onDismiss = {}
                )
            }
        }
        val stop = composeRule.onNodeWithText("Stop tracking").performScrollTo()
        val reconcile = composeRule.onNodeWithText("Reconcile")
        assertEquals(stop.fetchSemanticsNode().boundsInRoot.center.y,
            reconcile.fetchSemanticsNode().boundsInRoot.center.y, 1f)
        stop.performClick()
        composeRule.onNodeWithText("Stop tracking this bill?").assertIsDisplayed()
        composeRule.onNodeWithText("Cancel").performClick()
        composeRule.runOnIdle { assertTrue(tracked.value) }
        composeRule.onNodeWithText("Stop tracking").performScrollTo().performClick()
        composeRule.onNodeWithText("Stop tracking bill").performClick()
        val month = ExpenseEntity.formatMonthDisplay(ExpenseEntity.formatMonthKey(System.currentTimeMillis()))
        composeRule.onNodeWithText("No recurring commitments tracked in $month.", substring = true)
            .performScrollTo().assertIsDisplayed()
    }

    @Test
    fun splashOverlay_rendersSplitCanvasBrandAndPillars() {
        composeRule.setContent {
            MyApplicationTheme {
                SavioSplashOverlay(
                    visible = true,
                    onFinished = {}
                )
            }
        }

        composeRule.onNodeWithTag("savio_splash_overlay").assertIsDisplayed()
        composeRule.onNodeWithText("Savio₹").assertIsDisplayed()
        composeRule.onNodeWithText("Be the savior your money needs.").assertIsDisplayed()
        composeRule.onNodeWithText("Encrypted Vault exports and local snapshots").assertIsDisplayed()
    }

    @Test
    fun biometricLockOverlay_rendersSplitCanvasUnlockAndHandlesRetry() {
        var authClicks = 0

        composeRule.setContent {
            MyApplicationTheme {
                BiometricLockOverlay(
                    isLocked = true,
                    errorMessage = "Biometric not recognized.",
                    onAuthenticateClick = { authClicks++ }
                )
            }
        }

        composeRule.onNodeWithTag("biometric_lock_overlay").assertIsDisplayed()
        composeRule.onNodeWithText("Vault Locked").assertIsDisplayed()
        composeRule.onNodeWithText("Unlock your local ledger").assertIsDisplayed()
        composeRule.onNodeWithText("Biometric not recognized.").assertIsDisplayed()
        composeRule.onNodeWithText("Unlock Savio₹").performClick()

        assertEquals(1, authClicks)
    }

    @Test
    fun ledgerDateSheet_rendersSplitTicketItemsAndHandlesCategoryTap() {
        val now = System.currentTimeMillis()
        val tx1 = ExpenseEntity(
            id = 401L,
            amount = 648.0,
            merchantOrRecipient = "Swiggy Instamart",
            accountInfo = "HDFC Millennia ••4821",
            category = "Food & Dining",
            timestamp = now
        )
        val tx2 = ExpenseEntity(
            id = 402L,
            amount = 340.0,
            merchantOrRecipient = "BLR COFFEE ROASTERS",
            accountInfo = "Axis Ace ••7742",
            category = "Uncategorized",
            timestamp = now - 60_000L
        )
        val groups = groupExpensesByDate(listOf(tx1, tx2)) { false }
        val flatEntries = com.example.ui.components.flattenLedgerGroups(groups)
        var assignedId = -1L

        composeRule.setContent {
            MyApplicationTheme {
                androidx.compose.foundation.layout.Column {
                    flatEntries.forEach { entry ->
                        when (entry) {
                            is com.example.ui.components.LedgerFlatEntry.Header -> {
                                com.example.ui.components.LedgerDateHeader(
                                    label = entry.label,
                                    netSpend = entry.netSpend,
                                    currency = "₹"
                                )
                            }
                            is com.example.ui.components.LedgerFlatEntry.RowItem -> {
                                com.example.ui.components.LedgerGroupedRow(
                                    isFirstInGroup = entry.isFirstInGroup,
                                    isLastInGroup = entry.isLastInGroup
                                ) {
                                    TransactionItemCard(
                                        expense = entry.expense,
                                        currency = "₹",
                                        actions = TransactionCardActions(
                                            onAssignCategory = { assignedId = it.id }
                                        ),
                                        inGroupedSheet = true
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        composeRule.onNodeWithText("TODAY").assertIsDisplayed()
        composeRule.onNodeWithText("-₹988.00").assertIsDisplayed()
        composeRule.onNodeWithText("Swiggy Instamart").assertIsDisplayed()
        composeRule.onNodeWithText("HDFC Millennia ••4821").assertIsDisplayed()
        composeRule.onNodeWithText("Uncategorized").performClick()

        assertEquals(402L, assignedId)
    }

    @Test
    fun spendBreakupCard_switchesSelectedCategoryAndTogglesClear() {
        val expenses = listOf(
            ExpenseEntity(id = 501L, amount = 7000.0, merchantOrRecipient = "Zara", category = "Shopping"),
            ExpenseEntity(id = 502L, amount = 3000.0, merchantOrRecipient = "Swiggy", category = "Food & Dining")
        )
        val clickedCategories = mutableListOf<String>()
        var updatedLimit: Pair<String, Double>? = null

        composeRule.setContent {
            MyApplicationTheme {
                SpendBreakupPieChartCard(
                    expenses = expenses,
                    currency = "₹",
                    categoryLimits = mapOf("Shopping" to 6500.0),
                    onCategoryClick = { clickedCategories.add(it) },
                    onSetCategoryLimit = { cat, lim -> updatedLimit = cat to lim }
                )
            }
        }

        composeRule.onNodeWithTag("spend_breakup_pie_card").assertIsDisplayed()
        composeRule.onNodeWithTag("pie_chart_canvas").assertIsDisplayed()
        val shopping = composeRule.onNodeWithTag("category_slice_Shopping").fetchSemanticsNode()
        val dining = composeRule.onNodeWithTag("category_slice_Food & Dining")
        val pitch = dining.fetchSemanticsNode().positionInRoot.y - shopping.positionInRoot.y
        with(composeRule.density) { assertTrue(pitch.toDp() in 60.dp..68.dp) }
        dining.performClick()
        composeRule.onNodeWithTag("spend_breakup_filter_banner").assertIsDisplayed()
        composeRule.onNodeWithTag("spend_breakup_clear_filter").performClick()
        composeRule.onNodeWithTag("category_slice_Shopping").assertIsDisplayed().performSemanticsAction(SemanticsActions.OnClick)
        composeRule.onNodeWithTag("category_limit_Shopping").performClick()
        val amount = com.example.util.InputValidation.formatEnteredAmount(12.34)
        val limitField = composeRule.onNodeWithTag("category_limit_input")
        limitField.performTextReplacement("−$amount")
        composeRule.onNodeWithText("Save limit").performClick()
        composeRule.onNodeWithText("Enter a limit from 0 to ${com.example.util.InputValidation.maximumLabel("₹")} with up to two decimal places, such as $amount.").assertIsDisplayed()
        composeRule.runOnIdle { assertEquals(null, updatedLimit) }
        limitField.performTextReplacement(amount)
        composeRule.onNodeWithText("Save limit").performClick()
        composeRule.runOnIdle { assertEquals("Shopping" to 12.34, updatedLimit) }
        composeRule.onNodeWithTag("category_limit_Shopping").performClick()
        composeRule.onNodeWithText("Remove").performClick()

        assertEquals(listOf("Food & Dining", "", "Shopping"), clickedCategories)
        assertEquals("Shopping" to 0.0, updatedLimit)
    }

    @Test
    fun divergingLedgerGraph_rendersSurplusAndOverspendAndSelectsMonth() {
        val months = listOf(
            MonthAnalytics("2026-10", "Oct 2026", "Oct", 2026, 10, 56400.0, 50000.0, -6400.0, true, -12.8),
            MonthAnalytics("2026-11", "Nov 2026", "Nov", 2026, 11, 30000.0, 50000.0, 20000.0, false, 40.0)
        )
        var pickedMonth = ""

        composeRule.setContent {
            MyApplicationTheme {
                TwelveMonthStackedBarGraph(
                    months = months,
                    selectedMonthKey = "2026-11",
                    onSelectMonth = { pickedMonth = it },
                    currency = "₹",
                    onDeleteMonth = {}
                )
            }
        }

        composeRule.onNodeWithText("1/2 surplus months").assertIsDisplayed()
        composeRule.onNodeWithText("YTD net +₹13,600.00").assertIsDisplayed()
        composeRule.onNodeWithText("Hold a month to delete").assertDoesNotExist()
        composeRule.onNodeWithContentDescription("October 2026, overspent ₹6,400.00").performClick()

        assertEquals("2026-10", pickedMonth)
    }

    @Test
    fun monthDeletionHintOpensFromAnalyticsHeading() {
        composeRule.setContent {
            MyApplicationTheme {
                CalendarAnalyticsTab(
                    currency = "₹", monthlySalary = 50000.0, selectedMonthKey = "2026-11",
                    currentMonthExpenses = emptyList(), onSelectMonth = {}, onDeleteMonth = {}
                )
            }
        }
        composeRule.onNodeWithText("Hold a month to delete").assertDoesNotExist()
        composeRule.onNodeWithContentDescription("About Monthly savings and deficits").performClick()
        composeRule.onNodeWithText("Hold a month to delete").assertIsDisplayed()
    }

    @Test
    fun twelveMonthChart_scrollsToFullWidthMonthTargets() {
        val months = (1..12).map { month ->
            val key = "2026-${month.toString().padStart(2, '0')}"
            MonthAnalytics(
                key, "Month $month", "M$month", 2026, month, month * 100.0,
                0.0, 0.0, false, 0.0
            )
        }
        var pickedMonth = ""
        composeRule.setContent {
            MyApplicationTheme {
                TwelveMonthStackedBarGraph(
                    months = months,
                    selectedMonthKey = "2026-12",
                    onSelectMonth = { pickedMonth = it },
                    currency = "₹",
                    modifier = Modifier.width(315.dp),
                    spendOnly = true
                )
            }
        }
        composeRule.onNodeWithTag("bar_2026-12").assertIsDisplayed().assertWidthIsAtLeast(48.dp)
            .assertContentDescriptionContains("December 2026", substring = true)
        composeRule.onNodeWithTag("bar_2026-01").performScrollTo().assertIsDisplayed()
            .assertWidthIsAtLeast(48.dp).performClick()
        composeRule.runOnIdle { assertEquals("2026-01", pickedMonth) }
    }

    @Test
    fun ledgerMonthArrowRevealsOlderMonths() {
        val months = (12 downTo 1).map { "2026-${it.toString().padStart(2, '0')}" }
        composeRule.setContent {
            MyApplicationTheme {
                com.example.ui.components.MonthSelector(
                    selectedMonthKey = months.first(),
                    availableMonthKeys = months,
                    onSelectMonth = {},
                    onForestSurface = true
                )
            }
        }

        val arrow = composeRule.onNodeWithTag("ledger_month_page")
        arrow.assertContentDescriptionContains("Show older months").performClick()
        composeRule.onNodeWithText("December 2026").assertIsNotDisplayed()
    }

    @Test
    fun pendingCategoryCountsActivityWithoutShowingZeroSpend() {
        val pending = ExpenseEntity(amount = 0.0, sourceCurrency = "USD", sourceAmount = 19.99, category = "Groceries")
        composeRule.setContent {
            MyApplicationTheme {
                CategoryWiseBarGraph(
                    monthKey = "2026-12",
                    expenses = listOf(pending),
                    currency = "₹",
                    currentCoverage = com.example.engine.SpendLedger.ConversionCoverage.UNAVAILABLE
                )
            }
        }
        composeRule.onNodeWithText("Groceries").assertIsDisplayed()
        composeRule.onNodeWithText("1 txn · 1 pending").assertIsDisplayed()
        composeRule.onNodeWithText("₹0.00").assertDoesNotExist()
    }

    @Test
    fun categoryWiseDeltaTable_rendersColumnsAndMomPills() {
        val current = listOf(
            ExpenseEntity(id = 601L, amount = 7450.49, merchantOrRecipient = "Zara", category = "Shopping"),
            ExpenseEntity(id = 602L, amount = 2820.0, merchantOrRecipient = "IndiGo", category = "Travel"),
            ExpenseEntity(id = 604L, amount = 123_457_075.64, category = "Food & Dining"),
            ExpenseEntity(id = 607L, amount = 100.49, category = "Transport"),
            ExpenseEntity(id = 608L, amount = 5.25, category = "Health")
        )
        val previous = listOf(
            ExpenseEntity(id = 603L, amount = 7000.0, merchantOrRecipient = "Zara", category = "Shopping"),
            ExpenseEntity(id = 605L, amount = 3333.33, category = "Food & Dining"),
            ExpenseEntity(id = 606L, amount = 800.0, category = "Groceries"),
            ExpenseEntity(id = 609L, amount = 100.0, category = "Transport"),
            ExpenseEntity(id = 610L, amount = 5.25, category = "Health")
        )

        composeRule.setContent {
            MyApplicationTheme {
                CategoryWiseBarGraph(
                    monthKey = "2026-12",
                    expenses = current,
                    currency = "₹",
                    prevMonthExpenses = previous,
                    prevMonthShortLabel = "Nov"
                )
            }
        }

        composeRule.onNodeWithText("CATEGORY").assertIsDisplayed()
        composeRule.onNodeWithText("DEC").assertIsDisplayed()
        composeRule.onNodeWithText("VS NOV").assertIsDisplayed()
        composeRule.onNodeWithText("₹7,450.49").assertIsDisplayed()
        composeRule.onNodeWithText("▲ +₹450.49").assertIsDisplayed()
        composeRule.onNodeWithText("▲ +₹0.49").assertIsDisplayed()
        composeRule.onNodeWithText("Same").assertIsDisplayed()
        composeRule.onNodeWithText("Groceries").assertIsDisplayed()
        composeRule.onNodeWithText("▼ -₹800.00").assertIsDisplayed()
        composeRule.onNodeWithText("New").assertIsDisplayed()
        composeRule.onNodeWithText("₹12.35Cr").assertIsDisplayed().performClick()
        composeRule.onNodeWithText("Total: ₹123,457,075.64").assertIsDisplayed()
        composeRule.onNodeWithText("Done").performClick()
        composeRule.onNodeWithText("+₹12.35Cr").assertIsDisplayed().performClick()
        composeRule.onNodeWithText("Change from Nov: +₹123,453,742.31").assertIsDisplayed()
    }

    @Test
    fun spendVelocityTrajectoryCurve_rendersStatusAndFooterMetrics() {
        val data = DailyBurnDownData(
            points = listOf(
                DaySpendPoint(1, 1200.0, 1200.0, 1129.0),
                DaySpendPoint(7, 1200.0, 8400.0, 7903.0),
                DaySpendPoint(10, 940.0, 13420.0, 11290.0)
            ),
            currentDay = 10,
            daysInMonth = 31,
            currentCumulativeSpend = 13420.0,
            monthlyBudget = 35000.0,
            projectedMonthEndSpend = 29729.0,
            pacingStatus = com.example.ui.PacingStatus.ON_TRACK,
            currentBurnRatePerDay = 959.0
        )

        val chartData = androidx.compose.runtime.mutableStateOf(data)

        composeRule.setContent {
            MyApplicationTheme {
                androidx.compose.runtime.CompositionLocalProvider(
                    androidx.compose.ui.platform.LocalLayoutDirection provides androidx.compose.ui.unit.LayoutDirection.Rtl
                ) {
                    DailyBurnDownChart(
                        burnDownData = chartData.value,
                        currency = "₹",
                        modifier = Modifier.width(310.dp)
                    )
                }
            }
        }

        composeRule.onNodeWithTag("daily_burndown_card").assertIsDisplayed()
        composeRule.onNodeWithText("▼ On track").assertIsDisplayed()
        composeRule.onNodeWithText("₹13,420.00").assertIsDisplayed()
        composeRule.onNodeWithText("₹959.00").assertIsDisplayed()
        composeRule.onNodeWithText("₹29,729.00").assertIsDisplayed()
        composeRule.onNodeWithText("Ideal pace").assertDoesNotExist()
        val first = composeRule.onNodeWithText("Day 1").fetchSemanticsNode().boundsInRoot.center.x
        val current = composeRule.onNodeWithText("Day 10").fetchSemanticsNode().boundsInRoot.center.x
        val last = composeRule.onNodeWithText("Day 31").fetchSemanticsNode().boundsInRoot.center.x
        assertTrue(first < current && current < last)
        assertEquals(0.30, ((current - first) / (last - first)).toDouble(), 0.08)

        composeRule.runOnIdle {
            chartData.value = data.copy(projectedMonthEndSpend = 2_783_415_085.25)
        }
        composeRule.onNode(hasText("₹278", substring = true) and hasText("Cr", substring = true) and hasClickAction()).assertIsDisplayed().performClick()
        composeRule.onNodeWithText("₹2,783,415,085.25").assertIsDisplayed()
        composeRule.onNodeWithText("Done").performClick()

        composeRule.runOnIdle {
            chartData.value = data.copy(
                currentDay = data.daysInMonth,
                projectedMonthEndSpend = data.currentCumulativeSpend,
                points = data.points + data.points.last().copy(dayOfMonth = data.daysInMonth)
            )
        }
        composeRule.onNodeWithText("Projected").assertDoesNotExist()
        composeRule.onNodeWithText("₹13,420.00").assertIsDisplayed()
        composeRule.onNodeWithText("₹959.00").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("About Spend Velocity").assertIsDisplayed().performClick()
        composeRule.onNodeWithText("Ideal pace").assertIsDisplayed()
        composeRule.onNodeWithText("Budget ceiling").assertIsDisplayed()
    }

    @Test
    fun walletFilterCanBeClearedAfterItsLastPurchaseIsExcluded() {
        var filter: String? = "rule:1"
        composeRule.setContent {
            MyApplicationTheme {
                InstrumentLiquidityCard(emptyList(), filter, { filter = it }, "₹")
            }
        }
        composeRule.onNodeWithTag("instrument_clear_filter").assertIsDisplayed().performClick()
        assertEquals(null, filter)
    }

    @Test
    fun walletDeckCard_filtersClearsAndTriggersRegister() {
        val instruments = listOf(
            InstrumentSpendSummary("HDFC Millennia ••4821", InstrumentType.CARD, 1239275980449.0, 7, 65.0, selectionKey = "rule:1"),
            InstrumentSpendSummary("Axis Card ••1004", InstrumentType.CARD, 4890.0, 1, 35.0),
            InstrumentSpendSummary("Cash", InstrumentType.OTHER, 156.49, 1, 0.0),
            InstrumentSpendSummary("Credit Card Bills", InstrumentType.CARD, 9900.0, 1, 0.0)
        )
        var selectedAccount: String? = "rule:1"
        var editedInstrument: String? = null

        composeRule.setContent {
            MyApplicationTheme {
                InstrumentLiquidityCard(
                    instruments = instruments,
                    selectedAccount = selectedAccount,
                    onSelectAccount = { selectedAccount = it },
                    currency = "₹",
                    onEditInstrument = { editedInstrument = it }
                )
            }
        }

        composeRule.onNodeWithTag("instrument_liquidity_card").assertIsDisplayed()
        composeRule.onNodeWithTag("instrument_filter_banner").assertIsDisplayed()
        val heights = instruments.map {
            composeRule.onNodeWithTag("instrument_chip_${it.accountInfo}").fetchSemanticsNode().size.height
        }
        assertEquals("Instrument heights $heights", 1, heights.distinct().size)
        composeRule.onNode(SemanticsMatcher("Exact instrument total action") {
            it.config.getOrNull(SemanticsActions.OnClick)?.label == "Show exact total for hdfc millennia ••4821"
        }).performClick()
        composeRule.onNodeWithText("₹1,239,275,980,449.00").assertIsDisplayed()
        assertEquals("rule:1", selectedAccount)
        composeRule.onNodeWithText("Done").performClick()
        composeRule.onNodeWithText("HDFC Millennia ••4821", useUnmergedTree = true)
            .performTouchInput { click() }
        assertEquals(null, selectedAccount)
        composeRule.onNodeWithTag("instrument_clear_filter").performClick()
        composeRule.onNodeWithTag("register_instrument_Axis Card ••1004").performScrollTo().performClick()

        assertEquals(null, selectedAccount)
        assertEquals("Axis Card ••1004", editedInstrument)
        val cash = composeRule.onNodeWithTag("instrument_chip_Cash").performScrollTo()
        composeRule.onNodeWithText("₹156.49", useUnmergedTree = true).assertIsDisplayed()
        cash.assert(SemanticsMatcher.keyNotDefined(SemanticsActions.OnLongClick))
        val bills = composeRule.onNodeWithTag("instrument_chip_Credit Card Bills").performScrollTo()
        bills.assert(SemanticsMatcher.keyNotDefined(SemanticsActions.OnLongClick))
        composeRule.onNodeWithTag("register_instrument_Credit Card Bills").assertDoesNotExist()
        bills.performClick()
        assertEquals("Credit Card Bills", selectedAccount)
        composeRule.onNodeWithText("Tap to filter", useUnmergedTree = true).assertExists()
        composeRule.onNodeWithText("Swipe to see more").assertDoesNotExist()
        composeRule.onNodeWithText("Hold to edit rules").assertDoesNotExist()
        cash.performClick()
        composeRule.runOnIdle { assertEquals("Cash", selectedAccount) }
        composeRule.onNodeWithContentDescription("About Payment Instruments").performClick()
        composeRule.onNodeWithText("Hold to edit rules").assertIsDisplayed()
    }

    @Test
    fun smsLiveWorkbench_loadsPresetPreviewsAndLogsSample() {
        var simulatedSender = ""
        var logAttempts = 0
        var dismissed = false

        composeRule.setContent {
            MyApplicationTheme {
                TestSmsBottomSheet(
                    onDismiss = { dismissed = true },
                    onLog = { _, _, sample ->
                        logAttempts++
                        simulatedSender = sample?.sender.orEmpty()
                        if (logAttempts == 1) "Check the SMS and try again." else null
                    }
                )
            }
        }

        composeRule.onNodeWithTag("test_sms_bottom_sheet").assertIsDisplayed()
        composeRule.onNodeWithTag("sms_live_preview_card").assertIsDisplayed()
        composeRule.onNodeWithTag("custom_sms_input").performTextReplacement("   ")
        composeRule.onNodeWithTag("parse_custom_sms_button").assertIsDisplayed().performClick()
        composeRule.onNodeWithText("Paste a bank SMS or choose a preset.").performScrollTo().assertIsDisplayed()
        composeRule.runOnIdle { assertEquals(0, logAttempts) }
        composeRule.onNodeWithTag("sample_sms_preset_1").performScrollTo().assertIsDisplayed().performSemanticsAction(SemanticsActions.OnClick)
        composeRule.onNodeWithText("P2P Transfer").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("parse_custom_sms_button").performClick()

        composeRule.onNodeWithText("Check the SMS and try again.").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("P2P Transfer").performScrollTo().assertIsDisplayed()
        composeRule.runOnIdle { assertEquals(false, dismissed) }
        composeRule.onNodeWithTag("parse_custom_sms_button").performClick()
        composeRule.runOnIdle {
            assertEquals("SBI-UPI", simulatedSender)
            assertEquals(true, dismissed)
        }
    }

    @Test
    fun transactionDetailsActionGrid_runsQuickActionsAndTwoStepDelete() {
        val expense = ExpenseEntity(
            id = 901L,
            amount = 1480.0,
            merchantOrRecipient = "Swiggy",
            category = "Food & Dining",
            accountInfo = "HDFC Millennia ••4821",
            sender = "HDFCBK",
            rawBody = "Alert: Spent Rs.1480 on HDFC Bank Card XX4821 at SWIGGY on 06-Dec."
        )
        var recurringToggled = false
        var excludeToggled = false
        var deleted = false

        composeRule.setContent {
            MyApplicationTheme {
                TransactionItemCard(
                    expense = expense,
                    currency = "₹",
                    actions = TransactionCardActions(
                        onAssignCategory = {},
                        onToggleExclude = { _, excluded -> excludeToggled = excluded },
                        onToggleBlacklist = {},
                        onDelete = { deleted = true },
                        onToggleRecurring = { _, recurring -> recurringToggled = recurring },
                        onAddInstrument = {}
                    ),
                    isInstrumentUnregistered = true
                )
            }
        }

        composeRule.onNodeWithTag("expense_card_901").performClick()
        composeRule.waitUntil(timeoutMillis = 3_000L) {
            composeRule.onAllNodesWithTag("transaction_details_bottom_drawer")
                .fetchSemanticsNodes().isNotEmpty()
        }
        assertSheetAnchored("transaction_details_bottom_drawer")
        composeRule.onNodeWithTag("detail_action_grid").assertIsDisplayed()
        composeRule.onNodeWithTag("detail_register_instrument").assertIsDisplayed()

        composeRule.onNodeWithTag("detail_action_recurring").assertIsOff().performClick().assertIsOn()
        assertTrue(recurringToggled)

        composeRule.onNodeWithTag("detail_exclude_switch").performScrollTo().performClick()
        assertTrue(excludeToggled)

        composeRule.onNodeWithTag("detail_delete_button").performScrollTo().performClick()
        assertFalse(deleted)
        composeRule.onNodeWithText("Cancel").performClick()
        assertFalse(deleted)
        composeRule.onNodeWithTag("transaction_details_bottom_drawer").assertIsDisplayed()
        composeRule.onNodeWithTag("detail_delete_button").performClick()
        composeRule.onNodeWithText("Delete transaction").performClick()
        assertTrue(deleted)
    }

    @Test
    fun assignCategoryActionSheet_updatesCategoryAndAutoRule() {
        val expense = ExpenseEntity(
            id = 910L,
            amount = 450.0,
            merchantOrRecipient = "Sharma Store International Distribution Centre, East Terminal REF-204823",
            category = "Food & Dining"
        )
        var assignedCat = ""
        var savedRule = true

        composeRule.setContent {
            MyApplicationTheme {
                AssignCategoryDialog(
                    expense = expense,
                    currency = "₹",
                    onAssign = { _, cat, _, rule, _ ->
                        assignedCat = cat
                        savedRule = rule
                    },
                    onDismiss = {}
                )
            }
        }

        assertSheetAnchored("assign_category_bottom_drawer")
        composeRule.onNode(hasText(expense.merchantOrRecipient) and !hasSetTextAction()).assertIsDisplayed()
        composeRule.onNodeWithText("₹450.00").assertIsDisplayed()
        composeRule.onNodeWithTag("choose_cat_Groceries").performClick()
        composeRule.onNodeWithTag("assign_auto_rule_switch").performScrollTo().assertIsOn().performClick().assertIsOff()
        composeRule.onNodeWithTag("save_category_assignment_button").assertIsDisplayed().performClick()

        assertEquals("Groceries", assignedCat)
        assertFalse(savedRule)
    }

    @Test
    fun linkedRefundCannotBeClearedAsAManualSettlement() {
        var saved = -1.0
        composeRule.setContent {
            MyApplicationTheme {
                RefundSettlementDialog(
                    expense = ExpenseEntity(amount = 800.0, refundedAmount = 150.0),
                    currency = "₹", onDismiss = {}, linkedRefundMinimum = { 150.0 },
                    onConfirmSettlement = { amount, _ -> saved = amount }
                )
            }
        }
        composeRule.onNodeWithTag("refund_clear_button").assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("refund_apply_button").assertIsDisplayed().performClick()
        composeRule.onNodeWithText("Minimum ₹150.00", substring = true).assertExists()
        composeRule.onNodeWithText("Net spend counted").assertDoesNotExist()
        assertEquals(-1.0, saved, 0.0)
        composeRule.onNodeWithTag("refund_amount_input").performTextReplacement("150")
        composeRule.onNodeWithTag("refund_apply_button").assertIsDisplayed().performClick()
        assertEquals(150.0, saved, 0.0)
    }

    @Test
    fun refundSettlementActionSheet_appliesHalfPresetAndSubmits() {
        val expense = ExpenseEntity(
            id = 911L,
            amount = 1480.75,
            merchantOrRecipient = "Swiggy",
            category = "Food & Dining"
        )
        var confirmedAmount = -1.0

        composeRule.setContent {
            MyApplicationTheme {
                RefundSettlementDialog(
                    expense = expense,
                    currency = "₹",
                    onDismiss = {},
                    onConfirmSettlement = { amount, _ -> confirmedAmount = amount }
                )
            }
        }

        assertSheetAnchored("refund_settlement_bottom_sheet")
        composeRule.onNodeWithTag("refund_apply_button").assertIsDisplayed().performClick()
        composeRule.onNodeWithText("Enter a refund amount above zero.").assertIsDisplayed()
        composeRule.runOnIdle { assertEquals(-1.0, confirmedAmount, 0.0) }
        composeRule.onNodeWithTag("refund_amount_input").performTextReplacement("−100.25")
        composeRule.onNodeWithTag("refund_amount_input").assertTextContains("−100.25")
        composeRule.onNodeWithText("Enter a refund amount above zero.").assertIsDisplayed()
        composeRule.onNodeWithText("Net spend counted").assertDoesNotExist()
        composeRule.onNodeWithTag("refund_apply_button").assertIsDisplayed().performClick()
        assertEquals(-1.0, confirmedAmount, 0.01)
        composeRule.onNodeWithTag("refund_amount_input").performTextReplacement("9999")
        composeRule.onNodeWithText("Net spend counted").assertDoesNotExist()
        composeRule.onNodeWithTag("refund_apply_button").assertIsDisplayed().performClick()
        composeRule.onNodeWithText("Enter a positive amount up to ₹1,480.75.").assertIsDisplayed()
        assertEquals(-1.0, confirmedAmount, 0.01)
        composeRule.onNodeWithTag("refund_clear_button").assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("refund_settlement_bottom_sheet").assertIsDisplayed()
        assertEquals(-1.0, confirmedAmount, 0.01)

        composeRule.onNodeWithText("⅓").assertIsDisplayed()
        composeRule.onNodeWithText("₹740.38").assertIsDisplayed()
        composeRule.onNodeWithTag("refund_preset_50%").performScrollTo().performClick()
        composeRule.onNodeWithTag("refund_amount_input").assertTextContains("740.38")
        composeRule.onNodeWithTag("refund_apply_button").assertIsDisplayed().performClick()

        assertEquals(740.38, confirmedAmount, 0.0)
    }

    @Test
    fun refundSettlement_acceptsTheFullRecordedChargeAboveTheManualEntryLimit() {
        val expense = ExpenseEntity(id = 912L, amount = 1_532_892_158.73, merchantOrRecipient = "Swiggy")
        var confirmedAmount = -1.0
        composeRule.setContent {
            MyApplicationTheme {
                RefundSettlementDialog(
                    expense = expense,
                    currency = "₹",
                    onDismiss = {},
                    onConfirmSettlement = { amount, _ -> confirmedAmount = amount }
                )
            }
        }

        composeRule.onNodeWithText("Refund")
            .assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))
        composeRule.onNodeWithTag("refund_amount_input").performTextReplacement("1532892158.74")
        // The keyboard can move the sheet between pointer down and up.
        composeRule.onNodeWithTag("refund_apply_button").assertIsDisplayed().assertIsEnabled()
            .performSemanticsAction(SemanticsActions.OnClick)
        val error = composeRule.onNodeWithText("Enter a positive amount up to ₹1,532,892,158.73.")
        composeRule.waitUntil(5_000L) { error.isDisplayed() }
        error.assertIsDisplayed()
        assertEquals(-1.0, confirmedAmount, 0.0)

        composeRule.onNodeWithTag("refund_preset_100%").performScrollTo().performClick()
        composeRule.onNodeWithTag("refund_apply_button").assertIsDisplayed().performClick()
        assertEquals(expense.amount, confirmedAmount, 0.0)
    }

    @Test
    fun merchantDetailActionSheet_rendersHistoryAndTogglesVendorRules() {
        val tx = ExpenseEntity(
            id = 912L,
            amount = 640.25,
            merchantOrRecipient = "Swiggy",
            category = "Food & Dining",
            accountInfo = "Millennia ••4821"
        )
        var toggledRecurring = false
        var toggledBlacklist = false

        composeRule.setContent {
            MyApplicationTheme {
                MerchantDetailSheet(
                    merchantName = "Swiggy",
                    currency = "₹",
                    isBlacklisted = false,
                    expenses = listOf(
                        tx,
                        tx.copy(id = 913L, amount = 0.0, sourceAmount = 19.99, sourceCurrency = "USD")
                    ),
                    onDismiss = {},
                    onToggleBlacklist = { toggledBlacklist = true },
                    onToggleRecurring = { _, isRec -> toggledRecurring = isRec }
                )
            }
        }

        composeRule.onNodeWithTag("merchant_detail_sheet").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("₹640.25", substring = true).assertExists()
        composeRule.onNodeWithText("1 transaction pending conversion").assertIsDisplayed()
        composeRule.onNodeWithText("Average based on 1 converted order").assertExists()
        composeRule.onNodeWithText("₹320.13").assertDoesNotExist()
        assertEquals(2, composeRule.onAllNodes(hasText("₹640.25")).fetchSemanticsNodes().size)
        composeRule.onNode(hasScrollToIndexAction())
            .performScrollToNode(hasText("USD 19.99 · Conversion pending"))
        composeRule.onNodeWithText("USD 19.99 · Conversion pending").assertIsDisplayed()
        composeRule.onNode(hasScrollToIndexAction())
            .performScrollToNode(hasTestTag("merchant_recurring_button"))
        composeRule.onNodeWithText("Mark recurring").assertIsDisplayed()
        val recurringBounds = composeRule.onNodeWithTag("merchant_recurring_button").fetchSemanticsNode().boundsInRoot
        val blacklistBounds = composeRule.onNodeWithTag("merchant_blacklist_button").fetchSemanticsNode().boundsInRoot
        assertEquals(recurringBounds.top, blacklistBounds.top, 1f)
        assertEquals(recurringBounds.bottom, blacklistBounds.bottom, 1f)
        assertEquals(recurringBounds.height, blacklistBounds.height, 1f)
        composeRule.onNodeWithTag("merchant_recurring_button").performClick()
        composeRule.onNodeWithTag("merchant_blacklist_button").performClick()

        assertTrue(toggledRecurring)
        assertTrue(toggledBlacklist)
    }

    @Test
    fun merchantHistoryShowsUnavailableSpendWhenEveryChargeIsPending() {
        val expense = ExpenseEntity(
            amount = 0.0,
            merchantOrRecipient = "Audit Market",
            sourceAmount = 19.99,
            sourceCurrency = "USD"
        )
        composeRule.setContent {
            MyApplicationTheme {
                MerchantDetailSheet(
                    merchantName = expense.merchantOrRecipient,
                    expenses = listOf(expense),
                    currency = "₹",
                    isBlacklisted = false,
                    onDismiss = {},
                    onToggleBlacklist = {},
                    onToggleRecurring = { _, _ -> }
                )
            }
        }

        val pendingChart = "Spending history will appear after conversion."
        composeRule.onNode(hasScrollToIndexAction()).performScrollToNode(hasText(pendingChart))
        composeRule.onNodeWithText(pendingChart).assertIsDisplayed()
        composeRule.onNodeWithText("Peak", substring = true).assertDoesNotExist()
        assertEquals(2, composeRule.onAllNodes(hasText("—")).fetchSemanticsNodes().size)
    }

    @Test
    fun instrumentEditorActionSheet_addsMarkerAndTwoStepDeletes() {
        val rule = InstrumentRuleEntity(
            id = 7L,
            bankName = "HDFC Bank",
            cardOrAccountName = "Millennia Card",
            last4 = "4821",
            markers = "(?i)millennia"
        )
        var deletedId = -1L

        composeRule.setContent {
            MyApplicationTheme {
                InstrumentEditorSheet(
                    initialRule = rule,
                    onSave = { _, _ -> },
                    onDelete = { deletedId = it },
                    onDismiss = {}
                )
            }
        }

        composeRule.onNodeWithTag("instrument_editor_sheet").assertIsDisplayed()
        composeRule.onNodeWithTag("instrument_add_marker_button").performScrollTo().performClick()
        composeRule.onNodeWithText("Enter an SMS marker").assertIsDisplayed()
        val marker = composeRule.onNodeWithTag("instrument_new_marker_input")
        val limit = "HDFCBANKCORPORATECARDINTERNATIONALTRAVELACCTXXXX"
        marker.performTextReplacement(limit + "4823")
        composeRule.onNodeWithTag("instrument_add_marker_button").performScrollTo().performClick()
        composeRule.onNodeWithText("Use 48 characters or fewer.").performScrollTo().assertIsDisplayed()
        val inputBounds = marker.fetchSemanticsNode().boundsInRoot
        val addBtnBounds = composeRule.onNodeWithTag("instrument_add_marker_button").fetchSemanticsNode().boundsInRoot
        assertEquals(inputBounds.bottom, addBtnBounds.bottom, 1f)
        marker.performTextReplacement(limit)
        composeRule.onNodeWithTag("instrument_add_marker_button").performScrollTo().performClick()
        composeRule.onNodeWithText(limit).performScrollTo().assertIsDisplayed()
        composeRule.onAllNodes(hasContentDescription("Remove marker"))[1].performScrollTo().assertIsDisplayed().performClick()
        composeRule.onNodeWithText(limit).assertDoesNotExist()
        marker.performScrollTo().performTextInput("VM-HDFCBK")
        composeRule.onNodeWithText("Enter an SMS marker").assertDoesNotExist()
        composeRule.onNodeWithTag("instrument_add_marker_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("VM-HDFCBK").assertIsDisplayed()

        val ending = composeRule.onNodeWithTag("instrument_last4_input")
        ending.performScrollTo().performTextReplacement("ABCDEF")
        composeRule.onNodeWithTag("instrument_save_button").assertIsDisplayed().performClick()
        composeRule.onNodeWithText("Enter exactly four digits.").assertIsDisplayed()
        ending.performTextReplacement("4821")
        composeRule.onNodeWithText("Enter exactly four digits.").assertDoesNotExist()

        composeRule.onNodeWithTag("instrument_delete_button").assertIsDisplayed().performClick()
        assertEquals(-1L, deletedId)
        composeRule.onNodeWithText("Delete instrument").performClick()
        assertEquals(7L, deletedId)
    }

    @Test
    fun manualAddActionSheet_switchesTypeAndSubmitsTransaction() {
        var addedAmount = 0.0
        var addedMerchant = ""
        var addedCategory = ""
        var addedType = ExpenseType.MERCHANT

        composeRule.setContent {
            MyApplicationTheme {
                ManualAddExpenseDialog(
                    currency = "₹",
                    onAddExpense = { amt, merchant, cat, type, _ ->
                        addedAmount = amt
                        addedMerchant = merchant
                        addedCategory = cat
                        addedType = type
                    },
                    onDismiss = {}
                )
            }
        }

        composeRule.onNodeWithTag("manual_add_expense_bottom_sheet").assertIsDisplayed()
        composeRule.onNodeWithTag("save_manual_expense_button").performClick()
        val invalidAmount = "Enter a positive amount up to ${com.example.util.InputValidation.maximumLabel("₹")}"
        composeRule.onNodeWithText(invalidAmount, substring = true).assertIsDisplayed()

        composeRule.onNodeWithTag("manual_amount_input").performTextReplacement("100")
        // The keyboard can move the sheet between pointer down and up.
        composeRule.onNodeWithTag("save_manual_expense_button").assertIsDisplayed().assertIsEnabled()
            .performSemanticsAction(SemanticsActions.OnClick)
        val missingPayee = "Enter a merchant or payee name."
        val invalidPayee = composeRule.onNode(hasTestTag("manual_merchant_input") and
            SemanticsMatcher.expectValue(SemanticsProperties.Error, missingPayee))
        val payeeCorrection = composeRule.onNodeWithText(missingPayee)
        composeRule.waitUntil(5_000L) { invalidPayee.isDisplayed() && payeeCorrection.isDisplayed() }
        invalidPayee.assertIsDisplayed()
        payeeCorrection.assertIsDisplayed()
        composeRule.onNodeWithTag("manual_merchant_input").performTextReplacement("A".repeat(80) + "4823")
        composeRule.onNodeWithText("84/80").assertExists()
        composeRule.onNodeWithText("Shorten the merchant", substring = true).assertExists()
        composeRule.onNodeWithTag("save_manual_expense_button").performClick()
        assertEquals(0.0, addedAmount, 0.01)
        composeRule.onNodeWithTag("manual_merchant_input").assertTextContains("A".repeat(80) + "4823")
        composeRule.onNodeWithTag("manual_type_P2P").performScrollTo().performClick()
        composeRule.onNodeWithTag("manual_amount_input").performTextReplacement("-1250")
        composeRule.onNodeWithTag("manual_amount_input").assertTextContains("-1250")
        composeRule.onNodeWithText("Enter a positive amount.").assertIsDisplayed()
        composeRule.onNodeWithTag("manual_merchant_input").performTextReplacement("Rahul")
        composeRule.onNodeWithTag("save_manual_expense_button").performClick()
        assertEquals(0.0, addedAmount, 0.01)
        composeRule.onNodeWithTag("manual_amount_input").performScrollTo().performTextReplacement("1250")
        composeRule.onNodeWithTag("manual_amount_input").assertTextContains("1250")
        composeRule.onNodeWithTag("manual_merchant_input").assertTextContains("Rahul")
        composeRule.onNodeWithTag("save_manual_expense_button").performClick()

        composeRule.waitUntil(timeoutMillis = 5_000) { addedAmount > 0.0 }
        assertEquals(1250.0, addedAmount, 0.01)
        assertEquals("Rahul", addedMerchant)
        assertEquals("Transfers", addedCategory)
        assertEquals(ExpenseType.P2P, addedType)
    }

    @Test
    fun reviewTransactionShowsAndSavesParsedCategoryAndFullInstrument() {
        val instrument = "Example International & Domestic Banking Group Business Rewards Credit Card ••4823"
        val parsed = requireNotNull(SmsParser.parse("Rs.250.00 debited from HDFC Card XX9847 at AUDIT MARKET."))
            .copy(category = "General Spend", accountInfo = instrument, parsedTimestamp = 1_796_054_400_000L)
        var savedCategory = ""
        var savedInstrument = ""

        composeRule.setContent {
            MyApplicationTheme {
                ManualAddExpenseDialog(
                    currency = "₹",
                    parsed = parsed,
                    onAddExpense = { _, _, category, _, account ->
                        savedCategory = category
                        savedInstrument = account
                    },
                    onDismiss = {}
                )
            }
        }

        composeRule.onNodeWithText("Date & time", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("General Spend").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText(instrument).performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("save_manual_expense_button").performClick()
        assertEquals("General Spend", savedCategory)
        assertEquals(instrument, savedInstrument)
    }

    @Test
    fun floatingBottomBar_switchesTabsAndTriggersSatelliteFab() {
        val selectedTab = androidx.compose.runtime.mutableStateOf(SavioScreenTab.DASHBOARD)
        var addTriggered = false
        var parseTriggered = false

        composeRule.setContent {
            MyApplicationTheme {
                SavioFloatingBottomBar(
                    currentTab = selectedTab.value,
                    onSelectTab = { selectedTab.value = it },
                    onAddTransaction = { addTriggered = true },
                    onParseSms = { parseTriggered = true }
                )
            }
        }

        composeRule.onNodeWithTag("savio_floating_bottom_bar").assertIsDisplayed()
        composeRule.onNodeWithTag("floating_nav_pill").assertIsDisplayed()
        composeRule.onNodeWithTag("floating_nav_sliding_indicator").assertIsDisplayed()

        composeRule.onNodeWithTag("tab_analytics").performClick()
        composeRule.waitForIdle()
        assertEquals(SavioScreenTab.ANALYTICS, selectedTab.value)
        composeRule.onNodeWithTag("floating_nav_sliding_indicator").assertIsDisplayed()

        composeRule.onNodeWithTag("tab_dashboard").performClick()
        composeRule.waitForIdle()
        assertEquals(SavioScreenTab.DASHBOARD, selectedTab.value)

        composeRule.onNodeWithTag("open_manual_add_fab").performClick()
        composeRule.onNodeWithText("Add transaction").performClick()
        assertTrue(addTriggered)
        composeRule.onNodeWithTag("open_manual_add_fab").performClick()
        composeRule.onNodeWithText("Parse SMS").performClick()
        assertTrue(parseTriggered)
    }

    @Test
    fun analyticsTabTransactionCard_opensMerchantHistoryModal() {
        val tx = ExpenseEntity(
            id = 955L,
            amount = 799.0,
            merchantOrRecipient = "Swiggy",
            category = "Food & Dining",
            accountInfo = "Card ••4821",
            monthKey = "2026-12"
        )
        var openedMerchant = ""

        composeRule.setContent {
            MyApplicationTheme {
                CalendarAnalyticsTab(
                    currency = "₹",
                    monthlySalary = 50000.0,
                    selectedMonthKey = "2026-12",
                    currentMonthExpenses = listOf(tx),
                    allExpenses = listOf(tx),
                    onSelectMonth = {},
                    cardActions = TransactionCardActions(
                        onOpenMerchantSheet = { openedMerchant = it }
                    )
                )
            }
        }

        composeRule.onNode(hasScrollToIndexAction()).performScrollToNode(hasTestTag("expense_card_955"))
        composeRule.onNodeWithTag("expense_card_955").performClick()
        composeRule.waitUntil(timeoutMillis = 3_000L) {
            composeRule.onAllNodesWithTag("detail_action_history")
                .fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("detail_action_history").performClick()

        assertEquals("Swiggy", openedMerchant)
    }

    @Test
    fun settingsCockpitAndLedgerIndex_opensSheetsAndTwoStepClearAll() {
        var aiCoreForced = false
        var cleared = false
        var removedSamples = emptyList<Long>()
        var savedRule = ""
        var deletedRuleId: Long? = null
        var savedLimits = emptyMap<String, Double>()
        val limits = androidx.compose.runtime.mutableStateOf(
            mapOf("Food & Dining" to 6000.0, "Audit co-op supplies" to 900.0, "Self" to 43.0, "credit card bill" to 42.0)
        )

        composeRule.setContent {
            MyApplicationTheme {
                SettingsScreen(
                    currentCurrency = "₹",
                    currentSalary = 50000.0,
                    currentSavingsGoal = 20000.0,
                    currentBudget = 30000.0,
                    currentApiKey = "",
                    onDeviceAiEnabled = aiCoreForced,
                    onToggleOnDeviceAi = { aiCoreForced = it },
                    categoryLimits = limits.value,
                    blacklistedMerchants = setOf("CRED Club"),
                    isNotificationActive = true,
                    onUpdateCurrency = { _, _ -> },
                    onUpdateTargets = { _, _, _ -> },
                    onUpdateApiKey = { true },
                    onUpdateCategoryLimits = {
                        savedLimits = it
                        limits.value = limits.value + it
                    },
                    onAddBlacklistedMerchant = {},
                    onRemoveBlacklistedMerchant = {},
                    onToggleNotification = {},
                    onClearAll = { cleared = true },
                    instrumentRules = listOf(
                        InstrumentRuleEntity(cardOrAccountName = "Current Account"),
                        InstrumentRuleEntity(cardOrAccountName = "Travel Card"),
                        InstrumentRuleEntity(markers = "AUDITBANK")
                    ),
                    merchantRules = listOf(
                        MerchantRuleEntity(id = 12, merchantPattern = "AUDITMARKET", assignedCategory = "Groceries"),
                        MerchantRuleEntity(id = 11, merchantPattern = "*auditmarket*", assignedCategory = "Shopping", normalizedAlias = "Old Market")
                    ),
                    onAddMerchantRule = { pattern, _, _, _ -> savedRule = pattern },
                    onDeleteMerchantRule = { deletedRuleId = it },
                    allExpenses = listOf(ExpenseEntity(
                        id = 77, amount = 12000.0, merchantOrRecipient = "House Rent",
                        sender = "BANK-ALERT", rawBody = "Auto-tracked SMS record for House Rent (₹12000.0)."
                    )),
                    onRemoveSampleExpenses = { removedSamples = it },
                    onNavigateBack = {}
                )
            }
        }

        composeRule.onNodeWithTag("settings_full_window").assertIsDisplayed()
        composeRule.onNodeWithTag("battery_optimization_card").assertIsDisplayed()

        composeRule.onNodeWithTag("settings_full_window")
            .performScrollToNode(hasTestTag("instrument_rules_card"))
        composeRule.onNodeWithText("1 card · 1 account · 1 other").assertExists()

        composeRule.onNodeWithTag("settings_full_window")
            .performScrollToNode(hasTestTag("settings_row_limits"))
        composeRule.onNodeWithTag("settings_row_limits").performClick()
        composeRule.onNodeWithText("Save category limits").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Audit co-op supplies")
            .performScrollTo().performTextReplacement("")
        composeRule.onNodeWithContentDescription("Self").assertDoesNotExist()
        composeRule.onNodeWithContentDescription("Credit Card Bill").assertDoesNotExist()
        composeRule.onNodeWithText("Inactive limits").assertExists()
        composeRule.onNodeWithContentDescription("Clear Self limit").performSemanticsAction(SemanticsActions.OnClick)
        composeRule.runOnIdle { assertEquals(mapOf("Self" to 0.0), savedLimits) }
        composeRule.onNodeWithContentDescription("Clear Self limit").assertDoesNotExist()
        composeRule.onNodeWithContentDescription("Clear credit card bill limit").assertExists()
        composeRule.onNodeWithText("Save category limits").assertIsDisplayed().performClick()
        composeRule.runOnIdle {
            assertEquals(0.0, savedLimits.getValue("Audit co-op supplies"), 0.0)
            assertEquals(6000.0, savedLimits.getValue("Food & Dining"), 0.0)
            assertFalse(savedLimits.containsKey("credit card bill"))
        }

        // Open AI sheet and toggle AICore switch
        composeRule.onNodeWithTag("settings_full_window")
            .performScrollToNode(hasTestTag("settings_row_ai"))
        composeRule.onNodeWithTag("settings_row_ai").performClick()
        composeRule.onNodeWithTag("settings_sheet_ai").assertIsDisplayed()
        composeRule.onNodeWithTag("toggle_on_device_ai").performClick()
        assertTrue(aiCoreForced)
        composeRule.onNodeWithText("Save key").performClick()
        composeRule.onNodeWithText("Enter an API key.").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Close").performClick()

        composeRule.onNodeWithTag("settings_full_window")
            .performScrollToNode(hasTestTag("merchant_rules_card"))
        composeRule.onNodeWithTag("merchant_rules_card").performClick()
        val saveRule = composeRule.onNodeWithText("+ Save rule for Food & Dining")
        saveRule.assertIsDisplayed().performSemanticsAction(SemanticsActions.OnClick)
        composeRule.onNodeWithText("Enter a word or phrase to match.").performScrollTo().assertIsDisplayed()
        val patternField = composeRule.onNodeWithContentDescription("SMS pattern")
        patternField.performScrollTo().performTextInput("**")
        saveRule.assertIsDisplayed().performSemanticsAction(SemanticsActions.OnClick)
        composeRule.onNodeWithText("Enter a word or phrase to match.").performScrollTo().assertIsDisplayed()
        patternField.performScrollTo().performTextReplacement("")
        composeRule.runOnIdle { assertEquals("", savedRule) }
        composeRule.onNodeWithContentDescription("SMS pattern").performScrollTo().performTextInput("AUDIT CAFE")
        saveRule.assertIsDisplayed().performSemanticsAction(SemanticsActions.OnClick)
        // Rule review reads Room asynchronously, outside Compose's idle tracking.
        composeRule.waitUntil(5_000L) { composeRule.runOnIdle { savedRule.isNotEmpty() } }
        composeRule.runOnIdle { assertEquals("AUDIT CAFE", savedRule) }
        val deleteRule = composeRule.onNodeWithTag("settings_delete_rule_12")
        deleteRule.performScrollTo().performClick()
        composeRule.onNodeWithText("Delete merchant rule?").assertIsDisplayed()
        composeRule.onNodeWithText("“Old Market” in “Shopping”", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("Cancel").performClick()
        composeRule.runOnIdle { assertEquals(null, deletedRuleId) }
        deleteRule.performScrollTo().performSemanticsAction(SemanticsActions.OnClick)
        composeRule.onNodeWithText("Delete rule").assertIsDisplayed().performClick()
        composeRule.runOnIdle { assertEquals(12L, deletedRuleId) }
        composeRule.onNodeWithContentDescription("Close").performClick()

        composeRule.onNodeWithTag("settings_full_window")
            .performScrollToNode(hasTestTag("settings_row_demo_transactions"))
        composeRule.onNodeWithText("Review demo transactions").performClick()
        composeRule.onNodeWithText("Remove demo transactions?").assertIsDisplayed()
        assertTrue(removedSamples.isEmpty())
        composeRule.onNodeWithText("Remove demo transactions").performClick()
        assertEquals(listOf(77L), removedSamples)

        // Scroll to Clear All and verify the shared confirmation.
        composeRule.onNodeWithTag("settings_full_window")
            .performScrollToNode(hasTestTag("settings_row_clear_all"))
        composeRule.onNodeWithTag("settings_row_clear_all").performClick()
        assertFalse(cleared)
        composeRule.onNodeWithText("Erase all transactions?").assertIsDisplayed()
        composeRule.onNodeWithText("Cancel").performClick()
        assertFalse(cleared)
        composeRule.onNodeWithTag("settings_row_clear_all").performClick()
        composeRule.onNode(androidx.compose.ui.test.hasText("Erase all transactions") and androidx.compose.ui.test.hasAnyAncestor(androidx.compose.ui.test.isDialog())).performClick()
        assertTrue(cleared)
    }

    @Test
    fun settingsVaultExport_requiresEightCharPassphrase_andRulesUseTwoStepDelete() {
        var exportedPass = ""
        var deletedInstrumentId = -1L
        var snapshotSaveAttempts = 0
        var snapshotRestoreAttempts = 0

        composeRule.setContent {
            MyApplicationTheme {
                SettingsScreen(
                    currentCurrency = "₹",
                    currentSalary = 50000.0,
                    currentSavingsGoal = 20000.0,
                    currentBudget = 30000.0,
                    currentApiKey = "",
                    categoryLimits = emptyMap(),
                    blacklistedMerchants = emptySet(),
                    isNotificationActive = true,
                    onUpdateCurrency = { _, _ -> },
                    onUpdateTargets = { _, _, _ -> },
                    onUpdateApiKey = { true },
                    onUpdateCategoryLimits = {},
                    onAddBlacklistedMerchant = {},
                    onRemoveBlacklistedMerchant = {},
                    onToggleNotification = {},
                    onClearAll = {},
                    onNavigateBack = {},
                    onTriggerBackupExport = { exportedPass = it },
                    onCreateSnapshot = {
                        snapshotSaveAttempts++
                        Result.failure(java.io.IOException())
                    },
                    onRestoreSnapshot = {
                        snapshotRestoreAttempts++
                        Result.failure(com.example.util.DatabaseBackupHelper.NoLocalSnapshot())
                    },
                    instrumentRules = listOf(
                        InstrumentRuleEntity(id = 11L, bankName = "HDFC", cardOrAccountName = "Millennia", last4 = "4821")
                    ),
                    onDeleteInstrumentRule = { deletedInstrumentId = it }
                )
            }
        }

        // Verify 2-step delete on instrument rule
        composeRule.onNodeWithTag("settings_full_window")
            .performScrollToNode(hasTestTag("instrument_rules_card"))
        composeRule.onNodeWithTag("instrument_rules_card").performClick()
        composeRule.onNodeWithTag("settings_delete_instrument_11").performClick()
        assertEquals(-1L, deletedInstrumentId)
        composeRule.onNodeWithText("Delete HDFC Millennia ••4821", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("Delete instrument", ignoreCase = false).performClick()
        assertEquals(11L, deletedInstrumentId)
        composeRule.onNodeWithTag("settings_sheet_instruments").assertIsDisplayed()

        // Close sheet, open Vault, verify 8-char export guardrail
        composeRule.onNodeWithContentDescription("Close").performClick()
        composeRule.onNodeWithTag("settings_full_window")
            .performScrollToNode(hasTestTag("settings_row_vault"))
        composeRule.onNodeWithTag("settings_row_vault").performClick()
        composeRule.onNodeWithTag("local_snapshot_restore").performScrollTo().performClick()
        composeRule.onNodeWithText("Merge transactions from the latest readable snapshot", substring = true)
            .performScrollTo().assertIsDisplayed()
        composeRule.runOnIdle { assertEquals(0, snapshotRestoreAttempts) }
        composeRule.onNodeWithTag("local_snapshot_confirm_restore").performScrollTo().performClick()
        composeRule.onNodeWithText("No local snapshot is available.", substring = true)
            .performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Dismiss").performScrollTo().performClick()
        composeRule.onNodeWithText("No local snapshot is available.", substring = true)
            .assertDoesNotExist()
        composeRule.onNodeWithTag("local_snapshot_save").performScrollTo().performClick()
        composeRule.onNodeWithText("Could not save the local snapshot.", substring = true)
            .performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Retry").performScrollTo().performClick()
        composeRule.runOnIdle { assertEquals(2, snapshotSaveAttempts) }
        composeRule.onNodeWithText("Dismiss").performScrollTo().performClick()
        composeRule.onNodeWithText("Export Vault").performScrollTo().performClick()
        composeRule.onNodeWithTag("vault_passphrase_input").performTextInput("1234")
        composeRule.onNodeWithTag("vault_submit_button").assertIsDisplayed().performClick()
        composeRule.onNodeWithText("Use at least 8 characters.").assertIsDisplayed()
        composeRule.onNodeWithTag("vault_passphrase_input").performTextReplacement("12345678")
        composeRule.onNodeWithTag("vault_submit_button").assertIsDisplayed().performClick()
        composeRule.onNodeWithText("Enter the passphrase again to confirm it.").assertIsDisplayed()
        composeRule.onNodeWithTag("vault_confirm_passphrase_input").performTextInput("12345678")
        composeRule.onNodeWithTag("vault_submit_button").assertIsDisplayed().assertIsEnabled().performClick()
        composeRule.runOnIdle { assertEquals("12345678", exportedPass) }
    }

    @Test
    fun scanInboxButton_exposesClickAndLongClickSemantics() {
        var syncClicks = 0
        var rescanClicks = 0

        composeRule.setContent {
            MyApplicationTheme {
                com.example.ui.components.ScanInboxButton(
                    isSyncing = false,
                    onSyncInbox = { syncClicks++ },
                    onResetAndRescan = { rescanClicks++ }
                )
            }
        }

        val node = composeRule.onNodeWithTag("sync_inbox_button")
        node.assertIsDisplayed()
        node.assert(
            androidx.compose.ui.test.SemanticsMatcher.keyIsDefined(
                androidx.compose.ui.semantics.SemanticsActions.OnClick
            )
        )
        node.assert(
            androidx.compose.ui.test.SemanticsMatcher.keyIsDefined(
                androidx.compose.ui.semantics.SemanticsActions.OnLongClick
            )
        )
        node.performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        composeRule.waitForIdle()
        assertEquals(1, syncClicks)
        assertEquals(0, rescanClicks)
    }
}
