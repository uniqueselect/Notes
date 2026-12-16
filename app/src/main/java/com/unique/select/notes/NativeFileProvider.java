package com.unique.select.notes;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;
import android.webkit.MimeTypeMap;

import java.io.File;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Process-local, read-only content URIs for decrypted attachment and backup cache files. */
public final class NativeFileProvider extends ContentProvider {
    private static final Map<String, File> EXPOSED = new ConcurrentHashMap<>();
    private static final Map<String, Boolean> WRITABLE = new ConcurrentHashMap<>();

    static Uri expose(Context context, File file) throws IOException {
        return exposeInternal(context, file, false);
    }

    static Uri exposeWritable(Context context, File file) throws IOException {
        return exposeInternal(context, file, true);
    }

    private static Uri exposeInternal(Context context, File file, boolean writable) throws IOException {
        File canonical = file.getCanonicalFile();
        File cache = context.getCacheDir().getCanonicalFile();
        if (!canonical.getPath().startsWith(cache.getPath() + File.separator)) {
            throw new SecurityException("Only app cache files can be shared.");
        }
        String id = UUID.randomUUID().toString();
        EXPOSED.put(id, canonical);
        if (writable) WRITABLE.put(id, Boolean.TRUE);
        return Uri.parse("content://" + context.getPackageName() + ".files/" + id);
    }

    @Override public boolean onCreate() { return true; }
    @Override public String getType(Uri uri) {
        File file = find(uri);
        String extension = MimeTypeMap.getFileExtensionFromUrl(file.getName());
        String type = extension == null ? null : MimeTypeMap.getSingleton().getMimeTypeFromExtension(extension.toLowerCase());
        return type == null ? "application/octet-stream" : type;
    }
    @Override public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
        String id = uri.getLastPathSegment();
        boolean canWrite = id != null && Boolean.TRUE.equals(WRITABLE.get(id));
        if (canWrite && mode != null && (mode.contains("w") || mode.contains("rw"))) {
            File file = findAny(uri);
            return ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_WRITE | ParcelFileDescriptor.MODE_CREATE);
        }
        if (!"r".equals(mode)) throw new FileNotFoundException("This file is read-only.");
        File file = find(uri);
        return ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY);
    }
    @Override public Cursor query(Uri uri, String[] projection, String selection, String[] args, String sortOrder) {
        File file = find(uri);
        String[] columns = projection == null ? new String[]{OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE} : projection;
        MatrixCursor cursor = new MatrixCursor(columns);
        Object[] row = new Object[columns.length];
        for (int i=0;i<columns.length;i++) {
            if (OpenableColumns.DISPLAY_NAME.equals(columns[i])) row[i]=file.getName();
            else if (OpenableColumns.SIZE.equals(columns[i])) row[i]=file.length();
        }
        cursor.addRow(row);
        return cursor;
    }
    @Override public Uri insert(Uri uri, ContentValues values) { throw new UnsupportedOperationException("Read-only provider"); }
    @Override public int delete(Uri uri, String selection, String[] args) { return 0; }
    @Override public int update(Uri uri, ContentValues values, String selection, String[] args) { return 0; }

    private File find(Uri uri) {
        String id = uri.getLastPathSegment();
        File file = id == null ? null : EXPOSED.get(id);
        if (file == null || !file.isFile()) throw new IllegalArgumentException("Shared file is no longer available.");
        return file;
    }

    private File findAny(Uri uri) {
        String id = uri.getLastPathSegment();
        File file = id == null ? null : EXPOSED.get(id);
        if (file == null) throw new IllegalArgumentException("Target file is no longer available.");
        return file;
    }
}
