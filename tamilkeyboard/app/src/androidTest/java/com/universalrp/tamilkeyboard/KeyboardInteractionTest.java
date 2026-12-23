package com.universalrp.tamilkeyboard;

import static org.junit.Assert.*;
import android.content.Intent;
import android.app.Activity;
import android.text.InputType;
import android.widget.EditText;
import java.util.concurrent.atomic.AtomicReference;
import android.content.Context;
import android.content.res.Configuration;
import android.graphics.Rect;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.view.View;
import java.io.ByteArrayOutputStream;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry;
import androidx.test.runner.lifecycle.Stage;
import androidx.test.uiautomator.By;
import androidx.test.uiautomator.UiDevice;
import androidx.test.uiautomator.UiObject2;
import androidx.test.uiautomator.StaleObjectException;
import androidx.test.uiautomator.Until;
import org.junit.Test;
import org.junit.runner.RunWith;

@RunWith(AndroidJUnit4.class)
public class KeyboardInteractionTest {
    private final UiDevice device = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation());
    private UiObject2 text(String s) {
        UiObject2 result = device.wait(Until.findObject(By.text(s)), 10000);
        if (result == null) {
            try {
                ByteArrayOutputStream dump = new ByteArrayOutputStream();
                device.dumpWindowHierarchy(dump);
                String hierarchy = dump.toString("UTF-8");
                StringBuilder visible = new StringBuilder();
                for (UiObject2 node : device.findObjects(By.clazz("android.widget.Button"))) {
                    if (node.getText() != null) visible.append(node.getText()).append(' ');
                }
                fail("Expected visible key: " + s + "; buttons=" + visible + "; hierarchy=" + hierarchy.substring(0, Math.min(500, hierarchy.length())));
            } catch (java.io.IOException e) { fail("Expected visible key: " + s + "; dump failed: " + e); }
        }
        return result;
    }
    private void tap(String label) throws Exception {
        text(label).click();
        Thread.sleep(300); // Allow IME/editor selection callbacks to settle.
    }
    private void tapDescription(String description) throws Exception {
        // The setup screen can expose identically named controls underneath the
        // IME. Wait for and select the keyboard's lower control, not the app's.
        boolean clicked = false;
        int seen = 0;
        int lowest = -1;
        for (int attempt = 0; attempt < 30 && !clicked; attempt++) {
            try {
                int x = -1, y = -1;
                int fallbackX = -1, fallbackY = -1;
                seen = 0;
                for (UiObject2 candidate : device.findObjects(By.desc(description))) {
                    seen++;
                    Rect bounds = candidate.getVisibleBounds();
                    boolean heightControl = description.contains("keyboard height");
                    // The lowest match on screen wins: the IME is drawn under the app, so the
                    // app's own control of the same name is always higher up.
                    if (bounds.centerY() > fallbackY) { fallbackX = bounds.centerX(); fallbackY = bounds.centerY(); }
                    if ((!heightControl || bounds.centerY() > device.getDisplayHeight() / 3) && bounds.centerY() > y) {
                        x = bounds.centerX(); y = bounds.centerY();
                    }
                }
                lowest = fallbackY;
                // The third-of-the-screen rule exists to skip the app's copy of a camera or
                // settings control. When the whole keyboard sits higher than that (a very tall
                // keyboard on a short screen), it would match nothing at all, so fall back to the
                // lowest match instead of failing the run. A wrong click still fails an assertion.
                if (x < 0 && fallbackX >= 0) { x = fallbackX; y = fallbackY; }
                if (x >= 0) { device.click(x, y); clicked = true; }
            } catch (StaleObjectException ignored) { /* IME can redraw during lookup; retry. */ }
            if (!clicked) Thread.sleep(200);
        }
        if (!clicked) {
            // The real hierarchy, so a failure names the control that is actually on screen.
            String hierarchy = "";
            try {
                java.io.ByteArrayOutputStream dump = new java.io.ByteArrayOutputStream();
                device.dumpWindowHierarchy(dump);
                hierarchy = dump.toString("UTF-8");
            } catch (java.io.IOException ignored) { /* the message is still useful without it */ }
            fail("Expected keyboard control: " + description + "; matches=" + seen
                    + "; lowestY=" + lowest + "; screen=" + device.getDisplayHeight()
                    + "; hierarchy=" + hierarchy.substring(0, Math.min(900, hierarchy.length())));
        }
        Thread.sleep(300);
    }
    private void assertVisibleInk(String label, boolean darkTheme) {
        Rect bounds = text(label).getVisibleBounds();
        Bitmap screenshot = InstrumentationRegistry.getInstrumentation().getUiAutomation().takeScreenshot();
        assertNotNull("Could not capture the IME for visual verification", screenshot);
        int count = 0;
        // Stay away from key edges, shadows and neighbouring keys.
        for (int y = bounds.top + bounds.height()/4; y < bounds.bottom - bounds.height()/4; y++) {
            for (int x = bounds.left + bounds.width()/5; x < bounds.right - bounds.width()/5; x++) {
                int c = screenshot.getPixel(x, y);
                int r = Color.red(c), g = Color.green(c), b = Color.blue(c);
                if (darkTheme ? (r > 190 && g > 190 && b > 190) : (r < 90 && g < 90 && b < 90)) count++;
            }
        }
        screenshot.recycle();
        assertTrue("Key '" + label + "' has no visible " + (darkTheme ? "light" : "dark") + " lettering, pixels=" + count + " bounds=" + bounds, count >= 6);
    }
    private void checkKeyTextFit() {
        Context app = InstrumentationRegistry.getInstrumentation().getTargetContext();
        Configuration config = new Configuration(app.getResources().getConfiguration()); config.fontScale = 2f;
        Context scaled = app.createConfigurationContext(config);
        InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> {
            float density = scaled.getResources().getDisplayMetrics().density;
            for (String label : new String[]{"கௌ", "வௌ", "தமிழ்", "?123", "வாழ்க்கையில்"}) {
                FittingKeyButton key = new FittingKeyButton(scaled, 26);
                key.setText(label);
                int width = (int)(40 * density), height = (int)(48 * density);
                key.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY));
                key.layout(0, 0, width, height);
                Rect ink = new Rect(); key.getPaint().getTextBounds(label, 0, label.length(), ink);
                float extent = Math.max(key.getPaint().measureText(label), ink.width() + 2f * Math.max(0, -ink.left));
                assertTrue("Key label must fit: " + label + " extent=" + extent + " width=" + width, extent <= width - 10*density + 1);
                assertEquals("Key labels must stay on one line", 1, key.getMaxLines());
            }
        });
    }
    private void setPasswordField(boolean password, String value) {
        InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> {
            Activity activity = ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(Stage.RESUMED).iterator().next();
            EditText edit = activity.findViewById(R.id.practice_field);
            edit.setInputType(password ? InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD : InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
            edit.setText(value); edit.setSelection(value.length()); edit.requestFocus();
            // The synthetic test swaps input types and text behind an already-open IME.
            // Explicitly restart the editor session so its selection and input type
            // are delivered together before we assert sentence-start behavior.
            ((android.view.inputmethod.InputMethodManager) activity.getSystemService(Context.INPUT_METHOD_SERVICE)).restartInput(edit);
        });
    }
    private String fieldText() {
        AtomicReference<String> value = new AtomicReference<>();
        InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> {
            Activity activity = ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(Stage.RESUMED).iterator().next();
            EditText edit = activity.findViewById(R.id.practice_field); value.set(edit.getText().toString());
        });
        return value.get();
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
        checkKeyTextFit();
        InstrumentationRegistry.getInstrumentation().getTargetContext().getSharedPreferences("keyboard_appearance", 0).edit().clear().commit();
        InstrumentationRegistry.getInstrumentation().getTargetContext().getSharedPreferences("keyboard_setup", 0).edit().putInt("selection_prompt_version", 11).commit();
        Intent intent = new Intent(InstrumentationRegistry.getInstrumentation().getTargetContext(), SetupActivity.class);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        InstrumentationRegistry.getInstrumentation().startActivitySync(intent);
        UiObject2 edit = device.wait(Until.findObject(By.clazz("android.widget.EditText")), 10000);
        assertNotNull(edit); edit.click(); TestKeyboard.show();
        // The preceding tools test explicitly hides the IME; refocus the new editor once if
        // Android has not yet shown it. Do not continue unless the real key is visible.
        if (device.wait(Until.findObject(By.text("q")), 3000) == null) {
            edit.click(); TestKeyboard.show();
        }
        assertVisibleInk("q", false);
        int firstKeyTop = text("q").getVisibleBounds().top;
        // 6 Dec 2026: the toolbar's first key is the keyboard-switch globe again, ahead of the
        // pencil, which is now the only pencil on the keyboard — the bottom-row one was removed at
        // the owner's request. The language key lives on the bottom row, so only the toolbar
        // controls are checked here for being above the letter rows.
        for (String desc : new String[]{"Switch keyboard", KeyLayoutPolicy.TOOLBAR_DRAW_KEY_DESCRIPTION,
                "Calculator / கணிப்பான்",
                "Keyboard settings"}) {
            UiObject2 control = device.wait(Until.findObject(By.desc(desc)), 5000);
            assertNotNull(control);
            assertTrue(desc + " should be above keys", control.getVisibleBounds().bottom <= firstKeyTop);
        }
        assertTrue("Space key is wide", text("space").getVisibleBounds().width() > 3 * text("q").getVisibleBounds().width());
        UiObject2 enter = device.wait(Until.findObject(By.desc("Enter")), 5000);
        assertNotNull(enter);
        assertTrue("Enter key is wider than a letter", enter.getVisibleBounds().width() > text("q").getVisibleBounds().width());
        tapDescription("Increase keyboard height");
        assertEquals(50, InstrumentationRegistry.getInstrumentation().getTargetContext().getSharedPreferences("keyboard_appearance", 0).getInt("height_dp", 0));
        tapDescription("Decrease keyboard height");
        tapDescription("Switch Tamil and English");
        text("அ"); text("ஔ");
        assertVisibleInk("க", false);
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
        assertFalse("Toolbar controls give suggestions the space while typing", device.hasObject(By.desc("Keyboard settings")));
        tap("⌫");
        if (device.hasObject(By.text("Choose input method"))) {
            fail("Backspace opened picker; backspace bounds=" + backspaceBounds + "");
        }
        typed("கிசி"); text("சா");
        tap("சா"); typed("கிசா");
        tap("⌫"); typed("கி"); text("கா");
        tap("கா"); typed("கா");
        tap("space"); typed("கா "); text("அ");
        tapDescription("Switch Tamil and English");
        assertTrue("Shift belongs left of z", text("⇧").getVisibleBounds().centerX() < text("z").getVisibleBounds().centerX());
        assertTrue("Backspace belongs right of m", text("⌫").getVisibleBounds().centerX() > text("m").getVisibleBounds().centerX());
        tap("⇧"); tap("H"); typed("கா H"); text("h");
        // Two quick taps must lock capitals until Shift is tapped again.
        Rect shiftBounds = text("⇧").getVisibleBounds();
        device.click(shiftBounds.centerX(), shiftBounds.centerY());
        Thread.sleep(120); // The first tap rebuilds the key row; allow its next layout frame.
        device.click(shiftBounds.centerX(), shiftBounds.centerY());
        text("⇪");
        tap("I"); tap("J"); typed("கா HIJ");
        tap("⇪"); text("h");
        text("⇧").longClick(); Thread.sleep(300); text("⇪");
        tap("⇪"); text("h");
        tap("?123"); text("₹"); tap("=\\<"); text("€"); text("[");
        tap("2/4"); text("£"); text("→"); text("♥"); tap("3/4"); text("😀"); text("👍"); tap("4/4"); text("₹"); tap("ABC");
        tap("space");
        // Standalone build: the settings panel header is "All settings ↗" (opens the
        // full SetupActivity settings). "Keyboard settings" as visible text exists only
        // in the embedded variant's header, which this build does not render.
        tapDescription("Keyboard settings"); text("All settings ↗");
        tap("A+"); tap("Colour: Light"); text("Colour: Dark");
        tapDescription("Increase keyboard height"); tap("Done"); text("h");
        assertVisibleInk("h", true);
        tapDescription("Switch Tamil and English"); assertVisibleInk("க", true); tapDescription("Switch Tamil and English");
        // Appearance settings survive keyboard close/reopen, and height changes key geometry.
        int originalHeight = text("h").getVisibleBounds().height();
        device.pressBack();
        InstrumentationRegistry.getInstrumentation().getTargetContext().getSharedPreferences("keyboard_appearance", 0)
            .edit().putInt("height_dp", 64).putInt("letters", 2).putInt("theme", 1).commit();
        edit = device.wait(Until.findObject(By.clazz("android.widget.EditText")), 5000);
        assertNotNull(edit); edit.click(); TestKeyboard.show();
        assertTrue("large keyboard keys are taller", text("h").getVisibleBounds().height() > originalHeight);
        assertEquals(1, InstrumentationRegistry.getInstrumentation().getTargetContext().getSharedPreferences("keyboard_appearance", 0).getInt("theme", -1));
        // Enable the optional typing helpers using the real keyboard settings UI.
        tapDescription("Keyboard settings");
        tap("Auto caps: Off"); tap("Auto space: Off");
        text("Auto caps: On"); text("Auto space: On"); tap("Done");
        setPasswordField(false, ""); Thread.sleep(500);
        text("Q"); tap("H"); tap("i"); tap("."); typed("Hi. ");
        text("Q"); tap("W"); typed("Hi. W");
        // Don't add a space after a decimal point or inside existing text.
        setPasswordField(false, "3"); Thread.sleep(300); tap("."); typed("3.");
        setPasswordField(false, "one more"); Thread.sleep(300);
        for (int i = 0; i < 5; i++) device.pressDPadLeft();
        Thread.sleep(300); tap("."); typed("one. more");
        // The chosen policy does not append spaces after tapping suggestions.
        setPasswordField(false, "Welc"); Thread.sleep(400); tap("Welcome"); typed("Welcome");
        // Password fields never invoke context-based capitalisation/spacing.
        setPasswordField(true, ""); Thread.sleep(600); text("q"); tap("h"); tap(".");
        assertEquals("h.", fieldText());
    }
}
