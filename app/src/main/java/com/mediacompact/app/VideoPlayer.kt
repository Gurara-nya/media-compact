package com.mediacompact.app

import android.content.Context
import android.content.pm.ActivityInfo
import android.media.AudioManager
import android.net.Uri
import android.os.PowerManager
import android.provider.Settings
import android.view.LayoutInflater
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.roundToLong

private val PlayerText = Color(0xFFF6F7FF)
private val PlayerSubtle = Color(0xFFC4CBDF)
private val PlayerAccent = Color(0xFFB5C3FF)
private val PlayerMarker = Color(0xFFFFCF85)
private const val JUMP_MS = 10_000L

private enum class VideoEndMode(val label: String) {
    Pause("播完暂停"),
    LoopOne("单集循环"),
    AutoNext("自动连播"),
}

private sealed interface VideoGestureHud {
    val fraction: Float
    data class Brightness(override val fraction: Float) : VideoGestureHud
    data class Volume(override val fraction: Float) : VideoGestureHud
}

private enum class VideoDragMode { Undecided, Seek, Brightness, Volume, Pinch, Ignored }

/**
 * Video playback inside the viewer. [poster] is drawn over the surface until the first frame renders, so the
 * picture never flashes black; [previous] and [next] follow the videos in the gallery's current order.
 */
@Composable
internal fun VideoPreview(
    entry: MediaEntry,
    model: LibraryViewModel,
    previous: MediaEntry?,
    next: MediaEntry?,
    closing: Boolean = false,
    onOpen: (MediaEntry) -> Unit,
    onClose: () -> Unit,
    onMove: () -> Unit,
    onRemove: () -> Unit,
    onExport: () -> Unit,
    onEditTags: () -> Unit,
    onRename: (() -> Unit)? = null,
    onShare: (() -> Unit)? = null,
    onPlayAsAudio: ((Long, Float) -> Unit)? = null,
    poster: @Composable () -> Unit,
) {
    val activity = LocalActivity.current
    var fullScreen by rememberSaveable { mutableStateOf(false) }
    var forcedLandscape by rememberSaveable { mutableStateOf(false) }
    val originalOrientation = rememberSaveable { activity?.requestedOrientation ?: ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED }
    var speed by rememberSaveable { mutableStateOf(1f) }
    var muted by rememberSaveable { mutableStateOf(false) }
    var fill by rememberSaveable { mutableStateOf(false) }
    var endMode by rememberSaveable { mutableStateOf(VideoEndMode.Pause) }

    fun exitFullScreen() {
        fullScreen = false
        if (forcedLandscape) activity?.requestedOrientation = originalOrientation
        forcedLandscape = false
    }

    fun back() {
        if (fullScreen) exitFullScreen() else onClose()
    }

    PreviewSystemBars(fullScreen)
    // Leaving full screen is local; closing goes through the viewer so the back gesture can shrink the page.
    BackHandler(enabled = fullScreen, onBack = ::exitFullScreen)
    DisposableEffect(activity) {
        onDispose { if (forcedLandscape) activity?.requestedOrientation = originalOrientation }
    }

    key(entry.id) {
        val start by produceState<VideoStart?>(null) { value = model.videoStart(entry) }
        val ready = start
        if (ready == null) {
            Box(Modifier.fillMaxSize()) {
                poster()
                VideoHeader(
                    entry = entry, fullScreen = fullScreen, onBack = ::back, onMark = { model.toggleMarked(entry) },
                    onEditTags = onEditTags, onMove = onMove, onRemove = onRemove, onExport = onExport,
                    onRename = onRename, onShare = onShare,
                )
            }
        } else {
            VideoSession(
                entry = entry,
                model = model,
                start = ready,
                closing = closing,
                options = VideoOptions(speed, muted, fill, fullScreen, endMode),
                previous = previous,
                next = next,
                onOpen = onOpen,
                onSpeed = { speed = it },
                onMute = { muted = !muted },
                onFit = { fill = !fill },
                onEndMode = { endMode = it },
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
                onRename = onRename,
                onShare = onShare,
                onPlayAsAudio = onPlayAsAudio,
                poster = poster,
            )
        }
    }
}

private data class VideoOptions(
    val speed: Float,
    val muted: Boolean,
    val fill: Boolean,
    val fullScreen: Boolean,
    val endMode: VideoEndMode,
)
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
    val width: Int = 0,
    val height: Int = 0,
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
    width = (videoSize.width * videoSize.pixelWidthHeightRatio).toInt(),
    height = videoSize.height,
)

@OptIn(UnstableApi::class)
@kotlin.OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun VideoSession(
    entry: MediaEntry,
    model: LibraryViewModel,
    start: VideoStart,
    closing: Boolean,
    options: VideoOptions,
    previous: MediaEntry?,
    next: MediaEntry?,
    onOpen: (MediaEntry) -> Unit,
    onSpeed: (Float) -> Unit,
    onMute: () -> Unit,
    onFit: () -> Unit,
    onEndMode: (VideoEndMode) -> Unit,
    onFullScreen: () -> Unit,
    onLandscape: () -> Unit,
    onBack: () -> Unit,
    onMove: () -> Unit,
    onRemove: () -> Unit,
    onExport: () -> Unit,
    onEditTags: () -> Unit,
    onRename: (() -> Unit)?,
    onShare: (() -> Unit)?,
    onPlayAsAudio: ((Long, Float) -> Unit)?,
    poster: @Composable () -> Unit,
) {
    val context = LocalContext.current.applicationContext
    val activity = LocalActivity.current
    val density = LocalDensity.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val haptics = LocalHapticFeedback.current
    val audioManager = remember { context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager }
    val settings by model.settings.collectAsState()
    val headphones by rememberHeadphonesConnected()
    val player = remember {
        ExoPlayer.Builder(context).build().apply {
            setAudioAttributes(AudioAttributes.Builder().setUsage(C.USAGE_MEDIA)
                .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE).build(), true)
            setHandleAudioBecomingNoisy(true)
            volume = if (options.muted || (settings.muteWithoutHeadphones && !headphones)) 0f else 1f
            setPlaybackSpeed(options.speed)
            val source = if (entry.local) DefaultDataSource.Factory(context) else DataSource.Factory { VaultDataSource(model.library, entry) }
            val uri = if (entry.local) LocalFiles.uri(entry) else Uri.fromParts("vault", entry.id, null)
            val media = MediaItem.Builder().setUri(uri).setMimeType(entry.mime).build()
            setMediaSource(ProgressiveMediaSource.Factory(source).createMediaSource(media), start.positionMs)
        }
    }
    var status by remember(player) { mutableStateOf(player.videoStatus()) }
    var firstFrame by remember(player) { mutableStateOf(false) }
    var controls by remember(player) { mutableStateOf(true) }
    var interaction by remember(player) { mutableIntStateOf(0) }
    var scrub by remember(player) { mutableStateOf<Float?>(null) }
    var speedMenu by remember(player) { mutableStateOf(false) }
    var displayMenu by remember(player) { mutableStateOf(false) }
    var captureMenu by remember(player) { mutableStateOf(false) }
    var mediaMenu by remember(player) { mutableStateOf(false) }
    var tracksDialog by remember(player) { mutableStateOf(false) }
    var locked by remember(player) { mutableStateOf(false) }
    var fastHold by remember(player) { mutableStateOf(false) }
    var fastHoldOriginX by remember(player) { mutableFloatStateOf(0f) }
    var fastHoldSpeed by remember(player) { mutableFloatStateOf(2f) }
    var dragStart by remember(player) { mutableLongStateOf(0L) }
    var dragDistance by remember(player) { mutableFloatStateOf(0f) }
    var dragPosition by remember(player) { mutableStateOf<Long?>(null) }
    var gestureHud by remember(player) { mutableStateOf<VideoGestureHud?>(null) }
    var videoZoom by remember(player) { mutableFloatStateOf(1f) }
    var videoPan by remember(player) { mutableStateOf(Offset.Zero) }
    var videoRotation by remember(player) { mutableIntStateOf(0) }
    val animatedVideoRotation by animateFloatAsState(
        videoRotation.toFloat(),
        spring(dampingRatio = 0.8f, stiffness = 420f),
        label = "videoRotation",
    )
    var loopA by remember(player) { mutableStateOf<Long?>(null) }
    var loopB by remember(player) { mutableStateOf<Long?>(null) }
    var markers by remember(player) { mutableStateOf(start.markers) }
    var markerList by remember(player) { mutableStateOf(false) }
    var markerDraft by remember(player) { mutableStateOf<MarkerDraft?>(null) }
    var lastSaved by remember(player) { mutableLongStateOf(start.positionMs) }
    var jumpHint by remember(player) { mutableIntStateOf(0) }
    var jumpSide by remember(player) { mutableIntStateOf(1) }
    val currentSettings by rememberUpdatedState(settings)
    val currentNext by rememberUpdatedState(next)
    val currentOnOpen by rememberUpdatedState(onOpen)
    // Without headphones the video can be held silent; the user may still choose the speaker for this video.
    var speakerAllowed by remember(player) { mutableStateOf(false) }
    var muteWarning by remember(player) { mutableStateOf(false) }
    val guarded = settings.muteWithoutHeadphones && !headphones && !speakerAllowed && !options.muted
    val silent = options.muted || guarded
    val currentSilent by rememberUpdatedState(silent)
    val power = remember { context.getSystemService(PowerManager::class.java) }
    val currentOptions by rememberUpdatedState(options)
    val pip = LocalPip.current
    val floating = pip?.active == true
    // Set while the background service plays this video's sound, until the app comes back and takes it over again.
    val handedOff = remember(player) { booleanArrayOf(false) }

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
            jumpSide = direction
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

    fun cycleAbLoop() {
        val pos = player.currentPosition.coerceAtLeast(0L)
        when {
            loopA == null -> {
                loopA = pos
                haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                model.notify("已设 A 点 ${durationLabel(pos)}，再点一次设 B 点")
            }
            loopB == null -> {
                if (pos > loopA!! + 400L) {
                    loopB = pos
                    haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                } else {
                    loopA = null
                    haptics.performHapticFeedback(HapticFeedbackType.Reject)
                    model.notify("B 点需晚于 A 点，已取消 AB 循环")
                }
            }
            else -> {
                loopA = null
                loopB = null
                haptics.performHapticFeedback(HapticFeedbackType.ToggleOff)
            }
        }
        reveal()
    }

    DisposableEffect(activity) {
        val initialBrightness = activity?.window?.attributes?.screenBrightness
            ?: WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
        onDispose {
            activity?.window?.let { win ->
                if (win.attributes.screenBrightness != initialBrightness) {
                    win.attributes = win.attributes.apply { screenBrightness = initialBrightness }
                }
            }
        }
    }

    DisposableEffect(player, lifecycle) {
        val listener = object : Player.Listener {
            override fun onEvents(player: Player, events: Player.Events) {
                status = player.videoStatus()
                if (events.contains(Player.EVENT_POSITION_DISCONTINUITY) || !player.isPlaying) savePosition()
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_ENDED && currentOptions.endMode == VideoEndMode.AutoNext) {
                    currentNext?.let { target ->
                        savePosition()
                        currentOnOpen(target)
                    }
                }
            }

            override fun onRenderedFirstFrame() {
                firstFrame = true
            }
        }
        // Pausing waits for ON_STOP, not ON_PAUSE: a floating window or a dialog on top must not stop the video.
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_STOP -> {
                    fastHold = false
                    if (activity?.isChangingConfigurations == true) return@LifecycleEventObserver
                    // A floating window that was closed stops the video; leaving the app hands the sound over.
                    // The screen turning off while the window floats is not closing it.
                    val closedWindow = pip?.floated == true && power?.isInteractive != false
                    if (closedWindow) pip.floated = false
                    val keepSound = currentSettings.backgroundVideo && !currentSilent && player.isPlaying
                    if (!closedWindow && keepSound) {
                        handedOff[0] = true
                        model.music.handOff(entry, player.currentPosition.coerceAtLeast(0), currentOptions.speed)
                    }
                    player.pause()
                    savePosition()
                }
                // Coming back takes the sound over again, unless the app locked meanwhile and this viewer is about to
                // close: then the background service simply keeps playing.
                Lifecycle.Event.ON_START -> if (handedOff[0] && model.showing(entry)) {
                    handedOff[0] = false
                    model.music.takeBack(entry.id)?.let { (position, playing) ->
                        player.seekTo(position)
                        if (playing) player.play()
                    }
                }
                else -> Unit
            }
        }
        lifecycle.addObserver(observer)
        player.addListener(listener)
        model.music.takeBack(entry.id)?.let { (position, _) -> player.seekTo(position) }
        player.prepare()
        player.play()
        onDispose {
            lifecycle.removeObserver(observer)
            player.removeListener(listener)
            savePosition()
            player.release()
        }
    }

    // Connect to the background service ahead of time, so the hand-over on leaving the app starts at once.
    LaunchedEffect(settings.backgroundVideo) { if (settings.backgroundVideo) model.music.warmUp() }

    DisposableEffect(pip, status.playing, status.width, status.height, settings.autoPip) {
        pip?.offer(PipVideo(status.width, status.height, status.playing) { togglePlayback() }, settings.autoPip)
        onDispose { pip?.offer(null, false) }
    }

    DisposableEffect(activity, status.playing) {
        val window = activity?.window
        val keepScreen = WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
        val alreadySet = (window?.attributes?.flags ?: 0) and keepScreen != 0
        val keepAwake = status.playing && !alreadySet
        if (keepAwake) window?.addFlags(keepScreen)
        onDispose { if (keepAwake) window?.clearFlags(keepScreen) }
    }

    LaunchedEffect(player, options.speed, silent, fastHold, fastHoldSpeed, options.endMode) {
        player.setPlaybackSpeed(if (fastHold) maxOf(fastHoldSpeed, options.speed) else options.speed)
        player.volume = if (silent) 0f else 1f
        player.repeatMode = if (options.endMode == VideoEndMode.LoopOne) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
    }

    LaunchedEffect(closing) {
        if (closing) {
            fastHold = false
            if (player.isPlaying) {
                player.pause()
                savePosition()
            }
        }
    }

    LaunchedEffect(guarded) {
        muteWarning = guarded
        if (guarded) {
            haptics.performHapticFeedback(HapticFeedbackType.Reject)
            delay(5_000)
            muteWarning = false
        }
    }

    LaunchedEffect(player, status.playing, loopA, loopB) {
        if (!status.playing) return@LaunchedEffect
        val activeLoop = loopA != null && loopB != null
        while (true) {
            delay(if (activeLoop) 85 else 230)
            status = player.videoStatus()
            val a = loopA
            val b = loopB
            if (a != null && b != null && (status.position >= b || status.position < (a - 600L).coerceAtLeast(0L))) {
                player.seekTo(a)
            }
            if (abs(status.position - lastSaved) >= 5_000L) savePosition()
        }
    }

    val modalOpen = speedMenu || displayMenu || captureMenu || mediaMenu || tracksDialog || markerList || markerDraft != null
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
    // In the floating window only the picture shows; its own buttons play and pause.
    val show = !floating && !locked && (controls || !status.playing || status.failed || status.finished)
    val scrubbing = scrub != null || dragPosition != null
    val markerPositions = remember(markers, status.duration) {
        if (status.duration > 0) markers.map { fraction(it.timeMs, status.duration) }.distinct() else emptyList()
    }
    val loopRange = remember(loopA, loopB, status.duration) {
        val a = loopA
        val b = loopB
        if (a != null && status.duration > 0) {
            fraction(a, status.duration) to fraction(b ?: a, status.duration)
        } else null
    }
    val topExcludePx = with(density) { 42.dp.toPx() }
    val bottomExcludePx = with(density) { 64.dp.toPx() }
    val speedBandPx = with(density) { 40.dp.toPx() }

    Box(Modifier.fillMaxSize()) {
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = videoZoom
                    scaleY = videoZoom
                    translationX = videoPan.x
                    translationY = videoPan.y
                    rotationZ = animatedVideoRotation
                },
        ) {
            AndroidView(
                factory = { viewContext ->
                    (LayoutInflater.from(viewContext).inflate(R.layout.prism_player_view, null) as PlayerView).apply {
                        this.player = player
                    }
                },
                modifier = Modifier.fillMaxSize(),
                update = { it.resizeMode = if (options.fill) AspectRatioFrameLayout.RESIZE_MODE_ZOOM else AspectRatioFrameLayout.RESIZE_MODE_FIT },
                onRelease = { it.player = null },
            )
            val posterAlpha by animateFloatAsState(if (firstFrame) 0f else 1f, tween(220), label = "posterFade")
            if (posterAlpha > 0f) {
                Box(Modifier.fillMaxSize().graphicsLayer { alpha = posterAlpha }) { poster() }
            }
        }
        if (!locked) {
            Box(
                Modifier
                    .fillMaxSize()
                    .pointerInput(player) {
                        detectTapGestures(
                            onTap = { if (status.playing) controls = !controls else reveal() },
                            onDoubleTap = { location ->
                                when {
                                    location.x < size.width * 0.35f -> jump(-1)
                                    location.x > size.width * 0.65f -> jump(1)
                                    else -> togglePlayback()
                                }
                            },
                            onLongPress = { offset ->
                                if (player.isPlaying) {
                                    fastHoldOriginX = offset.x
                                    fastHoldSpeed = 2f
                                    fastHold = true
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                }
                            },
                            onPress = {
                                try {
                                    tryAwaitRelease()
                                } finally {
                                    fastHold = false
                                    fastHoldSpeed = 2f
                                }
                            },
                        )
                    }
                    .pointerInput(player) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            var mode = VideoDragMode.Undecided
                            var total = Offset.Zero
                            var brightnessLevel = 0.5f
                            var volumeLevel = 0.5f
                            var maxVolume = 15

                            fun readCurrentBrightness(): Float {
                                val attr = activity?.window?.attributes?.screenBrightness ?: -1f
                                if (attr in 0.01f..1f) return attr
                                val sys = runCatching {
                                    Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS)
                                }.getOrDefault(128)
                                return (sys / 255f).coerceIn(0.05f, 1f)
                            }

                            while (mode != VideoDragMode.Ignored) {
                                val event = awaitPointerEvent()
                                val pressed = event.changes.filter { it.pressed }
                                if (pressed.isEmpty()) break

                                if (fastHold) {
                                    val cur = pressed.firstOrNull { it.id == down.id } ?: pressed.first()
                                    val dx = cur.position.x - fastHoldOriginX
                                    val targetSpeed = when {
                                        dx < -speedBandPx -> 1.5f
                                        dx > speedBandPx -> 3f
                                        else -> 2f
                                    }
                                    if (targetSpeed != fastHoldSpeed) {
                                        fastHoldSpeed = targetSpeed
                                        haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                                    }
                                    continue
                                }

                                if (pressed.size >= 2 && mode != VideoDragMode.Seek && mode != VideoDragMode.Brightness && mode != VideoDragMode.Volume) {
                                    mode = VideoDragMode.Pinch
                                }

                                val primary = pressed.firstOrNull { it.id == down.id } ?: pressed.first()
                                if (mode == VideoDragMode.Undecided) {
                                    total += primary.positionChange()
                                    if (total.getDistance() > viewConfiguration.touchSlop) {
                                        if (abs(total.x) >= abs(total.y)) {
                                            if (player.isCurrentMediaItemSeekable && player.duration > 0) {
                                                mode = VideoDragMode.Seek
                                                dragStart = player.currentPosition
                                                dragDistance = total.x
                                                val deltaMs = (dragDistance / size.width.coerceAtLeast(1) * minOf(player.duration, 120_000L)).roundToLong()
                                                dragPosition = (dragStart + deltaMs).coerceIn(0, player.duration.coerceAtLeast(0))
                                                reveal()
                                            } else {
                                                mode = VideoDragMode.Ignored
                                            }
                                        } else if (down.position.y in topExcludePx..(size.height - bottomExcludePx).coerceAtLeast(topExcludePx)) {
                                            if (down.position.x < size.width * 0.5f && activity != null) {
                                                mode = VideoDragMode.Brightness
                                                brightnessLevel = readCurrentBrightness()
                                                gestureHud = VideoGestureHud.Brightness(brightnessLevel)
                                            } else if (audioManager != null) {
                                                mode = VideoDragMode.Volume
                                                maxVolume = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
                                                volumeLevel = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / maxVolume
                                                gestureHud = VideoGestureHud.Volume(volumeLevel)
                                            } else {
                                                mode = VideoDragMode.Ignored
                                            }
                                        } else {
                                            mode = VideoDragMode.Ignored
                                        }
                                        if (mode != VideoDragMode.Ignored) {
                                            event.changes.forEach { if (it.positionChanged()) it.consume() }
                                        }
                                    }
                                    continue
                                }

                                when (mode) {
                                    VideoDragMode.Pinch -> {
                                        val zoomDelta = event.calculateZoom()
                                        val panDelta = event.calculatePan()
                                        val nextZoom = (videoZoom * zoomDelta).coerceIn(1f, 4f)
                                        videoZoom = nextZoom
                                        if (nextZoom <= 1.01f) {
                                            videoPan = Offset.Zero
                                        } else {
                                            val boundX = size.width * (nextZoom - 1f) / 2f
                                            val boundY = size.height * (nextZoom - 1f) / 2f
                                            videoPan = Offset(
                                                (videoPan.x + panDelta.x).coerceIn(-boundX, boundX),
                                                (videoPan.y + panDelta.y).coerceIn(-boundY, boundY),
                                            )
                                        }
                                        event.changes.forEach { if (it.positionChanged()) it.consume() }
                                    }
                                    VideoDragMode.Seek -> {
                                        val deltaX = primary.positionChange().x
                                        if (size.width > 0) {
                                            dragDistance += deltaX
                                            val deltaMs = (dragDistance / size.width * minOf(player.duration, 120_000L)).roundToLong()
                                            dragPosition = (dragStart + deltaMs).coerceIn(0, player.duration.coerceAtLeast(0))
                                        }
                                        event.changes.forEach { if (it.positionChanged()) it.consume() }
                                    }
                                    VideoDragMode.Brightness -> {
                                        val dy = -primary.positionChange().y
                                        val span = (size.height * 0.62f).coerceAtLeast(1f)
                                        brightnessLevel = (brightnessLevel + dy / span).coerceIn(0.02f, 1f)
                                        activity?.window?.let { win ->
                                            win.attributes = win.attributes.apply { screenBrightness = brightnessLevel }
                                        }
                                        gestureHud = VideoGestureHud.Brightness(brightnessLevel)
                                        event.changes.forEach { if (it.positionChanged()) it.consume() }
                                    }
                                    VideoDragMode.Volume -> {
                                        val dy = -primary.positionChange().y
                                        val span = (size.height * 0.62f).coerceAtLeast(1f)
                                        volumeLevel = (volumeLevel + dy / span).coerceIn(0f, 1f)
                                        if (audioManager != null) {
                                            val targetVol = (volumeLevel * maxVolume).roundToInt().coerceIn(0, maxVolume)
                                            audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, targetVol, 0)
                                        }
                                        if (volumeLevel > 0.02f && guarded) speakerAllowed = true
                                        gestureHud = VideoGestureHud.Volume(volumeLevel)
                                        event.changes.forEach { if (it.positionChanged()) it.consume() }
                                    }
                                    else -> Unit
                                }
                            }

                            if (mode == VideoDragMode.Seek) {
                                dragPosition?.let(player::seekTo)
                                dragPosition = null
                                reveal()
                            }
                            gestureHud = null
                        }
                    },
            )
        }

        AnimatedVisibility(
            visible = jumpHint != 0 && !floating,
            modifier = Modifier.fillMaxSize(),
            enter = fadeIn(tween(90)),
            exit = fadeOut(tween(380)),
            label = "jumpHint",
        ) {
            val left = jumpSide < 0
            Box(Modifier.fillMaxSize()) {
                Box(
                    Modifier.align(if (left) Alignment.CenterStart else Alignment.CenterEnd)
                        .fillMaxHeight().fillMaxWidth(0.36f)
                        .clip(
                            if (left) RoundedCornerShape(topEndPercent = 100, bottomEndPercent = 100)
                            else RoundedCornerShape(topStartPercent = 100, bottomStartPercent = 100),
                        )
                        .background(Color.White.copy(alpha = 0.1f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Mark(if (left) Glyph.Rewind else Glyph.Forward, PlayerText, 30.dp)
                        Spacer(Modifier.height(6.dp))
                        Text(if (left) "−10 秒" else "+10 秒", color = PlayerText, style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = show,
            modifier = Modifier.fillMaxSize(),
            enter = fadeIn(tween(180)),
            exit = fadeOut(tween(260)),
            label = "videoControls",
        ) {
            Box(Modifier.fillMaxSize()) {
                VideoHeader(
                    entry = entry, fullScreen = options.fullScreen, onBack = onBack, onMark = { model.toggleMarked(entry) },
                    onEditTags = onEditTags, onMove = onMove, onRemove = onRemove, onExport = onExport,
                    onRename = onRename, onShare = onShare,
                    modifier = Modifier.align(Alignment.TopCenter),
                    onMenuChange = {
                        mediaMenu = it
                        reveal()
                    },
                )
                if ((videoZoom > 1.02f || videoRotation != 0) && !floating) {
                    Surface(
                        onClick = {
                            videoZoom = 1f
                            videoPan = Offset.Zero
                            videoRotation = 0
                            reveal()
                        },
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
                            .padding(top = 60.dp, end = 14.dp)
                            .elasticPress(maxScale = 1.06f, pull = 2.dp),
                        color = Color.Black.copy(alpha = 0.62f),
                        contentColor = PlayerText,
                        shape = CircleShape,
                    ) {
                        Row(Modifier.padding(horizontal = 12.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                            Mark(Glyph.Rotate, PlayerAccent, 15.dp)
                            Spacer(Modifier.width(6.dp))
                            Text(
                                buildString {
                                    if (videoZoom > 1.02f) append(String.format(java.util.Locale.ROOT, "%.1f× ", videoZoom))
                                    if (videoRotation != 0) append("${videoRotation}° ")
                                    append("还原画面")
                                },
                                style = MaterialTheme.typography.labelMedium,
                            )
                        }
                    }
                }
                if (dragPosition == null && !fastHold && gestureHud == null) {
                    Box(Modifier.align(Alignment.Center)) {
                        when {
                            status.failed -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text("无法播放这段视频", color = PlayerText, style = MaterialTheme.typography.titleMedium)
                                Spacer(Modifier.height(12.dp))
                                PrismTonalButton(onClick = ::togglePlayback) { Text("重试") }
                            }
                            status.buffering && scrub == null -> LoadingIndicator(Modifier.size(64.dp), color = PlayerText)
                            else -> Row(horizontalArrangement = Arrangement.spacedBy(28.dp), verticalAlignment = Alignment.CenterVertically) {
                                SkipButton(Glyph.Rewind, "后退 10 秒", canSeek) { jump(-1) }
                                PlayPauseButton(status.playing, status.finished, ::togglePlayback)
                                SkipButton(Glyph.Forward, "前进 10 秒", canSeek) { jump(1) }
                            }
                        }
                    }
                }

                val duration = status.duration
                val position = dragPosition ?: scrub?.let { (it.toDouble() * duration).roundToLong() } ?: status.position
                val widePlayerPad = if (LocalWindowMetrics.current.width >= 840.dp) 24.dp else 8.dp
                Column(
                    Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                        .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.45f), Color.Black.copy(alpha = 0.78f))))
                        .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal))
                        .padding(start = widePlayerPad, end = widePlayerPad, top = 40.dp, bottom = 6.dp),
                ) {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(durationLabel(position), color = PlayerText, style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"))
                        Spacer(Modifier.weight(1f))
                        Box {
                            VideoTool(Glyph.Camera, "视频截图", enabled = firstFrame && !status.failed, size = 40.dp) {
                                if (entry.local) {
                                    model.captureVideoFrameAt(entry, player.currentPosition.coerceAtLeast(0L), asCover = false)
                                } else {
                                    captureMenu = true
                                }
                                reveal()
                            }
                            val captureOptions = listOf(
                                PopupEntry.Item(
                                    label = "截取画面存入媒体库",
                                    glyph = Glyph.Camera,
                                    onClick = {
                                        model.captureVideoFrameAt(entry, player.currentPosition.coerceAtLeast(0L), asCover = false)
                                    },
                                ),
                                PopupEntry.Item(
                                    label = "截取并设为本视频封面",
                                    glyph = Glyph.Stack,
                                    onClick = {
                                        model.captureVideoFrameAt(entry, player.currentPosition.coerceAtLeast(0L), asCover = true)
                                    },
                                ),
                            )
                            AnchoredPopupMenu(captureMenu, { captureMenu = false; reveal() }, captureOptions, darkThemeOverride = true)
                        }
                        VideoTool(
                            glyph = Glyph.ABLoop,
                            label = "AB 片段循环",
                            enabled = status.duration > 1_000L && !status.failed,
                            size = 40.dp,
                            tint = if (loopA != null) PlayerMarker else PlayerText,
                            onClick = ::cycleAbLoop,
                        )
                        if (!entry.local) {
                            VideoTool(Glyph.Flag, "添加时间标记", enabled = status.duration > 0 && !status.failed, size = 40.dp, onClick = ::addMarker)
                            VideoTool(Glyph.ListBullets, "时间书签列表", size = 40.dp) {
                                markerList = true
                                reveal()
                            }
                        }
                        Spacer(Modifier.weight(1f))
                        Text(
                            if (duration > 0) durationLabel(duration) else "—", color = PlayerSubtle,
                            style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                        )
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
                        modifier = Modifier.fillMaxWidth().height(36.dp).padding(horizontal = 4.dp).semantics { contentDescription = "播放进度" },
                        thumb = { VideoThumb(scrubbing) },
                        track = { slider -> VideoTrack(slider.value, fraction(status.buffered, duration), markerPositions, loopRange, scrubbing) },
                    )
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        VideoTool(Glyph.Previous, "上一个视频", previous != null) { previous?.let(onOpen) }
                        VideoTool(Glyph.Next, "下一个视频", next != null) { next?.let(onOpen) }
                        Spacer(Modifier.weight(1f))
                        Box {
                            PrismTextButton(
                                onClick = { speedMenu = true; reveal() },
                                contentColor = if (options.speed != 1f) PlayerAccent else PlayerText,
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            ) {
                                Text(
                                    speedLabel(options.speed),
                                    style = MaterialTheme.typography.labelLarge,
                                    modifier = Modifier.semantics { contentDescription = "播放倍速" },
                                )
                            }
                            val speedEntries = listOf(.5f, .75f, 1f, 1.25f, 1.5f, 2f, 3f).map { spd ->
                                PopupEntry.Item(
                                    label = speedLabel(spd),
                                    selected = spd == options.speed,
                                    onClick = {
                                        onSpeed(spd)
                                        reveal()
                                    },
                                )
                            }
                            AnchoredPopupMenu(speedMenu, { speedMenu = false; reveal() }, speedEntries, darkThemeOverride = true)
                        }
                        VideoTool(
                            if (silent) Glyph.Muted else Glyph.Sound,
                            when {
                                guarded -> "未连接耳机，点按改为外放"
                                options.muted -> "取消静音"
                                else -> "静音"
                            },
                        ) {
                            if (guarded) speakerAllowed = true else onMute()
                            reveal()
                        }
                        Box {
                            VideoTool(
                                Glyph.Display,
                                "画面与播放设置",
                                tint = if (options.endMode != VideoEndMode.Pause || videoRotation != 0) PlayerAccent else PlayerText,
                            ) {
                                displayMenu = true
                                reveal()
                            }
                            val displayEntries = buildList {
                                add(
                                    PopupEntry.Item(
                                        label = if (options.fill) "适应画面比例" else "裁切填满屏幕",
                                        glyph = Glyph.Display,
                                        selected = options.fill,
                                        onClick = { onFit(); reveal() },
                                    ),
                                )
                                add(
                                    PopupEntry.Item(
                                        label = "顺时针旋转 90°",
                                        glyph = Glyph.Rotate,
                                        trailingText = if (videoRotation != 0) "${videoRotation}°" else null,
                                        onClick = {
                                            videoRotation = (videoRotation + 90) % 360
                                            reveal()
                                        },
                                    ),
                                )
                                add(
                                    PopupEntry.Item(
                                        label = "横屏全屏播放",
                                        glyph = Glyph.Fullscreen,
                                        onClick = { onLandscape(); reveal() },
                                    ),
                                )
                                add(PopupEntry.Divider)
                                add(PopupEntry.Header("播完后"))
                                VideoEndMode.entries.forEach { modeOption ->
                                    add(
                                        PopupEntry.Item(
                                            label = modeOption.label,
                                            glyph = when (modeOption) {
                                                VideoEndMode.Pause -> Glyph.Pause
                                                VideoEndMode.LoopOne -> Glyph.RepeatOne
                                                VideoEndMode.AutoNext -> Glyph.Next
                                            },
                                            selected = options.endMode == modeOption,
                                            onClick = {
                                                onEndMode(modeOption)
                                                reveal()
                                            },
                                        ),
                                    )
                                }
                                add(PopupEntry.Divider)
                                if (onPlayAsAudio != null) {
                                    add(
                                        PopupEntry.Item(
                                            label = "转为后台纯音频播放",
                                            glyph = Glyph.Music,
                                            onClick = {
                                                val pos = player.currentPosition.coerceAtLeast(0L)
                                                player.pause()
                                                savePosition()
                                                onPlayAsAudio(pos, options.speed)
                                            },
                                        ),
                                    )
                                }
                                add(
                                    PopupEntry.Item(
                                        label = "音轨与字幕",
                                        glyph = Glyph.ListBullets,
                                        onClick = { tracksDialog = true; reveal() },
                                    ),
                                )
                                add(
                                    PopupEntry.Item(
                                        label = "锁定画面触控",
                                        glyph = Glyph.Lock,
                                        onClick = {
                                            locked = true
                                            fastHold = false
                                            dragPosition = null
                                        },
                                    ),
                                )
                            }
                            AnchoredPopupMenu(displayMenu, { displayMenu = false; reveal() }, displayEntries, darkThemeOverride = true)
                        }
                        if (pip?.supported == true) {
                            VideoTool(Glyph.Pip, "小窗播放") {
                                if (!pip.enter()) model.notify("暂时无法切换到小窗")
                            }
                        }
                        VideoTool(
                            if (options.fullScreen) Glyph.ExitFullscreen else Glyph.Fullscreen,
                            if (options.fullScreen) "退出全屏" else "全屏播放",
                        ) {
                            onFullScreen()
                            reveal()
                        }
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = locked && !floating,
            modifier = Modifier.align(Alignment.BottomEnd)
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal))
                .padding(16.dp),
            enter = fadeIn() + scaleIn(initialScale = 0.8f),
            exit = fadeOut() + scaleOut(targetScale = 0.8f),
            label = "unlock",
        ) {
            Surface(
                onClick = { locked = false; reveal() },
                color = Color.Black.copy(alpha = 0.58f),
                contentColor = PlayerText,
                shape = CircleShape,
                modifier = Modifier.elasticPress(maxScale = 1.07f, pull = 2.dp),
            ) {
                Row(Modifier.padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Mark(Glyph.Unlock, PlayerText, 18.dp)
                    Spacer(Modifier.width(8.dp))
                    Text("解除触控锁", style = MaterialTheme.typography.labelLarge)
                }
            }
        }

        AnimatedVisibility(
            visible = muteWarning && guarded && !floating,
            modifier = Modifier.align(Alignment.TopCenter)
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
                .padding(top = 64.dp, start = 16.dp, end = 16.dp),
            enter = slideInVertically(spring(dampingRatio = 0.8f, stiffness = 500f)) { -it } + fadeIn(tween(160)),
            exit = slideOutVertically(tween(200)) { -it } + fadeOut(tween(160)),
            label = "muteWarning",
        ) {
            Surface(color = Color.Black.copy(alpha = 0.72f), contentColor = PlayerText, shape = CircleShape) {
                Row(Modifier.padding(start = 16.dp, end = 6.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Mark(Glyph.Muted, PlayerMarker, 18.dp)
                    Spacer(Modifier.width(8.dp))
                    Text("未连接耳机，已静音播放", style = MaterialTheme.typography.labelLarge)
                    Spacer(Modifier.width(4.dp))
                    PrismTextButton(
                        onClick = {
                            speakerAllowed = true
                            muteWarning = false
                        },
                        contentColor = PlayerAccent,
                    ) { Text("外放", style = MaterialTheme.typography.labelLarge) }
                }
            }
        }

        AnimatedVisibility(
            visible = loopA != null && !floating,
            modifier = Modifier
                .align(Alignment.TopStart)
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
                .padding(top = 114.dp, start = 14.dp),
            enter = fadeIn(tween(150)) + scaleIn(initialScale = 0.88f),
            exit = fadeOut(tween(150)) + scaleOut(targetScale = 0.88f),
            label = "abLoopPill",
        ) {
            val a = loopA ?: 0L
            val b = loopB
            Surface(
                onClick = {
                    loopA = null
                    loopB = null
                },
                color = Color.Black.copy(alpha = 0.66f),
                contentColor = PlayerText,
                shape = CircleShape,
            ) {
                Row(Modifier.padding(horizontal = 12.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                    Mark(Glyph.ABLoop, PlayerMarker, 16.dp)
                    Spacer(Modifier.width(6.dp))
                    Text(
                        if (b != null) "AB ${durationLabel(a)}–${durationLabel(b)}" else "A ${durationLabel(a)} · 点按钮设 B",
                        style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                    )
                    Spacer(Modifier.width(6.dp))
                    Mark(Glyph.Close, PlayerSubtle, 14.dp, "清除 AB 循环")
                }
            }
        }

        val rememberedHud = remember { arrayOf<VideoGestureHud>(VideoGestureHud.Volume(0.5f)) }
        gestureHud?.let { rememberedHud[0] = it }
        AnimatedVisibility(
            visible = gestureHud != null && !floating,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top))
                .padding(top = 64.dp),
            enter = fadeIn(tween(100)) + scaleIn(initialScale = 0.9f),
            exit = fadeOut(tween(200)) + scaleOut(targetScale = 0.92f),
            label = "brightnessVolumeHud",
        ) {
            val hud = rememberedHud[0]
            val pct = (hud.fraction * 100).roundToInt().coerceIn(0, 100)
            val icon = when (hud) {
                is VideoGestureHud.Brightness -> Glyph.Sun
                is VideoGestureHud.Volume -> if (pct == 0) Glyph.Muted else Glyph.Sound
            }
            Surface(
                color = Color.Black.copy(alpha = 0.72f),
                contentColor = PlayerText,
                shape = CircleShape,
                modifier = Modifier.border(0.8.dp, Color.White.copy(alpha = 0.14f), CircleShape),
            ) {
                Row(
                    Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Mark(icon, PlayerAccent, 19.dp)
                    Box(
                        Modifier
                            .width(96.dp)
                            .height(5.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.22f)),
                    ) {
                        Box(
                            Modifier
                                .fillMaxHeight()
                                .fillMaxWidth(hud.fraction.coerceIn(0f, 1f))
                                .background(PlayerAccent),
                        )
                    }
                    Text(
                        "$pct%",
                        Modifier.width(38.dp),
                        color = PlayerText,
                        style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                    )
                }
            }
        }

        val preview = dragPosition?.let { durationLabel(it) }
            ?: if (fastHold) "${speedLabel(fastHoldSpeed)} 倍速快进" else null
        val shownPreview = remember { arrayOf("") }
        if (preview != null) shownPreview[0] = preview
        val delta = dragPosition?.let { it - dragStart }
        AnimatedVisibility(
            visible = preview != null && !floating,
            modifier = Modifier.align(Alignment.Center),
            enter = fadeIn(tween(120)) + scaleIn(initialScale = 0.85f),
            exit = fadeOut(tween(180)) + scaleOut(targetScale = 0.92f),
            label = "seekPreview",
        ) {
            Surface(color = Color.Black.copy(alpha = 0.65f), contentColor = PlayerText, shape = CircleShape) {
                Row(Modifier.padding(horizontal = 20.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (fastHold && dragPosition == null) {
                        Mark(Glyph.Forward, PlayerAccent, 18.dp)
                        Spacer(Modifier.width(8.dp))
                    }
                    Text(shownPreview[0], style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"))
                    if (delta != null) {
                        Spacer(Modifier.width(10.dp))
                        Text(
                            (if (delta < 0) "−" else "+") + durationLabel(abs(delta)),
                            color = PlayerSubtle,
                            style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                        )
                    }
                }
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
private fun VideoTrack(
    position: Float,
    buffered: Float,
    markers: List<Float>,
    loopRange: Pair<Float, Float>?,
    active: Boolean,
) {
    val thickness by animateDpAsState(if (active) 8.dp else 4.dp, spring(dampingRatio = 0.7f, stiffness = 700f), label = "trackHeight")
    Canvas(Modifier.fillMaxWidth().height(18.dp)) {
        val height = thickness.toPx()
        val top = (size.height - height) / 2f
        val radius = CornerRadius(height / 2f)
        drawRoundRect(Color.White.copy(alpha = 0.22f), Offset(0f, top), Size(size.width, height), radius)
        drawRoundRect(Color.White.copy(alpha = 0.4f), Offset(0f, top), Size(size.width * buffered, height), radius)
        drawRoundRect(PlayerAccent, Offset(0f, top), Size(size.width * position, height), radius)
        if (loopRange != null) {
            val startX = size.width * loopRange.first
            val endX = maxOf(startX + 3.dp.toPx(), size.width * loopRange.second)
            drawRoundRect(
                PlayerMarker.copy(alpha = 0.88f),
                Offset(startX, top),
                Size((endX - startX).coerceAtLeast(3.dp.toPx()), height),
                radius,
            )
        }
        markers.forEach { marker ->
            drawCircle(PlayerMarker, 2.6.dp.toPx(), Offset(size.width * marker, top - 5.dp.toPx()))
        }
    }
}

@Composable
private fun VideoThumb(active: Boolean) {
    val diameter by animateDpAsState(if (active) 20.dp else 14.dp, spring(dampingRatio = 0.5f, stiffness = 650f), label = "thumbSize")
    Box(Modifier.size(20.dp), contentAlignment = Alignment.Center) {
        Box(Modifier.size(diameter).shadow(4.dp, CircleShape).background(PlayerText, CircleShape))
    }
}

@Composable
private fun PlayPauseButton(playing: Boolean, finished: Boolean, onClick: () -> Unit) {
    val label = if (playing) "暂停" else if (finished) "重播" else "播放"
    val corner by animateDpAsState(
        if (playing) 24.dp else 38.dp,
        spring(dampingRatio = 0.62f, stiffness = 420f),
        label = "videoPlayCorner",
    )
    Box(
        Modifier.size(76.dp)
            .elasticPress(maxScale = 1.09f, pull = 3.dp)
            .clip(SquircleShape(corner))
            .background(Color.Black.copy(alpha = 0.40f))
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        AnimatedContent(
            targetState = when {
                playing -> Glyph.Pause
                finished -> Glyph.Refresh
                else -> Glyph.Play
            },
            transitionSpec = {
                (scaleIn(spring(dampingRatio = 0.55f, stiffness = 700f), initialScale = 0.6f) + fadeIn(tween(120))) togetherWith
                    (scaleOut(tween(120), targetScale = 0.6f) + fadeOut(tween(100)))
            },
            label = "playPause",
        ) { glyph ->
            Mark(glyph, PlayerText, 36.dp, modifier = if (glyph == Glyph.Play) Modifier.offset(x = 2.dp) else Modifier)
        }
    }
}

@Composable
private fun SkipButton(glyph: Glyph, label: String, enabled: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.size(56.dp)
            .elasticPress(enabled = enabled, maxScale = 1.11f, pull = 2.5.dp)
            .clip(CircleShape)
            .background(Color.Black.copy(alpha = 0.30f))
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = label }
            .alpha(if (enabled) 1f else 0.4f),
        contentAlignment = Alignment.Center,
    ) {
        Mark(glyph, PlayerText, 32.dp)
        Text(
            "10", color = PlayerText, modifier = Modifier.padding(top = 3.dp),
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, fontWeight = FontWeight.SemiBold),
        )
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
    onRename: (() -> Unit)? = null,
    onShare: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    onMenuChange: (Boolean) -> Unit = {},
) {
    Row(
        modifier.fillMaxWidth()
            .background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.62f), Color.Black.copy(alpha = 0.22f), Color.Transparent)))
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
            .padding(start = 4.dp, end = 4.dp, top = 4.dp, bottom = 24.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconAction(Glyph.Back, if (fullScreen) "返回普通播放" else "返回", onBack, tint = PlayerText)
        Column(Modifier.weight(1f).padding(horizontal = 4.dp)) {
            Text(
                entry.name, color = PlayerText, style = MaterialTheme.typography.titleMedium,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            TagLine(entry.tags, PlayerAccent)
        }
        if (!entry.local) {
            MediaActions(
                entry = entry,
                onMark = onMark,
                onEditTags = onEditTags,
                onMove = onMove,
                onExport = onExport,
                onRemove = onRemove,
                onMenuChange = onMenuChange,
                onRename = onRename,
                onShare = onShare,
            )
        }
    }
}

@Composable
private fun VideoTool(
    glyph: Glyph,
    label: String,
    enabled: Boolean = true,
    modifier: Modifier = Modifier,
    size: Dp = 48.dp,
    tint: Color = PlayerText,
    onClick: () -> Unit,
) {
    IconButton(onClick = onClick, enabled = enabled, modifier = modifier.size(size).elasticPress(enabled = enabled, maxScale = 1.1f, pull = 2.dp)) {
        Mark(glyph, if (enabled) tint else PlayerSubtle.copy(alpha = .35f), 22.dp, label)
    }
}

private fun speedLabel(speed: Float) = "${speed.toString().removeSuffix(".0")}×"

/** Hides the system bars in full screen. Bar icon colours belong to the viewer, which owns the dark backdrop. */
@Composable
internal fun PreviewSystemBars(fullScreen: Boolean = false) {
    val activity = LocalActivity.current
    DisposableEffect(activity, fullScreen) {
        val controller = activity?.window?.let { WindowCompat.getInsetsController(it, it.decorView) }
        if (!fullScreen || controller == null) return@DisposableEffect onDispose { }
        val behavior = controller.systemBarsBehavior
        controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller.hide(WindowInsetsCompat.Type.systemBars())
        onDispose {
            controller.show(WindowInsetsCompat.Type.systemBars())
            controller.systemBarsBehavior = behavior
        }
    }
}
