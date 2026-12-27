package com.flamex111.dotly

import android.graphics.Bitmap
import android.media.AudioManager
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.*
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.*
import androidx.compose.ui.text.font.*
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import kotlinx.coroutines.delay
import kotlin.math.sin

val Red = Color(0xFFFF493F)
val Mist = Color(0xFFAFB0B9)
val Ice = Color(0xFF78E2FC)
val Panel = Color(0xFF161618)
val Base = Color(0xFF080809)

@Composable fun DotlyTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme=darkColorScheme(primary=Red,onPrimary=Color.Black,
        background=Base,surface=Panel,onSurface=Color.White,onBackground=Color.White)) {
        CompositionLocalProvider(LocalContentColor provides Color.White) { content() }
    }
}
fun glyph(kind: String): ImageVector = when (kind) {
    "music" -> Icons.Rounded.MusicNote
    "call" -> Icons.Rounded.Call
    "timer" -> Icons.Rounded.HourglassBottom
    "stopwatch" -> Icons.Rounded.Timer
    "battery" -> Icons.Rounded.BatteryChargingFull
    "navigation" -> Icons.Rounded.NearMe
    "sports" -> Icons.Rounded.SportsCricket
    "trip" -> Icons.Rounded.LocalShipping
    "alarm" -> Icons.Rounded.Alarm
    "download" -> Icons.Rounded.Download
    "lyrics" -> Icons.Rounded.Lyrics
    "bluetooth" -> Icons.Rounded.Bluetooth
    "audio" -> Icons.Rounded.Headphones
    "airplane" -> Icons.Rounded.Flight
    "torch" -> Icons.Rounded.FlashlightOn
    "weather" -> Icons.Rounded.WbSunny
    "calendar" -> Icons.Rounded.CalendarMonth
    "dnd" -> Icons.Rounded.DoNotDisturbOn
    "hotspot" -> Icons.Rounded.WifiTethering
    "ringer" -> Icons.Rounded.Vibration
    else -> Icons.Rounded.Notifications
}
fun hue(a: ActivityItem?): Color = when(a?.kind) {
    "music","navigation","download" -> Ice
    "call","battery","trip" -> Color(0xFF68EBA9)
    "sports","timer","stopwatch","alarm" -> Color(0xFFFFBB64)
    else -> Red
}

@Composable fun Mark(modifier: Modifier) {
    Image(painterResource(R.drawable.dotly_mark),null,modifier)
}
@Composable fun Caption(value: String, color: Color = Mist) {
    Text(value,color=color,fontSize=10.sp,letterSpacing=1.2.sp,fontFamily=FontFamily.Monospace,
        fontWeight=FontWeight.SemiBold,maxLines=1,overflow=TextOverflow.Ellipsis)
}
@Composable fun Cover(item: ActivityItem?, size: Dp) {
    val shape=RoundedCornerShape(size*.25f)
    val art=item?.art
    if (art!=null && !art.isRecycled) {
        Image(art.asImageBitmap(),null,Modifier.size(size).clip(shape),contentScale=ContentScale.Crop)
    } else {
        Box(Modifier.size(size).clip(shape).background(hue(item).copy(.13f)),contentAlignment=Alignment.Center) {
            Icon(glyph(item?.kind.orEmpty()),null,Modifier.size(size*.68f),tint=hue(item))
        }
    }
}
@Composable fun PulseBars(playing: Boolean, color: Color, modifier: Modifier = Modifier) {
    val phase = if (playing) rememberInfiniteTransition(label="levels").animateFloat(
        0f,6.2832f,infiniteRepeatable(tween(1120,easing=LinearEasing)),label="phase") else null
    Canvas(modifier.size(21.dp,17.dp)) {
        val step=size.width/5
        repeat(5) { i ->
            val power=if (phase==null) .22f else .56f+.37f*sin(phase.value*(2+i%3)+i*1.8f)
            val radius=step*.305f
            val barH=(size.height*power).coerceAtLeast(2*radius)
            drawRoundRect(lerp(color,Color.White,i*.19f),Offset(step*(i+.5f)-radius,(size.height-barH)/2),
                Size(radius*2,barH),CornerRadius(radius))
        }
    }
}

@Composable fun IslandSurface(anchor: Anchor) {
    val item=IslandBus.current
    val haptics=LocalHapticFeedback.current
    val expanded=IslandBus.expanded
    val revision=IslandBus.version
    if (!expanded) {
        Box(Modifier.fillMaxSize().clickable(onClickLabel="Expand island") {
            if (item!=null) {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                IslandBus.focus()
            } else {
                IslandBus.show(ActivityItem("ready","ready","Dotly","No live activities"),ttl=3000)
                IslandBus.focus("ready")
            }
        }) {
            val second=IslandBus.items.getOrNull(1)
            if (anchor.banner && item!=null) {
                val top=((anchor.bar-anchor.shape.y).coerceAtLeast(0)/anchor.density).dp
                Row(Modifier.fillMaxSize().clip(RoundedCornerShape(28.dp)).background(Color.Black)
                    .padding(top=top).padding(horizontal=17.dp),verticalAlignment=Alignment.CenterVertically) {
                    Cover(item,34.dp)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(item.title,maxLines=1,overflow=TextOverflow.Ellipsis,fontSize=15.sp,fontWeight=FontWeight.Bold)
                        Text(item.subtitle.ifEmpty { item.source },maxLines=1,overflow=TextOverflow.Ellipsis,fontSize=13.sp,color=Mist)
                    }
                    Icon(Icons.Rounded.ExpandMore,"More",tint=Mist)
                }
            } else if (second==null || anchor.satellite==0) Compact(item,anchor)
            else CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                val left=anchor.satellite<0
                val side=(anchor.shape.height/anchor.density).dp
                Box(Modifier.align(if (left) Alignment.TopEnd else Alignment.TopStart)
                    .width((anchor.shape.width/anchor.density).dp)) { Compact(item,anchor) }
                Box(Modifier.align(if (left) Alignment.TopStart else Alignment.TopEnd)
                    .fillMaxHeight().width(side).clickable(onClickLabel=second.title) { IslandBus.focus(second.id) }) {
                    Box(Modifier.size(side).clip(CircleShape).background(Color.Black),contentAlignment=Alignment.Center) {
                        Cover(second,minOf(19.dp,side-6.dp))
                    }
                }
            }
        }
    } else {
        val inset = if (anchor.below) 0.dp else ((anchor.bar-anchor.shape.y).coerceAtLeast(0)/anchor.density).dp
        Box(Modifier.fillMaxSize().clip(RoundedCornerShape(31.dp)).background(Color.Black)) {
            Column(Modifier.fillMaxSize().padding(top=inset).verticalScroll(rememberScrollState())) {
                Handle()
                if (item?.kind=="music") {
                    Player(IslandBus.lyricsOpen,{ IslandBus.toggleLyrics() })
                } else if (item!=null) Detail(item)
                if (IslandBus.items.size>1) {
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(12.dp,3.dp),
                        horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                        IslandBus.items.forEach { a ->
                            Row(Modifier.clip(CircleShape).background(if (a==item) Color.White.copy(.16f) else Panel)
                                .clickable { IslandBus.focus(a.id) }.padding(12.dp,7.dp),
                                verticalAlignment=Alignment.CenterVertically) {
                                Icon(glyph(a.kind),null,Modifier.size(16.dp),tint=hue(a))
                                Spacer(Modifier.width(5.dp))
                                Text(a.title.take(18),fontSize=12.sp,maxLines=1)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable fun Handle() {
    Box(Modifier.fillMaxWidth().height(20.dp).clickable(onClickLabel="Collapse") { IslandBus.collapse() }
        .pointerInput(Unit) {
            var dy=0f
            detectVerticalDragGestures(onDragStart={dy=0f},onDragEnd={if (dy < -8.dp.toPx()) IslandBus.collapse()}) {
                change,delta -> change.consume(); dy+=delta
            }
        },contentAlignment=Alignment.Center) {
        Box(Modifier.size(32.dp,3.dp).clip(CircleShape).background(Color.White.copy(.32f)))
    }
}

@Composable fun Compact(a: ActivityItem?,anchor: Anchor) {
    val f=anchor.shape
    val density=anchor.density
    val shape=RoundedCornerShape(Prefs.radiusDp.dp)
    val narrowLeft=f.gapStart/density < 27
    val narrowRight=(f.width-f.gapEnd)/density < 27
    val secondary=IslandBus.items.getOrNull(1)
    val tint=remember(a?.art,a?.kind) { if(a?.kind=="music" && a.art!=null)
        lerp(Color(dominantColor(a.art)),Ice,.55f) else hue(a) }
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Box(Modifier.fillMaxWidth().height((f.height/density).dp).clip(shape).background(Color.Black)) {
            @Composable fun left() {
                if (a==null) Box(Modifier.size(6.dp).clip(CircleShape).background(Red))
                else Cover(a, minOf(20.dp,(f.height/density).dp-6.dp))
            }
            @Composable fun right() {
                when {
                    a==null -> Box(Modifier.size(5.dp).clip(CircleShape).background(Color.White.copy(.55f)))
                    a.kind=="music" -> PulseBars(Music.now?.playing==true,tint)
                    a.value.isNotBlank() -> Text(a.value.take(5),fontSize=10.sp,maxLines=1,
                        fontWeight=FontWeight.Bold,color=tint,letterSpacing=(-.2).sp)
                    a.kind=="notification" || a.kind=="trip" -> Icon(Icons.Rounded.MoreHoriz,null,Modifier.size(20.dp),tint=tint)
                    else -> Icon(glyph(a.kind),null,Modifier.size(18.dp),tint=tint)
                }
            }
            if (anchor.below || narrowLeft || narrowRight) {
                val leftPad=if (!anchor.below && narrowLeft) (f.gapEnd/density).dp else 0.dp
                val rightPad=if (!anchor.below && narrowRight) ((f.width-f.gapStart)/density).dp else 0.dp
                Row(Modifier.fillMaxSize().padding(start=leftPad,end=rightPad),
                    verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.SpaceEvenly) {
                    left(); right()
                }
            } else {
                Box(Modifier.align(Alignment.CenterStart).width((f.gapStart/density).dp),contentAlignment=Alignment.Center) { left() }
                Box(Modifier.align(Alignment.CenterEnd).width(((f.width-f.gapEnd)/density).dp),contentAlignment=Alignment.Center) { right() }
            }
            if (secondary!=null && anchor.satellite==0) Box(Modifier.align(Alignment.BottomEnd).padding(5.dp,3.dp)
                .size(5.dp).clip(CircleShape).background(hue(secondary)))
        }
    }
}

@Composable fun Detail(a: ActivityItem) {
    val tint=hue(a)
    Column(Modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(Color.Black,tint.copy(.14f))))
        .padding(horizontal=18.dp,vertical=6.dp),verticalArrangement=Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment=Alignment.CenterVertically) {
            Cover(a,36.dp)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Caption(a.source.ifEmpty { a.kind }.uppercase(),tint)
                Text(a.title,fontSize=16.sp,fontWeight=FontWeight.Bold,maxLines=2,overflow=TextOverflow.Ellipsis)
            }
            if (a.value.isNotEmpty()) Text(a.value,color=tint,fontSize=20.sp,fontWeight=FontWeight.Bold)
        }
        if (a.kind=="sports") {
            ScoreDetails(a,tint)
        } else {
            if (a.subtitle.isNotBlank()) Text(a.subtitle,fontSize=14.sp,lineHeight=18.sp,color=Color.White.copy(.85f))
            if (a.detail.isNotBlank()) Text(a.detail,fontSize=13.sp,lineHeight=18.sp,color=Mist)
        }
        a.progress?.let { LinearProgressIndicator(progress={it},modifier=Modifier.fillMaxWidth(),color=tint,trackColor=Panel) }
        if (a.actions.isNotEmpty()) Row(Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement=Arrangement.spacedBy(7.dp)) {
            a.actions.forEach { (name,act) ->
                TextButton(onClick={ runCatching { act() }.onFailure { IslandBus.error="Action unavailable." } },
                    colors=ButtonDefaults.textButtonColors(containerColor=Color.White.copy(.11f),contentColor=Color.White)) {
                    Text(name,modifier=Modifier.padding(horizontal=5.dp))
                }
            }
        }
    }
}

@Composable fun MediaButton(icon: ImageVector, title: String, hero: Boolean=false, action: ()->Unit) {
    IconButton(onClick=action,modifier=Modifier.size(44.dp).clip(CircleShape)
        .background(if(hero) Color.White.copy(.21f) else Color.Transparent)) {
        Icon(icon,title,Modifier.size(if(hero) 30.dp else 23.dp),tint=Color.White)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable fun Player(linesOpen: Boolean, toggleLines: () -> Unit, full: Boolean=false) {
    val n=Music.now ?: return
    val a=IslandBus.items.firstOrNull { it.kind=="music" }
    val ctx=LocalContext.current
    val shade=remember(n.art) { Color(dominantColor(n.art)) }
    val tint by animateColorAsState(lerp(shade,Color.Black,.42f),tween(420),label="album")
    val bright=if (shade.red>shade.blue+.08f) lerp(shade,Color(0xFFFFD4AF),.72f) else lerp(shade,Ice,.76f)
    val pos by produceState(Music.position(),n.title,n.playing,n.positionMs) {
        do { value=Music.position(); delay(if(linesOpen) 80 else 350) } while (n.playing)
    }
    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(25.dp)).background(Color.Black)) {
        n.art?.let { cover ->
            Image(cover.asImageBitmap(),null,Modifier.matchParentSize().alpha(.33f).blur(36.dp),contentScale=ContentScale.Crop)
        }
        Column(Modifier.fillMaxWidth().background(Brush.linearGradient(listOf(tint.copy(.91f),
            Color.Black.copy(.55f),tint.copy(.64f)))).padding(horizontal=16.dp,vertical=7.dp)) {
            Row(Modifier.fillMaxWidth().height(42.dp),verticalAlignment=Alignment.CenterVertically) {
                Cover(a,36.dp)
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(n.title,maxLines=1,overflow=TextOverflow.Ellipsis,fontWeight=FontWeight.Bold,fontSize=15.sp)
                    Text(n.artist,maxLines=1,overflow=TextOverflow.Ellipsis,color=Color.White.copy(.78f),fontSize=12.sp)
                }
                if (Prefs.feature("lyrics")) {
                    Text(if (linesOpen) "Player" else "Lyrics",fontSize=12.sp,fontWeight=FontWeight.Bold,
                        color=bright,modifier=Modifier.clip(CircleShape).background(Color.Black.copy(.32f))
                            .clickable { toggleLines() }.padding(12.dp,8.dp))
                } else PulseBars(n.playing,bright)
            }
            if (linesOpen) LyricsPane(pos,bright,if(full) 320.dp else 163.dp)
            var drag by remember(n.title) { mutableStateOf<Float?>(null) }
            val dur=n.durationMs.coerceAtLeast(1)
            val progress=drag ?: (pos.toFloat()/dur).coerceIn(0f,1f)
            Row(Modifier.height(32.dp),verticalAlignment=Alignment.CenterVertically) {
                Text(Clocks.fmt((dur*progress).toLong()),fontSize=10.sp)
                Box(Modifier.weight(1f).padding(horizontal=7.dp),contentAlignment=Alignment.Center) {
                    if (Music.canSeek && dur>1) {
                        CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides 0.dp) {
                            Slider(value=progress,onValueChange={drag=it},onValueChangeFinished={
                                drag?.let { Music.seekTo((it*dur).toLong()) }; drag=null
                            },modifier=Modifier.height(28.dp),colors=SliderDefaults.colors(
                                thumbColor=Color.White,activeTrackColor=Color.White,inactiveTrackColor=Color.White.copy(.22f)),
                                thumb={Box(Modifier.size(8.dp).clip(CircleShape).background(Color.White))},
                                track={LinearProgressIndicator(progress={progress},modifier=Modifier.fillMaxWidth().height(3.dp),
                                    color=Color.White,trackColor=Color.White.copy(.22f))})
                        }
                    } else LinearProgressIndicator(progress={progress},modifier=Modifier.fillMaxWidth().height(3.dp),
                        color=Color.White,trackColor=Color.White.copy(.22f))
                }
                Text(if (dur>1) "−"+Clocks.fmt((dur*(1-progress)).toLong()) else "LIVE",fontSize=10.sp)
            }
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween,verticalAlignment=Alignment.CenterVertically) {
                if (Music.canRate) MediaButton(if (Music.loved) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,"Favourite") { Music.heart() }
                else Box(Modifier.size(44.dp),contentAlignment=Alignment.Center) { PulseBars(n.playing,bright) }
                MediaButton(Icons.Rounded.SkipPrevious,"Previous") { Music.prev() }
                MediaButton(if(n.playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,"Play or pause",true) { Music.toggle() }
                MediaButton(Icons.Rounded.SkipNext,"Next") { Music.next() }
                MediaButton(Icons.Rounded.VolumeUp,"Volume") {
                    ctx.getSystemService(AudioManager::class.java).adjustStreamVolume(AudioManager.STREAM_MUSIC,
                        AudioManager.ADJUST_SAME,AudioManager.FLAG_SHOW_UI)
                }
            }
            if (!linesOpen && Music.queue.isNotEmpty()) QueueRow(bright)
        }
    }
}

@Composable fun QueueRow(tint: Color) {
    val queue=Music.queue
    val list=rememberLazyListState()
    LaunchedEffect(Music.activeId,queue) {
        val index=queue.indexOfFirst { it.queueId==Music.activeId }
        if (index>=0) list.scrollToItem(maxOf(0,index-1))
    }
    LazyRow(Modifier.fillMaxWidth().height(60.dp),state=list,verticalAlignment=Alignment.CenterVertically,
        horizontalArrangement=Arrangement.spacedBy(8.dp)) {
        items(queue) { q ->
            val caption=q.description.title?.toString().orEmpty()
            val art=q.description.iconBitmap
            Box(Modifier.size(46.dp).clip(RoundedCornerShape(11.dp)).background(Color.Black.copy(.28f))
                .border(1.5.dp,if(q.queueId==Music.activeId) tint else Color.Transparent,RoundedCornerShape(11.dp))
                .clickable(enabled=Music.canQueue) { Music.jump(q.queueId) }.padding(2.dp),contentAlignment=Alignment.Center) {
                if (art!=null) Image(art.asImageBitmap(),caption,Modifier.fillMaxSize().clip(RoundedCornerShape(9.dp)),contentScale=ContentScale.Crop)
                else Text(caption,fontSize=10.sp,maxLines=2,lineHeight=12.sp,overflow=TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable fun LyricsPane(pos: Long,tint: Color,height: Dp) {
    val result=Music.lyrics
    Box(Modifier.fillMaxWidth().height(height).padding(vertical=8.dp),contentAlignment=Alignment.CenterStart) {
        when {
            Music.lyricsLoading -> Text("Finding lyrics…",color=Mist)
            result==null -> Column {
                Text("No matching lyrics",fontWeight=FontWeight.Bold)
                Text("Retry or load a timed file in Dotly’s Player.",fontSize=12.sp,color=Mist)
                TextButton(onClick={Music.retry()}) { Text("Retry",color=tint) }
            }
            !result.synced -> Text(result.plain.orEmpty(),Modifier.verticalScroll(rememberScrollState()))
            else -> {
                val lines=result.lines
                val index=Lyrics.currentIndex(lines,pos)
                val state=rememberLazyListState()
                LaunchedEffect(index,lines) {
                    if (index>=0) state.animateScrollToItem(index)
                }
                LazyColumn(Modifier.fillMaxSize(),state=state,verticalArrangement=Arrangement.spacedBy(10.dp),
                    contentPadding=PaddingValues(top=height*.26f,bottom=height*.6f)) {
                    itemsIndexed(lines) { i,line ->
                        val active=i==index
                        val styled=buildAnnotatedString {
                            append(line.text)
                            if (active && line.wordSynced) {
                                var p=0
                                for (word in line.words) {
                                    val start=line.text.indexOf(word.text,p)
                                    if (start<0) continue
                                    p=start+word.text.length
                                    val end=start+word.charsSungAt(pos).toInt().coerceIn(0,word.text.length)
                                    if(end>start) addStyle(SpanStyle(color=tint),start,end)
                                }
                            }
                        }
                        Text(styled,Modifier.clickable(enabled=Music.canSeek) { Music.seekTo(line.timeMs) },
                            color=when { !active -> Color.White.copy(.44f); line.wordSynced -> Color.White; else -> tint },
                            fontSize=if (active) 18.sp else 15.sp,lineHeight=21.sp,fontWeight=FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}

@Composable private fun ScoreDetails(a: ActivityItem,tint: Color) {
    val lines=remember(a.subtitle,a.detail) {
        (a.detail.ifBlank { a.subtitle }).lines().filter { it.isNotBlank() }
    }
    if(lines.size<=1) {
        Text(a.subtitle.ifBlank { a.detail },fontSize=15.sp)
        if(a.detail.isNotBlank() && a.subtitle.isNotBlank()) Text(a.detail,color=Mist,fontSize=13.sp)
        return
    }
    var detail by remember(a.id) { mutableStateOf(false) }
    Row(horizontalArrangement=Arrangement.spacedBy(6.dp)) {
        listOf("Match","Scorecard").forEachIndexed { i,name ->
            val selected=detail==(i==1)
            Text(name,color=if(selected) Color.Black else Color.White,fontSize=12.sp,fontWeight=FontWeight.Bold,
                modifier=Modifier.clip(CircleShape).background(if(selected) tint else Color.White.copy(.1f))
                    .clickable { detail=i==1 }.padding(13.dp,6.dp))
        }
    }
    if (detail) lines.forEach { line ->
        Text(line,fontSize=13.sp,fontFamily=FontFamily.Monospace)
    } else Text(a.subtitle.ifBlank { lines.first() },fontSize=14.sp)
}
