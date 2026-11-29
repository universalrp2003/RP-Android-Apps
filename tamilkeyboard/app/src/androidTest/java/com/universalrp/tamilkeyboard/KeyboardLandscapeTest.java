package com.universalrp.tamilkeyboard;

import static org.junit.Assert.*;
import android.content.Context;
import android.content.Intent;
import android.graphics.Rect;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import androidx.test.uiautomator.By;
import androidx.test.uiautomator.UiDevice;
import androidx.test.uiautomator.UiObject2;
import androidx.test.uiautomator.Until;
import org.junit.Test;
import org.junit.runner.RunWith;

@RunWith(AndroidJUnit4.class)
public class KeyboardLandscapeTest {
    @Test public void landscapeKeepsEditorVisibleAndBothLayoutsWithinHalfScreen() throws Exception {
        var inst = InstrumentationRegistry.getInstrumentation();
        Context context = inst.getTargetContext();
        var prefs = context.getSharedPreferences("keyboard_appearance", 0);
        prefs.edit().clear().putInt("height_dp", 76).commit();
        context.getSharedPreferences("keyboard_setup", 0).edit().putInt("selection_prompt_version", 11).commit();
        UiDevice device = UiDevice.getInstance(inst);
        try {
            device.setOrientationLeft();
            Intent intent = new Intent(context, SetupActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
            inst.startActivitySync(intent);
            UiObject2 edit = device.wait(Until.findObject(By.res(context.getPackageName(), "practice_field")), 10000);
            assertNotNull(edit); edit.click(); TestKeyboard.show();
            UiObject2 settings = device.wait(Until.findObject(By.desc("Keyboard settings")), 10000);
            assertNotNull(settings);
            int originalKeyHeight = device.wait(Until.findObject(By.text("q")), 5000).getVisibleBounds().height();
            assertTrue("Default landscape keyboard should not exceed half the screen", settings.getVisibleBounds().top >= device.getDisplayHeight() / 2);
            assertTrue("Compact keys retain a real touch area", originalKeyHeight >= 12 * context.getResources().getDisplayMetrics().density);
            // Pick the IME's + by toolbar height (the setup app also has a + underneath).
            Rect bar = settings.getVisibleBounds();
            UiObject2 increase = null;
            for (UiObject2 candidate : device.findObjects(By.desc("Increase keyboard height"))) {
                if (Math.abs(candidate.getVisibleBounds().centerY() - bar.centerY()) < bar.height()) increase = candidate;
            }
            assertNotNull("Landscape resize control", increase); increase.click(); Thread.sleep(500);
            int resized = device.findObject(By.text("q")).getVisibleBounds().height();
            assertTrue("Landscape + should visibly increase key height", resized > originalKeyHeight);
            assertTrue(prefs.getInt("landscape_height_dp", 0) > 0);
            settings = device.findObject(By.desc("Keyboard settings")); settings.click(); Thread.sleep(300);
            assertNotNull("Settings work in landscape", device.wait(Until.findObject(By.text("Keyboard settings")), 5000));
            int savedHeight = prefs.getInt("landscape_height_dp", 0);
            device.findObject(By.desc("Decrease landscape height in settings")).click(); Thread.sleep(300);
            assertEquals("Settings minus changes the landscape height", savedHeight - 2, prefs.getInt("landscape_height_dp", 0));
            device.findObject(By.text("Done")).click(); Thread.sleep(300);
            for (String key : new String[]{"q", "க"}) {
                UiObject2 visible = device.wait(Until.findObject(By.text(key)), 5000);
                assertNotNull("Key visible: " + key, visible);
                Rect bounds = visible.getVisibleBounds();
                android.graphics.Bitmap shot = inst.getUiAutomation().takeScreenshot();
                int ink = 0;
                for (int y = bounds.top + bounds.height()/4; y < bounds.bottom - bounds.height()/4; y++)
                    for (int x = bounds.left + bounds.width()/4; x < bounds.right - bounds.width()/4; x++) {
                        int pixel = shot.getPixel(x, y);
                        if (android.graphics.Color.red(pixel) < 90 && android.graphics.Color.green(pixel) < 90 && android.graphics.Color.blue(pixel) < 90) ink++;
                    }
                shot.recycle();
                assertTrue("Landscape letter should be visible: " + key + " pixels=" + ink, ink >= 6);
                Rect toolbar = device.findObject(By.desc("Keyboard settings")).getVisibleBounds();
                // Explicitly increasing height may go beyond the default half-screen cap.
                assertTrue("Keyboard must leave some editor visible: " + toolbar, toolbar.top > device.getDisplayHeight() / 4);
                assertTrue("App editor remains visible", device.findObject(By.res(context.getPackageName(), "practice_field")) != null);
                assertNotNull(device.findObject(By.text("space")));
                if (key.equals("q")) {
                    device.findObject(By.desc("Switch Tamil and English")).click();
                    Thread.sleep(500);
                }
            }
            UiObject2 symbolsKey = device.findObject(By.text("?123"));
            Rect symbolsBounds = symbolsKey.getVisibleBounds();
            Rect beforeToolbar = device.findObject(By.desc("Keyboard settings")).getVisibleBounds();
            symbolsKey.click();
            Thread.sleep(500);
            UiObject2 tamilSymbol = device.wait(Until.findObject(By.text("ஃ")), 5000);
            if (tamilSymbol == null) {
                StringBuilder buttons = new StringBuilder();
                for (UiObject2 button : device.findObjects(By.clazz("android.widget.Button"))) {
                    buttons.append(button.getText()).append('@').append(button.getVisibleBounds()).append(' ');
                }
                for (UiObject2 button : device.findObjects(By.clazz("com.universalrp.tamilkeyboard.FittingKeyButton"))) buttons.append(button.getText()).append('@').append(button.getVisibleBounds()).append(' ');
                fail("Tamil symbol row missing. Before: " + symbolsBounds + " toolbar=" + beforeToolbar + " display=" + device.getDisplayHeight() + " Buttons: " + buttons);
            }
            assertTrue(device.findObject(By.desc("Keyboard settings")).getVisibleBounds().top > device.getDisplayHeight() / 4);
            assertEquals("Landscape cap must not overwrite saved size", 76, prefs.getInt("height_dp", -1));
        } finally {
            device.unfreezeRotation();
            prefs.edit().clear().commit();
        }
    }
}
