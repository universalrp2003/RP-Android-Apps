package com.universalrp.noisemasker;

import android.app.Activity;
import android.content.Context;
import android.media.AudioAttributes;
import android.media.AudioDeviceInfo;
import android.media.AudioFocusRequest;
import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioTrack;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Controlled source for a separate listening device; not anti-noise or ANC. */
public final class ToneActivity extends Activity {
    private final Handler handler = new Handler(Looper.getMainLooper());
    private Session session;
    private AudioManager audio;
    private AudioFocusRequest focus;
    private Button button;
    private TextView status;
    private static final class Session { volatile boolean running = true; }
    private int dp(int n) { return (int)(getResources().getDisplayMetrics().density*n + .5f); }
    @Override public void onCreate(Bundle saved) {
        super.onCreate(saved);
        setVolumeControlStream(AudioManager.STREAM_MUSIC);
        audio = (AudioManager)getSystemService(Context.AUDIO_SERVICE);
        LinearLayout root = new LinearLayout(this); root.setOrientation(LinearLayout.VERTICAL); root.setPadding(dp(24), dp(24), dp(24), dp(24));
        TextView heading = new TextView(this); heading.setText("Controlled test tone"); heading.setTextSize(26); root.addView(heading);
        TextView info = new TextView(this); info.setTextSize(16); info.setPadding(0,dp(16),0,dp(16));
        info.setText("On the second phone only. Disconnect headphones and Bluetooth audio; use the phone speaker. Turn media volume down first. A steady 500 Hz tone plays for at most 15 seconds; tap Stop or leave this screen to stop. Stop if uncomfortable. This is not noise cancellation."); root.addView(info);
        status = new TextView(this); status.setText("Ready"); status.setTextSize(16); root.addView(status);
        button = new Button(this); button.setText("Play test tone"); button.setMinHeight(dp(56)); root.addView(button); setContentView(root);
        button.setOnClickListener(v -> { if (session != null) stop("Stopped"); else startTone(); });
    }
    private void startTone() {
        if (MaskService.active || MaskService.starting) { status.setText("Stop masking before starting the test tone."); return; }
        AudioDeviceInfo speaker = null;
        for (AudioDeviceInfo d : audio.getDevices(AudioManager.GET_DEVICES_OUTPUTS)) {
            if (d.getType() == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER) { speaker = d; break; }
        }
        if (speaker == null) { status.setText("Phone speaker unavailable."); return; }
        Session current = new Session();
        AudioFocusRequest request = new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
            .setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
            .setOnAudioFocusChangeListener(change -> { if (session == current && change != AudioManager.AUDIOFOCUS_GAIN) stop("Stopped: audio interrupted"); }, handler).build();
        if (audio.requestAudioFocus(request) != AudioManager.AUDIOFOCUS_REQUEST_GRANTED) { status.setText("Audio is busy. Try again later."); return; }
        focus = request;
        session = current;
        button.setText("Stop test tone"); status.setText("Starting phone speaker…");
        AudioDeviceInfo output = speaker;
        handler.postDelayed(() -> { if (session == current) stop("Test tone finished."); }, 15000);
        new Thread(() -> play(current, output), "test-tone").start();
    }
    private void play(Session current, AudioDeviceInfo output) {
        AudioTrack track = null; String end = "Test tone finished.";
        try {
            int rate = TestToneWave.RATE, min = AudioTrack.getMinBufferSize(rate, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT);
            if (min <= 0) throw new IllegalStateException();
            track = new AudioTrack.Builder().setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
                .setAudioFormat(new AudioFormat.Builder().setSampleRate(rate).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).setEncoding(AudioFormat.ENCODING_PCM_16BIT).build())
                .setBufferSizeInBytes(Math.max(min,4096)).setTransferMode(AudioTrack.MODE_STREAM).build();
            if (track.getState() != AudioTrack.STATE_INITIALIZED || !track.setPreferredDevice(output)) throw new IllegalStateException();
            if (!current.running) return;
            // Queue silence only, so the route can become active before any tone is sent.
            short[] silence = new short[2048];
            if (track.write(silence, 0, silence.length, AudioTrack.WRITE_NON_BLOCKING) <= 0) throw new IllegalStateException();
            track.play();
            long routeLimit = SystemClock.elapsedRealtime() + 1000;
            while (current.running && track.getRoutedDevice() == null && SystemClock.elapsedRealtime() < routeLimit) SystemClock.sleep(20);
            if (!current.running) return;
            AudioDeviceInfo route = track.getRoutedDevice();
            if (route == null || route.getType() != AudioDeviceInfo.TYPE_BUILTIN_SPEAKER) { end = "Stopped: phone speaker route not confirmed."; return; }
            handler.post(() -> { if (session == current) status.setText("Playing 500 Hz · up to 15 seconds"); });
            short[] data = new short[441]; long samples = 0, max = TestToneWave.FRAMES;
            long deadline = SystemClock.elapsedRealtime() + 15000;
            while (current.running && samples < max && SystemClock.elapsedRealtime() < deadline) {
                route = track.getRoutedDevice();
                if (route == null || route.getType() != AudioDeviceInfo.TYPE_BUILTIN_SPEAKER) { end = "Stopped: audio output changed."; break; }
                int length = (int)Math.min(data.length, max - samples);
                for (int i=0; i<length; i++) {
                    data[i] = TestToneWave.sample(samples + i);
                }
                int written = track.write(data, 0, length, AudioTrack.WRITE_NON_BLOCKING);
                if (written < 0) throw new IllegalStateException();
                samples += written;
                if (written < length) SystemClock.sleep(5);
            }
        } catch (Exception e) { end = "Stopped: audio output unavailable."; }
        finally {
            if (track != null) { try { track.pause(); track.flush(); track.release(); } catch (Exception ignored) {} }
            final String result = end;
            handler.post(() -> finish(current, result));
        }
    }
    private void stop(String message) {
        if (session == null) return;
        session.running = false;
        button.setEnabled(false);
        button.setText("Stopping…");
        status.setText(message);
    }
    private void finish(Session current, String result) {
        if (session != current) return;
        boolean wasRunning = current.running;
        current.running = false;
        session = null;
        if (focus != null) { audio.abandonAudioFocusRequest(focus); focus = null; }
        button.setEnabled(true);
        button.setText("Play test tone");
        if (wasRunning) status.setText(result);
    }
    @Override protected void onPause() { if (session != null) stop("Stopped when screen closed."); super.onPause(); }
}
