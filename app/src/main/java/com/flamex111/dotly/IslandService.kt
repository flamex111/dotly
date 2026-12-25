package com.flamex111.dotly
import android.app.*;import android.content.*;import android.graphics.*;import android.os.*;import android.view.*;import android.widget.TextView
class IslandService:Service(){
 private var wm:WindowManager?=null;private var view:TextView?=null;private val h=Handler(Looper.getMainLooper())
 private val tick=object:Runnable{override fun run(){render();h.postDelayed(this,500)}}
 override fun onBind(i:Intent?)=null
 override fun onCreate(){super.onCreate();startForeground(1,notification());wm=getSystemService(WindowManager::class.java);addView();h.post(tick)}
 private fun notification():Notification{val ch="dotly";val nm=getSystemService(NotificationManager::class.java)
  nm.createNotificationChannel(NotificationChannel(ch,"Dotly",NotificationManager.IMPORTANCE_LOW))
  return Notification.Builder(this,ch).setContentTitle("Dotly island running").setSmallIcon(android.R.drawable.ic_dialog_info).build()}
 private fun addView(){val tv=TextView(this);tv.setTextColor(Color.WHITE);tv.textSize=14f;tv.gravity=Gravity.CENTER
  tv.setPadding(36,18,36,18);tv.background=android.graphics.drawable.GradientDrawable().apply{setColor(Color.BLACK);cornerRadius=80f}
  tv.setOnClickListener{IslandBus.mode=if(IslandBus.mode==IslandMode.EXPANDED)IslandMode.COMPACT else IslandMode.EXPANDED;render()}
  val type=if(Build.VERSION.SDK_INT>=26)WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY else WindowManager.LayoutParams.TYPE_PHONE
  val lp=WindowManager.LayoutParams(WindowManager.LayoutParams.WRAP_CONTENT,WindowManager.LayoutParams.WRAP_CONTENT,type,
   WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,PixelFormat.TRANSLUCENT)
  lp.gravity=Gravity.TOP or Gravity.CENTER_HORIZONTAL;lp.y=8+IslandBus.offsetY;lp.x=IslandBus.offsetX
  // Cutout anchor: left punch grows right, right punch grows left, center stays centered.
  when(IslandBus.cutout){CutoutKind.LEFT_PUNCH->lp.gravity=Gravity.TOP or Gravity.START;CutoutKind.RIGHT_PUNCH->lp.gravity=Gravity.TOP or Gravity.END;else->{}}
  try{wm?.addView(tv,lp);view=tv}catch(e:Exception){}}
 private fun render(){val a=IslandBus.current;val tv=view?:return
  if(a==null){tv.text="●  Dotly";return}
  tv.text=if(IslandBus.mode==IslandMode.EXPANDED)
    a.icon+"  "+a.title+"\n"+(a.lyric?:a.subtitle)+(a.nextLyric?.let{"\n"+it}?:"")+"  "+a.value
   else a.icon+"  "+(a.lyric?.take(28)?:a.title.take(22))+"  "+a.value}
 override fun onDestroy(){h.removeCallbacks(tick);view?.let{try{wm?.removeView(it)}catch(e:Exception){}};super.onDestroy()} }
