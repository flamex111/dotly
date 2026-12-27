package com.flamex111.dotly

import android.graphics.Bitmap
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.*
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import kotlin.math.*

val Lime = Color(0xFFB6FF39)
val Base = Color.Black
val Panel = Color(0xFF151619)
val Ink = Color(0xFFF6F7F5)
val Mist = Color(0xFFA3A5AA)
val Hairline = Color.White.copy(.105f)

@Composable fun DotlyTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme=darkColorScheme(primary=Lime,onPrimary=Base,secondary=Lime,
        primaryContainer=Lime.copy(.14f),onPrimaryContainer=Lime,secondaryContainer=Panel,
        onSecondaryContainer=Ink,background=Base,surface=Panel,onSurface=Ink,onBackground=Ink,
        surfaceVariant=Panel,onSurfaceVariant=Mist,outline=Mist,outlineVariant=Hairline)) {
        CompositionLocalProvider(LocalContentColor provides Ink) { content() }
    }
}

@Composable fun Mark(modifier: Modifier) {
    Image(painterResource(R.drawable.dotly_mark),null,modifier)
}

@Composable fun Glyph(name: String,size: Dp=23.dp,tint: Color=Ink,description: String?=null) {
    Icon(painterResource(symbol(name)),description,Modifier.size(size),tint=tint)
}

@Composable fun Caption(value: String,color: Color=Mist,modifier: Modifier=Modifier) {
    Text(value,modifier,color=color,fontSize=10.sp,lineHeight=15.sp,letterSpacing=1.15.sp,
        fontFamily=FontFamily.Monospace,fontWeight=FontWeight.Medium,maxLines=1,overflow=TextOverflow.Ellipsis)
}

@Composable fun Label(value: String,size: Int=15,color: Color=Ink,bold: Boolean=false,modifier: Modifier=Modifier) {
    Text(value,modifier,color=color,fontSize=size.sp,lineHeight=(size+4).sp,
        letterSpacing=if(size>16) (-.45).sp else 0.sp,
        fontWeight=if(bold) FontWeight.Bold else FontWeight.Medium,maxLines=1,overflow=TextOverflow.Ellipsis)
}

@Composable fun Cover(item: ActivityItem?,size: Dp) {
    val art=item?.art
    val clip=if(item?.kind=="notification") CircleShape else RoundedCornerShape(size*.23f)
    Box(Modifier.size(size).clip(clip).background(Color.White.copy(.08f)),contentAlignment=Alignment.Center) {
        if (art!=null && !art.isRecycled) {
            Image(art.asImageBitmap(),null,Modifier.fillMaxSize(),contentScale=ContentScale.Crop)
        } else Glyph(item?.icon ?: "dotly",size*.62f,Lime)
    }
}

// Restrict colour sampled from the cover to ambient light, never the controls.
@Composable fun Atmosphere(art: Bitmap?, modifier: Modifier=Modifier, intense: Boolean=false) {
    val tint=remember(art) {
        if (art==null) Color(0xFF455046) else Color(dominantColor(art))
    }
    val hue by animateColorAsState(tint,tween(560),label="cover light")
    Canvas(modifier) {
        drawRect(Brush.radialGradient(listOf(hue.copy(if(intense) .45f else .25f),hue.copy(0f)),
            Offset(size.width*.16f,size.height*.08f),size.maxDimension*.96f))
        drawRect(Brush.radialGradient(listOf(hue.copy(.16f),hue.copy(0f)),
            Offset(size.width,size.height*.82f),size.maxDimension*.66f))
    }
}

// Playback animation driven by MediaSession state. No audio recording permission.
@Composable fun PulseBars(playing: Boolean,modifier: Modifier=Modifier) {
    val phase=if(playing) rememberInfiniteTransition(label="levels").animateFloat(
        0f,6.2832f,infiniteRepeatable(tween(1560,easing=LinearEasing)),label="phase") else null
    Canvas(modifier.size(21.dp,17.dp)) {
        val step=size.width/5
        repeat(5) { i ->
            val power=if(phase==null) .13f else (.6f+.36f*sin(phase.value*(2+i%3)+i*1.8f))*(1f-.14f*abs(i-2))
            val radius=step*.309f
            val h=(size.height*power).coerceAtLeast(2*radius)
            drawRoundRect(Lime,Offset(step*(i+.5f)-radius,(size.height-h)/2),Size(radius*2,h),CornerRadius(radius))
        }
    }
}

// Dot matrix echoes the cutout in the launcher mark.
@Composable fun Field(modifier: Modifier, wave: Boolean=false) {
    Canvas(modifier) {
        val pitch=7.dp.toPx()
        val columns=(size.width/pitch).toInt()
        val rows=(size.height/pitch).toInt()
        for (i in 0..columns) {
            val x=(i-columns/2f)*pitch
            val u=x/size.width
            val e=cos(u*PI).toFloat()
            val peak=e*(.23f+.12f*sin(33*u)+.06f*cos(93*u))
            for (j in 0..rows) {
                val y=(j-rows/2f)*pitch
                val v=abs(y)/size.height
                val a=e*(1f-2*v)
                val hot=wave && v<peak && a>0
                drawCircle(if(hot) Lime.copy((a*.78f).coerceIn(0f,1f)) else
                    Ink.copy((a*.24f).coerceIn(0f,1f)),if(hot) 1.45.dp.toPx() else 1.dp.toPx(),
                    Offset(center.x+x,center.y+y))
            }
        }
    }
}

@Composable fun Action(label: String,icon: String?=null,primary: Boolean=false,action: ()->Unit) {
    val tint=if(primary) Base else Ink
    Row(Modifier.clip(CircleShape).background(if(primary) Lime else Color.White.copy(.085f))
        .clickable(onClick=action).heightIn(min=44.dp).padding(horizontal=16.dp,vertical=8.dp),
        verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(7.dp)) {
        if(icon!=null) Glyph(icon,17.dp,tint)
        Label(label,14,tint,true)
    }
}

@Composable fun Disc(icon: String,title: String,size: Dp=46.dp,active: Boolean=false,
                     enabled: Boolean=true,hero: Boolean=false,click: ()->Unit) {
    Box(Modifier.size(size).clip(CircleShape).background(if(hero && enabled) Lime else Color.Transparent)
        .clickable(enabled=enabled,onClick=click),contentAlignment=Alignment.Center) {
        Glyph(icon,if(hero) size*.48f else minOf(25.dp,size*.53f),when {
            !enabled -> Ink.copy(.27f)
            hero -> Base
            active -> Lime
            else -> Ink
        },title)
    }
}
