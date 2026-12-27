package com.mediacompact.app

import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import android.app.Activity
import android.graphics.Bitmap
import android.os.CancellationSignal
import android.text.format.Formatter
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsIgnoringVisibility
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberTopAppBarState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.sin

/** Clip for the lock and unlock transition: a circle growing from (or shrinking into) [origin]. */
internal class CircularRevealShape(private val progress: Float, private val origin: Offset) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val center = if (origin.isSpecified) origin else Offset(size.width / 2f, size.height / 2f)
        val radius = hypot(max(center.x, size.width - center.x), max(center.y, size.height - center.y)) * progress
        return Outline.Generic(Path().apply { addOval(Rect(center, radius)) })
    }
}

/**
 * What the app shows while locked: an ordinary media player that only knows the files opened from the device in
 * this session. Nothing from the vault appears here, including music it may still be playing in the background.
 * Holding the title for about a second is the only way to the PIN pad.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class, ExperimentalSharedTransitionApi::class)
@Composable
internal fun DecoyHome(
    model: LibraryViewModel,
    pinLength: Int,
    waitSeconds: () -> Int,
    onUnlock: suspend (CharArray) -> UnlockResult,
    onOrigin: (Offset) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val haptics = LocalHapticFeedback.current
    val context = LocalContext.current
    val density = LocalDensity.current
    val metrics = LocalWindowMetrics.current
    val useRail = metrics.useNavigationRail
    val local by model.local.collectAsState()
    val music by model.music.state.collectAsState()
    var padOpen by remember { mutableStateOf(false) }
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var playerOpen by rememberSaveable { mutableStateOf(false) }
    val header = rememberTopAppBarState()
    val grid = rememberLazyGridState()
    val snackbar = remember { SnackbarHostState() }
    val behavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior(header)
    val blur by animateDpAsState(if (padOpen) 16.dp else 0.dp, tween(320), label = "decoyBlur")
    val depth by animateFloatAsState(if (padOpen) 0.94f else 1f, spring(dampingRatio = 0.85f, stiffness = 320f), label = "decoyDepth")
    // Only files opened here may surface; vault music that kept playing after an auto lock stays invisible.
    val track = music.current?.takeIf { it.local }
    LaunchedEffect(track == null) { if (track == null) playerOpen = false }
    val trackArt by produceState<Bitmap?>(null, track?.id) { value = track?.let { model.thumbnail(it) } }
    val palette by produceState(ArtPalette.Neutral, track?.id, trackArt) {
        val art = trackArt
        value = withContext(Dispatchers.Default) { art?.let(::extractPalette) ?: coverPalette(track?.id.orEmpty()) }
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        model.endExternal()
        if (result.resultCode == Activity.RESULT_OK) model.openLocal(SourceDocuments.selection(result.data))
    }
    LaunchedEffect(local.message) {
        local.message?.let {
            snackbar.showSnackbar(it)
            model.clearLocalMessage(it)
        }
    }
    BackHandler(enabled = padOpen) { padOpen = false }

    val filter = MediaFilter.entries[tab.coerceIn(0, MediaFilter.entries.lastIndex)]
    val shown = remember(local.items, filter) {
        local.items.filter { entry ->
            when (filter) {
                MediaFilter.All -> true
                MediaFilter.Images -> !entry.video && !entry.audio
                MediaFilter.Videos -> entry.video
                MediaFilter.Audio -> entry.audio
                MediaFilter.Favorites -> false
            }
        }
    }
    val viewerOpen = local.opened != null
    val typing = WindowInsets.ime.getBottom(density) > 0

    fun openFiles() {
        haptics.performHapticFeedback(HapticFeedbackType.ContextClick)
        model.beginExternal()
        runCatching { picker.launch(LocalFiles.picker()) }.onFailure { model.endExternal() }
    }

    val secretHoldModifier = Modifier.pointerInput(Unit) {
        awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false)
            var released = false
            withTimeoutOrNull(1_000) {
                waitForUpOrCancellation()
                released = true
            }
            if (!released) {
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                padOpen = true
            }
        }
    }

    SharedTransitionLayout(Modifier.fillMaxSize().background(colors.background)) {
        CompositionLocalProvider(LocalSharedTransition provides this) {
            Box(Modifier.fillMaxSize()) {
                Row(
                    Modifier.fillMaxSize()
                        .graphicsLayer {
                            scaleX = depth
                            scaleY = depth
                        }
                        .blur(blur)
                        .then(if (viewerOpen || padOpen) Modifier.clearAndSetSemantics { } else Modifier),
                ) {
                    if (useRail) {
                        PrismNavigationRail(
                            title = "媒体库",
                            subtitle = "${local.items.size} 项 · ${Formatter.formatShortFileSize(context, local.items.sumOf { it.bytes })}",
                            expandedSidebar = metrics.useExpandedSidebar,
                            selectedFilter = filter,
                            onSelectFilter = { tab = it.ordinal },
                            fabGlyph = Glyph.Folder,
                            fabLabel = "打开文件",
                            fabVisible = !typing && !viewerOpen,
                            onFabClick = ::openFiles,
                            titleModifier = secretHoldModifier,
                            extraBottomAction = if (local.items.isNotEmpty()) {
                                { IconAction(Glyph.Close, "清空打开记录", model::forgetLocal) }
                            } else null,
                        )
                    }
                    val heroTitle = if (metrics.useExpandedSidebar) {
                        if (filter == MediaFilter.All) "全部媒体" else filter.label
                    } else {
                        "媒体库"
                    }
                    Column(
                        Modifier
                            .weight(1f)
                            .fillMaxSize()
                            .windowInsetsPadding(
                                WindowInsets.navigationBarsIgnoringVisibility.union(WindowInsets.displayCutout).only(
                                    if (useRail) WindowInsetsSides.End else WindowInsetsSides.Horizontal,
                                ),
                            )
                            .nestedScroll(behavior.nestedScrollConnection),
                    ) {
                        CollapsingHeader(
                            state = header,
                            title = heroTitle,
                            subtitle = "${local.items.size} 项 · ${Formatter.formatShortFileSize(context, local.items.sumOf { it.bytes })}",
                            titleContent = {
                                AnimatedContent(
                                    targetState = heroTitle,
                                    transitionSpec = {
                                        (slideInVertically(tween(260, easing = Motion.EmphasizedDecelerate)) { it / 2 } + fadeIn(tween(200))) togetherWith
                                            (slideOutVertically(tween(180)) { -it / 2 } + fadeOut(tween(120))) using SizeTransform(clip = false)
                                    },
                                    label = "decoyTitle",
                                ) {
                                    Text(
                                        it,
                                        style = MaterialTheme.typography.headlineLarge,
                                        maxLines = 1,
                                        modifier = secretHoldModifier,
                                    )
                                }
                            },
                            pinned = {
                                Row(Modifier.fillMaxSize().padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Spacer(Modifier.weight(1f))
                                    AnimatedVisibility(
                                        visible = local.items.isNotEmpty() && !useRail,
                                        enter = fadeIn() + scaleIn(initialScale = 0.6f),
                                        exit = fadeOut() + scaleOut(targetScale = 0.6f),
                                    ) { IconAction(Glyph.Close, "清空打开记录", model::forgetLocal) }
                                }
                            },
                            below = if (useRail) null else {
                                {
                                    Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 2.dp, bottom = 10.dp)) {
                                        SegmentedTabs(MediaFilter.entries.map { it.label }, tab, { tab = it })
                                    }
                                }
                            },
                        )
                        Box(Modifier.weight(1f).fillMaxWidth()) {
                            AnimatedContent(
                                targetState = shown.isEmpty(),
                                transitionSpec = { fadeIn(tween(280, delayMillis = 40)) togetherWith fadeOut(tween(180)) },
                                modifier = Modifier.fillMaxSize(),
                                label = "decoyContent",
                            ) { empty ->
                                if (empty) {
                                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                        Column(
                                            Modifier.padding(horizontal = 32.dp).padding(bottom = if (useRail) 48.dp else 120.dp),
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                        ) {
                                            FloatingCards()
                                            Spacer(Modifier.height(24.dp))
                                            Text(
                                                if (filter == MediaFilter.Favorites) "还没有收藏" else "还没有媒体",
                                                style = MaterialTheme.typography.titleLarge,
                                            )
                                            Text(
                                                "点按「打开文件」，直接播放本机的视频、音乐和图片。",
                                                Modifier.padding(top = 8.dp).widthIn(max = 320.dp),
                                                color = colors.onSurfaceVariant,
                                                style = MaterialTheme.typography.bodyMedium,
                                                textAlign = TextAlign.Center,
                                            )
                                        }
                                    }
                                } else {
                                    LazyVerticalGrid(
                                        columns = GridCells.Adaptive(if (useRail) 148.dp else 112.dp),
                                        state = grid,
                                        modifier = Modifier.fillMaxSize(),
                                        contentPadding = PaddingValues(
                                            start = metrics.pagePadding,
                                            end = metrics.pagePadding,
                                            top = 4.dp,
                                            bottom = WindowInsets.navigationBarsIgnoringVisibility.asPaddingValues().calculateBottomPadding() +
                                                if (track != null) 184.dp else 104.dp,
                                        ),
                                        horizontalArrangement = Arrangement.spacedBy(if (useRail) 8.dp else 4.dp),
                                        verticalArrangement = Arrangement.spacedBy(if (useRail) 8.dp else 4.dp),
                                    ) {
                                        items(shown, key = { it.id }, contentType = { "media" }) { entry ->
                                            MediaTile(
                                                entry = entry,
                                                model = model,
                                                corner = if (useRail) 16.dp else 14.dp,
                                                selected = false,
                                                selecting = false,
                                                hidden = entry.id == local.opened?.id,
                                                registry = null,
                                                tileKey = entry.id,
                                                introDelay = -1,
                                                nowPlaying = entry.id == track?.id,
                                                playing = music.playing,
                                                onClick = {
                                                    model.showLocal(entry)
                                                    if (entry.audio) playerOpen = true
                                                },
                                                onLongPress = null,
                                                modifier = Modifier.animateItem(),
                                            )
                                        }
                                    }
                                }
                            }
                            androidx.compose.animation.AnimatedVisibility(
                                visible = !typing && !viewerOpen && !useRail,
                                modifier = Modifier.align(Alignment.BottomEnd).navigationBarsPadding()
                                    .padding(end = 16.dp, bottom = if (track != null) 96.dp else 16.dp),
                                enter = scaleIn(spring(dampingRatio = 0.6f, stiffness = 500f), initialScale = 0.4f) + fadeIn(),
                                exit = scaleOut(tween(160), targetScale = 0.4f) + fadeOut(tween(120)),
                            ) {
                                PrismFab(
                                    glyph = Glyph.Folder,
                                    label = "打开文件",
                                    onClick = ::openFiles,
                                    expanded = !local.loading,
                                )
                            }
                        }
                    }
                }

                AnimatedVisibility(
                    visible = track != null && !playerOpen && !viewerOpen && !typing && !padOpen,
                    modifier = Modifier.align(Alignment.BottomCenter)
                        .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal))
                        .padding(start = 12.dp, end = 12.dp, bottom = 10.dp),
                    enter = fadeIn(tween(220)) + scaleIn(spring(dampingRatio = 0.8f, stiffness = 420f), initialScale = 0.92f),
                    exit = fadeOut(tween(160)) + scaleOut(tween(160), targetScale = 0.92f),
                    label = "decoyMiniPlayer",
                ) {
                    MiniPlayer(
                        visibility = this,
                        music = music,
                        art = trackArt,
                        palette = palette,
                        onExpand = { playerOpen = true },
                        onToggle = model.music::toggle,
                        onNext = model.music::next,
                        onPrevious = model.music::previous,
                    )
                }

                AnimatedVisibility(visible = viewerOpen, enter = EnterTransition.None, exit = ExitTransition.None, label = "decoyViewer") {
                    MediaViewer(
                        visibility = this,
                        opened = local.opened,
                        items = local.items,
                        canLoadMore = false,
                        busy = false,
                        model = model,
                        onOpen = { model.showLocal(it) },
                        onClose = { model.showLocal(null) },
                        onMove = { },
                        onRemove = { },
                        onExport = { },
                        onEditTags = { },
                    )
                }

                AnimatedVisibility(
                    visible = playerOpen && track != null,
                    enter = fadeIn(tween(160)),
                    exit = fadeOut(tween(220, delayMillis = 60)),
                    label = "decoyNowPlaying",
                ) {
                    NowPlaying(visibility = this, music = music, model = model, palette = palette, onCollapse = { playerOpen = false })
                }

                SnackbarHost(
                    hostState = snackbar,
                    modifier = Modifier.align(Alignment.BottomCenter)
                        .windowInsetsPadding(WindowInsets.safeDrawing)
                        .padding(bottom = if (track != null) 168.dp else 88.dp),
                ) { MessageSnackbar(it) }

                AnimatedVisibility(visible = padOpen, enter = fadeIn(tween(240)), exit = fadeOut(tween(200))) {
                    Box(
                        Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.3f))
                            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { padOpen = false }
                            .clearAndSetSemantics { },
                    )
                }
                val floatingPad = metrics.isTabletOrWide
                AnimatedVisibility(
                    visible = padOpen,
                    modifier = Modifier.align(if (floatingPad) Alignment.Center else Alignment.BottomCenter),
                    enter = if (floatingPad) {
                        scaleIn(spring(dampingRatio = 0.78f, stiffness = 420f), initialScale = 0.88f) + fadeIn(tween(160))
                    } else {
                        slideInVertically(spring(dampingRatio = 0.86f, stiffness = 380f)) { it } + fadeIn(tween(160))
                    },
                    exit = if (floatingPad) {
                        scaleOut(tween(180), targetScale = 0.9f) + fadeOut(tween(160))
                    } else {
                        slideOutVertically(tween(260, easing = Motion.EmphasizedAccelerate)) { it } + fadeOut(tween(200))
                    },
                ) {
                    PinPad(
                        pinLength = pinLength,
                        biometricEnabled = model.biometricActive,
                        floatingCard = floatingPad,
                        waitSeconds = waitSeconds,
                        onUnlock = onUnlock,
                        onBiometricUnlock = model::unlockWithBiometric,
                        onOrigin = onOrigin,
                        onClose = { padOpen = false },
                    )
                }
            }
        }
    }
}

@Composable
private fun PinPad(
    pinLength: Int,
    biometricEnabled: Boolean,
    floatingCard: Boolean,
    waitSeconds: () -> Int,
    onUnlock: suspend (CharArray) -> UnlockResult,
    onBiometricUnlock: () -> UnlockResult,
    onOrigin: (Offset) -> Unit,
    onClose: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val activity = LocalActivity.current
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val digits = remember { mutableStateListOf<Char>() }
    var checking by remember { mutableStateOf(false) }
    var unlocked by remember { mutableStateOf(false) }
    var wait by remember { mutableIntStateOf(waitSeconds()) }
    var wrong by remember { mutableStateOf(false) }
    var dotsCenter by remember { mutableStateOf(Offset.Unspecified) }
    var bioSignal by remember { mutableStateOf<CancellationSignal?>(null) }
    val shake = remember { Animatable(1f) }

    fun triggerBiometric() {
        val host = activity ?: return
        if (!biometricEnabled || wait > 0 || checking || unlocked) return
        bioSignal?.cancel()
        val signal = CancellationSignal()
        bioSignal = signal
        PrivacyLock.promptBiometric(
            activity = host,
            signal = signal,
            onAuthenticated = {
                if (unlocked) return@promptBiometric
                onOrigin(dotsCenter)
                val result = onBiometricUnlock()
                if (result == UnlockResult.Success) {
                    unlocked = true
                    haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                } else if (result is UnlockResult.Wait) {
                    wait = result.seconds
                }
            },
            onFailed = {
                haptics.performHapticFeedback(HapticFeedbackType.Reject)
            },
        )
    }

    androidx.compose.runtime.DisposableEffect(Unit) {
        onDispose { bioSignal?.cancel() }
    }

    LaunchedEffect(biometricEnabled) {
        if (biometricEnabled && wait == 0) {
            delay(180)
            triggerBiometric()
        }
    }

    LaunchedEffect(wait) {
        if (wait > 0) {
            delay(1_000)
            wait = waitSeconds()
        }
    }

    fun submit() {
        if (checking) return
        bioSignal?.cancel()
        val pin = digits.toCharArray()
        checking = true
        onOrigin(dotsCenter)
        scope.launch {
            val result = onUnlock(pin)
            if (result == UnlockResult.Success) {
                unlocked = true
                haptics.performHapticFeedback(HapticFeedbackType.Confirm)
            } else {
                haptics.performHapticFeedback(HapticFeedbackType.Reject)
                wrong = result == UnlockResult.Wrong
                if (result is UnlockResult.Wait) wait = result.seconds
                shake.snapTo(0f)
                shake.animateTo(1f, tween(460))
                digits.clear()
            }
            checking = false
        }
    }

    fun press(digit: Char) {
        if (wait > 0 || checking || unlocked || digits.size >= 8) return
        haptics.performHapticFeedback(HapticFeedbackType.KeyboardTap)
        wrong = false
        digits += digit
        if (digits.size == pinLength) submit()
    }

    val compactPadHeight = LocalWindowMetrics.current.height < 640.dp
    val keySize = if (compactPadHeight) 60.dp else 72.dp
    val rowGap = if (compactPadHeight) 8.dp else 14.dp
    Surface(
        modifier = Modifier
            .then(if (floatingCard) Modifier.padding(20.dp).widthIn(max = 420.dp) else Modifier.widthIn(max = 520.dp))
            .fillMaxWidth(),
        shape = if (floatingCard) SquircleShape(34.dp) else SquircleShape(topStart = 32.dp, topEnd = 32.dp, bottomEnd = 0.dp, bottomStart = 0.dp),
        color = if (floatingCard) colors.floatingContainer else colors.surfaceContainerLow,
        shadowElevation = if (floatingCard) 24.dp else 14.dp,
    ) {
        Column(
            Modifier
                .then(if (floatingCard) Modifier else Modifier.navigationBarsPadding())
                .padding(start = 28.dp, end = 28.dp, top = if (compactPadHeight) 14.dp else 16.dp, bottom = if (compactPadHeight) 14.dp else 22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (!floatingCard) {
                Box(Modifier.size(width = 36.dp, height = 4.dp).clip(CircleShape).background(colors.outlineVariant))
                Spacer(Modifier.height(16.dp))
            }
            AnimatedContent(
                targetState = unlocked,
                transitionSpec = {
                    (scaleIn(spring(dampingRatio = 0.45f, stiffness = 500f), initialScale = 0.6f) + fadeIn()) togetherWith
                        (scaleOut(targetScale = 0.6f) + fadeOut())
                },
                label = "padBadge",
            ) { open ->
                GlyphBadge(if (open) Glyph.Unlock else Glyph.Lock, colors.primary, size = if (compactPadHeight) 46.dp else 56.dp, iconSize = if (compactPadHeight) 23.dp else 28.dp)
            }
            Spacer(Modifier.height(if (compactPadHeight) 8.dp else 12.dp))
            Text("输入密码", style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(if (compactPadHeight) 12.dp else 18.dp))
            Row(
                Modifier.offset {
                    // A decaying wobble: three swings that settle back to the middle.
                    val swing = sin(shake.value * 6f * PI.toFloat()) * 24f * (1f - shake.value)
                    IntOffset(swing.dp.roundToPx(), 0)
                }
                    .onGloballyPositioned { dotsCenter = it.boundsInRoot().center }
                    .semantics { contentDescription = "已输入 ${digits.size} 位" },
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                repeat(maxOf(pinLength, digits.size)) { index ->
                    PinDot(filled = index < digits.size, unlocked = unlocked, error = wrong)
                }
            }
            Spacer(Modifier.height(if (compactPadHeight) 6.dp else 10.dp))
            AnimatedContent(
                targetState = when {
                    wait > 0 -> "尝试次数过多，请 $wait 秒后再试"
                    wrong -> "密码不正确"
                    else -> " "
                },
                transitionSpec = { fadeIn(tween(160)) togetherWith fadeOut(tween(120)) using SizeTransform(clip = false) },
                label = "padStatus",
            ) {
                Text(it, color = if (wait > 0 || wrong) colors.error else colors.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
            }
            Spacer(Modifier.height(if (compactPadHeight) 8.dp else 14.dp))
            Column(verticalArrangement = Arrangement.spacedBy(rowGap)) {
                listOf("123", "456", "789").forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(22.dp)) {
                        row.forEach { digit -> PadKey(digit.toString(), null, digit.toString(), size = keySize) { press(digit) } }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(22.dp)) {
                    val showBioKey = biometricEnabled && wait == 0
                    if (showBioKey) {
                        PadKey(null, Glyph.Fingerprint, "指纹或面容解锁", subtle = false, size = keySize, onClick = ::triggerBiometric)
                    } else {
                        PadKey(null, Glyph.Close, "关闭", subtle = true, size = keySize, onClick = onClose)
                    }
                    PadKey("0", null, "0", size = keySize) { press('0') }
                    val rightCloses = showBioKey && digits.isEmpty()
                    PadKey(
                        label = null,
                        glyph = if (rightCloses) Glyph.Close else Glyph.Backspace,
                        description = if (rightCloses) "关闭" else "删除",
                        subtle = true,
                        size = keySize,
                    ) {
                        if (rightCloses) {
                            onClose()
                        } else if (digits.isNotEmpty() && !checking) {
                            haptics.performHapticFeedback(HapticFeedbackType.KeyboardTap)
                            digits.removeAt(digits.lastIndex)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PinDot(filled: Boolean, unlocked: Boolean, error: Boolean) {
    val colors = MaterialTheme.colorScheme
    val scale by animateFloatAsState(
        when {
            unlocked -> 1.25f
            filled -> 1f
            else -> 0.7f
        },
        spring(dampingRatio = 0.45f, stiffness = 600f), label = "dotScale",
    )
    val fill by animateColorAsState(
        when {
            unlocked -> colors.primary
            error -> colors.error
            filled -> colors.onSurface
            else -> Color.Transparent
        },
        tween(140), label = "dotFill",
    )
    Box(
        Modifier.size(14.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(CircleShape)
            .background(fill)
            .border(1.5.dp, if (filled || unlocked) fill else colors.outline, CircleShape),
    )
}

@Composable
private fun PadKey(
    label: String?,
    glyph: Glyph?,
    description: String,
    subtle: Boolean = false,
    size: Dp = 74.dp,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.90f else 1f, spring(dampingRatio = 0.5f, stiffness = 700f), label = "keyScale")
    val corner by animateDpAsState(if (pressed) size * 0.30f else size / 2f, spring(dampingRatio = 0.65f, stiffness = 560f), label = "keyCorner")
    val fill by animateColorAsState(
        when {
            pressed -> colors.primaryContainer
            subtle -> Color.Transparent
            else -> colors.surfaceContainerHighest
        },
        tween(90), label = "keyFill",
    )
    Box(
        Modifier.size(size)
            .elasticPress(maxScale = 1.07f, pull = 2.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(SquircleShape(corner))
            .background(fill)
            .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        if (label != null) {
            Text(label, style = MaterialTheme.typography.headlineSmall, color = colors.onSurface)
        } else if (glyph != null) {
            Mark(glyph, colors.onSurfaceVariant, 26.dp)
        }
    }
}

@Composable
internal fun ChangePinDialog(onDismiss: () -> Unit, onConfirm: (CharArray, CharArray) -> Unit) {
    var current by remember { mutableStateOf("") }
    var next by remember { mutableStateOf("") }
    var repeated by remember { mutableStateOf("") }
    val mismatch = repeated.isNotEmpty() && repeated != next
    val valid = current.isNotEmpty() && next.length in 4..8 && repeated == next
    val colors = MaterialTheme.colorScheme

    @Composable
    fun field(value: String, onChange: (String) -> Unit, label: String, error: Boolean = false, hint: String? = null) {
        OutlinedTextField(
            value = value,
            onValueChange = { text -> onChange(text.filter(Char::isDigit).take(8)) },
            label = { Text(label) },
            singleLine = true,
            isError = error,
            supportingText = hint?.let { { Text(it) } },
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth(),
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.widthIn(max = 460.dp).elasticPress(maxScale = 1.015f, pull = 3.dp),
        icon = { GlyphBadge(Glyph.Lock, colors.primary, size = 56.dp, iconSize = 28.dp) },
        title = { Text("修改解锁密码", textAlign = TextAlign.Center, style = MaterialTheme.typography.headlineSmall) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("新密码为 4 到 8 位数字，解锁时输满位数会自动确认。", color = colors.onSurfaceVariant)
                field(current, { current = it }, "当前密码")
                field(next, { next = it }, "新密码", hint = "4 到 8 位数字")
                field(repeated, { repeated = it }, "再输一次新密码", error = mismatch, hint = if (mismatch) "两次输入的密码不一致" else null)
            }
        },
        confirmButton = {
            PrismButton(enabled = valid, onClick = {
                onConfirm(current.toCharArray(), next.toCharArray())
                current = ""
                next = ""
                repeated = ""
            }) { Text("保存") }
        },
        dismissButton = { PrismTonalButton(onClick = onDismiss) { Text("取消") } },
        shape = SquircleShape(PrismCorner.Alert),
        containerColor = colors.floatingContainer,
    )
}

/**
 * After a restore: the backup carried an unlock PIN set on the other phone. Typing it once switches to it;
 * skipping keeps the current PIN, so nobody ends up locked out by a PIN they do not know.
 */
@Composable
internal fun RestorePinDialog(length: Int, onConfirm: suspend (CharArray) -> Boolean, onSkip: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    var pin by remember { mutableStateOf("") }
    var checking by remember { mutableStateOf(false) }
    var wrong by remember { mutableStateOf(false) }
    fun confirm() {
        if (pin.length != length || checking) return
        checking = true
        val typed = pin.toCharArray()
        scope.launch {
            val adopted = onConfirm(typed)
            checking = false
            if (!adopted) {
                wrong = true
                pin = ""
            }
        }
    }
    AlertDialog(
        onDismissRequest = { },
        icon = { GlyphBadge(Glyph.Lock, colors.primary, size = 52.dp, iconSize = 26.dp) },
        title = { Text("启用备份里的解锁密码？") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    "这个备份带有你设置过的 $length 位解锁密码。输入一次就会启用；跳过则继续使用现在的密码。",
                    color = colors.onSurfaceVariant,
                )
                OutlinedTextField(
                    value = pin,
                    onValueChange = { value ->
                        pin = value.filter(Char::isDigit).take(length)
                        wrong = false
                    },
                    label = { Text("备份时的解锁密码") },
                    singleLine = true,
                    isError = wrong,
                    supportingText = if (wrong) {{ Text("密码不正确") }} else null,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { confirm() }),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            PrismButton(enabled = pin.length == length && !checking, onClick = ::confirm) {
                Text(if (checking) "正在核对" else "启用")
            }
        },
        dismissButton = { PrismTonalButton(onClick = onSkip, enabled = !checking) { Text("跳过") } },
        shape = SquircleShape(PrismCorner.Alert),
        containerColor = colors.floatingContainer,
    )
}
