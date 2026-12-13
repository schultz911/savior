package com.example

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import com.example.data.ExpenseEntity
import com.example.engine.PredictedRecurringBill
import com.example.engine.SpendLedger.ConversionCoverage
import com.example.ui.components.*
import com.example.ui.models.InstrumentSpendSummary
import com.example.ui.models.InstrumentType
import com.example.ui.theme.MyApplicationTheme
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.captureRoboImage
import java.util.Calendar
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "en-rUS-w390dp-h844dp-normal-port-xhdpi", sdk = [34])
class SurfaceScreenshotTest {
    @get:Rule val compose = createComposeRule()
    // A local wall time keeps the rendered date identical on UTC CI and developer machines.
    private val purchaseTime = Calendar.getInstance().apply {
        clear()
        set(2025, Calendar.SEPTEMBER, 2, 5, 30)
    }.timeInMillis
    private val purchase = ExpenseEntity(id = 1, amount = 800.0, refundedAmount = 150.0,
        merchantOrRecipient = "Central Market Shopping Center West", category = "Groceries",
        accountInfo = "Travel rewards credit card ••4823", timestamp = purchaseTime, monthKey = "2025-09")
    private val pending = purchase.copy(id = 2, amount = 0.0, sourceAmount = 1252.70,
        sourceCurrency = "USD", refundedAmount = 0.0, category = "Shopping")

    private fun capture(name: String, dark: Boolean, tag: String? = null, content: @Composable () -> Unit) {
        compose.setContent { MyApplicationTheme(darkTheme = dark) { content() } }
        compose.waitForIdle()
        val node = if (tag == null) compose.onRoot() else compose.onNodeWithTag(tag)
        // Match the greeting snapshot's tolerance for native rendering across CI and macOS.
        node.captureRoboImage(
            filePath = "src/test/screenshots/${name}_${if (dark) "dark" else "light"}.png",
            roborazziOptions = RoborazziOptions(
                compareOptions = RoborazziOptions.CompareOptions(changeThreshold = 0.02f)
            )
        )
    }

    private fun ledger(dark: Boolean) = capture("ledger", dark) {
        Surface { Column {
            TransactionItemCard(purchase)
            TransactionItemCard(pending)
        } }
    }

    private fun analytics(dark: Boolean) = capture("analytics", dark) {
        Surface { Column {
            CategoryWiseBarGraph("2025-09", listOf(purchase, pending), "₹", currentCoverage = ConversionCoverage.PARTIAL)
        } }
    }

    private fun settings(dark: Boolean) = capture("targets", dark, "settings_sheet_income") {
        IncomeTargetsActionSheet(IncomeTargetsDraft("CA$", 99999999.99, 1234567.89, 12345678.90), { _, _, _, _ -> }, {})
    }

    private fun details(dark: Boolean) = capture("details", dark, "transaction_details_bottom_drawer") {
        TransactionDetailBottomSheet(pending.copy(sender = "BANK", rawBody = "USD 1252.70 spent at Central Market."),
            "₹", true, "2 Sep 2025", false,
            com.example.ui.theme.SavioAccentText, {}, {}, {}, onDelete = {}, onEditMerchant = { _, _ -> })
    }

    private fun refund(dark: Boolean) = capture("refund", dark, "refund_settlement_bottom_sheet") {
        RefundSettlementDialog(purchase, "₹", {}, { 100.0 }) { _, _ -> }
    }

    @Test fun categoryPicker() = capture("categories", false, "assign_category_bottom_drawer") {
        AssignCategoryDialog(purchase, "₹", { _, _, _, _, _ -> }, {})
    }

    @Test fun spendBreakup() = capture("breakup", false) {
        SpendBreakupPieChartCard(
            listOf(purchase, purchase.copy(id = 3, category = "Shopping", amount = 420.0, refundedAmount = 0.0)),
            "₹", categoryLimits = mapOf("Groceries" to 800.0), onSetCategoryLimit = { _, _ -> }
        )
    }

    @Test
    @Config(qualifiers = "en-rUS-w500dp-h844dp-normal-port-xhdpi")
    fun instruments() = capture("instruments", false) {
        InstrumentLiquidityCard(
            listOf(
                InstrumentSpendSummary("Travel rewards ••4823", InstrumentType.CARD, 650.0, 1, 100.0),
                InstrumentSpendSummary("Credit Card Bills", InstrumentType.CARD, 7500.0, 2, 0.0),
                InstrumentSpendSummary("Cash", InstrumentType.OTHER, 0.0, 1, 0.0)
            ), null, {}, "₹", onEditInstrument = {}
        )
    }

    @Test fun manualEntry() = capture("add", false, "manual_add_expense_bottom_sheet") {
        ManualAddExpenseDialog("₹", { _, _, _, _, _ -> }, {})
    }

    @Test fun radar() = capture("radar", false, "recurring_commitments_sheet") {
        val bill = PredictedRecurringBill(
            merchant = "Broadband", expectedAmount = 899.0, currency = "₹",
            category = "Bills & Utilities", typicalDayOfMonth = 1,
            isPaidThisMonth = false, lastPaidTimestamp = 0L, expenseId = 1L
        )
        RecurringCommitmentsSheet(
            bills = listOf(bill, bill.copy(merchant = "Music", typicalDayOfMonth = 3, expenseId = 2L),
                bill.copy(merchant = "Gym", isPaidThisMonth = true, lastPaidTimestamp = purchaseTime, expenseId = 3L)),
            currency = "₹", onDismiss = {}, selectedMonthKey = "2025-09", dayMillis = purchaseTime,
            onRemoveRecurringBill = {}, onReconcileBill = { _, _, _, _ -> }
        )
    }

    @Test fun ledgerLight() = ledger(false)
    @Test fun ledgerDark() = ledger(true)
    @Test fun analyticsLight() = analytics(false)
    @Test fun analyticsDark() = analytics(true)
    @Test fun settingsLight() = settings(false)
    @Test fun settingsDark() = settings(true)
    @Test fun detailsLight() = details(false)
    @Test fun detailsDark() = details(true)
    @Test fun refundLight() = refund(false)
    @Test fun refundDark() = refund(true)
}
