package com.universalrp.noisemasker;

import android.app.*;
import android.content.*;
import android.media.*;
import android.os.*;

/** Explicitly started playback session: never starts on boot or restarts after process death. */
public final class MaskService extends Service {
    static final String START = "com.universalrp.noisemasker.START", STOP = "com.universalrp.noisemasker.STOP", UPDATE = "com.universalrp.noisemasker.UPDATE";
    static volatile boolean active, starting;
    static volatile String status = "Ready";
    static volatile int uiLevel = 10, uiMinutes = 30;
    static volatile NoiseGenerator.Color uiColor = NoiseGenerator.Color.PINK;
    private static final class Session { volatile boolean running = true; }
    private volatile Session session;
    private volatile float level;
    private volatile NoiseGenerator.Color color;
    private AudioManager manager;
    private AudioFocusRequest focus;
    private AudioManager.OnAudioFocusChangeListener focusListener;
    private final Handler main = new Handler(Looper.getMainLooper());
    private boolean receiverRegistered;
    private final BroadcastReceiver noisy = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) { end("Stopped: audio output disconnected"); }
    };

    @Override public void onCreate() {
        super.onCreate();
        manager = (AudioManager)getSystemService(AUDIO_SERVICE);
        getSystemService(NotificationManager.class).createNotificationChannel(new NotificationChannel("mask", "Sound playback", NotificationManager.IMPORTANCE_LOW));
    }
    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        String action = intent == null ? null : intent.getAction();
        if (START.equals(action)) starting = false;
        if (STOP.equals(action)) { end("Stopped"); return START_NOT_STICKY; }
        if (UPDATE.equals(action)) { if (session != null) readSettings(intent); return START_NOT_STICKY; }
        if (!START.equals(action) || session != null) return START_NOT_STICKY;
        startForeground(41, notification());
        readSettings(intent);
        focusListener = change -> { if (change != AudioManager.AUDIOFOCUS_GAIN) end("Stopped: audio interrupted"); };
        focus = new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                .setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
                .setOnAudioFocusChangeListener(focusListener, main).build();
        if (manager.requestAudioFocus(focus) != AudioManager.AUDIOFOCUS_REQUEST_GRANTED) {
            end("Could not start: audio focus unavailable"); return START_NOT_STICKY;
        }
        registerReceiver(noisy, new IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY));
        receiverRegistered = true;
        Session current = new Session(); session = current; active = true; status = "Playing · stop anytime";
        int minutes = Math.max(1, Math.min(480, intent.getIntExtra("minutes", 30)));
        uiMinutes = minutes;
        long deadline = SystemClock.elapsedRealtime() + minutes * 60_000L;
        new Thread(() -> play(current, deadline), "mask-audio").start();
        return START_NOT_STICKY;
    }
    private void readSettings(Intent i) {
        level = Math.max(0, Math.min(100, i.getIntExtra("level", 10))) / 400f;
        try { color = NoiseGenerator.Color.valueOf(i.getStringExtra("color")); }
        catch (Exception e) { color = NoiseGenerator.Color.PINK; }
        uiLevel = Math.max(0, Math.min(100, i.getIntExtra("level", 10))); uiColor = color;
    }
    private void play(Session current, long deadline) {
        AudioTrack track = null;
        String reason = "Stopped";
        try {
            int min = AudioTrack.getMinBufferSize(44100, AudioFormat.CHANNEL_OUT_STEREO, AudioFormat.ENCODING_PCM_16BIT);
            if (min <= 0) throw new IllegalStateException("Output unavailable");
            track = new AudioTrack.Builder().setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
                .setAudioFormat(new AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT).setSampleRate(44100).setChannelMask(AudioFormat.CHANNEL_OUT_STEREO).build())
                .setTransferMode(AudioTrack.MODE_STREAM).setBufferSizeInBytes(Math.max(min, 8192)).build();
            if (track.getState() != AudioTrack.STATE_INITIALIZED) throw new IllegalStateException("Output unavailable");
            NoiseGenerator generator = new NoiseGenerator(System.nanoTime());
            short[] data = new short[2048];
            track.play();
            while (current.running && SystemClock.elapsedRealtime() < deadline) {
                generator.fill(data, color, level);
                int offset = 0;
                while (current.running && offset < data.length) {
                    int n = track.write(data, offset, data.length - offset);
                    if (n <= 0) throw new IllegalStateException("Output stopped");
                    offset += n;
                }
            }
            if (current.running) reason = "Timer finished";
        } catch (Exception e) { reason = "Stopped: audio output error"; }
        finally {
            if (track != null) { try { track.pause(); track.flush(); track.release(); } catch (Exception ignored) {} }
            if (current.running) { final String message = reason; main.post(() -> { if (session == current) end(message); }); }
        }
    }
    private void end(String message) {
        Session old = session; session = null; if (old != null) old.running = false;
        active = false; status = message;
        if (receiverRegistered) { unregisterReceiver(noisy); receiverRegistered = false; }
        if (focus != null) { manager.abandonAudioFocusRequest(focus); focus = null; }
        stopForeground(STOP_FOREGROUND_REMOVE); stopSelf();
    }
    private Notification notification() {
        PendingIntent open = PendingIntent.getActivity(this, 0, new Intent(this, MainActivity.class), PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        PendingIntent stop = PendingIntent.getService(this, 1, new Intent(this, MaskService.class).setAction(STOP), PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        return new Notification.Builder(this, "mask").setSmallIcon(android.R.drawable.ic_media_play).setContentTitle("NoiseMasker")
            .setContentText("Sound masking is playing").setContentIntent(open).setOngoing(true)
            .addAction(new Notification.Action.Builder(null, "Stop", stop).build()).build();
    }
    @Override public void onDestroy() { if (session != null) end("Stopped"); super.onDestroy(); }
    @Override public IBinder onBind(Intent intent) { return null; }
}
