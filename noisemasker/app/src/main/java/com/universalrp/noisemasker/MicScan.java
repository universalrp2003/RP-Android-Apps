package com.universalrp.noisemasker;

import android.annotation.SuppressLint;
import android.content.Context;
import android.media.*;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;

/** Short foreground-only scan. Never writes, plays, or transmits microphone samples. */
final class MicScan {
    interface Callback { void done(MicScan scan, String result); }
    private final Context context;
    private final Callback callback;
    private final Handler main = new Handler(Looper.getMainLooper());
    private volatile boolean cancelled;
    MicScan(Context context, Callback callback) { this.context = context.getApplicationContext(); this.callback = callback; }
    void start() { new Thread(this::run, "mic-scan").start(); }
    void cancel() { cancelled = true; }

    @SuppressLint("MissingPermission") private void run() {
        AudioRecord record = null;
        String result = "Scan stopped: microphone unavailable.";
        try {
            final int rate = 44100;
            int min = AudioRecord.getMinBufferSize(rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT);
            if (min <= 0) throw new IllegalStateException("Capture unsupported");
            AudioManager manager = (AudioManager) context.getSystemService(Context.AUDIO_SERVICE);
            AudioDeviceInfo builtIn = null;
            for (AudioDeviceInfo d : manager.getDevices(AudioManager.GET_DEVICES_INPUTS)) {
                if (d.getType() == AudioDeviceInfo.TYPE_BUILTIN_MIC) { builtIn = d; break; }
            }
            if (builtIn == null) throw new IllegalStateException("No phone microphone found");
            boolean raw = "true".equalsIgnoreCase(manager.getProperty(AudioManager.PROPERTY_SUPPORT_AUDIO_SOURCE_UNPROCESSED));
            record = new AudioRecord.Builder().setAudioSource(raw ? MediaRecorder.AudioSource.UNPROCESSED : MediaRecorder.AudioSource.VOICE_RECOGNITION)
                    .setAudioFormat(new AudioFormat.Builder().setSampleRate(rate).setChannelMask(AudioFormat.CHANNEL_IN_MONO).setEncoding(AudioFormat.ENCODING_PCM_16BIT).build())
                    .setBufferSizeInBytes(Math.max(min, SpectrumSummary.SIZE * 4)).build();
            if (record.getState() != AudioRecord.STATE_INITIALIZED || !record.setPreferredDevice(builtIn)) throw new IllegalStateException("Input unavailable");
            if (cancelled) return;
            record.startRecording();
            AudioDeviceInfo route = record.getRoutedDevice();
            long routeDeadline = SystemClock.elapsedRealtime() + 500;
            while (!cancelled && route == null && SystemClock.elapsedRealtime() < routeDeadline) { SystemClock.sleep(20); route = record.getRoutedDevice(); }
            if (route == null || route.getType() != AudioDeviceInfo.TYPE_BUILTIN_MIC) {
                result = "Scan stopped: could not confirm the phone microphone route.";
                return;
            }
            SpectrumSummary summary = new SpectrumSummary(rate);
            short[] frame = new short[SpectrumSummary.SIZE]; int position = 0;
            long end = SystemClock.elapsedRealtime() + 5000;
            while (!cancelled && SystemClock.elapsedRealtime() < end) {
                AudioDeviceInfo current = record.getRoutedDevice();
                if (current == null || current.getType() != AudioDeviceInfo.TYPE_BUILTIN_MIC) { result = "Scan stopped: microphone route changed."; return; }
                int n = record.read(frame, position, frame.length - position, AudioRecord.READ_NON_BLOCKING);
                if (n < 0) throw new IllegalStateException("Capture failed");
                if (n == 0) { SystemClock.sleep(10); continue; }
                position += n;
                if (position == frame.length) { summary.add(frame); position = 0; }
            }
            SpectrumSummary.Result s = summary.result();
            String spectrum = !s.signal ? "No clear input. Check microphone access and try again." : String.format(java.util.Locale.getDefault(),
                "Strongest bin: about %.0f Hz\nRelative bands: low %.0f%% · mid %.0f%% · high %.0f%%", s.peak, s.low, s.mid, s.high);
            String bandLevel = Double.isInfinite(s.testDbfs) ? "below digital reporting floor (-100 dBFS)" :
                String.format(java.util.Locale.getDefault(), "%.1f dBFS", s.testDbfs);
            result = spectrum + "\n400–600 Hz digital level: " + bandLevel +
                "\n" + (s.nearClipping ? "Near digital clipping; reduce the source and repeat.\n" : "") +
                "Approximate digital input, not dB SPL. Microphone processing may change between scans.";
        } catch (Exception ignored) { result = "Scan stopped: microphone unavailable or access was interrupted."; }
        finally {
            if (record != null) { try { if (record.getRecordingState() == AudioRecord.RECORDSTATE_RECORDING) record.stop(); } catch (Exception ignored) {} record.release(); }
            String output = cancelled ? "Scan stopped." : result;
            main.post(() -> callback.done(this, output));
        }
    }
}
