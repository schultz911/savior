package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.ExpenseEntity
import com.example.sms.SmsParser
import com.example.ui.theme.GlassBackground
import com.example.ui.theme.GlassCardBg
import com.example.ui.theme.GlassCardBorder
import com.example.ui.theme.SavioEmerald
import com.example.ui.theme.SavioInputShape
import com.example.ui.theme.SavioPillShape
import com.example.ui.theme.SavioSheetShape
import com.example.ui.theme.SavioSlateBody
import com.example.ui.theme.SavioSlateDark
import com.example.ui.theme.SavioSlateMuted
import com.example.ui.theme.SavioTransferIndigo
import com.example.ui.theme.SavioTransferIndigoBg
import com.example.ui.theme.savioOutlinedTextFieldColors
import java.text.NumberFormat
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UnknownTransferSheet(
    expense: ExpenseEntity,
    currency: String,
    onResolve: (isSelf: Boolean, displayName: String, matchPattern: String, saveRule: Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val extractedToken = remember(expense.id) {
        SmsParser.extractTransferDestinationToken(expense.rawBody, expense.merchantOrRecipient) ?: ""
    }

    var isSelf by remember(expense.id) { mutableStateOf(false) }
    var displayName by remember(expense.id) {
        mutableStateOf(
            if (expense.merchantOrRecipient.equals("Unknown", ignoreCase = true) ||
                expense.merchantOrRecipient.equals("Transfer Recipient", ignoreCase = true)
            ) "" else expense.merchantOrRecipient
        )
    }
    var matchPattern by remember(expense.id) { mutableStateOf(extractedToken) }
    var saveRule by remember(expense.id) { mutableStateOf(extractedToken.isNotBlank()) }

    val numberFormatter = remember {
        NumberFormat.getNumberInstance(Locale.US).apply {
            minimumFractionDigits = 2
            maximumFractionDigits = 2
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = SavioSheetShape,
        containerColor = GlassCardBg,
        tonalElevation = 0.dp,
        modifier = Modifier
            .navigationBarsPadding()
            .imePadding()
            .testTag("unknown_transfer_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(CircleShape)
                            .background(SavioTransferIndigoBg),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.SwapHoriz,
                            contentDescription = null,
                            tint = SavioTransferIndigo,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text(
                            text = "Identify Unknown Transfer",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = SavioSlateDark
                        )
                        Text(
                            text = "$currency${numberFormatter.format(expense.amount)} • ${expense.accountInfo.ifBlank { "Bank Transfer" }}",
                            style = MaterialTheme.typography.bodySmall,
                            color = SavioSlateMuted
                        )
                    }
                }
                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Close",
                        tint = SavioSlateMuted
                    )
                }
            }

            // Mode toggle: Name Recipient vs Self Transfer
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                FilterChip(
                    selected = !isSelf,
                    onClick = {
                        isSelf = false
                        if (displayName == "Self Transfer") displayName = ""
                    },
                    label = { Text("Name Recipient", fontWeight = FontWeight.SemiBold) },
                    shape = SavioPillShape,
                    colors = FilterChipDefaults.filterChipColors(
                        containerColor = GlassBackground,
                        labelColor = SavioSlateBody,
                        selectedContainerColor = SavioTransferIndigoBg,
                        selectedLabelColor = SavioTransferIndigo
                    ),
                    border = FilterChipDefaults.filterChipBorder(
                        enabled = true,
                        selected = !isSelf,
                        borderColor = GlassCardBorder,
                        selectedBorderColor = SavioTransferIndigo.copy(alpha = 0.35f)
                    ),
                    modifier = Modifier.weight(1f)
                )
                FilterChip(
                    selected = isSelf,
                    onClick = {
                        isSelf = true
                        if (displayName.isBlank()) displayName = "Self Transfer"
                    },
                    label = { Text("Mark as Self", fontWeight = FontWeight.SemiBold) },
                    shape = SavioPillShape,
                    colors = FilterChipDefaults.filterChipColors(
                        containerColor = GlassBackground,
                        labelColor = SavioSlateBody,
                        selectedContainerColor = SavioEmerald,
                        selectedLabelColor = com.example.ui.theme.SavioOnAccent
                    ),
                    border = FilterChipDefaults.filterChipBorder(
                        enabled = true,
                        selected = isSelf,
                        borderColor = GlassCardBorder,
                        selectedBorderColor = SavioEmerald
                    ),
                    modifier = Modifier.weight(1f)
                )
            }

            OutlinedTextField(
                value = displayName,
                onValueChange = { displayName = it },
                label = { Text(if (isSelf) "Self Account Label (optional)" else "Recipient Name") },
                placeholder = { Text(if (isSelf) "Self Transfer" else "e.g. Mom, Landlord, Savings A/c") },
                singleLine = true,
                shape = SavioInputShape,
                colors = savioOutlinedTextFieldColors(),
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = matchPattern,
                onValueChange = { matchPattern = it },
                label = { Text("Future Rule Match Token (Account / VPA)") },
                placeholder = { Text("e.g. XX9999 or user@upi") },
                singleLine = true,
                shape = SavioInputShape,
                colors = savioOutlinedTextFieldColors(),
                modifier = Modifier.fillMaxWidth()
            )

            Surface(
                shape = RoundedCornerShape(14.dp),
                color = GlassBackground,
                border = BorderStroke(1.dp, GlassCardBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Save rule for future transfers",
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = SavioSlateDark
                        )
                        Text(
                            text = "Auto-apply when SMS matches token above",
                            style = MaterialTheme.typography.labelSmall,
                            color = SavioSlateMuted
                        )
                    }
                    Switch(
                        checked = saveRule,
                        onCheckedChange = { saveRule = it },
                        colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = SavioEmerald),
                        modifier = Modifier.semantics { contentDescription = "Save rule for future transfers" }
                    )
                }
            }

            if (expense.rawBody.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = GlassBackground,
                    border = BorderStroke(1.dp, GlassCardBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = expense.rawBody,
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                        color = SavioSlateBody,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            Button(
                onClick = {
                    val effectiveName = displayName.trim().ifBlank { if (isSelf) "Self Transfer" else "Transfer Recipient" }
                    onResolve(isSelf, effectiveName, matchPattern.trim(), saveRule && matchPattern.isNotBlank())
                },
                enabled = isSelf || displayName.isNotBlank(),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (isSelf) SavioEmerald else SavioTransferIndigo,
                    contentColor = if (isSelf) com.example.ui.theme.SavioOnAccent else MaterialTheme.colorScheme.onError
                ),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
            ) {
                Text(
                    text = if (isSelf) "Save as Self Transfer" else "Save Recipient",
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}
