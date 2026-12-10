package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.ui.theme.GlassCardBg
import com.example.ui.theme.GlassCardBorder
import com.example.ui.theme.SavioAccentText
import com.example.ui.theme.SavioInputShape
import com.example.ui.theme.SavioSlateDark

@Composable
internal fun SavioPicker(
    label: String,
    selected: String?,
    options: Iterable<String>,
    enabled: Boolean = true,
    onSelect: (String) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        OutlinedButton(
            onClick = { expanded = true },
            modifier = Modifier.fillMaxWidth(),
            enabled = enabled,
            shape = SavioInputShape,
            border = BorderStroke(1.dp, GlassCardBorder),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = SavioAccentText)
        ) {
            Text(if (selected == null) label else "$label: $selected")
        }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            shape = SavioInputShape,
            containerColor = GlassCardBg,
            border = BorderStroke(1.dp, GlassCardBorder),
            tonalElevation = 0.dp,
            shadowElevation = 6.dp
        ) {
            options.forEach { option ->
                DropdownMenuItem(
                    text = { Text(option, color = if (option == selected) SavioAccentText else SavioSlateDark) },
                    onClick = {
                        expanded = false
                        onSelect(option)
                    }
                )
            }
        }
    }
}
