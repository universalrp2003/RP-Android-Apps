package com.universalrp.smartvision

import android.graphics.*
import kotlin.math.*

internal data class Reading(val text:String,val mean:Int,val scores:List<Int>){
    val uncertain=scores.count{it<60}
    val automatic get()=reliableReading(text,mean)&&scores.isNotEmpty()&&uncertain*10<=scores.size
    val quality get()=mean-30*uncertain/scores.size.coerceAtLeast(1)
    fun betterThan(old:Reading)=text.isNotBlank()&&quality>old.quality&&text.length*2>=old.text.length
}

// Use text edges, not the paper's border, to estimate baseline slope.
internal fun deskew(b:Bitmap):Bitmap{
    val k=min(1f,720f/max(b.width,b.height));val w=(b.width*k).toInt();val h=(b.height*k).toInt()
    if(min(w,h)<100)return b
    val p=IntArray(w*h);Bitmap.createScaledBitmap(b,w,h,true).getPixels(p,0,w,0,0,w,h)
    val points=IntArray(p.size);var n=0
    for(y in h/12 until h-h/12)for(x in w/12 until w-w/12){
        val i=y*w+x
        if((p[i-w] shr 8 and 255)-(p[i] shr 8 and 255)>32)points[n++]=i
    }
    if(n<400)return b
    fun score(step:Int):Long{
        val slope=tan(Math.toRadians(step*.5));val rows=IntArray(h+2*w)
        for(i in 0 until n){val pos=points[i];rows[w+pos/w-((pos%w)*slope).roundToInt()]++}
        return rows.sumOf{it.toLong()*it}
    }
    val best=(-16..16).maxByOrNull{score(it)}?:0
    if(best==0||score(best)<score(0)*1.08)return b
    val m=Matrix().apply{postRotate(-best*.5f)}
    val bounds=RectF(0f,0f,b.width.toFloat(),b.height.toFloat());m.mapRect(bounds);m.postTranslate(-bounds.left,-bounds.top)
    val out=Bitmap.createBitmap(ceil(bounds.width()).toInt(),ceil(bounds.height()).toInt(),Bitmap.Config.ARGB_8888)
    Canvas(out).apply{drawColor(Color.WHITE);drawBitmap(b,m,Paint(Paint.FILTER_BITMAP_FLAG))};return out
}

// Local background normalization helps when the spine of a book casts a shadow.
internal fun normalizePage(src:Bitmap):Bitmap{
    val w=src.width;val h=src.height
    val bg=Bitmap.createScaledBitmap(Bitmap.createScaledBitmap(src,max(1,w/48),max(1,h/48),true),w,h,true)
    val row=IntArray(w);val base=IntArray(w)
    val out=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888)
    for(y in 0 until h){
        src.getPixels(row,0,w,0,y,w,1);bg.getPixels(base,0,w,0,y,w,1)
        for(x in row.indices){val v=(row[x] shr 8 and 255);val paper=base[x] shr 8 and 255
            val g=(242+(v-paper)*3).coerceIn(0,255);row[x]=Color.rgb(g,g,g)}
        out.setPixels(row,0,w,0,y,w,1)
    }
    return out
}

internal fun gutter(ink:IntArray):Int?{
    val w=ink.size;if(w<100)return null
    val threshold=ink.average()*.15
    var count=0;var width=0;var mid=0
    for(i in w/4 until w*3/4){
        count=if(ink[i]<threshold)count+1 else 0
        if(count>width){width=count;mid=i-(count-1)/2}
    }
    return mid.takeIf{width in w/50..w/7 && ink.take(it).average()>threshold*3 && ink.drop(it).average()>threshold*3}
}
internal fun columns(b:Bitmap):List<Bitmap>{
    val ink=IntArray(b.width);val row=IntArray(b.width)
    for(y in b.height/15 until b.height*14/15 step 3){
        b.getPixels(row,0,b.width,0,y,b.width,1)
        for(x in row.indices)if((row[x] and 255)<135)ink[x]++
    }
    val split=gutter(ink)?:return emptyList()
    return listOf(Bitmap.createBitmap(b,0,0,split,b.height),Bitmap.createBitmap(b,split,0,b.width-split,b.height))
}
