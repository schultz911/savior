package com.example.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshots.SnapshotStateMap
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.InstrumentRuleEntity
import com.example.ui.ExpenseFilter
import com.example.ui.theme.GlassCardBg
import com.example.ui.theme.GlassCardBorder
import com.example.ui.theme.SavioAccentText
import com.example.ui.theme.SavioCreditViolet
import com.example.ui.theme.SavioEmerald
import com.example.ui.theme.SavioOnAccent
import com.example.ui.theme.SavioPillShape
import com.example.ui.theme.SavioSlateBody
import com.example.ui.theme.SavioSlateDark
import com.example.ui.theme.SavioSpendRose
import com.example.ui.theme.SavioSpendRoseBg
import com.example.ui.theme.SavioSpendRoseBorder
import com.example.ui.theme.SavioTransferIndigo

private val FilterChipGap = 6.dp
private val FilterEdgeFade = 8.dp

@Composable
internal fun TransactionSelectChip(
    isSelectionMode: Boolean,
    onEnterSelection: () -> Unit,
    onCancelSelection: () -> Unit,
    modifier: Modifier = Modifier,
    tagPrefix: String = ""
) {
    Surface(
        shape = SavioPillShape,
        color = if (isSelectionMode) SavioSpendRoseBg else GlassCardBg,
        border = BorderStroke(1.dp, if (isSelectionMode) SavioSpendRoseBorder else GlassCardBorder),
        modifier = modifier
            .clip(SavioPillShape)
            .clickable(
                role = Role.Button,
                onClick = if (isSelectionMode) onCancelSelection else onEnterSelection
            )
            .testTag("${tagPrefix}tx_select_chip")
    ) {
        Text(
            text = if (isSelectionMode) "Cancel" else "Select",
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
            color = if (isSelectionMode) SavioSpendRose else SavioSlateDark,
            modifier = Modifier.padding(horizontal = 11.dp, vertical = 5.dp)
        )
    }
}

@Composable
internal fun Modifier.filterChipScroll(scrollState: ScrollState): Modifier {
    val leadingFade by animateFloatAsState(
        targetValue = if (scrollState.viewportSize > 0 && scrollState.canScrollBackward) 1f else 0f,
        animationSpec = tween(durationMillis = 160),
        label = "filter_leading_fade"
    )
    val trailingFade by animateFloatAsState(
        targetValue = if (scrollState.viewportSize > 0 && scrollState.canScrollForward) 1f else 0f,
        animationSpec = tween(durationMillis = 160),
        label = "filter_trailing_fade"
    )
    return graphicsLayer {
        compositingStrategy = if (leadingFade > 0f || trailingFade > 0f) {
            CompositingStrategy.Offscreen
        } else {
            CompositingStrategy.Auto
        }
    }.drawWithCache {
        val width = FilterEdgeFade.toPx().coerceAtMost(size.width / 2f)
        val left = Brush.horizontalGradient(listOf(Color.Black, Color.Transparent), endX = width)
        val right = Brush.horizontalGradient(listOf(Color.Transparent, Color.Black), startX = size.width - width)
        val rtl = layoutDirection == LayoutDirection.Rtl
        onDrawWithContent {
            drawContent()
            // Erase only the outer edge of the chips, leaving the surface underneath intact.
            if (leadingFade > 0f) drawRect(if (rtl) right else left, alpha = leadingFade, blendMode = BlendMode.DstOut)
            if (trailingFade > 0f) drawRect(if (rtl) left else right, alpha = trailingFade, blendMode = BlendMode.DstOut)
        }
    }.horizontalScroll(scrollState)
}

@Composable
internal fun TransactionTypeFilters(
    selectedFilter: ExpenseFilter,
    onSelect: (ExpenseFilter) -> Unit,
    modifier: Modifier = Modifier,
    tagPrefix: String = ""
) {
    val scrollState = rememberScrollState()
    Row(
        modifier = modifier.fillMaxWidth().filterChipScroll(scrollState),
        horizontalArrangement = Arrangement.spacedBy(FilterChipGap),
        verticalAlignment = Alignment.CenterVertically
    ) {
        ExpenseFilter.entries.forEach { filter ->
            val isSelected = selectedFilter == filter
            val filterColor = when (filter) {
                ExpenseFilter.ALL -> SavioEmerald
                ExpenseFilter.SPENDS -> SavioSpendRose
                ExpenseFilter.TRANSFERS -> SavioTransferIndigo
                ExpenseFilter.CREDIT_CARDS -> SavioCreditViolet
                ExpenseFilter.SELF -> SavioAccentText
            }
            val containerColor = when {
                !isSelected -> GlassCardBg
                filter == ExpenseFilter.ALL -> SavioEmerald
                else -> filterColor.copy(alpha = 0.12f)
            }
            val labelColor = when {
                !isSelected -> SavioSlateBody
                filter == ExpenseFilter.ALL -> SavioOnAccent
                else -> filterColor
            }
            val borderColor = when {
                !isSelected -> GlassCardBorder
                filter == ExpenseFilter.ALL -> SavioEmerald
                else -> filterColor.copy(alpha = 0.35f)
            }

            Surface(
                shape = SavioPillShape,
                color = containerColor,
                border = BorderStroke(1.dp, borderColor),
                modifier = Modifier
                    .clip(SavioPillShape)
                    .selectable(
                        selected = isSelected,
                        role = Role.Tab,
                        onClick = { onSelect(filter) }
                    )
                    .testTag("${tagPrefix}filter_${filter.name}")
                    .revealSelectedChip(isSelected, scrollState)
            ) {
                Text(
                    text = filter.label,
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                        fontSize = 12.sp
                    ),
                    color = labelColor,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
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
