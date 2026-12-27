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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.vector.ImageVector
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
    val pages=listOf("Home","Player","Live","Fit")
    val symbols=listOf(Icons.Rounded.SpaceDashboard,Icons.Rounded.GraphicEq,Icons.Rounded.Bolt,Icons.Rounded.Tune)
    val rev=IslandBus.version
    val overlay=remember(rev) { Settings.canDrawOverlays(c) }
    val access=remember(rev) { notificationAccessGranted(c) }
    val on=IslandBus.running
    val connected=IslandBus.connected
    DisposableEffect(tab) {
        IslandBus.calibrating=tab==3
        IslandBus.showUntil=0
        IslandBus.collapse()
        onDispose { IslandBus.calibrating=false; IslandBus.notifyChanged() }
    }
    Column(Modifier.fillMaxSize().background(Base).windowInsetsPadding(WindowInsets.safeDrawing)) {
        Spacer(Modifier.height(if(tab==3 && on) 60.dp else 12.dp))
        Row(Modifier.fillMaxWidth().padding(horizontal=20.dp,vertical=8.dp),verticalAlignment=Alignment.CenterVertically) {
            Mark(Modifier.size(43.dp,22.dp))
            Spacer(Modifier.width(9.dp))
            Text("Dotly",fontSize=25.sp,letterSpacing=(-1).sp,fontWeight=FontWeight.Bold)
            Spacer(Modifier.weight(1f))
            val ok=on && access && connected
            Row(Modifier.clip(CircleShape).background(Panel).clickable { tab=0 }.padding(12.dp,8.dp),
                verticalAlignment=Alignment.CenterVertically) {
                Box(Modifier.size(6.dp).clip(CircleShape).background(if (ok) Color(0xFF78E7AB) else if(on) Color(0xFFFFBB64) else Mist))
                Spacer(Modifier.width(7.dp))
                Caption(if(ok) "LIVE" else if(on) "LIMITED" else "OFF",Color.White)
            }
        }
        key(tab) {
            Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())
                .padding(18.dp,14.dp),verticalArrangement=Arrangement.spacedBy(14.dp)) {
                if (IslandBus.error.isNotBlank()) {
                    Text(IslandBus.error+"   ×",color=Color(0xFFFFB9A9),modifier=Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
                        .background(Red.copy(.12f)).clickable { IslandBus.error="" }.padding(14.dp))
                }
                when(tab) {
                    0 -> {
                        Hero()
                        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(10.dp)) {
                            Button(onClick={
                                if (on) {
                                    Prefs.setBool("enabled",false)
                                    c.stopService(Intent(c,IslandService::class.java))
                                    IslandBus.reset()
                                } else {
                                    Prefs.setBool("started",true); Prefs.setBool("enabled",true)
                                    startIsland(c)
                                }
                                IslandBus.notifyChanged()
                            },modifier=Modifier.weight(1f).height(52.dp),colors=ButtonDefaults.buttonColors(
                                containerColor=if(on) Panel else Red,contentColor=Color.White)) {
                                Icon(if(on) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,null)
                                Text(if(on) " Pause island" else " Start island",fontWeight=FontWeight.Bold)
                            }
                            FilledTonalButton(onClick={tab=3},modifier=Modifier.height(52.dp),
                                colors=ButtonDefaults.filledTonalButtonColors(containerColor=Color.White,contentColor=Color.Black)) {
                                Icon(Icons.Rounded.CenterFocusStrong,null,Modifier.size(20.dp))
                                Text(" Camera fit",fontWeight=FontWeight.Bold)
                            }
                        }
                        Sheet("Connection") {
                            LineItem(Icons.Rounded.Layers,"Display over apps",if (overlay) "Allowed" else "Allow Dotly to float over apps",overlay) {
                                if(!overlay) { Prefs.setBool("started",true); startIsland(c) }
                                else c.startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,Uri.parse("package:"+c.packageName)))
                            }
                            LineItem(Icons.Rounded.NotificationsActive,"Notification access",when {
                                !access -> "Allow to read alerts and media sessions"
                                connected -> "Connected to Android"
                                else -> "Allowed · listener disconnected"
                            },connected && access) { listenerSettings(c) }
                            if (access && !connected) TextButton(onClick={ DotlyNotificationListener.sync(c) }) { Text("Reconnect listener") }
                            TestAlert(on,access)
                        }
                        if (Music.now!=null) MusicLink { tab=1 }
                        val d=IslandBus.device
                        if(d!=null) Sheet("Display") {
                            LineItem(Icons.Rounded.CenterFocusWeak,d.profileName,location(d)+"  ·  "+d.source,null) { tab=3 }
                        }
                        Hint("Tap the lower edge of the island to expand. Swipe sideways for a second activity. Tap outside to close.")
                    }
                    1 -> PlayerScreen(access)
                    2 -> ActivityScreen(rev)
                    3 -> FitScreen(rev)
                }
                Spacer(Modifier.height(6.dp))
            }
        }
        Row(Modifier.fillMaxWidth().padding(14.dp,8.dp).clip(CircleShape).background(Panel).padding(5.dp)) {
            pages.forEachIndexed { index,title ->
                val active=tab==index
                val tint=if(active) Color.Black else Mist
                Column(Modifier.weight(1f).clip(CircleShape).background(if(active) Color.White else Color.Transparent)
                    .clickable { tab=index }.padding(vertical=8.dp),horizontalAlignment=Alignment.CenterHorizontally) {
                    Icon(symbols[index],null,Modifier.size(21.dp),tint=tint)
                    Text(title,color=tint,fontSize=11.sp,fontWeight=FontWeight.Bold)
                }
            }
        }
    }
}

fun location(d: DeviceInfo): String {
    val custom=Prefs.str("anchor","Auto")
    return if (islandAnchor(d).below) "Floating" else if (custom!="Auto") custom else when(d.cutout) {
        CutoutKind.RIGHT_PUNCH -> "Right punch"
        CutoutKind.LEFT_PUNCH -> "Left punch"
        else -> "Centre punch"
    }
}
@Composable fun Hero() {
    val device=IslandBus.device ?: return
    val rev=IslandBus.version
    val spec=remember(device,rev) { islandAnchor(device) }
    val current=IslandBus.current
    val item=current ?: ActivityItem("music","music","Music preview","Start playback in your favourite app")
    var preview by remember { mutableStateOf(false) }
    val shade by animateColorAsState(when {
        current==null -> Color(0xFF492022)
        item.art!=null -> lerp(Color(dominantColor(item.art)),Color.Black,.45f)
        else -> lerp(hue(item),Base,.70f)
    },label="hero")
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(32.dp))
        .background(Brush.linearGradient(listOf(shade,Panel,Color(0xFF24242A)))).clickable { preview=!preview }
        .animateContentSize().padding(20.dp)) {
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween) {
            Caption(if(current==null) "ISLAND PREVIEW" else "ON YOUR ISLAND",Color.White)
            Caption(location(device).uppercase())
        }
        if(!preview) {
            BoxWithConstraints(Modifier.fillMaxWidth().height(114.dp)) {
                Canvas(Modifier.fillMaxSize()) {
                    val step=11.dp.toPx()
                    for (x in 0..(size.width/step).toInt()) for (y in 1..9)
                        drawCircle(Color.White.copy(.14f),.85.dp.toPx(),Offset(x*step,y*step))
                }
                val width=minOf((spec.shape.width/device.density).dp,maxWidth)
                val f=spec.shape
                val fraction=(f.x.toFloat()/(device.widthPx-f.width).coerceAtLeast(1)).coerceIn(0f,1f)
                Box(Modifier.align(Alignment.CenterStart).offset(x=(maxWidth-width)*fraction).width(width)) {
                    Compact(item,spec)
                }
            }
            Text(if(current==null) "Your island, in motion" else item.title,
                fontWeight=FontWeight.SemiBold,fontSize=21.sp,letterSpacing=(-.6).sp,maxLines=1,overflow=TextOverflow.Ellipsis)
            Text(if(current==null) "Tap to explore the preview" else item.subtitle.ifBlank { "Tap to expand" },
                color=Color.White.copy(.69f),fontSize=13.sp,maxLines=1,overflow=TextOverflow.Ellipsis)
        } else {
            Spacer(Modifier.height(12.dp))
            if (current?.kind=="music") {
                var lyrics by remember { mutableStateOf(false) }
                Player(lyrics,{lyrics=!lyrics})
            } else Box(Modifier.clip(RoundedCornerShape(22.dp)).background(Color.Black).padding(vertical=8.dp)) { Detail(item) }
            Text("Tap to close preview",fontSize=12.sp,color=Mist,modifier=Modifier.padding(top=12.dp))
        }
    }
}
@Composable fun Sheet(label: String,body: @Composable ColumnScope.()->Unit) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(26.dp)).background(Panel).padding(17.dp,15.dp),
        verticalArrangement=Arrangement.spacedBy(7.dp)) {
        Caption(label.uppercase())
        body()
    }
}
@Composable fun Hint(text: String) {
    Text(text,fontSize=13.sp,lineHeight=19.sp,color=Mist,modifier=Modifier.padding(horizontal=4.dp))
}
@Composable fun LineItem(icon: ImageVector,title: String,body: String,ok: Boolean?, action: ()->Unit) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable { action() }.padding(vertical=9.dp),
        verticalAlignment=Alignment.CenterVertically) {
        Icon(icon,null,Modifier.size(23.dp),tint=if(ok==false) Red else Color.White)
        Spacer(Modifier.width(13.dp))
        Column(Modifier.weight(1f)) {
            Text(title,fontSize=15.sp,fontWeight=FontWeight.SemiBold)
            if(body.isNotBlank()) Text(body,fontSize=12.sp,color=Mist,lineHeight=16.sp)
        }
        Icon(if(ok==true) Icons.Rounded.CheckCircle else Icons.Rounded.ChevronRight,null,Modifier.size(19.dp),
            tint=if(ok==true) Color(0xFF83DEAB) else Mist)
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
        if (!Prefs.feature("notification")) { report="Enable Notifications in Live to test alerts."; return }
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
@Composable fun MusicLink(open: ()->Unit) {
    val n=Music.now ?: return
    Sheet("Media session") { LineItem(Icons.Rounded.GraphicEq,n.title,n.artist,null,open) }
}
@Composable fun PlayerScreen(access: Boolean) {
    val c=LocalContext.current
    val n=Music.now
    val scope=rememberCoroutineScope()
    var lines by rememberSaveable { mutableStateOf(false) }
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
            if (raw!=null && Music.now?.title==n?.title) { Music.importLyrics(raw); lines=true }
            else IslandBus.error="Choose a timed lyrics file under 500,000 characters for this track."
        }
    }
    Text("Now playing",fontSize=29.sp,fontWeight=FontWeight.SemiBold,letterSpacing=(-1).sp)
    if(n==null) {
        Sheet("Music") {
            LineItem(Icons.Rounded.Headphones,when {
                !access -> "Allow notification access"
                !Prefs.feature("music") -> "Enable Music in Live"
                !IslandBus.running -> "Start the island"
                else -> "Waiting for playback"
            },"Play a track in WAVR, Spotify or another media app.",null) {
                if (!access) listenerSettings(c) else startIsland(c)
            }
        }
    } else {
        Player(lines,{lines=!lines},true)
        Sheet("Playback") {
            Hint(n.pkg+"  ·  "+ if (Music.queue.isEmpty()) "No queue shared by player" else "${Music.queue.size} queue items")
            if (Prefs.feature("lyrics")) {
                LineItem(Icons.Rounded.Lyrics,"Timed lyrics",Music.lyrics?.provider ?: "Load an LRC or TTML file for this song",null) {
                    picker.launch(arrayOf("*/*"))
                }
                Hint("Online matching sends song details to lrc.red and LRCLIB. Disable lyrics in Live to stop online lookup.")
            }
        }
    }
}

@Composable fun Option(icon: ImageVector,name: String,checked: Boolean,set: (Boolean)->Unit) {
    Row(Modifier.fillMaxWidth().clickable { set(!checked) },verticalAlignment=Alignment.CenterVertically) {
        Icon(icon,null,Modifier.size(20.dp),tint=Mist)
        Spacer(Modifier.width(12.dp))
        Text(name,fontSize=15.sp,modifier=Modifier.weight(1f))
        Switch(checked=checked,onCheckedChange=set,colors=SwitchDefaults.colors(checkedThumbColor=Color.White,
            checkedTrackColor=Red,uncheckedTrackColor=Color(0xFF2F3036),uncheckedBorderColor=Color.Transparent))
    }
}
@Composable fun ActivityScreen(revision: Int) {
    val c=LocalContext.current
    val scope=rememberCoroutineScope()
    val permission=rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { IslandBus.notifyChanged() }
    var status by remember { mutableStateOf("") }
    fun show(a: ActivityItem?) {
        if(a==null) { status="No data available. Check permissions or try again."; return }
        if(!Prefs.feature(a.kind)) { status="Enable "+a.kind+" below."; return }
        startIsland(c)
        IslandBus.showUntil=SystemClock.elapsedRealtime()+5000
        IslandBus.show(a,true)
        status=a.title+"  "+a.value
    }
    val items=IslandBus.items
    Sheet("Live activities  /  "+items.size) {
        if(items.isEmpty()) Hint("Play music or receive a notification to see it here.")
        items.forEach { a ->
            LineItem(glyph(a.kind),a.title,a.value.ifBlank { a.source },null) {
                IslandBus.showUntil=SystemClock.elapsedRealtime()+12000
                IslandBus.focus(a.id)
            }
        }
    }
    Sheet("Quick controls") {
        val shortcuts=listOf("battery" to "Battery","torch" to "Torch","dnd" to "Focus","hotspot" to "Hotspot",
            "calendar" to "Calendar","weather" to "Weather","timer" to "5 min","stopwatch" to "Stopwatch")
        shortcuts.chunked(4).forEach { group ->
            Row(horizontalArrangement=Arrangement.spacedBy(5.dp)) {
                group.forEach { (k,label) ->
                    Column(Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(Color.White.copy(.055f))
                        .clickable {
                            val perm=when(k) {
                                "calendar" -> Manifest.permission.READ_CALENDAR
                                "weather" -> Manifest.permission.ACCESS_COARSE_LOCATION
                                else -> null
                            }
                            if(perm!=null && c.checkSelfPermission(perm)!=PackageManager.PERMISSION_GRANTED) {
                                permission.launch(perm)
                                return@clickable
                            }
                            val app=c.applicationContext
                            when(k) {
                                "battery" -> show(Features.battery(app))
                                "torch" -> show(Features.torch(app))
                                "dnd" -> show(Features.dnd(app))
                                "hotspot" -> show(Features.hotspot(app))
                                "calendar" -> scope.launch { show(withContext(Dispatchers.IO) { Features.nextCalendar(app) }) }
                                "weather" -> scope.launch { show(withContext(Dispatchers.IO) { Features.weather(app) }) }
                                "timer","stopwatch" -> {
                                    startIsland(c)
                                    if (k=="timer") Clocks.timerStartPause() else Clocks.swStartPause()
                                    if (!(if(k=="timer") Clocks.timerRunning else Clocks.swRunning)) IslandBus.remove(k)
                                    IslandBus.showUntil=SystemClock.elapsedRealtime()+4500
                                    IslandBus.notifyChanged()
                                }
                            }
                        }.padding(vertical=13.dp),horizontalAlignment=Alignment.CenterHorizontally) {
                        Icon(glyph(k),null,Modifier.size(21.dp))
                        Spacer(Modifier.height(5.dp))
                        Text(if (k=="timer" && Clocks.timerRunning || k=="stopwatch" && Clocks.swRunning) "Pause" else label,
                            fontSize=10.sp,maxLines=1)
                    }
                }
            }
        }
        if(status.isNotEmpty()) Hint(status)
        if (Clocks.swElapsed()>0 || Clocks.timerLeft()!=Clocks.timerTotalMs) {
            TextButton(onClick={ Clocks.swReset(); Clocks.timerReset(); IslandBus.remove("timer"); IslandBus.remove("stopwatch"); IslandBus.notifyChanged() }) {
                Text("Reset clocks")
            }
        }
    }
    Sheet("Show on island") {
        listOf("music" to "Music","lyrics" to "Online lyrics","notification" to "Notifications","call" to "Calls",
            "navigation" to "Navigation","sports" to "Sports scores","trip" to "Rides & deliveries",
            "download" to "Downloads","alarm" to "Alarms","timer" to "Timers","stopwatch" to "Stopwatch",
            "battery" to "Charging & battery","ringer" to "Sound mode","audio" to "Headphones",
            "bluetooth" to "Bluetooth","airplane" to "Flight mode").forEach { (k,title) ->
            Option(glyph(k),title,Prefs.feature(k)) { enabled ->
                Prefs.setBool("feat_$k",enabled)
                if (!enabled) IslandBus.clear(k)
                if (k=="lyrics" && !enabled) IslandBus.lyricsOpen=false
                Music.poll(c)
                if (enabled) DotlyNotificationListener.sync(c)
                IslandBus.notifyChanged()
            }
        }
    }
    val apps=(IslandBus.sources.keys + Prefs.blockedApps()).sorted()
    if (apps.isNotEmpty()) Sheet("Notification sources") {
        var opened by remember { mutableStateOf(false) }
        LineItem(Icons.Rounded.FilterList,"Choose apps","Recent sources and muted apps",null) { opened=!opened }
        if(opened) apps.forEach { pkg ->
            Option(Icons.Rounded.Apps,IslandBus.sources[pkg] ?: pkg,Prefs.bool("app_$pkg")) { enabled ->
                Prefs.setBool("app_$pkg",enabled)
                if (!enabled) IslandBus.mute(pkg) else DotlyNotificationListener.sync(c)
                Music.poll(c)
                IslandBus.notifyChanged()
            }
        }
    }
    Sheet("Privacy & system") {
        Option(Icons.Rounded.ViewAgenda,"Expand incoming alerts",Prefs.bool("banner")) {
            Prefs.setBool("banner",it); IslandBus.notifyChanged()
        }
        Option(Icons.Rounded.VisibilityOff,"Hide message content",Prefs.bool("private",false)) {
            Prefs.setBool("private",it); IslandBus.clear("notification"); IslandBus.notifyChanged()
        }
        Option(Icons.Rounded.Videocam,"System notices",Prefs.bool("showSystem",false)) {
            Prefs.setBool("showSystem",it); IslandBus.clear("system"); IslandBus.notifyChanged()
        }
        Hint("Includes screen recording. These notices stay behind playback.")
        Option(Icons.Rounded.PowerSettingsNew,"Start on boot",Prefs.bool("startOnBoot")) {
            Prefs.setBool("startOnBoot",it); IslandBus.notifyChanged()
        }
    }
}
@Composable fun FitScreen(revision: Int) {
    val c=LocalContext.current
    val d=IslandBus.device ?: return
    val a=islandAnchor(d)
    val f=a.shape
    if (!IslandBus.running) Button(onClick={startIsland(c)}) { Text("Start island to fit camera") }
    Sheet("Camera  /  "+location(d)) {
        Hint(d.profileName+"   ·   "+d.source)
        Hint("Camera centre  "+d.cutoutCenterX+", "+d.cutoutCenterY+" px     •     Pill  "+f.width+" × "+f.height+" px")
        Row(Modifier.fillMaxWidth().clip(CircleShape).background(Base).padding(4.dp)) {
            listOf("Auto","Left","Centre","Right").forEach { choice ->
                val selected=choice==Prefs.str("anchor","Auto")
                Box(Modifier.weight(1f).clip(CircleShape).background(if(selected) Color.White else Color.Transparent)
                    .clickable { Prefs.setStr("anchor",choice); IslandBus.notifyChanged() }.padding(vertical=12.dp),
                    contentAlignment=Alignment.Center) { Text(choice,fontSize=12.sp,color=if(selected) Color.Black else Mist) }
            }
        }
        Option(Icons.Rounded.SwipeDown,"Float below status bar",Prefs.bool("floating",false)) {
            Prefs.setBool("floating",it); IslandBus.notifyChanged()
        }
        Hint("Use this if Android takes taps near the camera. Wide notches and landscape use floating mode automatically.")
    }
    Sheet("Fine adjustment") {
        Adjustment("Horizontal","cameraX",Prefs.offsetX,-64,64)
        Adjustment("Vertical","cameraY",Prefs.offsetY,-24,58)
        Adjustment("Width","cameraScale",Prefs.widthScale,85,148,"%")
        Adjustment("Height","cameraHeight",Prefs.heightDp,24,46)
        Adjustment("Roundness","radiusDp",Prefs.radiusDp,6,28)
        Adjustment("Animation","animMs",Prefs.animMs,180,460," ms")
        OutlinedButton(onClick={
            mapOf("cameraX" to 0,"cameraY" to 0,"cameraScale" to 100,"cameraHeight" to 30,"radiusDp" to 28,"animMs" to 300)
                .forEach { (k,v) -> Prefs.setInt(k,v) }
            Prefs.setStr("anchor","Auto"); Prefs.setBool("floating",false); IslandBus.notifyChanged()
        },modifier=Modifier.fillMaxWidth()) { Text("Reset to auto",color=Color.White) }
    }
    Sheet("Idle") {
        Option(Icons.Rounded.RadioButtonChecked,"Keep pill when idle",Prefs.bool("idle",false)) {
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
