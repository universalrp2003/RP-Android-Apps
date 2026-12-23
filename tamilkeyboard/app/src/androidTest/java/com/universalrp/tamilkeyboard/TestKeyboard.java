package com.universalrp.tamilkeyboard;

import android.app.Activity;
import android.content.Context;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import androidx.test.platform.app.InstrumentationRegistry;
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry;
import androidx.test.runner.lifecycle.Stage;
import androidx.test.uiautomator.By;
import androidx.test.uiautomator.UiDevice;

/** Explicitly show the IME after focusing: some emulators retain a previously hidden IME. */
final class TestKeyboard {
    static void show() {
        var inst = InstrumentationRegistry.getInstrumentation();
        UiDevice device = UiDevice.getInstance(inst);
        // SHOW_FORCED + bounded re-issue until our window is actually in the
        // tree: a show request fired before the IME finishes binding (cold
        // start right after install, as in the release candidate flow) can be
        // dropped outright, leaving no window at all -- observed as caller
        // waits burning their full timeouts (23 December 2026). The language
        // key sits in the bottom row whenever the letters keyboard renders, so
        // probing it measures window appearance regardless of toolbar or
        // suggestion state (KeyboardDrawPadTest hand-rolled the same retry).
        // If the window never appears, return anyway after the deadline:
        // callers' own waits still fail loudly with their own diagnostics.
        long deadline = System.currentTimeMillis() + 15000;
        while (true) {
            inst.runOnMainSync(() -> {
                Activity activity = ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(Stage.RESUMED).iterator().next();
                EditText field = activity.findViewById(R.id.practice_field);
                field.requestFocus();
                ((InputMethodManager)activity.getSystemService(Context.INPUT_METHOD_SERVICE)).showSoftInput(field, InputMethodManager.SHOW_FORCED);
            });
            if (device.hasObject(By.desc("Switch Tamil and English"))) return;
            if (System.currentTimeMillis() >= deadline) return;
            try { Thread.sleep(250); } catch (InterruptedException e) { Thread.currentThread().interrupt(); return; }
        }
    }
    private TestKeyboard() { }
}
