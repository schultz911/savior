package com.example.ui.components

import androidx.compose.ui.platform.LocalContext
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import kotlinx.coroutines.launch
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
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
import androidx.compose.material.icons.automirrored.filled.CallSplit
import androidx.compose.material.icons.filled.Category
import com.example.sms.SmsParser
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.EventRepeat
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.ExpenseEntity
import com.example.ui.theme.GlassBackground
import com.example.ui.theme.GlassCardBg
import com.example.ui.theme.GlassCardBorder
import com.example.ui.theme.GlassCardBorderSubtle
import com.example.ui.theme.GlassSurfaceTranslucent
import com.example.ui.theme.SavioBlacklistBg
import com.example.ui.theme.SavioBlacklistMuted
import com.example.ui.theme.SavioBlacklistRed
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
import com.example.ui.theme.savioOutlinedTextFieldColors
import java.util.Date


@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TransactionDetailBottomSheet(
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
    onEditMerchant: ((id: Long, newMerchant: String) -> Unit)? = null,
    isInstrumentUnregistered: Boolean = false,
    onRegisterInstrument: (() -> Unit)? = null,
    onOpenRefundSettlementDialog: () -> Unit = {}
) {
    val repository = (LocalContext.current.applicationContext as? com.example.SpendTrackerApplication)?.repository
    val renameScope = rememberCoroutineScope()
    var renamePreview by remember(expense.id) { mutableStateOf<Pair<String, Set<Long>>?>(null) }
    var editingRenameRule by remember(expense.id) { mutableStateOf(false) }
    var renameCategory by remember(expense.id) { mutableStateOf(expense.category) }
    var showRenameCategories by remember { mutableStateOf(false) }
    var renameError by remember { mutableStateOf(false) }
    var savingRenameRule by remember { mutableStateOf(false) }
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
                if (!expense.isRefundOrReversal && expense.amount > 0.0) {
                    DetailQuickActionTile(
                        icon = Icons.AutoMirrored.Filled.CallSplit,
                        label = if (expense.refundedAmount > 0.0) "Settled" else "Refund",
                        isActive = expense.refundedAmount > 0.0,
                        onClick = onOpenRefundSettlementDialog,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("detail_action_refund")
                    )
                }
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
                                                onEditMerchant(expense.id, targetName)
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

                    if (expense.refundPurchaseId != null) {
                        Text("Refund applied to its purchase", modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp))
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
                                modifier = Modifier
                                    .semantics { contentDescription = "Exclude from spend" }
                                    .testTag("detail_exclude_switch")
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
                                    .minimumInteractiveComponentSize()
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
                            color = if (isBlacklisted) com.example.ui.theme.SavioAccentText else SavioSlateBody,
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
            LaunchedEffect(expense.id) {
                editingRenameRule = false
                renameCategory = expense.category
                renameError = false
                renamePreview = repository?.previewMerchantRename(expense.id)
            }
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
                            text = if (editingRenameRule) {
                                val preview = renamePreview
                                if (preview == null) "This transaction has no reliable match for a rule."
                                else "Match: ${com.example.data.MerchantRenameRule.label(preview.first)}. Apply the name and category to ${preview.second.size} existing transactions and future matches."
                            } else "This changes the name on this transaction.",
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
                        if (editingRenameRule) {
                            Box {
                                TextButton(onClick = { showRenameCategories = true }) { Text(renameCategory) }
                                DropdownMenu(expanded = showRenameCategories, onDismissRequest = { showRenameCategories = false }) {
                                    com.example.ai.OpenRouterCategorizer.KNOWN_CATEGORIES.forEach { category ->
                                        DropdownMenuItem(text = { Text(category) }, onClick = {
                                            renameCategory = category
                                            showRenameCategories = false
                                        })
                                    }
                                }
                            }
                            if (renameError) Text("The rule could not be saved. Review the updated matches and try again.")
                            TextButton(onClick = { editingRenameRule = false }) { Text("This transaction only") }
                        } else if (renamePreview != null) {
                            TextButton(onClick = { editingRenameRule = true }) { Text("Set a matching rule") }
                        }
                    }
                },
                confirmButton = {
                    Button(
                        enabled = !savingRenameRule && editedMerchantName.isNotBlank() &&
                            (!editingRenameRule || renamePreview != null),
                        onClick = {
                            if (editingRenameRule) {
                                val preview = renamePreview ?: return@Button
                                val alias = editedMerchantName.trim()
                                val category = renameCategory
                                savingRenameRule = true
                                renameScope.launch {
                                    try {
                                        if (repository?.applyMerchantRename(expense.id, alias, category, preview) == true) {
                                            showEditMerchantDialog = false
                                        } else {
                                            renamePreview = repository?.previewMerchantRename(expense.id)
                                            renameError = true
                                        }
                                    } catch (e: kotlinx.coroutines.CancellationException) {
                                        throw e
                                    } catch (_: Exception) {
                                        renameError = true
                                    } finally {
                                        savingRenameRule = false
                                    }
                                }
                            } else if (editedMerchantName.isNotBlank()) {
                                onEditMerchant?.invoke(
                                    expense.id,
                                    editedMerchantName.trim()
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
                        Text(if (editingRenameRule) "Save & Apply Rule" else "Save")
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
            if (isActive) com.example.ui.theme.SavioAccentText else GlassCardBorder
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
                tint = if (isActive) com.example.ui.theme.SavioAccentText else SavioSlateDark,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                ),
                color = if (isActive) com.example.ui.theme.SavioAccentText else SavioSlateDark,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

