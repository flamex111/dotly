package com.flamex111.dotly
import android.content.Intent;import android.net.Uri;import android.os.Bundle;import android.provider.Settings
import androidx.activity.ComponentActivity;import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*;import androidx.compose.material3.*;import androidx.compose.runtime.*
import androidx.compose.ui.Modifier;import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
class MainActivity:ComponentActivity(){
 override fun onCreate(b:Bundle?){super.onCreate(b)
  window.decorView.setOnApplyWindowInsetsListener{v,insets->
   val (kind,cx)=CutoutDetector.fromInsets(insets,resources.displayMetrics.widthPixels)
   IslandBus.cutout=kind;IslandBus.cutoutCenterX=cx;v.onApplyWindowInsets(insets)}
  setContent{MaterialTheme{Surface(Modifier.fillMaxSize()){Home()}}}}
 @Composable fun Home(){var status by remember{mutableStateOf("Testing build — release nahi")}
  var timerSec by remember{mutableIntStateOf(300)};var running by remember{mutableStateOf(false)}
  var sw by remember{mutableLongStateOf(0)};var swRun by remember{mutableStateOf(false)};var torch by remember{mutableStateOf(false)}
  LaunchedEffect(running){while(running&&timerSec>0){delay(1000);timerSec--;IslandBus.show(ActivityItem("timer","⏳","Timer","","%d:%02d".format(timerSec/60,timerSec%60),0xFFFF9F0A,70))}}
  LaunchedEffect(swRun){while(swRun){delay(50);sw+=50;IslandBus.show(ActivityItem("stopwatch","⏱","Stopwatch","","%.2f".format(sw/1000.0),0xFF64D2FF,60))}}
  Column(Modifier.padding(20.dp),verticalArrangement=Arrangement.spacedBy(10.dp)){
   Text("Dotly",style=MaterialTheme.typography.headlineLarge);Text("Every camera. One island.")
   Text("Camera: "+IslandBus.cutout+"  •  Nothing sab models auto-detect")
   Text(status)
   Button(onClick={if(!Settings.canDrawOverlays(this@MainActivity))
     startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,Uri.parse("package:"+packageName)))
    else{startForegroundService(Intent(this@MainActivity,IslandService::class.java));status="Island ON — upar pill dekho"}}){Text("Island start / Overlay permission")}
   Button(onClick={startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))}){Text("Notification access (music/navigation/lyrics)")}
   Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
    Button(onClick={IslandBus.show(ActivityItem("music","🎵","Greensleeves","Traditional","▶",0xFFFF9F0A,40,"current lyric line bright","next line dim"))}){Text("Music+Lyrics test")}
    Button(onClick={IslandBus.show(Features.battery(this@MainActivity))}){Text("Battery")}}
   Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
    Button(onClick={torch=!torch;IslandBus.show(Features.torch(this@MainActivity,torch))}){Text("Torch")}
    Button(onClick={IslandBus.show(Features.dnd(this@MainActivity))}){Text("DND")}
    Button(onClick={IslandBus.show(Features.hotspot(this@MainActivity))}){Text("Hotspot")}}
   Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
    Button(onClick={running=!running}){Text(if(running)"Timer pause" else "Timer 5:00")}
    Button(onClick={swRun=!swRun}){Text("Stopwatch")}
    Button(onClick={IslandBus.show(Features.weatherDemo())}){Text("Weather")}}
   Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
    Button(onClick={Features.nextCalendar(this@MainActivity)?.let{IslandBus.show(it)}?:run{status="Calendar permission/event nahi mila"}}){Text("Calendar")}
    Button(onClick={IslandBus.show(ActivityItem("navigation","🧭","Turn right","Arrive 9:35 pm","110 m",0xFF0A84FF,80))}){Text("Navigation test")}}
   Text("Calibration X/Y, themes, per-app toggles — testing ke baad. Payment apps par auto-hide planned.")
  }}}
