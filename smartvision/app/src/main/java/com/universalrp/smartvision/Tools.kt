package com.universalrp.smartvision

import android.graphics.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import android.content.Context
import android.net.Uri
import android.provider.MediaStore
import androidx.compose.runtime.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.dp
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.CreateDocument
import kotlinx.coroutines.*

internal fun Context.recentPhotos():List<Pair<Uri,String>> {
    val base=MediaStore.Images.Media.EXTERNAL_CONTENT_URI
    return buildList {
        contentResolver.query(base,arrayOf("_id","_display_name"),null,null,"date_added DESC")?.use { c ->
            while(size<100 && c.moveToNext()) add(android.content.ContentUris.withAppendedId(base,c.getLong(0)) to (c.getString(1) ?: "Image"))
        }
    }
}
internal fun colour(c:Int,ta:Boolean):String {
    val hsv=FloatArray(3);Color.colorToHSV(c,hsv)
    val i=when { hsv[2]<.16->0;hsv[1]<.24->if(hsv[2]>.84)1 else 2;hsv[0]<15||hsv[0]>=345->3;hsv[0]<42->if(hsv[2]<.7)4 else 5;hsv[0]<70->6;hsv[0]<160->7;hsv[0]<195->8;hsv[0]<255->9;hsv[0]<295->10;else->11 }
    return (if(ta) "கருப்பு வெள்ளை சாம்பல் சிவப்பு பழுப்பு ஆரஞ்சு மஞ்சள் பச்சை வான்நீலம் நீலம் ஊதா இளஞ்சிவப்பு" else "Black White Grey Red Brown Orange Yellow Green Cyan Blue Purple Pink").split(' ')[i]
}
private data class Stroke(val points:List<androidx.compose.ui.geometry.Offset>,val radius:Float,val add:Boolean)
private fun render(src:Bitmap,obj:OverlayView.Obj,mode:Int,edits:List<Stroke>,saturation:Float):Bitmap {
    val out=Bitmap.createBitmap(src.width,src.height,Bitmap.Config.ARGB_8888)
    val canvas=Canvas(out);val path=Path()
    for(p in obj.masks) if(p.size>=6){
        path.moveTo(p[0]*src.width/1000,p[1]*src.height/1000)
        for(i in 2 until p.size-1 step 2) path.lineTo(p[i]*src.width/1000,p[i+1]*src.height/1000)
        path.close()
    }
    for(edit in edits){
        val brush=Path();val first=edit.points.first();brush.moveTo(first.x,first.y)
        for(point in edit.points)brush.lineTo(point.x,point.y)
        val region=Path();Paint().apply{style=Paint.Style.STROKE;strokeWidth=edit.radius*2;strokeCap=Paint.Cap.ROUND;strokeJoin=Paint.Join.ROUND}.getFillPath(brush,region)
        region.addCircle(first.x,first.y,edit.radius,Path.Direction.CW)
        path.op(region,if(edit.add)Path.Op.UNION else Path.Op.DIFFERENCE)
    }
    val paint=Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    when(mode){
        1->canvas.drawColor(Color.WHITE)
        2->canvas.drawColor(Color.rgb(50,180,170))
        3->{paint.colorFilter=ColorMatrixColorFilter(ColorMatrix().apply{setSaturation(0f)});canvas.drawBitmap(src,0f,0f,paint);paint.colorFilter=null}
        4->canvas.drawBitmap(Bitmap.createScaledBitmap(src,32,32,true),null,Rect(0,0,src.width,src.height),paint)
    }
    if(mode==5){paint.color=Color.WHITE;paint.style=Paint.Style.STROKE;paint.strokeWidth=src.width/55f;canvas.drawPath(path,paint)}
    canvas.clipPath(path);paint.style=Paint.Style.FILL;paint.colorFilter=ColorMatrixColorFilter(ColorMatrix().apply{setSaturation(saturation)});canvas.drawBitmap(src,0f,0f,paint);return out
}
@Composable internal fun Studio(src:Bitmap,objects:List<OverlayView.Obj>,close:()->Unit){
    val ctx=androidx.compose.ui.platform.LocalContext.current
    val choices=objects.filter{it.masks.any{p->p.size>=6}}
    var index by remember {mutableIntStateOf(0)};var mode by remember { mutableIntStateOf(0) }
    val scope=rememberCoroutineScope()
    var edits by remember(index){mutableStateOf(listOf<Stroke>())}
    var redo by remember(index){mutableStateOf(listOf<Stroke>())}
    var brush by remember{mutableIntStateOf(0)}
    var radius by remember{mutableFloatStateOf(.03f)}
    var saturation by remember{mutableFloatStateOf(1f)}
    val image by produceState<Bitmap?>(null,index,mode,edits,saturation){value=null;if(choices.isNotEmpty()) value=withContext(Dispatchers.Default){render(src,choices[index],mode,edits,saturation)}}
    val save=rememberLauncherForActivityResult(CreateDocument("image/png")){uri->val output=image;if(uri!=null && output!=null) scope.launch {
        val ok=withContext(Dispatchers.IO){runCatching{ctx.contentResolver.openOutputStream(uri)?.use{output.compress(Bitmap.CompressFormat.PNG,100,it)}==true}.getOrDefault(false)}
        android.widget.Toast.makeText(ctx,if(ok) "PNG saved" else "Save failed",android.widget.Toast.LENGTH_SHORT).show()
    }}
    AlertDialog(close,title={Text(tr("Object studio","படத் திருத்தம்"))},text={Column(Modifier.verticalScroll(rememberScrollState())){
        if(choices.isEmpty()) Text(tr("No usable mask. Try a closer photo.","பொருள் தெளிவாக இல்லை."))
        if(choices.isNotEmpty()){
            Row(Modifier.horizontalScroll(rememberScrollState())){
                listOf(tr("View","பார்"),tr("Restore","மீட்டு"),tr("Erase","அழி")).forEachIndexed{i,t->TextButton({brush=i}){Text(if(i==brush)"✓ $t" else t)}}
                TextButton({redo=redo+edits.last();edits=edits.dropLast(1)},enabled=edits.isNotEmpty()){Text(tr("Undo","முந்தைய"))}
                TextButton({edits=edits+redo.last();redo=redo.dropLast(1)},enabled=redo.isNotEmpty()){Text(tr("Redo","மீண்டும்"))}
            }
            Box(Modifier.fillMaxWidth().height(240.dp).pointerInput(brush,radius,index){
                if(brush!=0){
                    val scale=minOf(size.width.toFloat()/src.width,size.height.toFloat()/src.height)
                    val shift=androidx.compose.ui.geometry.Offset((size.width-src.width*scale)/2,(size.height-src.height*scale)/2)
                    var points=mutableListOf<androidx.compose.ui.geometry.Offset>()
                    detectDragGestures(onDragStart={points=mutableListOf((it-shift)/scale)},onDragEnd={if(points.isNotEmpty()){edits=edits+Stroke(points,radius*src.width,brush==1);redo=emptyList()}},onDrag={change,_->change.consume();points.add((change.position-shift)/scale)})
                }
            }){
                if(brush==1)Image(src.asImageBitmap(),null,Modifier.fillMaxSize(),alpha=.35f)
                image?.let{Image(it.asImageBitmap(),null,Modifier.fillMaxSize())}
            }
            if(brush!=0){Text(tr("Brush size • drag to paint","தூரிகை அளவு"));Slider(radius,{radius=it},valueRange=.005f.. .1f)}
            Text(tr("Subject saturation","வண்ணச் செறிவு"));Slider(saturation,{saturation=it},valueRange=0f..2f)
        }
        Row(Modifier.horizontalScroll(rememberScrollState())){ choices.forEachIndexed{i,o-> TextButton({index=i}){Text((if(i==index) "✓ " else "")+o.name+" ${i+1}")}} }
        listOf("Transparent PNG / வெளிப்படை","White / வெள்ளை","Teal / பச்சை","Mono / கருப்பு வெள்ளை","Soft background / மங்கல்","Sticker / ஒட்டுப்படம்").forEachIndexed { i,label->TextButton({mode=i}){Text(if(mode==i) "✓ $label" else label)} }
    }},confirmButton={Button({save.launch("Vision.png")},enabled=image!=null){Text("PNG")}},dismissButton={TextButton(close){Text(tr("Close","மூடு"))}})
}
