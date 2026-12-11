package com.mediacompact.app

import android.content.pm.ActivityInfo
import android.net.Uri
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.annotation.OptIn
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.roundToLong

private val PlayerText = Color(0xFFF6F7FF)
private val PlayerSubtle = Color(0xFFC4CBDF)
private val PlayerPanel = Color(0xED1B1F2D)
private val PlayerAccent = Color(0xFFA8BBFF)
private const val JUMP_MS = 10_000L

@Composable
internal fun VideoPreview(
    entry: MediaEntry,
    model: LibraryViewModel,
    onClose: () -> Unit,
    onMove: () -> Unit,
    onRemove: () -> Unit,
    onExport: () -> Unit,
    onEditTags: () -> Unit,
) {
    val activity = LocalActivity.current
    var fullScreen by rememberSaveable { mutableStateOf(false) }
    var forcedLandscape by rememberSaveable { mutableStateOf(false) }
    val originalOrientation = rememberSaveable { activity?.requestedOrientation ?: ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED }
    var speed by rememberSaveable { mutableStateOf(1f) }
    var muted by rememberSaveable { mutableStateOf(false) }
    var fill by rememberSaveable { mutableStateOf(false) }

    fun exitFullScreen() {
        fullScreen = false
        if (forcedLandscape) activity?.requestedOrientation = originalOrientation
        forcedLandscape = false
    }

    fun back() {
        if (fullScreen) exitFullScreen() else onClose()
    }

    PreviewSystemBars(fullScreen)
    BackHandler(onBack = ::back)
    DisposableEffect(activity) {
        onDispose { if (forcedLandscape) activity?.requestedOrientation = originalOrientation }
    }

    key(entry.id) {
        val start by produceState<VideoStart?>(null) { value = model.videoStart(entry) }
        val ready = start
        if (ready == null) {
            Box(Modifier.fillMaxSize().background(Color.Black)) {
                CircularProgressIndicator(Modifier.align(Alignment.Center).size(30.dp), color = PlayerAccent, strokeWidth = 3.dp)
                VideoHeader(entry, fullScreen, ::back, { model.toggleMarked(entry) }, onEditTags, onMove, onRemove, onExport)
            }
        } else {
            VideoSession(
                entry = entry,
                model = model,
                start = ready,
                options = VideoOptions(speed, muted, fill, fullScreen),
                onSpeed = { speed = it },
                onMute = { muted = !muted },
                onFit = { fill = !fill },
                onFullScreen = { if (fullScreen) exitFullScreen() else fullScreen = true },
                onLandscape = {
                    fullScreen = true
                    forcedLandscape = true
                    activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                },
                onBack = ::back,
                onMove = onMove,
                onRemove = onRemove,
                onExport = onExport,
                onEditTags = onEditTags,
            )
        }
    }
}

private data class VideoOptions(val speed: Float, val muted: Boolean, val fill: Boolean, val fullScreen: Boolean)
private data class MarkerDraft(val timeMs: Long, val marker: TimeMarker? = null)

private data class VideoStatus(
    val position: Long = 0,
    val duration: Long = 0,
    val buffered: Long = 0,
    val playing: Boolean = false,
    val buffering: Boolean = false,
    val finished: Boolean = false,
    val failed: Boolean = false,
    val seekable: Boolean = false,
)

private fun Player.videoStatus() = VideoStatus(
    position = currentPosition.coerceAtLeast(0),
    duration = duration.coerceAtLeast(0),
    buffered = bufferedPosition.coerceAtLeast(0),
    playing = isPlaying,
    buffering = playbackState == Player.STATE_BUFFERING,
    finished = playbackState == Player.STATE_ENDED,
    failed = playerError != null,
    seekable = isCurrentMediaItemSeekable,
)

@OptIn(UnstableApi::class)
@kotlin.OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun VideoSession(
    entry: MediaEntry,
    model: LibraryViewModel,
    start: VideoStart,
    options: VideoOptions,
    onSpeed: (Float) -> Unit,
    onMute: () -> Unit,
    onFit: () -> Unit,
    onFullScreen: () -> Unit,
    onLandscape: () -> Unit,
    onBack: () -> Unit,
    onMove: () -> Unit,
    onRemove: () -> Unit,
    onExport: () -> Unit,
    onEditTags: () -> Unit,
) {
    val context = LocalContext.current.applicationContext
    val activity = LocalActivity.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val player = remember {
        ExoPlayer.Builder(context).build().apply {
            setAudioAttributes(AudioAttributes.Builder().setUsage(C.USAGE_MEDIA)
                .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE).build(), true)
            setHandleAudioBecomingNoisy(true)
            volume = if (options.muted) 0f else 1f
            setPlaybackSpeed(options.speed)
            val source = DataSource.Factory { VaultDataSource(model.library, entry) }
            val media = MediaItem.Builder().setUri(Uri.fromParts("vault", entry.id, null)).setMimeType(entry.mime).build()
            setMediaSource(ProgressiveMediaSource.Factory(source).createMediaSource(media), start.positionMs)
        }
    }
    var status by remember(player) { mutableStateOf(player.videoStatus()) }
    var controls by remember(player) { mutableStateOf(true) }
    var interaction by remember(player) { mutableIntStateOf(0) }
    var scrub by remember(player) { mutableStateOf<Float?>(null) }
    var speedMenu by remember(player) { mutableStateOf(false) }
    var displayMenu by remember(player) { mutableStateOf(false) }
    var mediaMenu by remember(player) { mutableStateOf(false) }
    var tracksDialog by remember(player) { mutableStateOf(false) }
    var locked by remember(player) { mutableStateOf(false) }
    var fastHold by remember(player) { mutableStateOf(false) }
    var dragStart by remember(player) { mutableLongStateOf(0L) }
    var dragDistance by remember(player) { mutableFloatStateOf(0f) }
    var dragPosition by remember(player) { mutableStateOf<Long?>(null) }
    var markers by remember(player) { mutableStateOf(start.markers) }
    var markerList by remember(player) { mutableStateOf(false) }
    var markerDraft by remember(player) { mutableStateOf<MarkerDraft?>(null) }
    var lastSaved by remember(player) { mutableLongStateOf(start.positionMs) }
    var jumpHint by remember(player) { mutableStateOf(0) }

    fun reveal() {
        controls = true
        interaction++
    }

    fun addMarker() {
        val timeMs = player.currentPosition.coerceAtLeast(0)
        player.pause()
        markerDraft = MarkerDraft(timeMs)
        reveal()
    }

    fun savePosition() {
        val position = if (player.playbackState == Player.STATE_ENDED) 0L else player.currentPosition.coerceAtLeast(0)
        if (position != lastSaved) {
            model.saveVideoPosition(entry, position)
            lastSaved = position
        }
    }

    fun jump(direction: Int) {
        if (player.isCurrentMediaItemSeekable && player.duration > 0) {
            val target = (player.currentPosition + direction * JUMP_MS).coerceIn(0, player.duration)
            player.seekTo(target)
            jumpHint = direction
        }
        reveal()
    }

    fun togglePlayback() {
        if (player.playerError != null) {
            player.prepare()
            player.play()
        } else if (player.isPlaying || player.playWhenReady && player.playbackState != Player.STATE_ENDED) {
            player.pause()
        } else {
            if (player.playbackState == Player.STATE_ENDED) player.seekTo(0)
            player.play()
        }
        reveal()
    }

    DisposableEffect(player, lifecycle) {
        val listener = object : Player.Listener {
            override fun onEvents(player: Player, events: Player.Events) {
                status = player.videoStatus()
                if (events.contains(Player.EVENT_POSITION_DISCONTINUITY) || !player.isPlaying) savePosition()
            }
        }
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE) {
                fastHold = false
                player.pause()
                savePosition()
            }
        }
        lifecycle.addObserver(observer)
        player.addListener(listener)
        player.prepare()
        player.play()
        onDispose {
            lifecycle.removeObserver(observer)
            player.removeListener(listener)
            savePosition()
            player.release()
        }
    }

    DisposableEffect(activity, status.playing) {
        val window = activity?.window
        val keepScreen = WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
        val alreadySet = (window?.attributes?.flags ?: 0) and keepScreen != 0
        val keepAwake = status.playing && !alreadySet
        if (keepAwake) window?.addFlags(keepScreen)
        onDispose { if (keepAwake) window?.clearFlags(keepScreen) }
    }

    LaunchedEffect(player, options.speed, options.muted, fastHold) {
        player.setPlaybackSpeed(if (fastHold) maxOf(2f, options.speed) else options.speed)
        player.volume = if (options.muted) 0f else 1f
    }

    LaunchedEffect(player, status.playing) {
        if (!status.playing) return@LaunchedEffect
        while (true) {
            delay(230)
            status = player.videoStatus()
            if (abs(status.position - lastSaved) >= 5_000L) savePosition()
        }
    }

    val modalOpen = speedMenu || displayMenu || mediaMenu || tracksDialog || markerList || markerDraft != null
    LaunchedEffect(status.playing, controls, interaction, scrub != null, dragPosition != null, modalOpen) {
        if (status.playing && controls && scrub == null && dragPosition == null && !modalOpen) {
            delay(3_700)
            controls = false
        }
    }

    LaunchedEffect(jumpHint, interaction) {
        if (jumpHint != 0) {
            delay(800)
            jumpHint = 0
        }
    }

    val canSeek = status.seekable && status.duration > 0
    val show = !locked && (controls || !status.playing || status.failed || status.finished)
    val markerPositions = remember(markers, status.duration) {
        if (status.duration > 0) markers.map { fraction(it.timeMs, status.duration) }.distinct() else emptyList()
    }
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        AndroidView(
            factory = { viewContext -> PlayerView(viewContext).apply { useController = false; this.player = player } },
            modifier = Modifier.fillMaxSize(),
            update = { it.resizeMode = if (options.fill) AspectRatioFrameLayout.RESIZE_MODE_ZOOM else AspectRatioFrameLayout.RESIZE_MODE_FIT },
            onRelease = { it.player = null },
        )
        if (!locked) {
            Box(Modifier.fillMaxSize().pointerInput(player) {
                detectTapGestures(
                    onTap = { if (status.playing) controls = !controls else reveal() },
                    onDoubleTap = { location ->
                        when {
                            location.x < size.width * 0.35f -> jump(-1)
                            location.x > size.width * 0.65f -> jump(1)
                            else -> togglePlayback()
                        }
                    },
                    onLongPress = { if (player.isPlaying) fastHold = true },
                    onPress = {
                        try { tryAwaitRelease() } finally { fastHold = false }
                    },
                )
            }.pointerInput(player) {
                detectHorizontalDragGestures(
                    onDragStart = {
                        if (player.isCurrentMediaItemSeekable && player.duration > 0) {
                            dragStart = player.currentPosition
                            dragDistance = 0f
                            dragPosition = dragStart
                            reveal()
                        }
                    },
                    onHorizontalDrag = { _, delta ->
                        if (dragPosition != null && size.width > 0) {
                            dragDistance += delta
                            val deltaMs = (dragDistance / size.width * minOf(player.duration, 120_000L)).roundToLong()
                            dragPosition = (dragStart + deltaMs).coerceIn(0, player.duration.coerceAtLeast(0))
                        }
                    },
                    onDragEnd = {
                        dragPosition?.let(player::seekTo)
                        dragPosition = null
                        reveal()
                    },
                    onDragCancel = { dragPosition = null },
                )
            })
        }

        if (show) {
            VideoHeader(entry, options.fullScreen, onBack, { model.toggleMarked(entry) }, onEditTags, onMove, onRemove, onExport) {
                mediaMenu = it
                reveal()
            }
            if (dragPosition == null && !fastHold) Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                when {
                    status.failed -> {
                        Text("无法播放这段视频", color = PlayerText, style = MaterialTheme.typography.titleMedium)
                        TextButton(onClick = ::togglePlayback) { Text("重试", color = PlayerAccent) }
                    }
                    status.buffering && scrub == null -> CircularProgressIndicator(Modifier.size(32.dp), color = PlayerAccent, strokeWidth = 3.dp)
                    else -> Row(horizontalArrangement = Arrangement.spacedBy(20.dp), verticalAlignment = Alignment.CenterVertically) {
                        VideoCircle(Glyph.Rewind, "后退 10 秒", canSeek) { jump(-1) }
                        VideoCircle(
                            if (status.playing) Glyph.Pause else Glyph.Play,
                            if (status.playing) "暂停" else if (status.finished) "重播" else "播放",
                            size = 64.dp, prominent = true, onClick = ::togglePlayback,
                        )
                        VideoCircle(Glyph.Forward, "前进 10 秒", canSeek) { jump(1) }
                    }
                }
            }

            val duration = status.duration
            val position = dragPosition ?: scrub?.let { (it.toDouble() * duration).roundToLong() } ?: status.position
            Surface(
                modifier = Modifier.align(Alignment.BottomCenter).widthIn(max = 700.dp)
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal))
                    .fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                color = PlayerPanel, contentColor = PlayerText, shape = RoundedCornerShape(23.dp),
            ) {
                Column(Modifier.padding(horizontal = 15.dp, vertical = 5.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(durationLabel(position), style = MaterialTheme.typography.labelLarge)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            VideoTool(Glyph.Add, "添加时间标记", enabled = status.duration > 0 && !status.failed, onClick = ::addMarker)
                            VideoTool(Glyph.Bookmark, "时间标记列表") { markerList = true; reveal() }
                        }
                        Text(if (duration > 0) durationLabel(duration) else "—", color = PlayerSubtle,
                            style = MaterialTheme.typography.labelMedium)
                    }
                    Slider(
                        value = fraction(position, duration),
                        onValueChange = { scrub = it; reveal() },
                        onValueChangeFinished = {
                            scrub?.let { if (canSeek) player.seekTo((it.toDouble() * duration).roundToLong().coerceIn(0, duration)) }
                            scrub = null
                            reveal()
                        },
                        enabled = canSeek,
                        modifier = Modifier.fillMaxWidth().height(42.dp).semantics { contentDescription = "播放进度" },
                        thumb = { Box(Modifier.size(13.dp).clip(CircleShape).background(PlayerText)) },
                        track = { slider -> VideoTrack(slider.value, fraction(status.buffered, duration), markerPositions) },
                    )
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        VideoTool(Glyph.Previous, "上一个视频", start.previous != null, Modifier.weight(1f)) { start.previous?.let(model::open) }
                        VideoTool(Glyph.Next, "下一个视频", start.next != null, Modifier.weight(1f)) { start.next?.let(model::open) }
                        Box(Modifier.weight(1.2f), contentAlignment = Alignment.Center) {
                            TextButton(onClick = { speedMenu = true; reveal() }, contentPadding = PaddingValues(0.dp)) {
                                Text(speedLabel(options.speed), color = PlayerText, modifier = Modifier.semantics { contentDescription = "播放倍速" })
                            }
                            DropdownMenu(speedMenu, { speedMenu = false; reveal() }, shape = RoundedCornerShape(18.dp)) {
                                listOf(.5f, .75f, 1f, 1.25f, 1.5f, 2f).forEach { speed ->
                                    DropdownMenuItem(text = { Text(speedLabel(speed)) }, onClick = {
                                        speedMenu = false
                                        onSpeed(speed)
                                        reveal()
                                    })
                                }
                            }
                        }
                        VideoTool(if (options.muted) Glyph.Muted else Glyph.Sound, if (options.muted) "取消静音" else "静音",
                            modifier = Modifier.weight(1f)) {
                            onMute()
                            reveal()
                        }
                        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                            VideoTool(Glyph.Display, "画面设置") { displayMenu = true; reveal() }
                            DropdownMenu(displayMenu, { displayMenu = false; reveal() }, shape = RoundedCornerShape(18.dp)) {
                                DropdownMenuItem(text = { Text(if (options.fill) "适应画面" else "填满屏幕") }, onClick = {
                                    displayMenu = false
                                    onFit()
                                    reveal()
                                })
                                DropdownMenuItem(text = { Text("横屏播放") }, onClick = {
                                    displayMenu = false
                                    onLandscape()
                                    reveal()
                                })
                                DropdownMenuItem(text = { Text("音轨与字幕") }, onClick = {
                                    displayMenu = false
                                    tracksDialog = true
                                    reveal()
                                })
                                DropdownMenuItem(text = { Text("锁定触控") }, onClick = {
                                    displayMenu = false
                                    locked = true
                                    fastHold = false
                                    dragPosition = null
                                })
                            }
                        }
                        VideoTool(if (options.fullScreen) Glyph.ExitFullscreen else Glyph.Fullscreen,
                            if (options.fullScreen) "退出全屏" else "全屏播放", modifier = Modifier.weight(1f)) {
                            onFullScreen()
                            reveal()
                        }
                    }
                }
            }
        }

        if (locked) {
            Surface(
                modifier = Modifier.align(Alignment.BottomEnd)
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal))
                    .padding(16.dp),
                color = PlayerPanel, shape = CircleShape,
            ) {
                TextButton(onClick = { locked = false; reveal() }) { Text("解除触控锁", color = PlayerText) }
            }
        }

        val preview = dragPosition?.let { durationLabel(it) } ?: if (fastHold) "2× 快播" else null
        if (preview != null) {
            Surface(Modifier.align(Alignment.Center), color = PlayerPanel, contentColor = PlayerText, shape = CircleShape) {
                Text(preview, Modifier.padding(horizontal = 20.dp, vertical = 10.dp), style = MaterialTheme.typography.titleMedium)
            }
        }

        if (jumpHint != 0) {
            Surface(
                modifier = Modifier.align(if (jumpHint < 0) Alignment.CenterStart else Alignment.CenterEnd).padding(horizontal = 18.dp),
                color = PlayerPanel, contentColor = PlayerText, shape = CircleShape,
            ) {
                Text(if (jumpHint < 0) "−10 秒" else "+10 秒", Modifier.padding(horizontal = 13.dp, vertical = 7.dp),
                    style = MaterialTheme.typography.labelMedium)
            }
        }
    }

    if (tracksDialog) VideoTracksDialog(player) { tracksDialog = false; reveal() }
    val draft = markerDraft
    if (draft != null) {
        EditTimeMarker(draft.marker, draft.timeMs, onDismiss = { markerDraft = null; reveal() }, onSave = { label ->
            model.saveTimeMarker(entry, draft.marker, draft.timeMs, label) { markers = it }
        })
    } else if (markerList) {
        TimeMarkerList(
            markers = markers,
            onDismiss = { markerList = false; reveal() },
            onAdd = ::addMarker,
            onSeek = { marker ->
                if (canSeek) {
                    player.seekTo(marker.timeMs.coerceIn(0, status.duration))
                    markerList = false
                    reveal()
                } else model.notify("这段视频暂时无法跳转")
            },
            onEdit = { marker -> markerDraft = MarkerDraft(marker.timeMs, marker) },
            onDelete = { marker -> model.deleteTimeMarker(entry, marker) { markers = it } },
        )
    }
}

private fun fraction(value: Long, duration: Long) = if (duration > 0) (value.toDouble() / duration).toFloat().coerceIn(0f, 1f) else 0f

@Composable
private fun VideoTrack(position: Float, buffered: Float, markers: List<Float>) {
    Box(Modifier.fillMaxWidth().height(12.dp), contentAlignment = Alignment.CenterStart) {
        Box(Modifier.fillMaxWidth().height(4.dp).clip(CircleShape).background(Color(0xFF414A60))) {
            Box(Modifier.fillMaxWidth(buffered).height(4.dp).background(Color(0xFF68738F)))
            Box(Modifier.fillMaxWidth(position).height(4.dp).background(PlayerAccent))
        }
        if (markers.isNotEmpty()) Canvas(Modifier.matchParentSize()) {
            markers.forEach { position ->
                val x = size.width * position
                drawLine(Color(0xFFFFCF85), Offset(x, 2.dp.toPx()), Offset(x, size.height - 2.dp.toPx()), 2.dp.toPx())
            }
        }
    }
}

@Composable
private fun VideoHeader(
    entry: MediaEntry,
    fullScreen: Boolean,
    onBack: () -> Unit,
    onMark: () -> Unit,
    onEditTags: () -> Unit,
    onMove: () -> Unit,
    onRemove: () -> Unit,
    onExport: () -> Unit,
    onMenuChange: (Boolean) -> Unit = {},
) {
    Row(
        Modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(Color(0xC8000000), Color.Transparent)))
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
            .padding(horizontal = 10.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onBack) { Mark(Glyph.Back, PlayerText, 22.dp, if (fullScreen) "返回普通播放" else "返回媒体库") }
        Column(Modifier.weight(1f).padding(horizontal = 6.dp)) {
            Text(entry.name, color = PlayerText, style = MaterialTheme.typography.titleMedium,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
            TagLine(entry.tags, PlayerAccent)
        }
        MediaActions(entry, onMark, onEditTags, onMove, onExport, onRemove, onMenuChange)
    }
}

@Composable
private fun VideoTool(glyph: Glyph, label: String, enabled: Boolean = true, modifier: Modifier = Modifier, onClick: () -> Unit) {
    IconButton(onClick = onClick, enabled = enabled, modifier = modifier.height(44.dp)) {
        Mark(glyph, if (enabled) PlayerText else PlayerSubtle.copy(alpha = .35f), 21.dp, label)
    }
}

@Composable
private fun VideoCircle(glyph: Glyph, label: String, enabled: Boolean = true, size: Dp = 52.dp, prominent: Boolean = false, onClick: () -> Unit) {
    Surface(shape = CircleShape, color = if (prominent) PlayerAccent else PlayerPanel) {
        IconButton(onClick = onClick, enabled = enabled, modifier = Modifier.size(size)) {
            val tint = if (prominent) Color(0xFF162548) else PlayerText
            if (glyph == Glyph.Rewind || glyph == Glyph.Forward) {
                Box(contentAlignment = Alignment.Center) {
                    Mark(glyph, if (enabled) tint else tint.copy(alpha = .35f), 27.dp, label)
                    Text("10", color = tint.copy(alpha = if (enabled) 1f else .35f),
                        style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(top = 5.dp))
                }
            } else {
                Mark(glyph, if (enabled) tint else tint.copy(alpha = .35f), 29.dp, label)
            }
        }
    }
}

private fun speedLabel(speed: Float) = "${speed.toString().removeSuffix(".0")}×"

@Composable
internal fun PreviewSystemBars(fullScreen: Boolean = false) {
    val activity = LocalActivity.current
    DisposableEffect(activity, fullScreen) {
        val controller = activity?.window?.let { WindowCompat.getInsetsController(it, it.decorView) }
        val lightStatus = controller?.isAppearanceLightStatusBars
        val lightNavigation = controller?.isAppearanceLightNavigationBars
        val behavior = controller?.systemBarsBehavior
        controller?.isAppearanceLightStatusBars = false
        controller?.isAppearanceLightNavigationBars = false
        if (fullScreen && controller != null) {
            controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(WindowInsetsCompat.Type.systemBars())
        }
        onDispose {
            if (controller != null) {
                if (fullScreen) controller.show(WindowInsetsCompat.Type.systemBars())
                if (behavior != null) controller.systemBarsBehavior = behavior
                if (lightStatus != null) controller.isAppearanceLightStatusBars = lightStatus
                if (lightNavigation != null) controller.isAppearanceLightNavigationBars = lightNavigation
            }
        }
    }
}
