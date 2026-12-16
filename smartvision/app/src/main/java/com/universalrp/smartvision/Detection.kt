package com.universalrp.smartvision

import android.content.Context
import android.graphics.Bitmap
import org.tensorflow.lite.task.vision.detector.ObjectDetector
import org.tensorflow.lite.support.image.TensorImage
import com.google.zxing.*
import com.google.zxing.common.HybridBinarizer

internal class Detection(ctx:Context){
    private val detector by lazy { ObjectDetector.createFromFileAndOptions(ctx,"objects.tflite",ObjectDetector.ObjectDetectorOptions.builder().setMaxResults(15).setScoreThreshold(.2f).build()) }
    fun detect(b:Bitmap)=detector.detect(TensorImage.fromBitmap(b)).mapIndexed { i,d->
        val c=d.categories.first();val r=d.boundingBox
        OverlayView.Obj(i+40,c.label,c.score.toDouble(),floatArrayOf(r.left*1000/b.width,r.top*1000/b.height,r.right*1000/b.width,r.bottom*1000/b.height),emptyList())
    }
}
internal fun barcode(b:Bitmap):String {
    val pixels=IntArray(b.width*b.height);b.getPixels(pixels,0,b.width,0,0,b.width,b.height)
    val source=RGBLuminanceSource(b.width,b.height,pixels)
    return try { MultiFormatReader().decode(BinaryBitmap(HybridBinarizer(source)),mapOf(DecodeHintType.TRY_HARDER to true)).text }catch(_:ReaderException){""}
}
