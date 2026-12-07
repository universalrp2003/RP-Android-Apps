package com.universalrp.tamilkeyboard;

import android.content.Context;
import android.graphics.Bitmap;
import android.net.Uri;

import java.io.File;
import java.io.FileOutputStream;

/**
 * One bounded hand-off file for a drawing that leaves the keyboard.
 *
 * <p>The keyboard shares or copies pictures only through Android's own share sheet, the host chat's
 * picture screen or its system clipboard, and only the file it just wrote: [SHARE_DIR] is a private
 * cache folder exposed read-only by {@link DrawingProvider}, which is not exported and serves
 * exactly one file name.
 * Every hand-off replaces the previous drawing, so at most one exists on disk and it is deleted
 * when the keyboard finishes. The pad itself keeps strokes in memory only — this is not a history.
 */
final class DrawPadFiles {

    static final String SHARE_DIR = "shared-drawings";
    static final String SHARE_NAME = "tamilan-drawing.png";
    /**
     * The one MIME type this file ever has. WhatsApp and other receivers trust the provider's
     * {@code getType} over the share intent's type when they decode the picture, so the drawing must
     * be a real PNG and must say so in one place.
     */
    static final String MIME_TYPE = "image/png";
    /** A doodle is a sketch, not a photo; anything larger than this is not a doodle. */
    private static final int MAX_SIDE_PX = 1400;

    private DrawPadFiles() { }

    /** The read-only URI the provider serves; built the same way in both places. */
    static Uri uri(Context context) {
        return new Uri.Builder()
                .scheme("content")
                .authority(context.getPackageName() + ".tamilan_drawings")
                .appendPath(SHARE_NAME)
                .build();
    }

    /** Writes the bitmap for a hand-off and returns its read-only URI, or null if it could not. */
    static Uri writePng(Context context, Bitmap bitmap) {
        if (bitmap == null) return null;
        Bitmap bounded = bitmap;
        if (Math.max(bitmap.getWidth(), bitmap.getHeight()) > MAX_SIDE_PX) {
            float scale = MAX_SIDE_PX / (float) Math.max(bitmap.getWidth(), bitmap.getHeight());
            bounded = Bitmap.createScaledBitmap(bitmap,
                    Math.max(1, Math.round(bitmap.getWidth() * scale)),
                    Math.max(1, Math.round(bitmap.getHeight() * scale)), true);
        }
        File directory = new File(context.getCacheDir(), SHARE_DIR);
        if (!directory.isDirectory() && !directory.mkdirs()) return null;
        File file = new File(directory, SHARE_NAME);
        try (FileOutputStream out = new FileOutputStream(file)) {
            if (!bounded.compress(Bitmap.CompressFormat.PNG, 100, out)) return null;
        } catch (Exception failed) {
            return null;
        } finally {
            if (bounded != bitmap) bounded.recycle();
        }
        // A receiver that gets a truncated or empty file shows "can't send this picture" long after
        // the keyboard told the person it was sent. Prove the file is a real PNG first.
        if (!isReadablePng(file)) return null;
        return uri(context);
    }

    /** True when the file starts with the PNG signature and has real content behind it. */
    static boolean isReadablePng(File file) {
        if (file == null || !file.isFile() || file.length() < 64) return false;
        byte[] signature = new byte[8];
        try (java.io.FileInputStream in = new java.io.FileInputStream(file)) {
            if (in.read(signature) != signature.length) return false;
        } catch (Exception unreadable) {
            return false;
        }
        byte[] png = {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A};
        return java.util.Arrays.equals(signature, png);
    }

    /** Removes the last handed-off drawing. Called when the keyboard finishes, so nothing lingers. */
    static void clear(Context context) {
        File directory = new File(context.getCacheDir(), SHARE_DIR);
        File[] files = directory.listFiles();
        if (files == null) return;
        for (File file : files) {
            // Only this class writes here, and only this one name.
            if (SHARE_NAME.equals(file.getName())) //noinspection ResultOfMethodCallIgnored
                file.delete();
        }
    }
}
