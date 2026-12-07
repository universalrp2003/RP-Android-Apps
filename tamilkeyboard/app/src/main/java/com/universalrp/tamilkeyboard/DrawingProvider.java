package com.universalrp.tamilkeyboard;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.content.pm.ProviderInfo;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;

import java.io.File;
import java.io.FileNotFoundException;

/**
 * Serves exactly one drawing to another app, read-only, on request of a share or paste.
 *
 * <p>The keyboard's only export path used to be text typing; a picture needs a URI, so this
 * provider exists for that and nothing else. It is **not exported**, so no other app can read it
 * without the one-shot grant Android attaches to the share intent. {@link #openFile} resolves only
 * {@link DrawPadFiles#SHARE_NAME} inside the private cache folder — no path from the caller is ever
 * joined to a directory, so {@code ..} cannot escape it — and refuses everything else, including
 * directories.
 */
public final class DrawingProvider extends ContentProvider {

    static final String AUTHORITY_SUFFIX = ".tamilan_drawings";

    @Override public boolean onCreate() { return true; }

    /** Refuse to be installed into a process it does not belong to. */
    @Override public void attachInfo(Context context, ProviderInfo info) {
        super.attachInfo(context, info);
        if (info != null && info.exported) {
            throw new SecurityException("DrawingProvider must not be exported");
        }
    }

    private File file() {
        Context context = getContext();
        if (context == null) return null;
        return new File(new File(context.getCacheDir(), DrawPadFiles.SHARE_DIR), DrawPadFiles.SHARE_NAME);
    }

    private static boolean allowed(Uri uri) {
        return uri != null && DrawPadFiles.SHARE_NAME.equals(uri.getLastPathSegment())
                && uri.getQuery() == null;
    }

    @Override public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
        if (!allowed(uri) || mode == null || !mode.startsWith("r") || mode.contains("w")) {
            throw new FileNotFoundException("Only the shared drawing can be read, read-only");
        }
        File file = file();
        if (!DrawPadFiles.isReadablePng(file)) throw new FileNotFoundException("No drawing");
        return ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY);
    }

    @Override public Cursor query(Uri uri, String[] projection, String selection, String[] selectionArgs, String sortOrder) {
        if (!allowed(uri)) return null;
        File file = file();
        if (file == null || !file.isFile()) return null;
        String[] columns = {OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE};
        MatrixCursor cursor = new MatrixCursor(columns);
        cursor.addRow(new Object[]{DrawPadFiles.SHARE_NAME, file.length()});
        return cursor;
    }

    /**
     * The type a receiver decodes with. Hard-coded rather than looked up: the only file this
     * provider serves is a PNG written by {@link DrawPadFiles}, and a null or guessed type makes
     * chat apps refuse the picture after the keyboard already said it was sent.
     */
    @Override public String getType(Uri uri) {
        return allowed(uri) ? DrawPadFiles.MIME_TYPE : null;
    }

    // The keyboard never offers writes, inserts, updates or deletes through this provider.
    @Override public Uri insert(Uri uri, ContentValues values) { return null; }
    @Override public int update(Uri uri, ContentValues values, String selection, String[] selectionArgs) { return 0; }
    @Override public int delete(Uri uri, String selection, String[] selectionArgs) { return 0; }
}
