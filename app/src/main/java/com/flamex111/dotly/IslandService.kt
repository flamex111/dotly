package com.flamex111.dotly

import android.animation.ValueAnimator
import android.app.*
import android.content.*
import android.content.res.Configuration
import android.graphics.PixelFormat
import android.media.AudioManager
import android.os.*
import android.provider.Settings
import android.view.*
import android.view.animation.PathInterpolator
import android.widget.FrameLayout
import androidx.compose.runtime.*
import androidx.compose.ui.platform.ComposeView
import androidx.lifecycle.*
import androidx.savedstate.*
import kotlin.math.abs
import kotlin.math.roundToInt

data class Anchor(val shape: IslandPolicy.Frame, val below: Boolean, val bar: Int, val density: Float, val satellite: Int=0, val banner: Boolean=false)

fun islandAnchor(d: DeviceInfo): Anchor {
    val dp = d.density
    val override = Prefs.str("anchor","Auto")
    val cx = when (override) {
        "Left" -> (d.widthPx * .09).toInt()
        "Right" -> (d.widthPx * .91).toInt()
        "Centre" -> d.widthPx / 2
        else -> d.cutoutCenterX
    }
    // On displays with no side cutout Android still puts the clock and indicators
    // in the corners. A manual side preview must clear those system windows.
    val sideWithoutLens = (override=="Left" && d.cutout!=CutoutKind.LEFT_PUNCH) ||
        (override=="Right" && d.cutout!=CutoutKind.RIGHT_PUNCH)
    val below = Prefs.bool("floating",false) || d.widthPx > d.heightPx || sideWithoutLens ||
        d.cutout==CutoutKind.NOTCH || (override=="Auto" && d.cutout==CutoutKind.NONE)
    val cw = if (override=="Auto" && d.cutoutWidthPx>0) d.cutoutWidthPx else (20*dp).toInt()
    val f = IslandPolicy.compact(d.widthPx,dp,d.statusBarPx,cx,d.cutoutCenterY,cw,
        d.cutoutHeightPx,(Prefs.offsetX*dp).roundToInt(),(Prefs.offsetY*dp).roundToInt(),
        Prefs.widthScale,Prefs.heightDp,below)
    return Anchor(f,below,maxOf(d.statusBarPx,d.cutoutRect?.bottom ?: 0),dp)
}

data class Pose(val left: Int, val width: Int, val height: Int, val finalWidth: Int,
                val maxHeight: Int, val open: Boolean, val progress: Float)

class IslandService : Service(), LifecycleOwner, SavedStateRegistryOwner {
    private val registry = LifecycleRegistry(this)
    private val saved = SavedStateRegistryController.create(this)
    override val lifecycle: Lifecycle get() = registry
    override val savedStateRegistry get() = saved.savedStateRegistry
    private val h = Handler(Looper.getMainLooper())
    private lateinit var windowCtx: Context
    private lateinit var wm: WindowManager
    private lateinit var host: FrameLayout
    private lateinit var lp: WindowManager.LayoutParams
    private var anchor by mutableStateOf<Anchor?>(null)
    private var pose by mutableStateOf<Pose?>(null)
    private var measured: Pair<String,Int>? = null
    private var deferredSize: Pair<String,Int>? = null
    private val resize = Runnable {
        val next=deferredSize
        if (next!=null && surfaceId==next.first && IslandBus.expanded && IslandBus.running) {
            measured=next
            render()
        }
    }
    private var surfaceId by mutableStateOf("")
    private var animation: ValueAnimator? = null
    private var target: List<Int>? = null
    private var nextPoll = 0L
    private var lastClockSig = ""
    private val draw = Runnable { if (IslandBus.running) render() }
    private val tick = object : Runnable {
        override fun run() {
            if (!Settings.canDrawOverlays(this@IslandService) || !Prefs.enabled) { stopSelf(); return }
            val now = SystemClock.elapsedRealtime()
            if (!IslandBus.locked && now >= nextPoll) {
                Music.poll(this@IslandService)
                nextPoll = now + 3000L
            }
            tickClocks()
            IslandBus.refresh()
            render()
            h.postDelayed(this, if (Clocks.swRunning || Clocks.timerRunning) 200L else 500L)
        }
    }
    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context,i: Intent) {
            when (i.action) {
                Intent.ACTION_SCREEN_OFF -> {
                    IslandBus.locked = true
                    IslandBus.collapse()
                    render()
                }
                Intent.ACTION_USER_PRESENT,Intent.ACTION_SCREEN_ON -> {
                    IslandBus.locked = getSystemService(KeyguardManager::class.java).isDeviceLocked
                    nextPoll = 0
                    render()
                }
                Intent.ACTION_POWER_CONNECTED,Intent.ACTION_POWER_DISCONNECTED,Intent.ACTION_BATTERY_LOW ->
                    IslandBus.show(Features.battery(c),true)
                Intent.ACTION_AIRPLANE_MODE_CHANGED -> IslandBus.show(ActivityItem("airplane","airplane",
                    if (i.getBooleanExtra("state",false)) "Flight mode on" else "Flight mode off"),true)
                AudioManager.RINGER_MODE_CHANGED_ACTION -> if (!isInitialStickyBroadcast) {
                    val mode = when (i.getIntExtra(AudioManager.EXTRA_RINGER_MODE,-1)) {
                        AudioManager.RINGER_MODE_SILENT -> "Silent"
                        AudioManager.RINGER_MODE_VIBRATE -> "Vibrate"
                        else -> "Ring"
                    }
                    IslandBus.show(ActivityItem("ringer","ringer",mode),true,2700)
                }
                AudioManager.ACTION_HEADSET_PLUG -> if (!isInitialStickyBroadcast && i.getIntExtra("state",0)==1)
                    IslandBus.show(ActivityItem("audio","headphones","Headphones connected"),true)
                "android.bluetooth.device.action.ACL_CONNECTED" ->
                    IslandBus.show(ActivityItem("bluetooth","bluetooth","Bluetooth connected"),true)
            }
        }
    }
    override fun onBind(i: Intent?): IBinder? = null
    override fun onCreate() {
        super.onCreate()
        Prefs.init(this)
        saved.performAttach()
        saved.performRestore(null)
        registry.currentState = Lifecycle.State.CREATED
        startForeground(1,notification())
        if (!Prefs.enabled || !Settings.canDrawOverlays(this)) { stopSelf(); return }
        val type = WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        windowCtx = if (Build.VERSION.SDK_INT >= 30) runCatching {
            val display = getSystemService(android.hardware.display.DisplayManager::class.java)
                .getDisplay(Display.DEFAULT_DISPLAY)
            createDisplayContext(display).createWindowContext(type,null)
        }.getOrDefault(this) else this
        wm = windowCtx.getSystemService(WindowManager::class.java)
        measureDisplay()
        IslandBus.locked = getSystemService(KeyguardManager::class.java).isDeviceLocked
        lp = WindowManager.LayoutParams(1,1,type,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
            WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,PixelFormat.TRANSLUCENT).apply {
            gravity = Gravity.TOP or Gravity.LEFT
            if (Build.VERSION.SDK_INT >= 30) {
                setFitInsetsTypes(0)
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            } else layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            title = "Dotly"
        }
        host = object : FrameLayout(windowCtx) {
            private var x0 = 0f
            private var y0 = 0f
            override fun dispatchTouchEvent(e: MotionEvent): Boolean {
                if (e.actionMasked == MotionEvent.ACTION_OUTSIDE) {
                    if (IslandBus.expanded) IslandBus.collapse()
                    return true
                }
                if (e.actionMasked == MotionEvent.ACTION_DOWN) { x0=e.rawX; y0=e.rawY }
                if (e.actionMasked == MotionEvent.ACTION_UP) {
                    val dy=e.rawY-y0
                    val dx=e.rawX-x0
                    if (!IslandBus.expanded && maxOf(abs(dx),abs(dy)) > dp(26)) {
                        cancelTap(e)
                        when {
                            abs(dx)>abs(dy) -> IslandBus.focus(IslandBus.items.getOrNull(1)?.id ?: IslandBus.current?.id)
                            dy>0 -> IslandBus.focus()
                            else -> IslandBus.current?.let { if (it.kind!="music") IslandBus.remove(it.id) }
                        }
                        return true
                    }
                }
                return super.dispatchTouchEvent(e)
            }
            private fun cancelTap(e: MotionEvent) {
                val cancel = MotionEvent.obtain(e)
                cancel.action = MotionEvent.ACTION_CANCEL
                super.dispatchTouchEvent(cancel)
                cancel.recycle()
            }
        }
        host.setViewTreeLifecycleOwner(this)
        host.setViewTreeSavedStateRegistryOwner(this)
        host.visibility = View.GONE
        host.addView(ComposeView(windowCtx).apply {
            setContent {
                DotlyTheme {
                    val id=surfaceId
                    val a=anchor
                    val frame=pose
                    if (a!=null && frame!=null) IslandSurface(a,frame) { height ->
                        if (frame.open && id==surfaceId && height>0 && measured!=(id to height)) {
                            // Wait for the queue/lyrics transition to settle. A stream of intermediate
                            // measurements would otherwise restart the window animation every frame.
                            deferredSize=id to height
                            h.removeCallbacks(resize)
                            h.postDelayed(resize,if (IslandBus.current?.kind=="music") 95L else 16L)
                        }
                    }
                }
            }
        })
        try { wm.addView(host,lp) } catch (e: RuntimeException) {
            IslandBus.error = "Could not attach island. Check Display over other apps."
            stopSelf()
            return
        }
        registry.currentState = Lifecycle.State.RESUMED
        Features.observeTorch(this,true)
        IslandBus.running = true
        IslandBus.layoutChanged = { h.removeCallbacks(draw); h.post(draw) }
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_POWER_CONNECTED); addAction(Intent.ACTION_POWER_DISCONNECTED)
            addAction(Intent.ACTION_BATTERY_LOW); addAction(Intent.ACTION_AIRPLANE_MODE_CHANGED)
            addAction(AudioManager.ACTION_HEADSET_PLUG); addAction(AudioManager.RINGER_MODE_CHANGED_ACTION)
            addAction(Intent.ACTION_USER_PRESENT); addAction(Intent.ACTION_SCREEN_OFF); addAction(Intent.ACTION_SCREEN_ON)
            addAction("android.bluetooth.device.action.ACL_CONNECTED")
        }
        androidx.core.content.ContextCompat.registerReceiver(this,receiver,filter,
            androidx.core.content.ContextCompat.RECEIVER_NOT_EXPORTED)
        DotlyNotificationListener.sync(this)
        h.post(tick)
    }
    override fun onStartCommand(i: Intent?, f: Int, id: Int) = START_STICKY
    private fun measureDisplay() {
        // Never read local cutout coordinates from the small moving overlay window.
        val d = DeviceProfile.fromInsets(windowCtx,null)
        val old = IslandBus.device
        if (old?.source != "DisplayCutout API" || d.source=="DisplayCutout API" ||
            d.widthPx!=old.widthPx || d.heightPx!=old.heightPx) IslandBus.device=d
    }
    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        if (::windowCtx.isInitialized) { measureDisplay(); IslandBus.notifyChanged() }
    }
    private fun notification(): Notification {
        val ch = "dotly_min"
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(ch,"Island service",NotificationManager.IMPORTANCE_MIN).apply { setShowBadge(false) })
        val open = PendingIntent.getActivity(this,0,Intent(this,MainActivity::class.java),PendingIntent.FLAG_IMMUTABLE)
        return Notification.Builder(this,ch).setContentTitle("Dotly").setContentText("Manage live activities")
            .setSmallIcon(R.drawable.ic_dotly).setContentIntent(open).setOngoing(true).setOnlyAlertOnce(true)
            .setCategory(Notification.CATEGORY_SERVICE).setVisibility(Notification.VISIBILITY_SECRET).build()
    }
    private fun dp(n: Int) = (n * windowCtx.resources.displayMetrics.density).roundToInt()
    private fun vibrate() {
        runCatching { getSystemService(Vibrator::class.java).vibrate(VibrationEffect.createOneShot(18,VibrationEffect.DEFAULT_AMPLITUDE)) }
    }
    private fun tickClocks() {
        val key = "${Clocks.timerRunning}|${Clocks.timerLeft()/1000}|${Clocks.swRunning}|${Clocks.swElapsed()/100}"
        if (key==lastClockSig) return
        lastClockSig = key
        if (Clocks.timerDone()) {
            Clocks.timerReset(); vibrate()
            IslandBus.show(ActivityItem("timer","timer","Time’s up",value="0:00",priority=90), true,6500)
        }
        Clocks.publish()
    }

    private fun render() {
        if (!IslandBus.running) return
        val d = IslandBus.device ?: return
        val item = IslandBus.current
        val inApp = IslandBus.foreground && !IslandBus.calibrating &&
            !(IslandBus.expanded && IslandBus.showUntil>0L) && SystemClock.elapsedRealtime() >= IslandBus.showUntil
        val hide = IslandBus.locked || !Prefs.enabled || inApp ||
            (item == null && !IslandBus.calibrating && !Prefs.bool("idle",false))
        if (hide) {
            if (IslandBus.expanded) IslandBus.collapse()
            animation?.cancel()
            target=null
            pose=null
            host.visibility=View.GONE
            return
        }
        var spec = islandAnchor(d)
        val f = spec.shape
        val expanded = IslandBus.expanded
        val banner = !expanded && !IslandBus.calibrating && item?.kind=="notification" &&
            Prefs.bool("banner") && !Prefs.bool("private",false)
        val wide = (d.widthPx-dp(24)).coerceIn(dp(100),dp(if (banner) 334 else 420))
        // Never move the primary pill to make space for a second activity.
        val extra=f.height+dp(4)
        val direction=if (expanded || banner || IslandBus.items.size<2) 0 else when {
            f.x+f.width+extra<=d.widthPx-dp(6) && f.x+f.width/2 < d.widthPx*.45 -> 1
            f.x-extra>=dp(6) -> -1
            f.x+f.width+extra<=d.widthPx-dp(6) -> 1
            else -> 0
        }
        spec=spec.copy(satellite=direction,banner=banner)
        val w = if (expanded || banner) wide else f.width+if (direction==0) 0 else extra
        val x = if (!expanded && !banner) (if (direction<0) f.x-extra else f.x) else (f.x+f.width/2-w/2).coerceIn(dp(12),maxOf(dp(12),d.widthPx-w-dp(12)))
        val y = f.y
        val inset=if(spec.below) 0 else (spec.bar-y).coerceAtLeast(0)
        val maxHeight=(d.heightPx-y-dp(48)).coerceAtLeast(dp(110))
        val id=listOf(item?.id,w,inset,IslandBus.lyricsOpen,IslandBus.items.size>1,Music.queue.isEmpty()).joinToString("/")
        val estimate=when (item?.kind) {
            "music" -> 182 + (if(IslandBus.lyricsOpen) 185 else if(Music.queue.isNotEmpty()) 66 else 0)
            else -> 135 + (if(item?.actions?.isNotEmpty()==true) 54 else 0)
        } + (if(IslandBus.items.size>1) 54 else 0)
        val height=when {
            expanded -> minOf(inset+(measured?.takeIf { it.first==id }?.second ?: dp(estimate)),maxHeight)
            banner -> inset+dp(65)
            else -> maxOf(f.height,dp(48),spec.bar+dp(22)-y)
        }
        val dest=listOf(x,y,w,height,if(expanded) 1 else if(banner) 2 else 0,f.height,f.gapStart,f.gapEnd,spec.bar,direction,if(spec.below) 1 else 0,maxHeight)
        surfaceId=id
        if(target==dest) return
        val prior=target
        val frame=pose
        val morph=frame!=null && prior!=null && prior[1]==y && (prior[4]!=dest[4] ||
            (expanded && prior[3]!=height) || direction!=prior[9])
        animation?.cancel()
        target=dest
        anchor=spec
        fun place(left: Int,width: Int,h: Int) {
            lp.x=left; lp.y=y; lp.width=width; lp.height=h
            runCatching { wm.updateViewLayout(host,lp) }.onFailure { IslandBus.error="Could not position island." }
        }
        val end=Pose(0,w,height,w,maxHeight,expanded,1f)
        host.visibility=View.VISIBLE
        if (!morph || !ValueAnimator.areAnimatorsEnabled()) {
            place(x,w,height)
            pose=end
            return
        }
        // Resize the Android window only at the endpoints. Animate the island inside
        // their union so artwork, lyrics and the seek bar never reflow mid-morph.
        val fromX=lp.x+frame.left
        val left=minOf(x,fromX)
        place(left,maxOf(x+w,fromX+frame.width)-left,maxOf(height,frame.height))
        animation=ValueAnimator.ofFloat(0f,1f).apply {
            duration=Prefs.animMs.toLong().coerceIn(180,460)
            interpolator=PathInterpolator(.19f,.8f,.22f,1f)
            addUpdateListener { value ->
                val t=value.animatedValue as Float
                fun mix(a:Int,b:Int)=(a+(b-a)*t).roundToInt()
                if(t>=1f) {
                    place(x,w,height)
                    pose=end
                } else pose=end.copy(left=mix(fromX,x)-left,width=mix(frame.width,w),
                    height=mix(frame.height,height),progress=if(prior?.get(4)==dest[4]) 1f else t)
            }
            start()
        }
    }
    override fun onDestroy() {
        Features.observeTorch(this,false)
        IslandBus.running=false
        IslandBus.layoutChanged=null
        h.removeCallbacksAndMessages(null)
        animation?.cancel()
        runCatching { unregisterReceiver(receiver) }
        if (::host.isInitialized) runCatching { wm.removeViewImmediate(host) }
        registry.currentState=Lifecycle.State.DESTROYED
        Music.stop()
        IslandBus.reset()
        super.onDestroy()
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
