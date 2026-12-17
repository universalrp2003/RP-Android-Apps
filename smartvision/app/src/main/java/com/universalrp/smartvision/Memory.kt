package com.universalrp.smartvision

import android.content.Context
import android.graphics.Bitmap
import android.util.Base64
import java.nio.ByteBuffer
import java.nio.ByteOrder
import org.tensorflow.lite.Interpreter
import kotlin.math.sqrt

internal fun similarity(a:ByteArray,b:ByteArray):Double {
    if(a.size!=b.size || a.isEmpty()) return 0.0
    var dot=0.0;var aa=0.0;var bb=0.0
    for(i in a.indices){dot+=a[i]*b[i];aa+=a[i]*a[i];bb+=b[i]*b[i]}
    return dot/sqrt(aa*bb).coerceAtLeast(1.0)
}
internal class Memory(private val ctx:Context){
    private val net by lazy {
        val data=ctx.assets.open("embedding.tflite").use{it.readBytes()}
        Interpreter(ByteBuffer.allocateDirect(data.size).order(ByteOrder.nativeOrder()).apply{put(data);rewind()})
    }
    fun vector(b:Bitmap):ByteArray {
        val shape=net.getInputTensor(0).shape();val h=shape[1];val w=shape[2]
        val side=minOf(b.width,b.height)
        val crop=Bitmap.createBitmap(b,(b.width-side)/2,(b.height-side)/2,side,side)
        val scaled=Bitmap.createScaledBitmap(crop,w,h,true);val pixels=IntArray(w*h)
        scaled.getPixels(pixels,0,w,0,0,w,h)
        val input=ByteBuffer.allocateDirect(w*h*12).order(ByteOrder.nativeOrder())
        for(c in pixels)for(k in 16 downTo 0 step 8)input.putFloat(((c ushr k and 255)-127.5f)/127.5f)
        input.rewind()
        val output=ByteBuffer.allocateDirect(net.getOutputTensor(0).numBytes()).order(ByteOrder.nativeOrder())
        net.run(input,output);output.rewind()
        val floats=FloatArray(output.capacity()/4);output.asFloatBuffer().get(floats)
        val max=floats.maxOf{kotlin.math.abs(it)}.coerceAtLeast(.00001f)
        return ByteArray(floats.size){(floats[it]*127/max).toInt().toByte()}
    }
    fun save(b:Bitmap,label:String){
        val data=Base64.encodeToString(vector(b),Base64.NO_WRAP)
        ctx.getSharedPreferences("vision",0).edit().putString("vector:$data",label).apply()
    }
    fun match(b:Bitmap,query:String="",regions:Boolean=false):String {
        val examples=ctx.getSharedPreferences("vision",0).all.filterKeys{it.startsWith("vector:")}.filterValues{target(it.toString(),query)}
        if(examples.isEmpty())return ""
        val vectors=examples.map{Base64.decode(it.key.substringAfter(':'),Base64.NO_WRAP) to it.value.toString()}
        fun best(image:Bitmap):Pair<Double,String>?{
            val v=vector(image)
            return vectors.map{similarity(v,it.first) to it.second}.maxByOrNull{it.first}
        }
        val main=best(b)
        if(main!=null && main.first>.84)return main.second
        if(!regions)return ""
        val side=(minOf(b.width,b.height)*.65).toInt().coerceAtLeast(1)
        val objects=listOf(0 to (b.height-side)/2,(b.width-side) to (b.height-side)/2,(b.width-side)/2 to 0,(b.width-side)/2 to (b.height-side))
        return objects.mapNotNull{(x,y)->best(Bitmap.createBitmap(b,x,y,side,side))}.maxByOrNull{it.first}?.takeIf{it.first>.9}?.second.orEmpty()
    }
}
