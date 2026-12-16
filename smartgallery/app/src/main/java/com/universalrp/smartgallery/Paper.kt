package com.universalrp.smartgallery

import android.content.ContentValues
import android.graphics.*
import android.graphics.Canvas
import android.graphics.pdf.PdfDocument
import android.provider.MediaStore
import android.widget.Toast
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.*
import java.io.File
import kotlin.math.*

// Use extremal points of the bright sheet; fall back to the whole photo if uncertain.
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

internal fun scanPage(image:Bitmap)=Adjust(quad=detectSheet(image),contrast=1.5f,light=18f,saturation=0f).render(image)

@androidx.annotation.RequiresApi(29)
internal suspend fun MainActivity.photosPdf(order:List<Shot>, enhance:Boolean):android.net.Uri {
    require(order.size in 1..50)
    val pdf = PdfDocument()
    try {
        order.forEachIndexed { index,s ->
            currentCoroutineContext().ensureActive()
            val raw=loadPhoto(s.uri,1600)
            val image=if(enhance) scanPage(raw) else raw
            val page=pdf.startPage(PdfDocument.PageInfo.Builder(595,842,index+1).create())
            try {
                val scale=min(559f/image.width,806f/image.height)
                val x=(595-image.width*scale)/2;val y=(842-image.height*scale)/2
                page.canvas.drawBitmap(image,null,RectF(x,y,595-x,842-y),Paint(Paint.FILTER_BITMAP_FLAG))
            } finally { pdf.finishPage(page) }
        }
        val uri=checkNotNull(contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI,ContentValues().apply {
            put("_display_name","Gallery_${System.currentTimeMillis()}.pdf");put("mime_type","application/pdf");put("is_pending",1)
        }))
        try {
            checkNotNull(contentResolver.openOutputStream(uri)).use {pdf.writeTo(it)}
            check(contentResolver.update(uri,ContentValues().apply {put("is_pending",0)},null,null)==1)
        } catch(e:Exception){contentResolver.delete(uri,null,null);throw e}
        return uri
    } finally { pdf.close() }
}

@androidx.annotation.RequiresApi(29)
@Composable internal fun MainActivity.PdfDialog(items:List<Shot>, close:()->Unit) {
    var order by remember { mutableStateOf(items.toList()) }
    var scan by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    val scope=rememberCoroutineScope()
    AlertDialog({if(!busy)close()},title={Text(tr("Photos to PDF · A4","படங்கள் PDF"))},text={Column {
        FilterChip(scan,{scan=!scan},{Text(tr("Detect and enhance pages","பக்கங்களைச் சீராக்கு"))})
        LazyColumn(Modifier.heightIn(max=340.dp)) {
            itemsIndexed(order,key={_,s->s.id}) { i,s -> Row {
                Cover(s,Modifier.size(48.dp));Text(s.name,Modifier.weight(1f),maxLines=2)
                for(d in listOf(-1,1)) TextButton({ order=order.toMutableList().apply {add(i+d,removeAt(i))} },enabled=i+d in order.indices && !busy) {Text(if(d<0) "↑" else "↓")}
            } }
        }
        if(busy) LinearProgressIndicator()
    }},confirmButton={TextButton({busy=true;val pages=order;val enhance=scan;scope.launch {
        val ok=withContext(Dispatchers.IO) {runCatching {photosPdf(pages,enhance)}.isSuccess}
        Toast.makeText(this@PdfDialog,if(ok) "PDF saved in Downloads" else "PDF export failed",Toast.LENGTH_LONG).show()
        busy=false;if(ok)close()
    }},enabled=!busy){Text(tr("Save PDF","சேமி"))}},dismissButton={TextButton(close,enabled=!busy){Text(tr("Cancel","ரத்து"))}})
}

internal val MainActivity.signature get()=File(noBackupFilesDir,"signature.png")

@Composable internal fun MainActivity.SignPad(changed:()->Unit) {
    var lines by remember { mutableStateOf(emptyList<List<Offset>>()) }
    androidx.compose.foundation.Canvas(Modifier.fillMaxWidth().height(104.dp).background(androidx.compose.ui.graphics.Color.White).pointerInput(Unit) {
        fun point(p:Offset)=Offset(p.x/size.width,p.y/size.height)
        detectDragGestures(onDragStart={lines=lines+listOf(listOf(point(it)))}) { c,_->
            c.consume(); if(lines.isNotEmpty()) lines=lines.dropLast(1)+listOf(lines.last()+point(c.position))
        }
    }) { lines.forEach { line ->line.zipWithNext { a,b ->drawLine(androidx.compose.ui.graphics.Color.Black,Offset(a.x*size.width,a.y*size.height),Offset(b.x*size.width,b.y*size.height),2.dp.toPx()) } } }
    Row {
        TextButton({lines=emptyList()}){Text(tr("Clear","அழி"))}
        TextButton({
            val image=Bitmap.createBitmap(1200,400,Bitmap.Config.ARGB_8888);val canvas=Canvas(image)
            val pen=Paint(Paint.ANTI_ALIAS_FLAG).apply {strokeWidth=7f;strokeCap=Paint.Cap.ROUND}
            lines.forEach { line->line.zipWithNext { a,b->canvas.drawLine(a.x*1200,a.y*400,b.x*1200,b.y*400,pen) } }
            signature.outputStream().use {image.compress(Bitmap.CompressFormat.PNG,100,it)};changed()
        },enabled=lines.isNotEmpty()){Text(tr("Save signature","கையொப்பம் சேமி"))}
        TextButton({signature.delete();changed()}){Text(tr("Forget","நீக்கு"))}
    }
}

// Optional on-device palette model learns background colours from the image perimeter.
internal fun cutout(source:Bitmap, tolerance:Int, adaptive:Boolean):Bitmap {
    val w=source.width;val h=source.height;val data=IntArray(w*h)
    source.getPixels(data,0,w,0,0,w,h)
    val border=mutableListOf<Int>()
    for(x in 0 until w step max(1,w/150)){border.add(data[x]);border.add(data[w*(h-1)+x])}
    for(y in 0 until h step max(1,h/150)){border.add(data[y*w]);border.add(data[y*w+w-1])}
    val colors=border.groupBy {it and 0xf0f0f0}.values.sortedByDescending {it.size}.take(if(adaptive) 5 else 1).map {it.first()}
    val queue=IntArray(w*h);var end=0;var start=0
    fun add(i:Int) {
        val p=data[i]; if(p ushr 24==0) return
        for(c in colors) {
            val r=(c shr 16 and 255)-(p shr 16 and 255);val g=(c shr 8 and 255)-(p shr 8 and 255);val b=(c and 255)-(p and 255)
            if(r*r+g*g+b*b<=tolerance*tolerance){data[i]=0;queue[end++]=i;break}
        }
    }
    for(x in 0 until w){add(x);add(w*(h-1)+x)};for(y in 0 until h){add(y*w);add(y*w+w-1)}
    while(start<end){val i=queue[start++];if(i%w>0)add(i-1);if(i%w<w-1)add(i+1);if(i>=w)add(i-w);if(i<data.size-w)add(i+w)}
    return Bitmap.createBitmap(data,w,h,Bitmap.Config.ARGB_8888)
}

internal fun MainActivity.decorate(input:Bitmap,s:LayoutSpec):Bitmap {
    when(s.mode) {
        4 -> return scanPage(input)
        5 -> {require(s.width in 1..8192 && s.height in 1..8192 && s.width*s.height<=16000000);return Bitmap.createScaledBitmap(input,s.width,s.height,true)}
        6 -> return cutout(input,s.amount,s.adaptive)
    }
    val out=input.copy(Bitmap.Config.ARGB_8888,true);val canvas=Canvas(out)
    if(s.mode==7){
        val thickness=min(out.width,out.height)*s.amount/500f
        val pen=Paint().apply {color=s.frame;style=Paint.Style.STROKE;strokeWidth=thickness*2}
        canvas.drawRect(0f,0f,out.width.toFloat(),out.height.toFloat(),pen)
        if(s.adaptive){pen.color=Color.rgb(200,158,79);pen.strokeWidth=thickness*.13f;val inset=thickness*.65f;canvas.drawRect(inset,inset,out.width-inset,out.height-inset,pen)}
    } else if(s.mode==8) {
        val mark=checkNotNull(BitmapFactory.decodeFile(signature.absolutePath))
        val width=min(out.width*.8f,out.height*2f)*s.amount/100f
        val x=(out.width-width)*s.x;val y=(out.height-width/3)*s.y
        canvas.drawBitmap(mark,null,RectF(x,y,x+width,y+width/3),Paint(Paint.FILTER_BITMAP_FLAG))
    }
    return out
}
