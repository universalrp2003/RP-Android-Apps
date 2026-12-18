package com.universalrp.tamilkeyboard;

import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.Bundle;
import android.speech.*;
import java.util.ArrayList;
import java.util.function.Consumer;

/** Each explicit tap owns one local utterance. Discard late callbacks after focus changes. */
final class Dictation {
    private SpeechRecognizer active;
    void cancel() {
        SpeechRecognizer old=active; active=null;
        if(old!=null){old.cancel();old.destroy();}
    }
    void stop(){if(active!=null)active.stopListening();}
    void start(Context c,boolean tamil,Consumer<String> status, Consumer<String> preview) {
        cancel();
        if(Build.VERSION.SDK_INT<31 || !SpeechRecognizer.isOnDeviceRecognitionAvailable(c)) {
            status.accept("No on-device recognizer");return;
        }
        if(c.checkSelfPermission(android.Manifest.permission.RECORD_AUDIO)!=android.content.pm.PackageManager.PERMISSION_GRANTED){
            status.accept("Allow mic in Tamilan setup");return;
        }
        try {
            SpeechRecognizer session=SpeechRecognizer.createOnDeviceSpeechRecognizer(c);
            active=session;
            session.setRecognitionListener(new RecognitionListener(){
                public void onReadyForSpeech(Bundle b){if(active==session)status.accept("Listening…");}
                public void onBeginningOfSpeech(){}
                public void onEndOfSpeech(){if(active==session)status.accept("Processing…");}
                public void onRmsChanged(float v){}
                public void onBufferReceived(byte[] b){}
                public void onPartialResults(Bundle b){}
                public void onEvent(int e,Bundle b){}
                public void onError(int e){
                    if(active!=session)return;
                    cancel();status.accept(e==12||e==13?"Offline language unavailable":"Voice stopped • retry ("+e+")");
                }
                public void onResults(Bundle b){
                    if(active!=session)return;
                    ArrayList<String> list=b.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
                    cancel();
                    if(list==null||list.isEmpty())status.accept("No speech • retry");
                    else preview.accept(list.get(0).replace(" full stop", ".").replace(" comma", ",").replace(" new line", "\n").replace(" முற்றுப்புள்ளி", ".").replace(" புதிய வரி", "\n"));
                }
            });
            Intent request=new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE,tamil?"ta-IN":"en-IN")
                .putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE,true);
            status.accept("Starting…");session.startListening(request);
        } catch(RuntimeException e){cancel();status.accept("Local speech unavailable");}
    }
}
