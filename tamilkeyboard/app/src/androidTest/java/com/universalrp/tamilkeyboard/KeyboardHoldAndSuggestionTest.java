package com.universalrp.tamilkeyboard;

import static org.junit.Assert.*;
import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.graphics.Rect;
import android.text.InputType;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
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

@RunWith(AndroidJUnit4.class)
public class KeyboardHoldAndSuggestionTest {
    private final android.app.Instrumentation inst = InstrumentationRegistry.getInstrumentation();
    private final UiDevice device = UiDevice.getInstance(inst);
    private Activity activity() { return ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(Stage.RESUMED).iterator().next(); }
    private void editor(int type, String value, int imeOptions) {
        inst.runOnMainSync(() -> {
            Activity a = activity(); EditText edit = a.findViewById(R.id.practice_field);
            edit.setInputType(type); edit.setImeOptions(imeOptions); edit.setText(value); edit.setSelection(value.length()); edit.requestFocus();
            ((InputMethodManager)a.getSystemService(Context.INPUT_METHOD_SERVICE)).restartInput(edit);
        });
    }
    private String contents() {
        AtomicReference<String> result = new AtomicReference<>();
        inst.runOnMainSync(() -> result.set(((EditText)activity().findViewById(R.id.practice_field)).getText().toString()));
        return result.get();
    }
    private UiObject2 text(String label) { UiObject2 o = device.wait(Until.findObject(By.text(label)), 10000); assertNotNull(label, o); return o; }
    @Test public void repeatAndOptInRespectSensitiveEditors() throws Exception {
        Context c = inst.getTargetContext();
        c.getSharedPreferences("keyboard_setup", 0).edit().putInt("selection_prompt_version", 11).commit();
        c.getSharedPreferences("keyboard_appearance", 0).edit().clear().commit();
        inst.startActivitySync(new Intent(c, SetupActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        UiObject2 edit = device.wait(Until.findObject(By.res(c.getPackageName(), "practice_field")), 10000); assertNotNull(edit); edit.click();
        inst.runOnMainSync(() -> {
            Activity a = activity(); EditText field = a.findViewById(R.id.practice_field);
            field.requestFocus(); ((InputMethodManager)a.getSystemService(Context.INPUT_METHOD_SERVICE)).showSoftInput(field, InputMethodManager.SHOW_IMPLICIT);
        });
        // A previous test can leave restored text in the practice editor; clear it so the
        // full-width suggestion bar does not legitimately hide the language controls.
        editor(InputType.TYPE_CLASS_TEXT, "", EditorInfo.IME_ACTION_DONE);
        TestKeyboard.show();
        UiObject2 switchLanguage = device.wait(Until.findObject(By.desc("Switch Tamil and English")), 3000);
        if (switchLanguage == null) {
            edit.click(); TestKeyboard.show();
            switchLanguage = device.wait(Until.findObject(By.desc("Switch Tamil and English")), 10000);
        }
        if (switchLanguage == null) {
            java.io.ByteArrayOutputStream dump = new java.io.ByteArrayOutputStream();
            device.dumpWindowHierarchy(dump);
            fail("IME controls should be visible: " + dump.toString("UTF-8"));
        }
        if (device.hasObject(By.text("அ"))) { switchLanguage.click(); Thread.sleep(300); }
        assertTrue("English keyboard visible", device.hasObject(By.text("q")) || device.hasObject(By.text("Q")));
        editor(InputType.TYPE_CLASS_TEXT, "abcdefghijklmnopqrst", EditorInfo.IME_ACTION_DONE);
        Thread.sleep(500);
        Rect key = text("⌫").getVisibleBounds();
        device.click(key.centerX(), key.centerY()); Thread.sleep(500);
        assertEquals("Single tap deletes one character", "abcdefghijklmnopqrs", contents());
        key = text("⌫").getVisibleBounds();
        device.swipe(key.centerX(), key.centerY(), key.centerX(), key.centerY(), 220);
        Thread.sleep(500);
        String after = contents();
        assertTrue("Hold must delete more than one: " + after, after.length() < 18);
        Thread.sleep(650); assertEquals("Repeat must stop on release", after, contents());
        editor(InputType.TYPE_CLASS_TEXT, "", EditorInfo.IME_ACTION_DONE);
        UiObject2 language = device.wait(Until.findObject(By.desc("Switch Tamil and English")), 5000); assertNotNull(language); language.click();
        for (String consonant : new String[]{"க", "ச", "வ"}) { text(consonant).click(); Thread.sleep(300); }
        assertEquals("கசவ", contents());
        key = text("⌫").getVisibleBounds();
        device.swipe(key.centerX(), key.centerY(), key.centerX(), key.centerY(), 220);
        Thread.sleep(500); assertEquals("Tamil hold clears composed and preceding characters", "", contents());
        Thread.sleep(500); assertEquals("Tamil repeat stops on release", "", contents());
        language = device.wait(Until.findObject(By.desc("Switch Tamil and English")), 5000); assertNotNull(language); language.click();
        editor(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS, "", EditorInfo.IME_ACTION_DONE);
        assertNotNull(device.wait(Until.findObject(By.text("Suggestions off for this field")), 5000));
        UiObject2 settings = device.wait(Until.findObject(By.desc("Keyboard settings")), 5000); assertNotNull(settings); settings.click();
        UiObject2 more = device.wait(Until.findObject(By.desc("More suggestions: Off")), 5000); assertNotNull(more); more.click();
        assertNotNull(device.wait(Until.findObject(By.desc("More suggestions: On")), 5000));
        text("Done").click();
        editor(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS, "Welc", EditorInfo.IME_ACTION_DONE);
        assertNotNull("Opt-in offers offline word in no-suggestions ordinary field", device.wait(Until.findObject(By.text("Welcome")), 10000));
        editor(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD, "Welc", EditorInfo.IME_ACTION_DONE);
        assertNotNull("Passwords stay protected", device.wait(Until.findObject(By.text("Suggestions off for this field")), 5000));
        assertFalse(device.hasObject(By.text("Welcome")));
        editor(InputType.TYPE_CLASS_TEXT, "Welc", EditorInfo.IME_ACTION_DONE | EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING);
        assertNotNull("Private input stays protected", device.wait(Until.findObject(By.text("Suggestions off for this field")), 5000));
        EditorInfo info = new EditorInfo();
        for (int variation : new int[]{InputType.TYPE_TEXT_VARIATION_PASSWORD, InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD,
                InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD, InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS,
                InputType.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS, InputType.TYPE_TEXT_VARIATION_URI}) {
            info.inputType = InputType.TYPE_CLASS_TEXT | variation; info.imeOptions = 0;
            assertTrue("Sensitive variation " + variation, KeyboardService.restricted(info, true));
        }
        info.inputType = InputType.TYPE_CLASS_NUMBER; assertTrue(KeyboardService.restricted(info, true));
        info.inputType = InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_AUTO_COMPLETE;
        assertTrue(KeyboardService.restricted(info, false)); assertFalse(KeyboardService.restricted(info, true));
        c.getSharedPreferences("keyboard_appearance", 0).edit().clear().commit();
        device.pressBack();
    }
}
