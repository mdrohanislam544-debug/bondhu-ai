package com.example.ui.theme

import androidx.compose.ui.graphics.Color

// Cyber-HUD Tactical Aesthetic (Primary HUD Palette)
val CyberCyan = Color(0xFF00E5FF)
val CyberCyanDim = Color(0xFF0A4757)
val CyberMint = Color(0xFF2EE66B)
val CyberAmber = Color(0xFFFF9F1C)
val CyberSilver = Color(0xFFD6E5EC)
val CyberDangerRed = Color(0xFFE53935)
val CyberTopGreen = Color(0xFF238636)

// Premium Deep Ocean-Slate Glass Palette
val PremiumOceanStart = Color(0xFF0F2027)
val PremiumOceanMid = Color(0xFF203A43)
val PremiumOceanEnd = Color(0xFF2C5364)
val PremiumGlassSurface = Color(0x1AFFFFFF) // White.copy(alpha = 0.10f)
val PremiumGlassBorder = Color(0x33FFFFFF)  // White.copy(alpha = 0.20f)

val CyberCanvasBackground = PremiumOceanStart
val CyberPanelSurface = Color(0xFF142A33)
val CyberPanelElevated = Color(0xFF1B3641)
val CyberGridLine = Color(0x22FFFFFF)
val CyberTextPrimary = Color(0xFFEAF7FC)
val CyberTextSecondary = Color(0xFFB3CFD9)
val CyberTextMuted = Color(0xFF7D9DA8)

// 8K Crisp Minimalist Accents (Kept for Light theme compatibility)
val KoreanCobalt = Color(0xFF00B4D8)
val KoreanCobaltPressed = Color(0xFF0096C7)
val KoreanCobaltTintLight = Color(0xFFEAF7FC)
val KoreanCobaltTintDark = Color(0xFF0A2633)

val MintTeal = Color(0xFF00E676)
val MintTealTintLight = Color(0xFFE6F8F0)
val MintTealTintDark = Color(0xFF0B2B1E)

// Light Theme Surfaces & Ink
val LightCanvasBackground = Color(0xFFF3F7FA)
val LightCardSurface = Color(0xFFFFFFFF)
val LightSurfaceVariant = Color(0xFFE8EFF5)
val LightHairlineBorder = Color(0xFFD0DEE8)
val LightTextPrimary = Color(0xFF102029)
val LightTextSecondary = Color(0xFF425B69)
val LightTextMuted = Color(0xFF758D9B)

// Dark Theme Surfaces & Ink (Deep Cyber-HUD)
val DarkCanvasBackground = CyberCanvasBackground
val DarkCardSurface = CyberPanelSurface
val DarkSurfaceVariant = CyberPanelElevated
val DarkHairlineBorder = CyberCyanDim
val DarkTextPrimary = CyberTextPrimary
val DarkTextSecondary = CyberTextSecondary
val DarkTextMuted = CyberTextMuted

// Semantic Status Colors
val ErrorRedLight = Color(0xFFF04452)
val ErrorContainerLight = Color(0xFFFFEEF0)
val ErrorRedDark = Color(0xFFFF5C67)
val ErrorContainerDark = Color(0xFF2E1216)
