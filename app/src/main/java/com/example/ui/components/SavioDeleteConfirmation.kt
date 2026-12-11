package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.ui.theme.GlassCardBg
import com.example.ui.theme.GlassCardBorder
import com.example.ui.theme.SavioCardShape
import com.example.ui.theme.SavioInputShape
import com.example.ui.theme.SavioSlateBody
import com.example.ui.theme.SavioSlateDark
import com.example.ui.theme.SavioSpendRose

@Composable
internal fun SavioDeleteConfirmation(
    title: String,
    message: String,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
    confirmLabel: String = "Delete",
    details: (@Composable () -> Unit)? = null
) {
    val colors = MaterialTheme.colorScheme
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.widthIn(max = 420.dp)
            .border(1.dp, GlassCardBorder, SavioCardShape),
        shape = SavioCardShape,
        containerColor = GlassCardBg,
        tonalElevation = 0.dp,
        icon = { Icon(Icons.Default.DeleteOutline, contentDescription = null, tint = SavioSpendRose) },
        title = { Text(title, style = MaterialTheme.typography.titleLarge, color = SavioSlateDark) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(message, style = MaterialTheme.typography.bodyMedium, color = SavioSlateBody)
                details?.invoke()
            }
        },
        dismissButton = {
            OutlinedButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = 48.dp),
                shape = SavioInputShape,
                border = BorderStroke(1.dp, GlassCardBorder),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = SavioSlateBody)
            ) { Text("Cancel") }
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                modifier = Modifier.heightIn(min = 48.dp),
                shape = SavioInputShape,
                colors = ButtonDefaults.buttonColors(containerColor = colors.error, contentColor = colors.onError)
            ) { Text(confirmLabel) }
        }
    )
}
