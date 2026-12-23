package com.universalrp.tamilkeyboard;
import static org.junit.Assert.*;
import android.content.Context;
import android.content.Intent;
import android.app.Activity;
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
import org.junit.Test;
import org.junit.runner.RunWith;

@RunWith(AndroidJUnit4.class)
public class KeyboardToolsTest {
    private String fieldText(android.app.Instrumentation inst) {
        java.util.concurrent.atomic.AtomicReference<String> result = new java.util.concurrent.atomic.AtomicReference<>();
        inst.runOnMainSync(() -> {
            Activity activity = ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(Stage.RESUMED).iterator().next();
            EditText field = activity.findViewById(R.id.practice_field);
            result.set(field.getText().toString());
        });
        return result.get();
    }
    @Test public void suggestionsGetFullToolbarAndCalculatorOnlyInsertsOnRequest() throws Exception {
        var inst = InstrumentationRegistry.getInstrumentation();
        Context context = inst.getTargetContext();
        context.getSharedPreferences("keyboard_setup", 0).edit().putInt("selection_prompt_version", 11).commit();
        context.getSharedPreferences("keyboard_appearance", 0).edit().clear().commit();
        inst.startActivitySync(new Intent(context, SetupActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        UiDevice device = UiDevice.getInstance(inst);
        UiObject2 edit = device.wait(Until.findObject(By.res(context.getPackageName(), "practice_field")), 10000);
        assertNotNull(edit); edit.click(); TestKeyboard.show();
        UiObject2 firstCalculator = device.wait(Until.findObject(By.desc("Calculator / கணிப்பான்")), 3000);
        if (firstCalculator == null) {
            edit = device.wait(Until.findObject(By.res(context.getPackageName(), "practice_field")), 5000);
            assertNotNull(edit); edit.click(); TestKeyboard.show();
            firstCalculator = device.wait(Until.findObject(By.desc("Calculator / கணிப்பான்")), 10000);
        }
        assertNotNull("IME must show its calculator control", firstCalculator);
        inst.runOnMainSync(() -> {
            Activity activity = ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(Stage.RESUMED).iterator().next();
            EditText field = activity.findViewById(R.id.practice_field);
            field.setText("Welc"); field.setSelection(4);
            ((InputMethodManager)activity.getSystemService(Context.INPUT_METHOD_SERVICE)).restartInput(field);
        });
        assertNotNull("Full suggestion", device.wait(Until.findObject(By.text("Welcome")), 10000));
        assertFalse(device.hasObject(By.desc("Switch keyboard")));
        // The language key is a bottom-row layout key (beside ?123 since 7 December 2026),
        // not a toolbar control: smartBar hides only the toolbar row, so it stays visible
        // and tappable while suggestions are shown. This assertion previously expected it
        // hidden, which failed every run once the key moved out of the toolbar.
        assertTrue(device.hasObject(By.desc("Switch Tamil and English")));
        assertFalse(device.hasObject(By.desc("Keyboard settings")));
        assertFalse(device.hasObject(By.desc("Calculator / கணிப்பான்")));
        UiObject2 suggestion = device.findObject(By.text("Welcome"));
        assertTrue("Suggestion uses more than a single key width", suggestion.getVisibleBounds().width() > device.findObject(By.text("q")).getVisibleBounds().width());
        device.findObject(By.text("space")).click();
        UiObject2 calculator = device.wait(Until.findObject(By.desc("Calculator / கணிப்பான்")), 5000);
        assertNotNull("Controls return after space", calculator); calculator.click();
        for (String key : new String[]{"4", "+", "8", "+", "5", "+", "3", "="}) {
            UiObject2 button = device.wait(Until.findObject(By.desc("Calculator key " + key)), 5000); assertNotNull("Calculator key " + key, button); button.click(); Thread.sleep(200);
        }
        assertNotNull(device.wait(Until.findObject(By.desc("Calculator calculation 4+8+5+3=20")), 5000));
        assertEquals("Calculator must not edit until Insert", "Welc ", fieldText(inst));
        device.findObject(By.text("Insert")).click();
        inst.waitForIdleSync();
        assertEquals("Welc 4+8+5+3=20", fieldText(inst));
        UiObject2 symbols = device.wait(Until.findObject(By.text("?123")), 5000); assertNotNull(symbols); symbols.click();
        for (String page : new String[]{"=\\<", "2/4", "3/4"}) {
            UiObject2 next = device.wait(Until.findObject(By.text(page)), 5000);
            assertNotNull("Page key " + page, next); next.click(); Thread.sleep(300);
        }
        UiObject2 emoji = device.wait(Until.findObject(By.text("😀")), 5000); assertNotNull("Emoji page", emoji); emoji.click();
        Thread.sleep(400); assertEquals("Welc 4+8+5+3=20😀", fieldText(inst));
        device.findObject(By.text("⌫")).click(); Thread.sleep(400);
        assertEquals("Emoji backspace", "Welc 4+8+5+3=20", fieldText(inst));
        assertNotNull(device.wait(Until.findObject(By.text("4/4")), 5000));
        device.findObject(By.text("ABC")).click(); Thread.sleep(300);
        device.pressBack();
    }
}
