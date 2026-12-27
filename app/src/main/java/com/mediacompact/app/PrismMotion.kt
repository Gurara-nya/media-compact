package com.mediacompact.app

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sign
import kotlin.math.sin

/**
 * Shortest-side corner scale ported from FlClash / prism_ui (`AppCorner`), so small pills, mid-size
 * cards, inset-grouped settings runs, sheets and alerts each carry proportional curvature.
 */
internal object PrismCorner {
    val None = 0.dp
    val Xs = 4.dp
    val Sm = 8.dp
    val Md = 16.dp
    val Lg = 20.dp
    val Xl = 24.dp
    val ListGroup = 26.dp
    val Xxl = 28.dp
    val Alert = 34.dp
    val Full = 1000.dp

    fun fit(shortestSide: Dp): Dp = when {
        shortestSide / 3f >= Xxl -> Xxl
        shortestSide / 3f >= Xl -> Xl
        shortestSide / 3f >= Lg -> Lg
        shortestSide / 3f >= Md -> Md
        shortestSide / 3f >= Sm -> Sm
        shortestSide / 3f >= Xs -> Xs
        else -> None
    }
}

/**
 * Continuous superellipse corner shape (squircle). Each corner joins the straight edge with smooth
 * curvature continuity and exact C² symmetry across the 45° diagonal, morphing seamlessly into a true
 * circular capsule when the corner radius reaches half of the shortest side.
 */
@Immutable
internal class SquircleShape(
    topStart: CornerSize,
    topEnd: CornerSize,
    bottomEnd: CornerSize,
    bottomStart: CornerSize,
) : CornerBasedShape(
    topStart = topStart,
    topEnd = topEnd,
    bottomEnd = bottomEnd,
    bottomStart = bottomStart,
) {
    constructor(
        topStart: Dp = 0.dp,
        topEnd: Dp = 0.dp,
        bottomEnd: Dp = 0.dp,
        bottomStart: Dp = 0.dp,
    ) : this(
        topStart = CornerSize(topStart),
        topEnd = CornerSize(topEnd),
        bottomEnd = CornerSize(bottomEnd),
        bottomStart = CornerSize(bottomStart),
    )

    constructor(radius: Dp) : this(radius, radius, radius, radius)

    override fun createOutline(
        size: Size,
        topStart: Float,
        topEnd: Float,
        bottomEnd: Float,
        bottomStart: Float,
        layoutDirection: LayoutDirection,
    ): Outline {
        if (size.width <= 0f || size.height <= 0f) return Outline.Rectangle(Rect(Offset.Zero, size))
        val half = min(size.width, size.height) / 2f
        val rtl = layoutDirection == LayoutDirection.Rtl
        val tl = (if (rtl) topEnd else topStart).coerceIn(0f, half)
        val tr = (if (rtl) topStart else topEnd).coerceIn(0f, half)
        val br = (if (rtl) bottomStart else bottomEnd).coerceIn(0f, half)
        val bl = (if (rtl) bottomEnd else bottomStart).coerceIn(0f, half)
        if (tl == 0f && tr == 0f && br == 0f && bl == 0f) {
            return Outline.Rectangle(Rect(Offset.Zero, size))
        }
        // True capsules and circles need no superellipse extension and benefit from analytic round-rect clipping.
        val uniform = tl == tr && tr == br && br == bl
        if (uniform && tl >= half * 0.97f) {
            return Outline.Rounded(RoundRect(0f, 0f, size.width, size.height, CornerRadius(half, half)))
        }
        val path = Path().apply { addSquircleRect(Rect(Offset.Zero, size), tl, tr, br, bl) }
        return Outline.Generic(path)
    }

    override fun copy(
        topStart: CornerSize,
        topEnd: CornerSize,
        bottomEnd: CornerSize,
        bottomStart: CornerSize,
    ): SquircleShape = SquircleShape(
        topStart = topStart,
        topEnd = topEnd,
        bottomEnd = bottomEnd,
        bottomStart = bottomStart,
    )

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is SquircleShape) return false
        return topStart == other.topStart &&
            topEnd == other.topEnd &&
            bottomEnd == other.bottomEnd &&
            bottomStart == other.bottomStart
    }

    override fun hashCode(): Int {
        var result = topStart.hashCode()
        result = 31 * result + topEnd.hashCode()
        result = 31 * result + bottomEnd.hashCode()
        result = 31 * result + bottomStart.hashCode()
        return result
    }
}

/** Appends a continuous-corner superellipse rectangle to this [Path]. */
internal fun Path.addSquircleRect(
    rect: Rect,
    topLeft: Float,
    topRight: Float = topLeft,
    bottomRight: Float = topLeft,
    bottomLeft: Float = topLeft,
) {
    val w = rect.width
    val h = rect.height
    if (w <= 0f || h <= 0f) return
    val half = min(w, h) / 2f
    val l = rect.left
    val t = rect.top
    val r = rect.right
    val b = rect.bottom

    data class CornerGeom(val p: Float, val m: Float, val l1: Float, val l2: Float)

    fun geom(radius: Float, maxReachX: Float, maxReachY: Float): CornerGeom {
        val rad = radius.coerceIn(0f, half)
        if (rad <= 0.5f) return CornerGeom(0f, 0f, 0f, 0f)
        val limit = min(maxReachX, maxReachY)
        val s = ((limit / rad - 1f) / 0.38f).coerceIn(0f, 1f)
        val p = rad * lerpFloat(1f, 1.38f, s)
        val m = rad * lerpFloat(0.2928932f, 0.268f, s)
        val l1 = rad * lerpFloat(0.2652165f, 0.62f, s)
        val l2 = if (s <= 0.001f) rad * 0.1875364f else lerpFloat(rad * 0.1875364f, (p - l1) / 4f, s)
        return CornerGeom(p, m, l1, l2)
    }

    val tl = geom(topLeft, w - topRight.coerceIn(0f, half), h - bottomLeft.coerceIn(0f, half))
    val tr = geom(topRight, w - tl.p, h - bottomRight.coerceIn(0f, half))
    val br = geom(bottomRight, w - bottomLeft.coerceIn(0f, half), h - tr.p)
    val bl = geom(bottomLeft, w - br.p, h - tl.p)

    moveTo(l + tl.p, t)
    lineTo(r - tr.p, t)
    if (tr.p > 0f) {
        cubicTo(r - tr.p + tr.l1, t, r - tr.m - tr.l2, t + tr.m - tr.l2, r - tr.m, t + tr.m)
        cubicTo(r - tr.m + tr.l2, t + tr.m + tr.l2, r, t + tr.p - tr.l1, r, t + tr.p)
    }
    lineTo(r, b - br.p)
    if (br.p > 0f) {
        cubicTo(r, b - br.p + br.l1, r - br.m + br.l2, b - br.m - br.l2, r - br.m, b - br.m)
        cubicTo(r - br.m - br.l2, b - br.m + br.l2, r - br.p + br.l1, b, r - br.p, b)
    }
    lineTo(l + bl.p, b)
    if (bl.p > 0f) {
        cubicTo(l + bl.p - bl.l1, b, l + bl.m + bl.l2, b - bl.m + bl.l2, l + bl.m, b - bl.m)
        cubicTo(l + bl.m - bl.l2, b - bl.m - bl.l2, l, b - bl.p + bl.l1, l, b - bl.p)
    }
    lineTo(l, t + tl.p)
    if (tl.p > 0f) {
        cubicTo(l, t + tl.p - tl.l1, l + tl.m - tl.l2, t + tl.m + tl.l2, l + tl.m, t + tl.m)
        cubicTo(l + tl.m + tl.l2, t + tl.m - tl.l2, l + tl.p - tl.l1, t, l + tl.p, t)
    }
    close()
}

/** UIKit / prism_ui rubber-band curve: approaches [limit] smoothly as [overshoot] grows. */
internal fun rubberBand(overshoot: Float, limit: Float, coefficient: Float = 0.55f): Float {
    if (limit <= 0f || overshoot == 0f) return 0f
    val distance = abs(overshoot)
    return limit * (1f - 1f / (distance * coefficient / limit + 1f)) * overshoot.sign
}

/** Impulse curve peaking at 1 when `time == peak`, ported from prism_ui's `riseAndFall`. */
internal fun riseAndFall(time: Float, peak: Float, sharpness: Float): Float {
    if (time <= 0f || peak <= 0f) return 0f
    val x = time / peak
    return (x.toDouble().pow(sharpness.toDouble()) * exp((sharpness * (1f - x)).toDouble())).toFloat()
}

/**
 * Gooey metaball union of two horizontally adjacent pills [first] and [second] when their gap is within
 * [blend], matching FlClash's `GooSurface` search-bar-to-cancel-button liquid neck.
 */
internal fun gooPairPath(first: Rect, second: Rect, blend: Float): Path {
    val firstPath = Path().apply { addSquircleRect(first, min(first.width, first.height) / 2f) }
    if (second.isEmpty) return firstPath
    val secondPath = Path().apply { addSquircleRect(second, min(second.width, second.height) / 2f) }
    val union = Path.combine(PathOperation.Union, firstPath, secondPath)
    if (blend <= 0.5f) return union
    val left = if (first.center.x <= second.center.x) first else second
    val right = if (first.center.x <= second.center.x) second else first
    val gap = right.left - left.right
    if (gap >= blend || gap < -min(left.width, right.width) * 0.45f) return union
    val t = (1f - gap.coerceAtLeast(0f) / blend).coerceIn(0f, 1f)
    val cy = (left.center.y + right.center.y) / 2f
    val r1 = left.height / 2f
    val r2 = right.height / 2f
    val anchorLeft = left.right - r1 * 0.42f
    val anchorRight = right.left + r2 * 0.42f
    if (anchorRight <= anchorLeft) return union
    val midX = (left.right + right.left) / 2f
    val outerHalf = min(r1, r2) * (0.72f + 0.2f * t)
    val waistHalf = min(r1, r2) * (0.28f + 0.42f * t * t)
    val neck = Path().apply {
        moveTo(anchorLeft, cy - outerHalf)
        quadraticTo(midX, cy - waistHalf, anchorRight, cy - outerHalf)
        lineTo(anchorRight, cy + outerHalf)
        quadraticTo(midX, cy + waistHalf, anchorLeft, cy + outerHalf)
        close()
    }
    return Path.combine(PathOperation.Union, union, neck)
}

/**
 * Tactile elastic swell + directional pull ported from FlClash's `ElasticPress`. Observes pointer events
 * without consuming them, so inner buttons, ripples and accessibility semantics keep working unchanged.
 * Even a brief tap finishes its swell peak before springing back.
 */
internal fun Modifier.elasticPress(
    enabled: Boolean = true,
    maxScale: Float = 1.07f,
    pull: Dp = 3.dp,
): Modifier = composed {
    if (!enabled) return@composed this
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val pullPx = with(density) { pull.toPx() }
    val swell = remember { Animatable(0f) }
    var dragOffset by remember { mutableStateOf(Offset.Zero) }
    var boxSize by remember { mutableStateOf(IntSize.Zero) }

    this
        .onSizeChanged { boxSize = it }
        .pointerInput(enabled, pullPx) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                val startTime = down.uptimeMillis
                dragOffset = Offset.Zero
                scope.launch {
                    swell.animateTo(1f, spring(dampingRatio = 0.62f, stiffness = 460f))
                }
                var lastUptime = startTime
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    val change = event.changes.firstOrNull { it.id == down.id }
                    if (change == null || !change.pressed) {
                        lastUptime = change?.uptimeMillis ?: lastUptime
                        break
                    }
                    lastUptime = change.uptimeMillis
                    val delta = change.position - down.position
                    dragOffset = Offset(
                        rubberBand(delta.x, pullPx),
                        rubberBand(delta.y, pullPx),
                    )
                }
                val heldMs = lastUptime - startTime
                scope.launch {
                    // Finish a quick tap's swell so fast taps still feel buoyant rather than clipped.
                    if (heldMs < 110L && swell.value < 0.68f) {
                        swell.animateTo(0.75f, tween(65, easing = Motion.EmphasizedDecelerate))
                    }
                    dragOffset = Offset.Zero
                    swell.animateTo(0f, Motion.elastic())
                }
            }
        }
        .graphicsLayer {
            val s = 1f + (maxScale - 1f) * swell.value
            scaleX = s
            scaleY = s
            translationX = dragOffset.x * swell.value.coerceIn(0f, 1f)
            translationY = dragOffset.y * swell.value.coerceIn(0f, 1f)
        }
}

/**
 * Custom switch ported from prism_ui (`Switch`): solid off-track without harsh outlines, mid-travel oval
 * thumb stretch (`sin(pi * progress)`), lifted enlarged thumb on press or tap-across, and direct
 * horizontal drag across the track.
 */
@Composable
internal fun PrismSwitch(
    checked: Boolean,
    onCheckedChange: ((Boolean) -> Unit)?,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val colors = MaterialTheme.colorScheme
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val active = enabled && onCheckedChange != null
    val progress = remember { Animatable(if (checked) 1f else 0f) }
    val press = remember { Animatable(0f) }
    var dragging by remember { mutableStateOf(false) }
    val currentChecked by rememberUpdatedState(checked)
    val currentCallback by rememberUpdatedState(onCheckedChange)

    LaunchedEffect(checked) {
        if (!dragging) {
            val across = abs(progress.value - (if (checked) 1f else 0f)) > 0.45f
            if (across && active) {
                launch {
                    press.animateTo(1f, tween(95, easing = Motion.EmphasizedDecelerate))
                    delay(120)
                    if (!dragging) press.animateTo(0f, tween(160, easing = Motion.Standard))
                }
            }
            progress.animateTo(
                if (checked) 1f else 0f,
                spring(dampingRatio = 0.68f, stiffness = 460f),
            )
        }
    }

    val travelPx = with(density) { 20.dp.toPx() }
    Box(
        modifier
            .size(width = 56.dp, height = 40.dp)
            .semantics {
                role = Role.Switch
                toggleableState = if (checked) ToggleableState.On else ToggleableState.Off
            }
            .then(
                if (!active) {
                    Modifier
                } else {
                    Modifier
                        .pointerInput(Unit) {
                            detectTapGestures(
                                onPress = {
                                    scope.launch { press.animateTo(1f, tween(110)) }
                                    val released = tryAwaitRelease()
                                    if (!released && !dragging) {
                                        scope.launch { press.animateTo(0f, tween(150)) }
                                    }
                                },
                                onTap = {
                                    val next = !currentChecked
                                    haptics.performHapticFeedback(if (next) HapticFeedbackType.ToggleOn else HapticFeedbackType.ToggleOff)
                                    currentCallback?.invoke(next)
                                    scope.launch {
                                        delay(140)
                                        if (!dragging) press.animateTo(0f, tween(160))
                                    }
                                },
                            )
                        }
                        .pointerInput(travelPx) {
                            detectHorizontalDragGestures(
                                onDragStart = {
                                    dragging = true
                                    scope.launch { press.animateTo(1f, tween(100)) }
                                },
                                onHorizontalDrag = { change, dragAmount ->
                                    change.consume()
                                    scope.launch {
                                        progress.snapTo((progress.value + dragAmount / travelPx).coerceIn(0f, 1f))
                                    }
                                },
                                onDragEnd = {
                                    dragging = false
                                    val next = progress.value >= 0.5f
                                    scope.launch { press.animateTo(0f, tween(160)) }
                                    if (next != currentChecked) {
                                        haptics.performHapticFeedback(if (next) HapticFeedbackType.ToggleOn else HapticFeedbackType.ToggleOff)
                                        currentCallback?.invoke(next)
                                    } else {
                                        scope.launch {
                                            progress.animateTo(
                                                if (currentChecked) 1f else 0f,
                                                spring(dampingRatio = 0.7f, stiffness = 480f),
                                            )
                                        }
                                    }
                                },
                                onDragCancel = {
                                    dragging = false
                                    scope.launch {
                                        press.animateTo(0f, tween(150))
                                        progress.animateTo(if (currentChecked) 1f else 0f, Motion.smooth())
                                    }
                                },
                            )
                        }
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(width = 52.dp, height = 32.dp)) {
            val t = progress.value.coerceIn(0f, 1f)
            val lift = press.value.coerceIn(0f, 1f)
            val trackColor = if (active) {
                androidx.compose.ui.graphics.lerp(colors.surfaceContainerHighest, colors.primary, t)
            } else {
                androidx.compose.ui.graphics.lerp(
                    colors.surfaceContainerHighest.copy(alpha = 0.38f),
                    colors.primary.copy(alpha = 0.38f),
                    t,
                )
            }
            drawRoundRect(trackColor, cornerRadius = CornerRadius(size.height / 2f))

            val stretch = sin(PI.toFloat() * t)
            val restW = lerpFloat(24.dp.toPx(), 32.dp.toPx(), stretch)
            val restH = lerpFloat(24.dp.toPx(), 21.dp.toPx(), stretch)
            val heldW = 31.dp.toPx() + 5.dp.toPx() * stretch
            val heldH = 27.dp.toPx() - 1.5.dp.toPx() * stretch
            val thumbW = lerpFloat(restW, heldW, lift)
            val thumbH = lerpFloat(restH, heldH, lift)

            val minCenter = size.height / 2f
            val maxCenter = size.width - size.height / 2f
            val cx = lerpFloat(minCenter, maxCenter, progress.value.coerceIn(-0.06f, 1.06f))
            val cy = size.height / 2f

            if (lift > 0.02f) {
                drawRoundRect(
                    Color.Black.copy(alpha = 0.18f * lift),
                    topLeft = Offset(cx - thumbW / 2f, cy - thumbH / 2f + 1.8.dp.toPx()),
                    size = Size(thumbW, thumbH),
                    cornerRadius = CornerRadius(thumbH / 2f),
                )
            }
            val baseThumb = if (active) {
                androidx.compose.ui.graphics.lerp(
                    if (colors.isLight) Color.White else colors.onSurfaceVariant,
                    colors.onPrimary,
                    t,
                )
            } else {
                colors.onSurface.copy(alpha = 0.38f)
            }
            val thumbColor = androidx.compose.ui.graphics.lerp(baseThumb, Color.White, lift * 0.65f)
            drawRoundRect(
                thumbColor,
                topLeft = Offset(cx - thumbW / 2f, cy - thumbH / 2f),
                size = Size(thumbW, thumbH),
                cornerRadius = CornerRadius(thumbH / 2f),
            )
        }
    }
}

internal sealed interface PopupEntry {
    data class Item(
        val label: String,
        val glyph: Glyph? = null,
        val subtitle: String? = null,
        val selected: Boolean = false,
        val destructive: Boolean = false,
        val enabled: Boolean = true,
        val trailingText: String? = null,
        val onClick: () -> Unit,
    ) : PopupEntry

    data object Divider : PopupEntry
    data class Header(val title: String) : PopupEntry
}

/**
 * Anchored platter popup menu ported from FlClash / prism_ui (`AnchoredPopupRoute`).
 * Grows out of its anchor on a spring platter (`k=400, zeta=0.754`) while its corners square off from a
 * capsule into a continuous squircle, supports finger-glide selection across items, and animates closed
 * back toward its anchor instead of vanishing abruptly.
 */
@Composable
internal fun AnchoredPopupMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    entries: List<PopupEntry>,
    modifier: Modifier = Modifier,
    darkThemeOverride: Boolean? = null,
) {
    val progress = remember { Animatable(0f) }
    var mounted by remember { mutableStateOf(expanded) }
    var closing by remember { mutableStateOf(false) }
    var originX by remember { mutableFloatStateOf(1f) }
    var originY by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(expanded) {
        if (expanded) {
            closing = false
            mounted = true
            progress.animateTo(1f, Motion.platter())
        } else if (mounted) {
            closing = true
            progress.animateTo(0f, tween(185, easing = Motion.EmphasizedAccelerate))
            mounted = false
            closing = false
        }
    }

    if (!mounted && !expanded) return

    val density = LocalDensity.current
    val marginPx = with(density) { 12.dp.toPx().roundToInt() }
    val overlapPx = with(density) { 6.dp.toPx().roundToInt() }
    val positionProvider = remember(marginPx, overlapPx) {
        object : PopupPositionProvider {
            override fun calculatePosition(
                anchorBounds: IntRect,
                windowSize: IntSize,
                layoutDirection: LayoutDirection,
                popupContentSize: IntSize,
            ): IntOffset {
                val alignEnd = anchorBounds.center.x > windowSize.width / 2
                val rawX = if (alignEnd) {
                    anchorBounds.right - popupContentSize.width
                } else {
                    anchorBounds.left
                }
                val x = rawX.coerceIn(marginPx, (windowSize.width - popupContentSize.width - marginPx).coerceAtLeast(marginPx))
                val belowY = anchorBounds.bottom + overlapPx
                val aboveY = anchorBounds.top - popupContentSize.height - overlapPx
                val fitsBelow = belowY + popupContentSize.height <= windowSize.height - marginPx
                val y = if (fitsBelow || aboveY < marginPx) {
                    belowY.coerceAtMost((windowSize.height - popupContentSize.height - marginPx).coerceAtLeast(marginPx))
                } else {
                    aboveY
                }
                originX = if (popupContentSize.width > 0) {
                    ((anchorBounds.center.x - x).toFloat() / popupContentSize.width).coerceIn(0.08f, 0.92f)
                } else 0.85f
                originY = if (popupContentSize.height > 0) {
                    ((anchorBounds.center.y - y).toFloat() / popupContentSize.height).coerceIn(0f, 1f)
                } else 0f
                return IntOffset(x, y)
            }
        }
    }

    val baseColors = MaterialTheme.colorScheme
    val darkSurface = darkThemeOverride ?: !baseColors.isLight
    val cardColor = if (darkThemeOverride == true) Color(0xF51E2331) else baseColors.floatingContainer
    val textColor = if (darkThemeOverride == true) Color(0xFFF4F6FF) else baseColors.onSurface
    val subtleColor = if (darkThemeOverride == true) Color(0xFFAAB1C7) else baseColors.onSurfaceVariant
    val accentColor = if (darkThemeOverride == true) Color(0xFFB5C3FF) else baseColors.primary
    val dangerColor = if (darkThemeOverride == true) Color(0xFFFF5A67) else baseColors.destructive
    val dividerColor = if (darkSurface) Color.White.copy(alpha = 0.12f) else Color.Black.copy(alpha = 0.09f)
    val rimColor = if (darkSurface) Color.White.copy(alpha = 0.13f) else Color.Black.copy(alpha = 0.06f)

    val haptics = LocalHapticFeedback.current
    var hoveredIndex by remember { mutableIntStateOf(-1) }
    val rowBounds = remember { HashMap<Int, Rect>() }
    var cardWindowOffset by remember { mutableStateOf(Offset.Zero) }

    Popup(
        popupPositionProvider = positionProvider,
        onDismissRequest = onDismissRequest,
        properties = PopupProperties(focusable = expanded && !closing),
    ) {
        val p = progress.value
        val cornerDp = lerpFloat(34f, 22f, ((p - 0.15f) / 0.85f).coerceIn(0f, 1f)).dp
        val shape = SquircleShape(cornerDp)
        val dipPx = with(density) { (if (closing) 0f else riseAndFall(p * 0.35f, 0.098f, 3.1f) * 9f).dp.toPx() }
        Box(
            modifier
                .padding(8.dp)
                .graphicsLayer {
                    val scale = if (closing) {
                        lerpFloat(0.80f, 1f, p.coerceIn(0f, 1f))
                    } else {
                        lerpFloat(0.42f, 1f, p)
                    }
                    scaleX = scale
                    scaleY = scale
                    transformOrigin = TransformOrigin(originX, originY)
                    translationY = if (originY < 0.5f) dipPx else -dipPx
                    alpha = (p * 1.45f).coerceIn(0f, 1f)
                }
                .elasticPress(enabled = !closing, maxScale = 1.022f, pull = 3.dp)
                .shadow(if (darkSurface) 20.dp else 14.dp, shape, ambientColor = Color.Black.copy(alpha = 0.3f))
                .clip(shape)
                .background(cardColor)
                .border(0.8.dp, rimColor, shape)
                .onGloballyPositioned { cardWindowOffset = it.boundsInWindow().topLeft }
                .pointerInput(entries) {
                    // Allows pressing and gliding down the menu rows, triggering haptic ticks as rows highlight.
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        var slid = false
                        var startPos = down.position
                        fun hitAt(local: Offset): Int {
                            val inWindow = cardWindowOffset + local
                            return rowBounds.entries.firstOrNull { (_, rect) -> rect.contains(inWindow) }?.key ?: -1
                        }
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) {
                                if (slid && hoveredIndex >= 0) {
                                    val entry = entries.getOrNull(hoveredIndex) as? PopupEntry.Item
                                    if (entry != null && entry.enabled) {
                                        onDismissRequest()
                                        entry.onClick()
                                    }
                                }
                                hoveredIndex = -1
                                break
                            }
                            if ((change.position - startPos).getDistance() > viewConfiguration.touchSlop) {
                                slid = true
                            }
                            if (slid) {
                                val next = hitAt(change.position)
                                if (next != hoveredIndex) {
                                    hoveredIndex = next
                                    if (next >= 0 && (entries.getOrNull(next) as? PopupEntry.Item)?.enabled == true) {
                                        haptics.performHapticFeedback(HapticFeedbackType.SegmentFrequentTick)
                                    }
                                }
                            }
                        }
                    }
                },
        ) {
            Column(
                Modifier
                    .width(IntrinsicSize.Max)
                    .widthIn(min = 192.dp, max = 296.dp)
                    .heightIn(max = 520.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(vertical = 6.dp),
            ) {
                entries.forEachIndexed { index, entry ->
                    when (entry) {
                        PopupEntry.Divider -> HorizontalDivider(
                            Modifier.padding(vertical = 5.dp, horizontal = 12.dp),
                            thickness = 0.7.dp,
                            color = dividerColor,
                        )
                        is PopupEntry.Header -> Text(
                            entry.title,
                            Modifier.padding(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 4.dp),
                            color = subtleColor,
                            style = MaterialTheme.typography.labelMedium,
                        )
                        is PopupEntry.Item -> {
                            val highlighted = hoveredIndex == index && entry.enabled
                            val fg = when {
                                !entry.enabled -> subtleColor.copy(alpha = 0.42f)
                                entry.destructive -> dangerColor
                                entry.selected -> accentColor
                                else -> textColor
                            }
                            val iconTint = when {
                                !entry.enabled -> subtleColor.copy(alpha = 0.38f)
                                entry.destructive -> dangerColor
                                entry.selected -> accentColor
                                else -> subtleColor
                            }
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 6.dp, vertical = 1.dp)
                                    .clip(SquircleShape(14.dp))
                                    .background(
                                        when {
                                            highlighted -> textColor.copy(alpha = 0.10f)
                                            entry.selected -> accentColor.copy(alpha = 0.11f)
                                            else -> Color.Transparent
                                        },
                                    )
                                    .onGloballyPositioned { rowBounds[index] = it.boundsInWindow() }
                                    .clickable(enabled = entry.enabled, role = Role.Button) {
                                        haptics.performHapticFeedback(HapticFeedbackType.ContextClick)
                                        onDismissRequest()
                                        entry.onClick()
                                    }
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                if (entry.glyph != null) {
                                    Mark(entry.glyph, iconTint, 19.dp)
                                    Spacer(Modifier.width(12.dp))
                                }
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        entry.label,
                                        color = fg,
                                        style = MaterialTheme.typography.bodyMedium.copy(
                                            fontWeight = if (entry.selected) FontWeight.SemiBold else FontWeight.Medium,
                                        ),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    if (entry.subtitle != null) {
                                        Text(
                                            entry.subtitle,
                                            color = subtleColor,
                                            style = MaterialTheme.typography.labelSmall,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                                if (entry.trailingText != null) {
                                    Spacer(Modifier.width(10.dp))
                                    Text(
                                        entry.trailingText,
                                        color = subtleColor,
                                        style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                                    )
                                }
                                if (entry.selected) {
                                    Spacer(Modifier.width(10.dp))
                                    Mark(Glyph.Check, accentColor, 18.dp)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private val ScrubRates = floatArrayOf(1f, 0.5f, 0.25f, 0.125f)

/**
 * Interactive floating scrollbar ported from FlClash / prism_ui (`FloatingScrollbar`), adapted for
 * Compose's [LazyGridState]. Appears when scrolling, thickens when grabbed, supports sideways
 * variable-rate precision scrubbing (`1× -> 0.5× -> 0.25× -> 0.125×`), and shows a floating hint pill.
 */
@Composable
internal fun BoxScope.FloatingGridScrollbar(
    state: LazyGridState,
    totalItems: Int,
    columns: Int,
    topPadding: Dp = 8.dp,
    bottomPadding: Dp = 96.dp,
    hintForIndex: ((Int) -> String?)? = null,
) {
    if (totalItems <= columns * 4) return
    val colors = MaterialTheme.colorScheme
    val density = LocalDensity.current
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()

    var visible by remember { mutableStateOf(false) }
    var scrubbing by remember { mutableStateOf(false) }
    var scrubRate by remember { mutableFloatStateOf(1f) }
    var scrubFraction by remember { mutableFloatStateOf(0f) }
    var trackHeightPx by remember { mutableFloatStateOf(1f) }

    val scrolling = state.isScrollInProgress
    LaunchedEffect(scrolling, scrubbing) {
        if (scrolling || scrubbing) {
            visible = true
        } else if (visible) {
            delay(1_200)
            if (!state.isScrollInProgress && !scrubbing) visible = false
        }
    }

    val liveFraction by remember(state, totalItems, columns) {
        derivedStateOf {
            val info = state.layoutInfo
            val visibleList = info.visibleItemsInfo
            if (visibleList.isEmpty() || totalItems <= 1) return@derivedStateOf 0f
            val totalRows = ((totalItems + columns - 1) / columns).coerceAtLeast(1)
            val first = visibleList.first()
            val rowHeight = first.size.height.coerceAtLeast(1)
            val currentRow = first.index / columns.coerceAtLeast(1)
            val subRow = (state.firstVisibleItemScrollOffset.toFloat() / rowHeight).coerceIn(0f, 1f)
            val visibleRows = (info.viewportSize.height.toFloat() / rowHeight).coerceAtLeast(1f)
            val maxRow = (totalRows - visibleRows).coerceAtLeast(1f)
            ((currentRow + subRow) / maxRow).coerceIn(0f, 1f)
        }
    }

    val thumbShare by remember(state, totalItems, columns) {
        derivedStateOf {
            val info = state.layoutInfo
            val first = info.visibleItemsInfo.firstOrNull() ?: return@derivedStateOf 0.12f
            val totalRows = ((totalItems + columns - 1) / columns).coerceAtLeast(1)
            val visibleRows = info.viewportSize.height.toFloat() / first.size.height.coerceAtLeast(1)
            (visibleRows / totalRows).coerceIn(0.06f, 0.45f)
        }
    }

    val fraction = if (scrubbing) scrubFraction else liveFraction
    val alpha by animateFloatAsState(if (visible || scrubbing) 1f else 0f, tween(220), label = "gridScrollAlpha")
    val thickness by animateDpAsState(
        if (scrubbing) 10.dp else 5.5.dp,
        spring(dampingRatio = 0.78f, stiffness = 650f),
        label = "gridScrollWidth",
    )
    val thumbColor by animateColorAsState(
        if (scrubbing) colors.primary else colors.onSurface.copy(alpha = if (colors.isLight) 0.30f else 0.40f),
        tween(150),
        label = "gridScrollColor",
    )

    val minThumbPx = with(density) { 46.dp.toPx() }
    val bandWidthPx = with(density) { 48.dp.toPx() }
    val thumbLengthPx = max(minThumbPx, trackHeightPx * thumbShare).coerceAtMost(trackHeightPx)
    val travelPx = (trackHeightPx - thumbLengthPx).coerceAtLeast(1f)
    val thumbTopPx = fraction * travelPx
    val targetIndex = (fraction * (totalItems - 1).coerceAtLeast(0)).roundToInt().coerceIn(0, (totalItems - 1).coerceAtLeast(0))

    // Haptic tick when scrubbing crosses major item milestones
    LaunchedEffect(scrubbing) {
        if (!scrubbing) return@LaunchedEffect
        var lastBucket = -1
        snapshotFlow { (scrubFraction * 24).roundToInt() }.distinctUntilChanged().collect { bucket ->
            if (lastBucket != -1) haptics.performHapticFeedback(HapticFeedbackType.SegmentFrequentTick)
            lastBucket = bucket
        }
    }

    Box(
        Modifier
            .align(Alignment.CenterEnd)
            .fillMaxHeight()
            .padding(top = topPadding, bottom = bottomPadding, end = 2.dp)
            .width(32.dp)
            .onSizeChanged { trackHeightPx = it.height.toFloat().coerceAtLeast(1f) }
            .pointerInput(totalItems, columns, visible) {
                if (totalItems <= columns * 4) return@pointerInput
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val activeAlpha = visible || scrubbing
                    if (!activeAlpha) return@awaitEachGesture
                    val hitTop = thumbTopPx - 20.dp.toPx()
                    val hitBottom = thumbTopPx + thumbLengthPx + 20.dp.toPx()
                    if (down.position.y !in hitTop..hitBottom) return@awaitEachGesture
                    down.consume()
                    scrubbing = true
                    scrubFraction = liveFraction
                    scrubRate = 1f
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    val originX = down.position.x
                    var lastY = down.position.y
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed) break
                        change.consume()
                        val sideways = abs(change.position.x - originX)
                        val band = floor(sideways / bandWidthPx).toInt().coerceIn(0, ScrubRates.lastIndex)
                        val rate = ScrubRates[band]
                        if (rate != scrubRate) {
                            scrubRate = rate
                            haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                        }
                        val dy = (change.position.y - lastY) * rate
                        lastY = change.position.y
                        val span = (trackHeightPx - thumbLengthPx).coerceAtLeast(1f)
                        val next = (scrubFraction + dy / span).coerceIn(0f, 1f)
                        scrubFraction = next
                        val index = (next * (totalItems - 1)).roundToInt().coerceIn(0, (totalItems - 1).coerceAtLeast(0))
                        scope.launch { state.scrollToItem(index) }
                    }
                    scrubbing = false
                    scrubRate = 1f
                }
            },
    ) {
        if (alpha > 0.01f) {
            Box(
                Modifier
                    .align(Alignment.TopEnd)
                    .padding(end = 2.dp)
                    .offset { IntOffset(0, thumbTopPx.roundToInt()) }
                    .width(thickness)
                    .height(with(density) { thumbLengthPx.toDp() })
                    .graphicsLayer { this.alpha = alpha }
                    .clip(CircleShape)
                    .background(thumbColor),
            )
        }
    }

    val hintText = if (scrubbing) hintForIndex?.invoke(targetIndex) ?: "${targetIndex + 1} / $totalItems" else null
    val rememberedHint = remember { arrayOf("") }
    if (hintText != null) rememberedHint[0] = hintText
    AnimatedVisibility(
        visible = scrubbing && rememberedHint[0].isNotBlank(),
        modifier = Modifier
            .align(Alignment.TopEnd)
            .padding(top = topPadding, end = 38.dp)
            .offset {
                val center = (thumbTopPx + thumbLengthPx / 2f - with(density) { 18.dp.toPx() }).coerceAtLeast(0f)
                IntOffset(0, center.roundToInt())
            },
        enter = fadeIn(tween(130)) + scaleIn(spring(dampingRatio = 0.72f, stiffness = 550f), initialScale = 0.85f),
        exit = fadeOut(tween(180)) + scaleOut(tween(150), targetScale = 0.88f),
    ) {
        Surface(
            shape = CircleShape,
            color = colors.floatingContainer,
            shadowElevation = 10.dp,
            modifier = Modifier.border(0.8.dp, colors.hairlineDivider, CircleShape),
        ) {
            Row(
                Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    rememberedHint[0],
                    color = colors.onSurface,
                    style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                )
                if (scrubRate < 1f) {
                    Text(
                        "${scrubRate}×",
                        color = colors.primary,
                        style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                    )
                }
            }
        }
    }
}

/** Interactive floating scrollbar for [LazyListState] screens (Settings, Sources, Duplicates, Queue). */
@Composable
internal fun BoxScope.FloatingListScrollbar(
    state: LazyListState,
    topPadding: Dp = 8.dp,
    bottomPadding: Dp = 24.dp,
) {
    val totalItems by remember(state) { derivedStateOf { state.layoutInfo.totalItemsCount } }
    val visibleCount by remember(state) { derivedStateOf { state.layoutInfo.visibleItemsInfo.size } }
    if (totalItems <= 6 || visibleCount >= totalItems) return

    val colors = MaterialTheme.colorScheme
    val density = LocalDensity.current
    var visible by remember { mutableStateOf(false) }
    val scrolling = state.isScrollInProgress
    LaunchedEffect(scrolling) {
        if (scrolling) {
            visible = true
        } else if (visible) {
            delay(1_100)
            if (!state.isScrollInProgress) visible = false
        }
    }
    val fraction by remember(state) {
        derivedStateOf {
            val info = state.layoutInfo
            val first = info.visibleItemsInfo.firstOrNull() ?: return@derivedStateOf 0f
            val avg = info.visibleItemsInfo.map { it.size }.average().toFloat().coerceAtLeast(1f)
            val current = first.index + (state.firstVisibleItemScrollOffset / avg).coerceIn(0f, 1f)
            val maxIdx = (info.totalItemsCount - (info.viewportSize.height / avg)).coerceAtLeast(1f)
            (current / maxIdx).coerceIn(0f, 1f)
        }
    }
    val alpha by animateFloatAsState(if (visible) 1f else 0f, tween(220), label = "listScrollAlpha")
    var trackPx by remember { mutableFloatStateOf(1f) }
    val thumbPx = max(with(density) { 44.dp.toPx() }, trackPx * (visibleCount.toFloat() / totalItems.coerceAtLeast(1)).coerceIn(0.08f, 0.45f))
    val topPx = fraction * (trackPx - thumbPx).coerceAtLeast(0f)

    if (alpha > 0.01f) {
        Box(
            Modifier
                .align(Alignment.CenterEnd)
                .fillMaxHeight()
                .padding(top = topPadding, bottom = bottomPadding, end = 4.dp)
                .width(6.dp)
                .onSizeChanged { trackPx = it.height.toFloat().coerceAtLeast(1f) },
        ) {
            Box(
                Modifier
                    .offset { IntOffset(0, topPx.roundToInt()) }
                    .fillMaxWidth()
                    .height(with(density) { thumbPx.toDp() })
                    .graphicsLayer { this.alpha = alpha }
                    .clip(CircleShape)
                    .background(colors.onSurface.copy(alpha = if (colors.isLight) 0.26f else 0.36f)),
            )
        }
    }
}

/**
 * Shared physics-driven button primitive inspired by FlClash / prism_ui & M3 Expressive:
 * - Elastic spring swell + directional magnetic finger pull (`rubberBand`)
 * - Live corner curvature morphing (`restRadius -> pressedRadius`) while pressed
 * - Radial specular touch-point bloom following the finger inside the squircle clip
 * - Guaranteed quick-tap peak completion (`<110ms` taps finish their swell before springing back)
 */
@Composable
private fun PrismSurfaceButton(
    onClick: () -> Unit,
    containerColor: Color,
    contentColor: Color,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    borderColor: Color? = null,
    restRadius: Dp = 24.dp,
    pressedRadius: Dp = 12.dp,
    maxScale: Float = 1.045f,
    pull: Dp = 2.5.dp,
    shadowElevation: Dp = 0.dp,
    contentPadding: PaddingValues = PaddingValues(horizontal = 20.dp, vertical = 10.dp),
    hapticType: HapticFeedbackType = HapticFeedbackType.ContextClick,
    content: @Composable RowScope.() -> Unit,
) {
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val haptics = LocalHapticFeedback.current
    val pullPx = with(density) { pull.toPx() }
    val energy = remember { Animatable(0f) }
    var dragOffset by remember { mutableStateOf(Offset.Zero) }
    var touchPoint by remember { mutableStateOf(Offset.Unspecified) }

    val bg by animateColorAsState(
        if (enabled) containerColor else containerColor.copy(alpha = if (containerColor.alpha == 0f) 0f else 0.38f),
        tween(180),
        label = "prismBtnBg",
    )
    val fg by animateColorAsState(
        if (enabled) contentColor else contentColor.copy(alpha = 0.38f),
        tween(180),
        label = "prismBtnFg",
    )
    val currentRadius = lerpFloat(restRadius.value, pressedRadius.value, energy.value.coerceIn(0f, 1.15f)).dp
    val shape = SquircleShape(currentRadius)

    Box(
        modifier
            .then(
                if (!enabled) {
                    Modifier
                } else {
                    Modifier.pointerInput(pullPx) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                            val startTime = down.uptimeMillis
                            touchPoint = down.position
                            dragOffset = Offset.Zero
                            scope.launch {
                                energy.animateTo(1f, spring(dampingRatio = 0.60f, stiffness = 480f))
                            }
                            var lastTime = startTime
                            while (true) {
                                val event = awaitPointerEvent(PointerEventPass.Initial)
                                val change = event.changes.firstOrNull { it.id == down.id }
                                if (change == null || !change.pressed) {
                                    lastTime = change?.uptimeMillis ?: lastTime
                                    break
                                }
                                lastTime = change.uptimeMillis
                                touchPoint = change.position
                                val delta = change.position - down.position
                                dragOffset = Offset(
                                    rubberBand(delta.x, pullPx),
                                    rubberBand(delta.y, pullPx),
                                )
                            }
                            val held = lastTime - startTime
                            scope.launch {
                                if (held < 110L && energy.value < 0.72f) {
                                    energy.animateTo(0.82f, tween(65, easing = Motion.EmphasizedDecelerate))
                                }
                                dragOffset = Offset.Zero
                                energy.animateTo(0f, Motion.elastic())
                            }
                        }
                    }
                },
            )
            .graphicsLayer {
                val e = energy.value
                val s = 1f + (maxScale - 1f) * e
                scaleX = s
                scaleY = s
                translationX = dragOffset.x * e.coerceIn(0f, 1f)
                translationY = dragOffset.y * e.coerceIn(0f, 1f)
            }
            .then(
                if (shadowElevation > 0.dp && enabled) {
                    Modifier.shadow(
                        shadowElevation + (3.dp * energy.value.coerceIn(0f, 1f)),
                        shape,
                        ambientColor = containerColor.copy(alpha = 0.35f),
                        spotColor = containerColor.copy(alpha = 0.45f),
                    )
                } else {
                    Modifier
                },
            )
            .clip(shape)
            .background(bg)
            .then(
                if (borderColor != null) {
                    Modifier.border(
                        width = 1.dp,
                        color = if (enabled) borderColor else borderColor.copy(alpha = 0.35f),
                        shape = shape,
                    )
                } else {
                    Modifier
                },
            )
            .drawWithContent {
                drawContent()
                val e = energy.value.coerceIn(0f, 1f)
                if (e > 0.02f) {
                    val center = if (touchPoint != Offset.Unspecified) touchPoint else Offset(size.width / 2f, size.height / 2f)
                    val radius = max(size.width, size.height) * 0.9f
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(fg.copy(alpha = 0.16f * e), Color.Transparent),
                            center = center,
                            radius = radius.coerceAtLeast(1f),
                        ),
                        radius = radius,
                        center = center,
                    )
                }
            }
            .clickable(
                enabled = enabled,
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Button,
                onClick = {
                    haptics.performHapticFeedback(hapticType)
                    onClick()
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        androidx.compose.material3.ProvideTextStyle(
            MaterialTheme.typography.labelLarge.copy(color = fg),
        ) {
            androidx.compose.runtime.CompositionLocalProvider(
                androidx.compose.material3.LocalContentColor provides fg,
            ) {
                Row(
                    Modifier.padding(contentPadding),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                    content = content,
                )
            }
        }
    }
}

/** Primary filled button with corner morphing, elastic swell, and radial specular sheen. */
@Composable
internal fun PrismButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    destructive: Boolean = false,
    containerColor: Color = if (destructive) MaterialTheme.colorScheme.destructive else MaterialTheme.colorScheme.primary,
    contentColor: Color = if (destructive) Color.White else MaterialTheme.colorScheme.onPrimary,
    contentPadding: PaddingValues = PaddingValues(horizontal = 20.dp, vertical = 11.dp),
    content: @Composable RowScope.() -> Unit,
) {
    PrismSurfaceButton(
        onClick = onClick,
        containerColor = containerColor,
        contentColor = contentColor,
        modifier = modifier.heightIn(min = 44.dp),
        enabled = enabled,
        restRadius = 24.dp,
        pressedRadius = 13.dp,
        maxScale = 1.045f,
        shadowElevation = 2.dp,
        contentPadding = contentPadding,
        hapticType = if (destructive) HapticFeedbackType.Confirm else HapticFeedbackType.ContextClick,
        content = content,
    )
}

/** Secondary tonal button with corner morphing and elastic press physics. */
@Composable
internal fun PrismTonalButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    destructive: Boolean = false,
    containerColor: Color = if (destructive) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.secondaryContainer,
    contentColor: Color = if (destructive) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSecondaryContainer,
    contentPadding: PaddingValues = PaddingValues(horizontal = 18.dp, vertical = 10.dp),
    content: @Composable RowScope.() -> Unit,
) {
    PrismSurfaceButton(
        onClick = onClick,
        containerColor = containerColor,
        contentColor = contentColor,
        modifier = modifier.heightIn(min = 42.dp),
        enabled = enabled,
        restRadius = 22.dp,
        pressedRadius = 12.dp,
        maxScale = 1.045f,
        contentPadding = contentPadding,
        content = content,
    )
}

/** Outlined button with crisp hairline border and squircle corner morphing on press. */
@Composable
internal fun PrismOutlinedButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    contentColor: Color = MaterialTheme.colorScheme.primary,
    borderColor: Color = MaterialTheme.colorScheme.outlineVariant,
    contentPadding: PaddingValues = PaddingValues(horizontal = 18.dp, vertical = 10.dp),
    content: @Composable RowScope.() -> Unit,
) {
    PrismSurfaceButton(
        onClick = onClick,
        containerColor = Color.Transparent,
        contentColor = contentColor,
        borderColor = borderColor,
        modifier = modifier.heightIn(min = 42.dp),
        enabled = enabled,
        restRadius = 22.dp,
        pressedRadius = 12.dp,
        maxScale = 1.04f,
        contentPadding = contentPadding,
        content = content,
    )
}

/** Low-emphasis text button that blooms a soft tonal squircle pill when pressed. */
@Composable
internal fun PrismTextButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    destructive: Boolean = false,
    contentColor: Color = if (destructive) MaterialTheme.colorScheme.destructive else MaterialTheme.colorScheme.primary,
    contentPadding: PaddingValues = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
    content: @Composable RowScope.() -> Unit,
) {
    PrismSurfaceButton(
        onClick = onClick,
        containerColor = contentColor.copy(alpha = 0f),
        contentColor = contentColor,
        modifier = modifier.heightIn(min = 38.dp),
        enabled = enabled,
        restRadius = 18.dp,
        pressedRadius = 10.dp,
        maxScale = 1.055f,
        contentPadding = contentPadding,
        content = content,
    )
}

/** Tactile circular/squircle tonal icon button whose icon pops and corners square off on press. */
@Composable
internal fun PrismTonalIconButton(
    glyph: Glyph,
    description: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    active: Boolean = false,
    accentTint: Color? = null,
    size: Dp = 42.dp,
    iconSize: Dp = 19.dp,
) {
    val colors = MaterialTheme.colorScheme
    val pop = remember { Animatable(1f) }
    val scope = rememberCoroutineScope()
    val tint = accentTint ?: if (active) colors.primary else colors.onSecondaryContainer
    val container = if (active && accentTint != null) accentTint.copy(alpha = 0.16f) else colors.secondaryContainer
    PrismSurfaceButton(
        onClick = {
            scope.launch {
                pop.snapTo(0.68f)
                pop.animateTo(1f, spring(dampingRatio = 0.38f, stiffness = 620f))
            }
            onClick()
        },
        containerColor = container,
        contentColor = tint,
        modifier = modifier.size(size),
        enabled = enabled,
        restRadius = size / 2f,
        pressedRadius = size * 0.28f,
        maxScale = 1.09f,
        pull = 2.dp,
        contentPadding = PaddingValues(0.dp),
    ) {
        Mark(
            glyph = glyph,
            color = if (enabled) tint else tint.copy(alpha = 0.38f),
            size = iconSize,
            description = description,
            modifier = Modifier.graphicsLayer {
                scaleX = pop.value
                scaleY = pop.value
            },
        )
    }
}

/**
 * Liquid-morphing Floating Action Button replacing stock `ExtendedFloatingActionButton`:
 * expands and collapses smoothly on a spring, rotates `+` icons on tap/press, and casts a tinted glow.
 */
@Composable
internal fun PrismFab(
    glyph: Glyph,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    expanded: Boolean = true,
    containerColor: Color = MaterialTheme.colorScheme.primary,
    contentColor: Color = MaterialTheme.colorScheme.onPrimary,
) {
    val scope = rememberCoroutineScope()
    val iconSpin = remember { Animatable(0f) }
    val corner by animateDpAsState(
        if (expanded) 22.dp else 18.dp,
        spring(dampingRatio = 0.75f, stiffness = 400f),
        label = "fabCorner",
    )
    PrismSurfaceButton(
        onClick = {
            scope.launch {
                if (glyph == Glyph.Add) {
                    iconSpin.snapTo(0f)
                    iconSpin.animateTo(90f, spring(dampingRatio = 0.55f, stiffness = 500f))
                } else {
                    iconSpin.snapTo(-14f)
                    iconSpin.animateTo(0f, spring(dampingRatio = 0.45f, stiffness = 520f))
                }
            }
            onClick()
        },
        containerColor = containerColor,
        contentColor = contentColor,
        modifier = modifier.height(56.dp),
        restRadius = corner,
        pressedRadius = 14.dp,
        maxScale = 1.055f,
        pull = 3.5.dp,
        shadowElevation = 8.dp,
        contentPadding = PaddingValues(horizontal = if (expanded) 20.dp else 16.dp),
    ) {
        Mark(
            glyph = glyph,
            color = contentColor,
            size = 24.dp,
            description = label,
            modifier = Modifier.graphicsLayer { rotationZ = iconSpin.value },
        )
        AnimatedVisibility(
            visible = expanded,
            enter = expandHorizontally(spring(dampingRatio = 0.76f, stiffness = 420f), expandFrom = Alignment.Start) +
                fadeIn(tween(150)),
            exit = shrinkHorizontally(tween(180, easing = Motion.EmphasizedAccelerate), shrinkTowards = Alignment.Start) +
                fadeOut(tween(110)),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Spacer(Modifier.width(10.dp))
                Text(label, style = MaterialTheme.typography.labelLarge, maxLines = 1)
            }
        }
    }
}

/**
 * Animated filter/menu chip replacing stock Material `FilterChip`:
 * features corner morphing on press, leading icon pop when toggled active, and smooth chevron rotation.
 */
@Composable
internal fun PrismChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    leadingGlyph: Glyph? = null,
    leadingSize: Dp = 15.dp,
    chevronExpanded: Boolean? = null,
    stateDescriptionText: String? = null,
) {
    val colors = MaterialTheme.colorScheme
    val iconPop = remember { Animatable(1f) }
    val prevSelected = remember { booleanArrayOf(selected) }
    LaunchedEffect(selected) {
        if (selected && !prevSelected[0]) {
            iconPop.snapTo(0.6f)
            iconPop.animateTo(1f, spring(dampingRatio = 0.42f, stiffness = 650f))
        }
        prevSelected[0] = selected
    }
    val chevronRotation by animateFloatAsState(
        if (chevronExpanded == true) 180f else 0f,
        spring(dampingRatio = 0.68f, stiffness = 520f),
        label = "chipChevron",
    )
    val container = if (selected) colors.secondaryContainer else colors.surfaceContainerLow.copy(alpha = 0.75f)
    val fg = if (selected) colors.onSecondaryContainer else colors.onSurfaceVariant
    val border = if (selected) null else colors.outlineVariant

    PrismSurfaceButton(
        onClick = onClick,
        containerColor = container,
        contentColor = fg,
        borderColor = border,
        modifier = modifier
            .height(34.dp)
            .semantics {
                this.selected = selected
                if (stateDescriptionText != null) stateDescription = stateDescriptionText
            },
        enabled = enabled,
        restRadius = 17.dp,
        pressedRadius = 9.dp,
        maxScale = 1.055f,
        pull = 2.dp,
        contentPadding = PaddingValues(
            start = if (leadingGlyph != null) 11.dp else 13.dp,
            end = if (chevronExpanded != null) 10.dp else 13.dp,
        ),
    ) {
        if (leadingGlyph != null) {
            Mark(
                glyph = leadingGlyph,
                color = if (enabled) fg else fg.copy(alpha = 0.38f),
                size = leadingSize,
                modifier = Modifier.graphicsLayer {
                    scaleX = iconPop.value
                    scaleY = iconPop.value
                },
            )
            Spacer(Modifier.width(6.dp))
        }
        Text(
            label,
            style = MaterialTheme.typography.labelLarge.copy(
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (chevronExpanded != null) {
            Spacer(Modifier.width(4.dp))
            Mark(
                glyph = Glyph.ChevronDown,
                color = if (enabled) fg else fg.copy(alpha = 0.38f),
                size = 15.dp,
                modifier = Modifier.graphicsLayer { rotationZ = chevronRotation },
            )
        }
    }
}

/** Animated radio indicator with spring ring-to-dot fill, replacing static Material RadioButton. */
@Composable
internal fun PrismRadioDot(
    selected: Boolean,
    modifier: Modifier = Modifier,
    accent: Color = MaterialTheme.colorScheme.primary,
) {
    val colors = MaterialTheme.colorScheme
    val dotScale by animateFloatAsState(
        if (selected) 1f else 0f,
        spring(dampingRatio = 0.48f, stiffness = 680f),
        label = "radioDot",
    )
    val ringColor by animateColorAsState(
        if (selected) accent else colors.outline,
        tween(180),
        label = "radioRing",
    )
    Box(
        modifier
            .size(22.dp)
            .border(2.dp, ringColor, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        if (dotScale > 0.02f) {
            Box(
                Modifier
                    .size(11.dp)
                    .graphicsLayer {
                        scaleX = dotScale
                        scaleY = dotScale
                    }
                    .clip(CircleShape)
                    .background(accent),
            )
        }
    }
}

/**
 * Adaptive tablet / large-screen Navigation Rail & Expanded Sidebar (`width >= 720.dp`).
 * Features a gliding vertical selection pill on a spring, inline media counts, quick action FAB, and
 * utility buttons so wide displays get a dedicated desktop-grade workspace without top-bar clutter.
 */
@Composable
internal fun PrismNavigationRail(
    title: String,
    subtitle: String,
    expandedSidebar: Boolean,
    selectedFilter: MediaFilter,
    onSelectFilter: (MediaFilter) -> Unit,
    fabGlyph: Glyph,
    fabLabel: String,
    fabVisible: Boolean,
    onFabClick: () -> Unit,
    onRandom: (() -> Unit)? = null,
    onLock: ((Offset) -> Unit)? = null,
    onSettings: (() -> Unit)? = null,
    extraBottomAction: (@Composable () -> Unit)? = null,
    titleModifier: Modifier = Modifier,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val haptics = LocalHapticFeedback.current
    val railWidth = if (expandedSidebar) 232.dp else 92.dp
    var lockCenter by remember { mutableStateOf(Offset.Unspecified) }

    val rowHeight = if (expandedSidebar) 48.dp else 58.dp
    val rowGap = 6.dp
    val indicatorTop by animateDpAsState(
        targetValue = (rowHeight + rowGap) * selectedFilter.ordinal,
        animationSpec = spring(dampingRatio = 0.74f, stiffness = 420f),
        label = "railIndicatorY",
    )

    Surface(
        modifier = modifier
            .fillMaxHeight()
            .width(railWidth),
        color = colors.surfaceContainerLow,
    ) {
        Row(Modifier.fillMaxSize()) {
            Column(
                Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Vertical + WindowInsetsSides.Start))
                    .padding(horizontal = if (expandedSidebar) 14.dp else 10.dp, vertical = 14.dp),
                horizontalAlignment = if (expandedSidebar) Alignment.Start else Alignment.CenterHorizontally,
            ) {
                if (expandedSidebar) {
                    Column(Modifier.padding(horizontal = 8.dp, vertical = 4.dp)) {
                        Text(title, modifier = titleModifier, style = MaterialTheme.typography.headlineSmall, maxLines = 1)
                        Text(
                            subtitle,
                            Modifier.padding(top = 2.dp),
                            color = colors.onSurfaceVariant,
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Spacer(Modifier.height(14.dp))
                }

                if (fabVisible) {
                    PrismFab(
                        glyph = fabGlyph,
                        label = fabLabel,
                        expanded = expandedSidebar,
                        onClick = onFabClick,
                        modifier = if (expandedSidebar) Modifier.fillMaxWidth() else Modifier,
                    )
                    Spacer(Modifier.height(18.dp))
                }

                // Gliding vertical filter rail
                Box(Modifier.fillMaxWidth()) {
                    Box(
                        Modifier
                            .offset(y = indicatorTop)
                            .fillMaxWidth()
                            .height(rowHeight)
                            .clip(SquircleShape(if (expandedSidebar) 16.dp else 18.dp))
                            .background(colors.primaryContainer),
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(rowGap)) {
                        MediaFilter.entries.forEach { filter ->
                            val active = filter == selectedFilter
                            val glyph = when (filter) {
                                MediaFilter.All -> Glyph.Sections
                                MediaFilter.Images -> Glyph.Image
                                MediaFilter.Videos -> Glyph.Video
                                MediaFilter.Audio -> Glyph.Music
                                MediaFilter.Favorites -> if (active) Glyph.HeartFilled else Glyph.Heart
                            }
                            val fg by animateColorAsState(
                                if (active) colors.onPrimaryContainer else colors.onSurfaceVariant,
                                tween(180),
                                label = "railItemFg",
                            )
                            val iconTint = if (filter == MediaFilter.Favorites && active) FavoriteRed else fg
                            if (expandedSidebar) {
                                Row(
                                    Modifier
                                        .fillMaxWidth()
                                        .height(rowHeight)
                                        .elasticPress(maxScale = 1.035f, pull = 2.dp)
                                        .clip(SquircleShape(16.dp))
                                        .clickable(role = Role.Tab) {
                                            if (!active) {
                                                haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                                                onSelectFilter(filter)
                                            }
                                        }
                                        .semantics {
                                            selected = active
                                            contentDescription = filter.label
                                        }
                                        .padding(horizontal = 14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Mark(glyph, iconTint, 21.dp)
                                    Spacer(Modifier.width(14.dp))
                                    Text(
                                        filter.label,
                                        color = fg,
                                        style = MaterialTheme.typography.titleSmall.copy(
                                            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                                        ),
                                        maxLines = 1,
                                    )
                                }
                            } else {
                                Column(
                                    Modifier
                                        .fillMaxWidth()
                                        .height(rowHeight)
                                        .elasticPress(maxScale = 1.06f, pull = 2.dp)
                                        .clip(SquircleShape(18.dp))
                                        .clickable(role = Role.Tab) {
                                            if (!active) {
                                                haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                                                onSelectFilter(filter)
                                            }
                                        }
                                        .semantics {
                                            selected = active
                                            contentDescription = filter.label
                                        },
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center,
                                ) {
                                    Mark(glyph, iconTint, 21.dp)
                                    Spacer(Modifier.height(3.dp))
                                    Text(
                                        filter.label,
                                        color = fg,
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                                        ),
                                        maxLines = 1,
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(Modifier.weight(1f))

                if (extraBottomAction != null) {
                    extraBottomAction()
                    Spacer(Modifier.height(6.dp))
                }

                if (expandedSidebar) {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (onRandom != null) {
                            IconAction(Glyph.Shuffle, "随机漫游", onRandom)
                        }
                        if (onLock != null) {
                            IconAction(
                                Glyph.Lock,
                                "锁定",
                                { onLock(lockCenter) },
                                modifier = Modifier.onGloballyPositioned { lockCenter = it.boundsInRoot().center },
                            )
                        }
                        if (onSettings != null) {
                            IconAction(Glyph.Settings, "设置", onSettings)
                        }
                    }
                } else {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        if (onRandom != null) {
                            IconAction(Glyph.Shuffle, "随机漫游", onRandom, size = 44.dp, iconSize = 21.dp)
                        }
                        if (onLock != null) {
                            IconAction(
                                Glyph.Lock,
                                "锁定",
                                { onLock(lockCenter) },
                                size = 44.dp,
                                iconSize = 21.dp,
                                modifier = Modifier.onGloballyPositioned { lockCenter = it.boundsInRoot().center },
                            )
                        }
                        if (onSettings != null) {
                            IconAction(Glyph.Settings, "设置", onSettings, size = 44.dp, iconSize = 21.dp)
                        }
                    }
                }
            }
            Box(
                Modifier
                    .fillMaxHeight()
                    .width(0.8.dp)
                    .background(colors.hairlineDivider),
            )
        }
    }
}
