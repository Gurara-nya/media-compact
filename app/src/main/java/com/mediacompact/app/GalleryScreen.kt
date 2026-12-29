package com.mediacompact.app

import android.graphics.Bitmap
import android.text.format.Formatter
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBarsIgnoringVisibility
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridItemScope
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.TopAppBarState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

private const val MinColumns = 2

private enum class GridGesture { Released, Scrolled, Pinch }

/** Where each visible tile sits, so the grid can hit-test long-press drags and drive seamless hero transitions. */
internal class TileRegistry {
    private val tiles = HashMap<String, LayoutCoordinates>()
    private val visualTiles = HashMap<String, LayoutCoordinates>()
    private val corners = HashMap<String, Dp>()
    private val headers = HashMap<String, LayoutCoordinates>()
    var grid: LayoutCoordinates? = null

    fun register(key: String, coordinates: LayoutCoordinates) {
        tiles[key] = coordinates
    }

    fun registerVisual(key: String, coordinates: LayoutCoordinates, corner: Dp) {
        visualTiles[key] = coordinates
        corners[key] = corner
    }

    fun unregister(key: String) {
        tiles.remove(key)
        visualTiles.remove(key)
        corners.remove(key)
    }

    fun registerHeader(key: String, coordinates: LayoutCoordinates) {
        headers[key] = coordinates
    }

    fun unregisterHeader(key: String) {
        headers.remove(key)
    }

    /** Where a tile is on screen, for animations that start from it. */
    fun boundsOf(key: String): Rect? = tiles[key]?.takeIf { it.isAttached }?.boundsInRoot()

    /** Exact bounds of the rendered inner media card (accounting for stack insets and selection scale). */
    fun visualBoundsOf(key: String): Rect? = (visualTiles[key] ?: tiles[key])?.takeIf { it.isAttached }?.boundsInRoot()

    /** Local bounds of [key] inside the grid container, used to lift cards smoothly during drag-to-stack. */
    fun localBoundsOf(key: String): Rect? {
        val parent = grid?.takeIf { it.isAttached } ?: return null
        val target = tiles[key]?.takeIf { it.isAttached } ?: return null
        return parent.localBoundingBoxOf(target, clipBounds = false)
    }

    /** Current squircle corner radius of [key] in the grid. */
    fun cornerOf(key: String): Dp? = corners[key]

    /** Key of the tile under [position]; null over a section header, which floats above the tiles beneath it. */
    fun idAt(position: Offset): String? {
        val parent = grid?.takeIf { it.isAttached } ?: return null
        fun hit(coordinates: LayoutCoordinates) =
            coordinates.isAttached && parent.localBoundingBoxOf(coordinates, clipBounds = false).contains(position)
        if (headers.values.any(::hit)) return null
        for ((key, coordinates) in tiles) {
            if (hit(coordinates)) return key
        }
        return null
    }
}

/** One cell of the grid. The same item can appear in several sections, each with its own [key]. */
internal data class GridTile(val key: String, val section: String?, val entry: MediaEntry)

/** A fold of the grouped library: favourites, one per tag, or everything without a tag. */
internal data class GallerySection(
    val key: String,
    val title: String,
    val glyph: Glyph,
    val tag: MediaTag?,
    val items: List<MediaEntry>,
)

/**
 * The section a viewer was opened from, with its members as they were then. While the viewer is open or closing
 * the grid keeps showing it that way, so the page can fly back to its tile even if an edit moved the item out.
 */
internal data class FrozenSection(val section: GallerySection, val index: Int)

/** [gallerySections] with [frozen] put back in place of (or where it was, if gone from) the live sections. */
internal fun gallerySections(state: LibraryState, frozen: FrozenSection?): List<GallerySection> {
    val live = gallerySections(state)
    if (frozen == null) return live
    val byId = state.items.associateBy { it.id }
    val kept = frozen.section.copy(items = frozen.section.items.mapNotNull { byId[it.id] })
    if (kept.items.isEmpty()) return live
    val at = live.indexOfFirst { it.key == kept.key }
    return live.toMutableList().also { if (at >= 0) it[at] = kept else it.add(frozen.index.coerceIn(0, it.size), kept) }
}

/** Splits the loaded items into sections; an item with several tags shows up under each of them. */
internal fun gallerySections(state: LibraryState): List<GallerySection> {
    val items = state.items
    val sections = mutableListOf<GallerySection>()
    if (!state.filter.favorites) {
        val favorites = items.filter { it.marked }
        if (favorites.isNotEmpty()) sections += GallerySection(FavoritesSection, "收藏", Glyph.HeartFilled, null, favorites)
    }
    val byTag = HashMap<String, MutableList<MediaEntry>>()
    items.forEach { entry -> entry.tags.forEach { tag -> byTag.getOrPut(tag.key) { mutableListOf() }.add(entry) } }
    state.catalogTags.forEach { tag ->
        byTag[tag.key]?.let { sections += GallerySection(sectionKey(tag), tag.name, Glyph.Tag, tag, it) }
    }
    val untagged = items.filter { it.tags.isEmpty() }
    if (untagged.isNotEmpty()) sections += GallerySection(UntaggedSection, "未加标签", Glyph.Image, null, untagged)
    return sections
}

private enum class GalleryPhase { Failed, Loading, NoMatch, Empty, Content }

/** Naming dialog of the gallery: a new tag for the selection, or a new name for an existing tag. */
private sealed interface TagNaming {
    data object Create : TagNaming
    data class Rename(val tag: MediaTag) : TagNaming
}

/** Tiles cascade in once per process, the first time the library appears. */
private var galleryIntroShown = false

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
internal fun Gallery(
    state: LibraryState,
    model: LibraryViewModel,
    grid: LazyGridState,
    header: TopAppBarState,
    active: Boolean,
    selection: Set<String>,
    onSelectionChange: (Set<String>) -> Unit,
    searching: Boolean,
    onSearchingChange: (Boolean) -> Unit,
    columns: Int,
    onColumnsChange: (Int) -> Unit,
    onSettings: () -> Unit,
    onAdd: () -> Unit,
    onDelete: (List<MediaEntry>) -> Unit,
    onMoveSources: (List<String>) -> Unit,
    onShare: (List<MediaEntry>) -> Unit,
    onBatchExport: (List<MediaEntry>) -> Unit,
    onBatchRename: (List<MediaEntry>) -> Unit,
    onPlaySelection: (List<MediaEntry>) -> Unit,
    onRandom: () -> Unit,
    onLock: (Offset) -> Unit,
    onPlayAudio: (MediaEntry, List<MediaEntry>?) -> Unit,
    onPeek: (MediaEntry, String?, Rect?) -> Unit,
    frozen: FrozenSection?,
    playingId: String?,
    playing: Boolean,
    miniPlayer: Boolean,
    registry: TileRegistry = remember { TileRegistry() },
) {
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme
    val density = LocalDensity.current
    val haptics = LocalHapticFeedback.current
    val metrics = LocalWindowMetrics.current
    val useRail = metrics.useNavigationRail
    val scope = rememberCoroutineScope()
    val behavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior(header)
    val selecting = selection.isNotEmpty()
    val keyboard = WindowInsets.ime.getBottom(density) > 0
    val openedId = state.opened?.id
    val scrolled by remember { derivedStateOf { grid.firstVisibleItemIndex > 0 || grid.firstVisibleItemScrollOffset > 0 } }
    var pinchScale by remember { mutableFloatStateOf(1f) }
    var pinching by remember { mutableStateOf(false) }
    val stackDrag = remember { StackDragState() }
    var naming by remember { mutableStateOf<TagNaming?>(null) }
    var deletingTag by remember { mutableStateOf<MediaTag?>(null) }
    val dock by animateDpAsState(if (miniPlayer && !selecting) 80.dp else 0.dp, Motion.smooth(), label = "miniDock")

    val sections = remember(state.items, state.catalogTags, state.filter, state.grouped, frozen) {
        if (state.grouped) gallerySections(state, frozen) else emptyList()
    }
    val tiles = remember(state.items, sections, state.collapsed, state.grouped) {
        if (!state.grouped) {
            state.items.map { GridTile(it.id, null, it) }
        } else {
            sections.filter { it.key !in state.collapsed }.flatMap { section ->
                section.items.map { GridTile(tileKey(section.key, it.id), section.key, it) }
            }
        }
    }
    // Lazy-list index of each section header: one header row, then the section's tiles unless it is folded away.
    val headerIndex = remember(sections, state.collapsed) {
        var index = 0
        sections.associate { section ->
            val at = index
            index += 1 + if (section.key in state.collapsed) 0 else section.items.size
            section.key to at
        }
    }
    val selectedEntries = remember(state.items, selection) { state.items.filter { it.id in selection } }

    fun toggle(id: String) {
        val adding = id !in selection
        haptics.performHapticFeedback(if (adding) HapticFeedbackType.ToggleOn else HapticFeedbackType.ToggleOff)
        onSelectionChange(if (adding) selection + id else selection - id)
    }

    fun toggleSection(key: String) {
        haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
        val at = headerIndex[key]
        // Folding a section whose header is pinned at the top: bring the header back to its place first, so the
        // grid does not jump to wherever the vanished tiles used to be.
        if (key !in state.collapsed && at != null && at < grid.firstVisibleItemIndex) {
            scope.launch {
                grid.scrollToItem(at)
                model.toggleSection(key)
            }
        } else {
            model.toggleSection(key)
        }
    }

    BackHandler(enabled = active && (selecting || searching)) {
        if (selecting) {
            onSelectionChange(emptySet())
        } else {
            onSearchingChange(false)
            model.query("")
        }
    }

    LaunchedEffect(state.items.size, state.count, state.loading, state.grouped) {
        if (!state.grouped && !state.loading && state.items.isNotEmpty() && state.items.size < state.count) {
            snapshotFlow { grid.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0 }.collect { index ->
                if (index >= state.items.size - 6) model.loadMore()
            }
        }
    }

    val automatic = metrics.defaultGridColumns
    val resolvedColumns = (if (columns == 0) automatic else columns).coerceIn(MinColumns, metrics.maxGridColumns)
    val maxColumns = metrics.maxGridColumns

    Row(
        Modifier.fillMaxSize()
            .then(if (state.opened != null) Modifier.clearAndSetSemantics { } else Modifier),
    ) {
        if (useRail) {
            PrismNavigationRail(
                title = "媒体库",
                subtitle = "${state.count} 项 · ${Formatter.formatShortFileSize(context, state.bytes)}",
                expandedSidebar = metrics.useExpandedSidebar,
                selectedFilter = state.filter,
                onSelectFilter = model::filter,
                fabGlyph = Glyph.Add,
                fabLabel = "添加媒体",
                fabVisible = !selecting && !keyboard && state.busy == null && !(state.loadFailed && state.items.isEmpty()),
                onFabClick = onAdd,
                onRandom = if (state.items.isNotEmpty()) onRandom else null,
                onLock = onLock,
                onSettings = onSettings,
            )
        }
        Column(
            Modifier.weight(1f).fillMaxHeight()
                .windowInsetsPadding(
                    WindowInsets.navigationBarsIgnoringVisibility.union(WindowInsets.displayCutout).only(
                        if (useRail) WindowInsetsSides.End else WindowInsetsSides.Horizontal,
                    ),
                )
                .nestedScroll(behavior.nestedScrollConnection),
        ) {
            GalleryHeader(
                state = state,
                model = model,
                header = header,
                elevated = scrolled,
                useRail = useRail,
                expandedSidebar = metrics.useExpandedSidebar,
                columns = resolvedColumns,
                maxColumns = maxColumns,
                onColumnsChange = onColumnsChange,
                selection = selection,
                selectedEntries = selectedEntries,
                searching = searching,
                onSearchingChange = onSearchingChange,
                onClearSelection = { onSelectionChange(emptySet()) },
                onInvertSelection = {
                    val all = state.items.mapTo(LinkedHashSet()) { it.id }
                    haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                    onSelectionChange(all - selection)
                },
                onSelectAll = {
                    val all = state.items.mapTo(LinkedHashSet()) { it.id }
                    haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                    onSelectionChange(if (selection.containsAll(all)) emptySet() else all)
                },
                onShare = { onShare(selectedEntries) },
                onBatchExport = { onBatchExport(selectedEntries) },
                onBatchRename = { onBatchRename(selectedEntries) },
                onPlaySelection = {
                    onPlaySelection(selectedEntries)
                    onSelectionChange(emptySet())
                },
                onMove = { onMoveSources(selectedEntries.map { it.id }) },
                onDelete = { onDelete(selectedEntries) },
                onRandom = onRandom,
                onSettings = onSettings,
                onLock = onLock,
                onRenameTag = { naming = TagNaming.Rename(it) },
                onDeleteTag = { deletingTag = it },
            )
            BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                val count = resolvedColumns
                val spacing = when {
                    useRail && count <= 5 -> 10.dp
                    useRail && count <= 7 -> 7.dp
                    count <= 2 -> 6.dp
                    count == 3 -> 4.dp
                    else -> 3.dp
                }
                val corner = when {
                    useRail && count <= 4 -> 20.dp
                    useRail && count <= 6 -> 16.dp
                    count == 2 -> 20.dp
                    count == 3 -> 14.dp
                    count == 4 -> 11.dp
                    count == 5 -> 9.dp
                    else -> 8.dp
                }
            val navigationBottom = WindowInsets.navigationBarsIgnoringVisibility.asPaddingValues().calculateBottomPadding()
            val filtered = state.query.isNotBlank() || state.filter != MediaFilter.All || state.selectedTag != null ||
                state.inProgressOnly || state.withLinkOnly || state.untaggedOnly
            val phase = when {
                state.loadFailed && state.items.isEmpty() -> GalleryPhase.Failed
                state.loading && state.items.isEmpty() -> GalleryPhase.Loading
                state.items.isEmpty() && filtered -> GalleryPhase.NoMatch
                state.items.isEmpty() -> GalleryPhase.Empty
                else -> GalleryPhase.Content
            }

            // Keep the tile of the item shown in the viewer on screen, so closing always lands on it.
            LaunchedEffect(openedId, count, state.openedSection) {
                val id = openedId ?: return@LaunchedEffect
                val section = state.openedSection
                val index = if (section == null || !state.grouped) {
                    state.items.indexOfFirst { it.id == id }
                } else {
                    val start = headerIndex[section] ?: return@LaunchedEffect
                    if (section in state.collapsed) return@LaunchedEffect
                    val position = sections.firstOrNull { it.key == section }?.items?.indexOfFirst { it.id == id } ?: -1
                    if (position < 0) -1 else start + 1 + position
                }
                if (index >= 0 && grid.layoutInfo.visibleItemsInfo.none { it.index == index }) {
                    grid.scrollToItem((index - count).coerceAtLeast(0))
                }
            }
            LaunchedEffect(phase) {
                if (phase == GalleryPhase.Content && !galleryIntroShown) {
                    delay(1_200)
                    galleryIntroShown = true
                }
            }

            AnimatedContent(
                targetState = phase,
                transitionSpec = { fadeIn(tween(280, delayMillis = 40)) togetherWith fadeOut(tween(180)) },
                modifier = Modifier.fillMaxSize(),
                label = "galleryPhase",
            ) { current ->
                when (current) {
                    GalleryPhase.Failed -> GalleryMessage(
                        glyph = Glyph.Image,
                        title = "媒体库暂时无法打开",
                        detail = "重新读取一次通常可以解决。",
                    ) { PrismTonalButton(onClick = { model.refresh() }) { Text("重试") } }
                    GalleryPhase.Loading -> SkeletonGrid(count, corner, spacing)
                    GalleryPhase.NoMatch -> {
                        val noFavorites = state.filter.favorites && state.query.isBlank() && state.selectedTag == null &&
                            !state.inProgressOnly && !state.withLinkOnly && !state.untaggedOnly
                        GalleryMessage(
                            glyph = if (noFavorites) Glyph.Heart else Glyph.Search,
                            title = if (noFavorites) "还没有收藏" else "没有匹配的媒体",
                            detail = if (noFavorites) "预览时点按爱心，或多选后点「收藏」，喜欢的内容会集中在这里。" else "试试其他关键词或筛选条件。",
                        ) {
                            PrismTonalButton(onClick = {
                                if (searching) onSearchingChange(false)
                                model.clearAllFilters()
                            }) { Text(if (noFavorites) "查看全部" else "清除筛选") }
                        }
                    }
                    GalleryPhase.Empty -> GalleryMessage(
                        glyph = Glyph.Image,
                        title = "还没有媒体",
                        detail = "添加本机的图片、视频和音频，加密保存在媒体库。",
                        illustration = true,
                    )
                    GalleryPhase.Content -> {
                        val currentTiles by rememberUpdatedState(tiles)
                        val currentSelection by rememberUpdatedState(selection)
                        val currentCount by rememberUpdatedState(count)
                        val intro = !galleryIntroShown
                        val placement = if (pinching) {
                            null
                        } else {
                            spring(dampingRatio = 0.85f, stiffness = 420f, visibilityThreshold = IntOffset.VisibilityThreshold)
                        }
                        val tile: @Composable LazyGridItemScope.(GridTile, Int) -> Unit = { cell, index ->
                            val entry = cell.entry
                            MediaTile(
                                entry = entry,
                                model = model,
                                corner = corner,
                                selected = entry.id in selection,
                                selecting = selecting,
                                hidden = entry.id == openedId && cell.section == state.openedSection,
                                stackDraggingSelf = stackDrag.dragged?.key == cell.key,
                                stackDropTarget = stackDrag.hoveredTarget?.key == cell.key,
                                registry = registry,
                                tileKey = cell.key,
                                introDelay = if (intro && index < 36) index * 26 else -1,
                                nowPlaying = entry.id == playingId,
                                playing = playing,
                                onClick = {
                                    when {
                                        selecting -> toggle(entry.id)
                                        entry.audio -> onPlayAudio(entry, cell.section?.let { key -> sections.firstOrNull { it.key == key }?.items })
                                        else -> model.open(entry, cell.section)
                                    }
                                },
                                onLongPress = { toggle(entry.id) },
                                modifier = Modifier.animateItem(fadeInSpec = tween(220), placementSpec = placement, fadeOutSpec = tween(160)),
                                onPeek = { onPeek(entry, cell.section, registry.boundsOf(cell.key)) },
                            )
                        }
                        val monthFormatter = remember { SimpleDateFormat("yyyy年M月", Locale.CHINA) }
                        val totalLazyItems = if (state.grouped) sections.size + tiles.size else state.items.size
                        Box(Modifier.fillMaxSize()) {
                            LazyVerticalGrid(
                                columns = GridCells.Fixed(count),
                                state = grid,
                                modifier = Modifier.fillMaxSize()
                                    .onPlaced { registry.grid = it }
                                    .galleryGestures(
                                        grid = grid,
                                        registry = registry,
                                        tiles = { currentTiles },
                                        selection = { currentSelection },
                                        onSelection = onSelectionChange,
                                        stackDrag = stackDrag,
                                        onStackCover = { video, image -> model.bindCovers(video, listOf(image), putOnTop = true) },
                                        columns = { currentCount },
                                        maxColumns = maxColumns,
                                        onColumns = onColumnsChange,
                                        onPinch = { scale ->
                                            pinching = true
                                            pinchScale = scale
                                        },
                                        onPinchEnd = {
                                            scope.launch {
                                                animate(pinchScale, 1f, animationSpec = spring(dampingRatio = 0.8f, stiffness = 380f)) { value, _ ->
                                                    pinchScale = value
                                                }
                                                pinching = false
                                            }
                                        },
                                        onPeek = { cell -> onPeek(cell.entry, cell.section, registry.boundsOf(cell.key)) },
                                        haptics = haptics,
                                        scope = scope,
                                    )
                                    .graphicsLayer {
                                        scaleX = pinchScale
                                        scaleY = pinchScale
                                        transformOrigin = TransformOrigin(0.5f, 0f)
                                    },
                                contentPadding = PaddingValues(
                                    start = metrics.pagePadding,
                                    end = metrics.pagePadding,
                                    top = 4.dp,
                                    bottom = navigationBottom + (if (selecting) 150.dp else 104.dp) + if (useRail) 0.dp else dock,
                                ),
                                horizontalArrangement = Arrangement.spacedBy(spacing),
                                verticalArrangement = Arrangement.spacedBy(spacing),
                            ) {
                                if (state.grouped) {
                                    var shown = 0
                                    sections.forEach { section ->
                                        val folded = section.key in state.collapsed
                                        stickyHeader(key = "header:${section.key}", contentType = "header") {
                                            SectionHeader(
                                                section = section,
                                                collapsed = folded,
                                                selecting = selecting,
                                                selected = section.items.count { it.id in selection },
                                                registry = registry,
                                                onToggle = { toggleSection(section.key) },
                                                onSelectSection = {
                                                    val ids = section.items.map { it.id }
                                                    val all = selection.containsAll(ids)
                                                    haptics.performHapticFeedback(if (all) HapticFeedbackType.ToggleOff else HapticFeedbackType.ToggleOn)
                                                    onSelectionChange(if (all) selection - ids.toSet() else selection + ids)
                                                },
                                                onFilter = {
                                                    if (section.tag != null) model.filterTag(section.tag) else model.filter(MediaFilter.Favorites)
                                                },
                                                onRename = section.tag?.let { tag -> { naming = TagNaming.Rename(tag) } },
                                                onDeleteTag = section.tag?.let { tag -> { deletingTag = tag } },
                                                modifier = Modifier.animateItem(fadeInSpec = tween(220), placementSpec = placement, fadeOutSpec = tween(160)),
                                            )
                                        }
                                        if (!folded) {
                                            val first = shown
                                            itemsIndexed(
                                                section.items,
                                                key = { _, item -> tileKey(section.key, item.id) },
                                                contentType = { _, _ -> "media" },
                                            ) { index, entry -> tile(GridTile(tileKey(section.key, entry.id), section.key, entry), first + index) }
                                            shown += section.items.size
                                        }
                                    }
                                } else {
                                    itemsIndexed(state.items, key = { _, item -> item.id }, contentType = { _, _ -> "media" }) { index, entry ->
                                        tile(GridTile(entry.id, null, entry), index)
                                    }
                                    if (state.items.size < state.count) {
                                        item(key = "more", span = { GridItemSpan(maxLineSpan) }) {
                                            Box(Modifier.fillMaxWidth().height(72.dp), contentAlignment = Alignment.Center) {
                                                LoadingIndicator(Modifier.size(40.dp))
                                            }
                                        }
                                    }
                                }
                            }
                            FloatingGridScrollbar(
                                state = grid,
                                totalItems = totalLazyItems,
                                columns = count,
                                topPadding = 8.dp,
                                bottomPadding = navigationBottom + (if (selecting) 148.dp else 92.dp) + dock,
                                hintForIndex = { idx ->
                                    if (state.grouped) {
                                        val owner = sections.lastOrNull { (headerIndex[it.key] ?: Int.MAX_VALUE) <= idx }
                                        owner?.let { "${it.title} · ${it.items.size}" }
                                    } else {
                                        val item = state.items.getOrNull(idx)
                                        when {
                                            item == null -> null
                                            state.sort == MediaSort.Largest -> Formatter.formatShortFileSize(context, item.bytes)
                                            state.sort == MediaSort.Duration -> if (item.duration > 0) durationLabel(item.duration) else "无时长"
                                            state.sort == MediaSort.Name -> item.name.take(8)
                                            item.imported > 0 -> monthFormatter.format(Date(item.imported))
                                            else -> "${idx + 1} / ${state.items.size}"
                                        }
                                    }
                                },
                            )
                            FloatingStackDragCard(
                                state = stackDrag,
                                model = model,
                                corner = corner,
                            )
                        }
                    }
                }
            }

            val expanded by remember { derivedStateOf { grid.firstVisibleItemIndex == 0 && grid.firstVisibleItemScrollOffset < 48 } }
            androidx.compose.animation.AnimatedVisibility(
                visible = !useRail && !selecting && !keyboard && state.busy == null && !(state.loadFailed && state.items.isEmpty()),
                modifier = Modifier.align(Alignment.BottomEnd)
                    .padding(end = 16.dp, bottom = navigationBottom + 16.dp + dock),
                enter = scaleIn(spring(dampingRatio = 0.6f, stiffness = 500f), initialScale = 0.4f) + fadeIn(),
                exit = scaleOut(tween(160), targetScale = 0.4f) + fadeOut(tween(120)),
            ) {
                PrismFab(
                    glyph = Glyph.Add,
                    label = "添加媒体",
                    onClick = onAdd,
                    expanded = expanded,
                )
            }

            // Selection mode: favourites and every tag one tap away, for all selected items at once.
            androidx.compose.animation.AnimatedVisibility(
                visible = selecting && !keyboard,
                modifier = Modifier.align(Alignment.BottomCenter)
                    .padding(start = 12.dp, end = 12.dp, bottom = navigationBottom + 12.dp),
                enter = slideInVertically(spring(dampingRatio = 0.8f, stiffness = 420f)) { it } + fadeIn(tween(160)),
                exit = slideOutVertically(tween(200, easing = Motion.EmphasizedAccelerate)) { it } + fadeOut(tween(160)),
                label = "quickTags",
            ) {
                // One video picked together with pictures: those pictures can become the video's covers.
                val coverTarget = selectedEntries.singleOrNull { it.video }
                val coverImages = selectedEntries.filter { !it.video && !it.audio }
                val canStack = coverTarget != null && coverImages.isNotEmpty() && coverImages.size == selectedEntries.size - 1
                QuickTagBar(
                    selected = selectedEntries,
                    catalog = state.catalogTags,
                    onCovers = if (canStack) {
                        {
                            model.bindCovers(coverTarget, coverImages)
                            onSelectionChange(emptySet())
                        }
                    } else {
                        null
                    },
                    onFavorite = { model.toggleMarked(selectedEntries) },
                    onTag = { tag -> model.toggleTag(selectedEntries, tag) },
                    onNewTag = { naming = TagNaming.Create },
                )
            }
            }
        }
    }

    when (val current = naming) {
        null -> Unit
        TagNaming.Create -> TagNameDialog(
            title = "新建标签",
            detail = "会添加到所选的 ${selectedEntries.size} 项。",
            initial = "",
            confirm = "添加",
            onDismiss = { naming = null },
            onConfirm = { name -> model.createTag(selectedEntries, name).also { if (it) naming = null } },
        )
        is TagNaming.Rename -> TagNameDialog(
            title = "重命名标签",
            detail = "所有带「${current.tag.name}」的文件都会改用新名称。",
            initial = current.tag.name,
            confirm = "重命名",
            onDismiss = { naming = null },
            onConfirm = { name -> model.renameTag(current.tag, name).also { if (it) naming = null } },
        )
    }
    deletingTag?.let { tag ->
        ConfirmDialog(
            glyph = Glyph.Tag,
            title = "删除标签「${tag.name}」？",
            text = "只会从文件上取下这个标签，文件本身不受影响。",
            confirm = "删除标签",
            destructive = true,
            onConfirm = {
                deletingTag = null
                model.deleteTag(tag)
            },
            onDismiss = { deletingTag = null },
        )
    }
}

/** Pinned title row of one section: tap to fold it away or open it, long press for tag actions. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SectionHeader(
    section: GallerySection,
    collapsed: Boolean,
    selecting: Boolean,
    selected: Int,
    registry: TileRegistry,
    onToggle: () -> Unit,
    onSelectSection: () -> Unit,
    onFilter: () -> Unit,
    onRename: (() -> Unit)?,
    onDeleteTag: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val haptics = LocalHapticFeedback.current
    var menu by remember { mutableStateOf(false) }
    val turn by animateFloatAsState(if (collapsed) -90f else 0f, spring(dampingRatio = 0.7f, stiffness = 500f), label = "sectionChevron")
    val favorites = section.key == FavoritesSection
    DisposableEffect(section.key) { onDispose { registry.unregisterHeader(section.key) } }
    Box(
        modifier.fillMaxWidth()
            .onPlaced { registry.registerHeader(section.key, it) }
            .background(colors.background)
            .padding(top = 6.dp, bottom = 4.dp),
    ) {
        Row(
            Modifier.fillMaxWidth().clip(SquircleShape(16.dp))
                .combinedClickable(
                    onClickLabel = if (collapsed) "展开" else "收起",
                    onLongClickLabel = "更多操作",
                    onClick = onToggle,
                    onLongClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        menu = true
                    },
                )
                .padding(start = 6.dp, end = 2.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // Title and count stay together on the left; a long tag name ellipsizes before pushing the controls out.
            Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(30.dp).background(if (favorites) FavoriteRed.copy(alpha = 0.16f) else colors.secondaryContainer, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Mark(section.glyph, if (favorites) FavoriteRed else colors.onSecondaryContainer, 16.dp)
                }
                Spacer(Modifier.width(10.dp))
                Text(
                    section.title, Modifier.weight(1f, fill = false),
                    style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.width(8.dp))
                AnimatedContent(
                    targetState = if (selecting && selected > 0) "$selected / ${section.items.size}" else "${section.items.size}",
                    transitionSpec = {
                        (slideInVertically { it / 2 } + fadeIn(tween(160))) togetherWith (slideOutVertically { -it / 2 } + fadeOut(tween(120)))
                    },
                    label = "sectionCount",
                ) { count ->
                    Text(
                        count,
                        Modifier.background(colors.surfaceContainerHigh, CircleShape).padding(horizontal = 8.dp, vertical = 2.dp),
                        color = colors.onSurfaceVariant,
                        style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                    )
                }
            }
            AnimatedVisibility(
                visible = selecting,
                enter = scaleIn(spring(dampingRatio = 0.55f, stiffness = 600f), initialScale = 0.3f) + fadeIn(),
                exit = scaleOut(tween(140), targetScale = 0.3f) + fadeOut(tween(120)),
            ) {
                Box(
                    Modifier.size(40.dp).clip(CircleShape)
                        .clickable(role = Role.Checkbox, onClickLabel = "选择本区", onClick = onSelectSection)
                        .semantics { this.selected = selected == section.items.size },
                    contentAlignment = Alignment.Center,
                ) { SelectionCheck(selected == section.items.size, ring = colors.outline) }
            }
            Box(Modifier.size(40.dp), contentAlignment = Alignment.Center) {
                Mark(
                    Glyph.ChevronDown, colors.onSurfaceVariant, 20.dp, if (collapsed) "已收起" else "已展开",
                    Modifier.graphicsLayer { rotationZ = turn },
                )
            }
        }
        val sectionActions = buildList {
            if (section.key != UntaggedSection) {
                add(
                    PopupEntry.Item(
                        label = if (section.tag != null) "只看「${section.title}」" else "只看收藏",
                        glyph = Glyph.Search,
                        onClick = onFilter,
                    ),
                )
            }
            add(
                PopupEntry.Item(
                    label = if (collapsed) "展开分区" else "收起分区",
                    glyph = Glyph.Sections,
                    onClick = onToggle,
                ),
            )
            if (onRename != null || onDeleteTag != null) add(PopupEntry.Divider)
            if (onRename != null) {
                add(PopupEntry.Item(label = "重命名标签", glyph = Glyph.Edit, onClick = onRename))
            }
            if (onDeleteTag != null) {
                add(PopupEntry.Item(label = "删除标签", glyph = Glyph.Trash, destructive = true, onClick = onDeleteTag))
            }
        }
        AnchoredPopupMenu(menu, { menu = false }, sectionActions)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun GalleryHeader(
    state: LibraryState,
    model: LibraryViewModel,
    header: TopAppBarState,
    elevated: Boolean,
    useRail: Boolean,
    expandedSidebar: Boolean,
    columns: Int,
    maxColumns: Int,
    onColumnsChange: (Int) -> Unit,
    selection: Set<String>,
    selectedEntries: List<MediaEntry>,
    searching: Boolean,
    onSearchingChange: (Boolean) -> Unit,
    onClearSelection: () -> Unit,
    onInvertSelection: () -> Unit,
    onSelectAll: () -> Unit,
    onShare: () -> Unit,
    onBatchExport: () -> Unit,
    onBatchRename: () -> Unit,
    onPlaySelection: () -> Unit,
    onMove: () -> Unit,
    onDelete: () -> Unit,
    onRandom: () -> Unit,
    onSettings: () -> Unit,
    onLock: (Offset) -> Unit,
    onRenameTag: (MediaTag) -> Unit,
    onDeleteTag: (MediaTag) -> Unit,
) {
    val context = LocalContext.current
    val metrics = LocalWindowMetrics.current
    val selecting = selection.isNotEmpty()
    val title = when {
        selecting -> "已选 ${selection.size} 项"
        expandedSidebar -> if (state.filter == MediaFilter.All) "全部媒体" else state.filter.label
        else -> "媒体库"
    }
    val selectedBytes = remember(selectedEntries) { selectedEntries.sumOf { it.bytes } }
    // On wide tablet panes the search pill docks on the right, so the hero title can stay visible beside it!
    val hideTitleForSearch = searching && !selecting && !useRail
    CollapsingHeader(
        state = header,
        title = title,
        subtitle = if (selecting) {
            "${Formatter.formatShortFileSize(context, selectedBytes)} · 点按增减，长按拖动连选"
        } else {
            "${state.count} 项 · ${Formatter.formatShortFileSize(context, state.bytes)}"
        },
        titleVisible = !hideTitleForSearch,
        elevated = elevated || selecting || (searching && !useRail),
        hasNavigation = selecting,
        titleContent = {
            AnimatedContent(
                targetState = title,
                transitionSpec = {
                    (slideInVertically(tween(260, easing = Motion.EmphasizedDecelerate)) { it / 2 } + fadeIn(tween(200))) togetherWith
                        (slideOutVertically(tween(180)) { -it / 2 } + fadeOut(tween(120))) using SizeTransform(clip = false)
                },
                label = "galleryTitle",
            ) { Text(it, style = MaterialTheme.typography.headlineLarge, maxLines = 1) }
        },
        pinned = {
            AnimatedContent(
                targetState = selecting,
                transitionSpec = {
                    (fadeIn(tween(200, delayMillis = 40)) + slideInVertically(tween(240, easing = Motion.EmphasizedDecelerate)) { it / 4 }) togetherWith
                        fadeOut(tween(120))
                },
                contentAlignment = Alignment.CenterStart,
                label = "headerSelectSwitch",
            ) { isSelecting ->
                if (isSelecting) {
                    SelectionBar(
                        hasPlayable = selectedEntries.any { it.audio || it.video },
                        hasVault = selectedEntries.any { !it.local },
                        onClear = onClearSelection,
                        onInvert = onInvertSelection,
                        onSelectAll = onSelectAll,
                        onShare = onShare,
                        onBatchRename = onBatchRename,
                        onBatchExport = onBatchExport,
                        onPlaySelection = onPlaySelection,
                        onMove = onMove,
                        onDelete = onDelete,
                    )
                } else {
                    BrowseOrSearchBar(
                        searching = searching,
                        query = state.query,
                        results = state.count,
                        hasItems = state.items.isNotEmpty(),
                        useRail = useRail,
                        onSearchingChange = onSearchingChange,
                        onQuery = model::query,
                        onRandom = onRandom,
                        onLock = onLock,
                        onSettings = onSettings,
                    )
                }
            }
        },
        below = {
            val hPad = metrics.pagePadding.coerceAtLeast(16.dp)
            Column(Modifier.fillMaxWidth().padding(start = hPad, end = hPad, top = 2.dp, bottom = 10.dp)) {
                if (!useRail) {
                    SegmentedTabs(
                        labels = MediaFilter.entries.map { it.label },
                        selected = state.filter.ordinal,
                        onSelect = { model.filter(MediaFilter.entries[it]) },
                    )
                    Spacer(Modifier.height(8.dp))
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f)) { LabelFilters(state, model, onRenameTag, onDeleteTag) }
                    if (useRail) {
                        Spacer(Modifier.width(10.dp))
                        ColumnDensityPill(
                            columns = columns,
                            minColumns = MinColumns,
                            maxColumns = maxColumns,
                            onColumnsChange = onColumnsChange,
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    SortChip(
                        sort = state.sort,
                        reverseSort = state.reverseSort,
                        onSort = { model.sort(it, reverse = false) },
                        onToggleReverse = model::toggleSortDirection,
                    )
                }
            }
        },
    )
}

@Composable
private fun ColumnDensityPill(
    columns: Int,
    minColumns: Int,
    maxColumns: Int,
    onColumnsChange: (Int) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val haptics = LocalHapticFeedback.current
    Row(
        Modifier
            .height(34.dp)
            .clip(SquircleShape(17.dp))
            .background(colors.surfaceContainerLow.copy(alpha = 0.85f))
            .border(1.dp, colors.outlineVariant, SquircleShape(17.dp))
            .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconAction(
            Glyph.Minus,
            "减少每行列数",
            {
                if (columns > minColumns) {
                    haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                    onColumnsChange(columns - 1)
                }
            },
            enabled = columns > minColumns,
            tint = colors.onSurfaceVariant,
            size = 28.dp,
            iconSize = 15.dp,
        )
        AnimatedContent(
            targetState = "$columns 列",
            transitionSpec = {
                (slideInVertically { it / 2 } + fadeIn(tween(140))) togetherWith
                    (slideOutVertically { -it / 2 } + fadeOut(tween(100))) using SizeTransform(clip = false)
            },
            label = "colDensityText",
        ) { text ->
            Text(
                text,
                Modifier.padding(horizontal = 6.dp),
                color = colors.onSurfaceVariant,
                style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                maxLines = 1,
            )
        }
        IconAction(
            Glyph.Add,
            "增加每行列数",
            {
                if (columns < maxColumns) {
                    haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                    onColumnsChange(columns + 1)
                }
            },
            enabled = columns < maxColumns,
            tint = colors.onSurfaceVariant,
            size = 28.dp,
            iconSize = 15.dp,
        )
    }
}

/**
 * Unified browse & search pinned row ported from FlClash's `GooSurface` morphing search bar:
 * tapping Search expands a capsule out of the search button across the bar while a circular `✕` cancel
 * pill pinches off to the right through a liquid metaball neck (`gooPairPath`).
 */
@Composable
private fun BrowseOrSearchBar(
    searching: Boolean,
    query: String,
    results: Int,
    hasItems: Boolean,
    useRail: Boolean,
    onSearchingChange: (Boolean) -> Unit,
    onQuery: (String) -> Unit,
    onRandom: () -> Unit,
    onLock: (Offset) -> Unit,
    onSettings: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val density = LocalDensity.current
    val metrics = LocalWindowMetrics.current
    val focus = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    var lockCenter by remember { mutableStateOf(Offset.Unspecified) }
    val morph by animateFloatAsState(
        targetValue = if (searching) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.76f, stiffness = 390f),
        label = "gooSearchMorph",
    )

    LaunchedEffect(searching) {
        if (searching) {
            runCatching { focus.requestFocus() }
        } else {
            focusManager.clearFocus()
        }
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val browseAlpha = (1f - morph * 2.4f).coerceIn(0f, 1f)
        if (browseAlpha > 0.01f) {
            Row(
                Modifier
                    .fillMaxSize()
                    .padding(horizontal = if (useRail) metrics.pagePadding.coerceAtLeast(14.dp) else 6.dp)
                    .graphicsLayer { alpha = browseAlpha },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Spacer(Modifier.weight(1f))
                if (!useRail && hasItems) {
                    IconAction(Glyph.Shuffle, "随机漫游", onRandom)
                }
                if (useRail) {
                    if (morph <= 0.02f) {
                        PrismChip(
                            label = "搜索名称、标签或链接",
                            selected = false,
                            leadingGlyph = Glyph.Search,
                            onClick = { onSearchingChange(true) },
                        )
                    }
                } else {
                    Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                        if (morph <= 0.02f) {
                            IconAction(Glyph.Search, "搜索名称、标签或链接", { onSearchingChange(true) })
                        }
                    }
                    IconAction(
                        Glyph.Lock,
                        "锁定",
                        { onLock(lockCenter) },
                        modifier = Modifier.onGloballyPositioned { lockCenter = it.boundsInRoot().center },
                    )
                    IconAction(Glyph.Settings, "设置", onSettings)
                }
            }
        }

        if (searching || morph > 0.01f) {
            val wPx = constraints.maxWidth.toFloat().coerceAtLeast(1f)
            val hPx = constraints.maxHeight.toFloat().coerceAtLeast(1f)
            val pillH = with(density) { 44.dp.toPx() }
            val topPx = (hPx - pillH) / 2f
            val bottomPx = topPx + pillH

            val sidePad = with(density) { (if (useRail) metrics.pagePadding.coerceAtLeast(16.dp) else 14.dp).toPx() }
            val originCenterPx = if (useRail) {
                (wPx - sidePad - with(density) { 80.dp.toPx() }).coerceAtLeast(pillH)
            } else {
                (wPx - with(density) { 126.dp.toPx() }).coerceAtLeast(pillH)
            }
            val originLeft = originCenterPx - pillH / 2f
            val originRight = originCenterPx + pillH / 2f

            val gapPx = with(density) { 10.dp.toPx() }
            val targetCancelRight = wPx - sidePad
            val targetCancelLeft = targetCancelRight - pillH
            val maxSearchFieldWidth = if (useRail) with(density) { 420.dp.toPx() } else Float.MAX_VALUE
            val targetFieldRight = (targetCancelLeft - gapPx).coerceAtLeast(sidePad + pillH)
            val targetFieldLeft = maxOf(sidePad, targetFieldRight - maxSearchFieldWidth)

            val minEdge = with(density) { 6.dp.toPx() }
            val fieldLeft = lerpFloat(originLeft, targetFieldLeft, morph).coerceAtLeast(minEdge)
            val fieldRight = maxOf(lerpFloat(originRight, targetFieldRight, morph), fieldLeft + pillH * 0.85f)
            val cancelLeft = lerpFloat(originLeft, targetCancelLeft, morph)
            val cancelRight = (cancelLeft + pillH).coerceAtMost(wPx - minEdge)

            val fieldRect = Rect(fieldLeft, topPx, fieldRight, bottomPx)
            val cancelRect = Rect(cancelLeft, topPx, maxOf(cancelRight, cancelLeft + pillH * 0.85f), bottomPx)
            val blendPx = with(density) { 9.4.dp.toPx() }
            val surfaceAlpha = (morph * 3.2f).coerceIn(0f, 1f)
            val barFill = colors.surfaceContainerHigh
            val barRim = colors.hairlineDivider

            Canvas(Modifier.fillMaxSize().graphicsLayer { alpha = surfaceAlpha }) {
                val goo = gooPairPath(fieldRect, cancelRect, blendPx)
                drawPath(goo, barFill)
                drawPath(goo, barRim, style = Stroke(width = 0.8.dp.toPx()))
            }

            val contentAlpha = ((morph - 0.28f) / 0.52f).coerceIn(0f, 1f)
            Box(
                Modifier
                    .offset { IntOffset(fieldRect.left.roundToInt(), fieldRect.top.roundToInt()) }
                    .size(with(density) { fieldRect.width.toDp() }, 44.dp)
                    .clip(CircleShape),
                contentAlignment = Alignment.CenterStart,
            ) {
                Row(
                    Modifier.fillMaxSize().padding(start = 13.dp, end = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Mark(Glyph.Search, colors.onSurfaceVariant, 18.dp)
                    if (morph > 0.24f) {
                        BasicTextField(
                            value = query,
                            onValueChange = onQuery,
                            singleLine = true,
                            enabled = searching,
                            textStyle = MaterialTheme.typography.bodyLarge.copy(color = colors.onSurface),
                            cursorBrush = SolidColor(colors.primary),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
                            modifier = Modifier
                                .weight(1f)
                                .padding(start = 10.dp)
                                .graphicsLayer { alpha = contentAlpha }
                                .focusRequester(focus),
                            decorationBox = { innerField ->
                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                    Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                                        if (query.isEmpty()) {
                                            Text(
                                                "搜索名称、标签、歌手或链接",
                                                color = colors.onSurfaceVariant,
                                                style = MaterialTheme.typography.bodyMedium,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                        innerField()
                                    }
                                    AnimatedVisibility(
                                        visible = query.isNotEmpty(),
                                        enter = fadeIn() + scaleIn(initialScale = 0.7f),
                                        exit = fadeOut() + scaleOut(targetScale = 0.7f),
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Text(
                                                "$results 项",
                                                Modifier.padding(start = 6.dp, end = 2.dp),
                                                color = colors.onSurfaceVariant,
                                                style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                                            )
                                            IconAction(
                                                Glyph.Close,
                                                "清空关键词",
                                                { onQuery("") },
                                                tint = colors.onSurfaceVariant,
                                                size = 36.dp,
                                                iconSize = 16.dp,
                                            )
                                        }
                                    }
                                }
                            },
                        )
                    }
                }
            }

            val closeAlpha = ((morph - 0.36f) / 0.50f).coerceIn(0f, 1f)
            Box(
                Modifier
                    .offset { IntOffset(cancelRect.left.roundToInt(), cancelRect.top.roundToInt()) }
                    .size(44.dp)
                    .graphicsLayer {
                        alpha = closeAlpha
                        rotationZ = (1f - morph.coerceIn(0f, 1f)) * -90f
                    }
                    .elasticPress(enabled = searching, maxScale = 1.12f, pull = 2.dp)
                    .clip(CircleShape)
                    .clickable(enabled = searching, role = Role.Button, onClickLabel = "关闭搜索") {
                        onSearchingChange(false)
                        onQuery("")
                    },
                contentAlignment = Alignment.Center,
            ) {
                Mark(Glyph.Close, colors.onSurfaceVariant, 19.dp, "关闭搜索")
            }
        }
    }
}

@Composable
private fun SortChip(
    sort: MediaSort,
    reverseSort: Boolean,
    onSort: (MediaSort) -> Unit,
    onToggleReverse: () -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    val active = sort != MediaSort.Newest || reverseSort
    Box {
        PrismChip(
            label = sort.labelFor(reverseSort),
            selected = active,
            leadingGlyph = if (reverseSort) Glyph.ArrowUp else Glyph.Sort,
            chevronExpanded = open,
            onClick = { open = true },
        )
        val sortEntries = buildList {
            add(PopupEntry.Header("排序方式"))
            MediaSort.entries.filter { it.primaryOption }.forEach { option ->
                val glyph = when (option) {
                    MediaSort.Newest, MediaSort.Oldest -> Glyph.Sort
                    MediaSort.Name -> Glyph.Edit
                    MediaSort.Largest -> Glyph.Folder
                    MediaSort.Duration -> Glyph.Speed
                }
                add(
                    PopupEntry.Item(
                        label = option.label,
                        glyph = glyph,
                        selected = option == sort,
                        onClick = { onSort(option) },
                    ),
                )
            }
            add(PopupEntry.Divider)
            add(
                PopupEntry.Item(
                    label = if (reverseSort) "恢复默认方向（${sort.label}）" else "反转方向（${sort.reversedLabel}）",
                    glyph = if (reverseSort) Glyph.ArrowDown else Glyph.ArrowUp,
                    selected = reverseSort,
                    onClick = onToggleReverse,
                ),
            )
        }
        AnchoredPopupMenu(open, { open = false }, sortEntries)
    }
}

@Composable
private fun SelectionBar(
    hasPlayable: Boolean,
    hasVault: Boolean,
    onClear: () -> Unit,
    onInvert: () -> Unit,
    onSelectAll: () -> Unit,
    onShare: () -> Unit,
    onBatchRename: () -> Unit,
    onBatchExport: () -> Unit,
    onPlaySelection: () -> Unit,
    onMove: () -> Unit,
    onDelete: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    var moreOpen by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxSize().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        IconAction(Glyph.Close, "退出选择", onClear)
        Spacer(Modifier.weight(1f))
        IconAction(Glyph.Invert, "反选", onInvert)
        IconAction(Glyph.SelectAll, "全选", onSelectAll)
        IconAction(Glyph.Share, "分享所选", onShare)
        IconAction(Glyph.Trash, "删除所选", onDelete, tint = colors.destructive)
        Box {
            IconAction(Glyph.More, "更多批量操作", { moreOpen = true })
            val batchEntries = buildList {
                if (hasPlayable) {
                    add(
                        PopupEntry.Item(
                            label = "作为队列连续播放",
                            glyph = Glyph.QueueAdd,
                            onClick = onPlaySelection,
                        ),
                    )
                }
                add(
                    PopupEntry.Item(
                        label = "批量重命名",
                        glyph = Glyph.Edit,
                        enabled = hasVault,
                        onClick = onBatchRename,
                    ),
                )
                add(
                    PopupEntry.Item(
                        label = "导出到文件夹",
                        glyph = Glyph.Download,
                        enabled = hasVault,
                        onClick = onBatchExport,
                    ),
                )
                add(PopupEntry.Divider)
                add(
                    PopupEntry.Item(
                        label = "移出本机原件",
                        glyph = Glyph.Folder,
                        enabled = hasVault,
                        onClick = onMove,
                    ),
                )
            }
            AnchoredPopupMenu(moreOpen, { moreOpen = false }, batchEntries)
        }
    }
}

/** How much longer than a long press a finger must rest on a tile, without moving, to open its peek. */
private const val PeekExtraMillis = 500L

/** Live drag state for HyperOS-style long-press drag-to-stack right on the gallery grid. */
internal class StackDragState {
    var dragged by mutableStateOf<GridTile?>(null)
    var pointerInGrid by mutableStateOf(Offset.Zero)
    var cardSizePx by mutableStateOf(Size.Zero)
    var hoveredTarget by mutableStateOf<GridTile?>(null)
    var velocityX by mutableFloatStateOf(0f)

    fun reset() {
        dragged = null
        hoveredTarget = null
        velocityX = 0f
    }
}

private fun canStackTogether(a: MediaEntry, b: MediaEntry): Boolean {
    if (a.id == b.id || a.local || b.local || a.audio || b.audio) return false
    return (a.video && !b.video) || (!a.video && b.video)
}

/**
 * Grid-level gestures that tiles cannot express on their own: pinch to change the column count, long-press then
 * drag to stack cards (HyperOS desktop card-stacking when starting from browse mode) or range-select (when already
 * selecting), and a longer, still hold that opens a tile's interactive stack peek.
 */
private fun Modifier.galleryGestures(
    grid: LazyGridState,
    registry: TileRegistry,
    tiles: () -> List<GridTile>,
    selection: () -> Set<String>,
    onSelection: (Set<String>) -> Unit,
    stackDrag: StackDragState,
    onStackCover: (video: MediaEntry, image: MediaEntry) -> Unit,
    columns: () -> Int,
    maxColumns: Int,
    onColumns: (Int) -> Unit,
    onPinch: (Float) -> Unit,
    onPinchEnd: () -> Unit,
    onPeek: (GridTile) -> Unit,
    haptics: HapticFeedback,
    scope: CoroutineScope,
): Modifier = pointerInput(grid, registry, maxColumns, stackDrag) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        val slop = viewConfiguration.touchSlop
        val outcome = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
            var result: GridGesture? = null
            while (result == null) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                val change = event.changes.firstOrNull { it.id == down.id }
                result = when {
                    event.changes.count { it.pressed } >= 2 -> GridGesture.Pinch
                    change == null || !change.pressed -> GridGesture.Released
                    change.isConsumed || (change.position - down.position).getDistance() > slop -> GridGesture.Scrolled
                    else -> null
                }
            }
            result
        }
        when (outcome) {
            GridGesture.Pinch -> {
                pinchColumns(columns, maxColumns, onColumns, onPinch, haptics)
                onPinchEnd()
            }
            null -> dragSelectOrStack(down, grid, registry, tiles, selection, onSelection, stackDrag, onStackCover, onPeek, haptics, scope)
            else -> Unit
        }
    }
}

/**
 * The grid follows the fingers while pinching. Crossing a step swaps the column count and rescales the new layout
 * so tiles keep their on-screen size, which makes the change read as one continuous zoom.
 */
private suspend fun AwaitPointerEventScope.pinchColumns(
    columns: () -> Int,
    maxColumns: Int,
    onColumns: (Int) -> Unit,
    onPinch: (Float) -> Unit,
    haptics: HapticFeedback,
) {
    var scale = 1f
    while (true) {
        val event = awaitPointerEvent(PointerEventPass.Initial)
        if (event.changes.none { it.pressed }) break
        if (event.changes.count { it.pressed } >= 2) {
            scale *= event.calculateZoom()
            val current = columns()
            when {
                scale > 1.3f && current > MinColumns -> {
                    onColumns(current - 1)
                    scale *= (current - 1) / current.toFloat()
                    haptics.performHapticFeedback(HapticFeedbackType.GestureThresholdActivate)
                }
                scale < 0.77f && current < maxColumns -> {
                    onColumns(current + 1)
                    scale *= (current + 1) / current.toFloat()
                    haptics.performHapticFeedback(HapticFeedbackType.GestureThresholdActivate)
                }
            }
            scale = scale.coerceIn(0.7f, 1.45f)
            onPinch(scale)
        }
        event.changes.forEach { if (it.positionChanged()) it.consume() }
    }
}

/**
 * After a long press the tile is armed:
 * - Lifting without moving selects the tile.
 * - Keeping the finger still for another [PeekExtraMillis] opens the HyperOS interactive stack peek.
 * - Dragging while already selecting performs range selection; dragging an image or video in browse mode when a
 *   stackable counterpart is in the grid lifts the card into HyperOS drag-to-stack mode.
 */
private suspend fun AwaitPointerEventScope.dragSelectOrStack(
    down: PointerInputChange,
    grid: LazyGridState,
    registry: TileRegistry,
    tiles: () -> List<GridTile>,
    selection: () -> Set<String>,
    onSelection: (Set<String>) -> Unit,
    stackDrag: StackDragState,
    onStackCover: (video: MediaEntry, image: MediaEntry) -> Unit,
    onPeek: (GridTile) -> Unit,
    haptics: HapticFeedback,
    scope: CoroutineScope,
) {
    val anchorKey = registry.idAt(down.position) ?: return
    val currentList = tiles()
    val anchor = currentList.indexOfFirst { it.key == anchorKey }.takeIf { it >= 0 } ?: return
    val anchorTile = currentList[anchor]
    val before = selection()
    val canDragStack = before.isEmpty() && !anchorTile.entry.audio && !anchorTile.entry.local &&
        currentList.any { canStackTogether(anchorTile.entry, it.entry) }
    val adding = anchorTile.entry.id !in before
    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
    var last = anchor
    var selectingRange = false
    var stacking = false

    fun select(target: Int) {
        val list = tiles()
        val range = (minOf(anchor, target)..maxOf(anchor, target)).mapNotNull { list.getOrNull(it)?.entry?.id }
        onSelection(if (adding) before + range else before - range.toSet())
    }

    fun startSelect() {
        if (!selectingRange && !stacking) {
            selectingRange = true
            select(anchor)
        }
    }

    fun updateStackHover(position: Offset) {
        val key = registry.idAt(position)
        val candidate = key?.let { k -> tiles().firstOrNull { it.key == k } }
        val valid = candidate?.takeIf { canStackTogether(anchorTile.entry, it.entry) }
        if (valid?.key != stackDrag.hoveredTarget?.key) {
            stackDrag.hoveredTarget = valid
            if (valid != null) haptics.performHapticFeedback(HapticFeedbackType.GestureThresholdActivate)
        }
    }

    fun startStackDrag(position: Offset) {
        if (stacking || selectingRange) return
        stacking = true
        val bounds = registry.localBoundsOf(anchorKey)
        stackDrag.cardSizePx = bounds?.size ?: Size(280f, 280f)
        stackDrag.pointerInGrid = position
        stackDrag.dragged = anchorTile
        stackDrag.hoveredTarget = null
        stackDrag.velocityX = 0f
        haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
        updateStackHover(position)
    }

    fun trackSelect(position: Offset) {
        val key = registry.idAt(position) ?: return
        val index = tiles().indexOfFirst { it.key == key }
        if (index >= 0 && index != last) {
            last = index
            select(index)
            haptics.performHapticFeedback(HapticFeedbackType.SegmentFrequentTick)
        }
    }

    var pointer = down.position
    var prevPointer = down.position
    val slop = viewConfiguration.touchSlop
    val zone = 72.dp.toPx()
    val maxStep = 22.dp.toPx()
    val longPress = viewConfiguration.longPressTimeoutMillis
    val peekAt = down.uptimeMillis + longPress + PeekExtraMillis
    var now = down.uptimeMillis + longPress
    val autoScroll = scope.launch {
        while (isActive) {
            val height = grid.layoutInfo.viewportSize.height.toFloat()
            val activeDrag = selectingRange || stacking
            val step = when {
                !activeDrag -> 0f
                pointer.y < zone -> -maxStep * (1f - pointer.y / zone).coerceIn(0f, 1f)
                pointer.y > height - zone -> maxStep * (1f - (height - pointer.y) / zone).coerceIn(0f, 1f)
                else -> 0f
            }
            if (step != 0f) {
                grid.scrollBy(step)
                if (stacking) updateStackHover(pointer) else trackSelect(pointer)
            }
            withFrameNanos { }
        }
    }
    try {
        while (true) {
            val event = if (selectingRange || stacking) {
                awaitPointerEvent(PointerEventPass.Initial)
            } else {
                withTimeoutOrNull((peekAt - now).coerceAtLeast(1L)) { awaitPointerEvent(PointerEventPass.Initial) }
            }
            if (event == null) {
                // Held still long enough: open the HyperOS interactive stack peek.
                haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                tiles().firstOrNull { it.key == anchorKey }?.let(onPeek)
                while (true) {
                    val rest = awaitPointerEvent(PointerEventPass.Initial)
                    rest.changes.forEach { it.consume() }
                    if (rest.changes.none { it.pressed }) break
                }
                return
            }
            val change = event.changes.firstOrNull { it.id == down.id } ?: break
            event.changes.forEach { it.consume() }
            now = change.uptimeMillis
            if (!change.pressed) {
                if (stacking) {
                    val target = stackDrag.hoveredTarget
                    if (target != null && canStackTogether(anchorTile.entry, target.entry)) {
                        haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                        val video = if (anchorTile.entry.video) anchorTile.entry else target.entry
                        val image = if (anchorTile.entry.video) target.entry else anchorTile.entry
                        onStackCover(video, image)
                    }
                } else {
                    startSelect()
                }
                break
            }
            prevPointer = pointer
            pointer = change.position
            if (!selectingRange && !stacking && (pointer - down.position).getDistance() > slop) {
                if (canDragStack) startStackDrag(pointer) else startSelect()
            }
            if (stacking) {
                stackDrag.pointerInGrid = pointer
                stackDrag.velocityX = (stackDrag.velocityX * 0.65f + (pointer.x - prevPointer.x) * 0.35f).coerceIn(-40f, 40f)
                updateStackHover(pointer)
            } else if (selectingRange) {
                trackSelect(pointer)
            }
        }
    } finally {
        autoScroll.cancel()
        stackDrag.reset()
    }
}

/** Floating lifted card overlay for HyperOS-style drag-to-stack with luminous border, tilt, and magnetic shrink. */
@Composable
private fun BoxScope.FloatingStackDragCard(
    state: StackDragState,
    model: LibraryViewModel,
    corner: Dp,
) {
    val dragged = state.dragged ?: return
    val colors = MaterialTheme.colorScheme
    val density = LocalDensity.current
    val hoveringTarget = state.hoveredTarget != null
    val scale by animateFloatAsState(
        if (hoveringTarget) 0.76f else 1.06f,
        spring(dampingRatio = 0.66f, stiffness = 440f),
        label = "stackDragScale",
    )
    val tilt by animateFloatAsState(
        if (hoveringTarget) -6.5f else (state.velocityX * 0.42f).coerceIn(-10f, 10f),
        spring(dampingRatio = 0.72f, stiffness = 360f),
        label = "stackDragTilt",
    )
    val widthDp = with(density) { state.cardSizePx.width.coerceIn(140f, 360f).toDp() }
    val heightDp = with(density) { state.cardSizePx.height.coerceIn(140f, 360f).toDp() }
    val cardShape = SquircleShape((corner + 4.dp).coerceAtLeast(16.dp))
    val offsetX = (state.pointerInGrid.x - state.cardSizePx.width.coerceIn(140f, 360f) / 2f).roundToInt()
    val offsetY = (state.pointerInGrid.y - state.cardSizePx.height.coerceIn(140f, 360f) / 2f - with(density) { 18.dp.toPx() }).roundToInt()

    Column(
        Modifier
            .offset { IntOffset(offsetX, offsetY - with(density) { 34.dp.toPx() }.roundToInt()) }
            .width(widthDp)
            .graphicsLayer { clip = false },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        androidx.compose.material3.Surface(
            shape = CircleShape,
            color = if (hoveringTarget) colors.primary else Color(0xD91A1F2B),
            contentColor = if (hoveringTarget) colors.onPrimary else Color.White,
            shadowElevation = 8.dp,
        ) {
            Row(
                Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Mark(Glyph.Stack, if (hoveringTarget) colors.onPrimary else Color(0xFFB5C3FF), 13.dp)
                Text(
                    when {
                        hoveringTarget -> "松手叠为封面"
                        dragged.entry.video -> "拖到图片设为封面"
                        else -> "拖到视频叠为封面"
                    },
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    maxLines = 1,
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        Box(
            Modifier
                .size(widthDp, heightDp)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                    rotationZ = tilt
                }
                .shadow(22.dp, cardShape, ambientColor = colors.primary.copy(alpha = 0.45f), spotColor = colors.primary.copy(alpha = 0.55f))
                .clip(cardShape)
                .background(colors.surfaceContainerHigh)
                .border(
                    width = if (hoveringTarget) 2.2.dp else 1.2.dp,
                    brush = Brush.linearGradient(
                        listOf(
                            Color.White.copy(alpha = 0.72f),
                            colors.primary.copy(alpha = 0.85f),
                            Color.White.copy(alpha = 0.36f),
                        ),
                    ),
                    shape = cardShape,
                ),
        ) {
            Thumbnail(dragged.entry, model)
            // HyperOS luminous touch sheen inside the lifted card
            Box(
                Modifier
                    .fillMaxSize()
                    .background(
                        Brush.radialGradient(
                            colors = listOf(Color.White.copy(alpha = if (hoveringTarget) 0.24f else 0.14f), Color.Transparent),
                        ),
                    ),
            )
            if (dragged.entry.video) VideoBadge(dragged.entry.duration)
        }
    }
}

@Composable
private fun StackBackingThumbnail(id: String, model: LibraryViewModel, dimAlpha: Float) = key(id) {
    val cached = remember(id) { model.cachedThumbnailById(id) }
    val bitmap by produceState(cached, id) {
        if (value == null) value = model.thumbnailById(id)
    }
    val image = remember(bitmap) { bitmap?.asImageBitmap() }
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surfaceContainerHighest)) {
        if (image != null) {
            Image(image, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        }
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = dimAlpha)))
    }
}

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
internal fun MediaTile(
    entry: MediaEntry,
    model: LibraryViewModel,
    corner: Dp,
    selected: Boolean,
    selecting: Boolean,
    hidden: Boolean,
    registry: TileRegistry?,
    tileKey: String,
    introDelay: Int,
    nowPlaying: Boolean,
    playing: Boolean,
    onClick: () -> Unit,
    onLongPress: (() -> Unit)?,
    modifier: Modifier = Modifier,
    onPeek: (() -> Unit)? = null,
    stackDraggingSelf: Boolean = false,
    stackDropTarget: Boolean = false,
) {
    val colors = MaterialTheme.colorScheme
    val appear = remember { Animatable(if (introDelay >= 0) 0f else 1f) }
    LaunchedEffect(Unit) {
        if (introDelay >= 0) {
            delay(introDelay.toLong())
            appear.animateTo(1f, spring(dampingRatio = 0.75f, stiffness = 260f))
        }
    }
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        when {
            stackDropTarget -> 1.07f
            stackDraggingSelf -> 0.91f
            selected -> 0.84f
            pressed -> 0.95f
            else -> 1f
        },
        spring(dampingRatio = 0.62f, stiffness = 500f),
        label = "tileScale",
    )
    val dragGhostAlpha by animateFloatAsState(
        if (stackDraggingSelf) 0.24f else 1f,
        tween(150),
        label = "tileDragGhost",
    )
    val radius by animateDpAsState(if (selected) corner + 10.dp else corner, Motion.smooth(), label = "tileCorner")
    val backdrop by animateColorAsState(if (selected) colors.primaryContainer else Color.Transparent, tween(200), label = "tileBackdrop")
    DisposableEffect(tileKey) { onDispose { registry?.unregister(tileKey) } }
    Box(
        modifier
            .aspectRatio(1f)
            .graphicsLayer {
                val progress = appear.value
                alpha = progress.coerceIn(0f, 1f) * dragGhostAlpha
                translationY = (1f - progress) * 28.dp.toPx()
                val grow = 0.9f + 0.1f * progress
                scaleX = grow
                scaleY = grow
            }
            .onPlaced { registry?.register(tileKey, it) }
            .background(backdrop, SquircleShape(corner))
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClickLabel = if (selecting) "选择" else "预览",
                role = Role.Button,
                onClick = onClick,
            )
            .semantics {
                contentDescription = entry.name
                this.selected = selected
                if (onLongPress != null) {
                    onLongClick(label = "多选") {
                        onLongPress()
                        true
                    }
                }
                if (onPeek != null) {
                    customActions = listOf(CustomAccessibilityAction("查看封面和信息") {
                        onPeek()
                        true
                    })
                }
            },
    ) {
        // HyperOS-style top-peeking multi-layer photo stack showing real 2nd/3rd cover previews behind the front card.
        val stacked = entry.video && entry.covers.isNotEmpty()
        val secondBackingId = if (stacked) entry.covers.getOrNull(1) ?: entry.id else null
        val thirdBackingId = if (stacked) entry.covers.getOrNull(2) ?: if (entry.covers.size >= 2) entry.id else null else null
        val frontTopInset = when {
            thirdBackingId != null -> 9.dp
            stacked -> 5.5.dp
            else -> 0.dp
        }
        if (thirdBackingId != null) {
            val backShape = SquircleShape((radius - 3.dp).coerceAtLeast(6.dp))
            Box(
                Modifier.fillMaxSize()
                    .padding(start = 11.dp, end = 11.dp, top = 0.dp, bottom = 10.dp)
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                        alpha = if (hidden) 0f else 1f
                    }
                    .clip(backShape)
                    .border(0.7.dp, Color.White.copy(alpha = 0.24f), backShape),
            ) {
                StackBackingThumbnail(thirdBackingId, model, dimAlpha = 0.42f)
            }
        }
        if (secondBackingId != null) {
            val midShape = SquircleShape((radius - 1.5.dp).coerceAtLeast(7.dp))
            Box(
                Modifier.fillMaxSize()
                    .padding(start = 5.5.dp, end = 5.5.dp, top = if (thirdBackingId != null) 4.5.dp else 0.dp, bottom = 5.dp)
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                        alpha = if (hidden) 0f else 1f
                    }
                    .clip(midShape)
                    .border(0.8.dp, Color.White.copy(alpha = 0.30f), midShape),
            ) {
                StackBackingThumbnail(secondBackingId, model, dimAlpha = 0.22f)
            }
        }
        val frontShape = SquircleShape(radius)
        Box(
            Modifier.fillMaxSize()
                .padding(top = frontTopInset)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                    alpha = if (hidden) 0f else 1f
                }
                .onPlaced { registry?.registerVisual(tileKey, it, radius) }
                .then(if (stacked) Modifier.shadow(5.dp, frontShape, ambientColor = Color.Black.copy(alpha = 0.38f)) else Modifier)
                .clip(frontShape)
                .background(colors.surfaceContainerHigh)
                .then(
                    if (stacked) {
                        Modifier.border(
                            0.8.dp,
                            Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.34f), Color.Transparent)),
                            frontShape,
                        )
                    } else {
                        Modifier
                    },
                ),
        ) {
            if (entry.audio) AudioTile(entry, model) else Thumbnail(entry, model)
            if (entry.video) VideoBadge(entry.duration)
            val progress = entry.progressFraction
            if (progress > 0f) {
                Box(
                    Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .height(3.dp)
                        .background(Color.Black.copy(alpha = 0.36f)),
                ) {
                    Box(
                        Modifier
                            .fillMaxHeight()
                            .fillMaxWidth(progress)
                            .background(colors.primary),
                    )
                }
            }
            if (stacked || entry.link != null) {
                Row(
                    Modifier.align(Alignment.BottomStart).padding(start = 5.dp, bottom = 5.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.46f))
                        .border(0.6.dp, Color.White.copy(alpha = 0.22f), CircleShape)
                        .then(
                            if (stacked && !selecting && onPeek != null) {
                                Modifier.clickable(role = Role.Button, onClickLabel = "展开封面堆叠", onClick = onPeek)
                            } else {
                                Modifier
                            },
                        )
                        .padding(horizontal = 6.5.dp, vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    if (stacked) {
                        Mark(Glyph.Stack, Color.White, 11.dp, "${entry.covers.size} 张封面")
                        Text(
                            "${entry.covers.size}", color = Color.White,
                            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                        )
                    }
                    if (entry.link != null) Mark(Glyph.Link, Color.White, 11.dp, "有链接")
                }
            }
            androidx.compose.animation.AnimatedVisibility(
                visible = entry.marked,
                modifier = Modifier.align(Alignment.TopEnd).padding(top = 6.dp, end = if (nowPlaying) 34.dp else 6.dp),
                enter = scaleIn(spring(dampingRatio = 0.4f, stiffness = 600f), initialScale = 0.2f) + fadeIn(),
                exit = scaleOut(tween(140), targetScale = 0.2f) + fadeOut(tween(120)),
            ) {
                Box(
                    Modifier.size(22.dp).background(Color.Black.copy(alpha = 0.32f), CircleShape),
                    contentAlignment = Alignment.Center,
                ) { Mark(Glyph.HeartFilled, FavoriteRed, 13.dp, "已收藏") }
            }
            androidx.compose.animation.AnimatedVisibility(
                visible = nowPlaying,
                modifier = Modifier.align(Alignment.TopEnd).padding(6.dp),
                enter = scaleIn(spring(dampingRatio = 0.5f, stiffness = 500f)) + fadeIn(),
                exit = scaleOut() + fadeOut(),
            ) {
                Box(
                    Modifier.size(24.dp).background(Color.Black.copy(alpha = 0.4f), CircleShape)
                        .semantics { contentDescription = if (playing) "正在播放" else "已暂停" },
                    contentAlignment = Alignment.Center,
                ) { Equalizer(playing, Color.White, Modifier.size(12.dp)) }
            }
        }
        // HyperOS luminous glowing merge frame when a dragged card hovers over this stackable target
        if (stackDropTarget) {
            val haloTransition = rememberInfiniteTransition(label = "stackMergeHalo")
            val sweepDeg by haloTransition.animateFloat(
                initialValue = 0f,
                targetValue = 360f,
                animationSpec = infiniteRepeatable(tween(1400, easing = LinearEasing), RepeatMode.Restart),
                label = "haloAngle",
            )
            val primaryColor = colors.primary
            val tertiaryColor = colors.tertiary
            Canvas(
                Modifier
                    .fillMaxSize()
                    .padding(top = frontTopInset)
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                    },
            ) {
                val strokePx = 3.dp.toPx()
                val cr = CornerRadius(radius.toPx(), radius.toPx())
                val rad = Math.toRadians(sweepDeg.toDouble())
                val dx = cos(rad).toFloat() * size.width * 0.72f
                val dy = sin(rad).toFloat() * size.height * 0.72f
                val c = Offset(size.width / 2f, size.height / 2f)
                drawRoundRect(
                    color = primaryColor.copy(alpha = 0.16f),
                    cornerRadius = cr,
                )
                drawRoundRect(
                    brush = Brush.linearGradient(
                        colors = listOf(Color.White, primaryColor, tertiaryColor, Color.White.copy(alpha = 0.85f)),
                        start = Offset(c.x - dx, c.y - dy),
                        end = Offset(c.x + dx, c.y + dy),
                    ),
                    cornerRadius = cr,
                    style = Stroke(width = strokePx),
                )
            }
            androidx.compose.material3.Surface(
                modifier = Modifier.align(Alignment.TopCenter).padding(top = frontTopInset + 6.dp),
                shape = CircleShape,
                color = colors.primary,
                contentColor = colors.onPrimary,
                shadowElevation = 6.dp,
            ) {
                Text(
                    if (stacked) "+1 封面" else "叠为封面",
                    Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    maxLines = 1,
                )
            }
        }
        AnimatedVisibility(
            visible = selecting,
            modifier = Modifier.align(Alignment.TopStart).padding(top = frontTopInset + 7.dp, start = 7.dp),
            enter = scaleIn(spring(dampingRatio = 0.55f, stiffness = 600f), initialScale = 0.3f) + fadeIn(),
            exit = scaleOut(tween(140), targetScale = 0.3f) + fadeOut(tween(120)),
        ) { SelectionCheck(selected) }
    }
}

@Composable
private fun Thumbnail(entry: MediaEntry, model: LibraryViewModel) = key(entry.id, entry.cover) {
    val colors = MaterialTheme.colorScheme
    val cached = remember(entry.id, entry.cover) { model.cachedThumbnail(entry) }
    val bitmap by produceState<Bitmap?>(cached, entry.id, entry.cover) {
        if (value == null && entry.previewable) value = model.thumbnail(entry)
    }
    val reveal = remember(entry.id, entry.cover) { Animatable(if (cached != null) 1f else 0f) }
    // A stacked video opens on its own frame, not the cover: have that ready before the viewer asks for it.
    LaunchedEffect(entry.id, entry.cover) { if (entry.video && entry.cover != null) model.frame(entry) }
    LaunchedEffect(bitmap) { if (bitmap != null) reveal.animateTo(1f, tween(260)) }
    val image = bitmap
    if (image != null) {
        val painted = remember(image) { image.asImageBitmap() }
        Image(
            painted, null,
            Modifier.fillMaxSize().graphicsLayer { alpha = reveal.value },
            contentScale = ContentScale.Crop,
        )
    } else if (!entry.previewable) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Mark(if (entry.video) Glyph.Video else Glyph.Image, colors.onSurfaceVariant.copy(alpha = 0.6f), 26.dp)
        }
    }
}

/** Audio tiles: the cover (or a generated one), with the title over a soft scrim since sound has no picture. */
@Composable
private fun BoxScope.AudioTile(entry: MediaEntry, model: LibraryViewModel) {
    val cached = remember(entry.id) { model.cachedThumbnail(entry) }
    val bitmap by produceState(cached, entry.id) {
        if (value == null && entry.thumbnail) value = model.thumbnail(entry)
    }
    AlbumArt(entry, bitmap, Modifier.fillMaxSize(), glyphSize = 30.dp)
    Box(
        Modifier.align(Alignment.BottomCenter).fillMaxWidth().fillMaxHeight(0.55f)
            .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.58f)))),
    )
    Column(Modifier.align(Alignment.BottomStart).padding(start = 8.dp, end = 8.dp, bottom = 6.dp)) {
        val shadow = Shadow(Color.Black.copy(alpha = 0.4f), Offset(0f, 1f), 4f)
        Text(
            entry.displayTitle, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis,
            style = MaterialTheme.typography.labelMedium.copy(shadow = shadow),
        )
        if (entry.duration > 0) {
            Text(
                durationLabel(entry.duration), color = Color.White.copy(alpha = 0.82f),
                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum", shadow = shadow),
            )
        }
    }
}

@Composable
private fun BoxScope.VideoBadge(duration: Long) {
    Box(
        Modifier.align(Alignment.BottomCenter).fillMaxWidth().fillMaxHeight(0.42f)
            .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.5f)))),
    )
    Row(
        Modifier.align(Alignment.BottomEnd).padding(end = 7.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Mark(Glyph.Play, Color.White, 11.dp)
        if (duration > 0) {
            Spacer(Modifier.width(3.dp))
            Text(
                durationLabel(duration),
                color = Color.White,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFeatureSettings = "tnum",
                    shadow = Shadow(Color.Black.copy(alpha = 0.4f), Offset(0f, 1f), 4f),
                ),
            )
        }
    }
}

@Composable
private fun SelectionCheck(selected: Boolean, ring: Color = Color.White) {
    val colors = MaterialTheme.colorScheme
    val fill by animateColorAsState(
        if (selected) colors.primary else if (ring == Color.White) Color.Black.copy(alpha = 0.2f) else Color.Transparent,
        tween(160), label = "checkFill",
    )
    val edge by animateColorAsState(if (selected) colors.primary else ring, tween(160), label = "checkRing")
    Box(
        Modifier.size(24.dp).background(fill, CircleShape).border(2.dp, edge, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        AnimatedVisibility(
            visible = selected,
            enter = scaleIn(spring(dampingRatio = 0.45f, stiffness = 700f), initialScale = 0.2f) + fadeIn(),
            exit = scaleOut(tween(120), targetScale = 0.2f) + fadeOut(tween(100)),
        ) { Mark(Glyph.Check, colors.onPrimary, 16.dp) }
    }
}

@Composable
private fun SkeletonGrid(columns: Int, corner: Dp, spacing: Dp) {
    val colors = MaterialTheme.colorScheme
    val transition = rememberInfiniteTransition(label = "skeleton")
    val pulse by transition.animateFloat(
        initialValue = 0.4f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(850, easing = Motion.Standard), RepeatMode.Reverse),
        label = "skeletonPulse",
    )
    LazyVerticalGrid(
        columns = GridCells.Fixed(columns),
        userScrollEnabled = false,
        contentPadding = PaddingValues(start = 10.dp, end = 10.dp, top = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(spacing),
        verticalArrangement = Arrangement.spacedBy(spacing),
        modifier = Modifier.fillMaxSize().clearAndSetSemantics { },
    ) {
        items(columns * 7) { index ->
            Box(
                Modifier.aspectRatio(1f)
                    .graphicsLayer { alpha = (pulse - (index % columns) * 0.08f).coerceIn(0.3f, 1f) }
                    .clip(RoundedCornerShape(corner))
                    .background(colors.surfaceContainerHigh),
            )
        }
    }
}

@Composable
private fun GalleryMessage(
    glyph: Glyph,
    title: String,
    detail: String,
    illustration: Boolean = false,
    action: (@Composable () -> Unit)? = null,
) {
    val colors = MaterialTheme.colorScheme
    Column(
        Modifier.fillMaxSize().padding(horizontal = 32.dp).padding(bottom = 120.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        if (illustration) {
            FloatingCards()
        } else {
            GlyphBadge(glyph, colors.primary, size = 72.dp, iconSize = 34.dp)
        }
        Spacer(Modifier.height(24.dp))
        Text(title, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
        Text(
            detail, Modifier.padding(top = 8.dp).widthIn(max = 320.dp),
            color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center,
        )
        if (action != null) {
            Spacer(Modifier.height(20.dp))
            action()
        }
    }
}

/** Empty-library illustration: three photo cards drifting gently, drawn with theme colours. */
@Composable
internal fun FloatingCards() {
    val colors = MaterialTheme.colorScheme
    val transition = rememberInfiniteTransition(label = "emptyCards")
    val drift by transition.animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(2600, easing = Motion.Standard), RepeatMode.Reverse),
        label = "drift",
    )
    Box(Modifier.size(width = 200.dp, height = 150.dp).clearAndSetSemantics { }, contentAlignment = Alignment.Center) {
        Box(
            Modifier.offset(x = (-44).dp, y = 10.dp)
                .graphicsLayer {
                    rotationZ = -13f
                    translationY = -5.dp.toPx() * drift
                }
                .size(width = 84.dp, height = 104.dp)
                .background(colors.tertiaryContainer, RoundedCornerShape(22.dp)),
        )
        Box(
            Modifier.offset(x = 44.dp, y = 12.dp)
                .graphicsLayer {
                    rotationZ = 11f
                    translationY = -6.dp.toPx() * (1f - drift)
                }
                .size(width = 84.dp, height = 104.dp)
                .background(colors.secondaryContainer, RoundedCornerShape(22.dp)),
        )
        Box(
            Modifier.graphicsLayer { translationY = -8.dp.toPx() * drift }
                .size(width = 100.dp, height = 120.dp)
                .shadow(10.dp, RoundedCornerShape(24.dp))
                .background(colors.primaryContainer, RoundedCornerShape(24.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Mark(Glyph.Image, colors.onPrimaryContainer, 42.dp)
            Text(
                "+",
                Modifier.align(Alignment.BottomEnd).padding(10.dp),
                color = colors.onPrimaryContainer,
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
            )
        }
    }
}
