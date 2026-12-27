package com.mediacompact.app

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarData
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.pow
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
    elastic: Boolean = true,
) {
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val spin = remember { Animatable(0f) }
    val pop = remember { Animatable(1f) }
    val pressBgAlpha by animateFloatAsState(
        if (pressed && enabled) 0.11f else 0f,
        tween(110),
        label = "iconPressBg",
    )
    val pressCorner by animateDpAsState(
        if (pressed && enabled) size * 0.28f else size / 2f,
        spring(dampingRatio = 0.72f, stiffness = 540f),
        label = "iconPressCorner",
    )

    Box(
        modifier
            .size(size)
            .elasticPress(enabled = enabled && elastic, maxScale = 1.13f, pull = 2.5.dp)
            .clip(SquircleShape(pressCorner))
            .background(tint.copy(alpha = pressBgAlpha))
            .clickable(
                enabled = enabled,
                interactionSource = interaction,
                indication = null,
                role = Role.Button,
                onClickLabel = description,
            ) {
                haptics.performHapticFeedback(HapticFeedbackType.ContextClick)
                scope.launch {
                    when (glyph) {
                        Glyph.Settings -> {
                            spin.snapTo(0f)
                            spin.animateTo(60f, spring(dampingRatio = 0.58f, stiffness = 460f))
                        }
                        Glyph.Rotate -> {
                            spin.snapTo(0f)
                            spin.animateTo(90f, spring(dampingRatio = 0.62f, stiffness = 480f))
                        }
                        Glyph.Refresh -> {
                            spin.snapTo(0f)
                            spin.animateTo(180f, spring(dampingRatio = 0.65f, stiffness = 420f))
                        }
                        Glyph.Heart, Glyph.HeartFilled -> {
                            pop.snapTo(0.56f)
                            pop.animateTo(1f, spring(dampingRatio = 0.34f, stiffness = 580f))
                        }
                        Glyph.Shuffle, Glyph.Invert -> {
                            pop.snapTo(0.72f)
                            launch {
                                spin.snapTo(-16f)
                                spin.animateTo(0f, spring(dampingRatio = 0.45f, stiffness = 560f))
                            }
                            pop.animateTo(1f, spring(dampingRatio = 0.44f, stiffness = 620f))
                        }
                        else -> {
                            pop.snapTo(0.76f)
                            pop.animateTo(1f, spring(dampingRatio = 0.45f, stiffness = 640f))
                        }
                    }
                }
                onClick()
            },
        contentAlignment = Alignment.Center,
    ) {
        Mark(
            glyph = glyph,
            color = if (enabled) tint else tint.copy(alpha = 0.38f),
            size = iconSize,
            description = description,
            modifier = Modifier.graphicsLayer {
                scaleX = pop.value
                scaleY = pop.value
                rotationZ = spin.value
            },
        )
    }
}

/**
 * Indeterminate loader: a continuous squircle that spins while breathing into a circle and back, a calmer
 * and more characterful stand-in for the spinning arc.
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

/** Tinted squircle/circular badge that carries a glyph, used in grouped rows and dialogs. */
@Composable
internal fun GlyphBadge(
    glyph: Glyph,
    tint: Color,
    modifier: Modifier = Modifier,
    size: Dp = 40.dp,
    iconSize: Dp = 21.dp,
) {
    Box(
        modifier
            .size(size)
            .clip(SquircleShape(size * 0.32f))
            .background(tint.copy(alpha = 0.14f)),
        contentAlignment = Alignment.Center,
    ) { Mark(glyph, tint, iconSize) }
}

/**
 * Large title that collapses into a pinned bar as content scrolls. The title glides and shrinks into place
 * instead of cross-fading, and any [below] content (tabs, chips) scrolls away underneath the pinned row.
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
        if (elevated) colors.surfaceContainer else colors.background, tween(240), label = "headerColor",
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
 * Interactive 2nd-order ODE physics segmented control ported from FlClash / prism_ui (`SegmentedControl`).
 * - Pressing or dragging the active thumb lifts it into a floating pill lens that follows the finger and
 *   stretches/squashes at constant area with its speed (`k=162, c=7.6`).
 * - Tapping another segment dims its label on touch-down and glides the thumb across on release (`k=240.25, c=26.35`).
 * - Dual-layer clipped rendering paints `onPrimary` text inside the moving pill and `onSurfaceVariant` outside it,
 *   so letters invert cleanly right across the thumb's curved boundary.
 */
@Composable
internal fun SegmentedTabs(
    labels: List<String>,
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (labels.isEmpty()) return
    val colors = MaterialTheme.colorScheme
    val haptics = LocalHapticFeedback.current
    val density = LocalDensity.current
    val currentSelected by rememberUpdatedState(selected.coerceIn(0, labels.lastIndex))
    val currentOnSelect by rememberUpdatedState(onSelect)

    val insetPx = with(density) { 4.dp.toPx() }
    val heightPx = with(density) { 44.dp.toPx() }
    val thumbHeightPx = heightPx - insetPx * 2f
    val liftXPx = with(density) { 6.dp.toPx() }
    val liftYPx = with(density) { 4.dp.toPx() }
    val reachPx = with(density) { 10.dp.toPx() }
    val liftDistancePx = with(density) { 30.dp.toPx() }

    var widthPx by remember { mutableFloatStateOf(0f) }
    val segWidthPx = if (widthPx > insetPx * 2f) (widthPx - insetPx * 2f) / labels.size else 1f
    fun centerOf(index: Int) = insetPx + (index + 0.5f) * segWidthPx
    fun indexAt(x: Float): Int = floor((x - insetPx) / segWidthPx).toInt().coerceIn(0, labels.lastIndex)

    var x by remember { mutableFloatStateOf(0f) }
    var vx by remember { mutableFloatStateOf(0f) }
    var lift by remember { mutableFloatStateOf(0f) }
    var vlift by remember { mutableFloatStateOf(0f) }
    var stretch by remember { mutableFloatStateOf(1f) }
    var vstretch by remember { mutableFloatStateOf(0f) }
    var initialized by remember { mutableStateOf(false) }

    var dragging by remember { mutableStateOf(false) }
    var fingerX by remember { mutableFloatStateOf(0f) }
    var pressedSegment by remember { mutableIntStateOf(-1) }
    var wakeCount by remember { mutableIntStateOf(0) }

    LaunchedEffect(widthPx, labels.size) {
        if (widthPx > 0f) {
            val target = centerOf(currentSelected)
            if (!initialized) {
                x = target
                fingerX = target
                initialized = true
            } else if (!dragging) {
                wakeCount++
            }
        }
    }

    LaunchedEffect(selected) {
        if (initialized && !dragging) wakeCount++
    }

    // 2nd-order ODE stepper modeled directly on prism_ui's _SegmentedControlState._advance
    LaunchedEffect(wakeCount, dragging, selected, widthPx) {
        if (!initialized || widthPx <= 0f) return@LaunchedEffect
        var lastNanos = 0L
        while (true) {
            var done = false
            withFrameNanos { nanos ->
                val dt = if (lastNanos == 0L) 0.016f else ((nanos - lastNanos) / 1_000_000_000f).coerceIn(0f, 0.05f)
                lastNanos = nanos
                val goal = if (dragging) fingerX else centerOf(currentSelected)
                val liftGoal = if (dragging || abs(goal - x) > liftDistancePx) 1f else 0f
                if (dt > 0f) {
                    val steps = ceil(dt / 0.004f).toInt().coerceAtLeast(1)
                    val h = dt / steps
                    val k = if (dragging) 500f else 240.25f
                    val c = if (dragging) 39f else 26.35f
                    repeat(steps) {
                        vx += (k * (goal - x) - c * vx) * h
                        x += vx * h
                        vlift += (600f * (liftGoal - lift) - 48f * vlift) * h
                        lift += vlift * h
                        val speedPts = abs(vx) / density.density.coerceAtLeast(1f)
                        val targetStretch = 1f + 1.25e-4f * speedPts
                        vstretch += (162f * (targetStretch - stretch) - 7.6f * vstretch) * h
                        stretch += vstretch * h
                    }
                }
                if (!dragging &&
                    abs(goal - x) < 0.2f &&
                    abs(vx) < 1f &&
                    abs(liftGoal - lift) < 0.004f &&
                    abs(vlift) < 0.02f &&
                    abs(stretch - 1f) < 0.004f &&
                    abs(vstretch) < 0.03f
                ) {
                    x = goal
                    lift = 0f
                    stretch = 1f
                    vx = 0f
                    vlift = 0f
                    vstretch = 0f
                    done = true
                }
            }
            if (done) break
        }
    }

    val clampedStretch = stretch.coerceIn(0.76f, 1.45f)
    val clampedLift = lift.coerceIn(0f, 1.15f)
    val lensW = (segWidthPx + 2f * liftXPx * clampedLift) * clampedStretch
    val lensH = (thumbHeightPx + 2f * liftYPx * clampedLift) / clampedStretch.toDouble().pow(1.05).toFloat()
    val lensRect = Rect(
        left = x - lensW / 2f,
        top = heightPx / 2f - lensH / 2f,
        right = x + lensW / 2f,
        bottom = heightPx / 2f + lensH / 2f,
    )

    BoxWithConstraints(
        modifier
            .fillMaxWidth()
            .height(44.dp)
            .selectableGroup()
            .pointerInput(labels.size, segWidthPx, widthPx) {
                if (widthPx <= 0f) return@pointerInput
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val hitIndex = indexAt(down.position.x)
                    val onThumb = abs(down.position.x - x) <= max(lensW / 2f, segWidthPx / 2f) && hitIndex == currentSelected
                    var grabbing = onThumb
                    var grabDelta = if (onThumb) down.position.x - x else 0f
                    var hovered = hitIndex
                    if (grabbing) {
                        dragging = true
                        fingerX = x
                        wakeCount++
                    } else {
                        pressedSegment = hitIndex
                    }
                    var cancelled = false
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id }
                        if (change == null || !change.pressed) break
                        val dx = change.position.x - down.position.x
                        val dy = change.position.y - down.position.y
                        if (!grabbing && abs(dy) > viewConfiguration.touchSlop * 1.4f && abs(dy) > abs(dx)) {
                            cancelled = true
                            pressedSegment = -1
                            break
                        }
                        if (!grabbing && abs(dx) > viewConfiguration.touchSlop) {
                            // Promote horizontal swipe anywhere on the bar into a live thumb drag!
                            grabbing = true
                            pressedSegment = -1
                            dragging = true
                            grabDelta = 0f
                        }
                        if (grabbing) {
                            change.consume()
                            val minC = centerOf(0) - reachPx
                            val maxC = centerOf(labels.lastIndex) + reachPx
                            fingerX = (change.position.x - grabDelta).coerceIn(minC, maxC)
                            wakeCount++
                            val nowIndex = indexAt(fingerX)
                            if (nowIndex != hovered) {
                                hovered = nowIndex
                                haptics.performHapticFeedback(HapticFeedbackType.SegmentFrequentTick)
                            }
                        }
                    }
                    pressedSegment = -1
                    if (grabbing) {
                        val chosen = if (cancelled) currentSelected else indexAt(fingerX)
                        dragging = false
                        wakeCount++
                        if (chosen != currentSelected) {
                            haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                            currentOnSelect(chosen)
                        }
                    } else if (!cancelled && hitIndex != currentSelected) {
                        haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                        currentOnSelect(hitIndex)
                    }
                }
            },
    ) {
        val currentWidth = constraints.maxWidth.toFloat()
        if (currentWidth != widthPx) widthPx = currentWidth

        // Track background
        Box(
            Modifier
                .fillMaxSize()
                .clip(CircleShape)
                .background(colors.surfaceContainerHigh),
        )

        val lensPath = remember { Path() }
        val updateLensPath: () -> Path = {
            lensPath.reset()
            val radius = lensRect.height / 2f
            lensPath.addRoundRect(RoundRect(lensRect, CornerRadius(radius, radius)))
            lensPath
        }

        // Layer 1: unselected labels clipped OUTSIDE the live thumb pill + semantic tap targets
        Row(
            Modifier
                .fillMaxSize()
                .padding(4.dp)
                .drawWithContent {
                    val shift = Offset(-4.dp.toPx(), -4.dp.toPx())
                    val localRect = lensRect.translate(shift)
                    val path = Path().apply {
                        addRoundRect(RoundRect(localRect, CornerRadius(localRect.height / 2f)))
                    }
                    clipPath(path, clipOp = ClipOp.Difference) {
                        this@drawWithContent.drawContent()
                    }
                },
        ) {
            labels.forEachIndexed { index, label ->
                val active = index == selected
                val dimAlpha by animateFloatAsState(
                    if (pressedSegment == index && !active) 0.28f else 1f,
                    spring(dampingRatio = 0.85f, stiffness = 420f),
                    label = "segDim",
                )
                Box(
                    Modifier
                        .weight(1f)
                        .fillMaxSize()
                        .semantics {
                            role = Role.Tab
                            this.selected = active
                            contentDescription = label
                            onClick {
                                if (!active) onSelect(index)
                                true
                            }
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        label,
                        color = colors.onSurfaceVariant.copy(alpha = dimAlpha),
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Medium),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        // Layer 2: Lifted physical pill thumb (solid primary, subtle rim & shadow when lifted)
        Canvas(Modifier.fillMaxSize()) {
            val radius = CornerRadius(lensRect.height / 2f, lensRect.height / 2f)
            if (clampedLift > 0.01f) {
                drawRoundRect(
                    Color.Black.copy(alpha = (if (colors.isLight) 0.14f else 0.32f) * clampedLift.coerceAtMost(1f)),
                    topLeft = lensRect.topLeft + Offset(0f, 3.5.dp.toPx() * clampedLift),
                    size = lensRect.size,
                    cornerRadius = radius,
                )
            } else if (colors.isLight) {
                drawRoundRect(
                    Color.Black.copy(alpha = 0.06f),
                    topLeft = lensRect.topLeft + Offset(0f, 1.dp.toPx()),
                    size = lensRect.size,
                    cornerRadius = radius,
                )
            }
            val fill = androidx.compose.ui.graphics.lerp(
                colors.primary,
                androidx.compose.ui.graphics.lerp(colors.primary, Color.White, if (colors.isLight) 0.08f else 0.15f),
                clampedLift.coerceIn(0f, 1f),
            )
            drawRoundRect(
                fill,
                topLeft = lensRect.topLeft,
                size = lensRect.size,
                cornerRadius = radius,
            )
            if (clampedLift > 0.02f) {
                drawRoundRect(
                    Color.White.copy(alpha = 0.22f * clampedLift.coerceIn(0f, 1f)),
                    topLeft = lensRect.topLeft,
                    size = lensRect.size,
                    cornerRadius = radius,
                    style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.dp.toPx()),
                )
            }
        }

        // Layer 3: Selected-weight labels clipped INSIDE the live thumb pill
        Row(
            Modifier
                .fillMaxSize()
                .padding(4.dp)
                .drawWithContent {
                    val shift = Offset(-4.dp.toPx(), -4.dp.toPx())
                    val localRect = lensRect.translate(shift)
                    val path = Path().apply {
                        addRoundRect(RoundRect(localRect, CornerRadius(localRect.height / 2f)))
                    }
                    clipPath(path) {
                        this@drawWithContent.drawContent()
                    }
                }
                .semantics { },
        ) {
            labels.forEach { label ->
                Box(Modifier.weight(1f).fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        label,
                        color = colors.onPrimary,
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        updateLensPath()
    }
}

@Composable
internal fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        modifier.padding(start = 10.dp, top = 22.dp, bottom = 8.dp).semantics { heading() },
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        style = MaterialTheme.typography.titleSmall,
    )
}

/**
 * Inset-grouped card container modeled on iOS 27 / FlClash (`AppCorner.listGroup = 26.dp` continuous corners),
 * with rows sharing one elevated surface rather than broken slab gaps.
 */
@Composable
internal fun SettingsGroup(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val colors = MaterialTheme.colorScheme
    Column(
        modifier
            .fillMaxWidth()
            .clip(SquircleShape(PrismCorner.ListGroup))
            .background(colors.groupContainer),
        verticalArrangement = Arrangement.spacedBy(0.dp),
        content = content,
    )
}

@Composable
internal fun SettingsGroupDivider(insetStart: Dp = 72.dp) {
    Box(
        Modifier
            .fillMaxWidth()
            .padding(start = insetStart, end = 16.dp)
            .height(0.7.dp)
            .background(MaterialTheme.colorScheme.hairlineDivider),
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
    showDivider: Boolean = false,
    subtitleContent: (@Composable () -> Unit)? = null,
    trailing: (@Composable RowScope.() -> Unit)? = null,
) {
    val colors = MaterialTheme.colorScheme
    val haptics = LocalHapticFeedback.current
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val interactive = onClick != null && enabled
    val rowScale by animateFloatAsState(
        if (pressed && interactive) 0.986f else 1f,
        spring(dampingRatio = 0.72f, stiffness = 620f),
        label = "settingsRowScale",
    )
    val badgePop by animateFloatAsState(
        if (pressed && interactive) 1.12f else 1f,
        spring(dampingRatio = 0.48f, stiffness = 600f),
        label = "settingsBadgePop",
    )
    val rowBg by animateColorAsState(
        if (pressed && interactive) colors.surfaceContainerHigh else colors.groupContainer,
        tween(120),
        label = "settingsRowBg",
    )

    Column(
        modifier
            .fillMaxWidth()
            .background(rowBg)
            .then(
                if (onClick != null) {
                    Modifier.clickable(
                        enabled = enabled,
                        interactionSource = interaction,
                        indication = null,
                        role = Role.Button,
                    ) {
                        haptics.performHapticFeedback(HapticFeedbackType.ContextClick)
                        onClick()
                    }
                } else {
                    Modifier
                },
            ),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 68.dp)
                .graphicsLayer {
                    scaleX = rowScale
                    scaleY = rowScale
                }
                .padding(horizontal = 16.dp, vertical = 11.dp)
                .alpha(if (enabled) 1f else 0.42f),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            GlyphBadge(
                glyph = glyph,
                tint = tint,
                modifier = Modifier.graphicsLayer {
                    scaleX = badgePop
                    scaleY = badgePop
                },
            )
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (subtitleContent != null) {
                    Box(Modifier.padding(top = 2.dp)) { subtitleContent() }
                } else if (subtitle != null) {
                    Text(
                        subtitle,
                        Modifier.padding(top = 2.dp),
                        color = colors.onSurfaceVariant,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
            if (trailing != null) {
                Spacer(Modifier.width(12.dp))
                trailing()
            }
        }
        if (showDivider) SettingsGroupDivider()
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
    val accent = if (destructive) colors.destructive else colors.primary
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.widthIn(max = 460.dp).elasticPress(maxScale = 1.016f, pull = 3.dp),
        icon = { GlyphBadge(glyph, accent, size = 56.dp, iconSize = 28.dp) },
        title = { Text(title, textAlign = TextAlign.Center, style = MaterialTheme.typography.headlineSmall) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(text, color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                extra?.invoke()
            }
        },
        confirmButton = {
            PrismButton(
                onClick = onConfirm,
                enabled = confirmEnabled,
                destructive = destructive,
            ) { Text(confirm) }
        },
        dismissButton = {
            PrismTonalButton(
                onClick = onDismiss,
                containerColor = colors.surfaceContainerHighest,
                contentColor = colors.onSurface,
            ) { Text("取消") }
        },
        shape = SquircleShape(PrismCorner.Alert),
        containerColor = colors.floatingContainer,
    )
}

/**
 * Floating status & determinate progress card for import, export, backup, restore, and batch maintenance.
 * Displays a smooth physics-interpolated horizontal capsule progress bar, item counter, current file name,
 * byte throughput counter, percentage, and optional safe cancellation button.
 */
@Composable
internal fun BusyPill(
    busy: String?,
    progress: Float?,
    transfer: TransferProgress? = null,
    onCancel: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val rememberedText = remember { arrayOf(busy.orEmpty()) }
    val rememberedTransfer = remember { arrayOf<TransferProgress?>(null) }
    if (busy != null) rememberedText[0] = busy
    if (transfer != null) rememberedTransfer[0] = transfer
    else if (busy != null && rememberedTransfer[0] != null) rememberedTransfer[0] = null

    val visible = busy != null || transfer != null
    val activeTransfer = transfer ?: rememberedTransfer[0]
    val lastText = rememberedText[0]

    AnimatedVisibility(
        visible = visible,
        modifier = modifier.padding(horizontal = 16.dp),
        enter = slideInVertically(spring(dampingRatio = 0.8f, stiffness = 420f)) { it * 2 } + fadeIn(tween(160)),
        exit = slideOutVertically(tween(220, easing = Motion.EmphasizedAccelerate)) { it * 2 } + fadeOut(tween(180)),
    ) {
        if (activeTransfer != null || progress != null) {
            val fraction = activeTransfer?.fraction ?: progress
            val animatedFraction by animateFloatAsState(
                targetValue = (fraction ?: 0f).coerceIn(0f, 1f),
                animationSpec = spring(dampingRatio = 0.94f, stiffness = 420f),
                label = "transferBarFraction",
            )
            val glyph = when (activeTransfer?.kind) {
                TransferKind.Import -> Glyph.Download
                TransferKind.Export -> Glyph.Export
                TransferKind.Backup -> Glyph.Lock
                TransferKind.Restore -> Glyph.Restore
                null -> Glyph.Storage
            }
            val title = activeTransfer?.title ?: lastText
            val cardShape = SquircleShape(22.dp)
            val infinite = rememberInfiniteTransition(label = "indeterminateSweep")
            val sweepPhase by infinite.animateFloat(
                initialValue = -0.35f,
                targetValue = 1.35f,
                animationSpec = infiniteRepeatable(tween(1150, easing = LinearEasing), RepeatMode.Restart),
                label = "sweepX",
            )

            Surface(
                modifier = Modifier
                    .widthIn(min = 296.dp, max = 420.dp)
                    .border(0.8.dp, colors.hairlineDivider, cardShape),
                shape = cardShape,
                color = colors.floatingContainer,
                contentColor = colors.onSurface,
                shadowElevation = 14.dp,
            ) {
                Column(
                    Modifier.padding(start = 16.dp, end = 14.dp, top = 13.dp, bottom = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(9.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        GlyphBadge(glyph, colors.primary, size = 32.dp, iconSize = 17.dp)
                        Spacer(Modifier.width(10.dp))
                        AnimatedContent(
                            targetState = title,
                            modifier = Modifier.weight(1f),
                            transitionSpec = {
                                (slideInVertically { it / 2 } + fadeIn(tween(140))) togetherWith
                                    (slideOutVertically { -it / 2 } + fadeOut(tween(100))) using SizeTransform(clip = false)
                            },
                            label = "transferTitle",
                        ) {
                            Text(
                                it,
                                style = MaterialTheme.typography.titleSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        if (fraction != null) {
                            val pct = (animatedFraction * 100f).toInt().coerceIn(0, 100)
                            Text(
                                "$pct%",
                                Modifier.padding(start = 8.dp),
                                color = colors.primary,
                                style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                            )
                        }
                        if (activeTransfer?.cancellable == true && onCancel != null) {
                            Spacer(Modifier.width(4.dp))
                            IconAction(
                                glyph = Glyph.Close,
                                description = "取消任务",
                                onClick = onCancel,
                                tint = colors.onSurfaceVariant,
                                size = 30.dp,
                                iconSize = 15.dp,
                            )
                        }
                    }

                    val trackColor = colors.surfaceContainerHighest
                    val barColor = colors.primary
                    val glowColor = androidx.compose.ui.graphics.lerp(colors.primary, Color.White, 0.28f)
                    Canvas(
                        Modifier
                            .fillMaxWidth()
                            .height(7.dp)
                            .semantics {
                                progressBarRangeInfo = if (fraction != null) {
                                    ProgressBarRangeInfo(animatedFraction, 0f..1f)
                                } else {
                                    ProgressBarRangeInfo.Indeterminate
                                }
                            },
                    ) {
                        val r = size.height / 2f
                        val corner = CornerRadius(r, r)
                        drawRoundRect(trackColor, cornerRadius = corner)
                        if (fraction != null) {
                            val fillW = (size.width * animatedFraction).coerceIn(if (animatedFraction > 0.003f) size.height else 0f, size.width)
                            if (fillW > 0.5f) {
                                drawRoundRect(
                                    brush = androidx.compose.ui.graphics.Brush.horizontalGradient(
                                        colors = listOf(barColor, glowColor),
                                        startX = 0f,
                                        endX = fillW,
                                    ),
                                    size = Size(fillW, size.height),
                                    cornerRadius = corner,
                                )
                            }
                        } else {
                            val segW = size.width * 0.36f
                            val startX = (sweepPhase * size.width - segW / 2f).coerceIn(0f, size.width)
                            val endX = (sweepPhase * size.width + segW / 2f).coerceIn(0f, size.width)
                            if (endX - startX > 2f) {
                                drawRoundRect(
                                    color = barColor,
                                    topLeft = Offset(startX, 0f),
                                    size = Size(endX - startX, size.height),
                                    cornerRadius = corner,
                                )
                            }
                        }
                    }

                    val fileName = activeTransfer?.fileName
                    val sizeLabel = activeTransfer?.sizeLabel
                    if (!fileName.isNullOrBlank() || !sizeLabel.isNullOrBlank()) {
                        Row(
                            Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                fileName.orEmpty(),
                                Modifier.weight(1f),
                                color = colors.onSurfaceVariant,
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (!sizeLabel.isNullOrBlank()) {
                                Spacer(Modifier.width(10.dp))
                                Text(
                                    sizeLabel,
                                    color = colors.onSurfaceVariant,
                                    style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }
            }
        } else {
            Surface(
                shape = CircleShape,
                color = colors.inverseSurface,
                contentColor = colors.inverseOnSurface,
                shadowElevation = 12.dp,
            ) {
                Row(
                    Modifier.padding(start = 12.dp, end = 20.dp, top = 10.dp, bottom = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.size(26.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(22.dp),
                            color = colors.inversePrimary,
                            strokeWidth = 3.dp,
                            trackColor = colors.inverseOnSurface.copy(alpha = 0.18f),
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    AnimatedContent(
                        targetState = lastText,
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
}

/** Floating squircle notification banner drawn in the app's floating surface language. */
@Composable
internal fun MessageSnackbar(data: SnackbarData) {
    val colors = MaterialTheme.colorScheme
    val shape = SquircleShape(20.dp)
    Surface(
        modifier = Modifier
            .padding(horizontal = 12.dp)
            .widthIn(max = 560.dp)
            .elasticPress(maxScale = 1.02f, pull = 2.dp)
            .border(0.8.dp, colors.inverseOnSurface.copy(alpha = 0.10f), shape),
        shape = shape,
        color = colors.inverseSurface,
        contentColor = colors.inverseOnSurface,
        shadowElevation = 8.dp,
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
                PrismTextButton(
                    onClick = data::performAction,
                    contentColor = colors.inversePrimary,
                ) { Text(label, style = MaterialTheme.typography.labelLarge) }
            }
        }
    }
}
