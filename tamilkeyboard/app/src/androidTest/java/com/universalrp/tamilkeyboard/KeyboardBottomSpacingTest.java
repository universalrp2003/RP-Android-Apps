package com.universalrp.tamilkeyboard;

import static org.junit.Assert.*;
import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.graphics.Point;
import android.graphics.Rect;
import android.os.Build;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.widget.EditText;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry;
import androidx.test.runner.lifecycle.Stage;
import androidx.test.uiautomator.By;
import androidx.test.uiautomator.UiDevice;
import androidx.test.uiautomator.UiObject2;
import androidx.test.uiautomator.Until;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.Test;
import org.junit.runner.RunWith;

/** Measures the actual IME window and sends bottom-row taps to a real editor. */
@RunWith(AndroidJUnit4.class)
public class KeyboardBottomSpacingTest {
    private String text() {
        AtomicReference<String> result = new AtomicReference<>();
        InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> {
            Activity a = ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(Stage.RESUMED).iterator().next();
            result.set(((EditText)a.findViewById(R.id.practice_field)).getText().toString());
        });
        return result.get();
    }
    @SuppressWarnings("deprecation")
    private int navigationBottom(Context context) {
        WindowManager wm = (WindowManager)context.getSystemService(Context.WINDOW_SERVICE);
        if (Build.VERSION.SDK_INT >= 30)
            return wm.getMaximumWindowMetrics().getWindowInsets().getInsetsIgnoringVisibility(WindowInsets.Type.navigationBars()).bottom;
        Point real = new Point(), usable = new Point();
        wm.getDefaultDisplay().getRealSize(real);
        wm.getDefaultDisplay().getSize(usable);
        return Math.max(0, real.y - usable.y);
    }
    @Test public void portraitBottomRowIsCloseToImeEdgeAndAboveNavigation() throws Exception {
        var inst = InstrumentationRegistry.getInstrumentation();
        Context context = inst.getTargetContext();
        context.getSharedPreferences("keyboard_setup", 0).edit().putInt("selection_prompt_version", 11).commit();
        UiDevice device = UiDevice.getInstance(inst);
        try {
            device.setOrientationNatural();
            inst.startActivitySync(new Intent(context, SetupActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
            UiObject2 edit = device.wait(Until.findObject(By.res(context.getPackageName(), "practice_field")), 10000);
            assertNotNull(edit); edit.click(); TestKeyboard.show();
            UiObject2 root = device.wait(Until.findObject(By.res(context.getPackageName(), "keyboard_root")), 3000);
            if (root == null) {
                edit.click(); TestKeyboard.show();
                root = device.wait(Until.findObject(By.res(context.getPackageName(), "keyboard_root")), 10000);
            }
            assertNotNull("IME root must be visible", root);
            float density = context.getResources().getDisplayMetrics().density;
            for (String layout : new String[]{"English", "Tamil", "symbols"}) {
                UiObject2 space = device.wait(Until.findObject(By.text("space")), 5000);
                assertNotNull("Missing space in " + layout, space);
                Rect key = space.getVisibleBounds();
                int nav = navigationBottom(context);
                // The bottom row must end just above the Android navigation buttons on
                // every device: windows already above the bar report a zero inset (gap
                // only), edge-to-edge windows report the bar height (bar + gap) — either
                // way the visible gap above the buttons stays small (Redmi fix, 25 Dec 2026).
                int gapToNav = device.getDisplayHeight() - nav - key.bottom;
                assertTrue("Unexpected gap above navigation for " + layout + ": " + gapToNav,
                    gapToNav >= -2 * density && gapToNav <= 10 * density + 2);
                assertTrue("Bottom key must not overlap Android navigation: " + key + " nav=" + nav,
                    key.bottom <= device.getDisplayHeight() - nav + 2 * density);
                String before = text();
                space.click(); Thread.sleep(300);
                assertEquals("Space key must reach the editor in " + layout, before + " ", text());
                if (layout.equals("English")) device.findObject(By.desc("Switch Tamil and English")).click();
                if (layout.equals("Tamil")) device.findObject(By.text("?123")).click();
                Thread.sleep(300);
            }
        } finally { device.unfreezeRotation(); }
    }
}
