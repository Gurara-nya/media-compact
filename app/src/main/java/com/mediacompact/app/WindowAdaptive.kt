package com.mediacompact.app

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Responsive width tiers covering phones, foldables, portrait tablets, and landscape tablets/desktops. */
internal enum class WidthTier {
    /** Phones in portrait (`< 600.dp`). */
    Compact,

    /** Foldables, large phones in landscape, and 7–8" portrait tablets (`600..839.dp`). */
    Medium,

    /** 10–13" tablets, desktop windows, and landscape foldables (`>= 840.dp`). */
    Expanded,
}

/** Responsive height tiers so landscape phones and split-screen windows never clip vertical stacks. */
internal enum class HeightTier {
    Compact,
    Regular,
    Expanded,
}

@Immutable
internal data class WindowMetrics(
    val width: Dp = 390.dp,
    val height: Dp = 844.dp,
) {
    val widthTier: WidthTier
        get() = when {
            width < 600.dp -> WidthTier.Compact
            width < 840.dp -> WidthTier.Medium
            else -> WidthTier.Expanded
        }

    val heightTier: HeightTier
        get() = when {
            height < 480.dp -> HeightTier.Compact
            height < 900.dp -> HeightTier.Regular
            else -> HeightTier.Expanded
        }

    /** True when a left navigation rail / sidebar is more ergonomic than a full-width top tab strip. */
    val useNavigationRail: Boolean get() = width >= 720.dp

    /** True when the left navigation sidebar has enough room to show full inline labels beside icons. */
    val useExpandedSidebar: Boolean get() = width >= 1024.dp

    /** True when settings and detail pages benefit from a two-column Bento / master-detail split. */
    val useTwoColumnSettings: Boolean get() = width >= 840.dp

    /** True when the media viewer can dock an inline right-hand inspector panel without cramping the stage. */
    val useViewerSideInspector: Boolean get() = width >= 840.dp

    /** True when the full-screen music player should switch to a two-column studio layout. */
    val useSideBySidePlayer: Boolean
        get() = width >= 720.dp && (width > height * 1.05f || width >= 900.dp) || height < 520.dp

    /** True when dialogs, PIN pad, and peek cards should float as centered wide platters rather than bottom sheets. */
    val isTabletOrWide: Boolean get() = width >= 600.dp

    val isLandscapeWide: Boolean get() = width >= 640.dp && width > height * 1.12f

    /** Comfortable outer horizontal margin for page headers and content grids. */
    val pagePadding: Dp
        get() = when {
            width >= 1080.dp -> 28.dp
            width >= 720.dp -> 20.dp
            else -> 12.dp
        }

    /** Default automatic column count for the media grid before manual +/- or pinch adjustments. */
    val defaultGridColumns: Int
        get() = when {
            width < 600.dp -> 3
            width < 760.dp -> 4
            width < 960.dp -> 5
            width < 1240.dp -> 6
            else -> 7
        }

    val maxGridColumns: Int
        get() = (defaultGridColumns + 3).coerceAtMost(10)
}

internal val LocalWindowMetrics = compositionLocalOf { WindowMetrics() }

/** Measures the root window once and provides [LocalWindowMetrics] to every screen and dialog below. */
@Composable
internal fun ProvideWindowMetrics(content: @Composable (WindowMetrics) -> Unit) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val metrics = remember(maxWidth, maxHeight) { WindowMetrics(maxWidth, maxHeight) }
        CompositionLocalProvider(LocalWindowMetrics provides metrics) {
            content(metrics)
        }
    }
}

/**
 * Refined responsive typography scale: preserves crisp density on phones while scaling display, headline,
 * title, and reading line-heights smoothly for tablet viewing distances on `Medium` and `Expanded` screens.
 */
internal fun compactTypography(tier: WidthTier): Typography {
    val scale = when (tier) {
        WidthTier.Compact -> 1.0f
        WidthTier.Medium -> 1.04f
        WidthTier.Expanded -> 1.08f
    }
    return Typography(
        displaySmall = TextStyle(
            fontSize = (34f * scale).sp,
            lineHeight = (42f * scale).sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = (-0.5).sp,
        ),
        headlineLarge = TextStyle(
            fontSize = (30f * scale).sp,
            lineHeight = (38f * scale).sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = (-0.4).sp,
        ),
        headlineSmall = TextStyle(
            fontSize = (22f * scale).sp,
            lineHeight = (30f * scale).sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = (-0.2).sp,
        ),
        titleLarge = TextStyle(
            fontSize = (19.5f * scale).sp,
            lineHeight = (27f * scale).sp,
            fontWeight = FontWeight.SemiBold,
        ),
        titleMedium = TextStyle(
            fontSize = (16f * scale).sp,
            lineHeight = (23f * scale).sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 0.05.sp,
        ),
        titleSmall = TextStyle(
            fontSize = (14.2f * scale).sp,
            lineHeight = (20f * scale).sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 0.1.sp,
        ),
        bodyLarge = TextStyle(
            fontSize = (15.5f * scale).sp,
            lineHeight = (23f * scale).sp,
            fontWeight = FontWeight.Normal,
        ),
        bodyMedium = TextStyle(
            fontSize = (14f * scale).sp,
            lineHeight = (20.5f * scale).sp,
            fontWeight = FontWeight.Normal,
            letterSpacing = 0.1.sp,
        ),
        bodySmall = TextStyle(
            fontSize = (12.4f * scale).sp,
            lineHeight = (18f * scale).sp,
            fontWeight = FontWeight.Normal,
            letterSpacing = 0.15.sp,
        ),
        labelLarge = TextStyle(
            fontSize = (13.8f * scale).sp,
            lineHeight = (19f * scale).sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 0.1.sp,
        ),
        labelMedium = TextStyle(
            fontSize = (12.2f * scale).sp,
            lineHeight = (16.5f * scale).sp,
            fontWeight = FontWeight.Medium,
            letterSpacing = 0.2.sp,
        ),
        labelSmall = TextStyle(
            fontSize = (11f * scale).sp,
            lineHeight = (15f * scale).sp,
            fontWeight = FontWeight.Medium,
            letterSpacing = 0.25.sp,
        ),
    )
}
