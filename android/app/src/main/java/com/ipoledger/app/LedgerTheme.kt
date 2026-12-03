package com.ipoledger.app

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

val LedgerLime = Color(0xFFB9D975)
val LedgerInk = Color(0xFF28341F)
val LedgerAmber = Color(0xFFBA9561)
val LedgerPositive = Color(0xFF6B8B3A)

@Composable
fun LedgerTheme(dark: Boolean, content: @Composable () -> Unit) {
    val scheme = if (dark) darkColorScheme(
        primary = Color(0xFFC5DF97), onPrimary = Color(0xFF253516), primaryContainer = Color(0xFF3B4B2B),
        secondary = Color(0xFFB4C99A), secondaryContainer = Color(0xFF303C26),
        background = Color(0xFF1B201A), onBackground = Color(0xFFEDF2E8), surface = Color(0xFF252C22),
        onSurface = Color(0xFFEDF2E8), onSurfaceVariant = Color(0xFFA9B39F), surfaceVariant = Color(0xFF30382B),
        outline = Color(0xFF526046), outlineVariant = Color(0xFF384231),
        surfaceContainer = Color(0xFF252C22), surfaceContainerLow = Color(0xFF20271E),
        surfaceContainerHigh = Color(0xFF30382B), surfaceContainerHighest = Color(0xFF384231)
    ) else lightColorScheme(
        primary = LedgerInk, onPrimary = Color.White, primaryContainer = LedgerLime, onPrimaryContainer = LedgerInk,
        secondary = LedgerPositive, secondaryContainer = Color(0xFFEDF3E1), onSecondaryContainer = LedgerInk,
        background = Color(0xFFF2F3EF), onBackground = Color(0xFF232A1E), surface = Color.White,
        onSurface = Color(0xFF232A1E), onSurfaceVariant = Color(0xFF7F8876), surfaceVariant = Color(0xFFF4F6EF),
        outline = Color(0xFFB9C1AF), outlineVariant = Color(0xFFE7EBDF),
        surfaceContainer = Color(0xFFF3F5F1), surfaceContainerLow = Color(0xFFF8FAF6),
        surfaceContainerHigh = Color(0xFFEDF1E8), surfaceContainerHighest = Color(0xFFE8EDDF)
    )
    MaterialTheme(colorScheme = scheme, shapes = Shapes(extraSmall = RoundedCornerShape(8.dp), small = RoundedCornerShape(12.dp),
        medium = RoundedCornerShape(18.dp), large = RoundedCornerShape(24.dp), extraLarge = RoundedCornerShape(28.dp)),
        typography = Typography(
            headlineLarge = TextStyle(fontSize = 30.sp, lineHeight = 36.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-1).sp),
            headlineSmall = TextStyle(fontSize = 25.sp, lineHeight = 31.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-.7).sp),
            titleLarge = TextStyle(fontSize = 21.sp, lineHeight = 27.sp, fontWeight = FontWeight.SemiBold),
            titleMedium = TextStyle(fontSize = 16.sp, lineHeight = 22.sp, fontWeight = FontWeight.Medium),
            bodyLarge = TextStyle(fontSize = 16.sp, lineHeight = 24.sp), bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 21.sp),
            bodySmall = TextStyle(fontSize = 12.sp, lineHeight = 18.sp), labelLarge = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Medium),
            labelSmall = TextStyle(fontSize = 11.sp, lineHeight = 16.sp)
        ), content = content)
}
