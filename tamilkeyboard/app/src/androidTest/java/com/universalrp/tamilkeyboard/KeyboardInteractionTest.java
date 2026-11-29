package com.universalrp.tamilkeyboard;

import static org.junit.Assert.*;
import android.content.Intent;
import java.io.ByteArrayOutputStream;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import androidx.test.uiautomator.By;
import androidx.test.uiautomator.UiDevice;
import androidx.test.uiautomator.UiObject2;
import androidx.test.uiautomator.Until;
import org.junit.Test;
import org.junit.runner.RunWith;

@RunWith(AndroidJUnit4.class)
public class KeyboardInteractionTest {
    private final UiDevice device = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation());
    private UiObject2 text(String s) {
        UiObject2 result = device.wait(Until.findObject(By.text(s)), 5000);
        assertNotNull("Expected visible key: " + s, result);
        return result;
    }
    private void tap(String label) throws Exception {
        text(label).click();
        Thread.sleep(300); // Allow IME/editor selection callbacks to settle.
    }
    private void typed(String expected) throws Exception {
        UiObject2 edit = device.wait(Until.findObject(By.clazz("android.widget.EditText")), 5000);
        if (edit == null) {
            ByteArrayOutputStream dump = new ByteArrayOutputStream();
            device.dumpWindowHierarchy(dump);
            fail("Editor missing; expected " + expected + "; hierarchy=" + dump.toString("UTF-8"));
        }
        assertEquals(expected, edit.getText());
    }
    @Test public void showsAndAppliesContextualTamilForms() throws Exception {
        Intent intent = new Intent(InstrumentationRegistry.getInstrumentation().getTargetContext(), SetupActivity.class);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        InstrumentationRegistry.getInstrumentation().getTargetContext().startActivity(intent);
        UiObject2 edit = device.wait(Until.findObject(By.clazz("android.widget.EditText")), 10000);
        assertNotNull(edit); edit.click();
        tap("EN");
        text("அ"); text("ஔ");
        tap("க");
        for (String s : new String[]{"க்", "கா", "கி", "கூ", "கௌ"}) text(s);
        typed("க");
        tap("கா"); typed("கா");
        tap("கி"); typed("கி");
        tap("ச"); typed("கிச");
        for (String s : new String[]{"ச்", "சா", "சி", "சௌ"}) text(s);
        tap("சி"); typed("கிசி");
        tap("வ"); typed("கிசிவ");
        for (String s : new String[]{"வ்", "வா", "வி", "வௌ"}) text(s);
        tap("வு"); typed("கிசிவு");
        String backspaceBounds = text("⌫").getVisibleBounds().toString();
        String globeBounds = text("🌐").getVisibleBounds().toString();
        tap("⌫");
        if (device.hasObject(By.text("Choose input method"))) {
            fail("Backspace opened picker; backspace bounds=" + backspaceBounds + ", globe=" + globeBounds);
        }
        typed("கிசி"); text("அ");
        tap("க"); tap("space"); typed("கிசிக "); text("அ");
        tap("தமிழ்"); tap("h"); typed("கிசிக h");
    }
}
