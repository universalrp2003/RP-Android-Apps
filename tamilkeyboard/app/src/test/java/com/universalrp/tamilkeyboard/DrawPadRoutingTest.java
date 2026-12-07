package com.universalrp.tamilkeyboard;

import static org.junit.Assert.*;

import org.junit.Test;

/**
 * Where Send's picture goes, pinned as pure data so the receiver-facing behaviour cannot drift.
 *
 * <p>The owner's report on 7 December 2026: "If i draw inside whatsapp chat and send it opens contact
 * list" — a chooser put WhatsApp's own "Send to…" target in front of the chat, which starts a new
 * conversation instead of adding the drawing to the open one. A drawing made where no chat is
 * involved (Play Store's search box) opening the system chooser was, in the owner's words, correct.
 */
public class DrawPadRoutingTest {

    @Test public void theComposerTakesThePictureWhenItCan() {
        assertEquals(DrawPadRouting.Route.EDITOR, DrawPadRouting.route(true, "com.whatsapp", false));
        // Even with no host name, a composer that took the picture is the whole job.
        assertEquals(DrawPadRouting.Route.EDITOR, DrawPadRouting.route(true, null, false));
    }

    @Test public void whatsappIsLeftWithTheClipboardInsteadOfItsContactList() {
        // WhatsApp's only picture door is its "Send to…" share target, which starts a new
        // conversation: the drawing stays pasteable and the pad names WhatsApp instead.
        assertEquals(DrawPadRouting.Route.CLIPBOARD,
                DrawPadRouting.route(false, "com.whatsapp", true));
    }

    @Test public void anAppWithNoPictureDoorGetsTheSystemChooser() {
        // Play Store's search box takes no pictures, so Android's chooser is the right surface — the
        // behaviour the owner confirmed was correct.
        assertEquals(DrawPadRouting.Route.CHOOSER,
                DrawPadRouting.route(false, "com.android.vending", false));
    }

    @Test public void noHostMeansTheSystemChooser() {
        assertEquals(DrawPadRouting.Route.CHOOSER, DrawPadRouting.route(false, null, true));
        assertEquals(DrawPadRouting.Route.CHOOSER, DrawPadRouting.route(false, "", true));
        assertEquals(DrawPadRouting.Route.CHOOSER, DrawPadRouting.route(false, "   ", true));
    }

    @Test public void blankPackageNamesAreNotHosts() {
        assertNull(DrawPadRouting.clean(null));
        assertNull(DrawPadRouting.clean(""));
        assertNull(DrawPadRouting.clean("   \n\t"));
        assertEquals("com.whatsapp", DrawPadRouting.clean(" com.whatsapp\n"));
        assertEquals("com.android.vending", DrawPadRouting.clean("com.android.vending"));
    }

    @Test public void thePadOnlyClosesWhenSomethingActuallyTookThePicture() {
        // The v1.6 bug: the pad closed and the letters came back with nothing sent.
        assertFalse(DrawPadRouting.closesPadAfter(false));
        assertTrue(DrawPadRouting.closesPadAfter(true));
    }

    @Test public void theHandOffFileIsOnePngWithOneType() {
        assertEquals("image/png", DrawPadFiles.MIME_TYPE);
        assertTrue("The single hand-off file keeps a .png name", DrawPadFiles.SHARE_NAME.endsWith(".png"));
        assertEquals("shared-drawings", DrawPadFiles.SHARE_DIR);
    }
}
