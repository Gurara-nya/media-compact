package com.mediacompact.app

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.Bundle
import android.graphics.Color
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalConfiguration
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver

private val LightScrim = Color.argb(0xE6, 0xFF, 0xFF, 0xFF)
private val DarkScrim = Color.argb(0x80, 0x1B, 0x1B, 0x1B)

class MainActivity : ComponentActivity() {
    private val model by viewModels<LibraryViewModel>()
    private val screenOff = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) = model.onScreenOff()
    }
    private val pip = PipController(this)
    private val pipToggle = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) = pip.toggle()
    }

    override fun onDestroy() {
        unregisterReceiver(screenOff)
        unregisterReceiver(pipToggle)
        super.onDestroy()
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        // The hint also fires when the app opens one of its own pickers; that is not leaving.
        if (!model.externalPending) pip.onUserLeaveHint()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        IncomingIntents.parse(this, intent)?.let(model::receiveIncoming)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) {
            IncomingIntents.parse(this, intent)?.let(model::receiveIncoming)
        }
        enableEdgeToEdge()
        if (Build.VERSION.SDK_INT >= 33) setRecentsScreenshotEnabled(false)
        lifecycle.addObserver(LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP && !isChangingConfigurations) model.onAppHidden()
            if (event == Lifecycle.Event.ON_RESUME) pip.floated = false
        })
        addOnPictureInPictureModeChangedListener { info ->
            pip.onModeChanged(info.isInPictureInPictureMode)
            // Expanded back from the floating window: with auto lock on, that is a return to the app.
            if (!info.isInPictureInPictureMode && lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) model.onFloatingEnded()
        }
        ContextCompat.registerReceiver(this, screenOff, IntentFilter(Intent.ACTION_SCREEN_OFF), ContextCompat.RECEIVER_NOT_EXPORTED)
        ContextCompat.registerReceiver(this, pipToggle, IntentFilter(PipController.ACTION_TOGGLE), ContextCompat.RECEIVER_NOT_EXPORTED)
        setContent {
            val theme by model.theme.collectAsState()
            // Re-apply the bar styles when the theme flips or screen configuration changes at runtime
            // so the status/navigation bar icons always contrast with the app's chosen theme.
            val dark = theme.resolveDark(isSystemInDarkTheme())
            val config = LocalConfiguration.current
            DisposableEffect(dark, config.screenWidthDp, config.screenHeightDp, config.uiMode) {
                enableEdgeToEdge(
                    statusBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { dark },
                    navigationBarStyle = SystemBarStyle.auto(LightScrim, DarkScrim) { dark },
                )
                androidx.core.view.WindowCompat.getInsetsController(window, window.decorView).apply {
                    isAppearanceLightStatusBars = !dark
                    isAppearanceLightNavigationBars = !dark
                }
                onDispose { }
            }
            CompositionLocalProvider(LocalPip provides pip) {
                CompactTheme(preferences = theme) { MediaCompactApp(model) }
            }
        }
    }
}
