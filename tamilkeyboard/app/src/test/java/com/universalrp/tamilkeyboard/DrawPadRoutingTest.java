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
        assertEquals(DrawPadRouting.Route.EDITOR, DrawPadRouting.route(true, "com.whatsapp"));
        // Even with no host name, a composer that took the picture is the whole job.
        assertEquals(DrawPadRouting.Route.EDITOR, DrawPadRouting.route(true, null));
    }

    @Test public void aDrawingInAChatIsOfferedToThatChatNotToAChooser() {
        assertEquals(DrawPadRouting.Route.HOST, DrawPadRouting.route(false, "com.whatsapp"));
        assertEquals(DrawPadRouting.Route.HOST, DrawPadRouting.route(false, "com.android.vending"));
    }

    @Test public void anAppThatTakesPicturesIsOfferedTheDrawing() {
        assertEquals(DrawPadRouting.Route.HOST,
                DrawPadRouting.resolve(DrawPadRouting.route(false, "com.example.chat"), true));
    }

    @Test public void whatsappIsLeftWithTheClipboardInsteadOfItsContactList() {
        // WhatsApp's composer takes no picture and its only share entry is "Send to…" (a new
        // conversation), so a chooser is a dead end: the drawing stays pasteable for it instead.
        DrawPadRouting.Route planned = DrawPadRouting.route(false, "com.whatsapp");
        assertEquals(DrawPadRouting.Route.HOST, planned);
        assertEquals(DrawPadRouting.Route.CLIPBOARD, DrawPadRouting.resolve(planned, false));
        // With no host at all there is no chat to paste into, so the chooser is still right.
        assertEquals(DrawPadRouting.Route.CHOOSER, DrawPadRouting.resolve(
                DrawPadRouting.route(false, "com.android.vending"), false));
    }

    @Test public void anEditorThatTookThePictureIsNeverSecondGuessed() {
        assertEquals(DrawPadRouting.Route.EDITOR,
                DrawPadRouting.resolve(DrawPadRouting.route(true, "com.whatsapp"), false));
        assertEquals(DrawPadRouting.Route.EDITOR,
                DrawPadRouting.resolve(DrawPadRouting.route(true, null), true));
    }

    @Test public void noHostMeansTheSystemChooser() {
        assertEquals(DrawPadRouting.Route.CHOOSER, DrawPadRouting.route(false, null));
        assertEquals(DrawPadRouting.Route.CHOOSER, DrawPadRouting.route(false, ""));
        assertEquals(DrawPadRouting.Route.CHOOSER, DrawPadRouting.route(false, "   "));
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
