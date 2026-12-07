package com.ipoledger.app

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

val ObsidianInk = Color(0xFF14241E)
val SoftCanvas = Color(0xFFF5F7F2)
val PureWhite = Color(0xFFFFFFFF)
val PillSurface = Color(0xFFECF0E7)
val SlateMuted = Color(0xFF637067)
val HairlineLight = Color(0xFFE1E6DC)

val EmeraldForest = Color(0xFF1A3D31)
val LimeAccent = Color(0xFFA8D252)
val LimeSoft = Color(0xFFEAF3D7)
val MintEmerald = Color(0xFF1D9C63)

// Preserved public aliases mapped cleanly to the cohesive Emerald-Lime palette.
val AuroraPink = Color(0xFF2CB57E)
val AuroraViolet = Color(0xFF77B434)
val AuroraBlue = Color(0xFF287D64)
val AuroraBlush = LimeSoft

val MintPositive = Color(0xFF15803D)
val MintSoft = Color(0xFFE4F5EB)
val RoseNegative = Color(0xFFD64550)
val RoseSoft = Color(0xFFFDECEF)
val AmberWarn = Color(0xFFC27803)
val AmberSoft = Color(0xFFFEF4E6)

val LedgerLime = LimeAccent
val LedgerInk = ObsidianInk
val LedgerAmber = AmberWarn
val LedgerPositive = MintPositive

@Composable
fun LedgerTheme(dark: Boolean, content: @Composable () -> Unit) {
    val scheme = if (dark) darkColorScheme(
        primary = Color(0xFFB8E068),
        onPrimary = Color(0xFF102119),
        primaryContainer = Color(0xFF233829),
        onPrimaryContainer = Color(0xFFE5F6BE),
        secondary = Color(0xFF3FD095),
        onSecondary = Color(0xFF0A2419),
        secondaryContainer = Color(0xFF153024),
        onSecondaryContainer = Color(0xFFBDF5DB),
        tertiary = LimeAccent,
        background = Color(0xFF0E1412),
        onBackground = Color(0xFFF1F5EE),
        surface = Color(0xFF151E1B),
        onSurface = Color(0xFFF1F5EE),
        onSurfaceVariant = Color(0xFF9EB0A6),
        surfaceVariant = Color(0xFF1D2924),
        outline = Color(0xFF36483F),
        outlineVariant = Color(0xFF27342E),
        surfaceContainer = Color(0xFF151E1B),
        surfaceContainerLow = Color(0xFF111816),
        surfaceContainerHigh = Color(0xFF1D2924),
        surfaceContainerHighest = Color(0xFF24332D),
        error = Color(0xFFFF7B89),
        errorContainer = Color(0xFF3B1B22),
        onErrorContainer = Color(0xFFFFD6DC)
    ) else lightColorScheme(
        primary = EmeraldForest,
        onPrimary = PureWhite,
        primaryContainer = LimeSoft,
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
        outline = Color(0xFFC8D1C2),
        outlineVariant = HairlineLight,
        surfaceContainer = PureWhite,
        surfaceContainerLow = Color(0xFFFAFBF8),
        surfaceContainerHigh = PillSurface,
        surfaceContainerHighest = Color(0xFFE3E8DE),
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
