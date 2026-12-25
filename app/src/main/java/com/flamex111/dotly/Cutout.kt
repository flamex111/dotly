package com.flamex111.dotly
import android.graphics.Rect;import android.view.WindowInsets
object CutoutDetector{
 fun classify(rect:Rect?,screenWidth:Int):Pair<CutoutKind,Int>{
  if(rect==null||screenWidth<=0)return CutoutKind.NONE to screenWidth/2
  val cx=rect.exactCenterX()/screenWidth
  val kind=when{rect.width()>screenWidth*0.25f->CutoutKind.NOTCH;cx<0.35f->CutoutKind.LEFT_PUNCH;cx>0.65f->CutoutKind.RIGHT_PUNCH;else->CutoutKind.CENTER_PUNCH}
  return kind to rect.centerX() }
 fun fromInsets(insets:WindowInsets,screenWidth:Int):Pair<CutoutKind,Int>{
  val rect=insets.displayCutout?.boundingRects?.minByOrNull{it.top};return classify(rect,screenWidth)} }
val NOTHING_PROFILES=listOf("Phone (1) left punch","Phone (2)/(2a)/(2a) Plus center","Phone (3a)/(3a) Pro/(3) center","CMF center","Unknown: auto-detect")
