package com.example.ui.components

import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.EventRepeat
import androidx.compose.material.icons.filled.FilterListOff
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Tune
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.AmountRange
import com.example.ui.theme.GlassCardBg
import com.example.ui.theme.GlassCardBorder
import com.example.ui.theme.SavioEmerald
import com.example.ui.theme.SavioEmeraldContainer
import com.example.ui.theme.SavioInputShape
import com.example.ui.theme.SavioSlateBody
import com.example.ui.theme.SavioSlateDark
import com.example.ui.theme.SavioSlateMuted
import com.example.ui.theme.SavioAccentText
import kotlinx.coroutines.flow.first

private val EXCLUDED_FILTER_CATEGORIES = setOf(
    "transfers",
    "transfer",
    "credit card bill",
    "card bills",
    "self",
    "self transfer"
)

@Composable
fun SearchFilterBar(
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    isSearchExpanded: Boolean,
    onToggleSearchExpanded: (Boolean) -> Unit,
    selectedCategory: String?,
    onSelectCategory: (String?) -> Unit,
    availableCategories: List<String>,
    selectedAmountRange: AmountRange,
    onSelectAmountRange: (AmountRange) -> Unit,
    onlyRecurring: Boolean,
    onToggleOnlyRecurring: (Boolean) -> Unit,
    isGlobalSearch: Boolean = false,
    onToggleGlobalSearch: (Boolean) -> Unit = {},
    onClearAllFilters: () -> Unit,
    currency: String,
    modifier: Modifier = Modifier,
    bottomObstruction: Dp = 0.dp,
    showGlobalScope: Boolean = true,
    placeholderText: String? = null,
    tagPrefix: String = ""
) {
    val focusManager = LocalFocusManager.current

    val hasActiveFilters = searchQuery.isNotBlank() ||
            selectedCategory != null ||
            selectedAmountRange != AmountRange.ALL ||
            onlyRecurring ||
            (showGlobalScope && isGlobalSearch)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("${tagPrefix}search_filter_bar")
    ) {
        val searchPosition = remember { BringIntoViewRequester() }
        var focused by remember { mutableStateOf(false) }
        val imeHeight = WindowInsets.ime.getBottom(LocalDensity.current)
        LaunchedEffect(focused, imeHeight) {
            if (focused && imeHeight > 0) {
                // Wait for the list to measure its new viewport before revealing the whole row.
                androidx.compose.runtime.withFrameNanos { }
                searchPosition.bringIntoView()
            }
        }
        // Slim 44dp Search Input Bar
        val effectivePlaceholder = placeholderText
            ?: if (showGlobalScope && isGlobalSearch) "Search all transactions…" else "Search merchant, amount, category…"
        Surface(
            shape = SavioInputShape,
            color = GlassCardBg,
            border = androidx.compose.foundation.BorderStroke(1.dp, GlassCardBorder),
            modifier = Modifier.fillMaxWidth().bringIntoViewRequester(searchPosition)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 44.dp)
                    .padding(start = 12.dp, end = 4.dp, top = 2.dp, bottom = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Default.Search,
                    contentDescription = null,
                    tint = if (searchQuery.isNotBlank()) com.example.ui.theme.SavioAccentText else SavioSlateMuted,
                    modifier = Modifier.size(18.dp)
                )

                Spacer(modifier = Modifier.width(8.dp))

                Box(modifier = Modifier.weight(1f)) {
                    if (searchQuery.isEmpty()) {
                        Text(
                            text = effectivePlaceholder,
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontSize = 13.5.sp,
                                textDirection = TextDirection.Ltr
                            ),
                            color = SavioSlateMuted,
                            maxLines = 1
                        )
                    }
                    BasicTextField(
                        value = searchQuery,
                        onValueChange = onSearchQueryChange,
                        singleLine = true,
                        textStyle = TextStyle(
                            fontFamily = com.example.ui.theme.SavioBodyFont,
                            color = SavioSlateDark,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Medium
                        ),
                        cursorBrush = SolidColor(com.example.ui.theme.SavioAccentText),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
                        modifier = Modifier
                            .fillMaxWidth()
                            .semantics {
                                contentDescription = effectivePlaceholder.removeSuffix("…")
                            }
                            .onFocusChanged { focused = it.isFocused }
                            .testTag("${tagPrefix}search_query_input")
                    )
                }

                CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides Dp.Unspecified) {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(
                            onClick = { onSearchQueryChange("") },
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Clear search",
                                tint = SavioSlateMuted,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }

                    // Filter expand/collapse button with indicator dot
                    Box {
                        IconButton(
                            onClick = { onToggleSearchExpanded(!isSearchExpanded) },
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(
                                    if (isSearchExpanded || hasActiveFilters) SavioEmeraldContainer else Color.Transparent
                                )
                        ) {
                            Icon(
                                imageVector = Icons.Default.Tune,
                                contentDescription = "Filters",
                                tint = if (isSearchExpanded || hasActiveFilters) com.example.ui.theme.SavioAccentText else SavioSlateDark,
                                modifier = Modifier.size(18.dp)
                            )
                        }

                        if (hasActiveFilters && !isSearchExpanded) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(com.example.ui.theme.SavioAccentText)
                                    .align(Alignment.TopEnd)
                            )
                        }
                    }
                }
            }
        }

        // Expandable Filter Section (Amount Brackets, Recurring, Categories)
        AnimatedVisibility(
            visible = isSearchExpanded,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut()
        ) {
            val scopeRowRequester = remember { BringIntoViewRequester() }
            var scopeRowSize by remember { mutableStateOf(IntSize.Zero) }
            val bottomObstructionPx = with(LocalDensity.current) { bottomObstruction.toPx() }
            LaunchedEffect(isSearchExpanded) {
                if (isSearchExpanded) {
                    val size = snapshotFlow {
                        scopeRowSize.takeIf { transition.currentState == EnterExitState.Visible }
                    }.first { it != null && it != IntSize.Zero } ?: return@LaunchedEffect
                    // Include the space behind the floating navigation in the requested bounds.
                    scopeRowRequester.bringIntoView(
                        Rect(0f, 0f, size.width.toFloat(), size.height + bottomObstructionPx)
                    )
                }
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 10.dp)
            ) {
                // Header row: Filter Pills & Reset All Button
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "FILTER BY",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.sp
                        ),
                        color = SavioSlateMuted
                    )

                    if (hasActiveFilters) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { onClearAllFilters() }
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.FilterListOff,
                                contentDescription = null,
                                tint = SavioAccentText,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "Reset filters",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = SavioAccentText
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                // Row 1: Scope & Type
                Text(
                    text = "SCOPE",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.8.sp
                    ),
                    color = SavioSlateMuted
                )
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .bringIntoViewRequester(scopeRowRequester)
                        .onSizeChanged { scopeRowSize = it }
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(SelectorGap),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (showGlobalScope) {
                        FilterChip(
                            label = "All-time",
                            isSelected = isGlobalSearch,
                            onClick = { onToggleGlobalSearch(!isGlobalSearch) },
                            icon = Icons.Default.Public
                        )
                    }
                    FilterChip(
                        label = "Recurring only",
                        isSelected = onlyRecurring,
                        onClick = { onToggleOnlyRecurring(!onlyRecurring) },
                        icon = Icons.Default.EventRepeat
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))

                // Row 2: Amount Brackets
                Text(
                    text = "AMOUNT",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.8.sp
                    ),
                    color = SavioSlateMuted
                )
                Spacer(modifier = Modifier.height(4.dp))
                androidx.compose.foundation.layout.FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(SelectorGap),
                    verticalArrangement = Arrangement.spacedBy(SelectorGap)
                ) {
                    FilterChip(
                        label = "All amounts",
                        isSelected = selectedAmountRange == AmountRange.ALL,
                        onClick = { onSelectAmountRange(AmountRange.ALL) }
                    )
                    FilterChip(
                        label = "< ${currency}500",
                        textDirection = TextDirection.Ltr,
                        isSelected = selectedAmountRange == AmountRange.UNDER_500,
                        onClick = { onSelectAmountRange(AmountRange.UNDER_500) }
                    )
                    FilterChip(
                        label = "${currency}500–${currency}2K",
                        textDirection = TextDirection.Ltr,
                        isSelected = selectedAmountRange == AmountRange.MID_500_2000,
                        onClick = { onSelectAmountRange(AmountRange.MID_500_2000) }
                    )
                    FilterChip(
                        label = "> ${currency}2K",
                        textDirection = TextDirection.Ltr,
                        isSelected = selectedAmountRange == AmountRange.OVER_2000,
                        onClick = { onSelectAmountRange(AmountRange.OVER_2000) }
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))

                // Row 3: Categories (excludes global-filter types: Transfers, Credit Card Bill, Self)
                Text(
                    text = "CATEGORY",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.8.sp
                    ),
                    color = SavioSlateMuted
                )
                Spacer(modifier = Modifier.height(4.dp))
                val choicesScroll = rememberScrollState()
                val filteredCategories = remember(availableCategories) {
                    availableCategories.filterNot { it.trim().lowercase() in EXCLUDED_FILTER_CATEGORIES }
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalBlurDissolve(
                            scrollState = choicesScroll,
                            leadingWidth = 36.dp,
                            trailingWidth = 48.dp
                        )
                        .horizontalScroll(choicesScroll),
                    horizontalArrangement = Arrangement.spacedBy(SelectorGap),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FilterChip(
                        label = "All categories",
                        isSelected = selectedCategory == null,
                        onClick = { onSelectCategory(null) }
                    )

                    for (cat in filteredCategories) {
                        FilterChip(
                            label = cat,
                            isSelected = selectedCategory.equals(cat, ignoreCase = true),
                            onClick = {
                                if (selectedCategory.equals(cat, ignoreCase = true)) {
                                    onSelectCategory(null)
                                } else {
                                    onSelectCategory(cat)
                                }
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FilterChip(
    label: String,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    textDirection: TextDirection = TextDirection.Unspecified
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = if (isSelected) SavioEmerald else GlassCardBg,
        border = androidx.compose.foundation.BorderStroke(
            1.dp,
            if (isSelected) SavioEmerald else GlassCardBorder
        ),
        modifier = modifier.clickable { onClick() }
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (isSelected) com.example.ui.theme.SavioOnAccent else SavioSlateBody,
                    modifier = Modifier.size(13.dp)
                )
                Spacer(modifier = Modifier.width(5.dp))
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                    fontSize = 11.5.sp,
                    textDirection = textDirection
                ),
                color = if (isSelected) com.example.ui.theme.SavioOnAccent else SavioSlateBody
            )
        }
    }
}
