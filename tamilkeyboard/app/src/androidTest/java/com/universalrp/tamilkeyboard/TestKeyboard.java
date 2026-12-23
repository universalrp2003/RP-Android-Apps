package com.universalrp.tamilkeyboard;

import android.app.Activity;
import android.content.Context;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import androidx.test.platform.app.InstrumentationRegistry;
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry;
import androidx.test.runner.lifecycle.Stage;

/** Explicitly show the IME after focusing: some emulators retain a previously hidden IME. */
final class TestKeyboard {
    static void show() {
        var inst = InstrumentationRegistry.getInstrumentation();
        // SHOW_FORCED + bounded re-issue: a show request fired before the IME
        // finishes binding (cold start right after install, as in the release
        // candidate flow) is dropped, not queued, leaving no window at all --
        // observed as mInputShown=false while every caller wait burned its full
        // timeout (23 December 2026). Re-issue until the input connection is
        // active; if it never activates, callers' own waits still fail loudly.
        long deadline = System.currentTimeMillis() + 10000;
        while (true) {
            boolean[] active = {false};
            inst.runOnMainSync(() -> {
                Activity activity = ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(Stage.RESUMED).iterator().next();
                EditText field = activity.findViewById(R.id.practice_field);
                field.requestFocus();
                InputMethodManager imm = (InputMethodManager)activity.getSystemService(Context.INPUT_METHOD_SERVICE);
                active[0] = imm.isActive();
                if (!active[0]) imm.showSoftInput(field, InputMethodManager.SHOW_FORCED);
            });
            if (active[0] || System.currentTimeMillis() >= deadline) return;
            try { Thread.sleep(250); } catch (InterruptedException e) { Thread.currentThread().interrupt(); return; }
        }
    }
    private TestKeyboard() { }
}
