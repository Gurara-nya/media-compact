package com.mediacompact.app

import android.os.Build
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

internal enum class ThemeMode(val label: String) {
    System("跟随系统"),
    Light("浅色"),
    Dark("深色"),
}

internal enum class AccentPalette(val label: String, val swatch: Color) {
    Dynamic("动态取色", Color(0xFF4F74E8)),
    Indigo("静谧蓝", Color(0xFF3355DD)),
    Ocean("海湾蓝", Color(0xFF0077E6)),
    Emerald("翡翠绿", Color(0xFF14855F)),
    Amber("琥珀金", Color(0xFFC97510)),
    Rose("绯红粉", Color(0xFFD63B64)),
    Violet("极光紫", Color(0xFF6E49CB)),
    Monochrome("极简黑白", Color(0xFF1E222D));

    val available: Boolean
        get() = this != Dynamic || Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
}

@Immutable
internal data class ThemePreferences(
    val mode: ThemeMode = ThemeMode.System,
    val palette: AccentPalette = AccentPalette.Indigo,
    val pureBlack: Boolean = false,
    val tintedSurfaces: Boolean = false,
) {
    fun resolveDark(systemDark: Boolean): Boolean = when (mode) {
        ThemeMode.System -> systemDark
        ThemeMode.Light -> false
        ThemeMode.Dark -> true
    }
}

/**
 * Four-depth surface hierarchy inspired by FlClash / prism_ui: structure is drawn by stepping
 * lightness rather than outlines, while sheets in dark mode step up one level so they stand clear of the page.
 */
internal enum class SurfaceLevel {
    Page,
    Card,
    Block,
    Inset;

    val next: SurfaceLevel
        get() = when (this) {
            Page -> Card
            Card -> Block
            Block, Inset -> Inset
        }

    fun colorIn(colors: ColorScheme, elevatedSheet: Boolean = false): Color {
        val level = if (elevatedSheet && !colors.isLight) next else this
        return if (colors.isLight) {
            when (level) {
                Page -> colors.background
                Card -> colors.surfaceContainerLowest
                Block -> colors.surfaceContainer
                Inset -> colors.surfaceContainerHighest
            }
        } else {
            when (level) {
                Page -> colors.background
                Card -> colors.surfaceContainer
                Block -> colors.surfaceContainerHigh
                Inset -> colors.surfaceContainerHighest
            }
        }
    }
}

internal val LocalSurfaceLevel = compositionLocalOf { SurfaceLevel.Page }
internal val LocalElevatedSheet = compositionLocalOf { false }
internal val LocalIsDarkTheme = compositionLocalOf { false }
internal val LocalThemePreferences = compositionLocalOf { ThemePreferences() }

private data class SeedSpec(
    val lightPrimary: Color,
    val lightContainer: Color,
    val lightOnContainer: Color,
    val darkPrimary: Color,
    val darkOnPrimary: Color,
    val darkContainer: Color,
    val darkOnContainer: Color,
    val tertiaryLight: Color,
    val tertiaryDark: Color,
)

private fun seedSpecFor(palette: AccentPalette): SeedSpec = when (palette) {
    AccentPalette.Indigo, AccentPalette.Dynamic -> SeedSpec(
        lightPrimary = Color(0xFF3355DD),
        lightContainer = Color(0xFFDDE3FF),
        lightOnContainer = Color(0xFF102A86),
        darkPrimary = Color(0xFFB5C3FF),
        darkOnPrimary = Color(0xFF0D257A),
        darkContainer = Color(0xFF2A42A3),
        darkOnContainer = Color(0xFFDDE3FF),
        tertiaryLight = Color(0xFF7354C9),
        tertiaryDark = Color(0xFFD0BCFF),
    )
    AccentPalette.Ocean -> SeedSpec(
        lightPrimary = Color(0xFF006EE0),
        lightContainer = Color(0xFFD6E7FF),
        lightOnContainer = Color(0xFF002B5E),
        darkPrimary = Color(0xFF9ECAFF),
        darkOnPrimary = Color(0xFF00326A),
        darkContainer = Color(0xFF004B99),
        darkOnContainer = Color(0xFFD6E7FF),
        tertiaryLight = Color(0xFF008394),
        tertiaryDark = Color(0xFF7AD6E5),
    )
    AccentPalette.Emerald -> SeedSpec(
        lightPrimary = Color(0xFF13805B),
        lightContainer = Color(0xFFCBF3E1),
        lightOnContainer = Color(0xFF043B27),
        darkPrimary = Color(0xFF83DFBC),
        darkOnPrimary = Color(0xFF003824),
        darkContainer = Color(0xFF0D5C40),
        darkOnContainer = Color(0xFFCBF3E1),
        tertiaryLight = Color(0xFF2A738C),
        tertiaryDark = Color(0xFF9AD0E5),
    )
    AccentPalette.Amber -> SeedSpec(
        lightPrimary = Color(0xFFB96808),
        lightContainer = Color(0xFFFFE3C4),
        lightOnContainer = Color(0xFF4A2500),
        darkPrimary = Color(0xFFFFB96E),
        darkOnPrimary = Color(0xFF4A2600),
        darkContainer = Color(0xFF784200),
        darkOnContainer = Color(0xFFFFE3C4),
        tertiaryLight = Color(0xFF8B5E2B),
        tertiaryDark = Color(0xFFE7C193),
    )
    AccentPalette.Rose -> SeedSpec(
        lightPrimary = Color(0xFFCC335E),
        lightContainer = Color(0xFFFFD9E1),
        lightOnContainer = Color(0xFF5D0823),
        darkPrimary = Color(0xFFFFB1C3),
        darkOnPrimary = Color(0xFF640525),
        darkContainer = Color(0xFF921C40),
        darkOnContainer = Color(0xFFFFD9E1),
        tertiaryLight = Color(0xFF984487),
        tertiaryDark = Color(0xFFF6B2E4),
    )
    AccentPalette.Violet -> SeedSpec(
        lightPrimary = Color(0xFF6944C6),
        lightContainer = Color(0xFFE8DDFF),
        lightOnContainer = Color(0xFF26096E),
        darkPrimary = Color(0xFFD0BCFF),
        darkOnPrimary = Color(0xFF391885),
        darkContainer = Color(0xFF5232A8),
        darkOnContainer = Color(0xFFE8DDFF),
        tertiaryLight = Color(0xFF9A448A),
        tertiaryDark = Color(0xFFF4B3E6),
    )
    AccentPalette.Monochrome -> SeedSpec(
        lightPrimary = Color(0xFF181B22),
        lightContainer = Color(0xFFE2E4EC),
        lightOnContainer = Color(0xFF111319),
        darkPrimary = Color(0xFFF1F3F9),
        darkOnPrimary = Color(0xFF14171F),
        darkContainer = Color(0xFF343844),
        darkOnContainer = Color(0xFFF1F3F9),
        tertiaryLight = Color(0xFF474D5E),
        tertiaryDark = Color(0xFFC4C9D8),
    )
}

private fun buildColorScheme(
    preferences: ThemePreferences,
    dark: Boolean,
    dynamicScheme: ColorScheme?,
): ColorScheme {
    val base = if (dynamicScheme != null && preferences.palette == AccentPalette.Dynamic) {
        dynamicScheme
    } else {
        val spec = seedSpecFor(preferences.palette)
        if (!dark) {
            lightColorScheme(
                primary = spec.lightPrimary,
                onPrimary = Color.White,
                primaryContainer = spec.lightContainer,
                onPrimaryContainer = spec.lightOnContainer,
                inversePrimary = spec.darkPrimary,
                secondary = lerp( Color(0xFF586077), spec.lightPrimary, 0.16f),
                onSecondary = Color.White,
                secondaryContainer = lerp(Color(0xFFE4E7F1), spec.lightContainer, 0.42f),
                onSecondaryContainer = Color(0xFF171C2B),
                tertiary = spec.tertiaryLight,
                onTertiary = Color.White,
                tertiaryContainer = lerp(Color(0xFFECE6FA), spec.tertiaryLight, 0.14f),
                onTertiaryContainer = Color(0xFF23154B),
                background = Color(0xFFF4F5F9),
                onBackground = Color(0xFF141822),
                surface = Color(0xFFF4F5F9),
                onSurface = Color(0xFF141822),
                surfaceVariant = Color(0xFFE2E4ED),
                onSurfaceVariant = Color(0xFF5A6175),
                surfaceTint = spec.lightPrimary,
                inverseSurface = Color(0xFF252934),
                inverseOnSurface = Color(0xFFF1F3FA),
                error = Color(0xFFD92D3A),
                onError = Color.White,
                errorContainer = Color(0xFFFFDADC),
                onErrorContainer = Color(0xFF5E0B17),
                outline = Color(0xFF868CA0),
                outlineVariant = Color(0xFFD8DCE7),
                scrim = Color.Black,
                surfaceBright = Color(0xFFFCFCFF),
                surfaceDim = Color(0xFFD8DAE3),
                surfaceContainerLowest = Color.White,
                surfaceContainerLow = Color(0xFFF7F8FC),
                surfaceContainer = Color(0xFFECEEF5),
                surfaceContainerHigh = Color(0xFFE5E8F0),
                surfaceContainerHighest = Color(0xFFDDE0EA),
            )
        } else {
            // Spread dark container tones further apart so cards, blocks and insets read clearly without borders.
            darkColorScheme(
                primary = spec.darkPrimary,
                onPrimary = spec.darkOnPrimary,
                primaryContainer = spec.darkContainer,
                onPrimaryContainer = spec.darkOnContainer,
                inversePrimary = spec.lightPrimary,
                secondary = lerp(Color(0xFFC0C6DA), spec.darkPrimary, 0.2f),
                onSecondary = Color(0xFF272D40),
                secondaryContainer = lerp(Color(0xFF31374B), spec.darkContainer, 0.35f),
                onSecondaryContainer = Color(0xFFE1E5F6),
                tertiary = spec.tertiaryDark,
                onTertiary = Color(0xFF372078),
                tertiaryContainer = lerp(Color(0xFF443578), spec.tertiaryDark, 0.16f),
                onTertiaryContainer = Color(0xFFEDE4FF),
                background = Color(0xFF0D0F15),
                onBackground = Color(0xFFECEEF6),
                surface = Color(0xFF0D0F15),
                onSurface = Color(0xFFECEEF6),
                surfaceVariant = Color(0xFF292D3A),
                onSurfaceVariant = Color(0xFFA5ABC0),
                surfaceTint = spec.darkPrimary,
                inverseSurface = Color(0xFFECEEF6),
                inverseOnSurface = Color(0xFF20242F),
                error = Color(0xFFFF5A67),
                onError = Color(0xFF5D000D),
                errorContainer = Color(0xFF8E1D2E),
                onErrorContainer = Color(0xFFFFDADC),
                outline = Color(0xFF747A90),
                outlineVariant = Color(0xFF313646),
                scrim = Color.Black,
                surfaceBright = Color(0xFF363B4A),
                surfaceDim = Color(0xFF0D0F15),
                surfaceContainerLowest = Color(0xFF07090D),
                surfaceContainerLow = Color(0xFF13161F),
                surfaceContainer = Color(0xFF191D28),
                surfaceContainerHigh = Color(0xFF232836),
                surfaceContainerHighest = Color(0xFF2E3445),
            )
        }
    }

    val tinted = if (preferences.tintedSurfaces && preferences.palette != AccentPalette.Monochrome) {
        val wash = base.primary
        val factor = if (dark) 0.06f else 0.045f
        base.copy(
            background = lerp(base.background, wash, factor),
            surface = lerp(base.surface, wash, factor),
            surfaceContainerLowest = lerp(base.surfaceContainerLowest, wash, factor * 0.5f),
            surfaceContainerLow = lerp(base.surfaceContainerLow, wash, factor * 0.85f),
            surfaceContainer = lerp(base.surfaceContainer, wash, factor * 1.1f),
            surfaceContainerHigh = lerp(base.surfaceContainerHigh, wash, factor * 1.3f),
            surfaceContainerHighest = lerp(base.surfaceContainerHighest, wash, factor * 1.5f),
        )
    } else {
        base
    }

    return if (dark && preferences.pureBlack) {
        tinted.copy(
            background = Color.Black,
            surface = Color.Black,
            surfaceDim = Color.Black,
            surfaceContainerLowest = Color.Black,
            surfaceContainerLow = Color(0xFF0E1016),
            surfaceContainer = Color(0xFF151821),
            surfaceContainerHigh = Color(0xFF1F2330),
            surfaceContainerHighest = Color(0xFF2A2F3F),
        )
    } else {
        tinted
    }
}

@Composable
private fun animateColorScheme(target: ColorScheme): ColorScheme {
    val spec = tween<Color>(260, easing = Motion.Standard)
    val primary by animateColorAsState(target.primary, spec, label = "cPrimary")
    val onPrimary by animateColorAsState(target.onPrimary, spec, label = "cOnPrimary")
    val primaryContainer by animateColorAsState(target.primaryContainer, spec, label = "cPrimaryCon")
    val onPrimaryContainer by animateColorAsState(target.onPrimaryContainer, spec, label = "cOnPrimaryCon")
    val secondaryContainer by animateColorAsState(target.secondaryContainer, spec, label = "cSecCon")
    val onSecondaryContainer by animateColorAsState(target.onSecondaryContainer, spec, label = "cOnSecCon")
    val tertiary by animateColorAsState(target.tertiary, spec, label = "cTertiary")
    val background by animateColorAsState(target.background, spec, label = "cBg")
    val onBackground by animateColorAsState(target.onBackground, spec, label = "cOnBg")
    val surface by animateColorAsState(target.surface, spec, label = "cSurface")
    val onSurface by animateColorAsState(target.onSurface, spec, label = "cOnSurface")
    val onSurfaceVariant by animateColorAsState(target.onSurfaceVariant, spec, label = "cOnSurfaceVar")
    val surfaceContainerLowest by animateColorAsState(target.surfaceContainerLowest, spec, label = "cSurfLowest")
    val surfaceContainerLow by animateColorAsState(target.surfaceContainerLow, spec, label = "cSurfLow")
    val surfaceContainer by animateColorAsState(target.surfaceContainer, spec, label = "cSurf")
    val surfaceContainerHigh by animateColorAsState(target.surfaceContainerHigh, spec, label = "cSurfHigh")
    val surfaceContainerHighest by animateColorAsState(target.surfaceContainerHighest, spec, label = "cSurfHighest")
    return target.copy(
        primary = primary,
        onPrimary = onPrimary,
        primaryContainer = primaryContainer,
        onPrimaryContainer = onPrimaryContainer,
        secondaryContainer = secondaryContainer,
        onSecondaryContainer = onSecondaryContainer,
        tertiary = tertiary,
        background = background,
        onBackground = onBackground,
        surface = surface,
        onSurface = onSurface,
        onSurfaceVariant = onSurfaceVariant,
        surfaceContainerLowest = surfaceContainerLowest,
        surfaceContainerLow = surfaceContainerLow,
        surfaceContainer = surfaceContainer,
        surfaceContainerHigh = surfaceContainerHigh,
        surfaceContainerHighest = surfaceContainerHighest,
    )
}

private val CompactTypography = Typography(
    displaySmall = TextStyle(fontSize = 34.sp, lineHeight = 42.sp, fontWeight = FontWeight.Bold),
    headlineLarge = TextStyle(fontSize = 30.sp, lineHeight = 38.sp, fontWeight = FontWeight.Bold),
    headlineMedium = TextStyle(fontSize = 26.sp, lineHeight = 34.sp, fontWeight = FontWeight.Bold),
    headlineSmall = TextStyle(fontSize = 22.sp, lineHeight = 30.sp, fontWeight = FontWeight.SemiBold),
    titleLarge = TextStyle(fontSize = 20.sp, lineHeight = 28.sp, fontWeight = FontWeight.SemiBold),
    titleMedium = TextStyle(fontSize = 16.sp, lineHeight = 23.sp, fontWeight = FontWeight.SemiBold),
    titleSmall = TextStyle(fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold),
    bodyLarge = TextStyle(fontSize = 16.sp, lineHeight = 24.sp),
    bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 21.sp),
    bodySmall = TextStyle(fontSize = 12.sp, lineHeight = 17.sp),
    labelLarge = TextStyle(fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold),
    labelMedium = TextStyle(fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium),
    labelSmall = TextStyle(fontSize = 11.sp, lineHeight = 14.sp, fontWeight = FontWeight.Medium),
)

private val CompactShapes = Shapes(
    extraSmall = SquircleShape(8.dp),
    small = SquircleShape(12.dp),
    medium = SquircleShape(18.dp),
    large = SquircleShape(24.dp),
    extraLarge = SquircleShape(30.dp),
)

/** Shared motion vocabulary tuned to FlClash / prism_ui spring dynamics. */
internal object Motion {
    val EmphasizedDecelerate = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1f)
    val EmphasizedAccelerate = CubicBezierEasing(0.3f, 0f, 0.8f, 0.15f)
    val Standard = CubicBezierEasing(0.2f, 0f, 0f, 1f)

    /** Slight overshoot for things that pop in: checks, badges, the FAB. */
    fun <T> bouncy(): FiniteAnimationSpec<T> = spring(dampingRatio = 0.62f, stiffness = 520f)

    /** Critically damped movement for layout and position changes. */
    fun <T> smooth(): FiniteAnimationSpec<T> = spring(dampingRatio = 0.94f, stiffness = 460f)

    /** Fast settle for small state feedback such as presses. */
    fun <T> snappy(): FiniteAnimationSpec<T> = spring(dampingRatio = 0.85f, stiffness = 900f)

    /** Anchored platter popup opening spring (k=400, zeta=0.754). */
    fun <T> platter(): FiniteAnimationSpec<T> = spring(dampingRatio = 0.754f, stiffness = 400f)

    /** Elastic button/pill swell spring (k=311, zeta=0.593). */
    fun <T> elastic(): FiniteAnimationSpec<T> = spring(dampingRatio = 0.593f, stiffness = 311f)
}

internal val ColorScheme.isLight: Boolean get() = background.luminance() > 0.5f

/** Card colour for grouped settings rows: white on light, a lifted tone on dark. */
internal val ColorScheme.groupContainer: Color
    get() = if (isLight) surfaceContainerLowest else surfaceContainer

/** Floating surface for menus, popups, floating pills and alerts: card in light, block in dark. */
internal val ColorScheme.floatingContainer: Color
    get() = if (isLight) surfaceContainerLowest else surfaceContainerHigh

/** Translucent hairline divider that keeps identical perceived contrast in light and dark modes. */
internal val ColorScheme.hairlineDivider: Color
    get() = onSurface.copy(alpha = if (isLight) 0.10f else 0.14f)

/** Crisp iOS/FlClash destructive red that reads unmistakably in both light and dark modes. */
internal val ColorScheme.destructive: Color
    get() = if (isLight) Color(0xFFFF383C) else Color(0xFFFF453A)

@Composable
internal fun CompactTheme(
    preferences: ThemePreferences = ThemePreferences(),
    content: @Composable () -> Unit,
) {
    val systemDark = isSystemInDarkTheme()
    val dark = preferences.resolveDark(systemDark)
    val context = LocalContext.current
    val dynamicScheme = if (preferences.palette == AccentPalette.Dynamic && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
    } else {
        null
    }
    val colors = animateColorScheme(buildColorScheme(preferences, dark, dynamicScheme))
    ProvideWindowMetrics { metrics ->
        val typography = androidx.compose.runtime.remember(metrics.widthTier) {
            compactTypography(metrics.widthTier)
        }
        MaterialTheme(
            colorScheme = colors,
            shapes = CompactShapes,
            typography = typography,
        ) {
            CompositionLocalProvider(
                LocalContentColor provides colors.onBackground,
                LocalIsDarkTheme provides dark,
                LocalThemePreferences provides preferences,
                LocalSurfaceLevel provides SurfaceLevel.Page,
                content = content,
            )
        }
    }
}

/** Darkroom cinema color scheme matching the user's accent palette for immersive overlays like [MediaViewer]. */
@Composable
internal fun rememberDarkInspectorColorScheme(): ColorScheme {
    val preferences = LocalThemePreferences.current
    val context = LocalContext.current
    return androidx.compose.runtime.remember(preferences, context) {
        val dynamicScheme = if (preferences.palette == AccentPalette.Dynamic && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            dynamicDarkColorScheme(context)
        } else {
            null
        }
        buildColorScheme(
            preferences = preferences.copy(mode = ThemeMode.Dark, pureBlack = false),
            dark = true,
            dynamicScheme = dynamicScheme,
        )
    }
}
