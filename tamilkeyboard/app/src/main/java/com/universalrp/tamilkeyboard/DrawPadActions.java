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

/**
 * What the drawing pad's two buttons do: copy it, or send it with Android's own share sheet.
 *
 * <p>The keyboard still has **no internet permission** and still writes nothing of its own. These
 * two actions are the person's explicit choice: [toClipboard] puts the picture on Android's system
 * clipboard so it can be pasted into any app that accepts a picture, and [toPictures] asks Android
 * to save it under Pictures/TamilanKeyboard. Nothing is uploaded, nothing is kept by the keyboard,
 * and the drawing lives in memory only until one of these is pressed.
 *
 * <p>Both return a short honest result for the status line: what happened, or why nothing happened.
 * They never claim the picture was pasted, saved or shared when Android refused.
 */
final class DrawPadActions {

    static final String ALBUM = "TamilanKeyboard";

    private DrawPadActions() { }

    /**
     * Puts the PNG on Android's system clipboard.
     *
     * <p>The picture is written to the one private hand-off file first and clipped as a
     * {@code content://} URI, so a paste target reads the real picture and Android's own clipboard
     * grant decides who may read it. Nothing is written until this is pressed, and the file is
     * deleted when the keyboard closes.
     *
     * @return the line to show the person, or null when there is nothing to say
     */
    static String toClipboard(Context context, Bitmap bitmap) {
        if (bitmap == null) return "Nothing drawn yet";
        Uri uri = DrawPadFiles.writePng(context, bitmap);
        if (uri == null) return "Could not prepare the drawing";
        try {
            ClipboardManager manager =
                    (ClipboardManager) context.getSystemService(Context.CLIPBOARD_SERVICE);
            if (manager == null) return "Clipboard unavailable";
            ClipData clip = ClipData.newUri(context.getContentResolver(), "Tamilan Keyboard drawing", uri);
            manager.setPrimaryClip(clip);
            return "Drawing copied \u2014 paste it into the chat";
        } catch (RuntimeException refused) {
            return "Clipboard refused the drawing; use Share";
        }
    }

    /**
     * Saves the PNG under Pictures/TamilanKeyboard through MediaStore, so no storage permission is
     * needed on any supported Android version and the file belongs to the person, not the keyboard.
     */
    static String toPictures(Context context, Bitmap bitmap) {
        if (bitmap == null) return "Nothing drawn yet";
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            return "Saving needs Android 10 or newer; use Share instead";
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

    /**
     * Android's share sheet, so the person chooses the app. The drawing is written to the private
     * hand-off file and shared as a read-only URI; no target app can read it without the grant the
     * share intent carries, and nothing leaves the phone until a person picks an app.
     */
    static String toShare(Context context, Bitmap bitmap) {
        if (bitmap == null) return "Nothing drawn yet";
        Uri uri = DrawPadFiles.writePng(context, bitmap);
        if (uri == null) return "Could not prepare the drawing";
        Intent send = new Intent(Intent.ACTION_SEND);
        send.setType("image/png");
        send.putExtra(Intent.EXTRA_STREAM, uri);
        send.putExtra(Intent.EXTRA_TITLE, "Tamilan Keyboard drawing");
        send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            context.startActivity(Intent.createChooser(send, "Send the drawing with")
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_GRANT_READ_URI_PERMISSION));
        } catch (RuntimeException noTarget) {
            return "No app accepted the picture";
        }
        return null;
    }
}
