package com.universalrp.tamilkeyboard;

import static org.junit.Assert.*;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Rect;
import android.view.MotionEvent;
import android.view.View;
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
import androidx.test.uiautomator.Until;
import java.io.File;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.Test;
import org.junit.runner.RunWith;

/**
 * The drawing pad on the real IME.
 *
 * <p>6 December 2026 — the owner asked for "draw pad switch in place of EN தமிழ் place and move en
 * tam switch to , and ?123 between". This test drives the actual keyboard: it checks that the pad
 * key sits between ?123 and the space bar, that the language key now sits at the right-hand end
 * where the comma was, that the pad can be drawn on and copied as a real picture, and that leaving
 * the pad puts the normal keys back without typing anything into the editor.
 */
@RunWith(AndroidJUnit4.class)
public class KeyboardDrawPadTest {
    private final UiDevice device = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation());
    private Context context() { return InstrumentationRegistry.getInstrumentation().getTargetContext(); }
    private Activity activity() {
        return ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(Stage.RESUMED).iterator().next();
    }
    private UiObject2 find(String text) {
        UiObject2 item = device.wait(Until.findObject(By.text(text)), 10000);
        assertNotNull("Missing key: " + text, item);
        return item;
    }
    private UiObject2 findDescription(String description) {
        UiObject2 item = device.wait(Until.findObject(By.desc(description)), 10000);
        assertNotNull("Missing control: " + description, item);
        return item;
    }
    private String fieldText() {
        AtomicReference<String> result = new AtomicReference<>();
        InstrumentationRegistry.getInstrumentation().runOnMainSync(() ->
                result.set(((EditText) activity().findViewById(R.id.practice_field)).getText().toString()));
        return result.get();
    }

    @Test public void languageLeadsTheRowAndSendHandsTheDrawingOver() throws Exception {
        context().getSharedPreferences("keyboard_appearance", 0).edit().clear().commit();
        context().getSharedPreferences("keyboard_setup", 0).edit().putInt("selection_prompt_version", 11).commit();
        InstrumentationRegistry.getInstrumentation().startActivitySync(new Intent(context(), SetupActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        UiObject2 edit = device.wait(Until.findObject(By.res(context().getPackageName(), "practice_field")), 10000);
        assertNotNull(edit);
        edit.click();
        TestKeyboard.show();
        if (device.wait(Until.findObject(By.text("q")), 3000) == null) { edit.click(); TestKeyboard.show(); }
        InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> {
            EditText field = activity().findViewById(R.id.practice_field);
            field.setInputType(InputType.TYPE_CLASS_TEXT);
            field.setText("");
            field.requestFocus();
            ((InputMethodManager) activity().getSystemService(Context.INPUT_METHOD_SERVICE)).restartInput(field);
        });
        Thread.sleep(500);
        TestKeyboard.show();

        // The bottom row, left to right, as the owner drew it in the last correction: language
        // switch at the bottom left, pencil beside it, and ?123 closing the row on the right.
        Rect language = findDescription("Switch Tamil and English").getVisibleBounds();
        Rect pad = findDescription(KeyLayoutPolicy.DRAW_KEY_DESCRIPTION).getVisibleBounds();
        Rect symbols = find("?123").getVisibleBounds();
        Rect space = find("space").getVisibleBounds();
        assertTrue("The language switch owns the bottom-left place: language=" + language
                        + " pad=" + pad,
                language.centerX() < pad.centerX());
        assertTrue("The draw-pad key must be right of the language key: pad=" + pad,
                pad.centerX() > language.centerX());
        assertTrue("The draw-pad key must be left of the space bar: pad=" + pad + " space=" + space,
                pad.centerX() < space.centerX());
        assertTrue("?123 took the freed right-hand end: symbols=" + symbols + " space=" + space,
                symbols.centerX() > space.centerX());
        // The toolbar: the keyboard-switch globe is back in the first place, before the pencil.
        Rect globe = findDescription("Switch keyboard").getVisibleBounds();
        Rect topPencil = findDescription(KeyLayoutPolicy.TOOLBAR_DRAW_KEY_DESCRIPTION).getVisibleBounds();
        assertTrue("The globe must be the first toolbar key: globe=" + globe + " pencil=" + topPencil,
                globe.centerX() < topPencil.centerX());
        assertTrue("Both toolbar keys sit above the letter rows: globe=" + globe, globe.bottom <= pad.top);

        // The pad opens with Undo, Clear and one Send button — no Done, Copy or Save.
        String before = fieldText();
        pad = findDescription(KeyLayoutPolicy.DRAW_KEY_DESCRIPTION).getVisibleBounds();
        device.click(pad.centerX(), pad.centerY());
        Thread.sleep(400);
        assertNotNull("The pad must open", device.wait(Until.findObject(By.text("✎ Draw")), 5000));
        UiObject2 padView = device.wait(Until.findObject(By.desc("Drawing pad. Draw with your finger; "
                + "the drawing is not recognised as text.")), 5000);
        assertNotNull("The drawing surface must be on screen", padView);
        for (String gone : new String[]{"Done", "Copy", "Save"}) {
            assertFalse("The pad must not show a " + gone + " button any more",
                    device.hasObject(By.text(gone)));
        }
        // An empty pad sends nothing at all, and says so instead of closing.
        UiObject2 send = find("Send");
        device.click(send.getVisibleBounds().centerX(), send.getVisibleBounds().centerY());
        Thread.sleep(400);
        assertNotNull("Send on blank paper must explain itself",
                device.wait(Until.findObject(By.text("Draw something first")), 5000));

        Rect surface = padView.getVisibleBounds();
        assertTrue("The pad must be tall enough to draw on: " + surface, surface.height() > 120);
        // One stroke, dragged across the pad, then Send.
        device.swipe(surface.left + surface.width() / 4, surface.centerY(),
                surface.right - surface.width() / 4, surface.centerY(), 12);
        Thread.sleep(300);
        assertTrue("Undo and Clear stay: a drawing needs them", device.hasObject(By.text("Undo"))
                && device.hasObject(By.text("Clear")));
        send = find("Send");
        device.click(send.getVisibleBounds().centerX(), send.getVisibleBounds().centerY());
        Thread.sleep(700);
        // The practice field advertises only text, so the picture goes to the clipboard; either way
        // exactly one readable picture exists for the app to take, and the pad has closed.
        File handoff = new File(new File(context().getCacheDir(), DrawPadFiles.SHARE_DIR), DrawPadFiles.SHARE_NAME);
        assertTrue("Send writes exactly one picture for the app: " + handoff, handoff.isFile());
        Bitmap picture = android.graphics.BitmapFactory.decodeFile(handoff.getAbsolutePath());
        assertNotNull("The handed-off file must be a readable picture", picture);
        assertEquals("The drawing keeps the pad's square shape", picture.getWidth(), picture.getHeight());
        picture.recycle();
        assertTrue("Send closes the pad and shows the keys again",
                !device.hasObject(By.desc("Drawing pad. Draw with your finger; "
                        + "the drawing is not recognised as text.")));
        find("space");
        assertEquals("Drawing must not type into the editor", before, fieldText());

        // The language key still switches both ways from its new bottom-left place.
        device.click(findDescription("Switch Tamil and English").getVisibleBounds().centerX(),
                findDescription("Switch Tamil and English").getVisibleBounds().centerY());
        Thread.sleep(400);
        assertNotNull("Tamil keyboard must show a Tamil key", device.wait(Until.findObject(By.text("க")), 5000));
        assertNotNull("Its language key offers EN", device.wait(Until.findObject(By.text("EN")), 5000));
        // In Tamil the language key is still the first key of the bottom row.
        Rect tamilLanguage = findDescription("Switch Tamil and English").getVisibleBounds();
        Rect tamilSymbols = find("?123").getVisibleBounds();
        assertTrue("The language key stays at the bottom left in Tamil: " + tamilLanguage,
                tamilLanguage.centerX() < tamilSymbols.centerX());
        device.click(findDescription("Switch Tamil and English").getVisibleBounds().centerX(),
                findDescription("Switch Tamil and English").getVisibleBounds().centerY());
        Thread.sleep(400);
        assertNotNull("Switching back must show the English keys", device.wait(Until.findObject(By.text("q")), 5000));
        // No stray text from any of that.
        assertEquals("", fieldText());

        // Nothing outlives the test: the one hand-off picture is removed here.
        DrawPadFiles.clear(context());
    }

    /**
     * The pad's own drawing surface: a stroke is kept, undo removes it, and the exported picture is
     * white paper with dark ink at a fixed size — not a transparent square that turns invisible in
     * another app's dark chat bubble. Runs on the real drawing view, not a mock.
     */
    @Test public void strokesUndoAndExportAsAReadablePicture() {
        final DrawPadView[] pad = new DrawPadView[1];
        final Bitmap[] picture = new Bitmap[1];
        InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> {
            DrawPadView view = new DrawPadView(context());
            view.setStrokeWidthPx(6f);
            int size = (int) (240 * context().getResources().getDisplayMetrics().density);
            view.measure(View.MeasureSpec.makeMeasureSpec(size, View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(size, View.MeasureSpec.EXACTLY));
            view.layout(0, 0, size, size);
            assertTrue("An empty pad exports nothing", view.isEmpty());
            long now = android.os.SystemClock.uptimeMillis();
            view.onTouchEvent(MotionEvent.obtain(now, now, MotionEvent.ACTION_DOWN, size * .2f, size * .5f, 0));
            view.onTouchEvent(MotionEvent.obtain(now, now + 10, MotionEvent.ACTION_MOVE, size * .5f, size * .3f, 0));
            view.onTouchEvent(MotionEvent.obtain(now, now + 20, MotionEvent.ACTION_MOVE, size * .8f, size * .6f, 0));
            view.onTouchEvent(MotionEvent.obtain(now, now + 30, MotionEvent.ACTION_UP, size * .8f, size * .6f, 0));
            assertEquals(1, view.strokeCount());
            pad[0] = view;
            Bitmap exported = view.render(size, size);
            assertNotNull("A drawn pad must export a picture", exported);
            assertEquals(size, exported.getWidth());
            assertEquals(size, exported.getHeight());
            // Paper is opaque white, and the ink inside the stroke is dark.
            assertEquals("Paper must be opaque white", Color.WHITE, exported.getPixel(2, 2));
            int dark = 0;
            for (int y = 0; y < size; y += 4) {
                for (int x = 0; x < size; x += 4) {
                    int c = exported.getPixel(x, y);
                    if (Color.red(c) < 100 && Color.green(c) < 100 && Color.blue(c) < 100) dark++;
                }
            }
            assertTrue("The stroke must be visible in the exported picture", dark > 5);
            picture[0] = exported;
        });
        InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> {
            DrawPadView view = pad[0];
            view.undo();
            assertEquals("Undo removes the stroke", 0, view.strokeCount());
            assertNull("An undone pad exports nothing rather than an empty square", view.render(100, 100));
            picture[0].recycle();
        });
    }
}
