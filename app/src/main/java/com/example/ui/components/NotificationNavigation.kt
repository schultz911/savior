package com.example.ui.components

import android.content.Intent
import androidx.compose.runtime.*
import com.example.MainActivity
import com.example.MainActivity.Companion.EXTRA_ASSIGN_CATEGORY_EXPENSE_ID
import com.example.MainActivity.Companion.EXTRA_DUPLICATE_EXPENSE_IDS
import com.example.MainActivity.Companion.EXTRA_IDENTIFY_INSTRUMENT_EXPENSE_ID
import com.example.MainActivity.Companion.EXTRA_IDENTIFY_TRANSFER_EXPENSE_ID
import com.example.MainActivity.Companion.EXTRA_LEDGER_CATEGORY
import com.example.MainActivity.Companion.EXTRA_LEDGER_MONTH
import com.example.MainActivity.Companion.EXTRA_NAVIGATE_TAB
import com.example.MainActivity.Companion.EXTRA_OPEN_TRANSACTION_ID
import com.example.MainActivity.Companion.EXTRA_SHOW_MANUAL_ADD
import com.example.MainActivity.Companion.EXTRA_SHOW_RECURRING_COMMITMENTS
import com.example.MainActivity.Companion.EXTRA_TRIGGER_SYNC
import com.example.MainActivity.Companion.TAB_ANALYTICS
import com.example.engine.SpendLedger
import com.example.ui.ExpenseViewModel
import com.example.ui.SavioScreenTab

@Composable
internal fun NotificationNavigation(
    notificationIntent: Intent?,
    isVaultLocked: Boolean,
    draftGuard: NotificationDraftGuard,
    viewModel: ExpenseViewModel,
    sheets: TransactionSheetsState,
    instrumentSession: InstrumentSession,
    normalizedBlacklist: Set<String>,
    currency: String,
    onNotificationHandled: (Intent) -> Unit,
    clearOtherDialogs: () -> Unit
) {
    val manualEntry = viewModel.manualEntry
    var confirmNavigation by remember(notificationIntent) { mutableStateOf(false) }
    var discardApproved by remember(notificationIntent) { mutableStateOf(false) }
    LaunchedEffect(notificationIntent, isVaultLocked, discardApproved) {
        val route = notificationIntent ?: return@LaunchedEffect
        if (isVaultLocked) return@LaunchedEffect

        val addSpend = route.action == MainActivity.ACTION_ADD_SPEND || route.getBooleanExtra(EXTRA_SHOW_MANUAL_ADD, false)
        val showAnalytics = route.getStringExtra(EXTRA_NAVIGATE_TAB) == TAB_ANALYTICS ||
            route.getIntExtra("extra_open_tab", -1) == 1 ||
            route.getStringExtra("extra_open_tab") == "ANALYTICS"
        if (!discardApproved && draftGuard.dirtyForms > 0) {
            confirmNavigation = true
            return@LaunchedEffect
        }
        if (discardApproved) draftGuard.discard()

        clearOtherDialogs()
        sheets.selectedMerchantForSheet = null
        manualEntry.showManualSms = false
        manualEntry.editingSmsDraft = null
        manualEntry.showSmsDraftChoice = false
        manualEntry.showManualAddDialog = false
        manualEntry.parsedManualSms = null
        manualEntry.reviewFields = null
        sheets.assignCategoryTargetExpense = null
        sheets.detailTargetExpense = null
        sheets.refundTargetExpense = null
        instrumentSession.rule = null
        sheets.identifyTransferTargetExpense = null
        sheets.duplicateResolutionExpenses = emptyList()
        sheets.showRecurringCommitmentsSheet = false

        viewModel.setTab(if (showAnalytics && !addSpend) SavioScreenTab.ANALYTICS else SavioScreenTab.DASHBOARD)
        route.getStringExtra(EXTRA_LEDGER_MONTH)?.let(viewModel::selectMonth)

        val expenseRoute = listOf(
            EXTRA_OPEN_TRANSACTION_ID, EXTRA_ASSIGN_CATEGORY_EXPENSE_ID,
            EXTRA_IDENTIFY_INSTRUMENT_EXPENSE_ID, EXTRA_IDENTIFY_TRANSFER_EXPENSE_ID
        ).firstOrNull(route::hasExtra)
        when {
            addSpend -> manualEntry.openManualAdd()
            route.getBooleanExtra(EXTRA_TRIGGER_SYNC, false) -> viewModel.syncSmsInbox()
            expenseRoute != null -> {
                val id = route.getLongExtra(expenseRoute, -1L)
                val expense = if (id > 0) viewModel.getExpensesByIds(listOf(id))
                    .firstOrNull { !SpendLedger.isBlacklisted(it.merchantOrRecipient, normalizedBlacklist) } else null
                if (expense != null) {
                    viewModel.selectMonth(expense.monthKey)
                    when (expenseRoute) {
                        EXTRA_OPEN_TRANSACTION_ID -> sheets.detailTargetExpense = expense
                        EXTRA_ASSIGN_CATEGORY_EXPENSE_ID -> sheets.assignCategoryTargetExpense = expense
                        EXTRA_IDENTIFY_INSTRUMENT_EXPENSE_ID ->
                            instrumentSession.rule = com.example.util.InstrumentResolver.draftRuleFromExpense(expense)
                        EXTRA_IDENTIFY_TRANSFER_EXPENSE_ID -> sheets.identifyTransferTargetExpense = expense
                    }
                }
            }
            route.hasExtra(EXTRA_DUPLICATE_EXPENSE_IDS) -> {
                val ids = route.getLongArrayExtra(EXTRA_DUPLICATE_EXPENSE_IDS)?.toList().orEmpty()
                if (ids.size >= 2) {
                    val rows = viewModel.getExpensesByIds(ids)
                    if (rows.size == ids.size && com.example.engine.SpendLedger.validDuplicateGroup(
                            rows, ids.first(), currency, normalizedBlacklist)) {
                        viewModel.selectMonth(rows.first { it.id == ids.first() }.monthKey)
                        sheets.duplicatePrimaryId = ids.first()
                        sheets.duplicateResolutionExpenses = rows
                    }
                }
            }
            route.hasExtra(EXTRA_LEDGER_CATEGORY) -> {
                viewModel.clearAllFilters()
                viewModel.setCategoryFilter(route.getStringExtra(EXTRA_LEDGER_CATEGORY))
            }
            route.getBooleanExtra(EXTRA_SHOW_RECURRING_COMMITMENTS, false) -> {
                sheets.showRecurringCommitmentsSheet = true
            }
        }
        onNotificationHandled(route)
    }

    if (!isVaultLocked && confirmNavigation && notificationIntent != null) {
        val route = notificationIntent
        val destination = when {
            route.action == MainActivity.ACTION_ADD_SPEND || route.getBooleanExtra(EXTRA_SHOW_MANUAL_ADD, false) -> "Add transaction"
            route.hasExtra(EXTRA_OPEN_TRANSACTION_ID) -> "Transaction Details"
            route.hasExtra(EXTRA_ASSIGN_CATEGORY_EXPENSE_ID) -> "Assign Category"
            route.hasExtra(EXTRA_IDENTIFY_INSTRUMENT_EXPENSE_ID) -> "Configure Instrument"
            route.hasExtra(EXTRA_IDENTIFY_TRANSFER_EXPENSE_ID) -> "Identify Unknown Transfer"
            route.hasExtra(EXTRA_DUPLICATE_EXPENSE_IDS) -> "duplicate review"
            route.getBooleanExtra(EXTRA_SHOW_RECURRING_COMMITMENTS, false) -> "Subscription & Bill Radar"
            route.getStringExtra(EXTRA_NAVIGATE_TAB) == TAB_ANALYTICS ||
                route.getIntExtra("extra_open_tab", -1) == 1 ||
                route.getStringExtra("extra_open_tab") == "ANALYTICS" -> "Analytics"
            else -> "Ledger"
        }
        com.example.ui.components.SavioDeleteConfirmation(
            title = "Discard unsaved changes?",
            message = "Opening $destination will discard your edits.",
            dismissLabel = "Keep editing",
            confirmLabel = "Discard and open $destination",
            onDismiss = {
                confirmNavigation = false
                onNotificationHandled(route)
            },
            onConfirm = {
                confirmNavigation = false
                discardApproved = true
            }
        )
    }
}
