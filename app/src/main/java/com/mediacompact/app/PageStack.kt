package com.mediacompact.app

import androidx.activity.BackEventCompat
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp

/**
 * A screen pushed over another one. [shown] slides it in from the trailing edge and back out again; [back] follows
 * the predictive back gesture and shrinks the page into a rounded card, so the screen beneath shows around it.
 *
 * The screen beneath stays composed the whole time, which is what keeps going back smooth: nothing has to be
 * rebuilt in the first frame of the animation.
 */
@Stable
internal class PageLayer(visible: Boolean) {
    val shown = Animatable(if (visible) 1f else 0f)
    val back = Animatable(0f)
    var edge by mutableIntStateOf(BackEventCompat.EDGE_LEFT)

    /** How much of the screen beneath is hidden: 1 while the page covers it, 0 once the page is gone. */
    val cover: Float get() = shown.value * (1f - 0.65f * back.value)

    /** Follows one predictive back event. */
    suspend fun drag(event: BackEventCompat) {
        edge = event.swipeEdge
        back.snapTo(event.progress)
    }

    /** The gesture was abandoned: the card grows back into the full page. */
    suspend fun cancelDrag() = back.animateTo(0f, spring(dampingRatio = 0.86f, stiffness = 520f))
}

@Composable
internal fun rememberPageLayer(visible: Boolean): PageLayer {
    val layer = remember { PageLayer(visible) }
    LaunchedEffect(visible) {
        if (visible) {
            layer.back.snapTo(0f)
            layer.shown.animateTo(1f, tween(480, easing = Motion.EmphasizedDecelerate))
        } else {
            // After a back gesture the card is already small and off centre, so it only has a short way to go.
            val duration = if (layer.back.value > 0f) 260 else 380
            layer.shown.animateTo(0f, tween(duration, easing = Motion.Standard))
            layer.back.snapTo(0f)
        }
    }
    return layer
}

/** Draws [content] as a page pushed over the screen beneath; nothing is composed while it is fully gone. */
@Composable
internal fun PageLayerHost(layer: PageLayer, visible: Boolean, content: @Composable () -> Unit) {
    val present by remember(layer) { derivedStateOf { layer.shown.value > 0f } }
    if (!visible && !present) return
    Box(
        Modifier.fillMaxSize()
            .graphicsLayer {
                val shown = layer.shown.value
                val back = layer.back.value
                val scale = 1f - 0.1f * back
                scaleX = scale
                scaleY = scale
                val direction = if (layer.edge == BackEventCompat.EDGE_RIGHT) -1f else 1f
                translationX = (1f - shown) * size.width + direction * back * 22.dp.toPx()
                if (back > 0f) {
                    shape = RoundedCornerShape(back * 34.dp.toPx())
                    clip = true
                }
                // A soft edge shadow while the page moves gives it something to slide over.
                shadowElevation = if (shown < 1f || back > 0f) 16.dp.toPx() else 0f
            }
            // Touches on empty parts of the page must not fall through to the screen beneath.
            .pointerInput(Unit) { awaitEachGesture { awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial) } },
    ) { content() }
}

/**
 * The screen beneath a pushed page: it sinks back a little and dims while covered, comes forward as the page
 * leaves or is dragged away, and is not drawn at all while completely hidden.
 */
internal fun Modifier.pageBeneath(layer: PageLayer): Modifier = graphicsLayer {
    val cover = layer.cover
    alpha = if (cover >= 0.999f) 0f else 1f
    val scale = 1f - 0.05f * cover
    scaleX = scale
    scaleY = scale
}.drawWithContent {
    drawContent()
    val cover = layer.cover
    if (cover > 0f) drawRect(Color.Black, alpha = 0.32f * cover)
}
