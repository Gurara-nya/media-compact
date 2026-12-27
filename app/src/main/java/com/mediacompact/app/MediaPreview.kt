package com.mediacompact.app

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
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
import androidx.compose.animation.core.animateDpAsState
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
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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
import androidx.compose.runtime.mutableStateMapOf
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
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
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
import kotlinx.coroutines.delay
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

/**
 * Full-screen viewer driven by a single continuous [Animatable] hero morph directly from/to [TileRegistry] bounds.
 * Eliminates dual-node SharedTransitionLayout overlay swaps so opening, closing, and horizontal paging never flicker.
 */
@Composable
internal fun MediaViewer(
    opened: MediaEntry?,
    items: List<MediaEntry>,
    canLoadMore: Boolean,
    busy: Boolean,
    model: LibraryViewModel,
    registry: TileRegistry? = null,
    section: String? = null,
    onOpen: (MediaEntry) -> Unit,
    onClose: () -> Unit,
    onMove: (MediaEntry) -> Unit,
    onRemove: (MediaEntry) -> Unit,
    onExport: (MediaEntry) -> Unit,
    onEditTags: (MediaEntry) -> Unit,
    onRename: ((MediaEntry) -> Unit)? = null,
    onShare: ((MediaEntry) -> Unit)? = null,
    onOpenLink: ((String) -> Unit)? = null,
    onPlayAsAudio: ((MediaEntry, Long, Float) -> Unit)? = null,
) {
    val last = remember { arrayOfNulls<MediaEntry>(1) }
    if (opened != null) last[0] = opened
    val current = opened ?: last[0] ?: return
    val morph = remember { Animatable(0f) }
    var closing by remember { mutableStateOf(false) }
    var settledOpen by remember { mutableStateOf(false) }
    val entered = !closing && settledOpen
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val density = LocalDensity.current
    val useSideInspector = LocalWindowMetrics.current.useViewerSideInspector

    LaunchedEffect(Unit) {
        morph.animateTo(1f, spring(dampingRatio = 0.90f, stiffness = 420f))
        if (!closing) settledOpen = true
    }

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
    val rotations = remember { mutableStateMapOf<String, Int>() }
    var slideshowSec by remember { mutableIntStateOf(0) }
    val openedState = rememberUpdatedState(opened)
    val openAction = rememberUpdatedState(onOpen)
    val closeAction = rememberUpdatedState(onClose)
    val shown = pages.getOrNull(pager.currentPage) ?: current

    fun requestClose() {
        if (closing) return
        closing = true
        detailsFor = null
        slideshowSec = 0
        scope.launch {
            morph.animateTo(
                targetValue = 0f,
                animationSpec = spring(dampingRatio = 0.98f, stiffness = 480f, visibilityThreshold = 0.002f),
            )
            closeAction.value()
        }
    }

    // The settled page is the opened entry; list changes (deletes, unmarking under a filter) move to a neighbour.
    LaunchedEffect(pager) {
        snapshotFlow {
            val list = pagesState.value
            if (list.isEmpty()) null else list[pager.settledPage.coerceIn(0, list.lastIndex)]
        }.collect { entry ->
            if (closing) return@collect
            when {
                entry == null -> closeAction.value()
                entry.id != openedState.value?.id -> openAction.value(entry)
            }
        }
    }
    LaunchedEffect(opened?.id) {
        val id = opened?.id ?: return@LaunchedEffect
        val index = pagesState.value.indexOfFirst { it.id == id }
        if (index >= 0 && index != pager.currentPage && index != pager.settledPage && index != pager.targetPage && !pager.isScrollInProgress) {
            pager.scrollToPage(index)
        }
    }
    LaunchedEffect(pager.currentPage, pages.size, canLoadMore) {
        if (canLoadMore && pager.currentPage >= pages.size - 4) model.loadMore()
    }
    LaunchedEffect(pager.settledPage) {
        val id = pagesState.value.getOrNull(pager.settledPage)?.id
        zooms.forEach { (key, zoom) -> if (key != id) zoom.snapToIdentity() }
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
            requestClose()
        } catch (error: CancellationException) {
            backDragging = false
            back = 0f
            throw error
        }
    }
    BackHandler(enabled = !closing && zoomed) { zoomOf(shown.id).reset(scope) }
    BackHandler(enabled = closing) { }

    val backAnimated = animateFloatAsState(back, if (backDragging) snap() else spring(stiffness = 500f), label = "viewerBack")
    val backShift = with(density) { 28.dp.toPx() }
    val pageOffset: () -> Offset = remember(backShift) {
        {
            val sign = if (backEdge == BackEventCompat.EDGE_LEFT) 1f else -1f
            dismiss.offset + Offset(sign * backShift * backAnimated.value, 0f)
        }
    }
    val pageScale: () -> Float = remember { { dismiss.scale * (1f - 0.12f * backAnimated.value) } }
    val playerActive = playingId == shown.id && settledOpen && !closing
    LaunchedEffect(playerActive, closing) {
        if ((playerActive || closing) && slideshowSec > 0) slideshowSec = 0
    }
    LaunchedEffect(slideshowSec, pager.settledPage, playerActive, zoomed, dismiss.dragging, pages.size) {
        if (slideshowSec > 0 && !playerActive && !zoomed && !dismiss.dragging && pages.size > 1) {
            delay(slideshowSec * 1_000L)
            val nextPage = (pager.currentPage + 1) % pages.size
            pager.animateScrollToPage(nextPage, animationSpec = spring(dampingRatio = 0.9f, stiffness = 280f))
        }
    }
    // The backdrop fade drives the system bars too, so their colours flip when the screen is half dark, not before.
    val backdropAlpha by remember {
        derivedStateOf {
            (morph.value * (1f - dismiss.fraction) * (1f - 0.4f * backAnimated.value)).coerceIn(0f, 1f)
        }
    }
    val darkBars by remember { derivedStateOf { backdropAlpha > 0.5f } }
    ViewerSystemBars(dark = darkBars, hidden = !closing && !chrome && !playerActive)

    fun mark(entry: MediaEntry) {
        if (entry.local) return
        haptics.performHapticFeedback(if (entry.marked) HapticFeedbackType.ToggleOff else HapticFeedbackType.ToggleOn)
        model.toggleMarked(entry)
    }

    val toggleDetails: (MediaEntry) -> Unit = { target ->
        detailsFor = if (useSideInspector && detailsFor != null) null else target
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
                .graphicsLayer { alpha = backdropAlpha }
                .background(Color.Black),
        )
        Row(Modifier.fillMaxSize()) {
            Box(Modifier.weight(1f).fillMaxHeight()) {
                HorizontalPager(
                    state = pager,
                    modifier = Modifier.fillMaxSize(),
                    beyondViewportPageCount = 1,
                    pageSpacing = 16.dp,
                    userScrollEnabled = !closing && settledOpen && !playerActive && !dismiss.dragging,
                    key = { index -> pagesState.value.getOrNull(index)?.id ?: index },
                ) { index ->
                    val entry = pagesState.value.getOrNull(index) ?: return@HorizontalPager
                    val isHero = entry.id == shown.id
                    val nearCurrent = abs(index - pager.currentPage) <= 1
                    val videoMounted = entry.video && playingId == entry.id && settledOpen && isHero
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
                        val keyInGrid = tileKey(section, entry.id)
                        ViewerPage(
                            entry = entry,
                            model = model,
                            isHero = isHero,
                            nearCurrent = nearCurrent,
                            settledOpen = settledOpen,
                            closing = closing,
                            morphProgress = { if (isHero) morph.value else 1f },
                            tileBounds = { if (isHero) registry?.visualBoundsOf(keyInGrid) else null },
                            tileCorner = { registry?.cornerOf(keyInGrid) ?: 14.dp },
                            zoom = zoomOf(entry.id),
                            rotationDegrees = rotations[entry.id] ?: 0,
                            dismiss = dismiss,
                            backProgress = { backAnimated.value },
                            offset = pageOffset,
                            scale = pageScale,
                            gestures = !closing && !videoMounted,
                            videoMounted = videoMounted,
                            onTap = { chrome = !chrome },
                            onDetails = { toggleDetails(entry) },
                            onDismissed = ::requestClose,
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
                                    closing = closing,
                                    onOpen = { target ->
                                        playingId = target.id
                                        openAction.value(target)
                                    },
                                    onClose = ::requestClose,
                                    onMove = { onMove(entry) },
                                    onRemove = { onRemove(entry) },
                                    onExport = { onExport(entry) },
                                    onEditTags = { onEditTags(entry) },
                                    onRename = onRename?.let { action -> { action(entry) } },
                                    onShare = onShare?.let { action -> { action(entry) } },
                                    onPlayAsAudio = onPlayAsAudio?.let { action -> { posMs, spd -> action(entry, posMs, spd) } },
                                    poster = poster,
                                )
                            },
                        )
                    }
                }

                val showChrome = chrome && !playerActive && !dismiss.dragging && !closing
                val chromeEntrance = Modifier.graphicsLayer {
                    val morphFade = ((morph.value - 0.52f) / 0.48f).coerceIn(0f, 1f)
                    alpha = morphFade * (1f - backAnimated.value * 3f).coerceIn(0f, 1f)
                }
                androidx.compose.animation.AnimatedVisibility(
                    visible = showChrome,
                    modifier = Modifier.align(Alignment.TopCenter).then(chromeEntrance),
                    enter = fadeIn(tween(200)) + slideInVertically(tween(280, easing = Motion.EmphasizedDecelerate)) { -it / 3 },
                    exit = fadeOut(tween(140)) + slideOutVertically(tween(200, easing = Motion.EmphasizedAccelerate)) { -it / 3 },
                    label = "viewerTop",
                ) {
                    ViewerTopBar(
                        entry = shown,
                        pageIndex = pager.currentPage,
                        pageCount = pages.size,
                        slideshowSec = slideshowSec,
                        onSlideshowChange = { sec ->
                            slideshowSec = sec
                            if (sec > 0) chrome = false
                        },
                        onRotate = if (!shown.video) {
                            {
                                haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                                rotations[shown.id] = ((rotations[shown.id] ?: 0) + 90) % 360
                            }
                        } else null,
                        onBack = ::requestClose,
                        onMark = { mark(shown) },
                        onEditTags = { onEditTags(shown) },
                        onRename = onRename?.let { action -> { action(shown) } },
                        onShare = onShare?.let { action -> { action(shown) } },
                        onMove = { onMove(shown) },
                        onExport = { onExport(shown) },
                        onRemove = { onRemove(shown) },
                        onDetails = { toggleDetails(shown) },
                    )
                }
                androidx.compose.animation.AnimatedVisibility(
                    visible = slideshowSec > 0 && !showChrome && !closing,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
                        .padding(top = 12.dp, end = 14.dp),
                    enter = fadeIn(tween(180)) + scaleIn(initialScale = 0.86f),
                    exit = fadeOut(tween(140)) + scaleOut(targetScale = 0.86f),
                    label = "slideshowPill",
                ) {
                    Surface(
                        onClick = {
                            slideshowSec = 0
                            chrome = true
                        },
                        color = Color.Black.copy(alpha = 0.56f),
                        contentColor = Color.White,
                        shape = CircleShape,
                    ) {
                        Row(Modifier.padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Mark(Glyph.Slideshow, Color(0xFFB5C3FF), 15.dp)
                            Spacer(Modifier.width(6.dp))
                            Text("幻灯片 ${slideshowSec}s", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
                androidx.compose.animation.AnimatedVisibility(
                    visible = showChrome,
                    modifier = Modifier.align(Alignment.BottomCenter).then(chromeEntrance),
                    enter = fadeIn(tween(200)) + slideInVertically(tween(280, easing = Motion.EmphasizedDecelerate)) { it / 3 },
                    exit = fadeOut(tween(160)) + slideOutVertically(tween(220, easing = Motion.EmphasizedAccelerate)) { it / 3 },
                    label = "viewerBottom",
                ) {
                    ViewerBottomBar(
                        entry = shown,
                        pages = pages,
                        currentPage = pager.currentPage,
                        model = model,
                        busy = busy,
                        inspectorActive = useSideInspector && detailsFor != null,
                        onSelectPage = { idx ->
                            if (idx != pager.currentPage && idx in pages.indices) {
                                haptics.performHapticFeedback(HapticFeedbackType.SegmentFrequentTick)
                                scope.launch { pager.animateScrollToPage(idx) }
                            }
                        },
                        onOpenLink = onOpenLink,
                        onMark = { mark(shown) },
                        onEditTags = { onEditTags(shown) },
                        onShare = onShare?.let { action -> { action(shown) } },
                        onDetails = { toggleDetails(shown) },
                        onExport = { onExport(shown) },
                        onRemove = { onRemove(shown) },
                    )
                }
            }

            AnimatedVisibility(
                visible = useSideInspector && detailsFor != null && !closing,
                enter = slideInHorizontally(spring(dampingRatio = 0.85f, stiffness = 420f)) { it } + fadeIn(tween(180)),
                exit = slideOutHorizontally(tween(200, easing = Motion.EmphasizedAccelerate)) { it } + fadeOut(tween(150)),
                label = "sideInspector",
            ) {
                DetailsSidePanel(
                    entry = shown,
                    model = model,
                    onClose = { detailsFor = null },
                )
            }
        }
    }
    if (!useSideInspector) {
        detailsFor?.let { entry ->
            val currentEntry = pages.firstOrNull { it.id == entry.id } ?: entry
            DetailsSheet(currentEntry, model) { detailsFor = null }
        }
    }
}

private sealed interface FullImage {
    data object None : FullImage
    data object Failed : FullImage
    data class Ready(val bitmap: Bitmap) : FullImage
}

@Composable
private fun ViewerPage(
    entry: MediaEntry,
    model: LibraryViewModel,
    isHero: Boolean,
    nearCurrent: Boolean,
    settledOpen: Boolean,
    closing: Boolean,
    morphProgress: () -> Float,
    tileBounds: () -> Rect?,
    tileCorner: () -> Dp,
    zoom: ZoomState,
    rotationDegrees: Int,
    dismiss: DismissState,
    backProgress: () -> Float,
    offset: () -> Offset,
    scale: () -> Float,
    gestures: Boolean,
    videoMounted: Boolean,
    onTap: () -> Unit,
    onDetails: () -> Unit,
    onDismissed: () -> Unit,
    onThreshold: () -> Unit,
    onPlay: () -> Unit,
    player: (@Composable (poster: @Composable () -> Unit) -> Unit)?,
) {
    val scope = rememberCoroutineScope()
    val initialThumb = remember(entry.id) { model.cachedFrame(entry) ?: model.cachedThumbnail(entry) }
    val thumbnail by produceState(initialThumb, entry.id) {
        if (value == null) value = model.frame(entry) ?: model.thumbnail(entry)
    }
    // For stacked videos, pre-warm and retain the cover bitmap so open/close crossfades seamlessly with the grid tile.
    val coverBitmap by produceState(
        remember(entry.id, entry.cover) { if (entry.cover != null) model.cachedThumbnail(entry) else null },
        entry.id,
        entry.cover,
    ) {
        if (entry.cover != null && value == null) value = model.thumbnail(entry)
    }

    // Pre-decode full-resolution images for both the active page and immediate neighbours, and NEVER discard
    // an already-decoded bitmap when closing starts so close transitions stay 100% crisp and flicker-free.
    val cachedSharp = remember(entry.id) { if (!entry.video) model.cachedPicture(entry) else null }
    var full by remember(entry.id) {
        mutableStateOf<FullImage>(cachedSharp?.let { FullImage.Ready(it) } ?: FullImage.None)
    }
    val wantFull = !entry.video && nearCurrent && (settledOpen || cachedSharp != null)
    LaunchedEffect(entry.id, wantFull) {
        if (wantFull && full is FullImage.None) {
            full = model.picture(entry)?.let { FullImage.Ready(it) } ?: FullImage.Failed
        }
    }

    val sharp = (full as? FullImage.Ready)?.bitmap
    val sharpAlpha = remember(entry.id) { Animatable(if (cachedSharp != null) 1f else 0f) }
    LaunchedEffect(sharp != null) {
        if (sharp != null && sharpAlpha.value < 1f) {
            sharpAlpha.animateTo(1f, tween(110))
        }
    }

    // Lock the aspect ratio from the first available bitmap so sub-pixel rounding between 480px and 2304px never shifts layout.
    var lockedRatio by remember(entry.id) {
        val ref = initialThumb ?: cachedSharp
        mutableFloatStateOf(ref?.let { it.width.toFloat() / it.height.coerceAtLeast(1) }?.takeIf { it.isFinite() && it > 0f } ?: 0f)
    }
    val liveRef = thumbnail ?: sharp
    if (lockedRatio <= 0f && liveRef != null) {
        val computed = liveRef.width.toFloat() / liveRef.height.coerceAtLeast(1)
        if (computed.isFinite() && computed > 0f) lockedRatio = computed
    }
    val ratio = if (lockedRatio > 0f) lockedRatio else 1f

    val thumbImage = remember(thumbnail) { thumbnail?.asImageBitmap() }
    val sharpImage = remember(sharp) { sharp?.asImageBitmap() }
    val coverImage = remember(coverBitmap) { coverBitmap?.asImageBitmap() }
    val animatedRotation by animateFloatAsState(
        rotationDegrees.toFloat(),
        spring(dampingRatio = 0.78f, stiffness = 420f),
        label = "viewerPageRotation",
    )

    var stageOrigin by remember { mutableStateOf(Offset.Zero) }
    val p = morphProgress().coerceIn(0f, 1.05f)
    val clampedP = p.coerceIn(0f, 1f)
    val dragFraction = maxOf(dismiss.fraction, backProgress())
    val settledCorner = (16f * dragFraction).dp
    val liveCorner = if (clampedP >= 0.999f) {
        settledCorner
    } else {
        lerpFloat(tileCorner().value, settledCorner.value, clampedP).coerceAtLeast(0f).dp
    }
    val missingTileFade = if (clampedP < 0.999f && tileBounds() == null) clampedP else 1f

    Box(
        Modifier.fillMaxSize()
            .onPlaced { stageOrigin = it.positionInRoot() }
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
    ) {
        Box(
            Modifier
                .heroMediaLayout(
                    ratio = ratio,
                    isHero = isHero,
                    morphProgress = morphProgress,
                    stageOrigin = { stageOrigin },
                    tileBounds = tileBounds,
                    offset = offset,
                    scale = scale,
                    onFittedSize = { zoom.content = it },
                )
                .graphicsLayer {
                    val zoomBlend = clampedP
                    scaleX = 1f + (zoom.scale - 1f) * zoomBlend
                    scaleY = 1f + (zoom.scale - 1f) * zoomBlend
                    translationX = zoom.offset.x * zoomBlend
                    translationY = zoom.offset.y * zoomBlend
                    rotationZ = animatedRotation * zoomBlend
                    alpha = missingTileFade
                }
                .clip(SquircleShape(liveCorner)),
        ) {
            val hideThumb = sharpImage != null && sharpAlpha.value >= 0.999f
            if (thumbImage != null && !hideThumb) {
                Image(thumbImage, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            }
            if (sharpImage != null) {
                Image(
                    sharpImage,
                    entry.name,
                    Modifier.fillMaxSize().graphicsLayer { alpha = sharpAlpha.value },
                    contentScale = ContentScale.Crop,
                )
            }
            if (coverImage != null && entry.video && clampedP < 0.98f) {
                val coverAlpha = (1f - (clampedP * 1.45f)).coerceIn(0f, 1f)
                if (coverAlpha > 0.005f) {
                    Image(
                        coverImage,
                        null,
                        Modifier.fillMaxSize().graphicsLayer { alpha = coverAlpha },
                        contentScale = ContentScale.Crop,
                    )
                }
            }
            if (thumbImage == null && sharpImage == null && coverImage == null) {
                Box(Modifier.fillMaxSize().background(Color.White.copy(alpha = 0.06f)), contentAlignment = Alignment.Center) {
                    Mark(if (entry.video) Glyph.Video else Glyph.Image, Color.White.copy(alpha = 0.5f), 40.dp)
                }
            }
        }
        if (entry.video && !videoMounted && !closing) {
            val playAlpha = ((clampedP - 0.65f) / 0.35f).coerceIn(0f, 1f)
            if (playAlpha > 0.01f) {
                PlayButton(
                    onClick = onPlay,
                    modifier = Modifier.align(Alignment.Center).graphicsLayer {
                        alpha = playAlpha
                        val s = 0.72f + 0.28f * playAlpha
                        scaleX = s
                        scaleY = s
                    },
                )
            }
        }
        if (videoMounted && player != null) {
            val videoAlpha = if (closing) ((clampedP - 0.35f) / 0.65f).coerceIn(0f, 1f) else 1f
            if (videoAlpha > 0.01f) {
                Box(
                    Modifier
                        .then(if (isHero) Modifier.pageTransform(offset, scale) else Modifier)
                        .fillMaxSize()
                        .graphicsLayer { alpha = videoAlpha },
                ) {
                    player {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Box(Modifier.aspectRatio(ratio)) {
                                if (thumbImage != null) Image(thumbImage, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                            }
                        }
                    }
                }
            }
        }
        if (full is FullImage.Failed && !closing) {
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

/**
 * Direct single-node hero layout interpolating smoothly between the grid tile's exact [Rect] (at `morph = 0`)
 * and the aspect-fitted viewer stage [Rect] (at `morph = 1`), with drag-to-dismiss offset & scale baked in.
 */
private fun Modifier.heroMediaLayout(
    ratio: Float,
    isHero: Boolean,
    morphProgress: () -> Float,
    stageOrigin: () -> Offset,
    tileBounds: () -> Rect?,
    offset: () -> Offset,
    scale: () -> Float,
    onFittedSize: (Size) -> Unit,
): Modifier = layout { measurable, constraints ->
    val stageW = constraints.maxWidth.toFloat().coerceAtLeast(1f)
    val stageH = constraints.maxHeight.toFloat().coerceAtLeast(1f)
    val safeRatio = if (ratio.isFinite() && ratio > 0f) ratio else 1f
    val fitW: Float
    val fitH: Float
    if (stageW / stageH > safeRatio) {
        fitH = stageH
        fitW = stageH * safeRatio
    } else {
        fitW = stageW
        fitH = stageW / safeRatio
    }
    onFittedSize(Size(fitW, fitH))

    val s = if (isHero) scale().coerceIn(0.2f, 1f) else 1f
    val shift = if (isHero) offset() else Offset.Zero
    val endW = fitW * s
    val endH = fitH * s
    val endLeft = (stageW - endW) / 2f + shift.x
    val endTop = (stageH - endH) / 2f + shift.y
    val endRect = Rect(endLeft, endTop, endLeft + endW, endTop + endH)

    val p = if (isHero) morphProgress() else 1f
    val targetRect = if (p >= 0.999f) {
        endRect
    } else {
        val tile = tileBounds()
        if (tile != null) {
            val origin = stageOrigin()
            val startRect = tile.translate(-origin.x, -origin.y)
            lerp(startRect, endRect, p)
        } else {
            val shrink = 0.84f + 0.16f * p.coerceIn(0f, 1f)
            val w = endW * shrink
            val h = endH * shrink
            val cx = endRect.center.x
            val cy = endRect.center.y
            Rect(cx - w / 2f, cy - h / 2f, cx + w / 2f, cy + h / 2f)
        }
    }

    val boxW = targetRect.width.roundToInt().coerceAtLeast(1)
    val boxH = targetRect.height.roundToInt().coerceAtLeast(1)
    val placeable = measurable.measure(Constraints.fixed(boxW, boxH))
    layout(constraints.maxWidth, constraints.maxHeight) {
        placeable.place(targetRect.left.roundToInt(), targetRect.top.roundToInt())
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
    val scale by animateFloatAsState(if (pressed) 0.90f else 1f, spring(dampingRatio = 0.5f, stiffness = 600f), label = "playScale")
    val corner by animateDpAsState(if (pressed) 24.dp else 38.dp, spring(dampingRatio = 0.65f, stiffness = 540f), label = "playCorner")
    Box(
        modifier.size(76.dp)
            .elasticPress(maxScale = 1.09f, pull = 3.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .shadow(16.dp, SquircleShape(corner))
            .clip(SquircleShape(corner))
            .background(Color.White.copy(alpha = 0.94f))
            .clickable(interactionSource = interaction, indication = ripple(), role = Role.Button, onClick = onClick)
            .semantics { contentDescription = "播放视频" },
        contentAlignment = Alignment.Center,
    ) { Mark(Glyph.Play, Color(0xFF151A26), 34.dp, modifier = Modifier.offset(x = 2.dp)) }
}

@Composable
private fun ViewerTopBar(
    entry: MediaEntry,
    pageIndex: Int,
    pageCount: Int,
    slideshowSec: Int,
    onSlideshowChange: (Int) -> Unit,
    onRotate: (() -> Unit)?,
    onBack: () -> Unit,
    onMark: () -> Unit,
    onEditTags: () -> Unit,
    onRename: (() -> Unit)?,
    onShare: (() -> Unit)?,
    onMove: () -> Unit,
    onExport: () -> Unit,
    onRemove: () -> Unit,
    onDetails: () -> Unit,
) {
    val context = LocalContext.current
    var slideshowMenu by remember { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth()
            .background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.65f), Color.Black.copy(alpha = 0.24f), Color.Transparent)))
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
                    if (pageCount > 1) append("${pageIndex + 1} / $pageCount · ")
                    if (entry.video && entry.duration > 0) append(durationLabel(entry.duration)).append(" · ")
                    append(Formatter.formatShortFileSize(context, entry.bytes))
                }
                Text(
                    detail,
                    color = Color.White.copy(alpha = 0.72f),
                    style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                )
            }
        }
        if (onRotate != null) {
            IconAction(Glyph.Rotate, "旋转图片", onRotate, tint = Color.White, size = 44.dp, iconSize = 21.dp)
        }
        if (pageCount > 1 && !entry.video) {
            Box {
                IconAction(
                    Glyph.Slideshow,
                    "幻灯片联播",
                    { slideshowMenu = true },
                    tint = if (slideshowSec > 0) Color(0xFFB5C3FF) else Color.White,
                    size = 44.dp,
                    iconSize = 21.dp,
                )
                val slideEntries = buildList {
                    add(PopupEntry.Header("幻灯片自动切换"))
                    listOf(3, 5, 8).forEach { sec ->
                        add(
                            PopupEntry.Item(
                                label = "每 $sec 秒切换一张",
                                glyph = Glyph.Slideshow,
                                selected = slideshowSec == sec,
                                onClick = { onSlideshowChange(sec) },
                            ),
                        )
                    }
                    if (slideshowSec > 0) {
                        add(PopupEntry.Divider)
                        add(
                            PopupEntry.Item(
                                label = "停止幻灯片",
                                glyph = Glyph.Close,
                                destructive = true,
                                onClick = { onSlideshowChange(0) },
                            ),
                        )
                    }
                }
                AnchoredPopupMenu(slideshowMenu, { slideshowMenu = false }, slideEntries, darkThemeOverride = true)
            }
        }
        if (entry.local) {
            IconAction(Glyph.Info, "详细信息", onDetails, tint = Color.White)
        } else {
            MediaActions(
                entry = entry,
                onMark = onMark,
                onEditTags = onEditTags,
                onMove = onMove,
                onExport = onExport,
                onRemove = onRemove,
                onDetails = onDetails,
                onRename = onRename,
                onShare = onShare,
            )
        }
    }
}

@Composable
private fun ViewerBottomBar(
    entry: MediaEntry,
    pages: List<MediaEntry>,
    currentPage: Int,
    model: LibraryViewModel,
    busy: Boolean,
    inspectorActive: Boolean = false,
    onSelectPage: (Int) -> Unit,
    onOpenLink: ((String) -> Unit)?,
    onMark: () -> Unit,
    onEditTags: () -> Unit,
    onShare: (() -> Unit)?,
    onDetails: () -> Unit,
    onExport: () -> Unit,
    onRemove: () -> Unit,
) {
    Column(
        Modifier.fillMaxWidth()
            .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.42f), Color.Black.copy(alpha = 0.78f))))
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal))
            .padding(top = 24.dp, bottom = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        val link = entry.link
        if (link != null && onOpenLink != null) {
            Surface(
                onClick = { onOpenLink(link) },
                color = Color.White.copy(alpha = 0.16f),
                contentColor = Color.White,
                shape = CircleShape,
                modifier = Modifier
                    .padding(bottom = 10.dp)
                    .elasticPress(maxScale = 1.05f, pull = 2.dp),
            ) {
                Row(
                    Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Mark(Glyph.Link, Color(0xFFB5C3FF), 15.dp)
                    Spacer(Modifier.width(6.dp))
                    Text(linkTitle(link), style = MaterialTheme.typography.labelLarge)
                    Spacer(Modifier.width(4.dp))
                    Mark(Glyph.External, Color.White.copy(alpha = 0.7f), 14.dp)
                }
            }
        }
        if (pages.size > 1) {
            ViewerFilmstrip(
                pages = pages,
                currentIndex = currentPage,
                model = model,
                onSelect = onSelectPage,
            )
            Spacer(Modifier.height(8.dp))
        }
        Row(
            Modifier.widthIn(max = 620.dp).fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
        ) {
            if (entry.local) {
                if (onShare != null) ViewerAction(Glyph.Share, "分享", onShare)
                ViewerAction(
                    Glyph.Info,
                    "详情",
                    onDetails,
                    tint = if (inspectorActive) Color(0xFFB5C3FF) else Color.White,
                )
            } else {
                ViewerAction(
                    if (entry.marked) Glyph.HeartFilled else Glyph.Heart,
                    if (entry.marked) "已收藏" else "收藏",
                    onMark,
                    tint = if (entry.marked) FavoriteRed else Color.White,
                )
                ViewerAction(Glyph.Tag, "标签", onEditTags)
                if (onShare != null) ViewerAction(Glyph.Share, "分享", onShare)
                ViewerAction(
                    Glyph.Info,
                    "详情",
                    onDetails,
                    tint = if (inspectorActive) Color(0xFFB5C3FF) else Color.White,
                )
                ViewerAction(Glyph.Export, "导出", onExport, enabled = !busy)
                ViewerAction(Glyph.Trash, "删除", onRemove)
            }
        }
    }
}

@Composable
private fun ViewerFilmstrip(
    pages: List<MediaEntry>,
    currentIndex: Int,
    model: LibraryViewModel,
    onSelect: (Int) -> Unit,
) {
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = (currentIndex - 3).coerceAtLeast(0))
    LaunchedEffect(currentIndex) {
        val visible = listState.layoutInfo.visibleItemsInfo
        val target = (currentIndex - (visible.size / 2).coerceAtLeast(2)).coerceAtLeast(0)
        if (visible.none { it.index == currentIndex } || abs((visible.firstOrNull()?.index ?: 0) - target) > 1) {
            listState.animateScrollToItem(target)
        }
    }
    LazyRow(
        state = listState,
        contentPadding = PaddingValues(horizontal = 20.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().height(44.dp),
    ) {
        itemsIndexed(pages, key = { _, item -> item.id }) { idx, item ->
            val active = idx == currentIndex
            val width by animateDpAsState(
                if (active) 44.dp else 28.dp,
                spring(dampingRatio = 0.76f, stiffness = 520f),
                label = "filmstripW",
            )
            val height by animateDpAsState(
                if (active) 40.dp else 34.dp,
                spring(dampingRatio = 0.76f, stiffness = 520f),
                label = "filmstripH",
            )
            val thumb by produceState(remember(item.id, item.cover) { model.cachedThumbnail(item) }, item.id, item.cover) {
                if (value == null && item.previewable) value = model.thumbnail(item)
            }
            val shape = SquircleShape(9.dp)
            Box(
                Modifier
                    .size(width = width, height = height)
                    .graphicsLayer { alpha = if (active) 1f else 0.56f }
                    .clip(shape)
                    .background(Color.White.copy(alpha = 0.14f))
                    .then(if (active) Modifier.border(1.8.dp, Color.White, shape) else Modifier)
                    .clickable(role = Role.Button, onClickLabel = item.name) { onSelect(idx) },
                contentAlignment = Alignment.Center,
            ) {
                val painted = remember(thumb) { thumb?.asImageBitmap() }
                if (painted != null) {
                    Image(painted, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                } else {
                    Mark(if (item.video) Glyph.Video else Glyph.Image, Color.White.copy(alpha = 0.7f), 14.dp)
                }
                if (item.video) {
                    Box(
                        Modifier
                            .size(16.dp)
                            .background(Color.Black.copy(alpha = 0.45f), CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Mark(Glyph.Play, Color.White, 9.dp)
                    }
                }
            }
        }
    }
}

@Composable
private fun ViewerAction(glyph: Glyph, label: String, onClick: () -> Unit, enabled: Boolean = true, tint: Color = Color.White) {
    Column(
        Modifier
            .widthIn(min = 54.dp)
            .elasticPress(enabled = enabled, maxScale = 1.1f, pull = 2.dp)
            .clip(SquircleShape(14.dp))
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 6.dp)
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
        ) { Mark(it, tint, 23.dp) }
        Spacer(Modifier.height(3.dp))
        Text(label, color = Color.White, style = MaterialTheme.typography.labelMedium)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DetailsSheet(entry: MediaEntry, model: LibraryViewModel, onDismiss: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val context = LocalContext.current
    val clipboard = remember { context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager }
    val details by produceState<MediaDetails?>(null, entry.id) { value = model.details(entry) }
    val kind = when {
        entry.video -> "视频"
        entry.audio -> "音频"
        else -> "图片"
    }
    val size = Formatter.formatFileSize(context, entry.bytes)

    fun copyText(label: String, text: String) {
        clipboard?.setPrimaryClip(ClipData.newPlainText(label, text))
        model.notify("已复制$label")
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(),
        sheetMaxWidth = 560.dp,
        shape = SquircleShape(topStart = 30.dp, topEnd = 30.dp, bottomEnd = 0.dp, bottomStart = 0.dp),
        containerColor = colors.surfaceContainerLow,
    ) {
        DetailsContentBody(entry = entry, model = model, modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(start = 20.dp, end = 20.dp, bottom = 20.dp))
    }
}

/**
 * Docked right-hand live inspector panel for tablets and wide screens (`width >= 840.dp`).
 * Stays beside the media stage without dimming or covering the photo, and updates live as pages change.
 */
@Composable
private fun DetailsSidePanel(
    entry: MediaEntry,
    model: LibraryViewModel,
    onClose: () -> Unit,
) {
    val darkColors = rememberDarkInspectorColorScheme()
    MaterialTheme(colorScheme = darkColors) {
        androidx.compose.runtime.CompositionLocalProvider(
            androidx.compose.material3.LocalContentColor provides darkColors.onSurface,
            LocalIsDarkTheme provides true,
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxHeight()
                    .width(348.dp),
                color = darkColors.surfaceContainerLow,
                contentColor = darkColors.onSurface,
            ) {
                Row(Modifier.fillMaxSize()) {
                    Box(
                        Modifier
                            .fillMaxHeight()
                            .width(0.8.dp)
                            .background(darkColors.hairlineDivider),
                    )
                    Column(
                        Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Vertical + WindowInsetsSides.End))
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 18.dp, vertical = 14.dp),
                    ) {
                        Row(
                            Modifier.fillMaxWidth().padding(bottom = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                "详细信息",
                                Modifier.weight(1f).padding(start = 4.dp),
                                style = MaterialTheme.typography.titleMedium,
                            )
                            IconAction(Glyph.Close, "关闭信息栏", onClose, size = 38.dp, iconSize = 18.dp)
                        }
                        DetailsContentBody(entry = entry, model = model, modifier = Modifier.fillMaxWidth())
                    }
                }
            }
        }
    }
}

@Composable
private fun DetailsContentBody(
    entry: MediaEntry,
    model: LibraryViewModel,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val context = LocalContext.current
    val clipboard = remember { context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager }
    val details by produceState<MediaDetails?>(null, entry.id) { value = model.details(entry) }
    val kind = when {
        entry.video -> "视频"
        entry.audio -> "音频"
        else -> "图片"
    }
    val size = Formatter.formatFileSize(context, entry.bytes)

    fun copyText(label: String, text: String) {
        clipboard?.setPrimaryClip(ClipData.newPlainText(label, text))
        model.notify("已复制$label")
    }

    Column(modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                entry.name,
                Modifier.weight(1f).padding(horizontal = 4.dp),
                style = MaterialTheme.typography.titleLarge,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            IconAction(Glyph.Copy, "复制文件名", { copyText("文件名", entry.name) }, tint = colors.onSurfaceVariant, size = 40.dp, iconSize = 18.dp)
        }
        Text(
            "$kind · $size", Modifier.padding(start = 4.dp, top = 4.dp, bottom = 16.dp),
            color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium,
        )
        SettingsGroup {
            DetailRow(Glyph.Info, "类型", entry.mime)
            SettingsGroupDivider(insetStart = 50.dp)
            DetailRow(Glyph.Storage, "大小", size)
            details?.let { info ->
                if (info.width != null && info.height != null) {
                    SettingsGroupDivider(insetStart = 50.dp)
                    val dims = "${info.width} × ${info.height}"
                    DetailRow(Glyph.Display, "尺寸", dims, onCopy = { copyText("尺寸", dims) })
                }
                if (info.bitrate != null && info.bitrate > 0) {
                    SettingsGroupDivider(insetStart = 50.dp)
                    DetailRow(Glyph.Speed, "码率", "${info.bitrate / 1000} kbps")
                }
            }
            if (entry.duration > 0) {
                SettingsGroupDivider(insetStart = 50.dp)
                DetailRow(Glyph.Play, "时长", durationLabel(entry.duration))
            }
            if (entry.imported > 0) {
                SettingsGroupDivider(insetStart = 50.dp)
                DetailRow(
                    Glyph.Restore, "导入时间",
                    DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(entry.imported)),
                )
            }
            entry.link?.let { link ->
                SettingsGroupDivider(insetStart = 50.dp)
                DetailRow(
                    Glyph.Link,
                    "链接",
                    link,
                    onClick = {
                        runCatching {
                            context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(link)))
                        }
                    },
                    onCopy = { copyText("链接", link) },
                )
            }
            if (entry.video && entry.covers.isNotEmpty()) {
                SettingsGroupDivider(insetStart = 50.dp)
                DetailRow(Glyph.Stack, "封面", "${entry.covers.size} 张")
            }
            SettingsGroupDivider(insetStart = 50.dp)
            if (entry.local) {
                DetailRow(Glyph.Folder, "位置", "本机文件，未加入媒体库")
            } else {
                DetailRow(Glyph.Tag, "标签", entry.tags.joinToString("、") { it.name }.ifEmpty { "无" })
                SettingsGroupDivider(insetStart = 50.dp)
                DetailRow(if (entry.marked) Glyph.HeartFilled else Glyph.Heart, "收藏", if (entry.marked) "已收藏" else "未收藏")
            }
        }
    }
}

@Composable
private fun DetailRow(
    glyph: Glyph,
    label: String,
    value: String,
    onClick: (() -> Unit)? = null,
    onCopy: (() -> Unit)? = null,
) {
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().background(colors.groupContainer)
            .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier)
            .padding(start = 16.dp, end = if (onCopy != null) 6.dp else 16.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Mark(glyph, colors.primary, 20.dp)
        Spacer(Modifier.width(14.dp))
        Text(label, Modifier.width(76.dp), color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
        Text(
            value, Modifier.weight(1f), color = if (onClick != null) colors.primary else Color.Unspecified,
            style = MaterialTheme.typography.bodyMedium, maxLines = 3, overflow = TextOverflow.Ellipsis,
        )
        if (onCopy != null) {
            IconAction(Glyph.Copy, "复制$label", onCopy, tint = colors.onSurfaceVariant, size = 36.dp, iconSize = 17.dp)
        }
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
    onRename: (() -> Unit)? = null,
    onShare: (() -> Unit)? = null,
) {
    var expanded by remember { mutableStateOf(false) }
    fun setMenu(visible: Boolean) {
        expanded = visible
        onMenuChange(visible)
    }
    Box {
        IconAction(Glyph.More, "媒体操作", { setMenu(true) }, tint = Color.White)
        val entries = buildList {
            add(
                PopupEntry.Item(
                    label = if (entry.marked) "取消收藏" else "收藏",
                    glyph = if (entry.marked) Glyph.HeartFilled else Glyph.Heart,
                    onClick = onMark,
                ),
            )
            add(
                PopupEntry.Item(
                    label = "收藏、标签与链接",
                    glyph = Glyph.Tag,
                    onClick = onEditTags,
                ),
            )
            if (onRename != null && !entry.local) {
                add(
                    PopupEntry.Item(
                        label = "重命名文件",
                        glyph = Glyph.Edit,
                        onClick = onRename,
                    ),
                )
            }
            if (onShare != null) {
                add(
                    PopupEntry.Item(
                        label = "分享媒体",
                        glyph = Glyph.Share,
                        onClick = onShare,
                    ),
                )
            }
            add(
                PopupEntry.Item(
                    label = "导出原件",
                    glyph = Glyph.Export,
                    onClick = onExport,
                ),
            )
            add(
                PopupEntry.Item(
                    label = "移出本机原件",
                    glyph = Glyph.Folder,
                    onClick = onMove,
                ),
            )
            if (onDetails != null) {
                add(
                    PopupEntry.Item(
                        label = "详细信息",
                        glyph = Glyph.Info,
                        onClick = onDetails,
                    ),
                )
            }
            add(PopupEntry.Divider)
            add(
                PopupEntry.Item(
                    label = "从媒体库删除",
                    glyph = Glyph.Trash,
                    destructive = true,
                    onClick = onRemove,
                ),
            )
        }
        AnchoredPopupMenu(expanded, { setMenu(false) }, entries, darkThemeOverride = true)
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
