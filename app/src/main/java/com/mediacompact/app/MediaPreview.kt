package com.mediacompact.app

import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.text.format.Formatter
import androidx.activity.BackEventCompat
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.BoundsTransform
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateDp
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.exponentialDecay
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.center
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toOffset
import androidx.compose.ui.unit.toSize
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.media3.common.C
import androidx.media3.common.PlaybackException
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.BaseDataSource
import androidx.media3.datasource.DataSourceException
import androidx.media3.datasource.DataSpec
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.io.EOFException
import java.text.DateFormat
import java.util.Date
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.channels.SeekableByteChannel
import kotlin.math.abs
import kotlin.math.roundToInt

private const val MaxZoom = 5f

internal fun sharedKey(id: String) = "media-$id"

/** One spring for the tile-to-viewer morph in both directions: quick, with a whisper of overshoot. */
@OptIn(ExperimentalSharedTransitionApi::class)
internal val MediaBoundsTransform = BoundsTransform { _, _ ->
    spring(dampingRatio = 0.86f, stiffness = 340f, visibilityThreshold = Rect.VisibilityThreshold)
}

/**
 * Full-screen viewer that grows out of the tapped tile. Pages swipe sideways, images zoom with pinch or
 * double tap, a downward drag or the back gesture shrinks the page and returns it to its tile.
 */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
internal fun SharedTransitionScope.MediaViewer(
    visibility: AnimatedVisibilityScope,
    opened: MediaEntry?,
    items: List<MediaEntry>,
    canLoadMore: Boolean,
    busy: Boolean,
    model: LibraryViewModel,
    section: String? = null,
    onOpen: (MediaEntry) -> Unit,
    onClose: () -> Unit,
    onMove: (MediaEntry) -> Unit,
    onRemove: (MediaEntry) -> Unit,
    onExport: (MediaEntry) -> Unit,
    onEditTags: (MediaEntry) -> Unit,
) {
    val last = remember { arrayOfNulls<MediaEntry>(1) }
    if (opened != null) last[0] = opened
    val current = opened ?: last[0] ?: return
    val transition = visibility.transition
    val closing = transition.targetState != EnterExitState.Visible
    val entered = !closing && transition.currentState == EnterExitState.Visible
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val density = LocalDensity.current

    // Pages are the gallery's pictures and videos (audio opens the music player instead). When the open item is
    // deleted or filtered away, the pager keeps its position and the neighbour slides into place.
    val pages = remember(items) { items.filterNot { it.audio } }
    val pagesState = rememberUpdatedState(pages)
    val pager = rememberPagerState(initialPage = pages.indexOfFirst { it.id == current.id }.coerceAtLeast(0)) {
        pagesState.value.size
    }
    var chrome by remember { mutableStateOf(true) }
    var detailsFor by remember { mutableStateOf<MediaEntry?>(null) }
    var playingId by remember { mutableStateOf(if (current.video) current.id else null) }
    val dismiss = remember { DismissState() }
    var back by remember { mutableFloatStateOf(0f) }
    var backEdge by remember { mutableIntStateOf(BackEventCompat.EDGE_LEFT) }
    var backDragging by remember { mutableStateOf(false) }
    val zooms = remember { HashMap<String, ZoomState>() }
    fun zoomOf(id: String) = zooms.getOrPut(id) { ZoomState() }
    val openedState = rememberUpdatedState(opened)
    val openAction = rememberUpdatedState(onOpen)
    val closeAction = rememberUpdatedState(onClose)
    val shown = pages.getOrNull(pager.currentPage) ?: current

    // The settled page is the opened entry; list changes (deletes, unmarking under a filter) move to a neighbour.
    LaunchedEffect(pager) {
        snapshotFlow {
            val list = pagesState.value
            if (list.isEmpty()) null else list[pager.settledPage.coerceIn(0, list.lastIndex)]
        }.collect { entry ->
            if (transition.targetState != EnterExitState.Visible) return@collect
            when {
                entry == null -> closeAction.value()
                entry.id != openedState.value?.id -> openAction.value(entry)
            }
        }
    }
    LaunchedEffect(opened?.id) {
        val id = opened?.id ?: return@LaunchedEffect
        val index = pagesState.value.indexOfFirst { it.id == id }
        if (index >= 0 && index != pager.currentPage && !pager.isScrollInProgress) pager.scrollToPage(index)
    }
    LaunchedEffect(pager.currentPage, pages.size, canLoadMore) {
        if (canLoadMore && pager.currentPage >= pages.size - 4) model.loadMore()
    }
    LaunchedEffect(pager.settledPage) {
        val id = pagesState.value.getOrNull(pager.settledPage)?.id
        zooms.forEach { (key, zoom) -> if (key != id) zoom.snapToIdentity() }
    }
    LaunchedEffect(closing) {
        if (!closing) {
            dismiss.snapBack()
            back = 0f
            backDragging = false
        }
    }

    val zoomed by remember(shown.id) { derivedStateOf { zoomOf(shown.id).zoomed } }
    PredictiveBackHandler(enabled = !closing && !zoomed) { events ->
        try {
            events.collect { event ->
                backDragging = true
                backEdge = event.swipeEdge
                back = event.progress
            }
            backDragging = false
            closeAction.value()
        } catch (error: CancellationException) {
            backDragging = false
            back = 0f
            throw error
        }
    }
    BackHandler(enabled = !closing && zoomed) { zoomOf(shown.id).reset(scope) }

    val backAnimated = animateFloatAsState(back, if (backDragging) snap() else spring(stiffness = 500f), label = "viewerBack")
    val backShift = with(density) { 28.dp.toPx() }
    val pageOffset: () -> Offset = remember(backShift) {
        {
            val sign = if (backEdge == BackEventCompat.EDGE_LEFT) 1f else -1f
            dismiss.offset + Offset(sign * backShift * backAnimated.value, 0f)
        }
    }
    val pageScale: () -> Float = remember { { dismiss.scale * (1f - 0.12f * backAnimated.value) } }
    val playerActive = playingId == shown.id && entered
    // The backdrop fade drives the system bars too, so their colours flip when the screen is half dark, not before.
    val shade = transition.animateFloat(
        transitionSpec = { tween(if (targetState == EnterExitState.Visible) 260 else 320, easing = Motion.Standard) },
        label = "viewerShade",
    ) { if (it == EnterExitState.Visible) 1f else 0f }
    val darkBars by remember { derivedStateOf { shade.value > 0.5f && dismiss.fraction < 0.6f } }
    ViewerSystemBars(dark = darkBars, hidden = !closing && !chrome && !playerActive)

    fun mark(entry: MediaEntry) {
        if (entry.local) return
        haptics.performHapticFeedback(if (entry.marked) HapticFeedbackType.ToggleOff else HapticFeedbackType.ToggleOn)
        model.toggleMarked(entry)
    }

    Box(
        Modifier.fillMaxSize()
            .then(if (closing) Modifier.clearAndSetSemantics { } else Modifier)
            .pointerInput(Unit) {
                // Claims touches for the viewer so nothing reaches the gallery underneath.
                awaitEachGesture { awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial) }
            },
    ) {
        Box(
            Modifier.fillMaxSize()
                .graphicsLayer { alpha = shade.value * (1f - dismiss.fraction) * (1f - 0.4f * backAnimated.value) }
                .background(Color.Black),
        )
        HorizontalPager(
            state = pager,
            modifier = Modifier.fillMaxSize(),
            beyondViewportPageCount = 1,
            pageSpacing = 16.dp,
            userScrollEnabled = !closing && !playerActive && !dismiss.dragging,
            key = { index -> pagesState.value.getOrNull(index)?.id ?: index },
        ) { index ->
            val entry = pagesState.value.getOrNull(index) ?: return@HorizontalPager
            val playing = entry.video && playingId == entry.id && entered
            Box(
                Modifier.fillMaxSize().graphicsLayer {
                    // Neighbours sink back and dim as they slide, so paging has depth rather than a flat slide.
                    val distance = abs((pager.currentPage - index) + pager.currentPageOffsetFraction).coerceIn(0f, 1f)
                    val depth = 1f - 0.08f * distance
                    scaleX = depth
                    scaleY = depth
                    alpha = 1f - 0.35f * distance
                },
            ) {
            ViewerPage(
                entry = entry,
                model = model,
                visibility = visibility,
                shared = entry.id == current.id,
                sharedKey = sharedKey(tileKey(section, entry.id)),
                entered = entered,
                zoom = zoomOf(entry.id),
                dismiss = dismiss,
                offset = pageOffset,
                scale = pageScale,
                gestures = !closing && !playing,
                playing = playing,
                onTap = { chrome = !chrome },
                onDetails = { detailsFor = entry },
                onDismissed = { closeAction.value() },
                onThreshold = { haptics.performHapticFeedback(HapticFeedbackType.GestureThresholdActivate) },
                onPlay = {
                    playingId = entry.id
                    chrome = true
                },
                player = if (!entry.video) null else { poster ->
                    val list = pagesState.value
                    val position = list.indexOfFirst { it.id == entry.id }
                    val previous = (position - 1 downTo 0).firstNotNullOfOrNull { list[it].takeIf { item -> item.video } }
                    val next = (position + 1 until list.size).firstNotNullOfOrNull { list[it].takeIf { item -> item.video } }
                    VideoPreview(
                        entry = entry,
                        model = model,
                        previous = previous,
                        next = next,
                        onOpen = { target ->
                            playingId = target.id
                            openAction.value(target)
                        },
                        onClose = { closeAction.value() },
                        onMove = { onMove(entry) },
                        onRemove = { onRemove(entry) },
                        onExport = { onExport(entry) },
                        onEditTags = { onEditTags(entry) },
                        poster = poster,
                    )
                },
            )
            }
        }

        val showChrome = chrome && !playerActive && !dismiss.dragging && !closing
        val chromeEntrance = with(visibility) {
            Modifier.animateEnterExit(enter = fadeIn(tween(240, delayMillis = 140)), exit = fadeOut(tween(90)))
        }.graphicsLayer { alpha = (1f - backAnimated.value * 3f).coerceIn(0f, 1f) }
        AnimatedVisibility(
            visible = showChrome,
            modifier = Modifier.align(Alignment.TopCenter).then(chromeEntrance),
            enter = fadeIn(tween(200)) + slideInVertically(tween(280, easing = Motion.EmphasizedDecelerate)) { -it / 3 },
            exit = fadeOut(tween(160)) + slideOutVertically(tween(220, easing = Motion.EmphasizedAccelerate)) { -it / 3 },
            label = "viewerTop",
        ) {
            ViewerTopBar(
                entry = shown,
                onBack = { closeAction.value() },
                onMark = { mark(shown) },
                onEditTags = { onEditTags(shown) },
                onMove = { onMove(shown) },
                onExport = { onExport(shown) },
                onRemove = { onRemove(shown) },
                onDetails = { detailsFor = shown },
            )
        }
        AnimatedVisibility(
            visible = showChrome,
            modifier = Modifier.align(Alignment.BottomCenter).then(chromeEntrance),
            enter = fadeIn(tween(200)) + slideInVertically(tween(280, easing = Motion.EmphasizedDecelerate)) { it / 3 },
            exit = fadeOut(tween(160)) + slideOutVertically(tween(220, easing = Motion.EmphasizedAccelerate)) { it / 3 },
            label = "viewerBottom",
        ) {
            ViewerBottomBar(
                entry = shown,
                busy = busy,
                onMark = { mark(shown) },
                onEditTags = { onEditTags(shown) },
                onDetails = { detailsFor = shown },
                onExport = { onExport(shown) },
                onRemove = { onRemove(shown) },
            )
        }
    }
    detailsFor?.let { entry ->
        // Show the current copy of the entry so label edits made meanwhile appear in the sheet.
        val current = pages.firstOrNull { it.id == entry.id } ?: entry
        DetailsSheet(current, model) { detailsFor = null }
    }
}

private sealed interface FullImage {
    data object None : FullImage
    data object Failed : FullImage
    data class Ready(val bitmap: Bitmap) : FullImage
}

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
private fun SharedTransitionScope.ViewerPage(
    entry: MediaEntry,
    model: LibraryViewModel,
    visibility: AnimatedVisibilityScope,
    shared: Boolean,
    sharedKey: String,
    entered: Boolean,
    zoom: ZoomState,
    dismiss: DismissState,
    offset: () -> Offset,
    scale: () -> Float,
    gestures: Boolean,
    playing: Boolean,
    onTap: () -> Unit,
    onDetails: () -> Unit,
    onDismissed: () -> Unit,
    onThreshold: () -> Unit,
    onPlay: () -> Unit,
    player: (@Composable (poster: @Composable () -> Unit) -> Unit)?,
) {
    val scope = rememberCoroutineScope()
    // The item's own picture: a video with covers still shows its own frame here, in the video's shape.
    val thumbnail by produceState(remember(entry.id) { model.cachedFrame(entry) }, entry.id) {
        if (value == null) value = model.frame(entry)
    }
    // Decode the full picture only for the settled page once the opening morph is done; neighbours keep the thumbnail.
    val wantFull = shared && entered && !entry.video
    val full by produceState<FullImage>(FullImage.None, entry.id, wantFull) {
        value = if (!wantFull) FullImage.None else model.picture(entry)?.let { FullImage.Ready(it) } ?: FullImage.Failed
    }
    val sharp = (full as? FullImage.Ready)?.bitmap
    val reference = sharp ?: thumbnail
    val ratio = reference?.let { it.width.toFloat() / it.height.coerceAtLeast(1) }?.takeIf { it.isFinite() && it > 0f } ?: 1f
    val thumbImage = remember(thumbnail) { thumbnail?.asImageBitmap() }
    val sharpImage = remember(sharp) { sharp?.asImageBitmap() }
    val corner by visibility.transition.animateDp(
        transitionSpec = { spring(stiffness = 320f) }, label = "pageCorner",
    ) { if (it == EnterExitState.Visible) 0.dp else 12.dp }

    Box(
        Modifier.fillMaxSize()
            .onSizeChanged { size ->
                zoom.viewport = size.toSize()
                dismiss.height = size.height.toFloat()
            }
            .then(
                if (gestures) {
                    Modifier.viewerGestures(zoom, dismiss, zoomable = !entry.video, scope, onTap, onDetails, onDismissed, onThreshold)
                } else {
                    Modifier
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .then(
                    if (shared) {
                        Modifier.pageTransform(offset, scale)
                            .sharedElement(rememberSharedContentState(sharedKey), visibility, boundsTransform = MediaBoundsTransform)
                    } else {
                        Modifier
                    },
                )
                .aspectRatio(ratio)
                .onSizeChanged { zoom.content = it.toSize() }
                .graphicsLayer {
                    scaleX = zoom.scale
                    scaleY = zoom.scale
                    translationX = zoom.offset.x
                    translationY = zoom.offset.y
                }
                .clip(RoundedCornerShape(corner)),
        ) {
            if (thumbImage != null) Image(thumbImage, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            if (sharpImage != null) Image(sharpImage, entry.name, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            if (thumbImage == null && sharpImage == null) {
                Box(Modifier.fillMaxSize().background(Color.White.copy(alpha = 0.06f)), contentAlignment = Alignment.Center) {
                    Mark(if (entry.video) Glyph.Video else Glyph.Image, Color.White.copy(alpha = 0.5f), 40.dp)
                }
            }
        }
        if (entry.video && !playing) {
            PlayButton(
                onClick = onPlay,
                modifier = with(visibility) {
                    Modifier.animateEnterExit(
                        enter = fadeIn(tween(200, delayMillis = 180)) + scaleIn(spring(dampingRatio = 0.6f, stiffness = 500f), initialScale = 0.6f),
                        exit = fadeOut(tween(100)),
                    )
                },
            )
        }
        if (playing && player != null) {
            Box(Modifier.then(if (shared) Modifier.pageTransform(offset, scale) else Modifier).fillMaxSize()) {
                player {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Box(Modifier.aspectRatio(ratio)) {
                            if (thumbImage != null) Image(thumbImage, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                        }
                    }
                }
            }
        }
        if (full is FullImage.Failed) {
            Text(
                "无法预览这张图片",
                Modifier.align(Alignment.BottomCenter).padding(bottom = 140.dp)
                    .background(Color.Black.copy(alpha = 0.55f), CircleShape)
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                color = Color.White,
                style = MaterialTheme.typography.labelLarge,
            )
        }
    }
}

/** Shrinks and offsets a page through real layout, so the shared-element morph starts from what is on screen. */
private fun Modifier.pageTransform(offset: () -> Offset, scale: () -> Float): Modifier = layout { measurable, constraints ->
    val factor = scale().coerceIn(0.2f, 1f)
    val scaled = if (factor < 0.999f) {
        constraints.copy(
            minWidth = 0, minHeight = 0,
            maxWidth = (constraints.maxWidth * factor).roundToInt(),
            maxHeight = (constraints.maxHeight * factor).roundToInt(),
        )
    } else {
        constraints
    }
    val placeable = measurable.measure(scaled)
    layout(placeable.width, placeable.height) {
        val shift = offset()
        placeable.place(shift.x.roundToInt(), shift.y.roundToInt())
    }
}

private enum class PageGesture { Undecided, Transform, Pan, Dismiss, Details, Ignored }

private fun Modifier.viewerGestures(
    zoom: ZoomState,
    dismiss: DismissState,
    zoomable: Boolean,
    scope: CoroutineScope,
    onTap: () -> Unit,
    onDetails: () -> Unit,
    onDismissed: () -> Unit,
    onThreshold: () -> Unit,
): Modifier = this
    .pointerInput(zoom, zoomable) {
        detectTapGestures(
            onTap = { onTap() },
            onDoubleTap = if (zoomable) {
                { position -> zoom.toggle(scope, position - size.center.toOffset()) }
            } else {
                null
            },
        )
    }
    .pointerInput(zoom, dismiss, zoomable) {
        val flingThreshold = 1200.dp.toPx()
        val detailsDistance = 56.dp.toPx()
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            zoom.stop()
            val tracker = VelocityTracker()
            tracker.addPosition(down.uptimeMillis, down.position)
            val center = size.center.toOffset()
            var mode = PageGesture.Undecided
            var travel = Offset.Zero
            var crossed = false
            while (mode != PageGesture.Ignored) {
                val event = awaitPointerEvent()
                val pressed = event.changes.count { it.pressed }
                if (pressed == 0) break
                val primary = event.changes.firstOrNull { it.id == down.id && it.pressed } ?: event.changes.first { it.pressed }
                tracker.addPosition(primary.uptimeMillis, primary.position)
                if (zoomable && pressed >= 2 && (mode == PageGesture.Undecided || mode == PageGesture.Pan)) {
                    mode = PageGesture.Transform
                }
                val undecided = mode == PageGesture.Undecided
                if (undecided) {
                    travel += primary.positionChange()
                    if (travel.getDistance() > viewConfiguration.touchSlop) {
                        mode = when {
                            zoomable && zoom.canPan(travel) -> PageGesture.Pan
                            !zoom.zoomed && abs(travel.y) > abs(travel.x) && travel.y < 0 -> PageGesture.Details
                            !zoom.zoomed && abs(travel.y) > abs(travel.x) -> PageGesture.Dismiss
                            else -> PageGesture.Ignored
                        }
                        if (mode == PageGesture.Dismiss) dismiss.start()
                    }
                }
                when (mode) {
                    PageGesture.Transform -> {
                        zoom.transform(event.calculateCentroid() - center, event.calculatePan(), event.calculateZoom())
                        event.changes.forEach { it.consume() }
                    }
                    PageGesture.Pan -> {
                        zoom.pan(primary.positionChange())
                        event.changes.forEach { it.consume() }
                    }
                    PageGesture.Details -> {
                        // The deciding event was already added to travel above.
                        if (!undecided) travel += primary.positionChange()
                        event.changes.forEach { it.consume() }
                    }
                    PageGesture.Dismiss -> {
                        dismiss.drag(primary.positionChange())
                        event.changes.forEach { it.consume() }
                        val past = dismiss.pastThreshold
                        if (past != crossed) {
                            crossed = past
                            if (past) onThreshold()
                        }
                    }
                    else -> Unit
                }
            }
            val velocity = tracker.calculateVelocity()
            when (mode) {
                PageGesture.Transform -> zoom.settle(scope)
                PageGesture.Pan -> zoom.fling(scope, velocity)
                PageGesture.Details -> if (travel.y < -detailsDistance || velocity.y < -flingThreshold) onDetails()
                PageGesture.Dismiss -> if (dismiss.shouldDismiss(velocity, flingThreshold)) {
                    dismiss.release()
                    onDismissed()
                } else {
                    dismiss.cancel(scope)
                }
                else -> Unit
            }
        }
    }

/** Pinch, pan and double-tap zoom state for one page, kept in screen pixels around the page centre. */
@Stable
private class ZoomState {
    var scale by mutableFloatStateOf(1f)
        private set
    var offset by mutableStateOf(Offset.Zero)
        private set
    var viewport = Size.Zero
    var content = Size.Zero
    private var job: Job? = null

    val zoomed: Boolean get() = scale > 1.01f

    private fun limit(scale: Float) = Offset(
        ((content.width * scale - viewport.width) / 2f).coerceAtLeast(0f),
        ((content.height * scale - viewport.height) / 2f).coerceAtLeast(0f),
    )

    private fun clamp(value: Offset, scale: Float): Offset {
        val bound = limit(scale)
        return Offset(value.x.coerceIn(-bound.x, bound.x), value.y.coerceIn(-bound.y, bound.y))
    }

    /** Whether a drag in this direction moves the picture, rather than paging to the neighbour. */
    fun canPan(delta: Offset): Boolean {
        if (!zoomed) return false
        if (abs(delta.y) > abs(delta.x)) return true
        val bound = limit(scale)
        return if (delta.x > 0) offset.x < bound.x - 1f else offset.x > -bound.x + 1f
    }

    fun stop() {
        job?.cancel()
    }

    fun transform(centroid: Offset, pan: Offset, change: Float) {
        val target = (scale * change).coerceIn(0.7f, MaxZoom * 1.4f)
        val factor = target / scale
        scale = target
        offset = offset * factor + centroid * (1f - factor) + pan
    }

    fun pan(delta: Offset) {
        offset = clamp(offset + delta, scale)
    }

    fun settle(scope: CoroutineScope) {
        val target = scale.coerceIn(1f, MaxZoom)
        animateTo(scope, target, if (target <= 1f) Offset.Zero else clamp(offset * (target / scale), target))
    }

    fun toggle(scope: CoroutineScope, tap: Offset) {
        if (zoomed) {
            animateTo(scope, 1f, Offset.Zero)
            return
        }
        val fill = if (content.width > 0f && content.height > 0f) {
            maxOf(viewport.width / content.width, viewport.height / content.height)
        } else {
            1f
        }
        val target = (if (fill > 1.3f) fill else 2.5f).coerceAtMost(MaxZoom)
        animateTo(scope, target, clamp(tap * (1f - target), target))
    }

    fun reset(scope: CoroutineScope) = animateTo(scope, 1f, Offset.Zero)

    fun fling(scope: CoroutineScope, velocity: Velocity) {
        stop()
        val bound = limit(scale)
        job = scope.launch {
            launch {
                val x = Animatable(offset.x).apply { updateBounds(-bound.x, bound.x) }
                x.animateDecay(velocity.x, exponentialDecay()) { offset = Offset(value, offset.y) }
            }
            launch {
                val y = Animatable(offset.y).apply { updateBounds(-bound.y, bound.y) }
                y.animateDecay(velocity.y, exponentialDecay()) { offset = Offset(offset.x, value) }
            }
        }
    }

    fun snapToIdentity() {
        stop()
        scale = 1f
        offset = Offset.Zero
    }

    private fun animateTo(scope: CoroutineScope, targetScale: Float, targetOffset: Offset) {
        stop()
        val startScale = scale
        val startOffset = offset
        job = scope.launch {
            animate(0f, 1f, animationSpec = spring(dampingRatio = 0.9f, stiffness = 380f)) { progress, _ ->
                scale = lerpFloat(startScale, targetScale, progress)
                offset = lerp(startOffset, targetOffset, progress)
            }
        }
    }
}

/** Drag-to-dismiss offset; the page follows the finger and shrinks, the backdrop fades with it. */
@Stable
private class DismissState {
    var offset by mutableStateOf(Offset.Zero)
        private set
    var dragging by mutableStateOf(false)
        private set
    var height = 1f
    private var job: Job? = null

    val fraction: Float get() = (abs(offset.y) / (height * 0.45f)).coerceIn(0f, 1f)
    val scale: Float get() = 1f - 0.25f * fraction
    val pastThreshold: Boolean get() = abs(offset.y) > height * 0.12f

    fun start() {
        job?.cancel()
        dragging = true
    }

    fun drag(delta: Offset) {
        offset += delta
    }

    fun shouldDismiss(velocity: Velocity, threshold: Float) =
        pastThreshold || (abs(velocity.y) > threshold && abs(velocity.y) > abs(velocity.x))

    fun release() {
        dragging = false
    }

    fun cancel(scope: CoroutineScope) {
        dragging = false
        val start = offset
        job = scope.launch {
            animate(0f, 1f, animationSpec = spring(dampingRatio = 0.75f, stiffness = 450f)) { progress, _ ->
                offset = lerp(start, Offset.Zero, progress)
            }
        }
    }

    fun snapBack() {
        job?.cancel()
        offset = Offset.Zero
        dragging = false
    }
}

@Composable
private fun PlayButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.88f else 1f, spring(dampingRatio = 0.5f, stiffness = 600f), label = "playScale")
    Box(
        modifier.size(76.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .shadow(16.dp, CircleShape)
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.94f))
            .clickable(interactionSource = interaction, indication = ripple(), role = Role.Button, onClick = onClick)
            .semantics { contentDescription = "播放视频" },
        contentAlignment = Alignment.Center,
    ) { Mark(Glyph.Play, Color(0xFF151A26), 34.dp, modifier = Modifier.offset(x = 2.dp)) }
}

@Composable
private fun ViewerTopBar(
    entry: MediaEntry,
    onBack: () -> Unit,
    onMark: () -> Unit,
    onEditTags: () -> Unit,
    onMove: () -> Unit,
    onExport: () -> Unit,
    onRemove: () -> Unit,
    onDetails: () -> Unit,
) {
    val context = LocalContext.current
    Row(
        Modifier.fillMaxWidth()
            .background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.6f), Color.Black.copy(alpha = 0.22f), Color.Transparent)))
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
            .padding(start = 4.dp, end = 4.dp, top = 4.dp, bottom = 24.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconAction(Glyph.Back, "返回", onBack, tint = Color.White)
        Column(Modifier.weight(1f).padding(horizontal = 4.dp)) {
            Text(
                entry.name, color = Color.White, style = MaterialTheme.typography.titleMedium,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            if (entry.tags.isNotEmpty()) {
                TagLine(entry.tags, Color(0xFFD5DCFF))
            } else {
                val detail = buildString {
                    if (entry.video && entry.duration > 0) append(durationLabel(entry.duration)).append(" · ")
                    append(Formatter.formatShortFileSize(context, entry.bytes))
                }
                Text(detail, color = Color.White.copy(alpha = 0.72f), style = MaterialTheme.typography.labelMedium)
            }
        }
        if (entry.local) {
            IconAction(Glyph.Info, "详细信息", onDetails, tint = Color.White)
        } else {
            MediaActions(entry, onMark, onEditTags, onMove, onExport, onRemove, onDetails = onDetails)
        }
    }
}

@Composable
private fun ViewerBottomBar(
    entry: MediaEntry,
    busy: Boolean,
    onMark: () -> Unit,
    onEditTags: () -> Unit,
    onDetails: () -> Unit,
    onExport: () -> Unit,
    onRemove: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth()
            .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.3f), Color.Black.copy(alpha = 0.62f))))
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal))
            .padding(top = 32.dp, bottom = 6.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
    ) {
        if (entry.local) {
            ViewerAction(Glyph.Info, "详情", onDetails)
        } else {
            ViewerAction(
                if (entry.marked) Glyph.HeartFilled else Glyph.Heart, if (entry.marked) "已收藏" else "收藏", onMark,
                tint = if (entry.marked) FavoriteRed else Color.White,
            )
            ViewerAction(Glyph.Tag, "标签", onEditTags)
            ViewerAction(Glyph.Info, "详情", onDetails)
            ViewerAction(Glyph.Export, "导出", onExport, enabled = !busy)
            ViewerAction(Glyph.Trash, "删除", onRemove)
        }
    }
}

@Composable
private fun ViewerAction(glyph: Glyph, label: String, onClick: () -> Unit, enabled: Boolean = true, tint: Color = Color.White) {
    Column(
        Modifier.widthIn(min = 64.dp).clip(RoundedCornerShape(16.dp))
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 6.dp)
            .alpha(if (enabled) 1f else 0.4f),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        AnimatedContent(
            targetState = glyph,
            transitionSpec = {
                (scaleIn(spring(dampingRatio = 0.45f, stiffness = 600f), initialScale = 0.5f) + fadeIn(tween(120))) togetherWith
                    (scaleOut(tween(100), targetScale = 0.5f) + fadeOut(tween(100)))
            },
            label = "viewerActionIcon",
        ) { Mark(it, tint, 24.dp) }
        Spacer(Modifier.height(4.dp))
        Text(label, color = Color.White, style = MaterialTheme.typography.labelMedium)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DetailsSheet(entry: MediaEntry, model: LibraryViewModel, onDismiss: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val context = LocalContext.current
    val details by produceState<MediaDetails?>(null, entry.id) { value = model.details(entry) }
    val kind = when {
        entry.video -> "视频"
        entry.audio -> "音频"
        else -> "图片"
    }
    val size = Formatter.formatFileSize(context, entry.bytes)
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(), containerColor = colors.surfaceContainerLow) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(start = 20.dp, end = 20.dp, bottom = 20.dp)) {
            Text(entry.name, Modifier.padding(horizontal = 4.dp), style = MaterialTheme.typography.titleLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(
                "$kind · $size", Modifier.padding(start = 4.dp, top = 4.dp, bottom = 16.dp),
                color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium,
            )
            SettingsGroup {
                DetailRow(Glyph.Info, "类型", entry.mime)
                DetailRow(Glyph.Storage, "大小", size)
                details?.let { info ->
                    if (info.width != null && info.height != null) DetailRow(Glyph.Display, "尺寸", "${info.width} × ${info.height}")
                    if (info.bitrate != null && info.bitrate > 0) DetailRow(Glyph.Speed, "码率", "${info.bitrate / 1000} kbps")
                }
                if (entry.duration > 0) DetailRow(Glyph.Play, "时长", durationLabel(entry.duration))
                if (entry.imported > 0) {
                    DetailRow(
                        Glyph.Restore, "导入时间",
                        DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(entry.imported)),
                    )
                }
                entry.link?.let { link ->
                    DetailRow(Glyph.Link, "链接", link, onClick = {
                        runCatching {
                            context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(link)))
                        }
                    })
                }
                if (entry.video && entry.covers.isNotEmpty()) DetailRow(Glyph.Stack, "封面", "${entry.covers.size} 张")
                if (entry.local) {
                    DetailRow(Glyph.Folder, "位置", "本机文件，未加入媒体库")
                } else {
                    DetailRow(Glyph.Tag, "标签", entry.tags.joinToString("、") { it.name }.ifEmpty { "无" })
                    DetailRow(if (entry.marked) Glyph.HeartFilled else Glyph.Heart, "收藏", if (entry.marked) "已收藏" else "未收藏")
                }
            }
        }
    }
}

@Composable
private fun DetailRow(glyph: Glyph, label: String, value: String, onClick: (() -> Unit)? = null) {
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().background(colors.groupContainer)
            .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier)
            .padding(horizontal = 16.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Mark(glyph, colors.primary, 20.dp)
        Spacer(Modifier.width(14.dp))
        Text(label, Modifier.width(76.dp), color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
        Text(
            value, Modifier.weight(1f), color = if (onClick != null) colors.primary else Color.Unspecified,
            style = MaterialTheme.typography.bodyMedium, maxLines = 3, overflow = TextOverflow.Ellipsis,
        )
    }
}

/** Light bar icons over the dark viewer, no navigation scrim, and hidden bars while the chrome is tucked away. */
@Composable
internal fun ViewerSystemBars(dark: Boolean, hidden: Boolean) {
    val activity = LocalActivity.current ?: return
    val window = activity.window
    val controller = remember(window) { WindowCompat.getInsetsController(window, window.decorView) }
    DisposableEffect(controller, dark) {
        if (!dark) return@DisposableEffect onDispose { }
        val lightStatus = controller.isAppearanceLightStatusBars
        val lightNavigation = controller.isAppearanceLightNavigationBars
        val contrast = Build.VERSION.SDK_INT >= 29 && window.isNavigationBarContrastEnforced
        controller.isAppearanceLightStatusBars = false
        controller.isAppearanceLightNavigationBars = false
        if (Build.VERSION.SDK_INT >= 29) window.isNavigationBarContrastEnforced = false
        onDispose {
            controller.isAppearanceLightStatusBars = lightStatus
            controller.isAppearanceLightNavigationBars = lightNavigation
            if (Build.VERSION.SDK_INT >= 29) window.isNavigationBarContrastEnforced = contrast
        }
    }
    DisposableEffect(controller, hidden) {
        if (!hidden) return@DisposableEffect onDispose { }
        val behavior = controller.systemBarsBehavior
        controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller.hide(WindowInsetsCompat.Type.systemBars())
        onDispose {
            controller.show(WindowInsetsCompat.Type.systemBars())
            controller.systemBarsBehavior = behavior
        }
    }
}

@Composable
internal fun MediaActions(
    entry: MediaEntry,
    onMark: () -> Unit,
    onEditTags: () -> Unit,
    onMove: () -> Unit,
    onExport: () -> Unit,
    onRemove: () -> Unit,
    onMenuChange: (Boolean) -> Unit = {},
    onDetails: (() -> Unit)? = null,
) {
    var expanded by remember { mutableStateOf(false) }
    val colors = MaterialTheme.colorScheme
    fun setMenu(visible: Boolean) {
        expanded = visible
        onMenuChange(visible)
    }
    Box {
        IconAction(Glyph.More, "媒体操作", { setMenu(true) }, tint = Color.White)
        DropdownMenu(
            expanded, { setMenu(false) },
            shape = RoundedCornerShape(18.dp),
            containerColor = colors.surfaceContainerHigh,
        ) {
            @Composable
            fun item(glyph: Glyph, label: String, destructive: Boolean = false, action: () -> Unit) {
                val tint = if (destructive) colors.error else colors.onSurface
                DropdownMenuItem(
                    text = { Text(label, color = tint) },
                    leadingIcon = { Mark(glyph, if (destructive) colors.error else colors.onSurfaceVariant, 21.dp) },
                    onClick = {
                        setMenu(false)
                        action()
                    },
                )
            }
            item(if (entry.marked) Glyph.HeartFilled else Glyph.Heart, if (entry.marked) "取消收藏" else "收藏", action = onMark)
            item(Glyph.Tag, "收藏与标签", action = onEditTags)
            item(Glyph.Folder, "移出原件", action = onMove)
            item(Glyph.Export, "导出原件", action = onExport)
            if (onDetails != null) item(Glyph.Info, "详细信息", action = onDetails)
            HorizontalDivider(Modifier.padding(vertical = 4.dp), color = colors.outlineVariant)
            item(Glyph.Trash, "从媒体库删除", destructive = true, action = onRemove)
        }
    }
}

/**
 * Streams a decrypted original to Media3. With no [fixed] entry the item is looked up from its `vault:<id>` URI,
 * which is how the background playback service opens tracks.
 */
@androidx.annotation.OptIn(UnstableApi::class)
internal class VaultDataSource(private val library: MediaLibrary, private val fixed: MediaEntry? = null) : BaseDataSource(false) {
    private var source: SeekableByteChannel? = null
    private var currentUri: Uri? = null
    private var remaining = 0L

    override fun open(spec: DataSpec): Long {
        transferInitializing(spec)
        val entry = fixed ?: spec.uri.schemeSpecificPart?.let(library::mediaEntry)
            ?: throw DataSourceException(PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND)
        if (spec.position > entry.bytes) {
            throw DataSourceException(PlaybackException.ERROR_CODE_IO_READ_POSITION_OUT_OF_RANGE)
        }
        try {
            source = library.channel(entry)
            source?.position(spec.position)
            val available = entry.bytes - spec.position
            remaining = if (spec.length == C.LENGTH_UNSET.toLong()) available else minOf(available, spec.length)
            currentUri = spec.uri
            transferStarted(spec)
            return if (spec.length == C.LENGTH_UNSET.toLong()) remaining else spec.length
        } catch (error: Exception) {
            close()
            throw IOException("Cannot open the private media stream", error)
        }
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (length == 0) return 0
        if (remaining == 0L) return C.RESULT_END_OF_INPUT
        val input = source ?: throw IOException("The private media stream is closed")
        val count = input.read(ByteBuffer.wrap(buffer, offset, minOf(remaining, length.toLong()).toInt()))
        if (count < 0) throw EOFException("The private media stream ended early")
        remaining -= count
        bytesTransferred(count)
        return count
    }

    override fun getUri() = currentUri

    override fun close() {
        try {
            source?.close()
        } finally {
            source = null
            remaining = 0L
            if (currentUri != null) {
                currentUri = null
                transferEnded()
            }
        }
    }
}
