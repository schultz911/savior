package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.GlassCardBorder
import com.example.ui.theme.GlassSurfaceTranslucent
import com.example.ui.theme.SavioEmerald
import com.example.ui.theme.SavioOnAccent
import com.example.ui.theme.SavioSlateDark

internal val SelectorGap = 4.dp

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CategoryPills(
    categories: List<String>,
    selected: String?,
    enabled: Boolean = true,
    tagPrefix: String = "choose_cat_",
    onSelect: (String) -> Unit
) {
    val shape = RoundedCornerShape(99.dp)
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(SelectorGap),
        verticalArrangement = Arrangement.spacedBy(SelectorGap)
    ) {
        categories.forEach { category ->
            val isChosen = category.equals(selected, ignoreCase = true)
            Surface(
                shape = shape,
                color = if (isChosen) SavioEmerald else GlassSurfaceTranslucent,
                border = BorderStroke(1.dp, if (isChosen) SavioEmerald else GlassCardBorder),
                modifier = Modifier
                    .clip(shape)
                    .selectable(selected = isChosen, enabled = enabled, onClick = { onSelect(category) })
                    .testTag("$tagPrefix$category")
            ) {
                Text(
                    text = category,
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontWeight = if (isChosen) FontWeight.Bold else FontWeight.SemiBold,
                        fontSize = 12.sp
                    ),
                    color = if (isChosen) SavioOnAccent else SavioSlateDark,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                )
            }
        }
    }
}
