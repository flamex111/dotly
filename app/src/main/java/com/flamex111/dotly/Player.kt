package com.flamex111.dotly

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.media.AudioManager
import android.net.Uri
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.*
import androidx.compose.ui.text.font.*
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import kotlinx.coroutines.*
import kotlin.math.*

@Composable private fun playbackTime(n: NowPlaying,fast: Boolean): State<Long> =
    produceState(Music.position(),n,fast) {
        do {
            value=Music.position()
            delay(if(fast) 48L else 120L)
        } while(n.playing)
    }

@Composable fun MusicBody(lines: Boolean, toggle: ()->Unit, full: Boolean=false, openPlayer: (()->Unit)?=null, importer: (()->Unit)?=null) {
    val n=Music.now ?: return
    val item=IslandBus.items.firstOrNull { it.kind=="music" }
    val time=playbackTime(n,lines)
    val ctx=LocalContext.current
    val lyricsEnabled=Prefs.feature("lyrics") || Music.lyrics!=null || full
    val show=lyricsEnabled && lines
    val open: (()->Unit)?=openPlayer ?: Music.launch?.let { intent ->
        {
            runCatching { intent.send() }.onSuccess { IslandBus.collapse() }
                .onFailure { IslandBus.error="This media session has ended." }
            Unit
        }
    }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val small=maxWidth<310.dp
        val side=if(full) 4.dp else if(small) 14.dp else 19.dp
        val size=minOf(maxWidth*.83f,(LocalConfiguration.current.screenHeightDp*.31f).dp,310.dp)
        val lyricHeight=if(full) (LocalConfiguration.current.screenHeightDp*.44f).dp.coerceIn(226.dp,480.dp) else 185.dp
        Column(Modifier.fillMaxWidth().padding(horizontal=side),horizontalAlignment=Alignment.CenterHorizontally) {
            if(full) {
                Row(Modifier.fillMaxWidth().height(50.dp),verticalAlignment=Alignment.CenterVertically) {
                    Caption(if(show) "LYRICS" else "NOW PLAYING",Lime,Modifier.weight(1f))
                    if(importer!=null && (show || Music.canRate)) Disc("download","Import timed lyrics",click=importer)
                    if(Music.canRate) Disc(if(show) "music" else "lyrics",if(show) "Show artwork" else "Show lyrics",active=show,click=toggle)
                }
                Spacer(Modifier.height(12.dp))
                AnimatedContent(targetState=show,transitionSpec={
                    (fadeIn(tween(250,90))+scaleIn(initialScale=.94f)).togetherWith(fadeOut(tween(160)))
                },label="album to text") { reading ->
                    if(!reading) Box(Modifier.fillMaxWidth().padding(bottom=22.dp),contentAlignment=Alignment.Center) {
                        val art=n.art
                        Crossfade(n.title to art,animationSpec=tween(420),label="cover") { (_,cover) ->
                            Box(Modifier.size(size).shadow(24.dp,RoundedCornerShape(24.dp))
                                .clip(RoundedCornerShape(24.dp)).background(Panel)
                                .border(1.dp,Hairline,RoundedCornerShape(24.dp)),contentAlignment=Alignment.Center) {
                                if(cover!=null && !cover.isRecycled) Image(cover.asImageBitmap(),"Album artwork",
                                    Modifier.fillMaxSize(),contentScale=ContentScale.Crop)
                                else Field(Modifier.fillMaxSize(),true)
                            }
                        }
                    } else LyricsPane(time,lyricHeight,true,importer)
                }
            }
            Row(Modifier.fillMaxWidth().heightIn(min=if(full) 68.dp else 54.dp)
                .then(if(open!=null) Modifier.clip(RoundedCornerShape(14.dp)).clickable(onClickLabel="Open player",onClick=open)
                    else Modifier),
                verticalAlignment=Alignment.CenterVertically) {
                if(!full || show) {
                    Cover(item,if(full) 48.dp else if(small) 40.dp else 50.dp)
                    Spacer(Modifier.width(12.dp))
                }
                Column(Modifier.weight(1f).padding(end=6.dp),verticalArrangement=Arrangement.spacedBy(3.dp)) {
                    Label(n.title,if(full && !show) 24 else if(small) 16 else 18,bold=true)
                    Label(n.artist.ifBlank { n.album.ifBlank { item?.source.orEmpty() } },if(full) 15 else 13,Ink.copy(.71f))
                }
                PulseBars(n.playing,Modifier.size(30.dp,26.dp))
            }
            if(!full) AnimatedVisibility(visible=show,
                enter=expandVertically(tween(290),expandFrom=Alignment.Top)+fadeIn(tween(200,70)),
                exit=shrinkVertically(tween(245),shrinkTowards=Alignment.Top)+fadeOut(tween(140))) {
                LyricsPane(time,lyricHeight,false,null)
            }
            Seek(n,time,full)
            val button=if(small) 41.dp else 48.dp
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween,
                verticalAlignment=Alignment.CenterVertically) {
                if(full && Music.canRate || !lyricsEnabled && Music.canRate) {
                    Disc("heart","Favourite",button,active=Music.loved) { Music.heart() }
                } else if(lyricsEnabled) {
                    val name=if(full) (if(show) "Show artwork" else "Show lyrics") else (if(show) "Player" else "Lyrics")
                    Disc(if(show) "music" else "lyrics",name,button,active=show,click=toggle)
                } else Spacer(Modifier.size(button))
                Disc("prev","Previous",button,enabled=Music.canPrev) { Music.prev() }
                Disc(if(n.playing) "pause" else "play",if(n.playing) "Pause" else "Play",
                    if(full) 62.dp else 49.dp,hero=true,enabled=Music.canToggle) { Music.toggle() }
                Disc("next","Next",button,enabled=Music.canNext) { Music.next() }
                Disc("ringer","Volume",button) {
                    runCatching { ctx.getSystemService(AudioManager::class.java).adjustStreamVolume(
                        AudioManager.STREAM_MUSIC,AudioManager.ADJUST_SAME,AudioManager.FLAG_SHOW_UI) }
                        .onFailure { IslandBus.error="Use your phone’s volume keys." }
                }
            }
            AnimatedVisibility(visible=!show && Music.queue.isNotEmpty()) {
                Column {
                    if(full) Caption("PLAY QUEUE",modifier=Modifier.padding(top=22.dp,bottom=5.dp))
                    QueueStrip(full)
                }
            }
            Spacer(Modifier.height(if(full) 20.dp else 8.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable private fun Seek(n: NowPlaying,time: State<Long>,full: Boolean) {
    var drag by remember(n.title) { mutableStateOf<Float?>(null) }
    val duration=n.durationMs.coerceAtLeast(1)
    val position=time.value
    val fraction=drag ?: (position.toFloat()/duration).coerceIn(0f,1f)
    val progress by animateFloatAsState(fraction,if(drag==null) tween(105,easing=LinearEasing) else snap(),label="playhead")
    val textSize=if(full) 12.sp else 10.sp
    Row(Modifier.height(if(full) 52.dp else 40.dp),verticalAlignment=Alignment.CenterVertically) {
        Text(Clocks.fmtH(if(duration==1L) position else (duration*fraction).toLong()),fontSize=textSize,
            fontFamily=FontFamily.Monospace,color=Ink)
        Box(Modifier.weight(1f).padding(horizontal=9.dp),contentAlignment=Alignment.Center) {
            val bar: @Composable ()->Unit = {
                Canvas(Modifier.fillMaxWidth().height(if(drag!=null) 6.dp else 3.dp)) {
                    drawRoundRect(Ink.copy(.22f),cornerRadius=CornerRadius(size.height/2))
                    val x=size.width*progress
                    drawRoundRect(Lime,size=Size(x,size.height),cornerRadius=CornerRadius(size.height/2))
                    if(Music.canSeek && duration>1)
                        drawCircle(Lime,(if(drag==null) 4.dp else 6.dp).toPx(),Offset(x,center.y))
                }
            }
            if(Music.canSeek && duration>1) CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides 0.dp) {
                Slider(value=fraction,onValueChange={drag=it},onValueChangeFinished={
                    drag?.let { Music.seekTo((it*duration).toLong()) }; drag=null
                },modifier=Modifier.height(38.dp).semantics { contentDescription="Song position" },
                    thumb={ Box(Modifier.size(10.dp)) },
                    track={bar()})
            } else bar()
        }
        Text(if(duration<=1) "LIVE" else Clocks.fmtH(duration),fontSize=textSize,fontFamily=FontFamily.Monospace,color=Mist)
    }
}

@Composable private fun QueueStrip(full: Boolean) {
    val queue=Music.queue
    val list=rememberLazyListState()
    LaunchedEffect(Music.activeId,queue) {
        val i=queue.indexOfFirst { it.queueId==Music.activeId }
        if(i>=0) list.animateScrollToItem(maxOf(0,i-1))
    }
    val context=LocalContext.current
    val side=if(full) 64.dp else 48.dp
    LazyRow(Modifier.fillMaxWidth().height(side+18.dp),state=list,
        verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)) {
        itemsIndexed(queue) { i,q ->
            val desc=q.description
            val uri=desc.iconUri
            val art by produceState<Bitmap?>(desc.iconBitmap,q,uri) {
                if(value==null && uri!=null && uri.scheme=="content") value=withContext(Dispatchers.IO) {
                    runCatching { ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver,uri)) {
                        decoder,_,_ -> decoder.setTargetSize(166,166)
                    } }.getOrNull()
                }
            }
            val active=q.queueId==Music.activeId
            val name=desc.title?.toString().orEmpty().ifBlank { "Track ${i+1}" }
            val shape=RoundedCornerShape(13.dp)
            val cover=art ?: Music.now?.art?.takeIf { active }
            val textOnly=cover==null || cover.isRecycled
            Row(Modifier.height(side).width(if(textOnly) 111.dp else side)
                .clip(shape).background(Ink.copy(.06f)).border(1.6.dp,if(active) Lime else Hairline,shape)
                .semantics { contentDescription=name; selected=active }
                .then(if(Music.canQueue) Modifier.clickable { Music.jump(q.queueId) } else Modifier)
                .padding(if(textOnly) 8.dp else 3.dp),verticalAlignment=Alignment.CenterVertically) {
                if(cover!=null && !textOnly) Image(cover.asImageBitmap(),null,
                    Modifier.fillMaxSize().clip(RoundedCornerShape(10.dp)),contentScale=ContentScale.Crop)
                else {
                    Caption((i+1).toString().padStart(2,'0'),if(active) Lime else Mist)
                    Spacer(Modifier.width(7.dp))
                    Text(name,fontSize=12.sp,lineHeight=15.sp,maxLines=2,overflow=TextOverflow.Ellipsis)
                }
            }
        }
    }
}

@Composable private fun LyricsPane(time: State<Long>,height: Dp,full: Boolean,importer: (()->Unit)?) {
    val result=Music.lyrics
    val ctx=LocalContext.current
    Column(Modifier.fillMaxWidth().height(height).padding(vertical=4.dp)) {
        Box(Modifier.fillMaxWidth().weight(1f),contentAlignment=Alignment.CenterStart) {
            when {
                Music.lyricsLoading -> Row(verticalAlignment=Alignment.CenterVertically) {
                    PulseBars(true)
                    Label("Finding timed lyrics",15,Mist,modifier=Modifier.padding(start=12.dp))
                }
                result==null -> Column(verticalArrangement=Arrangement.spacedBy(10.dp)) {
                    val online=Prefs.feature("lyrics")
                    Label(if(online) "No matching lyrics" else "Online lookup is off",17,bold=true)
                    Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                        if(online) Action("Retry","reset") { Music.retry() }
                        if(importer!=null) Action("Import file","download",action=importer)
                        else Label("Import a file in Player",12,Mist,modifier=Modifier.align(Alignment.CenterVertically))
                    }
                }
                !result.synced -> Text(result.plain.orEmpty(),Modifier.verticalScroll(rememberScrollState()),
                    fontSize=if(full) 24.sp else 18.sp,lineHeight=if(full) 36.sp else 26.sp)
                else -> SyncedLines(result.lines,time,height-30.dp,full)
            }
        }
        if(result!=null) {
            val linked=result.provider=="lrc.red"
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                Caption(if(result.synced) "SYNCED" else "TEXT",modifier=Modifier.weight(1f))
                Row(Modifier.then(if(linked) Modifier.clickable {
                    runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW,Uri.parse("https://lrc.red"))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.onFailure { IslandBus.error="No browser available." }
                } else Modifier).padding(vertical=5.dp),verticalAlignment=Alignment.CenterVertically) {
                    Label(result.provider,11,Mist)
                    if(linked) Glyph("launch",14.dp,Mist)
                }
            }
        }
    }
}

@Composable private fun SyncedLines(lines: List<LyricLine>,time: State<Long>,height: Dp,full: Boolean) {
    val index by remember(lines,time) { derivedStateOf { Lyrics.currentIndex(lines,time.value) } }
    val state=rememberLazyListState()
    val textSize=if(full) 27 else 19
    val gap=if(full) 20.dp else 12.dp
    val anchor=height*.39f
    LaunchedEffect(index,lines) {
        val target=maxOf(0,index)
        if(abs(state.firstVisibleItemIndex-target)>6) state.scrollToItem(target)
        else state.animateScrollToItem(target)
    }
    LazyColumn(Modifier.fillMaxSize(),state=state,verticalArrangement=Arrangement.spacedBy(gap),
        contentPadding=PaddingValues(top=anchor,bottom=height*.7f)) {
        itemsIndexed(lines) { i,line ->
            val active=i==index
            val focus by animateFloatAsState(if(active) 1f else 0f,tween(340),label="line emphasis")
            val label=if(active && line.wordSynced) sung(line,time.value) else AnnotatedString(line.text)
            Column(Modifier.fillMaxWidth().graphicsLayer {
                // Fade per line without allocating another full-screen compositing layer.
                val distance=abs(i-maxOf(0,index))
                val resting=when(distance) { 0,1 -> .54f; 2 -> .39f; else -> .24f }
                val layout=state.layoutInfo
                val item=layout.visibleItemsInfo.firstOrNull { it.index==i }
                val fade=if(item==null || active) 1f else {
                    val edge=minOf(item.offset-layout.viewportStartOffset,
                        layout.viewportEndOffset-item.offset-item.size)
                    ((edge+item.size*.08f)/(item.size*.48f)).coerceIn(0f,1f)
                }
                alpha=(resting+(1f-resting)*focus)*fade
                scaleX=.88f+.12f*focus; scaleY=scaleX
                transformOrigin=TransformOrigin(0f,.5f)
            }.then(if(Music.canSeek) Modifier.clickable { Music.seekTo(line.timeMs) } else Modifier)) {
                Text(label,color=if(line.wordSynced) Ink else lerp(Ink,Lime,focus),fontSize=textSize.sp,
                    lineHeight=(textSize+7).sp,fontWeight=FontWeight.SemiBold,letterSpacing=(-.4).sp)
                line.background?.let { Text(it.text,color=Mist,fontSize=(textSize-5).sp) }
            }
        }
    }
}

private fun sung(line: LyricLine,pos: Long) = buildAnnotatedString {
    append(line.text)
    var cursor=0
    for(word in line.words) {
        val start=line.text.indexOf(word.text,cursor)
        if(start<0) continue
        cursor=start+word.text.length
        val count=word.charsSungAt(pos).coerceIn(0f,word.text.length.toFloat())
        val end=start+count.toInt()
        if(end>start) addStyle(SpanStyle(color=Lime),start,end)
        if(end<cursor && count>0f) addStyle(SpanStyle(color=lerp(Ink,Lime,count-count.toInt())),end,end+1)
    }
}
