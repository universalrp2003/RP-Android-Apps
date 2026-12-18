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
    // Setup and IME share the main thread and the same Android service quota.
    private static long nextStart;
    private static Dictation owner;
    private SpeechRecognizer active;
    private boolean stopping;
    boolean running(){return active!=null;}
    private void release(boolean abort){
        SpeechRecognizer old=active;
        if(old==null)return;
        active=null;
        owner=null;
        stopping=false;
        nextStart=android.os.SystemClock.elapsedRealtime()+1500;
        try { if(abort)old.cancel(); } finally { old.destroy(); }
    }
    void cancel() {
        release(true);
    }
    void stop(){if(active!=null && !stopping){stopping=true;active.stopListening();}}
    void start(Context c,boolean tamil,Consumer<String> status, Consumer<String> preview) {
        if(owner!=null){status.accept("Voice already active • stop first");return;}
        long wait=nextStart-android.os.SystemClock.elapsedRealtime();
        if(wait>0){status.accept("Wait "+((wait+999)/1000)+" s • tap mic again");return;}
        if(Build.VERSION.SDK_INT<31 || !SpeechRecognizer.isOnDeviceRecognitionAvailable(c)) {
            status.accept("No on-device recognizer");return;
        }
        if(c.checkSelfPermission(android.Manifest.permission.RECORD_AUDIO)!=android.content.pm.PackageManager.PERMISSION_GRANTED){
            status.accept("Allow mic in Tamilan setup");return;
        }
        try {
            SpeechRecognizer session=SpeechRecognizer.createOnDeviceSpeechRecognizer(c);
            active=session;owner=this;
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
                    release(false);
                    if(e==SpeechRecognizer.ERROR_TOO_MANY_REQUESTS){
                        nextStart=android.os.SystemClock.elapsedRealtime()+30000;
                        status.accept("Android limit (10) • wait 30 s");
                    } else if(e==12||e==13)status.accept("Offline language unavailable");
                    else if(e==9)status.accept("Check microphone access");
                    else if(e==8)status.accept("Recognizer busy • try later");
                    else status.accept("Voice stopped ("+e+")");
                }
                public void onResults(Bundle b){
                    if(active!=session)return;
                    ArrayList<String> list=b.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
                    release(false);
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
