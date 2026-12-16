package com.universalrp.smartvision

import android.graphics.Bitmap
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp

@Composable internal fun Region(photo:Bitmap,close:()->Unit,read:(Bitmap)->Unit){
    var area by remember{mutableStateOf(Rect(0f,0f,1f,1f))}
    AlertDialog(close,title={Text(tr("Drag around one column","ஒரு பத்தியைச் சுற்றி இழுக்கவும்"))},text={Column{
        Box(Modifier.fillMaxWidth().heightIn(max=360.dp).aspectRatio(photo.width.toFloat()/photo.height,matchHeightConstraintsFirst=true)){
            Image(photo.asImageBitmap(),null,Modifier.fillMaxSize(),contentScale=androidx.compose.ui.layout.ContentScale.FillBounds)
            Canvas(Modifier.fillMaxSize().pointerInput(Unit){
                var from=Offset.Zero
                fun unit(p:Offset)=Offset((p.x/size.width).coerceIn(0f,1f),(p.y/size.height).coerceIn(0f,1f))
                detectDragGestures(onDragStart={from=unit(it)}){change,_->change.consume();val to=unit(change.position);area=Rect(minOf(from.x,to.x),minOf(from.y,to.y),maxOf(from.x,to.x),maxOf(from.y,to.y))}
            }){
                drawRect(Color.Yellow,Offset(area.left*size.width,area.top*size.height),Size(area.width*size.width,area.height*size.height),style=Stroke(5f))
            }
        }
        Row(Modifier.horizontalScroll(rememberScrollState())){
            TextButton({area=Rect(0f,0f,.5f,1f)}){Text(tr("Left","இடது"))}
            TextButton({area=Rect(.5f,0f,1f,1f)}){Text(tr("Right","வலது"))}
            TextButton({area=Rect(0f,0f,1f,1f)}){Text(tr("All","முழுவதும்"))}
        }
    }},confirmButton={Button({read(Bitmap.createBitmap(photo,(area.left*photo.width).toInt(),(area.top*photo.height).toInt(),(area.width*photo.width).toInt(),(area.height*photo.height).toInt()))},enabled=area.width*photo.width>=24&&area.height*photo.height>=24){Text(tr("Read selection","தேர்வைப் படி"))}},dismissButton={TextButton(close){Text(tr("Cancel","ரத்து"))}})
}
