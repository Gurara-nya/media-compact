package com.mediacompact.app

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.spring
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val CompactLight = lightColorScheme(
    primary = Color(0xFF3355DD),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFDDE3FF),
    onPrimaryContainer = Color(0xFF102A86),
    inversePrimary = Color(0xFFB7C4FF),
    secondary = Color(0xFF586079),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFDFE3F6),
    onSecondaryContainer = Color(0xFF151C35),
    tertiary = Color(0xFF7354C9),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFEADDFF),
    onTertiaryContainer = Color(0xFF2A0F72),
    background = Color(0xFFF8F9FD),
    onBackground = Color(0xFF151A26),
    surface = Color(0xFFF8F9FD),
    onSurface = Color(0xFF151A26),
    surfaceVariant = Color(0xFFE1E4EE),
    onSurfaceVariant = Color(0xFF586077),
    surfaceTint = Color(0xFF3355DD),
    inverseSurface = Color(0xFF2A2F3C),
    inverseOnSurface = Color(0xFFEFF1F9),
    error = Color(0xFFC62B40),
    onError = Color.White,
    errorContainer = Color(0xFFFFDADC),
    onErrorContainer = Color(0xFF5E0B17),
    outline = Color(0xFF878DA3),
    outlineVariant = Color(0xFFD8DCE7),
    scrim = Color.Black,
    surfaceBright = Color(0xFFF8F9FD),
    surfaceDim = Color(0xFFD8DAE3),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFF2F4FA),
    surfaceContainer = Color(0xFFECEEF5),
    surfaceContainerHigh = Color(0xFFE6E8F0),
    surfaceContainerHighest = Color(0xFFE0E3EB),
)

private val CompactDark = darkColorScheme(
    primary = Color(0xFFB5C3FF),
    onPrimary = Color(0xFF0D257A),
    primaryContainer = Color(0xFF2A42A3),
    onPrimaryContainer = Color(0xFFDDE3FF),
    inversePrimary = Color(0xFF3355DD),
    secondary = Color(0xFFC0C6DD),
    onSecondary = Color(0xFF2A3045),
    secondaryContainer = Color(0xFF353C55),
    onSecondaryContainer = Color(0xFFDDE2F8),
    tertiary = Color(0xFFD0BCFF),
    onTertiary = Color(0xFF3B2482),
    tertiaryContainer = Color(0xFF523A9C),
    onTertiaryContainer = Color(0xFFEADDFF),
    background = Color(0xFF0E1016),
    onBackground = Color(0xFFE4E6EF),
    surface = Color(0xFF0E1016),
    onSurface = Color(0xFFE4E6EF),
    surfaceVariant = Color(0xFF2B2F3C),
    onSurfaceVariant = Color(0xFFA9AFC3),
    surfaceTint = Color(0xFFB5C3FF),
    inverseSurface = Color(0xFFE4E6EF),
    inverseOnSurface = Color(0xFF242833),
    error = Color(0xFFFFB3B9),
    onError = Color(0xFF680017),
    errorContainer = Color(0xFF8E1D2E),
    onErrorContainer = Color(0xFFFFDADC),
    outline = Color(0xFF737990),
    outlineVariant = Color(0xFF343949),
    scrim = Color.Black,
    surfaceBright = Color(0xFF343846),
    surfaceDim = Color(0xFF0E1016),
    surfaceContainerLowest = Color(0xFF090B10),
    surfaceContainerLow = Color(0xFF151821),
    surfaceContainer = Color(0xFF1A1D27),
    surfaceContainerHigh = Color(0xFF232733),
    surfaceContainerHighest = Color(0xFF2D313E),
)

private val CompactTypography = Typography(
    displaySmall = TextStyle(fontSize = 34.sp, lineHeight = 42.sp, fontWeight = FontWeight.Bold),
    headlineLarge = TextStyle(fontSize = 30.sp, lineHeight = 38.sp, fontWeight = FontWeight.Bold),
    headlineMedium = TextStyle(fontSize = 26.sp, lineHeight = 34.sp, fontWeight = FontWeight.Bold),
    headlineSmall = TextStyle(fontSize = 22.sp, lineHeight = 30.sp, fontWeight = FontWeight.SemiBold),
    titleLarge = TextStyle(fontSize = 20.sp, lineHeight = 28.sp, fontWeight = FontWeight.SemiBold),
    titleMedium = TextStyle(fontSize = 16.sp, lineHeight = 24.sp, fontWeight = FontWeight.SemiBold),
    titleSmall = TextStyle(fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold),
    bodyLarge = TextStyle(fontSize = 16.sp, lineHeight = 24.sp),
    bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 21.sp),
    bodySmall = TextStyle(fontSize = 12.sp, lineHeight = 17.sp),
    labelLarge = TextStyle(fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold),
    labelMedium = TextStyle(fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium),
    labelSmall = TextStyle(fontSize = 11.sp, lineHeight = 14.sp, fontWeight = FontWeight.Medium),
)

private val CompactShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(30.dp),
)

/** Shared motion vocabulary so every surface moves with the same physics. */
internal object Motion {
    val EmphasizedDecelerate = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1f)
    val EmphasizedAccelerate = CubicBezierEasing(0.3f, 0f, 0.8f, 0.15f)
    val Standard = CubicBezierEasing(0.2f, 0f, 0f, 1f)

    /** Slight overshoot for things that pop in: checks, badges, the FAB. */
    fun <T> bouncy(): FiniteAnimationSpec<T> = spring(dampingRatio = 0.62f, stiffness = 520f)

    /** Critically damped movement for layout and position changes. */
    fun <T> smooth(): FiniteAnimationSpec<T> = spring(dampingRatio = 0.92f, stiffness = 420f)

    /** Fast settle for small state feedback such as presses. */
    fun <T> snappy(): FiniteAnimationSpec<T> = spring(dampingRatio = 0.85f, stiffness = 900f)
}

internal val ColorScheme.isLight: Boolean get() = background.luminance() > 0.5f

/** Card colour for grouped settings rows: white on light, a lifted tone on dark. */
internal val ColorScheme.groupContainer: Color get() = if (isLight) surfaceContainerLowest else surfaceContainer

@Composable
internal fun CompactTheme(content: @Composable () -> Unit) {
    val colors = if (isSystemInDarkTheme()) CompactDark else CompactLight
    MaterialTheme(
        colorScheme = colors,
        shapes = CompactShapes,
        typography = CompactTypography,
    ) {
        CompositionLocalProvider(LocalContentColor provides colors.onBackground, content = content)
    }
}
