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
        InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> {
            Activity activity = ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(Stage.RESUMED).iterator().next();
            EditText field = activity.findViewById(R.id.practice_field);
            field.requestFocus();
            ((InputMethodManager)activity.getSystemService(Context.INPUT_METHOD_SERVICE)).showSoftInput(field, InputMethodManager.SHOW_IMPLICIT);
        });
    }
    private TestKeyboard() { }
}
