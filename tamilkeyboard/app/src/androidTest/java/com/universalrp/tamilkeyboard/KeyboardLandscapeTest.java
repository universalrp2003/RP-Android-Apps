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
        context.getSharedPreferences("keyboard_setup", 0).edit().putInt("selection_prompt_version", 8).commit();
        UiDevice device = UiDevice.getInstance(inst);
        try {
            device.setOrientationLeft();
            Intent intent = new Intent(context, SetupActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
            context.startActivity(intent);
            UiObject2 edit = device.wait(Until.findObject(By.res(context.getPackageName(), "practice_field")), 10000);
            assertNotNull(edit); edit.click();
            UiObject2 settings = device.wait(Until.findObject(By.desc("Keyboard settings")), 10000);
            assertNotNull(settings);
            for (String key : new String[]{"q", "க"}) {
                UiObject2 visible = device.wait(Until.findObject(By.text(key)), 5000);
                assertNotNull("Key visible: " + key, visible);
                Rect toolbar = device.findObject(By.desc("Keyboard settings")).getVisibleBounds();
                assertTrue("Keyboard exceeds half screen: " + toolbar + " display=" + device.getDisplayHeight(), toolbar.top >= device.getDisplayHeight() / 2);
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
            assertTrue(device.findObject(By.desc("Keyboard settings")).getVisibleBounds().top >= device.getDisplayHeight() / 2);
            assertEquals("Landscape cap must not overwrite saved size", 76, prefs.getInt("height_dp", -1));
        } finally {
            device.unfreezeRotation();
            prefs.edit().clear().commit();
        }
    }
}
