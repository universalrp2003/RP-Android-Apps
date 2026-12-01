package com.universalrp.noisemasker;

import android.Manifest;
import android.app.Activity;
import android.content.Context;
import android.content.pm.PackageManager;
import android.media.*;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** Bounded, foreground-only, fixed-tone phase experiment, not general ANC. */
public final class CancelActivity extends Activity {
    private static final int RATE = 44100;
    private static final long STEP_MS = 800, SETTLE_MS = 300, MAX_MS = 13000;
    private static final double OUTPUT_AMPLITUDE = .0125; // digital peak, not an acoustic limit
    private final Handler main = new Handler(Looper.getMainLooper());
    private AudioManager audio;
    private AudioFocusRequest focus;
    private Button button;
    private TextView status;
    private Session session;
    private static final class Session { volatile boolean running = true; }
    private int dp(int n) { return (int)(n * getResources().getDisplayMetrics().density + .5f); }
    private TextView label(String text, int size) { TextView v=new TextView(this); v.setText(text); v.setTextSize(size); v.setPadding(0,dp(8),0,dp(8)); return v; }
    @Override public void onCreate(Bundle b) {
        super.onCreate(b);
        setVolumeControlStream(AudioManager.STREAM_MUSIC);
        audio=(AudioManager)getSystemService(Context.AUDIO_SERVICE);
        ScrollView scroll=new ScrollView(this); LinearLayout root=new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL); root.setPadding(dp(24),dp(24),dp(24),dp(24)); scroll.addView(root); setContentView(scroll);
        root.addView(label("Experimental 500 Hz cancellation", 24));
        root.addView(label("A short phase search attempts to reduce a steady 500 Hz tone at this phone's microphone. It can make sound louder. Use the phone speaker only: disconnect Bluetooth and headphones. Set media volume low. Never use overnight or as hearing protection. Stop for discomfort or unexpected sound. No sound level is guaranteed safe.", 16));
        status=label("Ready. Start a separate 500 Hz source, then start this experiment.",16); root.addView(status);
        button=new Button(this); button.setText("Start experiment"); button.setMinHeight(dp(56)); root.addView(button);
        root.addView(label("The microphone is used only during this foreground test. The app generates a bounded tone, not microphone playback. Processing and gain may invalidate results. No audio is saved or sent.",14));
        button.setOnClickListener(v -> { if (session != null) stop("Stopped by user."); else start(); });
    }
    private void start() {
        if (MaskService.active || MaskService.starting) { status.setText("Stop masking first."); return; }
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, 42); return;
        }
        AudioDeviceInfo speaker=null, mic=null;
        for (AudioDeviceInfo d:audio.getDevices(AudioManager.GET_DEVICES_OUTPUTS)) if (d.getType()==AudioDeviceInfo.TYPE_BUILTIN_SPEAKER) { speaker=d; break; }
        for (AudioDeviceInfo d:audio.getDevices(AudioManager.GET_DEVICES_INPUTS)) if (d.getType()==AudioDeviceInfo.TYPE_BUILTIN_MIC) { mic=d; break; }
        if (speaker==null || mic==null) { status.setText("Stopped: built-in speaker or microphone unavailable."); return; }
        Session current=new Session();
        AudioAttributes attrs=new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build();
        AudioFocusRequest request=new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT).setAudioAttributes(attrs)
            .setOnAudioFocusChangeListener(change -> { if (session==current && change!=AudioManager.AUDIOFOCUS_GAIN) stop("Stopped: audio interrupted."); },main).build();
        if (audio.requestAudioFocus(request)!=AudioManager.AUDIOFOCUS_REQUEST_GRANTED) { status.setText("Audio is busy. Try again later."); return; }
        focus=request; session=current; button.setText("Stop experiment"); status.setText("Starting microphone and speaker…");
        AudioDeviceInfo output=speaker, input=mic;
        main.postDelayed(() -> { if (session==current) stop("Stopped: time limit reached."); },MAX_MS);
        new Thread(() -> runExperiment(current, output, input, attrs),"phase-experiment").start();
    }
    @Override public void onRequestPermissionsResult(int code, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(code,permissions,results);
        if (code==42) status.setText(results.length>0 && results[0]==PackageManager.PERMISSION_GRANTED ? "Microphone allowed. Tap Start experiment." : "Microphone permission denied. Experiment not started.");
    }
    private static boolean routed(AudioDeviceInfo d, int type) { return d!=null && d.getType()==type; }
    @android.annotation.SuppressLint("MissingPermission")
    private void runExperiment(Session current, AudioDeviceInfo speaker, AudioDeviceInfo mic, AudioAttributes attrs) {
        AudioTrack track=null; AudioRecord record=null; String result="Stopped: audio unavailable.";
        try {
            int outMin=AudioTrack.getMinBufferSize(RATE,AudioFormat.CHANNEL_OUT_MONO,AudioFormat.ENCODING_PCM_16BIT);
            int inMin=AudioRecord.getMinBufferSize(RATE,AudioFormat.CHANNEL_IN_MONO,AudioFormat.ENCODING_PCM_16BIT);
            if (outMin<=0 || inMin<=0 || outMin>16384 || inMin>32768) throw new IllegalStateException("Unsupported buffers");
            AudioFormat outputFormat=new AudioFormat.Builder().setSampleRate(RATE).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).setEncoding(AudioFormat.ENCODING_PCM_16BIT).build();
            AudioFormat inputFormat=new AudioFormat.Builder().setSampleRate(RATE).setChannelMask(AudioFormat.CHANNEL_IN_MONO).setEncoding(AudioFormat.ENCODING_PCM_16BIT).build();
            track=new AudioTrack.Builder().setAudioAttributes(attrs).setAudioFormat(outputFormat).setBufferSizeInBytes(Math.max(outMin,4096)).setTransferMode(AudioTrack.MODE_STREAM).build();
            boolean raw="true".equalsIgnoreCase(audio.getProperty(AudioManager.PROPERTY_SUPPORT_AUDIO_SOURCE_UNPROCESSED));
            record=new AudioRecord.Builder().setAudioSource(raw ? MediaRecorder.AudioSource.UNPROCESSED : MediaRecorder.AudioSource.VOICE_RECOGNITION)
                .setAudioFormat(inputFormat).setBufferSizeInBytes(Math.max(inMin,8192)).build();
            if (track.getState()!=AudioTrack.STATE_INITIALIZED || record.getState()!=AudioRecord.STATE_INITIALIZED ||
                    !track.setPreferredDevice(speaker) || !record.setPreferredDevice(mic)) throw new IllegalStateException("Devices unavailable");
            if (!current.running) return;
            short[] silence=new short[2048];
            if (track.write(silence,0,silence.length,AudioTrack.WRITE_NON_BLOCKING)<=0) throw new IllegalStateException("Output unavailable");
            track.play(); record.startRecording();
            long routeDeadline=SystemClock.elapsedRealtime()+1000;
            while (current.running && (track.getRoutedDevice()==null || record.getRoutedDevice()==null) && SystemClock.elapsedRealtime()<routeDeadline) SystemClock.sleep(10);
            if (!current.running) return;
            if (!routed(track.getRoutedDevice(),AudioDeviceInfo.TYPE_BUILTIN_SPEAKER) || !routed(record.getRoutedDevice(),AudioDeviceInfo.TYPE_BUILTIN_MIC)) {
                result="Stopped: built-in audio routes not confirmed."; return;
            }
            main.post(() -> { if (session==current && current.running) status.setText("Microphone active. Searching phases; stop if uncomfortable."); });
            long begin=SystemClock.elapsedRealtime(), stepStart=begin, outFrame=0;
            int step=0, selected=-1, offset=0, pending=0; double baseline=0, second=0, targetCos=0, targetSin=0, actualCos=0, actualSin=0;
            double[] trial=new double[PhaseSearch.PHASES]; PhaseSearch.Meter meter=new PhaseSearch.Meter(RATE);
            short[] out=new short[441], input=new short[441];
            while (current.running && SystemClock.elapsedRealtime()-begin<MAX_MS) {
                if (!routed(track.getRoutedDevice(),AudioDeviceInfo.TYPE_BUILTIN_SPEAKER) || !routed(record.getRoutedDevice(),AudioDeviceInfo.TYPE_BUILTIN_MIC)) { result="Stopped: audio route changed."; break; }
                long now=SystemClock.elapsedRealtime();
                int count=record.read(input,0,input.length,AudioRecord.READ_NON_BLOCKING);
                if (count<0) throw new IllegalStateException("Capture failed");
                boolean clipped=false;
                for (int i=0;i<count;i++) if (Math.abs((int)input[i])>=32760) { clipped=true; break; }
                if (clipped) { result="Stopped: input near clipping."; break; }
                if (now-stepStart>=SETTLE_MS && count>0) meter.add(input,count);
                if (now-stepStart>=STEP_MS) {
                    if (meter.count()<8000) { result="Stopped: insufficient microphone data."; break; }
                    double power=meter.tonePower();
                    if (step==0) {
                        if (power<PhaseSearch.MIN_POWER || meter.coherence()<PhaseSearch.MIN_COHERENCE) { result="No clear steady 500 Hz tone. No phase search was run."; break; }
                        baseline=power;
                    } else if (step<=PhaseSearch.PHASES) {
                        trial[step-1]=power;
                        if (power>baseline*4) { result="Stopped: 500 Hz input increased substantially during search."; break; }
                    } else if (step==9) {
                        second=power; selected=PhaseSearch.choose(baseline,second,trial);
                        if (meter.coherence()<PhaseSearch.MIN_COHERENCE || selected<0) { result="Inconclusive: tone changed or no promising phase found."; break; }
                    } else {
                        double reference=Math.min(baseline,second);
                        double change=10*Math.log10(Math.max(power,1e-12)/reference);
                        result=String.format(java.util.Locale.getDefault(),"Finished. Local 500 Hz digital change: %+.1f dB (experimental, not SPL). Processing, drift and position may invalidate this. Independent verification needed.",change);
                        break;
                    }
                    step++; stepStart=now; meter=new PhaseSearch.Meter(RATE);
                    int phase = step>=1 && step<=8 ? step-1 : step==10 ? selected : -1;
                    targetCos=phase<0 ? 0 : OUTPUT_AMPLITUDE*Math.cos(2*Math.PI*phase/PhaseSearch.PHASES);
                    targetSin=phase<0 ? 0 : OUTPUT_AMPLITUDE*Math.sin(2*Math.PI*phase/PhaseSearch.PHASES);
                }
                if (pending==0) {
                    for(int i=0;i<out.length;i++,outFrame++) {
                        actualCos += .002*(targetCos-actualCos); actualSin += .002*(targetSin-actualSin);
                        double angle=2*Math.PI*500*(outFrame%RATE)/RATE;
                        out[i]=(short)Math.round(32767*(actualCos*Math.sin(angle)+actualSin*Math.cos(angle)));
                    }
                    offset=0; pending=out.length;
                }
                int written=track.write(out,offset,pending,AudioTrack.WRITE_NON_BLOCKING);
                if (written<0) throw new IllegalStateException("Playback failed");
                offset+=written; pending-=written;
                if (written==0 || count==0) SystemClock.sleep(3);
            }
        } catch (Exception ignored) { result="Stopped: audio input/output unavailable or interrupted."; }
        finally {
            if (track!=null) { try { track.pause(); track.flush(); } catch (Exception ignored) {} try { track.release(); } catch (Exception ignored) {} }
            if (record!=null) { try { if (record.getRecordingState()==AudioRecord.RECORDSTATE_RECORDING) record.stop(); } catch (Exception ignored) {} try { record.release(); } catch (Exception ignored) {} }
            final String finished=result; main.post(() -> finish(current,finished));
        }
    }
    private void stop(String text) {
        if (session==null) return;
        session.running=false; button.setEnabled(false); button.setText("Stopping…"); status.setText(text);
    }
    private void finish(Session current,String text) {
        if (session!=current) return;
        boolean update=current.running; current.running=false; session=null;
        if (focus!=null) { audio.abandonAudioFocusRequest(focus); focus=null; }
        button.setEnabled(true); button.setText("Start experiment");
        if (update) status.setText(text);
    }
    @Override protected void onPause() { if (session!=null) stop("Stopped when screen closed."); super.onPause(); }
}
