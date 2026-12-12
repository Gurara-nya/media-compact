package com.mediacompact.app

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarData
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

internal fun lerpFloat(start: Float, stop: Float, fraction: Float) = start + (stop - start) * fraction

@Composable
internal fun IconAction(
    glyph: Glyph,
    description: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = MaterialTheme.colorScheme.onSurface,
    enabled: Boolean = true,
    size: Dp = 48.dp,
    iconSize: Dp = 22.dp,
) {
    IconButton(onClick = onClick, modifier = modifier.size(size), enabled = enabled) {
        Mark(glyph, if (enabled) tint else tint.copy(alpha = 0.38f), iconSize, description)
    }
}

/**
 * Indeterminate loader: a rounded square that spins while breathing into a circle and back, a calmer and
 * more characterful stand-in for the spinning arc.
 */
@Composable
internal fun LoadingIndicator(modifier: Modifier = Modifier, color: Color = MaterialTheme.colorScheme.primary) {
    val transition = rememberInfiniteTransition(label = "loading")
    val rotation by transition.animateFloat(
        initialValue = 0f, targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(1500, easing = LinearEasing)), label = "loadingTurn",
    )
    val morph by transition.animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(700, easing = Motion.Standard), RepeatMode.Reverse), label = "loadingMorph",
    )
    Canvas(modifier.semantics { progressBarRangeInfo = ProgressBarRangeInfo.Indeterminate }) {
        val side = size.minDimension * lerpFloat(0.5f, 0.64f, morph)
        val corner = side * lerpFloat(0.26f, 0.5f, morph)
        rotate(rotation + morph * 45f) {
            drawRoundRect(
                color, topLeft = center - Offset(side / 2f, side / 2f), size = Size(side, side),
                cornerRadius = CornerRadius(corner),
            )
        }
    }
}

/** Tinted circular badge that carries a glyph, used in lists and dialogs. */
@Composable
internal fun GlyphBadge(glyph: Glyph, tint: Color, modifier: Modifier = Modifier, size: Dp = 40.dp, iconSize: Dp = 22.dp) {
    Box(
        modifier.size(size).clip(CircleShape).background(tint.copy(alpha = 0.13f)),
        contentAlignment = Alignment.Center,
    ) { Mark(glyph, tint, iconSize) }
}

/**
 * Large title that collapses into a pinned bar as content scrolls. The title glides and shrinks into place
 * instead of cross-fading, and any [below] content (tabs, chips) scrolls away underneath the pinned row.
 * Uses the window insets that ignore bar visibility so the layout never jumps when the viewer hides the bars.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun CollapsingHeader(
    state: TopAppBarState,
    title: String,
    subtitle: String?,
    modifier: Modifier = Modifier,
    titleVisible: Boolean = true,
    elevated: Boolean = false,
    hasNavigation: Boolean = false,
    titleContent: (@Composable () -> Unit)? = null,
    pinned: @Composable () -> Unit,
    below: (@Composable () -> Unit)? = null,
) {
    val colors = MaterialTheme.colorScheme
    val typography = MaterialTheme.typography
    val density = LocalDensity.current
    val top = maxOf(WindowInsets.statusBarsIgnoringVisibility.getTop(density), WindowInsets.displayCutout.getTop(density))
    val topDp = with(density) { top.toDp() }
    val visibility by animateFloatAsState(if (titleVisible) 1f else 0f, Motion.smooth(), label = "headerTitle")
    val container by animateColorAsState(
        if (elevated) colors.surfaceContainer else colors.background, tween(280), label = "headerColor",
    )
    val collapsedScale = typography.titleLarge.fontSize.value / typography.headlineLarge.fontSize.value
    Layout(
        contents = listOf(
            {
                Box(Modifier.fillMaxWidth().background(container).padding(top = topDp).height(64.dp)) { pinned() }
            },
            { titleContent?.invoke() ?: Text(title, style = typography.headlineLarge, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            {
                if (subtitle != null) {
                    Text(
                        subtitle, style = typography.bodyMedium, color = colors.onSurfaceVariant,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
            },
            { below?.invoke() },
        ),
        modifier = modifier.fillMaxWidth().background(container).clipToBounds(),
    ) { (pinnedSlot, titleSlot, subtitleSlot, belowSlot), constraints ->
        val width = constraints.maxWidth
        val side = 20.dp.roundToPx()
        val text = Constraints(maxWidth = (width - side * 2).coerceAtLeast(0))
        val pinnedRow = pinnedSlot.first().measure(Constraints(minWidth = width, maxWidth = width))
        val titleText = titleSlot.first().measure(text)
        val subtitleText = subtitleSlot.firstOrNull()?.measure(text)
        val belowContent = belowSlot.firstOrNull()?.measure(Constraints(minWidth = width, maxWidth = width))
        val gapTop = 2.dp.roundToPx()
        val gapBottom = 14.dp.roundToPx()
        val fullBlock = gapTop + titleText.height + (subtitleText?.height ?: 0) + gapBottom
        val block = (fullBlock * visibility).roundToInt()
        val collapsible = (block + (belowContent?.height ?: 0)).toFloat()
        if (state.heightOffsetLimit != -collapsible) state.heightOffsetLimit = -collapsible
        val offset = state.heightOffset.coerceIn(-collapsible, 0f)
        val height = (pinnedRow.height + collapsible + offset).roundToInt().coerceAtLeast(pinnedRow.height)
        layout(width, height) {
            val blockTop = pinnedRow.height + offset
            belowContent?.placeRelative(0, (blockTop + block).roundToInt())
            val fraction = if (fullBlock > 0) (-offset / fullBlock).coerceIn(0f, 1f) else 1f
            subtitleText?.placeRelativeWithLayer(side, (blockTop + gapTop + titleText.height).roundToInt()) {
                alpha = (1f - fraction * 2.5f).coerceIn(0f, 1f) * visibility
            }
            pinnedRow.placeRelative(0, 0)
            val scale = lerpFloat(1f, collapsedScale, fraction)
            val collapsedX = (if (hasNavigation) 60.dp else 20.dp).toPx()
            val collapsedY = top + (pinnedRow.height - top - titleText.height * collapsedScale) / 2f
            val x = lerpFloat(side.toFloat(), collapsedX, fraction)
            val y = lerpFloat(blockTop + gapTop, collapsedY, fraction)
            titleText.placeRelativeWithLayer(x.roundToInt(), y.roundToInt()) {
                scaleX = scale
                scaleY = scale
                transformOrigin = TransformOrigin(0f, 0f)
                alpha = visibility
            }
        }
    }
}

/**
 * Segmented control whose indicator stretches toward the new segment before the trailing edge
 * catches up, so switching filters reads as one fluid motion instead of a jump.
 */
@Composable
internal fun SegmentedTabs(
    labels: List<String>,
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val haptics = LocalHapticFeedback.current
    val previous = remember { intArrayOf(selected) }
    val forward = selected >= previous[0]
    SideEffect { previous[0] = selected }
    val lead = spring<Float>(dampingRatio = 0.8f, stiffness = 700f)
    val trail = spring<Float>(dampingRatio = 0.8f, stiffness = 260f)
    val start by animateFloatAsState(selected.toFloat(), if (forward) trail else lead, label = "tabStart")
    val end by animateFloatAsState(selected + 1f, if (forward) lead else trail, label = "tabEnd")
    val indicator = if (colors.isLight) colors.surfaceContainerLowest else colors.surfaceContainerHighest

    BoxWithConstraints(
        modifier.fillMaxWidth().height(44.dp).clip(CircleShape)
            .background(colors.surfaceContainerHigh).padding(4.dp).selectableGroup(),
    ) {
        val segment = constraints.maxWidth / labels.size.toFloat()
        Box(
            Modifier.fillMaxHeight()
                .layout { measurable, constraints ->
                    val width = ((end - start) * segment).roundToInt().coerceAtLeast(0)
                    val placeable = measurable.measure(constraints.copy(minWidth = width, maxWidth = width))
                    layout(width, placeable.height) { placeable.place((start * segment).roundToInt(), 0) }
                }
                .shadow(if (colors.isLight) 2.dp else 0.dp, CircleShape)
                .background(indicator, CircleShape),
        )
        Row(Modifier.fillMaxSize()) {
            labels.forEachIndexed { index, label ->
                val active = index == selected
                val textColor by animateColorAsState(
                    if (active) colors.primary else colors.onSurfaceVariant, tween(220), label = "tabText",
                )
                Box(
                    Modifier.weight(1f).fillMaxHeight().clip(CircleShape)
                        .selectable(active, role = Role.Tab) {
                            if (!active) {
                                haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                                onSelect(index)
                            }
                        },
                    contentAlignment = Alignment.Center,
                ) { Text(label, color = textColor, style = MaterialTheme.typography.labelLarge) }
            }
        }
    }
}

@Composable
internal fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        modifier.padding(start = 8.dp, top = 22.dp, bottom = 8.dp).semantics { heading() },
        color = MaterialTheme.colorScheme.primary,
        style = MaterialTheme.typography.titleSmall,
    )
}

/** Items stacked with hairline gaps inside one rounded container, like modern system settings. */
@Composable
internal fun SettingsGroup(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)),
        verticalArrangement = Arrangement.spacedBy(2.dp),
        content = content,
    )
}

@Composable
internal fun SettingsRow(
    glyph: Glyph,
    title: String,
    subtitle: String?,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    tint: Color = MaterialTheme.colorScheme.primary,
    subtitleContent: (@Composable () -> Unit)? = null,
    trailing: (@Composable RowScope.() -> Unit)? = null,
) {
    val colors = MaterialTheme.colorScheme
    val body: @Composable () -> Unit = {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 76.dp).padding(horizontal = 16.dp, vertical = 12.dp)
                .alpha(if (enabled) 1f else 0.42f),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            GlyphBadge(glyph, tint)
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (subtitleContent != null) {
                    Box(Modifier.padding(top = 2.dp)) { subtitleContent() }
                } else if (subtitle != null) {
                    Text(
                        subtitle, Modifier.padding(top = 2.dp), color = colors.onSurfaceVariant,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
            if (trailing != null) {
                Spacer(Modifier.width(12.dp))
                trailing()
            }
        }
    }
    if (onClick != null) {
        Surface(
            onClick = onClick, modifier = modifier, enabled = enabled,
            color = colors.groupContainer, shape = RoundedCornerShape(4.dp),
        ) { body() }
    } else {
        Surface(modifier = modifier, color = colors.groupContainer, shape = RoundedCornerShape(4.dp)) { body() }
    }
}

@Composable
internal fun ConfirmDialog(
    glyph: Glyph,
    title: String,
    text: String,
    confirm: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    destructive: Boolean = false,
    confirmEnabled: Boolean = true,
    extra: (@Composable () -> Unit)? = null,
) {
    val colors = MaterialTheme.colorScheme
    val accent = if (destructive) colors.error else colors.primary
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { GlyphBadge(glyph, accent, size = 56.dp, iconSize = 28.dp) },
        title = { Text(title, textAlign = TextAlign.Center, style = MaterialTheme.typography.headlineSmall) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(text, color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                extra?.invoke()
            }
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                enabled = confirmEnabled,
                colors = ButtonDefaults.buttonColors(
                    containerColor = accent,
                    contentColor = if (destructive) colors.onError else colors.onPrimary,
                ),
            ) { Text(confirm) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
        shape = RoundedCornerShape(30.dp),
        containerColor = colors.surfaceContainerHigh,
    )
}

/** Floating status pill for long-running work; the text rolls as progress updates arrive. */
@Composable
internal fun BusyPill(busy: String?, progress: Float?, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val remembered = remember { arrayOf(busy.orEmpty()) }
    if (busy != null) remembered[0] = busy
    val last = remembered[0]
    AnimatedVisibility(
        visible = busy != null,
        modifier = modifier,
        enter = slideInVertically(spring(dampingRatio = 0.8f, stiffness = 420f)) { it * 2 } + fadeIn(),
        exit = slideOutVertically(tween(220, easing = Motion.EmphasizedAccelerate)) { it * 2 } + fadeOut(tween(180)),
    ) {
        Surface(
            shape = CircleShape,
            color = colors.inverseSurface,
            contentColor = colors.inverseOnSurface,
            shadowElevation = 10.dp,
        ) {
            Row(
                Modifier.padding(start = 12.dp, end = 20.dp, top = 10.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val animated by animateFloatAsState(progress ?: 0f, Motion.smooth(), label = "busyProgress")
                Box(Modifier.size(26.dp), contentAlignment = Alignment.Center) {
                    if (progress != null) {
                        CircularProgressIndicator(
                            progress = { animated }, modifier = Modifier.size(22.dp), color = colors.inversePrimary,
                            strokeWidth = 3.dp, trackColor = colors.inverseOnSurface.copy(alpha = 0.18f),
                        )
                    } else {
                        CircularProgressIndicator(
                            modifier = Modifier.size(22.dp), color = colors.inversePrimary,
                            strokeWidth = 3.dp, trackColor = colors.inverseOnSurface.copy(alpha = 0.18f),
                        )
                    }
                }
                Spacer(Modifier.width(10.dp))
                AnimatedContent(
                    targetState = last,
                    transitionSpec = {
                        (slideInVertically { it } + fadeIn()) togetherWith (slideOutVertically { -it } + fadeOut()) using
                            SizeTransform(clip = false)
                    },
                    label = "busyText",
                ) { Text(it, style = MaterialTheme.typography.labelLarge) }
            }
        }
    }
}

/** Snackbar drawn in the same pill language as the rest of the app. */
@Composable
internal fun MessageSnackbar(data: SnackbarData) {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier.padding(horizontal = 12.dp).widthIn(max = 560.dp),
        shape = RoundedCornerShape(18.dp),
        color = colors.inverseSurface,
        contentColor = colors.inverseOnSurface,
        shadowElevation = 6.dp,
    ) {
        Row(
            Modifier.heightIn(min = 52.dp).padding(start = 18.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                data.visuals.message,
                Modifier.weight(1f, fill = false).padding(vertical = 14.dp).padding(end = 12.dp),
                style = MaterialTheme.typography.bodyMedium,
            )
            data.visuals.actionLabel?.let { label ->
                TextButton(
                    onClick = data::performAction,
                    colors = ButtonDefaults.textButtonColors(contentColor = colors.inversePrimary),
                ) { Text(label, style = MaterialTheme.typography.labelLarge) }
            }
        }
    }
}
