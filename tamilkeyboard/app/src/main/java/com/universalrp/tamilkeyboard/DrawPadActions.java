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
 * send button, just draw and send to chat". So the pad has one button. Send tries every route a
 * chat app can accept a picture through, in the order that needs the least from the receiving app:
 *
 * <ol>
 *   <li><b>Rich input</b> — {@code InputConnection.commitContent} into the message box that asked
 *       for the keyboard. This is the only route that puts the picture <i>inside</i> the chat's own
 *       composer, and it is what apps such as Phone to Phone implement.
 *   <li><b>Pasteboard</b> — the system clipboard, so the person can press their app's Paste. This
 *       is the route WeChat users normally use for an image.
 * </ol>
 *
 * <p><b>What Android allows.</b> A keyboard can only put a picture into another app's text box when
 * that app opts in to picture input ({@code commitContent}). WhatsApp's message box does not, and no
 * keyboard — this one, Gboard, any of them — can add a picture to one particular WhatsApp chat. What
 * a keyboard <i>can</i> do is leave the picture on Android's clipboard, or open Android's share UI,
 * whose WhatsApp entry is "Send to…", i.e. a new conversation.
 *
 * <p>So the route the person gets is the one they can actually finish in, and never a dead end:
 *
 * <ul>
 *   <li>the composer takes the picture → it is in the chat, ready to send;
 *   <li>the app is a chat that does not take pictures (WhatsApp) → the drawing is <b>copied</b> and
 *       the pad says "Drawing copied — paste it in WhatsApp to send it", staying open with the
 *       drawing so nothing is lost;
 *   <li>no chat is involved (a search box, a browser page) → Android's chooser, which is what the
 *       owner saw and approved in Play Store;
 *   <li>nothing at all can take it → the pad stays open with the drawing and says so.
 * </ul>
 *
 * <p>The owner's reports that shaped this: "draw picture and click send is not working its close the
 * draw pad and shows letter keyboard" (v1.6, 6 December 2026) and "If i draw inside whatsapp chat and
 * send it opens contact list" (v1.8, 7 December 2026).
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
        DrawPadRouting.Route planned = DrawPadRouting.route(false, host);
        if (planned == DrawPadRouting.Route.HOST) {
            // Ask the app itself whether it can receive a picture, then let the policy decide. This
            // is the whole reason WhatsApp no longer shows its contact list: an app with no way to
            // receive a picture is not offered one, and the drawing stays pasteable instead.
            DrawPadRouting.Route taken = DrawPadRouting.resolve(planned, hostOffers(context, uri, host));
            if (taken == DrawPadRouting.Route.HOST && sendToHost(context, uri, host)) {
                return new Result(null, true);
            }
            if (taken == DrawPadRouting.Route.CLIPBOARD && pasteable) {
                CharSequence name = appName(context, host);
                return new Result(name == null
                        ? "Drawing copied — paste it in the chat to send it"
                        : "Drawing copied — paste it in " + name + " to send it", false);
            }
        }
        // No chat is involved at all (a search box, a browser page), or nothing could take the
        // picture: Android's chooser is the right surface, and it is what the owner saw and approved
        // in Play Store.
        if (openShareSheet(context, uri)) return new Result(null, true);
        return new Result("No app here can take a picture; the drawing is kept so you can try again", false);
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

    /**
     * Offers the drawing to the chat app itself, if it has any activity that takes a picture.
     *
     * <p>On WhatsApp this is the same entry point as its own attach → gallery, so the chat that is
     * already open stays the destination; it does not start a new conversation and does not show
     * the "Send to…" contact list (that is WhatsApp's share *target*, which a chooser would offer
     * as a choice and which the owner correctly rejected on 7 December 2026). Answers false when the
     * app has no such activity, so Send can fall back to the system chooser rather than opening
     * something the app cannot handle.
     */
    private static boolean sendToHost(Context context, Uri uri, String hostPackage) {
        Intent send = new Intent(Intent.ACTION_SEND);
        send.setType(DrawPadFiles.MIME_TYPE);
        send.putExtra(Intent.EXTRA_STREAM, uri);
        send.setPackage(hostPackage);
        send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
        if (send.resolveActivity(context.getPackageManager()) == null) return false;
        try {
            context.startActivity(send);
            return true;
        } catch (RuntimeException refused) {
            return false;
        }
    }

    /** True when that one app resolves any activity that can receive this picture. */
    private static boolean hostOffers(Context context, Uri uri, String hostPackage) {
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
     * The person's explicit choice from the context menu. Saving is still offered this way because
     * a drawing may be wanted as a picture, but it is no longer a button on the pad.
     */
    static String explicit(Context context, Bitmap bitmap, String action, android.view.inputmethod.InputConnection connection,
                           android.view.inputmethod.EditorInfo editor) {
        if (bitmap == null) return "Nothing drawn yet";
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
     * <p>Only reachable from the pad's context menu; the owner asked for the on-screen Save button
     * to go.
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
