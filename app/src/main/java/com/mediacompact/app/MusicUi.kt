package com.mediacompact.app

import android.graphics.Bitmap
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.BoundsTransform
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.StartOffset
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateDp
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
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.media3.common.Player
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin

private const val MusicSurfaceKey = "music-surface"
private const val MusicArtKey = "music-art"

@OptIn(ExperimentalSharedTransitionApi::class)
private val MusicBoundsTransform = BoundsTransform { _, _ ->
    spring(dampingRatio = 0.86f, stiffness = 320f, visibilityThreshold = Rect.VisibilityThreshold)
}

/** Two tones taken from the cover: a deep base for backgrounds and a bright accent for controls. */
internal data class ArtPalette(val base: Color, val accent: Color) {
    companion object {
        val Neutral = ArtPalette(Color(0xFF1C2033), Color(0xFFB5C3FF))
    }
}

private fun seedHue(seed: String) = ((seed.hashCode() and 0x7fffffff) % 360).toFloat()

/** Palette for tracks without cover art, derived from a stable hash so each track keeps its colour. */
internal fun coverPalette(seed: String): ArtPalette {
    val hue = seedHue(seed)
    return ArtPalette(Color.hsv(hue, 0.5f, 0.22f), Color.hsv(hue, 0.38f, 0.96f))
}

internal fun extractPalette(bitmap: Bitmap): ArtPalette {
    val small = Bitmap.createScaledBitmap(bitmap, 24, 24, true)
    val hsv = FloatArray(3)
    var bestScore = -1f
    var bestHue = 0f
    var bestSaturation = 0f
    var hueX = 0.0
    var hueY = 0.0
    var saturation = 0f
    for (x in 0 until small.width) for (y in 0 until small.height) {
        android.graphics.Color.colorToHSV(small.getPixel(x, y), hsv)
        val score = hsv[1] * (1f - abs(hsv[2] - 0.7f))
        if (score > bestScore) {
            bestScore = score
            bestHue = hsv[0]
            bestSaturation = hsv[1]
        }
        val weight = hsv[1] * hsv[2]
        hueX += kotlin.math.cos(Math.toRadians(hsv[0].toDouble())) * weight
        hueY += sin(Math.toRadians(hsv[0].toDouble())) * weight
        saturation += hsv[1]
    }
    val count = small.width * small.height
    if (small !== bitmap) small.recycle()
    val averageHue = ((Math.toDegrees(kotlin.math.atan2(hueY, hueX)) + 360) % 360).toFloat()
    val averageSaturation = saturation / count
    return ArtPalette(
        base = Color.hsv(averageHue, (averageSaturation * 0.9f).coerceIn(0.12f, 0.55f), 0.2f),
        accent = Color.hsv(bestHue, bestSaturation.coerceIn(0.28f, 0.62f), 0.95f),
    )
}

/** Cover art, or a generated gradient with a note when the file carries none. */
@Composable
internal fun AlbumArt(entry: MediaEntry?, bitmap: Bitmap?, modifier: Modifier = Modifier, glyphSize: Dp = 40.dp) {
    val image = remember(bitmap) { bitmap?.asImageBitmap() }
    val hue = seedHue(entry?.id.orEmpty())
    Box(
        modifier.background(
            Brush.linearGradient(listOf(Color.hsv(hue, 0.5f, 0.86f), Color.hsv((hue + 42f) % 360f, 0.62f, 0.5f))),
        ),
        contentAlignment = Alignment.Center,
    ) {
        if (image != null) {
            Image(image, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        } else {
            Mark(Glyph.Music, Color.White.copy(alpha = 0.88f), glyphSize)
        }
    }
}

/** Three bouncing bars marking the track that is playing; they settle when paused. */
@Composable
internal fun Equalizer(playing: Boolean, color: Color, modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "equalizer")
    val bars = listOf(520, 380, 640).mapIndexed { index, period ->
        transition.animateFloat(
            initialValue = 0.25f, targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(period, easing = FastOutSlowInEasing), RepeatMode.Reverse, StartOffset(index * 130)),
            label = "bar$index",
        )
    }
    val energy by animateFloatAsState(if (playing) 1f else 0f, tween(320), label = "equalizerEnergy")
    Canvas(modifier.size(16.dp)) {
        val width = size.width / 5f
        bars.forEachIndexed { index, bar ->
            val height = size.height * (0.28f + (bar.value - 0.28f) * energy)
            drawRoundRect(
                color, topLeft = Offset(index * 2 * width, size.height - height), size = Size(width, height),
                cornerRadius = CornerRadius(width / 2f),
            )
        }
    }
}

/** Seek bar whose played part ripples like a sound wave while music plays and flattens when paused or scrubbed. */
@Composable
internal fun WavySeekBar(
    position: Long,
    duration: Long,
    playing: Boolean,
    accent: Color,
    track: Color,
    onSeek: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    var drag by remember { mutableStateOf<Float?>(null) }
    val fraction = drag ?: if (duration > 0) (position.toFloat() / duration).coerceIn(0f, 1f) else 0f
    val amplitude by animateFloatAsState(if (playing && drag == null) 1f else 0f, spring(stiffness = 180f), label = "waveAmplitude")
    val phase by rememberInfiniteTransition(label = "wave").animateFloat(
        initialValue = 0f, targetValue = (2 * PI).toFloat(),
        animationSpec = infiniteRepeatable(tween(1500, easing = LinearEasing)), label = "wavePhase",
    )
    val thumb by animateDpAsState(if (drag != null) 30.dp else 20.dp, spring(dampingRatio = 0.5f, stiffness = 600f), label = "waveThumb")
    Canvas(
        modifier.fillMaxWidth().height(40.dp)
            .semantics { contentDescription = "播放进度" }
            .pointerInput(duration) {
                detectHorizontalDragGestures(
                    onDragStart = { drag = (it.x / size.width).coerceIn(0f, 1f) },
                    onHorizontalDrag = { change, _ ->
                        change.consume()
                        drag = (change.position.x / size.width).coerceIn(0f, 1f)
                    },
                    onDragEnd = {
                        drag?.let { onSeek((it * duration).toLong()) }
                        drag = null
                    },
                    onDragCancel = { drag = null },
                )
            }
            .pointerInput(duration) {
                detectTapGestures { onSeek(((it.x / size.width).coerceIn(0f, 1f) * duration).toLong()) }
            },
    ) {
        val y = size.height / 2f
        val end = size.width * fraction
        val stroke = 4.dp.toPx()
        val wave = 3.2.dp.toPx() * amplitude
        val length = 30.dp.toPx()
        val taper = 10.dp.toPx()
        val path = Path().apply {
            moveTo(0f, y)
            var x = 0f
            while (x < end) {
                x = minOf(x + 2f, end)
                val fade = minOf(1f, x / taper, (end - x) / taper).coerceAtLeast(0f)
                lineTo(x, y + sin(x / length * 2f * PI.toFloat() - phase) * wave * fade)
            }
        }
        val gap = 6.dp.toPx()
        if (end + gap < size.width) {
            drawLine(track, Offset(end + gap, y), Offset(size.width, y), stroke, StrokeCap.Round)
        }
        drawPath(path, accent, style = Stroke(stroke, cap = StrokeCap.Round))
        val thumbHeight = thumb.toPx()
        drawRoundRect(
            accent, topLeft = Offset(end - 3.dp.toPx(), y - thumbHeight / 2f), size = Size(6.dp.toPx(), thumbHeight),
            cornerRadius = CornerRadius(3.dp.toPx()),
        )
    }
}

/** Play button whose shape relaxes from a circle into a rounded square while playing. */
@Composable
internal fun PlayPauseButton(
    playing: Boolean,
    onClick: () -> Unit,
    container: Color,
    content: Color,
    size: Dp,
    modifier: Modifier = Modifier,
) {
    val corner by animateDpAsState(if (playing) size * 0.3f else size / 2, spring(dampingRatio = 0.6f, stiffness = 380f), label = "playCorner")
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.9f else 1f, spring(dampingRatio = 0.5f, stiffness = 600f), label = "playPress")
    val haptics = LocalHapticFeedback.current
    Box(
        modifier.size(size)
            .elasticPress(maxScale = 1.08f, pull = 2.5.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(SquircleShape(corner))
            .background(container)
            .clickable(interactionSource = interaction, indication = ripple(), role = Role.Button) {
                haptics.performHapticFeedback(HapticFeedbackType.ContextClick)
                onClick()
            }
            .semantics { contentDescription = if (playing) "暂停" else "播放" },
        contentAlignment = Alignment.Center,
    ) {
        AnimatedContent(
            targetState = playing,
            transitionSpec = {
                (scaleIn(spring(dampingRatio = 0.55f, stiffness = 700f), initialScale = 0.5f) + fadeIn(tween(120))) togetherWith
                    (scaleOut(tween(110), targetScale = 0.5f) + fadeOut(tween(90)))
            },
            label = "playGlyph",
        ) { active ->
            Mark(
                if (active) Glyph.Pause else Glyph.Play, content, size * 0.44f,
                modifier = if (active) Modifier else Modifier.offset(x = size * 0.03f),
            )
        }
    }
}

/** Docked player above the gallery; tap or swipe up to expand, swipe sideways to change track. */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
internal fun SharedTransitionScope.MiniPlayer(
    visibility: AnimatedVisibilityScope,
    music: MusicState,
    art: Bitmap?,
    palette: ArtPalette,
    onExpand: () -> Unit,
    onToggle: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val last = remember { arrayOfNulls<MediaEntry>(1) }
    music.current?.let { last[0] = it }
    val entry = music.current ?: last[0] ?: return
    val base by animateColorAsState(palette.base, tween(500), label = "miniBase")
    val accent by animateColorAsState(palette.accent, tween(500), label = "miniAccent")
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val haptics = LocalHapticFeedback.current
    val swipe = remember { Animatable(0f) }
    var lift by remember { mutableFloatStateOf(0f) }
    val threshold = with(density) { 72.dp.toPx() }
    val liftThreshold = with(density) { 40.dp.toPx() }
    Box(
        modifier.fillMaxWidth().widthIn(max = 640.dp).height(68.dp)
            .sharedBounds(
                rememberSharedContentState(MusicSurfaceKey), visibility,
                enter = fadeIn(), exit = fadeOut(),
                boundsTransform = MusicBoundsTransform,
                resizeMode = SharedTransitionScope.ResizeMode.RemeasureToBounds,
            )
            .shadow(14.dp, SquircleShape(22.dp))
            .clip(SquircleShape(22.dp))
            .background(Brush.horizontalGradient(listOf(lerp(base, Color.White, 0.06f), base)))
            .clickable(onClickLabel = "展开播放器", onClick = onExpand)
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onHorizontalDrag = { change, delta ->
                        change.consume()
                        scope.launch { swipe.snapTo(swipe.value + delta) }
                    },
                    onDragEnd = {
                        val value = swipe.value
                        scope.launch {
                            if (abs(value) > threshold) {
                                haptics.performHapticFeedback(HapticFeedbackType.GestureThresholdActivate)
                                if (value < 0) onNext() else onPrevious()
                            }
                            swipe.animateTo(0f, spring(dampingRatio = 0.7f, stiffness = 500f))
                        }
                    },
                    onDragCancel = { scope.launch { swipe.animateTo(0f) } },
                )
            }
            .draggable(
                rememberDraggableState { delta -> lift += delta },
                Orientation.Vertical,
                onDragStopped = { velocity ->
                    if (velocity < -400f || lift < -liftThreshold) onExpand()
                    lift = 0f
                },
            ),
    ) {
        Row(
            Modifier.fillMaxSize().padding(start = 10.dp, end = 6.dp)
                .graphicsLayer {
                    translationX = swipe.value * 0.4f
                    alpha = 1f - (abs(swipe.value) / (threshold * 3f)).coerceIn(0f, 0.6f)
                },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AlbumArt(
                entry, art,
                Modifier.size(48.dp)
                    .sharedElement(rememberSharedContentState(MusicArtKey), visibility, boundsTransform = MusicBoundsTransform)
                    .clip(SquircleShape(14.dp)),
                glyphSize = 22.dp,
            )
            Spacer(Modifier.width(12.dp))
            AnimatedContent(
                targetState = entry,
                contentKey = { it.id },
                transitionSpec = {
                    (slideInVertically { it / 2 } + fadeIn()) togetherWith (slideOutVertically { -it / 2 } + fadeOut()) using
                        SizeTransform(clip = false)
                },
                modifier = Modifier.weight(1f),
                label = "miniTitle",
            ) { item ->
                Column {
                    Text(
                        item.displayTitle, color = Color.White, style = MaterialTheme.typography.titleSmall, maxLines = 1,
                        modifier = Modifier.basicMarquee(initialDelayMillis = 2_000),
                    )
                    Text(
                        item.artist ?: item.album ?: "媒体库音频", color = Color.White.copy(alpha = 0.68f),
                        style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            PlayPauseButton(music.playing, onToggle, container = Color.White.copy(alpha = 0.14f), content = Color.White, size = 44.dp)
            IconAction(Glyph.Next, "下一首", onNext, tint = Color.White, size = 44.dp, iconSize = 22.dp)
        }
        val progress = if (music.duration > 0) (music.position.toFloat() / music.duration).coerceIn(0f, 1f) else 0f
        Box(
            Modifier.align(Alignment.BottomStart).padding(horizontal = 18.dp, vertical = 5.dp)
                .fillMaxWidth().height(2.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.16f)),
        ) {
            Box(Modifier.fillMaxHeight().fillMaxWidth(progress).background(accent))
        }
    }
}

/**
 * Full-screen player. Its backdrop grows out of the mini player, the cover flies into place, and the controls
 * follow in a short cascade. Drag down or use back to tuck it away again.
 */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
internal fun SharedTransitionScope.NowPlaying(
    visibility: AnimatedVisibilityScope,
    music: MusicState,
    model: LibraryViewModel,
    palette: ArtPalette,
    onCollapse: () -> Unit,
    onShare: ((MediaEntry) -> Unit)? = null,
) {
    val last = remember { arrayOfNulls<MediaEntry>(1) }
    music.current?.let { last[0] = it }
    val entry = music.current ?: last[0] ?: return
    val player = model.music
    val base by animateColorAsState(palette.base, tween(700), label = "playerBase")
    val accent by animateColorAsState(palette.accent, tween(700), label = "playerAccent")
    val transition = visibility.transition
    val closing = transition.targetState != EnterExitState.Visible
    val density = LocalDensity.current
    val haptics = LocalHapticFeedback.current
    val metrics = LocalWindowMetrics.current
    val sideBySide = metrics.useSideBySidePlayer
    val compactVertical = metrics.height < 580.dp
    var drag by remember { mutableFloatStateOf(0f) }
    var back by remember { mutableFloatStateOf(0f) }
    var queueOpen by remember { mutableStateOf(false) }
    val collapseDistance = with(density) { 140.dp.toPx() }

    LaunchedEffect(closing) {
        if (!closing) {
            drag = 0f
            back = 0f
        }
    }
    ViewerSystemBars(dark = !closing, hidden = false)
    PredictiveBackHandler(enabled = !closing) { events ->
        try {
            events.collect { back = it.progress }
            onCollapse()
        } catch (error: CancellationException) {
            back = 0f
            throw error
        }
    }

    val corner by transition.animateDp(label = "playerCorner") { if (it == EnterExitState.Visible) 0.dp else 22.dp }
    fun Modifier.cascade(order: Int) = with(visibility) {
        animateEnterExit(
            enter = fadeIn(tween(260, delayMillis = 90 + order * 45)) +
                slideInVertically(tween(420, delayMillis = 60 + order * 45, easing = Motion.EmphasizedDecelerate)) { it / 2 },
            exit = fadeOut(tween(110)),
        )
    }

    Box(
        Modifier.fillMaxSize().offset {
            IntOffset(0, (drag + back * with(density) { 96.dp.toPx() }).roundToInt())
        },
    ) {
        Box(
            Modifier.fillMaxSize()
                .sharedBounds(
                    rememberSharedContentState(MusicSurfaceKey), visibility,
                    enter = fadeIn(), exit = fadeOut(),
                    boundsTransform = MusicBoundsTransform,
                    resizeMode = SharedTransitionScope.ResizeMode.RemeasureToBounds,
                )
                .clip(RoundedCornerShape(corner + with(density) { (drag / 8f).toDp() } + 28.dp * back)),
        ) { Aurora(base, accent, music.playing) }

        val titleAndHeart: @Composable () -> Unit = {
            Row(Modifier.fillMaxWidth().cascade(1), verticalAlignment = Alignment.CenterVertically) {
                AnimatedContent(
                    targetState = entry,
                    contentKey = { it.id },
                    transitionSpec = {
                        val forward = music.index >= (music.queue.indexOfFirst { it.id == initialState.id })
                        (slideInHorizontally { if (forward) it / 3 else -it / 3 } + fadeIn(tween(220))) togetherWith
                            (slideOutHorizontally { if (forward) -it / 3 else it / 3 } + fadeOut(tween(160))) using SizeTransform(clip = false)
                    },
                    modifier = Modifier.weight(1f),
                    label = "playerTitle",
                ) { item ->
                    Column {
                        Text(
                            item.displayTitle, color = Color.White, maxLines = 1,
                            style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                            modifier = Modifier.basicMarquee(initialDelayMillis = 1_500),
                        )
                        Text(
                            listOfNotNull(item.artist, item.album).joinToString(" · ").ifEmpty {
                                when {
                                    item.local -> "本机文件"
                                    item.video -> "视频 · 后台播放"
                                    else -> "媒体库音频"
                                }
                            },
                            color = Color.White.copy(alpha = 0.7f), style = MaterialTheme.typography.bodyLarge,
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                if (!entry.local) {
                    IconAction(
                        if (entry.marked) Glyph.HeartFilled else Glyph.Heart,
                        if (entry.marked) "取消收藏" else "收藏",
                        {
                            haptics.performHapticFeedback(if (entry.marked) HapticFeedbackType.ToggleOff else HapticFeedbackType.ToggleOn)
                            model.toggleMarked(entry)
                        },
                        tint = if (entry.marked) FavoriteRed else Color.White.copy(alpha = 0.8f),
                        iconSize = 26.dp,
                    )
                }
            }
        }

        val seekBlock: @Composable () -> Unit = {
            Column(Modifier.cascade(2)) {
                WavySeekBar(
                    position = music.position, duration = music.duration, playing = music.playing,
                    accent = accent, track = Color.White.copy(alpha = 0.22f),
                    onSeek = player::seekTo,
                )
                Row(Modifier.fillMaxWidth()) {
                    val time = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum")
                    Text(durationLabel(music.position), color = Color.White.copy(alpha = 0.7f), style = time)
                    Spacer(Modifier.weight(1f))
                    Text(
                        "-" + durationLabel((music.duration - music.position).coerceAtLeast(0)),
                        color = Color.White.copy(alpha = 0.7f), style = time,
                    )
                }
            }
        }

        val transportBlock: @Composable () -> Unit = {
            val mainBtnSize = if (compactVertical) 70.dp else 84.dp
            Row(
                Modifier.fillMaxWidth().cascade(3),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ModeButton(Glyph.Shuffle, "随机播放", music.shuffle, accent) { player.setShuffle(!music.shuffle) }
                IconAction(Glyph.Previous, "上一首", player::previous, tint = Color.White, size = 60.dp, iconSize = 32.dp)
                PlayPauseButton(music.playing, player::toggle, container = accent, content = base, size = mainBtnSize)
                IconAction(Glyph.Next, "下一首", player::next, tint = Color.White, size = 60.dp, iconSize = 32.dp)
                ModeButton(
                    if (music.repeat == Player.REPEAT_MODE_ONE) Glyph.RepeatOne else Glyph.Repeat,
                    when (music.repeat) {
                        Player.REPEAT_MODE_ONE -> "单曲循环"
                        Player.REPEAT_MODE_ALL -> "列表循环"
                        else -> "循环播放"
                    },
                    music.repeat != Player.REPEAT_MODE_OFF, accent,
                ) { player.cycleRepeat() }
            }
        }

        val chipsBlock: @Composable () -> Unit = {
            Row(
                Modifier.fillMaxWidth().padding(bottom = 10.dp).cascade(4),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                SpeedChip(music.speed, player::setSpeed)
                SleepChip(music, player::sleep)
                PlayerChip(Glyph.ListBullets, "播放队列") { queueOpen = true }
            }
        }

        Column(
            Modifier.fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = if (sideBySide) 36.dp else 24.dp)
                .draggable(
                    rememberDraggableState { delta -> drag = (drag + delta).coerceAtLeast(0f) },
                    Orientation.Vertical,
                    onDragStopped = { velocity ->
                        if (drag > collapseDistance || velocity > 1800f) {
                            haptics.performHapticFeedback(HapticFeedbackType.GestureEnd)
                            onCollapse()
                        } else {
                            animate(drag, 0f, animationSpec = spring(dampingRatio = 0.75f, stiffness = 420f)) { value, _ -> drag = value }
                        }
                    },
                ),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(Modifier.fillMaxWidth().padding(top = 4.dp).cascade(0), verticalAlignment = Alignment.CenterVertically) {
                IconAction(Glyph.ChevronDown, "收起播放器", onCollapse, tint = Color.White, iconSize = 26.dp)
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("正在播放", color = Color.White, style = MaterialTheme.typography.labelLarge)
                    Text(
                        "${music.index + 1} / ${music.queue.size}", color = Color.White.copy(alpha = 0.6f),
                        style = MaterialTheme.typography.labelSmall,
                    )
                }
                PlayerMenu(
                    entry = entry,
                    onMark = { if (!entry.local) model.toggleMarked(entry) },
                    onShare = onShare?.let { action -> { action(entry) } },
                    onStop = {
                        onCollapse()
                        player.stop()
                    },
                )
            }
            if (sideBySide) {
                Row(
                    Modifier.weight(1f).fillMaxWidth().widthIn(max = 1160.dp).padding(vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(42.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        Modifier.weight(0.95f).fillMaxHeight(),
                        contentAlignment = Alignment.Center,
                    ) {
                        ArtCarousel(music, model, visibility, Modifier.fillMaxSize().widthIn(max = 420.dp))
                    }
                    Column(
                        Modifier.weight(1.05f).widthIn(max = 520.dp),
                        verticalArrangement = Arrangement.Center,
                    ) {
                        titleAndHeart()
                        Spacer(Modifier.height(if (compactVertical) 12.dp else 22.dp))
                        seekBlock()
                        Spacer(Modifier.height(if (compactVertical) 10.dp else 20.dp))
                        transportBlock()
                        Spacer(Modifier.height(if (compactVertical) 12.dp else 24.dp))
                        chipsBlock()
                    }
                }
            } else {
                Spacer(Modifier.weight(1f))
                ArtCarousel(music, model, visibility, Modifier.weight(3.2f, fill = false).fillMaxWidth().widthIn(max = 440.dp))
                Spacer(Modifier.weight(1f))
                Column(Modifier.widthIn(max = 520.dp).fillMaxWidth()) {
                    titleAndHeart()
                    Spacer(Modifier.height(18.dp))
                    seekBlock()
                    Spacer(Modifier.height(14.dp))
                    transportBlock()
                    Spacer(Modifier.height(22.dp))
                    chipsBlock()
                }
            }
        }
    }
    if (queueOpen) QueueSheet(music, model) { queueOpen = false }
}

/** Covers of the queue on a pager: swiping changes track, and the cover shrinks back while paused. */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
private fun SharedTransitionScope.ArtCarousel(
    music: MusicState,
    model: LibraryViewModel,
    visibility: AnimatedVisibilityScope,
    modifier: Modifier = Modifier,
) {
    val pager = rememberPagerState(initialPage = music.index.coerceAtLeast(0)) { music.queue.size }
    val currentIndex = music.index
    LaunchedEffect(currentIndex) {
        if (currentIndex >= 0 && currentIndex != pager.currentPage) pager.animateScrollToPage(currentIndex)
    }
    LaunchedEffect(pager) {
        snapshotFlow { pager.settledPage }.distinctUntilChanged().collect { page ->
            if (page != model.music.state.value.index && page in 0 until pager.pageCount) model.music.skipTo(page)
        }
    }
    val breathing by animateFloatAsState(if (music.playing) 1f else 0.86f, spring(dampingRatio = 0.55f, stiffness = 260f), label = "artBreath")
    BoxWithConstraints(modifier, contentAlignment = Alignment.Center) {
        val maxH = if (maxHeight.value.isFinite() && maxHeight > 0.dp) maxHeight else 460.dp
        val side = minOf(maxWidth, maxH, 440.dp)
        HorizontalPager(
            state = pager,
            modifier = Modifier.size(side),
            pageSpacing = 20.dp,
            key = { index -> music.queue.getOrNull(index)?.id ?: index },
        ) { page ->
            val item = music.queue.getOrNull(page) ?: return@HorizontalPager
            val current = page == currentIndex
            val art by produceState(remember(item.id) { model.cachedThumbnail(item) }, item.id, current) {
                if (current) model.albumArt(item)?.let { value = it } else if (value == null) value = model.thumbnail(item)
            }
            Box(
                Modifier.fillMaxSize().graphicsLayer {
                    val offset = ((pager.currentPage - page) + pager.currentPageOffsetFraction).coerceIn(-1f, 1f)
                    val distance = abs(offset)
                    val scale = (if (current) breathing else 0.86f) * (1f - 0.12f * distance)
                    scaleX = scale
                    scaleY = scale
                    alpha = 1f - 0.45f * distance
                    rotationZ = offset * -4f
                },
                contentAlignment = Alignment.Center,
            ) {
                AlbumArt(
                    item, art,
                    Modifier.fillMaxSize().aspectRatio(1f)
                        .then(
                            if (current) {
                                Modifier.sharedElement(rememberSharedContentState(MusicArtKey), visibility, boundsTransform = MusicBoundsTransform)
                            } else {
                                Modifier
                            },
                        )
                        .shadow(24.dp, SquircleShape(28.dp))
                        .clip(SquircleShape(28.dp)),
                    glyphSize = 96.dp,
                )
            }
        }
    }
}

@Composable
private fun Aurora(base: Color, accent: Color, playing: Boolean) {
    val drift = rememberInfiniteTransition(label = "aurora")
    val a by drift.animateFloat(0f, 1f, infiniteRepeatable(tween(9_000, easing = LinearEasing), RepeatMode.Reverse), label = "auroraA")
    val b by drift.animateFloat(0f, 1f, infiniteRepeatable(tween(13_000, easing = LinearEasing), RepeatMode.Reverse), label = "auroraB")
    val energy by animateFloatAsState(if (playing) 1f else 0.5f, tween(900), label = "auroraEnergy")
    Canvas(Modifier.fillMaxSize()) {
        drawRect(Brush.verticalGradient(listOf(lerp(base, Color.White, 0.1f), base, lerp(base, Color.Black, 0.45f))))
        val radius = size.maxDimension * 0.62f
        val first = Offset(size.width * (0.15f + 0.7f * a), size.height * (0.16f + 0.14f * b))
        drawCircle(
            Brush.radialGradient(listOf(accent.copy(alpha = 0.34f * energy), Color.Transparent), center = first, radius = radius),
            radius = radius, center = first,
        )
        val second = Offset(size.width * (0.9f - 0.6f * b), size.height * (0.58f + 0.18f * a))
        drawCircle(
            Brush.radialGradient(listOf(lerp(accent, base, 0.4f).copy(alpha = 0.24f * energy), Color.Transparent), center = second, radius = radius * 0.85f),
            radius = radius * 0.85f, center = second,
        )
    }
}

@Composable
private fun ModeButton(glyph: Glyph, label: String, active: Boolean, accent: Color, onClick: () -> Unit) {
    val tint by animateColorAsState(if (active) accent else Color.White.copy(alpha = 0.72f), tween(220), label = "modeTint")
    val dot by animateFloatAsState(if (active) 1f else 0f, spring(dampingRatio = 0.5f, stiffness = 500f), label = "modeDot")
    Box(contentAlignment = Alignment.Center) {
        IconAction(glyph, label, onClick, tint = tint, size = 52.dp, iconSize = 24.dp)
        Box(
            Modifier.align(Alignment.BottomCenter).padding(bottom = 4.dp).size(5.dp)
                .graphicsLayer {
                    scaleX = dot
                    scaleY = dot
                }
                .background(accent, CircleShape),
        )
    }
}

@Composable
private fun PlayerChip(glyph: Glyph, label: String, onClick: () -> Unit) {
    Row(
        Modifier
            .elasticPress(maxScale = 1.06f, pull = 2.dp)
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.12f))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Mark(glyph, Color.White, 18.dp)
        Spacer(Modifier.width(6.dp))
        AnimatedContent(label, transitionSpec = { fadeIn() togetherWith fadeOut() using SizeTransform(clip = false) }, label = "chipText") {
            Text(it, color = Color.White, style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"))
        }
    }
}

@Composable
private fun SpeedChip(speed: Float, onSpeed: (Float) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        PlayerChip(Glyph.Speed, "${speed.toString().removeSuffix(".0")}×") { open = true }
        val entries = listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f).map { value ->
            PopupEntry.Item(
                label = "${value.toString().removeSuffix(".0")}×",
                selected = value == speed,
                onClick = { onSpeed(value) },
            )
        }
        AnchoredPopupMenu(open, { open = false }, entries, darkThemeOverride = true)
    }
}

@Composable
private fun SleepChip(music: MusicState, onSleep: (Int?) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val remaining by produceState(0L, music.sleepAt) {
        while (music.sleepAt > 0) {
            value = (music.sleepAt - System.currentTimeMillis()).coerceAtLeast(0)
            delay(1_000)
        }
        value = 0
    }
    val label = when {
        music.sleepAfterTrack -> "本首结束"
        music.sleepAt > 0 -> durationLabel(remaining)
        else -> "定时关闭"
    }
    Box {
        PlayerChip(Glyph.Moon, label) { open = true }
        val entries = buildList {
            if (music.sleepAt > 0 || music.sleepAfterTrack) {
                add(
                    PopupEntry.Item(
                        label = "关闭定时",
                        glyph = Glyph.Close,
                        destructive = true,
                        onClick = { onSleep(0) },
                    ),
                )
                add(PopupEntry.Divider)
            }
            listOf(15, 30, 45, 60, 90).forEach { minutes ->
                add(
                    PopupEntry.Item(
                        label = "$minutes 分钟后",
                        glyph = Glyph.Moon,
                        onClick = { onSleep(minutes) },
                    ),
                )
            }
            add(
                PopupEntry.Item(
                    label = "播完当前曲目",
                    glyph = Glyph.Music,
                    selected = music.sleepAfterTrack,
                    onClick = { onSleep(null) },
                ),
            )
        }
        AnchoredPopupMenu(open, { open = false }, entries, darkThemeOverride = true)
    }
}

@Composable
private fun PlayerMenu(
    entry: MediaEntry,
    onMark: () -> Unit,
    onShare: (() -> Unit)?,
    onStop: () -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    Box {
        IconAction(Glyph.More, "播放器操作", { open = true }, tint = Color.White)
        val entries = buildList {
            if (!entry.local) {
                add(
                    PopupEntry.Item(
                        label = if (entry.marked) "取消收藏" else "收藏",
                        glyph = if (entry.marked) Glyph.HeartFilled else Glyph.Heart,
                        onClick = onMark,
                    ),
                )
            }
            if (onShare != null) {
                add(
                    PopupEntry.Item(
                        label = "分享当前媒体",
                        glyph = Glyph.Share,
                        onClick = onShare,
                    ),
                )
            }
            add(PopupEntry.Divider)
            add(
                PopupEntry.Item(
                    label = "停止播放",
                    glyph = Glyph.Close,
                    destructive = true,
                    onClick = onStop,
                ),
            )
        }
        AnchoredPopupMenu(open, { open = false }, entries, darkThemeOverride = true)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun QueueSheet(music: MusicState, model: LibraryViewModel, onDismiss: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val haptics = LocalHapticFeedback.current
    val density = LocalDensity.current
    val rowStepPx = with(density) { 62.dp.toPx() }
    val sheet = rememberModalBottomSheetState()
    val list = rememberLazyListState(initialFirstVisibleItemIndex = (music.index - 2).coerceAtLeast(0))
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheet,
        sheetMaxWidth = 560.dp,
        shape = SquircleShape(topStart = 30.dp, topEnd = 30.dp, bottomEnd = 0.dp, bottomStart = 0.dp),
        containerColor = colors.surfaceContainerLow,
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 24.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("播放队列", style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.width(10.dp))
            Text("${music.queue.size} 首", color = colors.onSurfaceVariant, style = MaterialTheme.typography.labelLarge)
            Spacer(Modifier.weight(1f))
            if (music.queue.isNotEmpty()) {
                PrismTextButton(
                    onClick = {
                        onDismiss()
                        model.music.stop()
                    },
                    destructive = true,
                ) {
                    Text("清空")
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Box(Modifier.fillMaxWidth().weight(1f, fill = false)) {
            LazyColumn(
                state = list,
                contentPadding = PaddingValues(bottom = 20.dp),
                modifier = Modifier.navigationBarsPadding(),
            ) {
                itemsIndexed(music.queue, key = { _, item -> item.id }) { index, item ->
                    val current = index == music.index
                    val background by animateColorAsState(
                        if (current) colors.primaryContainer.copy(alpha = 0.55f) else Color.Transparent,
                        tween(240),
                        label = "queueRow",
                    )
                    val art by produceState(remember(item.id) { model.cachedThumbnail(item) }, item.id) {
                        if (value == null) value = model.thumbnail(item)
                    }
                    var dragAccum by remember(item.id) { mutableFloatStateOf(0f) }
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 2.dp)
                            .clip(SquircleShape(18.dp))
                            .background(background)
                            .clickable { model.music.skipTo(index) }
                            .padding(start = 12.dp, end = 6.dp, top = 8.dp, bottom = 8.dp)
                            .animateItem(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        AlbumArt(item, art, Modifier.size(46.dp).clip(SquircleShape(12.dp)), glyphSize = 21.dp)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                item.displayTitle,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                color = if (current) colors.primary else colors.onSurface,
                                style = MaterialTheme.typography.titleSmall,
                            )
                            Text(
                                item.artist ?: item.album ?: durationLabel(item.duration),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                color = colors.onSurfaceVariant,
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                        if (current) {
                            Equalizer(music.playing, colors.primary, Modifier.padding(horizontal = 6.dp))
                        } else if (item.duration > 0) {
                            Text(
                                durationLabel(item.duration),
                                Modifier.padding(end = 4.dp),
                                color = colors.onSurfaceVariant,
                                style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                            )
                        }
                        if (music.queue.size > 1) {
                            Box(
                                Modifier
                                    .size(34.dp)
                                    .draggable(
                                        state = rememberDraggableState { delta ->
                                            dragAccum += delta
                                            val steps = (dragAccum / rowStepPx).toInt()
                                            if (steps != 0) {
                                                val liveIdx = model.music.state.value.queue.indexOfFirst { it.id == item.id }
                                                if (liveIdx >= 0) {
                                                    val target = (liveIdx + steps).coerceIn(0, model.music.state.value.queue.lastIndex)
                                                    if (target != liveIdx) {
                                                        haptics.performHapticFeedback(HapticFeedbackType.SegmentFrequentTick)
                                                        model.music.moveQueueItem(liveIdx, target)
                                                        dragAccum -= (target - liveIdx) * rowStepPx
                                                    }
                                                }
                                            }
                                        },
                                        orientation = Orientation.Vertical,
                                        onDragStopped = { dragAccum = 0f },
                                    ),
                                contentAlignment = Alignment.Center,
                            ) {
                                Mark(Glyph.DragHandle, colors.onSurfaceVariant.copy(alpha = 0.7f), 18.dp, "拖动排序")
                            }
                            IconAction(
                                Glyph.Close,
                                "移出队列",
                                { model.music.removeQueueAt(index) },
                                tint = colors.onSurfaceVariant,
                                size = 34.dp,
                                iconSize = 17.dp,
                            )
                        }
                    }
                }
            }
            FloatingListScrollbar(state = list, topPadding = 4.dp, bottomPadding = 20.dp)
        }
    }
}
