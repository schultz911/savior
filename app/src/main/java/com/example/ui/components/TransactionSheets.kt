package com.example.ui.components

import androidx.compose.runtime.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.ExpenseEntity
import com.example.engine.RecurringDetectionEngine
import com.example.ui.ExpenseViewModel

internal class TransactionSheetsState {
    var selectedMerchantForSheet by mutableStateOf<String?>(null)
    var showRecurringCommitmentsSheet by mutableStateOf(false)
    var detailTargetExpense by mutableStateOf<ExpenseEntity?>(null)
    var refundTargetExpense by mutableStateOf<ExpenseEntity?>(null)
    var assignCategoryTargetExpense by mutableStateOf<ExpenseEntity?>(null)
    var identifyTransferTargetExpense by mutableStateOf<ExpenseEntity?>(null)
    var duplicatePrimaryId by mutableStateOf<Long?>(null)
    var duplicateResolutionExpenses by mutableStateOf<List<ExpenseEntity>>(emptyList())
}

@Composable
internal fun TransactionSheets(
    sheets: TransactionSheetsState,
    viewModel: ExpenseViewModel,
    sharedCardActions: TransactionCardActions,
    currency: String,
    today: Long,
    selectedMonthKey: String,
    recurringSummary: RecurringDetectionEngine.BillSummary,
    monthActuals: List<ExpenseEntity>,
    blacklistedMerchants: Set<String>,
    isBlacklistedLookup: (String) -> Boolean
) {
    sheets.detailTargetExpense?.let { target ->
        val ledger by viewModel.allExpenses.collectAsStateWithLifecycle()
        val rules by viewModel.allInstrumentRules.collectAsStateWithLifecycle()
        val expense = ledger.firstOrNull { it.id == target.id } ?: target
        TransactionDetailActionsSheet(
            expense = expense,
            currency = currency,
            isBlacklisted = isBlacklistedLookup(expense.merchantOrRecipient),
            isInstrumentUnregistered = com.example.util.InstrumentResolver.isUnidentified(expense, rules),
            actions = sharedCardActions,
            onDismiss = { sheets.detailTargetExpense = null },
            onOpenRefundSettlement = { sheets.refundTargetExpense = expense }
        )
    }

    sheets.refundTargetExpense?.let { expense ->
        RefundSettlementDialog(
            expense = expense,
            currency = currency,
            linkedRefundMinimum = sharedCardActions.linkedRefundMinimum,
            onDismiss = { sheets.refundTargetExpense = null },
            onConfirmSettlement = { amount, minimum -> sharedCardActions.onUpdateRefundSettlement?.invoke(expense, amount, minimum) }
        )
    }

    // Assign Category Dialog
    sheets.assignCategoryTargetExpense?.let { targetExpense ->
        AssignCategoryDialog(
            expense = targetExpense,
            currency = currency,
            onAssign = { id, newCategory, alias, saveAsRule, reviewed ->
                viewModel.assignCategory(id, newCategory, alias, saveAsRule, reviewed, targetExpense)
                sheets.assignCategoryTargetExpense = null
            },
            onDismiss = { sheets.assignCategoryTargetExpense = null }
        )
    }

    // Native Merchant Intelligence & Drilldown Sheet
    sheets.selectedMerchantForSheet?.takeUnless(isBlacklistedLookup)?.let { merchant ->
        val allExpensesForSheet by viewModel.allExpenses.collectAsStateWithLifecycle()
        val actuals by viewModel.actualExpenses.collectAsStateWithLifecycle()
        val merchantExpenses = remember(merchant, allExpensesForSheet) {
            allExpensesForSheet.filter { it.merchantOrRecipient.equals(merchant, ignoreCase = true) }
        }
        MerchantDetailSheet(
            dayMillis = today - 1L,
            merchantName = merchant,
            currency = currency,
            isBlacklisted = viewModel.isBlacklistedMerchant(merchant, blacklistedMerchants),
            expenses = merchantExpenses,
            actuals = remember(merchant, actuals) {
                actuals.filter { it.merchantOrRecipient.equals(merchant, ignoreCase = true) }
            },
            onDismiss = { sheets.selectedMerchantForSheet = null },
            onToggleBlacklist = {
                sheets.selectedMerchantForSheet = null
                viewModel.blacklistMerchant(it)
            },
            onToggleRecurring = { m, isRec -> viewModel.toggleRecurringForMerchant(m, isRec) }
        )
    }

    // Interactive Subscription Radar & Recurring Commitments Sheet
    if (sheets.showRecurringCommitmentsSheet) {
        RecurringCommitmentsSheet(
            dayMillis = today - 1L,
            bills = recurringSummary.bills,
            selectedMonthKey = selectedMonthKey,
            currency = currency,
            pendingCount = recurringSummary.pendingCount,
            currentMonthExpenses = monthActuals.filterNot { isBlacklistedLookup(it.merchantOrRecipient) },
            onDismiss = { sheets.showRecurringCommitmentsSheet = false },
            onRemoveRecurringBill = { viewModel.removeRecurringBill(it, selectedMonthKey) },
            onReconcileBill = { bill, tx, saveRule, reviewed ->
                viewModel.reconcileRecurringBill(bill, tx, saveRule, reviewed)
            }
        )
    }

    // Duplicate Spend Resolution Modal
    if (sheets.duplicateResolutionExpenses.isNotEmpty()) {
        DuplicateSpendResolutionSheet(
            duplicates = sheets.duplicateResolutionExpenses,
            currency = currency,
            onKeepSelected = { keepId, deleteIds ->
                viewModel.deleteExpenses(deleteIds, duplicateKeepId = keepId, duplicatePrimaryId = sheets.duplicatePrimaryId)
                sheets.duplicateResolutionExpenses = emptyList()
            },
            onKeepAll = { sheets.duplicateResolutionExpenses = emptyList() },
            onDismiss = { sheets.duplicateResolutionExpenses = emptyList() }
        )
    }

    // Unknown Account Transfer Resolution Sheet
    sheets.identifyTransferTargetExpense?.let { targetTransfer ->
        UnknownTransferSheet(
            expense = targetTransfer,
            currency = currency,
            onResolve = { isSelf, displayName, matchPattern, saveRule, reviewed ->
                viewModel.resolveUnknownTransfer(
                    expenseId = targetTransfer.id,
                    isSelf = isSelf,
                    displayName = displayName,
                    matchPattern = matchPattern,
                    saveRule = saveRule, reviewed = reviewed, expected = targetTransfer
                )
                sheets.identifyTransferTargetExpense = null
            },
            onDismiss = { sheets.identifyTransferTargetExpense = null }
        )
    }
}
