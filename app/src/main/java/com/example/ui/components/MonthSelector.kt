package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.ExpenseEntity
import com.example.ui.theme.SavioForestInk
import com.example.ui.theme.SavioForestMuted
import com.example.ui.theme.SavioForestSurface
import com.example.ui.theme.SavioPistachio

@Composable
fun MonthSelector(
    selectedMonthKey: String,
    availableMonthKeys: List<String>,
    onSelectMonth: (String) -> Unit,
    onForestSurface: Boolean = false,
    modifier: Modifier = Modifier
) {
    val scrollState = rememberScrollState()

    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(scrollState)
            .padding(horizontal = 2.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        for (monthKey in availableMonthKeys) {
            val isSelected = monthKey == selectedMonthKey
            val label = ExpenseEntity.formatMonthDisplay(monthKey)

            FilterChip(
                selected = isSelected,
                onClick = { onSelectMonth(monthKey) },
                label = {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                    )
                },
                shape = RoundedCornerShape(20.dp),
                colors = if (onForestSurface) {
                    FilterChipDefaults.filterChipColors(
                        containerColor = Color.Transparent,
                        labelColor = SavioForestMuted,
                        selectedContainerColor = SavioForestSurface,
                        selectedLabelColor = SavioForestInk
                    )
                } else {
                    FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                        selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                },
                border = if (onForestSurface) {
                    BorderStroke(
                        width = 1.dp,
                        color = if (isSelected) SavioPistachio.copy(alpha = 0.45f) else Color.White.copy(alpha = 0.14f)
                    )
                } else {
                    FilterChipDefaults.filterChipBorder(enabled = true, selected = isSelected)
                },
                modifier = Modifier.testTag("month_chip_$monthKey")
            )
        }
    }
}
