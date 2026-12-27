package com.flamex111.dotly

import android.Manifest
import android.app.*
import android.content.*
import android.content.pm.PackageManager
import android.net.Uri
import android.os.*
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.*
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import androidx.core.view.WindowCompat
import kotlinx.coroutines.*

class MainActivity : ComponentActivity() {
    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        Prefs.init(this)
        if (Build.VERSION.SDK_INT>=30) window.attributes=window.attributes.apply {
            layoutInDisplayCutoutMode=android.view.WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        } else window.attributes=window.attributes.apply {
            layoutInDisplayCutoutMode=android.view.WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        }
        WindowCompat.setDecorFitsSystemWindows(window,false)
        IslandBus.device=DeviceProfile.fromInsets(this,null)
        window.decorView.setOnApplyWindowInsetsListener { v,insets ->
            IslandBus.device=DeviceProfile.fromInsets(this,insets)
            IslandBus.notifyChanged()
            v.onApplyWindowInsets(insets)
        }
        setContent { DotlyTheme { Dashboard() } }
    }
    override fun onResume() {
        super.onResume()
        IslandBus.foreground=true
        IslandBus.notifyChanged()
        if (Prefs.enabled && Settings.canDrawOverlays(this) && Prefs.bool("started",Prefs.onboarded)) startIsland(this)
        if (Prefs.enabled && !IslandBus.connected) DotlyNotificationListener.sync(this)
    }
    override fun onPause() {
        IslandBus.foreground=false
        IslandBus.showUntil=0
        IslandBus.notifyChanged()
        super.onPause()
    }
}
fun startIsland(c: Context) {
    if (!Settings.canDrawOverlays(c)) {
        runCatching { c.startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,Uri.parse("package:"+c.packageName))) }
            .onFailure { c.startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION)) }
        return
    }
    Prefs.setBool("enabled",true)
    Prefs.setBool("started",true)
    runCatching { c.startForegroundService(Intent(c,IslandService::class.java)) }
        .onFailure { IslandBus.error="Android could not start Dotly. Check overlay access and try again." }
    IslandBus.notifyChanged()
}
private fun reconnect(c: Context) {
    DotlyNotificationListener.sync(c)
    Handler(Looper.getMainLooper()).postDelayed({
        if(!IslandBus.connected) IslandBus.error="Android hasn’t reconnected yet. In Settings, switch notification access off and back on."
    },2200)
}
fun listenerSettings(c: Context) {
    val list=Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
    val detail=if(Build.VERSION.SDK_INT>=30) Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS)
        .putExtra(Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME,
            ComponentName(c,DotlyNotificationListener::class.java).flattenToString()) else list
    runCatching { c.startActivity(detail) }.onFailure { runCatching { c.startActivity(list) } }
}

@Composable fun Dashboard() {
    val c=LocalContext.current
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val names=listOf("Live","Player","Fit","Settings")
    val icons=listOf("dotly","waveform","fit","settings")
    val rev=IslandBus.version
    val overlay=remember(rev) { Settings.canDrawOverlays(c) }
    val access=remember(rev) { notificationAccessGranted(c) }
    val on=IslandBus.running
    val ready=access && IslandBus.connected
    BackHandler(tab!=0) { tab=0 }
    DisposableEffect(tab) {
        IslandBus.calibrating=tab==2
        IslandBus.showUntil=0
        IslandBus.collapse()
        onDispose { IslandBus.calibrating=false; IslandBus.notifyChanged() }
    }
    LaunchedEffect(ready,access,on) {
        if(on && access && !ready) {
            delay(1800)
            if(!IslandBus.connected) DotlyNotificationListener.sync(c)
        }
    }
    Box(Modifier.fillMaxSize().background(Base)) {
        if(tab==1) Atmosphere(Music.now?.art,Modifier.fillMaxSize())
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing),
            horizontalAlignment=Alignment.CenterHorizontally) {
            if(tab==2 && on) Spacer(Modifier.height(60.dp))
            if(tab==0) Row(Modifier.widthIn(max=580.dp).fillMaxWidth().padding(horizontal=21.dp,vertical=18.dp),
                verticalAlignment=Alignment.CenterVertically) {
                Mark(Modifier.size(42.dp,18.dp))
                Spacer(Modifier.width(9.dp))
                Text("Dotly",fontSize=26.sp,letterSpacing=(-1.25).sp,fontWeight=FontWeight.Bold)
                Spacer(Modifier.weight(1f))
                Row(Modifier.clip(CircleShape).clickable { tab=3 }.padding(5.dp,10.dp),
                    verticalAlignment=Alignment.CenterVertically) {
                    Box(Modifier.size(7.dp).background(if(on && ready) Lime else Mist,CircleShape))
                    Spacer(Modifier.width(7.dp))
                    Caption(when { !on -> "OFF"; !ready -> "SETUP"; else -> "CONNECTED" },if(on && ready) Lime else Mist)
                }
            }
            if(IslandBus.error.isNotBlank()) {
                Row(Modifier.widthIn(max=560.dp).fillMaxWidth().background(Panel)
                    .clickable { IslandBus.error="" }.padding(16.dp),verticalAlignment=Alignment.CenterVertically) {
                    Text(IslandBus.error,Modifier.weight(1f),fontSize=14.sp)
                    Glyph("close",18.dp,Lime,"Dismiss")
                }
            }
            Box(Modifier.weight(1f).widthIn(max=580.dp).fillMaxWidth()) {
                key(tab) {
                    val pad=if(tab==0) 16.dp else 21.dp
                    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                        .padding(horizontal=pad).padding(top=if(tab==0) 0.dp else 12.dp,bottom=28.dp)) {
                        when(tab) {
                            0 -> LiveScreen(on,overlay,access,ready) { tab=it }
                            1 -> PlayerScreen(access) { tab=it }
                            2 -> FitScreen(rev)
                            3 -> SettingsScreen(on,overlay,access,ready)
                        }
                    }
                }
            }
            Column(Modifier.fillMaxWidth().background(Base)) {
                Box(Modifier.fillMaxWidth().height(1.dp).background(Hairline))
                Row(Modifier.widthIn(max=580.dp).fillMaxWidth().align(Alignment.CenterHorizontally).padding(horizontal=9.dp)) {
                    names.forEachIndexed { i,name ->
                        val selected=i==tab
                        val color by animateColorAsState(if(selected) Lime else Mist,label="navigation")
                        Column(Modifier.weight(1f).clickable { tab=i }.padding(bottom=11.dp),
                            horizontalAlignment=Alignment.CenterHorizontally) {
                            Box(Modifier.width(30.dp).height(2.dp).background(if(selected) Lime else Base,CircleShape))
                            Spacer(Modifier.height(12.dp))
                            Glyph(icons[i],24.dp,color)
                            Spacer(Modifier.height(4.dp))
                            Label(name,12,color,selected)
                        }
                    }
                }
            }
        }
    }
}

@Composable fun LiveScreen(on: Boolean,overlay: Boolean,access: Boolean,ready: Boolean,navigate: (Int)->Unit) {
    val ctx=LocalContext.current
    val device=IslandBus.device ?: return
    val items=IslandBus.items
    var pinned by rememberSaveable { mutableStateOf<String?>(null) }
    val current=items.firstOrNull { it.id==pinned } ?: items.firstOrNull()
    var open by rememberSaveable { mutableStateOf(true) }
    var lyrics by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(current?.id) {
        if(current?.id!=pinned) pinned=null
        lyrics=false
        open=true
    }
    val shape=RoundedCornerShape(32.dp)
    if(on && current!=null) {
        Row(Modifier.fillMaxWidth().padding(start=5.dp,end=5.dp,bottom=13.dp,top=6.dp),
            verticalAlignment=Alignment.CenterVertically) {
            Caption("ON YOUR ISLAND",modifier=Modifier.weight(1f))
            if(current.kind=="music") Row(Modifier.clip(CircleShape).clickable { navigate(1) }.padding(5.dp),
                verticalAlignment=Alignment.CenterVertically) {
                Label("Open player",13,Lime)
                Glyph("launch",16.dp,Lime)
            } else Caption(location(device).uppercase())
        }
    }
    Box(Modifier.fillMaxWidth().clip(shape).background(Color(0xFF101214)).border(1.dp,Hairline,shape)
        .animateContentSize(animationSpec=androidx.compose.animation.core.tween(300))) {
        if(on && current!=null && open) {
            Expanded(current,lyrics,{lyrics=!lyrics},{open=false},openPlayer={ navigate(1) })
        } else {
            Atmosphere(current?.art,Modifier.matchParentSize())
            val spec=islandAnchor(device)
            Column(Modifier.fillMaxWidth().padding(bottom=24.dp),horizontalAlignment=Alignment.CenterHorizontally) {
                Box(Modifier.fillMaxWidth().height(if(current==null) 145.dp else 120.dp)
                    .clickable(onClickLabel="Open island") {
                        if(!on) startFromApp(ctx) else if(current!=null) open=true else navigate(2)
                    },contentAlignment=Alignment.Center) {
                    Field(Modifier.fillMaxSize(),wave=true)
                    Box(Modifier.width((spec.shape.width/device.density).dp).border(1.dp,Hairline,CircleShape)) {
                        Compact(current,spec)
                    }
                }
                when {
                    !on -> {
                        Text("Your live island",fontSize=27.sp,fontWeight=FontWeight.SemiBold,letterSpacing=(-.85).sp)
                        Spacer(Modifier.height(7.dp))
                        Label("Music, alerts and timers in one place",13,Mist)
                        Spacer(Modifier.height(21.dp))
                        Action(if(overlay) "Start island" else "Allow display over apps","power",true) { startFromApp(ctx) }
                    }
                    current==null -> {
                        Text("Ready for activity",fontSize=23.sp,fontWeight=FontWeight.SemiBold,letterSpacing=(-.5).sp)
                        Spacer(Modifier.height(5.dp))
                        Label("Play a song or start a timer below",14,Mist)
                        Spacer(Modifier.height(15.dp))
                        Action(location(device),"fit") { navigate(2) }
                    }
                    else -> Action(current.title.take(32),"down") { open=true }
                }
            }
        }
    }
    if(!access || (on && !ready)) {
        Spacer(Modifier.height(12.dp))
        LineItem("bell",if(!access) "Connect notifications" else "Reconnect listener",
            if(!access) "Needed for music and incoming alerts" else "Access granted. Tap to reconnect.",false) {
            if(!access) listenerSettings(ctx) else reconnect(ctx)
        }
    }
    if(on && items.size>1 && current!=null) {
        Spacer(Modifier.height(21.dp))
        Caption("ALSO LIVE",modifier=Modifier.padding(horizontal=6.dp))
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(top=10.dp),
            horizontalArrangement=Arrangement.spacedBy(10.dp)) {
            items.filterNot { it.id==current.id }.forEach { a ->
                Row(Modifier.clip(CircleShape).background(Panel).clickable {
                    pinned=a.id; open=true
                }.padding(start=7.dp,end=14.dp,top=7.dp,bottom=7.dp),
                    verticalAlignment=Alignment.CenterVertically) {
                    Cover(a,33.dp)
                    Spacer(Modifier.width(9.dp))
                    Label(a.value.ifBlank { a.title },14,modifier=Modifier.widthIn(max=134.dp))
                }
            }
        }
    }
    Tools { pinned=it; open=true }
}

private fun startFromApp(c: Context) {
    Prefs.setBool("started",true)
    Prefs.setBool("enabled",true)
    startIsland(c)
}

@Composable private fun Tools(select: (String)->Unit) {
    val c=LocalContext.current
    val app=c.applicationContext
    val scope=rememberCoroutineScope()
    var pending by rememberSaveable { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    fun execute(k: String) {
        note=""
        if(!Prefs.feature(k)) { note="Enable this activity in Settings first."; return }
        if(!IslandBus.running) {
            startFromApp(c)
            if(!Settings.canDrawOverlays(c)) { note="Allow the overlay, then tap again."; return }
        }
        fun show(a: ActivityItem?) {
            if(a==null) {
                note=if(k=="weather") "Weather unavailable. Check location and connection." else "No event in the next seven days."
                return
            }
            IslandBus.show(a,true,if(a.title=="Torch on") 0 else 9500)
            select(a.id)
        }
        when(k) {
            "battery" -> show(Features.battery(app))
            "torch" -> show(Features.torch(app))
            "dnd" -> show(Features.dnd(app))
            "hotspot" -> show(Features.hotspot(app))
            "calendar","weather" -> scope.launch {
                note=if(k=="weather") "Checking weather…" else "Checking calendar…"
                val result=withContext(Dispatchers.IO) { if(k=="weather") Features.weather(app) else Features.nextCalendar(app) }
                note=""
                show(result)
            }
            "timer","stopwatch" -> {
                Clocks.toggle(k=="timer")
                select(k)
            }
        }
    }
    val permission=rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { allowed ->
        if(allowed) execute(pending) else note="Permission declined. You can allow it in Android settings."
        pending=""
    }
    Spacer(Modifier.height(30.dp))
    Row(Modifier.fillMaxWidth().padding(horizontal=6.dp),verticalAlignment=Alignment.CenterVertically) {
        Text("Quick controls",fontSize=21.sp,letterSpacing=(-.6).sp,fontWeight=FontWeight.SemiBold)
    }
    Spacer(Modifier.height(14.dp))
    val shortcuts=listOf("battery" to "Battery","torch" to "Torch","dnd" to "Focus","hotspot" to "Hotspot",
        "calendar" to "Calendar","weather" to "Weather","timer" to "5 min","stopwatch" to "Stopwatch")
    val scale=androidx.compose.ui.platform.LocalDensity.current.fontScale
    val columns=if(scale>1.22f || androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp<345) 3 else 4
    shortcuts.chunked(columns).forEach { group ->
        Row(Modifier.fillMaxWidth()) {
            group.forEach { (k,label) ->
                val item=IslandBus.items.firstOrNull { it.id==k }
                val active=when(k) {
                    "torch" -> item?.title=="Torch on"
                    "timer" -> item!=null && Clocks.timerRunning
                    "stopwatch" -> item!=null && Clocks.swRunning
                    "dnd" -> item?.title=="DND on"
                    "hotspot" -> item?.value=="On"
                    else -> item!=null
                }
                Column(Modifier.weight(1f).clip(RoundedCornerShape(22.dp))
                    .clickable {
                        val perm=when(k) {
                            "calendar" -> Manifest.permission.READ_CALENDAR
                            "weather" -> Manifest.permission.ACCESS_COARSE_LOCATION
                            else -> null
                        }
                        if(perm!=null && c.checkSelfPermission(perm)!=PackageManager.PERMISSION_GRANTED) {
                            pending=k; permission.launch(perm)
                        } else execute(k)
                    }.padding(vertical=9.dp),horizontalAlignment=Alignment.CenterHorizontally) {
                    val shade by animateColorAsState(if(active) Lime else Panel,label="tool")
                    Box(Modifier.size(53.dp).background(shade,CircleShape).border(1.dp,Hairline,CircleShape),
                        contentAlignment=Alignment.Center) {
                        Glyph(if((k=="timer" || k=="stopwatch") && active) "pause" else k,24.dp,
                            if(active) Base else Ink)
                    }
                    Spacer(Modifier.height(7.dp))
                    Label(when {
                        k=="battery" && item!=null -> item.value
                        k=="timer" && item?.actions?.isNotEmpty()==true -> if(active) "Pause timer" else "Resume"
                        k=="stopwatch" && item!=null -> if(active) "Pause watch" else "Resume"
                        else -> label
                    },12,if(active) Lime else Ink.copy(.83f))
                }
            }
            repeat(columns-group.size) { Spacer(Modifier.weight(1f)) }
        }
    }
    if(note.isNotBlank()) Hint(note)
}

@Composable fun PlayerScreen(access: Boolean,navigate: (Int)->Unit) {
    val c=LocalContext.current
    val n=Music.now
    val scope=rememberCoroutineScope()
    var lines by rememberSaveable { mutableStateOf(false) }
    var requested by rememberSaveable { mutableStateOf("") }
    fun track()=Music.now?.let { it.pkg+it.title+it.artist+it.durationMs }.orEmpty()
    val picker=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri!=null) scope.launch {
            val raw=withContext(Dispatchers.IO) {
                runCatching { c.contentResolver.openInputStream(uri)?.bufferedReader()?.use {
                    val buffer=CharArray(500001)
                    var len=0
                    while (len<buffer.size) {
                        val read=it.read(buffer,len,buffer.size-len)
                        if (read<=0) break
                        len+=read
                    }
                    require(len<buffer.size)
                    String(buffer,0,len)
                } }.getOrNull()
            }
            if (raw!=null && track()==requested && requested.isNotBlank()) { Music.importLyrics(raw); lines=true }
            else IslandBus.error="Choose a timed lyrics file under 500,000 characters for this track."
        }
    }
    if(n!=null) {
        BackHandler(lines) { lines=false }
        MusicBody(lines,{lines=!lines},true) { requested=track(); picker.launch(arrayOf("*/*")) }
    } else {
        Column(Modifier.fillMaxWidth(),horizontalAlignment=Alignment.CenterHorizontally) {
            Field(Modifier.fillMaxWidth().height(235.dp),true)
            Text("No music playing",fontSize=26.sp,fontWeight=FontWeight.SemiBold,letterSpacing=(-.8).sp)
            Spacer(Modifier.height(10.dp))
            Hint("Play a track in WAVR or another media app.")
            Spacer(Modifier.height(26.dp))
            when {
                !access -> Action("Allow notification access","bell",true) { listenerSettings(c) }
                !Prefs.feature("music") -> Action("Enable music in Settings","settings") { navigate(3) }
                !IslandBus.running -> Action("Start island","power",true) { startFromApp(c) }
                !IslandBus.connected -> Action("Reconnect listener","reset") { reconnect(c) }
                else -> Action("Check for playback","reset") {
                    Music.poll(c)
                    if(Music.now==null) IslandBus.error="No media session is active."
                }
            }
        }
    }
}

@Composable fun Sheet(label: String,body: @Composable ColumnScope.()->Unit) {
    Column(Modifier.fillMaxWidth().padding(vertical=13.dp),verticalArrangement=Arrangement.spacedBy(7.dp)) {
        Caption(label.uppercase(),Lime)
        body()
    }
    Box(Modifier.fillMaxWidth().height(1.dp).background(Hairline))
}

@Composable fun Hint(text: String) {
    Text(text,fontSize=13.sp,lineHeight=19.sp,color=Mist,modifier=Modifier.padding(vertical=4.dp))
}

@Composable fun LineItem(icon: String,title: String,body: String,ok: Boolean?,action: () -> Unit) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(onClick=action)
        .padding(vertical=9.dp),verticalAlignment=Alignment.CenterVertically) {
        Glyph(icon,22.dp,if(ok==false) Lime else Ink)
        Spacer(Modifier.width(13.dp))
        Column(Modifier.weight(1f)) {
            Text(title,fontSize=15.sp,fontWeight=FontWeight.SemiBold)
            if(body.isNotBlank()) Text(body,fontSize=12.sp,color=Mist,lineHeight=17.sp)
        }
        Glyph(if(ok==true) "check" else "arrow",19.dp,if(ok==true) Lime else Mist)
    }
}

@Composable fun Option(icon: String,name: String,checked: Boolean,set: (Boolean)->Unit) {
    Row(Modifier.fillMaxWidth().clickable { set(!checked) },verticalAlignment=Alignment.CenterVertically) {
        Glyph(icon,21.dp,if(checked) Ink else Mist)
        Spacer(Modifier.width(12.dp))
        Text(name,fontSize=15.sp,modifier=Modifier.weight(1f))
        Switch(checked=checked,onCheckedChange=set,colors=SwitchDefaults.colors(
            checkedThumbColor=Base,checkedTrackColor=Lime,checkedBorderColor=Color.Transparent,
            uncheckedThumbColor=Mist,uncheckedTrackColor=Panel,uncheckedBorderColor=Hairline))
    }
}

@Composable fun SettingsScreen(on: Boolean,overlay: Boolean,access: Boolean,ready: Boolean) {
    val c=LocalContext.current
    Text("Settings",fontSize=30.sp,fontWeight=FontWeight.Bold,letterSpacing=(-1).sp)
    Sheet("Connection") {
        Option("dotly","Live island",on) {
            if(it) startFromApp(c) else {
                Prefs.setBool("enabled",false)
                c.stopService(Intent(c,IslandService::class.java))
                IslandBus.reset()
            }
            IslandBus.notifyChanged()
        }
        LineItem("apps","Display over apps",if(overlay) "Allowed" else "Required to float over other apps",overlay) {
            if(!overlay) startFromApp(c) else runCatching {
                c.startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,Uri.parse("package:"+c.packageName)))
            }.onFailure { IslandBus.error="Open Display over other apps in Android settings." }
        }
        LineItem("bell","Notification access",when {
            !access -> "Allow alerts and media sessions"
            ready -> "Connected to Android"
            else -> "Allowed, waiting for Android"
        },ready) { listenerSettings(c) }
        if(access && !ready) Action("Reconnect listener","reset") { reconnect(c) }
        TestAlert(on,access)
    }
    Sheet("Show on island") {
        listOf("music" to "Music","lyrics" to "Online lyrics","notification" to "Notifications","call" to "Calls",
            "navigation" to "Navigation","sports" to "Sports scores","trip" to "Rides & deliveries",
            "download" to "Downloads","alarm" to "Alarms","timer" to "Timers","stopwatch" to "Stopwatch",
            "battery" to "Charging & battery","ringer" to "Sound mode","audio" to "Headphones",
            "bluetooth" to "Bluetooth","airplane" to "Flight mode",
            "torch" to "Torch","dnd" to "Focus","hotspot" to "Hotspot","calendar" to "Calendar","weather" to "Weather").forEach { (k,title) ->
            Option(k,title,Prefs.feature(k)) { enabled ->
                Prefs.setBool("feat_$k",enabled)
                if (!enabled) IslandBus.clear(k)
                if(k=="lyrics") { IslandBus.lyricsOpen=false; Music.onlineLyricsChanged(enabled) }
                if(enabled && (k=="timer" || k=="stopwatch")) Clocks.publish()
                Music.poll(c)
                if (enabled) DotlyNotificationListener.sync(c)
                IslandBus.notifyChanged()
            }
        }
    }
    val apps=(IslandBus.sources.keys + Prefs.blockedApps()).sorted()
    if (apps.isNotEmpty()) Sheet("Notification sources") {
        var opened by remember { mutableStateOf(false) }
        LineItem("settings","Choose apps","Recent sources and muted apps",null) { opened=!opened }
        if(opened) apps.forEach { pkg ->
            Option("apps",IslandBus.sources[pkg] ?: pkg,Prefs.bool("app_$pkg")) { enabled ->
                Prefs.setBool("app_$pkg",enabled)
                if (!enabled) IslandBus.mute(pkg) else DotlyNotificationListener.sync(c)
                Music.poll(c)
                IslandBus.notifyChanged()
            }
        }
    }
    Sheet("Privacy & system") {
        Hint("Online lookup sends track details to lrc.red and LRCLIB. Turn it off to use only local files.")
        Option("bell","Expand incoming alerts",Prefs.bool("banner")) {
            Prefs.setBool("banner",it); IslandBus.notifyChanged()
        }
        Option("hide","Hide message content",Prefs.bool("private",false)) {
            Prefs.setBool("private",it); IslandBus.clear("notification"); IslandBus.notifyChanged()
        }
        Option("dotly","System notices",Prefs.bool("showSystem",false)) {
            Prefs.setBool("showSystem",it); IslandBus.clear("system"); IslandBus.notifyChanged()
        }
        Hint("Includes screen recording. These notices stay behind playback.")
        Option("power","Start on boot",Prefs.bool("startOnBoot")) {
            Prefs.setBool("startOnBoot",it); IslandBus.notifyChanged()
        }
    }
}
@Composable fun FitScreen(revision: Int) {
    val c=LocalContext.current
    val d=IslandBus.device ?: return
    val a=islandAnchor(d)
    val f=a.shape
    Text("Camera fit",fontSize=30.sp,fontWeight=FontWeight.Bold,letterSpacing=(-1).sp)
    if (!IslandBus.running) Button(onClick={startFromApp(c)}) { Text("Start island to fit camera") }
    Sheet("Camera  /  "+location(d)) {
        BoxWithConstraints(Modifier.fillMaxWidth().height(88.dp).clip(RoundedCornerShape(20.dp)).background(Panel)) {
            Field(Modifier.matchParentSize())
            val w=minOf(maxWidth,(f.width/d.density).dp)
            val x=(f.x.toFloat()/(d.widthPx-f.width).coerceAtLeast(1)).coerceIn(0f,1f)
            Box(Modifier.align(Alignment.CenterStart).offset(x=(maxWidth-w)*x).width(w)) { Compact(IslandBus.current,a) }
        }
        Hint(d.profileName+"   ·   "+d.source)
        Hint("Camera centre  "+d.cutoutCenterX+", "+d.cutoutCenterY+" px     •     Pill  "+f.width+" × "+f.height+" px")
        Row(Modifier.fillMaxWidth().clip(CircleShape).background(Panel).padding(4.dp)) {
            listOf("Auto","Left","Centre","Right").forEach { choice ->
                val selected=choice==Prefs.str("anchor","Auto")
                Box(Modifier.weight(1f).clip(CircleShape).background(if(selected) Lime else Color.Transparent)
                    .clickable { Prefs.setStr("anchor",choice); IslandBus.notifyChanged() }.padding(vertical=12.dp),
                    contentAlignment=Alignment.Center) { Text(choice,fontSize=12.sp,color=if(selected) Color.Black else Mist) }
            }
        }
        if(a.below && !Prefs.bool("floating",false))
            Hint("Floating below Android’s icons. Choose a matching punch hole to attach to the status bar.")
        else {
            Option("down","Float below status bar",Prefs.bool("floating",false)) {
                Prefs.setBool("floating",it); IslandBus.notifyChanged()
            }
            Hint("Use this if Android takes taps near the camera. Wide notches and landscape float automatically.")
        }
    }
    Sheet("Fine adjustment") {
        Adjustment("Horizontal","cameraX",Prefs.offsetX,-64,64)
        Adjustment("Vertical","cameraY",Prefs.offsetY,-24,58)
        Adjustment("Width","cameraScale",Prefs.widthScale,85,148,"%")
        Adjustment("Height","cameraHeight",Prefs.heightDp,24,46)
        Adjustment("Roundness","radiusDp",Prefs.radiusDp,6,28)
        Adjustment("Animation","animMs",Prefs.animMs,180,460," ms")
        OutlinedButton(onClick={
            mapOf("cameraX" to 0,"cameraY" to 0,"cameraScale" to 100,"cameraHeight" to 30,"radiusDp" to 28,"animMs" to 380)
                .forEach { (k,v) -> Prefs.setInt(k,v) }
            Prefs.setStr("anchor","Auto"); Prefs.setBool("floating",false); IslandBus.notifyChanged()
        },modifier=Modifier.fillMaxWidth()) { Text("Reset to auto",color=Color.White) }
    }
    Sheet("Idle") {
        Option("dotly","Keep pill when idle",Prefs.bool("idle",false)) {
            Prefs.setBool("idle",it); IslandBus.notifyChanged()
        }
        Hint("The island stays visible while you adjust its fit on this screen.")
    }
}
@Composable fun Adjustment(title:String,k:String,v:Int,low:Int,high:Int,unit:String=" dp") {
    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween) {
        Text(title,fontSize=14.sp); Caption("$v$unit")
    }
    Slider(v.toFloat(),onValueChange={ Prefs.setInt(k,it.toInt()); IslandBus.notifyChanged() },
        valueRange=low.toFloat()..high.toFloat(),modifier=Modifier.height(30.dp))
}
fun location(d: DeviceInfo): String {
    val custom=Prefs.str("anchor","Auto")
    return if (islandAnchor(d).below) {
        if(custom=="Left" || custom=="Right") "$custom floating" else "Floating"
    } else if (custom!="Auto") custom else when(d.cutout) {
        CutoutKind.RIGHT_PUNCH -> "Right punch"
        CutoutKind.LEFT_PUNCH -> "Left punch"
        else -> "Centre punch"
    }
}
@Composable fun TestAlert(on: Boolean,access: Boolean) {
    val c=LocalContext.current
    var report by remember { mutableStateOf("") }
    val scope=rememberCoroutineScope()
    fun send() {
        val manager=c.getSystemService(NotificationManager::class.java)
        val channel="dotly_test"
        manager.createNotificationChannel(NotificationChannel(channel,"Connection check",NotificationManager.IMPORTANCE_LOW))
        if(!manager.areNotificationsEnabled() || manager.getNotificationChannel(channel).importance==0) {
            report="Turn on Dotly’s test notifications in Android settings."
            c.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE,c.packageName))
            return
        }
        if (!Prefs.feature("notification")) { report="Enable Notifications in Settings to test alerts."; return }
        val stamp=SystemClock.elapsedRealtime()
        IslandBus.showUntil=stamp+5500
        IslandBus.notifyChanged()
        report="Waiting for Android…"
        manager.notify(DotlyNotificationListener.TEST,Notification.Builder(c,channel)
            .setContentTitle("Dotly connected").setContentText("Tap the island to see this live notification.")
            .setSmallIcon(R.drawable.ic_dotly).setTimeoutAfter(5200).setCategory(Notification.CATEGORY_MESSAGE).build())
        scope.launch {
            delay(1500)
            report=if(IslandBus.items.any { it.pkg==c.packageName && it.kind=="notification" })
                "Received through Android’s notification listener." else "No test alert received. Reconnect notification access."
        }
    }
    val grant=rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { allowed ->
        if(allowed) send() else report="Dotly needs permission to post the test notification."
    }
    OutlinedButton(onClick={
        when {
            !access -> listenerSettings(c)
            !on -> report="Start the island first."
            Build.VERSION.SDK_INT>=33 && c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED ->
                grant.launch(Manifest.permission.POST_NOTIFICATIONS)
            else -> send()
        }
    },modifier=Modifier.fillMaxWidth(),colors=ButtonDefaults.outlinedButtonColors(contentColor=Color.White)) {
        Text("Send test notification")
    }
    if (report.isNotBlank()) Hint(report)
}
