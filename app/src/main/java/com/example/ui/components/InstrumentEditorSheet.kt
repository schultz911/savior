package com.example.ui.components

import androidx.compose.ui.semantics.heading
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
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
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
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

internal class InstrumentSession : androidx.lifecycle.ViewModel() {
    var draft by mutableStateOf<InstrumentDraft?>(null)
        private set
    var rule: InstrumentRuleEntity?
        get() = draft?.initialRule
        set(value) { draft = value?.let(::InstrumentDraft) }
}

internal class InstrumentDraft(val initialRule: InstrumentRuleEntity) {
    var saving by mutableStateOf(false)
    val bankName = mutableStateOf(initialRule.bankName)
    val cardOrAccountName = mutableStateOf(initialRule.cardOrAccountName)
    val last4 = mutableStateOf(initialRule.last4)
    val markerList = mutableStateListOf<String>().apply { addAll(initialRule.getMarkerList()) }
    val newMarkerText = mutableStateOf("")
    val markerError = mutableStateOf<String?>(null)
    val bankError = mutableStateOf<String?>(null)
    val cardError = mutableStateOf<String?>(null)
    val errorMessage = mutableStateOf<String?>(null)
    val endingError = mutableStateOf<String?>(null)
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun InstrumentEditorSheet(
    initialRule: InstrumentRuleEntity,
    onSave: (InstrumentRuleEntity, List<InstrumentRuleEntity>) -> Unit,
    onDelete: ((Long) -> Unit)? = null,
    onDismiss: () -> Unit,
    draft: InstrumentDraft = remember(initialRule) { InstrumentDraft(initialRule) }
) {

    val review = rememberRuleReview()
    var bankName by draft.bankName
    var cardOrAccountName by draft.cardOrAccountName
    var last4 by draft.last4
    val markerList = draft.markerList
    var newMarkerText by draft.newMarkerText
    var markerError by draft.markerError
    var bankError by draft.bankError
    var cardError by draft.cardError
    val lengthError = "Use 48 characters or fewer."
    var errorMessage by draft.errorMessage
    var endingError by draft.endingError
    ProtectNotificationDraft(
        bankName != initialRule.bankName || cardOrAccountName != initialRule.cardOrAccountName ||
            last4 != initialRule.last4 || newMarkerText.isNotEmpty() || markerList.toList() != initialRule.getMarkerList()
    )
    val identityPosition = remember { BringIntoViewRequester() }
    val markerPosition = remember { BringIntoViewRequester() }
    var submitAttempt by remember { androidx.compose.runtime.mutableIntStateOf(0) }
    LaunchedEffect(submitAttempt) {
        if (submitAttempt > 0) when {
            bankError != null || cardError != null || endingError != null -> identityPosition.bringIntoView()
            markerError != null -> markerPosition.bringIntoView()
        }
    }
    var confirmDelete by remember(initialRule.id, initialRule) { mutableStateOf(false) }
    val focusManager = LocalFocusManager.current

    fun normalized(value: String) = com.example.util.InputValidation.sanitizeUserText(value, Int.MAX_VALUE)

    fun addCurrentMarker(): Boolean {
        val trimmed = normalized(newMarkerText)
        markerError = when {
            trimmed.isBlank() -> "Enter an SMS marker"
            trimmed.length > 48 -> lengthError
            else -> null
        }
        if (markerError != null) {
            submitAttempt++
            return false
        }
        if (!markerList.any { it.equals(trimmed, ignoreCase = true) }) {
            markerList.add(trimmed)
        }
        newMarkerText = ""
        markerError = null
        errorMessage = null
        focusManager.clearFocus()
        return true
    }

    if (confirmDelete && onDelete != null) {
        InstrumentDeleteConfirmation(
            rule = initialRule,
            onDismiss = { confirmDelete = false },
            onConfirm = {
                confirmDelete = false
                onDelete(initialRule.id)
                onDismiss()
            }
        )
    }

    SavioModalBottomSheet(
        onDismissRequest = onDismiss,
        shape = SavioSheetShape,
        containerColor = GlassCardBg,
        tonalElevation = 0.dp,
        modifier = Modifier.testTag("instrument_editor_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 26.dp)
        ) {
            val scroll = rememberScrollState()
            Column(Modifier.weight(1f, fill = false).verticalScroll(scroll)) {
                // Action-Sheet Stack Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (initialRule.id != 0L) "Edit Instrument" else "Configure Instrument",
                            modifier = Modifier.semantics { heading() },
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 19.sp,
                                letterSpacing = (-0.3).sp
                            ),
                            color = SavioSlateDark
                        )
                        Spacer(modifier = Modifier.height(3.dp))
                        Text(
                            text = "Enter an issuer, account or card name, last four digits, or an SMS marker. One is enough. Names can have up to 48 characters each.",
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.5.sp),
                            color = SavioSlateMuted
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    SavioSheetCloseButton(onDismiss)
                }

                Spacer(modifier = Modifier.height(16.dp))

                // Hairline-Grouped Identity Sheet
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = GlassCardBg,
                    border = BorderStroke(1.dp, GlassCardBorder),
                    modifier = Modifier.fillMaxWidth().bringIntoViewRequester(identityPosition)
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        ActionSheetInlineFieldRow(
                            label = "Bank / issuer",
                            value = bankName,
                            placeholder = "e.g. HDFC Bank",
                            onValueChange = {
                                bankName = it
                                bankError = null
                                errorMessage = null
                            },
                            fieldTestTag = "instrument_bank_input",
                            errorMessage = bankError
                        )
                        bankError?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(1.dp)
                                .background(GlassCardBorderSubtle)
                        )

                        ActionSheetInlineFieldRow(
                            label = "Card / account",
                            value = cardOrAccountName,
                            placeholder = "e.g. Millennia Card",
                            onValueChange = {
                                cardOrAccountName = it
                                cardError = null
                                errorMessage = null
                            },
                            fieldTestTag = "instrument_card_input",
                            errorMessage = cardError
                        )
                        cardError?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(1.dp)
                                .background(GlassCardBorderSubtle)
                        )

                        ActionSheetInlineFieldRow(
                            label = "Last 4 digits",
                            value = last4,
                            placeholder = "4821",
                            onValueChange = {
                                last4 = it
                                endingError = null
                                errorMessage = null
                            },
                            fieldTestTag = "instrument_last4_input",
                            isMonospace = true,
                            errorMessage = endingError
                        )
                        endingError?.let { message ->
                            Text(
                                message,
                                color = SavioSpendRose,
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.padding(start = 14.dp, end = 14.dp, bottom = 10.dp)
                                    .semantics { liveRegion = LiveRegionMode.Polite }
                            )
                        }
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
                        text = "SMS MARKERS",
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
                        text = "Add a sender ID or text from the SMS. Advanced users can enter a regular expression.",
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                        color = SavioSlateMuted
                    )
                } else {
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(SelectorGap),
                        verticalArrangement = Arrangement.spacedBy(SelectorGap)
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
                                        modifier = Modifier.weight(1f, fill = false),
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

                // Add Marker Input Row (aligned with Material 3's 8dp floating label headroom)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(IntrinsicSize.Min),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = newMarkerText,
                        onValueChange = {
                            newMarkerText = it
                            markerError = null
                        },
                        isError = markerError != null,
                        label = { Text("SMS marker") },
                        placeholder = {
                            Text(
                                text = "e.g. HDFCBK",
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
                            .bringIntoViewRequester(markerPosition)
                            .testTag("instrument_new_marker_input"),
                        colors = savioOutlinedTextFieldColors(),
                        shape = SavioInputShape,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = { addCurrentMarker() })
                    )
                    OutlinedButton(
                        onClick = { addCurrentMarker() },
                        shape = SavioInputShape,
                        border = BorderStroke(1.dp, GlassCardBorder),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = GlassSurfaceTranslucent,
                            contentColor = SavioSlateDark
                        ),
                        modifier = Modifier
                            .padding(top = 8.dp)
                            .fillMaxHeight()
                            .heightIn(min = OutlinedTextFieldDefaults.MinHeight)
                            .testTag("instrument_add_marker_button")
                    ) {
                        Text(
                            text = "+ Add",
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.5.sp
                        )
                    }
                }
                if (markerError != null) {
                    Text(
                        text = markerError.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = SavioSpendRose,
                        modifier = Modifier
                            .padding(top = 4.dp, start = 4.dp)
                            .semantics { liveRegion = LiveRegionMode.Polite }
                    )
                }
            }
            if (scroll.canScrollForward) {
                Text("Scroll for more", style = MaterialTheme.typography.labelSmall, color = SavioSlateMuted)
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

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (initialRule.id != 0L && onDelete != null) {
                    OutlinedButton(
                        enabled = !draft.saving,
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
                    enabled = !draft.saving,
                    onClick = {
                        if (draft.saving) return@Button
                        submitAttempt++
                        val cleanBank = normalized(bankName)
                        val cleanCard = normalized(cardOrAccountName)
                        bankError = if (cleanBank.length > 48) lengthError else null
                        cardError = if (cleanCard.length > 48) lengthError else null
                        if (bankError != null || cardError != null) return@Button
                        val keepExistingEnding = initialRule.id != 0L && last4 == initialRule.last4
                        val cleanLast4 = if (keepExistingEnding) initialRule.last4 else last4.trim()
                        if (!keepExistingEnding && cleanLast4.isNotEmpty() &&
                            (cleanLast4.length != 4 || !cleanLast4.all { it in '0'..'9' })
                        ) {
                            endingError = "Enter exactly four digits."
                            return@Button
                        }

                        if (newMarkerText.isNotBlank() && !addCurrentMarker()) return@Button

                        if (cleanBank.isBlank() && cleanCard.isBlank() && cleanLast4.isBlank() && markerList.isEmpty()) {
                            errorMessage = "Provide at least a bank name, card name, last 4 digits, or marker."
                            return@Button
                        }

                        val updatedRule = initialRule.copy(
                            bankName = cleanBank,
                            cardOrAccountName = cleanCard,
                            last4 = cleanLast4,
                            markers = InstrumentRuleEntity.markersToString(markerList)
                        )
                        review.instrument(updatedRule) { matches ->
                            draft.saving = true
                            onSave(updatedRule, matches)
                        }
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
                        text = if (initialRule.id != 0L) "Update instrument" else "Save instrument",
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
