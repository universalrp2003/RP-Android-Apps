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

/** Exercise the real IME at the boundaries of its adjacent key cells. */
@RunWith(AndroidJUnit4.class)
public class KeyboardTouchAreaTest {
    private final android.app.Instrumentation inst = InstrumentationRegistry.getInstrumentation();
    private final UiDevice device = UiDevice.getInstance(inst);

    private Activity activity() {
        return ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(Stage.RESUMED).iterator().next();
    }
    private UiObject2 key(String label) {
        UiObject2 result = device.wait(Until.findObject(By.text(label)), 10000);
        assertNotNull("Missing key " + label, result);
        return result;
    }
    private void editor(String value) {
        inst.runOnMainSync(() -> {
            Activity a = activity();
            EditText field = a.findViewById(R.id.practice_field);
            field.setInputType(InputType.TYPE_CLASS_TEXT);
            field.setImeOptions(EditorInfo.IME_ACTION_DONE);
            field.setText(value);
            field.setSelection(value.length());
            field.requestFocus();
            ((InputMethodManager)a.getSystemService(Context.INPUT_METHOD_SERVICE)).restartInput(field);
        });
    }
    private String contents() {
        AtomicReference<String> value = new AtomicReference<>();
        inst.runOnMainSync(() -> value.set(((EditText)activity().findViewById(R.id.practice_field)).getText().toString()));
        return value.get();
    }
    private void tap(int x, int y, String expected) throws Exception {
        assertTrue("Touch was not injected", device.click(x, y));
        Thread.sleep(300);
        assertEquals(expected, contents());
    }
    @Test public void adjacentCellsAcceptEdgeTouchesWithoutDoubleTyping() throws Exception {
        Context context = inst.getTargetContext();
        context.getSharedPreferences("keyboard_setup", 0).edit().putInt("selection_prompt_version", 11).commit();
        context.getSharedPreferences("keyboard_appearance", 0).edit().clear().commit();
        inst.startActivitySync(new Intent(context, SetupActivity.class)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        UiObject2 field = device.wait(Until.findObject(By.res(context.getPackageName(), "practice_field")), 10000);
        assertNotNull(field);
        field.click(); editor(""); TestKeyboard.show();
        // An earlier upgrade test may leave the IME hidden. Refocus as the other
        // keyboard UI tests do, and wait for the real typing view, not just the editor.
        if (device.wait(Until.findObject(By.text("q")), 4000) == null
                && !device.hasObject(By.text("அ"))) {
            field.click(); TestKeyboard.show();
        }
        if (device.hasObject(By.text("அ"))) {
            UiObject2 language = device.wait(Until.findObject(By.desc("Switch Tamil and English")), 10000);
            assertNotNull("Language control", language); language.click(); Thread.sleep(300);
        }

        Rect q = key("q").getVisibleBounds();
        Rect w = key("w").getVisibleBounds();
        Rect a = key("a").getVisibleBounds();
        assertEquals("Adjacent keys must not have a dead horizontal gap", q.right, w.left);
        assertEquals("Adjacent rows must not have a dead vertical gap", q.bottom, a.top);
        tap(q.right - 1, q.centerY(), "q");
        w = key("w").getVisibleBounds();
        tap(w.left, w.centerY(), "qw");
        a = key("a").getVisibleBounds();
        tap(a.centerX(), a.top, "qwa");

        // Check a non-letter, weighted key edge and the Tamil layout too.
        Rect space = key("space").getVisibleBounds();
        tap(space.left, space.centerY(), "qwa ");
        editor(""); Thread.sleep(300);
        UiObject2 language = device.wait(Until.findObject(By.desc("Switch Tamil and English")), 10000);
        assertNotNull(language); language.click();
        Rect tamil = key("க").getVisibleBounds();
        tap(tamil.right - 1, tamil.centerY(), "க");
        Rect backspace = key("⌫").getVisibleBounds();
        tap(backspace.left, backspace.centerY(), "");
    }
}
