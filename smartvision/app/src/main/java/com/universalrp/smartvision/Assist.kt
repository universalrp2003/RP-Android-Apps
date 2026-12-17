package com.universalrp.smartvision

import android.graphics.*
import androidx.camera.core.*
import androidx.compose.runtime.*
import androidx.compose.material3.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.ui.Modifier
import android.content.SharedPreferences
import java.util.concurrent.Executor

private val families=listOf(
    "bin|trash box|dustbin|trash can|garbage bin|waste bin|wastebasket|குப்பைத்தொட்டி|குப்பை தொட்டி|குப்பைத் தொட்டி|குப்பைத் தொட்டி|குப்ப தொட்டி",
    "leg|legs|கால்|கால்கள்","shoe|shoes|sandal|sandals|slipper|slippers|footwear|flip flops|செருப்பு|காலணி",
    "phone|mobile|cell phone|smartphone|கைபேசி", "glasses|spectacles|eyeglasses|கண்ணாடி",
    "bucket|pail|வாளி","keys|key|keychain|சாவி","wallet|purse|பணப்பை"
).map{it.split('|')}
internal fun target(label:String,q:String):Boolean{
    val key=q.trim().lowercase().replace("குப்பைத் தொட்டி","குப்பைத்தொட்டி");val text=label.trim().lowercase()
    return text.contains(key)||families.any{group->key in group && group.any{text==it||text.endsWith(" $it")}}
}
internal fun sample(b:Bitmap,x:Float,y:Float):Int{
    val px=IntArray(225)
    for(i in px.indices){val u=(x+(i%15-7)*.004f)*b.width;val v=(y+(i/15-7)*.004f)*b.height
        px[i]=b.getPixel(u.toInt().coerceIn(0,b.width-1),v.toInt().coerceIn(0,b.height-1))}
    fun channel(k:Int)=px.map{it shr k and 255}.sorted()[112]
    return Color.rgb(channel(16),channel(8),channel(0))
}
internal fun captureText(capture:ImageCapture,executor:Executor,done:(Bitmap?)->Unit){
    capture.takePicture(executor,object:ImageCapture.OnImageCapturedCallback(){
        override fun onError(exception:ImageCaptureException){done(null)}
        override fun onCaptureSuccess(image:ImageProxy){
            val b=try{val src=image.toBitmap();val factor=minOf(1f,3000f/maxOf(src.width,src.height))
                Bitmap.createBitmap(src,0,0,src.width,src.height,Matrix().apply{postRotate(image.imageInfo.rotationDegrees.toFloat());postScale(factor,factor)},true)
            }catch(_:Exception){null}finally{image.close()};done(b)
        }
    })
}
internal fun preparePage(src:Bitmap,prefs:SharedPreferences):Bitmap{
    val layout=prefs.getInt("layout",3)
    val b=if(layout==3)scan(src) else src
    val w=b.width;val h=b.height
    val crop=if(layout==4)Bitmap.createBitmap(b,w/3,0,maxOf(1,w/3),h) else b
    if(!prefs.getBoolean("invert",false))return crop
    val out=Bitmap.createBitmap(crop.width,crop.height,Bitmap.Config.ARGB_8888)
    Canvas(out).drawBitmap(crop,0f,0f,Paint().apply{colorFilter=ColorMatrixColorFilter(floatArrayOf(-1f,0f,0f,0f,255f,0f,-1f,0f,0f,255f,0f,0f,-1f,0f,255f,0f,0f,0f,1f,0f))});return out
}
@Composable internal fun ReaderOptions(prefs:SharedPreferences){
    var lang by remember{mutableStateOf(prefs.getString("ocrLang","tam"))}
    var layout by remember{mutableIntStateOf(prefs.getInt("layout",3))}
    var invert by remember{mutableStateOf(prefs.getBoolean("invert",false))}
    Row(Modifier.horizontalScroll(rememberScrollState())){
        for((key,title)in listOf("tam" to "தமிழ்","eng" to "English","tam+eng" to tr("Mixed","இரண்டும்"))){TextButton({lang=key;prefs.edit().putString("ocrLang",key).apply()}){Text(if(lang==key)"✓ $title" else title)}}
    }
    Row(Modifier.horizontalScroll(rememberScrollState())){
        for((key,title)in listOf(3 to tr("Newspaper","செய்தித்தாள்"),4 to tr("Centre third","நடு பத்தி"),6 to tr("Book","நூல்"),11 to tr("Sign","பலகை"))){TextButton({layout=key;prefs.edit().putInt("layout",key).apply()}){Text(if(layout==key)"✓ $title" else title)}}
        TextButton({invert=!invert;prefs.edit().putBoolean("invert",invert).apply()}){Text(tr("Invert","எதிர்நிறம்")+if(invert)" ✓" else "")}
    }
}

internal fun possibleBin(label:String,q:String):Boolean =
    q.isNotBlank() && target("dustbin",q) && label.lowercase() in setOf("basket","plastic basket","laundry basket")

internal fun reliableReading(text:String,score:Int):Boolean {
    if(score<85 || text.count{it.isLetter()}<4)return false
    val tokens=text.split(Regex("\\s+")).filter{it.isNotBlank()}
    val odd=tokens.count{word->
        val latin=word.any{it.lowercaseChar() in 'a'..'z'}
        (latin && word.any{it.code in 0xb80..0xbff || it.isDigit()}) || word.any{it in "|{}~^"}
    }
    return odd*12<tokens.size
}
internal fun heardOnce(raw:String):String=raw.split(Regex("[?!.]+" )).map{it.trim()}.filter{it.isNotBlank()}.distinct().joinToString(". ").take(120)
