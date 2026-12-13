package com.example.ui.components

import androidx.compose.ui.semantics.heading
import androidx.compose.ui.platform.LocalContext
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.LaunchedEffect
import kotlinx.coroutines.launch
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.CallSplit
import androidx.compose.material.icons.filled.Check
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
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.testTag
import android.content.ClipData
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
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


@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun TransactionDetailBottomSheet(
    expense: ExpenseEntity,
    displayCurrency: String,
    conversionPending: Boolean,
    formattedDate: String,
    isBlacklisted: Boolean,
    typeColor: Color,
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
    val review = rememberRuleReview()
    val sheetScope = rememberCoroutineScope()
    var renamePreview by remember(expense.id) { mutableStateOf<Pair<String, Set<Long>>?>(null) }
    var editingRenameRule by remember(expense.id) { mutableStateOf(false) }
    var renameCategory by remember(expense.id) { mutableStateOf(expense.category) }
    var renameError by remember { mutableStateOf(false) }
    var savingRenameRule by remember { mutableStateOf(false) }
    var showEditMerchantDialog by remember { mutableStateOf(false) }
    var editedMerchantName by remember(expense.merchantOrRecipient) { mutableStateOf(expense.merchantOrRecipient) }
    ProtectNotificationDraft(
        showEditMerchantDialog && (editedMerchantName != expense.merchantOrRecipient ||
            editingRenameRule && renameCategory != expense.category)
    )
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

    SavioModalBottomSheet(
        onDismissRequest = onDismiss,
        shape = SavioSheetShape,
        containerColor = GlassCardBg,
        tonalElevation = 0.dp,
        modifier = Modifier.testTag("transaction_details_bottom_drawer")
    ) {
        val detailsScroll = rememberScrollState()
        Column(
            modifier = Modifier
                .weight(1f, fill = false)
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .verticalScroll(detailsScroll)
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
                        modifier = Modifier.semantics { heading() },
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 19.sp,
                            letterSpacing = (-0.3).sp,
                            textDecoration = if (isIgnored) TextDecoration.LineThrough else TextDecoration.None
                        ),
                        color = if (isIgnored) SavioBlacklistMuted else SavioSlateDark
                    )

                    Spacer(modifier = Modifier.height(5.dp))

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = formattedDate,
                            modifier = Modifier.align(Alignment.CenterVertically),
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                            color = SavioSlateMuted,
                            maxLines = 1
                        )
                        Surface(
                            shape = RoundedCornerShape(7.dp),
                            color = SavioEmeraldContainer,
                            border = androidx.compose.foundation.BorderStroke(1.dp, SavioEmeraldBorder),
                            modifier = Modifier
                                .align(Alignment.CenterVertically)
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
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                            )
                        }
                        if (isExcludedState || isBlacklisted) {
                            Surface(
                                shape = RoundedCornerShape(7.dp),
                                color = SavioBlacklistBg,
                                border = androidx.compose.foundation.BorderStroke(1.dp, SavioSpendRoseBorder),
                                modifier = Modifier.align(Alignment.CenterVertically)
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

                    val original = expense.sourceCurrency ?: expense.currency
                    AdaptiveAmount(
                        label = "Transaction amount",
                        amount = when {
                            conversionPending -> expense.sourceAmount ?: expense.amount
                            expense.isRefundOrReversal -> expense.amount
                            else -> -expense.amount
                        },
                        currency = if (conversionPending) {
                            com.example.data.ExchangeRates.code(original).ifBlank { original } + " "
                        } else displayCurrency,
                        showPositiveSign = !conversionPending && expense.isRefundOrReversal,
                        chipBackground = GlassBackground,
                        style = MaterialTheme.typography.headlineMedium.copy(
                            textDirection = TextDirection.Ltr,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 30.sp,
                            letterSpacing = (-0.6).sp,
                            fontFeatureSettings = "tnum",
                            textDecoration = if (isIgnored || expense.isFullyRefunded) TextDecoration.LineThrough else TextDecoration.None
                        ),
                        ink = if (isIgnored || expense.isFullyRefunded) SavioBlacklistMuted else typeColor
                    )
                    if (conversionPending) Text("Conversion pending", style = MaterialTheme.typography.bodySmall)
                    if (conversionPending && !expense.isRefundOrReversal) {
                        Text("Refund available after conversion.", style = MaterialTheme.typography.bodySmall)
                    }
                    if (!conversionPending && expense.refundedAmount > 0.0) {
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
                if (onToggleRecurring != null) DetailQuickActionTile(
                    icon = if (isRecurringState) Icons.Default.Check else Icons.Default.EventRepeat,
                    label = "Recurring",
                    isActive = isRecurringState,
                    isToggle = true,
                    onClick = {
                        isRecurringState = !isRecurringState
                        onToggleRecurring()
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("detail_action_recurring")
                )
                if (!conversionPending && !expense.isRefundOrReversal && expense.amount > 0.0) {
                    DetailQuickActionTile(
                        icon = Icons.AutoMirrored.Filled.CallSplit,
                        label = if (expense.refundedAmount > 0.0) "Edit refund" else "Refund",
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
                                .heightIn(min = 48.dp)
                                .padding(horizontal = 14.dp),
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
                            Spacer(Modifier.width(8.dp))
                            Row(
                                modifier = Modifier.weight(1f),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(7.dp, Alignment.End)
                            ) {
                                Text(
                                    text = expense.accountInfo.ifBlank { "Unidentified" },
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = SavioSlateDark,
                                    textAlign = TextAlign.End,
                                    modifier = Modifier.weight(1f)
                                )
                                if (isInstrumentUnregistered && onRegisterInstrument != null) {
                                    Surface(
                                        shape = RoundedCornerShape(7.dp),
                                        color = SavioGoldNotesBg,
                                        border = androidx.compose.foundation.BorderStroke(1.dp, SavioGoldNotesBorder),
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .clip(RoundedCornerShape(7.dp))
                                            .clickable(role = Role.Button) { onRegisterInstrument() }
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
                                .heightIn(min = 48.dp)
                                .padding(horizontal = 14.dp),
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
                                        .minimumInteractiveComponentSize()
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
                                            .minimumInteractiveComponentSize()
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
                                .testTag("detail_exclude_switch")
                                .toggleable(isExcludedState, role = Role.Switch) {
                                    isExcludedState = it
                                    onToggleExclude()
                                }
                                .padding(horizontal = 14.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (expense.isCreditCardBill || expense.isSelfTransfer)
                                    "Manual exclusion\nTurn off to clear this mark." else "Exclude from spend",
                                modifier = Modifier.weight(1f),
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.SemiBold
                                ),
                                color = SavioSlateMuted
                            )
                            Switch(
                                checked = isExcludedState,
                                onCheckedChange = null,
                                colors = savioSwitchColors(checkedTrack = SavioSpendRose, darkCheckedTrack = SavioSpendRose),
                                modifier = Modifier.height(48.dp)
                            )
                        }
                    }
                }
            }

            if (expense.rawBody.isNotBlank()) {
                Spacer(modifier = Modifier.height(14.dp))
                TransactionSource(expense)
            }

            Spacer(modifier = Modifier.height(14.dp))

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
                        text = if (isBlacklisted) "Unblacklist merchant" else "Blacklist merchant",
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

            Spacer(modifier = Modifier.height(24.dp))
        }

        if (detailsScroll.canScrollForward) {
            Text(
                "Scroll for more",
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
                style = MaterialTheme.typography.labelSmall,
                color = SavioSlateMuted
            )
        }

        if (confirmDelete) {
            SavioDeleteConfirmation(
                title = "Delete transaction?",
                deletingIds = setOf(expense.id),
                message = "Remove this transaction from your ledger.",
                details = { DeletePurchasePreview(expense, formattedDate, formatTransactionAmount(expense, displayCurrency)) },
                confirmLabel = "Delete transaction",
                onDismiss = { confirmDelete = false },
                onConfirm = {
                    confirmDelete = false
                    onDelete()
                }
            )
        }

        if (showEditMerchantDialog) {
            var missingMerchantName by remember { mutableStateOf(false) }
            val merchantNameCorrection = "Enter a merchant name."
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
                    val renameScroll = rememberScrollState()
                    Column {
                        Column(modifier = Modifier.fillMaxWidth().weight(1f, fill = false).verticalScroll(renameScroll)) {
                            Text(
                                text = if (editingRenameRule) {
                                    val preview = renamePreview
                                    if (preview == null) "This transaction has no reliable match for a rule."
                                    else androidx.compose.ui.res.pluralStringResource(
                                        com.example.R.plurals.rename_matches,
                                        preview.second.size,
                                        com.example.data.MerchantRenameRule.describe(preview.first),
                                        preview.second.size
                                    )
                                } else "This changes the name on this transaction.",
                                style = MaterialTheme.typography.bodySmall,
                                color = SavioSlateMuted
                            )
                            Spacer(modifier = Modifier.height(14.dp))
                            OutlinedTextField(
                                value = editedMerchantName,
                                onValueChange = {
                                    editedMerchantName = it
                                    if (it.isNotBlank()) missingMerchantName = false
                                },
                                isError = missingMerchantName,
                                supportingText = {
                                    Box(Modifier.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }) {
                                        if (missingMerchantName) Text(merchantNameCorrection, color = SavioSpendRose)
                                    }
                                },
                                label = { Text("Merchant name") },
                                placeholder = { Text("e.g. Swiggy") },
                                singleLine = true,
                                shape = SavioInputShape,
                                colors = savioOutlinedTextFieldColors(),
                                modifier = Modifier.fillMaxWidth().semantics {
                                    if (missingMerchantName) error(merchantNameCorrection)
                                }
                            )
                            if (editingRenameRule) {
                                Spacer(Modifier.height(12.dp))
                                Text("Category", style = MaterialTheme.typography.labelLarge, color = SavioSlateDark)
                                Spacer(Modifier.height(6.dp))
                                CategoryPills(
                                    categories = (listOf(expense.category) +
                                        com.example.ai.OpenRouterCategorizer.KNOWN_CATEGORIES)
                                        .filter(String::isNotBlank)
                                        .distinctBy { it.lowercase() },
                                    selected = renameCategory,
                                    enabled = !savingRenameRule,
                                    onSelect = { renameCategory = it }
                                )
                                if (renameError) Text("The rule could not be saved. Review the updated matches and try again.")
                            } else if (renamePreview != null) {
                                TextButton(onClick = { editingRenameRule = true }) { Text("Set a matching rule") }
                            }
                        }
                        if (renameScroll.canScrollForward) Text("Scroll for more", style = MaterialTheme.typography.labelSmall)
                        if (editingRenameRule) {
                            TextButton(enabled = !savingRenameRule, onClick = { editingRenameRule = false }) { Text("This transaction only") }
                        }
                    }
                },
                confirmButton = {
                    Button(
                        enabled = !savingRenameRule && (!editingRenameRule || renamePreview != null),
                        onClick = {
                            val alias = editedMerchantName.trim()
                            if (alias.isEmpty()) {
                                missingMerchantName = true
                                return@Button
                            }
                            if (editingRenameRule) {
                                val preview = renamePreview ?: return@Button
                                val category = renameCategory
                                review.merchant(preview.first, category, alias) { reviewed ->
                                    savingRenameRule = true
                                    sheetScope.launch {
                                        try {
                                            if (repository?.applyMerchantRename(expense.id, alias, category, preview, reviewed) == true) {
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
                                }
                            } else {
                                onEditMerchant?.invoke(
                                    expense.id,
                                    alias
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
                        Text(if (editingRenameRule) "Save & apply rule" else "Save")
                    }
                },
                dismissButton = {
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        if (canUndoMerchant) {
                            TextButton(
                                onClick = {
                                    editedMerchantName = originalParsedMerchant!!
                                    missingMerchantName = false
                                }
                            ) {
                                Text("Reset to original", color = com.example.ui.theme.SavioAccentText)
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
    modifier: Modifier = Modifier,
    isToggle: Boolean = false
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
            .then(
                if (isToggle) Modifier.toggleable(isActive, role = Role.Switch) { onClick() }
                else Modifier.clickable(onClick = onClick)
            )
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

@Composable
private fun TransactionSource(expense: ExpenseEntity) {
    val clipboard = LocalClipboard.current
    val sheetScope = rememberCoroutineScope()
    var copiedToClipboard by remember { mutableStateOf(false) }
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = GlassSurfaceTranslucent,
        border = androidx.compose.foundation.BorderStroke(1.dp, GlassCardBorderSubtle),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(start = 12.dp, end = 12.dp, bottom = 14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                val originLabel = buildString {
                    val generated = expense.sender == "Manual" && expense.rawBody.startsWith("Manual Entry:")
                    append(if (generated) "Entry summary" else "SMS")
                    if (!generated && expense.sender.isNotBlank()) {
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
                            sheetScope.launch {
                                clipboard.setClipEntry(ClipEntry(ClipData.newPlainText("SMS", expense.rawBody)))
                                copiedToClipboard = true
                            }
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

            Text(
                text = expense.rawBody,
                style = MaterialTheme.typography.bodySmall.copy(
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.5.sp,
                    lineHeight = 17.sp,
                    textDirection = TextDirection.Content
                ),
                color = SavioSlateBody
            )
        }
    }
}
