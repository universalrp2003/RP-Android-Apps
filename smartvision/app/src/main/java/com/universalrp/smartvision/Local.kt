package com.universalrp.smartvision

import android.graphics.*
import androidx.compose.ui.geometry.Offset
import kotlin.math.abs

internal fun sampling(edge:Int):Int {
    var n=1
    while(edge/n>2048) n*=2
    return n
}
internal fun fingerprint(b:Bitmap):String {
    val small=Bitmap.createScaledBitmap(b,10,10,true)
    return buildString { for(y in 0..9) for(x in 0..9){val c=small.getPixel(x,y);for(k in listOf(16,8,0))append(((c ushr k and 255)/8+65).toChar())} }
}
internal fun difference(a:String,b:String):Double = if(a.length!=b.length||a.isEmpty()) 99.0 else a.indices.sumOf{abs(a[it]-b[it])}.toDouble()/a.length
internal fun matchesCenter(box:FloatArray):Boolean = (box[0]+box[2])/2 in 250f..750f && (box[1]+box[3])/2 in 250f..750f
internal fun overlap(a:FloatArray,b:FloatArray):Float {
    val w=(minOf(a[2],b[2])-maxOf(a[0],b[0])).coerceAtLeast(0f)
    val h=(minOf(a[3],b[3])-maxOf(a[1],b[1])).coerceAtLeast(0f)
    return w*h/((a[2]-a[0])*(a[3]-a[1])+(b[2]-b[0])*(b[3]-b[1])-w*h).coerceAtLeast(1f)
}
internal fun combine(a:List<OverlayView.Obj>,b:List<OverlayView.Obj>,strict:Boolean):List<OverlayView.Obj>{
    fun key(s:String)=when(s.lowercase()){ "man","woman","child"->"person";"sofa"->"couch";"mobile phone","phone"->"cell phone";else->s.lowercase() }
    fun same(x:OverlayView.Obj,y:OverlayView.Obj)=key(x.name)==key(y.name)&&overlap(x.box,y.box)>.3f
    val candidates=if(strict) (a.filter{x->b.any{same(x,it)}}+b.filter{x->a.any{same(x,it)}}) else a+b
    val kept=mutableListOf<OverlayView.Obj>()
    for(x in candidates.sortedByDescending{it.score}) if(kept.none{same(x,it)}) kept.add(x)
    return kept
}
private val corners=listOf(Offset.Zero,Offset(1f,0f),Offset(1f,1f),Offset(0f,1f))
internal fun detectSheet(image: Bitmap): List<Offset> {
    val scaled=Bitmap.createScaledBitmap(image,180,180,true)
    val pixels=IntArray(180*180);scaled.getPixels(pixels,0,180,0,0,180,180)
    val light=pixels.map { ((it shr 16 and 255)+2*(it shr 8 and 255)+(it and 255))/4 }
    val threshold=(light.average()+15).toInt().coerceIn(110,220)
    val bright=light.indices.filter { light[it]>=threshold && it%180 in 1..178 && it/180 in 1..178 && light[it+1]>=threshold && light[it+180]>=threshold }
    if(bright.size<3000) return corners
    val quad=listOf(bright.minBy { it%180+it/180 },bright.maxBy { it%180-it/180 },bright.maxBy { it%180+it/180 },bright.minBy { it%180-it/180 }).map { Offset((it%180)/179f,(it/180)/179f) }
    return if(quad.indices.all { i -> val a=quad[(i+1)%4]-quad[i];val b=quad[(i+2)%4]-quad[(i+1)%4];a.x*b.y-a.y*b.x>.08f }) quad else corners
}
internal fun scan(b:Bitmap):Bitmap {
    val src=detectSheet(b).flatMap{listOf(it.x*b.width,it.y*b.height)}.toFloatArray()
    val w=b.width.toFloat();val h=b.height.toFloat()
    val m=Matrix();m.setPolyToPoly(src,0,floatArrayOf(0f,0f,w,0f,w,h,0f,h),0,4)
    val out=Bitmap.createBitmap(b.width,b.height,Bitmap.Config.ARGB_8888)
    val cm=ColorMatrix().apply { setSaturation(0f);postConcat(ColorMatrix(floatArrayOf(1.4f,0f,0f,0f,-38f,0f,1.4f,0f,0f,-38f,0f,0f,1.4f,0f,-38f,0f,0f,0f,1f,0f))) }
    Canvas(out).drawBitmap(b,m,Paint(Paint.FILTER_BITMAP_FLAG).apply{colorFilter=ColorMatrixColorFilter(cm)})
    return out
}
