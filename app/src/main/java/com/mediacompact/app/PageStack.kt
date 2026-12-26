package com.mediacompact.app

import androidx.activity.BackEventCompat
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import kotlin.math.abs

/**
 * A screen pushed over another one, using FlClash / prism_ui's `CardRouteMixin` physics:
 * - Critically damped spring push & pop (`dampingRatio = 0.96, stiffness = 480`), interruptible mid-flight.
 * - Covered screen beneath shifts with `-0.28 * width` parallax and subtle dim while staying composed.
 * - Supports both Android system predictive back AND direct left-edge swipe-back (`28.dp` edge zone) with 1:1
 *   finger tracking, continuous squircle corners, and velocity-projected commit.
 */
@Stable
internal class PageLayer(visible: Boolean) {
    val shown = Animatable(if (visible) 1f else 0f)
    val back = Animatable(0f)
    var edge by mutableIntStateOf(BackEventCompat.EDGE_LEFT)
    var edgeSwipeOffset by mutableFloatStateOf(0f)
    var edgeSwiping by mutableStateOf(false)

    /** How much of the screen beneath is hidden: 1 while the page covers it, 0 once the page is gone. */
    val cover: Float
        get() = (shown.value * (1f - 0.65f * back.value) * (1f - edgeSwipeOffset)).coerceIn(0f, 1f)

    /** Follows one predictive back event. */
    suspend fun drag(event: BackEventCompat) {
        edge = event.swipeEdge
        back.snapTo(event.progress)
    }

    /** The gesture was abandoned: the card grows back into the full page. */
    suspend fun cancelDrag() = back.animateTo(0f, spring(dampingRatio = 0.88f, stiffness = 540f))
}

@Composable
internal fun rememberPageLayer(visible: Boolean): PageLayer {
    val layer = remember { PageLayer(visible) }
    LaunchedEffect(visible) {
        if (visible) {
            layer.back.snapTo(0f)
            layer.edgeSwipeOffset = 0f
            layer.edgeSwiping = false
            layer.shown.animateTo(
                targetValue = 1f,
                animationSpec = spring(dampingRatio = 0.96f, stiffness = 460f, visibilityThreshold = 0.001f),
                initialVelocity = if (layer.shown.value == 0f) 2.6f else layer.shown.velocity,
            )
        } else {
            val startFromSwipe = layer.edgeSwipeOffset
            if (startFromSwipe > 0f) {
                layer.shown.snapTo((1f - startFromSwipe).coerceIn(0f, 1f))
                layer.edgeSwipeOffset = 0f
                layer.edgeSwiping = false
            }
            val stiffness = if (layer.back.value > 0f || startFromSwipe > 0f) 680f else 520f
            layer.shown.animateTo(
                targetValue = 0f,
                animationSpec = spring(dampingRatio = 0.98f, stiffness = stiffness, visibilityThreshold = 0.001f),
            )
            layer.back.snapTo(0f)
        }
    }
    return layer
}

/** Draws [content] as a page pushed over the screen beneath; nothing is composed while it is fully gone. */
@Composable
internal fun PageLayerHost(
    layer: PageLayer,
    visible: Boolean,
    onBack: (() -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    val present by remember(layer) { derivedStateOf { layer.shown.value > 0.001f } }
    if (!visible && !present) return
    val scope = rememberCoroutineScope()
    Box(
        Modifier
            .fillMaxSize()
            .drawWithContent {
                val shown = layer.shown.value
                val swipe = layer.edgeSwipeOffset
                val slideFraction = (1f - shown) + shown * swipe
                // Soft leading-edge Gaussian shadow cast onto the receding page beneath while sliding.
                if (slideFraction > 0.002f && slideFraction < 0.998f && layer.back.value == 0f) {
                    val shadowWidth = 22.dp.toPx()
                    val edgeX = slideFraction * size.width
                    drawRect(
                        brush = Brush.horizontalGradient(
                            colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.14f * (1f - slideFraction))),
                            startX = edgeX - shadowWidth,
                            endX = edgeX,
                        ),
                        topLeft = Offset(edgeX - shadowWidth, 0f),
                        size = Size(shadowWidth, size.height),
                    )
                }
                drawContent()
            }
            .graphicsLayer {
                val shown = layer.shown.value
                val back = layer.back.value
                val swipe = layer.edgeSwipeOffset
                val scale = 1f - 0.09f * back
                scaleX = scale
                scaleY = scale
                val direction = if (layer.edge == BackEventCompat.EDGE_RIGHT) -1f else 1f
                val slideX = ((1f - shown) + shown * swipe) * size.width
                translationX = slideX + direction * back * 24.dp.toPx()
                val cornerPx = maxOf(back * 34.dp.toPx(), if (swipe > 0.01f || shown < 0.995f) 26.dp.toPx() else 0f)
                if (cornerPx > 0.5f) {
                    shape = SquircleShape(cornerPx.toDp())
                    clip = true
                }
                shadowElevation = if (shown < 0.998f || back > 0f || swipe > 0f) 14.dp.toPx() else 0f
            }
            .then(
                if (onBack == null || !visible) {
                    Modifier
                } else {
                    Modifier.pointerInput(layer, onBack) {
                        val edgeZone = 28.dp.toPx()
                        val flingVelocity = 900.dp.toPx()
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                            if (down.position.x > edgeZone) return@awaitEachGesture
                            val tracker = VelocityTracker()
                            tracker.addPosition(down.uptimeMillis, down.position)
                            var dragging = false
                            var totalDx = 0f
                            var totalDy = 0f
                            while (true) {
                                val event = awaitPointerEvent(PointerEventPass.Initial)
                                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                if (!change.pressed) break
                                tracker.addPosition(change.uptimeMillis, change.position)
                                val delta = change.positionChange()
                                totalDx += delta.x
                                totalDy += delta.y
                                if (!dragging) {
                                    if (abs(totalDy) > viewConfiguration.touchSlop && abs(totalDy) > abs(totalDx)) {
                                        break
                                    }
                                    if (totalDx > viewConfiguration.touchSlop) {
                                        dragging = true
                                        layer.edgeSwiping = true
                                    }
                                }
                                if (dragging) {
                                    change.consume()
                                    val w = size.width.toFloat().coerceAtLeast(1f)
                                    layer.edgeSwipeOffset = (totalDx / w).coerceIn(0f, 1f)
                                }
                            }
                            if (dragging) {
                                val vx = tracker.calculateVelocity().x
                                val commit = layer.edgeSwipeOffset > 0.34f || vx > flingVelocity
                                if (commit) {
                                    onBack()
                                } else {
                                    val from = layer.edgeSwipeOffset
                                    scope.launch {
                                        Animatable(from).animateTo(
                                            0f,
                                            spring(dampingRatio = 0.92f, stiffness = 520f),
                                        ) {
                                            layer.edgeSwipeOffset = value
                                        }
                                        layer.edgeSwiping = false
                                    }
                                }
                            }
                        }
                    }
                },
            )
            // Touches on empty parts of the page must not fall through to the screen beneath.
            .pointerInput(Unit) { awaitEachGesture { awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial) } },
    ) { content() }
}

/**
 * The screen beneath a pushed page: shifts left with `-0.26 * width` parallax (as iOS / FlClash's
 * `CardRouteMixin` does) during standard slides, or shrinks gently under predictive back, and is skipped
 * completely once fully covered.
 */
internal fun Modifier.pageBeneath(layer: PageLayer): Modifier = graphicsLayer {
    val cover = layer.cover
    alpha = if (cover >= 0.999f) 0f else 1f
    val back = layer.back.value
    val scale = 1f - 0.035f * cover * (0.4f + 0.6f * back)
    scaleX = scale
    scaleY = scale
    translationX = -size.width * 0.24f * cover * (1f - back)
}.drawWithContent {
    drawContent()
    val cover = layer.cover
    if (cover > 0f) drawRect(Color.Black, alpha = 0.24f * cover)
}
