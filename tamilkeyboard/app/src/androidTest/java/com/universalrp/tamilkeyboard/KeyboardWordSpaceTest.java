package com.universalrp.tamilkeyboard;

import static org.junit.Assert.*;
import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.text.InputType;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry;
import androidx.test.runner.lifecycle.Stage;
import androidx.test.uiautomator.By;
import androidx.test.uiautomator.UiDevice;
import androidx.test.uiautomator.UiObject2;
import androidx.test.uiautomator.StaleObjectException;
import androidx.test.uiautomator.Until;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.Test;
import org.junit.runner.RunWith;

/** Exercises the actual IME and editor, not just the dictionary policy. */
@RunWith(AndroidJUnit4.class)
public class KeyboardWordSpaceTest {
    private final UiDevice device = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation());
    private Context context() { return InstrumentationRegistry.getInstrumentation().getTargetContext(); }
    private Activity activity() { return ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(Stage.RESUMED).iterator().next(); }
    private UiObject2 find(String text) {
        UiObject2 item = device.wait(Until.findObject(By.text(text)), 10000);
        assertNotNull("Missing key or control: " + text, item);
        return item;
    }
    private void tap(String text) throws Exception {
        for (int i = 0; i < 20; i++) {
            try { UiObject2 item = device.findObject(By.text(text));
                if (item != null) { android.graphics.Rect r = item.getVisibleBounds(); device.click(r.centerX(), r.centerY()); Thread.sleep(150); return; }
            } catch (StaleObjectException ignored) { }
            Thread.sleep(100);
        }
        fail("Missing key or control: " + text);
    }
    private void tapDescription(String description) throws Exception {
        for (int i = 0; i < 20; i++) {
            try { UiObject2 item = device.findObject(By.desc(description));
                if (item != null) { android.graphics.Rect r = item.getVisibleBounds(); device.click(r.centerX(), r.centerY()); Thread.sleep(150); return; }
            } catch (StaleObjectException ignored) { }
            Thread.sleep(100);
        }
        fail("Missing control: " + description);
    }
    private void type(String text) throws Exception {
        for (char c : text.toCharArray()) tap(String.valueOf(c));
    }
    private void pause() throws Exception { Thread.sleep(2600); }
    private void setField(String value, int inputType, int cursor) throws Exception {
        InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> {
            Activity a = activity();
            EditText field = a.findViewById(R.id.practice_field);
            field.setInputType(inputType); field.setText(value); field.setSelection(cursor); field.requestFocus();
            ((InputMethodManager)a.getSystemService(Context.INPUT_METHOD_SERVICE)).restartInput(field);
        });
        Thread.sleep(500);
        TestKeyboard.show();
        find("q");
    }
    private String fieldText() {
        AtomicReference<String> result = new AtomicReference<>();
        InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> {
            EditText field = activity().findViewById(R.id.practice_field);
            result.set(field.getText().toString());
        });
        return result.get();
    }
    @Test public void pauseSpacingIsOptInAndProtectsEditingAndPrivateFields() throws Exception {
        context().getSharedPreferences("keyboard_appearance", 0).edit().clear().commit();
        context().getSharedPreferences("keyboard_setup", 0).edit().putInt("selection_prompt_version", 11).commit();
        Intent intent = new Intent(context(), SetupActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        InstrumentationRegistry.getInstrumentation().startActivitySync(intent);
        UiObject2 edit = device.wait(Until.findObject(By.res(context().getPackageName(), "practice_field")), 10000);
        assertNotNull(edit); edit.click(); TestKeyboard.show();
        if (device.wait(Until.findObject(By.text("q")), 3000) == null) { edit.click(); TestKeyboard.show(); }
        find("q");
        int ordinary = InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE;
        setField("", ordinary, 0);
        type("text"); pause(); assertEquals("text", fieldText()); // default off
        setField("", ordinary, 0);
        tapDescription("Keyboard settings"); tapDescription("Word space after pause: Off"); tap("Done");
        // Enter the last character with the real keyboard: UI automation on older
        // emulators can pause longer than a second between individual taps.
        setField("tex", ordinary, 3); tap("t"); Thread.sleep(1800); assertEquals("text ", fieldText());
        setField("", ordinary, 0);
        tapDescription("Keyboard settings"); tapDescription("Word space delay: 1.0 seconds; tap to change"); tap("Done");
        type("text"); pause(); assertEquals("text ", fieldText());
        type("and"); pause(); assertEquals("text and ", fieldText());
        type("zzqx"); pause(); assertEquals("text and zzqx", fieldText()); // unknown
        setField("", ordinary, 0);
        type("texts"); pause(); assertEquals("texts ", fieldText()); // no split while typing
        setField("", ordinary, 0);
        type("text"); tap("space"); pause(); assertEquals("text ", fieldText());
        setField("xyz", ordinary, 0);
        type("text"); pause(); assertEquals("textxyz", fieldText()); // do not alter middle of field
        setField("", ordinary, 0);
        type("text");
        InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> {
            EditText field = activity().findViewById(R.id.practice_field); field.setSelection(0);
        });
        pause(); assertEquals("text", fieldText()); // cursor moved
        setField("", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD, 0);
        type("text"); pause(); assertEquals("text", fieldText());
        setField("", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS, 0);
        type("text"); pause(); assertEquals("text", fieldText());
        setField("", ordinary, 0);
        tapDescription("Keyboard settings");
        tapDescription("Word space delay: 1.8 seconds; tap to change");
        assertEquals(3, context().getSharedPreferences("keyboard_appearance", 0).getInt("word_space_delay_index", -1));
        tap("Done"); type("text"); Thread.sleep(1000);
        assertEquals("The three-second setting must not trigger early", "text", fieldText());
        Thread.sleep(2600); assertEquals("text ", fieldText());
        setField("", ordinary, 0);
        tapDescription("Keyboard settings");
        tapDescription("Word space delay: 3.0 seconds; tap to change"); tap("Done");
        setField("tex", ordinary, 3); tap("t"); Thread.sleep(1300); assertEquals("The half-second setting must trigger promptly", "text ", fieldText());
        setField("", ordinary, 0);
        tapDescription("Keyboard settings");
        tapDescription("Word space delay: 0.5 seconds; tap to change");
        tapDescription("Word space delay: 1.0 seconds; tap to change"); tap("Done");
        setField("", ordinary, 0);
        tapDescription("Switch Tamil and English");
        tap("அ"); tap("த"); tap("து"); pause(); assertEquals("அது ", fieldText());
    }
}
