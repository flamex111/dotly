package com.flamex111.dotly
enum class IslandMode{HIDDEN,COMPACT,EXPANDED,ALERT}
enum class CutoutKind{LEFT_PUNCH,CENTER_PUNCH,RIGHT_PUNCH,NOTCH,NONE}
data class ActivityItem(val kind:String,val icon:String,val title:String,val subtitle:String="",val value:String="",val accent:Long=0xFFFFFFFF,val priority:Int=10,val lyric:String?=null,val nextLyric:String?=null)
object IslandBus{ @Volatile var current:ActivityItem?=null; @Volatile var mode:IslandMode=IslandMode.COMPACT
 @Volatile var cutout:CutoutKind=CutoutKind.NONE; @Volatile var cutoutCenterX:Int=0; @Volatile var offsetX:Int=0; @Volatile var offsetY:Int=0
 fun show(a:ActivityItem){ if(current==null||a.priority>=(current?.priority?:0)) current=a }
 fun clear(kind:String){ if(current?.kind==kind) current=null } }
