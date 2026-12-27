package com.flamex111.dotly

import android.app.*
import android.content.Context
import android.graphics.*
import android.media.MediaDescription
import android.media.MediaMetadata
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.*
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.uiautomator.*
import androidx.test.core.app.ActivityScenario
import java.io.File
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class IslandDeviceTest {
    private val inst = InstrumentationRegistry.getInstrumentation()
    private val phone = UiDevice.getInstance(inst)
    private val ctx = inst.targetContext
    private val dir = File(ctx.getExternalFilesDir(null),"screens").apply { mkdirs() }
    private val problems = mutableListOf<String>()
    private fun main(block: ()->Unit) = inst.runOnMainSync { block() }
    private fun capture(name: String) {
        android.util.Log.i("IslandCheck",name)
        Thread.sleep(900)
        check(phone.takeScreenshot(File(dir,"$name.png")))
    }
    private fun await(label:String, assertion: ()->Boolean) {
        for(i in 1..60) {
            if(assertion()) return
            Thread.sleep(100)
        }
        error(label)
    }
    private fun part(name:String, block: ()->Unit) {
        try {
            android.util.Log.i("IslandCheck", "Run $name")
            block()
            File(dir,"checks.txt").appendText("PASS  $name\n")
        } catch(t:Throwable) {
            android.util.Log.e("IslandCheck","Failed $name",t)
            problems.add(name+": "+t.message)
            File(dir,"checks.txt").appendText("FAIL  $name  ${t.stackTraceToString()}\n")
            capture("failed-$name")
            phone.dumpWindowHierarchy(File(dir,"$name.xml"))
        }
    }
    private fun tap(text:String,icon:Boolean=false) {
        // Read fresh bounds. Compose can reuse a semantics id across an animated swap.
        repeat(9) {
            inst.uiAutomation.clearCache()
            val node=phone.findObject(if(icon) By.desc(text) else By.text(text))
            if(node!=null) {
                val b=node.visibleBounds
                if(!b.isEmpty) {
                    check(phone.click(b.centerX(),b.centerY()))
                    Thread.sleep(850)
                    return
                }
            }
            Thread.sleep(250)
        }
        error("Missing $text")
    }

    // Original abstract test covers, no network calls, no music or user metadata.
    private fun art(index:Int): Bitmap {
        val image=Bitmap.createBitmap(480,480,Bitmap.Config.ARGB_8888)
        val canvas=Canvas(image)
        val p=Paint(Paint.ANTI_ALIAS_FLAG)
        val colors=listOf("#437AF2","#E7943D","#A8BAC8","#5FCFBA","#7B58BF","#B6FF39")
        val color=Color.parseColor(colors[index])
        p.shader=LinearGradient(0f,0f,310f,500f,color,Color.rgb(6,10,24),Shader.TileMode.CLAMP)
        canvas.drawPaint(p)
        p.shader=null
        p.color=0xffeff6e5.toInt()
        canvas.drawCircle(300f,165f,81f,p)
        p.style=Paint.Style.STROKE
        p.strokeWidth=5f
        repeat(40) { i ->
            p.color=Color.argb(255,6+i*3,14+i*3,32+i*4)
            canvas.drawOval(-105f,231f+i*5,640f,535f+i*5,p)
        }
        return image
    }

    private lateinit var session: MediaSession
    private var index=0
    private var paused=false
    @Volatile private var seek=-1L
    private val covers=List(6) { art(it) }
    private val tracks=listOf("After the Rain","Solstice","Daybreak","Northern Light","Violet Sky","Fields")
    private fun publish(position:Long=64200) {
        session.setMetadata(MediaMetadata.Builder()
            .putString(MediaMetadata.METADATA_KEY_TITLE,tracks[index])
            .putString(MediaMetadata.METADATA_KEY_ARTIST,"Studio 07")
            .putBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART,covers[index])
            .putLong(MediaMetadata.METADATA_KEY_DURATION,208000L).build())
        session.setPlaybackState(PlaybackState.Builder()
            .setState(if(paused) PlaybackState.STATE_PAUSED else PlaybackState.STATE_PLAYING,position,if(paused) 0f else 1f)
            .setActiveQueueItemId(index.toLong())
            .setActions(PlaybackState.ACTION_PLAY_PAUSE or PlaybackState.ACTION_PLAY or PlaybackState.ACTION_PAUSE or
                PlaybackState.ACTION_SKIP_TO_NEXT or PlaybackState.ACTION_SKIP_TO_PREVIOUS or
                PlaybackState.ACTION_SEEK_TO or PlaybackState.ACTION_SKIP_TO_QUEUE_ITEM).build())
    }
    private fun media() {
        session=MediaSession(ctx,"Dotly checks")
        session.setCallback(object:MediaSession.Callback() {
            override fun onPause() { paused=true; publish() }
            override fun onPlay() { paused=false; publish() }
            override fun onSkipToPrevious() { index=0; publish() }
            override fun onSkipToNext() { index=1; publish() }
            override fun onSkipToQueueItem(id:Long) { index=id.toInt(); publish() }
            override fun onSeekTo(pos:Long) { seek=pos; publish(pos) }
        },Handler(Looper.getMainLooper()))
        session.setQueue(tracks.mapIndexed { i,t ->
            MediaSession.QueueItem(MediaDescription.Builder().setTitle(t).setIconBitmap(covers[i]).build(),i.toLong())
        })
        publish()
        session.isActive=true
        Music.poll(ctx)
    }
    private fun loadLines() {
        Music.importLyrics("""
            [00:00.00]A quiet street
            [00:24.00]Footsteps on the stone
            [00:42.00]Clouds drift apart
            [00:52.00]Across the rooftops
            [01:00.00]The morning opens
            [01:32.00]A window fills with light
            [01:44.00]Every colour returns
            [01:52.00]To the sleeping city
        """.trimIndent())
    }
    @Test fun timing() {
        val lines=Lyrics.parseLrc("[offset:100]\n[00:01.50][00:03.20]Sample")
        check(lines.map { it.timeMs }==listOf(1400L,3100L))
        check(Lyrics.currentIndex(lines,3099)==0 && Lyrics.currentIndex(lines,3100)==1)
        val ttml=Lyrics.parseTtml("""<tt><body><p begin="00:00:02.000"><span begin="00:00:02.000" end="00:00:03.000">Test</span> <span begin="00:00:03.000" end="00:00:04.000">line</span></p></body></tt>""")
        check(ttml.single().words.first().charsSungAt(2500L)==2f)
    }

    @Test fun runIsland() {
        Configurator.getInstance().waitForIdleTimeout=300
        main { Prefs.init(ctx); Prefs.setBool("feat_lyrics",false) }
        ActivityScenario.launch(MainActivity::class.java).use {
            capture("01-setup")
            tap("Start island")
            await("Service startup") { IslandBus.running }
            Thread.sleep(2200)
            capture("02-idle")
            part("listener") {
                await("Android did not bind") { IslandBus.connected }
                tap("Settings")
                capture("03-settings")
                tap("Send test notification")
                await("No notification") { IslandBus.items.any { it.kind=="notification" } }
                capture("04-banner")
                Thread.sleep(4750)
            }
            tap("Live")
            part("clocks") {
                tap("5 min")
                await("Timer missing") { IslandBus.current?.kind=="timer" }
                capture("05-timer")
                tap("Pause")
                check(!Clocks.timerRunning)
                tap("Resume")
                check(Clocks.timerRunning)
                tap("Reset")
                check(!Clocks.timerActive)
                tap("Stopwatch")
                tap("Lap")
                check(Clocks.laps.size==1)
                tap("Pause")
                tap("Reset")
                check(!Clocks.swActive)
            }
            main { Clocks.swReset(); Clocks.timerReset(); IslandBus.reset() }
            Thread.sleep(950)
            part("tools") {
                tap("Torch")
                await("No torch result") { IslandBus.current?.kind=="torch" }
                capture("06-torch")
                tap("Battery")
                await("Battery missing") { IslandBus.current?.kind=="battery" }
                tap("Focus")
                check(IslandBus.current?.kind=="dnd")
                tap("Hotspot")
                check(IslandBus.current?.kind=="hotspot")
            }
            main { IslandBus.reset(); media() }
            Thread.sleep(1100)
            part("session") {
                await("No active Android MediaSession") { Music.now?.title==tracks[0] }
                capture("07-live")
                tap("Open player")
                capture("08-player")
                tap("Pause",true)
                await("Pause callback") { Music.now?.playing==false }
                tap("Play",true)
                await("Play callback") { Music.now?.playing==true }
                tap("Next",true)
                await("Next callback") { Music.now?.title==tracks[1] }
                tap("Previous",true)
                await("Previous callback") { Music.now?.title==tracks[0] }
                tap("Daybreak",true)
                await("Queue callback") { Music.now?.title==tracks[2] }
                tap("Previous",true)
                await("Reset track") { Music.now?.title==tracks[0] }
            }
            part("lyrics") {
                tap("Player")
                main { loadLines() }
                tap("Show lyrics",true)
                capture("09-lyrics")
                tap("A window fills with light")
                await("No lyric seek") { seek==92000L }
                tap("Show artwork",true)
            }
            part("return-live") { tap("Live") }
            main { publish(); loadLines() }
            part("visibility") {
                tap("Settings")
                tap("Music")
                await("Music switch left session visible") { Music.now==null && IslandBus.items.none { it.kind=="music" } }
                tap("Music")
                await("Session was not restored") { Music.now!=null }
                tap("Notifications")
                check(!Prefs.feature("notification"))
                tap("Notifications")
                check(Prefs.feature("notification"))
            }
            part("geometry") {
                tap("Fit")
                tap("Left")
                check(Prefs.str("anchor","")=="Left")
                capture("fit-control")
                tap("Right")
                check(Prefs.str("anchor","")=="Right")
                tap("Auto")
                check(Prefs.str("anchor","")=="Auto")
                tap("Float below status bar")
                check(islandAnchor(checkNotNull(IslandBus.device)).below)
                tap("Float below status bar")
            }
            part("sizes") {
                tap("Live")
            }
            main { publish(); loadLines() }
            part("multi") {
                tap("Live")
                tap("5 min")
                capture("10-multi")
                tap("After the Rain")
                tap("Lyrics",true)
                capture("11-live-lines")
            }
            main {
                Clocks.timerReset()
                IslandBus.remove("timer")
                IslandBus.showUntil=SystemClock.elapsedRealtime()+120000
                IslandBus.notifyChanged()
            }
            phone.pressHome()
            part("overlay") {
                capture("12-compact")
                val a=islandAnchor(checkNotNull(IslandBus.device))
                phone.click(a.shape.x+a.shape.width/2,maxOf(a.bar+(8*a.density).toInt(),a.shape.y+a.shape.height/2))
                await("Compact touch") { IslandBus.expanded }
                capture("13-expanded")
                tap("Lyrics",true)
                await("Floating lyrics") { IslandBus.lyricsOpen }
                capture("14-inline-lyrics")
                phone.click(phone.displayWidth/2,phone.displayHeight*3/4)
                await("Outside tap") { !IslandBus.expanded }
            }
            main { IslandBus.collapse(); Clocks.toggle(true) }
            capture("15-dual")
            part("notification") {
                val nm=ctx.getSystemService(NotificationManager::class.java)
                nm.createNotificationChannel(NotificationChannel("checks","Checks",NotificationManager.IMPORTANCE_LOW))
                nm.notify(DotlyNotificationListener.TEST,Notification.Builder(ctx,"checks").setSmallIcon(R.drawable.ic_dotly)
                    .setContentTitle("Design review").setContentText("The new island is ready to preview.")
                    .setCategory(Notification.CATEGORY_MESSAGE).build())
                await("No banner") { IslandBus.current?.kind=="notification" }
                Thread.sleep(650)
                val a=islandAnchor(checkNotNull(IslandBus.device))
                phone.click(phone.displayWidth/2,a.bar+(32*a.density).toInt())
                await("Banner tap") { IslandBus.expanded }
                capture("16-alert")
                nm.cancel(DotlyNotificationListener.TEST)
            }
            main {
                Clocks.timerReset()
                IslandBus.remove("timer")
                IslandBus.collapse()
            }
            for(pos in listOf("Left","Right","Centre")) {
                main { Prefs.setStr("anchor",pos); IslandBus.notifyChanged() }
                capture("fit-$pos")
            }
            main { Prefs.setStr("anchor","Auto"); Prefs.setBool("floating",true); IslandBus.notifyChanged() }
            capture("fit-below")
            main { Prefs.setBool("floating",false); IslandBus.notifyChanged() }
            it.moveToState(androidx.lifecycle.Lifecycle.State.RESUMED)
            Thread.sleep(1200)
            part("display") {
                try {
                    for((name,bounds) in listOf("small" to "672x1260","large" to "1176x1900","landscape" to "1470x756")) {
                        phone.executeShellCommand("wm size $bounds")
                        Thread.sleep(1000)
                        capture("live-$name")
                        tap("Player")
                        capture("player-$name")
                        tap("Live")
                    }
                } finally {
                    phone.executeShellCommand("wm size reset")
                    Thread.sleep(1000)
                }
            }
            main { session.release() }
        }
        check(problems.isEmpty()) { problems.joinToString() }
    }
}
