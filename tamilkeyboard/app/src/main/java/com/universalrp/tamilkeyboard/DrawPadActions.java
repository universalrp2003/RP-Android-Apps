package com.universalrp.tamilkeyboard;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.MediaStore;

import java.io.OutputStream;
import java.util.ArrayList;

/**
 * What the drawing pad does with a finished drawing: hand it to the app the person is typing in.
 *
 * <p>The owner's rule (6 December 2026): "the draw pad not need save copy done button, just need
 * send button, just draw and send to chat". So Send stays the one primary button and tries every
 * route a chat app can accept a picture through, in the order that needs the least from the
 * receiving app. On 25 December 2026 the owner added the fallback for phones where that fails —
 * "Some phones the pencil picture paste not working maybe you give save and share ... option so
 * whose mobile not working paste and send they will use" — so Save and Share now also have their
 * own visible row under Send/Paste (see {@link #explicit}). Done and Copy buttons stay off the pad:
 *
 * <ol>
 *   <li><b>Rich input</b> — {@code InputConnection.commitContent} into the message box that asked
 *       for the keyboard. This is the only route that puts the picture <i>inside</i> the chat's own
 *       composer, and it is what apps such as Phone to Phone implement.
 *   <li><b>Pasteboard</b> — the system clipboard, so the person can press their app's Paste. This
 *       is the route WeChat users normally use for an image.
 * </ol>
 *
 * <p><b>What Android allows.</b> A keyboard can put a picture into another app only when that app's
 * text box opts in to picture input ({@code commitContent}); WhatsApp's message box does not. The only
 * other picture door WhatsApp opens is its share target, the "Send to…" contact list, which starts a
 * <i>new</i> conversation — so it is never the same as adding the picture to the chat that is already
 * open, and Send no longer opens it behind the person's back. Apps with no picture door at all (a
 * search box in Play Store) are not chats, so Android's chooser is used there, which is exactly what
 * the owner saw and confirmed was correct.
 *
 * <p>So the route the person gets is always one they can finish in:
 *
 * <ul>
 *   <li>the composer takes the picture → it is in the chat, ready to send;
 *   <li>the chat takes pictures only through its share target (WhatsApp) → the drawing is
 *       <b>copied</b> and the pad says "Drawing copied — paste it in WhatsApp to send it", staying
 *       open with the drawing so nothing is lost;
 *   <li>no chat is involved (a search box, a browser page) → Android's chooser;
 *   <li>nothing at all can take it → the pad stays open with the drawing and says so.
 * </ul>
 *
 * <p>The owner's reports that shaped this: "draw picture and click send is not working its close the
 * draw pad and shows letter keyboard" (v1.6, 6 December 2026), "If i draw inside whatsapp chat and
 * send it opens contact list" (v1.8, 7 December 2026), and "playstore opening share window" as the
 * correct behaviour in the same breath (7 December 2026).
 *
 * <p>Nothing is uploaded and nothing is kept: the picture lives in one bounded cache file that
 * {@link DrawingProvider} serves read-only, and it is deleted when the keyboard closes. The
 * keyboard still has **no internet permission**.
 */
final class DrawPadActions {

    static final String ALBUM = "TamilanKeyboard";

    /** What happened, for the pad's status line. Never claims more than Android actually did. */
    static final class Result {
        final String line;
        /** True when the pad may close: the picture reached the app or another app took it over. */
        final boolean delivered;

        private Result(String line, boolean delivered) {
            this.line = line;
            this.delivered = delivered;
        }
    }

    private DrawPadActions() { }

    /**
     * Sends the drawing to whoever is receiving the person's typing, using the best route the
     * editor actually supports.
     *
     * @param allowShare whether the person explicitly chose the share-sheet route
     * @return the line to show and whether the drawing can be considered sent
     */
    static Result send(Context context, Bitmap bitmap, android.view.inputmethod.InputConnection connection,
                       android.view.inputmethod.EditorInfo editor, boolean allowShare) {
        if (bitmap == null) return new Result("Nothing drawn yet", false);
        Uri uri = DrawPadFiles.writePng(context, bitmap);
        if (uri == null) return new Result("Could not prepare the drawing", false);
        boolean editorTook = !allowShare && commitToEditor(context, uri, connection, editor);
        String host = DrawPadRouting.clean(editor == null ? null : editor.packageName);
        if (editorTook) return new Result("Drawing added — tap Send in the chat", true);
        // Keep the picture pasteable before anything may take the person elsewhere, so a cancelled
        // sheet is not a lost drawing. The clipboard grant lasts until it is replaced.
        boolean pasteable = copyToClipboard(context, uri);
        if (allowShare) {
            // The person asked for the share sheet explicitly (a long press on the pad).
            if (openShareSheet(context, uri)) return new Result(null, true);
            return new Result("No app accepted the picture; it is on the clipboard to paste", false);
        }
        // Which door this app actually opens for a picture decides what Send does next.
        DrawPadRouting.Route route =
                DrawPadRouting.route(false, host, host != null && hostTakesPicture(context, uri, host));
        if (route == DrawPadRouting.Route.CLIPBOARD && pasteable) {
            // The app takes pictures only through its share target, which starts a new conversation.
            // Say where to paste instead of opening a contact list the person did not ask for.
            CharSequence name = appName(context, host);
            return new Result(name == null
                    ? "Drawing copied — paste it in the chat to send it"
                    : "Drawing copied — paste it in " + name + " to send it", false);
        }
        // No chat is involved at all (a search box, a browser page), or nothing could take the
        // picture: Android's chooser is the right surface, and it is what the owner saw and approved
        // in Play Store.
        if (openShareSheet(context, uri)) return new Result(null, true);
        return new Result("No app here can take a picture; the drawing is kept so you can try again", false);
    }

    /**
     * The explicit route behind the pad's Paste button: finish the picture into the message box.
     *
     * <p>Send decides by itself what an app can accept; Paste is the person saying "attach this now".
     * It still cannot force a picture into an app that does not accept picture input, so a refusal
     * leaves the drawing on the clipboard and says so — but it never opens a chooser, never leaves the
     * app, and never types anything into the box.
     */
    static Result paste(Context context, Bitmap bitmap, android.view.inputmethod.InputConnection connection,
                        android.view.inputmethod.EditorInfo editor) {
        if (bitmap == null) return new Result("Nothing drawn yet", false);
        Uri uri = DrawPadFiles.writePng(context, bitmap);
        if (uri == null) return new Result("Could not prepare the drawing", false);
        if (commitToEditor(context, uri, connection, editor)) {
            return new Result("Drawing pasted into the message box", true);
        }
        if (copyToClipboard(context, uri)) {
            // The one thing this app cannot do is accept a picture directly; the clipboard is the
            // route that always exists, and the pad stays open so the drawing is not lost.
            return new Result("This app cannot take the picture directly — it is copied, "
                    + "long-press the message box and tap Paste", false);
        }
        return new Result("Could not paste the drawing; it is kept on the pad", false);
    }

    /**
     * Puts the picture in the chat's own message box, if the editor accepts rich content.
     *
     * <p>{@code commitContent} only works when the editor advertised a MIME type it can take, and
     * the connection answers false when it cannot — there is no failure that looks like success.
     * Android grants the receiving app read access to the {@code content://} URI for this one
     * commit, which is exactly why the drawing is served by a non-exported provider.
     */
    private static boolean commitToEditor(Context context, Uri uri, android.view.inputmethod.InputConnection connection,
                                         android.view.inputmethod.EditorInfo editor) {
        if (connection == null || editor == null) return false;
        boolean acceptsImages = false;
        String[] types = editor.contentMimeTypes;
        if (types != null) {
            for (String type : types) {
                if (DrawPadFiles.MIME_TYPE.equals(type) || "image/*".equals(type) || "image".equals(type)) {
                    acceptsImages = true;
                }
            }
        }
        if (!acceptsImages) return false;
        try {
            android.view.inputmethod.InputContentInfo content = new android.view.inputmethod.InputContentInfo(
                    uri, new android.content.ClipDescription("Tamilan Keyboard drawing",
                    new String[]{DrawPadFiles.MIME_TYPE}), uri);
            // 0 is "no content flags": the editor needs no extra grant beyond this one commit,
            // and InputConnection has no CONTENT_FLAG_NONE constant (it failed to compile).
            return connection.commitContent(content, 0, null);
        } catch (RuntimeException refused) {
            return false;
        }
    }

    /** Puts the picture on Android's system clipboard as a real {@code content://} picture. */
    private static boolean copyToClipboard(Context context, Uri uri) {
        try {
            ClipboardManager manager =
                    (ClipboardManager) context.getSystemService(Context.CLIPBOARD_SERVICE);
            if (manager == null) return false;
            ClipData clip = ClipData.newUri(context.getContentResolver(), "Tamilan Keyboard drawing", uri);
            manager.setPrimaryClip(clip);
            return true;
        } catch (RuntimeException refused) {
            return false;
        }
    }

    /**
     * The app's own label, for a message that names where to paste. Null when it cannot be read, in
     * which case the message says "the chat" rather than half a package name.
     */
    private static CharSequence appName(Context context, String packageName) {
        if (packageName == null) return null;
        try {
            android.content.pm.ApplicationInfo info =
                    context.getPackageManager().getApplicationInfo(packageName, 0);
            CharSequence label = context.getPackageManager().getApplicationLabel(info);
            return label == null || label.length() == 0 ? null : label;
        } catch (android.content.pm.PackageManager.NameNotFoundException | RuntimeException unknown) {
            // Unknown or removed app, or a package manager that refuses the query: the message says
            // "the chat" instead of naming an app it could not read.
            return null;
        }
    }

    /** True when that one app resolves any activity that can receive this picture. */
    private static boolean hostTakesPicture(Context context, Uri uri, String hostPackage) {
        Intent send = new Intent(Intent.ACTION_SEND);
        send.setType(DrawPadFiles.MIME_TYPE);
        send.putExtra(Intent.EXTRA_STREAM, uri);
        send.setPackage(hostPackage);
        return send.resolveActivity(context.getPackageManager()) != null;
    }

    private static boolean openShareSheet(Context context, Uri uri) {
        Intent send = new Intent(Intent.ACTION_SEND);
        send.setType(DrawPadFiles.MIME_TYPE);
        send.putExtra(Intent.EXTRA_STREAM, uri);
        send.putExtra(Intent.EXTRA_TITLE, "Tamilan Keyboard drawing");
        send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            context.startActivity(Intent.createChooser(send, "Send the drawing to an app")
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_GRANT_READ_URI_PERMISSION));
            return true;
        } catch (RuntimeException noTarget) {
            return false;
        }
    }

    /** Context-menu entries for the drawing: the explicit routes, for an app the silent two miss. */
    static ArrayList<String> alternates() {
        ArrayList<String> out = new ArrayList<>();
        out.add("Share the drawing");
        out.add("Save the drawing to Pictures");
        return out;
    }

    /**
     * The person's explicit choice: the visible Save/Share row under Send/Paste, or Tools → More.
     * Saving is offered because a drawing may be wanted as a picture — since 25 December 2026 it
     * is also the way out on phones where Send and Paste cannot reach the chat.
     */
    static String explicit(Context context, Bitmap bitmap, String action, android.view.inputmethod.InputConnection connection,
                           android.view.inputmethod.EditorInfo editor) {
        if (bitmap == null) return "Nothing drawn yet";
        if ("Copy".equals(action)) {
            Uri uri = DrawPadFiles.writePng(context, bitmap);
            return uri != null && copyToClipboard(context, uri) ? "Drawing copied" : "Could not copy drawing";
        }
        if ("Share the drawing".equals(action)) {
            Uri uri = DrawPadFiles.writePng(context, bitmap);
            if (uri == null) return "Could not prepare the drawing";
            return openShareSheet(context, uri) ? null : "No app accepted the picture";
        }
        if ("Save the drawing to Pictures".equals(action)) return toPictures(context, bitmap);
        return null;
    }

    /**
     * Saves the PNG under Pictures/TamilanKeyboard through MediaStore, so no storage permission is
     * needed on any supported Android version and the file belongs to the person, not the keyboard.
     *
     * <p>Reached from the pad's Save button (25 December 2026), the fallback for phones whose
     * Send/Paste cannot reach the chat: the saved picture can then be attached like any photo.
     */
    static String toPictures(Context context, Bitmap bitmap) {
        if (bitmap == null) return "Nothing drawn yet";
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            return "Saving needs Android 10 or newer; tap Send instead";
        }
        try {
            ContentResolver resolver = context.getContentResolver();
            ContentValues values = new ContentValues();
            values.put(MediaStore.Images.Media.DISPLAY_NAME, "Tamilan-drawing-" + System.currentTimeMillis() + ".png");
            values.put(MediaStore.Images.Media.MIME_TYPE, "image/png");
            values.put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/" + ALBUM);
            Uri target = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values);
            if (target == null) return "Android refused to save the picture";
            try (OutputStream out = resolver.openOutputStream(target)) {
                if (out == null || !bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)) {
                    resolver.delete(target, null, null);
                    return "Android refused to save the picture";
                }
            }
            return "Saved to Pictures/" + ALBUM;
        } catch (Exception failed) {
            return "Could not save the drawing";
        }
    }
}
