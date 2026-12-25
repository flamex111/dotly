package com.flamex111.dotly

import android.animation.ValueAnimator
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import android.widget.Button
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import kotlinx.coroutines.*

/** Real system-wide overlay island: WindowManager + foreground service. */
class IslandService : Service() {
    private var wm: WindowManager? = null
    private var root: LinearLayout? = null
    private var lp: WindowManager.LayoutParams? = null
    private val h = Handler(Looper.getMainLooper())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var lastSignature = ""
    private var alertUntil = 0L
    private var animator: ValueAnimator? = null

    private val listener: () -> Unit = { h.post { render() } }
    private val tick = object : Runnable {
        override fun run() {
            Music.poll(this@IslandService)
            tickClocks()
            render()
            h.postDelayed(this, 400)
        }
    }
    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            when (i.action) {
                Intent.ACTION_POWER_CONNECTED -> IslandBus.show(Features.battery(c), alert = true)
                Intent.ACTION_POWER_DISCONNECTED -> IslandBus.show(Features.battery(c), alert = true)
                Intent.ACTION_BATTERY_LOW -> IslandBus.show(Features.battery(c), alert = true)
                Intent.ACTION_AIRPLANE_MODE_CHANGED -> IslandBus.show(ActivityItem(
                    "airplane", "✈️", if (Settings.Global.getInt(contentResolver, Settings.Global.AIRPLANE_MODE_ON, 0) == 1)
                        "Flight mode on" else "Flight mode off", "", "", 0xFFFF9F0A, 45), alert = true)
                AudioManager.ACTION_HEADSET_PLUG -> if (i.getIntExtra("state", 0) == 1)
                    IslandBus.show(ActivityItem("audio", "🎧", "Headphones connected", "", "", 0xFFFFFFFF, 45), alert = true)
                Intent.ACTION_HEADSET_PLUG -> {}
                "android.bluetooth.device.action.ACL_CONNECTED" -> IslandBus.show(ActivityItem(
                    "bluetooth", "🎧", "Bluetooth connected", "", "", 0xFF0A84FF, 45), alert = true)
                Intent.ACTION_USER_PRESENT -> render()
            }
        }
    }

    override fun onBind(i: Intent?): IBinder? = null
    override fun onCreate() {
        super.onCreate(); Prefs.init(this)
        startForeground(1, notification())
        wm = getSystemService(WindowManager::class.java)
        IslandBus.device = DeviceProfile.fromInsets(this, null)
        addView()
        IslandBus.listen(listener)
        registerReceiver(receiver, IntentFilter().apply {
            addAction(Intent.ACTION_POWER_CONNECTED); addAction(Intent.ACTION_POWER_DISCONNECTED)
            addAction(Intent.ACTION_BATTERY_LOW); addAction(Intent.ACTION_AIRPLANE_MODE_CHANGED)
            addAction(AudioManager.ACTION_HEADSET_PLUG); addAction(Intent.ACTION_USER_PRESENT)
            addAction("android.bluetooth.device.action.ACL_CONNECTED")
        })
        h.post(tick)
        // First paint: real battery, then music takes over if playing.
        IslandBus.show(Features.battery(this))
        scope.launch { Features.weather(this@IslandService)?.let { IslandBus.show(it) } }
        Features.nextCalendar(this)?.let { IslandBus.show(it) }
    }
    override fun onStartCommand(i: Intent?, f: Int, id: Int) = START_STICKY
    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        IslandBus.device = DeviceProfile.fromInsets(this, null)
        lastSignature = ""; render()
    }

    private fun notification(): Notification {
        val ch = "dotly"; val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(ch, "Dotly island", NotificationManager.IMPORTANCE_LOW))
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE)
        return Notification.Builder(this, ch).setContentTitle("Dotly island running")
            .setContentText("Tap to open settings").setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentIntent(open).setOngoing(true).build()
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun addView() {
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER
            setPadding(dp(14), dp(6), dp(14), dp(6))
            isClickable = true
            setOnClickListener {
                vibrate(); IslandBus.toggleExpanded()
            }
            setOnLongClickListener {
                // Long-press: collapse back to compact / clear transient activity.
                IslandBus.mode = IslandMode.COMPACT; IslandBus.expandedByUser = false; render(); true
            }
        }
        val type = WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT, type,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT)
        if (Build.VERSION.SDK_INT >= 30) {
            params.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        }
        params.gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
        lp = params; root = layout
        try { wm?.addView(layout, params) } catch (e: Exception) { }
        render()
    }

    private fun vibrate() {
        try {
            val v = getSystemService(Vibrator::class.java)
            v?.vibrate(VibrationEffect.createOneShot(18, VibrationEffect.DEFAULT_AMPLITUDE))
        } catch (e: Exception) { }
    }

    private fun tickClocks() {
        if (Clocks.timerRunning) {
            if (Clocks.timerDone()) {
                Clocks.timerReset(); vibrate()
                IslandBus.show(ActivityItem("timer", "⏳", "Timer done", "", "0:00", 0xFFFF9F0A, 95), alert = true)
            } else IslandBus.show(ActivityItem("timer", "⏳", "Timer", "",
                Clocks.fmtH(Clocks.timerLeft()), 0xFFFF9F0A, 70,
                progress = if (Clocks.timerTotalMs > 0) 1f - Clocks.timerLeft().toFloat() / Clocks.timerTotalMs else null,
                actions = listOf("Pause" to { Clocks.timerStartPause() }, "Reset" to { Clocks.timerReset(); IslandBus.clear("timer") })))
        }
        if (Clocks.swRunning) IslandBus.show(ActivityItem("stopwatch", "⏱️", "Stopwatch", "",
            Clocks.fmt(Clocks.swElapsed(), true), 0xFF64D2FF, 60,
            actions = listOf("Lap" to { Clocks.swLap() }, "Pause" to { Clocks.swStartPause() })))
    }

    private fun render() {
        val layout = root ?: return; val params = lp ?: return
        if (!Prefs.enabled) { layout.visibility = View.GONE; return }
        val a = IslandBus.current
        val expanded = IslandBus.mode == IslandMode.EXPANDED
        val alert = IslandBus.mode == IslandMode.ALERT
        if (alert && alertUntil == 0L) alertUntil = System.currentTimeMillis() + 3500
        if (alert && System.currentTimeMillis() > alertUntil) {
            IslandBus.mode = IslandMode.COMPACT; alertUntil = 0
        }
        val sig = listOf(a?.kind, a?.title, a?.subtitle, a?.value, a?.lyric, expanded, alert,
            Prefs.offsetX, Prefs.offsetY, Prefs.widthScale, Prefs.theme).joinToString("|")
        position(params, expanded)
        if (sig == lastSignature) { runCatching { wm?.updateViewLayout(layout, params) }; return }
        lastSignature = sig
        layout.visibility = View.VISIBLE
        layout.removeAllViews()
        val dark = Prefs.theme != "Light"
        val bgColor = when (Prefs.theme) {
            "AMOLED Black" -> Color.BLACK
            "Dark Grey" -> Color.rgb(28, 28, 30)
            "Light" -> Color.WHITE
            else -> Color.BLACK
        }
        val alpha = (Prefs.transparency.coerceIn(40, 100) * 255 / 100)
        layout.background = GradientDrawable().apply {
            setColor(Color.argb(alpha, Color.red(bgColor), Color.green(bgColor), Color.blue(bgColor)))
            cornerRadius = dp(if (expanded) 32 else Prefs.radiusDp).toFloat()
            setStroke(dp(1), if (dark) Color.argb(60, 255, 255, 255) else Color.argb(40, 0, 0, 0))
        }
        val fg = if (dark) Color.WHITE else Color.BLACK
        val dim = if (dark) Color.argb(170, 255, 255, 255) else Color.argb(160, 0, 0, 0)
        if (a == null) {
            layout.addView(text("●  Dotly", 13f, fg, true))
        } else if (!expanded) {
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
            a.art?.let { bmp ->
                row.addView(ImageView(this).apply {
                    setImageBitmap(bmp); layoutParams = LinearLayout.LayoutParams(dp(22), dp(22))
                        .apply { marginEnd = dp(8) }
                })
            } ?: row.addView(text(a.icon, 14f, a.accent.toInt(), false).apply {
                (layoutParams as? LinearLayout.LayoutParams)?.marginEnd = dp(8)
            })
            val label = when (a.kind) {
                "music", "lyrics" -> a.lyric?.takeIf { it.isNotBlank() } ?: a.title
                else -> a.title
            }
            row.addView(text(label.take(30), 13f, fg, true))
            if (a.kind == "music" && Music.now?.playing == true) row.addView(text("  ▂▄▆▄", 11f, a.accent.toInt(), false))
            if (a.value.isNotBlank()) row.addView(text("  " + a.value, 13f, a.accent.toInt(), true))
            layout.addView(row)
        } else {
            buildExpanded(layout, a, fg, dim)
        }
        animateSize(layout, params, expanded)
        runCatching { wm?.updateViewLayout(layout, params) }
    }

    private fun buildExpanded(layout: LinearLayout, a: ActivityItem, fg: Int, dim: Int) {
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        a.art?.let { bmp ->
            row.addView(ImageView(this).apply {
                setImageBitmap(bmp); layoutParams = LinearLayout.LayoutParams(dp(52), dp(52)).apply { marginEnd = dp(12) }
            })
        } ?: row.addView(text(a.icon, 26f, a.accent.toInt(), false).apply {
            (layoutParams as? LinearLayout.LayoutParams)?.marginEnd = dp(12)
        })
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        col.addView(text(a.title, 16f, fg, true))
        if (a.subtitle.isNotBlank()) col.addView(text(a.subtitle, 13f, dim, false))
        if (a.value.isNotBlank() && a.kind !in setOf("music", "lyrics"))
            col.addView(text(a.value, 15f, a.accent.toInt(), true))
        row.addView(col)
        layout.addView(row)
        // Lyrics inside the island: current bright, next dim (Wavr style).
        if ((a.kind == "music" || a.kind == "lyrics") && a.lyric != null) {
            layout.addView(text(a.lyric, 17f, Color.WHITE, true).apply { setPadding(0, dp(10), 0, 0) })
            a.nextLyric?.let { layout.addView(text(it, 14f, Color.argb(120, 255, 255, 255), false)) }
            Music.lyrics?.provider?.let { layout.addView(text("Lyrics: $it", 10f, dim, false)) }
        }
        a.progress?.let { p ->
            layout.addView(ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
                max = 1000; progress = (p * 1000).toInt()
                layoutParams = LinearLayout.LayoutParams(dp(260), dp(6)).apply { topMargin = dp(10) }
            })
            if (a.kind == "music" || a.kind == "lyrics") {
                val n = Music.now
                if (n != null) layout.addView(text(
                    "${Clocks.fmt(n.positionMs)}  ·  -${Clocks.fmt((n.durationMs - n.positionMs).coerceAtLeast(0))}",
                    11f, dim, false))
            }
        }
        if (a.actions.isNotEmpty()) {
            val btns = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER
                setPadding(0, dp(8), 0, dp(2))
            }
            for ((label, action) in a.actions) {
                btns.addView(Button(this).apply {
                    text = label; textSize = 15f; setTextColor(fg); isAllCaps = false
                    background = GradientDrawable().apply {
                        setColor(Color.argb(36, 255, 255, 255)); cornerRadius = dp(20).toFloat()
                    }
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.WRAP_CONTENT, dp(40)).apply { marginEnd = dp(8) }
                    setOnClickListener { vibrate(); action(); lastSignature = ""; render() }
                })
            }
            layout.addView(btns)
        }
    }

    private fun text(s: String, size: Float, color: Int, bold: Boolean) = TextView(this).apply {
        text = s; textSize = size; setTextColor(color)
        typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
        maxLines = 2; ellipsize = android.text.TextUtils.TruncateAt.END
    }

    private fun position(params: WindowManager.LayoutParams, expanded: Boolean) {
        val dev = IslandBus.device ?: DeviceProfile.fromInsets(this, null).also { IslandBus.device = it }
        val density = resources.displayMetrics.density
        params.y = (dev.statusBarPx * 0.12f).toInt() + (Prefs.offsetY * density).toInt()
        params.x = (Prefs.offsetX * density).toInt()
        params.gravity = Gravity.TOP or when (dev.cutout) {
            CutoutKind.LEFT_PUNCH -> if (expanded) Gravity.CENTER_HORIZONTAL else Gravity.START
            CutoutKind.RIGHT_PUNCH -> if (expanded) Gravity.CENTER_HORIZONTAL else Gravity.END
            else -> Gravity.CENTER_HORIZONTAL
        }
        if (!expanded && dev.cutout == CutoutKind.LEFT_PUNCH) params.x += dev.cutoutCenterX
        if (!expanded && dev.cutout == CutoutKind.RIGHT_PUNCH)
            params.x -= (dev.widthPx - dev.cutoutCenterX)
    }

    private fun animateSize(layout: LinearLayout, params: WindowManager.LayoutParams, expanded: Boolean) {
        val targetW = dp(if (expanded) 320 else (170 * Prefs.widthScale / 100).coerceIn(120, 300))
        val targetH = if (expanded) WindowManager.LayoutParams.WRAP_CONTENT else dp(Prefs.heightDp.coerceIn(30, 52))
        val startW = if (params.width > 0) params.width else targetW
        animator?.cancel()
        if (startW == targetW) { params.width = targetW; params.height = targetH; return }
        animator = ValueAnimator.ofInt(startW, targetW).apply {
            duration = Prefs.animMs.toLong().coerceIn(120, 900)
            interpolator = DecelerateInterpolator()
            addUpdateListener {
                params.width = it.animatedValue as Int; params.height = targetH
                runCatching { wm?.updateViewLayout(layout, params) }
            }
            start()
        }
        params.height = targetH
    }

    override fun onDestroy() {
        h.removeCallbacks(tick); IslandBus.unlisten(listener)
        runCatching { unregisterReceiver(receiver) }
        root?.let { runCatching { wm?.removeView(it) } }
        scope.cancel(); super.onDestroy()
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        Prefs.init(c)
        if (i.action == Intent.ACTION_BOOT_COMPLETED && Prefs.enabled && Prefs.bool("startOnBoot", true)
            && Settings.canDrawOverlays(c)) {
            runCatching { c.startForegroundService(Intent(c, IslandService::class.java)) }
        }
    }
}
