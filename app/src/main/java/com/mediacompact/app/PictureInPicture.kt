package com.mediacompact.app

import android.app.PendingIntent
import android.app.PictureInPictureParams
import android.app.RemoteAction
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.drawable.Icon
import android.os.Build
import android.util.Rational
import androidx.activity.ComponentActivity
import androidx.annotation.RequiresApi
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import kotlin.math.roundToInt

/** What the video player offers to picture-in-picture: the frame size, whether it plays, and its play/pause toggle. */
internal class PipVideo(val width: Int, val height: Int, val playing: Boolean, val toggle: () -> Unit)

/**
 * Lets the video player shrink the app into a floating window. The player [offer]s what it shows; the window opens
 * on request, or by itself when the user leaves while a video plays and automatic mode is on.
 */
@Stable
internal class PipController(private val activity: ComponentActivity) {
    // Lazy: the controller is created with the activity, before the activity has a context to ask.
    val supported: Boolean by lazy {
        Build.VERSION.SDK_INT >= 26 && activity.packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)
    }

    /** The app is showing as a floating window right now. */
    var active by mutableStateOf(false)
        private set

    /**
     * Set once the window floats and cleared when the app is back in front. Still set when the app stops means the
     * user closed the floating window, which stops the video rather than moving its sound to the background.
     */
    var floated = false

    private var video: PipVideo? = null
    private var auto = false

    fun offer(video: PipVideo?, auto: Boolean) {
        this.video = video
        this.auto = auto
        if (supported && Build.VERSION.SDK_INT >= 26) runCatching { activity.setPictureInPictureParams(params()) }
    }

    fun enter(): Boolean {
        if (!supported || video == null || Build.VERSION.SDK_INT < 26) return false
        return runCatching { activity.enterPictureInPictureMode(params()) }.getOrDefault(false)
    }

    fun onModeChanged(floating: Boolean) {
        active = floating
        if (floating) floated = true
    }

    /** Before Android 12 the app has to float itself as the user leaves; later versions do it from [offer]. */
    fun onUserLeaveHint() {
        if (Build.VERSION.SDK_INT in 26..30 && auto && video?.playing == true) enter()
    }

    /** The play/pause button on the floating window. */
    fun toggle() {
        video?.toggle?.invoke()
    }

    @RequiresApi(26)
    private fun params(): PictureInPictureParams {
        val builder = PictureInPictureParams.Builder()
        val current = video
        if (current != null && current.width > 0 && current.height > 0) {
            // The system refuses windows wider or taller than about 2.39 : 1.
            val ratio = (current.width.toFloat() / current.height).coerceIn(0.42f, 2.38f)
            builder.setAspectRatio(Rational((ratio * 10_000).roundToInt(), 10_000))
        }
        builder.setActions(if (current != null) listOf(action(current.playing)) else emptyList())
        if (Build.VERSION.SDK_INT >= 31) {
            builder.setAutoEnterEnabled(auto && current?.playing == true)
            builder.setSeamlessResizeEnabled(true)
        }
        return builder.build()
    }

    @RequiresApi(26)
    private fun action(playing: Boolean): RemoteAction {
        val intent = PendingIntent.getBroadcast(
            activity, 0, Intent(ACTION_TOGGLE).setPackage(activity.packageName),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val icon = Icon.createWithResource(activity, if (playing) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play)
        val label = if (playing) "暂停" else "播放"
        return RemoteAction(icon, label, label, intent)
    }

    companion object {
        const val ACTION_TOGGLE = "com.mediacompact.app.action.PIP_TOGGLE"
    }
}

internal val LocalPip = staticCompositionLocalOf<PipController?> { null }
