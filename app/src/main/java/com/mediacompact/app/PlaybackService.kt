package com.mediacompact.app

import android.app.PendingIntent
import android.content.Intent
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.TransferListener
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import java.io.IOException

internal fun vaultUri(id: String): Uri = Uri.fromParts("vault", id, null)

/** Where the service reads a media id from: the vault, or a file the user opened from the device. */
internal fun playbackUri(id: String): Uri = LocalFiles.uri(id) ?: vaultUri(id)

/** Sends `vault:` URIs to the encrypted library and everything else (files opened from the device) to the system. */
@OptIn(UnstableApi::class)
internal class RoutingDataSource(private val vault: DataSource, private val device: DataSource) : DataSource {
    private var active: DataSource? = null

    override fun addTransferListener(transferListener: TransferListener) {
        vault.addTransferListener(transferListener)
        device.addTransferListener(transferListener)
    }

    override fun open(dataSpec: DataSpec): Long {
        val target = if (dataSpec.uri.scheme == "vault") vault else device
        active = target
        return target.open(dataSpec)
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int =
        (active ?: throw IOException("The media stream is closed")).read(buffer, offset, length)

    override fun getUri(): Uri? = active?.uri

    override fun getResponseHeaders(): Map<String, List<String>> = active?.responseHeaders ?: emptyMap()

    override fun close() {
        try {
            active?.close()
        } finally {
            active = null
        }
    }
}

/**
 * Background playback with system media controls: music, the sound of a video that kept playing after the app was
 * left, and files opened from the device. Vault items are decrypted on the fly; only this app, the system and the
 * media notification may connect to the session.
 */
@OptIn(UnstableApi::class)
class PlaybackService : MediaSessionService() {
    private var session: MediaSession? = null

    override fun onCreate() {
        super.onCreate()
        val library = MediaLibrary.shared(this)
        val device = DefaultDataSource.Factory(this)
        val player = ExoPlayer.Builder(this)
            .setMediaSourceFactory(
                ProgressiveMediaSource.Factory(DataSource.Factory { RoutingDataSource(VaultDataSource(library), device.createDataSource()) }),
            )
            .setAudioAttributes(
                AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build(),
                true,
            )
            .setHandleAudioBecomingNoisy(true)
            .build()
        // Nothing here has a screen: videos handed over from the viewer only need their sound decoded.
        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
            .setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, true)
            .build()
        val open = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        session = MediaSession.Builder(this, player)
            .setSessionActivity(open)
            .setCallback(object : MediaSession.Callback {
                override fun onConnect(session: MediaSession, controller: MediaSession.ControllerInfo): MediaSession.ConnectionResult {
                    val trusted = controller.packageName == packageName || controller.isTrusted ||
                        session.isMediaNotificationController(controller)
                    return if (trusted) super.onConnect(session, controller) else MediaSession.ConnectionResult.reject()
                }

                override fun onAddMediaItems(
                    mediaSession: MediaSession,
                    controller: MediaSession.ControllerInfo,
                    mediaItems: MutableList<MediaItem>,
                ): ListenableFuture<MutableList<MediaItem>> = Futures.immediateFuture(
                    mediaItems.map { it.buildUpon().setUri(playbackUri(it.mediaId)).build() }.toMutableList(),
                )
            })
            .build()
        running = true
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = session

    override fun onTaskRemoved(rootIntent: Intent?) {
        val player = session?.player
        // Files opened from the device are readable only while the activity that picked them is alive.
        val opened = player != null && (0 until player.mediaItemCount).any { LocalFiles.uri(player.getMediaItemAt(it).mediaId) != null }
        if (player == null || !player.playWhenReady || player.mediaItemCount == 0 || opened) pauseAllPlayersAndStopSelf()
    }

    override fun onDestroy() {
        session?.run {
            player.release()
            release()
        }
        session = null
        running = false
        super.onDestroy()
    }

    companion object {
        /** True while the service exists, so a new screen can reattach to music that kept playing. */
        @Volatile
        var running = false
            private set
    }
}
