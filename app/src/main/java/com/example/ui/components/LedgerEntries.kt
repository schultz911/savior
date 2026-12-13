package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshots.SnapshotStateMap
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import com.example.data.InstrumentRuleEntity
import com.example.ui.ExpenseFilter
import com.example.ui.theme.GlassCardBg
import com.example.ui.theme.GlassCardBorder
import com.example.ui.theme.SavioEmerald
import com.example.ui.theme.SavioSlateBody
import com.example.ui.theme.SavioSpendRose
import com.example.ui.theme.SavioTransferIndigo

@Composable
internal fun TransactionTypeFilters(
    selectedFilter: ExpenseFilter,
    onSelect: (ExpenseFilter) -> Unit,
    modifier: Modifier = Modifier,
    tagPrefix: String = ""
) {
    // Measure the gap between visible chips, without Material’s 48 dp layout slots.
    CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides Dp.Unspecified) {
        FlowRow(
            modifier = modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(SelectorGap),
            horizontalArrangement = Arrangement.spacedBy(SelectorGap)
        ) {
            ExpenseFilter.entries.forEach { filter ->
                val isSelected = selectedFilter == filter
                val filterColor = when (filter) {
                    ExpenseFilter.ALL -> SavioEmerald
                    ExpenseFilter.SPENDS -> SavioSpendRose
                    ExpenseFilter.TRANSFERS -> SavioTransferIndigo
                    ExpenseFilter.CREDIT_CARDS -> com.example.ui.theme.SavioCreditViolet
                    ExpenseFilter.SELF -> com.example.ui.theme.SavioAccentText
                }

                FilterChip(
                    selected = isSelected,
                    onClick = { onSelect(filter) },
                    label = {
                        Text(
                            text = filter.label,
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium
                        )
                    },
                    shape = com.example.ui.theme.SavioPillShape,
                    colors = FilterChipDefaults.filterChipColors(
                        containerColor = GlassCardBg,
                        labelColor = SavioSlateBody,
                        selectedContainerColor = if (filter == ExpenseFilter.ALL) SavioEmerald else filterColor.copy(alpha = 0.12f),
                        selectedLabelColor = if (filter == ExpenseFilter.ALL) com.example.ui.theme.SavioOnAccent else filterColor
                    ),
                    border = FilterChipDefaults.filterChipBorder(
                        enabled = true,
                        selected = isSelected,
                        borderColor = GlassCardBorder,
                        selectedBorderColor = if (filter == ExpenseFilter.ALL) SavioEmerald else filterColor.copy(alpha = 0.35f)
                    ),
                    modifier = Modifier.testTag("${tagPrefix}filter_${filter.name}")
                )
            }
        }
    }
}

internal fun LazyListScope.ledgerEntries(
    entries: List<LedgerFlatEntry>,
    currency: String,
    instrumentRules: List<InstrumentRuleEntity>,
    isBlacklistedMerchant: ((String) -> Boolean)?,
    selectionMode: State<Boolean>?,
    selectionIds: SnapshotStateMap<Long, Unit>?,
    onToggleSelection: (Long) -> Unit,
    onEnterSelection: (Long?) -> Unit,
    cardActions: TransactionCardActions,
    rowModifier: Modifier = Modifier,
    keyPrefix: String = ""
) {
    items(
        items = entries,
        key = { "${keyPrefix}${it.stableKey}" },
        contentType = { if (it is LedgerFlatEntry.Header) "date_header" else "expense_row" }
    ) { entry ->
        when (entry) {
            is LedgerFlatEntry.Header -> {
                LedgerDateHeader(
                    label = entry.label,
                    coverage = entry.coverage,
                    netSpend = entry.netSpend,
                    currency = currency,
                    modifier = rowModifier
                )
            }
            is LedgerFlatEntry.RowItem -> {
                val expense = entry.expense
                val isUnregisteredInstrument = remember(expense, instrumentRules) {
                    com.example.util.InstrumentResolver.isUnidentified(expense, instrumentRules)
                }
                val isRowBlacklisted = remember(expense.merchantOrRecipient, isBlacklistedMerchant) {
                    isBlacklistedMerchant?.invoke(expense.merchantOrRecipient) ?: false
                }
                SelectableLedgerRow(selectionMode, selectionIds, expense.id) { selecting, selected ->
                    LedgerGroupedRow(
                        isFirstInGroup = entry.isFirstInGroup,
                        isLastInGroup = entry.isLastInGroup,
                        isSelected = selected,
                        modifier = rowModifier
                    ) {
                        TransactionItemCard(
                            expense = expense,
                            currency = currency,
                            isBlacklisted = isRowBlacklisted,
                            isSelectionMode = selecting,
                            isSelected = selected,
                            onToggleSelect = { onToggleSelection(expense.id) },
                            onEnterSelectionMode = if (selectionMode == null) null else { { onEnterSelection(expense.id) } },
                            isInstrumentUnregistered = isUnregisteredInstrument,
                            actions = cardActions,
                            inGroupedSheet = true
                        )
                    }
                }
            }
        }
    }
}
