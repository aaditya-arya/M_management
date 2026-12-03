package com.ipoledger.app

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

val ObsidianInk = Color(0xFF111114)
val SoftCanvas = Color(0xFFF6F6F8)
val PureWhite = Color(0xFFFFFFFF)
val PillSurface = Color(0xFFF2F2F6)
val SlateMuted = Color(0xFF7A7A86)
val HairlineLight = Color(0xFFECECF1)

val AuroraPink = Color(0xFFF05CE5)
val AuroraViolet = Color(0xFF9B7BF8)
val AuroraBlue = Color(0xFF76A8FF)
val AuroraBlush = Color(0xFFFCE4FA)

val MintPositive = Color(0xFF17A36B)
val MintSoft = Color(0xFFE7F7F0)
val RoseNegative = Color(0xFFE0475A)
val RoseSoft = Color(0xFFFDECEF)
val AmberWarn = Color(0xFFD98829)
val AmberSoft = Color(0xFFFEF4E6)

// Semantic aliases preserved for existing references across the app.
val LedgerLime = AuroraViolet
val LedgerInk = ObsidianInk
val LedgerAmber = AmberWarn
val LedgerPositive = MintPositive

@Composable
fun LedgerTheme(dark: Boolean, content: @Composable () -> Unit) {
    val scheme = if (dark) darkColorScheme(
        primary = Color(0xFFF5F5F8),
        onPrimary = ObsidianInk,
        primaryContainer = Color(0xFF2B2640),
        onPrimaryContainer = Color(0xFFEDE8FF),
        secondary = Color(0xFF3FD095),
        onSecondary = Color(0xFF0A2419),
        secondaryContainer = Color(0xFF172B23),
        onSecondaryContainer = Color(0xFFBDF5DB),
        tertiary = AuroraPink,
        background = Color(0xFF0D0D11),
        onBackground = Color(0xFFF5F5F8),
        surface = Color(0xFF16161C),
        onSurface = Color(0xFFF5F5F8),
        onSurfaceVariant = Color(0xFF9494A3),
        surfaceVariant = Color(0xFF202028),
        outline = Color(0xFF3A3A47),
        outlineVariant = Color(0xFF262630),
        surfaceContainer = Color(0xFF16161C),
        surfaceContainerLow = Color(0xFF121217),
        surfaceContainerHigh = Color(0xFF202028),
        surfaceContainerHighest = Color(0xFF282832),
        error = Color(0xFFFF6B7D),
        errorContainer = Color(0xFF381920),
        onErrorContainer = Color(0xFFFFD6DC)
    ) else lightColorScheme(
        primary = ObsidianInk,
        onPrimary = PureWhite,
        primaryContainer = AuroraBlush,
        onPrimaryContainer = ObsidianInk,
        secondary = MintPositive,
        onSecondary = PureWhite,
        secondaryContainer = MintSoft,
        onSecondaryContainer = Color(0xFF0E5A3B),
        tertiary = AuroraViolet,
        background = SoftCanvas,
        onBackground = ObsidianInk,
        surface = PureWhite,
        onSurface = ObsidianInk,
        onSurfaceVariant = SlateMuted,
        surfaceVariant = PillSurface,
        outline = Color(0xFFD0D0DA),
        outlineVariant = HairlineLight,
        surfaceContainer = PureWhite,
        surfaceContainerLow = Color(0xFFFAFAFC),
        surfaceContainerHigh = PillSurface,
        surfaceContainerHighest = Color(0xFFE9E9F0),
        error = RoseNegative,
        errorContainer = RoseSoft,
        onErrorContainer = Color(0xFF8C1D2B)
    )

    MaterialTheme(
        colorScheme = scheme,
        shapes = Shapes(
            extraSmall = RoundedCornerShape(10.dp),
            small = RoundedCornerShape(14.dp),
            medium = RoundedCornerShape(22.dp),
            large = RoundedCornerShape(28.dp),
            extraLarge = RoundedCornerShape(32.dp)
        ),
        typography = Typography(
            displaySmall = TextStyle(
                fontSize = 36.sp,
                lineHeight = 42.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-1.2).sp,
                fontFeatureSettings = "tnum"
            ),
            headlineLarge = TextStyle(
                fontSize = 32.sp,
                lineHeight = 38.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-1.0).sp,
                fontFeatureSettings = "tnum"
            ),
            headlineSmall = TextStyle(
                fontSize = 24.sp,
                lineHeight = 30.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = (-0.6).sp,
                fontFeatureSettings = "tnum"
            ),
            titleLarge = TextStyle(
                fontSize = 20.sp,
                lineHeight = 26.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = (-0.4).sp,
                fontFeatureSettings = "tnum"
            ),
            titleMedium = TextStyle(
                fontSize = 16.sp,
                lineHeight = 22.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = (-0.2).sp
            ),
            bodyLarge = TextStyle(fontSize = 15.sp, lineHeight = 22.sp),
            bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 20.sp),
            bodySmall = TextStyle(fontSize = 12.sp, lineHeight = 17.sp),
            labelLarge = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.1).sp),
            labelSmall = TextStyle(fontSize = 11.sp, lineHeight = 15.sp, fontWeight = FontWeight.Medium)
        ),
        content = content
    )
}
