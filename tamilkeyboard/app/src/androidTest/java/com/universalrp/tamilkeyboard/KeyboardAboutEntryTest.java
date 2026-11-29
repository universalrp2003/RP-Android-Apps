package com.universalrp.tamilkeyboard;

import static org.junit.Assert.*;
import android.content.Context;
import android.content.Intent;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import androidx.test.uiautomator.By;
import androidx.test.uiautomator.UiDevice;
import androidx.test.uiautomator.UiObject2;
import androidx.test.uiautomator.Until;
import org.junit.Test;
import org.junit.runner.RunWith;

@RunWith(AndroidJUnit4.class)
public class KeyboardAboutEntryTest {
    @Test public void settingsInfoOpensAboutAndNewColoursCycle() throws Exception {
        var inst = InstrumentationRegistry.getInstrumentation();
        Context context = inst.getTargetContext();
        context.getSharedPreferences("keyboard_setup", 0).edit().putInt("selection_prompt_version", 11).commit();
        context.getSharedPreferences("keyboard_appearance", 0).edit().clear().commit();
        Intent intent = new Intent(context, SetupActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        inst.startActivitySync(intent);
        UiDevice device = UiDevice.getInstance(inst);
        UiObject2 edit = device.wait(Until.findObject(By.res(context.getPackageName(), "practice_field")), 10000);
        assertNotNull(edit); edit.click(); TestKeyboard.show();
        UiObject2 settings = device.wait(Until.findObject(By.desc("Keyboard settings")), 10000);
        assertNotNull(settings); settings.click();
        for (String name : new String[]{"Light", "Dark", "Blue", "Green", "Purple", "Rose", "Amber"}) {
            UiObject2 colour = device.wait(Until.findObject(By.text("Colour: " + name)), 5000);
            assertNotNull("Missing theme " + name, colour); colour.click(); Thread.sleep(200);
        }
        UiObject2 about = device.wait(Until.findObject(By.desc("About and guide / அறிமுகம் மற்றும் வழிகாட்டி")), 5000);
        assertNotNull("About control should be in the keyboard settings", about); about.click();
        assertNotNull(device.wait(Until.findObject(By.text("அறிமுகம் · About")), 10000));
        assertNotNull(device.wait(Until.findObject(By.textContains("Rameshprathap R")), 5000));
        device.pressBack();
    }
}
