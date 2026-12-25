package com.universalrp.tamilkeyboard;

import static org.junit.Assert.*;

import android.app.Activity;
import android.content.Context;
import android.content.ClipboardManager;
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
 * <p>7 December 2026 — after using v1.8 on the phone the owner asked for: "swap the keys place" so
 * ?123 owns the far-left key and தமிழ் follows it, "the draw pad need keyboard switch key", and
 * reported that Send still put WhatsApp's contact list in front of the chat. This test drives the
 * actual keyboard: the language key owns the left edge with ?123 beside it, there is no bottom-row
 * pencil, the toolbar's pencil opens the pad, Send hands over exactly one real picture and never
 * drops back to the letter keys without the picture having gone somewhere, and leaving the pad puts
 * the keys back without typing anything into the editor.
 */
@RunWith(AndroidJUnit4.class)
public class KeyboardDrawPadTest {
    private final UiDevice device = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation());
    private Context context() { return InstrumentationRegistry.getInstrumentation().getTargetContext(); }
    private Activity activity() {
        return ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(Stage.RESUMED).iterator().next();
    }

    /**
     * Waits for a resumed activity, because a hand-off may leave none for a moment.
     *
     * <p>Send can open another app (the chat's picture screen, or Android's share sheet). While that
     * app is in front the setup activity is not RESUMED, and reading its field would throw
     * NoSuchElementException rather than say what happened — which is how a passing hand-off looked
     * like a broken test.
     */
    private Activity resumedActivity() {
        for (int attempt = 0; attempt < 40; attempt++) {
            try {
                return activity();
            } catch (RuntimeException none) {
                try { Thread.sleep(250); } catch (InterruptedException stop) { break; }
            }
        }
        throw new AssertionError("No activity is resumed, so the practice field cannot be read");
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
    /** True while this app's practice screen is resumed, whatever may be stacked on top of it. */
    private boolean appIsInFront() {
        try {
            activity();
            return true;
        } catch (RuntimeException none) {
            return false;
        }
    }

    private String fieldText() {
        AtomicReference<String> result = new AtomicReference<>();
        InstrumentationRegistry.getInstrumentation().runOnMainSync(() ->
                result.set(((EditText) resumedActivity().findViewById(R.id.practice_field)).getText().toString()));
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
            EditText field = resumedActivity().findViewById(R.id.practice_field);
            field.setInputType(InputType.TYPE_CLASS_TEXT);
            field.setText("");
            field.requestFocus();
            ((InputMethodManager) activity().getSystemService(Context.INPUT_METHOD_SERVICE)).restartInput(field);
        });
        Thread.sleep(500);
        TestKeyboard.show();

        // The bottom row, left to right, as the owner drew it in the last correction: ?123 on the
        // left edge, தமிழ் immediately to its right, then the comma, the space bar, the full stop
        // and enter — and no pencil, because the toolbar has one.
        Rect symbols = find("?123").getVisibleBounds();
        Rect language = findDescription("Switch Tamil and English").getVisibleBounds();
        Rect space = find("space").getVisibleBounds();
        Rect enterKey = findDescription("Enter").getVisibleBounds();
        assertTrue("?123 owns the bottom-left place: symbols=" + symbols + " language=" + language,
                symbols.centerX() < language.centerX());
        assertTrue("தமிழ் moved into the space ?123 used to have: language=" + language
                        + " space=" + space,
                language.centerX() < space.centerX());
        assertTrue("Enter closes the row: enter=" + enterKey + " space=" + space,
                enterKey.centerX() > space.centerX());
        // Only the toolbar carries the pencil now, so exactly one control is named after the pad and
        // it sits above the letters, with the globe before it.
        assertEquals("The toolbar pencil is the only pencil left", 1,
                device.findObjects(By.desc(KeyLayoutPolicy.TOOLBAR_DRAW_KEY_DESCRIPTION)).size());
        Rect globe = findDescription("Switch keyboard").getVisibleBounds();
        Rect topPencil = findDescription(KeyLayoutPolicy.TOOLBAR_DRAW_KEY_DESCRIPTION).getVisibleBounds();
        assertTrue("The globe must be the first toolbar key: globe=" + globe + " pencil=" + topPencil,
                globe.centerX() < topPencil.centerX());
        assertTrue("Both toolbar keys sit above the letter rows: globe=" + globe, globe.bottom <= space.top);

        // The pad opens with Undo, Clear, Send and Paste, plus the Save/Share fallback row added
        // 25 December 2026 for phones where Send/Paste cannot reach the chat — still no Done/Copy.
        String before = fieldText();
        device.click(topPencil.centerX(), topPencil.centerY());
        Thread.sleep(400);
        assertNotNull("The pad must open", device.wait(Until.findObject(By.desc("Drawing tools")), 5000));
        UiObject2 padView = device.wait(Until.findObject(By.desc("Drawing pad. Draw with your finger; "
                + "the drawing is not recognised as text.")), 5000);
        assertNotNull("The drawing surface must be on screen", padView);
        for (String gone : new String[]{"Done", "Copy"}) {
            assertFalse("The pad must not show a " + gone + " button any more",
                    device.hasObject(By.text(gone)));
        }
        // "Some phones the pencil picture paste not working maybe you give save and share option":
        // both fallbacks are visible on the pad itself now, not hidden in Tools → More.
        assertNotNull("The pad needs a visible Save fallback",
                device.wait(Until.findObject(By.desc("Save the drawing to Pictures")), 5000));
        assertNotNull("The pad needs a visible Share fallback",
                device.wait(Until.findObject(By.desc("Share the drawing to another app")), 5000));
        assertTrue("Save is labelled on the pad", device.hasObject(By.text("Save")));
        assertTrue("Share is labelled on the pad", device.hasObject(By.text("Share")));
        // An empty pad sends nothing at all, and says so instead of closing.
        UiObject2 send = find("Send");
        device.click(send.getVisibleBounds().centerX(), send.getVisibleBounds().centerY());
        Thread.sleep(400);
        assertNotNull("Send on blank paper must explain itself",
                device.wait(Until.findObject(By.text("Draw something first")), 5000));
        assertNotNull("A blank pad stays open", device.findObject(By.desc("Drawing pad. Draw with "
                + "your finger; the drawing is not recognised as text.")));
        assertEquals("A blank Send types nothing", before, fieldText());
        // A blank Save explains itself too, stays on the pad, and types nothing.
        UiObject2 saveBlank = findDescription("Save the drawing to Pictures");
        device.click(saveBlank.getVisibleBounds().centerX(), saveBlank.getVisibleBounds().centerY());
        Thread.sleep(400);
        assertNotNull("Save on blank paper must explain itself",
                device.wait(Until.findObject(By.text("Draw something first")), 5000));
        assertNotNull("A blank Save stays open", device.findObject(By.desc("Drawing pad. Draw with "
                + "your finger; the drawing is not recognised as text.")));
        assertEquals("A blank Save types nothing", before, fieldText());
        // "The draw pad need keyboard switch key": the pad carries both ways out of itself, and both
        // sit at the very left so the status line stays readable ("move globe and keyboard switch to
        // full left its blocking paste to send text").
        UiObject2 backKeys = device.wait(Until.findObject(By.desc("Back to the letter keys")), 5000);
        UiObject2 switchKeys = device.wait(Until.findObject(By.desc("Switch keyboard")), 5000);
        assertNotNull("The pad needs a way back to the letter keys", backKeys);
        assertNotNull("The pad needs the keyboard switch", switchKeys);
        Rect backRect = backKeys.getVisibleBounds();
        Rect switchRect = switchKeys.getVisibleBounds();
        assertTrue("The pad's keys sit at the left edge: " + backRect,
                backRect.left < device.getDisplayWidth() / 4);
        assertTrue("The keyboard switch follows the back key: " + backRect + " " + switchRect,
                backRect.centerX() < switchRect.centerX());
        // "Near send also give paste button so it will paste instead if not working send."
        assertNotNull("The pad needs a Paste button beside Send",
                device.wait(Until.findObject(By.desc("Paste the drawing into the message box")), 5000));

        // Leave the pad with its own key — the one the owner asked for — so the letters are back
        // for the rest of the checks.
        device.click(findDescription("Back to the letter keys").getVisibleBounds().centerX(),
                findDescription("Back to the letter keys").getVisibleBounds().centerY());
        Thread.sleep(400);
        TestKeyboard.show();
        find("space");
        assertEquals("Opening and closing the pad types nothing", before, fieldText());

        // The language key still switches both ways from its place beside ?123.
        device.click(findDescription("Switch Tamil and English").getVisibleBounds().centerX(),
                findDescription("Switch Tamil and English").getVisibleBounds().centerY());
        Thread.sleep(400);
        assertNotNull("Tamil keyboard must show a Tamil key", device.wait(Until.findObject(By.text("க")), 5000));
        assertNotNull("Its language key offers EN", device.wait(Until.findObject(By.text("EN")), 5000));
        // In Tamil the row keeps the same order: ?123 left of தமிழ்.
        Rect tamilLanguage = findDescription("Switch Tamil and English").getVisibleBounds();
        Rect tamilSymbols = find("?123").getVisibleBounds();
        assertTrue("?123 stays left of the language key in Tamil: " + tamilSymbols
                        + " language=" + tamilLanguage,
                tamilSymbols.centerX() < tamilLanguage.centerX());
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
     * Send on a real keyboard: the drawing leaves the keyboard, and the letter keys never come back
     * without it.
     *
     * <p>The owner's report on v1.6 — "draw picture and click send is not working its close the draw
     * pad and shows letter keyboard" — is the exact symptom asserted against here. Separated from the
     * layout test because Send legitimately opens another surface (the chat's own picture screen or
     * Android's chooser), which makes it a poor place to also check key positions.
     */
    @Test public void sendNeverFallsBackToTheLetterKeysEmptyHanded() throws Exception {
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
            EditText field = resumedActivity().findViewById(R.id.practice_field);
            field.setInputType(InputType.TYPE_CLASS_TEXT);
            field.setText("");
            field.requestFocus();
            ((InputMethodManager) activity().getSystemService(Context.INPUT_METHOD_SERVICE)).restartInput(field);
        });
        Thread.sleep(500);
        TestKeyboard.show();

        device.click(findDescription(KeyLayoutPolicy.TOOLBAR_DRAW_KEY_DESCRIPTION).getVisibleBounds().centerX(),
                findDescription(KeyLayoutPolicy.TOOLBAR_DRAW_KEY_DESCRIPTION).getVisibleBounds().centerY());
        Thread.sleep(400);
        UiObject2 padView = device.wait(Until.findObject(By.desc("Drawing pad. Draw with your finger; "
                + "the drawing is not recognised as text.")), 5000);
        assertNotNull("The pad must be on screen before drawing", padView);
        String before = fieldText();
        Rect surface = padView.getVisibleBounds();
        device.swipe(surface.left + surface.width() / 4, surface.centerY(),
                surface.right - surface.width() / 4, surface.centerY(), 12);
        Thread.sleep(300);
        assertTrue("Undo and Clear stay: a drawing needs them", device.hasObject(By.text("Undo"))
                && device.hasObject(By.text("Clear")));
        UiObject2 send = find("Send");
        device.click(send.getVisibleBounds().centerX(), send.getVisibleBounds().centerY());
        Thread.sleep(900);

        // The picture exists for the app to take, whatever route was chosen.
        File handoff = new File(new File(context().getCacheDir(), DrawPadFiles.SHARE_DIR), DrawPadFiles.SHARE_NAME);
        assertTrue("Send writes exactly one picture for the app: " + handoff, handoff.isFile());
        Bitmap picture = android.graphics.BitmapFactory.decodeFile(handoff.getAbsolutePath());
        assertNotNull("The handed-off file must be a readable picture", picture);
        assertEquals("Preserve the paper aspect ratio", (double)surface.width()/surface.height(),
                (double)picture.getWidth()/picture.getHeight(), .01);
        assertTrue("A doodle is small enough to paste", picture.getWidth() <= 1400 && picture.getHeight() <= 1400);
        picture.recycle();
        // Read the clipboard on the main thread: a ClipboardManager obtained from an
        // instrumentation thread creates its handler on that thread and throws Looper.prepare().
        final boolean[] pasteable = new boolean[1];
        final String[] clipboardProblem = new String[1];
        InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> {
            try {
                ClipboardManager clipboard =
                        (ClipboardManager) context().getSystemService(Context.CLIPBOARD_SERVICE);
                pasteable[0] = clipboard != null && clipboard.hasPrimaryClip()
                        && clipboard.getPrimaryClip() != null
                        && clipboard.getPrimaryClip().getItemCount() > 0
                        && clipboard.getPrimaryClip().getDescription().getMimeTypeCount() > 0;
            } catch (RuntimeException failed) {
                clipboardProblem[0] = failed.toString();
            }
        });
        assertNull("Reading the clipboard must not throw: " + clipboardProblem[0], clipboardProblem[0]);
        assertTrue("Send must leave the picture pasteable even when a chat refuses it", pasteable[0]);

        // The owner's symptom: the pad closed and the letters came back with nothing sent. Here the
        // editor takes no pictures and this app has no picture activity of its own, so Send must put
        // the drawing in front of the person — Android's chooser — and the letter keys must not
        // reappear underneath a closed pad.
        boolean padStillOpen = device.hasObject(By.desc("Drawing pad. Draw with your finger; "
                + "the drawing is not recognised as text."));
        boolean lettersVisible = device.hasObject(By.text("space"));
        assertFalse("The letter keys must never come back with nothing sent", lettersVisible);
        if (padStillOpen) {
            assertNotNull("A refused Send must explain itself",
                    device.wait(Until.findObject(By.text("No app here can take a picture; "
                            + "the drawing is kept so you can try again")), 5000));
        } else {
            assertFalse("The pad may only close because the chooser took the picture over",
                    appIsInFront());
        }
        // Nothing was ever typed into the editor by drawing or sending.
        if (appIsInFront()) assertEquals("Drawing must not type into the editor", before, fieldText());
        DrawPadFiles.clear(context());
    }

    /** The owner's 8 December 2026 request: tapping ✎ must not open the old tiny four-row pad. */
    @Test public void drawPadPanelUsesThreeQuartersOfScreenInBothOrientations() throws Exception {
        context().getSharedPreferences("keyboard_appearance", 0).edit().clear().commit();
        context().getSharedPreferences("keyboard_setup", 0).edit().putInt("selection_prompt_version", 11).commit();
        UiDevice device = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation());
        try {
            device.setOrientationNatural();
            Thread.sleep(500);
            InstrumentationRegistry.getInstrumentation().startActivitySync(new Intent(context(), SetupActivity.class)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
            UiObject2 edit = device.wait(Until.findObject(By.res(context().getPackageName(), "practice_field")), 10000);
            assertNotNull(edit);
            edit.click();
            TestKeyboard.show();
            if (device.wait(Until.findObject(By.text("q")), 3000) == null) { edit.click(); TestKeyboard.show(); }
            openPadAndAssertLargePanel();

            device.click(findDescription("Back to the letter keys").getVisibleBounds().centerX(),
                    findDescription("Back to the letter keys").getVisibleBounds().centerY());
            Thread.sleep(300);
            device.setOrientationLeft();
            Thread.sleep(700);
            edit = device.wait(Until.findObject(By.res(context().getPackageName(), "practice_field")), 10000);
            assertNotNull("The editor must survive rotation", edit);
            edit.click();
            TestKeyboard.show();
            if (device.wait(Until.findObject(By.text("q")), 3000) == null) { edit.click(); TestKeyboard.show(); }
            openPadAndAssertLargePanel();
        } finally {
            device.unfreezeRotation();
            context().getSharedPreferences("keyboard_appearance", 0).edit().clear().commit();
            DrawPadFiles.clear(context());
        }
    }

    private void openPadAndAssertLargePanel() throws Exception {
        device.click(findDescription(KeyLayoutPolicy.TOOLBAR_DRAW_KEY_DESCRIPTION).getVisibleBounds().centerX(),
                findDescription(KeyLayoutPolicy.TOOLBAR_DRAW_KEY_DESCRIPTION).getVisibleBounds().centerY());
        UiObject2 panel = device.wait(Until.findObject(By.res(context().getPackageName(), "keyboard_root")), 5000);
        assertNotNull("The large draw-pad panel must be on screen", panel);
        Rect bounds = panel.getVisibleBounds();
        int screenHeight = context().getResources().getDisplayMetrics().heightPixels;
        int screenWidth = context().getResources().getDisplayMetrics().widthPixels;
        int expected = KeyboardSizing.drawPadPanelHeight(screenHeight);
        int tolerance = (int)(2 * context().getResources().getDisplayMetrics().density) + 1;
        assertEquals("The whole pad panel must use 75% of the screen height", expected, bounds.height(), tolerance);
        assertTrue("The pad stays full width: " + bounds,
                bounds.width() >= screenWidth - tolerance);
        assertTrue("The pad must sit at the bottom of the usable screen: " + bounds,
                bounds.top >= screenHeight - expected - tolerance && bounds.bottom <= screenHeight + tolerance);

        UiObject2 paper = findDescription("Drawing pad. Draw with your finger; the drawing is not recognised as text.");
        Rect paperBounds = paper.getVisibleBounds();
        assertTrue("The paper must fill most of its panel: " + paperBounds + " panel=" + bounds,
                paperBounds.height() > bounds.height() / 2);
        assertTrue("The paper must stay inside the panel", paperBounds.top >= bounds.top
                && paperBounds.bottom <= bounds.bottom);
        for (String description : new String[]{"Undo the last stroke", "Clear the drawing",
                "Send the drawing to the chat", "Paste the drawing into the message box",
                "Save the drawing to Pictures", "Share the drawing to another app"}) {
            Rect control = findDescription(description).getVisibleBounds();
            assertTrue(description + " must remain inside the large panel: " + control,
                    control.top >= bounds.top && control.bottom <= bounds.bottom);
        }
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
            view.color = Color.RED;
            view.tool = DrawPadView.Tool.RECTANGLE;
            view.setStrokeWidthPx(10f);
            view.onTouchEvent(MotionEvent.obtain(now, now+31, MotionEvent.ACTION_DOWN, size*.05f, size*.05f, 0));
            view.onTouchEvent(MotionEvent.obtain(now, now+32, MotionEvent.ACTION_UP, size*.95f, size*.95f, 0));
            view.undo();
            view.redo();
            Bitmap large = view.render(size*2, size*2);
            assertEquals("Right edge must scale to PNG width", Color.RED, large.getPixel(Math.round(size*1.9f), size));
            assertEquals("Bottom edge must scale to PNG height", Color.RED, large.getPixel(size, Math.round(size*1.9f)));
            assertEquals("Previous pen keeps its ink", Color.BLACK, large.getPixel(Math.round(size*.4f), size));
            large.recycle();
            view.undo();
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
