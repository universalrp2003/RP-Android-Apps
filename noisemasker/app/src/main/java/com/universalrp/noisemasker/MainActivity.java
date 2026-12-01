package com.universalrp.noisemasker;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.widget.*;

public final class MainActivity extends Activity {
    private Spinner sounds, timer;
    private SeekBar level;
    private TextView state, levelLabel;
    private Button toggle, scanButton;
    private TextView scanStatus;
    private MicScan scan;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable refresh = new Runnable() { public void run() { updateState(); handler.postDelayed(this, 500); } };
    private final String[] colors = {"Pink", "Brown", "White"};
    private final int[] minutes = {15, 30, 60, 120, 240, 480};
    private int dp(float n) { return (int)(n * getResources().getDisplayMetrics().density + .5f); }
    private TextView text(String s, int size, int color) {
        TextView v = new TextView(this); v.setText(s); v.setTextSize(size); v.setTextColor(color); v.setPadding(0, dp(8), 0, dp(8)); return v;
    }
    private void add(LinearLayout root, View v) { root.addView(v, new LinearLayout.LayoutParams(-1, -2)); }
    @Override public void onCreate(Bundle b) {
        super.onCreate(b);
        setVolumeControlStream(android.media.AudioManager.STREAM_MUSIC);
        ScrollView scroll = new ScrollView(this);
        LinearLayout root = new LinearLayout(this); root.setOrientation(LinearLayout.VERTICAL); root.setPadding(dp(24), dp(24), dp(24), dp(32));
        scroll.addView(root); setContentView(scroll);
        add(root, text("NOISEMASKER  ·  PREVIEW", 14, Color.rgb(97,211,194)));
        add(root, text("Make room for quiet.", 30, Color.WHITE));
        add(root, text("Play a gentle background sound through your phone, wired headphones, or a connected speaker.", 16, 0xffc7d3dd));
        state = text("Ready", 16, 0xff61d3c2); add(root, state);
        toggle = new Button(this); toggle.setText("Start sound"); toggle.setMinHeight(dp(56)); add(root, toggle);
        add(root, text("Listen to the room", 18, Color.WHITE));
        add(root, text("Optional 5-second phone-mic scan. Stop masking and other sound you control first. No audio is saved or sent. Scan ends if you leave the app.", 14, 0xffc7d3dd));
        scanButton = new Button(this); scanButton.setText("Scan room (5 seconds)"); scanButton.setMinHeight(dp(56)); add(root, scanButton);
        scanStatus = text("No scan yet. This cannot measure dB SPL or cancel sound.", 14, 0xffc7d3dd); add(root, scanStatus);
        Button testTone = new Button(this); testTone.setText("Controlled test tone"); testTone.setMinHeight(dp(56)); add(root, testTone);
        testTone.setOnClickListener(v -> {
            if (scan != null || MaskService.active || MaskService.starting) { Toast.makeText(this, "Stop the scan and masking first.", Toast.LENGTH_LONG).show(); return; }
            startActivity(new Intent(this, ToneActivity.class));
        });
        Button experiment = new Button(this); experiment.setText("Experimental 500 Hz cancellation"); experiment.setMinHeight(dp(56)); add(root, experiment);
        experiment.setOnClickListener(v -> {
            if (scan != null || MaskService.active || MaskService.starting) { Toast.makeText(this, "Stop the scan and masking first.", Toast.LENGTH_LONG).show(); return; }
            startActivity(new Intent(this, CancelActivity.class));
        });
        add(root, text("Sound", 18, Color.WHITE));
        sounds = new Spinner(this); sounds.setContentDescription("Sound color");
        ArrayAdapter<String> soundsAdapter = new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, colors); sounds.setAdapter(soundsAdapter); if (MaskService.active) sounds.setSelection(MaskService.uiColor.ordinal()); add(root, sounds);
        add(root, text("Pink: balanced  ·  Brown: deeper  ·  White: brighter\nTry each at a low volume; results vary by speaker and room.", 14, 0xffc7d3dd));
        levelLabel = text("App level: " + (MaskService.active ? MaskService.uiLevel : 10) + "%", 18, Color.WHITE); add(root, levelLabel);
        level = new SeekBar(this); level.setMax(100); level.setProgress(MaskService.active ? MaskService.uiLevel : 10); level.setContentDescription("App sound level"); add(root, level);
        add(root, text("This is not a sound-pressure or power meter. Device and speaker volume are separate.", 14, 0xffc7d3dd));
        add(root, text("Stop timer", 18, Color.WHITE));
        timer = new Spinner(this); timer.setContentDescription("Stop timer");
        timer.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, new String[]{"15 minutes", "30 minutes", "1 hour", "2 hours", "4 hours", "8 hours"})); int timerChoice = 1; if (MaskService.active) for (int i=0;i<minutes.length;i++) if (minutes[i]==MaskService.uiMinutes) timerChoice=i; timer.setSelection(timerChoice); add(root, timer);
        add(root, text("Timer is set when playback starts. To change it, stop and start again.", 14, 0xffc7d3dd));
        add(root, text("Listen safely", 20, Color.WHITE));
        add(root, text("Start with phone and amplifier volume low. Increase only as needed. Stop if sound is uncomfortable or distorted. A percentage cannot guarantee hearing or speaker safety. Keep alarms and important sounds audible.", 15, 0xffffd18b));
        add(root, text("This adds sound; it does not cancel or block noise. The optional scan uses the microphone only while the app is open. No internet is used. Sleep benefits are not guaranteed.", 15, 0xffc7d3dd));
        scanButton.setOnClickListener(v -> {
            if (scan != null) { stopScan(); return; }
            if (MaskService.active || MaskService.starting) { scanStatus.setText("Stop the masking sound before scanning."); return; }
            if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) { requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, 20); return; }
            scanStatus.setText("Listening for 5 seconds…");
            scan = new MicScan(this, (finished, result) -> { if (scan == finished) { scan = null; if (!isFinishing() && !isDestroyed()) { scanStatus.setText(result); updateState(); } } });
            scan.start(); updateState();
        });
        toggle.setOnClickListener(v -> {
            if (scan != null || MaskService.starting) return;
            if (MaskService.active) { startService(new Intent(this, MaskService.class).setAction(MaskService.STOP)); updateState(); }
            else {
                if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 10);
                MaskService.starting = true;
                try { startForegroundService(settings(MaskService.START)); state.setText("Starting…"); updateState(); }
                catch (RuntimeException e) { MaskService.starting = false; state.setText("Could not start playback."); updateState(); }
            }
        });
        level.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onStartTrackingTouch(SeekBar b) {} public void onStopTrackingTouch(SeekBar b) {}
            public void onProgressChanged(SeekBar b, int progress, boolean user) { levelLabel.setText("App level: " + progress + "%"); if (user) updatePlayback(); }
        });
        sounds.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener() {
            public void onItemSelected(android.widget.AdapterView<?> parent, View v, int pos, long id) { updatePlayback(); }
            public void onNothingSelected(android.widget.AdapterView<?> parent) {}
        });
    }
    private Intent settings(String action) { return new Intent(this, MaskService.class).setAction(action)
        .putExtra("color", colors[sounds.getSelectedItemPosition()].toUpperCase(java.util.Locale.ROOT))
        .putExtra("level", level.getProgress()).putExtra("minutes", minutes[timer.getSelectedItemPosition()]); }
    private void updatePlayback() { if (MaskService.active) startService(settings(MaskService.UPDATE)); }
    private void updateState() {
        if (state == null) return;
        String statusText = MaskService.starting ? "Starting…" : MaskService.status;
        if (!statusText.contentEquals(state.getText())) state.setText(statusText);
        String toggleText = MaskService.active ? "Stop sound" : "Start sound";
        if (!toggleText.contentEquals(toggle.getText())) toggle.setText(toggleText);
        toggle.setEnabled(scan == null && !MaskService.starting);
        scanButton.setEnabled(!MaskService.starting && (!MaskService.active || scan != null));
        String scanText = scan == null ? "Scan room (5 seconds)" : "Stop scan";
        if (!scanText.contentEquals(scanButton.getText())) scanButton.setText(scanText);
        timer.setEnabled(!MaskService.active);
    }
    private void stopScan() { if (scan != null) { scan.cancel(); scanStatus.setText("Stopping microphone…"); scanButton.setEnabled(false); } }
    @Override public void onRequestPermissionsResult(int code, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(code, permissions, results);
        if (code == 20) scanStatus.setText(results.length > 0 && results[0] == PackageManager.PERMISSION_GRANTED
            ? "Microphone allowed. Tap Scan room to start." : "Microphone permission denied. Playback still works without it.");
    }
    @Override protected void onResume() { super.onResume(); handler.post(refresh); }
    @Override protected void onPause() { handler.removeCallbacks(refresh); stopScan(); super.onPause(); }
}
