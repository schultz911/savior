package com.example.ui.components

import androidx.compose.material3.minimumInteractiveComponentSize
import com.example.engine.SpendLedger
import com.example.engine.SpendLedger.ConversionCoverage

import androidx.compose.ui.text.style.TextDirection
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Block
import com.example.sms.SmsParser
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.EventBusy
import androidx.compose.material.icons.filled.EventRepeat
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.structuralEqualityPolicy
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.ExpenseEntity
import com.example.data.ExpenseType
import com.example.ui.theme.GlassCardBg
import com.example.ui.theme.GlassCardBorder
import com.example.ui.theme.GlassCardBorderSubtle
import com.example.ui.theme.GlassSurfaceTranslucent
import com.example.ui.theme.SavioBlacklistBg
import com.example.ui.theme.SavioBlacklistMuted
import com.example.ui.theme.SavioBlacklistRed
import com.example.ui.theme.SavioCreditViolet
import com.example.ui.theme.SavioCreditVioletBg
import com.example.ui.theme.SavioEmeraldBorder
import com.example.ui.theme.SavioEmeraldContainer
import com.example.ui.theme.SavioSlateBody
import com.example.ui.theme.SavioSlateDark
import com.example.ui.theme.SavioSlateMuted
import com.example.ui.theme.SavioSpendRose
import com.example.ui.theme.SavioInputShape
import com.example.ui.theme.SavioSpendRoseBg
import com.example.ui.theme.SavioTransferIndigo
import com.example.ui.theme.SavioTransferIndigoBg
import com.example.ui.theme.SavioTransferIndigoBorder
import java.util.Calendar
import java.util.Locale

internal val MERCHANT_PLACEHOLDER_NAMES = setOf(
    "merchant / payee",
    "transfer recipient",
    "unknown",
    "refund / reversal",
    "upi"
)

internal object sharedTransactionNumberFormatter {
    fun format(amount: Double) = com.example.util.Formatters.formatNumber(amount)
}

@androidx.compose.runtime.Immutable
data class LedgerDateGroup(
    val dateKey: Int,
    val label: String,
    val netSpend: Double,
    val expenses: List<ExpenseEntity>,
    val coverage: ConversionCoverage = ConversionCoverage.COMPLETE,
    val hasActuals: Boolean = true
)

@androidx.compose.runtime.Immutable
sealed interface LedgerFlatEntry {
    val stableKey: String

    @androidx.compose.runtime.Immutable
    data class Header(
        val dateKey: Int,
        val label: String,
        val netSpend: Double?,
        val coverage: ConversionCoverage = ConversionCoverage.COMPLETE
    ) : LedgerFlatEntry {
        override val stableKey: String = "date_hdr_$dateKey"
    }

    @androidx.compose.runtime.Immutable
    data class RowItem(
        val dateKey: Int,
        val expense: ExpenseEntity,
        val isFirstInGroup: Boolean,
        val isLastInGroup: Boolean
    ) : LedgerFlatEntry {
        override val stableKey: String = "tx_${expense.id}"
    }
}

fun flattenLedgerGroups(groups: List<LedgerDateGroup>): List<LedgerFlatEntry> {
    if (groups.isEmpty()) return emptyList()
    val result = ArrayList<LedgerFlatEntry>(groups.sumOf { it.expenses.size + 1 })
    for (group in groups) {
        result.add(LedgerFlatEntry.Header(group.dateKey, group.label, group.netSpend.takeIf { group.hasActuals }, group.coverage))
        val lastIdx = group.expenses.lastIndex
        group.expenses.forEachIndexed { idx, expense ->
            result.add(
                LedgerFlatEntry.RowItem(
                    dateKey = group.dateKey,
                    expense = expense,
                    isFirstInGroup = idx == 0,
                    isLastInGroup = idx == lastIdx
                )
            )
        }
    }
    return result
}

@Composable
fun LedgerDateHeader(
    label: String,
    netSpend: Double?,
    currency: String,
    modifier: Modifier = Modifier,
    coverage: ConversionCoverage = ConversionCoverage.COMPLETE
) {
    val totalLabel = remember(netSpend, currency) {
        val sym = if (currency.isNotBlank()) currency else "₹"
        if (netSpend == null) return@remember null
        if (netSpend < 0.0) {
            "Excess refunds −$sym${sharedTransactionNumberFormatter.format(-netSpend)}"
        } else if (netSpend > 0.0) {
            "-${sym}${sharedTransactionNumberFormatter.format(netSpend)}"
        } else {
            "${com.example.util.Formatters.formatCurrency(0.0, sym)} net"
        }
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = 4.dp, end = 4.dp, top = 8.dp, bottom = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = FontWeight.Bold,
                fontSize = 11.sp,
                letterSpacing = 0.6.sp
            ),
            color = SavioSlateMuted
        )
        if (totalLabel != null) Text(
            text = when (coverage) {
                ConversionCoverage.COMPLETE -> totalLabel
                ConversionCoverage.PARTIAL -> "Provisional · $totalLabel"
                ConversionCoverage.UNAVAILABLE -> "Net unavailable until conversion"
            },
            style = MaterialTheme.typography.labelSmall.copy(
                textDirection = TextDirection.Ltr,
                fontWeight = FontWeight.Bold,
                fontSize = 11.sp,
                fontFeatureSettings = "tnum"
            ),
            color = SavioSlateMuted
        )
    }
}

@Composable
internal fun SelectableLedgerRow(
    selectionMode: State<Boolean>?,
    selectionIds: androidx.compose.runtime.snapshots.SnapshotStateMap<Long, Unit>?,
    expenseId: Long,
    content: @Composable (selecting: Boolean, selected: Boolean) -> Unit
) {
    val selecting = selectionMode?.value == true
    val currentSelection by rememberUpdatedState(selectionIds)
    val selected by remember(expenseId) {
        derivedStateOf(structuralEqualityPolicy()) { currentSelection?.containsKey(expenseId) == true }
    }
    // The outer lazy item keeps its scroll identity. Recreate the row's rendering
    // subtree together so its outline, checkbox and tint cannot get out of sync.
    key(selecting, selected) {
        content(selecting, selected)
    }
}

@Composable
fun LedgerGroupedRow(
    isFirstInGroup: Boolean,
    isLastInGroup: Boolean,
    modifier: Modifier = Modifier,
    isSelected: Boolean = false,
    content: @Composable () -> Unit
) {
    val topRadius = if (isFirstInGroup) 18.dp else 0.dp
    val bottomRadius = if (isLastInGroup) 18.dp else 0.dp
    val shape = RoundedCornerShape(
        topStart = topRadius,
        topEnd = topRadius,
        bottomStart = bottomRadius,
        bottomEnd = bottomRadius
    )
    val borderColor = GlassCardBorder
    val outline = if (isSelected) {
        Modifier.border(1.5.dp, com.example.ui.theme.SavioAccentText, shape)
    } else {
        Modifier.drawWithContent {
            drawContent()
            val strokePx = 1.dp.toPx()
            val half = strokePx / 2f
            val r = 18.dp.toPx()
            val arcSize = Size(r * 2f - strokePx, r * 2f - strokePx)
            val stroke = Stroke(strokePx)
            val sideTop = if (isFirstInGroup) r else 0f
            val sideBottom = if (isLastInGroup) size.height - r else size.height
            drawLine(borderColor, Offset(half, sideTop), Offset(half, sideBottom), strokePx)
            drawLine(borderColor, Offset(size.width - half, sideTop), Offset(size.width - half, sideBottom), strokePx)
            if (isFirstInGroup) {
                drawLine(borderColor, Offset(r, half), Offset(size.width - r, half), strokePx)
                drawArc(borderColor, 180f, 90f, false, Offset(half, half), arcSize, style = stroke)
                drawArc(borderColor, 270f, 90f, false, Offset(size.width - r * 2f + half, half), arcSize, style = stroke)
            } else {
                drawLine(borderColor, Offset(0f, half), Offset(size.width, half), strokePx)
            }
            if (isLastInGroup) {
                drawLine(borderColor, Offset(r, size.height - half), Offset(size.width - r, size.height - half), strokePx)
                drawArc(borderColor, 90f, 90f, false, Offset(half, size.height - r * 2f + half), arcSize, style = stroke)
                drawArc(borderColor, 0f, 90f, false, Offset(size.width - r * 2f + half, size.height - r * 2f + half), arcSize, style = stroke)
            }
        }
    }
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(bottom = if (isLastInGroup) 6.dp else 0.dp)
            .then(outline),
        shape = shape,
        color = GlassCardBg
    ) {
        content()
    }
}

fun groupExpensesByDate(
    expenses: List<ExpenseEntity>,
    currency: String = expenses.firstOrNull()?.currency.orEmpty(),
    isBlacklisted: (String) -> Boolean
): List<LedgerDateGroup> {
    if (expenses.isEmpty()) return emptyList()

    val calendar = Calendar.getInstance()
    val todayYear = calendar.get(Calendar.YEAR)
    val todayDay = calendar.get(Calendar.DAY_OF_YEAR)
    calendar.add(Calendar.DAY_OF_YEAR, -1)
    val yesterdayYear = calendar.get(Calendar.YEAR)
    val yesterdayDay = calendar.get(Calendar.DAY_OF_YEAR)

    val buckets = LinkedHashMap<Int, MutableList<ExpenseEntity>>()
    val labels = HashMap<Int, String>()

    for (exp in expenses) {
        calendar.timeInMillis = exp.timestamp
        val year = calendar.get(Calendar.YEAR)
        val day = calendar.get(Calendar.DAY_OF_YEAR)
        val key = year * 1000 + day

        val list = buckets.getOrPut(key) {
            labels[key] = when {
                year == todayYear && day == todayDay -> "TODAY"
                year == yesterdayYear && day == yesterdayDay -> "YESTERDAY"
                year == todayYear -> com.example.util.Formatters.formatDate(exp.timestamp, "MMMd").uppercase(Locale.getDefault())
                else -> com.example.util.Formatters.formatDate(exp.timestamp, "yMMMd").uppercase(Locale.getDefault())
            }
            ArrayList()
        }
        list.add(exp)
    }

    val now = System.currentTimeMillis()
    return buckets.entries.map { (key, list) ->
        var rawNet = 0.0
        val actuals = list.filter { it.timestamp <= now }
        for (exp in actuals) {
            if (exp.hasDisplayAmount(currency) && exp.refundPurchaseId == null && !exp.isExcluded &&
                !isBlacklisted(exp.merchantOrRecipient) &&
                !exp.isSelfTransfer &&
                !exp.isCreditCardBill
            ) {
                rawNet += if (exp.isRefundOrReversal) -exp.amount else exp.netAmount
            }
        }
        LedgerDateGroup(
            dateKey = key,
            label = labels[key] ?: "",
            netSpend = com.example.util.Formatters.currencyDifference(rawNet, 0.0),
            coverage = SpendLedger.conversionCoverage(actuals, currency, isBlacklisted),
            expenses = list,
            hasActuals = actuals.isNotEmpty()
        )
    }
}

internal fun formatCardDate(timestamp: Long): String {
    val calendar = Calendar.getInstance()
    val currentYear = calendar.get(Calendar.YEAR)
    calendar.timeInMillis = timestamp
    val expenseYear = calendar.get(Calendar.YEAR)
    return if (expenseYear != currentYear) {
        com.example.util.Formatters.formatDate(timestamp, "yMMMdjm")
    } else {
        com.example.util.Formatters.formatDate(timestamp, "MMMdjm")
    }
}

private data class SwipeActionStyle(
    val bgColor: Color,
    val icon: ImageVector,
    val text: String,
    val tint: Color
)

@androidx.compose.runtime.Immutable
data class TransactionCardActions(
    val onDelete: (Long) -> Unit = {},
    val onAssignCategory: ((ExpenseEntity) -> Unit)? = null,
    val onToggleBlacklist: ((String) -> Unit)? = null,
    val onToggleExclude: ((Long, Boolean) -> Unit)? = null,
    val onToggleRecurring: ((Long, Boolean) -> Unit)? = null,
    val onOpenMerchantSheet: ((String) -> Unit)? = null,
    val onEditMerchant: ((id: Long, newMerchant: String) -> Unit)? = null,
    val onUpdateRefundSettlement: ((ExpenseEntity, Double, Double) -> Unit)? = null,
    val onIdentifyTransfer: ((ExpenseEntity) -> Unit)? = null,
    val linkedRefundMinimum: suspend (ExpenseEntity) -> Double = { 0.0 },
    val onAddInstrument: ((ExpenseEntity) -> Unit)? = null,
    val onOpenDetail: ((ExpenseEntity) -> Unit)? = null,
    val onOpenRefund: ((ExpenseEntity) -> Unit)? = null
)

@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun TransactionItemCard(
    expense: ExpenseEntity,
    currency: String = expense.currency,
    isBlacklisted: Boolean = false,
    isSelectionMode: Boolean = false,
    isSelected: Boolean = false,
    onToggleSelect: (() -> Unit)? = null,
    onEnterSelectionMode: (() -> Unit)? = null,
    actions: TransactionCardActions = TransactionCardActions(),
    isInstrumentUnregistered: Boolean = false,
    inGroupedSheet: Boolean = false,
    modifier: Modifier = Modifier
) {
    val onIdentifyTransfer = actions.onIdentifyTransfer
    val onAddInstrument = actions.onAddInstrument
    val onDelete = actions.onDelete
    val onAssignCategory = actions.onAssignCategory
    val onToggleExclude = actions.onToggleExclude.takeIf { expense.canEditSpendExclusion }
    val onToggleRecurring = actions.onToggleRecurring
    val onUpdateRefundSettlement = actions.onUpdateRefundSettlement
    var showDetailSheet by remember { mutableStateOf(false) }
    var showDeleteConfirmDialog by remember { mutableStateOf(false) }
    var showRefundSettlementDialog by remember { mutableStateOf(false) }
    fun openRefund() {
        actions.onOpenRefund?.invoke(expense) ?: run { showRefundSettlementDialog = true }
    }
    val haptic = LocalHapticFeedback.current
    val coroutineScope = rememberCoroutineScope()

    val density = LocalDensity.current
    var actionRowWidthPx by remember { mutableFloatStateOf(0f) }
    val horizontalPaddingPx = with(density) { 20.dp.toPx() }
    val extraSlackPx = with(density) { 20.dp.toPx() }
    val defaultMaxSlidePx = with(density) { 165.dp.toPx() }

    val currentExpense by rememberUpdatedState(expense)
    val currentOnToggleRecurring by rememberUpdatedState(onToggleRecurring)
    val currentOnToggleExclude by rememberUpdatedState(onToggleExclude)

    // Optimistic local state so swipe actions update the card immediately on release while Room persists.
    var isRecurringUi by remember(expense.id) { mutableStateOf(expense.isRecurring) }
    var isExcludedUi by remember(expense.id) { mutableStateOf(expense.isExcluded) }
    androidx.compose.runtime.LaunchedEffect(expense.id, expense.isRecurring) {
        isRecurringUi = expense.isRecurring
    }
    androidx.compose.runtime.LaunchedEffect(expense.id, expense.isExcluded) {
        isExcludedUi = expense.isExcluded
    }

    var swipeOffset by remember(expense.id) { mutableFloatStateOf(0f) }
    var rowWidth by remember(expense.id) { mutableIntStateOf(0) }
    var settleJob by remember(expense.id) { mutableStateOf<Job?>(null) }
    val canMarkRecurring = !isSelectionMode && onToggleRecurring != null &&
        (isRecurringUi || expense.canStartRecurring(currency))
    val canExclude = !isSelectionMode && onToggleExclude != null
    val dragState = rememberDraggableState { delta ->
        swipeOffset = (swipeOffset + delta).coerceIn(
            if (canExclude) -rowWidth.toFloat() else 0f,
            if (canMarkRecurring) rowWidth.toFloat() else 0f
        )
    }
    val swipeDirection by remember(expense.id) {
        derivedStateOf { swipeOffset.compareTo(0f) }
    }
    androidx.compose.runtime.LaunchedEffect(isSelectionMode) {
        if (isSelectionMode) {
            settleJob?.cancel()
            swipeOffset = 0f
        }
    }

    val numberFormatter = sharedTransactionNumberFormatter
    val effectiveCurrency = if (currency.isNotBlank()) currency else expense.currency
    val formattedAmount = formatTransactionAmount(expense, effectiveCurrency)
    val future by androidx.compose.runtime.produceState(expense.timestamp > System.currentTimeMillis(), expense.timestamp) {
        val wait = expense.timestamp - System.currentTimeMillis()
        value = wait > 0
        if (wait > 0) {
            kotlinx.coroutines.delay(wait)
            value = false
        }
    }
    val formattedDate = remember(expense.timestamp, java.util.TimeZone.getDefault()) { formatCardDate(expense.timestamp) }
    val (typeColor, typeBg) = transactionTypeColors(expense)

    Box(
        modifier = modifier.fillMaxWidth().drawWithContent { clipRect { this@drawWithContent.drawContent() } }
            .onSizeChanged { rowWidth = it.width }
            .draggable(
                state = dragState,
                orientation = Orientation.Horizontal,
                enabled = canMarkRecurring || canExclude,
                reverseDirection = LocalLayoutDirection.current == LayoutDirection.Rtl,
                onDragStarted = { settleJob?.cancel() },
                onDragStopped = {
                    val released = swipeOffset
                    val threshold = minOf(with(density) { 48.dp.toPx() }, rowWidth * 0.25f)
                    // Settle on every release independently of when the edited row comes back from Room.
                    settleJob = coroutineScope.launch {
                        animate(released, 0f, animationSpec = tween(160)) { value, _ ->
                            swipeOffset = value
                        }
                    }
                    if (threshold > 0f && abs(released) >= threshold) {
                        if (released > 0 && canMarkRecurring) {
                            isRecurringUi = !isRecurringUi
                            currentOnToggleRecurring?.invoke(currentExpense.id, isRecurringUi)
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        } else if (released < 0 && canExclude) {
                            isExcludedUi = !isExcludedUi
                            currentOnToggleExclude?.invoke(currentExpense.id, isExcludedUi)
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        }
                    }
                }
            )
    ) {
        val direction = if (isSelectionMode) 0 else swipeDirection
        if (direction != 0) {
            val alignment = if (direction > 0) Alignment.CenterStart else Alignment.CenterEnd
            val style = when {
                direction > 0 && isRecurringUi -> SwipeActionStyle(
                    SavioSpendRoseBg, Icons.Default.EventBusy, "Unmark recurring", SavioSpendRose
                )
                direction > 0 -> SwipeActionStyle(
                    SavioTransferIndigoBg, Icons.Default.EventRepeat, "Mark recurring", SavioTransferIndigo
                )
                isExcludedUi -> SwipeActionStyle(
                    SavioEmeraldContainer, Icons.Default.CheckCircle,
                    if (expense.isSelfTransfer || expense.isCreditCardBill) "Clear manual exclusion" else "Include in spend",
                    com.example.ui.theme.SavioAccentText
                )
                else -> SwipeActionStyle(
                    SavioBlacklistBg, Icons.Default.Block, "Exclude from spend", SavioBlacklistRed
                )
            }
            val backgroundShape = RoundedCornerShape(if (inGroupedSheet) 0.dp else 18.dp)
            Box(
                modifier = Modifier.matchParentSize()
                    .background(style.bgColor, backgroundShape)
                    .padding(horizontal = 20.dp),
                contentAlignment = alignment
            ) {
                Row(
                    modifier = Modifier.onSizeChanged { actionRowWidthPx = it.width.toFloat() },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (direction > 0) Icon(style.icon, null, Modifier.size(20.dp), tint = style.tint)
                    Text(style.text, style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = FontWeight.Bold
                    ), color = style.tint)
                    if (direction < 0) Icon(style.icon, null, Modifier.size(20.dp), tint = style.tint)
                }
            }
        }
        key(expense, effectiveCurrency, isBlacklisted, isInstrumentUnregistered) {
            val itemShape = if (inGroupedSheet) RoundedCornerShape(0.dp) else RoundedCornerShape(18.dp)
            val isIgnored = isExcludedUi || isBlacklisted
            val showTransferChip = !isSelectionMode && onIdentifyTransfer != null && SmsParser.isUnknownAccountTransfer(expense)
            val isUncategorized = expense.category.equals("Uncategorized", ignoreCase = true)

            val selectionColor = if (isSelected) SavioEmeraldContainer else GlassCardBg
            val slide = if (isSelectionMode) Modifier else Modifier.layout { measurable, constraints ->
                val placeable = measurable.measure(constraints)
                layout(placeable.width, placeable.height) {
                    val maxTravel = if (actionRowWidthPx > 0f) {
                        actionRowWidthPx + horizontalPaddingPx + extraSlackPx
                    } else defaultMaxSlidePx
                    val offset = swipeOffset
                    val bounded = offset.coerceIn(-maxTravel, maxTravel)
                    placeable.placeRelative((bounded + (offset - bounded) * 0.12f).roundToInt(), 0)
                }
            }
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("expense_card_${expense.id}")
                    .then(slide)
                    .clip(itemShape)
                    .then(
                        if (isSelectionMode) {
                            Modifier
                                .toggleable(value = isSelected, role = Role.Checkbox) { onToggleSelect?.invoke() }
                                .semantics {
                                    contentDescription = "${expense.merchantOrRecipient}, $formattedAmount, $formattedDate"
                                }
                        } else {
                            Modifier.combinedClickable(
                                onClick = { actions.onOpenDetail?.invoke(expense) ?: run { showDetailSheet = true } },
                                onDoubleClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    onAssignCategory?.invoke(expense)
                                },
                                onLongClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    if (onEnterSelectionMode != null) {
                                        onEnterSelectionMode()
                                    } else {
                                        showDeleteConfirmDialog = true
                                    }
                                }
                            )
                        }
                    ),
                shape = itemShape,
                colors = CardDefaults.cardColors(
                    containerColor = selectionColor
                ),
                elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                border = if (inGroupedSheet) {
                    null
                } else {
                    androidx.compose.foundation.BorderStroke(
                        width = if (isSelected) 1.5.dp else 1.dp,
                        color = if (isSelected) com.example.ui.theme.SavioAccentText else GlassCardBorder
                    )
                }
            ) {
                // Split Ticket Item Design: Upper wide merchant/amount zone + Lower tinted metadata footer
                Column(modifier = Modifier.fillMaxWidth()) {
                    val displayable = expense.hasDisplayAmount(effectiveCurrency)
                    val partialRefund = displayable && expense.isPartiallyRefunded
                    val primary = if (partialRefund)
                        "-$effectiveCurrency${numberFormatter.format(expense.netAmount)}" else formattedAmount
                    val note = if (displayable && expense.refundedAmount > 0)
                        "($effectiveCurrency${numberFormatter.format(expense.refundedAmount)} refunded)" else ""
                    val amountColumn: @Composable () -> Unit = {
                        // Right: Prominent Tabular Amount & Refund Settlement Note
                        Column(horizontalAlignment = Alignment.End) {
                            if (expense.isFullyRefunded && displayable) {
                                Text(
                                    text = formattedAmount,
                                    style = MaterialTheme.typography.titleSmall.copy(
                                        textDirection = TextDirection.Ltr,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 14.5.sp,
                                        fontFeatureSettings = "tnum",
                                        textDecoration = TextDecoration.LineThrough
                                    ),
                                    color = SavioSlateMuted
                                )
                                Text(
                                    text = "+${effectiveCurrency}${numberFormatter.format(expense.refundedAmount)}",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        textDirection = TextDirection.Ltr,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 10.5.sp,
                                        fontFeatureSettings = "tnum"
                                    ),
                                    color = com.example.ui.theme.SavioAccentText,
                                    modifier = if (isSelectionMode) Modifier else Modifier.clickable { openRefund() }
                                )
                            } else {
                                Text(
                                    text = primary,
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        textDirection = TextDirection.Ltr,
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 16.sp,
                                        letterSpacing = (-0.3).sp,
                                        fontFeatureSettings = "tnum",
                                        textDecoration = if (isIgnored) TextDecoration.LineThrough else TextDecoration.None
                                    ),
                                    color = if (isIgnored) SavioBlacklistMuted else typeColor
                                )
                                if (partialRefund) {
                                    Text(
                                        text = note,
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 10.5.sp,
                                            fontFeatureSettings = "tnum"
                                        ),
                                        color = com.example.ui.theme.SavioAccentText,
                                        modifier = if (isSelectionMode) Modifier else Modifier.clickable { openRefund() }
                                    )
                                }
                            }
                        }
                    }
                    TransactionHeader(primary, note, isSelectionMode) { stackAmount ->
                        if (isSelectionMode) {
                            androidx.compose.material3.Checkbox(
                                checked = isSelected,
                                onCheckedChange = null,
                                modifier = Modifier
                                    .padding(top = 2.dp)
                                    .size(24.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                        }

                        // Left: Full-width merchant/payee + status badge + timestamp
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = expense.merchantOrRecipient,
                                    style = MaterialTheme.typography.titleSmall.copy(
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 15.sp,
                                        lineHeight = 19.sp,
                                        textDecoration = if (isIgnored) TextDecoration.LineThrough else TextDecoration.None
                                    ),
                                    maxLines = if (isSelectionMode) Int.MAX_VALUE else 2,
                                    overflow = TextOverflow.Ellipsis,
                                    color = if (isIgnored) SavioBlacklistMuted else SavioSlateDark,
                                    modifier = Modifier.weight(1f, fill = false)
                                )

                                if (isIgnored) {
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = SavioBlacklistBg,
                                        border = androidx.compose.foundation.BorderStroke(1.dp, SavioBlacklistRed.copy(alpha = 0.4f))
                                    ) {
                                        Text(
                                            text = if (isExcludedUi) "Excluded" else "Blacklisted",
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 9.5.sp
                                            ),
                                            color = SavioBlacklistRed,
                                            maxLines = 1,
                                            softWrap = false,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                } else if (expense.isFullyRefunded) {
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = SavioEmeraldContainer,
                                        border = androidx.compose.foundation.BorderStroke(1.dp, SavioEmeraldBorder)
                                    ) {
                                        Text(
                                            text = if (expense.isReversal) "Reversed" else "Fully refunded",
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 10.sp
                                            ),
                                            color = com.example.ui.theme.SavioAccentText,
                                            maxLines = 1,
                                            softWrap = false,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                } else if (expense.isSelfTransfer || expense.isCreditCardBill) {
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = typeBg
                                    ) {
                                        Text(
                                            text = if (expense.isSelfTransfer) "Self" else "Card bill",
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontWeight = FontWeight.SemiBold,
                                                fontSize = 10.sp
                                            ),
                                            color = typeColor,
                                            maxLines = 1,
                                            softWrap = false,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(3.dp))

                            Text(
                                text = formattedDate,
                                style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.5.sp),
                                color = SavioSlateMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (stackAmount) amountColumn()
                        }
                        if (!stackAmount) {
                            Spacer(modifier = Modifier.width(12.dp))
                            amountColumn()
                        }
                    }

                    // Hairline-separated Metadata Footer Strip
                    androidx.compose.material3.HorizontalDivider(
                        thickness = 1.dp,
                        color = GlassCardBorderSubtle
                    )

                    FlowRow(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(if (isSelected) SavioEmeraldContainer.copy(alpha = 0.7f) else GlassSurfaceTranslucent)
                            .padding(horizontal = 14.dp, vertical = 7.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = expense.accountInfo.ifBlank { "Manual Entry" },
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 11.sp
                            ),
                            color = SavioSlateBody,
                            modifier = Modifier.align(Alignment.CenterVertically).padding(end = 8.dp)
                        )

                        FlowRow(
                            modifier = Modifier.align(Alignment.CenterVertically),
                            horizontalArrangement = Arrangement.spacedBy(7.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                            itemVerticalAlignment = Alignment.CenterVertically
                        ) {
                            if (future) {
                                Surface(shape = RoundedCornerShape(6.dp), color = SavioTransferIndigoBg) {
                                    Text("Future dated", style = MaterialTheme.typography.labelSmall,
                                        color = SavioTransferIndigo, modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp))
                                }
                            }
                            if (showTransferChip) {
                                Surface(
                                    shape = RoundedCornerShape(7.dp),
                                    color = SavioTransferIndigoBg,
                                    border = androidx.compose.foundation.BorderStroke(1.dp, SavioTransferIndigoBorder),
                                    modifier = Modifier.clickable { onIdentifyTransfer?.invoke(expense) }
                                ) {
                                    Text(
                                        text = "Name / Mark Self",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 10.sp
                                        ),
                                        color = SavioTransferIndigo,
                                        maxLines = 1,
                                        softWrap = false,
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                    )
                                }
                            }

                            if (isRecurringUi) {
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = SavioTransferIndigoBg
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.EventRepeat,
                                            contentDescription = null,
                                            tint = SavioTransferIndigo,
                                            modifier = Modifier.size(11.dp)
                                        )
                                        Spacer(modifier = Modifier.width(3.dp))
                                        Text(
                                            text = "Bill",
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 10.sp
                                            ),
                                            color = SavioTransferIndigo,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }

                            Text(
                                text = expense.category,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = if (isUncategorized) FontWeight.Bold else FontWeight.Medium,
                                    fontSize = 11.5.sp
                                ),
                                color = if (isUncategorized) SavioSpendRose else SavioSlateMuted,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .then(
                                        if (isSelectionMode) Modifier else Modifier.clickable { onAssignCategory?.invoke(expense) }.minimumInteractiveComponentSize()
                                    )
                                    .padding(horizontal = 3.dp, vertical = 1.dp)
                            )
                        }
                    }
                }
            }
        }
    }

    if (showDeleteConfirmDialog) {
        SavioDeleteConfirmation(
            title = "Delete transaction?",
            confirmLabel = "Delete transaction",
            deletingIds = setOf(expense.id),
            message = "Remove this transaction from your ledger.",
            onDismiss = { showDeleteConfirmDialog = false },
            onConfirm = {
                showDeleteConfirmDialog = false
                onDelete(expense.id)
            }
        ) {
            DeletePurchasePreview(expense, formattedDate, formattedAmount)
        }
    }

    if (showDetailSheet) {
        TransactionDetailActionsSheet(
            expense = expense,
            currency = effectiveCurrency,
            isBlacklisted = isBlacklisted,
            isInstrumentUnregistered = isInstrumentUnregistered,
            actions = actions,
            onDismiss = { showDetailSheet = false },
            onOpenRefundSettlement = { openRefund() }
        )
    }

    if (showRefundSettlementDialog) {
        RefundSettlementDialog(
            expense = expense,
            currency = effectiveCurrency,
            linkedRefundMinimum = actions.linkedRefundMinimum,
            onDismiss = { showRefundSettlementDialog = false },
            onConfirmSettlement = { amount, minimum ->
                onUpdateRefundSettlement?.invoke(expense, amount, minimum)
            }
        )
    }
}

@Composable
private fun TransactionHeader(
    amount: String, note: String, selecting: Boolean,
    content: @Composable androidx.compose.foundation.layout.RowScope.(Boolean) -> Unit
) {
    val modifier = Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, top = 12.dp, bottom = 10.dp)
    val measurer = androidx.compose.ui.text.rememberTextMeasurer()
    val style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold, fontSize = 16.sp)
    val width = measurer.measure(amount, style).size.width
    val noteWidth = if (note.isEmpty()) 0 else measurer.measure(note,
        MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold, fontSize = 10.5.sp)).size.width
    val amountWidth = with(LocalDensity.current) { maxOf(width, noteWidth).toDp() }
    androidx.compose.foundation.layout.BoxWithConstraints(modifier) {
        // Preserve space for the merchant, date and selection checkbox.
        val stack = maxWidth - amountWidth < (if (selecting) 234.dp else 200.dp)
        Row(Modifier.fillMaxWidth()) { content(stack) }
    }
}

internal fun deletionAccount(row: ExpenseEntity, candidates: List<ExpenseEntity>): String {
    val name = row.accountInfo.trim()
    val ending = com.example.util.InstrumentResolver.extractSuffix(name, row.rawBody)
    val account = when {
        ending != null && !name.contains(ending, ignoreCase = true) -> "$name ••$ending".trim()
        else -> name.ifBlank { "Unknown account" }
    }
    val collision = candidates.any {
        it.id != row.id && it.amount == row.amount && it.timestamp / 60_000 == row.timestamp / 60_000 &&
            it.merchantOrRecipient.trim().equals(row.merchantOrRecipient.trim(), true) &&
            it.accountInfo.trim().equals(row.accountInfo.trim(), true)
    }
    return if (collision) "$account · #${row.id}" else account
}

@Composable
internal fun DeletePurchasePreview(expense: ExpenseEntity, formattedDate: String, formattedAmount: String) {
    val account = deletionAccount(expense, LocalDeletionLedger.current.value)
    val style = MaterialTheme.typography.titleMedium.copy(textDirection = TextDirection.Ltr, fontWeight = FontWeight.Black)
    val amountWidth = androidx.compose.ui.text.rememberTextMeasurer().measure(formattedAmount, style).size.width
    val width = with(LocalDensity.current) { amountWidth.toDp() }
    Surface(shape = SavioInputShape, color = SavioSpendRoseBg, modifier = Modifier.fillMaxWidth()) {
        androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth().padding(12.dp)) {
            val stack = maxWidth - width < 148.dp
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(expense.merchantOrRecipient, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold), color = SavioSlateDark)
                    Text(formattedDate, style = MaterialTheme.typography.labelSmall, color = SavioSlateMuted)
                    Text(account, style = MaterialTheme.typography.labelSmall, color = SavioSlateMuted)
                    if (stack) Text(formattedAmount, style = style, color = SavioSpendRose)
                }
                if (!stack) {
                    Spacer(Modifier.width(8.dp))
                    Text(formattedAmount, style = style, color = SavioSpendRose)
                }
            }
        }
    }
}

internal fun formatTransactionAmount(expense: ExpenseEntity, currency: String): String {
    val formatter = sharedTransactionNumberFormatter
    return when {
        !expense.hasDisplayAmount(currency) -> {
            val original = expense.sourceCurrency ?: expense.currency
            val code = com.example.data.ExchangeRates.code(original).ifBlank { original }
            "$code ${formatter.format(expense.sourceAmount ?: expense.amount)} · Conversion pending"
        }
        expense.isRefundOrReversal -> "+$currency${formatter.format(expense.amount)}"
        else -> "-$currency${formatter.format(expense.amount)}"
    }
}

@Composable
private fun transactionTypeColors(expense: ExpenseEntity): Pair<Color, Color> = when {
    expense.isRefundOrReversal || expense.isSelfTransfer ->
        com.example.ui.theme.SavioAccentText to SavioEmeraldContainer
    expense.isCreditCardBill -> SavioCreditViolet to SavioCreditVioletBg
    expense.type == ExpenseType.P2P -> SavioTransferIndigo to SavioTransferIndigoBg
    else -> SavioSpendRose to SavioSpendRoseBg
}

@Composable
internal fun TransactionDetailActionsSheet(
    expense: ExpenseEntity,
    currency: String,
    isBlacklisted: Boolean,
    isInstrumentUnregistered: Boolean,
    actions: TransactionCardActions,
    onDismiss: () -> Unit,
    onOpenRefundSettlement: () -> Unit
) {
    val effectiveCurrency = currency.ifBlank { expense.currency }
    val typeColor = transactionTypeColors(expense).first
    TransactionDetailBottomSheet(
        expense = expense,
        conversionPending = !expense.hasDisplayAmount(effectiveCurrency),
        displayCurrency = effectiveCurrency,
        formattedDate = remember(expense.timestamp, java.util.TimeZone.getDefault()) { formatCardDate(expense.timestamp) },
        isBlacklisted = isBlacklisted,
        typeColor = typeColor,
        onDismiss = onDismiss,
        onChangeCategory = {
            onDismiss()
            actions.onAssignCategory?.invoke(expense)
        },
        onToggleBlacklist = {
            actions.onToggleBlacklist?.invoke(expense.merchantOrRecipient)
            onDismiss()
        },
        onToggleExclude = actions.onToggleExclude?.takeIf { expense.canEditSpendExclusion }?.let { toggle ->
            { toggle(expense.id, !expense.isExcluded) }
        },
        onToggleRecurring = actions.onToggleRecurring
            ?.takeIf { expense.isRecurring || expense.canStartRecurring(effectiveCurrency) }
            ?.let { toggle -> { toggle(expense.id, !expense.isRecurring) } },
        onOpenMerchantSheet = {
            onDismiss()
            actions.onOpenMerchantSheet?.invoke(expense.merchantOrRecipient)
        },
        onDelete = {
            actions.onDelete(expense.id)
            onDismiss()
        },
        onEditMerchant = actions.onEditMerchant,
        isInstrumentUnregistered = isInstrumentUnregistered,
        onRegisterInstrument = actions.onAddInstrument?.takeIf { isInstrumentUnregistered }?.let { register ->
            {
                onDismiss()
                register(expense)
            }
        },
        onOpenRefundSettlementDialog = {
            onDismiss()
            onOpenRefundSettlement()
        }
    )
}
