package com.flamex111.dotly
import android.app.NotificationManager;import android.content.*;import android.hardware.camera2.CameraManager
import android.net.wifi.WifiManager;import android.os.BatteryManager;import android.provider.CalendarContract
import java.util.concurrent.TimeUnit
object Features{
 fun battery(c:Context):ActivityItem{val i=c.registerReceiver(null,IntentFilter(Intent.ACTION_BATTERY_CHANGED))
  val level=i?.getIntExtra(BatteryManager.EXTRA_LEVEL,-1)?:-1;val scale=i?.getIntExtra(BatteryManager.EXTRA_SCALE,100)?:100
  val pct=if(level>=0)level*100/scale else 0;val charging=(i?.getIntExtra(BatteryManager.EXTRA_STATUS,-1)==BatteryManager.BATTERY_STATUS_CHARGING)
  return ActivityItem("battery",if(charging)"⚡" else "🔋",if(charging)"Charging" else "Battery","",pct.toString()+"%",0xFF34C759,50)}
 fun torch(c:Context,on:Boolean):ActivityItem{try{val cm=c.getSystemService(CameraManager::class.java)
  cm.cameraIdList.firstOrNull()?.let{cm.setTorchMode(it,on)}}catch(e:Exception){}
  return ActivityItem("torch","🔦",if(on)"Torch on" else "Torch off","","",0xFFFFCC00,45)}
 fun dnd(c:Context):ActivityItem{val nm=c.getSystemService(NotificationManager::class.java)
  val on=nm.currentInterruptionFilter!=NotificationManager.INTERRUPTION_FILTER_ALL
  return ActivityItem("dnd","⛔",if(on)"DND on" else "DND off","","",0xFFBF5AF2,45)}
 fun hotspot(c:Context):ActivityItem{val wm=c.applicationContext.getSystemService(WifiManager::class.java)
  @Suppress("DEPRECATION") val on=try{wm.javaClass.getMethod("isWifiApEnabled").invoke(wm) as Boolean}catch(e:Exception){false}
  return ActivityItem("hotspot","📶","Hotspot","",if(on)"On" else "Off",0xFF0A84FF,35)}
 fun nextCalendar(c:Context):ActivityItem?{return try{val now=System.currentTimeMillis()
  val cur=c.contentResolver.query(CalendarContract.Events.CONTENT_URI,arrayOf(CalendarContract.Events.TITLE,CalendarContract.Events.DTSTART,CalendarContract.Events.EVENT_LOCATION),
   CalendarContract.Events.DTSTART+">?",arrayOf(now.toString()),CalendarContract.Events.DTSTART+" ASC")
  cur?.use{if(it.moveToFirst()){val mins=((it.getLong(1)-now)/60000).toInt()
   return ActivityItem("calendar","📅",it.getString(0)?:"Event",it.getString(2)?:"","in "+mins+"m",0xFFFF453A,55)}};null}catch(e:Exception){null}}
 fun weatherDemo()=ActivityItem("weather","🌦","Rain in 18m","15-min forecast: light → heavy","18m",0xFF64D2FF,30)
 fun fmt(ms:Long):String{val s=TimeUnit.MILLISECONDS.toSeconds(ms);return "%d:%02d".format(s/60,s%60)} }
