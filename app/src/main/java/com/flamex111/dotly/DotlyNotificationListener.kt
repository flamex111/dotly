package com.flamex111.dotly
import android.app.Notification;import android.service.notification.*
class DotlyNotificationListener:NotificationListenerService(){
 override fun onNotificationPosted(sbn:StatusBarNotification){val n=sbn.notification;val e=n.extras
  val title=e.getString(Notification.EXTRA_TITLE)?:"";val text=e.getCharSequence(Notification.EXTRA_TEXT)?.toString()?:""
  val pkg=sbn.packageName.lowercase()
  val item=when{
   pkg.contains("maps")||title.contains("Turn",true)->ActivityItem("navigation","🧭",title,text,"",0xFF0A84FF,80)
   pkg.contains("clock")||title.contains("Timer",true)->ActivityItem("timer","⏳",title,text,"",0xFFFF9F0A,70)
   n.category==Notification.CATEGORY_CALL->ActivityItem("call","📞",title,text,"",0xFF34C759,100)
   n.category==Notification.CATEGORY_TRANSPORT||pkg.contains("music")||pkg.contains("spotify")||pkg.contains("wavr")->
     ActivityItem("music","🎵",title,text,"▶",0xFFFF9F0A,40,lyric=text.ifBlank{null})
   else->ActivityItem("notification","🔔",title,text,"",0xFFFFFFFF,65)}
  if(title.isNotBlank())IslandBus.show(item)}
 override fun onNotificationRemoved(sbn:StatusBarNotification){} }
