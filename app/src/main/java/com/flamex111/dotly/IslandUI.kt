package com.flamex111.dotly

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.*
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*

@Composable fun IslandSurface(anchor: Anchor,frame: Pose,measure: (Int)->Unit) {
    val dp=anchor.density
    val inset=if(anchor.below) 0.dp else ((anchor.bar-anchor.shape.y).coerceAtLeast(0)/dp).dp
    val item=IslandBus.current
    val second=IslandBus.items.getOrNull(1)
    val haptic=LocalHapticFeedback.current
    fun open(id: String?) {
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        if(id==null) IslandBus.show(ActivityItem("ready","ready","Dotly","No live activities"),ttl=3000)
        IslandBus.focus(id ?: "ready")
    }
    val w=(frame.width/dp).dp
    val h=(frame.height/dp).dp
    val full=(frame.finalWidth/dp).dp
    val shape=RoundedCornerShape(minOf(32.dp,w/2,h/2))
    val shell=Modifier.absoluteOffset(x=(frame.left/dp).dp).size(w,h)
    if(frame.open || anchor.banner) {
        Box(shell.clip(shape).background(Base).border(1.dp,Hairline,shape)) {
            if(item==null) return@Box
            val content=Modifier.requiredWidth(full).align(Alignment.TopCenter)
                .alpha(((frame.progress-.28f)/.72f).coerceIn(0f,1f))
            if(frame.open) {
                Column(content.wrapContentHeight(Alignment.Top,unbounded=true)
                    .heightIn(max=((frame.maxHeight/dp).dp-inset).coerceAtLeast(80.dp)+inset)
                    .padding(top=inset).verticalScroll(rememberScrollState())) {
                    Expanded(item,IslandBus.lyricsOpen,{IslandBus.toggleLyrics()},
                        {IslandBus.collapse()},Modifier.onSizeChanged { measure(it.height) })
                }
            } else Row(content.fillMaxHeight().clickable { open(item.id) }
                .padding(top=inset).padding(horizontal=16.dp),verticalAlignment=Alignment.CenterVertically) {
                Cover(item,38.dp)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Label(item.title,15,bold=true)
                    Label(item.subtitle.ifBlank { item.source },13,Mist)
                }
                Glyph("down",20.dp,Lime)
            }
        }
    } else CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        val left=anchor.satellite<0
        val side=(anchor.shape.height/dp).dp
        val closed=frame.progress>=1f
        val height=if(closed) side else side+(h-side)*(1-frame.progress)
        Box(shell.semantics { contentDescription="Expand island" }.clickable { open(item?.id) }) {
            if(!closed) Box(Modifier.fillMaxWidth().height(height).clip(shape).background(Base))
            Box(Modifier.align(if(!closed) Alignment.TopCenter else if(left) Alignment.TopEnd else Alignment.TopStart)
                .width((anchor.shape.width/dp).dp).alpha(frame.progress)) { Compact(item,anchor) }
            if(second!=null && anchor.satellite!=0) {
                Box(Modifier.align(if(left) Alignment.TopStart else Alignment.TopEnd).fillMaxHeight().width(side)
                    .alpha(frame.progress).clickable(onClickLabel=second.title) { open(second.id) }) {
                    Box(Modifier.size(side).clip(CircleShape).background(Base),contentAlignment=Alignment.Center) {
                        Cover(second,minOf(19.dp,side-6.dp))
                    }
                }
            }
        }
    }
}

@Composable fun Expanded(item: ActivityItem,lyrics: Boolean,toggle: ()->Unit,close: ()->Unit,
                         modifier: Modifier=Modifier,openPlayer: (()->Unit)?=null) {
    Box(modifier.fillMaxWidth().background(Color(0xFF0D0F11))) {
        Atmosphere(item.art,Modifier.matchParentSize(),intense=true)
        Column(Modifier.fillMaxWidth()) {
            Box(Modifier.fillMaxWidth().height(24.dp).semantics { contentDescription="Collapse island" }
                .clickable(onClick=close).pointerInput(Unit) {
                    var dy=0f
                    detectVerticalDragGestures(onDragStart={dy=0f},onDragEnd={if(dy < -8.dp.toPx()) close()}) {
                        change,delta -> change.consume(); dy+=delta
                    }
                },contentAlignment=Alignment.Center) {
                Box(Modifier.size(34.dp,3.dp).background(Ink.copy(.36f),CircleShape))
            }
            key(item.id) {
                if(item.kind=="music") MusicBody(lyrics,toggle,openPlayer=openPlayer)
                else Detail(item)
            }
            if(openPlayer==null && IslandBus.items.size>1) ActivityRail(item) { IslandBus.focus(it) }
            Spacer(Modifier.height(7.dp))
        }
    }
}

@Composable fun ActivityRail(current: ActivityItem,onSelect: (String)->Unit) {
    val items=IslandBus.items
    val state=rememberScrollState()
    LaunchedEffect(current.id) { state.animateScrollTo(0) }
    Row(Modifier.fillMaxWidth().horizontalScroll(state).padding(horizontal=15.dp,vertical=6.dp),
        horizontalArrangement=Arrangement.spacedBy(8.dp)) {
        items.forEach { a ->
            val active=current.id==a.id
            Row(Modifier.clip(CircleShape).background(if(active) Lime.copy(.12f) else Ink.copy(.07f))
                .then(if(active) Modifier else Modifier.clickable { onSelect(a.id) })
                .heightIn(min=40.dp).padding(horizontal=12.dp),verticalAlignment=Alignment.CenterVertically) {
                Glyph(a.icon,16.dp,if(active) Lime else Ink)
                Spacer(Modifier.width(6.dp))
                Label(a.value.ifBlank { a.title },12,if(active) Lime else Ink,modifier=Modifier.widthIn(max=110.dp))
            }
        }
    }
}

@Composable fun Compact(a: ActivityItem?,anchor: Anchor) {
    val f=anchor.shape
    val density=anchor.density
    val shape=RoundedCornerShape(Prefs.radiusDp.dp)
    val narrowLeft=f.gapStart/density < 27
    val narrowRight=(f.width-f.gapEnd)/density < 27
    val secondary=IslandBus.items.getOrNull(1)
    val tint=Lime
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Box(Modifier.fillMaxWidth().height((f.height/density).dp).clip(shape).background(Color.Black)) {
            @Composable fun left() {
                if (a==null) Box(Modifier.size(6.dp).clip(CircleShape).background(Lime))
                else Cover(a, minOf(20.dp,(f.height/density).dp-6.dp))
            }
            @Composable fun right() {
                when {
                    a==null -> Box(Modifier.size(5.dp).clip(CircleShape).background(Color.White.copy(.55f)))
                    a.kind=="music" -> PulseBars(Music.now?.playing==true)
                    a.value.isNotBlank() -> Text(a.value.take(5),fontSize=10.sp,maxLines=1,
                        fontWeight=FontWeight.Bold,color=tint,letterSpacing=(-.2).sp)
                    a.kind=="notification" || a.kind=="trip" -> Glyph("bell",18.dp,Lime)
                    else -> Glyph(a.icon,18.dp,Lime)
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
                .size(5.dp).clip(CircleShape).background(Lime))
        }
    }
}

@Composable fun Detail(a: ActivityItem) {
    Column(Modifier.fillMaxWidth().padding(horizontal=19.dp,vertical=8.dp),
        verticalArrangement=Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment=Alignment.CenterVertically) {
            Cover(a,42.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Caption(a.source.ifBlank { if(a.kind=="timer" || a.kind=="stopwatch") "CLOCK" else "DEVICE" }.uppercase(),Lime)
                Text(a.title,fontSize=17.sp,fontWeight=FontWeight.SemiBold,maxLines=2,overflow=TextOverflow.Ellipsis)
            }
            if(a.value.isNotBlank() && a.kind!="timer" && a.kind!="stopwatch") {
                Label(a.value,21,Ink,true,Modifier.widthIn(max=104.dp))
            }
        }
        if(a.kind=="sports") ScoreDetails(a,Lime)
        else {
            if(a.value.isNotBlank() && (a.kind=="timer" || a.kind=="stopwatch"))
                Text(a.value,fontFamily=FontFamily.Monospace,fontSize=40.sp,letterSpacing=(-2).sp)
            if(a.subtitle.isNotBlank()) Text(a.subtitle,fontSize=15.sp,lineHeight=21.sp,color=Ink.copy(.85f))
            if(a.detail.isNotBlank()) Text(a.detail,fontSize=14.sp,lineHeight=20.sp,color=Mist)
        }
        a.progress?.let { p ->
            Box(Modifier.fillMaxWidth().height(4.dp).background(Hairline,CircleShape)) {
                Box(Modifier.fillMaxWidth(p.coerceIn(0f,1f)).fillMaxHeight().background(Lime,CircleShape))
            }
        }
        if(a.actions.isNotEmpty()) Row(Modifier.horizontalScroll(rememberScrollState()).padding(top=4.dp),
            horizontalArrangement=Arrangement.spacedBy(7.dp)) {
            a.actions.forEachIndexed { i,(name,act) ->
                Action(name,primary=i==0) {
                    runCatching { act() }.onFailure { IslandBus.error="Action unavailable." }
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
