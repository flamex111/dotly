package com.flamex111.dotly

import android.Manifest
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

val Bg = Color(0xFF000000); val Card = Color(0xFF141416); val Line = Color(0xFF2A2A2E)
val Dim = Color(0xFF9A9AA3); val Red = Color(0xFFFF3B30)

class MainActivity : ComponentActivity() {
    override fun onCreate(b: Bundle?) {
        super.onCreate(b); Prefs.init(this)
        // THE NONE fix: opt the window into the cutout area BEFORE insets arrive,
        // then read DisplayCutout. The old build never did this, so boundingRects
        // was empty and the camera showed NONE on the Phone (2a).
        if (Build.VERSION.SDK_INT >= 30) {
            window.attributes = window.attributes.apply {
                layoutInDisplayCutoutMode =
                    android.view.WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            }
        } else if (Build.VERSION.SDK_INT >= 28) {
            window.attributes = window.attributes.apply {
                layoutInDisplayCutoutMode =
                    android.view.WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
        WindowCompat.setDecorFitsSystemWindows(window, false)
        // Synchronous first detection (profile fallback if insets not ready):
        // the Device card must never sit on Detecting / 0x0.
        if (IslandBus.device == null) IslandBus.device = DeviceProfile.fromInsets(this, null)
        window.decorView.setOnApplyWindowInsetsListener { v, insets ->
            IslandBus.device = DeviceProfile.fromInsets(this, insets)
            IslandBus.notifyChanged()
            v.onApplyWindowInsets(insets)
        }
        window.decorView.post {
            window.decorView.requestApplyInsets()
            window.decorView.rootWindowInsets?.let { IslandBus.device = DeviceProfile.fromInsets(this, it) }
            if (IslandBus.device == null) IslandBus.device = DeviceProfile.fromInsets(this, null)
        }
        setContent { DotlyApp() }
    }
}

@Composable
fun DotlyApp() {
    MaterialTheme(colorScheme = darkColorScheme(
        background = Bg, surface = Card, primary = Color.White, onBackground = Color.White,
        onSurface = Color.White, outline = Line)) {
        Surface(Modifier.fillMaxSize(), color = Bg) {
            var onboarded by remember { mutableStateOf(Prefs.onboarded) }
            if (!onboarded) Onboarding { Prefs.setBool("onboarded", true); onboarded = true }
            else Home()
        }
    }
}

@Composable
fun Onboarding(done: () -> Unit) {
    val ctx = LocalContext.current
    val pages = listOf(
        "Dotly" to "Every camera. One island.\nA Dynamic Island built for Nothing phones — music, lyrics, calls, navigation and live activities around your camera.",
        "Camera first" to "Dotly reads your real camera cutout (left, centre or right punch) and shapes the island around it. Manual X/Y calibration is in Settings if you ever need it.",
        "Two permissions" to "Display over other apps draws the island. Notification access reads music, navigation and calls. Nothing leaves your phone except lyrics/weather lookups.",
        "Lyrics, karaoke style" to "Word-by-word synced lyrics from lrc.red (the same source as Wavr), with LRCLIB fallback. Tap a line to seek."
    )
    var page by remember { mutableIntStateOf(0) }
    Column(Modifier.fillMaxSize().padding(28.dp), verticalArrangement = Arrangement.SpaceBetween) {
        Column {
            Spacer(Modifier.height(60.dp))
            Box(Modifier.size(width = 120.dp, height = 36.dp).clip(RoundedCornerShape(50))
                .background(Color.White), contentAlignment = Alignment.Center) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(10.dp).clip(CircleShape).background(Red))
                    Spacer(Modifier.width(8.dp))
                    Text("Dotly", color = Color.Black, fontWeight = FontWeight.Bold)
                }
            }
            Spacer(Modifier.height(36.dp))
            Text(pages[page].first, fontSize = 40.sp, fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.SansSerif)
            Spacer(Modifier.height(14.dp))
            Text(pages[page].second, color = Dim, fontSize = 17.sp, lineHeight = 25.sp)
        }
        Column {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                pages.indices.forEach { i ->
                    Box(Modifier.size(width = if (i == page) 22.dp else 7.dp, height = 7.dp)
                        .clip(RoundedCornerShape(50)).background(if (i == page) Red else Line))
                }
            }
            Spacer(Modifier.height(18.dp))
            Button(onClick = { if (page < pages.lastIndex) page++ else done() },
                Modifier.fillMaxWidth().height(56.dp), shape = RoundedCornerShape(50),
                colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black)) {
                Text(if (page < pages.lastIndex) "Continue" else "Start", fontWeight = FontWeight.Bold)
            }
            if (page == 2) {
                Spacer(Modifier.height(10.dp))
                OutlinedButton(onClick = { openOverlaySettings(ctx) }, Modifier.fillMaxWidth().height(50.dp),
                    shape = RoundedCornerShape(50)) { Text("Grant overlay permission", color = Color.White) }
                Spacer(Modifier.height(8.dp))
                OutlinedButton(onClick = {
                    ctx.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                }, Modifier.fillMaxWidth().height(50.dp),
                    shape = RoundedCornerShape(50)) { Text("Grant notification access", color = Color.White) }
            }
        }
    }
}

fun openOverlaySettings(ctx: Context) {
    ctx.startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + ctx.packageName)))
}
fun notificationAccessGranted(ctx: Context): Boolean {
    val flat = Settings.Secure.getString(ctx.contentResolver, "enabled_notification_listeners") ?: return false
    return flat.contains(ctx.packageName)
}

@Composable
fun Home() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var tab by remember { mutableStateOf("Home") }
    var refresh by remember { mutableIntStateOf(0) }
    var dev by remember { mutableStateOf(IslandBus.device) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(700); refresh++; Music.poll(ctx)
            val fresh = IslandBus.device
            if (fresh != null && fresh != dev) dev = fresh
        }
    }
    val tick = refresh // read it: recompose on every poll
    Column(Modifier.fillMaxSize()) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp).padding(top = 48.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Image(painterResource(R.drawable.dotly_mark), null,
                    Modifier.size(68.dp, 32.dp).clip(CircleShape).background(Color.Black).padding(4.dp))
                Spacer(Modifier.width(10.dp))
                Text("Dotly", fontSize = 34.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.weight(1f))
                Text("TEST BUILD", color = Dim, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }
            Text("Every camera. One island.", color = Dim, fontSize = 15.sp)
            when (tab) {
                "Home" -> {
                    IslandPreview()
                    SectionCard("Island") {
                        ToggleRow("Dynamic Island", Prefs.enabled) { v ->
                            Prefs.setBool("enabled", v); refresh++
                            if (v) startIsland(ctx) else ctx.stopService(Intent(ctx, IslandService::class.java))
                        }
                        ToggleRow("Keep island below status bar", Prefs.bool("safeTouch")) { v ->
                            Prefs.setBool("safeTouch", v)
                            IslandBus.notifyChanged()
                            refresh++
                        }
                        Text("Keep this on if taps near the camera open the notification shade or do nothing.", color = Dim, fontSize = 13.sp)
                        PermRow("Display over other apps", Settings.canDrawOverlays(ctx)) { openOverlaySettings(ctx) }
                        PermRow("Notification access (music, navigation, calls)", notificationAccessGranted(ctx)) {
                            ctx.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                        }
                        Button(onClick = { startIsland(ctx); refresh++ }, Modifier.fillMaxWidth().height(52.dp),
                            shape = RoundedCornerShape(50),
                            colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black)) {
                            Text("Start island", fontWeight = FontWeight.Bold)
                        }
                        OutlinedButton(onClick = {
                            Prefs.setBool("enabled", false)
                            ctx.stopService(Intent(ctx, IslandService::class.java)); refresh++
                        }, Modifier.fillMaxWidth().height(48.dp), shape = RoundedCornerShape(50)) {
                            Text("Stop island", color = Color.White)
                        }
                    }
                    SectionCard("Device") {
                        // Live read every recompose + synchronous fallback:
                        // never stuck on Detecting / 0x0.
                        val d = IslandBus.device ?: dev ?: DeviceProfile.fromInsets(ctx, null)
                        run {
                            InfoRow("Profile", d.profileName)
                            InfoRow("Model", "${d.manufacturer} ${d.model}")
                            InfoRow("Android", "${d.android} (SDK ${d.sdk})")
                            InfoRow("Display", "${d.widthPx} × ${d.heightPx} · ${d.density}x")
                            InfoRow("Camera", "${d.cutout} · centre ${d.cutoutCenterX},${d.cutoutCenterY}px")
                            InfoRow("Cutout size", "${d.cutoutWidthPx} × ${d.cutoutHeightPx}px")
                            InfoRow("Detected via", d.source)
                            InfoRow("Status bar", "${d.statusBarPx}px")
                        }
                    }
                    MusicCard()
                    SectionCard("Live activities") {
                        ActivityButtons(ctx, scope) { refresh++ }
                    }
                }
                "Lyrics" -> LyricsScreen()
                "Settings" -> SettingsScreen { refresh++ }
            }
            Text("Lyrics by lrc.red · Weather by Open-Meteo", color = Dim, fontSize = 11.sp)
        }
        Row(Modifier.fillMaxWidth().background(Color(0xFF0C0C0E)).padding(10.dp),
            horizontalArrangement = Arrangement.SpaceEvenly) {
            listOf("Home", "Lyrics", "Settings").forEach { t ->
                val selected = tab == t
                Box(Modifier.clip(RoundedCornerShape(50))
                    .background(if (selected) Color.White else Color.Transparent)
                    .clickable { tab = t }.padding(horizontal = 22.dp, vertical = 10.dp)) {
                    Text(t, color = if (selected) Color.Black else Dim, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

fun startIsland(ctx: Context) {
    if (!Settings.canDrawOverlays(ctx)) { openOverlaySettings(ctx); return }
    Prefs.setBool("enabled", true)
    ctx.startForegroundService(Intent(ctx, IslandService::class.java))
}

@Composable
fun IslandPreview() {
    var open by remember { mutableStateOf(false) }
    val a = IslandBus.current
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(Card)
        .clickable { open = !open }.padding(22.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.clip(RoundedCornerShape(50)).background(Color.Black)
            .padding(horizontal = 18.dp, vertical = 10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(painterResource(when (a?.kind) {
                    "music" -> R.drawable.ic_music; "lyrics" -> R.drawable.ic_lyrics
                    "navigation" -> R.drawable.ic_navigation; "call" -> R.drawable.ic_call
                    "timer" -> R.drawable.ic_timer; "stopwatch" -> R.drawable.ic_stopwatch
                    "battery" -> R.drawable.ic_battery; "torch" -> R.drawable.ic_torch
                    "weather" -> R.drawable.ic_weather; "calendar" -> R.drawable.ic_calendar
                    else -> R.drawable.ic_waveform
                }), contentDescription = null,
                    tint = Color(a?.accent ?: 0xFFFF3B30), modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text((a?.lyric ?: a?.title ?: "Dotly").take(28), color = Color.White,
                    fontWeight = FontWeight.Bold, fontSize = 14.sp)
                if (!a?.value.isNullOrBlank()) {
                    Spacer(Modifier.width(8.dp))
                    Text(a!!.value, color = Color(a.accent), fontWeight = FontWeight.Bold, fontSize = 14.sp)
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        if (open) {
            Text(a?.title ?: "No live activities", fontWeight = FontWeight.Bold)
            if (!a?.subtitle.isNullOrBlank()) Text(a!!.subtitle, color = Dim)
        }
        Text(if (open) "Tap to collapse preview" else "Tap to expand preview", color = Dim, fontSize = 13.sp)
    }
}

@Composable fun SectionCard(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Card).padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(title.uppercase(), color = Dim, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
        content()
    }
}
@Composable fun InfoRow(k: String, v: String) {
    Row(Modifier.fillMaxWidth()) {
        Text(k, color = Dim, fontSize = 14.sp); Spacer(Modifier.weight(1f))
        Text(v, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
    }
}
@Composable fun ToggleRow(label: String, value: Boolean, onChange: (Boolean) -> Unit) {
    var v by remember(label, value) { mutableStateOf(value) }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), fontSize = 15.sp)
        Switch(checked = v, onCheckedChange = { v = it; onChange(it) },
            colors = SwitchDefaults.colors(checkedThumbColor = Color.Black, checkedTrackColor = Color.White,
                uncheckedThumbColor = Dim, uncheckedTrackColor = Line))
    }
}
@Composable fun PermRow(label: String, granted: Boolean, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable { onClick() }, verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(9.dp).clip(CircleShape).background(if (granted) Color(0xFF34C759) else Red))
        Spacer(Modifier.width(10.dp))
        Text(label, Modifier.weight(1f), fontSize = 14.sp)
        Text(if (granted) "On" else "Grant ›", color = Dim, fontSize = 13.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
fun MusicCard() {
    val n = Music.now
    SectionCard("Now playing") {
        if (n == null) {
            Text("Play a song in Spotify, YouTube Music, Wavr or any player — it appears here and in the island.",
                color = Dim, fontSize = 14.sp, lineHeight = 20.sp)
        } else {
            Row(verticalAlignment = Alignment.CenterVertically) {
                n.art?.let { bmp: Bitmap ->
                    Image(bmp.asImageBitmap(), null, Modifier.size(56.dp).clip(RoundedCornerShape(14.dp)))
                    Spacer(Modifier.width(14.dp))
                }
                Column(Modifier.weight(1f)) {
                    Text(n.title, fontWeight = FontWeight.Bold, fontSize = 17.sp, maxLines = 1)
                    Text(n.artist, color = Dim, fontSize = 14.sp, maxLines = 1)
                    Text("${Clocks.fmt(n.positionMs)} / ${Clocks.fmt(n.durationMs)} · ${n.pkg.substringAfterLast('.')}",
                        color = Dim, fontSize = 12.sp)
                }
            }
            if (n.durationMs > 0) LinearProgressIndicator(
                progress = { (n.positionMs.toFloat() / n.durationMs).coerceIn(0f, 1f) },
                Modifier.fillMaxWidth(), color = Color.White, trackColor = Line)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically) {
                Icon(painterResource(R.drawable.ic_prev), "Previous", tint = Color.White,
                    modifier = Modifier.size(30.dp).clickable { Music.prev() }.padding(4.dp))
                Icon(painterResource(if (n.playing) R.drawable.ic_pause else R.drawable.ic_play),
                    if (n.playing) "Pause" else "Play", tint = Color.White,
                    modifier = Modifier.size(38.dp).clickable { Music.toggle() }.padding(4.dp))
                Icon(painterResource(R.drawable.ic_next), "Next", tint = Color.White,
                    modifier = Modifier.size(30.dp).clickable { Music.next() }.padding(4.dp))
            }
            val lyr = Music.lyrics
            Text(when {
                Music.lyricsLoading -> "Finding lyrics on lrc.red…"
                lyr == null -> "No lyrics found for this track."
                lyr.synced -> "Lyrics: ${lyr.provider} · ${lyr.lines.size} lines" +
                    if (lyr.lines.any { it.wordSynced }) " · word-synced" else " · line-synced"
                else -> "Plain lyrics from ${lyr.provider} (not synced)"
            }, color = Dim, fontSize = 12.sp)
        }
    }
}

@Composable
fun ActivityButtons(ctx: Context, scope: kotlinx.coroutines.CoroutineScope, changed: () -> Unit) {
    var status by remember { mutableStateOf("") }
    fun show(item: ActivityItem) { startIsland(ctx); IslandBus.show(item, true) }
    val buttons: List<Pair<String, () -> Unit>> = listOf(
        "Battery" to { show(Features.battery(ctx)) },
        "Torch" to { show(Features.torch(ctx)) },
        "DND" to { show(Features.dnd(ctx)) },
        "Hotspot" to { show(Features.hotspot(ctx)) },
        "Calendar" to {
            val item = Features.nextCalendar(ctx)
            if (item != null) show(item)
            else status = "Calendar permission/event nahi mila — Settings me permission do."
        },
        "Weather" to {
            scope.launch {
                val item = withContext(Dispatchers.IO) { Features.weather(ctx) }
                if (item != null) show(item)
                else status = "Location permission ya location nahi mila — weather fake nahi dikhayenge."
            }
        },
        "Timer 5:00" to { Clocks.timerReset(5 * 60_000); Clocks.timerStartPause(); startIsland(ctx) },
        "Stopwatch" to { Clocks.swStartPause(); startIsland(ctx) }
    )
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        buttons.chunked(4).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { (label, action) ->
                    Box(Modifier.weight(1f).clip(RoundedCornerShape(50)).background(Color(0xFF1E1E22))
                        .clickable { action(); changed() }.padding(vertical = 11.dp),
                        contentAlignment = Alignment.Center) {
                        Text(label, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
        if (Clocks.swRunning || Clocks.laps.isNotEmpty())
            Text("Stopwatch ${Clocks.fmt(Clocks.swElapsed(), true)}" +
                if (Clocks.laps.isNotEmpty()) " · laps " + Clocks.laps.joinToString(", ") { Clocks.fmt(it, true) } else "",
                color = Dim, fontSize = 13.sp)
        if (status.isNotBlank()) Text(status, color = Color(0xFFFF9F0A), fontSize = 13.sp)
    }
}

@Composable
fun LyricsScreen() {
    val n = Music.now; val lyr = Music.lyrics
    if (n == null) {
        SectionCard("Lyrics") {
            Text("Play a song first. Karaoke lyrics from lrc.red appear here, word by word.",
                color = Dim, fontSize = 15.sp, lineHeight = 22.sp)
        }; return
    }
    val base = dominantColor(n.art)
    val bg by animateColorAsState(Color(base).copy(alpha = 0.55f), label = "artbg")
    Box(Modifier.fillMaxWidth().height(640.dp).clip(RoundedCornerShape(32.dp))
        .background(Brush.verticalGradient(listOf(bg, Color.Black)))) {
        Column(Modifier.fillMaxSize().padding(22.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                n.art?.let { bmp: Bitmap ->
                    Image(bmp.asImageBitmap(), null, Modifier.size(52.dp).clip(RoundedCornerShape(12.dp)))
                    Spacer(Modifier.width(12.dp))
                }
                Column(Modifier.weight(1f)) {
                    Text(n.title, fontWeight = FontWeight.Bold, fontSize = 20.sp, maxLines = 1)
                    Text("${n.artist} · lyrics ${lyr?.provider ?: "…"}", color = Dim, fontSize = 13.sp)
                }
            }
            if (n.durationMs > 0) {
                Spacer(Modifier.height(12.dp))
                LinearProgressIndicator(progress = { (n.positionMs.toFloat() / n.durationMs).coerceIn(0f, 1f) },
                    Modifier.fillMaxWidth(), color = Color.White, trackColor = Line)
                Row(Modifier.fillMaxWidth()) {
                    Text(Clocks.fmt(n.positionMs), color = Dim, fontSize = 12.sp)
                    Spacer(Modifier.weight(1f))
                    Text("-" + Clocks.fmt((n.durationMs - n.positionMs).coerceAtLeast(0)), color = Dim, fontSize = 12.sp)
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically) {
                    Icon(painterResource(R.drawable.ic_prev), "Previous", tint = Color.White,
                        modifier = Modifier.size(34.dp).clickable { Music.prev() }.padding(4.dp))
                    Icon(painterResource(if (n.playing) R.drawable.ic_pause else R.drawable.ic_play),
                        "Play/Pause", tint = Color.White,
                        modifier = Modifier.size(42.dp).clickable { Music.toggle() }.padding(4.dp))
                    Icon(painterResource(R.drawable.ic_next), "Next", tint = Color.White,
                        modifier = Modifier.size(34.dp).clickable { Music.next() }.padding(4.dp))
                }
            }
            Spacer(Modifier.height(16.dp))
            when {
                Music.lyricsLoading -> Text("Finding lyrics on lrc.red…", color = Dim)
                lyr == null -> Text("No lyrics found for this track.", color = Dim)
                !lyr.synced -> Text(lyr.plain ?: "", color = Color.White.copy(alpha = 0.85f),
                    fontSize = 17.sp, lineHeight = 26.sp,
                    modifier = Modifier.verticalScroll(rememberScrollState()))
                else -> KaraokeLines(lyr.lines, n.positionMs)
            }
        }
    }
}

@Composable
fun KaraokeLines(lines: List<LyricLine>, posMs: Long) {
    val idx = Lyrics.currentIndex(lines, posMs)
    val state = rememberLazyListState()
    LaunchedEffect(idx) {
        if (idx >= 0) state.animateScrollToItem(maxOf(0, idx - 1))
    }
    LazyColumn(state = state, verticalArrangement = Arrangement.spacedBy(18.dp),
        contentPadding = PaddingValues(vertical = 120.dp)) {
        itemsIndexed(lines) { i, line ->
            val active = i == idx
            val alpha = when { active -> 1f; i < idx -> 0.35f; else -> 0.55f }
            Column(Modifier.alpha(alpha).clickable { Music.seekTo(line.timeMs) }) {
                if (active && line.wordSynced) {
                    Text(buildAnnotatedString {
                        var cursor = 0
                        for (w in line.words) {
                            val start = line.text.indexOf(w.text, cursor).takeIf { it >= 0 } ?: cursor
                            if (start > cursor) append(line.text.substring(cursor, start))
                            val sung = w.charsSungAt(posMs)
                            val whole = sung.toInt().coerceIn(0, w.text.length)
                            withStyle(SpanStyle(color = Color.White)) { append(w.text.substring(0, whole)) }
                            withStyle(SpanStyle(color = Color.White.copy(alpha = 0.45f))) {
                                append(w.text.substring(whole))
                            }
                            cursor = start + w.text.length
                        }
                        if (cursor < line.text.length) append(line.text.substring(cursor))
                    }, fontSize = 30.sp, lineHeight = 38.sp, fontWeight = FontWeight.Bold)
                } else {
                    Text(line.text, fontSize = if (active) 30.sp else 26.sp,
                        lineHeight = 36.sp, fontWeight = FontWeight.Bold,
                        color = Color.White)
                }
                line.background?.let {
                    Text(it.text, fontSize = 18.sp, color = Color.White.copy(alpha = 0.6f),
                        fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
fun SettingsScreen(changed: () -> Unit) {
    val ctx = LocalContext.current
    SectionCard("Camera calibration") {
        Text("Island camera ke around baithna chahiye. Off lage toh X/Y adjust karo — live preview upar Home par hai.",
            color = Dim, fontSize = 13.sp, lineHeight = 19.sp)
        SliderRow("Offset X", Prefs.offsetX, -80, 80) { Prefs.setInt("offX", it); IslandBus.notifyChanged(); changed() }
        SliderRow("Offset Y", Prefs.offsetY, -20, 80) { Prefs.setInt("offY", it); IslandBus.notifyChanged(); changed() }
        SliderRow("Island width %", Prefs.widthScale, 70, 150) { Prefs.setInt("widthScale", it); IslandBus.notifyChanged(); changed() }
        SliderRow("Island height dp", Prefs.heightDp, 30, 52) { Prefs.setInt("heightDp", it); IslandBus.notifyChanged(); changed() }
        SliderRow("Corner radius dp", Prefs.radiusDp, 12, 40) { Prefs.setInt("radiusDp", it); IslandBus.notifyChanged(); changed() }
        SliderRow("Animation ms", Prefs.animMs, 150, 800) { Prefs.setInt("animMs", it); changed() }
        SliderRow("Opacity %", Prefs.transparency, 50, 100) { Prefs.setInt("transparency", it); IslandBus.notifyChanged(); changed() }
        OutlinedButton(onClick = {
            listOf("offX" to 0, "offY" to 0, "widthScale" to 100, "heightDp" to 36,
                "radiusDp" to 28, "animMs" to 380, "transparency" to 100)
                .forEach { (k, v) -> Prefs.setInt(k, v) }
            IslandBus.notifyChanged(); changed()
        }, Modifier.fillMaxWidth().height(46.dp), shape = RoundedCornerShape(50)) {
            Text("Reset calibration", color = Color.White)
        }
    }
    SectionCard("Island theme") {
        listOf("AMOLED Black", "Dark Grey", "Light", "Nothing Mono").forEach { t ->
            Row(Modifier.fillMaxWidth().clickable {
                Prefs.setStr("theme", t); IslandBus.notifyChanged(); changed()
            }.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(10.dp).clip(CircleShape)
                    .background(if (Prefs.theme == t) Red else Line))
                Spacer(Modifier.width(12.dp)); Text(t, fontSize = 15.sp)
            }
        }
        ToggleRow("Start on boot", Prefs.bool("startOnBoot", true)) { Prefs.setBool("startOnBoot", it) }
    }
    SectionCard("Activities") {
        listOf("music" to "Music", "lyrics" to "Lyrics", "navigation" to "Navigation",
            "call" to "Calls", "timer" to "Timer", "stopwatch" to "Stopwatch",
            "battery" to "Battery", "torch" to "Torch", "dnd" to "DND",
            "hotspot" to "Hotspot", "weather" to "Weather", "calendar" to "Calendar",
            "notification" to "Notifications", "alarm" to "Alarms", "download" to "Downloads"
        ).forEach { (kind, label) ->
            ToggleRow(label, Prefs.feature(kind)) { Prefs.setBool("feat_$kind", it); if (!it) IslandBus.clear(kind); changed() }
        }
    }
    SectionCard("Permissions") {
        PermRow("Display over other apps", Settings.canDrawOverlays(ctx)) { openOverlaySettings(ctx) }
        PermRow("Notification access", notificationAccessGranted(ctx)) {
            ctx.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        }
        val nm = ctx.getSystemService(NotificationManager::class.java)
        PermRow("DND policy access", nm.isNotificationPolicyAccessGranted) {
            ctx.startActivity(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS))
        }
        PermRow("Calendar", ctx.checkSelfPermission(Manifest.permission.READ_CALENDAR) ==
            PackageManager.PERMISSION_GRANTED) {
            (ctx as? ComponentActivity)?.requestPermissions(arrayOf(Manifest.permission.READ_CALENDAR), 1)
        }
        PermRow("Location (weather)", ctx.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED) {
            (ctx as? ComponentActivity)?.requestPermissions(arrayOf(Manifest.permission.ACCESS_COARSE_LOCATION), 2)
        }
        if (Build.VERSION.SDK_INT >= 33) PermRow("Post notifications",
            ctx.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) {
            (ctx as? ComponentActivity)?.requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 3)
        }
    }
    SectionCard("About") {
        InfoRow("Version", "0.4.0-test")
        InfoRow("Release", "Testing only — release nahi abhi")
        Text("Dotly is an original app. Lyrics data: lrc.red (credited) with LRCLIB fallback. " +
            "Weather: Open-Meteo. No notification content leaves the phone.",
            color = Dim, fontSize = 13.sp, lineHeight = 19.sp)
    }
}

@Composable
fun SliderRow(label: String, value: Int, min: Int, max: Int, onChange: (Int) -> Unit) {
    var v by remember(label, value) { mutableFloatStateOf(value.toFloat()) }
    Column {
        Row(Modifier.fillMaxWidth()) {
            Text(label, Modifier.weight(1f), fontSize = 14.sp)
            Text(v.toInt().toString(), color = Dim, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        }
        Slider(value = v, onValueChange = { v = it; onChange(it.toInt()) },
            valueRange = min.toFloat()..max.toFloat(),
            colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = Color.White,
                inactiveTrackColor = Line))
    }
}
