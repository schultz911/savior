package com.example.ui.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.runtime.derivedStateOf
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.Block
import com.example.sms.SmsParser
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.EventBusy
import androidx.compose.material.icons.filled.EventRepeat
import androidx.compose.material.icons.filled.Fastfood
import androidx.compose.material.icons.filled.Flight
import androidx.compose.material.icons.filled.Receipt
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberSwipeToDismissBoxState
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
import androidx.compose.ui.graphics.graphicsLayer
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
import com.example.ui.theme.SavioEmerald
import com.example.ui.theme.SavioEmeraldBorder
import com.example.ui.theme.SavioEmeraldContainer
import com.example.ui.theme.SavioSlateBody
import com.example.ui.theme.SavioSlateDark
import com.example.ui.theme.SavioSlateMuted
import com.example.ui.theme.SavioSpendRose
import com.example.ui.theme.SavioSpendRoseBg
import com.example.ui.theme.SavioTransferIndigo
import com.example.ui.theme.SavioTransferIndigoBg
import com.example.ui.theme.SavioTransferIndigoBorder
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

internal val MERCHANT_PLACEHOLDER_NAMES = setOf(
    "merchant / payee",
    "transfer recipient",
    "unknown",
    "refund / reversal",
    "upi"
)

internal val sharedTransactionNumberFormatter = NumberFormat.getNumberInstance(Locale.US).apply {
    minimumFractionDigits = 2
    maximumFractionDigits = 2
}

internal val sharedCardDateWithoutYear = SimpleDateFormat("MMM dd, hh:mm a", Locale.US)
internal val sharedCardDateWithYear = SimpleDateFormat("MMM dd, yyyy · hh:mm a", Locale.US)
private val sharedGroupDateWithoutYear = SimpleDateFormat("MMM dd", Locale.US)
private val sharedGroupDateWithYear = SimpleDateFormat("MMM dd, yyyy", Locale.US)
internal val sharedCardCalendar = Calendar.getInstance()
internal val sharedReusableDate = Date()

@androidx.compose.runtime.Immutable
data class LedgerDateGroup(
    val dateKey: Int,
    val label: String,
    val netSpend: Double,
    val expenses: List<ExpenseEntity>
)

@androidx.compose.runtime.Immutable
sealed interface LedgerFlatEntry {
    val stableKey: String

    @androidx.compose.runtime.Immutable
    data class Header(
        val dateKey: Int,
        val label: String,
        val netSpend: Double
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
        result.add(LedgerFlatEntry.Header(group.dateKey, group.label, group.netSpend))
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
    netSpend: Double,
    currency: String,
    modifier: Modifier = Modifier
) {
    val totalLabel = remember(netSpend, currency) {
        val sym = if (currency.isNotBlank()) currency else "₹"
        if (netSpend > 0.0) {
            "-${sym}${sharedTransactionNumberFormatter.format(netSpend)}"
        } else {
            "${sym}0.00 net"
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
        Text(
            text = totalLabel,
            style = MaterialTheme.typography.labelSmall.copy(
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
    selectionIds: State<Set<Long>>?,
    expenseId: Long,
    content: @Composable (selecting: Boolean, selected: Boolean) -> Unit
) {
    val selecting = selectionMode?.value == true
    val selected by remember(expenseId, selectionIds) {
        derivedStateOf(structuralEqualityPolicy()) { selectionIds?.value?.contains(expenseId) == true }
    }
    // Rebuild changed selection visuals without changing the lazy item's scroll identity.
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
    isBlacklisted: (String) -> Boolean
): List<LedgerDateGroup> = synchronized(sharedCardCalendar) {
    if (expenses.isEmpty()) return emptyList()

    sharedCardCalendar.timeInMillis = System.currentTimeMillis()
    val todayYear = sharedCardCalendar.get(Calendar.YEAR)
    val todayDay = sharedCardCalendar.get(Calendar.DAY_OF_YEAR)
    sharedCardCalendar.add(Calendar.DAY_OF_YEAR, -1)
    val yesterdayYear = sharedCardCalendar.get(Calendar.YEAR)
    val yesterdayDay = sharedCardCalendar.get(Calendar.DAY_OF_YEAR)

    val buckets = LinkedHashMap<Int, MutableList<ExpenseEntity>>()
    val labels = HashMap<Int, String>()

    for (exp in expenses) {
        sharedCardCalendar.timeInMillis = exp.timestamp
        val year = sharedCardCalendar.get(Calendar.YEAR)
        val day = sharedCardCalendar.get(Calendar.DAY_OF_YEAR)
        val key = year * 1000 + day

        val list = buckets.getOrPut(key) {
            sharedReusableDate.time = exp.timestamp
            labels[key] = when {
                year == todayYear && day == todayDay -> "TODAY"
                year == yesterdayYear && day == yesterdayDay -> "YESTERDAY"
                year == todayYear -> sharedGroupDateWithoutYear.format(sharedReusableDate).uppercase(Locale.US)
                else -> sharedGroupDateWithYear.format(sharedReusableDate).uppercase(Locale.US)
            }
            ArrayList()
        }
        list.add(exp)
    }

    buckets.entries.map { (key, list) ->
        var rawNet = 0.0
        for (exp in list) {
            if (!exp.isExcluded &&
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
            netSpend = rawNet.coerceAtLeast(0.0),
            expenses = list
        )
    }
}

internal fun formatCardDate(timestamp: Long): String = synchronized(sharedCardCalendar) {
    sharedCardCalendar.timeInMillis = System.currentTimeMillis()
    val currentYear = sharedCardCalendar.get(Calendar.YEAR)
    sharedCardCalendar.timeInMillis = timestamp
    val expenseYear = sharedCardCalendar.get(Calendar.YEAR)
    sharedReusableDate.time = timestamp
    if (expenseYear != currentYear) {
        sharedCardDateWithYear.format(sharedReusableDate)
    } else {
        sharedCardDateWithoutYear.format(sharedReusableDate)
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
    val onEditMerchant: ((id: Long, oldMerchant: String, newMerchant: String, category: String) -> Unit)? = null,
    val onUpdateRefundSettlement: ((Long, Double) -> Unit)? = null,
    val onIdentifyTransfer: ((ExpenseEntity) -> Unit)? = null,
    val onAddInstrument: ((ExpenseEntity) -> Unit)? = null
)

@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)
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
    val onToggleBlacklist = actions.onToggleBlacklist
    val onToggleExclude = actions.onToggleExclude.takeIf { expense.refundPurchaseId == null }
    val onToggleRecurring = actions.onToggleRecurring
    val onOpenMerchantSheet = actions.onOpenMerchantSheet
    val onEditMerchant = actions.onEditMerchant
    val onUpdateRefundSettlement = actions.onUpdateRefundSettlement
    var showDetailSheet by remember { mutableStateOf(false) }
    var showDeleteConfirmDialog by remember { mutableStateOf(false) }
    var showRefundSettlementDialog by remember { mutableStateOf(false) }
    val haptic = LocalHapticFeedback.current
    val coroutineScope = rememberCoroutineScope()

    val density = LocalDensity.current
    var actionRowWidthPx by remember { mutableStateOf(0f) }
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

    // Debounce duplicate confirmValueChange callbacks emitted during a single Material3 fling/settle cycle.
    var lastSwipeTriggerMs by remember(expense.id) { mutableStateOf(0L) }

    // Keep one stable SwipeToDismissBoxState per expense.id (never re-key on isRecurring/isExcluded)
    // so rapid consecutive swipes never tear down AnchoredDraggable mid-gesture.
    val dismissState = key(expense.id) {
        rememberSwipeToDismissBoxState(
            positionalThreshold = { totalDistance ->
                minOf(with(density) { 48.dp.toPx() }, totalDistance * 0.25f)
            },
            confirmValueChange = { targetValue ->
                val now = android.os.SystemClock.uptimeMillis()
                when (targetValue) {
                    SwipeToDismissBoxValue.StartToEnd -> {
                        if (now - lastSwipeTriggerMs >= 300L) {
                            lastSwipeTriggerMs = now
                            val nextRecurring = !isRecurringUi
                            isRecurringUi = nextRecurring
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            currentOnToggleRecurring?.invoke(currentExpense.id, nextRecurring)
                        }
                        false
                    }
                    SwipeToDismissBoxValue.EndToStart -> {
                        if (now - lastSwipeTriggerMs >= 300L) {
                            lastSwipeTriggerMs = now
                            val nextExcluded = !isExcludedUi
                            isExcludedUi = nextExcluded
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            currentOnToggleExclude?.invoke(currentExpense.id, nextExcluded)
                        }
                        false
                    }
                    else -> false
                }
            }
        )
    }

    val numberFormatter = sharedTransactionNumberFormatter
    val effectiveCurrency = if (currency.isNotBlank()) currency else expense.currency
    val isCreditReversal = expense.isRefundOrReversal
    val formattedAmount = if (expense.isConversionPending) {
        "${expense.sourceCurrency}${numberFormatter.format(expense.sourceAmount ?: 0.0)} · Conversion pending"
    } else if (isCreditReversal) {
        "+${effectiveCurrency}${numberFormatter.format(expense.amount)}"
    } else {
        "-${effectiveCurrency}${numberFormatter.format(expense.amount)}"
    }

    val formattedDate = remember(expense.timestamp) {
        formatCardDate(expense.timestamp)
    }

    val (typeColor, typeBg, _) = if (isCreditReversal) {
        Triple(com.example.ui.theme.SavioAccentText, SavioEmeraldContainer, Icons.Default.CheckCircle)
    } else when (expense.type) {
        ExpenseType.P2P -> Triple(SavioTransferIndigo, SavioTransferIndigoBg, Icons.Default.SwapHoriz)
        ExpenseType.SELF -> Triple(com.example.ui.theme.SavioAccentText, SavioEmeraldContainer, Icons.Default.AccountBalance)
        ExpenseType.CREDIT_CARD -> Triple(SavioCreditViolet, SavioCreditVioletBg, Icons.Default.CreditCard)
        ExpenseType.MERCHANT -> Triple(SavioSpendRose, SavioSpendRoseBg, Icons.Default.CreditCard)
    }

    val categoryIcon = getCategoryIcon(expense.category)

    SwipeToDismissBox(
        state = dismissState,
        enableDismissFromStartToEnd = !isSelectionMode && onToggleRecurring != null,
        enableDismissFromEndToStart = !isSelectionMode && onToggleExclude != null,
        backgroundContent = {
            // Derive swipe direction in derivedStateOf so backgroundContent only recomposes
            // on direction transitions rather than on every dragged pixel at 120Hz.
            val direction by remember(dismissState) {
                derivedStateOf {
                    val liveOffset = try {
                        dismissState.requireOffset()
                    } catch (_: Exception) {
                        0f
                    }
                    when {
                        dismissState.dismissDirection != SwipeToDismissBoxValue.Settled -> dismissState.dismissDirection
                        liveOffset > 1f -> SwipeToDismissBoxValue.StartToEnd
                        liveOffset < -1f -> SwipeToDismissBoxValue.EndToStart
                        else -> SwipeToDismissBoxValue.Settled
                    }
                }
            }
            val alignment = when (direction) {
                SwipeToDismissBoxValue.StartToEnd -> Alignment.CenterStart
                SwipeToDismissBoxValue.EndToStart -> Alignment.CenterEnd
                else -> Alignment.Center
            }
            val style = when (direction) {
                SwipeToDismissBoxValue.StartToEnd -> {
                    if (isRecurringUi) {
                        SwipeActionStyle(
                            bgColor = SavioSpendRoseBg,
                            icon = Icons.Default.EventBusy,
                            text = "Unmark Recurring",
                            tint = SavioSpendRose
                        )
                    } else {
                        SwipeActionStyle(
                            bgColor = SavioTransferIndigoBg,
                            icon = Icons.Default.EventRepeat,
                            text = "Mark Recurring",
                            tint = SavioTransferIndigo
                        )
                    }
                }
                SwipeToDismissBoxValue.EndToStart -> {
                    if (isExcludedUi) {
                        SwipeActionStyle(
                            bgColor = SavioEmeraldContainer,
                            icon = Icons.Default.CheckCircle,
                            text = "Include in Spend",
                            tint = com.example.ui.theme.SavioAccentText
                        )
                    } else {
                        SwipeActionStyle(
                            bgColor = SavioBlacklistBg,
                            icon = Icons.Default.Block,
                            text = "Exclude from Spend",
                            tint = SavioBlacklistRed
                        )
                    }
                }
                else -> SwipeActionStyle(
                    bgColor = Color.Transparent,
                    icon = Icons.Default.Check,
                    text = "",
                    tint = Color.Transparent
                )
            }

            val itemCornerShape = if (inGroupedSheet) RoundedCornerShape(0.dp) else RoundedCornerShape(18.dp)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(itemCornerShape)
                    .background(style.bgColor)
                    .padding(horizontal = 20.dp),
                contentAlignment = alignment
            ) {
                if (direction != SwipeToDismissBoxValue.Settled) {
                    Row(
                        modifier = Modifier.onSizeChanged { size ->
                            if (size.width > 0) {
                                actionRowWidthPx = size.width.toFloat()
                            }
                        },
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (alignment == Alignment.CenterStart) {
                            Icon(
                                imageVector = style.icon,
                                contentDescription = null,
                                tint = style.tint,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = style.text,
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                color = style.tint
                            )
                        } else {
                            Text(
                                text = style.text,
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                color = style.tint
                            )
                            Icon(
                                imageVector = style.icon,
                                contentDescription = null,
                                tint = style.tint,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
        },
        modifier = modifier.fillMaxWidth()
    ) {
        val itemShape = if (inGroupedSheet) RoundedCornerShape(0.dp) else RoundedCornerShape(18.dp)
        val isIgnored = isExcludedUi || isBlacklisted
        val showTransferChip = !isSelectionMode && onIdentifyTransfer != null && SmsParser.isUnknownAccountTransfer(expense)
        val isUncategorized = expense.category.equals("Uncategorized", ignoreCase = true)

        val selectionColor by androidx.compose.animation.animateColorAsState(
            if (isSelected) SavioEmeraldContainer else GlassCardBg, label = "Transaction selection"
        )
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("expense_card_${expense.id}")
                .graphicsLayer {
                    val rawOffset = try {
                        dismissState.requireOffset()
                    } catch (e: Exception) {
                        0f
                    }
                    val maxAllowed = if (actionRowWidthPx > 0f) {
                        actionRowWidthPx + horizontalPaddingPx + extraSlackPx
                    } else {
                        defaultMaxSlidePx
                    }
                    val desiredOffset = if (rawOffset > 0f) {
                        if (rawOffset <= maxAllowed) rawOffset else maxAllowed + (rawOffset - maxAllowed) * 0.12f
                    } else if (rawOffset < 0f) {
                        if (rawOffset >= -maxAllowed) rawOffset else -maxAllowed + (rawOffset - (-maxAllowed)) * 0.12f
                    } else {
                        0f
                    }
                    translationX = desiredOffset - rawOffset
                }
                .clip(itemShape)
                .combinedClickable(
                    onClick = {
                        if (isSelectionMode) {
                            onToggleSelect?.invoke()
                        } else {
                            showDetailSheet = true
                        }
                    },
                    onDoubleClick = {
                        if (!isSelectionMode) {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onAssignCategory?.invoke(expense)
                        }
                    },
                    onLongClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        if (onEnterSelectionMode != null) {
                            onEnterSelectionMode()
                        } else {
                            showDeleteConfirmDialog = true
                        }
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
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 14.dp, end = 14.dp, top = 12.dp, bottom = 10.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    if (isSelectionMode) {
                        androidx.compose.material3.Checkbox(
                            checked = isSelected,
                            onCheckedChange = { onToggleSelect?.invoke() },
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
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                color = if (isIgnored) SavioBlacklistMuted else SavioSlateDark,
                                modifier = Modifier.weight(1f, fill = false)
                            )

                            if (isExcludedUi) {
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = SavioBlacklistBg,
                                    border = androidx.compose.foundation.BorderStroke(1.dp, SavioBlacklistRed.copy(alpha = 0.4f))
                                ) {
                                    Text(
                                        text = "Excluded",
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
                            } else if (isBlacklisted) {
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = SavioBlacklistBg,
                                    border = androidx.compose.foundation.BorderStroke(1.dp, SavioBlacklistRed.copy(alpha = 0.4f))
                                ) {
                                    Text(
                                        text = "Blacklisted",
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
                                        text = "Reversed",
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
                            } else if (expense.type == ExpenseType.SELF || expense.type == ExpenseType.CREDIT_CARD) {
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = typeBg
                                ) {
                                    Text(
                                        text = if (expense.type == ExpenseType.SELF) "Self" else "CC Bill",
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
                    }

                    Spacer(modifier = Modifier.width(12.dp))

                    // Right: Prominent Tabular Amount & Refund Settlement Note
                    Column(horizontalAlignment = Alignment.End) {
                        if (expense.isFullyRefunded) {
                            Text(
                                text = formattedAmount,
                                style = MaterialTheme.typography.titleSmall.copy(
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.5.sp,
                                    fontFeatureSettings = "tnum",
                                    textDecoration = TextDecoration.LineThrough
                                ),
                                color = SavioSlateMuted
                            )
                            Text(
                                text = "+${effectiveCurrency}${numberFormatter.format(expense.refundedAmount)} Refunded",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 10.5.sp,
                                    fontFeatureSettings = "tnum"
                                ),
                                color = com.example.ui.theme.SavioAccentText,
                                modifier = Modifier.clickable { showRefundSettlementDialog = true }
                            )
                        } else if (expense.isPartiallyRefunded) {
                            Text(
                                text = "-${effectiveCurrency}${numberFormatter.format(expense.netAmount)}",
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 16.sp,
                                    letterSpacing = (-0.3).sp,
                                    fontFeatureSettings = "tnum",
                                    textDecoration = if (isIgnored) TextDecoration.LineThrough else TextDecoration.None
                                ),
                                color = if (isIgnored) SavioBlacklistMuted else typeColor
                            )
                            Text(
                                text = "(${effectiveCurrency}${numberFormatter.format(expense.refundedAmount)} refunded)",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 10.5.sp,
                                    fontFeatureSettings = "tnum"
                                ),
                                color = com.example.ui.theme.SavioAccentText,
                                modifier = Modifier.clickable { showRefundSettlementDialog = true }
                            )
                        } else {
                            Text(
                                text = formattedAmount,
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 16.sp,
                                    letterSpacing = (-0.3).sp,
                                    fontFeatureSettings = "tnum",
                                    textDecoration = if (isIgnored) TextDecoration.LineThrough else TextDecoration.None
                                ),
                                color = if (isIgnored) SavioBlacklistMuted else typeColor
                            )
                        }
                    }
                }

                // Hairline-separated Metadata Footer Strip
                androidx.compose.material3.HorizontalDivider(
                    thickness = 1.dp,
                    color = GlassCardBorderSubtle
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(if (isSelected) SavioEmeraldContainer.copy(alpha = 0.7f) else GlassSurfaceTranslucent)
                        .padding(horizontal = 14.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = expense.accountInfo.ifBlank { "Manual Entry" },
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 11.sp
                        ),
                        color = SavioSlateBody,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )

                    Spacer(modifier = Modifier.width(8.dp))

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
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
                                color = SavioTransferIndigoBg,
                                modifier = Modifier.clickable {
                                    val nextRecurring = !isRecurringUi
                                    isRecurringUi = nextRecurring
                                    onToggleRecurring?.invoke(expense.id, nextRecurring)
                                }
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.EventRepeat,
                                        contentDescription = "Bill",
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
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .clickable { onAssignCategory?.invoke(expense) }
                                .padding(horizontal = 3.dp, vertical = 1.dp)
                        )
                    }
                }
            }
        }
    }

    if (showDeleteConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirmDialog = false },
            icon = {
                Icon(
                    imageVector = Icons.Default.DeleteOutline,
                    contentDescription = null,
                    tint = SavioSpendRose,
                    modifier = Modifier.size(28.dp)
                )
            },
            title = {
                Text(
                    text = "Delete Transaction?",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = SavioSlateDark
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Permanently deletes this transaction from your local ledger.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = SavioSlateBody
                    )
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = SavioSpendRoseBg,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = expense.merchantOrRecipient,
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                                    color = SavioSlateDark,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = formattedDate,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = SavioSlateMuted
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = formattedAmount,
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Black),
                                color = SavioSpendRose
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteConfirmDialog = false
                        onDelete(expense.id)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = SavioSpendRose)
                ) {
                    Text("Delete", color = Color.White, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirmDialog = false }) {
                    Text("Cancel", color = SavioSlateDark)
                }
            },
            containerColor = GlassCardBg,
            shape = RoundedCornerShape(20.dp)
        )
    }

    if (showDetailSheet) {
        TransactionDetailBottomSheet(
            expense = expense,
            formattedAmount = formattedAmount,
            formattedDate = formattedDate,
            isBlacklisted = isBlacklisted,
            categoryIcon = categoryIcon,
            typeColor = typeColor,
            typeBg = typeBg,
            onDismiss = { showDetailSheet = false },
            onChangeCategory = {
                showDetailSheet = false
                onAssignCategory?.invoke(expense)
            },
            onToggleBlacklist = {
                onToggleBlacklist?.invoke(expense.merchantOrRecipient)
                showDetailSheet = false
            },
            onToggleExclude = onToggleExclude?.let { toggle ->
                { toggle(expense.id, !expense.isExcluded) }
            },
            onToggleRecurring = {
                onToggleRecurring?.invoke(expense.id, !expense.isRecurring)
            },
            onOpenMerchantSheet = {
                showDetailSheet = false
                onOpenMerchantSheet?.invoke(expense.merchantOrRecipient)
            },
            onDelete = {
                onDelete(expense.id)
                showDetailSheet = false
            },
            onEditMerchant = onEditMerchant,
            isInstrumentUnregistered = isInstrumentUnregistered,
            onRegisterInstrument = if (isInstrumentUnregistered && onAddInstrument != null) {
                {
                    showDetailSheet = false
                    onAddInstrument(expense)
                }
            } else null,
            onOpenRefundSettlementDialog = {
                showDetailSheet = false
                showRefundSettlementDialog = true
            }
        )
    }

    if (showRefundSettlementDialog) {
        RefundSettlementDialog(
            expense = expense,
            currency = effectiveCurrency,
            onDismiss = { showRefundSettlementDialog = false },
            onConfirmSettlement = { amount ->
                onUpdateRefundSettlement?.invoke(expense.id, amount)
            }
        )
    }
}

internal fun getCategoryIcon(category: String): ImageVector {
    return when (category) {
        "Transfers" -> Icons.Default.SwapHoriz
        "Credit Card Bill" -> Icons.Default.CreditCard
        "Self" -> Icons.Default.AccountBalance
        "Groceries" -> Icons.Default.ShoppingCart
        "Shopping" -> Icons.Default.ShoppingBag
        "Food & Dining" -> Icons.Default.Fastfood
        "Bills & Utilities" -> Icons.Default.Receipt
        "Travel & Commute" -> Icons.Default.Flight
        else -> Icons.Default.CreditCard
    }
}

