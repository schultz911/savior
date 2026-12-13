package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.ExpenseEntity
import com.example.ui.theme.GlassBackground
import com.example.ui.theme.GlassCardBorder
import com.example.ui.theme.SavioEmerald
import com.example.ui.theme.SavioEmeraldBorder
import com.example.ui.theme.SavioEmeraldContainer
import com.example.ui.theme.SavioSlateBody
import com.example.ui.theme.SavioSlateDark
import com.example.ui.theme.SavioSlateMuted
import com.example.ui.theme.SavioSpendRose
import com.example.ui.theme.SavioSpendRoseBg
import com.example.R

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DuplicateSpendResolutionSheet(
    duplicates: List<ExpenseEntity>,
    currency: String,
    onKeepSelected: (keepId: Long, deleteIds: List<Long>) -> Unit,
    onKeepAll: () -> Unit,
    onDismiss: () -> Unit
) {
    if (duplicates.isEmpty()) {
        LaunchedEffect(Unit) { onDismiss() }
        return
    }

    var selectedKeepId by remember(duplicates) { mutableLongStateOf(duplicates.first().id) }

    val numberFormatter = sharedTransactionNumberFormatter
    val keptExpense = duplicates.first { it.id == selectedKeepId }
    val deleteIds = duplicates.map { it.id }.filter { it != selectedKeepId }
    ProtectNotificationDraft(selectedKeepId != duplicates.first().id)
    var confirmDeletion by remember(duplicates, selectedKeepId) { mutableStateOf(false) }

    if (confirmDeletion) {
        val amount = "$currency${numberFormatter.format(keptExpense.amount)}"
        val date = com.example.util.Formatters.formatDate(keptExpense.timestamp, "MMMdjms")
        SavioDeleteConfirmation(
            title = "Delete possible duplicates?",
            deletingIds = deleteIds.toSet(),
            message = "Keep ${keptExpense.merchantOrRecipient} · $amount · $date · ${deletionAccount(keptExpense, duplicates)}. " +
                pluralStringResource(R.plurals.duplicate_delete_count, deleteIds.size, deleteIds.size),
            confirmLabel = "Delete duplicates",
            onDismiss = { confirmDeletion = false },
            onConfirm = {
                confirmDeletion = false
                onKeepSelected(selectedKeepId, deleteIds)
            }
        )
    }

    SavioModalBottomSheet(
        onDismissRequest = onDismiss,
        shape = com.example.ui.theme.SavioSheetShape,
        containerColor = com.example.ui.theme.GlassCardBg,
        tonalElevation = 0.dp,
        modifier = Modifier
            .navigationBarsPadding()
            .testTag("duplicate_spend_resolution_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            val scroll = rememberScrollState()
            Column(Modifier.weight(1f, fill = false).verticalScroll(scroll), verticalArrangement = Arrangement.spacedBy(12.dp)) {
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
                                .background(SavioSpendRoseBg),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Warning,
                                contentDescription = null,
                                tint = SavioSpendRose,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(
                                text = "Possible Duplicate Spends",
                                modifier = Modifier.semantics { heading() },
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = SavioSlateDark
                            )
                            Text(
                                text = "${duplicates.size} charges. Select one to keep. The others will be deleted.",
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

                // Candidate list
                duplicates.forEach { expense ->
                    var expanded by remember(expense.id, expense.rawBody) { mutableStateOf(false) }
                    var previewOverflows by remember(expense.id, expense.rawBody) { mutableStateOf(false) }
                    val isSelected = expense.id == selectedKeepId
                    val amount = "$currency${numberFormatter.format(expense.amount)}"
                    val date = com.example.util.Formatters.formatDate(expense.timestamp, "MMMdjms")
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = if (isSelected) SavioEmeraldContainer else GlassBackground,
                        border = BorderStroke(
                            width = if (isSelected) 1.5.dp else 1.dp,
                            color = if (isSelected) SavioEmeraldBorder else GlassCardBorder
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .selectable(selected = isSelected, role = Role.RadioButton) { selectedKeepId = expense.id }
                            .semantics {
                                contentDescription = "${expense.merchantOrRecipient}, $amount, $date"
                            }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            RadioButton(
                                selected = isSelected,
                                onClick = null,
                                colors = RadioButtonDefaults.colors(selectedColor = com.example.ui.theme.SavioAccentText)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = expense.merchantOrRecipient,
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                        color = SavioSlateDark,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = amount,
                                        style = MaterialTheme.typography.titleSmall.copy(
                                            fontWeight = FontWeight.Black,
                                            fontFeatureSettings = "tnum"
                                        ),
                                        color = SavioSpendRose
                                    )
                                }
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "$date • ${deletionAccount(expense, duplicates)} • ${expense.category}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = SavioSlateMuted
                                )
                                if (expense.rawBody.isNotBlank()) {
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text(
                                        text = expense.rawBody,
                                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                                        color = SavioSlateBody,
                                        maxLines = if (expanded) Int.MAX_VALUE else 3,
                                        overflow = TextOverflow.Ellipsis,
                                        onTextLayout = { if (!expanded) previewOverflows = it.hasVisualOverflow }
                                    )
                                    if (expanded || previewOverflows) {
                                        TextButton(onClick = { expanded = !expanded }) {
                                            Text(if (expanded) "Show less" else "Show full SMS")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))
            }
            if (scroll.canScrollForward) {
                Text("Scroll for more", style = MaterialTheme.typography.labelSmall)
            }
            // Actions
            Button(
                onClick = { confirmDeletion = true },
                enabled = deleteIds.isNotEmpty(),
                colors = ButtonDefaults.buttonColors(containerColor = SavioEmerald),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
            ) {
                Text(
                    text = "Review deletion",
                    color = com.example.ui.theme.SavioOnAccent,
                    fontWeight = FontWeight.Bold
                )
            }

            OutlinedButton(
                onClick = onKeepAll,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, GlassCardBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
            ) {
                Text(
                    text = "Keep all transactions",
                    color = SavioSlateDark,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}
