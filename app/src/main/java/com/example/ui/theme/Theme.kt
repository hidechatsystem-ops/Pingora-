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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.example.data.model.ThemeMode

@Immutable
data class PingoraExtendedColors(
    val isDark: Boolean,
    val background: Color,
    val surfaceGlass: Color,
    val surfaceCard: Color,
    val surfaceElevated: Color,
    val glassBorder: Color,
    val incomingBubble: Color,
    val incomingBubbleText: Color,
    val outgoingGradientStart: Color,
    val outgoingGradientEnd: Color,
    val neonPurple: Color,
    val electricMagenta: Color,
    val onlineGreen: Color,
    val seenTick: Color,
    val unreadBadge: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val navBarBackground: Color,
    val pillContainer: Color
) {
    val outgoingBubbleBrush: Brush
        get() = Brush.linearGradient(listOf(outgoingGradientStart, outgoingGradientEnd))

    val storyRingBrush: Brush
        get() = Brush.sweepGradient(listOf(electricMagenta, neonPurple, DeepRoyalPurple, electricMagenta))

    val accentButtonBrush: Brush
        get() = Brush.horizontalGradient(listOf(neonPurple, DeepRoyalPurple))
}

private val DarkExtendedColors = PingoraExtendedColors(
    isDark = true,
    background = ObsidianBlack,
    surfaceGlass = ObsidianGlass,
    surfaceCard = ObsidianCard,
    surfaceElevated = ObsidianElevated,
    glassBorder = ObsidianGlassBorder,
    incomingBubble = Color(0xFF1E1A2D),
    incomingBubbleText = Color(0xFFF8F6FF),
    outgoingGradientStart = Color(0xFF8C3DFF),
    outgoingGradientEnd = Color(0xFF5D17EB),
    neonPurple = NeonPurple,
    electricMagenta = ElectricMagenta,
    onlineGreen = OnlineGreen,
    seenTick = SeenCyan,
    unreadBadge = UnreadRed,
    textPrimary = Color(0xFFFFFFFF),
    textSecondary = MutedVioletText,
    navBarBackground = Color(0xEB0E0A18),
    pillContainer = Color(0xFF161124)
)

private val LightExtendedColors = PingoraExtendedColors(
    isDark = false,
    background = LightLavenderBg,
    surfaceGlass = Color(0xEBFFFFFF),
    surfaceCard = LightCardSurface,
    surfaceElevated = LightElevatedSurface,
    glassBorder = LightGlassBorder,
    incomingBubble = LightIncomingBubble,
    incomingBubbleText = LightInkPrimary,
    outgoingGradientStart = Color(0xFF7B2FF7),
    outgoingGradientEnd = Color(0xFF5B1AE0),
    neonPurple = NeonViolet,
    electricMagenta = Color(0xFF9C27B0),
    onlineGreen = Color(0xFF16A34A),
    seenTick = Color(0xFF38BDF8),
    unreadBadge = UnreadRed,
    textPrimary = LightInkPrimary,
    textSecondary = LightInkSecondary,
    navBarBackground = Color(0xF5FFFFFF),
    pillContainer = Color(0xFFE7E0F8)
)

val LocalPingoraColors = staticCompositionLocalOf { DarkExtendedColors }

private val PingoraDarkScheme = darkColorScheme(
    primary = NeonPurple,
    onPrimary = Color.White,
    primaryContainer = DeepRoyalPurple,
    onPrimaryContainer = SoftLavender,
    secondary = ElectricMagenta,
    onSecondary = Color.White,
    background = ObsidianBlack,
    onBackground = Color.White,
    surface = ObsidianSurface,
    onSurface = Color.White,
    surfaceVariant = ObsidianCard,
    onSurfaceVariant = MutedVioletText,
    outline = ObsidianGlassBorder,
    error = UnreadRed,
    onError = Color.White
)

private val PingoraLightScheme = lightColorScheme(
    primary = NeonViolet,
    onPrimary = Color.White,
    primaryContainer = LightElevatedSurface,
    onPrimaryContainer = LightInkPrimary,
    secondary = Color(0xFF9C27B0),
    onSecondary = Color.White,
    background = LightLavenderBg,
    onBackground = LightInkPrimary,
    surface = LightCardSurface,
    onSurface = LightInkPrimary,
    surfaceVariant = LightElevatedSurface,
    onSurfaceVariant = LightInkSecondary,
    outline = LightGlassBorder,
    error = UnreadRed,
    onError = Color.White
)

private val PingoraShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(30.dp)
)

object PingoraTheme {
    val colors: PingoraExtendedColors
        @Composable get() = LocalPingoraColors.current
}

@Composable
fun PingoraTheme(
    themeMode: ThemeMode = ThemeMode.DARK,
    content: @Composable () -> Unit
) {
    val useDark = when (themeMode) {
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }
    val m3Scheme = if (useDark) PingoraDarkScheme else PingoraLightScheme
    val extended = if (useDark) DarkExtendedColors else LightExtendedColors

    CompositionLocalProvider(LocalPingoraColors provides extended) {
        MaterialTheme(
            colorScheme = m3Scheme,
            typography = PingoraTypography,
            shapes = PingoraShapes,
            content = content
        )
    }
}
