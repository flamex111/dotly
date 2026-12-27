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
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.animation.OvershootInterpolator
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
                    "airplane", "airplane", if (Settings.Global.getInt(contentResolver, Settings.Global.AIRPLANE_MODE_ON, 0) == 1)
                        "Flight mode on" else "Flight mode off", "", "", 0xFFFF9F0A, 45), alert = true)
                AudioManager.ACTION_HEADSET_PLUG -> if (i.getIntExtra("state", 0) == 1)
                    IslandBus.show(ActivityItem("audio", "headphones", "Headphones connected", "", "", 0xFFFFFFFF, 45), alert = true)
                "android.bluetooth.device.action.ACL_CONNECTED" -> IslandBus.show(ActivityItem(
                    "bluetooth", "headphones", "Bluetooth connected", "", "", 0xFF0A84FF, 45), alert = true)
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
        val ch = "dotly_min"; val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(ch, "Dotly island", NotificationManager.IMPORTANCE_MIN).apply{ setShowBadge(false) })
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE)
        return Notification.Builder(this, ch).setContentTitle("Dotly island running")
            .setContentText("Tap to open settings").setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentIntent(open).setOngoing(true).setOnlyAlertOnce(true)
            .setCategory(Notification.CATEGORY_SERVICE).setVisibility(Notification.VISIBILITY_SECRET).build()
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private inner class IslandLayout(ctx: Context) : LinearLayout(ctx) {
        private var downY = 0f
        override fun onInterceptTouchEvent(ev: MotionEvent): Boolean =
            IslandBus.mode != IslandMode.EXPANDED || super.onInterceptTouchEvent(ev)
        override fun onTouchEvent(ev: MotionEvent): Boolean {
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> { downY = ev.rawY }
                MotionEvent.ACTION_UP -> {
                    val dy = ev.rawY - downY
                    if (kotlin.math.abs(dy) > dp(36)) {
                        val cancel = MotionEvent.obtain(ev)
                        cancel.action = MotionEvent.ACTION_CANCEL
                        super.onTouchEvent(cancel)
                        cancel.recycle()
                        // swipe down expands, swipe up collapses; consume so click does not also fire
                        IslandBus.mode = if (dy > 0) IslandMode.EXPANDED else IslandMode.COMPACT
                        IslandBus.expandedByUser = dy > 0; vibrate(); lastSignature = ""; render()
                        return true
                    }
                }
            }
            return super.onTouchEvent(ev)
        }
        override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
            if (ev.action == MotionEvent.ACTION_OUTSIDE) {
                if (IslandBus.mode == IslandMode.EXPANDED) {
                    IslandBus.mode = IslandMode.COMPACT; IslandBus.expandedByUser = false
                    lastSignature = ""; render()
                }
                return true
            }
            return super.dispatchTouchEvent(ev)
        }
    }

    private fun addView() {
        val layout = IslandLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER
            setPadding(dp(14), dp(6), dp(14), dp(6))
            isClickable = true
            setOnClickListener {
                vibrate(); IslandBus.toggleExpanded(); render()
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
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT)
        if (Build.VERSION.SDK_INT >= 30) {
            params.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        }
        params.gravity = Gravity.TOP or Gravity.LEFT
        // Real cutout rects arrive on the overlay window itself; without this
        // the service only ever had the synthetic profile rect (misalignment).
        layout.setOnApplyWindowInsetsListener { _, insets ->
            val fresh = DeviceProfile.fromInsets(this, insets)
            if (fresh.source == "DisplayCutout API" && fresh != IslandBus.device) {
                IslandBus.device = fresh; lastSignature = ""; render()
            }
            insets
        }
        lp = params; root = layout
        val g0 = geometry(false, false, IslandBus.current)
        params.x = g0.x; params.y = g0.y; params.width = g0.w; params.height = g0.h
        try { wm?.addView(layout, params) } catch (e: Exception) { }
        layout.requestApplyInsets()
        render()
    }

    private fun vibrate() {
        try {
            val v = getSystemService(Vibrator::class.java)
            v?.vibrate(VibrationEffect.createOneShot(18, VibrationEffect.DEFAULT_AMPLITUDE))
        } catch (e: Exception) { }
    }

    private var lastClockSig = ""
    private fun tickClocks() {
        val clockSig = "${Clocks.timerRunning}|${Clocks.timerLeft()/1000}|${Clocks.swRunning}|${Clocks.swElapsed()/100}"
        if (clockSig == lastClockSig) return
        lastClockSig = clockSig
        if (Clocks.timerRunning) {
            if (Clocks.timerDone()) {
                Clocks.timerReset(); vibrate()
                IslandBus.show(ActivityItem("timer", "timer", "Timer done", "", "0:00", 0xFFFF9F0A, 95), alert = true)
            } else IslandBus.show(ActivityItem("timer", "timer", "Timer", "",
                Clocks.fmtH(Clocks.timerLeft()), 0xFFFF9F0A, 70,
                progress = if (Clocks.timerTotalMs > 0) 1f - Clocks.timerLeft().toFloat() / Clocks.timerTotalMs else null,
                actions = listOf("Pause" to { Clocks.timerStartPause() }, "Reset" to { Clocks.timerReset(); IslandBus.clear("timer") })))
        }
        if (Clocks.swRunning) IslandBus.show(ActivityItem("stopwatch", "stopwatch", "Stopwatch", "",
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
        val sig = listOf(a?.kind, a?.title, a?.subtitle, a?.value, a?.lyric, a?.nextLyric,
            expanded, alert, Music.now?.playing, a?.actions?.map { it.first },
            Prefs.offsetX, Prefs.offsetY, Prefs.widthScale, Prefs.heightDp, Prefs.radiusDp,
            Prefs.transparency, Prefs.theme, Prefs.bool("safeTouch")).joinToString("|")
        val geom = geometry(expanded, alert, a)
        if (sig == lastSignature && layout.visibility == View.VISIBLE) {
            updateLive(layout, a)
            if (animator?.isRunning != true) applyGeometry(layout, params, geom, animate = false)
            return
        }
        lastSignature = sig
        layout.visibility = View.VISIBLE
        layout.removeAllViews()
        layout.setPadding(dp(16), dp(if (!expanded) 4 else if (Prefs.bool("safeTouch")) 14 else 34), dp(16), dp(if (expanded) 14 else 4))
        // Island is ALWAYS opaque pure black with no border: the physical
        // camera is black, so any translucency/light theme/border breaks the
        // merge and the punch-hole shows as a separate dot. Theme = app only.
        val dark = true
        layout.background = GradientDrawable().apply {
            setColor(Color.BLACK)
            cornerRadius = dp(if (expanded) 32 else Prefs.radiusDp).toFloat()
        }
        val fg = Color.WHITE
        val dim = Color.argb(170, 255, 255, 255)
        layout.contentDescription = if (expanded) "Collapse Dotly" else "Expand Dotly"
        if (a == null && expanded) {
            layout.addView(text("Dotly", 18f, fg, true))
            layout.addView(text("No live activities", 14f, dim, false))
        } else if (a == null) {
            // Idle: just the black capsule merged with the camera, red dot only.
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            }
            // nothing drawn: idle island is just black around the camera
            if (Prefs.bool("safeTouch")) {
                layout.addView(android.widget.ImageView(this).apply {
                    setImageResource(R.drawable.dotly_mark)
                }, dp(58), dp(24))
            } else layout.addView(row)
        } else if (!expanded) {
            layout.addView(buildCompact(a, fg))
        } else {
            buildExpanded(layout, a, fg, dim)
        }
        applyGeometry(layout, params, geom, animate = true)
    }

    /** Progress/time refresh without rebuilding views (rebuilds ate touch presses). */
    private fun updateLive(layout: LinearLayout, a: ActivityItem?) {
        a?.progress?.let { p ->
            (layout.findViewWithTag<View>("progress") as? ProgressBar)?.progress = (p * 1000).toInt()
        }
        val n = Music.now
        if (n != null) (layout.findViewWithTag<View>("time") as? TextView)?.text =
            "${Clocks.fmt(n.positionMs)}  ·  -${Clocks.fmt((n.durationMs - n.positionMs).coerceAtLeast(0))}"
    }

    private fun buildExpanded(layout: LinearLayout, a: ActivityItem, fg: Int, dim: Int) {
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        a.art?.let { bmp ->
            row.addView(ImageView(this).apply {
                setImageBitmap(bmp); layoutParams = LinearLayout.LayoutParams(dp(52), dp(52)).apply { marginEnd = dp(12) }
            })
        } ?: row.addView(iconView(a.kind, a.accent.toInt(), 30).apply {
            (layoutParams as LinearLayout.LayoutParams).marginEnd = dp(12)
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
                tag = "progress"; max = 1000; progress = (p * 1000).toInt()
                layoutParams = LinearLayout.LayoutParams(dp(260), dp(6)).apply { topMargin = dp(10) }
            })
            if (a.kind == "music" || a.kind == "lyrics") {
                val n = Music.now
                if (n != null) layout.addView(text(
                    "${Clocks.fmt(n.positionMs)}  ·  -${Clocks.fmt((n.durationMs - n.positionMs).coerceAtLeast(0))}",
                    11f, dim, false).apply { tag = "time" })
            }
        }
        if (a.actions.isNotEmpty()) {
            val btns = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER
                setPadding(0, dp(8), 0, dp(2))
            }
            for ((label, action) in a.actions) {
                val callColor = when {
                    label.contains("answer", true) || label.contains("accept", true) ->
                        Color.rgb(52, 199, 89)
                    label.contains("decline", true) || label.contains("reject", true) ||
                        label.contains("hang", true) -> Color.rgb(255, 69, 58)
                    else -> Color.argb(40, 255, 255, 255)
                }
                btns.addView(TextView(this).apply {
                    val iconLabel = label in setOf("prev", "play", "pause", "next")
                    if (iconLabel) {
                        val d = androidx.core.content.ContextCompat.getDrawable(
                            this@IslandService, iconRes(label))?.mutate()
                        d?.setTint(Color.WHITE)
                        setCompoundDrawablesWithIntrinsicBounds(d, null, null, null)
                    } else text = label
                    textSize = 15f
                    setTextColor(Color.WHITE); gravity = Gravity.CENTER
                    typeface = Typeface.DEFAULT_BOLD
                    setPadding(dp(18), dp(10), dp(18), dp(10))
                    background = GradientDrawable().apply {
                        setColor(callColor); cornerRadius = dp(24).toFloat()
                    }
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.WRAP_CONTENT, dp(50)).apply { marginEnd = dp(8) }
                    isClickable = true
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

    private data class Geom(val x: Int, val y: Int, val w: Int, val h: Int)

    /**
     * Island rectangle anchored to the REAL camera cutout so the black shape
     * swallows the punch-hole: vertically centred on the cutout, extending
     * both sides of it (centre), right from it (left punch) or left from it
     * (right punch). Expanded keeps the camera inside its top edge.
     */
    private fun geometry(expanded: Boolean, alert: Boolean, a: ActivityItem?): Geom {
        val dev = IslandBus.device ?: DeviceProfile.fromInsets(this, null).also { IslandBus.device = it }
        val density = resources.displayMetrics.density
        val screenW = if (dev.widthPx > 0) dev.widthPx else resources.displayMetrics.widthPixels
        val cutW = if (dev.cutoutWidthPx > 0) dev.cutoutWidthPx else dp(30)
        val cutH = if (dev.cutoutHeightPx > 0) dev.cutoutHeightPx else dp(30)
        val cx = dev.cutoutCenterX; val cy = dev.cutoutCenterY
        val offX = (Prefs.offsetX * density).toInt(); val offY = (Prefs.offsetY * density).toInt()
        val safe = Prefs.bool("safeTouch")
        val top = maxOf(dev.statusBarPx, dev.cutoutRect?.bottom ?: 0) + dp(4)
        fun place(x: Int, y: Int, w: Int, h: Int): Geom {
            val left = x.coerceIn(0, maxOf(0, screenW - w))
            val upper = if (safe) maxOf(top, top + offY) else maxOf(0, y)
            return Geom(left, upper, w, h)
        }
        if (expanded) {
            val w = minOf((screenW * 0.94f).toInt(), dp(400))
            val h = dp(when {
                a == null -> 120
                a.kind == "call" -> 172
                (a.kind == "music" || a.kind == "lyrics") && a.lyric != null -> 252
                a.kind == "music" || a.kind == "lyrics" -> 208
                a.actions.isNotEmpty() -> 190
                else -> 158
            })
            val x = (cx - w / 2).coerceIn(dp(6), maxOf(dp(6), screenW - w - dp(6))) + offX
            val y = maxOf(dp(4), cy - dp(30)) + offY
            return place(x, y, w, h)
        }
        val idle = a == null
        val baseW = when {
            idle -> cutW + dp(44)
            alert -> dp(270)
            dev.cutout == CutoutKind.LEFT_PUNCH || dev.cutout == CutoutKind.RIGHT_PUNCH -> dp(238)
            else -> maxOf(dp(196), cutW + dp(158))
        }
        val w = (baseW * Prefs.widthScale / 100).coerceIn(dp(96), screenW - dp(12))
        val h = if (safe) dp(Prefs.heightDp.coerceIn(48, 52)) else maxOf(dp(Prefs.heightDp.coerceIn(30, 52)), cutH + dp(12))
        val x = when (dev.cutout) {
            CutoutKind.LEFT_PUNCH -> (cx - cutW / 2 - dp(12)).coerceAtLeast(dp(6))
            CutoutKind.RIGHT_PUNCH -> (cx + cutW / 2 + dp(12) - w).coerceAtMost(screenW - w - dp(6))
            else -> (cx - w / 2).coerceIn(dp(6), maxOf(dp(6), screenW - w - dp(6)))
        } + offX
        val y = maxOf(dp(2), cy - h / 2) + offY
        return place(x, y, w, h)
    }

    private fun iconRes(kind: String): Int = when (kind) {
        "music" -> R.drawable.ic_music; "lyrics" -> R.drawable.ic_lyrics
        "navigation" -> R.drawable.ic_navigation; "call" -> R.drawable.ic_call
        "timer" -> R.drawable.ic_timer; "stopwatch" -> R.drawable.ic_stopwatch
        "battery" -> R.drawable.ic_battery; "torch" -> R.drawable.ic_torch
        "dnd" -> R.drawable.ic_dnd; "hotspot" -> R.drawable.ic_hotspot
        "weather" -> R.drawable.ic_weather; "calendar" -> R.drawable.ic_calendar
        "alarm" -> R.drawable.ic_alarm; "download" -> R.drawable.ic_download
        "airplane" -> R.drawable.ic_airplane; "bluetooth", "audio" -> R.drawable.ic_headphones
        "play" -> R.drawable.ic_play; "pause" -> R.drawable.ic_pause
        "prev" -> R.drawable.ic_prev; "next" -> R.drawable.ic_next
        "waveform" -> R.drawable.ic_waveform
        else -> R.drawable.ic_bell
    }

    private fun iconView(kind: String, tint: Int, sizeDp: Int) = ImageView(this).apply {
        setImageResource(iconRes(kind)); setColorFilter(tint)
        layoutParams = LinearLayout.LayoutParams(dp(sizeDp), dp(sizeDp))
    }

    /** Compact content split AROUND the camera: left slot, camera gap, right slot. */
    private fun buildCompact(a: ActivityItem, fg: Int): LinearLayout {
        val dev = IslandBus.device
        val cutWdp = ((dev?.cutoutWidthPx ?: dp(30)) / resources.displayMetrics.density).toInt()
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.MATCH_PARENT)
        }
        fun gap(dpW: Int) = View(this).apply {
            layoutParams = LinearLayout.LayoutParams(dp(dpW), dp(1))
        }
        fun leftSlot(): View {
            val slot = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            }
            a.art?.let { bmp ->
                slot.addView(ImageView(this).apply {
                    setImageBitmap(bmp)
                    layoutParams = LinearLayout.LayoutParams(dp(24), dp(24))
                    clipToOutline = true
                    outlineProvider = object : android.view.ViewOutlineProvider() {
                        override fun getOutline(v: View, o: android.graphics.Outline) {
                            o.setRoundRect(0, 0, v.width, v.height, dp(7).toFloat())
                        }
                    }
                })
            } ?: slot.addView(iconView(a.kind, a.accent.toInt(), 19))
            if (a.kind !in setOf("music", "lyrics")) {
                slot.addView(text(" " + a.title.take(16), 13f, fg, true))
            }
            return slot
        }
        fun rightSlot(): View {
            if (a.kind == "music" || a.kind == "lyrics") {
                return iconView(if (Music.now?.playing == true) "waveform" else "pause",
                    a.accent.toInt(), 20)
            }
            val label = if (a.value.isNotBlank()) a.value else a.subtitle.take(14)
            return text(label, 13f, a.accent.toInt(), true)
        }
        when (dev?.cutout) {
            CutoutKind.LEFT_PUNCH -> {
                row.addView(gap(cutWdp + 14)); row.addView(leftSlot())
                row.addView(gap(10)); row.addView(rightSlot())
            }
            CutoutKind.RIGHT_PUNCH -> {
                row.addView(leftSlot()); row.addView(gap(10)); row.addView(rightSlot())
                row.addView(gap(cutWdp + 14))
            }
            else -> {
                row.addView(leftSlot())
                row.addView(View(this).apply {
                    layoutParams = LinearLayout.LayoutParams(0, dp(1), 1f)
                })
                // camera gap: nothing drawn where the punch-hole sits
                row.addView(gap(cutWdp + 16))
                row.addView(View(this).apply {
                    layoutParams = LinearLayout.LayoutParams(0, dp(1), 1f)
                })
                row.addView(rightSlot())
            }
        }
        return row
    }

    /** Morph x/y/width/height together — one shape, spring-ish overshoot. */
    private fun applyGeometry(layout: LinearLayout, params: WindowManager.LayoutParams,
                              g: Geom, animate: Boolean) {
        params.gravity = Gravity.TOP or Gravity.LEFT
        if (params.x == g.x && params.y == g.y && params.width == g.w && params.height == g.h) return
        animator?.cancel()
        val startX = params.x; val startY = params.y
        val startW = if (params.width > 0) params.width else g.w
        val startH = if (params.height > 0) params.height else g.h
        if (!animate || (startX == g.x && startY == g.y && startW == g.w && startH == g.h)) {
            params.x = g.x; params.y = g.y; params.width = g.w; params.height = g.h
            runCatching { wm?.updateViewLayout(layout, params) }; return
        }
        animator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = Prefs.animMs.toLong().coerceIn(160, 900)
            interpolator = OvershootInterpolator(0.85f)
            addUpdateListener {
                val t = (it.animatedValue as Float).coerceIn(0f, 1f)
                params.x = (startX + (g.x - startX) * t).toInt()
                params.y = (startY + (g.y - startY) * t).toInt()
                params.width = (startW + (g.w - startW) * t).toInt()
                params.height = (startH + (g.h - startH) * t).toInt()
                runCatching { wm?.updateViewLayout(layout, params) }
            }
            start()
        }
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
