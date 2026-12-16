package com.universalrp.smartvision

import android.graphics.*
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
private fun render(src:Bitmap,obj:OverlayView.Obj,mode:Int):Bitmap {
    val out=Bitmap.createBitmap(src.width,src.height,Bitmap.Config.ARGB_8888)
    val canvas=Canvas(out);val path=Path()
    for(p in obj.masks) if(p.size>=6){
        path.moveTo(p[0]*src.width/1000,p[1]*src.height/1000)
        for(i in 2 until p.size-1 step 2) path.lineTo(p[i]*src.width/1000,p[i+1]*src.height/1000)
        path.close()
    }
    val paint=Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    when(mode){
        1->canvas.drawColor(Color.WHITE)
        2->canvas.drawColor(Color.rgb(50,180,170))
        3->{paint.colorFilter=ColorMatrixColorFilter(ColorMatrix().apply{setSaturation(0f)});canvas.drawBitmap(src,0f,0f,paint);paint.colorFilter=null}
        4->canvas.drawBitmap(Bitmap.createScaledBitmap(src,32,32,true),null,Rect(0,0,src.width,src.height),paint)
    }
    if(mode==5){paint.color=Color.WHITE;paint.style=Paint.Style.STROKE;paint.strokeWidth=src.width/55f;canvas.drawPath(path,paint)}
    canvas.clipPath(path);canvas.drawBitmap(src,0f,0f,null);return out
}
@Composable internal fun Studio(src:Bitmap,objects:List<OverlayView.Obj>,close:()->Unit){
    val ctx=androidx.compose.ui.platform.LocalContext.current
    val choices=objects.filter{it.masks.any{p->p.size>=6}}
    var index by remember {mutableIntStateOf(0)};var mode by remember { mutableIntStateOf(0) }
    val scope=rememberCoroutineScope()
    val image by produceState<Bitmap?>(null,index,mode){value=null;if(choices.isNotEmpty()) value=withContext(Dispatchers.Default){render(src,choices[index],mode)}}
    val save=rememberLauncherForActivityResult(CreateDocument("image/png")){uri->val output=image;if(uri!=null && output!=null) scope.launch {
        val ok=withContext(Dispatchers.IO){runCatching{ctx.contentResolver.openOutputStream(uri)?.use{output.compress(Bitmap.CompressFormat.PNG,100,it)}==true}.getOrDefault(false)}
        android.widget.Toast.makeText(ctx,if(ok) "PNG saved" else "Save failed",android.widget.Toast.LENGTH_SHORT).show()
    }}
    AlertDialog(close,title={Text(tr("Object studio","படத் திருத்தம்"))},text={Column(Modifier.verticalScroll(rememberScrollState())){
        if(choices.isEmpty()) Text(tr("No usable mask. Try a closer photo.","பொருள் தெளிவாக இல்லை."))
        image?.let{Image(it.asImageBitmap(),null,Modifier.fillMaxWidth().height(240.dp))}
        Row(Modifier.horizontalScroll(rememberScrollState())){ choices.forEachIndexed{i,o-> TextButton({index=i}){Text((if(i==index) "✓ " else "")+o.name+" ${i+1}")}} }
        listOf("Transparent PNG / வெளிப்படை","White / வெள்ளை","Teal / பச்சை","Mono / கருப்பு வெள்ளை","Soft background / மங்கல்","Sticker / ஒட்டுப்படம்").forEachIndexed { i,label->TextButton({mode=i}){Text(if(mode==i) "✓ $label" else label)} }
    }},confirmButton={Button({save.launch("Vision.png")},enabled=image!=null){Text("PNG")}},dismissButton={TextButton(close){Text(tr("Close","மூடு"))}})
}
