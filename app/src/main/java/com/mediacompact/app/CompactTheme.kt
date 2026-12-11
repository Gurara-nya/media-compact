package com.mediacompact.app

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

private val CompactLight = lightColorScheme(
    primary = Color(0xFF345DEB),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE2E9FF),
    onPrimaryContainer = Color(0xFF2345B9),
    background = Color(0xFFF3F4F8),
    onBackground = Color(0xFF171B29),
    surface = Color(0xFFFCFCFF),
    onSurface = Color(0xFF171B29),
    surfaceContainer = Color(0xFFEBEDF5),
    surfaceContainerHigh = Color(0xFFE5E8F2),
    onSurfaceVariant = Color(0xFF596175),
    outlineVariant = Color(0xFFE1E5F0),
    error = Color(0xFFBC374E),
)

private val CompactDark = darkColorScheme(
    primary = Color(0xFFA8BCFF),
    onPrimary = Color(0xFF122968),
    primaryContainer = Color(0xFF253B76),
    onPrimaryContainer = Color(0xFFDFE6FF),
    background = Color(0xFF11131B),
    onBackground = Color(0xFFE9ECF7),
    surface = Color(0xFF1B1F2B),
    onSurface = Color(0xFFE9ECF7),
    surfaceContainer = Color(0xFF252936),
    surfaceContainerHigh = Color(0xFF2F3443),
    onSurfaceVariant = Color(0xFFB0B8CD),
    outlineVariant = Color(0xFF383F51),
    error = Color(0xFFFFB3BF),
)

private val CompactTypography = Typography(
    headlineLarge = TextStyle(fontSize = 36.sp, lineHeight = 44.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.7).sp),
    titleLarge = TextStyle(fontSize = 22.sp, lineHeight = 28.sp, fontWeight = FontWeight.Bold),
    titleMedium = TextStyle(fontSize = 17.sp, lineHeight = 24.sp, fontWeight = FontWeight.SemiBold),
    bodyLarge = TextStyle(fontSize = 16.sp, lineHeight = 24.sp),
    bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 21.sp),
    labelLarge = TextStyle(fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold),
    labelMedium = TextStyle(fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.Medium),
    labelSmall = TextStyle(fontSize = 11.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium),
)

@Composable
internal fun CompactTheme(content: @Composable () -> Unit) {
    val colors = if (isSystemInDarkTheme()) CompactDark else CompactLight
    MaterialTheme(
        colorScheme = colors,
        typography = CompactTypography,
    ) {
        CompositionLocalProvider(LocalContentColor provides colors.onBackground, content = content)
    }
}
