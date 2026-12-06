package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.InstrumentRuleEntity
import com.example.ui.theme.GlassCardBg
import com.example.ui.theme.GlassCardBorder
import com.example.ui.theme.GlassCardBorderSubtle
import com.example.ui.theme.GlassSurfaceTranslucent
import com.example.ui.theme.SavioEmerald
import com.example.ui.theme.SavioEmeraldBorder
import com.example.ui.theme.SavioEmeraldContainer
import com.example.ui.theme.SavioForestInk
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
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun InstrumentEditorSheet(
    initialRule: InstrumentRuleEntity,
    onSave: (InstrumentRuleEntity) -> Unit,
    onDelete: ((Long) -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var bankName by remember(initialRule.id, initialRule) { mutableStateOf(initialRule.bankName) }
    var cardOrAccountName by remember(initialRule.id, initialRule) { mutableStateOf(initialRule.cardOrAccountName) }
    var last4 by remember(initialRule.id, initialRule) { mutableStateOf(initialRule.last4) }
    val markerList = remember(initialRule.id, initialRule) {
        mutableStateListOf<String>().apply { addAll(initialRule.getMarkerList()) }
    }
    var newMarkerText by remember(initialRule.id, initialRule) { mutableStateOf("") }
    var errorMessage by remember(initialRule.id, initialRule) { mutableStateOf<String?>(null) }
    var confirmDelete by remember(initialRule.id, initialRule) { mutableStateOf(false) }
    var isSaving by remember(initialRule.id, initialRule) { mutableStateOf(false) }
    val focusManager = LocalFocusManager.current

    fun addCurrentMarker() {
        val trimmed = com.example.util.InputValidation.sanitizeUserText(newMarkerText, 48)
        if (trimmed.isNotBlank()) {
            if (!markerList.any { it.equals(trimmed, ignoreCase = true) }) {
                markerList.add(trimmed)
            }
            newMarkerText = ""
            errorMessage = null
            focusManager.clearFocus()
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
            .testTag("instrument_editor_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 26.dp)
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
                        text = if (initialRule.id != 0L) "Edit Instrument" else "Configure Instrument",
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 19.sp,
                            letterSpacing = (-0.3).sp
                        ),
                        color = SavioSlateDark
                    )
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(
                        text = "Same last 4 digits auto-club across SMS alerts",
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.5.sp),
                        color = SavioSlateMuted
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Surface(
                    shape = CircleShape,
                    color = GlassSurfaceTranslucent,
                    border = BorderStroke(1.dp, GlassCardBorder),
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

            // Hairline-Grouped Identity Sheet
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = GlassCardBg,
                border = BorderStroke(1.dp, GlassCardBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    ActionSheetInlineFieldRow(
                        label = "Bank / Issuer",
                        value = bankName,
                        placeholder = "e.g. HDFC Bank",
                        onValueChange = {
                            bankName = it
                            errorMessage = null
                        },
                        fieldTestTag = "instrument_bank_input"
                    )

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(1.dp)
                            .background(GlassCardBorderSubtle)
                    )

                    ActionSheetInlineFieldRow(
                        label = "Card / Account",
                        value = cardOrAccountName,
                        placeholder = "e.g. Millennia Card",
                        onValueChange = {
                            cardOrAccountName = it
                            errorMessage = null
                        },
                        fieldTestTag = "instrument_card_input"
                    )

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(1.dp)
                            .background(GlassCardBorderSubtle)
                    )

                    ActionSheetInlineFieldRow(
                        label = "Last 4 Digits",
                        value = last4,
                        placeholder = "4821",
                        onValueChange = {
                            if (it.length <= 6) {
                                last4 = it.uppercase(Locale.US)
                                errorMessage = null
                            }
                        },
                        fieldTestTag = "instrument_last4_input",
                        isMonospace = true
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // SMS Regex Markers Section
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "SMS REGEX MARKERS",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.6.sp
                    ),
                    color = SavioSlateMuted
                )
                Surface(
                    shape = RoundedCornerShape(7.dp),
                    color = GlassSurfaceTranslucent,
                    border = BorderStroke(1.dp, GlassCardBorder)
                ) {
                    Text(
                        text = "${markerList.size} active",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        color = SavioSlateBody,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            if (markerList.isEmpty()) {
                Text(
                    text = "No custom SMS markers yet. Add a sender ID or regex below.",
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                    color = SavioSlateMuted
                )
            } else {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                    verticalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    markerList.forEachIndexed { index, marker ->
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = SavioEmeraldContainer,
                            border = BorderStroke(1.dp, SavioEmeraldBorder)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(start = 10.dp, end = 4.dp, top = 4.dp, bottom = 4.dp)
                            ) {
                                Text(
                                    text = marker,
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 11.5.sp
                                    ),
                                    color = com.example.ui.theme.SavioAccentText
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                IconButton(
                                    onClick = { markerList.remove(marker) },
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = "Remove marker",
                                        tint = com.example.ui.theme.SavioAccentText,
                                        modifier = Modifier.size(13.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Add Marker Input Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = newMarkerText,
                    onValueChange = { newMarkerText = it },
                    placeholder = {
                        Text(
                            text = "e.g. (?i)hdfc.*4821",
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontFamily = FontFamily.Monospace,
                                fontSize = 12.sp
                            )
                        )
                    },
                    textStyle = MaterialTheme.typography.bodySmall.copy(
                        fontFamily = FontFamily.Monospace,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = SavioSlateDark
                    ),
                    singleLine = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("instrument_new_marker_input"),
                    colors = savioOutlinedTextFieldColors(),
                    shape = SavioInputShape,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { addCurrentMarker() })
                )
                OutlinedButton(
                    onClick = { addCurrentMarker() },
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, GlassCardBorder),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = GlassSurfaceTranslucent,
                        contentColor = SavioSlateDark
                    ),
                    modifier = Modifier
                        .height(52.dp)
                        .testTag("instrument_add_marker_button")
                ) {
                    Text(
                        text = "+ Add",
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.5.sp
                    )
                }
            }

            if (errorMessage != null) {
                Spacer(modifier = Modifier.height(10.dp))
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = SavioSpendRoseBg,
                    border = BorderStroke(1.dp, SavioSpendRoseBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = errorMessage ?: "",
                        color = SavioSpendRose,
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        ),
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(18.dp))

            // Footer with 2-Step Inline Delete Confirmation
            if (confirmDelete && initialRule.id != 0L && onDelete != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = { confirmDelete = false },
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, GlassCardBorder),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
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
                            onDelete(initialRule.id)
                            onDismiss()
                        },
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = SavioSpendRose,
                            contentColor = SavioForestInk
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("instrument_confirm_delete_button")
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
                    if (initialRule.id != 0L && onDelete != null) {
                        OutlinedButton(
                            onClick = { confirmDelete = true },
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, SavioSpendRoseBorder),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = SavioSpendRoseBg,
                                contentColor = SavioSpendRose
                            ),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("instrument_delete_button")
                        ) {
                            Text(
                                text = "Delete",
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp
                            )
                        }
                    }

                    Button(
                        enabled = !isSaving,
                        onClick = {
                            if (isSaving) return@Button
                            val cleanBank = com.example.util.InputValidation.sanitizeUserText(bankName, 48)
                            val cleanCard = com.example.util.InputValidation.sanitizeUserText(cardOrAccountName, 48)
                            val cleanLast4 = com.example.util.InputValidation.sanitizeUserText(last4, 12).uppercase(Locale.US)

                            if (newMarkerText.trim().isNotBlank()) {
                                val trimmed = com.example.util.InputValidation.sanitizeUserText(newMarkerText, 48)
                                if (trimmed.isNotBlank() && !markerList.any { it.equals(trimmed, ignoreCase = true) }) {
                                    markerList.add(trimmed)
                                }
                                newMarkerText = ""
                            }

                            if (cleanBank.isBlank() && cleanCard.isBlank() && cleanLast4.isBlank() && markerList.isEmpty()) {
                                errorMessage = "Provide at least a bank name, card name, last 4 digits, or marker."
                                return@Button
                            }

                            isSaving = true
                            val updatedRule = initialRule.copy(
                                bankName = cleanBank,
                                cardOrAccountName = cleanCard,
                                last4 = cleanLast4,
                                markers = InstrumentRuleEntity.markersToString(markerList)
                            )
                            onSave(updatedRule)
                            onDismiss()
                        },
                        shape = RoundedCornerShape(13.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = SavioEmerald,
                            contentColor = SavioOnAccent
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("instrument_save_button")
                    ) {
                        Text(
                            text = if (initialRule.id != 0L) "Update Instrument" else "Save Instrument",
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.5.sp
                            )
                        )
                    }
                }
            }
        }
    }
}
