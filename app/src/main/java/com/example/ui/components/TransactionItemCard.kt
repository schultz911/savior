package com.example.ui.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.automirrored.filled.CallSplit
import androidx.compose.material.icons.filled.Category
import com.example.sms.SmsParser
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.EventBusy
import androidx.compose.material.icons.filled.EventRepeat
import androidx.compose.material.icons.filled.Fastfood
import androidx.compose.material.icons.filled.Flight
import androidx.compose.material.icons.filled.Receipt
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import kotlinx.coroutines.launch
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.ExpenseEntity
import com.example.data.ExpenseType
import com.example.ui.theme.GlassBackground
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
import com.example.ui.theme.SavioForestInk
import com.example.ui.theme.SavioGoldNotes
import com.example.ui.theme.SavioGoldNotesBg
import com.example.ui.theme.SavioGoldNotesBorder
import com.example.ui.theme.SavioInputShape
import com.example.ui.theme.SavioOnAccent
import com.example.ui.theme.SavioSheetShape
import com.example.ui.theme.SavioSlateBody
import com.example.ui.theme.SavioSlateDark
import com.example.ui.theme.SavioSlateMuted
import com.example.ui.theme.SavioSpendRose
import com.example.ui.theme.SavioSpendRoseBg
import com.example.ui.theme.SavioSpendRoseBorder
import com.example.ui.theme.SavioTransferIndigo
import com.example.ui.theme.SavioTransferIndigoBg
import com.example.ui.theme.SavioTransferIndigoBorder
import com.example.ui.theme.savioOutlinedTextFieldColors
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private val MERCHANT_PLACEHOLDER_NAMES = setOf(
    "merchant / payee",
    "transfer recipient",
    "unknown",
    "refund / reversal",
    "upi"
)

private val sharedTransactionNumberFormatter = NumberFormat.getNumberInstance(Locale.US).apply {
    minimumFractionDigits = 2
    maximumFractionDigits = 2
}

private val sharedCardDateWithoutYear = SimpleDateFormat("MMM dd, hh:mm a", Locale.US)
private val sharedCardDateWithYear = SimpleDateFormat("MMM dd, yyyy · hh:mm a", Locale.US)
private val sharedGroupDateWithoutYear = SimpleDateFormat("MMM dd", Locale.US)
private val sharedGroupDateWithYear = SimpleDateFormat("MMM dd, yyyy", Locale.US)
private val sharedCardCalendar = Calendar.getInstance()
private val sharedReusableDate = Date()

data class LedgerDateGroup(
    val dateKey: Int,
    val label: String,
    val netSpend: Double,
    val expenses: List<ExpenseEntity>
)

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
                exp.type != ExpenseType.SELF &&
                exp.type != ExpenseType.CREDIT_CARD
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

@Composable
fun LedgerDateSheet(
    group: LedgerDateGroup,
    currency: String,
    modifier: Modifier = Modifier,
    itemContent: @Composable (ExpenseEntity) -> Unit
) {
    val totalLabel = remember(group.netSpend, currency) {
        val sym = if (currency.isNotBlank()) currency else "₹"
        if (group.netSpend > 0.0) {
            "-${sym}${sharedTransactionNumberFormatter.format(group.netSpend)}"
        } else {
            "${sym}0.00 net"
        }
    }

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 4.dp, end = 4.dp, bottom = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = group.label,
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

        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            color = GlassCardBg,
            border = androidx.compose.foundation.BorderStroke(1.dp, GlassCardBorder)
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                group.expenses.forEachIndexed { index, expense ->
                    if (index > 0) {
                        androidx.compose.material3.HorizontalDivider(
                            thickness = 1.dp,
                            color = GlassCardBorder
                        )
                    }
                    itemContent(expense)
                }
            }
        }
    }
}

private fun formatCardDate(timestamp: Long): String = synchronized(sharedCardCalendar) {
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
    val onToggleExclude = actions.onToggleExclude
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

    val dismissState = key(expense.id, expense.isRecurring, expense.isExcluded) {
        rememberSwipeToDismissBoxState(
            positionalThreshold = { totalDistance ->
                minOf(with(density) { 48.dp.toPx() }, totalDistance * 0.25f)
            },
            confirmValueChange = { targetValue ->
                when (targetValue) {
                    SwipeToDismissBoxValue.StartToEnd -> {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        currentOnToggleRecurring?.invoke(currentExpense.id, !currentExpense.isRecurring)
                        false
                    }
                    SwipeToDismissBoxValue.EndToStart -> {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        currentOnToggleExclude?.invoke(currentExpense.id, !currentExpense.isExcluded)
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
    val formattedAmount = if (isCreditReversal) {
        "+${effectiveCurrency}${numberFormatter.format(expense.amount)}"
    } else {
        "-${effectiveCurrency}${numberFormatter.format(expense.amount)}"
    }

    val formattedDate = remember(expense.timestamp) {
        formatCardDate(expense.timestamp)
    }

    val (typeColor, typeBg, _) = if (isCreditReversal) {
        Triple(SavioEmerald, SavioEmeraldContainer, Icons.Default.CheckCircle)
    } else when (expense.type) {
        ExpenseType.P2P -> Triple(SavioTransferIndigo, SavioTransferIndigoBg, Icons.Default.SwapHoriz)
        ExpenseType.SELF -> Triple(SavioEmerald, SavioEmeraldContainer, Icons.Default.AccountBalance)
        ExpenseType.CREDIT_CARD -> Triple(SavioCreditViolet, SavioCreditVioletBg, Icons.Default.CreditCard)
        ExpenseType.MERCHANT -> Triple(SavioSpendRose, SavioSpendRoseBg, Icons.Default.CreditCard)
    }

    val categoryIcon = getCategoryIcon(expense.category)

    SwipeToDismissBox(
        state = dismissState,
        enableDismissFromStartToEnd = !isSelectionMode && onToggleRecurring != null,
        enableDismissFromEndToStart = !isSelectionMode && onToggleExclude != null,
        backgroundContent = {
            val direction = dismissState.dismissDirection
            val alignment = when (direction) {
                SwipeToDismissBoxValue.StartToEnd -> Alignment.CenterStart
                SwipeToDismissBoxValue.EndToStart -> Alignment.CenterEnd
                else -> Alignment.Center
            }
            val style = when (direction) {
                SwipeToDismissBoxValue.StartToEnd -> {
                    if (expense.isRecurring) {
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
                    if (expense.isExcluded) {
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
        val isIgnored = expense.isExcluded || isBlacklisted
        val showTransferChip = !isSelectionMode && onIdentifyTransfer != null && SmsParser.isUnknownAccountTransfer(expense)
        val isUncategorized = expense.category.equals("Uncategorized", ignoreCase = true)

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
                containerColor = if (isSelected) SavioEmeraldContainer else GlassCardBg
            ),
            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
            border = if (inGroupedSheet) {
                if (isSelected) androidx.compose.foundation.BorderStroke(1.5.dp, SavioEmerald) else null
            } else {
                androidx.compose.foundation.BorderStroke(
                    width = if (isSelected) 1.5.dp else 1.dp,
                    color = if (isSelected) SavioEmerald else GlassCardBorder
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

                            if (expense.isExcluded) {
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

                        if (expense.isRecurring) {
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = SavioTransferIndigoBg,
                                modifier = Modifier.clickable {
                                    onToggleRecurring?.invoke(expense.id, !expense.isRecurring)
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
                        text = "Are you sure you want to permanently delete this transaction record?",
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
            onToggleExclude = {
                onToggleExclude?.invoke(expense.id, !expense.isExcluded)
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TransactionDetailBottomSheet(
    expense: ExpenseEntity,
    formattedAmount: String,
    formattedDate: String,
    isBlacklisted: Boolean,
    categoryIcon: ImageVector,
    typeColor: Color,
    typeBg: Color,
    onDismiss: () -> Unit,
    onChangeCategory: () -> Unit,
    onToggleBlacklist: () -> Unit,
    onToggleExclude: (() -> Unit)? = null,
    onToggleRecurring: (() -> Unit)? = null,
    onOpenMerchantSheet: (() -> Unit)? = null,
    onDelete: () -> Unit,
    onEditMerchant: ((id: Long, oldMerchant: String, newMerchant: String, category: String) -> Unit)? = null,
    isInstrumentUnregistered: Boolean = false,
    onRegisterInstrument: (() -> Unit)? = null,
    onOpenRefundSettlementDialog: () -> Unit = {}
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val clipboardManager = LocalClipboardManager.current
    var copiedToClipboard by remember { mutableStateOf(false) }
    var showEditMerchantDialog by remember { mutableStateOf(false) }
    var editedMerchantName by remember(expense.merchantOrRecipient) { mutableStateOf(expense.merchantOrRecipient) }
    var isRecurringState by remember(expense.id, expense.isRecurring) { mutableStateOf(expense.isRecurring) }
    var isExcludedState by remember(expense.id, expense.isExcluded) { mutableStateOf(expense.isExcluded) }
    var confirmDelete by remember { mutableStateOf(false) }
    val originalParsedMerchant = remember(expense.originalMerchant, expense.merchantOrRecipient, expense.rawBody) {
        val original = expense.originalMerchant.trim()
        if (original.isNotBlank() &&
            original.lowercase() !in MERCHANT_PLACEHOLDER_NAMES &&
            !original.startsWith("upi (", ignoreCase = true) &&
            original.any { it.isLetter() }
        ) {
            original
        } else if (original.isBlank() && expense.rawBody.isNotBlank()) {
            val parsed = SmsParser.parse(expense.rawBody)?.title?.trim()
            if (parsed != null &&
                parsed.lowercase() !in MERCHANT_PLACEHOLDER_NAMES &&
                !parsed.startsWith("upi (", ignoreCase = true) &&
                parsed.any { it.isLetter() }
            ) {
                parsed
            } else null
        } else null
    }
    val canUndoMerchant = originalParsedMerchant != null &&
        originalParsedMerchant.isNotBlank() &&
        !originalParsedMerchant.equals(expense.merchantOrRecipient, ignoreCase = true)
    val isIgnored = isExcludedState || isBlacklisted

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = SavioSheetShape,
        containerColor = GlassCardBg,
        tonalElevation = 0.dp,
        modifier = Modifier
            .navigationBarsPadding()
            .imePadding()
            .testTag("transaction_details_bottom_drawer")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .verticalScroll(rememberScrollState())
        ) {
            // Alabaster Hero Header: Merchant + Date/Category + Prominent Amount + Close
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = expense.merchantOrRecipient,
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 19.sp,
                            letterSpacing = (-0.3).sp,
                            textDecoration = if (isIgnored) TextDecoration.LineThrough else TextDecoration.None
                        ),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        color = if (isIgnored) SavioBlacklistMuted else SavioSlateDark
                    )

                    Spacer(modifier = Modifier.height(5.dp))

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = formattedDate,
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                            color = SavioSlateMuted,
                            maxLines = 1
                        )
                        Text(
                            text = "·",
                            style = MaterialTheme.typography.bodySmall,
                            color = SavioSlateMuted
                        )
                        Surface(
                            shape = RoundedCornerShape(7.dp),
                            color = SavioEmeraldContainer,
                            border = androidx.compose.foundation.BorderStroke(1.dp, SavioEmeraldBorder),
                            modifier = Modifier
                                .clip(RoundedCornerShape(7.dp))
                                .clickable { onChangeCategory() }
                        ) {
                            Text(
                                text = expense.category,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 11.sp
                                ),
                                color = com.example.ui.theme.SavioAccentText,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                            )
                        }
                        if (isExcludedState || isBlacklisted) {
                            Surface(
                                shape = RoundedCornerShape(7.dp),
                                color = SavioBlacklistBg,
                                border = androidx.compose.foundation.BorderStroke(1.dp, SavioSpendRoseBorder)
                            ) {
                                Text(
                                    text = if (isExcludedState) "Excluded" else "Blacklisted",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 11.sp
                                    ),
                                    color = SavioBlacklistRed,
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Text(
                        text = formattedAmount,
                        style = MaterialTheme.typography.headlineMedium.copy(
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 30.sp,
                            letterSpacing = (-0.6).sp,
                            fontFeatureSettings = "tnum",
                            textDecoration = if (isIgnored || expense.isFullyRefunded) TextDecoration.LineThrough else TextDecoration.None
                        ),
                        color = if (isIgnored || expense.isFullyRefunded) SavioBlacklistMuted else typeColor
                    )
                    if (expense.refundedAmount > 0.0) {
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = if (expense.isFullyRefunded) {
                                "+${expense.currency}${sharedTransactionNumberFormatter.format(expense.refundedAmount)} fully refunded"
                            } else {
                                "${expense.currency}${sharedTransactionNumberFormatter.format(expense.refundedAmount)} refunded · Net ${expense.currency}${sharedTransactionNumberFormatter.format(expense.netAmount)}"
                            },
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.Bold,
                                fontSize = 11.5.sp,
                                fontFeatureSettings = "tnum"
                            ),
                            color = com.example.ui.theme.SavioAccentText
                        )
                    }
                }

                Spacer(modifier = Modifier.width(10.dp))

                Surface(
                    shape = CircleShape,
                    color = GlassBackground,
                    border = androidx.compose.foundation.BorderStroke(1.dp, GlassCardBorder),
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .clickable { onDismiss() }
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Close",
                            tint = SavioSlateMuted,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // 4-Up Quick Action Grid
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("detail_action_grid"),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                DetailQuickActionTile(
                    icon = Icons.Default.Category,
                    label = "Category",
                    isActive = false,
                    onClick = onChangeCategory,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("detail_action_category")
                )
                DetailQuickActionTile(
                    icon = Icons.Default.EventRepeat,
                    label = if (isRecurringState) "Recurring" else "Bill",
                    isActive = isRecurringState,
                    onClick = {
                        isRecurringState = !isRecurringState
                        onToggleRecurring?.invoke()
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("detail_action_recurring")
                )
                DetailQuickActionTile(
                    icon = Icons.AutoMirrored.Filled.CallSplit,
                    label = if (expense.refundedAmount > 0.0) "Settled" else "Refund",
                    isActive = expense.refundedAmount > 0.0,
                    onClick = onOpenRefundSettlementDialog,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("detail_action_refund")
                )
                DetailQuickActionTile(
                    icon = Icons.Default.Storefront,
                    label = "History",
                    isActive = false,
                    onClick = { onOpenMerchantSheet?.invoke() },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("detail_action_history")
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Compact Key-Value Details & Inline Rule Controls Sheet
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = GlassCardBg,
                border = androidx.compose.foundation.BorderStroke(1.dp, GlassCardBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    var renderedRows = 0

                    if (expense.accountInfo.isNotBlank() || (isInstrumentUnregistered && onRegisterInstrument != null)) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 11.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Payment Method",
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.SemiBold
                                ),
                                color = SavioSlateMuted
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(7.dp)
                            ) {
                                Text(
                                    text = expense.accountInfo.ifBlank { "Unidentified" },
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = SavioSlateDark,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (isInstrumentUnregistered && onRegisterInstrument != null) {
                                    Surface(
                                        shape = RoundedCornerShape(7.dp),
                                        color = SavioGoldNotesBg,
                                        border = androidx.compose.foundation.BorderStroke(1.dp, SavioGoldNotesBorder),
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(7.dp))
                                            .clickable { onRegisterInstrument() }
                                            .testTag("detail_register_instrument")
                                    ) {
                                        Text(
                                            text = "Register",
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold
                                            ),
                                            color = SavioGoldNotes,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                        )
                                    }
                                }
                            }
                        }
                        renderedRows++
                    }

                    if (onEditMerchant != null) {
                        if (renderedRows > 0) {
                            androidx.compose.material3.HorizontalDivider(thickness = 1.dp, color = GlassCardBorderSubtle)
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 11.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Merchant Alias",
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.SemiBold
                                ),
                                color = SavioSlateMuted
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(7.dp),
                                    color = GlassBackground,
                                    border = androidx.compose.foundation.BorderStroke(1.dp, GlassCardBorder),
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(7.dp))
                                        .clickable {
                                            editedMerchantName = expense.merchantOrRecipient
                                            showEditMerchantDialog = true
                                        }
                                        .testTag("detail_rename_merchant")
                                ) {
                                    Text(
                                        text = "Rename",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold
                                        ),
                                        color = com.example.ui.theme.SavioAccentText,
                                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                                    )
                                }
                                if (canUndoMerchant) {
                                    Surface(
                                        shape = RoundedCornerShape(7.dp),
                                        color = GlassBackground,
                                        border = androidx.compose.foundation.BorderStroke(1.dp, GlassCardBorder),
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(7.dp))
                                            .clickable {
                                                val targetName = originalParsedMerchant!!
                                                editedMerchantName = targetName
                                                onEditMerchant(expense.id, expense.merchantOrRecipient, targetName, expense.category)
                                            }
                                            .testTag("detail_undo_merchant")
                                    ) {
                                        Text(
                                            text = "Undo",
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold
                                            ),
                                            color = SavioSlateBody,
                                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                                        )
                                    }
                                }
                            }
                        }
                        renderedRows++
                    }

                    if (onToggleExclude != null) {
                        if (renderedRows > 0) {
                            androidx.compose.material3.HorizontalDivider(thickness = 1.dp, color = GlassCardBorderSubtle)
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Exclude from spend",
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.SemiBold
                                ),
                                color = SavioSlateMuted
                            )
                            Switch(
                                checked = isExcludedState,
                                onCheckedChange = {
                                    isExcludedState = it
                                    onToggleExclude()
                                },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = GlassCardBg,
                                    checkedTrackColor = SavioSpendRose,
                                    uncheckedThumbColor = GlassCardBg,
                                    uncheckedTrackColor = GlassCardBorder,
                                    uncheckedBorderColor = GlassCardBorder
                                ),
                                modifier = Modifier.testTag("detail_exclude_switch")
                            )
                        }
                    }
                }
            }

            // Always-Visible Original SMS Monospace Quote
            if (expense.rawBody.isNotBlank()) {
                Spacer(modifier = Modifier.height(14.dp))
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = GlassSurfaceTranslucent,
                    border = androidx.compose.foundation.BorderStroke(1.dp, GlassCardBorderSubtle),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            val originLabel = buildString {
                                append("SMS")
                                if (expense.sender.isNotBlank()) {
                                    append(" · ")
                                    append(expense.sender)
                                }
                                append(" · #")
                                append(expense.id)
                            }
                            Text(
                                text = originLabel,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = FontFamily.Monospace
                                ),
                                color = SavioSlateMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Surface(
                                shape = RoundedCornerShape(7.dp),
                                color = GlassCardBg,
                                border = androidx.compose.foundation.BorderStroke(1.dp, GlassCardBorder),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(7.dp))
                                    .clickable {
                                        clipboardManager.setText(AnnotatedString(expense.rawBody))
                                        copiedToClipboard = true
                                    }
                            ) {
                                Text(
                                    text = if (copiedToClipboard) "Copied" else "Copy",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = com.example.ui.theme.SavioAccentText,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(7.dp))

                        Text(
                            text = expense.rawBody,
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontFamily = FontFamily.Monospace,
                                fontSize = 11.5.sp,
                                lineHeight = 17.sp
                            ),
                            color = SavioSlateBody
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Quiet Danger Footer with 2-Step Inline Delete Confirmation
            if (confirmDelete) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = { confirmDelete = false },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp),
                        shape = RoundedCornerShape(12.dp),
                        border = androidx.compose.foundation.BorderStroke(1.dp, GlassCardBorder)
                    ) {
                        Text(
                            text = "Cancel",
                            color = SavioSlateBody,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp
                        )
                    }
                    Button(
                        onClick = {
                            confirmDelete = false
                            onDelete()
                        },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("detail_confirm_delete_button"),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = SavioSpendRose,
                            contentColor = SavioForestInk
                        )
                    ) {
                        Text(
                            text = "Confirm Delete",
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp
                        )
                    }
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onToggleBlacklist,
                        modifier = Modifier
                            .weight(1.35f)
                            .height(48.dp),
                        shape = RoundedCornerShape(12.dp),
                        border = androidx.compose.foundation.BorderStroke(
                            1.dp,
                            if (isBlacklisted) SavioEmeraldBorder else GlassCardBorder
                        ),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = if (isBlacklisted) SavioEmeraldContainer else GlassCardBg
                        )
                    ) {
                        Text(
                            text = if (isBlacklisted) "Unblacklist Merchant" else "Blacklist Merchant",
                            color = if (isBlacklisted) SavioEmerald else SavioSlateBody,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.5.sp,
                            maxLines = 1
                        )
                    }

                    OutlinedButton(
                        onClick = { confirmDelete = true },
                        modifier = Modifier
                            .weight(0.85f)
                            .height(48.dp)
                            .testTag("detail_delete_button"),
                        shape = RoundedCornerShape(12.dp),
                        border = androidx.compose.foundation.BorderStroke(1.dp, SavioSpendRoseBorder),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = SavioSpendRoseBg
                        )
                    ) {
                        Text(
                            text = "Delete",
                            color = SavioSpendRose,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.5.sp
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(24.dp))
        }

        if (showEditMerchantDialog) {
            AlertDialog(
                onDismissRequest = { showEditMerchantDialog = false },
                title = {
                    Text(
                        text = "Edit Merchant Name",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = SavioSlateDark
                    )
                },
                text = {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = "Renaming this merchant will update this transaction, match past transactions, and save an automatic classification and alias rule for future SMS from '${expense.merchantOrRecipient}'.",
                            style = MaterialTheme.typography.bodySmall,
                            color = SavioSlateMuted
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                        OutlinedTextField(
                            value = editedMerchantName,
                            onValueChange = { editedMerchantName = it },
                            label = { Text("Merchant Name") },
                            placeholder = { Text("e.g. Swiggy") },
                            singleLine = true,
                            shape = SavioInputShape,
                            colors = savioOutlinedTextFieldColors(),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                },
                confirmButton = {
                    Button(
                        onClick = {
                            if (editedMerchantName.isNotBlank()) {
                                onEditMerchant?.invoke(
                                    expense.id,
                                    expense.merchantOrRecipient,
                                    editedMerchantName.trim(),
                                    expense.category
                                )
                                showEditMerchantDialog = false
                            }
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = SavioEmerald,
                            contentColor = SavioOnAccent
                        ),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("Save & Apply Rule")
                    }
                },
                dismissButton = {
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        if (canUndoMerchant) {
                            TextButton(
                                onClick = {
                                    editedMerchantName = originalParsedMerchant!!
                                }
                            ) {
                                Text("Reset to Original", color = com.example.ui.theme.SavioAccentText)
                            }
                        }
                        TextButton(onClick = { showEditMerchantDialog = false }) {
                            Text("Cancel", color = SavioSlateMuted)
                        }
                    }
                },
                shape = RoundedCornerShape(20.dp),
                containerColor = GlassCardBg
            )
        }
    }
}

@Composable
private fun DetailQuickActionTile(
    icon: ImageVector,
    label: String,
    isActive: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (isActive) SavioEmeraldContainer else GlassSurfaceTranslucent,
        border = androidx.compose.foundation.BorderStroke(
            1.dp,
            if (isActive) SavioEmerald else GlassCardBorder
        ),
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (isActive) SavioEmerald else SavioSlateDark,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                ),
                color = if (isActive) SavioEmerald else SavioSlateDark,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

private fun getCategoryIcon(category: String): ImageVector {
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RefundSettlementDialog(
    expense: ExpenseEntity,
    currency: String,
    onDismiss: () -> Unit,
    onConfirmSettlement: (Double) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val effectiveCurrency = if (currency.isNotBlank()) currency else expense.currency
    val numberFormatter = sharedTransactionNumberFormatter

    var settlementInput by remember(expense.refundedAmount) {
        mutableStateOf(
            if (expense.refundedAmount > 0.0) {
                String.format(Locale.US, "%.2f", expense.refundedAmount)
            } else ""
        )
    }

    val parsedSettlement = (settlementInput.toDoubleOrNull() ?: 0.0).coerceIn(0.0, expense.amount.coerceAtLeast(0.0))
    val netRemaining = (expense.amount - parsedSettlement).coerceAtLeast(0.0)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = SavioSheetShape,
        containerColor = GlassCardBg,
        tonalElevation = 0.dp,
        modifier = Modifier
            .navigationBarsPadding()
            .imePadding()
            .testTag("refund_settlement_bottom_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .verticalScroll(rememberScrollState())
        ) {
            // Action-Sheet Stack Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Log Refund or Split",
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 19.sp,
                            letterSpacing = (-0.3).sp
                        ),
                        color = SavioSlateDark
                    )
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(
                        text = "${expense.merchantOrRecipient} · Original $effectiveCurrency${numberFormatter.format(expense.amount)}",
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            fontFeatureSettings = "tnum"
                        ),
                        color = SavioSlateMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Surface(
                    shape = CircleShape,
                    color = GlassSurfaceTranslucent,
                    border = androidx.compose.foundation.BorderStroke(1.dp, GlassCardBorder),
                    modifier = Modifier.size(48.dp)
                ) {
                    IconButton(onClick = onDismiss) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Close",
                            tint = SavioSlateBody,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Refunded Amount Input
            Text(
                text = "REFUNDED / SETTLED AMOUNT",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.6.sp
                ),
                color = SavioSlateMuted
            )
            Spacer(modifier = Modifier.height(6.dp))
            OutlinedTextField(
                value = settlementInput,
                onValueChange = { input ->
                    val filtered = input.filter { it.isDigit() || it == '.' }
                    if (filtered.count { it == '.' } <= 1) {
                        settlementInput = filtered
                    }
                },
                placeholder = { Text("0.00", color = SavioSlateMuted) },
                prefix = {
                    Text(
                        text = "$effectiveCurrency ",
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.ExtraBold,
                            color = com.example.ui.theme.SavioAccentText
                        )
                    )
                },
                textStyle = MaterialTheme.typography.titleMedium.copy(
                    fontWeight = FontWeight.ExtraBold,
                    fontFeatureSettings = "tnum",
                    color = SavioSlateDark
                ),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                shape = SavioInputShape,
                colors = savioOutlinedTextFieldColors(),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("refund_amount_input")
            )

            Spacer(modifier = Modifier.height(12.dp))

            // 4-Up Quick Split Tiles (Action Grid twin)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(
                    "100%" to expense.amount,
                    "50%" to expense.amount / 2.0,
                    "33%" to expense.amount / 3.0,
                    "25%" to expense.amount / 4.0
                ).forEach { (pctLabel, amt) ->
                    val isSelectedPreset = settlementInput.isNotBlank() && kotlin.math.abs(parsedSettlement - amt) < 0.05
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (isSelectedPreset) SavioEmeraldContainer else GlassSurfaceTranslucent,
                        border = androidx.compose.foundation.BorderStroke(
                            1.dp,
                            if (isSelectedPreset) SavioEmerald else GlassCardBorder
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable {
                                settlementInput = String.format(Locale.US, "%.2f", amt)
                            }
                            .testTag("refund_preset_$pctLabel")
                    ) {
                        Column(
                            modifier = Modifier.padding(vertical = 9.dp, horizontal = 4.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = pctLabel,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 12.sp
                                ),
                                color = if (isSelectedPreset) SavioEmerald else SavioSlateDark,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = "$effectiveCurrency${Math.round(amt)}",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    fontFeatureSettings = "tnum"
                                ),
                                color = if (isSelectedPreset) SavioEmerald else SavioSlateMuted,
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Hairline-Grouped Live Ledger Impact Sheet
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = GlassCardBg,
                border = androidx.compose.foundation.BorderStroke(1.dp, GlassCardBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 11.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Original Charge",
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.SemiBold
                            ),
                            color = SavioSlateMuted
                        )
                        Text(
                            text = "$effectiveCurrency${numberFormatter.format(expense.amount)}",
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                fontFeatureSettings = "tnum"
                            ),
                            color = SavioSlateDark
                        )
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(1.dp)
                            .background(GlassCardBorderSubtle)
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 11.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Excluded Refund / Split",
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.SemiBold
                            ),
                            color = SavioSlateMuted
                        )
                        Text(
                            text = "-$effectiveCurrency${numberFormatter.format(parsedSettlement)}",
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                fontFeatureSettings = "tnum"
                            ),
                            color = com.example.ui.theme.SavioAccentText
                        )
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(1.dp)
                            .background(GlassCardBorderSubtle)
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(GlassSurfaceTranslucent)
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Net Spend Counted",
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            color = SavioSlateDark
                        )
                        Text(
                            text = "$effectiveCurrency${numberFormatter.format(netRemaining)}",
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontSize = 15.sp,
                                fontWeight = FontWeight.ExtraBold,
                                fontFeatureSettings = "tnum"
                            ),
                            color = if (netRemaining == 0.0) SavioEmerald else SavioSlateDark
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Footer CTA Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (expense.refundedAmount > 0.0 || parsedSettlement > 0.0) {
                    OutlinedButton(
                        onClick = {
                            onConfirmSettlement(0.0)
                            onDismiss()
                        },
                        shape = RoundedCornerShape(13.dp),
                        border = androidx.compose.foundation.BorderStroke(1.dp, SavioSpendRoseBorder),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = SavioSpendRoseBg,
                            contentColor = SavioSpendRose
                        ),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("refund_clear_button")
                    ) {
                        Text(
                            text = "Clear",
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp
                        )
                    }
                }

                Button(
                    onClick = {
                        onConfirmSettlement(parsedSettlement)
                        onDismiss()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = SavioEmerald,
                        contentColor = SavioOnAccent
                    ),
                    shape = RoundedCornerShape(13.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("refund_apply_button")
                ) {
                    Text(
                        text = "Apply Settlement",
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.5.sp
                    )
                }
            }

            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}

