package com.thewordjourney.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

// Peaceful Literary Sanctuary Palette: Forest Green, Antique Gold, Cream Parchment & Deep Charcoal
val ForestGreen = Color(0xFF1E4332)
val ForestGreenMid = Color(0xFF2B5B44)
val ForestGreenLight = Color(0xFF7FB896)
val SageContainer = Color(0xFFE3ECE6)
val SageContainerDark = Color(0xFF1E3328)
val AntiqueGold = Color(0xFFB68D40)
val CandleGold = Color(0xFFD4AE60)
val GoldContainer = Color(0xFFF4EAD2)
val GoldContainerDark = Color(0xFF332A18)

val CreamBackground = Color(0xFFF7F3EA)
val IvorySurface = Color(0xFFFDFBF6)
val LinenSurfaceVariant = Color(0xFFEDE6D6)
val ParchmentBorder = Color(0xFFE0D7C2)

val DeepCharcoalBg = Color(0xFF111614)
val SmokedPineSurface = Color(0xFF18201D)
val SmokedPineVariant = Color(0xFF212B27)
val CharcoalBorder = Color(0xFF2B3832)

val InkText = Color(0xFF1C2420)
val MutedMossText = Color(0xFF53625A)
val AlabasterText = Color(0xFFEEE9DF)
val MutedSageText = Color(0xFFA2B0A8)

// Sepia Reader Palette
val SepiaBackground = Color(0xFFF1E6D0)
val SepiaInk = Color(0xFF382C1E)

// Status Colors (Habit Calendar & Progress Indicators)
val StatusPlannedGreen = Color(0xFF2E6F4E)
val StatusAdditionalBlue = Color(0xFF3D6E8F)
val StatusPartialAmber = Color(0xFFC89428)
val StatusMissedRed = Color(0xFFB84A47)
val StatusEmptyGrey = Color(0xFFD6D0C2)
val StatusEmptyGreyDark = Color(0xFF2A322F)

// Verse Highlight Colors
val HighlightGold = Color(0x55E2BC5E)
val HighlightSage = Color(0x556BA884)
val HighlightSky = Color(0x556EA3C4)
val HighlightRose = Color(0x55CC7E85)

private val LightColorScheme = lightColorScheme(
    primary = ForestGreen,
    onPrimary = Color(0xFFFBF8F1),
    primaryContainer = SageContainer,
    onPrimaryContainer = Color(0xFF102A1D),
    secondary = AntiqueGold,
    onSecondary = Color(0xFF1F180A),
    secondaryContainer = GoldContainer,
    onSecondaryContainer = Color(0xFF3D2D0E),
    tertiary = StatusAdditionalBlue,
    onTertiary = Color.White,
    background = CreamBackground,
    onBackground = InkText,
    surface = IvorySurface,
    onSurface = InkText,
    surfaceVariant = LinenSurfaceVariant,
    onSurfaceVariant = MutedMossText,
    outline = ParchmentBorder,
    outlineVariant = Color(0xFFEBE4D4),
    error = StatusMissedRed,
    onError = Color.White
)

private val DarkColorScheme = darkColorScheme(
    primary = ForestGreenLight,
    onPrimary = Color(0xFF0C2117),
    primaryContainer = SageContainerDark,
    onPrimaryContainer = Color(0xFFD5E9DC),
    secondary = CandleGold,
    onSecondary = Color(0xFF261C07),
    secondaryContainer = GoldContainerDark,
    onSecondaryContainer = Color(0xFFF2DFB4),
    tertiary = Color(0xFF7FAEC9),
    onTertiary = Color(0xFF0E2534),
    background = DeepCharcoalBg,
    onBackground = AlabasterText,
    surface = SmokedPineSurface,
    onSurface = AlabasterText,
    surfaceVariant = SmokedPineVariant,
    onSurfaceVariant = MutedSageText,
    outline = CharcoalBorder,
    outlineVariant = Color(0xFF232E29),
    error = Color(0xFFD87A77),
    onError = Color(0xFF2C0D0C)
)

val WordJourneyTypography = Typography(
    displaySmall = TextStyle(
        fontFamily = FontFamily.Serif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 28.sp,
        lineHeight = 34.sp,
        letterSpacing = 0.6.sp
    ),
    headlineMedium = TextStyle(
        fontFamily = FontFamily.Serif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 22.sp,
        lineHeight = 28.sp,
        letterSpacing = 0.2.sp
    ),
    headlineSmall = TextStyle(
        fontFamily = FontFamily.Serif,
        fontWeight = FontWeight.Medium,
        fontSize = 19.sp,
        lineHeight = 25.sp
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.Serif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 18.sp,
        lineHeight = 24.sp
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 15.sp,
        lineHeight = 20.sp,
        letterSpacing = 0.1.sp
    ),
    titleSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 13.sp,
        lineHeight = 18.sp,
        letterSpacing = 0.2.sp
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 22.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 13.5.sp,
        lineHeight = 19.sp
    ),
    bodySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 16.sp
    ),
    labelLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 13.5.sp,
        letterSpacing = 0.3.sp
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 11.5.sp,
        letterSpacing = 0.6.sp
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 10.5.sp,
        letterSpacing = 0.8.sp
    )
)

@Composable
fun TheWordJourneyTheme(
    themeMode: String = "SYSTEM",
    content: @Composable () -> Unit
) {
    val darkTheme = when (themeMode.uppercase()) {
        "DARK" -> true
        "LIGHT" -> false
        else -> isSystemInDarkTheme()
    }
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme,
        typography = WordJourneyTypography,
        content = content
    )
}
