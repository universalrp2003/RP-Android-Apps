package com.universalrp.tamilkeyboard;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.os.SystemClock;
import android.widget.Toast;

public final class DictationActivity extends Activity {
    private static final String ENGINE = "com.universalrp.speechengine";
    private static String target, pending;
    private static long expiry;

    static boolean available(String editor) {
        if (SystemClock.elapsedRealtime() >= expiry) pending = null;
        return pending != null && editor != null && editor.equals(target);
    }

    static String take(String editor) {
        if (!available(editor)) return null;
        String text = pending;
        pending = null;
        return text;
    }

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        if (state != null) return;
        pending = null;
        try {
            if (getPackageManager().checkSignatures(getPackageName(), ENGINE) == android.content.pm.PackageManager.SIGNATURE_MATCH
                    && getPackageManager().getPackageInfo(ENGINE, 0).versionCode >= 6) {
                startActivityForResult(new Intent().setClassName(ENGINE, ENGINE + ".MainActivity")
                    .putExtra("language", getIntent().getStringExtra("language")), 1);
                return;
            }
        } catch (android.content.pm.PackageManager.NameNotFoundException | android.content.ActivityNotFoundException | SecurityException ignored) {
            // No fallback to a different recognizer.
        }
        Toast.makeText(this, "Install official RP Speech Recognition Engine 0.6 or later", Toast.LENGTH_LONG).show();
        finish();
    }

    @Override protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (request == 1 && result == RESULT_OK && data != null) {
            target = getIntent().getStringExtra("editor");
            pending = data.getStringExtra("text");
            expiry = SystemClock.elapsedRealtime() + 60000;
            new android.os.Handler(getMainLooper()).postDelayed(() -> available(null), 60000);
        }
        finish();
    }
}
