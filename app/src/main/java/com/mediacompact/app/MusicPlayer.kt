package com.mediacompact.app

import android.content.ComponentName
import android.content.Context
import android.os.Bundle
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal data class MusicState(
    val queue: List<MediaEntry> = emptyList(),
    val index: Int = -1,
    val playing: Boolean = false,
    val buffering: Boolean = false,
    val position: Long = 0,
    val duration: Long = 0,
    val shuffle: Boolean = false,
    val repeat: Int = Player.REPEAT_MODE_OFF,
    val speed: Float = 1f,
    /** Wall-clock time at which the sleep timer pauses playback, or 0. */
    val sleepAt: Long = 0,
    val sleepAfterTrack: Boolean = false,
) {
    val current: MediaEntry? get() = queue.getOrNull(index)

    /** True when the queue holds anything from the vault, as opposed to files opened from the device. */
    val hasVault: Boolean get() = queue.any { !it.local }
}

/**
 * Talks to [PlaybackService] through a MediaController and mirrors its state for Compose. One instance lives for
 * the whole process, so a sleep timer keeps working after the screen that set it is gone.
 */
internal class MusicPlayer private constructor(
    private val context: Context,
    private val library: MediaLibrary,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val mutableState = MutableStateFlow(MusicState())
    val state = mutableState.asStateFlow()
    private var controller: MediaController? = null
    private var connecting: ListenableFuture<MediaController>? = null
    private val waiting = mutableListOf<(MediaController) -> Unit>()
    private var ticker: Job? = null
    private var sleeper: Job? = null
    private var lastSaved = 0L

    /** Bumped by every play and stop; queued work for an older request is dropped. */
    private var request = 0

    /** Id of a video whose sound the service took over when the app was left, until the viewer takes it back. */
    private var handedOff: String? = null

    /** Music that was queued when a video took the service over; it comes back, paused, with the video's end. */
    private class Parked(
        val queue: List<MediaEntry>,
        val index: Int,
        val position: Long,
        val speed: Float,
        val repeat: Int,
        val shuffle: Boolean,
    )

    private var parked: Parked? = null

    private val listener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) = sync(player)

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            val trackEnded = reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO ||
                reason == Player.MEDIA_ITEM_TRANSITION_REASON_REPEAT
            if (trackEnded && state.value.sleepAfterTrack) {
                controller?.pause()
                mutableState.update { it.copy(sleepAfterTrack = false) }
            }
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            // The last track simply ends without a transition; the request is fulfilled either way.
            if (playbackState == Player.STATE_ENDED && state.value.sleepAfterTrack) {
                mutableState.update { it.copy(sleepAfterTrack = false) }
            }
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            if (!isPlaying) savePosition()
        }
    }

    init {
        // Music may still be playing from an earlier screen; pick it back up.
        if (PlaybackService.running) connect { }
    }

    private fun connect(action: (MediaController) -> Unit) {
        controller?.let {
            if (it.isConnected) {
                action(it)
                return
            }
            it.release()
            controller = null
        }
        waiting += action
        if (connecting != null) return
        val future = MediaController.Builder(context, SessionToken(context, ComponentName(context, PlaybackService::class.java)))
            .setListener(object : MediaController.Listener {
                override fun onDisconnected(controller: MediaController) {
                    if (this@MusicPlayer.controller === controller) this@MusicPlayer.controller = null
                    ticker?.cancel()
                    mutableState.value = MusicState()
                }
            })
            .buildAsync()
        connecting = future
        future.addListener({
            val connected = runCatching { future.get() }.getOrNull()
            connecting = null
            if (connected == null) {
                waiting.clear()
                return@addListener
            }
            controller = connected
            connected.addListener(listener)
            if (state.value.queue.isEmpty() && connected.mediaItemCount > 0) restoreQueue(connected)
            sync(connected)
            val pending = waiting.toList()
            waiting.clear()
            pending.forEach { it(connected) }
        }, ContextCompat.getMainExecutor(context))
    }

    private fun restoreQueue(player: Player) {
        val items = (0 until player.mediaItemCount).map { player.getMediaItemAt(it) }
        val restoring = request
        scope.launch {
            val entries = withContext(Dispatchers.IO) {
                items.mapNotNull { item ->
                    if (LocalFiles.uri(item.mediaId) != null) localEntry(item) else runCatching { library.mediaEntry(item.mediaId) }.getOrNull()
                }
            }
            // A queue started meanwhile is newer than what the service had; keep it.
            if (restoring != request || state.value.queue.isNotEmpty()) return@launch
            mutableState.update { it.copy(queue = entries) }
            controller?.let(::sync)
        }
    }

    fun play(queue: List<MediaEntry>, start: Int) {
        if (queue.isEmpty()) return
        val index = start.coerceIn(0, queue.lastIndex)
        val id = ++request
        handedOff = null
        parked = null
        mutableState.update {
            it.copy(queue = queue, index = index, position = 0, duration = queue[index].duration, sleepAfterTrack = false)
        }
        scope.launch {
            val entry = queue[index]
            // Long recordings (audiobooks, podcasts) resume where they stopped; songs start from the top.
            val resume = if (entry.duration >= LONG_TRACK_MS) {
                withContext(Dispatchers.IO) { runCatching { library.playedPosition(entry.id) }.getOrDefault(0) }
            } else {
                0L
            }
            if (id != request) return@launch
            connect { player ->
                if (id != request) return@connect
                player.setMediaItems(queue.map(::mediaItem), index, resume.coerceAtMost((entry.duration - 3_000).coerceAtLeast(0)))
                player.prepare()
                player.play()
            }
        }
    }

    /** Connects ahead of time, so a later [handOff] can start playing within the same frame. */
    fun warmUp() = connect { }

    /**
     * Keeps a video's sound playing in the background service after the app is left: [entry] continues from
     * [positionMs] at [speed]. The viewer calls [takeBack] when the app comes back.
     */
    fun handOff(entry: MediaEntry, positionMs: Long, speed: Float) {
        val id = ++request
        val current = state.value
        if (handedOff == null) {
            parked = current.takeIf { it.queue.isNotEmpty() }?.let {
                Parked(
                    queue = it.queue,
                    index = it.index.coerceAtLeast(0),
                    position = controller?.takeIf { player -> player.isConnected }?.currentPosition ?: it.position,
                    speed = it.speed,
                    repeat = it.repeat,
                    shuffle = it.shuffle,
                )
            }
        }
        handedOff = entry.id
        mutableState.update {
            it.copy(queue = listOf(entry), index = 0, position = positionMs, duration = entry.duration, sleepAfterTrack = false)
        }
        connect { player ->
            if (id != request) return@connect
            player.setMediaItem(mediaItem(entry), positionMs.coerceAtLeast(0))
            // The video plays once at its own speed; the music's settings come back with the music.
            player.setPlaybackSpeed(speed)
            player.repeatMode = Player.REPEAT_MODE_OFF
            player.shuffleModeEnabled = false
            player.prepare()
            player.play()
        }
    }

    /**
     * Ends a hand-off of [id] and stops the background sound. Returns where it got to and whether it was still
     * playing, or null when something else has played since.
     */
    fun takeBack(id: String): Pair<Long, Boolean>? {
        if (handedOff != id) return null
        handedOff = null
        val player = controller?.takeIf { it.isConnected && it.currentMediaItem?.mediaId == id }
        val result = player?.let { it.currentPosition.coerceAtLeast(0) to it.playWhenReady }
        val music = parked
        parked = null
        when {
            music != null -> restore(music)
            // Still connecting, or replaced meanwhile: make sure a late start does not play over the viewer.
            player != null || state.value.current?.id == id -> stop()
        }
        return result
    }

    /** Puts the parked music queue back where it was, paused, with its own speed and modes. */
    private fun restore(music: Parked) {
        val id = ++request
        mutableState.update {
            it.copy(
                queue = music.queue, index = music.index, position = music.position,
                duration = music.queue.getOrNull(music.index)?.duration ?: 0, sleepAfterTrack = false,
            )
        }
        connect { player ->
            if (id != request) return@connect
            player.pause()
            player.setMediaItems(music.queue.map(::mediaItem), music.index, music.position)
            player.setPlaybackSpeed(music.speed)
            player.repeatMode = music.repeat
            player.shuffleModeEnabled = music.shuffle
            player.prepare()
        }
    }

    fun toggle() = connect { player ->
        when {
            player.isPlaying -> player.pause()
            player.playbackState == Player.STATE_ENDED -> {
                player.seekToDefaultPosition()
                player.play()
            }
            else -> {
                if (player.playbackState == Player.STATE_IDLE) player.prepare()
                player.play()
            }
        }
    }

    fun next() = connect { if (it.hasNextMediaItem()) it.seekToNextMediaItem() else it.seekToDefaultPosition(0) }

    fun previous() = connect { it.seekToPrevious() }

    fun skipTo(index: Int) = connect { player ->
        if (index in 0 until player.mediaItemCount) {
            player.seekToDefaultPosition(index)
            player.play()
        }
    }

    fun seekTo(positionMs: Long) = connect {
        it.seekTo(positionMs.coerceAtLeast(0))
        mutableState.update { state -> state.copy(position = positionMs.coerceAtLeast(0)) }
    }

    fun setShuffle(enabled: Boolean) = connect { it.shuffleModeEnabled = enabled }

    fun cycleRepeat() = connect {
        it.repeatMode = when (it.repeatMode) {
            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
            else -> Player.REPEAT_MODE_OFF
        }
    }

    fun setSpeed(speed: Float) = connect { it.setPlaybackSpeed(speed) }

    /** Pauses after [minutes], or at the end of the current track when [minutes] is null; 0 cancels. */
    fun sleep(minutes: Int?) {
        sleeper?.cancel()
        sleeper = null
        when {
            minutes == null -> mutableState.update { it.copy(sleepAt = 0, sleepAfterTrack = true) }
            minutes <= 0 -> mutableState.update { it.copy(sleepAt = 0, sleepAfterTrack = false) }
            else -> {
                val at = System.currentTimeMillis() + minutes * 60_000L
                mutableState.update { it.copy(sleepAt = at, sleepAfterTrack = false) }
                sleeper = scope.launch {
                    delay(minutes * 60_000L)
                    controller?.pause()
                    mutableState.update { it.copy(sleepAt = 0) }
                }
            }
        }
    }

    /** Inserts [entry] right after the currently playing track, or starts playing if the queue is empty. */
    fun playNext(entry: MediaEntry) {
        val currentQueue = state.value.queue
        if (currentQueue.isEmpty()) {
            play(listOf(entry), 0)
            return
        }
        if (state.value.current?.id == entry.id) return
        val existingIdx = currentQueue.indexOfFirst { it.id == entry.id }
        connect { player ->
            if (existingIdx in 0 until player.mediaItemCount && player.getMediaItemAt(existingIdx).mediaId == entry.id) {
                player.removeMediaItem(existingIdx)
            }
            val anchor = player.currentMediaItemIndex.coerceAtLeast(0)
            val insertAt = (anchor + 1).coerceIn(0, player.mediaItemCount)
            player.addMediaItem(insertAt, mediaItem(entry))
            val updated = state.value.queue.filterNot { it.id == entry.id }.toMutableList().apply {
                add(insertAt.coerceIn(0, size), entry)
            }
            val curId = player.currentMediaItem?.mediaId
            val nextIdx = updated.indexOfFirst { it.id == curId }.takeIf { it >= 0 } ?: anchor.coerceIn(0, updated.lastIndex)
            mutableState.update { it.copy(queue = updated, index = nextIdx) }
        }
    }

    /** Appends [entry] to the end of the active queue, or starts playing if the queue is empty. */
    fun enqueue(entry: MediaEntry) {
        val currentQueue = state.value.queue
        if (currentQueue.isEmpty()) {
            play(listOf(entry), 0)
            return
        }
        if (state.value.current?.id == entry.id) return
        val existingIdx = currentQueue.indexOfFirst { it.id == entry.id }
        connect { player ->
            if (existingIdx in 0 until player.mediaItemCount && player.getMediaItemAt(existingIdx).mediaId == entry.id) {
                player.moveMediaItem(existingIdx, (player.mediaItemCount - 1).coerceAtLeast(0))
            } else {
                player.addMediaItem(mediaItem(entry))
            }
            val updated = state.value.queue.filterNot { it.id == entry.id } + entry
            val curId = player.currentMediaItem?.mediaId
            val nextIdx = updated.indexOfFirst { it.id == curId }.takeIf { it >= 0 } ?: state.value.index.coerceIn(0, updated.lastIndex)
            mutableState.update { it.copy(queue = updated, index = nextIdx) }
        }
    }

    /** Moves a track within the live queue without interrupting the currently playing item. */
    fun moveQueueItem(from: Int, to: Int) {
        val list = state.value.queue
        if (from !in list.indices || to !in list.indices || from == to) return
        val currentId = state.value.current?.id
        val updated = list.toMutableList().apply {
            val moved = removeAt(from)
            add(to, moved)
        }
        val nextIndex = currentId?.let { id -> updated.indexOfFirst { it.id == id } }?.takeIf { it >= 0 } ?: state.value.index
        mutableState.update { it.copy(queue = updated, index = nextIndex) }
        connect { player ->
            if (from in 0 until player.mediaItemCount && to in 0 until player.mediaItemCount) {
                player.moveMediaItem(from, to)
            }
        }
    }

    /** Removes the item at [index] from the queue, or stops playback if it was the last item. */
    fun removeQueueAt(index: Int) {
        val list = state.value.queue
        if (index !in list.indices) return
        if (list.size <= 1) {
            stop()
            return
        }
        val currentId = state.value.current?.id
        val removingCurrent = index == state.value.index
        val updated = list.toMutableList().apply { removeAt(index) }
        val nextIndex = if (removingCurrent) {
            index.coerceIn(0, updated.lastIndex)
        } else {
            currentId?.let { id -> updated.indexOfFirst { it.id == id } }?.takeIf { it >= 0 } ?: 0
        }
        mutableState.update { it.copy(queue = updated, index = nextIndex) }
        connect { player ->
            if (index in 0 until player.mediaItemCount) player.removeMediaItem(index)
        }
    }

    /** Keeps queue entries current after labels change elsewhere. */
    fun replace(entry: MediaEntry) = mutableState.update { state ->
        if (state.queue.none { it.id == entry.id }) state else state.copy(queue = state.queue.map { if (it.id == entry.id) entry else it })
    }

    /** Drops deleted items from the queue (and from the service), keeping playback on what remains. */
    fun remove(ids: Set<String>) {
        if (state.value.queue.none { it.id in ids }) return
        connect { player ->
            for (index in player.mediaItemCount - 1 downTo 0) {
                if (player.getMediaItemAt(index).mediaId in ids) player.removeMediaItem(index)
            }
        }
        mutableState.update { state -> state.copy(queue = state.queue.filterNot { it.id in ids }) }
    }

    fun stop() {
        request++
        handedOff = null
        parked = null
        waiting.clear()
        sleep(0)
        savePosition()
        controller?.run {
            stop()
            clearMediaItems()
        }
        mutableState.value = MusicState()
    }

    /** Lets go of the service when the UI goes away, unless music or a sleep timer still needs this instance. */
    fun detachIfIdle() {
        val current = state.value
        if (!current.playing && current.sleepAt == 0L && !current.sleepAfterTrack) release()
    }

    private fun release() {
        ticker?.cancel()
        sleeper?.cancel()
        controller?.removeListener(listener)
        controller?.release()
        connecting?.let { MediaController.releaseFuture(it) }
        controller = null
        connecting = null
    }

    private fun sync(player: Player) {
        val id = player.currentMediaItem?.mediaId
        mutableState.update { state ->
            val index = if (id == null) -1 else state.queue.indexOfFirst { it.id == id }.takeIf { it >= 0 } ?: state.index
            state.copy(
                index = index,
                playing = player.isPlaying,
                buffering = player.playbackState == Player.STATE_BUFFERING,
                position = player.currentPosition.coerceAtLeast(0),
                duration = player.duration.takeIf { it > 0 } ?: state.queue.getOrNull(index)?.duration ?: 0,
                shuffle = player.shuffleModeEnabled,
                repeat = player.repeatMode,
                speed = player.playbackParameters.speed,
            )
        }
        if (player.isPlaying) {
            if (ticker?.isActive != true) {
                ticker = scope.launch {
                    while (isActive) {
                        delay(250)
                        val position = controller?.currentPosition ?: break
                        mutableState.update { it.copy(position = position.coerceAtLeast(0)) }
                        if (kotlin.math.abs(position - lastSaved) > 10_000) savePosition()
                    }
                }
            }
        } else {
            ticker?.cancel()
            ticker = null
        }
    }

    private fun savePosition() {
        val player = controller ?: return
        val entry = state.value.current ?: return
        if (entry.duration < LONG_TRACK_MS) return
        val position = if (player.playbackState == Player.STATE_ENDED) 0L else player.currentPosition.coerceAtLeast(0)
        lastSaved = position
        scope.launch(Dispatchers.IO) { runCatching { library.saveVideoPosition(entry.id, position) } }
    }

    private fun mediaItem(entry: MediaEntry): MediaItem = MediaItem.Builder()
        .setMediaId(entry.id)
        .setUri(playbackUri(entry.id))
        .setMimeType(entry.mime)
        .setMediaMetadata(
            MediaMetadata.Builder()
                .setTitle(entry.displayTitle)
                .setArtist(entry.artist)
                .setAlbumTitle(entry.album)
                .setExtras(Bundle().apply {
                    putString(EXTRA_NAME, entry.name)
                    putString(EXTRA_MIME, entry.mime)
                    putLong(EXTRA_BYTES, entry.bytes)
                    putLong(EXTRA_DURATION, entry.duration)
                })
                .build(),
        )
        .build()

    /** Rebuilds an opened device file from what the service kept; such files are not in the catalog. */
    private fun localEntry(item: MediaItem): MediaEntry? {
        val uri = LocalFiles.uri(item.mediaId) ?: return null
        val extras = item.mediaMetadata.extras
        return MediaEntry(
            id = item.mediaId,
            name = extras?.getString(EXTRA_NAME) ?: item.mediaMetadata.title?.toString() ?: "未命名文件",
            mime = extras?.getString(EXTRA_MIME) ?: "audio/*",
            bytes = extras?.getLong(EXTRA_BYTES) ?: 0,
            duration = extras?.getLong(EXTRA_DURATION) ?: 0,
            thumbnail = true,
            title = item.mediaMetadata.title?.toString(),
            artist = item.mediaMetadata.artist?.toString(),
            album = item.mediaMetadata.albumTitle?.toString(),
            source = uri.toString(),
        )
    }

    companion object {
        private const val LONG_TRACK_MS = 10 * 60_000L
        private const val EXTRA_NAME = "name"
        private const val EXTRA_MIME = "mime"
        private const val EXTRA_BYTES = "bytes"
        private const val EXTRA_DURATION = "duration"

        @Volatile
        private var shared: MusicPlayer? = null

        fun shared(context: Context, library: MediaLibrary): MusicPlayer =
            shared ?: synchronized(this) { shared ?: MusicPlayer(context.applicationContext, library).also { shared = it } }
    }
}
