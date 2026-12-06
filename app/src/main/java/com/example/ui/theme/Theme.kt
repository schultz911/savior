package com.example.ui.theme

import android.provider.Settings
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.TextFieldColors
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

// Shared Banknote Forest Split Shapes
val SavioSheetShape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
val SavioCardShape = RoundedCornerShape(20.dp)
val SavioInputShape = RoundedCornerShape(14.dp)
val SavioPillShape = RoundedCornerShape(20.dp)

enum class SavioThemeMode(val prefValue: String, val label: String) {
    SYSTEM("system", "System"),
    LIGHT("light", "Light"),
    DARK("dark", "Dark");

    companion object {
        fun fromPref(value: String?): SavioThemeMode =
            entries.firstOrNull { it.prefValue == value } ?: SYSTEM
    }
}

/**
 * Honors Android's system "Remove animations" accessibility setting
 * (`ANIMATOR_DURATION_SCALE == 0f`) across all custom animations.
 */
@Composable
fun rememberIsReducedMotion(): Boolean {
    val context = LocalContext.current
    return remember(context) {
        try {
            Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f
            ) == 0f
        } catch (_: Exception) {
            false
        }
    }
}

@Composable
fun savioOutlinedTextFieldColors(): TextFieldColors {
    val scheme = MaterialTheme.colorScheme
    return OutlinedTextFieldDefaults.colors(
        focusedBorderColor = scheme.primary,
        unfocusedBorderColor = scheme.outline,
        errorBorderColor = scheme.error,
        focusedLabelColor = scheme.primary,
        unfocusedLabelColor = scheme.onSurfaceVariant,
        focusedTextColor = scheme.onSurface,
        unfocusedTextColor = scheme.onSurface,
        focusedPlaceholderColor = scheme.onSurfaceVariant,
        unfocusedPlaceholderColor = scheme.onSurfaceVariant,
        cursorColor = scheme.primary,
        focusedContainerColor = scheme.surface,
        unfocusedContainerColor = scheme.background,
        errorContainerColor = scheme.tertiaryContainer
    )
}

// Banknote Forest Split Light ColorScheme
private val BanknoteForestColorScheme = lightColorScheme(
    primary = SavioEmerald,
    onPrimary = SavioOnAccent,
    primaryContainer = LightSavioEmeraldContainer,
    onPrimaryContainer = SavioEmerald,
    secondary = LightSavioTransferIndigo,
    onSecondary = Color.White,
    secondaryContainer = LightSavioTransferIndigoBg,
    onSecondaryContainer = LightSavioTransferIndigo,
    tertiary = LightSavioSpendRose,
    onTertiary = Color.White,
    tertiaryContainer = LightSavioSpendRoseBg,
    onTertiaryContainer = LightSavioSpendRose,
    background = LightGlassBackground,
    onBackground = LightSavioSlateDark,
    surface = LightGlassSurface,
    onSurface = LightSavioSlateDark,
    surfaceVariant = LightGlassSurfaceTranslucent,
    onSurfaceVariant = LightSavioSlateBody,
    outline = LightGlassCardBorder,
    outlineVariant = LightGlassCardBorderSubtle,
    error = LightSavioSpendRose,
    onError = Color.White
)

// Banknote Forest Split Deep Forest-Charcoal Dark ColorScheme
private val BanknoteForestDarkColorScheme = darkColorScheme(
    primary = SavioPistachio,
    onPrimary = SavioForestBg,
    primaryContainer = SavioDarkEmeraldContainer,
    onPrimaryContainer = SavioPistachio,
    secondary = SavioDarkTransferCobalt,
    onSecondary = SavioDarkBackground,
    secondaryContainer = SavioDarkTransferCobaltBg,
    onSecondaryContainer = SavioDarkTransferCobalt,
    tertiary = SavioDarkSpendRose,
    onTertiary = SavioDarkBackground,
    tertiaryContainer = SavioDarkSpendRoseBg,
    onTertiaryContainer = SavioDarkSpendRose,
    background = SavioDarkBackground,
    onBackground = SavioDarkInk,
    surface = SavioDarkSurface,
    onSurface = SavioDarkInk,
    surfaceVariant = SavioDarkSurfaceVariant,
    onSurfaceVariant = SavioDarkBody,
    outline = SavioDarkBorder,
    outlineVariant = SavioDarkBorderSubtle,
    error = SavioDarkSpendRose,
    onError = SavioDarkBackground
)

@Composable
fun MyApplicationTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) BanknoteForestDarkColorScheme else BanknoteForestColorScheme
    val savioColors = if (darkTheme) DarkSavioColors else LightSavioColors
    androidx.compose.runtime.CompositionLocalProvider(LocalSavioColors provides savioColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            content = content
        )
    }
}
