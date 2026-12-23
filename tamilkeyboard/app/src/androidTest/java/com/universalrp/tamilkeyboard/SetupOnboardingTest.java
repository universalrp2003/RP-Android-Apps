package com.universalrp.tamilkeyboard;

import static org.junit.Assert.*;
import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.view.inputmethod.InputMethodManager;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import androidx.test.uiautomator.By;
import androidx.test.uiautomator.UiDevice;
import androidx.test.uiautomator.Until;
import org.junit.Test;
import org.junit.runner.RunWith;

@RunWith(AndroidJUnit4.class)
public class SetupOnboardingTest {
    @Test public void promptsOnceOnFreshInstallAndVersionUpgradeWithoutClearingSettings() throws Exception {
        var inst = InstrumentationRegistry.getInstrumentation();
        Context context = inst.getTargetContext();
        SharedPreferences setup = context.getSharedPreferences("keyboard_setup", 0);
        SharedPreferences appearance = context.getSharedPreferences("keyboard_appearance", 0);
        appearance.edit().putInt("theme", 4).commit();
        boolean enabled = ((InputMethodManager)context.getSystemService(Context.INPUT_METHOD_SERVICE))
            .getEnabledInputMethodList().stream().anyMatch(ime -> context.getPackageName().equals(ime.getPackageName()) && KeyboardService.class.getName().equals(ime.getServiceName()));
        UiDevice device = UiDevice.getInstance(inst);
        for (int previous : new int[]{0, 10}) {
            setup.edit().putInt("selection_prompt_version", previous).commit();
            Intent intent = new Intent(context, SetupActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
            Activity activity = inst.startActivitySync(intent);
            // 15s, not 5s: cold-start prompt appearance on a loaded emulator
            // flaked once at 5s (see TestKeyboard.show()); matches the action wait below.
            assertNotNull(device.wait(Until.findObject(By.textContains("Choose Tamilan Keyboard")), 15000));
            String action = enabled ? "Choose keyboard / தேர்வு" : "Enable keyboard / இயக்கு";
            assertNotNull("Correct Android selection step", device.wait(Until.findObject(By.text(action)), 5000));
            device.wait(Until.findObject(By.text("Later / பின்னர்")), 5000).click();
            inst.waitForIdleSync();
            for (int attempt = 0; attempt < 40 && setup.getInt("selection_prompt_version", 0) != 11; attempt++) Thread.sleep(100);
            assertEquals(11, setup.getInt("selection_prompt_version", 0));
            assertEquals("Existing appearance is preserved", 4, appearance.getInt("theme", -1));
            inst.runOnMainSync(activity::finish);
            inst.waitForIdleSync();
            Activity again = inst.startActivitySync(intent);
            inst.waitForIdleSync();
            assertNull("No repeated prompt for same version", device.wait(Until.findObject(By.textContains("Choose Tamilan Keyboard")), 1000));
            inst.runOnMainSync(again::finish);
            inst.waitForIdleSync();
        }
        setup.edit().putInt("selection_prompt_version", 10).commit();
        Intent intent = new Intent(context, SetupActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        Activity activity = inst.startActivitySync(intent);
        android.content.IntentFilter filter = new android.content.IntentFilter(android.provider.Settings.ACTION_INPUT_METHOD_SETTINGS);
        android.app.Instrumentation.ActivityMonitor monitor = inst.addMonitor(filter, new android.app.Instrumentation.ActivityResult(Activity.RESULT_CANCELED, null), true);
        String action = enabled ? "Choose keyboard / தேர்வு" : "Enable keyboard / இயக்கு";
        androidx.test.uiautomator.UiObject2 actionButton = device.wait(Until.findObject(By.text(action)), 15000);
        assertNotNull("Android selection action should appear", actionButton);
        actionButton.click();
        if (enabled) {
            assertNotNull("Android keyboard chooser should show this keyboard", device.wait(Until.findObject(By.textContains("தமிழன் விசைப்பலகை")), 8000));
            device.pressBack();
        } else {
            inst.waitForIdleSync();
            assertEquals("Open Android input-method settings", 1, monitor.getHits());
        }
        inst.removeMonitor(monitor);
        inst.runOnMainSync(activity::finish);
        appearance.edit().clear().commit();
    }
}
