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
 * <p>6 December 2026 — after using v1.6 on the phone the owner asked for three more corrections:
 * "move ?123 key to தமிழ் place", "move தமிழ் key to bottom left pencil place", "remove bottom pencil
 * completely because pencil key already there in top left", and reported that "draw picture and
 * click send is not working its close the draw pad and shows letter keyboard". This test drives the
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

        // The bottom row, left to right, as the owner drew it in the last correction: the language
        // switch on the left edge, ?123 in the place the language key used to have, then the comma,
        // the space bar, the full stop and enter — and no pencil, because the toolbar has one.
        Rect language = findDescription("Switch Tamil and English").getVisibleBounds();
        Rect symbols = find("?123").getVisibleBounds();
        Rect space = find("space").getVisibleBounds();
        Rect enterKey = findDescription("Enter").getVisibleBounds();
        assertTrue("The language switch owns the bottom-left place: language=" + language
                        + " symbols=" + symbols,
                language.centerX() < symbols.centerX());
        assertTrue("?123 moved into the language key's old place: symbols=" + symbols
                        + " space=" + space,
                symbols.centerX() < space.centerX());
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

        // The pad opens with Undo, Clear and one Send button — no Done, Copy or Save.
        String before = fieldText();
        device.click(topPencil.centerX(), topPencil.centerY());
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
        Thread.sleep(900);
        // The practice field advertises only text and no app on this emulator accepts a picture, so
        // the exact bytes still exist for a hand-off, on disk and on the clipboard, and the pad did
        // not just fall back to the letter keys: "draw picture and click send is not working its
        // close the draw pad and shows letter keyboard" is the bug this test now guards.
        File handoff = new File(new File(context().getCacheDir(), DrawPadFiles.SHARE_DIR), DrawPadFiles.SHARE_NAME);
        assertTrue("Send writes exactly one picture for the app: " + handoff, handoff.isFile());
        Bitmap picture = android.graphics.BitmapFactory.decodeFile(handoff.getAbsolutePath());
        assertNotNull("The handed-off file must be a readable picture", picture);
        assertEquals("The drawing keeps the pad's square shape", picture.getWidth(), picture.getHeight());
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
        boolean padStillOpen = device.hasObject(By.desc("Drawing pad. Draw with your finger; "
                + "the drawing is not recognised as text."));
        if (padStillOpen) {
            // Nothing took the picture: the pad stays open with the drawing and says why, rather
            // than dropping back to the letter keys as if it had sent something.
            assertNotNull("A refused Send must explain itself",
                    device.wait(Until.findObject(By.text("No app here can take a picture; "
                            + "the drawing is kept so you can try again")), 5000));
        }
        // Come back to this app from whatever opened on top of it (nothing, the chat's own picture
        // screen, or Android's share sheet) before reading the editor: while another app is in
        // front the practice field cannot be read at all.
        for (int attempt = 0; attempt < 4 && !appIsInFront(); attempt++) {
            device.pressBack();
            Thread.sleep(600);
        }
        assertTrue("The setup screen must be in front again to check what was typed", appIsInFront());
        TestKeyboard.show();
        if (device.wait(Until.findObject(By.text("space")), 5000) == null) {
            // The pad, not the letter keys, was on screen when the keyboard was closed: reopen it.
            TestKeyboard.show();
        }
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
