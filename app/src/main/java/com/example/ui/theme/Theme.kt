package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

@Immutable
data class BondhuExtendedColors(
    val canvasBackground: Color,
    val cardSurface: Color,
    val cardBorder: Color,
    val userBubbleBackground: Color,
    val userBubbleBorder: Color,
    val textMuted: Color,
    val mintAccent: Color,
    val mintContainer: Color,
    val cobaltAccent: Color,
    val cobaltContainer: Color,
    val hudCyan: Color,
    val hudAmber: Color,
    val hudGreen: Color,
    val hudSilver: Color,
    val hudDangerRed: Color,
    val hudGridLine: Color,
    val hudPanelBg: Color,
    val hudHeaderGreen: Color,
    val gradientTop: Color,
    val gradientMid: Color,
    val gradientBottom: Color,
    val glassSurface: Color,
    val glassBorder: Color,
    val isDark: Boolean
)

val LocalBondhuColors = staticCompositionLocalOf {
    BondhuExtendedColors(
        canvasBackground = DarkCanvasBackground,
        cardSurface = DarkCardSurface,
        cardBorder = DarkHairlineBorder,
        userBubbleBackground = KoreanCobaltTintDark,
        userBubbleBorder = CyberCyan.copy(alpha = 0.35f),
        textMuted = DarkTextMuted,
        mintAccent = CyberMint,
        mintContainer = MintTealTintDark,
        cobaltAccent = CyberCyan,
        cobaltContainer = KoreanCobaltTintDark,
        hudCyan = CyberCyan,
        hudAmber = CyberAmber,
        hudGreen = CyberMint,
        hudSilver = CyberSilver,
        hudDangerRed = CyberDangerRed,
        hudGridLine = CyberGridLine,
        hudPanelBg = CyberPanelSurface,
        hudHeaderGreen = CyberTopGreen,
        gradientTop = PremiumOceanStart,
        gradientMid = PremiumOceanMid,
        gradientBottom = PremiumOceanEnd,
        glassSurface = PremiumGlassSurface,
        glassBorder = PremiumGlassBorder,
        isDark = true
    )
}

private val BondhuLightColorScheme = lightColorScheme(
    primary = KoreanCobaltPressed,
    onPrimary = Color.White,
    primaryContainer = KoreanCobaltTintLight,
    onPrimaryContainer = KoreanCobaltPressed,
    secondary = Color(0xFF009B5A),
    onSecondary = Color.White,
    secondaryContainer = MintTealTintLight,
    onSecondaryContainer = Color(0xFF006B3E),
    tertiary = CyberAmber,
    onTertiary = Color.White,
    background = LightCanvasBackground,
    onBackground = LightTextPrimary,
    surface = LightCardSurface,
    onSurface = LightTextPrimary,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = LightTextSecondary,
    outline = LightHairlineBorder,
    outlineVariant = LightHairlineBorder.copy(alpha = 0.7f),
    error = ErrorRedLight,
    onError = Color.White,
    errorContainer = ErrorContainerLight,
    onErrorContainer = ErrorRedLight
)

private val BondhuDarkColorScheme = darkColorScheme(
    primary = CyberCyan,
    onPrimary = Color(0xFF001C24),
    primaryContainer = KoreanCobaltTintDark,
    onPrimaryContainer = Color(0xFF9EF4FF),
    secondary = CyberMint,
    onSecondary = Color(0xFF002410),
    secondaryContainer = MintTealTintDark,
    onSecondaryContainer = Color(0xFF7AF9A7),
    tertiary = CyberAmber,
    onTertiary = Color(0xFF281700),
    background = DarkCanvasBackground,
    onBackground = DarkTextPrimary,
    surface = DarkCardSurface,
    onSurface = DarkTextPrimary,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = DarkTextSecondary,
    outline = DarkHairlineBorder,
    outlineVariant = CyberGridLine,
    error = ErrorRedDark,
    onError = DarkCanvasBackground,
    errorContainer = ErrorContainerDark,
    onErrorContainer = ErrorRedDark
)

val BondhuShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

@Composable
fun BondhuAiTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) BondhuDarkColorScheme else BondhuLightColorScheme
    val extendedColors = if (darkTheme) {
        BondhuExtendedColors(
            canvasBackground = DarkCanvasBackground,
            cardSurface = DarkCardSurface,
            cardBorder = PremiumGlassBorder,
            userBubbleBackground = KoreanCobaltTintDark,
            userBubbleBorder = CyberCyan.copy(alpha = 0.42f),
            textMuted = DarkTextMuted,
            mintAccent = CyberMint,
            mintContainer = MintTealTintDark,
            cobaltAccent = CyberCyan,
            cobaltContainer = KoreanCobaltTintDark,
            hudCyan = CyberCyan,
            hudAmber = CyberAmber,
            hudGreen = CyberMint,
            hudSilver = CyberSilver,
            hudDangerRed = CyberDangerRed,
            hudGridLine = CyberGridLine,
            hudPanelBg = CyberPanelSurface.copy(alpha = 0.94f),
            hudHeaderGreen = CyberTopGreen,
            gradientTop = PremiumOceanStart,
            gradientMid = PremiumOceanMid,
            gradientBottom = PremiumOceanEnd,
            glassSurface = PremiumGlassSurface,
            glassBorder = PremiumGlassBorder,
            isDark = true
        )
    } else {
        BondhuExtendedColors(
            canvasBackground = LightCanvasBackground,
            cardSurface = LightCardSurface,
            cardBorder = LightHairlineBorder,
            userBubbleBackground = KoreanCobaltTintLight,
            userBubbleBorder = KoreanCobaltPressed.copy(alpha = 0.30f),
            textMuted = LightTextMuted,
            mintAccent = Color(0xFF009B5A),
            mintContainer = MintTealTintLight,
            cobaltAccent = KoreanCobaltPressed,
            cobaltContainer = KoreanCobaltTintLight,
            hudCyan = Color(0xFF00839E),
            hudAmber = Color(0xFFD97706),
            hudGreen = Color(0xFF059669),
            hudSilver = Color(0xFF475569),
            hudDangerRed = ErrorRedLight,
            hudGridLine = Color(0xFFC5DCE6),
            hudPanelBg = LightCardSurface.copy(alpha = 0.94f),
            hudHeaderGreen = Color(0xFF16A34A),
            gradientTop = Color(0xFFEAF4F8),
            gradientMid = Color(0xFFF3F8FB),
            gradientBottom = Color(0xFFFFFFFF),
            glassSurface = LightCardSurface.copy(alpha = 0.88f),
            glassBorder = LightHairlineBorder,
            isDark = false
        )
    }

    CompositionLocalProvider(LocalBondhuColors provides extendedColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = BondhuTypography,
            shapes = BondhuShapes,
            content = content
        )
    }
}
