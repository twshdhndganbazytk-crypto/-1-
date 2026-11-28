package com.example.core.design

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

enum class ThemeMode(val key: String, val labelFa: String) {
    SYSTEM("SYSTEM", "هماهنگ با سیستم"),
    LIGHT("LIGHT", "حالت روشن"),
    DARK("DARK", "حالت تیره")
}

private val LightColors = lightColorScheme(
    primary = DeepNavy,
    onPrimary = Color.White,
    primaryContainer = DarkBlue,
    onPrimaryContainer = Color.White,
    secondary = TurquoiseDark,
    onSecondary = Color.White,
    secondaryContainer = TurquoiseContainerLight,
    onSecondaryContainer = DeepNavy,
    tertiary = GoldAccent,
    onTertiary = DeepNavy,
    tertiaryContainer = GoldContainerLight,
    onTertiaryContainer = DeepNavy,
    background = SoftGrayBackground,
    onBackground = TextPrimaryLight,
    surface = CrispWhiteSurface,
    onSurface = TextPrimaryLight,
    surfaceVariant = SoftSlateVariant,
    onSurfaceVariant = TextSecondaryLight,
    surfaceContainerLowest = CrispWhiteSurface,
    surfaceContainerLow = Color(0xFFF9FBFD),
    surfaceContainer = CrispWhiteSurface,
    surfaceContainerHigh = SoftSlateVariant,
    outline = OutlineLight,
    outlineVariant = Color(0xFFE2E8F2),
    error = ExpenseCoral,
    onError = Color.White
)

private val DarkColors = darkColorScheme(
    primary = TurquoiseAccent,
    onPrimary = DeepNavy,
    primaryContainer = DarkBlue,
    onPrimaryContainer = TextPrimaryDark,
    secondary = GoldAccent,
    onSecondary = DeepNavy,
    secondaryContainer = TurquoiseContainerDark,
    onSecondaryContainer = TurquoiseAccent,
    tertiary = GoldAccent,
    onTertiary = DeepNavy,
    tertiaryContainer = GoldContainerDark,
    onTertiaryContainer = GoldAccent,
    background = DeepNavy,
    onBackground = TextPrimaryDark,
    surface = ElevatedNavy,
    onSurface = TextPrimaryDark,
    surfaceVariant = ElevatedNavyBright,
    onSurfaceVariant = TextSecondaryDark,
    surfaceContainerLowest = DeepNavy,
    surfaceContainerLow = Color(0xFF102138),
    surfaceContainer = ElevatedNavy,
    surfaceContainerHigh = ElevatedNavyBright,
    outline = OutlineDark,
    outlineVariant = Color(0xFF1C3557),
    error = ExpenseCoralDark,
    onError = DeepNavy
)

val ZendegiYarShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun ZendegiYarTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    content: @Composable () -> Unit
) {
    val isDark = when (themeMode) {
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }
    val colorScheme = if (isDark) DarkColors else LightColors

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = ZendegiYarTypography,
            shapes = ZendegiYarShapes,
            content = content
        )
    }
}
