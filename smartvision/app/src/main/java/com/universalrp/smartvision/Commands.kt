package com.universalrp.smartvision

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.*

internal fun listen(ctx:Context,ta:Boolean,done:(String)->Unit):SpeechRecognizer? {
    if(android.os.Build.VERSION.SDK_INT<31 || !SpeechRecognizer.isOnDeviceRecognitionAvailable(ctx)) { done("");return null }
    return runCatching {
        SpeechRecognizer.createOnDeviceSpeechRecognizer(ctx).apply {
            setRecognitionListener(object:RecognitionListener{
                override fun onResults(results:Bundle?)=done(results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty())
                override fun onError(error:Int)=done("")
                override fun onReadyForSpeech(params:Bundle?){}
                override fun onBeginningOfSpeech(){}
                override fun onRmsChanged(rmsdB:Float){}
                override fun onBufferReceived(buffer:ByteArray?){}
                override fun onEndOfSpeech(){}
                override fun onPartialResults(partialResults:Bundle?){}
                override fun onEvent(eventType:Int,params:Bundle?){}
            })
            startListening(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).putExtra(RecognizerIntent.EXTRA_LANGUAGE,if(ta) "ta-IN" else "en-IN").putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE,true).putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,RecognizerIntent.LANGUAGE_MODEL_FREE_FORM))
        }
    }.getOrElse {done("");null}
}
