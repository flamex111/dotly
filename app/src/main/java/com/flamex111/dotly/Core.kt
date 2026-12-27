package com.flamex111.dotly

import android.content.Context
import android.content.SharedPreferences
import android.graphics.Bitmap
import android.graphics.Rect
import android.os.Build
import android.os.SystemClock
import android.view.WindowInsets
import android.view.WindowManager
import kotlin.math.abs

enum class CutoutKind { LEFT_PUNCH, CENTER_PUNCH, RIGHT_PUNCH, NOTCH, NONE }

data class ActivityItem(
    val kind: String, val icon: String, val title: String, val subtitle: String = "",
    val value: String = "", val accent: Long = 0xFFFFFFFF, val priority: Int = 10,
    val lyric: String? = null, val nextLyric: String? = null, val pkg: String? = null,
    val art: Bitmap? = null, val progress: Float? = null, val actions: List<Pair<String, () -> Unit>> = emptyList(),
    val expiresAt: Long = 0L,
    val id: String = kind, val source: String = "", val detail: String = ""
)

object Prefs {
    private var sp: SharedPreferences? = null
    // Snapshot reads keep individual Compose slots current even when the parent is skipped.
    private val revision = androidx.compose.runtime.mutableIntStateOf(0)
    private val changes = SharedPreferences.OnSharedPreferenceChangeListener { _,_ -> revision.intValue++ }
    private fun read(): SharedPreferences? {
        revision.intValue
        return sp
    }
    fun init(c: Context) { if (sp == null) sp = c.applicationContext.getSharedPreferences("dotly", Context.MODE_PRIVATE).also { it.registerOnSharedPreferenceChangeListener(changes) } }
    fun bool(k: String, d: Boolean = true) = read()?.getBoolean(k, d) ?: d
    fun setBool(k: String, v: Boolean) { sp?.edit()?.putBoolean(k, v)?.apply() }
    fun int(k: String, d: Int) = read()?.getInt(k, d) ?: d
    fun setInt(k: String, v: Int) { sp?.edit()?.putInt(k, v)?.apply() }
    fun str(k: String, d: String) = read()?.getString(k, d) ?: d
    fun setStr(k: String, v: String) { sp?.edit()?.putString(k, v)?.apply() }
    fun blockedApps(): Set<String> {
        return read()?.all.orEmpty().filter { it.key.startsWith("app_") && it.value==false }
            .keys.map { it.removePrefix("app_") }.toSet()
    }
    val enabled get() = bool("enabled", true)
    val onboarded get() = bool("onboarded", false)
    val offsetX get() = int("cameraX", 0); val offsetY get() = int("cameraY", 0)
    // New camera calibration is independent of old floating-window offsets.
    val widthScale get() = int("cameraScale", 100)
    val heightDp get() = int("cameraHeight", 30)
    val radiusDp get() = int("radiusDp", 28); val animMs get() = int("animMs", 380)
    val transparency get() = int("transparency", 100)
    val theme get() = str("theme", "AMOLED Black"); val accent get() = int("accent", 0xFFB6FF39.toInt())
    fun feature(kind: String) = bool("feat_$kind", true)
}

data class DeviceInfo(
    val manufacturer: String, val model: String, val android: String, val sdk: Int,
    val widthPx: Int, val heightPx: Int, val density: Float, val statusBarPx: Int,
    val cutout: CutoutKind, val cutoutCenterX: Int, val cutoutTop: Int, val cutoutRect: Rect?,
    val profileName: String, val source: String,
    val cutoutCenterY: Int = 0, val cutoutWidthPx: Int = 0, val cutoutHeightPx: Int = 0
)

object DeviceProfile {
    // Nothing model codes seen in the wild; profile is only a fallback when
    // DisplayCutout gives nothing (the old build showed NONE on a Phone (2a)
    // because the window never opted into cutout layout, so insets had no rect).
    fun profileFor(model: String, device: String): Triple<String, CutoutKind, Float> {
        val m = (model + " " + device).uppercase()
        return when {
            m.contains("A063") || m.contains("PHONE (1)") || m.contains("PHONE 1") ->
                Triple("Nothing Phone (1)", CutoutKind.LEFT_PUNCH, 0.09f)
            m.contains("A065") || m.contains("PHONE (2)") -> Triple("Nothing Phone (2)", CutoutKind.CENTER_PUNCH, 0.5f)
            m.contains("A142") && m.contains("PLUS") -> Triple("Nothing Phone (2a) Plus", CutoutKind.CENTER_PUNCH, 0.5f)
            m.contains("A142") || m.contains("PHONE (2A)") -> Triple("Nothing Phone (2a)", CutoutKind.CENTER_PUNCH, 0.5f)
            m.contains("A059") && m.contains("PRO") -> Triple("Nothing Phone (3a) Pro", CutoutKind.CENTER_PUNCH, 0.5f)
            m.contains("A059") || m.contains("PHONE (3A)") -> Triple("Nothing Phone (3a)", CutoutKind.CENTER_PUNCH, 0.5f)
            m.contains("A024") || m.contains("PHONE (3)") -> Triple("Nothing Phone (3)", CutoutKind.CENTER_PUNCH, 0.5f)
            Build.MANUFACTURER.equals("Nothing", true) -> Triple("Nothing (future/unknown)", CutoutKind.CENTER_PUNCH, 0.5f)
            else -> Triple("${Build.MANUFACTURER} ${Build.MODEL}", CutoutKind.NONE, 0.5f)
        }
    }

    fun classify(rect: Rect?, screenWidth: Int): CutoutKind {
        if (rect == null || screenWidth <= 0 || rect.isEmpty) return CutoutKind.NONE
        val cx = rect.exactCenterX() / screenWidth
        return when {
            rect.width() > screenWidth * 0.25f -> CutoutKind.NOTCH
            cx < 0.35f -> CutoutKind.LEFT_PUNCH
            cx > 0.65f -> CutoutKind.RIGHT_PUNCH
            else -> CutoutKind.CENTER_PUNCH
        }
    }

    fun fromInsets(c: Context, insets: WindowInsets?): DeviceInfo {
        val dm = c.resources.displayMetrics
        // Real display size even from a Service context / before first layout.
        var widthPx = dm.widthPixels; var heightPx = dm.heightPixels
        var global = insets
        try {
            val wm = c.getSystemService(WindowManager::class.java)
            val bounds = if (Build.VERSION.SDK_INT >= 30) wm?.currentWindowMetrics?.let {
                global = it.windowInsets
                it.bounds
            } else null
            if (bounds != null && bounds.width() > 0) { widthPx = bounds.width(); heightPx = bounds.height() }
        } catch (e: Exception) { }
        val sbId = c.resources.getIdentifier("status_bar_height", "dimen", "android")
        val insetTop = if (Build.VERSION.SDK_INT >= 30)
            global?.getInsetsIgnoringVisibility(WindowInsets.Type.statusBars())?.top ?: 0 else global?.stableInsetTop ?: 0
        val statusBar = when {
            insetTop > 0 -> insetTop
            sbId > 0 -> c.resources.getDimensionPixelSize(sbId)
            else -> (24 * dm.density).toInt()
        }
        val rects = (global?.displayCutout ?: insets?.displayCutout)?.boundingRects?.filter { !it.isEmpty }.orEmpty()

        val realRect = rects.filter { it.top <= statusBar && it.height() <= statusBar * 2 }
            .map { Rect(it) }.reduceOrNull { a, b -> a.apply { union(b) } }
        val (profile, fallbackKind, fallbackFrac) = profileFor(Build.MODEL ?: "", Build.DEVICE ?: "")
        val detected = classify(realRect, widthPx)
        val kind: CutoutKind; val source: String; val rect: Rect?
        if (detected != CutoutKind.NONE && realRect != null) {
            kind = detected; rect = realRect; source = "DisplayCutout API"
        } else if (fallbackKind != CutoutKind.NONE && widthPx > 0 && heightPx > widthPx) {
            // Synthetic rect from the device profile so the island can still
            // merge around the camera; replaced the moment real insets arrive.
            kind = fallbackKind; source = "Device profile fallback"
            val size = (statusBar * 0.62f).toInt().coerceAtLeast((18 * dm.density).toInt())
            val cx = (widthPx * fallbackFrac).toInt()
            val top = ((statusBar - size) / 2).coerceAtLeast(0)
            rect = Rect(cx - size / 2, top, cx + size / 2, top + size)
        } else {
            kind = CutoutKind.NONE; rect = null; source = "No cutout reported"
        }
        return DeviceInfo(
            Build.MANUFACTURER ?: "?", Build.MODEL ?: "?", Build.VERSION.RELEASE ?: "?", Build.VERSION.SDK_INT,
            widthPx, heightPx, dm.density, statusBar, kind,
            rect?.centerX() ?: (widthPx / 2), rect?.top ?: 0, rect, profile, source,
            cutoutCenterY = rect?.centerY() ?: (statusBar / 2),
            cutoutWidthPx = rect?.width() ?: 0, cutoutHeightPx = rect?.height() ?: 0
        )
    }
}

/** Timer + stopwatch on monotonic time; survives the settings UI closing. */
object Clocks {
    var timerTotalMs = 5 * 60_000L; private var timerEndsAt = 0L; private var timerLeftMs = timerTotalMs
    var timerRunning = false; private set
    private var swStart = 0L; private var swAccum = 0L; var swRunning = false; private set
    val laps = androidx.compose.runtime.mutableStateListOf<Long>()
    val timerActive get() = timerRunning || timerLeftMs != timerTotalMs
    val swActive get() = swRunning || swAccum > 0
    fun toggle(timer: Boolean) {
        if (timer) timerStartPause() else swStartPause()
        publish()
    }
    fun publish() {
        if (timerActive) {
            val left = timerLeft()
            IslandBus.show(ActivityItem("timer","timer",if (timerRunning) "Timer" else "Timer paused",
                value=fmtH(left + 999),priority=if (timerRunning) 78 else 30,
                progress=1f-left.toFloat()/timerTotalMs.coerceAtLeast(1),
                actions=listOf((if (timerRunning) "Pause" else "Resume") to { toggle(true) },
                    "Reset" to { timerReset(); IslandBus.remove("timer") })),ttl=0)
        }
        if (swActive) {
            val elapsed = swElapsed()
            IslandBus.show(ActivityItem("stopwatch","stopwatch",if (swRunning) "Stopwatch" else "Stopwatch paused",
                subtitle=laps.lastOrNull()?.let { "Lap ${laps.size}   " + fmt(it,true) }.orEmpty(),
                value=fmt(elapsed,true),priority=if (swRunning) 70 else 29,
                actions=listOf((if (swRunning) "Pause" else "Resume") to { toggle(false) },
                    (if (swRunning) "Lap" else "Reset") to {
                        if (swRunning) { swLap(); publish() } else { swReset(); IslandBus.remove("stopwatch") }
                    })),ttl=0)
        }
    }
    fun timerLeft(): Long = if (timerRunning) (timerEndsAt - SystemClock.elapsedRealtime()).coerceAtLeast(0) else timerLeftMs
    fun timerStartPause() {
        if (timerRunning) { timerLeftMs = timerLeft(); timerRunning = false }
        else { if (timerLeftMs <= 0) timerLeftMs = timerTotalMs; timerEndsAt = SystemClock.elapsedRealtime() + timerLeftMs; timerRunning = true }
    }
    fun timerReset(totalMs: Long = timerTotalMs) { timerTotalMs = totalMs; timerLeftMs = totalMs; timerRunning = false }
    fun timerDone(): Boolean = timerRunning && timerLeft() <= 0
    fun swElapsed(): Long = swAccum + if (swRunning) SystemClock.elapsedRealtime() - swStart else 0
    fun swStartPause() { if (swRunning) { swAccum = swElapsed(); swRunning = false } else { swStart = SystemClock.elapsedRealtime(); swRunning = true } }
    fun swReset() { swAccum = 0; swRunning = false; laps.clear() }
    fun swLap() { laps.add(swElapsed()) }
    fun fmt(ms: Long, centis: Boolean = false): String {
        val s = ms / 1000; val base = "%d:%02d".format(s / 60, s % 60)
        return if (centis) base + ".%02d".format((ms % 1000) / 10) else base
    }
    fun fmtH(ms: Long): String { val s = ms / 1000; return if (s >= 3600) "%d:%02d:%02d".format(s / 3600, (s % 3600) / 60, s % 60) else fmt(ms) }
}

/** Prefer saturated album colours, retaining neutral artwork without a forced tint. */
fun dominantColor(bmp: Bitmap?): Int {
    val fallback=0xFF34343A.toInt()
    if (bmp==null || bmp.isRecycled) return fallback
    return runCatching {
        val sample=Bitmap.createScaledBitmap(bmp,12,12,true)
        val cpu=if (sample.config==Bitmap.Config.HARDWARE) sample.copy(Bitmap.Config.ARGB_8888,false) else sample
        val weights=FloatArray(13)
        val rgb=Array(13) { FloatArray(3) }
        val hsv=FloatArray(3)
        for (x in 0 until 12) for (y in 0 until 12) {
            val p=cpu.getPixel(x,y)
            if (android.graphics.Color.alpha(p)<128) continue
            android.graphics.Color.colorToHSV(p,hsv)
            if (hsv[2]<.12f || (hsv[2]>.94f && hsv[1]<.1f)) continue
            val group=if (hsv[1]<.14f) 12 else (hsv[0]/30).toInt().coerceIn(0,11)
            val w=.09f+hsv[1]*hsv[2]
            weights[group]+=w
            rgb[group][0]+=w*android.graphics.Color.red(p)
            rgb[group][1]+=w*android.graphics.Color.green(p)
            rgb[group][2]+=w*android.graphics.Color.blue(p)
        }
        val best=weights.indices.maxBy { weights[it] }
        val count=weights[best]
        if(count==0f) fallback else {
            val channels=rgb[best].map { (it/count).toInt().coerceIn(0,255) }
            android.graphics.Color.rgb(channels[0],channels[1],channels[2])
        }
    }.getOrDefault(fallback)
}
