package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.TextFieldColors
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

// Shared Banknote Forest Split Shapes
val SavioSheetShape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
val SavioCardShape = RoundedCornerShape(20.dp)
val SavioInputShape = RoundedCornerShape(14.dp)
val SavioPillShape = RoundedCornerShape(20.dp)

@Composable
fun savioOutlinedTextFieldColors(): TextFieldColors = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = SavioEmerald,
    unfocusedBorderColor = GlassCardBorder,
    errorBorderColor = SavioSpendRose,
    focusedLabelColor = SavioEmerald,
    unfocusedLabelColor = SavioSlateMuted,
    focusedTextColor = SavioSlateDark,
    unfocusedTextColor = SavioSlateDark,
    focusedPlaceholderColor = SavioSlateSubtle,
    unfocusedPlaceholderColor = SavioSlateSubtle,
    cursorColor = SavioEmerald,
    focusedContainerColor = GlassCardBg,
    unfocusedContainerColor = GlassBackground,
    errorContainerColor = SavioSpendRoseBg
)

// Banknote Forest Split Light ColorScheme
private val BanknoteForestColorScheme = lightColorScheme(
    primary = SavioEmerald,
    onPrimary = SavioOnAccent,
    primaryContainer = SavioEmeraldContainer,
    onPrimaryContainer = SavioEmerald,
    secondary = SavioTransferIndigo,
    onSecondary = Color.White,
    secondaryContainer = SavioTransferIndigoBg,
    onSecondaryContainer = SavioTransferIndigo,
    tertiary = SavioSpendRose,
    onTertiary = Color.White,
    tertiaryContainer = SavioSpendRoseBg,
    onTertiaryContainer = SavioSpendRose,
    background = GlassBackground,
    onBackground = SavioSlateDark,
    surface = GlassSurface,
    onSurface = SavioSlateDark,
    surfaceVariant = GlassSurfaceTranslucent,
    onSurfaceVariant = SavioSlateBody,
    outline = GlassCardBorder,
    outlineVariant = GlassCardBorderSubtle,
    error = SavioSpendRose,
    onError = Color.White
)

@Composable
fun MyApplicationTheme(
    darkTheme: Boolean = false,
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = BanknoteForestColorScheme,
        typography = Typography,
        content = content
    )
}
