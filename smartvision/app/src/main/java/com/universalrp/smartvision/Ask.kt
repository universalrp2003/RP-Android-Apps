package com.universalrp.smartvision

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.universalrp.smartvision.tts.VerifiedVoiceFile
import java.io.File
import kotlinx.coroutines.*

private const val base="https://huggingface.co/ggml-org/SmolVLM-500M-Instruct-GGUF/resolve/72e986006ef53e37cdd3f6d4241c90b0f01df376/"
internal val askFiles=listOf(
    VerifiedVoiceFile("model.gguf",base+"SmolVLM-500M-Instruct-Q8_0.gguf",436806912,"9d4612de6a42214499e301494a3ecc2be0abdd9de44e663bda63f1152fad1bf4"),
    VerifiedVoiceFile("vision.gguf",base+"mmproj-SmolVLM-500M-Instruct-Q8_0.gguf",108783360,"d1eb8b6b23979205fdf63703ed10f788131a3f812c7b1f72e0119d5d81295150")
)
internal fun Context.askDir()=File(filesDir,"smol-72e986")
internal object AskEngine {
    init {System.loadLibrary("askvision")}
    external fun run(path:String,question:String,rgb:ByteArray,w:Int,h:Int):ByteArray?
    fun ask(ctx:Context,b:Bitmap,q:String):String{
        val k= minOf(1f,512f/maxOf(b.width,b.height));val w=maxOf(1,(b.width*k).toInt());val h=maxOf(1,(b.height*k).toInt())
        val pixels=IntArray(w*h);Bitmap.createScaledBitmap(b,w,h,true).getPixels(pixels,0,w,0,0,w,h)
        val rgb=ByteArray(w*h*3){(pixels[it/3] ushr (16-8*(it%3))).toByte()}
        return requireNotNull(run(ctx.askDir().absolutePath,q,rgb,w,h)).decodeToString().substringBefore("<end_of_utterance>")
    }
}
