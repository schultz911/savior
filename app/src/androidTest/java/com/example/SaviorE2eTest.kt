package com.example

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
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.data.ExpenseEntity
import com.example.data.ExpenseType
import com.example.data.InstrumentRuleEntity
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

    @Test
    fun parseSmsPicker_searchesLongListAndPreservesDraftOnCancelAndSelection() {
        val options = (1..20).map { "Debit card $it" } + "Travel card 4821"
        val draft = "[Instrument] spent ₹125 at Blue Cafe."
        composeRule.setContent {
            MyApplicationTheme {
                ManualSmsSheet(
                    currency = "₹",
                    instruments = options,
                    parse = { null },
                    onDismiss = {},
                    onReview = {}
                )
            }
        }

        composeRule.onNodeWithText("SMS message").performTextReplacement(draft)
        composeRule.onNodeWithText("Choose instrument").performClick()
        composeRule.onNodeWithText("Search instruments").performTextInput("missing")
        composeRule.onNodeWithText("No matching instruments").assertIsDisplayed()
        composeRule.onNodeWithText("Cancel").performClick()
        composeRule.onNodeWithText(draft).assertExists()

        composeRule.onNodeWithText("Choose instrument").performClick()
        composeRule.onNodeWithText("Search instruments").performTextInput("4821")
        composeRule.onNodeWithText("Travel card 4821").performClick()
        composeRule.onNodeWithText("Instrument: Travel card 4821").assertExists()
        composeRule.onNodeWithText("Travel card 4821 spent ₹125 at Blue Cafe.").assertExists()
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
            val initial = card.captureToImage().toPixelMap()
            card.performTouchInput { longClick() }
            checkbox.assertIsOn()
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
            composeRule.onNodeWithText("Merchant Name").performTextReplacement(name)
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
            composeRule.onNodeWithText("Unmark Recurring").assertDoesNotExist()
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
    fun duplicateSpendResolutionSheet_keepsSelectedAndDeletesOthers() {
        val tx1 = ExpenseEntity(
            id = 101L,
            amount = 499.0,
            merchantOrRecipient = "Swiggy",
            accountInfo = "Card XX4821",
            category = "Food & Dining",
            rawBody = "Spent Rs.499 on Card XX4821 at Swiggy"
        )
        val tx2 = tx1.copy(id = 102L, amount = 505.0, merchantOrRecipient = "Swiggy Instamart")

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
        composeRule.onNodeWithText("Swiggy Instamart").performClick()
        composeRule.onNodeWithText("Keep Selected & Delete 1 Duplicate").performClick()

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
                    onResolve = { isSelf, name, pattern, saveRule ->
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
        composeRule.onNodeWithText("Mark as Self").performClick()
        composeRule.onNodeWithText("Save as Self Transfer").performClick()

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
            typicalDayOfMonth = 5,
            isPaidThisMonth = false,
            lastPaidTimestamp = 1762300800000L,
            expenseId = 1L
        )
        val unmatchedTx = ExpenseEntity(
            id = 301L,
            amount = 649.0,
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
                    bills = listOf(bill),
                    currency = "₹",
                    currentMonthExpenses = listOf(unmatchedTx),
                    onReconcileBill = { b, tx, saveRule ->
                        reconciledMerchant = b.merchant
                        reconciledTxId = tx.id
                        savedAlias = saveRule
                    },
                    onDismiss = {}
                )
            }
        }

        composeRule.onNodeWithTag("recurring_commitments_sheet").assertIsDisplayed()
        composeRule.onNodeWithText("Reconcile").performClick()
        composeRule.waitUntil(timeoutMillis = 5_000L) {
            composeRule.onAllNodesWithTag("reconcile_bill_sheet").fetchSemanticsNodes().isNotEmpty()
        }
        val aliasRule = composeRule.onNodeWithText("Save alias rule for future months")
        aliasRule.assertIsOn().performClick().assertIsOff().performClick().assertIsOn()
        composeRule.onNodeWithText("BILLDESK NETFLIX").performClick()

        assertEquals("Netflix", reconciledMerchant)
        assertEquals(301L, reconciledTxId)
        assertTrue(savedAlias)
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
        composeRule.onNodeWithText("Encrypted on-device vault").assertIsDisplayed()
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
        composeRule.onNodeWithTag("category_slice_Food & Dining").performClick()
        composeRule.onNodeWithTag("spend_breakup_filter_banner").assertIsDisplayed()
        composeRule.onNodeWithTag("spend_breakup_clear_filter").performClick()
        composeRule.onNodeWithTag("category_slice_Shopping").performClick()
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
                    currency = "₹"
                )
            }
        }

        composeRule.onNodeWithText("1/2 surplus months").assertIsDisplayed()
        composeRule.onNodeWithText("YTD net +₹13,600").assertIsDisplayed()
        composeRule.onNodeWithTag("bar_2026-10").performClick()

        assertEquals("2026-10", pickedMonth)
    }

    @Test
    fun categoryWiseDeltaTable_rendersColumnsAndMomPills() {
        val current = listOf(
            ExpenseEntity(id = 601L, amount = 7450.0, merchantOrRecipient = "Zara", category = "Shopping"),
            ExpenseEntity(id = 602L, amount = 2820.0, merchantOrRecipient = "IndiGo", category = "Travel"),
            ExpenseEntity(id = 604L, amount = 1_234_853.64, category = "Food & Dining")
        )
        val previous = listOf(
            ExpenseEntity(id = 603L, amount = 5200.0, merchantOrRecipient = "Zara", category = "Shopping"),
            ExpenseEntity(id = 605L, amount = 3333.33, category = "Food & Dining")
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
        composeRule.onNodeWithText("▲ +₹2,250").assertIsDisplayed()
        composeRule.onNodeWithText("New").assertIsDisplayed()
        composeRule.onNodeWithText("+₹12.32L").assertIsDisplayed().performClick()
        composeRule.onNodeWithText("Change from Nov: +₹1,231,520.31").assertIsDisplayed()
    }

    @Test
    fun spendVelocityTrajectoryCurve_rendersStatusAndFooterMetrics() {
        val data = DailyBurnDownData(
            points = listOf(
                DaySpendPoint(1, 1200.0, 1200.0, 1129.0),
                DaySpendPoint(7, 1200.0, 8400.0, 7903.0),
                DaySpendPoint(14, 940.0, 13420.0, 15806.0)
            ),
            currentDay = 14,
            daysInMonth = 31,
            currentCumulativeSpend = 13420.0,
            monthlyBudget = 35000.0,
            projectedMonthEndSpend = 29729.0,
            isOverPaced = false,
            currentBurnRatePerDay = 959.0
        )

        composeRule.setContent {
            MyApplicationTheme {
                DailyBurnDownChart(
                    burnDownData = data,
                    currency = "₹"
                )
            }
        }

        composeRule.onNodeWithTag("daily_burndown_card").assertIsDisplayed()
        composeRule.onNodeWithText("▼ On Track").assertIsDisplayed()
        composeRule.onNodeWithText("₹13,420").assertIsDisplayed()
        composeRule.onNodeWithText("₹959/d").assertIsDisplayed()
        composeRule.onNodeWithText("₹29,729").assertIsDisplayed()
        composeRule.onNodeWithText("Ideal pace").assertIsDisplayed()
    }

    @Test
    fun walletDeckCard_filtersClearsAndTriggersRegister() {
        val instruments = listOf(
            InstrumentSpendSummary("HDFC Millennia ••4821", InstrumentType.CARD, 11480.0, 7, 65.0),
            InstrumentSpendSummary("Axis Card ••1004", InstrumentType.CARD, 4890.0, 1, 35.0)
        )
        var selectedAccount: String? = "HDFC Millennia ••4821"
        var editedInstrument: String? = null

        composeRule.setContent {
            MyApplicationTheme {
                InstrumentLiquidityCard(
                    instruments = instruments,
                    selectedAccount = selectedAccount,
                    onSelectAccount = { selectedAccount = it },
                    currency = "₹",
                    onEditInstrument = { editedInstrument = it },
                    registeredInstrumentNames = setOf("HDFC Millennia ••4821")
                )
            }
        }

        composeRule.onNodeWithTag("instrument_liquidity_card").assertIsDisplayed()
        composeRule.onNodeWithTag("instrument_filter_banner").assertIsDisplayed()
        composeRule.onNodeWithTag("instrument_clear_filter").performClick()
        composeRule.onNodeWithTag("register_instrument_Axis Card ••1004").performScrollTo().performClick()

        assertEquals(null, selectedAccount)
        assertEquals("Axis Card ••1004", editedInstrument)
    }

    @Test
    fun smsLiveWorkbench_loadsPresetPreviewsAndLogsSample() {
        var simulatedSender = ""

        composeRule.setContent {
            MyApplicationTheme {
                TestSmsBottomSheet(
                    onDismiss = {},
                    onParseAndAdd = { _, _ -> },
                    onSimulateSample = { simulatedSender = it.sender }
                )
            }
        }

        composeRule.onNodeWithTag("test_sms_bottom_sheet").assertIsDisplayed()
        composeRule.onNodeWithTag("sms_live_preview_card").assertIsDisplayed()
        composeRule.onNodeWithTag("sample_sms_preset_1").performClick()
        composeRule.onNodeWithText("P2P Transfer").assertIsDisplayed()
        composeRule.onNodeWithTag("parse_custom_sms_button").performClick()

        assertEquals("SBI-UPI", simulatedSender)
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
        composeRule.onNodeWithTag("transaction_details_bottom_drawer").assertIsDisplayed()
        composeRule.onNodeWithTag("detail_action_grid").assertIsDisplayed()
        composeRule.onNodeWithTag("detail_register_instrument").assertIsDisplayed()

        composeRule.onNodeWithTag("detail_action_recurring").performClick()
        assertTrue(recurringToggled)

        composeRule.onNodeWithTag("detail_exclude_switch").performScrollTo().performClick()
        assertTrue(excludeToggled)

        composeRule.onNodeWithTag("detail_delete_button").performScrollTo().performClick()
        assertFalse(deleted)
        composeRule.onNodeWithTag("detail_confirm_delete_button").performScrollTo().performClick()
        assertTrue(deleted)
    }

    @Test
    fun assignCategoryActionSheet_updatesCategoryAndAutoRule() {
        val expense = ExpenseEntity(
            id = 910L,
            amount = 450.0,
            merchantOrRecipient = "Sharma Store",
            category = "Food & Dining"
        )
        var assignedCat = ""
        var savedRule = true

        composeRule.setContent {
            MyApplicationTheme {
                AssignCategoryDialog(
                    expense = expense,
                    currency = "₹",
                    onAssign = { _, cat, _, rule ->
                        assignedCat = cat
                        savedRule = rule
                    },
                    onDismiss = {}
                )
            }
        }

        composeRule.onNodeWithTag("assign_category_bottom_drawer").assertIsDisplayed()
        composeRule.onNodeWithTag("choose_cat_Groceries").performClick()
        composeRule.onNodeWithTag("assign_auto_rule_switch").performScrollTo().performClick()
        composeRule.onNodeWithTag("save_category_assignment_button").performScrollTo().performClick()

        assertEquals("Groceries", assignedCat)
        assertFalse(savedRule)
    }

    @Test
    fun refundSettlementActionSheet_appliesHalfPresetAndSubmits() {
        val expense = ExpenseEntity(
            id = 911L,
            amount = 1480.0,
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
                    onConfirmSettlement = { confirmedAmount = it }
                )
            }
        }

        composeRule.onNodeWithTag("refund_settlement_bottom_sheet").assertIsDisplayed()
        composeRule.onNodeWithTag("refund_amount_input").performTextReplacement("9999")
        composeRule.onNodeWithText("Net Spend Counted").assertDoesNotExist()
        composeRule.onNodeWithTag("refund_apply_button").performScrollTo().performClick()
        composeRule.onNodeWithText("Enter an amount from ₹0 to ₹1,480.00.").assertIsDisplayed()
        assertEquals(-1.0, confirmedAmount, 0.01)
        composeRule.onNodeWithTag("refund_clear_button").performScrollTo().performClick()
        composeRule.onNodeWithTag("refund_settlement_bottom_sheet").assertIsDisplayed()
        assertEquals(-1.0, confirmedAmount, 0.01)

        composeRule.onNodeWithTag("refund_preset_50%").performScrollTo().performClick()
        composeRule.onNodeWithTag("refund_apply_button").performScrollTo().performClick()

        assertEquals(740.0, confirmedAmount, 0.01)
    }

    @Test
    fun merchantDetailActionSheet_rendersHistoryAndTogglesVendorRules() {
        val tx = ExpenseEntity(
            id = 912L,
            amount = 640.0,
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
                    expenses = listOf(tx),
                    onDismiss = {},
                    onToggleBlacklist = { toggledBlacklist = true },
                    onToggleRecurring = { _, isRec -> toggledRecurring = isRec }
                )
            }
        }

        composeRule.onNodeWithTag("merchant_detail_sheet").assertIsDisplayed()
        composeRule.onNodeWithTag("merchant_recurring_button").performClick()
        composeRule.onNodeWithTag("merchant_blacklist_button").performClick()

        assertTrue(toggledRecurring)
        assertTrue(toggledBlacklist)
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
                    onSave = {},
                    onDelete = { deletedId = it },
                    onDismiss = {}
                )
            }
        }

        composeRule.onNodeWithTag("instrument_editor_sheet").assertIsDisplayed()
        composeRule.onNodeWithTag("instrument_new_marker_input").performTextInput("VM-HDFCBK")
        composeRule.onNodeWithTag("instrument_add_marker_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("VM-HDFCBK").assertIsDisplayed()

        composeRule.onNodeWithTag("instrument_delete_button").performScrollTo().performClick()
        assertEquals(-1L, deletedId)
        composeRule.onNodeWithTag("instrument_confirm_delete_button").performScrollTo().performClick()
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
        composeRule.onNodeWithTag("manual_type_P2P").performClick()
        composeRule.onNodeWithTag("manual_amount_input").performTextReplacement("1250")
        composeRule.onNodeWithTag("manual_merchant_input").performTextReplacement("Rahul")
        composeRule.onNodeWithTag("manual_amount_input").assertTextContains("1250")
        composeRule.onNodeWithTag("manual_merchant_input").assertTextContains("Rahul")
        composeRule.onNodeWithTag("save_manual_expense_button").performScrollTo().performClick()

        composeRule.waitUntil(timeoutMillis = 5_000) { addedAmount > 0.0 }
        assertEquals(1250.0, addedAmount, 0.01)
        assertEquals("Rahul", addedMerchant)
        assertEquals("Transfers", addedCategory)
        assertEquals(ExpenseType.P2P, addedType)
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
        composeRule.onNodeWithText("Add Transaction").performClick()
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
                    savingsGoal = 20000.0,
                    selectedMonthKey = "2026-12",
                    last12Months = listOf(
                        MonthAnalytics("2026-12", "Dec 2026", "Dec", 2026, 12, 799.0, 50000.0, 49201.0, false, 98.4)
                    ),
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
                    categoryLimits = mapOf("Food & Dining" to 6000.0),
                    blacklistedMerchants = setOf("CRED Club"),
                    isNotificationActive = true,
                    onUpdateCurrency = {},
                    onUpdateSalary = {},
                    onUpdateSavingsGoal = {},
                    onUpdateBudget = {},
                    onUpdateApiKey = {},
                    onUpdateCategoryLimits = {},
                    onAddBlacklistedMerchant = {},
                    onRemoveBlacklistedMerchant = {},
                    onToggleNotification = {},
                    onClearAll = { cleared = true },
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

        // Open AI sheet and toggle AICore switch
        composeRule.onNodeWithTag("settings_full_window")
            .performScrollToNode(hasTestTag("settings_row_ai"))
        composeRule.onNodeWithTag("settings_row_ai").performClick()
        composeRule.onNodeWithTag("settings_sheet_ai").assertIsDisplayed()
        composeRule.onNodeWithTag("toggle_on_device_ai").performClick()
        assertTrue(aiCoreForced)
        composeRule.onNodeWithText("Save AI Settings").performClick()

        composeRule.onNodeWithTag("settings_full_window")
            .performScrollToNode(hasTestTag("settings_row_demo_transactions"))
        composeRule.onNodeWithText("Review demo transactions").performClick()
        composeRule.onNodeWithText("Remove demo transactions?").assertIsDisplayed()
        assertTrue(removedSamples.isEmpty())
        composeRule.onNodeWithText("Remove demo transactions").performClick()
        assertEquals(listOf(77L), removedSamples)

        // Scroll to Clear All and verify 2-step inline confirmation
        composeRule.onNodeWithTag("settings_full_window")
            .performScrollToNode(hasTestTag("settings_row_clear_all"))
        composeRule.onNodeWithTag("settings_row_clear_all").performClick()
        assertFalse(cleared)
        composeRule.onNodeWithTag("settings_confirm_clear_all").performClick()
        assertTrue(cleared)
    }

    @Test
    fun settingsVaultExport_requiresEightCharPassphrase_andRulesUseTwoStepDelete() {
        var exportedPass = ""
        var deletedInstrumentId = -1L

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
                    onUpdateCurrency = {},
                    onUpdateSalary = {},
                    onUpdateSavingsGoal = {},
                    onUpdateBudget = {},
                    onUpdateApiKey = {},
                    onUpdateCategoryLimits = {},
                    onAddBlacklistedMerchant = {},
                    onRemoveBlacklistedMerchant = {},
                    onToggleNotification = {},
                    onClearAll = {},
                    onNavigateBack = {},
                    onTriggerBackupExport = { exportedPass = it },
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
        composeRule.onNodeWithTag("settings_confirm_delete_instrument_11").performClick()
        assertEquals(11L, deletedInstrumentId)
        composeRule.onNodeWithTag("settings_sheet_instruments").assertIsDisplayed()

        // Close sheet, open Vault, verify 8-char export guardrail
        composeRule.onNodeWithContentDescription("Close").performClick()
        composeRule.onNodeWithTag("settings_full_window")
            .performScrollToNode(hasTestTag("settings_row_vault"))
        composeRule.onNodeWithTag("settings_row_vault").performClick()
        composeRule.onNodeWithText("Backup Encrypted Vault").performClick()
        composeRule.onNodeWithTag("vault_passphrase_input").performTextInput("1234")
        composeRule.onNodeWithTag("vault_submit_button").assertIsNotEnabled()
        composeRule.onNodeWithTag("vault_passphrase_input").performTextReplacement("12345678")
        composeRule.onNodeWithTag("vault_submit_button").assertIsNotEnabled()
        composeRule.onNodeWithTag("vault_confirm_passphrase_input").performTextInput("12345678")
        composeRule.onNodeWithTag("vault_submit_button").assertIsEnabled().performClick()
        assertEquals("12345678", exportedPass)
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
