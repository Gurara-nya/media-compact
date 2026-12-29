package com.mediacompact.app

import android.graphics.Bitmap
import android.net.Uri
import android.text.format.Formatter
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max

/**
 * What a long, still press (or tapping a stack badge) on a tile opens: the item rises out of its tile into a
 * HyperOS-inspired platter with interactive 3D cover card stacking, file facts, tags and link.
 */
@Composable
internal fun MediaPeek(
    entry: MediaEntry,
    origin: Rect?,
    model: LibraryViewModel,
    gone: Boolean,
    onDismiss: () -> Unit,
    onOpen: (MediaEntry) -> Unit,
    onFavorite: () -> Unit,
    onEditTags: () -> Unit,
    onEditLink: () -> Unit,
    onRename: () -> Unit,
    onShare: () -> Unit,
    onEnqueueNext: (() -> Unit)? = null,
    onOpenLink: (String) -> Unit,
    onPromoteCover: (String) -> Unit,
    onRemoveCover: (String) -> Unit,
    onReorderCovers: (List<String>) -> Unit = {},
) {
    val colors = MaterialTheme.colorScheme
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val metrics = LocalWindowMetrics.current
    val wideLayout = metrics.isLandscapeWide || metrics.width >= 760.dp
    val scope = rememberCoroutineScope()
    val appear = remember { Animatable(0f) }
    var leaving by remember { mutableStateOf(false) }
    var card by remember { mutableStateOf<Rect?>(null) }
    LaunchedEffect(Unit) { appear.animateTo(1f, spring(dampingRatio = 0.74f, stiffness = 360f)) }

    fun close() {
        if (leaving) return
        leaving = true
        scope.launch {
            appear.animateTo(0f, tween(190, easing = Motion.EmphasizedAccelerate))
            onDismiss()
        }
    }

    // The viewer or player opens at once, above the card, which fades out underneath it.
    fun open() {
        if (leaving) return
        onOpen(entry)
        close()
    }

    BackHandler { close() }
    // The item left the list on screen (say it was taken out of favourites while viewing them): fold away.
    LaunchedEffect(gone) { if (gone) close() }
    val details by produceState<MediaDetails?>(null, entry.id) { value = model.details(entry) }
    val hasCoverStack = entry.video && entry.covers.isNotEmpty()

    Box(Modifier.fillMaxSize()) {
        Box(
            Modifier.fillMaxSize()
                .graphicsLayer { alpha = appear.value.coerceIn(0f, 1f) }
                .background(Color.Black.copy(alpha = 0.54f))
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { close() }
                .clearAndSetSemantics { },
        )
        Surface(
            modifier = Modifier.align(Alignment.Center)
                .padding(horizontal = 20.dp, vertical = 18.dp)
                .widthIn(max = if (wideLayout) 740.dp else 432.dp)
                .fillMaxWidth()
                .wrapContentHeight()
                .onPlaced { card = it.boundsInRoot() }
                .graphicsLayer {
                    val progress = appear.value
                    val bounds = card
                    if (origin != null && bounds != null && bounds.width > 0f) {
                        // Grow out of the tile: start at its width and centre, end in the middle of the screen.
                        val start = (origin.width / bounds.width).coerceIn(0.15f, 1f)
                        val scale = start + (1f - start) * progress
                        scaleX = scale
                        scaleY = scale
                        translationX = (origin.center.x - bounds.center.x) * (1f - progress)
                        translationY = (origin.center.y - bounds.center.y) * (1f - progress)
                    } else {
                        val scale = 0.86f + 0.14f * progress
                        scaleX = scale
                        scaleY = scale
                    }
                    alpha = (progress * 2.4f).coerceIn(0f, 1f)
                }
                .elasticPress(enabled = !leaving && !hasCoverStack, maxScale = 1.015f, pull = 3.dp),
            shape = SquircleShape(30.dp),
            color = colors.floatingContainer,
            shadowElevation = 22.dp,
        ) {
            val mediaBox: @Composable (Modifier) -> Unit = { boxMod ->
                Box(boxMod.background(Color(0xFF0E1118))) {
                    if (hasCoverStack) {
                        HyperCoverStack(
                            video = entry,
                            model = model,
                            onOpen = { open() },
                            onPromote = onPromoteCover,
                            onRemove = onRemoveCover,
                            onReorder = onReorderCovers,
                        )
                    } else {
                        PeekPicture(entry, model, Modifier.fillMaxSize().clickable(role = Role.Button, onClickLabel = "打开") {
                            open()
                        })
                        if (entry.video || entry.audio) {
                            Box(
                                Modifier.align(Alignment.Center).size(64.dp)
                                    .elasticPress(maxScale = 1.12f, pull = 2.dp)
                                    .background(Color.Black.copy(alpha = 0.48f), CircleShape)
                                    .clickable(role = Role.Button, onClickLabel = "播放") {
                                        haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                                        open()
                                    },
                                contentAlignment = Alignment.Center,
                            ) { Mark(Glyph.Play, Color.White, 30.dp, "播放") }
                        }
                    }
                }
            }

            val infoPane: @Composable (Modifier) -> Unit = { paneMod ->
                Column(paneMod.padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 18.dp)) {
                    Text(
                        if (entry.audio) entry.displayTitle else entry.name,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val facts = buildList {
                        add(
                            when {
                                entry.video -> "视频"
                                entry.audio -> "音频"
                                else -> "图片"
                            },
                        )
                        add(Formatter.formatShortFileSize(context, entry.bytes))
                        if (entry.duration > 0) add(durationLabel(entry.duration))
                        details?.let { info -> if (info.width != null && info.height != null) add("${info.width} × ${info.height}") }
                        if (entry.imported > 0) add(DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(entry.imported)) + " 导入")
                    }
                    Text(
                        facts.joinToString(" · "),
                        Modifier.padding(top = 4.dp),
                        color = colors.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall,
                    )
                    if (entry.tags.isNotEmpty()) TagLine(entry.tags, colors.primary, Modifier.padding(top = 6.dp))
                    Spacer(Modifier.height(12.dp))
                    val link = entry.link
                    if (link != null) {
                        Surface(
                            onClick = { onOpenLink(link) },
                            shape = SquircleShape(16.dp),
                            color = colors.surfaceContainerHigh,
                            modifier = Modifier.elasticPress(maxScale = 1.025f, pull = 2.dp),
                        ) {
                            Row(Modifier.padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                                Mark(Glyph.Link, colors.primary, 18.dp)
                                Spacer(Modifier.width(10.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(linkTitle(link), color = colors.primary, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(link, color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                IconAction(Glyph.Edit, "编辑链接", onEditLink, tint = colors.onSurfaceVariant, size = 40.dp, iconSize = 18.dp)
                            }
                        }
                    } else if (entry.video && entry.covers.isEmpty()) {
                        Text(
                            "长按图片直接拖到此视频上即可叠为封面，或多选图片和视频点「设为封面」。",
                            color = colors.onSurfaceVariant,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    if (wideLayout) Spacer(Modifier.weight(1f, fill = false))
                    Spacer(Modifier.height(14.dp))
                    var moreMenu by remember { mutableStateOf(false) }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PrismButton(
                            onClick = { open() },
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            modifier = Modifier.weight(1f).height(44.dp),
                        ) {
                            Mark(if (entry.video || entry.audio) Glyph.Play else Glyph.Image, colors.onPrimary, 18.dp)
                            Spacer(Modifier.width(8.dp))
                            Text(if (entry.video || entry.audio) "播放" else "查看", maxLines = 1)
                        }
                        PrismTonalIconButton(
                            glyph = if (entry.marked) Glyph.HeartFilled else Glyph.Heart,
                            description = if (entry.marked) "取消收藏" else "收藏",
                            active = entry.marked,
                            accentTint = if (entry.marked) FavoriteRed else null,
                            onClick = {
                                haptics.performHapticFeedback(if (entry.marked) HapticFeedbackType.ToggleOff else HapticFeedbackType.ToggleOn)
                                onFavorite()
                            },
                        )
                        PrismTonalIconButton(
                            glyph = Glyph.Tag,
                            description = "收藏与标签",
                            onClick = onEditTags,
                        )
                        PrismTonalIconButton(
                            glyph = Glyph.Share,
                            description = "分享",
                            onClick = {
                                close()
                                onShare()
                            },
                        )
                        Box {
                            PrismTonalIconButton(
                                glyph = Glyph.More,
                                description = "更多操作",
                                onClick = { moreMenu = true },
                            )
                            val peekActions = buildList {
                                if ((entry.audio || entry.video) && onEnqueueNext != null) {
                                    add(
                                        PopupEntry.Item(
                                            label = "加入下一首播放",
                                            glyph = Glyph.QueueAdd,
                                            onClick = {
                                                onEnqueueNext()
                                                close()
                                            },
                                        ),
                                    )
                                }
                                add(
                                    PopupEntry.Item(
                                        label = if (entry.link == null) "添加来源链接" else "编辑来源链接",
                                        glyph = Glyph.Link,
                                        onClick = onEditLink,
                                    ),
                                )
                                if (!entry.local) {
                                    add(
                                        PopupEntry.Item(
                                            label = "重命名文件",
                                            glyph = Glyph.Edit,
                                            onClick = onRename,
                                        ),
                                    )
                                }
                            }
                            AnchoredPopupMenu(moreMenu, { moreMenu = false }, peekActions)
                        }
                    }
                }
            }

            if (wideLayout) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    mediaBox(
                        Modifier
                            .weight(1.12f)
                            .aspectRatio(if (hasCoverStack) 1.06f else 1.18f)
                            .clip(SquircleShape(topStart = 30.dp, topEnd = 0.dp, bottomEnd = 0.dp, bottomStart = 30.dp)),
                    )
                    infoPane(Modifier.weight(1f))
                }
            } else {
                Column {
                    mediaBox(
                        Modifier
                            .fillMaxWidth()
                            .aspectRatio(if (hasCoverStack) 1.08f else 4f / 3f)
                            .clip(SquircleShape(topStart = 30.dp, topEnd = 30.dp, bottomEnd = 0.dp, bottomStart = 30.dp)),
                    )
                    infoPane(Modifier.fillMaxWidth())
                }
            }
        }
    }
}

/** The item's own picture: a thumbnail at once, then the sharp image for pictures. */
@Composable
private fun PeekPicture(entry: MediaEntry, model: LibraryViewModel, modifier: Modifier) = key(entry.id, entry.cover) {
    val thumbnail by produceState(remember(entry.id, entry.cover) { model.cachedThumbnail(entry) }, entry.id, entry.cover) {
        if (value == null && entry.previewable) value = model.thumbnail(entry)
    }
    val sharp by produceState<Bitmap?>(null, entry.id) {
        if (!entry.video && !entry.audio) value = model.picture(entry)
    }
    Box(modifier) {
        if (entry.audio) {
            AlbumArt(entry, thumbnail, Modifier.fillMaxSize(), glyphSize = 56.dp)
        } else {
            PeekBitmap(sharp ?: thumbnail)
        }
    }
}

@Composable
private fun BoxScope.PeekBitmap(bitmap: Bitmap?) {
    val image = remember(bitmap) { bitmap?.asImageBitmap() }
    if (image != null) {
        Image(image, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
    } else {
        Mark(Glyph.Image, Color.White.copy(alpha = 0.4f), 40.dp, modifier = Modifier.align(Alignment.Center))
    }
}

@Composable
private fun CoverCardBitmap(cover: MediaEntry, model: LibraryViewModel, decodeSharp: Boolean) = key(cover.id) {
    val cachedThumb = remember(cover.id) { model.cachedThumbnail(cover) }
    val cachedSharp = remember(cover.id) { model.cachedPicture(cover) }
    val thumbnail by produceState(cachedThumb, cover.id) {
        if (value == null) value = model.thumbnail(cover)
    }
    val sharp by produceState(cachedSharp, cover.id, decodeSharp) {
        if (decodeSharp && value == null) value = model.picture(cover)
    }
    Box(Modifier.fillMaxSize().background(Color(0xFF1A1F2B))) {
        PeekBitmap(sharp ?: thumbnail)
    }
}

/**
 * Xiaomi HyperOS-inspired 3D interactive cover card stack:
 * - Layered depth stack showing up to 3 cards peeking out behind the active front card.
 * - Vertical (up/down, HyperOS signature) AND horizontal (left/right) cyclic card flick gestures with
 *   real-time 3D perspective tilt, touch-point luminous sheen, and smooth rising depth promotion.
 * - Right-edge HyperOS vertical capsule page indicator + one-tap "编辑堆叠" reorder/unstack manager.
 */
@Composable
private fun HyperCoverStack(
    video: MediaEntry,
    model: LibraryViewModel,
    onOpen: () -> Unit,
    onPromote: (String) -> Unit,
    onRemove: (String) -> Unit,
    onReorder: (List<String>) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val haptics = LocalHapticFeedback.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()

    val covers by produceState(emptyList<MediaEntry>(), video.covers) { value = model.coverEntries(video) }
    var currentIndex by remember(video.id) { mutableIntStateOf(0) }
    var editing by remember(video.id) { mutableStateOf(false) }

    val safeIndex = if (covers.isEmpty()) 0 else currentIndex.coerceIn(0, covers.lastIndex)
    LaunchedEffect(covers.size) {
        if (covers.isNotEmpty() && currentIndex > covers.lastIndex) currentIndex = covers.lastIndex
    }

    val dragX = remember { Animatable(0f) }
    val dragY = remember { Animatable(0f) }
    val frontAlpha = remember { Animatable(1f) }
    var dragging by remember { mutableStateOf(false) }
    var animatingStep by remember { mutableStateOf(false) }
    var touchPoint by remember { mutableStateOf(Offset.Unspecified) }
    var deckSize by remember { mutableStateOf(IntSize(1, 1)) }

    val currentCovers by rememberUpdatedState(covers)
    val currentSafeIndex by rememberUpdatedState(safeIndex)
    val currentOnOpen by rememberUpdatedState(onOpen)

    fun stepCard(delta: Int, flickDx: Float = 0f, flickDy: Float = 0f) {
        val list = currentCovers
        if (list.size <= 1 || animatingStep) return
        animatingStep = true
        haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
        val w = deckSize.width.toFloat().coerceAtLeast(320f)
        val h = deckSize.height.toFloat().coerceAtLeast(320f)
        val vertical = abs(flickDy) >= abs(flickDx)
        val targetX = when {
            vertical -> flickDx * 0.45f
            delta > 0 -> -w * 0.78f
            else -> w * 0.78f
        }
        val targetY = when {
            !vertical -> flickDy * 0.35f
            delta > 0 -> -h * 0.62f
            else -> h * 0.62f
        }
        scope.launch {
            val moveX = launch { dragX.animateTo(targetX, tween(175, easing = Motion.EmphasizedAccelerate)) }
            val moveY = launch { dragY.animateTo(targetY, tween(175, easing = Motion.EmphasizedAccelerate)) }
            val fade = launch { frontAlpha.animateTo(0f, tween(155)) }
            moveX.join(); moveY.join(); fade.join()
            currentIndex = (currentSafeIndex + delta + list.size) % list.size
            dragX.snapTo(0f)
            dragY.snapTo(0f)
            frontAlpha.snapTo(1f)
            animatingStep = false
        }
    }

    AnimatedContent(
        targetState = editing,
        transitionSpec = {
            (fadeIn(tween(200)) + scaleIn(spring(dampingRatio = 0.84f, stiffness = 420f), initialScale = 0.94f)) togetherWith
                (fadeOut(tween(150)) + scaleOut(tween(150), targetScale = 0.94f))
        },
        modifier = Modifier.fillMaxSize(),
        label = "coverStackMode",
    ) { isEditing ->
        if (isEditing) {
            HyperCoverStackEditor(
                covers = covers,
                model = model,
                onPromote = { id ->
                    haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                    onPromote(id)
                    currentIndex = 0
                },
                onRemove = { id ->
                    haptics.performHapticFeedback(HapticFeedbackType.ContextClick)
                    onRemove(id)
                },
                onReorder = { nextOrder ->
                    haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                    onReorder(nextOrder)
                },
                onDone = { editing = false },
            )
        } else {
            val currentCover = covers.getOrNull(safeIndex)
            val thresholdPx = with(density) { 84.dp.toPx() }
            val flickVelPx = with(density) { 620.dp.toPx() }
            val dragDist = hypot(dragX.value, dragY.value)
            val progress = (dragDist / (thresholdPx * 1.45f)).coerceIn(0f, 1f)
            val pullingPrev = (abs(dragY.value) >= abs(dragX.value) && dragY.value > 0f) ||
                (abs(dragX.value) > abs(dragY.value) && dragX.value > 0f)

            Box(
                Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            listOf(Color(0xFF171C28), Color(0xFF0C0F16)),
                        ),
                    ),
            ) {
                // Interactive 3D Card Deck Stage
                Box(
                    Modifier
                        .fillMaxSize()
                        .padding(
                            start = 18.dp,
                            end = if (covers.size > 1) 28.dp else 18.dp,
                            top = if (covers.size > 1) 52.dp else 44.dp,
                            bottom = 52.dp,
                        )
                        .onSizeChanged { deckSize = it }
                        .pointerInput(video.id, covers.size) {
                            awaitEachGesture {
                                val down = awaitFirstDown(requireUnconsumed = false)
                                if (animatingStep) return@awaitEachGesture
                                val tracker = VelocityTracker()
                                tracker.addPosition(down.uptimeMillis, down.position)
                                touchPoint = down.position
                                var moved = false
                                val slop = viewConfiguration.touchSlop
                                while (true) {
                                    val event = awaitPointerEvent()
                                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                    if (!change.pressed) break
                                    tracker.addPosition(change.uptimeMillis, change.position)
                                    val delta = change.positionChange()
                                    val total = change.position - down.position
                                    if (!moved && total.getDistance() > slop) {
                                        moved = true
                                        dragging = true
                                    }
                                    if (moved) {
                                        change.consume()
                                        touchPoint = change.position
                                        val listSize = currentCovers.size
                                        // Single cover still rubber-bands elastically for lively HyperOS feel
                                        val damp = if (listSize <= 1) 0.28f else 0.92f
                                        scope.launch {
                                            dragX.snapTo(dragX.value + delta.x * damp)
                                            dragY.snapTo(dragY.value + delta.y * damp)
                                        }
                                    }
                                }
                                dragging = false
                                touchPoint = Offset.Unspecified
                                if (!moved) {
                                    currentOnOpen()
                                } else {
                                    val vel = tracker.calculateVelocity()
                                    val dx = dragX.value
                                    val dy = dragY.value
                                    val vertical = abs(dy) >= abs(dx)
                                    val primaryDist = if (vertical) dy else dx
                                    val primaryVel = if (vertical) vel.y else vel.x
                                    val committed = currentCovers.size > 1 && (
                                        abs(primaryDist) > thresholdPx ||
                                            (abs(primaryVel) > flickVelPx && primaryDist * primaryVel > 0f)
                                        )
                                    if (committed) {
                                        val step = if (primaryDist < 0f) +1 else -1
                                        stepCard(step, dx, dy)
                                    } else {
                                        scope.launch {
                                            launch { dragX.animateTo(0f, Motion.elastic()) }
                                            launch { dragY.animateTo(0f, Motion.elastic()) }
                                        }
                                    }
                                }
                            }
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    val visibleLayers = minOf(3, covers.size)
                    for (depth in (visibleLayers - 1) downTo 0) {
                        val layerCover = when {
                            depth == 0 -> covers[safeIndex]
                            depth == 1 && pullingPrev -> covers[(safeIndex - 1 + covers.size) % covers.size]
                            depth == 1 -> covers[(safeIndex + 1) % covers.size]
                            pullingPrev -> covers[(safeIndex - 2 + covers.size * 2) % covers.size]
                            else -> covers[(safeIndex + 2) % covers.size]
                        }
                        val cardShape = SquircleShape(22.dp)
                        val isFront = depth == 0
                        val layerScale = when (depth) {
                            0 -> 1f - 0.06f * progress
                            1 -> lerpFloat(0.92f, 1.0f, progress)
                            else -> lerpFloat(0.84f, 0.92f, progress)
                        }
                        val layerOffsetYDp = when (depth) {
                            0 -> 0f
                            1 -> lerpFloat(-15f, 0f, progress)
                            else -> lerpFloat(-28f, -15f, progress)
                        }
                        val layerDim = when (depth) {
                            0 -> 0f
                            1 -> lerpFloat(0.26f, 0f, progress)
                            else -> lerpFloat(0.46f, 0.26f, progress)
                        }
                        val rotX = if (isFront) {
                            (-dragY.value / deckSize.height.coerceAtLeast(1) * 18f).coerceIn(-16f, 16f)
                        } else 0f
                        val rotZ = if (isFront) {
                            (dragX.value / deckSize.width.coerceAtLeast(1) * 12f).coerceIn(-11f, 11f)
                        } else 0f

                        Box(
                            Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    scaleX = layerScale
                                    scaleY = layerScale
                                    translationX = if (isFront) dragX.value else 0f
                                    translationY = if (isFront) dragY.value else layerOffsetYDp.dp.toPx()
                                    rotationX = rotX
                                    rotationZ = rotZ
                                    cameraDistance = 12f * density.density
                                    alpha = if (isFront) frontAlpha.value else 1f
                                }
                                .shadow(
                                    elevation = if (isFront) 16.dp else (8 - depth * 3).dp,
                                    shape = cardShape,
                                    ambientColor = Color.Black.copy(alpha = 0.55f),
                                )
                                .clip(cardShape)
                                .border(
                                    width = if (isFront) 1.dp else 0.7.dp,
                                    brush = Brush.verticalGradient(
                                        listOf(
                                            Color.White.copy(alpha = if (isFront) 0.36f else 0.18f),
                                            Color.White.copy(alpha = 0.05f),
                                        ),
                                    ),
                                    shape = cardShape,
                                )
                                .drawWithContent {
                                    drawContent()
                                    if (layerDim > 0.005f) {
                                        drawRect(Color.Black.copy(alpha = layerDim))
                                    }
                                    if (isFront && dragging && touchPoint != Offset.Unspecified) {
                                        val r = max(size.width, size.height) * 0.72f
                                        drawCircle(
                                            brush = Brush.radialGradient(
                                                colors = listOf(Color.White.copy(alpha = 0.22f), Color.Transparent),
                                                center = touchPoint,
                                                radius = r.coerceAtLeast(1f),
                                            ),
                                            radius = r,
                                            center = touchPoint,
                                        )
                                    }
                                },
                        ) {
                            CoverCardBitmap(layerCover, model, decodeSharp = depth <= 1)
                            if (isFront) {
                                // Subtle center play chip that gently fades away the moment the user starts swiping cards
                                val playAlpha = (1f - progress * 2.4f).coerceIn(0f, 1f)
                                if (playAlpha > 0.02f) {
                                    Box(
                                        Modifier
                                            .align(Alignment.Center)
                                            .size(54.dp)
                                            .graphicsLayer { alpha = playAlpha }
                                            .background(Color.Black.copy(alpha = 0.44f), CircleShape)
                                            .border(0.8.dp, Color.White.copy(alpha = 0.26f), CircleShape),
                                        contentAlignment = Alignment.Center,
                                    ) { Mark(Glyph.Play, Color.White, 26.dp, "播放") }
                                }
                            }
                        }
                    }
                }

                // Signature Xiaomi HyperOS right-edge vertical capsule indicator rail
                if (covers.size > 1) {
                    Surface(
                        modifier = Modifier.align(Alignment.CenterEnd).padding(end = 7.dp),
                        shape = CircleShape,
                        color = Color.Black.copy(alpha = 0.34f),
                    ) {
                        Column(
                            Modifier.padding(horizontal = 4.dp, vertical = 7.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            repeat(covers.size.coerceAtMost(8)) { idx ->
                                val active = idx == (safeIndex % covers.size.coerceAtMost(8))
                                val barH by animateDpAsState(
                                    if (active) 16.dp else 4.5.dp,
                                    spring(dampingRatio = 0.72f, stiffness = 520f),
                                    label = "hyperDotH",
                                )
                                Box(
                                    Modifier
                                        .width(4.5.dp)
                                        .height(barH)
                                        .clip(CircleShape)
                                        .background(Color.White.copy(alpha = if (active) 0.96f else 0.38f))
                                        .clickable(role = Role.Tab) {
                                            if (idx != safeIndex && idx < covers.size) {
                                                haptics.performHapticFeedback(HapticFeedbackType.SegmentFrequentTick)
                                                currentIndex = idx
                                            }
                                        },
                                )
                            }
                        }
                    }
                }

                // Top header bar: Stack counter badge + HyperOS "编辑堆叠" button
                Row(
                    Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .padding(start = 14.dp, end = 12.dp, top = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        Modifier
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.12f))
                            .border(0.6.dp, Color.White.copy(alpha = 0.18f), CircleShape)
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Mark(Glyph.Stack, Color(0xFFB5C3FF), 14.dp)
                        Text(
                            if (covers.isEmpty()) "封面" else "封面 ${safeIndex + 1} / ${covers.size}",
                            color = Color.White,
                            style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                        )
                        if (safeIndex == 0 && covers.isNotEmpty()) {
                            Text(
                                "首封",
                                Modifier
                                    .background(colors.primary.copy(alpha = 0.88f), CircleShape)
                                    .padding(horizontal = 6.dp, vertical = 1.dp),
                                color = colors.onPrimary,
                                style = MaterialTheme.typography.labelSmall,
                            )
                        }
                    }
                    Spacer(Modifier.weight(1f))
                    Row(
                        Modifier
                            .elasticPress(maxScale = 1.06f, pull = 2.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.14f))
                            .border(0.6.dp, Color.White.copy(alpha = 0.20f), CircleShape)
                            .clickable(role = Role.Button, onClickLabel = "编辑堆叠") {
                                haptics.performHapticFeedback(HapticFeedbackType.ContextClick)
                                editing = true
                            }
                            .padding(horizontal = 11.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Mark(Glyph.Edit, Color.White, 13.dp)
                        Text(
                            if (covers.size > 1) "编辑堆叠" else "管理",
                            color = Color.White,
                            style = MaterialTheme.typography.labelMedium,
                        )
                    }
                }

                // Bottom quick frosted glass action strip (direct promote / unstack or swipe hint)
                if (currentCover != null) {
                    Row(
                        Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .padding(start = 14.dp, end = 14.dp, bottom = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (safeIndex > 0) {
                            Row(
                                Modifier
                                    .elasticPress(maxScale = 1.06f, pull = 2.dp)
                                    .clip(CircleShape)
                                    .background(colors.primary.copy(alpha = 0.90f))
                                    .clickable(role = Role.Button) {
                                        haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                                        onPromote(currentCover.id)
                                        currentIndex = 0
                                    }
                                    .padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                Mark(Glyph.ArrowUp, colors.onPrimary, 14.dp)
                                Text("设为首封", color = colors.onPrimary, style = MaterialTheme.typography.labelMedium)
                            }
                        } else if (covers.size > 1) {
                            Row(
                                Modifier
                                    .clip(CircleShape)
                                    .background(Color.White.copy(alpha = 0.10f))
                                    .padding(horizontal = 11.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Mark(Glyph.Stack, Color.White.copy(alpha = 0.72f), 12.dp)
                                Text(
                                    "上下或左右滑切卡",
                                    color = Color.White.copy(alpha = 0.78f),
                                    style = MaterialTheme.typography.labelSmall,
                                )
                            }
                        }
                        Row(
                            Modifier
                                .elasticPress(maxScale = 1.06f, pull = 2.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.12f))
                                .border(0.6.dp, Color.White.copy(alpha = 0.16f), CircleShape)
                                .clickable(role = Role.Button) {
                                    haptics.performHapticFeedback(HapticFeedbackType.ContextClick)
                                    onRemove(currentCover.id)
                                }
                                .padding(horizontal = 11.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Mark(Glyph.Close, Color(0xFFFF9EA6), 13.dp)
                            Text("移出堆叠", color = Color.White.copy(alpha = 0.92f), style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            }
        }
    }
}

/** HyperOS-style stack manager: reorder cover sequence, promote hero cover, or unstack cards back to the gallery. */
@Composable
private fun HyperCoverStackEditor(
    covers: List<MediaEntry>,
    model: LibraryViewModel,
    onPromote: (String) -> Unit,
    onRemove: (String) -> Unit,
    onReorder: (List<String>) -> Unit,
    onDone: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Column(
        Modifier
            .fillMaxSize()
            .background(Color(0xFF131722))
            .padding(horizontal = 14.dp, vertical = 12.dp),
    ) {
        Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Mark(Glyph.Stack, Color(0xFFB5C3FF), 17.dp)
            Spacer(Modifier.width(8.dp))
            Text(
                "编辑封面堆叠 (${covers.size})",
                Modifier.weight(1f),
                color = Color.White,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
            )
            PrismButton(
                onClick = onDone,
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 4.dp),
                modifier = Modifier.height(32.dp),
            ) {
                Text("完成", style = MaterialTheme.typography.labelMedium)
            }
        }
        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            itemsIndexed(covers, key = { _, item -> item.id }) { index, cover ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .animateItem(placementSpec = spring(dampingRatio = 0.82f, stiffness = 460f))
                        .clip(SquircleShape(16.dp))
                        .background(Color.White.copy(alpha = if (index == 0) 0.13f else 0.07f))
                        .border(
                            width = 0.7.dp,
                            color = if (index == 0) colors.primary.copy(alpha = 0.55f) else Color.White.copy(alpha = 0.08f),
                            shape = SquircleShape(16.dp),
                        )
                        .padding(start = 8.dp, end = 6.dp, top = 7.dp, bottom = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        Modifier
                            .size(46.dp)
                            .clip(SquircleShape(11.dp)),
                    ) {
                        CoverCardBitmap(cover, model, decodeSharp = false)
                    }
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                "第 ${index + 1} 张",
                                color = Color.White,
                                style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                            )
                            if (index == 0) {
                                Text(
                                    "首张封面",
                                    Modifier
                                        .background(colors.primary, CircleShape)
                                        .padding(horizontal = 6.dp, vertical = 1.dp),
                                    color = colors.onPrimary,
                                    style = MaterialTheme.typography.labelSmall,
                                )
                            }
                        }
                        Text(
                            cover.name,
                            color = Color.White.copy(alpha = 0.62f),
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (covers.size > 1) {
                        IconAction(
                            glyph = Glyph.ArrowUp,
                            description = "上移封面",
                            onClick = {
                                if (index > 0) {
                                    val next = covers.map { it.id }.toMutableList()
                                    val moved = next.removeAt(index)
                                    next.add(index - 1, moved)
                                    onReorder(next)
                                }
                            },
                            enabled = index > 0,
                            tint = Color.White,
                            size = 34.dp,
                            iconSize = 16.dp,
                        )
                        IconAction(
                            glyph = Glyph.ArrowDown,
                            description = "下移封面",
                            onClick = {
                                if (index < covers.lastIndex) {
                                    val next = covers.map { it.id }.toMutableList()
                                    val moved = next.removeAt(index)
                                    next.add(index + 1, moved)
                                    onReorder(next)
                                }
                            },
                            enabled = index < covers.lastIndex,
                            tint = Color.White,
                            size = 34.dp,
                            iconSize = 16.dp,
                        )
                    }
                    if (index > 0) {
                        IconAction(
                            glyph = Glyph.Stack,
                            description = "置顶首封",
                            onClick = { onPromote(cover.id) },
                            tint = Color(0xFFB5C3FF),
                            size = 34.dp,
                            iconSize = 16.dp,
                        )
                    }
                    IconAction(
                        glyph = Glyph.Close,
                        description = "移出堆叠",
                        onClick = { onRemove(cover.id) },
                        tint = Color(0xFFFF7A85),
                        size = 34.dp,
                        iconSize = 16.dp,
                    )
                }
            }
        }
    }
}

/** A short, readable name for a link: its site, or the app it opens. */
internal fun linkTitle(link: String): String {
    val uri = runCatching { Uri.parse(link) }.getOrNull()
    return when (uri?.scheme?.lowercase()) {
        "tg" -> "Telegram"
        "magnet" -> "磁力链接"
        else -> uri?.host?.removePrefix("www.")?.takeIf { it.isNotBlank() } ?: "链接"
    }
}

/** Adds, changes or removes an item's link. [onSave] gets the text as typed and returns false if it is unusable. */
@Composable
internal fun LinkDialog(initial: String?, onDismiss: () -> Unit, onSave: (String) -> Boolean) {
    val colors = MaterialTheme.colorScheme
    var input by remember { mutableStateOf(initial.orEmpty()) }
    val valid = input.isBlank() || normalizeLink(input) != null
    val changed = input.trim() != initial.orEmpty()
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.widthIn(max = 460.dp).elasticPress(maxScale = 1.015f, pull = 3.dp),
        shape = SquircleShape(PrismCorner.Alert),
        containerColor = colors.floatingContainer,
        icon = { GlyphBadge(Glyph.Link, colors.primary, size = 52.dp, iconSize = 26.dp) },
        title = { Text(if (initial == null) "添加链接" else "编辑链接") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("例如 Telegram 消息、网页或下载页的地址。", color = colors.onSurfaceVariant)
                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it.take(2_048) },
                    label = { Text("链接") },
                    placeholder = { Text("https://t.me/…") },
                    singleLine = true,
                    isError = !valid,
                    supportingText = if (!valid) {{ Text("请输入网址、tg: 或 magnet: 链接") }} else null,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { if (valid && changed && onSave(input)) onDismiss() }),
                    shape = SquircleShape(16.dp),
                    modifier = Modifier.fillMaxWidth().focusRequester(focus),
                )
            }
        },
        confirmButton = {
            PrismButton(
                enabled = valid && changed,
                destructive = input.isBlank() && initial != null,
                onClick = { if (onSave(input)) onDismiss() },
            ) {
                Text(if (input.isBlank() && initial != null) "移除链接" else "保存")
            }
        },
        dismissButton = { PrismTonalButton(onClick = onDismiss) { Text("取消") } },
    )
}
