package com.dotly.app

import android.content.ComponentName
import android.content.Context
import android.content.SharedPreferences
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.media.MediaMetadata
import android.media.session.*
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.view.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.ComposeView
import androidx.lifecycle.*
import androidx.savedstate.*

class IslandService : NotificationListenerService(), LifecycleOwner, SavedStateRegistryOwner {
    private val registry = LifecycleRegistry(this)
    private val saved = SavedStateRegistryController.create(this)
    override val lifecycle: Lifecycle get() = registry
    override val savedStateRegistry get() = saved.savedStateRegistry

    private var controller by mutableStateOf<MediaController?>(null)
    private var meta by mutableStateOf<MediaMetadata?>(null)
    private var playback by mutableStateOf<PlaybackState?>(null)
    private var expanded by mutableStateOf(false)
    private var view: View? = null
    private lateinit var wm: WindowManager
    private lateinit var ui: Context
    private lateinit var sessions: MediaSessionManager
    private lateinit var prefs: SharedPreferences

    private val callback = object : MediaController.Callback() {
        override fun onMetadataChanged(m: MediaMetadata?) { meta = m }
        override fun onPlaybackStateChanged(s: PlaybackState?) { playback = s }
        override fun onSessionDestroyed() = pick(emptyList())
    }
    private val onSessions = MediaSessionManager.OnActiveSessionsChangedListener { pick(it.orEmpty()) }
    private val onPrefs = SharedPreferences.OnSharedPreferenceChangeListener { _, _ ->
        view?.let { wm.updateViewLayout(it, params()) }
    }

    override fun onCreate() {
        super.onCreate()
        saved.performRestore(null)
        registry.currentState = Lifecycle.State.RESUMED
        val display = getSystemService(DisplayManager::class.java).getDisplay(0)
        ui = createDisplayContext(display).createWindowContext(WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, null)
        wm = ui.getSystemService(WindowManager::class.java)
        sessions = getSystemService(MediaSessionManager::class.java)
        prefs = getSharedPreferences("dotly", MODE_PRIVATE)
        prefs.registerOnSharedPreferenceChangeListener(onPrefs)
    }

    override fun onListenerConnected() {
        val me = ComponentName(this, IslandService::class.java)
        sessions.addOnActiveSessionsChangedListener(onSessions, me)
        pick(sessions.getActiveSessions(me))
    }

    private fun pick(list: List<MediaController>) {
        controller?.unregisterCallback(callback)
        controller = list.firstOrNull { it.playbackState?.state == PlaybackState.STATE_PLAYING } ?: list.firstOrNull()
        controller?.registerCallback(callback)
        meta = controller?.metadata
        playback = controller?.playbackState
        if (controller == null) hide() else show()
    }

    private fun params(): WindowManager.LayoutParams {
        val metrics = wm.maximumWindowMetrics
        val hole = metrics.windowInsets.displayCutout?.boundingRectTop?.takeIf { !it.isEmpty }
        return WindowManager.LayoutParams(
            -2, -2, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            fitInsetsTypes = 0
            x = (hole?.let { it.centerX() - metrics.bounds.width() / 2 } ?: 0) + prefs.getFloat("x", 0f).toInt()
            y = (hole?.top ?: 16) + prefs.getFloat("y", 0f).toInt()
        }
    }

    private fun show() {
        if (view != null || !Settings.canDrawOverlays(this)) return
        val v = ComposeView(ui)
        v.setViewTreeLifecycleOwner(this)
        v.setViewTreeSavedStateRegistryOwner(this)
        v.setContent {
            controller?.let { Island(it, meta, playback, expanded) { open -> expanded = open } }
        }
        v.setOnTouchListener { _, e -> if (e.action == MotionEvent.ACTION_OUTSIDE) expanded = false; false }
        wm.addView(v, params())
        view = v
    }

    private fun hide() { view?.let { wm.removeView(it) }; view = null; expanded = false }

    override fun onListenerDisconnected() { sessions.removeOnActiveSessionsChangedListener(onSessions); pick(emptyList()) }
    override fun onDestroy() {
        hide()
        prefs.unregisterOnSharedPreferenceChangeListener(onPrefs)
        registry.currentState = Lifecycle.State.DESTROYED
        super.onDestroy()
    }
}
